package com.example.network

import android.util.Log
import com.example.camera.CapturedMediaItem
import com.example.camera.ColorGradingEngine
import com.example.camera.DeviceTelemetry
import com.example.camera.ManualCameraSettings
import com.example.camera.RecordingState
import com.example.camera.WebcamServerStatus
import com.example.data.MediaLibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class WebcamStreamServer(
    private val mediaRepository: MediaLibraryRepository,
    private val stateSnapshotProvider: () -> Triple<ManualCameraSettings, DeviceTelemetry, RecordingState>,
    private val onRemoteCommand: (String) -> Unit,
) {
    private val exceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        Log.w("ShooterWebcam", "Handled webcam coroutine error", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null

    private val latestFrame = AtomicReference<ByteArray?>(null)
    private val frameSequence = AtomicLong(0L)
    private val activeMjpegClients = AtomicInteger(0)
    private val isStarting = AtomicBoolean(false)

    private val _status = MutableStateFlow(WebcamServerStatus())
    val status: StateFlow<WebcamServerStatus> = _status.asStateFlow()

    fun hasActiveSubscribers(): Boolean = activeMjpegClients.get() > 0 || _status.value.isRunning

    fun pushFrame(jpegBytes: ByteArray, width: Int, height: Int) {
        latestFrame.set(jpegBytes)
        val seq = frameSequence.incrementAndGet()
        if (seq % 15L == 0L || _status.value.streamResolution != "${width}x$height") {
            _status.update {
                it.copy(
                    framesStreamed = seq,
                    streamResolution = "${width}x$height",
                )
            }
        }
    }

    fun start(preferredPort: Int = 8080) {
        if (_status.value.isRunning || !isStarting.compareAndSet(false, true)) return
        serverJob?.cancel()
        serverJob = scope.launch {
            var boundSocket: ServerSocket? = null
            var boundPort = preferredPort
            try {
                for (candidate in preferredPort..(preferredPort + 10)) {
                    try {
                        boundSocket = ServerSocket().apply {
                            reuseAddress = true
                            bind(InetSocketAddress(candidate))
                        }
                        boundPort = candidate
                        break
                    } catch (_: Exception) {
                        // Try next port
                    }
                }
                if (boundSocket == null) {
                    _status.update {
                        it.copy(
                            isRunning = false,
                            lastError = "Unable to bind webcam server port $preferredPort.",
                        )
                    }
                    return@launch
                }

                serverSocket = boundSocket
                val urls = discoverLocalIpv4Addresses().map { ip -> "http://$ip:$boundPort" }
                _status.update {
                    it.copy(
                        isRunning = true,
                        port = boundPort,
                        localUrls = urls,
                        lastError = null,
                    )
                }
            } finally {
                isStarting.set(false)
            }

            while (isActive && !boundSocket.isClosed) {
                try {
                    val client = boundSocket.accept()
                    launch(exceptionHandler) {
                        runCatching { handleClient(client) }
                            .onFailure { Log.w("ShooterWebcam", "Client socket closed/error", it) }
                    }
                } catch (e: Exception) {
                    if (isActive && !boundSocket.isClosed) {
                        Log.w("ShooterWebcam", "Accept error", e)
                    }
                }
            }
        }
    }

    fun stop() {
        isStarting.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        activeMjpegClients.set(0)
        _status.update {
            it.copy(
                isRunning = false,
                connectedClients = 0,
            )
        }
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(BufferedInputStream(sock.getInputStream())))
            val out = sock.getOutputStream()

            val requestLine = reader.readLine() ?: return
            // Drain HTTP headers
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }

            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val fullPath = parts[1]
            val path = fullPath.substringBefore("?")
            val query = fullPath.substringAfter("?", "")

            when {
                path == "/" || path == "/index.html" || path == "/studio" -> {
                    val html = buildLaptopDashboardHtml()
                    writeResponse(out, "200 OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
                }

                path == "/video" || path == "/stream.mjpeg" -> {
                    streamMjpeg(out, sock)
                }

                path == "/frame.jpg" || path == "/snapshot.jpg" -> {
                    val frame = latestFrame.get()
                    if (frame != null) {
                        writeResponse(out, "200 OK", "image/jpeg", frame)
                    } else {
                        writeResponse(out, "503 Service Unavailable", "text/plain", "Camera warming up".toByteArray())
                    }
                }

                path == "/shooter-pc-cam.py" -> {
                    val host = "localhost"
                    val script = buildPythonVirtualCamScript(host, _status.value.port)
                    writeDownload(out, "shooter-pc-cam.py", "text/x-python", script.toByteArray(Charsets.UTF_8))
                }

                path == "/shooter-pc-cam.bat" -> {
                    val bat = buildWindowsLauncherBat(_status.value.port)
                    writeDownload(out, "shooter-pc-cam.bat", "application/x-bat", bat.toByteArray(Charsets.UTF_8))
                }

                path == "/api/status" -> {
                    val (settings, telemetry, rec) = stateSnapshotProvider()
                    val json = buildStatusJson(settings, telemetry, rec)
                    writeResponse(out, "200 OK", "application/json", json.toByteArray(Charsets.UTF_8))
                }

                path == "/api/clips" -> {
                    val clips = mediaRepository.loadCapturedMedia()
                    val json = buildClipsJson(clips)
                    writeResponse(out, "200 OK", "application/json", json.toByteArray(Charsets.UTF_8))
                }

                path.startsWith("/clips/") -> {
                    val id = path.removePrefix("/clips/").toLongOrNull()
                    val clips = mediaRepository.loadCapturedMedia()
                    val target = clips.firstOrNull { it.id == id }
                    if (target != null) {
                        streamMediaDownload(out, target)
                    } else {
                        writeResponse(out, "404 Not Found", "text/plain", "Clip not found".toByteArray())
                    }
                }

                path == "/api/command" && (method == "POST" || method == "GET") -> {
                    val action = query.split("&")
                        .firstOrNull { it.startsWith("action=") }
                        ?.substringAfter("action=")
                        ?: ""
                    if (action.isNotBlank()) {
                        onRemoteCommand(action)
                    }
                    writeResponse(out, "200 OK", "application/json", """{"ok":true,"action":"$action"}""".toByteArray())
                }

                else -> {
                    writeResponse(out, "404 Not Found", "text/plain", "Not Found".toByteArray())
                }
            }
        }
    }

    private suspend fun streamMjpeg(out: OutputStream, socket: Socket) {
        val count = activeMjpegClients.incrementAndGet()
        _status.update { it.copy(connectedClients = count) }
        try {
            socket.soTimeout = 0
            val boundary = "shooterframe"
            val header = (
                "HTTP/1.1 200 OK\r\n" +
                    "Connection: close\r\n" +
                    "Cache-Control: no-cache, no-store, must-revalidate\r\n" +
                    "Pragma: no-cache\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Content-Type: multipart/x-mixed-replace; boundary=$boundary\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII)
            out.write(header)
            out.flush()

            var lastSentSeq = -1L
            while (!socket.isClosed) {
                val seq = frameSequence.get()
                val frame = latestFrame.get()
                if (frame != null && seq != lastSentSeq) {
                    lastSentSeq = seq
                    val partHeader = (
                        "--$boundary\r\n" +
                            "Content-Type: image/jpeg\r\n" +
                            "Content-Length: ${frame.size}\r\n\r\n"
                        ).toByteArray(Charsets.US_ASCII)
                    out.write(partHeader)
                    out.write(frame)
                    out.write("\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                } else {
                    delay(18L)
                }
            }
        } catch (_: Exception) {
            // Client disconnected cleanly
        } finally {
            val remaining = activeMjpegClients.decrementAndGet().coerceAtLeast(0)
            _status.update { it.copy(connectedClients = remaining) }
        }
    }

    private fun streamMediaDownload(out: OutputStream, item: CapturedMediaItem) {
        val stream = mediaRepository.openStreamForItem(item)
        if (stream == null) {
            writeResponse(out, "404 Not Found", "text/plain", "Unable to read file".toByteArray())
            return
        }
        stream.use { input ->
            val headers = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: ${item.mimeType}\r\n")
                if (item.sizeBytes > 0) {
                    append("Content-Length: ${item.sizeBytes}\r\n")
                }
                append("Content-Disposition: attachment; filename=\"${item.displayName}\"\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(headers.toByteArray(Charsets.US_ASCII))
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
            out.flush()
        }
    }

    private fun writeResponse(
        out: OutputStream,
        status: String,
        contentType: String,
        body: ByteArray,
    ) {
        val headers = (
            "HTTP/1.1 $status\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)
        out.write(headers)
        out.write(body)
        out.flush()
    }

    private fun writeDownload(
        out: OutputStream,
        filename: String,
        contentType: String,
        body: ByteArray,
    ) {
        val headers = (
            "HTTP/1.1 200 OK\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Content-Disposition: attachment; filename=\"$filename\"\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)
        out.write(headers)
        out.write(body)
        out.flush()
    }

    private fun buildPythonVirtualCamScript(defaultHost: String, port: Int): String = """
        # Shooter PC Virtual Camera Bridge
        # Turns Shooter's live DSLR + LUT + AI Blur feed into a native PC Webcam (Zoom/Meet/Discord/OBS).
        # Install once: pip install opencv-python pyvirtualcam
        # Run: python shooter-pc-cam.py <PHONE_IP>
        import sys
        import cv2
        import pyvirtualcam

        host = sys.argv[1] if len(sys.argv) > 1 else "$defaultHost"
        url = f"http://{host}:$port/video"
        print(f"Connecting to Shooter pure camera stream: {url}")
        cap = cv2.VideoCapture(url)
        if not cap.isOpened():
            raise RuntimeError(f"Could not open {url}. Ensure PC and phone share Wi-Fi or run adb forward tcp:$port tcp:$port")

        ret, frame = cap.read()
        h, w = (frame.shape[0], frame.shape[1]) if ret else (720, 1280)
        with pyvirtualcam.Camera(width=w, height=h, fps=30) as cam:
            print(f"Shooter Virtual Webcam active as: {cam.device} ({w}x{h})")
            while True:
                ok, frm = cap.read()
                if not ok:
                    continue
                if frm.shape[1] != w or frm.shape[0] != h:
                    frm = cv2.resize(frm, (w, h))
                rgb = cv2.cvtColor(frm, cv2.COLOR_BGR2RGB)
                cam.send(rgb)
                cam.sleep_until_next_frame()
    """.trimIndent()

    private fun buildWindowsLauncherBat(port: Int): String = """
        @echo off
        set /p PHONE_IP="Enter Shooter Phone IP (or press Enter for localhost USB adb): "
        if "%PHONE_IP%"=="" set PHONE_IP=localhost
        pip show pyvirtualcam >nul 2>&1 || pip install opencv-python pyvirtualcam
        curl -s -o shooter-pc-cam.py http://%PHONE_IP%:$port/shooter-pc-cam.py
        python shooter-pc-cam.py %PHONE_IP%
    """.trimIndent()

    private fun buildStatusJson(
        settings: ManualCameraSettings,
        telemetry: DeviceTelemetry,
        rec: RecordingState,
    ): String {
        val shutter = if (settings.exposureMode.shortLabel == "M") {
            ColorGradingEngine.formatShutterSpeed(settings.shutterSpeedNs)
        } else {
            settings.shutterAngle.label
        }
        return """
            {
              "mode": "${settings.captureMode.label}",
              "exposureMode": "${settings.exposureMode.shortLabel}",
              "iso": ${settings.iso},
              "shutter": "$shutter",
              "kelvin": ${settings.kelvin},
              "lut": "${settings.grading.profile.displayName}",
              "fps": "${settings.cinemaFps.label}",
              "resolution": "${settings.resolution.shortLabel}",
              "bitrate": "${settings.bitrateTier.label}",
              "isRecording": ${rec.isRecording},
              "battery": ${telemetry.batteryPercent},
              "storageGb": ${String.format(java.util.Locale.US, "%.1f", telemetry.freeStorageGb)},
              "lowLightActive": ${telemetry.lowLightBoostActive}
            }
        """.trimIndent()
    }

    private fun buildClipsJson(clips: List<CapturedMediaItem>): String {
        val items = clips.joinToString(",") { item ->
            val sizeMb = String.format(java.util.Locale.US, "%.1f", item.sizeBytes / (1024.0 * 1024.0))
            """{"id":${item.id},"name":"${item.displayName.replace("\"", "")}","isVideo":${item.isVideo},"isRaw":${item.isRaw},"sizeMb":"$sizeMb","res":"${item.resolutionLabel}"}"""
        }
        return "[$items]"
    }

    private fun discoverLocalIpv4Addresses(): List<String> {
        val result = mutableListOf<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        addr.hostAddress?.let { result.add(it) }
                    }
                }
            }
        }
        return result.distinct()
    }

    private fun buildLaptopDashboardHtml(): String = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1" />
          <title>SHOOTER // Laptop Studio & Webcam Link</title>
          <style>
            :root {
              --bg: #0a0b0d;
              --panel: #14171d;
              --border: #2a2f3a;
              --accent: #ff5a1f;
              --red: #ff2d20;
              --text: #f4f6fa;
              --muted: #9ea6b5;
              --mono: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
            }
            * { box-sizing: border-box; margin: 0; padding: 0; }
            body { background: var(--bg); color: var(--text); font-family: system-ui, -apple-system, sans-serif; padding: 20px; }
            .top { display: flex; align-items: center; justify-content: space-between; margin-bottom: 16px; gap: 12px; flex-wrap: wrap; }
            .brand { display: flex; align-items: center; gap: 10px; font-weight: 700; letter-spacing: 0.12em; }
            .dot { width: 10px; height: 10px; border-radius: 50%; background: var(--accent); box-shadow: 0 0 12px var(--accent); }
            .grid { display: grid; grid-template-columns: 1fr 340px; gap: 16px; }
            @media (max-width: 960px) { .grid { grid-template-columns: 1fr; } }
            .card { background: var(--panel); border: 1px solid var(--border); border-radius: 14px; padding: 14px; }
            .feed-wrap { position: relative; background: #000; border-radius: 10px; overflow: hidden; aspect-ratio: 16/9; display: flex; align-items: center; justify-content: center; }
            img#liveFeed { width: 100%; height: 100%; object-fit: contain; }
            canvas#recCanvas { display: none; }
            .hud-row { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; font-family: var(--mono); font-size: 12px; }
            .pill { background: #1c2029; border: 1px solid var(--border); padding: 6px 10px; border-radius: 8px; }
            .btn-row { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
            button { cursor: pointer; border: 1px solid var(--border); background: #1e222c; color: var(--text); padding: 10px 14px; border-radius: 10px; font-weight: 600; font-size: 13px; }
            button.primary { background: var(--accent); border-color: var(--accent); color: #fff; }
            button.rec { background: var(--red); border-color: var(--red); color: #fff; }
            .clips-list { display: flex; flex-direction: column; gap: 8px; max-height: 460px; overflow-y: auto; margin-top: 10px; }
            .clip { display: flex; justify-content: space-between; align-items: center; gap: 8px; background: #1a1e26; border: 1px solid var(--border); padding: 10px; border-radius: 10px; font-size: 12px; }
            .clip a { color: var(--accent); text-decoration: none; font-weight: 700; white-space: nowrap; }
            .sub { color: var(--muted); font-size: 12px; margin-top: 4px; }
          </style>
        </head>
        <body>
          <div class="top">
            <div class="brand"><span class="dot"></span> SHOOTER STUDIO // PC WEBCAM &amp; DIRECT CAPTURE</div>
            <div class="sub">Pure Raw Camera URL (OBS / Virtual Cam): <strong id="obsUrl"></strong></div>
          </div>
          <div class="grid">
            <div class="card">
              <div class="feed-wrap">
                <img id="liveFeed" src="/video" alt="Shooter Live Camera Feed" crossorigin="anonymous" />
                <canvas id="recCanvas"></canvas>
              </div>
              <div class="hud-row" id="telemetryRow">
                <span class="pill">Connecting...</span>
              </div>
              <div class="btn-row">
                <button class="rec" id="laptopRecBtn" onclick="toggleLaptopRecord()">Record Direct to Laptop</button>
                <button class="primary" onclick="sendCmd('toggle_record')">Phone 4K Rec Start/Stop</button>
                <button onclick="sendCmd('snap_photo')">Snap Photo</button>
                <button onclick="sendCmd('next_lut')">Cycle LUT</button>
                <button onclick="sendCmd('toggle_ai_blur')">AI Bokeh Blur</button>
                <button onclick="sendCmd('toggle_torch')">Torch</button>
                <a href="/shooter-pc-cam.py" download="shooter-pc-cam.py"><button type="button">Download PC Virtual Cam (.py)</button></a>
              </div>
              <p class="sub" id="laptopStatus">To make Zoom/Teams/Discord recognize Shooter as a real PC camera: open OBS Media Source with the /video URL &amp; start OBS Virtual Camera, OR run the downloaded shooter-pc-cam.py bridge.</p>
            </div>
            <div class="card">
              <div style="display:flex;justify-content:space-between;align-items:center;">
                <strong>Phone Clip Vault (Save to Laptop)</strong>
                <button onclick="loadClips()" style="padding:5px 10px;font-size:11px;">Refresh</button>
              </div>
              <div class="clips-list" id="clipsList">Loading clips...</div>
            </div>
          </div>
          <script>
            document.getElementById('obsUrl').textContent = location.origin + '/video';
            let mediaRecorder = null;
            let recordedChunks = [];
            let drawTimer = null;

            async function sendCmd(action) {
              await fetch('/api/command?action=' + encodeURIComponent(action), { method: 'POST' });
              setTimeout(refreshStatus, 250);
              setTimeout(loadClips, 900);
            }

            async function refreshStatus() {
              try {
                const res = await fetch('/api/status');
                const s = await res.json();
                document.getElementById('telemetryRow').innerHTML =
                  '<span class="pill">' + s.mode + ' · ' + s.resolution + ' ' + s.fps + 'fps</span>' +
                  '<span class="pill">ISO ' + s.iso + '</span>' +
                  '<span class="pill">SS ' + s.shutter + '</span>' +
                  '<span class="pill">' + s.kelvin + 'K</span>' +
                  '<span class="pill">LUT: ' + s.lut + '</span>' +
                  '<span class="pill">' + s.bitrate + '</span>' +
                  '<span class="pill">BAT ' + s.battery + '% · ' + s.storageGb + 'GB</span>' +
                  (s.isRecording ? '<span class="pill" style="border-color:#ff2d20;color:#ff2d20;">● PHONE REC</span>' : '');
              } catch (e) {}
            }

            async function loadClips() {
              try {
                const res = await fetch('/api/clips');
                const list = await res.json();
                const el = document.getElementById('clipsList');
                if (!list.length) {
                  el.innerHTML = '<div class="sub">No clips saved yet. Hit Phone 4K Rec or Snap Photo.</div>';
                  return;
                }
                el.innerHTML = list.map(c =>
                  '<div class="clip"><div><div><strong>' + c.name + '</strong></div><div class="sub">' +
                  (c.isVideo ? 'VIDEO' : (c.isRaw ? 'DNG RAW' : 'PHOTO')) + ' · ' + c.res + ' · ' + c.sizeMb + ' MB</div></div>' +
                  '<a href="/clips/' + c.id + '" download="' + c.name + '">Save to Laptop ↓</a></div>'
                ).join('');
              } catch (e) {}
            }

            function toggleLaptopRecord() {
              const btn = document.getElementById('laptopRecBtn');
              const statusEl = document.getElementById('laptopStatus');
              if (mediaRecorder && mediaRecorder.state === 'recording') {
                mediaRecorder.stop();
                clearInterval(drawTimer);
                btn.textContent = 'Record Direct to Laptop';
                statusEl.textContent = 'Saving laptop capture to Downloads...';
                return;
              }
              const img = document.getElementById('liveFeed');
              const canvas = document.getElementById('recCanvas');
              canvas.width = img.naturalWidth || 1280;
              canvas.height = img.naturalHeight || 720;
              const ctx = canvas.getContext('2d');
              drawTimer = setInterval(() => {
                if (img.naturalWidth > 0) {
                  if (canvas.width !== img.naturalWidth) canvas.width = img.naturalWidth;
                  if (canvas.height !== img.naturalHeight) canvas.height = img.naturalHeight;
                  ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
                }
              }, 33);
              const stream = canvas.captureStream(30);
              recordedChunks = [];
              mediaRecorder = new MediaRecorder(stream, { mimeType: 'video/webm' });
              mediaRecorder.ondataavailable = (e) => { if (e.data.size > 0) recordedChunks.push(e.data); };
              mediaRecorder.onstop = () => {
                const blob = new Blob(recordedChunks, { type: 'video/webm' });
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = 'Shooter_Laptop_' + new Date().toISOString().replace(/[:.]/g, '-') + '.webm';
                a.click();
                statusEl.textContent = 'Saved capture directly to your laptop Downloads.';
              };
              mediaRecorder.start(500);
              btn.textContent = '■ Stop & Save to Laptop';
              statusEl.textContent = 'Recording live Shooter DSLR stream directly to laptop memory...';
            }

            setInterval(refreshStatus, 1000);
            refreshStatus();
            loadClips();
          </script>
        </body>
        </html>
    """.trimIndent()
}

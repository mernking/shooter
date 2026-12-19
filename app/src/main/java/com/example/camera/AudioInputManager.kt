package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

class AudioInputManager(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _inputDevices = MutableStateFlow<List<AudioInputDeviceOption>>(emptyList())
    val inputDevices: StateFlow<List<AudioInputDeviceOption>> = _inputDevices.asStateFlow()

    private var monitorJob: Job? = null
    private var activeRecord: AudioRecord? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }
    }

    init {
        refreshDevices()
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        }
    }

    fun refreshDevices() {
        val auto = AudioInputDeviceOption(
            id = null,
            name = "Auto System Mic",
            typeLabel = "DEFAULT",
        )
        val rawInputs = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        val mapped = rawInputs
            .filter { info ->
                info.type != AudioDeviceInfo.TYPE_TELEPHONY &&
                    info.type != AudioDeviceInfo.TYPE_REMOTE_SUBMIX
            }
            .distinctBy { it.id }
            .map { info ->
                val typeLabel = when (info.type) {
                    AudioDeviceInfo.TYPE_USB_DEVICE,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB-C"
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLUETOOTH"
                    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "WIRED"
                    AudioDeviceInfo.TYPE_BUILTIN_MIC -> "BUILT-IN"
                    else -> "EXT MIC"
                }
                val friendlyName = info.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: when (typeLabel) {
                        "USB-C" -> "USB-C External Mic"
                        "BLUETOOTH" -> "Bluetooth Mic"
                        "WIRED" -> "Wired Headset Mic"
                        "BUILT-IN" -> "Phone Mic (${info.id})"
                        else -> "Microphone ${info.id}"
                    }
                AudioInputDeviceOption(
                    id = info.id,
                    name = "$friendlyName · $typeLabel",
                    typeLabel = typeLabel,
                )
            }

        _inputDevices.value = listOf(auto) + mapped
    }

    fun findDeviceInfo(deviceId: Int?): AudioDeviceInfo? {
        if (deviceId == null) return null
        return runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.firstOrNull { it.id == deviceId }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    fun applyPreferredRouting(deviceId: Int?) {
        val am = audioManager ?: return
        val target = findDeviceInfo(deviceId)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (target == null) {
                    am.clearCommunicationDevice()
                } else {
                    val commMatch = am.availableCommunicationDevices.firstOrNull {
                        it.type == target.type || it.id == target.id
                    }
                    if (commMatch != null) {
                        am.setCommunicationDevice(commMatch)
                    } else {
                        am.clearCommunicationDevice()
                    }
                }
            } else {
                if (target != null && target.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                    am.startBluetoothSco()
                    am.isBluetoothScoOn = true
                } else if (am.isBluetoothScoOn) {
                    am.stopBluetoothSco()
                    am.isBluetoothScoOn = false
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startLiveVuMonitor(
        hasAudioPermission: Boolean,
        audioCaptureEnabled: Boolean,
        selectedDeviceId: Int?,
        onLevels: (Float, Float) -> Unit,
    ) {
        stopLiveVuMonitor()
        if (!hasAudioPermission || !audioCaptureEnabled) {
            onLevels(0.02f, 0.02f)
            return
        }

        monitorJob = scope.launch {
            val sampleRate = 44100
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(2048)

            val record = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.CAMCORDER,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                )
            }.getOrNull() ?: return@launch

            activeRecord = record
            findDeviceInfo(selectedDeviceId)?.let { dev ->
                runCatching { record.setPreferredDevice(dev) }
            }

            runCatching {
                if (record.state == AudioRecord.STATE_INITIALIZED) {
                    record.startRecording()
                    val buf = ShortArray(minBuf / 2)
                    while (isActive) {
                        val read = record.read(buf, 0, buf.size)
                        if (read > 0) {
                            var sumSq = 0.0
                            for (i in 0 until read) {
                                val v = buf[i] / 32768.0
                                sumSq += v * v
                            }
                            val rms = sqrt(sumSq / read).toFloat()
                            val normalized = (rms * 3.8f).coerceIn(0.04f, 1.0f)
                            onLevels(normalized, (normalized * 0.92f).coerceIn(0.04f, 1.0f))
                        }
                    }
                }
            }
            runCatching {
                record.stop()
                record.release()
            }
            if (activeRecord === record) activeRecord = null
        }
    }

    fun stopLiveVuMonitor() {
        monitorJob?.cancel()
        monitorJob = null
        val rec = activeRecord
        activeRecord = null
        if (rec != null) {
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
                rec.release()
            }
        }
    }

    fun release() {
        stopLiveVuMonitor()
        runCatching {
            audioManager?.unregisterAudioDeviceCallback(deviceCallback)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager?.clearCommunicationDevice()
            }
        }
    }
}

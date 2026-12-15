package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.ShooterViewModel
import com.example.ui.components.ShooterBrandBadge
import com.example.ui.theme.ChassisSurface
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.DialElevated
import com.example.ui.theme.DialSurface
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.LevelGreen
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PeakingCyan
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TallyOrange
import com.example.ui.theme.TitaniumWhite

@Composable
fun WebcamStudioScreen(
    viewModel: ShooterViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val status by viewModel.webcamStatus.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("webcam_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TitaniumWhite,
                        )
                    }
                    Text(
                        text = "PC WEBCAM & BRIDGE",
                        style = MaterialTheme.typography.titleLarge,
                        color = TitaniumWhite,
                    )
                }
                ShooterBrandBadge(compact = true)
            }

            // Server Control Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ChassisSurface)
                    .border(
                        1.dp,
                        if (status.isRunning) LevelGreen.copy(alpha = 0.7f) else HairlineStroke,
                        RoundedCornerShape(18.dp),
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (status.isRunning) LevelGreen else SlateSilver),
                    )
                    Column {
                        Text(
                            text = if (status.isRunning) "RAW CAMERA STREAM LIVE" else "PC WEBCAM SERVER IDLE",
                            style = MaterialTheme.typography.titleMedium,
                            color = TitaniumWhite,
                        )
                        Text(
                            text = if (status.isRunning) {
                                "Streaming ${status.streamResolution} pure video + LUT + AI Blur"
                            } else {
                                "Start server so PC virtual camera / OBS / USB recognizes Shooter"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateSilver,
                        )
                    }
                }

                Button(
                    onClick = viewModel::toggleWebcamServer,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (status.isRunning) CinemaRed else TallyOrange,
                        contentColor = TitaniumWhite,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("toggle_webcam_server_button"),
                ) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (status.isRunning) "Stop PC Webcam Link" else "Start PC Webcam Link",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatBox(label = "CLIENTS", value = "${status.connectedClients}", modifier = Modifier.weight(1f))
                    StatBox(label = "FRAMES", value = "${status.framesStreamed}", modifier = Modifier.weight(1f))
                    StatBox(label = "RES", value = status.streamResolution, modifier = Modifier.weight(1f))
                }
            }

            // Connection Endpoints Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ChassisSurface)
                    .border(1.dp, HairlineStroke, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "PURE CAMERA ENDPOINTS (NO HTML)",
                    style = MaterialTheme.typography.labelLarge,
                    color = TitaniumWhite,
                )

                val urls = status.localUrls.ifEmpty { listOf("http://127.0.0.1:${status.port}") }
                urls.forEach { baseUrl ->
                    CopyableUrlRow(
                        title = "Pure Raw Camera Feed (OBS Media Source / Virtual Cam)",
                        url = "$baseUrl/video",
                        onCopy = { copyToClipboard(context, "$baseUrl/video") },
                    )
                    CopyableUrlRow(
                        title = "PC Virtual Camera Bridge Script (.py)",
                        url = "$baseUrl/shooter-pc-cam.py",
                        onCopy = { copyToClipboard(context, "$baseUrl/shooter-pc-cam.py") },
                    )
                    CopyableUrlRow(
                        title = "Browser Studio & Direct Clip Saver",
                        url = baseUrl,
                        onCopy = { copyToClipboard(context, baseUrl) },
                    )
                }
            }

            // Native PC Recognition Guides
            GuideStepCard(
                icon = Icons.Rounded.Videocam,
                title = "Make Zoom / Meet / Teams Recognize Shooter as a Real Camera",
                description = "A browser URL alone looks like a webpage to Windows/Mac. To appear as a system webcam device with all Shooter DSLR settings + AI Blur intact: (1) Open OBS Studio -> Add 'Media Source' -> uncheck Local File -> paste the /video URL -> click 'Start Virtual Camera', OR (2) Download & run shooter-pc-cam.py from the URL above.",
            )
            GuideStepCard(
                icon = Icons.Rounded.Usb,
                title = "Zero-Lag USB Cable Mode (adb + Android 14 UVC)",
                description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    "For plug-and-play USB hardware mode without Shooter UI, switch USB preference to 'Webcam'. To keep all Shooter LUTs, Manual ISO, and AI Blur active over USB, run: adb forward tcp:8080 tcp:8080 and open http://localhost:8080/video."
                } else {
                    "Plug in USB cable and run: adb forward tcp:8080 tcp:8080 on your PC, then point OBS or shooter-pc-cam.py to http://localhost:8080/video."
                },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Icon(Icons.Rounded.Computer, contentDescription = null, tint = PeakingCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Device / USB Settings", color = TitaniumWhite)
                }
            }
            GuideStepCard(
                icon = Icons.Rounded.Download,
                title = "Save 4K Clips Straight to Laptop",
                description = "Open the Browser Studio URL on your laptop to trigger 4K recordings on the phone and download finished MP4/JPG files directly into your laptop Downloads folder.",
            )
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(DialSurface)
            .border(1.dp, HairlineStroke, RoundedCornerShape(10.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
    }
}

@Composable
private fun CopyableUrlRow(
    title: String,
    url: String,
    onCopy: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DialSurface)
            .border(1.dp, HairlineStroke, RoundedCornerShape(12.dp))
            .clickable(onClick = onCopy)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
            Text(text = url, style = MaterialTheme.typography.labelMedium, color = PeakingCyan)
        }
        Icon(
            imageVector = Icons.Rounded.ContentCopy,
            contentDescription = "Copy URL",
            tint = TitaniumWhite,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun GuideStepCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ChassisSurface)
            .border(1.dp, HairlineStroke, RoundedCornerShape(14.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(DialElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = TallyOrange, modifier = Modifier.size(18.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TitaniumWhite)
            Text(text = description, style = MaterialTheme.typography.bodyMedium, color = SlateSilver)
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("Shooter Webcam URL", text))
    Toast.makeText(context, "Copied $text", Toast.LENGTH_SHORT).show()
}

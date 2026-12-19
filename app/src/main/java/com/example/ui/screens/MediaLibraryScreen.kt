package com.example.ui.screens

import android.content.Intent
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.R
import com.example.camera.CapturedMediaItem
import com.example.camera.ShooterViewModel
import com.example.camera.formatTimecode
import com.example.ui.theme.ChassisSurface
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.DialSurface
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.HudScrim
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TallyOrange
import com.example.ui.theme.TitaniumWhite
import java.io.File

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    VIDEO("Cinema Video"),
    PHOTOS("Photos & RAW"),
}

@Composable
fun MediaLibraryScreen(
    viewModel: ShooterViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var selectedItem by remember { mutableStateOf<CapturedMediaItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshMediaLibrary()
    }

    val filtered = remember(uiState.mediaItems, filter) {
        when (filter) {
            LibraryFilter.ALL -> uiState.mediaItems
            LibraryFilter.VIDEO -> uiState.mediaItems.filter { it.isVideo }
            LibraryFilter.PHOTOS -> uiState.mediaItems.filter { !it.isVideo }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("library_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TitaniumWhite,
                    )
                }
                Column {
                    Text(
                        text = "SHOOTER VAULT",
                        style = MaterialTheme.typography.titleLarge,
                        color = TitaniumWhite,
                    )
                    Text(
                        text = "${uiState.mediaItems.size} captured items",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateSilver,
                    )
                }
            }
        }

        // Filter Chips (Image 2 orange album style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryFilter.entries.forEach { entry ->
                val active = entry == filter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) TallyOrange.copy(alpha = 0.22f) else DialSurface)
                        .border(1.dp, if (active) TallyOrange else HairlineStroke, RoundedCornerShape(999.dp))
                        .clickable { filter = entry }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) TallyOrange else SlateSilver,
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = SlateSilver,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = "No clips or photos yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TitaniumWhite,
                    )
                    Text(
                        text = "Record 4K cinema clips, 16:9 YouTube portrait shots, or graded photos to inspect and transfer to your laptop.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateSilver,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(filtered, key = { it.id }) { item ->
                    MediaGridCard(
                        item = item,
                        onClick = { selectedItem = item },
                    )
                }
            }
        }
    }

    selectedItem?.let { item ->
        Dialog(
            onDismissRequest = { selectedItem = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = item.displayName, style = MaterialTheme.typography.titleMedium, color = TitaniumWhite)
                            Text(
                                text = "${item.resolutionLabel} · ${String.format("%.1f MB", item.sizeBytes / (1024.0 * 1024.0))}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateSilver,
                            )
                        }
                        IconButton(onClick = { selectedItem = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = TitaniumWhite)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ChassisSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.isVideo) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        val controller = MediaController(ctx)
                                        controller.setAnchorView(this)
                                        setMediaController(controller)
                                        setVideoURI(item.uri)
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = true
                                            start()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            AsyncImage(
                                model = item.uri,
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (item.isVideo && !item.displayName.contains("_PORTRAIT", ignoreCase = true)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vault_portrait_blur_button")
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(TallyOrange.copy(alpha = 0.22f))
                                    .border(1.dp, TallyOrange, RoundedCornerShape(12.dp))
                                    .clickable {
                                        viewModel.startPortraitVideoProcessing(
                                            sourceUri = item.uri,
                                            sourceClipName = item.displayName,
                                        )
                                        selectedItem = null
                                        onBack()
                                    }
                                    .padding(vertical = 14.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Portrait Blur", style = MaterialTheme.typography.labelLarge, color = TallyOrange)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DialSurface)
                                .border(1.dp, HairlineStroke, RoundedCornerShape(12.dp))
                                .clickable {
                                    val shareUri = if (item.localFilePath != null) {
                                        FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            File(item.localFilePath),
                                        )
                                    } else {
                                        item.uri
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = item.mimeType
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Export ${item.displayName}"))
                                }
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = TitaniumWhite, modifier = Modifier.size(18.dp))
                                Text("Export", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(CinemaRed.copy(alpha = 0.2f))
                                .border(1.dp, CinemaRed, RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.deleteMediaItem(item)
                                    selectedItem = null
                                }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete item", tint = CinemaRed, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaGridCard(
    item: CapturedMediaItem,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val imageModel = remember(item.uri, item.isVideo) {
        ImageRequest.Builder(context)
            .data(item.uri)
            .apply {
                if (item.isVideo) {
                    videoFrameMillis(500L)
                }
            }
            .build()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(ChassisSurface)
            .border(1.dp, HairlineStroke, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = imageModel,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(HudScrim)
                    .border(1.dp, TitaniumWhite.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = TitaniumWhite)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(HudScrim)
                .padding(8.dp),
        ) {
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = TitaniumWhite,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = item.resolutionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TallyOrange,
                )
                Text(
                    text = if (item.isVideo && item.durationMs > 0) {
                        formatTimecode(item.durationMs)
                    } else {
                        String.format("%.1fM", item.sizeBytes / (1024.0 * 1024.0))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateSilver,
                )
            }
        }
    }
}

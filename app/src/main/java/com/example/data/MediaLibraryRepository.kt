package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.camera.video.FileDescriptorOutputOptions
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.OutputOptions
import androidx.documentfile.provider.DocumentFile
import com.example.camera.CapturedMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VideoOutputTarget(
    val outputOptions: OutputOptions,
    val parcelFileDescriptor: ParcelFileDescriptor? = null,
    val outputUriHint: Uri? = null,
)

class MediaLibraryRepository(private val context: Context) {

    private val timestampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun createVideoClipName(): String = "SHOOTER_${timestampFormat.format(Date())}"

    fun createVideoOutputTarget(
        clipName: String,
        customStorageTreeUri: String? = null,
    ): VideoOutputTarget {
        // If user selected a custom SAF storage folder (SD card, Downloads, custom directory)
        if (!customStorageTreeUri.isNullOrBlank()) {
            val safTarget = runCatching {
                val treeUri = Uri.parse(customStorageTreeUri)
                val dir = DocumentFile.fromTreeUri(context, treeUri)
                if (dir != null && dir.canWrite()) {
                    val fileDoc = dir.createFile("video/mp4", "$clipName.mp4")
                    val targetUri = fileDoc?.uri
                    val pfd = if (targetUri != null) {
                        context.contentResolver.openFileDescriptor(targetUri, "w")
                    } else {
                        null
                    }
                    if (pfd != null) {
                        VideoOutputTarget(
                            outputOptions = FileDescriptorOutputOptions.Builder(pfd).build(),
                            parcelFileDescriptor = pfd,
                            outputUriHint = targetUri,
                        )
                    } else {
                        null
                    }
                } else {
                    null
                }
            }.getOrNull()
            if (safTarget != null) return safTarget
        }

        // Default MediaStore Movies/Shooter (API 29+) or app Movies/Shooter
        val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$clipName.mp4")
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Shooter")
            }
            MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            )
                .setContentValues(values)
                .build()
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Shooter").apply {
                mkdirs()
            }
            FileOutputOptions.Builder(File(dir, "$clipName.mp4")).build()
        }
        return VideoOutputTarget(outputOptions = options)
    }

    fun saveJpegBytesToGallery(
        bytes: ByteArray,
        fileName: String,
        customStorageTreeUri: String? = null,
    ): Uri? {
        if (!customStorageTreeUri.isNullOrBlank()) {
            val safSaved = runCatching {
                val dir = DocumentFile.fromTreeUri(context, Uri.parse(customStorageTreeUri))
                if (dir != null && dir.canWrite()) {
                    val doc = dir.createFile("image/jpeg", "$fileName.jpg")
                    val uri = doc?.uri
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(bytes)
                        }
                        return uri
                    }
                }
                null
            }.getOrNull()
            if (safSaved != null) return safSaved
        }

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.jpg")
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Shooter")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                }
                uri
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Shooter").apply {
                    mkdirs()
                }
                val file = File(dir, "$fileName.jpg")
                file.writeBytes(bytes)
                Uri.fromFile(file)
            }
        }.getOrNull()
    }

    fun saveMp4FileToGallery(
        sourceFile: File,
        fileName: String,
        customStorageTreeUri: String? = null,
    ): Uri? {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return null

        if (!customStorageTreeUri.isNullOrBlank()) {
            val safSaved = runCatching {
                val dir = DocumentFile.fromTreeUri(context, Uri.parse(customStorageTreeUri))
                if (dir != null && dir.canWrite()) {
                    val doc = dir.createFile("video/mp4", "$fileName.mp4")
                    val uri = doc?.uri
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            sourceFile.inputStream().use { input -> input.copyTo(out) }
                        }
                        return uri
                    }
                }
                null
            }.getOrNull()
            if (safSaved != null) return safSaved
        }

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.mp4")
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Shooter")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, doneValues, null, null)
                uri
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Shooter").apply {
                    mkdirs()
                }
                val dest = File(dir, "$fileName.mp4")
                sourceFile.copyTo(dest, overwrite = true)
                Uri.fromFile(dest)
            }
        }.getOrNull()
    }

    fun createRawFile(fileName: String): File {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "ShooterRaw").apply {
            mkdirs()
        }
        return File(dir, "$fileName.dng")
    }

    suspend fun loadCapturedMedia(customStorageTreeUri: String? = null): List<CapturedMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<CapturedMediaItem>()
        val resolver = context.contentResolver

        // 1. Custom SAF folder items (if configured)
        if (!customStorageTreeUri.isNullOrBlank()) {
            runCatching {
                val root = DocumentFile.fromTreeUri(context, Uri.parse(customStorageTreeUri))
                root?.listFiles()?.forEachIndexed { idx, doc ->
                    val name = doc.name ?: return@forEachIndexed
                    if (!doc.isFile) return@forEachIndexed
                    val mime = doc.type ?: ""
                    val isVideo = mime.startsWith("video/") || name.endsWith(".mp4", ignoreCase = true)
                    val isImage = mime.startsWith("image/") || name.endsWith(".jpg", ignoreCase = true) || name.endsWith(".jpeg", ignoreCase = true)
                    if (!isVideo && !isImage) return@forEachIndexed

                    var durationMs = 0L
                    var resLabel = if (isVideo) "MP4" else "JPG"
                    if (isVideo) {
                        runCatching {
                            val retriever = MediaMetadataRetriever()
                            retriever.setDataSource(context, doc.uri)
                            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            val vw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                            val vh = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                            if (vw > 0 && vh > 0) resLabel = "${vw}x$vh"
                            retriever.release()
                        }
                    }

                    items.add(
                        CapturedMediaItem(
                            id = 50_000_000L + doc.uri.toString().hashCode().toLong() + idx,
                            uri = doc.uri,
                            displayName = name,
                            isVideo = isVideo,
                            isRaw = false,
                            mimeType = if (isVideo) "video/mp4" else "image/jpeg",
                            sizeBytes = doc.length(),
                            durationMs = durationMs,
                            dateAddedSec = doc.lastModified() / 1000L,
                            resolutionLabel = resLabel,
                        )
                    )
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val videoProjection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.RELATIVE_PATH,
            )
            runCatching {
                resolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    videoProjection,
                    "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?",
                    arrayOf("%Shooter%"),
                    "${MediaStore.Video.Media.DATE_ADDED} DESC",
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val durIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                    val wIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                    val hIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                        val w = cursor.getInt(wIdx)
                        val h = cursor.getInt(hIdx)
                        items.add(
                            CapturedMediaItem(
                                id = id,
                                uri = uri,
                                displayName = cursor.getString(nameIdx) ?: "Clip_$id.mp4",
                                isVideo = true,
                                isRaw = false,
                                mimeType = cursor.getString(mimeIdx) ?: "video/mp4",
                                sizeBytes = cursor.getLong(sizeIdx),
                                durationMs = cursor.getLong(durIdx),
                                dateAddedSec = cursor.getLong(dateIdx),
                                resolutionLabel = if (w > 0 && h > 0) "${w}x$h" else "MP4",
                            )
                        )
                    }
                }
            }

            val imageProjection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                MediaStore.Images.Media.RELATIVE_PATH,
            )
            runCatching {
                resolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    imageProjection,
                    "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?",
                    arrayOf("%Shooter%"),
                    "${MediaStore.Images.Media.DATE_ADDED} DESC",
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                    val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                    val wIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                    val hIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                        val w = cursor.getInt(wIdx)
                        val h = cursor.getInt(hIdx)
                        items.add(
                            CapturedMediaItem(
                                id = 10_000_000L + id,
                                uri = uri,
                                displayName = cursor.getString(nameIdx) ?: "IMG_$id.jpg",
                                isVideo = false,
                                isRaw = false,
                                mimeType = cursor.getString(mimeIdx) ?: "image/jpeg",
                                sizeBytes = cursor.getLong(sizeIdx),
                                durationMs = 0L,
                                dateAddedSec = cursor.getLong(dateIdx),
                                resolutionLabel = if (w > 0 && h > 0) "${w}x$h" else "JPG",
                            )
                        )
                    }
                }
            }
        } else {
            val movieDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Shooter")
            movieDir.listFiles()?.filter { it.extension.equals("mp4", true) }?.forEachIndexed { idx, file ->
                items.add(
                    CapturedMediaItem(
                        id = 1_000_000L + idx,
                        uri = Uri.fromFile(file),
                        displayName = file.name,
                        isVideo = true,
                        isRaw = false,
                        mimeType = "video/mp4",
                        sizeBytes = file.length(),
                        durationMs = 0L,
                        dateAddedSec = file.lastModified() / 1000L,
                        resolutionLabel = "MP4",
                        localFilePath = file.absolutePath,
                    )
                )
            }
            val picDir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Shooter")
            picDir.listFiles()?.filter { it.extension.equals("jpg", true) }?.forEachIndexed { idx, file ->
                items.add(
                    CapturedMediaItem(
                        id = 2_000_000L + idx,
                        uri = Uri.fromFile(file),
                        displayName = file.name,
                        isVideo = false,
                        isRaw = false,
                        mimeType = "image/jpeg",
                        sizeBytes = file.length(),
                        durationMs = 0L,
                        dateAddedSec = file.lastModified() / 1000L,
                        resolutionLabel = "JPG",
                        localFilePath = file.absolutePath,
                    )
                )
            }
        }

        val rawDir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "ShooterRaw")
        rawDir.listFiles()?.filter { it.extension.equals("dng", true) }?.forEachIndexed { idx, file ->
            items.add(
                CapturedMediaItem(
                    id = 30_000_000L + idx,
                    uri = Uri.fromFile(file),
                    displayName = file.name,
                    isVideo = false,
                    isRaw = true,
                    mimeType = "image/x-adobe-dng",
                    sizeBytes = file.length(),
                    durationMs = 0L,
                    dateAddedSec = file.lastModified() / 1000L,
                    resolutionLabel = "DNG RAW",
                    localFilePath = file.absolutePath,
                )
            )
        }

        items.distinctBy { it.displayName to it.sizeBytes }.sortedByDescending { it.dateAddedSec }
    }

    fun openStreamForItem(item: CapturedMediaItem): InputStream? {
        return runCatching {
            if (item.localFilePath != null) {
                File(item.localFilePath).inputStream()
            } else {
                context.contentResolver.openInputStream(item.uri)
            }
        }.getOrNull()
    }

    suspend fun deleteItem(item: CapturedMediaItem): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            when {
                item.localFilePath != null -> File(item.localFilePath).delete()
                item.uri.toString().contains("/tree/") -> {
                    DocumentFile.fromSingleUri(context, item.uri)?.delete() ?: false
                }
                else -> context.contentResolver.delete(item.uri, null, null) > 0
            }
        }.getOrDefault(false)
    }
}

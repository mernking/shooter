package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.OutputOptions
import com.example.camera.CapturedMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaLibraryRepository(private val context: Context) {

    private val timestampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun createVideoClipName(): String = "SHOOTER_${timestampFormat.format(Date())}"

    fun createVideoOutputOptions(clipName: String): OutputOptions {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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
    }

    fun saveJpegBytesToGallery(bytes: ByteArray, fileName: String): Uri? {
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

    fun createRawFile(fileName: String): File {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "ShooterRaw").apply {
            mkdirs()
        }
        return File(dir, "$fileName.dng")
    }

    suspend fun loadCapturedMedia(): List<CapturedMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<CapturedMediaItem>()
        val resolver = context.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Videos owned/created by Shooter in Movies/Shooter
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

            // Photos in Pictures/Shooter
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

        // Also include DNG RAW captures stored in ShooterRaw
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

        items.sortedByDescending { it.dateAddedSec }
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
            if (item.localFilePath != null) {
                File(item.localFilePath).delete()
            } else {
                context.contentResolver.delete(item.uri, null, null) > 0
            }
        }.getOrDefault(false)
    }
}

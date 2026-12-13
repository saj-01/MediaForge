package com.mediaforge.app.converter

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class SavedMediaResult(
    val uri: Uri?,
    val displayPath: String,
    val mimeType: String,
    val sizeBytes: Long
)

object MediaStoreSaver {

    fun saveToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        extension: String,
        isAudioOnly: Boolean
    ): SavedMediaResult {
        val sourceSizeBytes = sourceFile.length()
        val mimeType = mimeTypeForExtension(extension, isAudioOnly)
        val broadMimeType = if (isAudioOnly) "audio/*" else "video/*"
        val relativeFolder = if (isAudioOnly) {
            "${Environment.DIRECTORY_MUSIC}/MediaForge"
        } else {
            "${Environment.DIRECTORY_MOVIES}/MediaForge"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collectionUri = if (isAudioOnly) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeFolder)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val itemUri = resolver.insert(collectionUri, values)
                ?: throw IOException("Failed to create MediaStore entry for $displayName")

            try {
                resolver.openOutputStream(itemUri)?.use { outputStream ->
                    sourceFile.inputStream().use { inputStream ->
                        inputStream.copyTo(outputStream)
                    }
                } ?: throw IOException("Failed to open MediaStore output stream")

                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(itemUri, publishValues, null, null)
                return SavedMediaResult(
                    uri = itemUri,
                    displayPath = "$relativeFolder/$displayName",
                    mimeType = broadMimeType,
                    sizeBytes = sourceSizeBytes
                )
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
        } else {
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (isAudioOnly) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            )
            val targetDir = File(baseDir, "MediaForge").apply { mkdirs() }
            val targetFile = uniqueTargetFile(targetDir, displayName)
            sourceFile.inputStream().use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            var scannedUri: Uri? = null
            val latch = CountDownLatch(1)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(mimeType)
            ) { _, uri ->
                scannedUri = uri
                latch.countDown()
            }
            latch.await(3, TimeUnit.SECONDS)
            return SavedMediaResult(
                uri = scannedUri,
                displayPath = "$relativeFolder/${targetFile.name}",
                mimeType = broadMimeType,
                sizeBytes = sourceSizeBytes
            )
        }
    }

    private fun uniqueTargetFile(directory: File, displayName: String): File {
        var candidate = File(directory, displayName)
        if (!candidate.exists()) return candidate
        val dotIndex = displayName.lastIndexOf('.')
        val stem = if (dotIndex > 0) displayName.substring(0, dotIndex) else displayName
        val suffix = if (dotIndex > 0) displayName.substring(dotIndex) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(directory, "${stem}_$counter$suffix")
            counter++
        }
        return candidate
    }

    private fun mimeTypeForExtension(extension: String, isAudioOnly: Boolean): String {
        return when (extension.lowercase()) {
            "mkv" -> "video/x-matroska"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "ts" -> "video/mp2t"
            "opus" -> "audio/opus"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            "mka" -> "audio/x-matroska"
            else -> if (isAudioOnly) "audio/*" else "video/*"
        }
    }
}

package com.mediaforge.app.converter

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

object MediaStoreSaver {

    fun saveToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        extension: String,
        isAudioOnly: Boolean
    ): String {
        val mimeType = mimeTypeForExtension(extension, isAudioOnly)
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
                return "$relativeFolder/$displayName"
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
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(mimeType),
                null
            )
            return "$relativeFolder/${targetFile.name}"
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
            "opus" -> "audio/opus"
            "m4a" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "ogg" -> "audio/ogg"
            "mka" -> "audio/x-matroska"
            else -> if (isAudioOnly) "audio/*" else "video/*"
        }
    }
}

package com.mediaforge.app.inspect

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.MediaInformation
import com.arthenica.ffmpegkit.StreamInformation
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MediaInspectorViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MediaInspectUiState())
    val uiState: StateFlow<MediaInspectUiState> = _uiState.asStateFlow()

    fun inspectUri(uri: Uri) {
        val app = getApplication<Application>()
        _uiState.value = MediaInspectUiState(isLoading = true)

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    runCatching {
                        app.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    val (fileName, sizeBytes) = readNameAndSize(uri)

                    // Always generate a fresh SAF parameter for FFprobe.
                    val safParam = FFmpegKitConfig.getSafParameterForRead(app, uri)
                    val session = FFprobeKit.getMediaInformation(safParam)
                    val info = session.mediaInformation
                        ?: error(
                            session.allLogsAsString
                                ?.lineSequence()
                                ?.lastOrNull { it.isNotBlank() }
                                ?: "Unable to read media information."
                        )

                    buildReport(uri, fileName, sizeBytes, info)
                }
            }

            _uiState.value = result.fold(
                onSuccess = { report -> MediaInspectUiState(report = report) },
                onFailure = { err ->
                    MediaInspectUiState(
                        errorMessage = err.localizedMessage ?: "Failed to inspect file."
                    )
                }
            )
        }
    }

    private fun readNameAndSize(uri: Uri): Pair<String, Long> {
        val resolver = getApplication<Application>().contentResolver
        var displayName = "media_file"
        var sizeBytes = 0L

        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    displayName = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    sizeBytes = cursor.getLong(sizeIndex)
                }
            }
        }
        return displayName to sizeBytes
    }

    private fun buildReport(
        uri: Uri,
        fileName: String,
        cursorSizeBytes: Long,
        info: MediaInformation
    ): InspectedMediaReport {
        val extension = fileName.substringAfterLast('.', "").uppercase(Locale.US)
        val infoSize = info.size?.toLongOrNull() ?: 0L
        val resolvedSize = if (cursorSizeBytes > 0L) cursorSizeBytes else infoSize

        val containerFormat = info.longFormat?.takeIf { it.isNotBlank() }
            ?: info.format?.uppercase(Locale.US)
            ?: "Unknown"

        val durationSec = info.duration?.toDoubleOrNull()
        val durationFormatted = durationSec?.let(::formatDuration) ?: "Unknown"
        val bitrateFormatted = formatBitrate(info.bitrate) ?: "Unknown"

        val streams = info.streams.orEmpty()

        val videoStreams = streams
            .filter { it.type?.equals("video", ignoreCase = true) == true }
            .map { parseVideoStream(it) }

        val audioStreams = streams
            .filter { it.type?.equals("audio", ignoreCase = true) == true }
            .map { parseAudioStream(it) }

        val subtitleStreams = streams
            .filter { it.type?.equals("subtitle", ignoreCase = true) == true }
            .map { parseSubtitleStream(it) }

        return InspectedMediaReport(
            uri = uri,
            container = InspectedContainerInfo(
                fileName = fileName,
                extension = extension,
                format = containerFormat,
                sizeBytes = resolvedSize,
                durationFormatted = durationFormatted,
                bitrateFormatted = bitrateFormatted
            ),
            videoStreams = videoStreams,
            audioStreams = audioStreams,
            subtitleStreams = subtitleStreams
        )
    }

    private fun parseVideoStream(stream: StreamInformation): InspectedVideoStream {
        val codecShort = stream.codec?.uppercase(Locale.US) ?: "UNKNOWN"
        val codecLong = stream.codecLong?.takeIf { it.isNotBlank() }
        val codecDisplay = if (codecLong != null && !codecLong.equals(codecShort, ignoreCase = true)) {
            "$codecShort ($codecLong)"
        } else {
            codecShort
        }

        val width = stream.width
        val height = stream.height
        val dar = stream.displayAspectRatio?.takeIf { it.isNotBlank() && it != "0:1" }
        val resolution = if (width != null && height != null) {
            if (dar != null) "${width} × ${height} ($dar)" else "${width} × ${height}"
        } else {
            "Unknown"
        }

        val fps = formatFrameRate(stream.averageFrameRate)
            ?: formatFrameRate(stream.realFrameRate)
            ?: "Unknown"

        val pixFmt = stream.format ?: "Unknown"
        val rawBits = stream.getNumberProperty("bits_per_raw_sample")
            ?: stream.getStringProperty("bits_per_raw_sample")?.toLongOrNull()
        val bitDepth = when {
            rawBits != null && rawBits > 0 -> "${rawBits}-bit"
            pixFmt.contains("12") -> "12-bit"
            pixFmt.contains("10") || pixFmt.contains("p010", ignoreCase = true) -> "10-bit"
            pixFmt != "Unknown" -> "8-bit"
            else -> null
        }

        val colorTransfer = stream.getStringProperty("color_transfer").orEmpty().lowercase(Locale.US)
        val colorPrimaries = stream.getStringProperty("color_primaries").orEmpty().lowercase(Locale.US)
        val hdrTag = when {
            colorTransfer == "smpte2084" -> "HDR10 (PQ)"
            colorTransfer == "arib-std-b67" -> "HDR (HLG)"
            colorPrimaries == "bt2020" -> "BT.2020"
            else -> null
        }

        val pixelSummary = listOfNotNull(pixFmt, bitDepth, hdrTag).joinToString(" • ")

        return InspectedVideoStream(
            index = stream.index ?: 0L,
            codec = codecDisplay,
            resolution = resolution,
            frameRate = fps,
            pixelFormatAndDepth = pixelSummary,
            bitrate = formatBitrate(stream.bitrate)
        )
    }

    private fun parseAudioStream(stream: StreamInformation): InspectedAudioStream {
        val codecShort = stream.codec?.uppercase(Locale.US) ?: "UNKNOWN"
        val channelsCount = stream.getNumberProperty("channels")
        val layout = stream.channelLayout?.takeIf { it.isNotBlank() }
        val channelsFormatted = when {
            channelsCount == 1L -> "Mono (1ch)"
            channelsCount == 2L -> "Stereo (2ch)"
            channelsCount == 6L -> "5.1 (6ch)"
            channelsCount == 8L -> "7.1 (8ch)"
            channelsCount != null && layout != null -> "$layout (${channelsCount}ch)"
            channelsCount != null -> "${channelsCount}ch"
            layout != null -> layout
            else -> "Unknown"
        }

        val sampleRateHz = stream.sampleRate?.toDoubleOrNull()
        val sampleRateFormatted = if (sampleRateHz != null && sampleRateHz > 0.0) {
            val khz = sampleRateHz / 1000.0
            if (khz % 1.0 == 0.0) {
                String.format(Locale.US, "%.0f kHz", khz)
            } else {
                String.format(Locale.US, "%.1f kHz", khz)
            }
        } else {
            "Unknown"
        }

        val tags = stream.tags
        val language = tags?.optString("language")?.takeIf { it.isNotBlank() && it != "und" }
        val title = tags?.optString("title")?.takeIf { it.isNotBlank() }

        return InspectedAudioStream(
            index = stream.index ?: 0L,
            codec = codecShort,
            channels = channelsFormatted,
            sampleRate = sampleRateFormatted,
            bitrate = formatBitrate(stream.bitrate),
            language = language?.uppercase(Locale.US),
            title = title
        )
    }

    private fun parseSubtitleStream(stream: StreamInformation): InspectedSubtitleStream {
        val tags = stream.tags
        val language = tags?.optString("language")?.takeIf { it.isNotBlank() && it != "und" }
        val title = tags?.optString("title")?.takeIf { it.isNotBlank() }
        return InspectedSubtitleStream(
            index = stream.index ?: 0L,
            codec = stream.codec?.uppercase(Locale.US) ?: "UNKNOWN",
            language = language?.uppercase(Locale.US),
            title = title
        )
    }

    private fun formatFrameRate(rational: String?): String? {
        if (rational.isNullOrBlank()) return null
        val parts = rational.split('/')
        val fps = if (parts.size == 2) {
            val num = parts[0].toDoubleOrNull() ?: return null
            val den = parts[1].toDoubleOrNull() ?: return null
            if (den <= 0.0 || num <= 0.0) return null
            num / den
        } else {
            rational.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        }
        return if (fps % 1.0 < 0.01) {
            String.format(Locale.US, "%.0f fps", fps)
        } else {
            String.format(Locale.US, "%.2f fps", fps)
        }
    }

    private fun formatBitrate(rawBitrate: String?): String? {
        val bps = rawBitrate?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        return when {
            bps >= 1_000_000.0 -> String.format(Locale.US, "%.2f Mbps", bps / 1_000_000.0)
            bps >= 1_000.0 -> String.format(Locale.US, "%.0f kbps", bps / 1_000.0)
            else -> String.format(Locale.US, "%.0f bps", bps)
        }
    }

    private fun formatDuration(secondsTotal: Double): String {
        val total = secondsTotal.toLong().coerceAtLeast(0L)
        val hours = total / 3600L
        val minutes = (total % 3600L) / 60L
        val seconds = total % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}

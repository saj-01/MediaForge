package com.mediaforge.app.converter

import android.net.Uri

enum class PresetMode(val title: String, val subtitle: String) {
    REMUX_MKV("Remux to MKV", "Lossless"),
    HEVC("HEVC", "H.265"),
    H264("H.264", "Universal"),
    AV1("AV1", "Compact"),
    HARDWARE_FAST("Hardware Fast", "MediaCodec"),
    AUDIO_ONLY("Audio Only", "Extract")
}

enum class HevcSpeedPreset(val label: String, val flagValue: String) {
    FASTER("Faster", "faster"),
    MEDIUM("Medium", "medium"),
    SLOW("Slow", "slow")
}

enum class HardwareCodec(val label: String, val encoderName: String) {
    HEVC("HEVC (MediaCodec)", "hevc_mediacodec"),
    H264("H.264 (MediaCodec)", "h264_mediacodec")
}

enum class AudioOption(val label: String, val extension: String, val flags: String) {
    OPUS_128("Opus 128k", "opus", "-vn -c:a libopus -b:a 128k"),
    AAC_192("AAC 192k", "m4a", "-vn -c:a aac -b:a 192k"),
    COPY("Copy Original", "mka", "-vn -c:a copy")
}

data class SelectedMediaItem(
    val uri: Uri,
    val displayName: String,
    val baseName: String,
    val extension: String,
    val sizeBytes: Long,
    val durationMs: Long? = null,
    val audioCodec: String? = null
)

data class EncodeSettings(
    val presetMode: PresetMode = PresetMode.REMUX_MKV,
    val hevcCrf: Int = 24,
    val hevcSpeed: HevcSpeedPreset = HevcSpeedPreset.MEDIUM,
    val h264Crf: Int = 22,
    val av1Crf: Int = 30,
    val hardwareCodec: HardwareCodec = HardwareCodec.HEVC,
    val audioOption: AudioOption = AudioOption.OPUS_128,
    val editFlagsEnabled: Boolean = false,
    val customFlags: String = "",
    val customOutputExtension: String? = null,
    val activeTemplateName: String? = null
)

data class EncodeProgressState(
    val isRunning: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentFileName: String = "",
    val progressFraction: Float? = null,
    val percentText: String = "",
    val fpsText: String = "",
    val speedText: String = "",
    val elapsedText: String = "",
    val etaText: String = "",
    val currentSessionId: Long? = null
)

data class CompletionBannerState(
    val id: Long = System.nanoTime(),
    val isSuccess: Boolean,
    val title: String,
    val subtitle: String,
    val sizeComparisonText: String? = null,
    val elapsedText: String? = null,
    val outputUri: Uri? = null,
    val outputMimeType: String? = null,
    val errorLog: String? = null
)

data class PendingEncodeJob(
    val files: List<SelectedMediaItem>,
    val settings: EncodeSettings,
    val activeFlags: String
)

data class EncodeJobSnapshot(
    val progress: EncodeProgressState = EncodeProgressState(),
    val completionBanner: CompletionBannerState? = null
)

data class LogLine(
    val id: Long,
    val text: String
)

data class MediaConverterUiState(
    val selectedFiles: List<SelectedMediaItem> = emptyList(),
    val settings: EncodeSettings = EncodeSettings(),
    val av1Encoder: String = "libsvtav1",
    val isCommandExpanded: Boolean = false,
    val isConsoleExpanded: Boolean = false,
    val generatedFlags: String = "-c copy",
    val commandPreview: String = "",
    val progress: EncodeProgressState = EncodeProgressState(),
    val completionBanner: CompletionBannerState? = null,
    val consoleLogs: List<LogLine> = emptyList()
)

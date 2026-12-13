package com.mediaforge.app.converter

import com.arthenica.ffmpegkit.FFmpegKitConfig

object FfmpegCommandBuilder {

    private val audioOnlyExtensions = setOf("opus", "m4a", "mp3", "flac", "ogg", "mka", "aac", "wav")

    fun buildFlags(settings: EncodeSettings, av1Encoder: String): String {
        return when (settings.presetMode) {
            PresetMode.REMUX_MKV -> "-c copy"
            PresetMode.HEVC -> {
                "-c:v libx265 -crf ${settings.hevcCrf} -preset ${settings.hevcSpeed.flagValue} -tag:v hvc1 -c:a aac -b:a 192k"
            }
            PresetMode.H264 -> {
                "-c:v libx264 -crf ${settings.h264Crf} -preset medium -pix_fmt yuv420p -c:a aac -b:a 192k"
            }
            PresetMode.AV1 -> {
                val speedArgs = if (av1Encoder == "libsvtav1") "-preset 8" else "-cpu-used 6 -row-mt 1"
                "-c:v $av1Encoder -crf ${settings.av1Crf} $speedArgs -c:a libopus -b:a 128k"
            }
            PresetMode.HARDWARE_FAST -> {
                "-c:v ${settings.hardwareCodec.encoderName} -b:v 6M -c:a aac -b:a 192k"
            }
            PresetMode.AUDIO_ONLY -> settings.audioOption.flags
        }
    }

    fun activeFlags(settings: EncodeSettings, av1Encoder: String): String {
        val generated = buildFlags(settings, av1Encoder)
        return if (settings.editFlagsEnabled && settings.customFlags.isNotBlank()) {
            settings.customFlags.trim()
        } else {
            generated
        }
    }

    fun outputExtension(settings: EncodeSettings, item: SelectedMediaItem?): String {
        val customExt = settings.customOutputExtension?.trim()?.removePrefix(".")?.lowercase()
        if (settings.editFlagsEnabled && !customExt.isNullOrBlank()) {
            return customExt
        }
        return when (settings.presetMode) {
            PresetMode.REMUX_MKV -> "mkv"
            PresetMode.HEVC -> "mp4"
            PresetMode.H264 -> "mp4"
            PresetMode.AV1 -> "mkv"
            PresetMode.HARDWARE_FAST -> "mp4"
            PresetMode.AUDIO_ONLY -> {
                if (settings.audioOption != AudioOption.COPY) {
                    settings.audioOption.extension
                } else {
                    when (item?.audioCodec?.lowercase()) {
                        "aac" -> "m4a"
                        "mp3" -> "mp3"
                        "opus" -> "opus"
                        "flac" -> "flac"
                        "vorbis" -> "ogg"
                        else -> "mka"
                    }
                }
            }
        }
    }

    fun isAudioDestination(settings: EncodeSettings, outputExtension: String, activeFlags: String): Boolean {
        if (outputExtension.lowercase() in audioOnlyExtensions) return true
        if (settings.editFlagsEnabled) {
            return activeFlags.contains("-vn") && outputExtension.lowercase() !in setOf("mkv", "mp4", "mov", "webm")
        }
        return settings.presetMode == PresetMode.AUDIO_ONLY
    }

    fun outputFileName(item: SelectedMediaItem, settings: EncodeSettings): String {
        val ext = outputExtension(settings, item)
        return "${item.baseName}_mediaforge.$ext"
    }

    fun buildPreviewCommand(
        item: SelectedMediaItem?,
        settings: EncodeSettings,
        av1Encoder: String
    ): String {
        val inputName = item?.displayName ?: "input.mp4"
        val outputName = if (item != null) {
            outputFileName(item, settings)
        } else {
            "output.${outputExtension(settings, null)}"
        }
        val flags = activeFlags(settings, av1Encoder)
        return "ffmpeg -y -i \"$inputName\" $flags \"$outputName\""
    }

    fun buildExecuteArguments(
        safInputPath: String,
        outputPath: String,
        flags: String
    ): Array<String> {
        val parsedFlags = FFmpegKitConfig.parseArguments(flags)
        return arrayOf("-y", "-i", safInputPath) + parsedFlags + arrayOf(outputPath)
    }
}

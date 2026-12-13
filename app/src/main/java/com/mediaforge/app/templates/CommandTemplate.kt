package com.mediaforge.app.templates

import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class CommandTemplate(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val outputExtension: String,
    val flags: String
)

object TemplateJsonCodec {

    fun defaultTemplates(): List<CommandTemplate> = listOf(
        CommandTemplate(
            id = "builtin_remux_mkv_all",
            title = "Remux MKV (Keep All Tracks)",
            description = "Copies all video, audio, and subtitle streams into MKV without re-encoding.",
            outputExtension = "mkv",
            flags = "-map 0 -c copy"
        ),
        CommandTemplate(
            id = "builtin_fix_ts_timestamps",
            title = "Fix Broken TS Timestamps",
            description = "Regenerates missing PTS timestamps when remuxing MPEG-TS captures.",
            outputExtension = "mkv",
            flags = "-fflags +genpts -c copy"
        ),
        CommandTemplate(
            id = "builtin_compact_720p",
            title = "Compact 720p Share",
            description = "Scales video to 720p H.264 with fast encoding for lightweight sharing.",
            outputExtension = "mp4",
            flags = "-vf scale=-2:720 -c:v libx264 -crf 24 -preset fast -c:a aac -b:a 128k"
        ),
        CommandTemplate(
            id = "builtin_remove_audio",
            title = "Remove Audio (Mute)",
            description = "Copies the video stream as-is while stripping all audio tracks.",
            outputExtension = "mkv",
            flags = "-c:v copy -an"
        )
    )

    fun toJson(templates: List<CommandTemplate>): String {
        val array = JSONArray()
        for (template in templates) {
            val obj = JSONObject().apply {
                put("id", template.id)
                put("title", template.title)
                put("description", template.description)
                put("outputExtension", template.outputExtension)
                put("flags", template.flags)
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun fromJson(rawJson: String): List<CommandTemplate> {
        if (rawJson.isBlank()) return emptyList()
        val array = JSONArray(rawJson)
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val flags = obj.optString("flags").trim()
                if (title.isEmpty() || flags.isEmpty()) continue
                add(
                    CommandTemplate(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        title = title,
                        description = obj.optString("description").trim(),
                        outputExtension = normalizeExtension(obj.optString("outputExtension")),
                        flags = flags
                    )
                )
            }
        }
    }

    fun normalizeExtension(ext: String): String {
        return ext.trim().removePrefix(".").lowercase().ifBlank { "mkv" }
    }
}

package com.mediaforge.app.templates

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.templatesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mediaforge_templates"
)

class TemplatesRepository(private val context: Context) {

    private val keyTemplatesJson = stringPreferencesKey("templates_json")
    private val keySeededDefaults = booleanPreferencesKey("seeded_defaults_v1")

    val templatesFlow: Flow<List<CommandTemplate>> = context.templatesDataStore.data.map { prefs ->
        val seeded = prefs[keySeededDefaults] ?: false
        val raw = prefs[keyTemplatesJson]
        when {
            !seeded && raw == null -> TemplateJsonCodec.defaultTemplates()
            raw != null -> runCatching { TemplateJsonCodec.fromJson(raw) }.getOrDefault(emptyList())
            else -> emptyList()
        }
    }

    suspend fun ensureDefaultsSeeded() {
        context.templatesDataStore.edit { prefs ->
            if (prefs[keySeededDefaults] != true) {
                prefs[keyTemplatesJson] = TemplateJsonCodec.toJson(TemplateJsonCodec.defaultTemplates())
                prefs[keySeededDefaults] = true
            }
        }
    }

    suspend fun upsertTemplate(template: CommandTemplate) {
        val normalized = template.copy(
            title = template.title.trim(),
            description = template.description.trim(),
            outputExtension = TemplateJsonCodec.normalizeExtension(template.outputExtension),
            flags = template.flags.trim()
        )
        context.templatesDataStore.edit { prefs ->
            val current = readCurrentList(prefs).toMutableList()
            val existingIndex = current.indexOfFirst { it.id == normalized.id }
            if (existingIndex >= 0) {
                current[existingIndex] = normalized
            } else {
                current.add(0, normalized)
            }
            prefs[keyTemplatesJson] = TemplateJsonCodec.toJson(current)
            prefs[keySeededDefaults] = true
        }
    }

    suspend fun deleteTemplate(templateId: String) {
        context.templatesDataStore.edit { prefs ->
            val updated = readCurrentList(prefs).filterNot { it.id == templateId }
            prefs[keyTemplatesJson] = TemplateJsonCodec.toJson(updated)
            prefs[keySeededDefaults] = true
        }
    }

    private fun readCurrentList(prefs: Preferences): List<CommandTemplate> {
        val seeded = prefs[keySeededDefaults] ?: false
        val raw = prefs[keyTemplatesJson]
        return when {
            !seeded && raw == null -> TemplateJsonCodec.defaultTemplates()
            raw != null -> runCatching { TemplateJsonCodec.fromJson(raw) }.getOrDefault(emptyList())
            else -> emptyList()
        }
    }
}

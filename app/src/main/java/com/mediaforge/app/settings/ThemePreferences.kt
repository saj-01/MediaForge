package com.mediaforge.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    DARK("Dark"),
    LIGHT("Light")
}

enum class ColorPalette(val label: String, val description: String) {
    DYNAMIC("Dynamic (Material You)", "Follows your Android 12+ wallpaper colors"),
    NEUTRAL_GRAPHITE("Neutral Graphite", "Muted monochrome slate and charcoal tones"),
    WARM_SAND("Warm Sand", "Subtle warm stone and muted terracotta tones")
}

data class UserThemePreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorPalette: ColorPalette = ColorPalette.DYNAMIC,
    val pureBlackOled: Boolean = false
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mediaforge_settings"
)

class SettingsRepository(private val context: Context) {

    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyColorPalette = stringPreferencesKey("color_palette")
    private val keyPureBlackOled = booleanPreferencesKey("pure_black_oled")

    val themePreferencesFlow: Flow<UserThemePreferences> = context.settingsDataStore.data.map { prefs ->
        val mode = prefs[keyThemeMode]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.SYSTEM

        val palette = prefs[keyColorPalette]?.let { name ->
            ColorPalette.entries.firstOrNull { it.name == name }
        } ?: ColorPalette.DYNAMIC

        val pureBlack = prefs[keyPureBlackOled] ?: false

        UserThemePreferences(
            themeMode = mode,
            colorPalette = palette,
            pureBlackOled = pureBlack
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[keyThemeMode] = mode.name
        }
    }

    suspend fun setColorPalette(palette: ColorPalette) {
        context.settingsDataStore.edit { prefs ->
            prefs[keyColorPalette] = palette.name
        }
    }

    suspend fun setPureBlackOled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[keyPureBlackOled] = enabled
        }
    }
}

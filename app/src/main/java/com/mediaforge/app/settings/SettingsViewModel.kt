package com.mediaforge.app.settings

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arthenica.ffmpegkit.FFmpegKitConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SettingsRepository(application.applicationContext)

    val themePreferences: StateFlow<UserThemePreferences?> = repository.themePreferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null
    )

    private val _ffmpegVersion = MutableStateFlow("Detecting...")
    val ffmpegVersion: StateFlow<String> = _ffmpegVersion.asStateFlow()

    val appVersion: String = resolveAppVersion(application)

    init {
        viewModelScope.launch {
            val version = withContext(Dispatchers.IO) {
                runCatching { FFmpegKitConfig.getFFmpegVersion() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Unknown"
            }
            _ffmpegVersion.value = version
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setColorPalette(palette: ColorPalette) {
        viewModelScope.launch {
            repository.setColorPalette(palette)
        }
    }

    fun setPureBlackOled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPureBlackOled(enabled)
        }
    }

    private fun resolveAppVersion(application: Application): String {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                application.packageManager.getPackageInfo(
                    application.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                application.packageManager.getPackageInfo(application.packageName, 0)
            }
            info.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }
}

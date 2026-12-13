package com.mediaforge.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediaforge.app.settings.SettingsViewModel
import com.mediaforge.app.ui.MediaForgeApp
import com.mediaforge.app.ui.theme.MediaForgeTheme
import com.mediaforge.app.ui.theme.isDarkThemeActive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        val settingsViewModel = ViewModelProvider(this)[SettingsViewModel::class.java]
        splashScreen.setKeepOnScreenCondition {
            settingsViewModel.themePreferences.value == null
        }

        enableEdgeToEdge()
        setContent {
            val themeSettings by settingsViewModel.themePreferences.collectAsStateWithLifecycle()
            val loadedSettings = themeSettings ?: return@setContent
            val darkTheme = isDarkThemeActive(loadedSettings)
            var appliedDarkTheme by remember { mutableStateOf<Boolean?>(null) }

            SideEffect {
                if (appliedDarkTheme != darkTheme) {
                    appliedDarkTheme = darkTheme
                    val barStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(
                        statusBarStyle = barStyle,
                        navigationBarStyle = barStyle
                    )
                }
            }

            MediaForgeTheme(preferences = loadedSettings) {
                MediaForgeApp(settingsViewModel = settingsViewModel)
            }
        }
    }
}

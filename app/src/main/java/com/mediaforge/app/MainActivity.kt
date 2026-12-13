package com.mediaforge.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mediaforge.app.ui.MediaForgeApp
import com.mediaforge.app.ui.theme.MediaForgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MediaForgeTheme {
                MediaForgeApp()
            }
        }
    }
}

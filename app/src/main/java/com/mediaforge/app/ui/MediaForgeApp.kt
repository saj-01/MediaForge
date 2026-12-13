package com.mediaforge.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mediaforge.app.converter.MediaConverterViewModel
import com.mediaforge.app.inspect.MediaInspectorViewModel
import com.mediaforge.app.settings.SettingsViewModel
import com.mediaforge.app.templates.TemplatesViewModel
import com.mediaforge.app.ui.converter.EncodeActionBar
import com.mediaforge.app.ui.converter.EncodeTabContent
import com.mediaforge.app.ui.inspect.MediaInspectTab
import com.mediaforge.app.ui.settings.SettingsScreen
import com.mediaforge.app.ui.templates.TemplatesTab

private enum class MediaForgeTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    ENCODE("Encode", Icons.Rounded.Tune, Icons.Outlined.Tune),
    INSPECT("Inspect", Icons.Rounded.Info, Icons.Outlined.Info),
    TEMPLATES("Templates", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaForgeApp(
    settingsViewModel: SettingsViewModel,
    converterViewModel: MediaConverterViewModel = viewModel(),
    inspectorViewModel: MediaInspectorViewModel = viewModel(),
    templatesViewModel: TemplatesViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableStateOf(MediaForgeTab.ENCODE) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val encodeUiState by converterViewModel.uiState.collectAsStateWithLifecycle()

    if (showSettings) {
        BackHandler { showSettings = false }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (showSettings) "Settings" else "MediaForge",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = { showSettings = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                actions = {
                    if (!showSettings) {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            if (!showSettings) {
                Column {
                    if (selectedTab == MediaForgeTab.ENCODE) {
                        EncodeActionBar(
                            uiState = encodeUiState,
                            viewModel = converterViewModel
                        )
                    }
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        MediaForgeTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .let { if (showSettings) it.navigationBarsPadding() else it }
        ) {
            if (showSettings) {
                SettingsScreen(viewModel = settingsViewModel)
            } else {
                when (selectedTab) {
                    MediaForgeTab.ENCODE -> {
                        EncodeTabContent(
                            uiState = encodeUiState,
                            viewModel = converterViewModel
                        )
                    }

                    MediaForgeTab.INSPECT -> {
                        MediaInspectTab(
                            viewModel = inspectorViewModel,
                            onSendToEncode = { uri ->
                                converterViewModel.onFilesSelected(listOf(uri), append = false)
                                selectedTab = MediaForgeTab.ENCODE
                            }
                        )
                    }

                    MediaForgeTab.TEMPLATES -> {
                        TemplatesTab(
                            viewModel = templatesViewModel,
                            onUseTemplate = { template ->
                                converterViewModel.applyTemplate(template)
                                selectedTab = MediaForgeTab.ENCODE
                            }
                        )
                    }
                }
            }
        }
    }
}

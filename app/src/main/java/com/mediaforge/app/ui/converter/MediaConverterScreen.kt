package com.mediaforge.app.ui.converter

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mediaforge.app.converter.AudioOption
import com.mediaforge.app.converter.CompletionBannerState
import com.mediaforge.app.converter.EncodeProgressState
import com.mediaforge.app.converter.EncodeSettings
import com.mediaforge.app.converter.HardwareCodec
import com.mediaforge.app.converter.HevcSpeedPreset
import com.mediaforge.app.converter.LogLine
import com.mediaforge.app.converter.MediaConverterUiState
import com.mediaforge.app.converter.MediaConverterViewModel
import com.mediaforge.app.converter.OpenMediaHelper
import com.mediaforge.app.converter.PresetMode
import com.mediaforge.app.converter.SelectedMediaItem
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EncodeTabContent(
    modifier: Modifier = Modifier,
    uiState: MediaConverterUiState,
    viewModel: MediaConverterViewModel
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var lastHapticBannerId by rememberSaveable { mutableStateOf(0L) }

    LaunchedEffect(uiState.completionBanner?.id) {
        val banner = uiState.completionBanner
        if (banner != null && banner.id != lastHapticBannerId) {
            lastHapticBannerId = banner.id
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val openMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onFilesSelected(uris, append = false)
        }
    }

    val appendMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onFilesSelected(uris, append = true)
        }
    }

    val mediaMimeTypes = arrayOf("video/*", "audio/*")

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        uiState.completionBanner?.let { banner ->
            CompletionBanner(
                banner = banner,
                onOpen = {
                    OpenMediaHelper.openMediaUri(
                        context = context,
                        uri = banner.outputUri,
                        mimeType = banner.outputMimeType
                    )
                },
                onShare = {
                    OpenMediaHelper.shareMediaUri(
                        context = context,
                        uri = banner.outputUri,
                        mimeType = banner.outputMimeType
                    )
                },
                onDismiss = viewModel::dismissBanner
            )
        }

        if (uiState.progress.isRunning) {
            EncodeProgressCard(
                progress = uiState.progress,
                onCancelEncode = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.cancelEncode()
                }
            )
        }

        FileSelectionCard(
            files = uiState.selectedFiles,
            isEncoding = uiState.progress.isRunning,
            onPickFiles = { openMultipleLauncher.launch(mediaMimeTypes) },
            onAddMoreFiles = { appendMultipleLauncher.launch(mediaMimeTypes) },
            onRemoveFile = { item -> viewModel.removeFile(item.uri) },
            onClearFiles = viewModel::clearFiles
        )

        PresetConfigurationCard(
            settings = uiState.settings,
            av1Encoder = uiState.av1Encoder,
            isEncoding = uiState.progress.isRunning,
            onSelectPreset = { preset ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.selectPreset(preset)
            },
            onHevcCrfChange = viewModel::updateHevcCrf,
            onHevcSpeedChange = viewModel::updateHevcSpeed,
            onH264CrfChange = viewModel::updateH264Crf,
            onAv1CrfChange = viewModel::updateAv1Crf,
            onHardwareCodecChange = viewModel::updateHardwareCodec,
            onAudioOptionChange = viewModel::updateAudioOption
        )

        CommandPreviewCard(
            isExpanded = uiState.isCommandExpanded,
            commandPreview = uiState.commandPreview,
            editFlagsEnabled = uiState.settings.editFlagsEnabled,
            customFlags = uiState.settings.customFlags,
            customOutputExtension = uiState.settings.customOutputExtension.orEmpty(),
            activeTemplateName = uiState.settings.activeTemplateName,
            isEncoding = uiState.progress.isRunning,
            onToggleExpand = viewModel::toggleCommandExpanded,
            onToggleEditFlags = viewModel::toggleEditFlags,
            onCustomFlagsChange = viewModel::updateCustomFlags,
            onCustomOutputExtensionChange = viewModel::updateCustomOutputExtension
        )

        ConsoleLogsCard(
            isExpanded = uiState.isConsoleExpanded,
            logs = uiState.consoleLogs,
            onToggleExpand = viewModel::toggleConsoleExpanded
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
fun EncodeActionBar(
    uiState: MediaConverterUiState,
    viewModel: MediaConverterViewModel
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var notificationPrompted by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.startEncode()
    }

    val handleStartEncode: () -> Unit = {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationPrompted &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPrompted = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startEncode()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (uiState.progress.isRunning) {
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.cancelEncode()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cancel Encode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    val fileCount = uiState.selectedFiles.size
                    val buttonText = when {
                        fileCount > 1 -> "Start Encode ($fileCount files)"
                        else -> "Start Encode"
                    }
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            handleStartEncode()
                        },
                        enabled = fileCount > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = buttonText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileSelectionCard(
    files: List<SelectedMediaItem>,
    isEncoding: Boolean,
    onPickFiles: () -> Unit,
    onAddMoreFiles: () -> Unit,
    onRemoveFile: (SelectedMediaItem) -> Unit,
    onClearFiles: () -> Unit
) {
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Source Media",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (files.isNotEmpty() && !isEncoding) {
                    TextButton(
                        onClick = onClearFiles,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Clear")
                    }
                }
            }

            if (files.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isEncoding, onClick = onPickFiles),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Choose video or audio files",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pick one file or multiple files for batch queue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    files.forEach { item ->
                        SelectedFileRow(
                            item = item,
                            formattedSize = if (item.sizeBytes > 0L) {
                                Formatter.formatShortFileSize(context, item.sizeBytes)
                            } else {
                                "Unknown size"
                            },
                            isEncoding = isEncoding,
                            onRemove = { onRemoveFile(item) }
                        )
                    }
                }

                val totalSize = files.sumOf { it.sizeBytes }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val summary = buildString {
                        append(if (files.size == 1) "1 file" else "${files.size} files")
                        if (totalSize > 0L) {
                            append(" • ")
                            append(Formatter.formatShortFileSize(context, totalSize))
                        }
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!isEncoding) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = onAddMoreFiles,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                            TextButton(
                                onClick = onPickFiles,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("Replace")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedFileRow(
    item: SelectedMediaItem,
    formattedSize: String,
    isEncoding: Boolean,
    onRemove: () -> Unit
) {
    val isAudioExt = item.extension in setOf("mp3", "m4a", "aac", "opus", "ogg", "flac", "wav", "mka")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isAudioExt) Icons.Outlined.AudioFile else Icons.Outlined.VideoFile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = buildList {
                    if (item.extension.isNotEmpty()) add(item.extension.uppercase(Locale.US))
                    add(formattedSize)
                    item.durationMs?.takeIf { it > 0L }?.let { add(formatDurationShort(it)) }
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isEncoding) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove file",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetConfigurationCard(
    settings: EncodeSettings,
    av1Encoder: String,
    isEncoding: Boolean,
    onSelectPreset: (PresetMode) -> Unit,
    onHevcCrfChange: (Int) -> Unit,
    onHevcSpeedChange: (HevcSpeedPreset) -> Unit,
    onH264CrfChange: (Int) -> Unit,
    onAv1CrfChange: (Int) -> Unit,
    onHardwareCodecChange: (HardwareCodec) -> Unit,
    onAudioOptionChange: (AudioOption) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Preset",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetMode.entries.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            PresetPill(
                                modifier = Modifier.weight(1f),
                                preset = preset,
                                selected = settings.presetMode == preset,
                                enabled = !isEncoding,
                                onClick = { onSelectPreset(preset) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when (settings.presetMode) {
                PresetMode.REMUX_MKV -> {
                    Text(
                        text = "Losslessly repacks video and audio streams into an .mkv container using -c copy with zero re-encoding.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                PresetMode.HEVC -> {
                    CrfSliderSection(
                        title = "Quality (CRF)",
                        crf = settings.hevcCrf,
                        range = 18..32,
                        enabled = !isEncoding,
                        onValueChange = onHevcCrfChange
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Speed Preset",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            HevcSpeedPreset.entries.forEachIndexed { index, preset ->
                                SegmentedButton(
                                    selected = settings.hevcSpeed == preset,
                                    onClick = { onHevcSpeedChange(preset) },
                                    enabled = !isEncoding,
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = HevcSpeedPreset.entries.size
                                    )
                                ) {
                                    Text(preset.label)
                                }
                            }
                        }
                    }
                }

                PresetMode.H264 -> {
                    CrfSliderSection(
                        title = "Quality (CRF)",
                        crf = settings.h264Crf,
                        range = 18..28,
                        enabled = !isEncoding,
                        onValueChange = onH264CrfChange
                    )
                }

                PresetMode.AV1 -> {
                    CrfSliderSection(
                        title = "Quality (CRF)",
                        crf = settings.av1Crf,
                        range = 24..40,
                        enabled = !isEncoding,
                        onValueChange = onAv1CrfChange
                    )
                    Text(
                        text = "Using $av1Encoder encoder • Output saved as .mkv",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                PresetMode.HARDWARE_FAST -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "MediaCodec Encoder",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            HardwareCodec.entries.forEachIndexed { index, codec ->
                                SegmentedButton(
                                    selected = settings.hardwareCodec == codec,
                                    onClick = { onHardwareCodecChange(codec) },
                                    enabled = !isEncoding,
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = HardwareCodec.entries.size
                                    )
                                ) {
                                    Text(
                                        text = if (codec == HardwareCodec.HEVC) "HEVC" else "H.264"
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "Uses hardware acceleration (${settings.hardwareCodec.encoderName}) at 6 Mbps for fast, low-heat encoding.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                PresetMode.AUDIO_ONLY -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Audio Format",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            AudioOption.entries.forEachIndexed { index, option ->
                                SegmentedButton(
                                    selected = settings.audioOption == option,
                                    onClick = { onAudioOptionChange(option) },
                                    enabled = !isEncoding,
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = AudioOption.entries.size
                                    )
                                ) {
                                    Text(
                                        text = when (option) {
                                            AudioOption.OPUS_128 -> "Opus 128k"
                                            AudioOption.AAC_192 -> "AAC 192k"
                                            AudioOption.COPY -> "Copy"
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "Extracts audio track and saves to Music/MediaForge.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetPill(
    modifier: Modifier = Modifier,
    preset: PresetMode,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val titleColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = preset.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = preset.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CrfSliderSection(
    title: String,
    crf: Int,
    range: IntRange,
    enabled: Boolean,
    onValueChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "CRF $crf",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = crf.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
            enabled = enabled
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${range.first} (Higher quality)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${range.last} (Smaller file)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CommandPreviewCard(
    isExpanded: Boolean,
    commandPreview: String,
    editFlagsEnabled: Boolean,
    customFlags: String,
    customOutputExtension: String,
    activeTemplateName: String?,
    isEncoding: Boolean,
    onToggleExpand: () -> Unit,
    onToggleEditFlags: (Boolean) -> Unit,
    onCustomFlagsChange: (String) -> Unit,
    onCustomOutputExtensionChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "FFmpeg Command",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (editFlagsEnabled) {
                        val tag = activeTemplateName ?: "Custom"
                        Text(
                            text = "• $tag",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        SelectionContainer {
                            Text(
                                text = commandPreview,
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Edit Flags",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = editFlagsEnabled,
                            onCheckedChange = onToggleEditFlags,
                            enabled = !isEncoding
                        )
                    }

                    AnimatedVisibility(visible = editFlagsEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customOutputExtension,
                                onValueChange = onCustomOutputExtensionChange,
                                enabled = !isEncoding,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Output extension (e.g. mkv, mp4, opus)") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                            OutlinedTextField(
                                value = customFlags,
                                onValueChange = onCustomFlagsChange,
                                enabled = !isEncoding,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("FFmpeg flags") },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                minLines = 2,
                                maxLines = 4
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleLogsCard(
    isExpanded: Boolean,
    logs: List<LogLine>,
    onToggleExpand: () -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var autoScroll by rememberSaveable { mutableStateOf(true) }
    var programmaticScrolling by remember { mutableStateOf(false) }

    LaunchedEffect(listState, isExpanded) {
        if (!isExpanded) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }
            .collect { scrolling ->
                if (!programmaticScrolling) {
                    val info = listState.layoutInfo
                    val totalItems = info.totalItemsCount
                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index
                    if (scrolling) {
                        if (lastVisible != null && lastVisible < totalItems - 2) {
                            autoScroll = false
                        }
                    } else {
                        autoScroll = totalItems == 0 ||
                            (lastVisible != null && lastVisible >= totalItems - 2)
                    }
                }
            }
    }

    LaunchedEffect(isExpanded, logs.lastOrNull()?.id) {
        if (isExpanded && autoScroll && logs.isNotEmpty()) {
            programmaticScrolling = true
            try {
                listState.scrollToItem(logs.lastIndex)
            } finally {
                programmaticScrolling = false
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Subject,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Console Logs",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (logs.isNotEmpty()) {
                        Text(
                            text = "${logs.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Last 500 lines",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                val text = logs.joinToString("\n") { it.text }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("FFmpeg Console Logs", text))
                                Toast.makeText(context, "Copied logs", Toast.LENGTH_SHORT).show()
                            },
                            enabled = logs.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Log")
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        if (logs.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "No logs yet. Start an encode to stream FFmpeg output.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(
                                    items = logs,
                                    key = { it.id }
                                ) { line ->
                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EncodeProgressCard(
    progress: EncodeProgressState,
    onCancelEncode: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val queueText = "${progress.currentIndex + 1} of ${progress.totalCount}"
                    Text(
                        text = if (progress.totalCount > 1) "$queueText • ${progress.currentFileName}" else progress.currentFileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (progress.percentText.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = progress.percentText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (progress.progressFraction != null) {
                LinearProgressIndicator(
                    progress = { progress.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statsParts = buildList {
                    if (progress.elapsedText.isNotEmpty()) add("Elapsed ${progress.elapsedText}")
                    if (progress.etaText.isNotEmpty()) add("ETA ${progress.etaText}")
                    if (progress.speedText.isNotEmpty()) add(progress.speedText)
                    if (progress.fpsText.isNotEmpty()) add(progress.fpsText)
                }
                Text(
                    text = statsParts.joinToString(" • "),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = onCancelEncode,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun CompletionBanner(
    banner: CompletionBannerState,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val containerColor = if (banner.isSuccess) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (banner.isSuccess) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (banner.isSuccess) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.ErrorOutline
                    },
                    contentDescription = null,
                    tint = contentColor
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = banner.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor
                    )
                    Text(
                        text = banner.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.9f)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = contentColor
                    )
                }
            }

            val metricParts = listOfNotNull(banner.sizeComparisonText, banner.elapsedText)
            if (metricParts.isNotEmpty()) {
                Text(
                    text = metricParts.joinToString(" • "),
                    modifier = Modifier.padding(end = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor
                )
            }

            if (banner.outputUri != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onOpen,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open")
                    }
                    TextButton(
                        onClick = onShare,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Share",
                            color = contentColor
                        )
                    }
                }
            }

            banner.errorLog?.takeIf { it.isNotBlank() }?.let { logText ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = logText,
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun formatDurationShort(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

package com.mediaforge.app.converter

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.mediaforge.app.service.EncodingService
import com.mediaforge.app.templates.CommandTemplate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class LocalConfigState(
    val selectedFiles: List<SelectedMediaItem> = emptyList(),
    val settings: EncodeSettings = EncodeSettings(),
    val av1Encoder: String = "libsvtav1",
    val isCommandExpanded: Boolean = false,
    val isConsoleExpanded: Boolean = false
)

class MediaConverterViewModel(application: Application) : AndroidViewModel(application) {

    private val localState = MutableStateFlow(LocalConfigState())

    val uiState: StateFlow<MediaConverterUiState> = combine(
        localState,
        EncodingRepository.encodeState,
        EncodingRepository.consoleLogs
    ) { local, encodeSnapshot, logs ->
        val generatedFlags = FfmpegCommandBuilder.buildFlags(local.settings, local.av1Encoder)
        val preview = FfmpegCommandBuilder.buildPreviewCommand(
            item = local.selectedFiles.firstOrNull(),
            settings = local.settings,
            av1Encoder = local.av1Encoder
        )
        MediaConverterUiState(
            selectedFiles = local.selectedFiles,
            settings = local.settings,
            av1Encoder = local.av1Encoder,
            isCommandExpanded = local.isCommandExpanded,
            isConsoleExpanded = local.isConsoleExpanded,
            generatedFlags = generatedFlags,
            commandPreview = preview,
            progress = encodeSnapshot.progress,
            completionBanner = encodeSnapshot.completionBanner,
            consoleLogs = logs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MediaConverterUiState()
    )

    init {
        if (!EncodingRepository.encodeState.value.progress.isRunning) {
            detectAvailableEncoders()
        }
    }

    private fun detectAvailableEncoders() {
        viewModelScope.launch(Dispatchers.IO) {
            val session = runCatching { FFmpegKit.execute("-encoders") }.getOrNull()
            val logs = session?.allLogsAsString.orEmpty()
            val av1Encoder = when {
                logs.contains("libsvtav1") -> "libsvtav1"
                logs.contains("libaom-av1") -> "libaom-av1"
                else -> "libsvtav1"
            }
            localState.update { it.copy(av1Encoder = av1Encoder) }
        }
    }

    fun onFilesSelected(uris: List<Uri>, append: Boolean = false) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()

        viewModelScope.launch {
            val newItems = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        app.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    readFileMetadata(uri)
                }
            }

            EncodingRepository.clearBanner()
            localState.update { state ->
                val combined = if (append) {
                    val existingUris = state.selectedFiles.map { it.uri }.toSet()
                    state.selectedFiles + newItems.filterNot { it.uri in existingUris }
                } else {
                    newItems
                }
                state.copy(selectedFiles = combined)
            }

            if (!EncodingRepository.encodeState.value.progress.isRunning) {
                newItems.forEach { item ->
                    probeMediaDetails(item.uri)
                }
            }
        }
    }

    private fun readFileMetadata(uri: Uri): SelectedMediaItem {
        val resolver = getApplication<Application>().contentResolver
        var displayName = "media_${System.currentTimeMillis()}"
        var sizeBytes = 0L

        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    displayName = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    sizeBytes = cursor.getLong(sizeIndex)
                }
            }
        }

        val dotIndex = displayName.lastIndexOf('.')
        val baseName = if (dotIndex > 0) displayName.substring(0, dotIndex) else displayName
        val extension = if (dotIndex > 0 && dotIndex < displayName.lastIndex) {
            displayName.substring(dotIndex + 1).lowercase(Locale.US)
        } else {
            ""
        }

        return SelectedMediaItem(
            uri = uri,
            displayName = displayName,
            baseName = baseName,
            extension = extension,
            sizeBytes = sizeBytes
        )
    }

    private fun probeMediaDetails(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val safParam = runCatching {
                FFmpegKitConfig.getSafParameterForRead(app, uri)
            }.getOrNull() ?: return@launch

            val session = runCatching {
                FFprobeKit.getMediaInformation(safParam)
            }.getOrNull() ?: return@launch

            val info = session.mediaInformation ?: return@launch
            val durationMs = info.duration
                ?.toDoubleOrNull()
                ?.let { (it * 1000.0).toLong() }
                ?.takeIf { it > 0L }
            val audioCodec = info.streams
                ?.firstOrNull { it.type?.equals("audio", ignoreCase = true) == true }
                ?.codec

            localState.update { state ->
                val updatedFiles = state.selectedFiles.map { item ->
                    if (item.uri == uri) {
                        item.copy(durationMs = durationMs, audioCodec = audioCodec)
                    } else {
                        item
                    }
                }
                state.copy(selectedFiles = updatedFiles)
            }
        }
    }

    fun removeFile(uri: Uri) {
        localState.update { state ->
            state.copy(selectedFiles = state.selectedFiles.filterNot { it.uri == uri })
        }
    }

    fun clearFiles() {
        localState.update { it.copy(selectedFiles = emptyList()) }
    }

    fun selectPreset(presetMode: PresetMode) {
        localState.update { state ->
            state.copy(
                settings = state.settings.copy(
                    presetMode = presetMode,
                    editFlagsEnabled = false,
                    customFlags = "",
                    customOutputExtension = null,
                    activeTemplateName = null
                )
            )
        }
    }

    fun updateHevcCrf(crf: Int) {
        updateSettings { it.copy(hevcCrf = crf.coerceIn(18, 32)) }
    }

    fun updateHevcSpeed(speed: HevcSpeedPreset) {
        updateSettings { it.copy(hevcSpeed = speed) }
    }

    fun updateH264Crf(crf: Int) {
        updateSettings { it.copy(h264Crf = crf.coerceIn(18, 28)) }
    }

    fun updateAv1Crf(crf: Int) {
        updateSettings { it.copy(av1Crf = crf.coerceIn(24, 40)) }
    }

    fun updateHardwareCodec(codec: HardwareCodec) {
        updateSettings { it.copy(hardwareCodec = codec) }
    }

    fun updateAudioOption(option: AudioOption) {
        updateSettings { it.copy(audioOption = option) }
    }

    fun toggleCommandExpanded() {
        localState.update { it.copy(isCommandExpanded = !it.isCommandExpanded) }
    }

    fun toggleConsoleExpanded() {
        localState.update { it.copy(isConsoleExpanded = !it.isConsoleExpanded) }
    }

    fun toggleEditFlags(enabled: Boolean) {
        localState.update { state ->
            val generated = FfmpegCommandBuilder.buildFlags(state.settings, state.av1Encoder)
            val defaultExt = FfmpegCommandBuilder.outputExtension(
                state.settings.copy(editFlagsEnabled = false, customOutputExtension = null),
                state.selectedFiles.firstOrNull()
            )
            val newSettings = state.settings.copy(
                editFlagsEnabled = enabled,
                customFlags = if (enabled) {
                    state.settings.customFlags.ifBlank { generated }
                } else {
                    ""
                },
                customOutputExtension = if (enabled) {
                    state.settings.customOutputExtension ?: defaultExt
                } else {
                    null
                },
                activeTemplateName = if (enabled) state.settings.activeTemplateName else null
            )
            state.copy(settings = newSettings)
        }
    }

    fun updateCustomFlags(flags: String) {
        localState.update { state ->
            state.copy(settings = state.settings.copy(customFlags = flags))
        }
    }

    fun updateCustomOutputExtension(extension: String) {
        localState.update { state ->
            state.copy(
                settings = state.settings.copy(
                    customOutputExtension = extension.trim().removePrefix(".").lowercase()
                )
            )
        }
    }

    fun applyTemplate(template: CommandTemplate) {
        localState.update { state ->
            state.copy(
                isCommandExpanded = true,
                settings = state.settings.copy(
                    editFlagsEnabled = true,
                    customFlags = template.flags,
                    customOutputExtension = template.outputExtension,
                    activeTemplateName = template.title
                )
            )
        }
    }

    fun dismissBanner() {
        EncodingRepository.clearBanner()
    }

    fun startEncode() {
        val current = uiState.value
        if (current.progress.isRunning || current.selectedFiles.isEmpty()) return

        val app = getApplication<Application>()
        val activeFlags = FfmpegCommandBuilder.activeFlags(current.settings, current.av1Encoder)
        EncodingRepository.setPendingJob(
            PendingEncodeJob(
                files = current.selectedFiles,
                settings = current.settings,
                activeFlags = activeFlags
            )
        )
        ContextCompat.startForegroundService(app, EncodingService.startIntent(app))
    }

    fun cancelEncode() {
        val app = getApplication<Application>()
        app.startService(EncodingService.cancelIntent(app))
    }

    private fun updateSettings(transform: (EncodeSettings) -> EncodeSettings) {
        localState.update { state ->
            val nextSettings = transform(state.settings)
            val syncedSettings = if (nextSettings.editFlagsEnabled && nextSettings.presetMode != state.settings.presetMode) {
                nextSettings.copy(
                    customFlags = FfmpegCommandBuilder.buildFlags(nextSettings, state.av1Encoder)
                )
            } else {
                nextSettings
            }
            state.copy(settings = syncedSettings)
        }
    }
}

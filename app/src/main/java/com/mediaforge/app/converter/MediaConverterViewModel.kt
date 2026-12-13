package com.mediaforge.app.converter

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.util.Collections
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class MediaConverterViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MediaConverterUiState())
    val uiState: StateFlow<MediaConverterUiState> = _uiState.asStateFlow()

    private var encodeJob: Job? = null

    init {
        refreshCommandPreview()
        detectAvailableEncoders()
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
            _uiState.update { state ->
                val updated = state.copy(av1Encoder = av1Encoder)
                applyCommandPreview(updated)
            }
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

            _uiState.update { state ->
                val combined = if (append) {
                    val existingUris = state.selectedFiles.map { it.uri }.toSet()
                    state.selectedFiles + newItems.filterNot { it.uri in existingUris }
                } else {
                    newItems
                }
                val updated = state.copy(
                    selectedFiles = combined,
                    completionBanner = null
                )
                applyCommandPreview(updated)
            }

            // Probe media durations & audio codecs asynchronously for accurate progress bars.
            newItems.forEach { item ->
                probeMediaDetails(item.uri)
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
            val durationMs = info.duration?.toDoubleOrNull()?.let { (it * 1000.0).toLong() }
            val audioCodec = info.streams
                ?.firstOrNull { it.type?.equals("audio", ignoreCase = true) == true }
                ?.codec

            _uiState.update { state ->
                val updatedFiles = state.selectedFiles.map { item ->
                    if (item.uri == uri) {
                        item.copy(durationMs = durationMs, audioCodec = audioCodec)
                    } else {
                        item
                    }
                }
                applyCommandPreview(state.copy(selectedFiles = updatedFiles))
            }
        }
    }

    fun removeFile(uri: Uri) {
        _uiState.update { state ->
            val updated = state.copy(
                selectedFiles = state.selectedFiles.filterNot { it.uri == uri }
            )
            applyCommandPreview(updated)
        }
    }

    fun clearFiles() {
        _uiState.update { state ->
            applyCommandPreview(state.copy(selectedFiles = emptyList()))
        }
    }

    fun selectPreset(presetMode: PresetMode) {
        updateSettings { it.copy(presetMode = presetMode) }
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
        _uiState.update { it.copy(isCommandExpanded = !it.isCommandExpanded) }
    }

    fun toggleEditFlags(enabled: Boolean) {
        _uiState.update { state ->
            val generated = FfmpegCommandBuilder.buildFlags(state.settings, state.av1Encoder)
            val newSettings = state.settings.copy(
                editFlagsEnabled = enabled,
                customFlags = if (enabled) {
                    state.settings.customFlags.ifBlank { generated }
                } else {
                    ""
                }
            )
            applyCommandPreview(state.copy(settings = newSettings))
        }
    }

    fun updateCustomFlags(flags: String) {
        _uiState.update { state ->
            val newSettings = state.settings.copy(customFlags = flags)
            applyCommandPreview(state.copy(settings = newSettings))
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(completionBanner = null) }
    }

    fun startEncode() {
        val currentState = _uiState.value
        if (currentState.progress.isRunning || currentState.selectedFiles.isEmpty()) return

        val app = getApplication<Application>()
        val files = currentState.selectedFiles
        val settings = currentState.settings
        val activeFlags = FfmpegCommandBuilder.activeFlags(settings, currentState.av1Encoder)
        val isAudioOnly = settings.presetMode == PresetMode.AUDIO_ONLY

        encodeJob = viewModelScope.launch(Dispatchers.IO) {
            val savedPaths = mutableListOf<String>()
            var failureMessage: String? = null
            var wasCancelled = false

            for ((index, item) in files.withIndex()) {
                val outExt = FfmpegCommandBuilder.outputExtension(settings, item)
                val outDisplayName = FfmpegCommandBuilder.outputFileName(item, settings)
                val tempOutput = File(
                    app.cacheDir,
                    "mediaforge_${System.currentTimeMillis()}_$index.$outExt"
                )

                val startWallMs = SystemClock.elapsedRealtime()
                _uiState.update { state ->
                    state.copy(
                        completionBanner = null,
                        progress = EncodeProgressState(
                            isRunning = true,
                            currentIndex = index,
                            totalCount = files.size,
                            currentFileName = item.displayName,
                            progressFraction = if (item.durationMs != null && item.durationMs > 0L) 0f else null,
                            percentText = if (item.durationMs != null && item.durationMs > 0L) "0%" else "Working",
                            timeText = formatProgressTime(0L, item.durationMs),
                            speedText = ""
                        )
                    )
                }

                try {
                    val safInput = FFmpegKitConfig.getSafParameterForRead(app, item.uri)
                    val args = FfmpegCommandBuilder.buildExecuteArguments(
                        safInputPath = safInput,
                        outputPath = tempOutput.absolutePath,
                        flags = activeFlags
                    )

                    val logTail = Collections.synchronizedList(mutableListOf<String>())
                    val session = runFfmpegSession(
                        args = args,
                        onSessionStarted = { sessionId ->
                            _uiState.update { state ->
                                state.copy(
                                    progress = state.progress.copy(currentSessionId = sessionId)
                                )
                            }
                        },
                        onLogLine = { line ->
                            if (logTail.size >= 40) {
                                logTail.removeAt(0)
                            }
                            logTail.add(line)
                        },
                        onStatistics = { timeMs, speed ->
                            val durationMs = item.durationMs
                            val fraction = if (durationMs != null && durationMs > 0L) {
                                (timeMs / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            val pct = fraction?.let { "${(it * 100).toInt()}%" }
                                ?: formatElapsed(SystemClock.elapsedRealtime() - startWallMs)
                            val timeDisplay = formatProgressTime(timeMs.toLong(), durationMs)
                            val speedDisplay = if (speed > 0.0) {
                                String.format(Locale.US, "%.2fx", speed)
                            } else {
                                ""
                            }

                            _uiState.update { state ->
                                state.copy(
                                    progress = state.progress.copy(
                                        progressFraction = fraction,
                                        percentText = pct,
                                        timeText = timeDisplay,
                                        speedText = speedDisplay
                                    )
                                )
                            }
                        }
                    )

                    val returnCode = session.returnCode
                    when {
                        ReturnCode.isCancel(returnCode) -> {
                            wasCancelled = true
                            break
                        }
                        ReturnCode.isSuccess(returnCode) -> {
                            val savedPath = MediaStoreSaver.saveToMediaStore(
                                context = app,
                                sourceFile = tempOutput,
                                displayName = outDisplayName,
                                extension = outExt,
                                isAudioOnly = isAudioOnly
                            )
                            savedPaths.add(savedPath)
                        }
                        else -> {
                            failureMessage = logTail
                                .takeLast(12)
                                .joinToString("\n")
                                .ifBlank { session.failStackTrace ?: "FFmpeg exited with code $returnCode" }
                            break
                        }
                    }
                } catch (e: Exception) {
                    failureMessage = e.localizedMessage ?: e.toString()
                    break
                } finally {
                    tempOutput.delete()
                }
            }

            val destinationFolder = if (isAudioOnly) "Music/MediaForge" else "Movies/MediaForge"
            val banner = when {
                wasCancelled -> CompletionBannerState(
                    isSuccess = false,
                    title = "Encode cancelled",
                    subtitle = if (savedPaths.isNotEmpty()) {
                        "${savedPaths.size} file(s) saved before cancellation."
                    } else {
                        "No files were saved."
                    }
                )
                failureMessage != null -> CompletionBannerState(
                    isSuccess = false,
                    title = "Encode failed",
                    subtitle = "Check FFmpeg flags or input streams.",
                    errorLog = failureMessage
                )
                else -> CompletionBannerState(
                    isSuccess = true,
                    title = if (savedPaths.size == 1) "Saved to $destinationFolder" else "Saved ${savedPaths.size} files",
                    subtitle = savedPaths.joinToString("\n")
                )
            }

            _uiState.update { state ->
                state.copy(
                    progress = EncodeProgressState(),
                    completionBanner = banner
                )
            }
        }
    }

    fun cancelEncode() {
        val sessionId = _uiState.value.progress.currentSessionId
        if (sessionId != null) {
            FFmpegKit.cancel(sessionId)
        } else {
            FFmpegKit.cancel()
        }
        encodeJob?.cancel()
    }

    private suspend fun runFfmpegSession(
        args: Array<String>,
        onSessionStarted: (Long) -> Unit,
        onLogLine: (String) -> Unit,
        onStatistics: (timeMs: Double, speed: Double) -> Unit
    ): FFmpegSession = suspendCancellableCoroutine { continuation ->
        lateinit var session: FFmpegSession
        session = FFmpegKit.executeWithArgumentsAsync(
            args,
            { completedSession ->
                if (continuation.isActive) {
                    continuation.resume(completedSession)
                }
            },
            { log ->
                log.message?.trim()?.takeIf { it.isNotEmpty() }?.let(onLogLine)
            },
            { statistics ->
                onStatistics(statistics.time, statistics.speed)
            }
        )
        onSessionStarted(session.sessionId)
        continuation.invokeOnCancellation {
            FFmpegKit.cancel(session.sessionId)
        }
    }

    private fun updateSettings(transform: (EncodeSettings) -> EncodeSettings) {
        _uiState.update { state ->
            val nextSettings = transform(state.settings)
            val syncedSettings = if (nextSettings.editFlagsEnabled && nextSettings.presetMode != state.settings.presetMode) {
                nextSettings.copy(
                    customFlags = FfmpegCommandBuilder.buildFlags(nextSettings, state.av1Encoder)
                )
            } else {
                nextSettings
            }
            applyCommandPreview(state.copy(settings = syncedSettings))
        }
    }

    private fun refreshCommandPreview() {
        _uiState.update { applyCommandPreview(it) }
    }

    private fun applyCommandPreview(state: MediaConverterUiState): MediaConverterUiState {
        val generated = FfmpegCommandBuilder.buildFlags(state.settings, state.av1Encoder)
        val preview = FfmpegCommandBuilder.buildPreviewCommand(
            item = state.selectedFiles.firstOrNull(),
            settings = state.settings,
            av1Encoder = state.av1Encoder
        )
        return state.copy(
            generatedFlags = generated,
            commandPreview = preview
        )
    }

    private fun formatProgressTime(currentMs: Long, totalMs: Long?): String {
        val currentFormatted = formatElapsed(currentMs)
        return if (totalMs != null && totalMs > 0L) {
            "$currentFormatted / ${formatElapsed(totalMs)}"
        } else {
            currentFormatted
        }
    }

    private fun formatElapsed(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}

package com.mediaforge.app.inspect

import android.net.Uri

data class InspectedContainerInfo(
    val fileName: String,
    val extension: String,
    val format: String,
    val sizeBytes: Long,
    val durationFormatted: String,
    val bitrateFormatted: String
)

data class InspectedVideoStream(
    val index: Long,
    val codec: String,
    val resolution: String,
    val frameRate: String,
    val pixelFormatAndDepth: String,
    val bitrate: String?
)

data class InspectedAudioStream(
    val index: Long,
    val codec: String,
    val channels: String,
    val sampleRate: String,
    val bitrate: String?,
    val language: String?,
    val title: String?
)

data class InspectedSubtitleStream(
    val index: Long,
    val codec: String,
    val language: String?,
    val title: String?
)

data class InspectedMediaReport(
    val uri: Uri,
    val container: InspectedContainerInfo,
    val videoStreams: List<InspectedVideoStream>,
    val audioStreams: List<InspectedAudioStream>,
    val subtitleStreams: List<InspectedSubtitleStream>
)

data class MediaInspectUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val report: InspectedMediaReport? = null
)

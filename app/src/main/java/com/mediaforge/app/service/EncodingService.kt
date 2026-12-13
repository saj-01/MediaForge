package com.mediaforge.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.arthenica.ffmpegkit.Statistics
import com.mediaforge.app.MainActivity
import com.mediaforge.app.R
import com.mediaforge.app.converter.CompletionBannerState
import com.mediaforge.app.converter.EncodeProgressState
import com.mediaforge.app.converter.EncodingRepository
import com.mediaforge.app.converter.FfmpegCommandBuilder
import com.mediaforge.app.converter.MediaStoreSaver
import com.mediaforge.app.converter.PendingEncodeJob
import com.mediaforge.app.converter.PresetMode
import com.mediaforge.app.converter.SavedMediaResult
import com.mediaforge.app.converter.SelectedMediaItem
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

class EncodingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var notificationManager: NotificationManager

    private var batchJob: Job? = null

    @Volatile
    private var isCancelRequested = false

    @Volatile
    private var activeSessionId: Long? = null

    @Volatile
    private var activeTempFile: File? = null

    @Volatile
    private var lastNotifyUpdateMs = 0L

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                handleCancelRequest()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val job = EncodingRepository.consumePendingJob()
                if (job == null || job.files.isEmpty()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }

                startForegroundCompat(
                    buildProgressNotification(
                        queuePosition = "1 of ${job.files.size}",
                        fileName = job.files.first().displayName,
                        detailText = "Preparing...",
                        progressPercent = null
                    )
                )

                if (batchJob?.isActive != true) {
                    isCancelRequested = false
                    batchJob = serviceScope.launch {
                        runBatch(job)
                    }
                }
                return START_NOT_STICKY
            }

            else -> {
                stopSelfSafely()
                return START_NOT_STICKY
            }
        }
    }

    private fun handleCancelRequest() {
        isCancelRequested = true
        val sessionId = activeSessionId
        if (sessionId != null) {
            FFmpegKit.cancel(sessionId)
        } else {
            FFmpegKit.cancel()
        }
        batchJob?.cancel()
        activeTempFile?.delete()
        activeTempFile = null
    }

    private suspend fun runBatch(job: PendingEncodeJob) {
        val savedResults = mutableListOf<SavedMediaResult>()
        var failureMessage: String? = null
        var lastWasAudioOnly = false
        var totalInputBytes = 0L
        var totalOutputBytes = 0L
        val batchStartWallMs = SystemClock.elapsedRealtime()

        EncodingRepository.clearLogs()
        EncodingRepository.clearBanner()
        registerGlobalCallbacks()

        try {
            for ((index, rawItem) in job.files.withIndex()) {
                if (isCancelRequested || !serviceScope.isActive) break

                val queueLabel = "${index + 1} of ${job.files.size}"

                EncodingRepository.updateProgress {
                    EncodeProgressState(
                        isRunning = true,
                        currentIndex = index,
                        totalCount = job.files.size,
                        currentFileName = rawItem.displayName,
                        progressFraction = null,
                        percentText = "",
                        fpsText = "",
                        speedText = "",
                        elapsedText = "00:00",
                        etaText = ""
                    )
                }

                updateNotificationThrottled(
                    queuePosition = queueLabel,
                    fileName = rawItem.displayName,
                    detailText = "Probing media...",
                    progressPercent = null,
                    force = true
                )

                // Separate SAF call for FFprobe duration & stream detection.
                val probedItem = probeWithFreshSaf(rawItem)
                if (isCancelRequested || !serviceScope.isActive) break

                val outExt = FfmpegCommandBuilder.outputExtension(job.settings, probedItem)
                val outDisplayName = FfmpegCommandBuilder.outputFileName(probedItem, job.settings)
                val tempOutput = File(
                    cacheDir,
                    "mediaforge_${System.currentTimeMillis()}_$index.$outExt"
                )
                activeTempFile = tempOutput

                // Separate SAF call for the actual FFmpeg encode command.
                val encodeSafInput = FFmpegKitConfig.getSafParameterForRead(applicationContext, probedItem.uri)
                val args = FfmpegCommandBuilder.buildExecuteArguments(
                    safInputPath = encodeSafInput,
                    outputPath = tempOutput.absolutePath,
                    flags = job.activeFlags
                )

                val durationMs = probedItem.durationMs?.takeIf { it > 0L }
                val encodeStartWallMs = SystemClock.elapsedRealtime()

                EncodingRepository.updateProgress {
                    EncodeProgressState(
                        isRunning = true,
                        currentIndex = index,
                        totalCount = job.files.size,
                        currentFileName = probedItem.displayName,
                        progressFraction = if (durationMs != null) 0f else null,
                        percentText = if (durationMs != null) "0%" else "",
                        fpsText = "",
                        speedText = "",
                        elapsedText = "00:00",
                        etaText = if (durationMs != null) "--:--" else ""
                    )
                }

                val session = executeEncodeWithTelemetry(
                    args = args,
                    queueLabel = queueLabel,
                    fileName = probedItem.displayName,
                    durationMs = durationMs,
                    encodeStartWallMs = encodeStartWallMs
                )

                val returnCode = session.returnCode
                when {
                    isCancelRequested || ReturnCode.isCancel(returnCode) -> {
                        isCancelRequested = true
                        break
                    }

                    ReturnCode.isSuccess(returnCode) -> {
                        val isAudioDest = FfmpegCommandBuilder.isAudioDestination(
                            settings = job.settings,
                            outputExtension = outExt,
                            activeFlags = job.activeFlags
                        )
                        lastWasAudioOnly = isAudioDest
                        val savedResult = MediaStoreSaver.saveToMediaStore(
                            context = applicationContext,
                            sourceFile = tempOutput,
                            displayName = outDisplayName,
                            extension = outExt,
                            isAudioOnly = isAudioDest
                        )
                        savedResults.add(savedResult)
                        if (probedItem.sizeBytes > 0L) {
                            totalInputBytes += probedItem.sizeBytes
                        }
                        totalOutputBytes += savedResult.sizeBytes
                    }

                    else -> {
                        EncodingRepository.flushLogs()
                        failureMessage = EncodingRepository.recentLogTail(12)
                            .ifBlank { session.failStackTrace ?: "FFmpeg exited with code $returnCode" }
                        break
                    }
                }
            }
        } catch (e: Exception) {
            if (!isCancelRequested) {
                EncodingRepository.flushLogs()
                failureMessage = e.localizedMessage ?: e.toString()
            }
        } finally {
            activeTempFile?.delete()
            activeTempFile = null
            activeSessionId = null
            unregisterGlobalCallbacks()
            EncodingRepository.flushLogs()

            val destinationFolder = if (lastWasAudioOnly) "Music/MediaForge" else "Movies/MediaForge"
            val latestSaved = savedResults.lastOrNull()
            val totalElapsedMs = (SystemClock.elapsedRealtime() - batchStartWallMs).coerceAtLeast(0L)
            val elapsedSummary = "Elapsed ${formatElapsed(totalElapsedMs)}"
            val sizeSummary = buildSizeComparisonSummary(
                inputBytes = totalInputBytes,
                outputBytes = totalOutputBytes,
                isLosslessRemux = (!job.settings.editFlagsEnabled && job.settings.presetMode == PresetMode.REMUX_MKV) ||
                    job.activeFlags.contains("-c copy")
            )
            val banner = when {
                isCancelRequested -> CompletionBannerState(
                    isSuccess = false,
                    title = "Encode cancelled",
                    subtitle = if (savedResults.isNotEmpty()) {
                        "${savedResults.size} file(s) saved before cancellation."
                    } else {
                        "No files were saved."
                    },
                    elapsedText = elapsedSummary,
                    outputUri = latestSaved?.uri,
                    outputMimeType = latestSaved?.mimeType
                )

                failureMessage != null -> CompletionBannerState(
                    isSuccess = false,
                    title = "Encode failed",
                    subtitle = "Check Console Logs or FFmpeg flags.",
                    elapsedText = elapsedSummary,
                    errorLog = failureMessage
                )

                else -> CompletionBannerState(
                    isSuccess = true,
                    title = if (savedResults.size == 1) "Saved to $destinationFolder" else "Saved ${savedResults.size} files",
                    subtitle = savedResults.joinToString("\n") { it.displayPath },
                    sizeComparisonText = sizeSummary,
                    elapsedText = elapsedSummary,
                    outputUri = latestSaved?.uri,
                    outputMimeType = latestSaved?.mimeType
                )
            }

            if (!isCancelRequested && failureMessage == null && latestSaved != null) {
                postCompletionNotification(banner, latestSaved)
            }

            EncodingRepository.completeWithBanner(banner)
            stopSelfSafely()
        }
    }

    private fun probeWithFreshSaf(item: SelectedMediaItem): SelectedMediaItem {
        val probeSaf = runCatching {
            FFmpegKitConfig.getSafParameterForRead(applicationContext, item.uri)
        }.getOrNull() ?: return item

        val infoSession = runCatching {
            FFprobeKit.getMediaInformation(probeSaf)
        }.getOrNull() ?: return item

        val info = infoSession.mediaInformation ?: return item
        val durationMs = info.duration
            ?.toDoubleOrNull()
            ?.let { (it * 1000.0).toLong() }
            ?.takeIf { it > 0L }
            ?: item.durationMs
        val audioCodec = info.streams
            ?.firstOrNull { it.type?.equals("audio", ignoreCase = true) == true }
            ?.codec
            ?: item.audioCodec

        val infoSize = info.size?.toLongOrNull()?.takeIf { it > 0L }
        val resolvedSize = if (item.sizeBytes > 0L) item.sizeBytes else (infoSize ?: 0L)

        return item.copy(
            sizeBytes = resolvedSize,
            durationMs = durationMs,
            audioCodec = audioCodec
        )
    }

    private suspend fun executeEncodeWithTelemetry(
        args: Array<String>,
        queueLabel: String,
        fileName: String,
        durationMs: Long?,
        encodeStartWallMs: Long
    ): FFmpegSession {
        val latestStats = AtomicReference<Statistics?>(null)

        val tickerJob = serviceScope.launch {
            while (isActive && !isCancelRequested) {
                delay(500L)
                publishTelemetry(
                    queueLabel = queueLabel,
                    fileName = fileName,
                    durationMs = durationMs,
                    encodeStartWallMs = encodeStartWallMs,
                    stats = latestStats.get(),
                    forceNotify = false
                )
            }
        }

        try {
            FFmpegKitConfig.enableStatisticsCallback { statistics ->
                val expectedId = activeSessionId
                if (expectedId == null || statistics.sessionId == expectedId) {
                    latestStats.set(statistics)
                    publishTelemetry(
                        queueLabel = queueLabel,
                        fileName = fileName,
                        durationMs = durationMs,
                        encodeStartWallMs = encodeStartWallMs,
                        stats = statistics,
                        forceNotify = false
                    )
                }
            }

            return suspendCancellableCoroutine { continuation ->
                val session = FFmpegKit.executeWithArgumentsAsync(args) { completedSession ->
                    activeSessionId = null
                    if (continuation.isActive) {
                        continuation.resume(completedSession)
                    }
                }
                activeSessionId = session.sessionId
                EncodingRepository.updateProgress { it.copy(currentSessionId = session.sessionId) }

                continuation.invokeOnCancellation {
                    FFmpegKit.cancel(session.sessionId)
                }
            }
        } finally {
            tickerJob.cancel()
            FFmpegKitConfig.enableStatisticsCallback(null)
        }
    }

    private fun publishTelemetry(
        queueLabel: String,
        fileName: String,
        durationMs: Long?,
        encodeStartWallMs: Long,
        stats: Statistics?,
        forceNotify: Boolean
    ) {
        val elapsedMs = (SystemClock.elapsedRealtime() - encodeStartWallMs).coerceAtLeast(0L)
        val elapsedText = formatElapsed(elapsedMs)

        val statsTimeMs = stats?.time?.takeIf { it >= 0.0 } ?: 0.0
        val fraction = if (durationMs != null && durationMs > 0L) {
            (statsTimeMs / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            null
        }
        val percentInt = fraction?.let { (it * 100f).roundToInt().coerceIn(0, 100) }
        val percentText = percentInt?.let { "$it%" } ?: ""

        val fpsText = stats?.videoFps
            ?.takeIf { it > 0f }
            ?.let { String.format(Locale.US, "%.1f fps", it) }
            ?: ""

        val speedValue = stats?.speed?.takeIf { it > 0.0 }
        val speedText = speedValue?.let { String.format(Locale.US, "%.2fx", it) } ?: ""

        val etaText = if (durationMs != null && durationMs > 0L && statsTimeMs > 0.0) {
            val remainingMediaMs = (durationMs - statsTimeMs).coerceAtLeast(0.0)
            val etaMs = when {
                speedValue != null && speedValue > 0.05 -> (remainingMediaMs / speedValue).toLong()
                fraction != null && fraction > 0.01f -> ((elapsedMs / fraction) * (1f - fraction)).toLong()
                else -> null
            }
            etaMs?.let { formatElapsed(it) } ?: ""
        } else {
            ""
        }

        EncodingRepository.updateProgress { current ->
            if (!current.isRunning) return@updateProgress current
            current.copy(
                progressFraction = fraction,
                percentText = percentText,
                fpsText = fpsText,
                speedText = speedText,
                elapsedText = elapsedText,
                etaText = etaText
            )
        }

        val detailParts = buildList {
            if (percentText.isNotEmpty()) add(percentText)
            if (speedText.isNotEmpty()) add(speedText)
            if (etaText.isNotEmpty()) {
                add("ETA $etaText")
            } else {
                add("$elapsedText elapsed")
            }
        }
        updateNotificationThrottled(
            queuePosition = queueLabel,
            fileName = fileName,
            detailText = detailParts.joinToString(" • "),
            progressPercent = percentInt,
            force = forceNotify
        )
    }

    private fun registerGlobalCallbacks() {
        FFmpegKitConfig.enableLogCallback { log ->
            log.message?.let(EncodingRepository::appendLog)
        }
    }

    private fun unregisterGlobalCallbacks() {
        FFmpegKitConfig.enableLogCallback(null)
        FFmpegKitConfig.enableStatisticsCallback(null)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val progressChannel = NotificationChannel(
                CHANNEL_ID,
                "Media encoding",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress for active MediaForge conversions"
                setShowBadge(false)
            }
            val completeChannel = NotificationChannel(
                COMPLETE_CHANNEL_ID,
                "Completed encodes",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifies when an encode finishes"
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(progressChannel)
            notificationManager.createNotificationChannel(completeChannel)
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun updateNotificationThrottled(
        queuePosition: String,
        fileName: String,
        detailText: String,
        progressPercent: Int?,
        force: Boolean
    ) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastNotifyUpdateMs < NOTIFY_THROTTLE_MS) return
        lastNotifyUpdateMs = now
        val notification = buildProgressNotification(queuePosition, fileName, detailText, progressPercent)
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildProgressNotification(
        queuePosition: String,
        fileName: String,
        detailText: String,
        progressPercent: Int?
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, EncodingService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            REQUEST_CANCEL,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mediaforge)
            .setContentTitle("MediaForge • $queuePosition")
            .setContentText("$fileName • $detailText")
            .setSubText(fileName)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$fileName\n$detailText"))
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, "Cancel", cancelPendingIntent)

        if (progressPercent != null) {
            builder.setProgress(100, progressPercent, false)
        } else {
            builder.setProgress(0, 0, true)
        }

        return builder.build()
    }

    private fun postCompletionNotification(
        banner: CompletionBannerState,
        latestSaved: SavedMediaResult
    ) {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_COMPLETE,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, COMPLETE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mediaforge)
            .setContentTitle(banner.title)
            .setContentText(latestSaved.displayPath)
            .setStyle(NotificationCompat.BigTextStyle().bigText(banner.subtitle))
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .setSilent(true)

        latestSaved.uri?.let { outputUri ->
            val openMediaPendingIntent = PendingIntent.getBroadcast(
                this,
                REQUEST_OPEN_MEDIA,
                OpenMediaReceiver.createIntent(this, outputUri, latestSaved.mimeType),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Open", openMediaPendingIntent)
        }

        notificationManager.notify(COMPLETION_NOTIFICATION_ID, builder.build())
    }

    private fun stopSelfSafely() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        unregisterGlobalCallbacks()
        activeTempFile?.delete()
        activeTempFile = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildSizeComparisonSummary(
        inputBytes: Long,
        outputBytes: Long,
        isLosslessRemux: Boolean
    ): String? {
        if (outputBytes <= 0L) return null
        val afterText = Formatter.formatShortFileSize(applicationContext, outputBytes)
        if (inputBytes <= 0L) return "Output $afterText"

        val beforeText = Formatter.formatShortFileSize(applicationContext, inputBytes)
        val deltaPercent = (((outputBytes - inputBytes).toDouble() / inputBytes.toDouble()) * 100.0).roundToInt()

        val tag = when {
            isLosslessRemux && abs(deltaPercent) <= 2 -> "Lossless remux"
            deltaPercent < 0 -> "$deltaPercent%"
            deltaPercent > 0 -> "+$deltaPercent%"
            else -> "0%"
        }
        return "$beforeText → $afterText ($tag)"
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

    companion object {
        private const val CHANNEL_ID = "mediaforge_encoding"
        private const val COMPLETE_CHANNEL_ID = "mediaforge_completed"
        private const val NOTIFICATION_ID = 1001
        private const val COMPLETION_NOTIFICATION_ID = 1002
        private const val REQUEST_OPEN = 2001
        private const val REQUEST_CANCEL = 2002
        private const val REQUEST_OPEN_COMPLETE = 2003
        private const val REQUEST_OPEN_MEDIA = 2004
        private const val NOTIFY_THROTTLE_MS = 450L

        private const val ACTION_START = "com.mediaforge.app.action.START_ENCODE"
        private const val ACTION_CANCEL = "com.mediaforge.app.action.CANCEL_ENCODE"

        fun startIntent(context: Context): Intent {
            return Intent(context, EncodingService::class.java).apply {
                action = ACTION_START
            }
        }

        fun cancelIntent(context: Context): Intent {
            return Intent(context, EncodingService::class.java).apply {
                action = ACTION_CANCEL
            }
        }
    }
}

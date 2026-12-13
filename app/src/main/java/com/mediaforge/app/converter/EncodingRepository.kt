package com.mediaforge.app.converter

import java.util.ArrayDeque
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object EncodingRepository {

    private const val MAX_CONSOLE_LINES = 500
    private const val LOG_BATCH_INTERVAL_MS = 200L

    private val bufferLock = Any()
    private val incomingQueue = ConcurrentLinkedQueue<String>()
    private val logRingBuffer = ArrayDeque<LogLine>(MAX_CONSOLE_LINES)
    private val nextLineId = AtomicLong(0L)
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var pendingJob: PendingEncodeJob? = null

    private val _encodeState = MutableStateFlow(EncodeJobSnapshot())
    val encodeState: StateFlow<EncodeJobSnapshot> = _encodeState.asStateFlow()

    private val _consoleLogs = MutableStateFlow<List<LogLine>>(emptyList())
    val consoleLogs: StateFlow<List<LogLine>> = _consoleLogs.asStateFlow()

    init {
        repoScope.launch {
            while (isActive) {
                delay(LOG_BATCH_INTERVAL_MS)
                drainIncomingToStateFlow()
            }
        }
    }

    fun setPendingJob(job: PendingEncodeJob) {
        synchronized(bufferLock) {
            pendingJob = job
        }
    }

    fun consumePendingJob(): PendingEncodeJob? {
        synchronized(bufferLock) {
            val job = pendingJob
            pendingJob = null
            return job
        }
    }

    fun updateProgress(transform: (EncodeProgressState) -> EncodeProgressState) {
        _encodeState.update { snapshot ->
            snapshot.copy(progress = transform(snapshot.progress))
        }
    }

    fun completeWithBanner(banner: CompletionBannerState) {
        flushLogs()
        _encodeState.value = EncodeJobSnapshot(
            progress = EncodeProgressState(),
            completionBanner = banner
        )
    }

    fun clearBanner() {
        _encodeState.update { snapshot ->
            snapshot.copy(completionBanner = null)
        }
    }

    fun clearLogs() {
        incomingQueue.clear()
        synchronized(bufferLock) {
            logRingBuffer.clear()
        }
        _consoleLogs.value = emptyList()
    }

    fun appendLog(rawMessage: String) {
        rawMessage
            .lineSequence()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
            .forEach { incomingQueue.add(it) }
    }

    fun flushLogs() {
        drainIncomingToStateFlow()
    }

    fun recentLogTail(count: Int = 12): String {
        drainIncomingToStateFlow()
        val snapshot = synchronized(bufferLock) { logRingBuffer.toList() }
        return snapshot.takeLast(count).joinToString("\n") { it.text }
    }

    private fun drainIncomingToStateFlow() {
        if (incomingQueue.isEmpty()) return

        val drained = mutableListOf<String>()
        while (true) {
            val line = incomingQueue.poll() ?: break
            drained.add(line)
        }
        if (drained.isEmpty()) return

        val snapshot = synchronized(bufferLock) {
            for (text in drained) {
                if (logRingBuffer.size >= MAX_CONSOLE_LINES) {
                    logRingBuffer.removeFirst()
                }
                logRingBuffer.addLast(LogLine(id = nextLineId.incrementAndGet(), text = text))
            }
            logRingBuffer.toList()
        }
        _consoleLogs.value = snapshot
    }
}

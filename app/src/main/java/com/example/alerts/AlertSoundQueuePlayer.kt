package com.example.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import android.util.Log
import com.example.R
import com.example.data.model.AlertAudioDiagnosticLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.PriorityQueue
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AlertSoundKind(val priority: Int, val labelUk: String) {
    ALERT_START(priority = 100, labelUk = "Червона тривога"),
    ALERT_YELLOW(priority = 95, labelUk = "Жовта тривога"),
    ALERT_CLEAR(priority = 90, labelUk = "Відбій"),
    TARGET_EVENT(priority = 50, labelUk = "Ціль")
}

private data class QueuedSoundRequest(
    val eventKey: String,
    val kind: AlertSoundKind,
    val volumePercent: Int,
    val customUrl: String,
    val enqueuedAtMillis: Long,
    val isTest: Boolean = false
) : Comparable<QueuedSoundRequest> {
    override fun compareTo(other: QueuedSoundRequest): Int {
        val p = other.kind.priority.compareTo(this.kind.priority)
        return if (p != 0) p else this.enqueuedAtMillis.compareTo(other.enqueuedAtMillis)
    }
}

/**
 * Low-latency preloaded air-raid alert audio player with:
 * - Three studio-normalized bundled formats:
 *   1) Primary: res/raw/alert_start.ogg (red siren+voice), alert_yellow.ogg (yellow siren+voice), alert_clear.ogg (chime+voice)
 *   2) Fallback: assets/audio/alert_start.m4a, alert_yellow.m4a, alert_clear.m4a (AAC-LC 48 kHz)
 * - Optional admin-configured custom URL cache override (no app release required)
 * - Last-resort synthesized emergency tone + diagnostic log if both files fail
 * - Transient AudioFocus ducking (API 24+) and strict priority single-channel queue
 *   (ALERT_START > ALERT_YELLOW > ALERT_CLEAR > TARGET_EVENT) guaranteeing ZERO overlap and ZERO duplicate firing per eventKey.
 */
class AlertSoundQueuePlayer(private val context: Context) {

    companion object {
        private const val TAG = "AlertSoundPlayer"
        private const val MAX_DEDUP_KEYS = 200
        private const val MAX_DIAG_LOGS = 40
    }

    private val appCtx = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val queueLock = Any()
    private val priorityQueue = PriorityQueue<QueuedSoundRequest>()
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)
    private val playedEventKeys = LinkedHashSet<String>()

    @Volatile private var activePlayer: MediaPlayer? = null
    @Volatile private var preloadedStart: MediaPlayer? = null
    @Volatile private var preloadedYellow: MediaPlayer? = null
    @Volatile private var preloadedClear: MediaPlayer? = null
    @Volatile private var startFormat: String = "OGG"
    @Volatile private var yellowFormat: String = "OGG"
    @Volatile private var clearFormat: String = "OGG"

    private val _diagnostics = MutableStateFlow<List<AlertAudioDiagnosticLog>>(emptyList())
    val diagnostics: StateFlow<List<AlertAudioDiagnosticLog>> = _diagnostics.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _lastPlayedLabel = MutableStateFlow<String?>(null)
    val lastPlayedLabel: StateFlow<String?> = _lastPlayedLabel.asStateFlow()

    init {
        preloadAll()
        startQueueWorker()
    }

    fun isSystemSoundMuted(): Boolean {
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val alarmVol = runCatching { am.getStreamVolume(AudioManager.STREAM_ALARM) }.getOrDefault(1)
        val ringerMode = runCatching { am.ringerMode }.getOrDefault(AudioManager.RINGER_MODE_NORMAL)
        return alarmVol == 0 || ringerMode == AudioManager.RINGER_MODE_SILENT
    }

    fun preloadAll(customAlertUrl: String = "", customClearUrl: String = "") {
        scope.launch {
            preloadedStart?.let { runCatching { it.release() } }
            preloadedYellow?.let { runCatching { it.release() } }
            preloadedClear?.let { runCatching { it.release() } }
            val startRes = createPreparedPlayer(AlertSoundKind.ALERT_START, customAlertUrl)
            preloadedStart = startRes.first
            startFormat = startRes.second
            val yellowRes = createPreparedPlayer(AlertSoundKind.ALERT_YELLOW, "")
            preloadedYellow = yellowRes.first
            yellowFormat = yellowRes.second
            val clearRes = createPreparedPlayer(AlertSoundKind.ALERT_CLEAR, customClearUrl)
            preloadedClear = clearRes.first
            clearFormat = clearRes.second
            logDiag(
                event = "PRELOAD",
                format = "red=$startFormat, yellow=$yellowFormat, clear=$clearFormat",
                level = if (preloadedStart != null && preloadedYellow != null && preloadedClear != null) "INFO" else "WARN",
                message = "Предзавантажено: червона=$startFormat (${if (preloadedStart != null) "OK" else "FALLBACK"}), жовта=$yellowFormat (${if (preloadedYellow != null) "OK" else "FALLBACK"}), відбій=$clearFormat (${if (preloadedClear != null) "OK" else "FALLBACK"})"
            )
        }
    }

    fun enqueueAlertStart(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false
    ): Boolean = enqueue(AlertSoundKind.ALERT_START, eventKey, volumePercent, customUrl, isTest)

    fun enqueueAlertYellow(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false
    ): Boolean = enqueue(AlertSoundKind.ALERT_YELLOW, eventKey, volumePercent, customUrl, isTest)

    fun enqueueAlertClear(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false
    ): Boolean = enqueue(AlertSoundKind.ALERT_CLEAR, eventKey, volumePercent, customUrl, isTest)

    fun stopAll() {
        synchronized(queueLock) {
            priorityQueue.clear()
        }
        runCatching { activePlayer?.stop() }
        _isPlaying.value = false
    }

    private fun enqueue(
        kind: AlertSoundKind,
        eventKey: String,
        volumePercent: Int,
        customUrl: String,
        isTest: Boolean
    ): Boolean {
        synchronized(queueLock) {
            if (!isTest) {
                if (playedEventKeys.contains(eventKey)) {
                    logDiag(kind.name, "DEDUP", "INFO", "Пропущено дубль звуку: $eventKey")
                    return false
                }
                playedEventKeys.add(eventKey)
                while (playedEventKeys.size > MAX_DEDUP_KEYS) {
                    val first = playedEventKeys.iterator().next()
                    playedEventKeys.remove(first)
                }
            }
            priorityQueue.add(
                QueuedSoundRequest(
                    eventKey = eventKey,
                    kind = kind,
                    volumePercent = volumePercent.coerceIn(0, 100),
                    customUrl = customUrl.trim(),
                    enqueuedAtMillis = System.currentTimeMillis(),
                    isTest = isTest
                )
            )
        }
        wakeSignal.trySend(Unit)
        return true
    }

    private fun startQueueWorker() {
        scope.launch {
            while (true) {
                wakeSignal.receive()
                while (true) {
                    val next = synchronized(queueLock) { priorityQueue.poll() } ?: break
                    if (next.volumePercent <= 0) continue
                    _isPlaying.value = true
                    _lastPlayedLabel.value = "${next.kind.labelUk} (${if (next.isTest) "тест" else "сигнал"})"
                    try {
                        playRequestBlocking(next)
                    } catch (e: Exception) {
                        Log.e(TAG, "Playback error for ${next.kind}: ${e.message}", e)
                        logDiag(next.kind.name, "ERROR", "ERROR", "Помилка відтворення: ${e.message}")
                    } finally {
                        _isPlaying.value = false
                    }
                }
            }
        }
    }

    private suspend fun playRequestBlocking(req: QueuedSoundRequest) {
        val gain = (req.volumePercent / 100f).coerceIn(0.0f, 1.0f)
        val cachedPreloaded = if (req.customUrl.isBlank()) {
            when (req.kind) {
                AlertSoundKind.ALERT_START -> preloadedStart.also { preloadedStart = null }
                AlertSoundKind.ALERT_YELLOW -> preloadedYellow.also { preloadedYellow = null }
                AlertSoundKind.ALERT_CLEAR -> preloadedClear.also { preloadedClear = null }
                AlertSoundKind.TARGET_EVENT -> null
            }
        } else null

        val cachedFormat = when (req.kind) {
            AlertSoundKind.ALERT_START -> startFormat
            AlertSoundKind.ALERT_YELLOW -> yellowFormat
            AlertSoundKind.ALERT_CLEAR -> clearFormat
            AlertSoundKind.TARGET_EVENT -> "NONE"
        }

        val (player, format) = if (cachedPreloaded != null) {
            cachedPreloaded to cachedFormat
        } else {
            createPreparedPlayer(req.kind, req.customUrl)
        }

        if (player == null) {
            logDiag(
                req.kind.name,
                "SYNTH_FALLBACK",
                "WARN",
                "Аудіофайл недоступний — використано запасний синтезований сигнал"
            )
            val focusToken = acquireAlertAudioFocus()
            try {
                playEmergencySynthTone(req.kind, gain)
            } finally {
                abandonAlertAudioFocus(focusToken)
            }
            return
        }

        val focusToken = acquireAlertAudioFocus()
        activePlayer = player
        try {
            player.setVolume(gain, gain)
            suspendCancellableCoroutine<Unit> { cont ->
                player.setOnCompletionListener {
                    if (cont.isActive) cont.resume(Unit)
                }
                player.setOnErrorListener { _, what, extra ->
                    logDiag(req.kind.name, format, "ERROR", "MediaPlayer error what=$what extra=$extra")
                    if (cont.isActive) cont.resume(Unit)
                    true
                }
                runCatching {
                    player.seekTo(0)
                    player.start()
                    logDiag(
                        req.kind.name,
                        format,
                        "INFO",
                        "Відтворено «${req.kind.labelUk}» ($format, гучність ${req.volumePercent}%)"
                    )
                }.onFailure { err ->
                    logDiag(req.kind.name, format, "ERROR", "Start failed: ${err.message}")
                    if (cont.isActive) cont.resume(Unit)
                }
                cont.invokeOnCancellation {
                    runCatching { player.stop() }
                }
            }
        } finally {
            activePlayer = null
            runCatching { player.release() }
            abandonAlertAudioFocus(focusToken)
            // Immediately re-preload next instance so subsequent alert starts instantaneously
            scope.launch {
                val refreshed = createPreparedPlayer(req.kind, req.customUrl)
                when (req.kind) {
                    AlertSoundKind.ALERT_START -> {
                        preloadedStart = refreshed.first
                        startFormat = refreshed.second
                    }
                    AlertSoundKind.ALERT_YELLOW -> {
                        preloadedYellow = refreshed.first
                        yellowFormat = refreshed.second
                    }
                    AlertSoundKind.ALERT_CLEAR -> {
                        preloadedClear = refreshed.first
                        clearFormat = refreshed.second
                    }
                    AlertSoundKind.TARGET_EVENT -> Unit
                }
            }
        }
    }

    private fun acquireAlertAudioFocus(): Any? {
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(focusAttrs)
                    .setWillPauseWhenDucked(false)
                    .build()
                am.requestAudioFocus(req)
                req
            } else {
                @Suppress("DEPRECATION")
                val listener = AudioManager.OnAudioFocusChangeListener { }
                @Suppress("DEPRECATION")
                am.requestAudioFocus(listener, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                listener
            }
        }.getOrNull()
    }

    private fun abandonAlertAudioFocus(token: Any?) {
        if (token == null) return
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && token is AudioFocusRequest) {
                am.abandonAudioFocusRequest(token)
            } else if (token is AudioManager.OnAudioFocusChangeListener) {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(token)
            }
        }
    }

    private suspend fun createPreparedPlayer(
        kind: AlertSoundKind,
        customUrl: String
    ): Pair<MediaPlayer?, String> = withContext(Dispatchers.IO) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // 1. Optional admin-replaced remote audio URL (cached to internal files dir)
        if (customUrl.startsWith("https://")) {
            val cached = downloadAndCacheAudio(kind, customUrl)
            if (cached != null) {
                buildPreparedFromPath(cached.absolutePath, attrs)?.let { return@withContext it to "CUSTOM_URL" }
            }
        }

        // 2. Primary bundled OGG Vorbis (res/raw/*.ogg, studio-normalized with siren intros on yellow/red)
        val rawResId = when (kind) {
            AlertSoundKind.ALERT_START -> R.raw.alert_start
            AlertSoundKind.ALERT_YELLOW -> R.raw.alert_yellow
            else -> R.raw.alert_clear
        }
        buildPreparedFromRaw(rawResId, attrs)?.let { return@withContext it to "OGG_VORBIS" }

        // 3. Fallback bundled AAC-LC M4A (assets/audio/*.m4a, studio-normalized)
        val assetPath = when (kind) {
            AlertSoundKind.ALERT_START -> "audio/alert_start.m4a"
            AlertSoundKind.ALERT_YELLOW -> "audio/alert_yellow.m4a"
            else -> "audio/alert_clear.m4a"
        }
        buildPreparedFromAsset(assetPath, attrs)?.let { return@withContext it to "M4A_AAC" }

        null to "NONE"
    }

    private fun buildPreparedFromRaw(rawResId: Int, attrs: AudioAttributes): MediaPlayer? = runCatching {
        val afd = appCtx.resources.openRawResourceFd(rawResId) ?: return null
        afd.use { fd ->
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                prepare()
            }
        }
    }.getOrNull()

    private fun buildPreparedFromAsset(assetPath: String, attrs: AudioAttributes): MediaPlayer? = runCatching {
        appCtx.assets.openFd(assetPath).use { fd ->
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                prepare()
            }
        }
    }.getOrNull()

    private fun buildPreparedFromPath(path: String, attrs: AudioAttributes): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setAudioAttributes(attrs)
            setDataSource(path)
            prepare()
        }
    }.getOrNull()

    private fun downloadAndCacheAudio(kind: AlertSoundKind, url: String): File? = runCatching {
        val dir = File(appCtx.filesDir, "custom_alert_audio").apply { mkdirs() }
        val hash = url.hashCode().toUInt().toString(16)
        val out = File(dir, "${kind.name.lowercase()}_$hash.audio")
        if (out.exists() && out.length() > 4096) return@runCatching out
        val req = Request.Builder().url(url).build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val bytes = resp.body?.bytes() ?: return@runCatching null
            if (bytes.size < 4096 || bytes.size > 10 * 1024 * 1024) return@runCatching null
            out.writeBytes(bytes)
            out
        }
    }.onFailure {
        logDiag(kind.name, "CUSTOM_URL", "WARN", "Не вдалося завантажити звук за URL: ${it.message}")
    }.getOrNull()

    private fun playEmergencySynthTone(kind: AlertSoundKind, gain: Float) {
        val sr = 24000
        val durMs = when (kind) {
            AlertSoundKind.ALERT_START -> 1400
            AlertSoundKind.ALERT_YELLOW -> 1200
            else -> 900
        }
        val total = (sr * durMs) / 1000
        val buf = ShortArray(total)
        var phase = 0.0
        for (i in 0 until total) {
            val t = i.toDouble() / sr
            val progress = t / (durMs / 1000.0)
            val freq = when (kind) {
                AlertSoundKind.ALERT_START -> 520.0 + 380.0 * (0.5 - 0.5 * cos(2.0 * PI * 2.0 * progress))
                AlertSoundKind.ALERT_YELLOW -> 380.0 + 220.0 * (0.5 - 0.5 * cos(2.0 * PI * 1.5 * progress))
                else -> if (progress < 0.5) 523.25 else 659.25
            }
            phase += 2.0 * PI * freq / sr
            val fade = when {
                progress < 0.06 -> progress / 0.06
                progress > 0.88 -> (1.0 - progress) / 0.12
                else -> 1.0
            }.coerceIn(0.0, 1.0)
            buf[i] = (sin(phase) * fade * gain * 0.65 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sr)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(buf.size * 2)
            .build()
        try {
            track.write(buf, 0, buf.size)
            track.play()
            Thread.sleep(durMs + 80L)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun logDiag(event: String, format: String, level: String, message: String) {
        val entry = AlertAudioDiagnosticLog(
            timestampMillis = System.currentTimeMillis(),
            event = event,
            formatUsed = format,
            level = level,
            message = message
        )
        _diagnostics.value = (listOf(entry) + _diagnostics.value).take(MAX_DIAG_LOGS)
        if (level == "ERROR") Log.e(TAG, message) else Log.i(TAG, message)
    }

    fun release() {
        stopAll()
        runCatching { preloadedStart?.release() }
        runCatching { preloadedYellow?.release() }
        runCatching { preloadedClear?.release() }
        preloadedStart = null
        preloadedYellow = null
        preloadedClear = null
    }
}

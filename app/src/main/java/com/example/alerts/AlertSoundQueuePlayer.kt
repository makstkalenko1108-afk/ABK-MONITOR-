package com.example.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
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
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.PriorityQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

enum class AlertSoundKind(val priority: Int, val labelUk: String) {
    ALERT_START(priority = 100, labelUk = "Червона тривога"),
    ALERT_YELLOW(priority = 95, labelUk = "Жовта тривога"),
    ALERT_CLEAR(priority = 90, labelUk = "Відбій"),
    TARGET_EVENT(priority = 50, labelUk = "Ціль")
}

object AlertSpeechFormatter {
    private val abbreviations = listOf(
        Regex("""(?<![\p{L}\p{N}])м\.\s*""", RegexOption.IGNORE_CASE) to "місто ",
        Regex("""(?<![\p{L}\p{N}])с\.\s*""", RegexOption.IGNORE_CASE) to "село ",
        Regex("""(?<![\p{L}\p{N}])смт\.?\s*""", RegexOption.IGNORE_CASE) to "селище ",
        Regex("""(?<![\p{L}\p{N}])р-н(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE) to "район",
        Regex("""(?<![\p{L}\p{N}])обл\.?(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE) to "область",
        Regex("""(?<![\p{L}\p{N}])бпла(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE) to "безпілотник",
        Regex("""(?<![\p{L}\p{N}])каб(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE) to "керована авіабомба",
        Regex("""(?<![\p{L}\p{N}])кабів(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE) to "керованих авіабомб",
        Regex("""(?<![\p{L}\p{N}])пс(?=\s*[«"])""", RegexOption.IGNORE_CASE) to "підстанція",
        Regex("""(?<![\p{L}\p{N}])гес(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE) to "гідроелектростанція",
        Regex("""(?<![\p{L}\p{N}])тес(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE) to "теплоелектростанція",
        Regex("""(?<![\p{L}\p{N}])ппо(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE) to "протиповітряна оборона"
    )

    fun normalizeForSpeech(raw: String): String {
        var text = raw.trim()
        for ((regex, replacement) in abbreviations) {
            text = regex.replace(text, replacement)
        }
        return text
            .replace(Regex("""[•→←↑↓↗↖↘↙]"""), ", ")
            .replace(Regex("""\s{2,}"""), " ")
            .replace(" ,", ",")
            .trim()
    }

    fun buildAlertPhrase(kind: AlertSoundKind, regionName: String? = null): String {
        val cleanRegion = regionName
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { normalizeForSpeech(it) }

        return when (kind) {
            AlertSoundKind.ALERT_START -> if (cleanRegion != null) {
                "Увага! Червона повітряна тривога, $cleanRegion. Негайно пройдіть в укриття."
            } else {
                "Увага! Червона повітряна тривога. Негайно пройдіть в укриття."
            }
            AlertSoundKind.ALERT_YELLOW -> if (cleanRegion != null) {
                "Увага! Жовта тривога, $cleanRegion. Підвищена небезпека безпілотників. Будьте уважні."
            } else {
                "Увага! Жовта тривога. Підвищена небезпека безпілотників. Будьте уважні."
            }
            AlertSoundKind.ALERT_CLEAR -> if (cleanRegion != null) {
                "Відбій повітряної тривоги, $cleanRegion. Небезпека минула."
            } else {
                "Відбій повітряної тривоги. Небезпека минула."
            }
            AlertSoundKind.TARGET_EVENT -> cleanRegion ?: "Увага, нова повітряна ціль."
        }
    }
}

private data class QueuedSoundRequest(
    val eventKey: String,
    val kind: AlertSoundKind,
    val volumePercent: Int,
    val customUrl: String,
    val regionName: String?,
    val enqueuedAtMillis: Long,
    val isTest: Boolean = false
) : Comparable<QueuedSoundRequest> {
    override fun compareTo(other: QueuedSoundRequest): Int {
        val p = other.kind.priority.compareTo(this.kind.priority)
        return if (p != 0) p else this.enqueuedAtMillis.compareTo(other.enqueuedAtMillis)
    }
}

/**
 * Low-latency preloaded air-raid alert player combining authentic civil-defense sirens
 * with the user's recorded Ukrainian voice announcements:
 * - Primary: res/raw/alert_start.ogg (red siren + voice), alert_yellow.ogg (yellow siren + voice), alert_clear.ogg (chime + voice)
 * - Fallback: assets/audio/alert_start.m4a, alert_yellow.m4a, alert_clear.m4a (AAC-LC 48 kHz)
 * - Optional admin-configured custom HTTPS URL override
 * - Last-resort Ukrainian TTS fallback if bundled media fails to prepare
 * - Transient AudioFocus ducking (API 24+) and strict priority single-channel queue
 *   (ALERT_START > ALERT_YELLOW > ALERT_CLEAR > TARGET_EVENT) guaranteeing zero overlap and zero duplicates.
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
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val queueLock = Any()
    private val priorityQueue = PriorityQueue<QueuedSoundRequest>()
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)
    private val playedEventKeys = LinkedHashSet<String>()

    @Volatile private var activePlayer: MediaPlayer? = null
    @Volatile private var preloadedStart: MediaPlayer? = null
    @Volatile private var preloadedYellow: MediaPlayer? = null
    @Volatile private var preloadedClear: MediaPlayer? = null
    @Volatile private var startFormat: String = "OGG_VORBIS"
    @Volatile private var yellowFormat: String = "OGG_VORBIS"
    @Volatile private var clearFormat: String = "OGG_VORBIS"

    @Volatile private var tts: TextToSpeech? = null
    private val ttsReady = AtomicBoolean(false)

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
                message = "Сирена + голос готові: червона=$startFormat, жовта=$yellowFormat, відбій=$clearFormat"
            )
        }
    }

    fun enqueueAlertStart(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false,
        regionName: String? = null
    ): Boolean = enqueue(AlertSoundKind.ALERT_START, eventKey, volumePercent, customUrl, regionName, isTest)

    fun enqueueAlertYellow(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false,
        regionName: String? = null
    ): Boolean = enqueue(AlertSoundKind.ALERT_YELLOW, eventKey, volumePercent, customUrl, regionName, isTest)

    fun enqueueAlertClear(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false,
        regionName: String? = null
    ): Boolean = enqueue(AlertSoundKind.ALERT_CLEAR, eventKey, volumePercent, customUrl, regionName, isTest)

    fun stopAll() {
        synchronized(queueLock) {
            priorityQueue.clear()
        }
        runCatching { activePlayer?.stop() }
        runCatching { tts?.stop() }
        _isPlaying.value = false
    }

    private fun enqueue(
        kind: AlertSoundKind,
        eventKey: String,
        volumePercent: Int,
        customUrl: String,
        regionName: String?,
        isTest: Boolean
    ): Boolean {
        synchronized(queueLock) {
            if (!isTest) {
                if (playedEventKeys.contains(eventKey)) {
                    logDiag(kind.name, "DEDUP", "INFO", "Пропущено дубль сигналу: $eventKey")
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
                    regionName = regionName,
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
                    _lastPlayedLabel.value = "${next.kind.labelUk} (${if (next.isTest) "тест" else "сирена+голос"})"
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

        if (player != null) {
            playMediaPlayerBlocking(player, gain, req, format)
            // Re-preload next instance right after playback so subsequent alerts start instantaneously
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
            return
        }

        // Last-resort Ukrainian TTS fallback if bundled media files ever fail to open
        logDiag(req.kind.name, "TTS_FALLBACK", "WARN", "Аудіофайл недоступний — використано запасний голос")
        val focusToken = acquireAlertAudioFocus()
        try {
            if (tts == null) initFallbackTts()
            val phrase = AlertSpeechFormatter.buildAlertPhrase(req.kind, req.regionName)
            speakFallbackBlocking(phrase, gain, req.kind)
        } finally {
            abandonAlertAudioFocus(focusToken)
        }
    }

    private suspend fun playMediaPlayerBlocking(
        player: MediaPlayer,
        gain: Float,
        req: QueuedSoundRequest,
        format: String
    ) {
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
        }
    }

    private suspend fun createPreparedPlayer(
        kind: AlertSoundKind,
        customUrl: String
    ): Pair<MediaPlayer?, String> = withContext(Dispatchers.IO) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        // 1. Optional admin-replaced remote HTTPS audio override
        if (customUrl.startsWith("https://")) {
            val cached = downloadAndCacheAudio(kind, customUrl)
            if (cached != null) {
                buildPreparedFromPath(cached.absolutePath, attrs)?.let { return@withContext it to "CUSTOM_URL" }
            }
        }

        // 2. Primary bundled OGG Vorbis (user's voice recording mixed with civil-defense siren / all-clear chime)
        val rawResId = when (kind) {
            AlertSoundKind.ALERT_START -> R.raw.alert_start
            AlertSoundKind.ALERT_YELLOW -> R.raw.alert_yellow
            else -> R.raw.alert_clear
        }
        buildPreparedFromRaw(rawResId, attrs)?.let { return@withContext it to "OGG_SIREN_VOICE" }

        // 3. Fallback bundled AAC-LC M4A (same siren + voice mix)
        val assetPath = when (kind) {
            AlertSoundKind.ALERT_START -> "audio/alert_start.m4a"
            AlertSoundKind.ALERT_YELLOW -> "audio/alert_yellow.m4a"
            else -> "audio/alert_clear.m4a"
        }
        buildPreparedFromAsset(assetPath, attrs)?.let { return@withContext it to "M4A_SIREN_VOICE" }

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
        logDiag(kind.name, "CUSTOM_URL", "WARN", "Не вдалося завантажити аудіофайл: ${it.message}")
    }.getOrNull()

    private fun initFallbackTts() {
        runCatching {
            var engineRef: TextToSpeech? = null
            val listener = TextToSpeech.OnInitListener { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val instance = engineRef ?: return@OnInitListener
                    runCatching {
                        val ukUa = Locale.forLanguageTag("uk-UA")
                        if (instance.isLanguageAvailable(ukUa) >= TextToSpeech.LANG_AVAILABLE) {
                            instance.setLanguage(ukUa)
                        }
                        val best = instance.voices
                            ?.filter { it.locale?.language.equals("uk", ignoreCase = true) }
                            ?.maxByOrNull { v ->
                                (if (!v.isNetworkConnectionRequired) 100 else 0) +
                                    if (v.quality >= Voice.QUALITY_HIGH) 50 else 0
                            }
                        if (best != null) instance.voice = best
                        instance.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        ttsReady.set(true)
                    }
                }
            }
            engineRef = TextToSpeech(appCtx, listener, "com.google.android.tts")
            tts = engineRef
        }
    }

    private suspend fun speakFallbackBlocking(phrase: String, gain: Float, kind: AlertSoundKind) {
        val engine = tts ?: return
        var waits = 0
        while (!ttsReady.get() && waits < 12) {
            kotlinx.coroutines.delay(150L)
            waits++
        }
        if (!ttsReady.get()) return
        withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                val uttId = "abk_fb_${kind.name}_${System.currentTimeMillis()}"
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(Unit)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(Unit)
                    }
                })
                val params = Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, gain.coerceIn(0.15f, 1.0f))
                }
                engine.speak(phrase, TextToSpeech.QUEUE_ADD, params, uttId)
                cont.invokeOnCancellation { runCatching { engine.stop() } }
            }
        }
    }

    private fun acquireAlertAudioFocus(): Any? {
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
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
        runCatching { tts?.shutdown() }
        preloadedStart = null
        preloadedYellow = null
        preloadedClear = null
        tts = null
        ttsReady.set(false)
    }
}

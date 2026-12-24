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
    val customPhrase: String?,
    val enqueuedAtMillis: Long,
    val isTest: Boolean = false
) : Comparable<QueuedSoundRequest> {
    override fun compareTo(other: QueuedSoundRequest): Int {
        val p = other.kind.priority.compareTo(this.kind.priority)
        return if (p != 0) p else this.enqueuedAtMillis.compareTo(other.enqueuedAtMillis)
    }
}

/**
 * Voice-only air-raid alert announcer with strict priority single-channel queue
 * (ALERT_START > ALERT_YELLOW > ALERT_CLEAR > TARGET_EVENT):
 * - Speaks clear Ukrainian voice announcements via on-device TextToSpeech (no harsh sirens/beeps).
 * - Optional admin-configured custom HTTPS voice clip override if explicitly provided.
 * - Transient AudioFocus ducking (API 24+) and strict deduplication per eventKey.
 */
class AlertSoundQueuePlayer(private val context: Context) {

    companion object {
        private const val TAG = "AlertVoicePlayer"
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
    @Volatile private var tts: TextToSpeech? = null
    private val ttsReady = AtomicBoolean(false)
    @Volatile private var activeVoiceName: String = "VOICE_TTS"
    @Volatile private var cachedCustomStartUrl: String = ""
    @Volatile private var cachedCustomClearUrl: String = ""

    private val _diagnostics = MutableStateFlow<List<AlertAudioDiagnosticLog>>(emptyList())
    val diagnostics: StateFlow<List<AlertAudioDiagnosticLog>> = _diagnostics.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _lastPlayedLabel = MutableStateFlow<String?>(null)
    val lastPlayedLabel: StateFlow<String?> = _lastPlayedLabel.asStateFlow()

    init {
        initTextToSpeech(preferGoogleEngine = true)
        startQueueWorker()
    }

    fun isSystemSoundMuted(): Boolean {
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val alarmVol = runCatching { am.getStreamVolume(AudioManager.STREAM_ALARM) }.getOrDefault(1)
        val ringerMode = runCatching { am.ringerMode }.getOrDefault(AudioManager.RINGER_MODE_NORMAL)
        return alarmVol == 0 || ringerMode == AudioManager.RINGER_MODE_SILENT
    }

    fun preloadAll(customAlertUrl: String = "", customClearUrl: String = "") {
        cachedCustomStartUrl = customAlertUrl.trim()
        cachedCustomClearUrl = customClearUrl.trim()
        scope.launch {
            if (tts == null) {
                initTextToSpeech(preferGoogleEngine = true)
            }
            if (cachedCustomStartUrl.startsWith("https://")) {
                downloadAndCacheAudio(AlertSoundKind.ALERT_START, cachedCustomStartUrl)
            }
            if (cachedCustomClearUrl.startsWith("https://")) {
                downloadAndCacheAudio(AlertSoundKind.ALERT_CLEAR, cachedCustomClearUrl)
            }
            logDiag(
                event = "PRELOAD",
                format = "VOICE_ONLY ($activeVoiceName)",
                level = "INFO",
                message = "Голосові сповіщення готові (режим без сирени, голос: $activeVoiceName)"
            )
        }
    }

    fun enqueueAlertStart(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false,
        regionName: String? = null
    ): Boolean = enqueue(AlertSoundKind.ALERT_START, eventKey, volumePercent, customUrl, regionName, null, isTest)

    fun enqueueAlertYellow(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false,
        regionName: String? = null
    ): Boolean = enqueue(AlertSoundKind.ALERT_YELLOW, eventKey, volumePercent, customUrl, regionName, null, isTest)

    fun enqueueAlertClear(
        eventKey: String,
        volumePercent: Int,
        customUrl: String = "",
        isTest: Boolean = false,
        regionName: String? = null
    ): Boolean = enqueue(AlertSoundKind.ALERT_CLEAR, eventKey, volumePercent, customUrl, regionName, null, isTest)

    fun stopAll() {
        synchronized(queueLock) {
            priorityQueue.clear()
        }
        runCatching { activePlayer?.stop() }
        runCatching { tts?.stop() }
        _isPlaying.value = false
    }

    private fun initTextToSpeech(preferGoogleEngine: Boolean) {
        runCatching {
            var engineRef: TextToSpeech? = null
            val listener = TextToSpeech.OnInitListener { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val instance = engineRef ?: return@OnInitListener
                    runCatching {
                        val ukUa = Locale.forLanguageTag("uk-UA")
                        val uk = Locale.forLanguageTag("uk")
                        val langResult = when {
                            instance.isLanguageAvailable(ukUa) >= TextToSpeech.LANG_AVAILABLE ->
                                instance.setLanguage(ukUa)
                            instance.isLanguageAvailable(uk) >= TextToSpeech.LANG_AVAILABLE ->
                                instance.setLanguage(uk)
                            else -> instance.setLanguage(Locale.getDefault())
                        }
                        if (langResult != TextToSpeech.LANG_NOT_SUPPORTED) {
                            selectBestUkrainianVoice(instance)
                            instance.setSpeechRate(0.96f)
                            instance.setPitch(1.02f)
                            instance.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                            ttsReady.set(true)
                            logDiag("TTS_READY", activeVoiceName, "INFO", "Голосовий рушій готовий: $activeVoiceName")
                        } else if (preferGoogleEngine) {
                            runCatching { instance.shutdown() }
                            initTextToSpeech(preferGoogleEngine = false)
                        }
                    }
                } else if (preferGoogleEngine) {
                    runCatching { engineRef?.shutdown() }
                    initTextToSpeech(preferGoogleEngine = false)
                }
            }
            engineRef = if (preferGoogleEngine) {
                TextToSpeech(appCtx, listener, "com.google.android.tts")
            } else {
                TextToSpeech(appCtx, listener)
            }
            tts = engineRef
        }.onFailure {
            if (preferGoogleEngine) initTextToSpeech(preferGoogleEngine = false)
        }
    }

    private fun selectBestUkrainianVoice(instance: TextToSpeech) {
        runCatching {
            val voices = instance.voices ?: return@runCatching
            val ukVoices = voices.filter { it.locale?.language.equals("uk", ignoreCase = true) }
            if (ukVoices.isEmpty()) return@runCatching
            val best = ukVoices.maxByOrNull { v ->
                var score = 0
                if (v.locale?.country.equals("UA", ignoreCase = true)) score += 200
                if (!v.isNetworkConnectionRequired) score += 160
                score += when (v.quality) {
                    Voice.QUALITY_VERY_HIGH -> 120
                    Voice.QUALITY_HIGH -> 90
                    Voice.QUALITY_NORMAL -> 45
                    else -> 10
                }
                val lower = v.name.lowercase(Locale.US)
                if (lower.contains("-x-") || lower.contains("neural") || lower.contains("wavenet")) score += 30
                if (v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true) score -= 120
                score
            }
            if (best != null) {
                instance.voice = best
                activeVoiceName = best.name
            }
        }
    }

    private fun enqueue(
        kind: AlertSoundKind,
        eventKey: String,
        volumePercent: Int,
        customUrl: String,
        regionName: String?,
        customPhrase: String?,
        isTest: Boolean
    ): Boolean {
        synchronized(queueLock) {
            if (!isTest) {
                if (playedEventKeys.contains(eventKey)) {
                    logDiag(kind.name, "DEDUP", "INFO", "Пропущено дубль голосу: $eventKey")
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
                    customPhrase = customPhrase,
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
                    _lastPlayedLabel.value = "${next.kind.labelUk} (${if (next.isTest) "голос, тест" else "голос"})"
                    try {
                        playRequestBlocking(next)
                    } catch (e: Exception) {
                        Log.e(TAG, "Voice playback error for ${next.kind}: ${e.message}", e)
                        logDiag(next.kind.name, "ERROR", "ERROR", "Помилка голосового відтворення: ${e.message}")
                    } finally {
                        _isPlaying.value = false
                    }
                }
            }
        }
    }

    private suspend fun playRequestBlocking(req: QueuedSoundRequest) {
        val gain = (req.volumePercent / 100f).coerceIn(0.0f, 1.0f)

        // 1. Optional admin-replaced custom HTTPS voice clip
        if (req.customUrl.startsWith("https://")) {
            val customPlayer = withContext(Dispatchers.IO) {
                val cached = downloadAndCacheAudio(req.kind, req.customUrl) ?: return@withContext null
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                buildPreparedFromPath(cached.absolutePath, attrs)
            }
            if (customPlayer != null) {
                playMediaPlayerBlocking(customPlayer, gain, req, "CUSTOM_URL")
                return
            }
        }

        // 2. Primary voice-only Ukrainian TTS announcement (NO synthetic siren or beep)
        val phrase = req.customPhrase?.takeIf { it.isNotBlank() }
            ?.let { AlertSpeechFormatter.normalizeForSpeech(it) }
            ?: AlertSpeechFormatter.buildAlertPhrase(req.kind, req.regionName)

        if (tts == null) {
            initTextToSpeech(preferGoogleEngine = true)
        }
        val focusToken = acquireAlertAudioFocus()
        try {
            val spoke = speakBlocking(phrase, gain, req.kind)
            if (spoke) {
                logDiag(
                    req.kind.name,
                    "VOICE_TTS",
                    "INFO",
                    "Озвучено «${req.kind.labelUk}» (${req.volumePercent}%): $phrase"
                )
            } else {
                logDiag(
                    req.kind.name,
                    "TTS_WAIT",
                    "WARN",
                    "Голосовий рушій ще ініціалізується — сирену вимкнено"
                )
            }
        } finally {
            abandonAlertAudioFocus(focusToken)
        }
    }

    private suspend fun speakBlocking(phrase: String, gain: Float, kind: AlertSoundKind): Boolean {
        val engine = tts ?: return false
        // Wait briefly if TTS is still binding on cold start
        var waits = 0
        while (!ttsReady.get() && waits < 12) {
            kotlinx.coroutines.delay(150L)
            waits++
        }
        if (!ttsReady.get()) return false

        val completed = withTimeoutOrNull(14_000L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val baseId = "abk_voice_${kind.name}_${System.currentTimeMillis()}"
                val segments = phrase.split(Regex("""(?<=[.!?;])\s+"""))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .ifEmpty { listOf(phrase) }
                val finalUttId = "${baseId}_${segments.lastIndex}"

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == finalUttId && cont.isActive) cont.resume(true)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == finalUttId && cont.isActive) cont.resume(false)
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId == finalUttId && cont.isActive) cont.resume(false)
                    }
                })

                val params = Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, gain.coerceIn(0.15f, 1.0f))
                }
                val queued = runCatching {
                    segments.forEachIndexed { idx, segment ->
                        val uttId = "${baseId}_$idx"
                        engine.speak(segment, TextToSpeech.QUEUE_ADD, params, uttId)
                        if (idx < segments.lastIndex) {
                            engine.playSilentUtterance(160L, TextToSpeech.QUEUE_ADD, "${baseId}_p_$idx")
                        }
                    }
                    true
                }.getOrDefault(false)
                if (!queued && cont.isActive) cont.resume(false)

                cont.invokeOnCancellation {
                    runCatching { engine.stop() }
                }
            }
        }
        return completed == true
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
                player.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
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
                cont.invokeOnCancellation { runCatching { player.stop() } }
            }
        } finally {
            activePlayer = null
            runCatching { player.release() }
            abandonAlertAudioFocus(focusToken)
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
        logDiag(kind.name, "CUSTOM_URL", "WARN", "Не вдалося завантажити голосовий файл: ${it.message}")
    }.getOrNull()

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
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady.set(false)
    }
}

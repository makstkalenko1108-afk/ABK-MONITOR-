package com.example.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AlertSettings
import com.example.data.model.AlertSoundProfile
import com.example.data.model.HomeLocation
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class RadarAlertEngine(private val context: Context) {

    companion object {
        const val CHANNEL_EMERGENCY = "skyradar_emergency"
        const val CHANNEL_TARGETS = "skyradar_targets"
        const val CHANNEL_MONITOR_STATUS = "skyradar_monitor_status"

        const val PHRASE_REACTIVE_UAV = "Загроза застосування Реактивних БпЛА"
        const val PHRASE_HIGH_SPEED = "Загроза застосування Високошвидкісних цілей"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastAudioPlayMillis = 0L
    private var lastVoicePlayMillis = 0L
    private var lastVoicePhrase: String? = null

    private val ttsReady = AtomicBoolean(false)
    private val pendingSpeech = ConcurrentLinkedQueue<Pair<String, Float>>()
    private var tts: TextToSpeech? = null
    private var activeFocusRequest: Any? = null
    private val activeUtteranceIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        ensureNotificationChannels()
        initTextToSpeech(preferGoogleEngine = true)
    }

    private fun initTextToSpeech(preferGoogleEngine: Boolean) {
        runCatching {
            val appCtx = context.applicationContext
            var engineRef: TextToSpeech? = null
            val listener = TextToSpeech.OnInitListener { status ->
                if (status == TextToSpeech.SUCCESS) {
                    runCatching {
                        val instance = engineRef ?: return@runCatching
                        val ukUa = Locale("uk", "UA")
                        val uk = Locale("uk")
                        val langResult = when {
                            instance.isLanguageAvailable(ukUa) >= TextToSpeech.LANG_AVAILABLE ->
                                instance.setLanguage(ukUa)
                            instance.isLanguageAvailable(uk) >= TextToSpeech.LANG_AVAILABLE ->
                                instance.setLanguage(uk)
                            else -> instance.setLanguage(Locale.getDefault())
                        }
                        if (langResult != TextToSpeech.LANG_NOT_SUPPORTED) {
                            selectBestUkrainianVoice(instance)
                            // Natural, calm, human-like prosody
                            instance.setSpeechRate(0.98f)
                            instance.setPitch(1.03f)
                            instance.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                            instance.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {}
                                override fun onDone(utteranceId: String?) {
                                    if (utteranceId != null) activeUtteranceIds.remove(utteranceId)
                                    if (activeUtteranceIds.isEmpty()) abandonSpeechAudioFocus()
                                }
                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    if (utteranceId != null) activeUtteranceIds.remove(utteranceId)
                                    if (activeUtteranceIds.isEmpty()) abandonSpeechAudioFocus()
                                }
                            })
                            ttsReady.set(true)
                            drainPendingSpeech()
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
            val ukVoices = voices.filter { v ->
                v.locale?.language.equals("uk", ignoreCase = true)
            }
            if (ukVoices.isEmpty()) return@runCatching

            val best = ukVoices.maxByOrNull { v ->
                var score = 0
                if (v.locale?.country.equals("UA", ignoreCase = true)) score += 200
                if (!v.isNetworkConnectionRequired) score += 160
                score += when (v.quality) {
                    android.speech.tts.Voice.QUALITY_VERY_HIGH -> 120
                    android.speech.tts.Voice.QUALITY_HIGH -> 90
                    android.speech.tts.Voice.QUALITY_NORMAL -> 45
                    else -> 10
                }
                val lowerName = v.name.lowercase(Locale.US)
                if (lowerName.contains("-x-") || lowerName.contains("neural") ||
                    lowerName.contains("wavenet") || lowerName.contains("network")
                ) {
                    score += 30
                }
                if (v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true) {
                    score -= 120
                }
                score
            }
            if (best != null) {
                instance.voice = best
            }
        }
    }

    private fun drainPendingSpeech() {
        val engine = tts ?: return
        if (!ttsReady.get()) return
        while (true) {
            val item = pendingSpeech.poll() ?: break
            speakInternal(engine, item.first, item.second)
        }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady.set(false)
        pendingSpeech.clear()
        activeUtteranceIds.clear()
        abandonSpeechAudioFocus()
    }

    fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val emergencyChannel = NotificationChannel(
                CHANNEL_EMERGENCY,
                "Екстрені повітряні загрози",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Критичні попередження про балістику, ракети, тривоги та курс на ваш сектор"
                enableVibration(true)
                setSound(null, null)
            }

            val targetChannel = NotificationChannel(
                CHANNEL_TARGETS,
                "Повітряні цілі та оновлення",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Сповіщення про нові БпЛА, КАБ та відбій тривог"
                setSound(null, null)
            }

            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR_STATUS,
                "Фоновий радар 24/7",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Постійний фоновий моніторинг Telegram-каналів і тривог"
                setShowBadge(false)
                setSound(null, null)
            }

            nm.createNotificationChannel(emergencyChannel)
            nm.createNotificationChannel(targetChannel)
            nm.createNotificationChannel(monitorChannel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun dispatchTargetAlerts(
        newTargets: List<RadarTarget>,
        activatedHomeAlerts: List<Pair<String, RegionAlertState>>,
        clearedRegions: List<String>,
        settings: AlertSettings,
        homeLocation: HomeLocation,
        radarTitle: String
    ) {
        if (newTargets.isEmpty() && activatedHomeAlerts.isEmpty() && clearedRegions.isEmpty()) return

        val explicitReactiveUav = newTargets.firstOrNull {
            it.isReactiveUav && TargetGeoParser.matchesExplicitHomeCityDestination(it, homeLocation)
        }
        val explicitHighSpeed = newTargets.firstOrNull {
            (it.isHighSpeed || it.threatType == ThreatType.BALLISTIC) &&
                TargetGeoParser.matchesExplicitHomeCityDestination(it, homeLocation)
        }
        val ballisticTarget = newTargets.firstOrNull { it.threatType == ThreatType.BALLISTIC }

        val hasCriticalTarget = newTargets.any {
            it.threatType == ThreatType.BALLISTIC ||
                it.threatType == ThreatType.CRUISE_MISSILE ||
                it.threatType == ThreatType.AVIATION
        } || explicitReactiveUav != null || explicitHighSpeed != null
        val hasCriticalRegion = activatedHomeAlerts.any { it.second == RegionAlertState.CRITICAL }
        val hasCritical = hasCriticalTarget || hasCriticalRegion

        // Build calm voice announcement per strict rules
        val voicePhrase: String? = when {
            explicitReactiveUav != null -> PHRASE_REACTIVE_UAV
            explicitHighSpeed != null -> PHRASE_HIGH_SPEED
            ballisticTarget != null -> {
                val origin = ballisticTarget.launchOriginLabel
                if (!origin.isNullOrBlank()) {
                    "Увага. Загроза балістики з району $origin. Пройдіть в укриття."
                } else {
                    "Увага. Загроза балістики. Пройдіть в укриття."
                }
            }
            activatedHomeAlerts.isNotEmpty() -> {
                val (regionName, state) = activatedHomeAlerts.first()
                if (state == RegionAlertState.CRITICAL) {
                    "Повітряна тривога, $regionName. Пройдіть в укриття."
                } else {
                    "Увага, загроза у секторі $regionName."
                }
            }
            clearedRegions.isNotEmpty() -> "Відбій тривоги, ${clearedRegions.first()}."
            else -> null
        }

        // 1. Play gentle tone / sound profile + calm voice announcement
        val shouldPlayTone = settings.soundAlertsEnabled &&
            settings.soundProfile != AlertSoundProfile.SILENT &&
            (newTargets.isNotEmpty() || activatedHomeAlerts.isNotEmpty() || clearedRegions.isNotEmpty())
        val shouldSpeak = settings.voiceAlertsEnabled && voicePhrase != null

        if (shouldPlayTone || shouldSpeak) {
            scope.launch {
                var playedTone = false
                if (shouldPlayTone) {
                    val profile = if (newTargets.isEmpty() && activatedHomeAlerts.isEmpty() && clearedRegions.isNotEmpty()) {
                        AlertSoundProfile.SOFT_CHIME
                    } else {
                        settings.soundProfile
                    }
                    val vol = if (newTargets.isEmpty() && activatedHomeAlerts.isEmpty() && clearedRegions.isNotEmpty()) {
                        (settings.alertVolumePercent * 0.7f).toInt().coerceAtLeast(20)
                    } else {
                        settings.alertVolumePercent
                    }
                    playedTone = playSoundSync(
                        profile = profile,
                        volumePercent = vol,
                        respectSilentMode = settings.respectSilentMode,
                        urgent = hasCritical
                    )
                }
                if (shouldSpeak && voicePhrase != null) {
                    if (playedTone) delay(350L)
                    speakCalm(
                        phrase = voicePhrase,
                        volumePercent = settings.alertVolumePercent,
                        respectSilentMode = settings.respectSilentMode
                    )
                }
            }
        }

        // 2. Post Android system notifications immediately (both foreground & background)
        if (settings.notificationsEnabled && hasNotificationPermission()) {
            activatedHomeAlerts.forEach { (regionName, state) ->
                postRegionAlertNotification(regionName, state, radarTitle)
            }
            newTargets.take(4).forEach { target ->
                postTargetNotification(target, homeLocation, radarTitle)
            }
            if (clearedRegions.isNotEmpty()) {
                postAllClearNotification(clearedRegions, radarTitle)
            }
        }
    }

    fun sendTestNotification(radarTitle: String, homeLabel: String? = null) {
        if (!hasNotificationPermission()) return
        ensureNotificationChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            9001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sectorText = homeLabel?.takeIf { it.isNotBlank() }?.let { " Сектор: $it." }.orEmpty()
        val notification = NotificationCompat.Builder(context, CHANNEL_EMERGENCY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$radarTitle: Тест сповіщення")
            .setContentText("Сповіщення, фон та голосовий сигнал готові.$sectorText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(9001, notification)
        }
    }

    fun playPreview(profile: AlertSoundProfile, volumePercent: Int) {
        if (profile == AlertSoundProfile.SILENT) return
        scope.launch {
            playSoundSync(
                profile = profile,
                volumePercent = volumePercent,
                respectSilentMode = false,
                urgent = profile == AlertSoundProfile.AIR_SIREN,
                bypassCooldown = true
            )
        }
    }

    fun previewVoicePhrase(phrase: String, volumePercent: Int) {
        scope.launch {
            speakCalm(
                phrase = phrase,
                volumePercent = volumePercent,
                respectSilentMode = false,
                bypassCooldown = true
            )
        }
    }

    private fun isDeviceSilent(): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.ringerMode != AudioManager.RINGER_MODE_NORMAL
    }

    private fun speakCalm(
        phrase: String,
        volumePercent: Int,
        respectSilentMode: Boolean,
        bypassCooldown: Boolean = false
    ) {
        if (respectSilentMode && isDeviceSilent()) return
        val now = System.currentTimeMillis()
        if (!bypassCooldown && phrase == lastVoicePhrase && now - lastVoicePlayMillis < 10_000L) return
        if (!bypassCooldown && now - lastVoicePlayMillis < 3_500L) return
        lastVoicePlayMillis = now
        lastVoicePhrase = phrase

        val gain = (volumePercent.coerceIn(20, 100) / 100f)
        val engine = tts
        if (engine != null && ttsReady.get()) {
            speakInternal(engine, phrase, gain)
        } else {
            pendingSpeech.offer(phrase to gain)
            if (tts == null) initTextToSpeech(preferGoogleEngine = true)
        }
    }

    private fun speakInternal(engine: TextToSpeech, phrase: String, gain: Float) {
        runCatching {
            requestSpeechAudioFocus()
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, gain)
            }
            val segments = phrase.split(Regex("(?<=[.!?;])\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf(phrase) }
            val baseId = "abk_${System.currentTimeMillis()}"
            segments.forEachIndexed { idx, segment ->
                val uttId = "${baseId}_$idx"
                activeUtteranceIds.add(uttId)
                engine.speak(segment, TextToSpeech.QUEUE_ADD, params, uttId)
                if (idx < segments.lastIndex) {
                    engine.playSilentUtterance(150L, TextToSpeech.QUEUE_ADD, "${baseId}_pause_$idx")
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun requestSpeechAudioFocus() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = (activeFocusRequest as? android.media.AudioFocusRequest)
                    ?: android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .build()
                        .also { activeFocusRequest = it }
                am.requestAudioFocus(req)
            } else {
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonSpeechAudioFocus() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = activeFocusRequest as? android.media.AudioFocusRequest
                if (req != null) am.abandonAudioFocusRequest(req)
            } else {
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun postRegionAlertNotification(
        regionName: String,
        alertState: RegionAlertState,
        radarTitle: String
    ) {
        val isCritical = alertState == RegionAlertState.CRITICAL
        val channelId = if (isCritical) CHANNEL_EMERGENCY else CHANNEL_TARGETS
        val title = if (isCritical) {
            "ПОВІТРЯНА ТРИВОГА ($regionName)"
        } else {
            "ЗАГРОЗА У СЕКТОРІ ($regionName)"
        }
        val body = "${alertState.labelRu} • Пройдіть в укриття • t.me/UkraineAlarmSignal"
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = ("region_alert_$regionName").hashCode()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(if (isCritical) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    private fun postTargetNotification(
        target: RadarTarget,
        homeLocation: HomeLocation,
        radarTitle: String
    ) {
        val relevance = TargetGeoParser.evaluateHomeRelevance(target, homeLocation)
        val explicitDestMatch = TargetGeoParser.matchesExplicitHomeCityDestination(target, homeLocation)
        val isEmergency = target.threatType == ThreatType.BALLISTIC ||
            target.threatType == ThreatType.CRUISE_MISSILE ||
            target.threatType == ThreatType.AVIATION ||
            relevance.isDirectHit ||
            explicitDestMatch

        val channelId = if (isEmergency) CHANNEL_EMERGENCY else CHANNEL_TARGETS
        val cityNoticePrefix = when {
            explicitDestMatch && target.isReactiveUav -> PHRASE_REACTIVE_UAV
            explicitDestMatch && (target.isHighSpeed || target.threatType == ThreatType.BALLISTIC) -> PHRASE_HIGH_SPEED
            relevance.isDirectHit && homeLocation.isConfigured -> "ДЛЯ ${homeLocation.displayLabel.uppercase()}"
            relevance.isRelevant && homeLocation.isConfigured && relevance.etaMinutes != null ->
                "КУРС НА ${homeLocation.displayLabel.uppercase()} (~${relevance.etaMinutes}хв)"
            target.threatType == ThreatType.BALLISTIC -> "ЗАГРОЗА БАЛІСТИКИ"
            isEmergency -> "ЕКСТРЕНО"
            else -> "ЦІЛЬ"
        }
        val qtyStr = if (target.quantity > 1) " ×${target.quantity}" else ""
        val originStr = target.launchOriginLabel?.let { " • Пуск: $it" }.orEmpty()
        val courseStr = target.headingLabel?.let { " • Курс: $it" }.orEmpty()
        val etaStr = when {
            homeLocation.isConfigured && relevance.reasonRu != null -> " • ${relevance.reasonRu}"
            target.nextApproachingEtaMinutes != null -> {
                val lbl = target.nextApproachingRegionLabel ?: "наступний район"
                " • Тривога ($lbl) ~через ${target.nextApproachingEtaMinutes} хв"
            }
            else -> ""
        }
        val demoTag = if (target.isSimulated) " [ДЕМО]" else ""

        val title = "$cityNoticePrefix$demoTag: ${target.threatType.labelRu}$qtyStr — ${target.locationLabel}"
        val body = "$radarTitle$originStr$courseStr$etaStr"

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = target.id.hashCode()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n${target.latestSummary}"))
            .setPriority(if (isEmergency) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        }
    }

    private fun postAllClearNotification(regions: List<String>, radarTitle: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = 7700 + regions.hashCode()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val joined = regions.take(3).joinToString(", ")
        val notification = NotificationCompat.Builder(context, CHANNEL_TARGETS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$radarTitle: Відбій тривоги")
            .setContentText("Локаційно чисто: $joined")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    private fun playSoundSync(
        profile: AlertSoundProfile,
        volumePercent: Int,
        respectSilentMode: Boolean,
        urgent: Boolean,
        bypassCooldown: Boolean = false
    ): Boolean {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && now - lastAudioPlayMillis < 3500L) return false
        if (respectSilentMode && isDeviceSilent()) return false
        lastAudioPlayMillis = now

        val gain = (volumePercent.coerceIn(20, 100) / 100f)

        return runCatching {
            when (profile) {
                AlertSoundProfile.SOFT_CHIME -> {
                    playSoftChime(gain, urgent = urgent)
                    true
                }
                AlertSoundProfile.SYSTEM_ALARM -> {
                    val uri = RingtoneManager.getDefaultUri(
                        if (urgent) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION
                    ) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    val ringtone = RingtoneManager.getRingtone(context, uri)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && ringtone != null) {
                        ringtone.volume = gain
                    }
                    ringtone?.play()
                    true
                }
                AlertSoundProfile.TACTICAL_BEEP -> {
                    playSynthesizedPing(gain, doublePulse = urgent)
                    true
                }
                AlertSoundProfile.AIR_SIREN -> {
                    playSynthesizedSiren(gain)
                    true
                }
                AlertSoundProfile.SILENT -> false
            }
        }.getOrDefault(false)
    }

    private fun playSoftChime(gain: Float, urgent: Boolean) {
        val sampleRate = 22050
        val durationMs = if (urgent) 720 else 560
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            // Two soft ascending harmonic notes (C5 -> E5 / G5), gentle exponential bell decay
            val note1 = sin(2.0 * PI * 523.25 * t) * exp(-t * 5.2) * 0.65 +
                sin(2.0 * PI * 1046.5 * t) * exp(-t * 8.0) * 0.20
            val t2 = (t - 0.16).coerceAtLeast(0.0)
            val note2 = if (t >= 0.16) {
                sin(2.0 * PI * 659.25 * t2) * exp(-t2 * 4.6) * 0.72 +
                    sin(2.0 * PI * 1318.5 * t2) * exp(-t2 * 7.5) * 0.18
            } else 0.0
            val note3 = if (urgent && t >= 0.34) {
                val t3 = t - 0.34
                sin(2.0 * PI * 783.99 * t3) * exp(-t3 * 4.5) * 0.65
            } else 0.0

            val fadeIn = (t / 0.015).coerceIn(0.0, 1.0)
            val combined = (note1 + note2 + note3) * fadeIn * 0.45
            val sample = (combined * gain * Short.MAX_VALUE).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = false)
    }

    private fun playSynthesizedPing(gain: Float, doublePulse: Boolean) {
        val sampleRate = 22050
        val durationMs = if (doublePulse) 620 else 420
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val freq = when {
                t < 0.14 -> 1180.0
                t < 0.21 -> 0.0
                t < 0.36 -> 1560.0
                doublePulse && t in 0.43..0.58 -> 1560.0
                else -> 0.0
            }
            val env = if (freq > 0.0) {
                val localPos = when {
                    t < 0.14 -> t / 0.14
                    t < 0.36 -> (t - 0.21) / 0.15
                    else -> (t - 0.43) / 0.15
                }.coerceIn(0.0, 1.0)
                sin(PI * localPos)
            } else 0.0

            val sample = (sin(2.0 * PI * freq * t) * env * gain * Short.MAX_VALUE * 0.65).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = doublePulse)
    }

    private fun playSynthesizedSiren(gain: Float) {
        val sampleRate = 22050
        val durationMs = 1250
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)
        var phase = 0.0

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val progress = t / (durationMs / 1000.0)
            val sweep = 0.5 - 0.5 * kotlin.math.cos(2.0 * PI * 1.6 * progress)
            val freq = 460.0 + 400.0 * sweep
            phase += 2.0 * PI * freq / sampleRate

            val fade = when {
                progress < 0.08 -> progress / 0.08
                progress > 0.90 -> (1.0 - progress) / 0.10
                else -> 1.0
            }.coerceIn(0.0, 1.0)

            val sample = (sin(phase) * fade * gain * Short.MAX_VALUE * 0.60).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = true)
    }

    private fun playPcmBuffer(sampleRate: Int, buffer: ShortArray, urgent: Boolean) {
        val byteLen = buffer.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (urgent) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(byteLen)
            .build()

        try {
            track.write(buffer, 0, buffer.size)
            track.play()
            val sleepMs = (buffer.size * 1000L / sampleRate) + 60L
            Thread.sleep(sleepMs)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }
}

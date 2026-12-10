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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AlertSettings
import com.example.data.model.AlertSoundProfile
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

class RadarAlertEngine(private val context: Context) {

    companion object {
        const val CHANNEL_EMERGENCY = "skyradar_emergency"
        const val CHANNEL_TARGETS = "skyradar_targets"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastAudioPlayMillis = 0L

    init {
        ensureNotificationChannels()
    }

    fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val emergencyChannel = NotificationChannel(
                CHANNEL_EMERGENCY,
                "Экстренные воздушные угрозы",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Критические предупреждения о баллистике, ракетах и боевой авиации"
                enableVibration(true)
                setSound(null, null) // Sound handled cleanly by RadarAlertEngine according to user profile & volume
            }

            val targetChannel = NotificationChannel(
                CHANNEL_TARGETS,
                "Воздушные цели и обновления",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Оповещения о новых БпЛА, КАБ и отбое тревог"
                setSound(null, null)
            }

            nm.createNotificationChannel(emergencyChannel)
            nm.createNotificationChannel(targetChannel)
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
        clearedRegions: List<String>,
        settings: AlertSettings,
        radarTitle: String
    ) {
        if (newTargets.isEmpty() && clearedRegions.isEmpty()) return

        val hasCritical = newTargets.any {
            it.threatType == ThreatType.BALLISTIC ||
                it.threatType == ThreatType.CRUISE_MISSILE ||
                it.threatType == ThreatType.AVIATION
        }

        // 1. Play audio alert if enabled
        if (settings.soundAlertsEnabled &&
            settings.soundProfile != AlertSoundProfile.SILENT &&
            newTargets.isNotEmpty()
        ) {
            val profileToPlay = if (hasCritical && settings.soundProfile == AlertSoundProfile.TACTICAL_BEEP) {
                AlertSoundProfile.TACTICAL_BEEP
            } else {
                settings.soundProfile
            }
            playSound(
                profile = profileToPlay,
                volumePercent = settings.alertVolumePercent,
                respectSilentMode = settings.respectSilentMode,
                urgent = hasCritical
            )
        } else if (settings.soundAlertsEnabled &&
            settings.soundProfile != AlertSoundProfile.SILENT &&
            clearedRegions.isNotEmpty()
        ) {
            playSound(
                profile = AlertSoundProfile.TACTICAL_BEEP,
                volumePercent = (settings.alertVolumePercent * 0.7f).toInt().coerceAtLeast(20),
                respectSilentMode = settings.respectSilentMode,
                urgent = false
            )
        }

        // 2. Post Android system notifications if enabled & permitted
        if (settings.notificationsEnabled && hasNotificationPermission()) {
            newTargets.take(4).forEach { target ->
                postTargetNotification(target, radarTitle)
            }
            if (clearedRegions.isNotEmpty()) {
                postAllClearNotification(clearedRegions, radarTitle)
            }
        }
    }

    fun sendTestNotification(radarTitle: String) {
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
        val notification = NotificationCompat.Builder(context, CHANNEL_EMERGENCY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$radarTitle: Тест оповещения")
            .setContentText("Система уведомлений и звуковой сигнализации готова к работе.")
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
        playSound(
            profile = profile,
            volumePercent = volumePercent,
            respectSilentMode = false,
            urgent = profile == AlertSoundProfile.AIR_SIREN,
            bypassCooldown = true
        )
    }

    private fun postTargetNotification(target: RadarTarget, radarTitle: String) {
        val isEmergency = target.threatType == ThreatType.BALLISTIC ||
            target.threatType == ThreatType.CRUISE_MISSILE ||
            target.threatType == ThreatType.AVIATION

        val channelId = if (isEmergency) CHANNEL_EMERGENCY else CHANNEL_TARGETS
        val prefix = if (isEmergency) "ЭКСТРЕННО" else "ЦЕЛЬ"
        val qtyStr = if (target.quantity > 1) " ×${target.quantity}" else ""
        val courseStr = target.headingLabel?.let { " • Курс: $it" }.orEmpty()
        val demoTag = if (target.isSimulated) " [ДЕМО]" else ""

        val title = "$prefix$demoTag: ${target.threatType.labelRu}$qtyStr — ${target.locationLabel}"
        val body = buildString {
            append("$radarTitle$courseStr")
            if (target.corroboratingChannels.isNotEmpty()) {
                append(" • Источники: ${target.corroboratingChannels.take(2).joinToString(", ") { "@$it" }}")
            }
        }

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
            .setContentTitle("$radarTitle: Отбой угрозы")
            .setContentText("Локационно чисто: $joined")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    private fun playSound(
        profile: AlertSoundProfile,
        volumePercent: Int,
        respectSilentMode: Boolean,
        urgent: Boolean,
        bypassCooldown: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && now - lastAudioPlayMillis < 3500L) return
        lastAudioPlayMillis = now

        if (respectSilentMode) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                return
            }
        }

        val gain = (volumePercent.coerceIn(20, 100) / 100f)

        scope.launch {
            runCatching {
                when (profile) {
                    AlertSoundProfile.SYSTEM_ALARM -> {
                        val uri = RingtoneManager.getDefaultUri(
                            if (urgent) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION
                        ) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        val ringtone = RingtoneManager.getRingtone(context, uri)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && ringtone != null) {
                            ringtone.volume = gain
                        }
                        ringtone?.play()
                    }
                    AlertSoundProfile.TACTICAL_BEEP -> playSynthesizedPing(gain, doublePulse = urgent)
                    AlertSoundProfile.AIR_SIREN -> playSynthesizedSiren(gain)
                    AlertSoundProfile.SILENT -> Unit
                }
            }
        }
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
                sin(PI * localPos) // Smooth click-free bell envelope
            } else 0.0

            val sample = (sin(2.0 * PI * freq * t) * env * gain * Short.MAX_VALUE * 0.65).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer)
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
            // Dual-cycle FM siren sweep 460 Hz -> 860 Hz -> 460 Hz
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
        playPcmBuffer(sampleRate, buffer)
    }

    private fun playPcmBuffer(sampleRate: Int, buffer: ShortArray) {
        val byteLen = buffer.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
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

package com.example.stream

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.view.Surface
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground Service (mediaProjection) that captures the radar screen using VirtualDisplay + H.264 MediaCodec
 * and pushes live RTMPS video (+ silent AAC audio) directly to a Telegram Channel stream endpoint.
 */
class TelegramLiveStreamService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var streamJob: Job? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var videoEncoder: MediaCodec? = null
    private var encoderInputSurface: Surface? = null
    private var silentAacEncoder: SilentAacEncoder? = null
    private var rtmpClient: RtmpTlsClient? = null
    private var callbackThread: HandlerThread? = null

    private val stopping = AtomicBoolean(false)

    @Volatile
    private var cachedAvcSequenceHeader: ByteArray? = null

    @Volatile
    private var cachedSps: ByteArray? = null

    @Volatile
    private var cachedPps: ByteArray? = null

    @Volatile
    private var cachedAacSequenceHeader: ByteArray = FlvVideoCodecHelpers.buildAacSequenceHeader()

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopStreamAndSelf(errorMessage = null)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopStreamAndSelf(errorMessage = null)
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    TelegramLiveStreamManager.reset("Не надано дозвіл на захоплення екрана")
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundWithProjectionType("Підготовка трансляції в Telegram…")

                val config = TelegramStreamPreferences.load(this)
                when (val parsed = parseRtmpEndpoint(config.serverUrl, config.streamKey)) {
                    is EndpointParseResult.Invalid -> {
                        TelegramLiveStreamManager.reset(parsed.reason)
                        stopForegroundCompat()
                        stopSelf()
                        return START_NOT_STICKY
                    }
                    is EndpointParseResult.Valid -> {
                        stopping.set(false)
                        startStreamingPipeline(parsed.endpoint, config, resultCode, resultData)
                    }
                }
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startForegroundWithProjectionType(statusText: String) {
        val notification = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startStreamingPipeline(
        endpoint: RtmpEndpoint,
        config: TelegramStreamConfig,
        resultCode: Int,
        resultData: Intent
    ) {
        val (rawWidth, rawHeight) = config.preset.dimensionsFor(config.orientation)
        val width = (rawWidth / 16) * 16
        val height = (rawHeight / 16) * 16
        val fps = config.preset.fps
        val bitrateBps = config.preset.videoBitrateKbps * 1000
        val densityDpi = resources.displayMetrics.densityDpi

        TelegramLiveStreamManager.updateState {
            TelegramStreamState(
                status = TelegramStreamStatus.CONNECTING,
                resolutionLabel = "${width}×${height}",
                fps = fps,
                cleanRadarModeActive = config.cleanRadarMode,
                statusDetail = "Підключення до ${endpoint.host}…"
            )
        }

        // 1. Obtain MediaProjection strictly after startForeground() (Android 14+ requirement)
        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (projectionManager == null) {
            stopStreamAndSelf("Сервіс захоплення екрана недоступний")
            return
        }
        val projection = runCatching {
            projectionManager.getMediaProjection(resultCode, resultData)
        }.getOrNull()
        if (projection == null) {
            stopStreamAndSelf("Не вдалося запустити захоплення екрана")
            return
        }
        mediaProjection = projection

        val cbThread = HandlerThread("abk_stream_cb").apply { start() }
        callbackThread = cbThread
        projection.registerCallback(projectionCallback, Handler(cbThread.looper))

        // 2. Configure H.264 hardware/software MediaCodec with Surface input
        val encoder = createVideoEncoder(width, height, fps, bitrateBps)
        if (encoder == null) {
            stopStreamAndSelf("Кодек H.264 недоступний на цьому пристрої")
            return
        }
        videoEncoder = encoder
        val surface = encoder.createInputSurface()
        encoderInputSurface = surface
        encoder.start()

        // 3. Create VirtualDisplay bound to encoder Surface
        val vd = runCatching {
            projection.createVirtualDisplay(
                "ABK_MONITOR_TG_LIVE",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                surface,
                null,
                Handler(cbThread.looper)
            )
        }.getOrNull()
        if (vd == null) {
            stopStreamAndSelf("Не вдалося створити віртуальний дисплей")
            return
        }
        virtualDisplay = vd

        // 4. Optional silent AAC encoder (zero microphone permission!)
        if (config.includeSilentAudio) {
            val aac = SilentAacEncoder(sampleRate = 44_100, channelCount = 2, bitrateBps = 64_000)
            if (aac.start()) {
                silentAacEncoder = aac
            }
        }

        // 5. Run RTMPS publish & encode pump loop on IO dispatcher
        streamJob?.cancel()
        streamJob = scope.launch {
            val maxReconnectAttempts = 5
            var attempt = 0
            val bufferInfo = MediaCodec.BufferInfo()

            while (isActive && !stopping.get()) {
                var client: RtmpTlsClient? = null
                try {
                    if (attempt > 0) {
                        val waitMs = (attempt * 2_000L).coerceAtMost(8_000L)
                        TelegramLiveStreamManager.updateState {
                            it.copy(
                                status = TelegramStreamStatus.RECONNECTING,
                                reconnectAttempt = attempt,
                                statusDetail = "Повторне підключення ($attempt/$maxReconnectAttempts)…"
                            )
                        }
                        updateNotification("Перепідключення ($attempt/$maxReconnectAttempts)…")
                        delay(waitMs)
                        if (stopping.get() || !isActive) break
                    }

                    client = RtmpTlsClient(endpoint)
                    rtmpClient = client
                    client.connectAndPublish(
                        width = width,
                        height = height,
                        fps = fps,
                        videoBitrateKbps = config.preset.videoBitrateKbps,
                        includeAudio = config.includeSilentAudio
                    )

                    val liveStartWallMillis = System.currentTimeMillis()
                    val sessionStartElapsed = SystemClock.elapsedRealtime()
                    var baseVideoPtsUs = -1L
                    var avcSeqSent = false
                    var aacSeqSent = false
                    var lastAudioTickElapsed = 0L
                    var lastKeepaliveElapsed = 0L
                    var lastTelemetryElapsed = sessionStartElapsed
                    var lastTelemetryBytes = client.totalBytesSent

                    // Request an immediate keyframe so Telegram previews the radar instantly
                    requestKeyFrame(encoder)

                    TelegramLiveStreamManager.updateState {
                        it.copy(
                            status = TelegramStreamStatus.LIVE,
                            errorMessage = null,
                            startedAtMillis = liveStartWallMillis,
                            reconnectAttempt = 0,
                            statusDetail = "В ефірі • ${width}×${height} • натисніть «Почати» у Telegram"
                        )
                    }
                    updateNotification("LIVE • ${width}×${height} • ABK_MONITOR")
                    attempt = 0

                    // If we already cached SPS/PPS from an earlier connection, push headers immediately.
                    val existingAvcSeq = cachedAvcSequenceHeader
                    if (existingAvcSeq != null) {
                        client.sendVideoPacket(existingAvcSeq, 0L)
                        avcSeqSent = true
                        requestKeyFrame(encoder)
                    }
                    if (config.includeSilentAudio) {
                        client.sendAudioPacket(cachedAacSequenceHeader, 0L)
                        aacSeqSent = true
                    }

                    while (isActive && !stopping.get() && client.isConnected) {
                        val nowElapsed = SystemClock.elapsedRealtime()

                        // Drain server PingRequest messages periodically
                        if (nowElapsed - lastKeepaliveElapsed >= 400L) {
                            lastKeepaliveElapsed = nowElapsed
                            client.drainIncomingKeepalives()
                        }

                        // Feed silent AAC every ~23ms when enabled
                        if (config.includeSilentAudio && nowElapsed - lastAudioTickElapsed >= 22L) {
                            lastAudioTickElapsed = nowElapsed
                            val aac = silentAacEncoder
                            if (aac != null) {
                                aac.produceSilentFrames(
                                    onAscReady = { asc ->
                                        val hdr = FlvVideoCodecHelpers.buildAacSequenceHeader(asc)
                                        cachedAacSequenceHeader = hdr
                                        runCatching { client.sendAudioPacket(hdr, 0L) }
                                        aacSeqSent = true
                                    },
                                    onFrameReady = { frameBytes, _ ->
                                        if (!aacSeqSent) {
                                            client.sendAudioPacket(cachedAacSequenceHeader, 0L)
                                            aacSeqSent = true
                                        }
                                        val audioTsMs = (SystemClock.elapsedRealtime() - sessionStartElapsed).coerceAtLeast(0L)
                                        client.sendAudioPacket(FlvVideoCodecHelpers.buildAacRawPacket(frameBytes), audioTsMs)
                                    }
                                )
                            }
                        }

                        // Drain encoded H.264 frames from MediaCodec
                        val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val fmt = encoder.outputFormat
                                val csd0 = fmt.getByteBuffer("csd-0")?.toByteArrayCopy()
                                val csd1 = fmt.getByteBuffer("csd-1")?.toByteArrayCopy()
                                val (sps, pps) = FlvVideoCodecHelpers.extractSpsPps(csd0, csd1)
                                if (sps != null) cachedSps = sps
                                if (pps != null) cachedPps = pps
                                val finalSps = cachedSps
                                val finalPps = cachedPps
                                if (finalSps != null && finalPps != null) {
                                    val seq = FlvVideoCodecHelpers.buildAvcSequenceHeader(finalSps, finalPps)
                                    cachedAvcSequenceHeader = seq
                                    client.sendVideoPacket(seq, 0L)
                                    avcSeqSent = true
                                }
                            }
                            outIdx >= 0 -> {
                                val outBuf = encoder.getOutputBuffer(outIdx)
                                if (outBuf != null && bufferInfo.size > 0) {
                                    val raw = ByteArray(bufferInfo.size)
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    outBuf.get(raw)

                                    val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                    val isKey = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0

                                    if (isConfig || !avcSeqSent) {
                                        val (sps, pps) = FlvVideoCodecHelpers.extractSpsPps(raw)
                                        if (sps != null) cachedSps = sps
                                        if (pps != null) cachedPps = pps
                                        val finalSps = cachedSps
                                        val finalPps = cachedPps
                                        if (finalSps != null && finalPps != null && !avcSeqSent) {
                                            val seq = FlvVideoCodecHelpers.buildAvcSequenceHeader(finalSps, finalPps)
                                            cachedAvcSequenceHeader = seq
                                            client.sendVideoPacket(seq, 0L)
                                            avcSeqSent = true
                                        }
                                    }

                                    if (!isConfig && avcSeqSent) {
                                        if (baseVideoPtsUs < 0L) {
                                            baseVideoPtsUs = bufferInfo.presentationTimeUs
                                        }
                                        val tsMs = ((bufferInfo.presentationTimeUs - baseVideoPtsUs) / 1000L)
                                            .coerceAtLeast(0L)
                                        val avcPacket = FlvVideoCodecHelpers.buildAvcVideoPacket(
                                            annexBFrame = raw,
                                            offset = 0,
                                            length = raw.size,
                                            forceKeyFrame = isKey
                                        )
                                        if (avcPacket != null) {
                                            client.sendVideoPacket(avcPacket, tsMs)
                                        }
                                    }
                                }
                                encoder.releaseOutputBuffer(outIdx, false)
                            }
                        }

                        // Update live bitrate / sent bytes every 1 second
                        val telemetryNow = SystemClock.elapsedRealtime()
                        val deltaMs = telemetryNow - lastTelemetryElapsed
                        if (deltaMs >= 1_000L) {
                            val totalBytes = client.totalBytesSent
                            val deltaBytes = (totalBytes - lastTelemetryBytes).coerceAtLeast(0L)
                            val kbps = ((deltaBytes * 8L) / deltaMs).toInt()
                            lastTelemetryElapsed = telemetryNow
                            lastTelemetryBytes = totalBytes
                            TelegramLiveStreamManager.updateState {
                                it.copy(
                                    sentBytes = totalBytes,
                                    bitrateKbps = kbps
                                )
                            }
                            updateNotification("LIVE • ${kbps} кбіт/с • ${width}×${height}")
                        }
                    }
                } catch (e: IOException) {
                    if (stopping.get()) break
                    attempt++
                    if (attempt > maxReconnectAttempts) {
                        stopStreamAndSelf(e.message?.takeIf { it.isNotBlank() } ?: "Втрачено з'єднання з сервером Telegram")
                        return@launch
                    }
                } catch (e: Throwable) {
                    if (stopping.get()) break
                    stopStreamAndSelf(e.message?.takeIf { it.isNotBlank() } ?: "Помилка трансляції")
                    return@launch
                } finally {
                    runCatching { client?.close() }
                    if (rtmpClient === client) rtmpClient = null
                }
            }
        }
    }

    private fun createVideoEncoder(width: Int, height: Int, fps: Int, bitrateBps: Int): MediaCodec? {
        val tryFormats = listOf(
            MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR,
            MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
        )
        for (bitrateMode in tryFormats) {
            val created = runCatching {
                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                    setInteger(
                        MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                    setInteger(MediaFormat.KEY_BITRATE_MODE, bitrateMode)
                    // Keep emitting frames even when the radar map is temporarily static.
                    setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000L)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
                        setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel31)
                    }
                }
                val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec
            }.getOrNull()
            if (created != null) return created
        }
        return null
    }

    private fun requestKeyFrame(encoder: MediaCodec) {
        val bundle = Bundle().apply {
            putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
        }
        runCatching { encoder.setParameters(bundle) }
    }

    private fun java.nio.ByteBuffer.toByteArrayCopy(): ByteArray {
        val dup = duplicate()
        val arr = ByteArray(dup.remaining())
        dup.get(arr)
        return arr
    }

    private fun stopStreamAndSelf(errorMessage: String?) {
        if (!stopping.compareAndSet(false, true)) return
        cleanupResources()
        TelegramLiveStreamManager.reset(errorMessage)
        stopForegroundCompat()
        stopSelf()
    }

    private fun cleanupResources() {
        streamJob?.cancel()
        streamJob = null

        runCatching { rtmpClient?.close() }
        rtmpClient = null

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { silentAacEncoder?.release() }
        silentAacEncoder = null

        val enc = videoEncoder
        videoEncoder = null
        if (enc != null) {
            runCatching { enc.signalEndOfInputStream() }
            runCatching { enc.stop() }
            runCatching { enc.release() }
        }

        runCatching { encoderInputSurface?.release() }
        encoderInputSurface = null

        val proj = mediaProjection
        mediaProjection = null
        if (proj != null) {
            runCatching { proj.unregisterCallback(projectionCallback) }
            runCatching { proj.stop() }
        }

        callbackThread?.quitSafely()
        callbackThread = null
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Прямий ефір у Telegram",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Статус активної RTMPS-трансляції карти радару"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification(text)) }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            9201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TelegramLiveStreamService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            9202,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_abk_foreground_1796934475854)
            .setContentTitle("ABK_MONITOR • Трансляція ТГ")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, "Зупинити ефір", stopPending)
            .build()
    }

    override fun onDestroy() {
        cleanupResources()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "abk_tg_live_stream"
        private const val NOTIFICATION_ID = 9200
        private const val ACTION_START = "com.example.stream.ACTION_START"
        private const val ACTION_STOP = "com.example.stream.ACTION_STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"

        fun start(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, TelegramLiveStreamService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, TelegramLiveStreamService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}

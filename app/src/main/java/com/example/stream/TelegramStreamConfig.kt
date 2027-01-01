package com.example.stream

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.URI

enum class StreamQualityPreset(
    val id: String,
    val shortLabel: String,
    val description: String,
    val portraitWidth: Int,
    val portraitHeight: Int,
    val fps: Int,
    val videoBitrateKbps: Int
) {
    ECONOMY(
        id = "economy",
        shortLabel = "540p",
        description = "Економ • 540×960 • 24 fps • 1.2 Мбіт/с",
        portraitWidth = 544,
        portraitHeight = 960,
        fps = 24,
        videoBitrateKbps = 1200
    ),
    HD_720P(
        id = "hd720",
        shortLabel = "720p HD",
        description = "Оптимально • 720×1280 • 30 fps • 2.2 Мбіт/с",
        portraitWidth = 720,
        portraitHeight = 1280,
        fps = 30,
        videoBitrateKbps = 2200
    ),
    FHD_1080P(
        id = "fhd1080",
        shortLabel = "1080p",
        description = "Максимум • 1080×1920 • 30 fps • 3.8 Мбіт/с",
        portraitWidth = 1088,
        portraitHeight = 1920,
        fps = 30,
        videoBitrateKbps = 3800
    );

    fun dimensionsFor(orientation: StreamOrientation): Pair<Int, Int> {
        return when (orientation) {
            StreamOrientation.PORTRAIT -> portraitWidth to portraitHeight
            StreamOrientation.LANDSCAPE -> portraitHeight to portraitWidth
        }
    }

    companion object {
        fun fromId(id: String?): StreamQualityPreset =
            entries.firstOrNull { it.id == id } ?: HD_720P
    }
}

enum class StreamOrientation(val id: String, val label: String) {
    PORTRAIT("portrait", "Вертикально"),
    LANDSCAPE("landscape", "Горизонтально");

    companion object {
        fun fromId(id: String?): StreamOrientation =
            entries.firstOrNull { it.id == id } ?: PORTRAIT
    }
}

data class TelegramStreamConfig(
    val serverUrl: String = DEFAULT_SERVER_URL,
    val streamKey: String = "",
    val preset: StreamQualityPreset = StreamQualityPreset.HD_720P,
    val orientation: StreamOrientation = StreamOrientation.PORTRAIT,
    val cleanRadarMode: Boolean = true,
    val includeSilentAudio: Boolean = true
) {
    companion object {
        const val DEFAULT_SERVER_URL = "rtmps://dc4-1.rtmp.t.me/s/"
    }
}

data class RtmpEndpoint(
    val scheme: String,
    val host: String,
    val port: Int,
    val app: String,
    val streamKey: String,
    val isTls: Boolean
) {
    val tcUrl: String
        get() {
            val defaultPort = if (isTls) 443 else 1935
            val portPart = if (port == defaultPort) "" else ":$port"
            return "$scheme://$host$portPart/$app"
        }
}

sealed class EndpointParseResult {
    data class Valid(val endpoint: RtmpEndpoint) : EndpointParseResult()
    data class Invalid(val reason: String) : EndpointParseResult()
}

fun parseRtmpEndpoint(rawServerUrl: String, rawStreamKey: String): EndpointParseResult {
    val cleanUrl = rawServerUrl.trim().replace("\n", "").replace("\r", "").replace(" ", "")
    var cleanKey = rawStreamKey.trim().replace("\n", "").replace("\r", "").replace(" ", "")

    if (cleanUrl.isEmpty()) {
        return EndpointParseResult.Invalid("Вкажіть URL сервера (наприклад, rtmps://dc4-1.rtmp.t.me/s/)")
    }

    val uri = runCatching { URI(cleanUrl) }.getOrNull()
        ?: return EndpointParseResult.Invalid("Некоректний формат URL сервера")

    val scheme = uri.scheme?.lowercase()
        ?: return EndpointParseResult.Invalid("URL має починатися з rtmps:// або rtmp://")
    val isTls = when (scheme) {
        "rtmps" -> true
        "rtmp" -> false
        else -> return EndpointParseResult.Invalid("Підтримуються лише протоколи rtmps:// та rtmp://")
    }

    val host = uri.host?.takeIf { it.isNotBlank() }
        ?: return EndpointParseResult.Invalid("Не знайдено адресу сервера у URL")

    val port = if (uri.port > 0) uri.port else if (isTls) 443 else 1935
    val pathSegments = uri.path.orEmpty()
        .trim('/')
        .split('/')
        .filter { it.isNotBlank() }

    val app: String
    if (cleanKey.isEmpty() && pathSegments.size >= 2) {
        // User pasted the full combined URL (e.g., rtmps://dc4-1.rtmp.t.me/s/<key>) into Server URL field.
        cleanKey = pathSegments.last()
        app = pathSegments.dropLast(1).joinToString("/")
    } else {
        app = if (pathSegments.isEmpty()) "s" else pathSegments.joinToString("/")
    }

    if (cleanKey.isEmpty()) {
        return EndpointParseResult.Invalid("Вкажіть ключ трансляції з Telegram-каналу")
    }

    return EndpointParseResult.Valid(
        RtmpEndpoint(
            scheme = scheme,
            host = host,
            port = port,
            app = app,
            streamKey = cleanKey,
            isTls = isTls
        )
    )
}

enum class TelegramStreamStatus {
    IDLE,
    CONNECTING,
    LIVE,
    RECONNECTING,
    ERROR
}

data class TelegramStreamState(
    val status: TelegramStreamStatus = TelegramStreamStatus.IDLE,
    val errorMessage: String? = null,
    val startedAtMillis: Long = 0L,
    val sentBytes: Long = 0L,
    val bitrateKbps: Int = 0,
    val fps: Int = 0,
    val videoFramesSent: Long = 0L,
    val keyframesSent: Long = 0L,
    val audioFramesSent: Long = 0L,
    val resolutionLabel: String = "",
    val reconnectAttempt: Int = 0,
    val cleanRadarModeActive: Boolean = false,
    val statusDetail: String = "Офлайн",
    val diagnosticLines: List<String> = emptyList()
) {
    val isActive: Boolean
        get() = status == TelegramStreamStatus.CONNECTING ||
            status == TelegramStreamStatus.LIVE ||
            status == TelegramStreamStatus.RECONNECTING
}

object TelegramLiveStreamManager {
    private val _state = MutableStateFlow(TelegramStreamState())
    val state: StateFlow<TelegramStreamState> = _state.asStateFlow()

    internal fun updateState(transform: (TelegramStreamState) -> TelegramStreamState) {
        _state.update(transform)
    }

    fun appendDiagnostic(line: String) {
        _state.update { cur ->
            cur.copy(diagnosticLines = (cur.diagnosticLines + line).takeLast(14))
        }
    }

    internal fun reset(errorMessage: String? = null) {
        _state.update { cur ->
            val keptLogs = if (errorMessage != null) {
                (cur.diagnosticLines + "ERR: $errorMessage").takeLast(14)
            } else {
                cur.diagnosticLines
            }
            TelegramStreamState(
                status = if (errorMessage != null) TelegramStreamStatus.ERROR else TelegramStreamStatus.IDLE,
                errorMessage = errorMessage,
                statusDetail = errorMessage ?: "Офлайн",
                diagnosticLines = keptLogs
            )
        }
    }
}

object TelegramStreamPreferences {
    private const val PREFS_NAME = "telegram_stream_prefs"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_STREAM_KEY = "stream_key"
    private const val KEY_PRESET = "preset"
    private const val KEY_ORIENTATION = "orientation"
    private const val KEY_CLEAN_RADAR = "clean_radar_mode"

    fun load(context: Context): TelegramStreamConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val server = prefs.getString(KEY_SERVER_URL, TelegramStreamConfig.DEFAULT_SERVER_URL)
            ?.takeIf { it.isNotBlank() } ?: TelegramStreamConfig.DEFAULT_SERVER_URL
        val key = prefs.getString(KEY_STREAM_KEY, "").orEmpty()
        val preset = StreamQualityPreset.fromId(prefs.getString(KEY_PRESET, null))
        val orientation = StreamOrientation.fromId(prefs.getString(KEY_ORIENTATION, null))
        val cleanMode = prefs.getBoolean(KEY_CLEAN_RADAR, true)
        return TelegramStreamConfig(
            serverUrl = server,
            streamKey = key,
            preset = preset,
            orientation = orientation,
            cleanRadarMode = cleanMode
        )
    }

    fun save(context: Context, config: TelegramStreamConfig) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_SERVER_URL, config.serverUrl.trim())
            .putString(KEY_STREAM_KEY, config.streamKey.trim())
            .putString(KEY_PRESET, config.preset.id)
            .putString(KEY_ORIENTATION, config.orientation.id)
            .putBoolean(KEY_CLEAN_RADAR, config.cleanRadarMode)
            .apply()
    }
}

package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.data.geo.LatLon
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAviationPurple
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatCabBlue
import com.example.ui.theme.ThreatMissileOrange
import com.example.ui.theme.ThreatReconTeal
import com.example.ui.theme.ThreatUavAmber
import kotlinx.serialization.Serializable

enum class ThreatType(
    val labelRu: String,
    val shortCode: String,
    val estimatedSpeedKmh: Int,
    val color: Color,
    val priority: Int
) {
    BALLISTIC("Баллистика", "БЛС", 3200, ThreatBallisticRed, 6),
    CRUISE_MISSILE("Крылатая ракета", "КР", 850, ThreatMissileOrange, 5),
    AVIATION("Боевая авиация", "АВЦ", 1100, ThreatAviationPurple, 4),
    CAB_GLIDE_BOMB("КАБ / УМПБ", "КАБ", 650, ThreatCabBlue, 3),
    UAV("Ударный БпЛА", "БпЛА", 185, ThreatUavAmber, 2),
    RECON_DRONE("Развед-БпЛА", "РЗВ", 120, ThreatReconTeal, 1),
    ALL_CLEAR("Отбой / Чисто", "ЧСТ", 0, RadarGreen, 0),
    INFO("Сводка", "ИНФ", 0, TextSecondary, 0)
}

enum class ChannelCategory(val labelRu: String) {
    NATIONAL("Национальные"),
    UAV_MISSILE("БпЛА и Ракеты"),
    REGIONAL("Региональные"),
    CUSTOM("Мои каналы")
}

enum class ChannelSyncStatus(val labelRu: String) {
    IDLE("Ожидание"),
    ONLINE("Активен"),
    QUIET("Без угроз"),
    ERROR("Недоступен")
}

@Serializable
data class ChannelExportDto(
    val username: String,
    val title: String,
    val category: String,
    val regionHint: String? = null,
    val isEnabled: Boolean = true
)

data class TelegramChannelInfo(
    val username: String,
    val title: String,
    val category: ChannelCategory,
    val regionHint: String? = null,
    val reliabilityWeight: Float = 1.0f,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = true,
    val syncStatus: ChannelSyncStatus = ChannelSyncStatus.IDLE,
    val lastSyncMillis: Long = 0L,
    val lastPostMillis: Long = 0L,
    val parsedMessagesCount: Int = 0,
    val latencyMs: Long = 0L
)

data class ParsedTelegramMessage(
    val id: String,
    val channelUsername: String,
    val channelTitle: String,
    val rawText: String,
    val timestampMillis: Long,
    val threatType: ThreatType,
    val quantity: Int,
    val oblastId: String?,
    val cityId: String?,
    val cityNameRu: String?,
    val targetCityId: String?,
    val targetCityNameRu: String?,
    val coordinate: LatLon?,
    val headingDegrees: Float?,
    val headingLabel: String?,
    val isSimulated: Boolean = false
)

data class RadarTarget(
    val id: String,
    val threatType: ThreatType,
    val quantity: Int,
    val coordinate: LatLon,
    val oblastId: String?,
    val cityId: String?,
    val locationLabel: String,
    val destinationLabel: String?,
    val headingDegrees: Float?,
    val headingLabel: String?,
    val lastSeenMillis: Long,
    val confidence: Float, // 0.50 .. 0.99 based on channel count & recency
    val corroboratingChannels: List<String>,
    val latestSummary: String,
    val isSimulated: Boolean = false
)

enum class RegionAlertState(val labelRu: String) {
    CLEAR("Чисто"),
    WATCH("Повышенная готовность"),
    WARNING("Угроза БпЛА / КАБ"),
    CRITICAL("Ракетная опасность")
}

data class RegionStatus(
    val oblastId: String,
    val alertState: RegionAlertState,
    val activeTargetsCount: Int,
    val highestThreat: ThreatType?,
    val lastUpdateMillis: Long
)

data class MapLayersConfig(
    val showOblastBorders: Boolean = true,
    val showCityBoundaries: Boolean = true,
    val showCityLabels: Boolean = true,
    val showRiversAndGrid: Boolean = true,
    val showRadarSweep: Boolean = true,
    val showTrajectoryVectors: Boolean = true,
    val showAlertFills: Boolean = true
)

enum class AlertSoundProfile(val labelRu: String) {
    TACTICAL_BEEP("Тактический пинг"),
    AIR_SIREN("Сирена тревоги"),
    SYSTEM_ALARM("Системный звук"),
    SILENT("Без звука")
}

data class AlertSettings(
    val soundAlertsEnabled: Boolean = true,
    val soundProfile: AlertSoundProfile = AlertSoundProfile.TACTICAL_BEEP,
    val alertVolumePercent: Int = 80,
    val notificationsEnabled: Boolean = true,
    val notifyScopeWatchlistOnly: Boolean = false,
    val notifyOnBallisticAndMissiles: Boolean = true,
    val notifyOnUavAndCab: Boolean = true,
    val notifyOnAllClear: Boolean = true,
    val respectSilentMode: Boolean = true
)

data class RadarSettings(
    val radarTitle: String = "SKYRADAR",
    val refreshIntervalSeconds: Int = 30,
    val targetRetentionMinutes: Int = 35,
    val vibrateOnWatchlistThreat: Boolean = true,
    val isDemoMode: Boolean = false,
    val layers: MapLayersConfig = MapLayersConfig(),
    val alerts: AlertSettings = AlertSettings()
)

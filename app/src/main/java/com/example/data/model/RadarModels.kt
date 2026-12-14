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
    BALLISTIC("Балістика", "БЛС", 3200, ThreatBallisticRed, 6),
    CRUISE_MISSILE("Крилата ракета", "КР", 850, ThreatMissileOrange, 5),
    AVIATION("Бойова авіація", "АВЦ", 1100, ThreatAviationPurple, 4),
    AIR_ALERT("Повітряна тривога", "ТРВ", 0, ThreatBallisticRed, 3),
    CAB_GLIDE_BOMB("КАБ / УМПБ", "КАБ", 650, ThreatCabBlue, 3),
    UAV("Ударний БпЛА", "БпЛА", 185, ThreatUavAmber, 2),
    RECON_DRONE("Розвід-БпЛА", "РЗВ", 120, ThreatReconTeal, 1),
    ALL_CLEAR("Відбій / Чисто", "ЧСТ", 0, RadarGreen, 0),
    INFO("Зведення", "ІНФ", 0, TextSecondary, 0)
}

enum class ChannelCategory(val labelRu: String) {
    NATIONAL("Національні"),
    UAV_MISSILE("БпЛА та Ракети"),
    REGIONAL("Регіональні"),
    CUSTOM("Мої канали")
}

enum class ChannelSyncStatus(val labelRu: String) {
    IDLE("Очікування"),
    ONLINE("Активний"),
    QUIET("Без загроз"),
    ERROR("Недоступний")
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
    val raionId: String?,
    val mentionedRaionIds: List<String> = emptyList(),
    val mentionedOblastIds: List<String> = emptyList(),
    val cityId: String?,
    val cityNameRu: String?,
    val targetCityId: String?,
    val targetCityNameRu: String?,
    val coordinate: LatLon?,
    val headingDegrees: Float?,
    val headingLabel: String?,
    val routePoints: List<LatLon> = emptyList(),
    val routeLabels: List<String> = emptyList(),
    val matchedKeywords: List<String> = emptyList(),
    val launchOriginLabel: String? = null,
    val launchOriginCoord: LatLon? = null,
    val isReactiveUav: Boolean = false,
    val isHighSpeed: Boolean = false,
    val isAirAlertNotice: Boolean = false,
    val isSimulated: Boolean = false,
    val replyToPostId: String? = null,
    val isTakedownNotice: Boolean = false
)

data class LiveRegionAlert(
    val raionId: String? = null,
    val oblastId: String? = null,
    val regionName: String,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val threatType: ThreatType = ThreatType.AIR_ALERT
)

data class RadarTarget(
    val id: String,
    val threatType: ThreatType,
    val quantity: Int,
    val coordinate: LatLon,
    val oblastId: String?,
    val raionId: String?,
    val cityId: String?,
    val targetCityId: String? = null,
    val locationLabel: String,
    val destinationLabel: String?,
    val headingDegrees: Float?,
    val headingLabel: String?,
    val waypoints: List<LatLon> = emptyList(),
    val waypointLabels: List<String> = emptyList(),
    val lastSeenMillis: Long,
    val confidence: Float,
    val corroboratingChannels: List<String>,
    val latestSummary: String,
    val matchedKeywords: List<String> = emptyList(),
    val launchOriginLabel: String? = null,
    val launchOriginCoord: LatLon? = null,
    val isReactiveUav: Boolean = false,
    val isHighSpeed: Boolean = false,
    val nextApproachingEtaMinutes: Int? = null,
    val nextApproachingTimeMillis: Long? = null,
    val nextApproachingRegionLabel: String? = null,
    val isSimulated: Boolean = false,
    val isDowned: Boolean = false,
    val downedAtMillis: Long? = null,
    val calculatedSpeedKmh: Int = threatType.estimatedSpeedKmh,
    val messageIds: List<String> = emptyList()
)

enum class AutoSyncHealth(val labelUk: String) {
    ACTIVE("Авто-монітор активний"),
    SYNCING("Авто-оновлення потоку"),
    RETRYING("Авто-повтор з'єднання"),
    MANUAL("Лише ручний режим")
}

data class AutonomousFilterStats(
    val scannedPostsCount: Int = 0,
    val acceptedTargetsCount: Int = 0,
    val filteredNoiseCount: Int = 0,
    val splitClausesCount: Int = 0,
    val activePopularChannelsCount: Int = 0,
    val topMatchedKeywords: List<String> = emptyList()
)

enum class RegionAlertState(val labelRu: String) {
    CLEAR("Чисто"),
    WATCH("Ймовірний проліт / Розвідка"),
    WARNING("Загроза БпЛА / КАБ"),
    CRITICAL("Повітряна / Ракетна тривога")
}

data class RegionStatus(
    val oblastId: String,
    val alertState: RegionAlertState,
    val activeTargetsCount: Int,
    val highestThreat: ThreatType?,
    val etaMinutes: Int? = null,
    val approachingThreat: ThreatType? = null,
    val lastUpdateMillis: Long = 0L
)

data class RaionStatus(
    val raionId: String,
    val oblastId: String,
    val alertState: RegionAlertState,
    val activeTargetsCount: Int,
    val highestThreat: ThreatType?,
    val etaMinutes: Int? = null,
    val approachingThreat: ThreatType? = null,
    val approachingFromLabel: String? = null,
    val lastUpdateMillis: Long = 0L
)

data class MapLayersConfig(
    val showOsmBaseMap: Boolean = false,
    val showNationalBorder: Boolean = true,
    val showOblastBorders: Boolean = true,
    val showRaionBorders: Boolean = true,
    val showCityBoundaries: Boolean = false,
    val showCityLabels: Boolean = false,
    val showRiversAndGrid: Boolean = true,
    val showTrajectoryVectors: Boolean = true,
    val showAlertFills: Boolean = false,
    val showPredictionCones: Boolean = true,
    val isLightMapTheme: Boolean = false,
    val isVirazhMode: Boolean = true,
    val showVirazhFormulas: Boolean = true
)

enum class AlertSoundProfile(val labelRu: String) {
    SOFT_CHIME("Спокійний тон"),
    TACTICAL_BEEP("Тактичний пінг"),
    AIR_SIREN("Сирена тривоги"),
    SYSTEM_ALARM("Системний звук"),
    SILENT("Без звуку")
}

enum class AlertScopeMode(val labelRu: String, val descriptionRu: String) {
    MY_LOCATION_AND_CORRIDOR(
        "Тільки моє місто / район",
        "Сповіщення та звук лише для вашого сектору та загроз, що летять у ваш бік"
    ),
    WATCHLIST_ONLY(
        "Тільки обране",
        "Цілі та тривоги лише для позначених зірочкою міст, районів та областей"
    ),
    ALL_UKRAINE(
        "Вся Україна",
        "Сповіщення про всі повітряні цілі та тривоги по всій країні"
    )
}

data class HomeLocation(
    val cityId: String? = null,
    val raionId: String? = null,
    val oblastId: String? = null,
    val displayLabel: String = ""
) {
    val isConfigured: Boolean
        get() = cityId != null || raionId != null || oblastId != null
}

data class HomeRelevance(
    val isRelevant: Boolean,
    val isDirectHit: Boolean,
    val etaMinutes: Int? = null,
    val reasonRu: String? = null
)

data class AlertSettings(
    val soundAlertsEnabled: Boolean = true,
    val voiceAlertsEnabled: Boolean = true,
    val backgroundMonitoringEnabled: Boolean = true,
    val soundProfile: AlertSoundProfile = AlertSoundProfile.SOFT_CHIME,
    val alertVolumePercent: Int = 80,
    val notificationsEnabled: Boolean = true,
    val scopeMode: AlertScopeMode = AlertScopeMode.ALL_UKRAINE,
    val notifyScopeWatchlistOnly: Boolean = false,
    val notifyOnBallisticAndMissiles: Boolean = true,
    val notifyOnUavAndCab: Boolean = true,
    val notifyOnAllClear: Boolean = true,
    val respectSilentMode: Boolean = true
)

data class RadarSettings(
    val radarTitle: String = "ABK_MONITOR",
    val chatNickname: String = "",
    val refreshIntervalSeconds: Int = 6,
    val targetRetentionMinutes: Int = 35,
    val vibrateOnWatchlistThreat: Boolean = true,
    val isDemoMode: Boolean = false,
    val targetScale: Float = 1.45f,
    val animateTargetMotion: Boolean = true,
    val homeLocation: HomeLocation = HomeLocation(),
    val layers: MapLayersConfig = MapLayersConfig(),
    val alerts: AlertSettings = AlertSettings()
)

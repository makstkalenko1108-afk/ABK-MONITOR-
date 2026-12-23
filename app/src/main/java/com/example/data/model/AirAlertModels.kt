package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
data class AlertChannelConfig(
    val username: String,
    val title: String,
    val priority: Int = 1,
    val enabled: Boolean = true
)

val DEFAULT_ALERT_CHANNELS: List<AlertChannelConfig> = listOf(
    AlertChannelConfig("ukrainealarmsignal", "Повітряна Тривога", priority = 100, enabled = true),
    AlertChannelConfig("air_alert_ua", "Тривога UA", priority = 90, enabled = true),
    AlertChannelConfig("kpszsu", "Повітряні Сили ЗСУ", priority = 80, enabled = true),
    AlertChannelConfig("povityana_tryvoga", "Мапа тривог", priority = 70, enabled = true)
)

val DEFAULT_ALERT_START_TEMPLATES: List<String> = listOf(
    "повітряна тривога",
    "повітряна тривога в",
    "воздушная тревога",
    "тревога в",
    "тривога в",
    "оголошено тривогу",
    "объявлена тревога",
    "загроза артобстрілу",
    "вуличні бої",
    "жовта тривога",
    "жовтий рівень",
    "жёлтая тревога",
    "жёлтый уровень",
    "дронова небезпека",
    "підвищена небезпека"
)

val DEFAULT_ALERT_CLEAR_TEMPLATES: List<String> = listOf(
    "відбій тривоги",
    "відбій повітряної тривоги",
    "отбой тревоги",
    "отбой воздушной тревоги",
    "відбій загрози",
    "відбій!",
    "отбой!",
    "🟢 відбій",
    "✅ відбій"
)

val DEFAULT_REGION_ALIASES: Map<String, String> = mapOf(
    "м. київ" to "kyiv_city",
    "м київ" to "kyiv_city",
    "г. киев" to "kyiv_city",
    "місто київ" to "kyiv_city",
    "город киев" to "kyiv_city",
    "київська область" to "kyiv_oblast",
    "київській області" to "kyiv_oblast",
    "київщина" to "kyiv_oblast",
    "киевская область" to "kyiv_oblast",
    "киевской области" to "kyiv_oblast",
    "бучанський район" to "r_kyiv_bucha",
    "бучанському районі" to "r_kyiv_bucha",
    "броварський район" to "r_kyiv_brovary",
    "броварському районі" to "r_kyiv_brovary",
    "бориспільський район" to "r_kyiv_boryspil",
    "бориспільському районі" to "r_kyiv_boryspil",
    "обухівський район" to "r_kyiv_obukhiv",
    "обухівському районі" to "r_kyiv_obukhiv",
    "фастівський район" to "r_kyiv_fastiv",
    "фастівському районі" to "r_kyiv_fastiv",
    "вишгородський район" to "r_kyiv_vyshhorod",
    "вишгородському районі" to "r_kyiv_vyshhorod",
    "білоцерківський район" to "r_kyiv_bila_tserkva",
    "білоцерківському районі" to "r_kyiv_bila_tserkva"
)

@Serializable
data class AirAlertSystemConfig(
    val channels: List<AlertChannelConfig> = DEFAULT_ALERT_CHANNELS,
    val startTemplates: List<String> = DEFAULT_ALERT_START_TEMPLATES,
    val clearTemplates: List<String> = DEFAULT_ALERT_CLEAR_TEMPLATES,
    val regionAliases: Map<String, String> = DEFAULT_REGION_ALIASES,
    val fillColorHex: String = "#E11D48",
    val yellowFillColorHex: String = "#F59E0B",
    val fillOpacity: Float = 0.24f,
    val staleThresholdSeconds: Int = 180,
    val overdueAlertMinutes: Int = 240,
    val dedupWindowSeconds: Int = 90,
    val expectedLatencyMs: Long = 3000L,
    val alertSoundUrl: String = "",
    val clearSoundUrl: String = "",
    val revision: Int = 1,
    val updatedAtMillis: Long = 0L,
    val updatedByName: String = "Система"
)

@Serializable
data class AirAlertConfigHistoryEntry(
    val version: Int,
    val summary: String,
    val timestampMillis: Long,
    val authorName: String,
    val config: AirAlertSystemConfig
)

@Serializable
enum class AlertRegionKind {
    OBLAST,
    RAION,
    HROMADA,
    CITY
}

@Serializable
enum class AirAlertLevel {
    YELLOW,
    RED
}

@Serializable
data class ActiveRegionAlertRecord(
    val regionKey: String,
    val regionKind: AlertRegionKind,
    val regionName: String,
    val oblastId: String,
    val raionId: String? = null,
    val active: Boolean,
    val alertLevel: AirAlertLevel = AirAlertLevel.RED,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val sourceChannel: String,
    val messageText: String = "",
    val publishedAtMillis: Long = startedAtMillis,
    val receivedAtMillis: Long = startedAtMillis,
    val latencyMs: Long = 0L,
    val manualOverride: Boolean = false,
    val updatedByName: String = "",
    val isOverdue: Boolean = false,
    val isStale: Boolean = false
) {
    fun durationMillis(nowMillis: Long): Long {
        val end = if (active) nowMillis else (endedAtMillis ?: nowMillis)
        return (end - startedAtMillis).coerceAtLeast(0L)
    }
}

@Serializable
data class AlertHistoryEntry(
    val id: String,
    val regionKey: String,
    val regionName: String,
    val oblastId: String,
    val raionId: String? = null,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val durationMillis: Long = 0L,
    val sourceChannel: String,
    val messageText: String = "",
    val manualOverride: Boolean = false
)

@Serializable
enum class AlertReviewStatus {
    PENDING,
    APPROVED_START,
    APPROVED_CLEAR,
    DISMISSED
}

@Serializable
data class AlertReviewItem(
    val id: String,
    val channelUsername: String,
    val rawText: String,
    val reason: String,
    val timestampMillis: Long,
    val status: AlertReviewStatus = AlertReviewStatus.PENDING
)

@Serializable
data class AlertSyncHealth(
    val isConnected: Boolean = true,
    val isStale: Boolean = false,
    val lastUpdateMillis: Long = 0L,
    val lastError: String? = null,
    val measuredLatencyMs: Long = 0L,
    val expectedLatencyMs: Long = 3000L,
    val activeOblastsCount: Int = 0,
    val activeRaionsCount: Int = 0,
    val overdueAlertsCount: Int = 0,
    val sourceLabel: String = "Очікування каналу"
)

@Serializable
data class AlertAudioDiagnosticLog(
    val timestampMillis: Long,
    val event: String,
    val formatUsed: String,
    val level: String, // INFO | WARN | ERROR
    val message: String
)

data class AlertAnalyticsSummary(
    val todayCount: Int = 0,
    val weekCount: Int = 0,
    val dailyCounts: List<Pair<String, Int>> = emptyList(),
    val longestAlerts: List<AlertHistoryEntry> = emptyList(),
    val byOblastCounts: List<Pair<String, Int>> = emptyList()
)

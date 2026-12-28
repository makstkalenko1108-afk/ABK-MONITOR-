package com.example.data.telegram

import com.example.BuildConfig
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.model.AirAlertLevel
import com.example.data.model.LiveRegionAlert
import com.example.data.model.ThreatType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

enum class AlertsFeedSource {
    ALERTS_IN_UA_API,
    UBILLING_RAW,
    UBILLING_STATES
}

data class AlertsFeedSnapshot(
    val alerts: List<LiveRegionAlert>,
    val source: AlertsFeedSource,
    val isAuthoritative: Boolean,
    val fetchedAtMillis: Long,
    val warning: String? = null,
    val notModified: Boolean = false,
    val fromNetwork: Boolean = true,
    val roundTripMs: Long = 0L
)

/**
 * Fetches real-time official Ukrainian air-raid alert states (by district/raion and oblast).
 * Primary (when BuildConfig.ALERTS_IN_UA_TOKEN is configured via AI Studio Secrets panel):
 *   Official alerts.in.ua v1 API (Authorization: Bearer <token>) strictly respecting
 *   devs.alerts.in.ua limits (soft 8–10 req/min, hard 12 req/min), If-Modified-Since/ETag (304),
 *   and Retry-After backoff on HTTP 429.
 * Automatic fallback (when token is absent or API returns error/429/timeout):
 *   Open no-key aggregation endpoints (UkraineAlarm raw feed via Ubilling + unified oblast feed)
 *   with Cache-Control: no-cache and periodic uncached refreshes to prevent stale CDN 304s.
 */
class LiveAlertsFetcher(
    private val tokenProvider: () -> String = { BuildConfig.ALERTS_IN_UA_TOKEN }
) {
    companion object {
        private const val ALERTS_IN_UA_URL = "https://api.alerts.in.ua/v1/alerts/active.json"
        private const val UBILLING_RAW_URL = "https://ubilling.net.ua/aerialalerts/?source=ual&raw"
        private const val UBILLING_STATES_URL = "https://ubilling.net.ua/aerialalerts/"
        // devs.alerts.in.ua: soft limit 8–10 req/min, hard limit 12 req/min per IP.
        // 7.5s = exactly 8 req/min (stays inside soft limit with zero 429 risk).
        internal const val MIN_ALERTS_IN_UA_INTERVAL_MS = 7_500L
        // Balanced open fallback cadence (faster than 4.5s without triggering ubilling rate-limits).
        internal const val MIN_FALLBACK_INTERVAL_MS = 3_500L
        // Periodically force a fresh ubilling fetch so reverse proxies/weak ETags never freeze state.
        internal const val FALLBACK_CONDITIONAL_MAX_AGE_MS = 15_000L
        // Hold fresh district-level ubilling_raw briefly on a single blip instead of flapping to oblast-only states.
        internal const val RAW_FALLBACK_GRACE_MS = 12_000L
        internal const val TRANSIENT_PRIMARY_BACKOFF_MS = 12_000L
        private const val AUTH_ERROR_BACKOFF_MS = 120_000L
        private const val MAX_RETRY_AFTER_MS = 300_000L
        private const val MIN_RETRY_AFTER_MS = 5_000L

        private val parserJson = Json { ignoreUnknownKeys = true; isLenient = true }

        internal fun parseAlertsInUaJson(
            body: String,
            nowMillis: Long = System.currentTimeMillis()
        ): List<LiveRegionAlert>? {
            val trimmed = body.trim()
            if (!trimmed.startsWith("{")) return null
            val root = runCatching { parserJson.parseToJsonElement(trimmed) as? JsonObject }.getOrNull() ?: return null
            val array = (root["alerts"] as? JsonArray)
                ?: (root["active_alerts"] as? JsonArray)
                ?: return null

            val dedup = LinkedHashMap<String, LiveRegionAlert>()
            for (element in array) {
                val item = element as? JsonObject ?: continue
                fun str(key: String): String = runCatching { item[key]?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty().trim()
                val title = str("location_title").ifBlank { str("location_title_en") }
                if (title.isEmpty()) continue
                val locationType = str("location_type").lowercase(Locale.ROOT)
                val oblastTitle = str("location_oblast")
                val raionTitle = str("location_raion")
                val startedIso = str("started_at").ifBlank { str("updated_at") }.ifBlank { str("changed") }
                val startedAt = parseTimestamp(startedIso) ?: nowMillis
                val alertType = str("alert_type").lowercase(Locale.ROOT)
                val notes = str("notes").lowercase(Locale.ROOT)
                val rawLevel = str("alert_level").ifBlank { str("level") }.lowercase(Locale.ROOT)
                val levelsArr = (item["active_alert_levels"] as? JsonArray)
                    ?: (item["activeAlertLevels"] as? JsonArray)
                val levelTokens = levelsArr?.mapNotNull { el ->
                    runCatching {
                        when (el) {
                            is JsonObject -> el["alertLevel"]?.jsonPrimitive?.contentOrNull
                                ?: el["level"]?.jsonPrimitive?.contentOrNull
                            else -> el.jsonPrimitive.contentOrNull
                        }
                    }.getOrNull()?.lowercase(Locale.ROOT)
                }.orEmpty()
                val threatsArr = item["threats"] as? JsonArray
                val threatTokens = threatsArr?.mapNotNull { el ->
                    runCatching {
                        when (el) {
                            is JsonObject -> el["threat_type"]?.jsonPrimitive?.contentOrNull
                                ?: el["type"]?.jsonPrimitive?.contentOrNull
                            else -> el.jsonPrimitive.contentOrNull
                        }
                    }.getOrNull()?.lowercase(Locale.ROOT)
                }.orEmpty()
                val resolvedLevel = resolveAlertLevel(
                    rawLevel = rawLevel,
                    levelTokens = levelTokens,
                    threatTokens = threatTokens,
                    notes = notes
                )
                val threat = when {
                    alertType.contains("artillery") || alertType.contains("urban") -> ThreatType.CAB_GLIDE_BOMB
                    resolvedLevel == AirAlertLevel.YELLOW -> ThreatType.UAV
                    else -> ThreatType.AIR_ALERT
                }

                val lowerTitle = title.lowercase(Locale.ROOT)
                val lowerOblast = oblastTitle.lowercase(Locale.ROOT)
                val lowerRaion = raionTitle.lowercase(Locale.ROOT)

                val isKyivCity = lowerTitle == "київ" ||
                    lowerTitle.contains("м. київ") ||
                    lowerTitle.contains("м.київ") ||
                    lowerTitle.contains("г. киев") ||
                    (locationType == "city" && (lowerTitle == "kyiv" || lowerOblast.contains("м. київ")))

                val alert: LiveRegionAlert? = when {
                    isKyivCity -> LiveRegionAlert(
                        raionId = null,
                        oblastId = "kyiv_city",
                        regionName = "м. Київ",
                        startedAtMillis = startedAt,
                        threatType = threat,
                        alertLevel = resolvedLevel
                    )
                    locationType == "oblast" -> {
                        val ob = matchOblast(lowerTitle) ?: matchOblast(lowerOblast)
                        ob?.let {
                            LiveRegionAlert(
                                raionId = null,
                                oblastId = it.id,
                                regionName = it.nameUk,
                                startedAtMillis = startedAt,
                                threatType = threat,
                                alertLevel = resolvedLevel
                            )
                        }
                    }
                    locationType == "raion" || lowerTitle.contains("район") || lowerTitle.contains("р-н") -> {
                        val obHint = matchOblast(lowerOblast)?.id
                        val matched = matchRaion(lowerTitle, obHint)
                            ?: if (lowerRaion.isNotBlank()) matchRaion(lowerRaion, obHint) else null
                        matched?.let {
                            LiveRegionAlert(
                                raionId = it.id,
                                oblastId = it.oblastId,
                                regionName = it.nameUk,
                                startedAtMillis = startedAt,
                                threatType = threat,
                                alertLevel = resolvedLevel
                            )
                        }
                    }
                    locationType == "hromada" || locationType == "city" -> {
                        val obHint = matchOblast(lowerOblast)?.id
                        val matched = if (lowerRaion.isNotBlank()) {
                            matchRaion(lowerRaion, obHint)
                        } else {
                            matchRaion(lowerTitle, obHint)
                        }
                        if (matched != null) {
                            LiveRegionAlert(
                                raionId = matched.id,
                                oblastId = matched.oblastId,
                                regionName = matched.nameUk,
                                startedAtMillis = startedAt,
                                threatType = threat,
                                alertLevel = resolvedLevel
                            )
                        } else if (lowerTitle.contains("севастоп") || lowerTitle.contains("крим") || lowerTitle.contains("крым")) {
                            LiveRegionAlert(
                                raionId = null,
                                oblastId = "crimea",
                                regionName = title,
                                startedAtMillis = startedAt,
                                threatType = threat,
                                alertLevel = resolvedLevel
                            )
                        } else null
                    }
                    else -> {
                        val ob = matchOblast(lowerTitle)
                        ob?.let {
                            LiveRegionAlert(
                                raionId = null,
                                oblastId = it.id,
                                regionName = it.nameUk,
                                startedAtMillis = startedAt,
                                threatType = threat,
                                alertLevel = resolvedLevel
                            )
                        }
                    }
                }

                if (alert != null) {
                    val key = alert.raionId ?: alert.oblastId ?: continue
                    val existing = dedup[key]
                    if (existing == null) {
                        dedup[key] = alert
                    } else {
                        val mergedLevel = if (existing.alertLevel == AirAlertLevel.RED || alert.alertLevel == AirAlertLevel.RED) {
                            AirAlertLevel.RED
                        } else AirAlertLevel.YELLOW
                        val mergedThreat = if (mergedLevel == AirAlertLevel.RED && existing.threatType == ThreatType.UAV) {
                            alert.threatType
                        } else existing.threatType
                        val earlierStart = minOf(existing.startedAtMillis, alert.startedAtMillis)
                        dedup[key] = existing.copy(
                            startedAtMillis = earlierStart,
                            alertLevel = mergedLevel,
                            threatType = mergedThreat
                        )
                    }
                }
            }
            return dedup.values.toList()
        }

        private fun resolveAlertLevel(
            rawLevel: String,
            levelTokens: List<String>,
            threatTokens: List<String>,
            notes: String
        ): AirAlertLevel {
            when (rawLevel) {
                "yellow", "y", "2" -> return AirAlertLevel.YELLOW
                "red", "r", "3" -> return AirAlertLevel.RED
            }
            if (levelTokens.isNotEmpty()) {
                if (levelTokens.any { it.contains("red") || it == "r" }) return AirAlertLevel.RED
                if (levelTokens.any { it.contains("yellow") || it == "y" }) return AirAlertLevel.YELLOW
            }
            if (threatTokens.isNotEmpty()) {
                val hasSevere = threatTokens.any {
                    it.contains("missile") || it.contains("ballist") || it.contains("artillery") ||
                        it.contains("rocket") || it.contains("nuclear") || it.contains("chemical")
                }
                val hasUav = threatTokens.any { it.contains("uav") || it.contains("drone") || it.contains("shahed") }
                if (!hasSevere && hasUav) return AirAlertLevel.YELLOW
            }
            if (notes.isNotBlank()) {
                val mentionsYellow = notes.contains("жовт") || notes.contains("жёлт") ||
                    notes.contains("дронов") || notes.contains("бпла") || notes.contains("підвищен")
                val mentionsSevere = notes.contains("червон") || notes.contains("красн") ||
                    notes.contains("ракет") || notes.contains("баліст") || notes.contains("баллист")
                if (mentionsYellow && !mentionsSevere) return AirAlertLevel.YELLOW
            }
            return AirAlertLevel.RED
        }

        private fun normalizeGeoText(raw: String): String =
            raw.lowercase(Locale.ROOT)
                .replace('’', '\'')
                .replace('ʼ', '\'')
                .replace('`', '\'')
                .trim()

        private fun matchRaion(lowerName: String, oblastHintId: String? = null): RaionBoundary? {
            val normalized = normalizeGeoText(lowerName)
            val cleaned = normalized
                .replace(" район", "")
                .replace(" р-н", "")
                .replace("г.", "")
                .replace("м.", "")
                .trim()
            if (cleaned.isEmpty()) return null
            val scoped = if (!oblastHintId.isNullOrBlank()) {
                RaionBoundariesData.raions.filter { it.oblastId == oblastHintId }
            } else emptyList()
            val candidateLists = if (scoped.isNotEmpty()) listOf(scoped, RaionBoundariesData.raions) else listOf(RaionBoundariesData.raions)
            for (list in candidateLists) {
                val found = list.firstOrNull { raion ->
                    raion.aliases.any { rawAlias ->
                        val alias = normalizeGeoText(rawAlias)
                        normalized.contains(alias) || cleaned == alias || alias == cleaned
                    }
                }
                if (found != null) return found
            }
            return null
        }

        private fun matchOblast(lowerName: String): OblastBoundary? {
            val normalized = normalizeGeoText(lowerName)
            if (normalized.isBlank()) return null
            return when {
                normalized.contains("м. київ") || normalized.contains("м.київ") || normalized.contains("г. киев") || normalized == "київ" ->
                    OblastPolygonsData.findOblastById("kyiv_city")
                normalized.contains("крим") || normalized.contains("крым") || normalized.contains("севастоп") ->
                    OblastPolygonsData.findOblastById("crimea")
                else -> OblastPolygonsData.oblasts.firstOrNull { ob ->
                    ob.id != "kyiv_city" && ob.aliases.any { normalized.contains(normalizeGeoText(it)) }
                }
            }
        }

        private val isoFractionRegex = Regex("""\.(\d{1,9})(?=[Zz+\-])""")

        internal fun parseTimestamp(raw: String?): Long? {
            if (raw.isNullOrBlank()) return null
            // Normalize ISO-8601 fractional seconds to exactly 3 digits so SimpleDateFormat never treats microseconds as milliseconds
            val normalized = isoFractionRegex.replace(raw.trim()) { m ->
                val frac = m.groupValues[1]
                "." + frac.take(3).padEnd(3, '0')
            }
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd HH:mm:ss"
            )
            for (p in patterns) {
                runCatching {
                    val sdf = SimpleDateFormat(p, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone(if (p.contains("T")) "UTC" else "Europe/Kyiv")
                    }
                    sdf.parse(normalized)?.time?.let { return it }
                }
            }
            return null
        }

        internal fun parseRetryAfterMillis(
            header: String?,
            nowMillis: Long = System.currentTimeMillis()
        ): Long? {
            val raw = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            raw.toLongOrNull()?.let { seconds ->
                if (seconds <= 0L) return null
                return (seconds * 1_000L).coerceIn(MIN_RETRY_AFTER_MS, MAX_RETRY_AFTER_MS)
            }
            return runCatching {
                val sdf = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("GMT")
                }
                val targetMs = sdf.parse(raw)?.time ?: return@runCatching null
                val delta = targetMs - nowMillis
                if (delta <= 0L) null else delta.coerceIn(MIN_RETRY_AFTER_MS, MAX_RETRY_AFTER_MS)
            }.getOrNull()
        }

        /**
         * Parses real UkraineAlarm raw feed (via ubilling.net.ua/aerialalerts/?source=ual&raw)
         * using kotlinx.serialization so it runs identically on Android and JVM unit tests.
         */
        internal fun parseUkraineAlarmRawJson(
            body: String,
            nowMillis: Long = System.currentTimeMillis()
        ): List<LiveRegionAlert>? {
            val trimmed = body.trim()
            val array: JsonArray = when {
                trimmed.startsWith("[") ->
                    runCatching { parserJson.parseToJsonElement(trimmed) as? JsonArray }.getOrNull()
                trimmed.startsWith("{") -> {
                    val root = runCatching { parserJson.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
                    (root?.get("raw") as? JsonArray)
                        ?: (root?.get("alerts") as? JsonArray)
                        ?: runCatching {
                            val rawStr = root?.get("raw")?.jsonPrimitive?.contentOrNull?.trim()
                            if (!rawStr.isNullOrBlank() && rawStr.startsWith("[")) {
                                parserJson.parseToJsonElement(rawStr) as? JsonArray
                            } else null
                        }.getOrNull()
                }
                else -> null
            } ?: return null

            val dedup = LinkedHashMap<String, LiveRegionAlert>()
            for (element in array) {
                val item = element as? JsonObject ?: continue
                fun JsonObject.str(key: String): String =
                    runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty().trim()

                val regionName = item.str("regionName")
                if (regionName.isEmpty()) continue
                val regionType = item.str("regionType")
                val activeAlerts = item["activeAlerts"] as? JsonArray ?: continue
                if (activeAlerts.isEmpty()) continue

                // Skip narrow frontline hromada/community entries so they never mask or collide with district-level levels
                if (regionType.equals("Community", ignoreCase = true)) continue

                val lowerName = normalizeGeoText(regionName)
                val isCityCommunityState = regionType.equals("State", ignoreCase = true) &&
                    (lowerName.startsWith("м.") || lowerName.contains("територіальна громада")) &&
                    !lowerName.contains("м. київ") &&
                    !lowerName.contains("м.київ")

                val levelTokens = mutableListOf<String>()
                val notesParts = mutableListOf<String>()
                var hasSevereType = false
                var earliestStart = Long.MAX_VALUE

                for (alertEl in activeAlerts) {
                    val aa = alertEl as? JsonObject ?: continue
                    val aaType = aa.str("type").ifBlank { aa.str("alertType") }.lowercase(Locale.ROOT)
                    if (aaType.contains("artillery") || aaType.contains("urban")) {
                        hasSevereType = true
                    }
                    val aaLevel = aa.str("alertLevel").ifBlank { aa.str("level") }.lowercase(Locale.ROOT)
                    if (aaLevel.isNotBlank()) levelTokens.add(aaLevel)

                    val nestedLevels = aa["activeAlertLevels"] as? JsonArray
                    if (nestedLevels != null) {
                        for (lvEl in nestedLevels) {
                            when (lvEl) {
                                is JsonObject -> {
                                    val lv = lvEl.str("alertLevel").ifBlank { lvEl.str("level") }.lowercase(Locale.ROOT)
                                    if (lv.isNotBlank()) levelTokens.add(lv)
                                    val reason = lvEl.str("reason").lowercase(Locale.ROOT)
                                    if (reason.isNotBlank()) notesParts.add(reason)
                                    parseTimestamp(lvEl.str("createdAt"))?.let {
                                        if (it < earliestStart) earliestStart = it
                                    }
                                }
                                else -> {
                                    val lv = runCatching { lvEl.jsonPrimitive.contentOrNull }.getOrNull()
                                        ?.lowercase(Locale.ROOT).orEmpty()
                                    if (lv.isNotBlank()) levelTokens.add(lv)
                                }
                            }
                        }
                    }
                    val tsRaw = aa.str("startDate").ifBlank { aa.str("lastUpdate") }
                    parseTimestamp(tsRaw)?.let {
                        if (it < earliestStart) earliestStart = it
                    }
                }

                // Also inspect top-level alertLevel / activeAlertLevels if present
                val topLevel = item.str("alertLevel").lowercase(Locale.ROOT)
                val topLevelsArr = item["activeAlertLevels"] as? JsonArray
                if (topLevelsArr != null) {
                    for (lvEl in topLevelsArr) {
                        val lv = when (lvEl) {
                            is JsonObject -> lvEl.str("alertLevel").ifBlank { lvEl.str("level") }
                            else -> runCatching { lvEl.jsonPrimitive.contentOrNull }.getOrNull().orEmpty()
                        }.lowercase(Locale.ROOT)
                        if (lv.isNotBlank()) levelTokens.add(lv)
                    }
                }

                val resolvedLevel = if (hasSevereType) {
                    AirAlertLevel.RED
                } else {
                    resolveAlertLevel(
                        rawLevel = topLevel,
                        levelTokens = levelTokens,
                        threatTokens = emptyList(),
                        notes = notesParts.joinToString(" ")
                    )
                }
                val threat = when {
                    hasSevereType -> ThreatType.CAB_GLIDE_BOMB
                    resolvedLevel == AirAlertLevel.YELLOW -> ThreatType.UAV
                    else -> ThreatType.AIR_ALERT
                }
                val startedAt = if (earliestStart != Long.MAX_VALUE) {
                    earliestStart
                } else {
                    parseTimestamp(item.str("lastUpdate")) ?: nowMillis
                }

                val isDistrict = regionType.equals("District", ignoreCase = true) ||
                    lowerName.contains("район") ||
                    lowerName.contains("р-н") ||
                    isCityCommunityState

                val alert: LiveRegionAlert? = when {
                    lowerName == "київ" || lowerName.contains("м. київ") || lowerName.contains("м.київ") || lowerName.contains("г. киев") ->
                        LiveRegionAlert(
                            raionId = null,
                            oblastId = "kyiv_city",
                            regionName = "м. Київ",
                            startedAtMillis = startedAt,
                            threatType = threat,
                            alertLevel = resolvedLevel
                        )
                    isDistrict -> {
                        // Extract city name cleanly for city-community State items like "м. Харків та Харківська..."
                        val lookupName = if (isCityCommunityState) {
                            lowerName.substringAfter("м.").substringBefore(" та ").trim()
                        } else lowerName
                        val matchedRaion = matchRaion(lookupName) ?: matchRaion(lowerName)
                        matchedRaion?.let {
                            LiveRegionAlert(
                                raionId = it.id,
                                oblastId = it.oblastId,
                                regionName = if (isCityCommunityState) regionName else it.nameUk,
                                startedAtMillis = startedAt,
                                threatType = threat,
                                alertLevel = resolvedLevel
                            )
                        }
                    }
                    else -> {
                        val matchedOblast = matchOblast(lowerName)
                        matchedOblast?.let {
                            LiveRegionAlert(
                                raionId = null,
                                oblastId = it.id,
                                regionName = it.nameUk,
                                startedAtMillis = startedAt,
                                threatType = threat,
                                alertLevel = resolvedLevel
                            )
                        }
                    }
                }

                if (alert != null) {
                    val key = alert.raionId ?: alert.oblastId ?: continue
                    val existing = dedup[key]
                    if (existing == null) {
                        dedup[key] = alert
                    } else {
                        val mergedLevel = if (existing.alertLevel == AirAlertLevel.RED || alert.alertLevel == AirAlertLevel.RED) {
                            AirAlertLevel.RED
                        } else AirAlertLevel.YELLOW
                        val mergedThreat = if (mergedLevel == AirAlertLevel.RED && existing.threatType == ThreatType.UAV) {
                            alert.threatType
                        } else existing.threatType
                        dedup[key] = existing.copy(
                            startedAtMillis = minOf(existing.startedAtMillis, alert.startedAtMillis),
                            alertLevel = mergedLevel,
                            threatType = mergedThreat
                        )
                    }
                }
            }
            return dedup.values.toList()
        }
    }

    private val client = OkHttpClient.Builder()
        .connectionPool(okhttp3.ConnectionPool(4, 5, TimeUnit.MINUTES))
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    @Volatile private var lastAlertsInUaFetchMillis: Long = 0L
    @Volatile private var lastAlertsInUaSnapshot: AlertsFeedSnapshot? = null
    @Volatile private var alertsInUaEtag: String? = null
    @Volatile private var alertsInUaLastModified: String? = null
    @Volatile private var alertsInUaBackoffUntilMillis: Long = 0L
    @Volatile private var alertsInUaTransientBackoffUntilMillis: Long = 0L
    @Volatile private var alertsInUaRateLimitStreak: Int = 0
    @Volatile private var alertsInUaAuthRejected: Boolean = false

    @Volatile private var lastFallbackFetchMillis: Long = 0L
    @Volatile private var lastFallbackFull200Millis: Long = 0L
    @Volatile private var lastFallbackSnapshot: AlertsFeedSnapshot? = null
    @Volatile private var ubillingRawEtag: String? = null
    @Volatile private var ubillingRawLastModified: String? = null
    @Volatile private var ubillingStatesEtag: String? = null
    @Volatile private var ubillingStatesLastModified: String? = null

    fun hasAlertsInUaToken(): Boolean = resolveCleanToken() != null

    /**
     * Pure helper deciding whether the next poll should target primary (alerts.in.ua)
     * or fall back immediately to the fast open UkraineAlarm raw feed.
     */
    internal fun isPrimaryEligible(now: Long): Boolean {
        val token = resolveCleanToken() ?: return false
        if (token.isBlank() || alertsInUaAuthRejected) return false
        return now >= alertsInUaBackoffUntilMillis && now >= alertsInUaTransientBackoffUntilMillis
    }

    /**
     * Returns the optimal delay before the next polling iteration so the caller
     * strictly stays inside devs.alerts.in.ua's 8–10 req/min soft limit when primary
     * is active, or polls the open fallback cleanly at 2.5s intervals otherwise.
     */
    fun recommendedPollDelayMs(now: Long = System.currentTimeMillis()): Long {
        if (isPrimaryEligible(now)) {
            val lastPrimary = lastAlertsInUaFetchMillis
            if (lastPrimary == 0L) return 1_500L
            val remaining = (lastPrimary + MIN_ALERTS_IN_UA_INTERVAL_MS) - now
            return remaining.coerceIn(1_000L, MIN_ALERTS_IN_UA_INTERVAL_MS)
        }
        val lastFb = lastFallbackFetchMillis
        if (lastFb == 0L) return 1_000L
        val remainingFb = (lastFb + MIN_FALLBACK_INTERVAL_MS) - now
        return remainingFb.coerceIn(1_000L, MIN_FALLBACK_INTERVAL_MS)
    }

    /**
     * Determines whether a conditional If-Modified-Since / If-None-Match header
     * should be attached on fallback ubilling requests. After
     * [FALLBACK_CONDITIONAL_MAX_AGE_MS] without a fresh 200 OK body, we force an
     * uncached fetch so stale reverse-proxy/CDN ETags cannot freeze alert states.
     */
    internal fun shouldSendFallbackConditionalHeaders(
        lastFull200Millis: Long,
        nowMillis: Long
    ): Boolean {
        if (lastFull200Millis <= 0L) return false
        val age = nowMillis - lastFull200Millis
        return age in 0L until FALLBACK_CONDITIONAL_MAX_AGE_MS
    }

    private fun resolveCleanToken(): String? {
        val raw = runCatching { tokenProvider() }.getOrNull()?.trim().orEmpty()
        if (raw.isBlank()) return null
        if (raw.contains("DEFAULT_VALUE") || raw.contains("YOUR_")) return null
        return raw
    }

    suspend fun fetchLiveAlerts(): List<LiveRegionAlert>? = fetchAlertsSnapshot()?.alerts

    suspend fun fetchAlertsSnapshot(): AlertsFeedSnapshot? = withContext(Dispatchers.IO) {
        val token = resolveCleanToken()
        var apiWarning: String? = null
        var fellBackFromPrimaryFailure = false
        val now = System.currentTimeMillis()

        // 1. Primary: official alerts.in.ua v1 API (If-Modified-Since / ETag conditional polling, 8 req/min)
        if (token != null) {
            val cached = lastAlertsInUaSnapshot
            if (now >= alertsInUaBackoffUntilMillis && now >= alertsInUaTransientBackoffUntilMillis) {
                val elapsed = now - lastAlertsInUaFetchMillis
                if (lastAlertsInUaFetchMillis > 0L && elapsed < MIN_ALERTS_IN_UA_INTERVAL_MS) {
                    if (cached != null) {
                        return@withContext cached.copy(
                            notModified = true,
                            fromNetwork = false,
                            roundTripMs = 0L
                        )
                    }
                    apiWarning = "alerts.in.ua: очікування вікна опитування"
                } else {
                    val callStart = System.currentTimeMillis()
                    val (parsed, err, notModified) = fetchAlertsInUa(token, now)
                    val rtt = (System.currentTimeMillis() - callStart).coerceAtLeast(0L)
                    when {
                        notModified && cached != null -> {
                            val refreshed = cached.copy(
                                fetchedAtMillis = System.currentTimeMillis(),
                                warning = null,
                                notModified = true,
                                fromNetwork = true,
                                roundTripMs = rtt
                            )
                            lastAlertsInUaFetchMillis = refreshed.fetchedAtMillis
                            lastAlertsInUaSnapshot = refreshed
                            alertsInUaRateLimitStreak = 0
                            alertsInUaAuthRejected = false
                            alertsInUaTransientBackoffUntilMillis = 0L
                            return@withContext refreshed
                        }
                        parsed != null -> {
                            val finishedAt = System.currentTimeMillis()
                            val snap = AlertsFeedSnapshot(
                                alerts = parsed,
                                source = AlertsFeedSource.ALERTS_IN_UA_API,
                                isAuthoritative = true,
                                fetchedAtMillis = finishedAt,
                                notModified = false,
                                fromNetwork = true,
                                roundTripMs = rtt
                            )
                            lastAlertsInUaFetchMillis = finishedAt
                            lastAlertsInUaSnapshot = snap
                            alertsInUaRateLimitStreak = 0
                            alertsInUaAuthRejected = false
                            alertsInUaTransientBackoffUntilMillis = 0L
                            return@withContext snap
                        }
                        else -> {
                            lastAlertsInUaFetchMillis = now
                            apiWarning = err
                            fellBackFromPrimaryFailure = true
                            // If this was a transient 5xx/timeout (not 429/401/403), briefly pivot to fast fallback
                            if (now >= alertsInUaBackoffUntilMillis) {
                                alertsInUaTransientBackoffUntilMillis = now + TRANSIENT_PRIMARY_BACKOFF_MS
                            }
                        }
                    }
                }
            } else {
                val backoffTarget = maxOf(alertsInUaBackoffUntilMillis, alertsInUaTransientBackoffUntilMillis)
                val remainSec = ((backoffTarget - now) / 1_000L).coerceAtLeast(1L)
                apiWarning = when {
                    alertsInUaAuthRejected -> "alerts.in.ua: помилка доступу, повтор через ${remainSec}с"
                    now < alertsInUaBackoffUntilMillis -> "alerts.in.ua: ліміт (429), пауза ${remainSec}с"
                    else -> "alerts.in.ua: тимчасовий збій, резерв (${remainSec}с)"
                }
            }
        }

        // 2. Real-time fallback: granular district-level UkraineAlarm raw feed via Ubilling
        // Bypass local throttle immediately when primary just failed in this same call.
        val cachedFb = lastFallbackSnapshot
        if (!fellBackFromPrimaryFailure && cachedFb != null && (now - lastFallbackFetchMillis) < MIN_FALLBACK_INTERVAL_MS) {
            return@withContext cachedFb.copy(
                warning = apiWarning,
                notModified = true,
                fromNetwork = false,
                roundTripMs = 0L
            )
        }
        val allowConditional = shouldSendFallbackConditionalHeaders(lastFallbackFull200Millis, now)
        val rawStart = System.currentTimeMillis()
        val (rawResult, rawNotModified) = runCatching {
            fetchUkraineAlarmRaw(UBILLING_RAW_URL, allowConditional)
        }.getOrDefault(null to false)
        val rawRtt = (System.currentTimeMillis() - rawStart).coerceAtLeast(0L)
        if (rawNotModified && cachedFb != null && cachedFb.source == AlertsFeedSource.UBILLING_RAW) {
            val finishedAt = System.currentTimeMillis()
            val refreshed = cachedFb.copy(
                fetchedAtMillis = finishedAt,
                warning = apiWarning,
                notModified = true,
                fromNetwork = true,
                roundTripMs = rawRtt
            )
            lastFallbackFetchMillis = finishedAt
            lastFallbackSnapshot = refreshed
            return@withContext refreshed
        }
        if (rawResult != null) {
            val finishedAt = System.currentTimeMillis()
            val snap = AlertsFeedSnapshot(
                alerts = rawResult,
                source = AlertsFeedSource.UBILLING_RAW,
                isAuthoritative = false,
                fetchedAtMillis = finishedAt,
                warning = apiWarning,
                notModified = false,
                fromNetwork = true,
                roundTripMs = rawRtt
            )
            lastFallbackFetchMillis = finishedAt
            lastFallbackFull200Millis = finishedAt
            lastFallbackSnapshot = snap
            return@withContext snap
        }

        // Avoid flapping immediately to oblast-only UBILLING_STATES on a single transient raw blip.
        if (cachedFb != null &&
            cachedFb.source == AlertsFeedSource.UBILLING_RAW &&
            lastFallbackFull200Millis > 0L &&
            (now - lastFallbackFull200Millis) < RAW_FALLBACK_GRACE_MS
        ) {
            lastFallbackFetchMillis = System.currentTimeMillis()
            return@withContext cachedFb.copy(
                warning = apiWarning ?: "UkraineAlarm API: короткий збій, повтор…",
                notModified = true,
                fromNetwork = false,
                roundTripMs = rawRtt
            )
        }

        // 3. Fallback: unified oblast-level feed
        val statesStart = System.currentTimeMillis()
        val (statesResult, statesNotModified) = runCatching {
            fetchUbillingStates(UBILLING_STATES_URL, allowConditional)
        }.getOrDefault(null to false)
        val statesRtt = (System.currentTimeMillis() - statesStart).coerceAtLeast(0L)
        if (statesNotModified && cachedFb != null && cachedFb.source == AlertsFeedSource.UBILLING_STATES) {
            val finishedAt = System.currentTimeMillis()
            val refreshed = cachedFb.copy(
                fetchedAtMillis = finishedAt,
                warning = apiWarning,
                notModified = true,
                fromNetwork = true,
                roundTripMs = statesRtt
            )
            lastFallbackFetchMillis = finishedAt
            lastFallbackSnapshot = refreshed
            return@withContext refreshed
        }
        if (statesResult != null) {
            val finishedAt = System.currentTimeMillis()
            val snap = AlertsFeedSnapshot(
                alerts = statesResult,
                source = AlertsFeedSource.UBILLING_STATES,
                isAuthoritative = false,
                fetchedAtMillis = finishedAt,
                warning = apiWarning,
                notModified = false,
                fromNetwork = true,
                roundTripMs = statesRtt
            )
            lastFallbackFetchMillis = finishedAt
            lastFallbackFull200Millis = finishedAt
            lastFallbackSnapshot = snap
            return@withContext snap
        }

        lastFallbackFetchMillis = System.currentTimeMillis()
        null
    }

    private fun fetchAlertsInUa(token: String, now: Long): Triple<List<LiveRegionAlert>?, String?, Boolean> {
        return runCatching {
            val builder = Request.Builder()
                .url(ALERTS_IN_UA_URL)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", "ABK_MONITOR/1.2")
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("Pragma", "no-cache")
            // devs.alerts.in.ua recommends If-Modified-Since (from Last-Modified) for 304 responses
            alertsInUaLastModified?.let { builder.header("If-Modified-Since", it) }
            alertsInUaEtag?.let { builder.header("If-None-Match", it) }
            client.newCall(builder.build()).execute().use { resp ->
                when (resp.code) {
                    304 -> Triple(null, null, true)
                    in 200..299 -> {
                        resp.header("ETag")?.let { alertsInUaEtag = it }
                        resp.header("Last-Modified")?.let { alertsInUaLastModified = it }
                        val body = resp.body?.string().orEmpty()
                        val list = parseAlertsInUaJson(body, now)
                        if (list != null) Triple(list, null, false)
                        else Triple(null, "alerts.in.ua: некоректна відповідь", false)
                    }
                    401 -> {
                        alertsInUaAuthRejected = true
                        alertsInUaBackoffUntilMillis = now + AUTH_ERROR_BACKOFF_MS
                        Triple(null, "alerts.in.ua: недійсний токен (401)", false)
                    }
                    403 -> {
                        alertsInUaAuthRejected = true
                        alertsInUaBackoffUntilMillis = now + AUTH_ERROR_BACKOFF_MS
                        Triple(null, "alerts.in.ua: доступ заборонено (403)", false)
                    }
                    429 -> {
                        alertsInUaRateLimitStreak = (alertsInUaRateLimitStreak + 1).coerceAtMost(4)
                        val exponentialMs = when (alertsInUaRateLimitStreak) {
                            1 -> 15_000L
                            2 -> 30_000L
                            3 -> 60_000L
                            else -> 120_000L
                        }
                        val retryAfterMs = parseRetryAfterMillis(resp.header("Retry-After"), now)
                        val backoffMs = maxOf(retryAfterMs ?: 0L, exponentialMs)
                        alertsInUaBackoffUntilMillis = now + backoffMs
                        val sec = (backoffMs / 1_000L).coerceAtLeast(1L)
                        Triple(null, "alerts.in.ua: ліміт (429), пауза ${sec}с", false)
                    }
                    else -> Triple(null, "alerts.in.ua: HTTP ${resp.code}", false)
                }
            }
        }.getOrElse {
            Triple(null, "alerts.in.ua: немає з'єднання", false)
        }
    }

    private fun fetchUkraineAlarmRaw(url: String, allowConditional: Boolean): Pair<List<LiveRegionAlert>?, Boolean> {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "ABK_MONITOR/1.2")
            .header("Accept", "application/json")
            .header("Cache-Control", if (allowConditional) "no-cache" else "no-cache, no-store, max-age=0")
            .header("Pragma", "no-cache")
        if (allowConditional) {
            ubillingRawLastModified?.let { builder.header("If-Modified-Since", it) }
            ubillingRawEtag?.let { builder.header("If-None-Match", it) }
        }
        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 304) return null to true
            if (!resp.isSuccessful) return null to false
            resp.header("ETag")?.let { ubillingRawEtag = it }
            resp.header("Last-Modified")?.let { ubillingRawLastModified = it }
            val body = resp.body?.string() ?: return null to false
            return parseUkraineAlarmRawJson(body, System.currentTimeMillis()) to false
        }
    }

    private fun fetchUbillingStates(url: String, allowConditional: Boolean): Pair<List<LiveRegionAlert>?, Boolean> {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "ABK_MONITOR/1.2")
            .header("Accept", "application/json")
            .header("Cache-Control", if (allowConditional) "no-cache" else "no-cache, no-store, max-age=0")
            .header("Pragma", "no-cache")
        if (allowConditional) {
            ubillingStatesLastModified?.let { builder.header("If-Modified-Since", it) }
            ubillingStatesEtag?.let { builder.header("If-None-Match", it) }
        }
        val body = client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 304) return null to true
            if (!resp.isSuccessful) return null to false
            resp.header("ETag")?.let { ubillingStatesEtag = it }
            resp.header("Last-Modified")?.let { ubillingStatesLastModified = it }
            resp.body?.string()
        } ?: return null to false
        val root = JSONObject(body)
        val states = root.optJSONObject("states") ?: return null to false
        val results = mutableListOf<LiveRegionAlert>()
        val now = System.currentTimeMillis()

        val keys = states.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val entry = states.optJSONObject(key) ?: continue
            if (!entry.optBoolean("alertnow", false)) continue

            val matchedOblast = matchOblast(key.lowercase(Locale.ROOT)) ?: continue
            val changedStr = entry.optString("changed", "")
            val startedAt = parseTimestamp(changedStr) ?: now

            results.add(
                LiveRegionAlert(
                    raionId = null,
                    oblastId = matchedOblast.id,
                    regionName = key,
                    startedAtMillis = startedAt,
                    threatType = ThreatType.AIR_ALERT
                )
            )
        }
        return results to false
    }
}

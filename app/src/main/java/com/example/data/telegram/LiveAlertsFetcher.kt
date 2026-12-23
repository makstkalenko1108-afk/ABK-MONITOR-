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
import org.json.JSONArray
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
    val warning: String? = null
)

/**
 * Fetches real-time official Ukrainian air-raid alert states (by district/raion and oblast).
 * Primary (when BuildConfig.ALERTS_IN_UA_TOKEN is configured via AI Studio Secrets panel):
 *   Official alerts.in.ua v1 API (Authorization: Bearer <token>) with 8s rate-limit guard.
 * Automatic fallback (when token is absent or API returns error/429):
 *   Open no-key aggregation endpoints (UkraineAlarm raw feed via Ubilling + unified oblast feed).
 */
class LiveAlertsFetcher(
    private val tokenProvider: () -> String = { BuildConfig.ALERTS_IN_UA_TOKEN }
) {
    companion object {
        private const val ALERTS_IN_UA_URL = "https://api.alerts.in.ua/v1/alerts/active.json"
        private const val UBILLING_RAW_URL = "https://ubilling.net.ua/aerialalerts/?source=ual&raw"
        private const val UBILLING_STATES_URL = "https://ubilling.net.ua/aerialalerts/"
        private const val MIN_ALERTS_IN_UA_INTERVAL_MS = 8_000L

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
                val title = str("location_title")
                if (title.isEmpty()) continue
                val locationType = str("location_type").lowercase(Locale.ROOT)
                val oblastTitle = str("location_oblast")
                val raionTitle = str("location_raion")
                val startedIso = str("started_at").ifBlank { str("updated_at") }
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

        private fun matchRaion(lowerName: String, oblastHintId: String? = null): RaionBoundary? {
            val cleaned = lowerName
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
                    raion.aliases.any { alias ->
                        lowerName.contains(alias) || cleaned == alias || alias == cleaned
                    }
                }
                if (found != null) return found
            }
            return null
        }

        private fun matchOblast(lowerName: String): OblastBoundary? {
            if (lowerName.isBlank()) return null
            return when {
                lowerName.contains("м. київ") || lowerName.contains("м.київ") || lowerName.contains("г. киев") || lowerName == "київ" ->
                    OblastPolygonsData.findOblastById("kyiv_city")
                lowerName.contains("крим") || lowerName.contains("крым") || lowerName.contains("севастоп") ->
                    OblastPolygonsData.findOblastById("crimea")
                else -> OblastPolygonsData.oblasts.firstOrNull { ob ->
                    ob.id != "kyiv_city" && ob.aliases.any { lowerName.contains(it) }
                }
            }
        }

        private fun parseTimestamp(raw: String?): Long? {
            if (raw.isNullOrBlank()) return null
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
                    sdf.parse(raw)?.time?.let { return it }
                }
            }
            return null
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile private var lastAlertsInUaFetchMillis: Long = 0L
    @Volatile private var lastAlertsInUaSnapshot: AlertsFeedSnapshot? = null

    fun hasAlertsInUaToken(): Boolean = resolveCleanToken() != null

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
        val now = System.currentTimeMillis()

        // 1. Primary: official alerts.in.ua v1 API when token is configured in AI Studio Secrets
        if (token != null) {
            val cached = lastAlertsInUaSnapshot
            if (cached != null && (now - lastAlertsInUaFetchMillis) < MIN_ALERTS_IN_UA_INTERVAL_MS) {
                return@withContext cached
            }
            val (parsed, err) = fetchAlertsInUa(token, now)
            if (parsed != null) {
                val snap = AlertsFeedSnapshot(
                    alerts = parsed,
                    source = AlertsFeedSource.ALERTS_IN_UA_API,
                    isAuthoritative = true,
                    fetchedAtMillis = now
                )
                lastAlertsInUaFetchMillis = now
                lastAlertsInUaSnapshot = snap
                return@withContext snap
            } else {
                apiWarning = err
            }
        }

        // 2. Fallback: granular district-level UkraineAlarm raw feed via Ubilling
        val rawResult = runCatching {
            fetchUkraineAlarmRaw(UBILLING_RAW_URL)
        }.getOrNull()
        if (rawResult != null) {
            return@withContext AlertsFeedSnapshot(
                alerts = rawResult,
                source = AlertsFeedSource.UBILLING_RAW,
                isAuthoritative = false,
                fetchedAtMillis = now,
                warning = apiWarning
            )
        }

        // 3. Fallback: unified oblast-level feed
        val statesResult = runCatching {
            fetchUbillingStates(UBILLING_STATES_URL)
        }.getOrNull()
        if (statesResult != null) {
            return@withContext AlertsFeedSnapshot(
                alerts = statesResult,
                source = AlertsFeedSource.UBILLING_STATES,
                isAuthoritative = false,
                fetchedAtMillis = now,
                warning = apiWarning
            )
        }

        null
    }

    private fun fetchAlertsInUa(token: String, now: Long): Pair<List<LiveRegionAlert>?, String?> {
        return runCatching {
            val req = Request.Builder()
                .url(ALERTS_IN_UA_URL)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", "ABK_MONITOR/1.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    in 200..299 -> {
                        val body = resp.body?.string().orEmpty()
                        val list = parseAlertsInUaJson(body, now)
                        if (list != null) list to null else null to "alerts.in.ua: некоректна відповідь"
                    }
                    401 -> null to "alerts.in.ua: недійсний токен (401)"
                    403 -> null to "alerts.in.ua: доступ заборонено (403)"
                    429 -> null to "alerts.in.ua: ліміт запитів (429)"
                    else -> null to "alerts.in.ua: HTTP ${resp.code}"
                }
            }
        }.getOrElse {
            null to "alerts.in.ua: немає з'єднання"
        }
    }

    private fun fetchUkraineAlarmRaw(url: String): List<LiveRegionAlert>? {
        val body = httpGet(url) ?: return null
        val trimmed = body.trim()
        val array: JSONArray? = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("raw")
                    ?: obj.optJSONArray("alerts")
                    ?: (obj.opt("raw") as? String)?.takeIf { it.trim().startsWith("[") }?.let { JSONArray(it) }
            }
            else -> null
        }
        if (array == null || array.length() == 0) return null

        val results = mutableListOf<LiveRegionAlert>()
        val now = System.currentTimeMillis()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val regionName = item.optString("regionName", "").trim()
            if (regionName.isEmpty()) continue
            val regionType = item.optString("regionType", "")
            val activeAlerts = item.optJSONArray("activeAlerts")
            if (activeAlerts == null || activeAlerts.length() == 0) continue

            val firstAlert = activeAlerts.optJSONObject(0)
            val startIso = firstAlert?.optString("startDate") ?: item.optString("lastUpdate")
            val startedAt = parseTimestamp(startIso) ?: now
            val alertTypeStr = firstAlert?.optString("alertType", "").orEmpty().lowercase(Locale.ROOT)
            val rawLvl = item.optString("alertLevel", "")
                .ifBlank { firstAlert?.optString("alertLevel", "").orEmpty() }
                .lowercase(Locale.ROOT)
            val levelArr = item.optJSONArray("activeAlertLevels")
            val levelTokens = buildList {
                if (levelArr != null) {
                    for (j in 0 until levelArr.length()) {
                        val obj = levelArr.optJSONObject(j)
                        val lv = obj?.optString("alertLevel", "")
                            ?: levelArr.optString(j, "")
                        if (lv.isNotBlank()) add(lv.lowercase(Locale.ROOT))
                    }
                }
            }
            val alertLevel = resolveAlertLevel(rawLvl, levelTokens, emptyList(), "")
            val threat = when {
                alertTypeStr.contains("artillery") || alertTypeStr.contains("urban") -> ThreatType.CAB_GLIDE_BOMB
                alertLevel == AirAlertLevel.YELLOW -> ThreatType.UAV
                else -> ThreatType.AIR_ALERT
            }

            val lowerName = regionName.lowercase(Locale.ROOT)
            val isDistrict = regionType.equals("District", ignoreCase = true) ||
                lowerName.contains("район") ||
                lowerName.contains("р-н")

            if (isDistrict) {
                val matchedRaion = matchRaion(lowerName)
                if (matchedRaion != null) {
                    results.add(
                        LiveRegionAlert(
                            raionId = matchedRaion.id,
                            oblastId = matchedRaion.oblastId,
                            regionName = regionName,
                            startedAtMillis = startedAt,
                            threatType = threat,
                            alertLevel = alertLevel
                        )
                    )
                }
            } else {
                val matchedOblast = matchOblast(lowerName)
                if (matchedOblast != null) {
                    results.add(
                        LiveRegionAlert(
                            raionId = null,
                            oblastId = matchedOblast.id,
                            regionName = regionName,
                            startedAtMillis = startedAt,
                            threatType = threat,
                            alertLevel = alertLevel
                        )
                    )
                }
            }
        }
        return results
    }

    private fun fetchUbillingStates(url: String): List<LiveRegionAlert>? {
        val body = httpGet(url) ?: return null
        val root = JSONObject(body)
        val states = root.optJSONObject("states") ?: return null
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
        return results
    }

    private fun httpGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ABK_MONITOR/1.0")
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return resp.body?.string()
        }
    }
}

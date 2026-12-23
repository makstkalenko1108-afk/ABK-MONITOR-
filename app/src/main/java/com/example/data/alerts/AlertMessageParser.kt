package com.example.data.alerts

import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.model.ActiveRegionAlertRecord
import com.example.data.model.AirAlertLevel
import com.example.data.model.AirAlertSystemConfig
import com.example.data.model.AlertAnalyticsSummary
import com.example.data.model.AlertHistoryEntry
import com.example.data.model.AlertRegionKind
import com.example.data.model.HomeLocation
import com.example.data.telegram.AutonomousTelegramFilterEngine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ParsedAlertEvent(
    val regionKey: String,
    val regionKind: AlertRegionKind,
    val regionName: String,
    val oblastId: String,
    val raionId: String?,
    val isStart: Boolean,
    val alertLevel: AirAlertLevel = AirAlertLevel.RED,
    val sourceChannel: String,
    val channelPriority: Int,
    val rawText: String,
    val publishedAtMillis: Long,
    val receivedAtMillis: Long,
    val latencyMs: Long
)

sealed interface AlertParseOutcome {
    data class Events(
        val events: List<ParsedAlertEvent>,
        val unmatchedNames: List<String> = emptyList()
    ) : AlertParseOutcome

    data class Ambiguous(
        val reason: String,
        val rawText: String,
        val unmatchedNames: List<String> = emptyList()
    ) : AlertParseOutcome

    data class IgnoredNoise(val reason: String) : AlertParseOutcome
}

object AlertMessageParser {

    private val retrospectiveNoisePatterns = listOf(
        "минулої ночі",
        "в минулу ніч",
        "в прошлую ночь",
        "тривога тривала",
        "тревога длилась",
        "за добу було",
        "за сутки было",
        "за тиждень",
        "за неделю",
        "підсумок",
        "підсумки",
        "итоги",
        "статистика",
        "найдовша тривога",
        "самая длинная тревога",
        "вчора тривога",
        "вчера тревога",
        "тривог за добу",
        "хронологія",
        "зведення",
        "нагадуємо"
    )

    private val hromadaRegex = Regex(
        """([А-ЯІЇЄҐа-яіїєґ'\-]{3,28}(?:ська|цька|зька|ської|цької|зької|ській|цькій|зькій|ская|цкая|ской))\s+(?:територіальна\s+)?(?:громада|громаді|громади|община|тг)""",
        RegexOption.IGNORE_CASE
    )

    private val raionPhraseRegex = Regex(
        """([А-ЯІЇЄҐа-яіїєґ'\-]{3,28}(?:ський|цький|зький|ському|цькому|зькому|ського|цького|зького|ский|цкий|ском|цком))\s+(?:район[іу]?|р-н[іу]?)""",
        RegexOption.IGNORE_CASE
    )

    private val oblastPhraseRegex = Regex(
        """([А-ЯІЇЄҐа-яіїєґ'\-]{3,28}(?:ська|цька|зька|ській|цькій|зькій|ської|цької|зької|ская|цкая|ской))\s+(?:област[іь]|обл\.?)""",
        RegexOption.IGNORE_CASE
    )

    fun parseAlertMessage(
        rawText: String,
        channelUsername: String,
        publishedAtMillis: Long,
        receivedAtMillis: Long = System.currentTimeMillis(),
        config: AirAlertSystemConfig = AirAlertSystemConfig(),
        channelPriority: Int = 50
    ): AlertParseOutcome {
        val cleaned = rawText.replace(Regex("""\s+"""), " ").trim()
        if (cleaned.isEmpty()) return AlertParseOutcome.IgnoredNoise("empty")

        val lower = cleaned.lowercase(Locale("uk", "UA"))

        // 1. Strict false-positive & news retrospective filter
        if (retrospectiveNoisePatterns.any { lower.contains(it) }) {
            return AlertParseOutcome.IgnoredNoise("retrospective_alert_summary")
        }
        if (AutonomousTelegramFilterEngine.isNewsOrAftermathReport(lower) ||
            AutonomousTelegramFilterEngine.isBatchRetrospectiveSummary(lower)
        ) {
            return AlertParseOutcome.IgnoredNoise("news_or_aftermath")
        }

        // 2. Detect start vs all-clear intent (templates + emoji + casing)
        val hasClearEmoji = cleaned.contains("🟢") || cleaned.contains("✅")
        val hasYellowEmoji = cleaned.contains("🟡") || cleaned.contains("⚠")
        val hasStartEmoji = cleaned.contains("🔴") || cleaned.contains("🚨") || hasYellowEmoji

        val matchesClear = config.clearTemplates.any { lower.contains(it.lowercase(Locale("uk", "UA"))) } ||
            lower.contains("відбій") || lower.contains("отбой")
        val matchesStart = config.startTemplates.any { lower.contains(it.lowercase(Locale("uk", "UA"))) } ||
            lower.contains("повітряна тривога") || lower.contains("воздушная тревога")

        // Ignore generic target chatter that mentions no alert template
        val isStartIntent: Boolean = when {
            matchesClear && !matchesStart -> false
            matchesStart && !matchesClear -> true
            matchesClear && matchesStart -> {
                val clearIdx = listOf("відбій", "отбой").mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull() ?: Int.MAX_VALUE
                val startIdx = listOf("повітряна тривога", "воздушная тревога", "оголошено тривогу", "жовта тривога", "жовтий рівень").mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull() ?: Int.MAX_VALUE
                if (clearIdx == startIdx) {
                    return AlertParseOutcome.Ambiguous("Суперечливі фрази початку та відбою", cleaned)
                }
                startIdx < clearIdx
            }
            hasClearEmoji && !hasStartEmoji -> false
            hasStartEmoji && !hasClearEmoji && (lower.contains("тривог") || lower.contains("тревог") || lower.contains("небезпек")) -> true
            else -> return AlertParseOutcome.IgnoredNoise("no_alert_intent")
        }

        val mentionsYellow = hasYellowEmoji ||
            lower.contains("жовт") || lower.contains("жёлт") ||
            lower.contains("підвищена небезпека") || lower.contains("дронова небезпека") ||
            lower.contains("загроза бпла") || lower.contains("загроза дронів")
        val mentionsSevere = cleaned.contains("🔴") || cleaned.contains("🚨") ||
            lower.contains("червон") || lower.contains("красн") ||
            lower.contains("ракет") || lower.contains("баліст") || lower.contains("баллист") ||
            lower.contains("кинджал") || lower.contains("іскандер") || lower.contains("артобстріл")
        val parsedAlertLevel = if (isStartIntent && mentionsYellow && !mentionsSevere) {
            AirAlertLevel.YELLOW
        } else {
            AirAlertLevel.RED
        }

        // 3. Extract matching regions (supports multiple regions per post!)
        val resolved = LinkedHashMap<String, ParsedAlertEvent>()
        val unmatched = LinkedHashSet<String>()
        val latency = (receivedAtMillis - publishedAtMillis).coerceAtLeast(0L)

        fun addRegion(
            key: String,
            kind: AlertRegionKind,
            name: String,
            oblastId: String,
            raionId: String? = null
        ) {
            if (!resolved.containsKey(key)) {
                resolved[key] = ParsedAlertEvent(
                    regionKey = key,
                    regionKind = kind,
                    regionName = name,
                    oblastId = oblastId,
                    raionId = raionId,
                    isStart = isStartIntent,
                    alertLevel = parsedAlertLevel,
                    sourceChannel = channelUsername,
                    channelPriority = channelPriority,
                    rawText = cleaned,
                    publishedAtMillis = publishedAtMillis,
                    receivedAtMillis = receivedAtMillis,
                    latencyMs = latency
                )
            }
        }

        // 3a. Admin-editable region alias table (highest precedence, preserves kyiv_city vs kyiv_oblast!)
        config.regionAliases.forEach { (rawAlias, targetId) ->
            val alias = rawAlias.trim().lowercase(Locale("uk", "UA"))
            if (alias.isNotEmpty() && lower.contains(alias)) {
                resolveIdToRegion(targetId)?.let { (k, kind, name, obId, rId) ->
                    addRegion(k, kind, name, obId, rId)
                }
            }
        }

        // 3b. Explicit Kyiv city separation: match ONLY "м. київ", "місто київ", "г. киев", standalone "київ" not followed by "ськ"
        val hasKyivCity = Regex("""(?:м\.?\s*київ|місто\s+київ|г\.?\s*киев|город\s+киев|(?<![а-яіїєґ])київ(?![а-яіїєґ]|ськ)|(?<![а-яіїєґ])києв[іу]?(?![а-яіїєґ]|ськ))""", RegexOption.IGNORE_CASE)
            .containsMatchIn(lower)
        val mentionsKyivOblastOnly = lower.contains("київськ") || lower.contains("київщин") || lower.contains("киевск")
        if (hasKyivCity) {
            addRegion("kyiv_city", AlertRegionKind.CITY, "м. Київ", "kyiv_city", null)
        }
        if (mentionsKyivOblastOnly) {
            addRegion("kyiv_oblast", AlertRegionKind.OBLAST, "Київська область", "kyiv_oblast", null)
        }

        // 3c. Match Raions (declension-aware)
        raionPhraseRegex.findAll(lower).forEach { m ->
            val phrase = m.value.trim()
            val stem = m.groupValues[1].lowercase(Locale("uk", "UA")).take(5)
            val raion = RaionBoundariesData.raions.firstOrNull { r ->
                r.oblastId != "kyiv_city" && (
                    r.aliases.any { a -> phrase.contains(a) || a.startsWith(stem) } ||
                        r.nameUk.lowercase(Locale("uk", "UA")).startsWith(stem)
                    )
            }
            if (raion != null) {
                addRegion(raion.id, AlertRegionKind.RAION, raion.nameUk, raion.oblastId, raion.id)
            } else {
                unmatched.add(phrase)
            }
        }

        // Direct raion alias scan (e.g. "бучанському", "броварський")
        RaionBoundariesData.raions.forEach { r ->
            if (r.oblastId == "kyiv_city") return@forEach
            val baseStem = r.nameUk.substringBefore(" ").lowercase(Locale("uk", "UA")).take(6)
            if (baseStem.length >= 4 && lower.contains(baseStem) && (lower.contains("район") || lower.contains("р-н"))) {
                addRegion(r.id, AlertRegionKind.RAION, r.nameUk, r.oblastId, r.id)
            }
        }

        // 3d. Match Hromadas
        hromadaRegex.findAll(lower).forEach { m ->
            val phrase = m.value.trim()
            val stem = m.groupValues[1].lowercase(Locale("uk", "UA")).take(5)
            val raion = RaionBoundariesData.raions.firstOrNull { r ->
                r.oblastId != "kyiv_city" && r.nameUk.lowercase(Locale("uk", "UA")).startsWith(stem)
            }
            if (raion != null) {
                val hKey = "hromada_${raion.id}_$stem"
                addRegion(hKey, AlertRegionKind.HROMADA, phrase.replaceFirstChar { it.uppercase() }, raion.oblastId, raion.id)
            } else {
                unmatched.add(phrase)
            }
        }

        // 3e. Match Oblasts (excluding kyiv_city and keeping kyiv_oblast strict)
        oblastPhraseRegex.findAll(lower).forEach { m ->
            val phrase = m.value.trim()
            val stem = m.groupValues[1].lowercase(Locale("uk", "UA")).take(5)
            val oblast = OblastPolygonsData.oblasts.firstOrNull { ob ->
                ob.id != "kyiv_city" && (
                    ob.aliases.any { a -> phrase.contains(a) || a.startsWith(stem) } ||
                        ob.nameUk.lowercase(Locale("uk", "UA")).startsWith(stem)
                    )
            }
            if (oblast != null) {
                addRegion(oblast.id, AlertRegionKind.OBLAST, oblast.nameUk, oblast.id, null)
            } else {
                unmatched.add(phrase)
            }
        }

        // Also match bare oblast names/aliases if not already captured
        OblastPolygonsData.oblasts.forEach { ob ->
            if (ob.id == "kyiv_city" || ob.id == "kyiv_oblast") return@forEach
            val stem = ob.nameUk.substringBefore(" ").lowercase(Locale("uk", "UA")).take(6)
            val matched = ob.aliases.any { a -> a.length >= 5 && lower.contains(a) } ||
                (stem.length >= 5 && lower.contains(stem))
            if (matched) {
                // Only add oblast-level alert if no raion of that oblast was explicitly isolated (unless "область" is said)
                val hasSubRaion = resolved.values.any { it.oblastId == ob.id && it.raionId != null }
                if (!hasSubRaion || lower.contains("област")) {
                    addRegion(ob.id, AlertRegionKind.OBLAST, ob.nameUk, ob.id, null)
                }
            }
        }

        return if (resolved.isEmpty()) {
            AlertParseOutcome.Ambiguous(
                reason = if (unmatched.isNotEmpty()) {
                    "Невідомий регіон: ${unmatched.joinToString(", ")}"
                } else {
                    "Не вдалося визначити регіон у повідомленні про тривогу"
                },
                rawText = cleaned,
                unmatchedNames = unmatched.toList()
            )
        } else {
            AlertParseOutcome.Events(resolved.values.toList(), unmatched.toList())
        }
    }

    private fun resolveIdToRegion(targetId: String): RegionRef? {
        OblastPolygonsData.findOblastById(targetId)?.let { ob ->
            val kind = if (ob.id == "kyiv_city") AlertRegionKind.CITY else AlertRegionKind.OBLAST
            return RegionRef(ob.id, kind, ob.nameUk, ob.id, null)
        }
        RaionBoundariesData.findRaionById(targetId)?.let { r ->
            return RegionRef(r.id, AlertRegionKind.RAION, r.nameUk, r.oblastId, r.id)
        }
        return null
    }

    private data class RegionRef(
        val key: String,
        val kind: AlertRegionKind,
        val name: String,
        val oblastId: String,
        val raionId: String?
    )

    /**
     * Deduplicates identical start/clear events coming from multiple alert channels within [windowSeconds].
     * Retains the highest-priority source channel and earliest publication timestamp.
     */
    fun deduplicateAlertEvents(
        events: List<ParsedAlertEvent>,
        windowSeconds: Int = 90
    ): List<ParsedAlertEvent> {
        if (events.size <= 1) return events
        val windowMs = windowSeconds.coerceIn(10, 600) * 1000L
        val sorted = events.sortedWith(
            compareBy<ParsedAlertEvent> { it.publishedAtMillis }
                .thenByDescending { it.channelPriority }
        )
        val result = mutableListOf<ParsedAlertEvent>()
        for (ev in sorted) {
            val dupIdx = result.indexOfFirst { existing ->
                existing.regionKey == ev.regionKey &&
                    existing.isStart == ev.isStart &&
                    kotlin.math.abs(existing.publishedAtMillis - ev.publishedAtMillis) <= windowMs
            }
            if (dupIdx == -1) {
                result.add(ev)
            } else {
                val existing = result[dupIdx]
                val mergedLevel = if (ev.isStart && (existing.alertLevel == AirAlertLevel.RED || ev.alertLevel == AirAlertLevel.RED)) {
                    AirAlertLevel.RED
                } else existing.alertLevel
                if (ev.channelPriority > existing.channelPriority) {
                    result[dupIdx] = ev.copy(
                        publishedAtMillis = minOf(existing.publishedAtMillis, ev.publishedAtMillis),
                        alertLevel = mergedLevel
                    )
                } else if (mergedLevel != existing.alertLevel) {
                    result[dupIdx] = existing.copy(alertLevel = mergedLevel)
                }
            }
        }
        return result
    }

    /**
     * Marks alerts as stale when source connection timed out, and flags overdue alerts (> overdueAlertMinutes).
     * Never silently drops an active alert — protects against false all-clears!
     */
    fun applyHealthFlags(
        alerts: Map<String, ActiveRegionAlertRecord>,
        lastSyncMillis: Long,
        nowMillis: Long,
        staleThresholdSeconds: Int,
        overdueAlertMinutes: Int
    ): Map<String, ActiveRegionAlertRecord> {
        val stale = lastSyncMillis <= 0L || (nowMillis - lastSyncMillis) > staleThresholdSeconds.coerceAtLeast(30) * 1000L
        val overdueMs = overdueAlertMinutes.coerceAtLeast(15) * 60_000L
        return alerts.mapValues { (_, rec) ->
            val overdue = rec.active && (nowMillis - rec.startedAtMillis) > overdueMs
            rec.copy(isStale = stale, isOverdue = overdue)
        }
    }

    fun computeAlertAnalytics(
        history: List<AlertHistoryEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ): AlertAnalyticsSummary {
        val kyivTz = TimeZone.getTimeZone("Europe/Kyiv")
        val dayFmt = SimpleDateFormat("dd.MM", Locale.US).apply { timeZone = kyivTz }
        val calToday = Calendar.getInstance(kyivTz).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = calToday.timeInMillis
        val weekStart = todayStart - 6L * 86_400_000L

        val todayCount = history.count { it.startedAtMillis >= todayStart }
        val weekEntries = history.filter { it.startedAtMillis >= weekStart }

        val dailyMap = LinkedHashMap<String, Int>()
        for (d in 6 downTo 0) {
            val dayMs = todayStart - d * 86_400_000L
            dailyMap[dayFmt.format(Date(dayMs))] = 0
        }
        weekEntries.forEach { e ->
            val key = dayFmt.format(Date(e.startedAtMillis))
            if (dailyMap.containsKey(key)) {
                dailyMap[key] = (dailyMap[key] ?: 0) + 1
            }
        }

        val longest = history
            .sortedByDescending { if (it.durationMillis > 0L) it.durationMillis else ((it.endedAtMillis ?: nowMillis) - it.startedAtMillis) }
            .take(10)

        val byOblast = history
            .groupingBy { OblastPolygonsData.findOblastById(it.oblastId)?.nameUk ?: it.regionName }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key to it.value }

        return AlertAnalyticsSummary(
            todayCount = todayCount,
            weekCount = weekEntries.size,
            dailyCounts = dailyMap.entries.map { it.key to it.value },
            longestAlerts = longest,
            byOblastCounts = byOblast
        )
    }

    fun exportAlertHistoryCsv(history: List<AlertHistoryEntry>): String {
        val kyivTz = TimeZone.getTimeZone("Europe/Kyiv")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = kyivTz }
        val sb = StringBuilder()
        sb.appendLine("region,started_at,ended_at,duration_minutes,source_channel,manual_override,message_text")
        history.sortedByDescending { it.startedAtMillis }.forEach { e ->
            val startStr = fmt.format(Date(e.startedAtMillis))
            val endStr = e.endedAtMillis?.let { fmt.format(Date(it)) }.orEmpty()
            val durMin = (e.durationMillis / 60_000L).coerceAtLeast(0L)
            sb.appendLine(
                listOf(
                    csvEscape(e.regionName),
                    csvEscape(startStr),
                    csvEscape(endStr),
                    durMin.toString(),
                    csvEscape(e.sourceChannel),
                    e.manualOverride.toString(),
                    csvEscape(e.messageText)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    /**
     * Strict district-level sound scoping:
     * - If [selectedRegionsOnly] is true (default), sound plays ONLY for the user's own district
     *   (or an oblast-wide alert covering that district).
     * - Unconfigured home location stays silent so users never hear alerts from random regions.
     * - Kyiv city (kyiv_city) and Kyiv oblast (kyiv_oblast) are strictly isolated.
     * - Alerts in a different raion inside the same oblast NEVER trigger sound.
     */
    fun shouldPlayAlertSoundForRegion(
        record: ActiveRegionAlertRecord,
        home: HomeLocation,
        selectedRegionsOnly: Boolean = true
    ): Boolean {
        if (!selectedRegionsOnly) return true
        if (!home.isConfigured) return false

        if (home.oblastId == "kyiv_city") {
            return record.regionKey == "kyiv_city" || record.oblastId == "kyiv_city"
        }
        if (record.regionKey == "kyiv_city" || record.oblastId == "kyiv_city") {
            return false
        }

        val homeRaionId = home.raionId
        if (!homeRaionId.isNullOrBlank()) {
            if (record.regionKey == homeRaionId || record.raionId == homeRaionId) {
                return true
            }
            val isWholeOblastAlert = record.raionId == null && record.regionKind == AlertRegionKind.OBLAST
            return isWholeOblastAlert && !home.oblastId.isNullOrBlank() && record.oblastId == home.oblastId
        }

        val homeOblastId = home.oblastId
        if (!homeOblastId.isNullOrBlank()) {
            return record.oblastId == homeOblastId
        }

        return false
    }

    private fun csvEscape(raw: String): String {
        val clean = raw.replace("\r", " ").replace("\n", " ")
        return "\"" + clean.replace("\"", "\"\"") + "\""
    }
}

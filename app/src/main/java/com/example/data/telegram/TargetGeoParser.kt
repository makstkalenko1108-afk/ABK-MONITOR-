package com.example.data.telegram

import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.model.LiveRegionAlert
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.ThreatType
import kotlin.math.abs
import kotlin.math.roundToInt

data class FusionResult(
    val targets: List<RadarTarget>,
    val oblastStatuses: Map<String, RegionStatus>,
    val raionStatuses: Map<String, RaionStatus>
)

object TargetGeoParser {

    private val quantityRegex = Regex(
        """(?:до\s+)?(\d{1,2})\s*[xх×]?\s*(?:бпла|бплa|шахед|шахід|дрон|ракет|каб|цел|ціл)""",
        RegexOption.IGNORE_CASE
    )
    private val prefixQtyRegex = Regex(
        """(\d{1,2})\s*[xх×]\s*""",
        RegexOption.IGNORE_CASE
    )
    private val coursePhraseRegex = Regex(
        """(?:курс(?:\s+на)?|напрямок(?:\s+на)?|направление(?:\s+на)?|летит(?:\s+на)?|летять(?:\s+на)?|рух(?:\s+на|\s+у\s+напрямку|\s+в\s+сторону)?|вектор(?:\s+на)?|в\s+сторону|через\s+[\wа-яА-ЯёЁіїєґІЇЄҐ'-]+\s+на)\s+([а-яА-ЯёЁіїєґІЇЄҐ'-]{3,28}(?:\s+[а-яА-ЯёЁіїєґІЇЄҐ'-]{3,20})?)""",
        RegexOption.IGNORE_CASE
    )
    private val speedRegex = Regex(
        """(?:(?:швидк(?:ість|ості|істю)?|скорост(?:ь|и|ью)?|v\s*=|до|близько|~)\s*)?(\d{2,4})\s*(?:км\s*/\s*год|км/год|км/ч|km/h)""",
        RegexOption.IGNORE_CASE
    )

    private data class TokenSpan(val start: Int, val normalized: String)

    private val aliasIndex: Map<String, List<CityBoundary>> by lazy {
        val map = LinkedHashMap<String, MutableList<CityBoundary>>(CityGazetteerData.cities.size * 3)
        for (city in CityGazetteerData.cities) {
            for (rawAlias in city.aliases) {
                val key = normalizePhraseKey(rawAlias)
                if (key.length >= 2) {
                    val list = map.getOrPut(key) { mutableListOf() }
                    if (list.none { it.id == city.id }) {
                        list.add(city)
                    }
                }
            }
        }
        map
    }

    private fun normalizePhraseKey(raw: String): String {
        val sb = StringBuilder(raw.length)
        var lastSpace = true
        for (ch in raw.lowercase()) {
            if (ch.isLetterOrDigit() || ch == '\'' || ch == '’' || ch == '-') {
                sb.append(if (ch == '’') '\'' else ch)
                lastSpace = false
            } else if (!lastSpace) {
                sb.append(' ')
                lastSpace = true
            }
        }
        return sb.toString().trim()
    }

    private fun tokenize(lower: String): List<TokenSpan> {
        val result = ArrayList<TokenSpan>(24)
        var start = -1
        val sb = StringBuilder()
        for (i in lower.indices) {
            val ch = lower[i]
            val isTokenChar = ch.isLetterOrDigit() || ch == '\'' || ch == '’' || ch == '-'
            if (isTokenChar) {
                if (start < 0) start = i
                sb.append(if (ch == '’') '\'' else ch)
            } else if (start >= 0) {
                result.add(TokenSpan(start, sb.toString()))
                sb.setLength(0)
                start = -1
            }
        }
        if (start >= 0) {
            result.add(TokenSpan(start, sb.toString()))
        }
        return result
    }

    private val genericGoalRegex = Regex("""(?:^|[^\p{L}])(?:ціл[іь]?|цел[иь]?)(?:$|[^\p{L}])""", RegexOption.IGNORE_CASE)
    private val routeContinuationPrefixRegex = Regex(
        """^\s*(?:проліт|пролет|через|курс(?:ом)?|напрям(?:ок|ом)?|направлени[ея]|рух(?:ається|аються)?|у\s+бік|в\s+бік|в\s+сторону|вектор|по\s+точках|далі\s+(?:на|у|в|через))\b""",
        RegexOption.IGNORE_CASE
    )
    private val emojiBoundaryRegex = Regex("""(?<!^)\s*(?=[❗️‼️🔴🟡🟢🟠⚠️🚀🛸✈️🛩])\s*""")
    private val conjunctionSplitRegex = Regex(
        """(?i)(?:\)\s*,?\s*|\s+(?:і\s+потім|а\s+потім|та\s+потім|потім|також|а\s+також|паралельно|окремо)\s+|;\s*|\n+|\s*[•|]\s*|\.\s+)"""
    )

    fun parseMessageSegments(
        id: String,
        channelUsername: String,
        channelTitle: String,
        regionHint: String?,
        rawText: String,
        timestampMillis: Long,
        isSimulated: Boolean = false
    ): List<ParsedTelegramMessage> {
        val clauses = splitIntoIndependentClauses(rawText)
        if (clauses.size <= 1) {
            return listOf(
                parseMessage(
                    id = id,
                    channelUsername = channelUsername,
                    channelTitle = channelTitle,
                    regionHint = regionHint,
                    rawText = rawText,
                    timestampMillis = timestampMillis,
                    isSimulated = isSimulated
                )
            )
        }

        val overallThreat = classifyThreat(rawText.lowercase())
        val fallbackMovingThreat = when (overallThreat) {
            ThreatType.BALLISTIC,
            ThreatType.CRUISE_MISSILE,
            ThreatType.UAV,
            ThreatType.CAB_GLIDE_BOMB,
            ThreatType.AVIATION,
            ThreatType.RECON_DRONE -> overallThreat
            else -> ThreatType.UAV
        }

        val parsed = clauses.mapIndexed { idx, clause ->
            val seg = parseMessageInternal(
                id = "${id}_seg$idx",
                channelUsername = channelUsername,
                channelTitle = channelTitle,
                regionHint = if (idx == 0) regionHint else null,
                rawText = clause,
                timestampMillis = timestampMillis,
                isSimulated = isSimulated,
                fallbackThreatForGenericGoal = fallbackMovingThreat
            )
            seg
        }

        val meaningfulTargets = parsed.filter {
            it.coordinate != null &&
                it.threatType != ThreatType.INFO &&
                it.threatType != ThreatType.ALL_CLEAR &&
                it.threatType != ThreatType.AIR_ALERT
        }
        val distinctRegions = meaningfulTargets.mapNotNull { it.oblastId ?: it.raionId ?: it.cityId }.distinct()
        val hasMixedThreats = parsed.map { it.threatType }.filter { it != ThreatType.INFO }.distinct().size >= 2

        return if (meaningfulTargets.size >= 2 && (distinctRegions.size >= 2 || hasMixedThreats || clauses.all { !it.contains("тривог", ignoreCase = true) })) {
            meaningfulTargets.ifEmpty {
                listOf(parseMessage(id, channelUsername, channelTitle, regionHint, rawText, timestampMillis, isSimulated))
            }
        } else {
            listOf(
                parseMessage(
                    id = id,
                    channelUsername = channelUsername,
                    channelTitle = channelTitle,
                    regionHint = regionHint,
                    rawText = rawText,
                    timestampMillis = timestampMillis,
                    isSimulated = isSimulated
                )
            )
        }
    }

    private fun splitIntoIndependentClauses(rawText: String): List<String> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Step 1: Split by lines or inline threat emojis first
        val firstPass = trimmed.split(emojiBoundaryRegex)
            .flatMap { it.split('\n', ';', '•', '|') }
            .map { it.trim() }
            .filter { it.length >= 4 }

        // Step 2: Further split compound clauses on ")", "і потім", "також", ". ", etc.
        // ONLY when the following clause is NOT a route continuation (e.g., "Поділ (Виноградар), курс на Печерськ").
        val result = mutableListOf<String>()
        for (chunk in firstPass) {
            val parts = chunk.split(conjunctionSplitRegex)
                .map { it.trim().trimStart(',', ')', '-', '—', ':').trimEnd('(', ')').trim() }
                .filter { it.length >= 4 }
            if (parts.size <= 1) {
                result.add(chunk)
                continue
            }
            var buffer = parts.first()
            for (i in 1 until parts.size) {
                val next = parts[i]
                val nextLower = next.lowercase()
                val isRouteCont = routeContinuationPrefixRegex.containsMatchIn(nextLower)
                val nextHasLocation = hasExplicitGeo(nextLower)
                val nextHasThreatOrGoal = classifyThreat(nextLower) != ThreatType.INFO || genericGoalRegex.containsMatchIn(nextLower)
                if (!isRouteCont && nextHasLocation && nextHasThreatOrGoal) {
                    result.add(buffer)
                    buffer = next
                } else {
                    buffer = "$buffer $next"
                }
            }
            result.add(buffer)
        }
        return result.distinct()
    }

    private fun hasExplicitGeo(lower: String): Boolean {
        if (OblastPolygonsData.oblasts.any { ob ->
                ob.aliases.any { alias -> if (alias.length <= 4) findWordStart(lower, alias) >= 0 else lower.contains(alias) }
            }
        ) return true
        if (RaionBoundariesData.raions.any { rn ->
                rn.aliases.any { alias -> if (alias.length <= 5) findWordStart(lower, alias) >= 0 else lower.contains(alias) }
            }
        ) return true
        return tokenize(lower).any { aliasIndex.containsKey(it.normalized) }
    }

    fun parseMessage(
        id: String,
        channelUsername: String,
        channelTitle: String,
        regionHint: String?,
        rawText: String,
        timestampMillis: Long,
        isSimulated: Boolean = false
    ): ParsedTelegramMessage = parseMessageInternal(
        id = id,
        channelUsername = channelUsername,
        channelTitle = channelTitle,
        regionHint = regionHint,
        rawText = rawText,
        timestampMillis = timestampMillis,
        isSimulated = isSimulated,
        fallbackThreatForGenericGoal = null
    )

    private fun parseMessageInternal(
        id: String,
        channelUsername: String,
        channelTitle: String,
        regionHint: String?,
        rawText: String,
        timestampMillis: Long,
        isSimulated: Boolean = false,
        fallbackThreatForGenericGoal: ThreatType? = null
    ): ParsedTelegramMessage {
        val lower = rawText.lowercase()
        var threatType = classifyThreat(lower)
        if (threatType == ThreatType.INFO && genericGoalRegex.containsMatchIn(lower)) {
            threatType = fallbackThreatForGenericGoal ?: ThreatType.UAV
        }
        val quantity = extractQuantity(lower)

        val explicitlyMatchedRaions = RaionBoundariesData.raions.filter { raion ->
            raion.aliases.any { alias ->
                if (alias.length <= 5) findWordStart(lower, alias) >= 0 else lower.contains(alias)
            }
        }
        val explicitlyMatchedOblasts = OblastPolygonsData.oblasts.filter { oblast ->
            oblast.aliases.any { alias ->
                if (alias.length <= 4) findWordStart(lower, alias) >= 0 else lower.contains(alias)
            }
        }

        val preferredOblasts = (
            explicitlyMatchedOblasts.map { it.id } +
                explicitlyMatchedRaions.map { it.oblastId } +
                listOfNotNull(regionHint)
            ).toSet()

        val mentionedCities = findMentionedCities(lower, preferredOblasts)
        var primaryCity = mentionedCities.firstOrNull()
        var targetCity: CityBoundary? = null

        val courseMatch = coursePhraseRegex.find(lower)
        val courseTargetPhrase = courseMatch?.groupValues?.getOrNull(1)?.trim()
        if (courseTargetPhrase != null) {
            val phraseKey = normalizePhraseKey(courseTargetPhrase)
            val courseTokens = phraseKey.split(' ').filter { it.isNotBlank() }
            outer@ for (len in minOf(3, courseTokens.size) downTo 1) {
                for (i in 0..(courseTokens.size - len)) {
                    val key = courseTokens.subList(i, i + len).joinToString(" ")
                    val cands = aliasIndex[key]
                    if (cands != null) {
                        targetCity = disambiguateCandidate(cands, preferredOblasts, mentionedCities)
                        break@outer
                    }
                }
            }
        }
        if (targetCity == null && mentionedCities.size >= 2) {
            targetCity = mentionedCities.last()
        }
        if (primaryCity == targetCity && mentionedCities.size >= 2) {
            primaryCity = mentionedCities[0]
            targetCity = mentionedCities.last()
        }

        // CRITICAL: city "kyiv" alone does NOT restrict alerts to one Kyiv district —
        // city-wide alerts apply to all 10 Kyiv City districts unless specific microdistricts/raions were mentioned!
        val specificCityRaionIds = mentionedCities
            .filter { it.id != "kyiv" }
            .map { it.raionId }
        val specificRaionIds = (explicitlyMatchedRaions.map { it.id } + specificCityRaionIds).distinct()

        val matchedOblast = primaryCity?.oblastId?.let { OblastPolygonsData.findOblastById(it) }
            ?: explicitlyMatchedRaions.firstOrNull()?.oblastId?.let { OblastPolygonsData.findOblastById(it) }
            ?: explicitlyMatchedOblasts.firstOrNull()
            ?: if (threatType != ThreatType.INFO) regionHint?.let { OblastPolygonsData.findOblastById(it) } else null

        val mentionedOblastIds = (
            explicitlyMatchedOblasts.map { it.id } +
                mentionedCities.map { it.oblastId } +
                explicitlyMatchedRaions.map { it.oblastId }
            ).distinct().ifEmpty {
            listOfNotNull(matchedOblast?.id)
        }

        val coordinate = primaryCity?.center ?: explicitlyMatchedRaions.firstOrNull()?.center ?: matchedOblast?.center
        val resolvedRaionId = when {
            primaryCity != null && primaryCity.id != "kyiv" -> primaryCity.raionId
            explicitlyMatchedRaions.isNotEmpty() -> explicitlyMatchedRaions.first().id
            primaryCity != null -> primaryCity.raionId
            else -> coordinate?.let { RaionBoundariesData.findNearestRaion(it, matchedOblast?.id)?.id }
        }

        // Ordered point-to-point route extracted from message settlements
        val routeCities = buildList {
            addAll(mentionedCities)
            if (targetCity != null && none { it.id == targetCity.id }) {
                add(targetCity)
            }
        }
        val routePoints = mutableListOf<LatLon>()
        val routeLabels = mutableListOf<String>()
        for (rc in routeCities) {
            if (routePoints.isEmpty() || GeoMath.distanceKm(routePoints.last(), rc.center) >= 1.5) {
                routePoints.add(rc.center)
                routeLabels.add(rc.nameUk)
            }
        }
        if (routePoints.isEmpty() && coordinate != null) {
            routePoints.add(coordinate)
            routeLabels.add(primaryCity?.nameUk ?: explicitlyMatchedRaions.firstOrNull()?.nameUk ?: matchedOblast?.nameUk ?: "")
        }

        val (headingDeg, headingLabel) = resolveHeading(lower, primaryCity, targetCity)
        val parsedSpeed = extractSpeedKmh(lower, threatType)

        return ParsedTelegramMessage(
            id = id,
            channelUsername = channelUsername,
            channelTitle = channelTitle,
            rawText = rawText,
            timestampMillis = timestampMillis,
            threatType = threatType,
            quantity = quantity,
            oblastId = matchedOblast?.id,
            raionId = resolvedRaionId,
            mentionedRaionIds = specificRaionIds,
            mentionedOblastIds = mentionedOblastIds,
            cityId = primaryCity?.id,
            cityNameRu = primaryCity?.nameUk,
            targetCityId = targetCity?.id,
            targetCityNameRu = targetCity?.nameUk,
            coordinate = coordinate,
            headingDegrees = headingDeg,
            headingLabel = headingLabel,
            routePoints = routePoints,
            routeLabels = routeLabels,
            parsedSpeedKmh = parsedSpeed,
            isSimulated = isSimulated
        )
    }

    private fun disambiguateCandidate(
        candidates: List<CityBoundary>,
        preferredOblasts: Set<String>,
        contextCities: List<CityBoundary>
    ): CityBoundary {
        if (candidates.size == 1) return candidates.first()
        candidates.firstOrNull { it.oblastId in preferredOblasts }?.let { return it }
        val contextOblasts = contextCities.map { it.oblastId }.toSet()
        candidates.firstOrNull { it.oblastId in contextOblasts }?.let { return it }
        // Prefer larger administrative tier / Kyiv Oblast hub if still ambiguous
        return candidates.minWith(
            compareBy<CityBoundary> { it.tier.ordinal }
                .thenBy { if (it.oblastId == "kyiv_oblast" || it.oblastId == "kyiv_city") 0 else 1 }
        )
    }

    private fun findMentionedCities(
        lower: String,
        preferredOblasts: Set<String>
    ): List<CityBoundary> {
        val tokens = tokenize(lower)
        if (tokens.isEmpty()) return emptyList()

        val rawMatches = ArrayList<Pair<Int, List<CityBoundary>>>()
        var i = 0
        while (i < tokens.size) {
            var matchedLen = 0
            var matchedCandidates: List<CityBoundary>? = null

            val maxLen = minOf(3, tokens.size - i)
            for (len in maxLen downTo 1) {
                val phrase = buildString {
                    for (k in 0 until len) {
                        if (k > 0) append(' ')
                        append(tokens[i + k].normalized)
                    }
                }
                val cands = aliasIndex[phrase]
                if (cands != null) {
                    matchedLen = len
                    matchedCandidates = cands
                    break
                }
            }
            if (matchedCandidates != null) {
                rawMatches.add(tokens[i].start to matchedCandidates)
                i += matchedLen
            } else {
                i++
            }
        }

        if (rawMatches.isEmpty()) return emptyList()

        // First pass: resolve unambiguous cities to enrich context oblast hints
        val resolvedContext = rawMatches
            .filter { it.second.size == 1 }
            .map { it.second.first() }

        val ordered = mutableListOf<CityBoundary>()
        val usedIds = mutableSetOf<String>()
        for ((_, cands) in rawMatches.sortedBy { it.first }) {
            val chosen = disambiguateCandidate(cands, preferredOblasts, resolvedContext + ordered)
            if (usedIds.add(chosen.id)) {
                ordered.add(chosen)
            }
        }
        return ordered
    }

    private fun classifyThreat(lower: String): ThreatType {
        val hasClear = containsAny(lower, "відбій", "отбой", "чисто", "локаційно чисто", "локационно чисто", "загрози немає", "угрозы нет")
        val hasBallistic = containsAny(lower, "балістик", "баллистик", "іскандер-м", "искандер-м", "кинжал", "кинджал", "х-47", "с-300", "с-400", "швидкісна ціль", "быстрая цель")
        val hasMissile = containsAny(lower, "крилата ракета", "крылатая ракета", "калібр", "калибр", "х-101", "х-59", "х-69", "х-22", "х-555", "ракета", "ракетна небезпека", "ракетная опасность", "пуск ракет")
        val hasAviation = containsAny(lower, "міг-31", "миг-31", "ту-95", "ту-22", "су-34", "су-35", "тактичної авіації", "тактической авиации", "зліт", "взлет")
        val hasCab = containsAny(lower, "каб", "умпб", "пуски каб", "авіабомб", "авиабомб")
        val hasRecon = containsAny(lower, "розвід", "развед", "орлан", "zala", "суперкам", "supercam", "ланцет")
        val hasUav = containsAny(lower, "бпла", "бплa", "шахед", "шахід", "shahed", "мопед", "герань", "ударний дрон", "ударный дрон", "дроны", "дрони")
        val hasAirAlert = containsAny(
            lower,
            "повітряна тривога", "повітряної тривоги", "повітряну тривогу",
            "воздушная тревога", "воздушной тревоги", "воздушную тревогу",
            "тривога в", "тривога у", "тривога:", "тревога в", "тревога:",
            "оголошено тривогу", "объявлена тревога",
            "підвищена небезпека", "загроза для", "угроза для"
        )

        return when {
            hasBallistic -> ThreatType.BALLISTIC
            hasMissile -> ThreatType.CRUISE_MISSILE
            hasCab -> ThreatType.CAB_GLIDE_BOMB
            hasRecon -> ThreatType.RECON_DRONE
            hasUav -> ThreatType.UAV
            hasAviation -> ThreatType.AVIATION
            hasClear -> ThreatType.ALL_CLEAR
            hasAirAlert -> ThreatType.AIR_ALERT
            else -> ThreatType.INFO
        }
    }

    private fun extractQuantity(lower: String): Int {
        quantityRegex.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it.coerceIn(1, 50)
        }
        prefixQtyRegex.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it.coerceIn(1, 50)
        }
        if (containsAny(lower, "група", "группа", "несколько", "кілька", "рой", "десятки")) return 3
        return 1
    }

    private fun speedBoundsFor(threatType: ThreatType): IntRange = when (threatType) {
        ThreatType.BALLISTIC -> 1100..7500
        ThreatType.CRUISE_MISSILE -> 400..1350
        ThreatType.AVIATION -> 350..2400
        ThreatType.CAB_GLIDE_BOMB -> 250..1200
        ThreatType.UAV -> 70..360
        ThreatType.RECON_DRONE -> 45..240
        else -> 0..0
    }

    private fun extractSpeedKmh(lower: String, threatType: ThreatType): Int? {
        val bounds = speedBoundsFor(threatType)
        if (bounds.last <= 0) return null
        val raw = speedRegex.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        return raw.takeIf { it in bounds }
    }

    private fun resolveClusterSpeedKmh(
        chronological: List<ParsedTelegramMessage>,
        threatType: ThreatType
    ): Pair<Int, String> {
        val bounds = speedBoundsFor(threatType)
        if (bounds.last <= 0) return 0 to "без руху"

        // 1. Chronological speed measured directly from timestamped message positions
        var validDistKm = 0.0
        var validTimeHours = 0.0
        for (i in 0 until chronological.lastIndex) {
            val a = chronological[i]
            val b = chronological[i + 1]
            val ca = a.coordinate ?: continue
            val cb = b.coordinate ?: continue
            val dtMs = b.timestampMillis - a.timestampMillis
            if (dtMs < 15_000L) continue
            val distKm = GeoMath.distanceKm(ca, cb)
            if (distKm < 2.0) continue
            val legHours = dtMs / 3_600_000.0
            val legSpeed = (distKm / legHours).roundToInt()
            if (legSpeed in bounds) {
                validDistKm += distKm
                validTimeHours += legHours
            }
        }
        if (validTimeHours > 0.0 && validDistKm >= 2.0) {
            val measured = (validDistKm / validTimeHours).roundToInt().coerceIn(bounds)
            return measured to "по повідомленнях"
        }

        // 2. Explicit speed stated inside any report in the cluster
        val explicit = chronological.asReversed().firstNotNullOfOrNull { it.parsedSpeedKmh }
        if (explicit != null) {
            return explicit.coerceIn(bounds) to "з тексту повідомлення"
        }

        // 3. Fallback baseline speed for threat category
        return threatType.estimatedSpeedKmh to "розрахункова"
    }

    private fun findWordStart(text: String, word: String): Int {
        var startIndex = 0
        while (startIndex < text.length) {
            val idx = text.indexOf(word, startIndex)
            if (idx < 0) return -1
            val beforeOk = idx == 0 || !text[idx - 1].isLetterOrDigit()
            val afterIdx = idx + word.length
            val afterOk = afterIdx >= text.length || !text[afterIdx].isLetterOrDigit()
            if (beforeOk && afterOk) return idx
            startIndex = idx + 1
        }
        return -1
    }

    private fun resolveHeading(
        lower: String,
        fromCity: CityBoundary?,
        toCity: CityBoundary?
    ): Pair<Float?, String?> {
        if (fromCity != null && toCity != null && fromCity.id != toCity.id) {
            val deg = GeoMath.bearingDegrees(fromCity.center, toCity.center)
            return deg to "→ ${toCity.nameUk}"
        }
        return when {
            containsAny(lower, "північно-схід", "северо-восток", "пн-сх", "с-в") -> 45f to "Пн-Сх (45°)"
            containsAny(lower, "північно-захід", "северо-запад", "пн-зх", "с-з") -> 315f to "Пн-Зх (315°)"
            containsAny(lower, "південно-схід", "юго-восток", "пд-сх", "ю-в") -> 135f to "Пд-Сх (135°)"
            containsAny(lower, "південно-захід", "юго-запад", "пд-зх", "ю-з") -> 225f to "Пд-Зх (225°)"
            containsAny(lower, "на північ", "на север", "північний курс") -> 0f to "Північ (0°)"
            containsAny(lower, "на схід", "на восток", "східний курс") -> 90f to "Схід (90°)"
            containsAny(lower, "на південь", "на юг", "південний курс") -> 180f to "Південь (180°)"
            containsAny(lower, "на захід", "на запад", "західний курс") -> 270f to "Захід (270°)"
            else -> null to null
        }
    }

    private fun containsAny(text: String, vararg tokens: String): Boolean =
        tokens.any { text.contains(it) }

    fun fuseTargets(
        messages: List<ParsedTelegramMessage>,
        channelWeights: Map<String, Float>,
        nowMillis: Long,
        retentionMinutes: Int,
        liveAlerts: List<LiveRegionAlert> = emptyList()
    ): FusionResult {
        val targetCutoff = nowMillis - retentionMinutes * 60_000L
        val alertWindowCutoff = nowMillis - maxOf(retentionMinutes, 360) * 60_000L

        val recentForAlerts = messages
            .filter { it.timestampMillis >= alertWindowCutoff }
            .sortedByDescending { it.timestampMillis }

        val recentTargets = recentForAlerts.filter { it.timestampMillis >= targetCutoff }

        val latestClearByOblast = mutableMapOf<String, Long>()
        val latestClearByRaion = mutableMapOf<String, Long>()
        for (msg in recentForAlerts) {
            if (msg.threatType == ThreatType.ALL_CLEAR) {
                if (msg.mentionedRaionIds.isNotEmpty()) {
                    msg.mentionedRaionIds.forEach { rid ->
                        val prev = latestClearByRaion[rid] ?: 0L
                        if (msg.timestampMillis > prev) latestClearByRaion[rid] = msg.timestampMillis
                    }
                } else {
                    msg.mentionedOblastIds.forEach { oid ->
                        val prev = latestClearByOblast[oid] ?: 0L
                        if (msg.timestampMillis > prev) latestClearByOblast[oid] = msg.timestampMillis
                    }
                }
            }
        }

        // 1. Telegram air-raid alert declarations (city-wide Kyiv applies to all 10 Kyiv districts)
        val telegramActiveAlertRaions = mutableMapOf<String, Pair<ThreatType, Long>>()
        for (msg in recentForAlerts) {
            if (msg.threatType != ThreatType.AIR_ALERT) continue
            val affectedRaions = if (msg.mentionedRaionIds.isNotEmpty()) {
                msg.mentionedRaionIds
            } else {
                msg.mentionedOblastIds.flatMap { oid ->
                    RaionBoundariesData.raions.filter { it.oblastId == oid }.map { it.id }
                }
            }
            for (rid in affectedRaions) {
                val raion = RaionBoundariesData.findRaionById(rid) ?: continue
                val newestClear = maxOf(
                    latestClearByRaion[rid] ?: 0L,
                    latestClearByOblast[raion.oblastId] ?: 0L
                )
                if (newestClear < msg.timestampMillis) {
                    val prev = telegramActiveAlertRaions[rid]
                    if (prev == null || msg.timestampMillis > prev.second) {
                        telegramActiveAlertRaions[rid] = ThreatType.AIR_ALERT to msg.timestampMillis
                    }
                }
            }
        }

        // 2. Official real-time LiveAlertsFetcher alerts (pinpoint District alerts + Kyiv/Oblast-wide fallback)
        val liveDistrictAlertRaions = mutableMapOf<String, LiveRegionAlert>()
        val oblastsWithLiveDistricts = liveAlerts.mapNotNull { if (it.raionId != null) it.oblastId else null }.toSet()
        for (alert in liveAlerts) {
            if (alert.raionId != null) {
                liveDistrictAlertRaions[alert.raionId] = alert
            } else if (alert.oblastId != null && alert.oblastId !in oblastsWithLiveDistricts) {
                RaionBoundariesData.raions.filter { it.oblastId == alert.oblastId }.forEach { r ->
                    liveDistrictAlertRaions.putIfAbsent(r.id, alert)
                }
            }
        }

        // 3. Moving / discrete airborne target clustering with chronological point-to-point waypoints
        val activeDetections = recentTargets.filter { msg ->
            val oblastClear = msg.oblastId?.let { latestClearByOblast[it] } ?: 0L
            val raionClear = msg.raionId?.let { latestClearByRaion[it] } ?: 0L
            val newestClear = maxOf(oblastClear, raionClear)
            msg.threatType != ThreatType.INFO &&
                msg.threatType != ThreatType.ALL_CLEAR &&
                msg.threatType != ThreatType.AIR_ALERT &&
                msg.coordinate != null &&
                newestClear < msg.timestampMillis
        }

        val clusters = mutableListOf<MutableList<ParsedTelegramMessage>>()
        for (msg in activeDetections) {
            val coord = msg.coordinate ?: continue
            val isMissile = msg.threatType == ThreatType.CRUISE_MISSILE || msg.threatType == ThreatType.BALLISTIC
            val clusterRadiusKm = if (isMissile) 48.0 else 38.0
            val routeCorridorMaxKm = if (isMissile) 240.0 else 95.0
            val clusterWindowMs = if (isMissile) 10 * 60_000L else 22 * 60_000L
            val existingCluster = clusters.firstOrNull { cluster ->
                val rep = cluster.first()
                if (rep.threatType != msg.threatType || rep.coordinate == null) return@firstOrNull false
                if (abs(rep.timestampMillis - msg.timestampMillis) > clusterWindowMs) return@firstOrNull false
                val distKm = GeoMath.distanceKm(rep.coordinate, coord)
                if (distKm <= clusterRadiusKm) return@firstOrNull true
                if (distKm > routeCorridorMaxKm) return@firstOrNull false
                val sharesRouteNode = (msg.targetCityId != null && msg.targetCityId == rep.cityId) ||
                    (rep.targetCityId != null && rep.targetCityId == msg.cityId) ||
                    msg.routePoints.any { GeoMath.distanceKm(it, rep.coordinate) <= 22.0 } ||
                    rep.routePoints.any { GeoMath.distanceKm(it, coord) <= 22.0 }
                sharesRouteNode
            }
            if (existingCluster != null) {
                existingCluster.add(msg)
            } else {
                clusters.add(mutableListOf(msg))
            }
        }

        val rawTargets = clusters.mapIndexed { index, cluster ->
            val newest = cluster.maxBy { it.timestampMillis }
            val chronological = cluster.sortedBy { it.timestampMillis }
            val channels = cluster.map { it.channelUsername }.distinct()
            val totalWeight = channels.sumOf { (channelWeights[it] ?: 1.0f).toDouble() }.toFloat()
            val ageMinutes = ((nowMillis - newest.timestampMillis) / 60_000f).coerceAtLeast(0f)
            val recencyFactor = (1f - ageMinutes / (retentionMinutes * 1.4f)).coerceIn(0.45f, 1.0f)
            val confidence = ((0.52f + (totalWeight - 1f) * 0.18f).coerceIn(0.55f, 0.99f) * recencyFactor)
                .coerceIn(0.40f, 0.99f)

            val bestCity = newest.cityNameRu ?: cluster.firstNotNullOfOrNull { it.cityNameRu }
            val bestRaion = (newest.raionId ?: cluster.firstNotNullOfOrNull { it.raionId })
                ?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
            val bestOblast = (newest.oblastId ?: cluster.firstNotNullOfOrNull { it.oblastId })
                ?.let { OblastPolygonsData.findOblastById(it)?.nameUk }
            val locationLabel = bestCity ?: bestRaion ?: bestOblast ?: "Сектор спостереження"

            // Build chronological multi-point route across waypoints
            val waypoints = mutableListOf<LatLon>()
            val waypointLabels = mutableListOf<String>()
            for (m in chronological) {
                val pts = if (m.routePoints.isNotEmpty()) {
                    m.routePoints.zip(m.routeLabels.ifEmpty { List(m.routePoints.size) { "" } })
                } else {
                    listOfNotNull(m.coordinate?.let { it to (m.cityNameRu ?: "") })
                }
                for ((pt, lbl) in pts) {
                    val lastPt = waypoints.lastOrNull()
                    val tooClose = lastPt != null && GeoMath.distanceKm(lastPt, pt) < 2.2
                    if (!tooClose) {
                        waypoints.add(pt)
                        if (lbl.isNotBlank()) waypointLabels.add(lbl)
                    } else if (lbl.isNotBlank() && waypointLabels.lastOrNull().isNullOrBlank()) {
                        if (waypointLabels.isNotEmpty()) {
                            waypointLabels[waypointLabels.lastIndex] = lbl
                        } else {
                            waypointLabels.add(lbl)
                        }
                    }
                }
            }

            val destLabel = newest.targetCityNameRu ?: cluster.firstNotNullOfOrNull { it.targetCityNameRu }
            val isHighSpeedMissile = newest.threatType == ThreatType.CRUISE_MISSILE ||
                newest.threatType == ThreatType.BALLISTIC
            val computedHeadingDeg = when {
                isHighSpeedMissile && waypoints.size >= 2 ->
                    GeoMath.bearingDegrees(waypoints.first(), waypoints.last())
                else -> newest.headingDegrees
                    ?: cluster.firstNotNullOfOrNull { it.headingDegrees }
                    ?: if (waypoints.size >= 2) {
                        GeoMath.bearingDegrees(waypoints[waypoints.size - 2], waypoints.last())
                    } else null
            }
            val headingLbl = newest.headingLabel
                ?: cluster.firstNotNullOfOrNull { it.headingLabel }
                ?: if (waypointLabels.size >= 2) "→ ${waypointLabels.last()}" else null
            val maxQty = cluster.maxOf { it.quantity }
            val (resolvedSpeedKmh, speedSourceLabel) = resolveClusterSpeedKmh(chronological, newest.threatType)

            RadarTarget(
                id = "tgt_${newest.threatType.name}_${newest.cityId ?: newest.raionId ?: newest.oblastId ?: index}_${newest.timestampMillis}",
                threatType = newest.threatType,
                quantity = maxQty,
                coordinate = newest.coordinate!!,
                oblastId = newest.oblastId,
                raionId = newest.raionId,
                cityId = newest.cityId,
                locationLabel = locationLabel,
                destinationLabel = destLabel,
                headingDegrees = computedHeadingDeg,
                headingLabel = headingLbl,
                waypoints = waypoints,
                waypointLabels = waypointLabels.distinct(),
                lastSeenMillis = newest.timestampMillis,
                confidence = confidence,
                corroboratingChannels = channels,
                latestSummary = newest.rawText.take(180),
                estimatedSpeedKmh = resolvedSpeedKmh,
                speedSourceLabel = speedSourceLabel,
                isSimulated = cluster.any { it.isSimulated }
            )
        }

        // 4. Per-raion status combining: discrete targets + Live API raion alerts + Telegram raion alerts + ETA prediction
        val raionStatuses = RaionBoundariesData.raions.associate { raion ->
            val directTargets = rawTargets.filter { it.raionId == raion.id }
            val liveAlert = liveDistrictAlertRaions[raion.id]
            val tgAlert = telegramActiveAlertRaions[raion.id]

            val highestDiscrete = directTargets.maxByOrNull { it.threatType.priority }?.threatType
            val highest = listOfNotNull(highestDiscrete, liveAlert?.threatType, tgAlert?.first)
                .maxByOrNull { it.priority }

            val directAlertState = threatToAlertState(highest)

            val imminent = if (directAlertState == RegionAlertState.CLEAR) {
                rawTargets
                    .filter { it.headingDegrees != null && it.estimatedSpeedKmh > 0 && it.raionId != raion.id }
                    .mapNotNull { target ->
                        val distKm = GeoMath.distanceKm(target.coordinate, raion.center)
                        val maxRangeKm = if (target.estimatedSpeedKmh >= 700) 360.0 else 190.0
                        val minRangeKm = if (raion.oblastId == "kyiv_city") 2.5 else 12.0
                        if (distKm !in minRangeKm..maxRangeKm) return@mapNotNull null
                        val bearingToRaion = GeoMath.bearingDegrees(target.coordinate, raion.center)
                        val deltaAngle = GeoMath.angularDifferenceDegrees(target.headingDegrees!!, bearingToRaion)
                        if (deltaAngle > 28f) return@mapNotNull null
                        val etaMin = ((distKm / target.estimatedSpeedKmh) * 60.0).roundToInt().coerceAtLeast(1)
                        Triple(etaMin, target.threatType, target.locationLabel)
                    }
                    .minByOrNull { it.first }
            } else null

            val finalState = if (directAlertState != RegionAlertState.CLEAR) {
                directAlertState
            } else if (imminent != null) {
                RegionAlertState.WATCH
            } else {
                RegionAlertState.CLEAR
            }

            val lastUpd = maxOf(
                directTargets.maxOfOrNull { it.lastSeenMillis } ?: 0L,
                liveAlert?.startedAtMillis ?: 0L,
                tgAlert?.second ?: 0L,
                latestClearByRaion[raion.id] ?: 0L,
                latestClearByOblast[raion.oblastId] ?: 0L
            )

            raion.id to RaionStatus(
                raionId = raion.id,
                oblastId = raion.oblastId,
                alertState = finalState,
                activeTargetsCount = directTargets.sumOf { it.quantity },
                highestThreat = highest,
                estimatedAlertStartMillis = imminent?.let { nowMillis + it.first * 60_000L },
                etaMinutes = imminent?.first,
                approachingThreat = imminent?.second,
                approachingFromLabel = imminent?.third,
                lastUpdateMillis = lastUpd
            )
        }

        // 5. Annotate each target with next downstream raion ETA
        val enrichedTargets = rawTargets.map { target ->
            val heading = target.headingDegrees
            val speed = target.estimatedSpeedKmh
            if (heading != null && speed > 0) {
                val maxRange = if (speed >= 700) 360.0 else 210.0
                val minRange = if (target.oblastId == "kyiv_city") 2.5 else 12.0
                val nextRaion = RaionBoundariesData.raions
                    .filter { it.id != target.raionId }
                    .mapNotNull { raion ->
                        val dist = GeoMath.distanceKm(target.coordinate, raion.center)
                        if (dist !in minRange..maxRange) return@mapNotNull null
                        val brng = GeoMath.bearingDegrees(target.coordinate, raion.center)
                        val diff = GeoMath.angularDifferenceDegrees(heading, brng)
                        if (diff > 26f) return@mapNotNull null
                        val etaMin = ((dist / speed) * 60.0).roundToInt().coerceAtLeast(1)
                        Triple(etaMin, raion.nameUk, dist)
                    }
                    .minByOrNull { it.third }

                if (nextRaion != null) {
                    target.copy(
                        nextApproachingEtaMinutes = nextRaion.first,
                        nextApproachingTimeMillis = nowMillis + nextRaion.first * 60_000L,
                        nextApproachingRegionLabel = nextRaion.second
                    )
                } else target
            } else target
        }.sortedWith(compareByDescending<RadarTarget> { it.threatType.priority }.thenByDescending { it.lastSeenMillis })

        // 6. Per-oblast status aggregating active raion alerts + active targets + earliest ETA
        val oblastStatuses = OblastPolygonsData.oblasts.associate { oblast ->
            val oblastTargets = enrichedTargets.filter { it.oblastId == oblast.id }
            val oblastRaions = raionStatuses.values.filter { it.oblastId == oblast.id }

            val highestTargetThreat = oblastTargets.maxByOrNull { it.threatType.priority }?.threatType
            val highestRaionThreat = oblastRaions.mapNotNull { it.highestThreat }.maxByOrNull { it.priority }
            val highest = listOfNotNull(highestTargetThreat, highestRaionThreat).maxByOrNull { it.priority }
            val directState = threatToAlertState(highest)

            val earliestRaionEta = if (directState == RegionAlertState.CLEAR) {
                oblastRaions
                    .filter { it.etaMinutes != null }
                    .minByOrNull { it.etaMinutes!! }
            } else null

            val finalState = if (directState != RegionAlertState.CLEAR) {
                directState
            } else if (earliestRaionEta != null) {
                RegionAlertState.WATCH
            } else {
                RegionAlertState.CLEAR
            }

            val lastUpd = maxOf(
                oblastTargets.maxOfOrNull { it.lastSeenMillis } ?: 0L,
                oblastRaions.maxOfOrNull { it.lastUpdateMillis } ?: 0L,
                latestClearByOblast[oblast.id] ?: 0L
            )

            oblast.id to RegionStatus(
                oblastId = oblast.id,
                alertState = finalState,
                activeTargetsCount = oblastTargets.sumOf { it.quantity },
                highestThreat = highest,
                estimatedAlertStartMillis = earliestRaionEta?.estimatedAlertStartMillis,
                etaMinutes = earliestRaionEta?.etaMinutes,
                approachingThreat = earliestRaionEta?.approachingThreat,
                lastUpdateMillis = lastUpd
            )
        }

        return FusionResult(
            targets = enrichedTargets,
            oblastStatuses = oblastStatuses,
            raionStatuses = raionStatuses
        )
    }

    private fun threatToAlertState(threat: ThreatType?): RegionAlertState = when (threat) {
        ThreatType.BALLISTIC, ThreatType.CRUISE_MISSILE, ThreatType.AIR_ALERT -> RegionAlertState.CRITICAL
        ThreatType.UAV, ThreatType.CAB_GLIDE_BOMB, ThreatType.AVIATION -> RegionAlertState.WARNING
        ThreatType.RECON_DRONE -> RegionAlertState.WATCH
        else -> RegionAlertState.CLEAR
    }

    fun resolveHomeCoordinate(home: com.example.data.model.HomeLocation): LatLon? {
        if (!home.isConfigured) return null
        return home.cityId?.let { CityGazetteerData.findCityById(it)?.center }
            ?: home.raionId?.let { RaionBoundariesData.findRaionById(it)?.center }
            ?: home.oblastId?.let { OblastPolygonsData.findOblastById(it)?.center }
    }

    fun evaluateHomeRelevance(
        target: RadarTarget,
        home: com.example.data.model.HomeLocation
    ): com.example.data.model.HomeRelevance {
        if (!home.isConfigured) {
            return com.example.data.model.HomeRelevance(isRelevant = true, isDirectHit = false)
        }
        val homeCity = home.cityId?.let { CityGazetteerData.findCityById(it) }
        val homeRaion = home.raionId?.let { RaionBoundariesData.findRaionById(it) }
        val homeCoord = resolveHomeCoordinate(home)

        val wholeKyivHome = home.cityId == "kyiv" || home.raionId == "r_kyiv_city" ||
            (home.oblastId == "kyiv_city" && home.raionId == null && home.cityId == null)
        val matchesCity = home.cityId != null && target.cityId == home.cityId
        val matchesRaion = home.raionId != null && home.raionId != "r_kyiv_city" && target.raionId == home.raionId
        val matchesWholeKyiv = wholeKyivHome && target.oblastId == "kyiv_city"
        val matchesOblastDirect = home.raionId == null && home.cityId == null &&
            home.oblastId != null && target.oblastId == home.oblastId
        val ballisticSameOblast = target.threatType == ThreatType.BALLISTIC &&
            home.oblastId != null && target.oblastId == home.oblastId

        if (matchesCity || matchesRaion || matchesWholeKyiv || matchesOblastDirect || ballisticSameOblast) {
            return com.example.data.model.HomeRelevance(
                isRelevant = true,
                isDirectHit = true,
                etaMinutes = 0,
                reasonRu = "У вашому секторі"
            )
        }

        val matchesDestCity = target.destinationLabel != null && homeCity != null &&
            (target.destinationLabel.equals(homeCity.nameUk, ignoreCase = true) ||
                target.destinationLabel.equals(homeCity.nameRu, ignoreCase = true))
        val matchesDestRaion = target.destinationLabel != null && homeRaion != null &&
            (homeRaion.nameUk.contains(target.destinationLabel, ignoreCase = true) ||
                homeRaion.nameRu.contains(target.destinationLabel, ignoreCase = true))
        val waypointNearHome = homeCoord != null && target.waypoints.any { wp ->
            GeoMath.distanceKm(wp, homeCoord) <= 24.0
        }

        if (matchesDestCity || matchesDestRaion || waypointNearHome) {
            val distKm = homeCoord?.let { GeoMath.distanceKm(target.coordinate, it) } ?: 50.0
            val speed = target.estimatedSpeedKmh.coerceAtLeast(120)
            val eta = ((distKm / speed) * 60.0).roundToInt().coerceAtLeast(1)
            return com.example.data.model.HomeRelevance(
                isRelevant = true,
                isDirectHit = false,
                etaMinutes = eta,
                reasonRu = "Курс на вас (~$eta хв)"
            )
        }

        val heading = target.headingDegrees
        val speed = target.estimatedSpeedKmh
        if (homeCoord != null && heading != null && speed > 0) {
            val distKm = GeoMath.distanceKm(target.coordinate, homeCoord)
            val maxRangeKm = if (speed >= 700) 420.0 else 210.0
            if (distKm <= maxRangeKm) {
                val bearing = GeoMath.bearingDegrees(target.coordinate, homeCoord)
                val diff = GeoMath.angularDifferenceDegrees(heading, bearing)
                if (diff <= 28f) {
                    val eta = ((distKm / speed) * 60.0).roundToInt().coerceAtLeast(1)
                    return com.example.data.model.HomeRelevance(
                        isRelevant = true,
                        isDirectHit = false,
                        etaMinutes = eta,
                        reasonRu = "Вектор на ваш сектор (~$eta хв)"
                    )
                }
            }
        }

        if (homeCoord != null && GeoMath.distanceKm(target.coordinate, homeCoord) <= 35.0) {
            val spd = target.estimatedSpeedKmh.coerceAtLeast(120)
            val distKm = GeoMath.distanceKm(target.coordinate, homeCoord)
            val eta = ((distKm / spd) * 60.0).roundToInt().coerceAtLeast(1)
            return com.example.data.model.HomeRelevance(
                isRelevant = true,
                isDirectHit = false,
                etaMinutes = eta,
                reasonRu = "Поруч із вами (${distKm.roundToInt()} км)"
            )
        }

        return com.example.data.model.HomeRelevance(
            isRelevant = false,
            isDirectHit = false,
            etaMinutes = null,
            reasonRu = "Поза вашим сектором"
        )
    }

    fun isMessageRelevantToHome(
        msg: ParsedTelegramMessage,
        home: com.example.data.model.HomeLocation
    ): Boolean {
        if (!home.isConfigured) return true
        if (home.cityId != null && (msg.cityId == home.cityId || msg.targetCityId == home.cityId)) return true
        if (home.raionId != null && home.raionId != "r_kyiv_city" &&
            (msg.raionId == home.raionId || home.raionId in msg.mentionedRaionIds)
        ) return true

        val wholeKyivHome = (home.cityId == "kyiv" || home.raionId == "r_kyiv_city") &&
            (msg.oblastId == "kyiv_city" || "kyiv_city" in msg.mentionedOblastIds)
        if (wholeKyivHome) return true

        val onlyOblastConfigured = home.cityId == null && home.raionId == null
        val isWholeOblastMsg = msg.mentionedRaionIds.isEmpty() &&
            (msg.threatType == ThreatType.AIR_ALERT || msg.threatType == ThreatType.ALL_CLEAR)
        val isBallisticInOblast = msg.threatType == ThreatType.BALLISTIC &&
            home.oblastId != null &&
            (msg.oblastId == home.oblastId || home.oblastId in msg.mentionedOblastIds)

        if ((onlyOblastConfigured || isWholeOblastMsg || isBallisticInOblast) &&
            home.oblastId != null &&
            (msg.oblastId == home.oblastId || home.oblastId in msg.mentionedOblastIds)
        ) {
            return true
        }

        val homeCoord = resolveHomeCoordinate(home)
        val msgCoord = msg.coordinate
        val heading = msg.headingDegrees
        val speed = msg.threatType.estimatedSpeedKmh
        if (homeCoord != null && msg.routePoints.any { GeoMath.distanceKm(it, homeCoord) <= 24.0 }) {
            return true
        }
        if (homeCoord != null && msgCoord != null) {
            val distKm = GeoMath.distanceKm(msgCoord, homeCoord)
            if (distKm <= 35.0 && msg.threatType != ThreatType.INFO) return true
            if (heading != null && speed > 0) {
                val maxRangeKm = if (speed >= 700) 420.0 else 210.0
                if (distKm <= maxRangeKm) {
                    val bearing = GeoMath.bearingDegrees(msgCoord, homeCoord)
                    if (GeoMath.angularDifferenceDegrees(heading, bearing) <= 28f) return true
                }
            }
        }
        return false
    }

    fun generateShowcaseMessages(nowMillis: Long): List<ParsedTelegramMessage> {
        val scenarios = listOf(
            1 to "Повітряна тривога у м. Київ! Увага всім районам столиці.",
            1 to "2х БпЛА над Оболонь, проліт через Поділ (Виноградар), курс на Печерськ.",
            10 to "3х БпЛА в районі Біла Церква, курс на Узин.",
            2 to "3х БпЛА пройшли Узин через Васильків та Глеваха, курс на Київ.",
            2 to "1х БпЛА з боку Бровари через Велика Димерка у бік Троєщина, швидкість 165 км/год.",
            1 to "2х ударних БпЛА у районі Кременчук через Сміла, курс на Черкаси.",
            1 to "Крилата ракета в районі Кропивницький, швидкість 920 км/год, курс на Умань та Вінниця!",
            2 to "Пуски КАБ у напрямку Харків та Чугуїв, в укриття!",
            3 to "4х БпЛА з акваторії моря у бік Одеса та Затока.",
            4 to "Розвід-БпЛА Орлан у районі Кривий Ріг.",
            5 to "Зафіксовано зліт МіГ-31К, балістична загроза для Житомир та Рівне.",
            1 to "Повітряна тривога в Сумський район та Шосткинський район!",
            2 to "Вінниччина БПЛА і потім Запорізька ціль)",
            3 to "Львів: на даний момент чисто, локаційно загроз немає."
        )
        return scenarios.flatMapIndexed { idx, (minsAgo, text) ->
            parseMessageSegments(
                id = "demo_abk_$idx",
                channelUsername = "abk_monitor",
                channelTitle = "ABK_MONITOR",
                regionHint = null,
                rawText = text,
                timestampMillis = nowMillis - minsAgo * 60_000L,
                isSimulated = true
            )
        }
    }
}

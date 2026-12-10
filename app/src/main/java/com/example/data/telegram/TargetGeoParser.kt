package com.example.data.telegram

import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.ThreatType
import kotlin.math.abs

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

    // Pre-sorted city aliases (longest first) for accurate matching
    private val aliasEntries: List<Pair<String, CityBoundary>> by lazy {
        CityGazetteerData.cities.flatMap { city ->
            city.aliases.map { alias -> alias.lowercase() to city }
        }.sortedByDescending { it.first.length }
    }

    fun parseMessage(
        id: String,
        channelUsername: String,
        channelTitle: String,
        regionHint: String?,
        rawText: String,
        timestampMillis: Long,
        isSimulated: Boolean = false
    ): ParsedTelegramMessage {
        val lower = rawText.lowercase()
        val threatType = classifyThreat(lower)
        val quantity = extractQuantity(lower)

        // Find all city mentions in order of appearance
        val mentionedCities = findMentionedCities(lower)
        var primaryCity = mentionedCities.firstOrNull()
        var targetCity: CityBoundary? = null

        // Check explicit "курс на <City>"
        val courseMatch = coursePhraseRegex.find(lower)
        val courseTargetPhrase = courseMatch?.groupValues?.getOrNull(1)?.trim()
        if (courseTargetPhrase != null) {
            targetCity = aliasEntries.firstOrNull { (alias, _) ->
                courseTargetPhrase.contains(alias)
            }?.second
        }
        if (targetCity == null && mentionedCities.size >= 2) {
            targetCity = mentionedCities[1]
        }
        if (primaryCity == targetCity && mentionedCities.size >= 2) {
            primaryCity = mentionedCities[0]
            targetCity = mentionedCities[1]
        }

        // Resolve oblast from city or text mention or channel regionHint
        val matchedOblast = primaryCity?.oblastId?.let { OblastPolygonsData.findOblastById(it) }
            ?: OblastPolygonsData.oblasts.firstOrNull { oblast ->
                oblast.aliases.any { alias -> lower.contains(alias) }
            }
            ?: if (threatType != ThreatType.INFO) regionHint?.let { OblastPolygonsData.findOblastById(it) } else null

        val coordinate = primaryCity?.center ?: matchedOblast?.center

        // Compute bearing from City -> TargetCity or directional keywords
        val (headingDeg, headingLabel) = resolveHeading(lower, primaryCity, targetCity)

        return ParsedTelegramMessage(
            id = id,
            channelUsername = channelUsername,
            channelTitle = channelTitle,
            rawText = rawText,
            timestampMillis = timestampMillis,
            threatType = threatType,
            quantity = quantity,
            oblastId = matchedOblast?.id,
            cityId = primaryCity?.id,
            cityNameRu = primaryCity?.nameRu,
            targetCityId = targetCity?.id,
            targetCityNameRu = targetCity?.nameRu,
            coordinate = coordinate,
            headingDegrees = headingDeg,
            headingLabel = headingLabel,
            isSimulated = isSimulated
        )
    }

    private fun classifyThreat(lower: String): ThreatType {
        // Check all-clear first only if no active missile/uav launch warning overrides it
        val hasClear = containsAny(lower, "відбій", "отбой", "чисто", "локаційно чисто", "локационно чисто", "загрози немає", "угрозы нет")
        val hasBallistic = containsAny(lower, "балістик", "баллистик", "іскандер-м", "искандер-м", "кинжал", "кинджал", "х-47", "с-300", "с-400", "швидкісна ціль", "быстрая цель")
        val hasMissile = containsAny(lower, "крилата ракета", "крылатая ракета", "калібр", "калибр", "х-101", "х-59", "х-69", "х-22", "х-555", "ракета", "ракетна небезпека", "ракетная опасность", "пуск ракет")
        val hasAviation = containsAny(lower, "міг-31", "миг-31", "ту-95", "ту-22", "су-34", "су-35", "тактичної авіації", "тактической авиации", "зліт", "взлет")
        val hasCab = containsAny(lower, "каб", "умпб", "пуски каб", "авіабомб", "авиабомб")
        val hasRecon = containsAny(lower, "розвід", "развед", "орлан", "zala", "суперкам", "supercam", "ланцет")
        val hasUav = containsAny(lower, "бпла", "бплa", "шахед", "шахід", "shahed", "мопед", "герань", "ударний дрон", "ударный дрон", "дроны", "дрони")

        return when {
            hasBallistic -> ThreatType.BALLISTIC
            hasMissile -> ThreatType.CRUISE_MISSILE
            hasCab -> ThreatType.CAB_GLIDE_BOMB
            hasRecon -> ThreatType.RECON_DRONE
            hasUav -> ThreatType.UAV
            hasAviation -> ThreatType.AVIATION
            hasClear -> ThreatType.ALL_CLEAR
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

    private fun findMentionedCities(lower: String): List<CityBoundary> {
        val found = mutableListOf<Pair<Int, CityBoundary>>()
        val usedIds = mutableSetOf<String>()
        for ((alias, city) in aliasEntries) {
            if (city.id in usedIds) continue
            val idx = findWordStart(lower, alias)
            if (idx >= 0) {
                usedIds.add(city.id)
                found.add(idx to city)
            }
        }
        return found.sortedBy { it.first }.map { it.second }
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
            return deg to "→ ${toCity.nameRu}"
        }
        return when {
            containsAny(lower, "північно-схід", "северо-восток", "пн-сх", "с-в") -> 45f to "СВ (45°)"
            containsAny(lower, "північно-захід", "северо-запад", "пн-зх", "с-з") -> 315f to "СЗ (315°)"
            containsAny(lower, "південно-схід", "юго-восток", "пд-сх", "ю-в") -> 135f to "ЮВ (135°)"
            containsAny(lower, "південно-захід", "юго-запад", "пд-зх", "ю-з") -> 225f to "ЮЗ (225°)"
            containsAny(lower, "на північ", "на север", "північний курс") -> 0f to "Север (0°)"
            containsAny(lower, "на схід", "на восток", "східний курс") -> 90f to "Восток (90°)"
            containsAny(lower, "на південь", "на юг", "південний курс") -> 180f to "Юг (180°)"
            containsAny(lower, "на захід", "на запад", "західний курс") -> 270f to "Запад (270°)"
            else -> null to null
        }
    }

    private fun containsAny(text: String, vararg tokens: String): Boolean =
        tokens.any { text.contains(it) }

    /**
     * Fuses raw parsed Telegram messages from multiple channels into deduplicated,
     * multi-channel corroborated RadarTargets and computes per-oblast RegionStatus.
     */
    fun fuseTargets(
        messages: List<ParsedTelegramMessage>,
        channelWeights: Map<String, Float>,
        nowMillis: Long,
        retentionMinutes: Int
    ): Pair<List<RadarTarget>, Map<String, RegionStatus>> {
        val cutoff = nowMillis - retentionMinutes * 60_000L
        val recent = messages
            .filter { it.timestampMillis >= cutoff }
            .sortedByDescending { it.timestampMillis }

        // Track newest ALL_CLEAR per oblast so cleared regions drop stale targets
        val latestClearByOblast = mutableMapOf<String, Long>()
        for (msg in recent) {
            if (msg.threatType == ThreatType.ALL_CLEAR && msg.oblastId != null) {
                val prev = latestClearByOblast[msg.oblastId] ?: 0L
                if (msg.timestampMillis > prev) {
                    latestClearByOblast[msg.oblastId] = msg.timestampMillis
                }
            }
        }

        val activeDetections = recent.filter { msg ->
            msg.threatType != ThreatType.INFO &&
                msg.threatType != ThreatType.ALL_CLEAR &&
                msg.coordinate != null &&
                (msg.oblastId == null || (latestClearByOblast[msg.oblastId] ?: 0L) < msg.timestampMillis)
        }

        // Spatial-temporal clustering within 38 km & same threat family
        val clusters = mutableListOf<MutableList<ParsedTelegramMessage>>()
        for (msg in activeDetections) {
            val coord = msg.coordinate ?: continue
            val existingCluster = clusters.firstOrNull { cluster ->
                val rep = cluster.first()
                rep.threatType == msg.threatType &&
                    rep.coordinate != null &&
                    GeoMath.distanceKm(rep.coordinate, coord) <= 38.0 &&
                    abs(rep.timestampMillis - msg.timestampMillis) <= 18 * 60_000L
            }
            if (existingCluster != null) {
                existingCluster.add(msg)
            } else {
                clusters.add(mutableListOf(msg))
            }
        }

        val targets = clusters.mapIndexed { index, cluster ->
            val newest = cluster.maxBy { it.timestampMillis }
            val channels = cluster.map { it.channelUsername }.distinct()
            val totalWeight = channels.sumOf { (channelWeights[it] ?: 1.0f).toDouble() }.toFloat()
            val ageMinutes = ((nowMillis - newest.timestampMillis) / 60_000f).coerceAtLeast(0f)
            val recencyFactor = (1f - ageMinutes / (retentionMinutes * 1.4f)).coerceIn(0.45f, 1.0f)
            val confidence = ((0.52f + (totalWeight - 1f) * 0.18f).coerceIn(0.55f, 0.99f) * recencyFactor)
                .coerceIn(0.40f, 0.99f)

            val bestCity = cluster.firstNotNullOfOrNull { it.cityNameRu }
            val bestOblast = cluster.firstNotNullOfOrNull { it.oblastId }
                ?.let { OblastPolygonsData.findOblastById(it)?.nameRu }
            val locationLabel = bestCity ?: bestOblast ?: "Сектор наблюдения"

            val destLabel = cluster.firstNotNullOfOrNull { it.targetCityNameRu }
            val headingDeg = cluster.firstNotNullOfOrNull { it.headingDegrees }
            val headingLbl = cluster.firstNotNullOfOrNull { it.headingLabel }
            val maxQty = cluster.maxOf { it.quantity }

            RadarTarget(
                id = "tgt_${newest.threatType.name}_${newest.cityId ?: newest.oblastId ?: index}_${newest.timestampMillis}",
                threatType = newest.threatType,
                quantity = maxQty,
                coordinate = newest.coordinate!!,
                oblastId = newest.oblastId,
                cityId = newest.cityId,
                locationLabel = locationLabel,
                destinationLabel = destLabel,
                headingDegrees = headingDeg,
                headingLabel = headingLbl,
                lastSeenMillis = newest.timestampMillis,
                confidence = confidence,
                corroboratingChannels = channels,
                latestSummary = newest.rawText.take(180),
                isSimulated = cluster.any { it.isSimulated }
            )
        }.sortedWith(compareByDescending<RadarTarget> { it.threatType.priority }.thenByDescending { it.lastSeenMillis })

        // Compute per-oblast status
        val regionMap = OblastPolygonsData.oblasts.associate { oblast ->
            val oblastTargets = targets.filter { it.oblastId == oblast.id }
            val highest = oblastTargets.maxByOrNull { it.threatType.priority }?.threatType
            val alertState = when {
                highest == ThreatType.BALLISTIC || highest == ThreatType.CRUISE_MISSILE -> RegionAlertState.CRITICAL
                highest == ThreatType.UAV || highest == ThreatType.CAB_GLIDE_BOMB || highest == ThreatType.AVIATION -> RegionAlertState.WARNING
                highest == ThreatType.RECON_DRONE -> RegionAlertState.WATCH
                else -> RegionAlertState.CLEAR
            }
            val lastUpd = oblastTargets.maxOfOrNull { it.lastSeenMillis }
                ?: latestClearByOblast[oblast.id]
                ?: 0L
            oblast.id to RegionStatus(
                oblastId = oblast.id,
                alertState = alertState,
                activeTargetsCount = oblastTargets.sumOf { it.quantity },
                highestThreat = highest,
                lastUpdateMillis = lastUpd
            )
        }

        return targets to regionMap
    }

    /**
     * Generates realistic multi-channel demo telemetry ONLY when the user explicitly activates
     * Showcase/Demo Mode (clearly badged as simulation in the UI).
     */
    fun generateShowcaseMessages(nowMillis: Long): List<ParsedTelegramMessage> {
        val scenarios = listOf(
            Triple("kpszsu", "Повітряні Сили ЗСУ", 2) to "3х БпЛА в районе Белая Церковь, курс на Киев. Проходим Васильков.",
            Triple("vanek_nikolaev", "Николаевский Ванёк", 1) to "Подтверждаю 3х шахеда южнее Киев, вектор на Васильков и Обухов.",
            Triple("shahed_monitor", "Шахед Монитор", 3) to "2х ударных БпЛА в районе Кременчуг, курс на Черкассы.",
            Triple("poltava_radar", "Полтава / Кременчуг Монитор", 4) to "Полтавская область: БпЛА севернее Кременчуг, вектор Миргород.",
            Triple("radar_raketaa", "Радар Ракета", 1) to "Крылатая ракета в районе Кропивницкий, курс на Винница!",
            Triple("war_monitor", "war_monitor", 1) to "Скоростная ракета через Умань, курс на Староконстантинов.",
            Triple("kharkiv_life", "Харьков Life", 2) to "Пуски КАБ в направлении Харьков и Чугуев, укрытие!",
            Triple("odesa_radar_ua", "Одесса Радар", 3) to "4х БпЛА из акватории моря в сторону Одесса и Черноморск.",
            Triple("dnipro_oblast_radar", "Днепр / Кривой Рог Монитор", 4) to "Развед-БпЛА Орлан в районе Кривой Рог, работает ПВО.",
            Triple("mig_alert", "МиГ-31К / Авиация", 5) to "Внимание! Зафиксирован взлет МиГ-31К, баллистическая угроза для Житомир и Ровно.",
            Triple("lviv_radar_ua", "Львов Радар", 8) to "Львов: на данный момент чисто, локационно угроз нет."
        )
        return scenarios.mapIndexed { idx, (meta, text) ->
            val (user, title, minsAgo) = meta
            parseMessage(
                id = "demo_${user}_$idx",
                channelUsername = user,
                channelTitle = title,
                regionHint = null,
                rawText = text,
                timestampMillis = nowMillis - minsAgo * 60_000L,
                isSimulated = true
            )
        }
    }
}

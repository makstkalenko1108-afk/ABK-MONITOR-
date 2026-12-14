package com.example.data.telegram

import com.example.data.local.CachedPostEntity
import com.example.data.model.AutonomousFilterStats
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType

enum class FilterRejectionReason {
    CHANNEL_DISABLED,
    NOISE_PROMO,
    RETROSPECTIVE_SUMMARY,
    NO_THREAT_KEYWORD,
    NO_GEO_MATCH
}

data class FilterPostDecision(
    val accepted: Boolean,
    val rejectionReason: FilterRejectionReason? = null,
    val segments: List<ParsedTelegramMessage> = emptyList(),
    val matchedKeywords: List<String> = emptyList()
)

data class AutonomousFilterBatchResult(
    val parsedMessages: List<ParsedTelegramMessage>,
    val stats: AutonomousFilterStats
)

/**
 * Модуль автономної фільтрації, очищення від інформаційного шуму та розбору
 * цілей із популярних публічних Telegram-каналів моніторингу.
 */
object AutonomousTelegramFilterEngine {

    private val footerNoiseLineRegex = Regex(
        """^(?:👉|📲|🔗|📢|✅|☑️)?\s*(?:підписат|подписат|надіслати\s+новин|прислать\s+новост|запропонуват|підтримат|долучайт|читайте\s+також|єтривога\s*\|.*|t\.me/|https?://t\.me/|https?://linktr\.ee/|@ukrainealarmsignal\b|@etryvoga\b).*$""",
        RegexOption.IGNORE_CASE
    )

    private val promoTokens = listOf(
        "збір на", "сбор на", "монобанк", "банку", "донат", "реквізит",
        "реквизит", "номер картк", "розіграш", "розыгрыш", "промокод",
        "реклам", "ваканс", "купити", "знижк", "кешбек", "казино", "ставк"
    )

    private val retrospectiveTokens = listOf(
        "було збито", "было сбито", "знищено", "уничтожено", "збили", "сбили",
        "за минулу добу", "за прошлые сутки", "сьогодні вночі", "сегодня ночью",
        "минулої ночі", "прошлой ночью", "вчора", "вчера", "підсумки", "итоги",
        "попередньо збито", "успішно відпрацювал", "робота ппо по ворожих",
        "відпрацювала ппо", "силами ппо збито", "силами пво сбито",
        "подавлено реб", "локаційно втрачен", "локационно потерян",
        "загалом знищено", "всього збито"
    )

    private val liveThreatActionTokens = listOf(
        "курс", "рух", "летит", "летять", "прямує", "прямують", "наближа",
        "фіксує", "фіксують", "фиксирует", "зараз", "сейчас", "наразі",
        "нові груп", "новые групп", "повторн", "тривога", "тревога",
        "відбій", "отбой", "підвищена небезпека", "потенційна загроза",
        "ракетна небезпека", "ракетная опасность", "артобстріл", "артобстрел",
        "в укриття", "в укрытие", "загроза", "угроза", "пуск", "в повітрі",
        "в воздухе", "напрямок", "направление", "у бік", "в сторону", "над ",
        "в районі", "в районе", "біля ", "возле ", "->" , "→"
    )

    private val bulletPrefixRegex = Regex(
        """^\s*(?:[•▪▪️▫🔸🔹⚡️⚡❗️❗🚀🛸✈️🔴🟢🟡🟠🔵⚪⚠️🚨📢📍💥🎯🛡️🔔⏱️⏰📌➤▶\-—*]+\s*)*(?:\[?\d{1,2}:\d{2}\]?\s*[-–—|]?\s*)?(?:[•▪▪️▫🔸🔹⚡️⚡❗️❗🚀🛸✈️🔴🟢🟡🟠🔵⚪⚠️🚨📢📍💥🎯🛡️🔔⏱️⏰📌➤▶\-—*]+\s*)*"""
    )

    private val headerContextTokens = listOf(
        "рбпла", "бпла", "реактивн", "високошвидкісн", "швидкісн",
        "шахед", "шахід", "ракет", "крилат", "балістик", "баліст",
        "каб", "тривог", "тревог", "відбій", "отбой", "небезпек", "опасност",
        "загроз", "угроз", "міг-31", "розвід", "артобстріл"
    )

    /**
     * Високопріоритетні популярні канали українського моніторингу повітряної обстановки.
     */
    val popularChannelUsernames: Set<String> = setOf(
        "ukrainealarmsignal",
        "abk_monitor",
        "kpszsu",
        "vanek_nikolaev",
        "war_monitor",
        "monitorwar_ua",
        "radar_raketaa",
        "raketa_trevoga",
        "monitoring_ua_radar",
        "shahed_monitor",
        "shahed_radar",
        "mig_alert",
        "operatyvnyi_inform",
        "truexanewsua"
    )

    fun isPopularChannel(username: String): Boolean {
        val clean = username.lowercase().removePrefix("@").trim()
        return clean in popularChannelUsernames
    }

    fun processBatch(
        posts: List<CachedPostEntity>,
        channels: List<TelegramChannelInfo>
    ): AutonomousFilterBatchResult {
        val channelMap = channels.associateBy { it.username.lowercase() }
        val parsedMessages = mutableListOf<ParsedTelegramMessage>()
        val keywordCounts = mutableMapOf<String, Int>()
        var filteredNoiseCount = 0
        var splitClausesCount = 0
        var scannedCount = 0

        for (post in posts) {
            val ch = channelMap[post.channelUsername.lowercase()]
            if (ch != null && !ch.isEnabled) continue
            scannedCount++

            val decision = filterAndParsePost(
                id = post.id,
                channelUsername = post.channelUsername,
                channelTitle = ch?.title ?: post.channelTitle,
                regionHint = ch?.regionHint,
                rawText = post.rawText,
                timestampMillis = post.timestampMillis,
                isSimulated = false
            )

            if (decision.accepted && decision.segments.isNotEmpty()) {
                parsedMessages.addAll(decision.segments)
                if (decision.segments.size > 1) {
                    splitClausesCount += decision.segments.size
                }
                for (kw in decision.matchedKeywords) {
                    keywordCounts[kw] = (keywordCounts[kw] ?: 0) + 1
                }
            } else {
                filteredNoiseCount++
            }
        }

        val activePopular = channels.count { it.isEnabled && isPopularChannel(it.username) }
        val topKeywords = keywordCounts.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key }

        return AutonomousFilterBatchResult(
            parsedMessages = parsedMessages.sortedByDescending { it.timestampMillis },
            stats = AutonomousFilterStats(
                scannedPostsCount = scannedCount,
                acceptedTargetsCount = parsedMessages.size,
                filteredNoiseCount = filteredNoiseCount,
                splitClausesCount = splitClausesCount,
                activePopularChannelsCount = activePopular,
                topMatchedKeywords = topKeywords
            )
        )
    }

    fun filterAndParsePost(
        id: String,
        channelUsername: String,
        channelTitle: String,
        regionHint: String?,
        rawText: String,
        timestampMillis: Long,
        isSimulated: Boolean = false
    ): FilterPostDecision {
        val cleanedText = stripChannelFooters(rawText)
        if (cleanedText.isBlank()) {
            return FilterPostDecision(accepted = false, rejectionReason = FilterRejectionReason.NO_THREAT_KEYWORD)
        }

        val lowerFull = cleanedText.lowercase()

        // 1. Відсіюємо збори, рекламу та промо без ознак активної повітряної загрози
        val hasLiveAction = liveThreatActionTokens.any { lowerFull.contains(it) }
        val isPromo = promoTokens.any { lowerFull.contains(it) }
        if (isPromo && !hasLiveAction) {
            return FilterPostDecision(accepted = false, rejectionReason = FilterRejectionReason.NOISE_PROMO)
        }

        // 2. Розбиваємо багаторядкові зведення на незалежні сегменти цілей (якщо їх кілька)
        val candidateClauses = extractActionableClauses(cleanedText)

        val acceptedSegments = mutableListOf<ParsedTelegramMessage>()
        val collectedKeywords = LinkedHashSet<String>()
        var lastRejection: FilterRejectionReason? = null

        candidateClauses.forEachIndexed { idx, clauseText ->
            val clauseLower = clauseText.lowercase()
            val clauseLiveAction = liveThreatActionTokens.any { clauseLower.contains(it) }
            val isRetrospective = retrospectiveTokens.any { clauseLower.contains(it) }
            val hasExplicitClear = clauseLower.contains("відбій") || clauseLower.contains("отбой")

            if (isRetrospective && !clauseLiveAction && !hasExplicitClear) {
                lastRejection = FilterRejectionReason.RETROSPECTIVE_SUMMARY
                return@forEachIndexed
            }

            val segId = if (candidateClauses.size == 1) id else "${id}_seg_$idx"
            val parsed = TargetGeoParser.parseMessage(
                id = segId,
                channelUsername = channelUsername,
                channelTitle = channelTitle,
                regionHint = regionHint,
                rawText = clauseText,
                timestampMillis = timestampMillis,
                isSimulated = isSimulated
            )

            val actionable = isActionableParsedMessage(parsed, clauseLower)
            if (actionable == null) {
                acceptedSegments.add(parsed)
                collectedKeywords.addAll(parsed.matchedKeywords)
            } else {
                lastRejection = actionable
            }
        }

        if (acceptedSegments.isEmpty()) {
            return FilterPostDecision(
                accepted = false,
                rejectionReason = lastRejection ?: FilterRejectionReason.NO_THREAT_KEYWORD
            )
        }

        return FilterPostDecision(
            accepted = true,
            segments = acceptedSegments,
            matchedKeywords = collectedKeywords.toList()
        )
    }

    private fun isActionableParsedMessage(
        parsed: ParsedTelegramMessage,
        clauseLower: String
    ): FilterRejectionReason? {
        if (parsed.threatType == ThreatType.INFO) {
            return FilterRejectionReason.NO_THREAT_KEYWORD
        }
        // ALL_CLEAR або AIR_ALERT приймаємо, якщо є хоча б область/район/місто
        val hasGeo = parsed.coordinate != null ||
            parsed.launchOriginCoord != null ||
            parsed.oblastId != null ||
            parsed.raionId != null ||
            parsed.mentionedOblastIds.isNotEmpty() ||
            parsed.mentionedRaionIds.isNotEmpty()

        if (!hasGeo && parsed.threatType != ThreatType.AVIATION) {
            return FilterRejectionReason.NO_GEO_MATCH
        }

        // Додатковий захист від історичних згадок слова "ракета"/"дрон" без живого статусу
        val isRetrospective = retrospectiveTokens.any { clauseLower.contains(it) }
        val hasLive = liveThreatActionTokens.any { clauseLower.contains(it) }
        if (isRetrospective && !hasLive && parsed.threatType != ThreatType.ALL_CLEAR) {
            return FilterRejectionReason.RETROSPECTIVE_SUMMARY
        }

        return null
    }

    private fun stripChannelFooters(rawText: String): String {
        val keptLines = rawText.lines()
            .map { it.trim() }
            .filter { line -> line.isNotBlank() && !footerNoiseLineRegex.matches(line) }
        return keptLines.joinToString("\n").trim()
    }

    /**
     * Виділяє незалежні рядки / пункти повідомлення. Якщо пост однорядковий або
     * без списку загроз, повертає єдиний блок, щоб зберегти маршрут по точках.
     */
    private fun extractActionableClauses(cleanedText: String): List<String> {
        val lines = cleanedText.lines()
            .map { bulletPrefixRegex.replace(it, "").trim() }
            .filter { it.length >= 4 }

        if (lines.size <= 1) {
            val semiParts = cleanedText.split(';')
                .map { bulletPrefixRegex.replace(it, "").trim() }
                .filter { it.length >= 6 }
            val independentSemi = semiParts.count { hasThreatOrAlertToken(it.lowercase()) }
            return if (semiParts.size > 1 && independentSemi >= 2) semiParts else listOf(cleanedText)
        }

        val firstLine = lines.first()
        val firstLower = firstLine.lowercase()
        val firstHasHeaderToken = headerContextTokens.any { firstLower.contains(it) }
        val firstLooksLikeHeader = firstHasHeaderToken && (
            firstLine.endsWith(":") ||
                (firstLine.length <= 48 && !TargetGeoParser.containsAnyGeoEntity(firstLine))
            )

        val headerPrefix = if (firstLooksLikeHeader) {
            firstLine.removeSuffix(":").trim()
        } else {
            null
        }

        val bodyLines = if (headerPrefix != null) lines.drop(1) else lines
        if (bodyLines.isEmpty()) return listOf(cleanedText)

        if (headerPrefix != null) {
            return bodyLines.map { line ->
                val lLower = line.lowercase()
                if (!hasThreatOrAlertToken(lLower)) "$headerPrefix: $line" else line
            }
        }

        // Без загального заголовка об'єднуємо рядки-продовження та деталі типу загрози без географії з попереднім пунктом
        val merged = mutableListOf<String>()
        for (line in bodyLines) {
            val lLower = line.lowercase()
            val hasGeo = TargetGeoParser.containsAnyGeoEntity(line)
            val isStandaloneAviation = lLower.contains("міг-31") || lLower.contains("ту-95") || lLower.contains("ту-22")
            if (merged.isNotEmpty() && (!hasThreatOrAlertToken(lLower) || (!hasGeo && !isStandaloneAviation))) {
                merged[merged.lastIndex] = "${merged.last()} $line"
            } else {
                merged.add(line)
            }
        }
        return if (merged.isEmpty()) listOf(cleanedText) else merged
    }

    private fun hasThreatOrAlertToken(lower: String): Boolean {
        return headerContextTokens.any { lower.contains(it) } ||
            lower.contains("відбій") ||
            lower.contains("отбой") ||
            lower.contains("чисто") ||
            lower.contains("авіац") ||
            lower.contains("авиац") ||
            lower.contains("дрон") ||
            lower.contains("мопед") ||
            lower.contains("герань") ||
            lower.contains("зліт") ||
            lower.contains("взлет") ||
            lower.contains("загроза") ||
            lower.contains("угроза") ||
            lower.contains("небезпек") ||
            lower.contains("опасност") ||
            lower.contains("обстріл") ||
            lower.contains("обстрел") ||
            lower.contains("попереджен")
    }
}

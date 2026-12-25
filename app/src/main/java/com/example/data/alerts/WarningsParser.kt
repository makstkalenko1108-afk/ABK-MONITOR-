package com.example.data.alerts

import com.example.data.model.AppLanguage
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.ThreatType
import java.util.Locale

enum class WarningKind {
    BALLISTIC,
    MASSIVE_ATTACK
}

data class TacticalWarningItem(
    val id: String,
    val kind: WarningKind,
    val title: String,
    val messageText: String,
    val validityLabel: String,
    val regionLabel: String?,
    val sourceChannel: String,
    val timestampMillis: Long
)

/**
 * Parses real Telegram monitoring messages into dedicated:
 * - YELLOW ballistic threat warnings (WarningKind.BALLISTIC)
 * - RED massive attack / shelling warnings (WarningKind.MASSIVE_ATTACK)
 *
 * Extracts the stated duration / expiration time from the message text.
 * Whenever no duration is mentioned, falls back strictly to "до відбою" (localized).
 */
object WarningsParser {

    private val ballisticKeywords = listOf(
        "балістик",
        "балистик",
        "балістичн",
        "баллистич",
        "загроза балістики",
        "угроза баллистики",
        "іскандер",
        "искандер",
        "кинджал",
        "кинжал",
        "міг-31к",
        "миг-31к",
        "с-300",
        "с-400",
        "kn-23",
        "орешнік",
        "орешник",
        "гіперзвук",
        "гиперзвук"
    )

    private val massiveKeywords = listOf(
        "масован",
        "массован",
        "масовий обстріл",
        "массовый обстрел",
        "масова атака",
        "массовая атака",
        "масований удар",
        "массированный удар",
        "комбінована атака",
        "комбинированная атака",
        "ракетна атака",
        "ракетная атака",
        "залпов",
        "пуски ракет",
        "пуск ракет",
        "крилаті ракети в небі",
        "крылатые ракеты",
        "ту-95",
        "ту-22",
        "ту-160",
        "калібр",
        "калибр"
    )

    private val dismissKeywords = listOf(
        "нагадуємо",
        "напоминаем",
        "підсумок",
        "підсумки",
        "итоги",
        "статистика",
        "вчора",
        "вчера",
        "минулої ночі",
        "прошлой ночью",
        "тривала",
        "длилась"
    )

    private val untilClockRegex = Regex(
        """(?:орієнтовно|ориентировочно|приблизно|примерно|попередньо|предварительно|~)?\s*(?:до|по|until)\s*~?\s*(\d{1,2}[:.]\d{2})""",
        RegexOption.IGNORE_CASE
    )

    private val durationMinutesRegex = Regex(
        """(?:на\s+протязі|протягом|в\s+течение|на|найближч(?:і|их)|ближайши(?:е|х)|до)\s*~?\s*(\d{1,3}(?:\s*[-–]\s*\d{1,3})?)\s*(хв\.?|хвилин[иу]?|мин\.?|минут[ыу]?|min)""",
        RegexOption.IGNORE_CASE
    )

    private val durationHoursRegex = Regex(
        """(?:на\s+протязі|протягом|в\s+течение|на|найближч(?:і|их)|ближайши(?:е|х)|до)\s*~?\s*(\d{1,2}(?:\s*[-–]\s*\d{1,2})?)\s*(год\.?|годин[иу]?|ч\.?|час(?:а|ов)?|hr)""",
        RegexOption.IGNORE_CASE
    )

    private val untilMorningRegex = Regex(
        """(?:до\s+ранку|до\s+утра|until\s+morning)""",
        RegexOption.IGNORE_CASE
    )

    private val untilAllClearRegex = Regex(
        """(?:до\s+відбою|до\s+отбоя|до\s+скасування|until\s+all[- ]clear)""",
        RegexOption.IGNORE_CASE
    )

    fun extractWarningsFromMessages(
        messages: List<ParsedTelegramMessage>,
        language: AppLanguage = AppLanguage.UK
    ): List<TacticalWarningItem> {
        val result = mutableListOf<TacticalWarningItem>()
        val seenKeys = HashSet<String>()

        for (msg in messages.sortedByDescending { it.timestampMillis }) {
            val raw = msg.rawText.replace(Regex("""\s+"""), " ").trim()
            if (raw.length < 8) continue
            val lower = raw.lowercase(Locale.ROOT)
            if (dismissKeywords.any { lower.contains(it) }) continue
            if (msg.threatType == ThreatType.ALL_CLEAR) continue

            val kind = classifyWarningKind(lower, msg.threatType) ?: continue
            val validity = extractValidityTime(raw, language)
            val regionLabel = msg.targetCityNameRu ?: msg.cityNameRu
            val dedupKey = "${kind.name}_${regionLabel ?: "ua"}_${raw.take(40).lowercase(Locale.ROOT)}"
            if (!seenKeys.add(dedupKey)) continue

            val title = when (kind) {
                WarningKind.MASSIVE_ATTACK -> when (language) {
                    AppLanguage.UK -> "Масований обстріл"
                    AppLanguage.RU -> "Массированный обстрел"
                    AppLanguage.EN -> "Massive attack warning"
                }
                WarningKind.BALLISTIC -> when (language) {
                    AppLanguage.UK -> "Загроза балістики"
                    AppLanguage.RU -> "Угроза баллистики"
                    AppLanguage.EN -> "Ballistic threat warning"
                }
            }

            result.add(
                TacticalWarningItem(
                    id = "${msg.id}_${kind.name}",
                    kind = kind,
                    title = title,
                    messageText = raw,
                    validityLabel = validity,
                    regionLabel = regionLabel,
                    sourceChannel = msg.channelTitle.ifBlank { "@${msg.channelUsername}" },
                    timestampMillis = msg.timestampMillis
                )
            )
        }
        return result
    }

    internal fun classifyWarningKind(lowerText: String, threatType: ThreatType): WarningKind? {
        val isMassive = massiveKeywords.any { lowerText.contains(it) }
        if (isMassive) return WarningKind.MASSIVE_ATTACK

        val isBallistic = threatType == ThreatType.BALLISTIC ||
            ballisticKeywords.any { lowerText.contains(it) }
        if (isBallistic) return WarningKind.BALLISTIC

        return null
    }

    internal fun extractValidityTime(
        text: String,
        language: AppLanguage = AppLanguage.UK
    ): String {
        val fallback = defaultValidityLabel(language)
        if (untilAllClearRegex.containsMatchIn(text)) {
            return fallback
        }
        untilClockRegex.find(text)?.let { match ->
            val rawClock = match.groupValues[1].replace('.', ':')
            val parts = rawClock.split(':')
            val hh = parts.getOrNull(0)?.toIntOrNull()
            val mm = parts.getOrNull(1)?.toIntOrNull()
            if (hh != null && mm != null && hh in 0..23 && mm in 0..59) {
                val formatted = String.format(Locale.US, "%02d:%02d", hh, mm)
                return when (language) {
                    AppLanguage.UK -> "до $formatted"
                    AppLanguage.RU -> "до $formatted"
                    AppLanguage.EN -> "until $formatted"
                }
            }
        }
        durationMinutesRegex.find(text)?.let { match ->
            val amount = match.groupValues[1].replace(Regex("""\s+"""), "")
            return when (language) {
                AppLanguage.UK -> "протягом $amount хв"
                AppLanguage.RU -> "в течение $amount мин"
                AppLanguage.EN -> "for $amount min"
            }
        }
        durationHoursRegex.find(text)?.let { match ->
            val amount = match.groupValues[1].replace(Regex("""\s+"""), "")
            return when (language) {
                AppLanguage.UK -> "протягом $amount год"
                AppLanguage.RU -> "в течение $amount ч"
                AppLanguage.EN -> "for $amount hr"
            }
        }
        if (untilMorningRegex.containsMatchIn(text)) {
            return when (language) {
                AppLanguage.UK -> "до ранку"
                AppLanguage.RU -> "до утра"
                AppLanguage.EN -> "until morning"
            }
        }
        return fallback
    }

    fun defaultValidityLabel(language: AppLanguage): String = when (language) {
        AppLanguage.UK -> "до відбою"
        AppLanguage.RU -> "до отбоя"
        AppLanguage.EN -> "until all-clear"
    }
}

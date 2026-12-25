package com.example

import com.example.data.alerts.WarningKind
import com.example.data.alerts.WarningsParser
import com.example.data.model.AppLanguage
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.ThreatType
import com.example.data.telegram.TelegramBotSyncManager
import com.example.ui.i18n.toLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WarningsAndLocalizationTest {

    private fun msg(
        id: String,
        text: String,
        threatType: ThreatType = ThreatType.INFO,
        ts: Long = 1_700_000_000_000L,
        cityRu: String? = null
    ) = ParsedTelegramMessage(
        id = id,
        channelUsername = "monitor_ua",
        channelTitle = "Monitor UA",
        rawText = text,
        timestampMillis = ts,
        threatType = threatType,
        quantity = 1,
        oblastId = null,
        raionId = null,
        cityId = null,
        cityNameRu = cityRu,
        targetCityId = null,
        targetCityNameRu = cityRu,
        coordinate = null,
        headingDegrees = null,
        headingLabel = null
    )

    @Test
    fun ballisticAndMassiveWarningsClassifyAndExtractValidity() {
        val messages = listOf(
            msg(
                id = "1",
                text = "⚠️ Загроза застосування балістики з півдня! Орієнтовно до 04:30.",
                threatType = ThreatType.BALLISTIC,
                ts = 1_000L,
                cityRu = "Одесса"
            ),
            msg(
                id = "2",
                text = "Угроза баллистики для центральных областей протягом 25 хв.",
                threatType = ThreatType.INFO,
                ts = 2_000L
            ),
            msg(
                id = "3",
                text = "🔴 Масований обстріл ракетами! Зберігайте спокій, триватиме до ранку.",
                threatType = ThreatType.CRUISE_MISSILE,
                ts = 3_000L
            )
        )

        val ukWarnings = WarningsParser.extractWarningsFromMessages(messages, AppLanguage.UK)
        assertEquals(3, ukWarnings.size)

        val massive = ukWarnings.first { it.id.startsWith("3_") }
        assertEquals(WarningKind.MASSIVE_ATTACK, massive.kind)
        assertEquals("до ранку", massive.validityLabel)

        val ballisticMin = ukWarnings.first { it.id.startsWith("2_") }
        assertEquals(WarningKind.BALLISTIC, ballisticMin.kind)
        assertEquals("протягом 25 хв", ballisticMin.validityLabel)

        val ballisticClock = ukWarnings.first { it.id.startsWith("1_") }
        assertEquals(WarningKind.BALLISTIC, ballisticClock.kind)
        assertEquals("до 04:30", ballisticClock.validityLabel)
    }

    @Test
    fun missingValidityDefaultsToUntilAllClearLocalized() {
        val messages = listOf(
            msg(
                id = "10",
                text = "Загроза балістики з Курської області!",
                threatType = ThreatType.BALLISTIC,
                ts = 5_000L
            ),
            msg(
                id = "11",
                text = "Массированная атака! Всем в укрытие!",
                threatType = ThreatType.CRUISE_MISSILE,
                ts = 6_000L
            )
        )

        val uk = WarningsParser.extractWarningsFromMessages(messages, AppLanguage.UK)
        assertTrue(uk.all { it.validityLabel == "до відбою" })

        val ru = WarningsParser.extractWarningsFromMessages(messages, AppLanguage.RU)
        assertTrue(ru.all { it.validityLabel == "до отбоя" })

        val en = WarningsParser.extractWarningsFromMessages(messages, AppLanguage.EN)
        assertTrue(en.all { it.validityLabel == "until all-clear" })
    }

    @Test
    fun retrospectiveNoiseAndAllClearAreIgnored() {
        val messages = listOf(
            msg("20", "Минулої ночі був масований обстріл, статистика нижче.", ThreatType.CRUISE_MISSILE),
            msg("21", "Підсумок атаки за добу: балістика 4 шт.", ThreatType.BALLISTIC),
            msg("22", "Відбій загрози балістики.", ThreatType.ALL_CLEAR),
            msg("23", "БпЛА типу шахед на захід.", ThreatType.UAV)
        )
        val result = WarningsParser.extractWarningsFromMessages(messages, AppLanguage.UK)
        assertTrue(result.isEmpty())
    }

    @Test
    fun appLanguageMapsToCorrectLocaleTags() {
        assertEquals("uk", AppLanguage.UK.toLocale().language)
        assertEquals("ru", AppLanguage.RU.toLocale().language)
        assertEquals("en", AppLanguage.EN.toLocale().language)
    }

    @Test
    fun telegramBotTokenFormatValidation() {
        assertTrue(TelegramBotSyncManager.isValidBotTokenFormat("1234567890:AAH1234567890abcdefghijklmnopqrstuv"))
        assertFalse(TelegramBotSyncManager.isValidBotTokenFormat("TELEGRAM_BOT_TOKEN_DEFAULT_VALUE"))
        assertFalse(TelegramBotSyncManager.isValidBotTokenFormat(""))
        assertFalse(TelegramBotSyncManager.isValidBotTokenFormat("bad:token"))
    }
}

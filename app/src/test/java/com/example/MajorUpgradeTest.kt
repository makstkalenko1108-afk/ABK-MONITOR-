package com.example

import com.example.data.geo.TargetAccuracyEngine
import com.example.data.telegram.AutonomousTelegramFilterEngine
import com.example.data.telegram.DefaultChannelsCatalog
import com.example.data.telegram.TargetGeoParser
import com.example.data.telegram.TelegramChannelScraper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MajorUpgradeTest {

    @Test
    fun contactMonitorAndNewChannelsAreEnabledAndUnique() {
        val channels = DefaultChannelsCatalog.builtInChannels
        val usernames = channels.map { it.username }
        assertEquals("Built-in channel catalog must have zero duplicates", usernames.size, usernames.toSet().size)

        val expectedNew = listOf("contact_monitor", "monitorwarr", "monitor1654", "povitryanatrivogaaa")
        for (name in expectedNew) {
            val entry = channels.firstOrNull { it.username == name }
            assertNotNull("Expected built-in channel '$name' to exist", entry)
            assertTrue("Expected built-in channel '$name' to be enabled by default", entry!!.isEnabled)
            assertTrue(
                "Expected '$name' to be registered in popularChannelUsernames",
                name in AutonomousTelegramFilterEngine.popularChannelUsernames
            )
        }
    }

    @Test
    fun scraperCleanHtmlDecodesHexAndTypographicEntities() {
        val raw = "БпЛА над Куп&#x27;янськом &mdash; курс на Солом&apos;янський р-н &laquo;центр&raquo;&hellip;<br/>&ndash; &#xab;увага&#xbb; &lsquo;північ&rsquo;"
        val cleaned = TelegramChannelScraper.cleanHtml(raw)
        assertEquals("БпЛА над Куп'янськом — курс на Солом'янський р-н «центр»…\n– «увага» 'північ'", cleaned)
    }

    @Test
    fun scraperAdaptiveBackoffScalesExponentially() {
        assertEquals(0L, TelegramChannelScraper.computeBackoffMs(0))
        assertEquals(0L, TelegramChannelScraper.computeBackoffMs(1))
        assertEquals(20_000L, TelegramChannelScraper.computeBackoffMs(2))
        assertEquals(60_000L, TelegramChannelScraper.computeBackoffMs(3))
        assertEquals(180_000L, TelegramChannelScraper.computeBackoffMs(4))
        assertEquals(180_000L, TelegramChannelScraper.computeBackoffMs(10))
    }

    @Test
    fun normalizePhraseKeyUnifiesAllUkrainianApostrophes() {
        assertEquals("куп'янськ", TargetGeoParser.normalizePhraseKey("Купʼянськ"))
        assertEquals("солом'янський", TargetGeoParser.normalizePhraseKey("Солом’янський"))
        assertEquals("кам'янське", TargetGeoParser.normalizePhraseKey("Кам`янське"))
        assertEquals("слов'янськ", TargetGeoParser.normalizePhraseKey("Слов′янськ"))
        assertEquals("п'ятихатки", TargetGeoParser.normalizePhraseKey("Пʹятихатки"))
        assertEquals("об'їзд", TargetGeoParser.normalizePhraseKey("Об‘їзд"))
    }

    @Test
    fun tacticalHeadingAndConfidenceFormattersWorkCorrectly() {
        assertEquals("Пн", TargetAccuracyEngine.formatCompassCardinal(0f))
        assertEquals("ПнСх", TargetAccuracyEngine.formatCompassCardinal(45f))
        assertEquals("Сх", TargetAccuracyEngine.formatCompassCardinal(90f))
        assertEquals("ПдЗх", TargetAccuracyEngine.formatCompassCardinal(225f))
        assertEquals("Зх", TargetAccuracyEngine.formatCompassCardinal(284f))
        assertEquals("284° Зх", TargetAccuracyEngine.formatTacticalHeading(284f))
        assertEquals("005° Пн", TargetAccuracyEngine.formatTacticalHeading(5f))
        assertEquals("—", TargetAccuracyEngine.formatTacticalHeading(null))

        assertEquals("ОСТ. ТОЧКА", TargetAccuracyEngine.formatSourceConfidenceTag(3, isUnconfirmed = false, isStale = true))
        assertEquals("ПІДТВ. ×3", TargetAccuracyEngine.formatSourceConfidenceTag(3, isUnconfirmed = false))
        assertEquals("РОЗРАХ.", TargetAccuracyEngine.formatSourceConfidenceTag(1, isUnconfirmed = true))
        assertEquals("1 ДЖЕР.", TargetAccuracyEngine.formatSourceConfidenceTag(1, isUnconfirmed = false))
    }

    @Test
    fun relativeOffsetRecognizesNewUkrainianInflections() {
        assertEquals(0f, TargetAccuracyEngine.parseRelativeOffset("бпла на північ від києва")!!.bearingDeg, 0.01f)
        assertEquals(90f, TargetAccuracyEngine.parseRelativeOffset("рух на схід від полтави")!!.bearingDeg, 0.01f)
        assertEquals(180f, TargetAccuracyEngine.parseRelativeOffset("курс на південь від одеси")!!.bearingDeg, 0.01f)
        assertEquals(270f, TargetAccuracyEngine.parseRelativeOffset("на захід від львова")!!.bearingDeg, 0.01f)
        assertEquals(225f, TargetAccuracyEngine.parseRelativeOffset("група з південного заходу")!!.bearingDeg, 0.01f)
        assertEquals(45f, TargetAccuracyEngine.parseRelativeOffset("на північний схід")!!.bearingDeg, 0.01f)
    }
}

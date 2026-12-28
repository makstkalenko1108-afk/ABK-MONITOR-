package com.example

import com.example.alerts.AirAlertController
import com.example.data.model.AirAlertLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EarlyTelegramAlertTest {

    private val now = 1_700_000_000_000L

    @Test
    fun dedicatedAlertChannels_extractBothDistrictAndOblastStarts() {
        val posts = listOf(
            AirAlertController.FastAlertPost(
                channelUsername = "ukrainealarmsignal",
                rawText = "🔴 Повітряна тривога в Одеській області!",
                timestampMillis = now - 10_000L
            ),
            AirAlertController.FastAlertPost(
                channelUsername = "etryvoga",
                rawText = "🔴 Повітряна тривога в Броварському районі!",
                timestampMillis = now - 5_000L
            ),
            AirAlertController.FastAlertPost(
                channelUsername = "air_alert_ua",
                rawText = "🟡 Жовта тривога — загроза БпЛА в м. Київ",
                timestampMillis = now - 3_000L
            )
        )
        val events = AirAlertController.extractEarlyAlertEventsFromPosts(
            posts = posts,
            nowMillis = now,
            allowOblastFromAlertChannels = true
        )
        assertTrue(events.any { it.oblastId == "odesa" && it.raionId == null && it.isStart })
        assertTrue(events.any { it.regionName.contains("Бровар") && it.raionId != null && it.isStart })
        val kyiv = events.firstOrNull { it.oblastId == "kyiv_city" }
        assertEquals(AirAlertLevel.YELLOW, kyiv?.alertLevel)
    }

    @Test
    fun generalChannel_allowsDistrictOnlyAndIgnoresOblast() {
        val posts = listOf(
            AirAlertController.FastAlertPost(
                channelUsername = "kpszsu",
                rawText = "🔴 Повітряна тривога в Львівській області",
                timestampMillis = now - 8_000L
            ),
            AirAlertController.FastAlertPost(
                channelUsername = "kpszsu",
                rawText = "🔴 Повітряна тривога в Бучанському районі",
                timestampMillis = now - 4_000L
            )
        )
        val events = AirAlertController.extractEarlyAlertEventsFromPosts(
            posts = posts,
            nowMillis = now,
            allowOblastFromAlertChannels = true
        )
        assertFalse(events.any { it.oblastId == "lviv" && it.raionId == null })
        assertTrue(events.any { it.regionName.contains("Бучан") && it.raionId != null })
    }

    @Test
    fun staleClearAndStandingRegions_areIgnored() {
        val posts = listOf(
            AirAlertController.FastAlertPost(
                channelUsername = "ukrainealarmsignal",
                rawText = "🔴 Повітряна тривога в Київській області",
                timestampMillis = now - 120_000L // stale > 90s
            ),
            AirAlertController.FastAlertPost(
                channelUsername = "ukrainealarmsignal",
                rawText = "🟢 Відбій повітряної тривоги в Полтавській області",
                timestampMillis = now - 5_000L
            ),
            AirAlertController.FastAlertPost(
                channelUsername = "ukrainealarmsignal",
                rawText = "🔴 Повітряна тривога в Луганській області",
                timestampMillis = now - 5_000L
            )
        )
        val events = AirAlertController.extractEarlyAlertEventsFromPosts(
            posts = posts,
            nowMillis = now,
            allowOblastFromAlertChannels = true
        )
        assertTrue(events.isEmpty())
    }

    @Test
    fun officialApiPriority_blocksDelayedEarlyHintAfterClearAndActiveOblast() {
        val raionEvent = AirAlertController.extractEarlyAlertEventsFromPosts(
            posts = listOf(
                AirAlertController.FastAlertPost(
                    channelUsername = "ukrainealarmsignal",
                    rawText = "🔴 Повітряна тривога в Броварському районі!",
                    timestampMillis = now - 5_000L
                )
            ),
            nowMillis = now,
            allowOblastFromAlertChannels = true
        ).first()

        // 1. Official API cleared this region more recently than the TG post (within grace window) -> ignore TG
        assertTrue(
            AirAlertController.shouldIgnoreEarlyHintForOfficialPriority(
                ev = raionEvent,
                currentAlerts = emptyMap(),
                lastApiClearedAtMillis = now - 2_000L
            )
        )

        // 2. Parent oblast is already active from official API -> ignore TG raion hint
        val officialParent = com.example.data.model.ActiveRegionAlertRecord(
            regionKey = raionEvent.oblastId,
            regionKind = com.example.data.model.AlertRegionKind.OBLAST,
            regionName = "Київська область",
            oblastId = raionEvent.oblastId,
            raionId = null,
            active = true,
            sourceChannel = "alerts_in_ua",
            startedAtMillis = now - 30_000L
        )
        assertTrue(
            AirAlertController.shouldIgnoreEarlyHintForOfficialPriority(
                ev = raionEvent,
                currentAlerts = mapOf(raionEvent.oblastId to officialParent),
                lastApiClearedAtMillis = null
            )
        )

        // 3. No official alert and no recent clear (or TG post is strictly newer than old clear) -> allow TG early hint
        assertFalse(
            AirAlertController.shouldIgnoreEarlyHintForOfficialPriority(
                ev = raionEvent,
                currentAlerts = emptyMap(),
                lastApiClearedAtMillis = now - 60_000L
            )
        )
    }
}

package com.example

import com.example.data.local.CachedPostEntity
import com.example.data.model.ChannelCategory
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.telegram.AutonomousTelegramFilterEngine
import com.example.data.telegram.FilterRejectionReason
import com.example.data.telegram.TargetGeoParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutonomousTelegramFilterEngineTest {

    @Test
    fun filtersOutFundraisingPromoAndRetrospectiveRecaps() {
        val now = 1_700_000_000_000L

        val promoDecision = AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "promo_1",
            channelUsername = "truexanewsua",
            channelTitle = "Труха Україна",
            regionHint = null,
            rawText = "Відкрили важливий збір на дрони та РЕБ для бригади під Харковом! Монобанка за посиланням, донат важливий.",
            timestampMillis = now - 60_000L
        )
        assertFalse(promoDecision.accepted)
        assertEquals(FilterRejectionReason.NOISE_PROMO, promoDecision.rejectionReason)

        val recapDecision = AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "recap_1",
            channelUsername = "kpszsu",
            channelTitle = "Повітряні Сили ЗСУ",
            regionHint = null,
            rawText = "Сьогодні вночі силами ППО було збито 18 ударних БпЛА типу Shahed у Київській та Одеській областях.",
            timestampMillis = now - 60_000L
        )
        assertFalse(recapDecision.accepted)
        assertEquals(FilterRejectionReason.RETROSPECTIVE_SUMMARY, recapDecision.rejectionReason)

        val liveDecision = AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "live_1",
            channelUsername = "vanek_nikolaev",
            channelTitle = "Миколаївський Ваньок",
            regionHint = null,
            rawText = "2х Шахеда над Біла Церква, курс на Київ\n👉 Підписатися на t.me/vanek_nikolaev",
            timestampMillis = now - 30_000L
        )
        assertTrue(liveDecision.accepted)
        assertEquals(1, liveDecision.segments.size)
        val seg = liveDecision.segments.first()
        assertEquals(ThreatType.UAV, seg.threatType)
        assertEquals("bila_tserkva", seg.cityId)
        assertEquals("kyiv", seg.targetCityId)
        assertTrue(seg.matchedKeywords.contains("Shahed"))
    }

    @Test
    fun splitsMultiClauseBulletDispatchIntoAccurateCityAndOblastTargets() {
        val now = 1_700_000_000_000L
        val multiText = """
            ❗️Актуальна ситуація в небі:
            • 2х БпЛА в районі Кременчук, курс на Черкаси
            • Крилата ракета над Кропивницький у бік Умань
        """.trimIndent()

        val decision = AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "multi_1",
            channelUsername = "war_monitor",
            channelTitle = "war_monitor",
            regionHint = null,
            rawText = multiText,
            timestampMillis = now - 45_000L
        )

        assertTrue(decision.accepted)
        assertEquals(2, decision.segments.size)
        val uavSeg = decision.segments[0]
        val missileSeg = decision.segments[1]

        assertEquals(ThreatType.UAV, uavSeg.threatType)
        assertEquals("kremenchuk", uavSeg.cityId)
        assertEquals("cherkasy", uavSeg.targetCityId)
        assertNotNull(uavSeg.coordinate)

        assertEquals(ThreatType.CRUISE_MISSILE, missileSeg.threatType)
        assertEquals("kropyvnytskyi", missileSeg.cityId)
        assertEquals("uman", missileSeg.targetCityId)
        assertNotNull(missileSeg.coordinate)

        val fusion = TargetGeoParser.fuseTargets(
            messages = decision.segments,
            channelWeights = mapOf("war_monitor" to 1.35f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertEquals(2, fusion.targets.size)
        assertTrue(fusion.targets.any { it.cityId == "kremenchuk" && it.threatType == ThreatType.UAV })
        assertTrue(fusion.targets.any { it.cityId == "kropyvnytskyi" && it.threatType == ThreatType.CRUISE_MISSILE })
    }

    @Test
    fun inheritsHeaderThreatIntoLocationBulletLinesAndTracksStats() {
        val now = 1_700_000_000_000L
        val channels = listOf(
            TelegramChannelInfo("kpszsu", "ПС ЗСУ", ChannelCategory.NATIONAL, isEnabled = true),
            TelegramChannelInfo("truexanewsua", "Труха", ChannelCategory.NATIONAL, isEnabled = true),
            TelegramChannelInfo("kharkiv_life", "Харків", ChannelCategory.REGIONAL, isEnabled = false)
        )
        val posts = listOf(
            CachedPostEntity(
                id = "p1",
                channelUsername = "kpszsu",
                channelTitle = "ПС ЗСУ",
                rawText = "Нові групи БпЛА:\n• Полтава -> Миргород\n• Вінниця, курс на Хмельницький",
                timestampMillis = now - 60_000L
            ),
            CachedPostEntity(
                id = "p2",
                channelUsername = "truexanewsua",
                channelTitle = "Труха",
                rawText = "Вчора вночі було збито 10 дронів, підсумки доби.",
                timestampMillis = now - 50_000L
            ),
            CachedPostEntity(
                id = "p3_disabled",
                channelUsername = "kharkiv_life",
                channelTitle = "Харків",
                rawText = "БпЛА над Харків",
                timestampMillis = now - 40_000L
            )
        )

        val batch = AutonomousTelegramFilterEngine.processBatch(posts, channels)
        assertEquals(2, batch.parsedMessages.size)
        assertEquals(2, batch.stats.scannedPostsCount)
        assertEquals(2, batch.stats.acceptedTargetsCount)
        assertEquals(1, batch.stats.filteredNoiseCount)
        assertEquals(2, batch.stats.activePopularChannelsCount)
        assertTrue(batch.parsedMessages.all { it.threatType == ThreatType.UAV })
        assertTrue(batch.parsedMessages.any { it.cityId == "poltava" })
        assertTrue(batch.parsedMessages.any { it.cityId == "vinnytsia" })
    }

    @Test
    fun keepsMultiLineSingleTargetRouteTogether() {
        val now = 1_700_000_000_000L
        val raw = """
            2х БпЛА над Біла Церква
            Курс на Васильків та Київ
        """.trimIndent()

        val decision = AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "route_1",
            channelUsername = "shahed_monitor",
            channelTitle = "Шахед Монітор",
            regionHint = null,
            rawText = raw,
            timestampMillis = now - 30_000L
        )
        assertTrue(decision.accepted)
        assertEquals(1, decision.segments.size)
        val seg = decision.segments.first()
        assertEquals("bila_tserkva", seg.cityId)
        assertEquals("vasylkiv", seg.targetCityId)
        assertEquals(3, seg.routePoints.size)
        assertTrue(seg.routeLabels.containsAll(listOf("Біла Церква", "Васильків", "Київ")))
    }
}

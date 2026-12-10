package com.example

import com.example.data.geo.CityGazetteerData
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.model.LiveRegionAlert
import com.example.data.model.RegionAlertState
import com.example.data.model.ThreatType
import com.example.data.telegram.DefaultChannelsCatalog
import com.example.data.telegram.TargetGeoParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetGeoParserTest {

    @Test
    fun parsesUavCourseAndFusesCorroboratingChannels() {
        val now = 1_700_000_000_000L
        val m1 = TargetGeoParser.parseMessage(
            id = "1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "3х БпЛА в районе Белая Церковь, курс на Киев",
            timestampMillis = now - 60_000L
        )
        val m2 = TargetGeoParser.parseMessage(
            id = "2",
            channelUsername = "kpszsu",
            channelTitle = "ПС ЗСУ",
            regionHint = null,
            rawText = "Подтверждаю 3х шахеда в районе Белая Церковь, направление Киев",
            timestampMillis = now - 30_000L
        )

        assertEquals(ThreatType.UAV, m1.threatType)
        assertEquals(3, m1.quantity)
        assertEquals("bila_tserkva", m1.cityId)
        assertEquals("r_kyiv_bila_tserkva", m1.raionId)
        assertEquals("kyiv", m1.targetCityId)
        assertNotNull(m1.headingDegrees)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(m1, m2),
            channelWeights = mapOf("abk_monitor" to 2.0f, "kpszsu" to 1.5f),
            nowMillis = now,
            retentionMinutes = 35
        )

        assertEquals(1, fusion.targets.size)
        assertEquals(2, fusion.targets.first().corroboratingChannels.size)
        assertTrue(fusion.targets.first().confidence > 0.7f)
        assertEquals(3, fusion.oblastStatuses["kyiv_oblast"]?.activeTargetsCount)
        assertEquals(RegionAlertState.WARNING, fusion.raionStatuses["r_kyiv_bila_tserkva"]?.alertState)

        val target = fusion.targets.first()
        assertNotNull(target.nextApproachingEtaMinutes)
        assertNotNull(target.nextApproachingTimeMillis)
        val watchOrAlertRaions = fusion.raionStatuses.values.count { it.etaMinutes != null }
        assertTrue("Expected approaching raions to get ETA countdown", watchOrAlertRaions >= 1)
    }

    @Test
    fun parsesMultiRaionAirAlertAndMergesLiveDistrictAlerts() {
        val now = 1_700_000_000_000L
        val alertMsg = TargetGeoParser.parseMessage(
            id = "alert_1",
            channelUsername = "air_alert_ua",
            channelTitle = "Повітряна Тривога",
            regionHint = null,
            rawText = "🔴 Повітряна тривога в Сумський район, Конотопський район та Шосткинський район!",
            timestampMillis = now - 120 * 60_000L // 2 hours ago, still active until all-clear!
        )
        assertEquals(ThreatType.AIR_ALERT, alertMsg.threatType)
        assertTrue(alertMsg.mentionedRaionIds.contains("r_sum_sumy"))
        assertTrue(alertMsg.mentionedRaionIds.contains("r_sum_konotop"))
        assertTrue(alertMsg.mentionedRaionIds.contains("r_sum_shostka"))

        val clearMsg = TargetGeoParser.parseMessage(
            id = "clear_1",
            channelUsername = "air_alert_ua",
            channelTitle = "Повітряна Тривога",
            regionHint = null,
            rawText = "🟢 Відбій повітряної тривоги в Конотопський район",
            timestampMillis = now - 10 * 60_000L
        )
        assertEquals(ThreatType.ALL_CLEAR, clearMsg.threatType)

        val liveAlerts = listOf(
            LiveRegionAlert(
                raionId = "r_kyiv_brovary",
                oblastId = "kyiv_oblast",
                regionName = "Броварський район",
                startedAtMillis = now - 300_000L
            )
        )

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(alertMsg, clearMsg),
            channelWeights = mapOf("air_alert_ua" to 1.3f),
            nowMillis = now,
            retentionMinutes = 35,
            liveAlerts = liveAlerts
        )

        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_sum_sumy"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_sum_shostka"]?.alertState)
        assertEquals(RegionAlertState.CLEAR, fusion.raionStatuses["r_sum_konotop"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_kyiv_brovary"]?.alertState)
        assertEquals(RegionAlertState.CLEAR, fusion.raionStatuses["r_kyiv_bucha"]?.alertState)
    }

    @Test
    fun allClearClearsOlderTargetsInSameOblast() {
        val now = 1_700_000_000_000L
        val threat = TargetGeoParser.parseMessage(
            id = "1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Ракета на Одесса",
            timestampMillis = now - 300_000L
        )
        val clear = TargetGeoParser.parseMessage(
            id = "2",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Одесса - відбій тривоги, чисто",
            timestampMillis = now - 60_000L
        )

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(threat, clear),
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertTrue(fusion.targets.isEmpty())
    }

    @Test
    fun boundariesAndAbkCatalogAreCompleteAndValid() {
        assertTrue(OblastPolygonsData.nationalBorder.size >= 50)
        assertEquals(26, OblastPolygonsData.oblasts.size)
        assertTrue(RaionBoundariesData.raions.size >= 120)
        assertTrue(CityGazetteerData.cities.size >= 250)
        assertTrue(DefaultChannelsCatalog.builtInChannels.any { it.username == "abk_monitor" })

        OblastPolygonsData.oblasts.forEach { ob ->
            assertTrue("Polygon too small for ${ob.id}", ob.polygon.size >= 6)
        }
        RaionBoundariesData.raions.forEach { rn ->
            assertTrue("Raion polygon too small for ${rn.id}", rn.polygon.size >= 3)
        }
        CityGazetteerData.cities.forEach { city ->
            assertTrue("City boundary missing for ${city.id}", city.boundaryPolygon.size >= 6)
        }
    }

    @Test
    fun homeLocationCorridorFilteringIgnoresRivneWhenUserInKyiv() {
        val now = 1_700_000_000_000L
        val kyivHome = com.example.data.model.HomeLocation(
            cityId = "kyiv",
            raionId = "r_kyiv_city",
            oblastId = "kyiv_city",
            displayLabel = "Київ"
        )
        val uavToRivne = TargetGeoParser.parseMessage(
            id = "rivne_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "2х БпЛА в районі Житомир, курс на Рівне",
            timestampMillis = now - 60_000L
        )
        val uavToKyiv = TargetGeoParser.parseMessage(
            id = "kyiv_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "3х БпЛА в районі Біла Церква, курс на Київ",
            timestampMillis = now - 60_000L
        )

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(uavToRivne, uavToKyiv),
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        val rivneTarget = fusion.targets.first { it.destinationLabel == "Рівне" }
        val kyivTarget = fusion.targets.first { it.destinationLabel == "Київ" }

        val rivneRel = TargetGeoParser.evaluateHomeRelevance(rivneTarget, kyivHome)
        val kyivRel = TargetGeoParser.evaluateHomeRelevance(kyivTarget, kyivHome)

        assertTrue("Target heading to Rivne should NOT alert Kyiv user", !rivneRel.isRelevant)
        assertTrue("Target heading to Kyiv MUST alert Kyiv user", kyivRel.isRelevant)
        assertNotNull(kyivRel.etaMinutes)
    }
}

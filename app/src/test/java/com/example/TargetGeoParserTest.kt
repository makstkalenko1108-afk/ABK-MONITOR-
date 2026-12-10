package com.example

import com.example.data.geo.CityGazetteerData
import com.example.data.geo.OblastPolygonsData
import com.example.data.model.ThreatType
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
            channelUsername = "kpszsu",
            channelTitle = "ПС ЗСУ",
            regionHint = null,
            rawText = "3х БпЛА в районе Белая Церковь, курс на Киев",
            timestampMillis = now - 60_000L
        )
        val m2 = TargetGeoParser.parseMessage(
            id = "2",
            channelUsername = "vanek_nikolaev",
            channelTitle = "Ванёк",
            regionHint = null,
            rawText = "Подтверждаю 3х шахеда в районе Белая Церковь, направление Киев",
            timestampMillis = now - 30_000L
        )

        assertEquals(ThreatType.UAV, m1.threatType)
        assertEquals(3, m1.quantity)
        assertEquals("bila_tserkva", m1.cityId)
        assertEquals("kyiv", m1.targetCityId)
        assertNotNull(m1.headingDegrees)

        val (targets, statuses) = TargetGeoParser.fuseTargets(
            messages = listOf(m1, m2),
            channelWeights = mapOf("kpszsu" to 1.5f, "vanek_nikolaev" to 1.4f),
            nowMillis = now,
            retentionMinutes = 35
        )

        assertEquals(1, targets.size)
        assertEquals(2, targets.first().corroboratingChannels.size)
        assertTrue(targets.first().confidence > 0.7f)
        assertEquals(3, statuses["kyiv_oblast"]?.activeTargetsCount)
    }

    @Test
    fun allClearClearsOlderTargetsInSameOblast() {
        val now = 1_700_000_000_000L
        val threat = TargetGeoParser.parseMessage(
            id = "1",
            channelUsername = "war_monitor",
            channelTitle = "Monitor",
            regionHint = null,
            rawText = "Ракета на Одесса",
            timestampMillis = now - 300_000L
        )
        val clear = TargetGeoParser.parseMessage(
            id = "2",
            channelUsername = "kpszsu",
            channelTitle = "ПС ЗСУ",
            regionHint = null,
            rawText = "Одесса - відбій тривоги, чисто",
            timestampMillis = now - 60_000L
        )

        val (targets, _) = TargetGeoParser.fuseTargets(
            messages = listOf(threat, clear),
            channelWeights = mapOf("war_monitor" to 1.3f, "kpszsu" to 1.5f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertTrue(targets.isEmpty())
    }

    @Test
    fun boundariesDatasetIsCompleteAndValid() {
        assertEquals(26, OblastPolygonsData.oblasts.size)
        assertTrue(CityGazetteerData.cities.size >= 80)
        OblastPolygonsData.oblasts.forEach { ob ->
            assertTrue("Polygon too small for ${ob.id}", ob.polygon.size >= 6)
        }
        CityGazetteerData.cities.forEach { city ->
            assertTrue("City boundary missing for ${city.id}", city.boundaryPolygon.size >= 6)
        }
    }
}

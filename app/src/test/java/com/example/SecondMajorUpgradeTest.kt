package com.example

import com.example.data.geo.LatLon
import com.example.data.geo.TargetAccuracyEngine
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.example.data.model.TrackStatus
import com.example.data.telegram.TargetGeoParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecondMajorUpgradeTest {

    private fun makeTarget(
        id: String,
        lat: Double,
        lon: Double,
        type: ThreatType = ThreatType.UAV,
        speedKmh: Int = 180,
        status: TrackStatus = TrackStatus.ACTIVE,
        isDowned: Boolean = false
    ) = RadarTarget(
        id = id,
        threatType = type,
        quantity = 1,
        coordinate = LatLon(lat, lon),
        oblastId = "kyiv_oblast",
        raionId = null,
        cityId = null,
        locationLabel = id,
        destinationLabel = null,
        headingDegrees = 270f,
        headingLabel = "Зх",
        firstSeenMillis = 1_000L,
        lastSeenMillis = 2_000L,
        confidence = 0.85f,
        corroboratingChannels = listOf("contact_monitor"),
        latestSummary = "test",
        calculatedSpeedKmh = speedKmh,
        status = status,
        isDowned = isDowned
    )

    @Test
    fun formatCompactLatLonUsesFixedPrecisionWgs84() {
        assertEquals("50.450°N  30.523°E", TargetAccuracyEngine.formatCompactLatLon(50.4501, 30.5234))
        assertEquals("46.483°N  30.723°E", TargetAccuracyEngine.formatCompactLatLon(46.4825, 30.7233))
    }

    @Test
    fun findClosestThreatSelectsNearestActiveNonDownedTarget() {
        val kyiv = LatLon(50.4501, 30.5234)
        val targets = listOf(
            makeTarget("stale_near", 50.46, 30.53, status = TrackStatus.STALE),
            makeTarget("downed_near", 50.47, 30.54, isDowned = true),
            makeTarget("bila_tserkva", 49.7968, 30.1180, ThreatType.UAV, speedKmh = 180),
            makeTarget("odesa", 46.4825, 30.7233, ThreatType.CRUISE_MISSILE, speedKmh = 850)
        )
        val closest = TargetAccuracyEngine.findClosestThreat(targets, kyiv)
        assertNotNull(closest)
        assertEquals("bila_tserkva", closest!!.target.id)
        assertTrue("Expected Bila Tserkva ~78 km from Kyiv, got ${closest.distanceKm}", closest.distanceKm in 70..86)
        assertEquals("Пд", TargetAccuracyEngine.formatCompassCardinal(closest.bearingFromHomeDeg))
        assertNotNull(closest.etaMinutes)
        assertTrue("Expected ETA ~26 min at 180 km/h", closest.etaMinutes!! in 20..32)
        assertFalse(closest.isUrgent)
    }

    @Test
    fun findClosestThreatFlagsBallisticOrCloseTargetAsUrgent() {
        val kyiv = LatLon(50.4501, 30.5234)
        val close = TargetAccuracyEngine.findClosestThreat(
            listOf(makeTarget("brovary", 50.511, 30.790, ThreatType.UAV, speedKmh = 180)),
            kyiv
        )
        assertNotNull(close)
        assertTrue(close!!.isUrgent)

        val ballisticFar = TargetAccuracyEngine.findClosestThreat(
            listOf(makeTarget("ballistic", 48.0, 35.0, ThreatType.BALLISTIC, speedKmh = 3600)),
            kyiv
        )
        assertNotNull(ballisticFar)
        assertTrue(ballisticFar!!.isUrgent)

        assertNull(TargetAccuracyEngine.findClosestThreat(emptyList(), kyiv))
        assertNull(TargetAccuracyEngine.findClosestThreat(listOf(makeTarget("x", 50.4, 30.5)), null))
    }

    @Test
    fun expandLocationShorthandExpandsSafeTokensAndPreservesCruiseMissileAcronym() {
        assertEquals("бпла над біла церква", TargetGeoParser.expandLocationShorthand("бпла над бц"))
        assertEquals("курс на івано-франківськ", TargetGeoParser.expandLocationShorthand("курс на і-ф"))
        assertEquals("шахед біля івано-франківськ", TargetGeoParser.expandLocationShorthand("шахед біля іф"))
        assertEquals("ракета на кропивницький", TargetGeoParser.expandLocationShorthand("ракета на кроп"))
        assertEquals("бпла під хмельницький", TargetGeoParser.expandLocationShorthand("бпла під хмель"))
        assertEquals("вибух біля кам'янське", TargetGeoParser.expandLocationShorthand("вибух біля дніпродзержинська"))
        // Crucial: "кр" must NOT be expanded because in monitoring channels "КР" means cruise missile!
        assertEquals("кр на одесу", TargetGeoParser.expandLocationShorthand("кр на одесу"))
    }

    @Test
    fun parseMessageResolvesShorthandCitiesAndNewClearSkyPhrases() {
        val bc = TargetGeoParser.parseMessage(
            id = "sh1",
            channelUsername = "contact_monitor",
            channelTitle = "Contact Monitor",
            regionHint = null,
            rawText = "БпЛА курсом на БЦ",
            timestampMillis = 1_700_000_000_000L
        )
        assertEquals("bila_tserkva", bc.cityId)

        val clear1 = TargetGeoParser.parseMessage(
            id = "cl1",
            channelUsername = "contact_monitor",
            channelTitle = "Contact Monitor",
            regionHint = null,
            rawText = "Київська область — чистий горизонт",
            timestampMillis = 1_700_000_000_000L
        )
        assertEquals(ThreatType.ALL_CLEAR, clear1.threatType)

        val clear2 = TargetGeoParser.parseMessage(
            id = "cl2",
            channelUsername = "contact_monitor",
            channelTitle = "Contact Monitor",
            regionHint = null,
            rawText = "Відбій балістики по Україні",
            timestampMillis = 1_700_000_000_000L
        )
        assertEquals(ThreatType.ALL_CLEAR, clear2.threatType)
    }
}

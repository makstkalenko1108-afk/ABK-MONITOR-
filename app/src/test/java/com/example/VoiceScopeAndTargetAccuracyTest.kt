package com.example

import com.example.alerts.RadarAlertEngine
import com.example.data.geo.LatLon
import com.example.data.model.HomeLocation
import com.example.data.model.LocationPrecisionLevel
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarTarget
import com.example.data.model.TacticalEventKind
import com.example.data.model.TacticalEventMarker
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceScopeAndTargetAccuracyTest {

    private fun makeTarget(
        id: String,
        threatType: ThreatType = ThreatType.BALLISTIC,
        oblastId: String? = "kyiv_oblast",
        raionId: String? = "r_kyiv_bucha",
        cityId: String? = null,
        coord: LatLon = LatLon(50.55, 30.22),
        origin: String? = "Криму"
    ): RadarTarget = RadarTarget(
        id = id,
        threatType = threatType,
        quantity = 1,
        coordinate = coord,
        oblastId = oblastId,
        raionId = raionId,
        cityId = cityId,
        locationLabel = "Тест",
        destinationLabel = null,
        headingDegrees = 270f,
        headingLabel = "Зх",
        waypoints = listOf(coord),
        firstSeenMillis = 1_000_000L,
        lastSeenMillis = 1_000_000L,
        confidence = 0.9f,
        corroboratingChannels = listOf("test"),
        latestSummary = "test",
        matchedKeywords = emptyList(),
        launchOriginLabel = origin
    )

    @Test
    fun ballisticVoiceRespectsGlobalCooldownAndTargetIdDedup() {
        val home = HomeLocation(
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_bucha",
            cityId = "irpin",
            displayLabel = "Бучанський район"
        )
        val t1 = makeTarget(id = "trk_b1", threatType = ThreatType.BALLISTIC, origin = "Криму")
        val t2 = makeTarget(id = "trk_b2", threatType = ThreatType.BALLISTIC, origin = "Таганрогу")
        val now = 2_000_000L

        // First ballistic inside user's raion -> announces once
        val (firstPhrase, firstIsBallistic) = RadarAlertEngine.selectTargetVoiceDecision(
            newTargets = listOf(t1),
            activatedHomeAlerts = emptyList(),
            clearedRegions = emptyList(),
            homeLocation = home,
            nowMillis = now,
            lastBallisticVoiceMillis = 0L,
            announcedTargetIds = emptyMap()
        )
        assertNotNull(firstPhrase)
        assertTrue(firstIsBallistic)

        // Different ballistic target 30s later -> suppressed by 5-min global ballistic cooldown
        val (secondPhrase, secondIsBallistic) = RadarAlertEngine.selectTargetVoiceDecision(
            newTargets = listOf(t2),
            activatedHomeAlerts = emptyList(),
            clearedRegions = emptyList(),
            homeLocation = home,
            nowMillis = now + 30_000L,
            lastBallisticVoiceMillis = now,
            announcedTargetIds = mapOf("trk_b1" to now)
        )
        assertNull(secondPhrase)
        assertFalse(secondIsBallistic)

        // Same target ID 6 min later -> still suppressed by 15-min target-ID TTL
        val (sameIdPhrase, _) = RadarAlertEngine.selectTargetVoiceDecision(
            newTargets = listOf(t1),
            activatedHomeAlerts = emptyList(),
            clearedRegions = emptyList(),
            homeLocation = home,
            nowMillis = now + 6 * 60_000L,
            lastBallisticVoiceMillis = now,
            announcedTargetIds = mapOf("trk_b1" to now)
        )
        assertNull(sameIdPhrase)

        // Brand-new ballistic target after cooldown window -> allowed again
        val (afterCooldownPhrase, afterCooldownBallistic) = RadarAlertEngine.selectTargetVoiceDecision(
            newTargets = listOf(t2),
            activatedHomeAlerts = emptyList(),
            clearedRegions = emptyList(),
            homeLocation = home,
            nowMillis = now + RadarAlertEngine.BALLISTIC_VOICE_COOLDOWN_MS + 1_000L,
            lastBallisticVoiceMillis = now,
            announcedTargetIds = mapOf("trk_b1" to now)
        )
        assertNotNull(afterCooldownPhrase)
        assertTrue(afterCooldownBallistic)
    }

    @Test
    fun voiceOnlyTargetsInsideConfiguredRaionNeverOblastWideOrUnconfigured() {
        val buchaHome = HomeLocation(
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_bucha",
            cityId = "irpin",
            displayLabel = "Бучанський район"
        )
        val inBucha = makeTarget(id = "in_raion", oblastId = "kyiv_oblast", raionId = "r_kyiv_bucha", cityId = "irpin")
        val inBrovary = makeTarget(id = "other_raion", oblastId = "kyiv_oblast", raionId = "r_kyiv_brovary")
        val inOdesa = makeTarget(id = "other_oblast", oblastId = "odesa", raionId = "r_odesa_odesa")

        assertTrue(TargetGeoParser.isTargetInUserRaion(inBucha, buchaHome))
        assertFalse(TargetGeoParser.isTargetInUserRaion(inBrovary, buchaHome))
        assertFalse(TargetGeoParser.isTargetInUserRaion(inOdesa, buchaHome))

        // Unconfigured home must stay silent for nationwide target voice chatter
        assertFalse(TargetGeoParser.isTargetInUserRaion(inBucha, HomeLocation()))

        // Voice decision for ballistic in neighboring raion must return null
        val (phrase, _) = RadarAlertEngine.selectTargetVoiceDecision(
            newTargets = listOf(inBrovary, inOdesa),
            activatedHomeAlerts = emptyList(),
            clearedRegions = emptyList(),
            homeLocation = buchaHome,
            nowMillis = 2_000_000L,
            lastBallisticVoiceMillis = 0L,
            announcedTargetIds = emptyMap()
        )
        assertNull(phrase)

        // Whole Kyiv city matches kyiv_city only
        val kyivHome = HomeLocation(oblastId = "kyiv_city", raionId = "r_kyiv_city", cityId = "kyiv", displayLabel = "м. Київ")
        val inKyivCity = makeTarget(id = "kyiv", oblastId = "kyiv_city", raionId = null, cityId = "kyiv", coord = LatLon(50.45, 30.52))
        assertTrue(TargetGeoParser.isTargetInUserRaion(inKyivCity, kyivHome))
        assertFalse(TargetGeoParser.isTargetInUserRaion(inBucha, kyivHome))

        // Tactical events follow the same strict raion check
        val evInside = TacticalEventMarker(
            id = "e1",
            kind = TacticalEventKind.EXPLOSION_IMPACT,
            coordinate = LatLon(50.55, 30.22),
            locationLabel = "Ірпінь",
            raionId = "r_kyiv_bucha",
            oblastId = "kyiv_oblast",
            timestampMillis = 2_000_000L,
            expiresAtMillis = 2_600_000L,
            summary = "вибух",
            sourceChannel = "test"
        )
        val evOutside = evInside.copy(id = "e2", raionId = "r_kyiv_brovary", locationLabel = "Бровари")
        assertTrue(TargetGeoParser.isEventInUserRaion(evInside, buchaHome))
        assertFalse(TargetGeoParser.isEventInUserRaion(evOutside, buchaHome))
    }

    @Test
    fun coarseOblastRepostDoesNotOverwritePreciseCityAnchor() {
        val now = 1_700_000_600_000L
        val preciseCoord = LatLon(50.521, 30.250) // Irpin
        val coarseOblastCoord = LatLon(50.10, 30.60) // coarse oblast center far away

        val preciseMsg = ParsedTelegramMessage(
            id = "m_precise",
            channelUsername = "ch_a",
            channelTitle = "A",
            rawText = "Шахед прямо над Ірпенем",
            timestampMillis = now - 60_000L,
            threatType = ThreatType.UAV,
            quantity = 1,
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_bucha",
            cityId = "irpin",
            cityNameRu = "Ірпінь",
            targetCityId = null,
            targetCityNameRu = null,
            headingDegrees = null,
            headingLabel = null,
            coordinate = preciseCoord,
            precisionLevel = LocationPrecisionLevel.DIRECT_OVER,
            precisionRadiusKm = 2.0
        )
        val coarseMsg = ParsedTelegramMessage(
            id = "m_coarse",
            channelUsername = "ch_b",
            channelTitle = "B",
            rawText = "Шахед в Київській області",
            timestampMillis = now - 20_000L,
            threatType = ThreatType.UAV,
            quantity = 1,
            oblastId = "kyiv_oblast",
            raionId = null,
            cityId = null,
            cityNameRu = null,
            targetCityId = null,
            targetCityNameRu = null,
            headingDegrees = null,
            headingLabel = null,
            coordinate = coarseOblastCoord,
            precisionLevel = LocationPrecisionLevel.IN_OBLAST,
            precisionRadiusKm = 42.0,
            replyToPostId = "m_precise"
        )

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(preciseMsg, coarseMsg),
            channelWeights = mapOf("ch_a" to 1.0f, "ch_b" to 1.0f),
            nowMillis = now,
            retentionMinutes = 60,
            enableTelegramAlertParsing = false
        )
        assertEquals(1, fusion.targets.size)
        val trk = fusion.targets.first()
        assertEquals("irpin", trk.cityId)
        assertEquals("r_kyiv_bucha", trk.raionId)
        assertEquals(preciseCoord.lat, trk.coordinate.lat, 0.001)
        assertEquals(preciseCoord.lon, trk.coordinate.lon, 0.001)
    }
}

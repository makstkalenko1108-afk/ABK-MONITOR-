package com.example

import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.TargetFlightPhysics
import com.example.data.model.LocationPrecisionLevel
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.example.data.repository.AnalyticsEngine
import com.example.data.telegram.TargetGeoParser
import com.example.data.telegram.TrackingConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementSpeedAndHeatmapTest {

    private fun makeMsg(
        id: String,
        text: String,
        tsMillis: Long,
        threatType: ThreatType,
        coord: LatLon,
        oblastId: String,
        raionId: String?,
        cityId: String?,
        cityName: String?,
        isReactive: Boolean = false,
        replyTo: String? = null
    ): ParsedTelegramMessage = ParsedTelegramMessage(
        id = id,
        channelUsername = "ch_mon",
        channelTitle = "Monitor",
        rawText = text,
        timestampMillis = tsMillis,
        threatType = threatType,
        quantity = 1,
        oblastId = oblastId,
        raionId = raionId,
        cityId = cityId,
        cityNameRu = cityName,
        targetCityId = null,
        targetCityNameRu = null,
        headingDegrees = null,
        headingLabel = null,
        coordinate = coord,
        precisionLevel = LocationPrecisionLevel.DIRECT_OVER,
        precisionRadiusKm = 2.0,
        isReactiveUav = isReactive,
        replyToPostId = replyTo
    )

    @Test
    fun reactiveShahedSpeedCapIs660Kmh() {
        assertEquals(660.0, TrackingConfig.REACTIVE_UAV_MAX_SPEED_KMH, 0.01)
        assertEquals(660.0, TargetFlightPhysics.strictMaxSpeedKmh(ThreatType.REACTIVE_UAV), 0.01)
        assertEquals(660.0, TargetFlightPhysics.strictMaxSpeedKmh(ThreatType.UAV, isReactiveFlag = true), 0.01)
        assertEquals(260.0, TargetFlightPhysics.strictMaxSpeedKmh(ThreatType.UAV, isReactiveFlag = false), 0.01)
    }

    @Test
    fun desnaToOsterCalculatesSpeedAndBlocksZhytomyrTeleportEvenOnReply() {
        val desna = LatLon(50.927, 30.761)
        val oster = LatLon(50.950, 30.882)
        val zhytomyr = LatLon(50.255, 28.659)

        val distDesnaOster = GeoMath.distanceKm(desna, oster)
        // Expected elapsed ms for ~520 km/h between Desna and Oster (~8.8 km -> ~61 sec)
        val elapsedMs = ((distDesnaOster / 520.0) * 3_600_000.0).toLong()
        val now = 1_700_001_000_000L
        val tDesna = now - 180_000L
        val tOster = tDesna + elapsedMs
        val tZhytomyr = tOster + 120_000L // 2 minutes later, ~175 km away -> impossible!

        val msgDesna = makeMsg(
            id = "m_desna",
            text = "Реактивний шахед над Десною",
            tsMillis = tDesna,
            threatType = ThreatType.REACTIVE_UAV,
            coord = desna,
            oblastId = "chernihiv_oblast",
            raionId = "r_chernihiv_chernihiv",
            cityId = "desna",
            cityName = "Десна",
            isReactive = true
        )
        val msgOster = makeMsg(
            id = "m_oster",
            text = "Реактивний шахед над Остром",
            tsMillis = tOster,
            threatType = ThreatType.REACTIVE_UAV,
            coord = oster,
            oblastId = "chernihiv_oblast",
            raionId = "r_chernihiv_chernihiv",
            cityId = "oster",
            cityName = "Остер",
            isReactive = true,
            replyTo = "m_desna"
        )
        val msgZhytomyr = makeMsg(
            id = "m_zhytomyr",
            text = "Реактивний шахед біля Житомира",
            tsMillis = tZhytomyr,
            threatType = ThreatType.REACTIVE_UAV,
            coord = zhytomyr,
            oblastId = "zhytomyr_oblast",
            raionId = "r_zhytomyr_zhytomyr",
            cityId = "zhytomyr",
            cityName = "Житомир",
            isReactive = true,
            replyTo = "m_oster"
        )

        // Direct step check rejects Desna/Oster -> Zhytomyr in 2 min even at 660 km/h cap
        assertFalse(
            TargetFlightPhysics.isPlausibleStep(
                from = oster,
                to = zhytomyr,
                elapsedMillis = 120_000L,
                threatType = ThreatType.REACTIVE_UAV,
                isReactiveFlag = true,
                knownSpeedKmh = 520
            )
        )

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(msgDesna, msgOster, msgZhytomyr),
            channelWeights = mapOf("ch_mon" to 1.0f),
            nowMillis = now,
            retentionMinutes = 60,
            enableTelegramAlertParsing = false
        )

        // Zhytomyr must NOT pull/teleport the Desna/Oster track across oblasts
        assertEquals(2, fusion.targets.size)
        val osterTrack = fusion.targets.firstOrNull { it.cityId == "oster" }
        assertTrue("Expected Oster track to remain separate", osterTrack != null)
        assertTrue(
            "Expected measured reactive speed near 520 km/h, got ${osterTrack!!.calculatedSpeedKmh}",
            osterTrack.calculatedSpeedKmh in 440..600
        )
        assertTrue(osterTrack.calculatedSpeedKmh <= 660)
        assertTrue(GeoMath.distanceKm(osterTrack.coordinate, oster) < 1.0)
    }

    @Test
    fun curvedTurnBezierArcAndBoundedVisualCruiseWorkCorrectly() {
        val from = LatLon(50.52, 30.25) // Irpin
        val to = LatLon(50.45, 30.52)   // Kyiv
        val ctrl = TargetFlightPhysics.computeTurnControlPoint(
            from = from,
            to = to,
            prevHeadingDeg = 0f, // flying North, now banking East-Southeast toward Kyiv
            turnRadiusKm = 4.5f
        )

        val start = TargetFlightPhysics.quadraticBezierPoint(from, ctrl, to, 0.0)
        val mid = TargetFlightPhysics.quadraticBezierPoint(from, ctrl, to, 0.5)
        val end = TargetFlightPhysics.quadraticBezierPoint(from, ctrl, to, 1.0)
        assertEquals(from.lat, start.lat, 1e-5)
        assertEquals(to.lon, end.lon, 1e-5)
        // Control point pushed North makes midpoint curve visibly North of the straight line
        val straightMidLat = (from.lat + to.lat) / 2.0
        assertTrue("Expected curved arc north of straight chord", mid.lat > straightMidLat + 0.005)

        val tanMid = TargetFlightPhysics.quadraticBezierTangentBearingDeg(from, ctrl, to, 0.5)
        assertTrue(tanMid in 0f..360f)

        // Bounded visual cruise never exceeds hard distance caps
        val (_, pistonDist) = TargetFlightPhysics.computeBoundedVisualCruiseCoord(
            origin = from,
            headingDeg = 90f,
            speedKmh = 200,
            elapsedSinceReportMs = 600_000L,
            threatType = ThreatType.UAV,
            isReactiveFlag = false
        )
        assertTrue("Piston visual cruise must stay <= 8 km, got $pistonDist", pistonDist in 0.1..8.01)

        val (_, reactiveDist) = TargetFlightPhysics.computeBoundedVisualCruiseCoord(
            origin = from,
            headingDeg = 90f,
            speedKmh = 620,
            elapsedSinceReportMs = 600_000L,
            threatType = ThreatType.REACTIVE_UAV,
            isReactiveFlag = true
        )
        assertTrue("Reactive visual cruise must stay <= 16 km, got $reactiveDist", reactiveDist in 0.1..16.01)
    }

    @Test
    fun heatmapFallbackPopulatesPointsFromActiveTargetsWhenHistoryEmpty() {
        val now = 1_700_001_000_000L
        val target = RadarTarget(
            id = "trk_live_1",
            threatType = ThreatType.REACTIVE_UAV,
            quantity = 2,
            coordinate = LatLon(50.521, 30.250),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_bucha",
            cityId = "irpin",
            locationLabel = "Ірпінь",
            destinationLabel = "Київ",
            headingDegrees = 110f,
            headingLabel = "Пд-Сх",
            waypoints = listOf(LatLon(50.58, 30.12), LatLon(50.521, 30.250)),
            firstSeenMillis = now - 120_000L,
            lastSeenMillis = now - 10_000L,
            confidence = 0.9f,
            corroboratingChannels = listOf("ch_mon"),
            latestSummary = "Реактивний шахед",
            matchedKeywords = emptyList(),
            isReactiveUav = true,
            calculatedSpeedKmh = 520
        )

        val snapshot = AnalyticsEngine.computeAnalyticsSnapshot(
            rawEvents = emptyList(),
            nowMillis = now,
            activeTargetsFallback = listOf(target)
        )
        assertTrue("Expected heatmap points from live targets fallback", snapshot.heatmapPoints.isNotEmpty())
        assertTrue(snapshot.heatmapPoints.all { it.intensity in 0.1f..1.0f })
    }
}

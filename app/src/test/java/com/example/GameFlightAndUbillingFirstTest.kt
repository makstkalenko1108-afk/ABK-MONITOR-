package com.example

import com.example.alerts.AirAlertController
import com.example.data.geo.GameFlightSteering
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.model.ActiveRegionAlertRecord
import com.example.data.model.AlertRegionKind
import com.example.data.model.ThreatType
import com.example.data.geo.TargetAccuracyEngine
import com.example.data.telegram.LiveAlertsFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GameFlightAndUbillingFirstTest {

    @Test
    fun targetFliesStraightThenBanksSmoothlyTowardSideCity() {
        val start = LatLon(50.0, 30.0)
        val initial = GameFlightSteering.applyTargetReport(
            existing = null,
            trackCoord = start,
            headingDeg = 0f, // flying due north
            speedKmh = 185,
            threatType = ThreatType.UAV,
            isReactive = false,
            isStationary = false,
            lastReportMillis = 1_000L,
            nowMillis = 1_000L
        )
        assertTrue(initial.hasAlignedWithGoal)
        assertEquals(0f, initial.currentBankDeg, 0.01f)

        // New city reported off to the east (90 deg to the right!)
        val sideCity = LatLon(50.0, 30.55)
        GameFlightSteering.applyTargetReport(
            existing = initial,
            trackCoord = sideCity,
            headingDeg = 90f,
            speedKmh = 185,
            threatType = ThreatType.UAV,
            isReactive = false,
            isStationary = false,
            lastReportMillis = 20_000L,
            nowMillis = 20_000L
        )
        assertFalse(initial.hasAlignedWithGoal)

        // Step 0.25s — must turn smoothly right (not snap instantaneously to 90 deg) and bank right
        var maxBank = 0f
        var sawRightTurn = false
        for (i in 1..6) {
            GameFlightSteering.step(initial, dtSeconds = 0.05f, nowMillis = 20_000L + i * 50L)
            if (initial.turnDirection == 1) sawRightTurn = true
            if (abs(initial.currentBankDeg) > abs(maxBank)) maxBank = initial.currentBankDeg
        }
        assertTrue("Target should bank right toward eastern city", sawRightTurn)
        assertTrue("Heading should turn smoothly, not teleport instantly", initial.currentHeadingDeg in 10f..85f)
        assertTrue("Target should roll/bank during turn", maxBank > 4f)
        assertTrue("Curved wake trail should record multiple points", initial.wakeTrail.size >= 3)

        // Keep stepping until aligned and arrived at the city
        for (i in 7..220) {
            GameFlightSteering.step(initial, dtSeconds = 0.05f, nowMillis = 20_000L + i * 50L)
        }
        assertTrue("Target should reach and align with the reported city", initial.hasAlignedWithGoal)
        assertTrue(
            "Target should finish near the side city",
            GeoMath.distanceKm(initial.currentCoord, sideCity) < 4.0
        )
        assertTrue("Wings should level out after turn completes", abs(initial.currentBankDeg) < 6f)
    }

    @Test
    fun implausibleTeleportJumpSnapsInsteadOfFlyingAcrossCountry() {
        val state = GameFlightSteering.applyTargetReport(
            existing = null,
            trackCoord = LatLon(50.45, 30.52), // Kyiv
            headingDeg = 270f,
            speedKmh = 185,
            threatType = ThreatType.UAV,
            isReactive = false,
            isStationary = false,
            lastReportMillis = 1_000L,
            nowMillis = 1_000L
        )
        val lviv = LatLon(49.84, 24.03)
        GameFlightSteering.applyTargetReport(
            existing = state,
            trackCoord = lviv,
            headingDeg = 250f,
            speedKmh = 185,
            threatType = ThreatType.UAV,
            isReactive = false,
            isStationary = false,
            lastReportMillis = 15_000L,
            nowMillis = 15_000L
        )
        assertEquals(lviv.lat, state.currentCoord.lat, 0.001)
        assertEquals(lviv.lon, state.currentCoord.lon, 0.001)
        assertTrue(state.hasAlignedWithGoal)
    }

    @Test
    fun bankForeshortenScaleXStaysWithinBounds() {
        assertEquals(1.0f, GameFlightSteering.bankForeshortenScaleX(0f), 0.001f)
        val banked = GameFlightSteering.bankForeshortenScaleX(28f)
        assertTrue("Banked wing span should visually foreshorten", banked in 0.84f..0.92f)
        assertEquals(banked, GameFlightSteering.bankForeshortenScaleX(-45f), 0.001f)
    }

    @Test
    fun ubillingLeadRespectsOfficialAlertsAndAllClearGrace() {
        val now = 1_000_000L
        assertTrue(AirAlertController.isPreConfirmSource(AirAlertController.EARLY_SOURCE_CHANNEL))
        assertTrue(AirAlertController.isPreConfirmSource(AirAlertController.UBILLING_LEAD_SOURCE_CHANNEL))
        assertFalse(AirAlertController.isPreConfirmSource("alerts.in.ua API"))

        // Allowed when no alert exists
        assertTrue(
            AirAlertController.shouldApplyUbillingLeadAlert(
                regionKey = "kyiv_oblast",
                oblastId = "kyiv_oblast",
                raionId = null,
                startedAtMillis = now,
                currentAlerts = emptyMap(),
                lastApiClearedAtMillis = null
            )
        )

        // Suppressed right after official all-clear
        assertFalse(
            AirAlertController.shouldApplyUbillingLeadAlert(
                regionKey = "kyiv_oblast",
                oblastId = "kyiv_oblast",
                raionId = null,
                startedAtMillis = now + 2_000L,
                currentAlerts = emptyMap(),
                lastApiClearedAtMillis = now
            )
        )

        // Official active alert must not be overwritten by Ubilling lead
        val officialRecord = ActiveRegionAlertRecord(
            regionKey = "kyiv_oblast",
            regionKind = AlertRegionKind.OBLAST,
            regionName = "Київська область",
            oblastId = "kyiv_oblast",
            active = true,
            startedAtMillis = now - 30_000L,
            sourceChannel = "alerts.in.ua API"
        )
        assertFalse(
            AirAlertController.shouldApplyUbillingLeadAlert(
                regionKey = "kyiv_oblast",
                oblastId = "kyiv_oblast",
                raionId = null,
                startedAtMillis = now,
                currentAlerts = mapOf("kyiv_oblast" to officialRecord),
                lastApiClearedAtMillis = null
            )
        )

        // Early TG pre-alert CAN be upgraded to Ubilling lead
        val tgEarlyRecord = officialRecord.copy(sourceChannel = AirAlertController.EARLY_SOURCE_CHANNEL)
        assertTrue(
            AirAlertController.shouldApplyUbillingLeadAlert(
                regionKey = "kyiv_oblast",
                oblastId = "kyiv_oblast",
                raionId = null,
                startedAtMillis = now,
                currentAlerts = mapOf("kyiv_oblast" to tgEarlyRecord),
                lastApiClearedAtMillis = null
            )
        )

        // Child raion lead blocked when parent oblast is officially active
        assertFalse(
            AirAlertController.shouldApplyUbillingLeadAlert(
                regionKey = "bila_tserkva_raion",
                oblastId = "kyiv_oblast",
                raionId = "bila_tserkva_raion",
                startedAtMillis = now,
                currentAlerts = mapOf("kyiv_oblast" to officialRecord),
                lastApiClearedAtMillis = null
            )
        )

        // Manual override protected
        val manual = officialRecord.copy(active = false, manualOverride = true)
        assertFalse(
            AirAlertController.shouldApplyUbillingLeadAlert(
                regionKey = "kyiv_oblast",
                oblastId = "kyiv_oblast",
                raionId = null,
                startedAtMillis = now,
                currentAlerts = mapOf("kyiv_oblast" to manual),
                lastApiClearedAtMillis = null
            )
        )
    }

    @Test
    fun shouldPollOfficialNowRespectsToken() {
        val noToken = LiveAlertsFetcher(tokenProvider = { "" })
        assertFalse(noToken.shouldPollOfficialNow())

        val withToken = LiveAlertsFetcher(tokenProvider = { "valid_test_token_12345" })
        assertTrue(withToken.shouldPollOfficialNow())
    }

    @Test
    fun relativeOffsetParsesExplicitKilometerDistances() {
        val offset = TargetAccuracyEngine.parseRelativeOffset("бпла за 25 км на північ від києва")
        assertNotNull(offset)
        assertEquals(0f, offset!!.bearingDeg, 0.1f)
        assertEquals(25.0, offset.distanceKm, 0.1)

        val seOffset = TargetAccuracyEngine.parseRelativeOffset("шахед 14 км на південний схід від дніпра")
        assertNotNull(seOffset)
        assertEquals(135f, seOffset!!.bearingDeg, 0.1f)
        assertEquals(14.0, seOffset.distanceKm, 0.1)
    }

    @Test
    fun smoothTrackPointsRejectsNanAndImpossibleOutliers() {
        val pts = listOf(
            LatLon(50.0, 30.0),
            LatLon(Double.NaN, 30.5),
            LatLon(50.0, 30.15),
            LatLon(45.0, 39.0), // impossible teleport spike
            LatLon(50.0, 30.30)
        )
        val ts = listOf(0L, 60_000L, 120_000L, 150_000L, 240_000L)
        val smoothed = TargetAccuracyEngine.smoothTrackPoints(pts, ts)
        assertEquals(3, smoothed.size)
        assertTrue(smoothed.all { it.coord.lat.isFinite() && it.coord.lon.isFinite() })
        assertTrue("Expected eastward heading after init, got: ${smoothed[1].headingDeg}", (smoothed[1].headingDeg ?: 0f) in 80f..100f)
    }

    @Test
    fun gameFlightSteeringGuardsAgainstNonFiniteCoordinates() {
        val safe = GameFlightSteering.applyTargetReport(
            existing = null,
            trackCoord = LatLon(Double.NaN, Double.POSITIVE_INFINITY),
            headingDeg = Float.NaN,
            speedKmh = 180,
            threatType = ThreatType.UAV,
            isReactive = false,
            isStationary = false,
            lastReportMillis = 10_000L,
            nowMillis = 10_000L
        )
        assertTrue(safe.currentCoord.lat.isFinite())
        assertTrue(safe.currentCoord.lon.isFinite())
        assertTrue(safe.currentHeadingDeg.isFinite())
    }

    @Test
    fun relativeOffsetIgnoresCourseClauseAndSupportsDecimalKmAndShorthands() {
        val offset = TargetAccuracyEngine.parseRelativeOffset("бпла 12,5 км пн-сх від броварів, курс на захід")
        assertNotNull(offset)
        assertEquals(45f, offset!!.bearingDeg, 0.1f)
        assertEquals(12.5, offset.distanceKm, 0.05)
        assertTrue(offset.isExplicitDistance)

        val radiusKm = TargetAccuracyEngine.computeRefinedPrecisionRadiusKm(
            precisionLevel = com.example.data.model.LocationPrecisionLevel.NEARBY,
            relativeOffset = offset,
            hasExplicitCoord = false
        )
        assertTrue("Expected tight refined radius for explicit 12.5 km offset, got: $radiusKm", radiusKm in 2.5..4.0)

        val explicitRadius = TargetAccuracyEngine.computeRefinedPrecisionRadiusKm(
            precisionLevel = com.example.data.model.LocationPrecisionLevel.IN_OBLAST,
            relativeOffset = offset,
            hasExplicitCoord = true
        )
        assertEquals(0.5, explicitRadius, 0.01)
    }

    @Test
    fun circularHeadingBlendAndClosingEtaBehaveAccurately() {
        // Blend across 360° wraparound (350° and 10° -> ~0°)
        val wrapped = TargetAccuracyEngine.blendHeadingsDeg(350f, 10f, observedWeight = 0.5f)
        assertNotNull(wrapped)
        assertTrue("Expected wraparound blend near 0°, got: $wrapped", wrapped!! < 5f || wrapped > 355f)

        // Target flying directly toward home gives finite ETA; flying away returns null
        val towardEta = TargetAccuracyEngine.computeClosingEtaMinutes(
            distanceKm = 60.0,
            bearingFromTargetToHomeDeg = 270f,
            targetHeadingDeg = 270f,
            speedKmh = 180
        )
        assertEquals(20, towardEta)

        val awayEta = TargetAccuracyEngine.computeClosingEtaMinutes(
            distanceKm = 60.0,
            bearingFromTargetToHomeDeg = 270f,
            targetHeadingDeg = 90f,
            speedKmh = 180
        )
        assertEquals(null, awayEta)

        // Haversine short-distance precision check (~1.11 km per 0.01° latitude)
        val shortKm = com.example.data.geo.TargetFlightPhysics.greatCircleDistanceKm(
            LatLon(50.4500, 30.5200),
            LatLon(50.4600, 30.5200)
        )
        assertTrue("Expected ~1.11 km, got: $shortKm", shortKm in 1.09..1.13)
    }
}

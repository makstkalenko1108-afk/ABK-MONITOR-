package com.example

import com.example.data.alerts.TacticalWarningItem
import com.example.data.alerts.WarningKind
import com.example.data.geo.AirspaceThreatEngine
import com.example.data.geo.AirspaceThreatLevel
import com.example.data.geo.LatLon
import com.example.data.model.AppLanguage
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.example.data.model.TrackStatus
import com.example.data.telegram.TargetGeoParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThirdMegaUpgradeTest {

    private fun makeTarget(
        id: String,
        type: ThreatType = ThreatType.UAV,
        qty: Int = 1,
        lat: Double = 50.0,
        lon: Double = 30.5,
        headingDeg: Float? = 225f,
        channels: List<String> = listOf("contact_monitor")
    ) = RadarTarget(
        id = id,
        threatType = type,
        quantity = qty,
        coordinate = LatLon(lat, lon),
        oblastId = "kyiv_oblast",
        raionId = null,
        cityId = null,
        locationLabel = id,
        destinationLabel = null,
        headingDegrees = headingDeg,
        headingLabel = "ПдЗх",
        firstSeenMillis = 1_000L,
        lastSeenMillis = 2_000L,
        confidence = 0.85f,
        corroboratingChannels = channels,
        latestSummary = "test",
        calculatedSpeedKmh = 180,
        status = TrackStatus.ACTIVE
    )

    @Test
    fun airspaceThreatEngineAssessesCalmElevatedCriticalAndMassiveLevels() {
        val calm = AirspaceThreatEngine.assess(emptyList(), activeOblastsCount = 0, activeRaionsCount = 0)
        assertEquals(0, calm.score)
        assertEquals(AirspaceThreatLevel.CALM, calm.level)
        assertNull(calm.dominantAxisLabel)

        val elevated = AirspaceThreatEngine.assess(
            targets = listOf(makeTarget("u1", ThreatType.UAV, qty = 2, headingDeg = 225f)),
            activeOblastsCount = 1,
            activeRaionsCount = 2
        )
        assertEquals(AirspaceThreatLevel.ELEVATED, elevated.level)
        assertEquals("ПнСх → ПдЗх", elevated.dominantAxisLabel)
        assertEquals(2, elevated.totalUnits)

        val ballistic = AirspaceThreatEngine.assess(
            targets = listOf(makeTarget("b1", ThreatType.BALLISTIC, qty = 1, channels = listOf("kpszsu", "contact_monitor"))),
            activeOblastsCount = 3,
            activeRaionsCount = 4
        )
        assertEquals(AirspaceThreatLevel.CRITICAL, ballistic.level)
        assertEquals(1, ballistic.corroboratedCount)

        val massiveWarning = TacticalWarningItem(
            id = "w1",
            kind = WarningKind.MASSIVE_ATTACK,
            title = "Масований обстріл",
            messageText = "Загроза масованого ракетного удару",
            regionLabel = "Україна",
            validityLabel = "до відбою",
            sourceChannel = "@kpszsu",
            timestampMillis = 1_700_000_000_000L
        )
        val massive = AirspaceThreatEngine.assess(
            targets = listOf(makeTarget("m1", ThreatType.CRUISE_MISSILE, qty = 6)),
            activeOblastsCount = 10,
            activeRaionsCount = 20,
            warnings = listOf(massiveWarning)
        )
        assertEquals(AirspaceThreatLevel.MASSIVE, massive.level)
        assertTrue(massive.score >= 50)
    }

    @Test
    fun briefingTextGeneratesLocalizedStructuredSummaries() {
        val kyiv = LatLon(50.4501, 30.5234)
        val targets = listOf(
            makeTarget("Бровари", ThreatType.UAV, qty = 2, lat = 50.511, lon = 30.790, headingDeg = 270f)
        )
        val warnings = listOf(
            TacticalWarningItem(
                id = "wb",
                kind = WarningKind.BALLISTIC,
                title = "Загроза балістики",
                messageText = "Пуски з півночі",
                regionLabel = "Київ",
                validityLabel = "до відбою",
                sourceChannel = "@contact_monitor",
                timestampMillis = 1_700_000_000_000L
            )
        )
        val assessment = AirspaceThreatEngine.assess(targets, 2, 5, warnings, kyiv)

        val uk = AirspaceThreatEngine.buildTacticalBriefingText(
            assessment, 2, 5, warnings, "Київ", 1_700_000_000_000L, AppLanguage.UK
        )
        assertTrue(uk.contains("Зведення"))
        assertTrue(uk.contains("Сх → Зх"))
        assertTrue(uk.contains("Бровари"))
        assertTrue(uk.contains("Попередження:"))

        val ru = AirspaceThreatEngine.buildTacticalBriefingText(
            assessment, 2, 5, warnings, "Киев", 1_700_000_000_000L, AppLanguage.RU
        )
        assertTrue(ru.contains("Сводка"))
        assertTrue(ru.contains("Уровень:"))
        assertTrue(ru.contains("Ближайшая"))

        val en = AirspaceThreatEngine.buildTacticalBriefingText(
            assessment, 2, 5, warnings, "Kyiv", 1_700_000_000_000L, AppLanguage.EN
        )
        assertTrue(en.contains("Briefing"))
        assertTrue(en.contains("Level:"))
        assertTrue(en.contains("Dominant axis:"))
    }

    @Test
    fun extractExplicitCoordinateParsesDecimalAndDmsInsideUkraine() {
        val dec = TargetGeoParser.extractExplicitCoordinate("Ціль фіксується: 50.4501, 30.5234 курс на захід")
        assertNotNull(dec)
        assertEquals(50.4501, dec!!.lat, 0.0002)
        assertEquals(30.5234, dec.lon, 0.0002)

        val deg = TargetGeoParser.extractExplicitCoordinate("Точка 46.4825° N, 30.7233° E")
        assertNotNull(deg)
        assertEquals(46.4825, deg!!.lat, 0.0002)
        assertEquals(30.7233, deg.lon, 0.0002)

        val dms = TargetGeoParser.extractExplicitCoordinate("БпЛА 50°27'00\"N 30°31'24\"E")
        assertNotNull(dms)
        assertEquals(50.45, dms!!.lat, 0.01)
        assertEquals(30.5233, dms.lon, 0.01)

        // Outside Ukraine envelope (must be rejected)
        assertNull(TargetGeoParser.extractExplicitCoordinate("55.7558, 37.6173"))
        assertNull(TargetGeoParser.extractExplicitCoordinate("40.7128, -74.0060"))
    }

    @Test
    fun extractReportedSpeedKmhHandlesSingleAndRangeValues() {
        assertEquals(550, TargetGeoParser.extractReportedSpeedKmh("реактивний бпла ~550 км/год"))
        assertEquals(480, TargetGeoParser.extractReportedSpeedKmh("швидкість 480 км/г"))
        assertEquals(200, TargetGeoParser.extractReportedSpeedKmh("скорость 200 км/ч"))
        assertEquals(200, TargetGeoParser.extractReportedSpeedKmh("рух 180-220 км/год"))
        assertEquals(510, TargetGeoParser.extractReportedSpeedKmh("480–540 км/год"))
        assertNull(TargetGeoParser.extractReportedSpeedKmh("бпла над черніговом"))
        assertNull(TargetGeoParser.extractReportedSpeedKmh("вітер 15 км/год"))
    }

    @Test
    fun renamedUkrainianCitiesExpandCleanly() {
        assertEquals("ракета на дніпро", TargetGeoParser.expandLocationShorthand("ракета на дніпропетровськ"))
        assertEquals("вибух біля бахмут", TargetGeoParser.expandLocationShorthand("вибух біля артемівська"))
        assertEquals("бпла над покровськ", TargetGeoParser.expandLocationShorthand("бпла над красноармійськом"))
        assertEquals("курс на звягель", TargetGeoParser.expandLocationShorthand("курс на новоград-волинський"))
    }

    @Test
    fun parseMessagePrioritizesExplicitCoordinatesInsideUkraine() {
        val parsed = TargetGeoParser.parseMessage(
            id = "coord1",
            channelUsername = "contact_monitor",
            channelTitle = "Contact Monitor",
            regionHint = null,
            rawText = "БпЛА зафіксовано на координатах 49.8397, 24.0297",
            timestampMillis = 1_700_000_000_000L
        )
        assertNotNull(parsed.coordinate)
        assertEquals(49.8397, parsed.coordinate!!.lat, 0.0005)
        assertEquals(24.0297, parsed.coordinate!!.lon, 0.0005)
    }
}

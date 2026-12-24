package com.example

import com.example.data.geo.BundledGeoBoundaries
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.telegram.TargetGeoParser
import com.example.ui.components.computeAdaptiveTargetScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExactBordersZoomAndDisambiguationTest {

    @Test
    fun all136Post2020RaionsAnd26OblastsLoadedFromExactBundledPolygons() {
        assertEquals(26, BundledGeoBoundaries.oblastRingsById.size)
        assertEquals(136, BundledGeoBoundaries.raionRingsById.size)

        val nonKyivCityRaions = RaionBoundariesData.raions.filter { it.oblastId != "kyiv_city" }
        assertEquals(136, nonKyivCityRaions.size)
        nonKyivCityRaions.forEach { raion ->
            assertTrue("Raion ${raion.id} should have detailed polygon (>= 10 pts), got ${raion.polygon.size}", raion.polygon.size >= 10)
            assertTrue(raion.polygon.all { it.lat in 44.0..52.6 && it.lon in 22.0..40.5 })
        }

        val kyivCity = OblastPolygonsData.findOblastById("kyiv_city")
        val kyivOblast = OblastPolygonsData.findOblastById("kyiv_oblast")
        assertNotNull(kyivCity)
        assertNotNull(kyivOblast)
        assertTrue(kyivCity!!.polygon.size >= 25)
        assertTrue(kyivOblast!!.polygon.size >= 50)
    }

    @Test
    fun targetsStayLargeAndNeverShrinkWhenZoomingIn() {
        val overview = computeAdaptiveTargetScale(cameraZoom = 1.0f, userScale = 1.0f)
        val midZoom = computeAdaptiveTargetScale(cameraZoom = 3.5f, userScale = 1.0f)
        val closeZoom = computeAdaptiveTargetScale(cameraZoom = 8.0f, userScale = 1.0f)
        val maxZoom = computeAdaptiveTargetScale(cameraZoom = 16.0f, userScale = 1.0f)

        assertTrue("midZoom ($midZoom) should be >= overview ($overview)", midZoom >= overview)
        assertTrue("closeZoom ($closeZoom) should be >= midZoom ($midZoom)", closeZoom >= midZoom)
        assertTrue("maxZoom ($maxZoom) should be >= closeZoom ($closeZoom)", maxZoom >= closeZoom)
    }

    @Test
    fun rejectsWrongOblastSettlementWhenExplicitOblastQualifierIsGiven() {
        val wrongOblastMsg = TargetGeoParser.parseMessage(
            id = "m1",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = "kyiv_oblast",
            rawText = "БпЛА на Сухолуччя Харківщина",
            timestampMillis = 1_000_000L
        )
        assertEquals("kharkiv", wrongOblastMsg.oblastId)
        assertNull("Must not map Сухолуччя in Kyiv oblast when Харківщина is stated", wrongOblastMsg.cityId)

        val commaForm = TargetGeoParser.parseMessage(
            id = "m2",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = "kyiv_oblast",
            rawText = "БпЛА на Сухолуччя, Харківська область",
            timestampMillis = 1_000_000L
        )
        assertEquals("kharkiv", commaForm.oblastId)
        assertNull(commaForm.cityId)

        val prefixForm = TargetGeoParser.parseMessage(
            id = "m3",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = "kyiv_oblast",
            rawText = "Харківщина: БпЛА на Сухолуччя",
            timestampMillis = 1_000_000L
        )
        assertEquals("kharkiv", prefixForm.oblastId)
        assertNull(prefixForm.cityId)

        // Without contradicting oblast, Сухолуччя still resolves accurately in Kyiv oblast
        val validKyivMsg = TargetGeoParser.parseMessage(
            id = "m4",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = "kyiv_oblast",
            rawText = "БпЛА на Сухолуччя",
            timestampMillis = 1_000_000L
        )
        assertEquals("kyiv_oblast", validKyivMsg.oblastId)
        assertEquals("ko_sukholuchchia", validKyivMsg.cityId)
    }

    @Test
    fun preservesValidCrossOblastTransitToMajorCity() {
        val transitMsg = TargetGeoParser.parseMessage(
            id = "t1",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = "sumy",
            rawText = "БпЛА з Сумщини на Бровари",
            timestampMillis = 1_000_000L
        )
        assertEquals("kyiv_oblast", transitMsg.oblastId)
        assertEquals("brovary", transitMsg.cityId)
    }

    @Test
    fun infrastructureBridgesAndSubstationsTrackTargetsWithoutMapClutter() {
        val paton = TargetGeoParser.parseMessage(
            id = "i1", channelUsername = "test", channelTitle = "Test", regionHint = null,
            rawText = "БпЛА на міст Патона", timestampMillis = 1_000_000L
        )
        assertEquals("kyiv_city", paton.oblastId)
        assertEquals("infra_bridge_kyiv_patona", paton.cityId)

        val dniproHes = TargetGeoParser.parseMessage(
            id = "i2", channelUsername = "test", channelTitle = "Test", regionHint = null,
            rawText = "ракета курсом на ДніпроГЕС", timestampMillis = 1_000_000L
        )
        assertEquals("zaporizhzhia", dniproHes.oblastId)
        assertEquals("infra_hpp_dniprohes", dniproHes.cityId)

        val trypillia = TargetGeoParser.parseMessage(
            id = "i3", channelUsername = "test", channelTitle = "Test", regionHint = null,
            rawText = "БпЛА на Трипільську ТЕС", timestampMillis = 1_000_000L
        )
        assertEquals("kyiv_oblast", trypillia.oblastId)
        assertEquals("infra_tpp_trypillia", trypillia.cityId)

        val zatoka = TargetGeoParser.parseMessage(
            id = "i4", channelUsername = "test", channelTitle = "Test", regionHint = null,
            rawText = "БпЛА курс на міст у Затоці", timestampMillis = 1_000_000L
        )
        assertEquals("odesa", zatoka.oblastId)
        assertEquals("infra_bridge_odesa_zatoka", zatoka.cityId)

        val antonivskyi = TargetGeoParser.parseMessage(
            id = "i5", channelUsername = "test", channelTitle = "Test", regionHint = null,
            rawText = "БпЛА біля Антонівського мосту", timestampMillis = 1_000_000L
        )
        assertEquals("kherson", antonivskyi.oblastId)
        assertEquals("infra_bridge_kherson_antonivskyi", antonivskyi.cityId)

        val psKyiv = TargetGeoParser.parseMessage(
            id = "i6", channelUsername = "test", channelTitle = "Test", regionHint = null,
            rawText = "БпЛА курсом на підстанцію Київська", timestampMillis = 1_000_000L
        )
        assertEquals("kyiv_oblast", psKyiv.oblastId)
        assertEquals("infra_ps_kyivska_750", psKyiv.cityId)

        // Bridges & substations must NOT pollute CityGazetteerData (no map icons)
        val infraInCities = com.example.data.geo.CityGazetteerData.cities.any { it.id.startsWith("infra_") }
        assertTrue("Infrastructure anchors must stay out of CityGazetteerData", !infraInCities)
    }

    @Test
    fun alertAudioPrioritiesAndDarkSatelliteConfigAreValid() {
        val red = com.example.alerts.AlertSoundKind.ALERT_START
        val yellow = com.example.alerts.AlertSoundKind.ALERT_YELLOW
        val clear = com.example.alerts.AlertSoundKind.ALERT_CLEAR
        assertTrue("Red must outrank yellow", red.priority > yellow.priority)
        assertTrue("Yellow must outrank clear", yellow.priority > clear.priority)

        assertEquals(18, com.example.data.geo.OsmTileEngine.maxNativeZoomFor(com.example.data.geo.TileStyle.DARK_SATELLITE))
        assertNull(com.example.data.geo.OsmTileEngine.buildMapTilerTileUrl("", false, 6, 37, 21))

        val kyiv = com.example.data.geo.CityGazetteerData.cities.firstOrNull { it.id == "kyiv" }
        assertNotNull(kyiv)
        assertTrue(kyiv!!.center.lat in 50.40..50.50 && kyiv.center.lon in 30.45..30.60)
    }

    @Test
    fun microdistrictsAndInfrastructureLabelsAreValidAndVisualOnly() {
        val mds = com.example.data.geo.CityMicrodistrictsData.microdistricts
        assertTrue("Expected at least 150 microdistricts, got ${mds.size}", mds.size >= 150)
        assertEquals("Microdistrict IDs must be unique", mds.size, mds.map { it.id }.toSet().size)
        mds.forEach { md ->
            assertTrue("Microdistrict ${md.id} out of Ukraine bounds", md.center.lat in 44.0..52.6 && md.center.lon in 22.0..40.5)
            assertTrue("Microdistrict ${md.id} must have positive minZoom", md.minZoom > 0f)
        }

        val sovky = mds.firstOrNull { it.cityId == "kyiv_city" && it.nameUk == "Совки" }
        val lukianivka = mds.firstOrNull { it.cityId == "kyiv_city" && it.nameUk == "Лук'янівка" }
        assertNotNull("Expected Совки in Kyiv microdistricts", sovky)
        assertNotNull("Expected Лук'янівка in Kyiv microdistricts", lukianivka)

        // Must stay strictly visual-only (never mixed into alert raions or city gazetteer)
        val raionIds = RaionBoundariesData.raions.map { it.id }.toSet()
        val cityIds = com.example.data.geo.CityGazetteerData.cities.map { it.id }.toSet()
        assertTrue(mds.none { it.id in raionIds })
        assertTrue(mds.none { it.id in cityIds })

        // Verify sortedForDisplay ordering matches early-break loop in RadarMapCanvas
        val sorted = com.example.data.geo.CityMicrodistrictsData.sortedForDisplay
        for (i in 1 until sorted.size) {
            assertTrue("sortedForDisplay must be ordered by minZoom asc", sorted[i].minZoom >= sorted[i - 1].minZoom)
        }

        // Verify all 3 infrastructure kinds are present with valid unique anchors
        val anchors = com.example.data.geo.UkrainianInfrastructureData.anchors
        assertEquals("Infrastructure IDs must be unique", anchors.size, anchors.map { it.id }.toSet().size)
        val kinds = anchors.map { it.kind }.toSet()
        assertTrue(com.example.data.geo.InfrastructureKind.BRIDGE in kinds)
        assertTrue(com.example.data.geo.InfrastructureKind.POWER_PLANT in kinds)
        assertTrue(com.example.data.geo.InfrastructureKind.ENERGY_SUBSTATION in kinds)
        anchors.forEach { a ->
            assertTrue("Infra ${a.id} out of Ukraine bounds", a.center.lat in 44.0..52.6 && a.center.lon in 22.0..40.5)
        }
    }

    @Test
    fun luhanskAntiFlapAndVoiceOnlyFormatterWorkCorrectly() {
        // Luhansk & Crimea must never clear on fallback feeds or brief authoritative drops
        assertTrue(com.example.alerts.AirAlertController.isStandingAlertRegion("luhansk", "luhansk"))
        assertTrue(com.example.alerts.AirAlertController.isStandingAlertRegion("r_luh_luhansk", "luhansk"))
        assertTrue(com.example.alerts.AirAlertController.isStandingAlertRegion("crimea", "crimea"))

        assertTrue(
            com.example.alerts.AirAlertController.shouldSuppressAutoClear(
                regionKey = "luhansk",
                oblastId = "luhansk",
                isAuthoritativeSource = false,
                sourceSwitched = false,
                missingDurationMs = 60 * 60_000L,
                consecutiveMissingPolls = 100
            )
        )
        assertTrue(
            com.example.alerts.AirAlertController.shouldSuppressAutoClear(
                regionKey = "luhansk",
                oblastId = "luhansk",
                isAuthoritativeSource = true,
                sourceSwitched = false,
                missingDurationMs = 5 * 60_000L,
                consecutiveMissingPolls = 10
            )
        )
        assertTrue(
            !com.example.alerts.AirAlertController.shouldSuppressAutoClear(
                regionKey = "luhansk",
                oblastId = "luhansk",
                isAuthoritativeSource = true,
                sourceSwitched = false,
                missingDurationMs = 16 * 60_000L,
                consecutiveMissingPolls = 20
            )
        )

        // Regular region must debounce single fallback poll & source switch
        assertTrue(
            com.example.alerts.AirAlertController.shouldSuppressAutoClear(
                regionKey = "kyiv_city",
                oblastId = "kyiv_city",
                isAuthoritativeSource = false,
                sourceSwitched = false,
                missingDurationMs = 1_500L,
                consecutiveMissingPolls = 1
            )
        )
        assertTrue(
            !com.example.alerts.AirAlertController.shouldSuppressAutoClear(
                regionKey = "kyiv_city",
                oblastId = "kyiv_city",
                isAuthoritativeSource = false,
                sourceSwitched = false,
                missingDurationMs = 3_000L,
                consecutiveMissingPolls = 2
            )
        )
        assertTrue(
            com.example.alerts.AirAlertController.shouldSuppressAutoClear(
                regionKey = "kyiv_city",
                oblastId = "kyiv_city",
                isAuthoritativeSource = true,
                sourceSwitched = true,
                missingDurationMs = 4_000L,
                consecutiveMissingPolls = 2
            )
        )

        // Voice-only Ukrainian speech formatting expands abbreviations naturally
        val normalized = com.example.alerts.AlertSpeechFormatter.normalizeForSpeech("БпЛА на м. Київ, р-н Поділ")
        assertTrue("Expected безпілотник in '$normalized'", normalized.contains("безпілотник"))
        assertTrue("Expected місто in '$normalized'", normalized.contains("місто"))
        assertTrue("Expected район in '$normalized'", normalized.contains("район"))

        val red = com.example.alerts.AlertSpeechFormatter.buildAlertPhrase(com.example.alerts.AlertSoundKind.ALERT_START, "м. Київ")
        val yellow = com.example.alerts.AlertSpeechFormatter.buildAlertPhrase(com.example.alerts.AlertSoundKind.ALERT_YELLOW, "м. Київ")
        val clear = com.example.alerts.AlertSpeechFormatter.buildAlertPhrase(com.example.alerts.AlertSoundKind.ALERT_CLEAR, "м. Київ")
        assertTrue(red.contains("Червона") && red.contains("місто Київ"))
        assertTrue(yellow.contains("Жовта") && yellow.contains("безпілотників"))
        assertTrue(clear.contains("Відбій") && clear.contains("місто Київ"))
    }
}

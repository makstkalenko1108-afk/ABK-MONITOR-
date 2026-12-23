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
}

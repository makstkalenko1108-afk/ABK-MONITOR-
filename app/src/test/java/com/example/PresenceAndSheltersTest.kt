package com.example

import com.example.data.firebase.CloudOperatorRepository
import com.example.data.geo.LatLon
import com.example.data.geo.NearbySheltersClient
import com.example.data.geo.OsmShelterPoint
import com.example.data.model.OperatorPresenceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PresenceAndSheltersTest {

    @Test
    fun `kyiv gis geojson parses point and polygon shelters with official attribution`() {
        val sampleGeoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "id": 101,
                  "geometry": { "type": "Point", "coordinates": [30.5234, 50.4501] },
                  "properties": {
                    "name": "Укриття Хрещатик, 22",
                    "address": "вул. Хрещатик, 22",
                    "district": "Шевченківський",
                    "type": "Найпростіше укриття",
                    "status": "Відчинено"
                  }
                },
                {
                  "type": "Feature",
                  "id": 102,
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[30.510, 50.440], [30.520, 50.440], [30.520, 50.450], [30.510, 50.450], [30.510, 50.440]]]
                  },
                  "properties": {
                    "adresa": "бул. Тараса Шевченка, 10",
                    "rayon": "Шевченківський"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = NearbySheltersClient.parseKyivGisGeoJson(
            rawJson = sampleGeoJson,
            center = LatLon(50.4501, 30.5234)
        )

        assertEquals(2, parsed.size)
        val first = parsed[0]
        assertEquals("kyiv_101", first.id)
        assertEquals(50.4501, first.coordinate.lat, 0.0001)
        assertEquals(30.5234, first.coordinate.lon, 0.0001)
        assertEquals("Укриття Хрещатик, 22", first.name)
        assertTrue(first.address.contains("Хрещатик"))
        assertTrue(first.notes.contains("Відчинено"))
        assertTrue(first.isOfficialSource)
        assertEquals("КМДА Open Data (CC-BY)", first.sourceAttribution)

        val second = parsed[1]
        assertEquals("kyiv_102", second.id)
        assertEquals(50.444, second.coordinate.lat, 0.002)
        assertEquals(30.514, second.coordinate.lon, 0.002)
        assertTrue(second.isOfficialSource)
    }

    @Test
    fun `irpin kml parses lon-lat placemark coordinates and strips html description`() {
        val sampleKml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <Placemark>
                  <name>вул. Соборна, 105</name>
                  <description><![CDATA[Підвальне приміщення<br/>Доступ: 24/7 &amp; безбар'єрний]]></description>
                  <Point>
                    <coordinates>30.2397,50.5218,0</coordinates>
                  </Point>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val parsed = NearbySheltersClient.parseIrpinKml(
            rawXml = sampleKml,
            center = LatLon(50.5200, 30.2400)
        )

        assertEquals(1, parsed.size)
        val shelter = parsed.single()
        assertEquals(50.5218, shelter.coordinate.lat, 0.0001)
        assertEquals(30.2397, shelter.coordinate.lon, 0.0001)
        assertEquals("вул. Соборна, 105", shelter.address)
        assertTrue(shelter.notes.contains("Доступ: 24/7 & безбар'єрний"))
        assertFalse(shelter.notes.contains("<br"))
        assertTrue(shelter.isOfficialSource)
        assertEquals("Ірпінська міська рада (imr.gov.ua)", shelter.sourceAttribution)
    }

    @Test
    fun `overpass parser handles nodes and ways and safely rejects non-json error pages`() {
        val htmlError = "<html><body>504 Gateway Time-out</body></html>"
        assertTrue(NearbySheltersClient.parseOverpassJson(htmlError, LatLon(50.45, 30.52)).isEmpty())

        val validJson = """
            {
              "elements": [
                {
                  "type": "node",
                  "id": 2001,
                  "lat": 50.454,
                  "lon": 30.521,
                  "tags": {
                    "amenity": "shelter",
                    "name:uk": "Сховище №1",
                    "addr:street": "Прорізна",
                    "addr:housenumber": "8",
                    "capacity": "120"
                  }
                },
                {
                  "type": "way",
                  "id": 2002,
                  "center": { "lat": 50.459, "lon": 30.518 },
                  "tags": {
                    "bunker_type": "bomb_shelter"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = NearbySheltersClient.parseOverpassJson(validJson, LatLon(50.45, 30.52))
        assertEquals(2, parsed.size)
        assertEquals("osm_node_2001", parsed[0].id)
        assertEquals("Сховище №1", parsed[0].name)
        assertEquals("Прорізна, 8", parsed[0].address)
        assertTrue(parsed[0].notes.contains("Місткість: 120"))
        assertFalse(parsed[0].isOfficialSource)
        assertEquals("osm_way_2002", parsed[1].id)
        assertEquals(50.459, parsed[1].coordinate.lat, 0.0001)
    }

    @Test
    fun `shelter deduplication prioritizes official kyiv or irpin points over duplicate osm within 25m`() {
        val center = LatLon(50.4501, 30.5234)
        val osmDup = OsmShelterPoint(
            id = "osm_dup",
            name = "OSM Shelter",
            categoryLabel = "Укриття (OSM)",
            coordinate = LatLon(50.45015, 30.52345), // ~6m away
            distanceKm = 0.01,
            isOfficialSource = false
        )
        val officialKyiv = OsmShelterPoint(
            id = "kyiv_official",
            name = "Офіційне укриття КМДА",
            categoryLabel = "Захисна споруда",
            coordinate = LatLon(50.4501, 30.5234),
            distanceKm = 0.0,
            isOfficialSource = true
        )
        val farOsm = OsmShelterPoint(
            id = "osm_far",
            name = "Дальнє укриття OSM",
            categoryLabel = "Укриття (OSM)",
            coordinate = LatLon(50.4550, 30.5290), // ~670m away
            distanceKm = 0.67,
            isOfficialSource = false
        )

        val deduped = NearbySheltersClient.deduplicateShelters(
            rawList = listOf(osmDup, officialKyiv, farOsm),
            center = center,
            maxResults = 50
        )

        assertEquals(2, deduped.size)
        assertEquals("kyiv_official", deduped[0].id)
        assertEquals("osm_far", deduped[1].id)
    }

    @Test
    fun `presence active threshold treats heartbeats within 45s as online and older as inactive`() {
        val nowMs = 1_750_000_000_000L
        val activeOp = OperatorPresenceInfo(
            uid = "u1",
            displayName = "Оператор-1",
            role = "OPERATOR",
            online = true,
            connectedAtMillis = nowMs - 120_000L,
            lastSeenMillis = nowMs - 18_000L
        )
        val boundaryOp = OperatorPresenceInfo(
            uid = "u2",
            displayName = "Оператор-2",
            role = "OPERATOR",
            online = true,
            connectedAtMillis = nowMs - 120_000L,
            lastSeenMillis = nowMs - CloudOperatorRepository.OFFLINE_THRESHOLD_MS
        )
        val staleOp = OperatorPresenceInfo(
            uid = "u3",
            displayName = "Оператор-3",
            role = "OPERATOR",
            online = true,
            connectedAtMillis = nowMs - 120_000L,
            lastSeenMillis = nowMs - 46_000L
        )
        val explicitOfflineOp = OperatorPresenceInfo(
            uid = "u4",
            displayName = "Оператор-4",
            role = "OPERATOR",
            online = false,
            connectedAtMillis = nowMs - 120_000L,
            lastSeenMillis = nowMs - 5_000L
        )

        assertTrue(CloudOperatorRepository.isPresenceActive(activeOp, nowMs))
        assertTrue(CloudOperatorRepository.isPresenceActive(boundaryOp, nowMs))
        assertFalse(CloudOperatorRepository.isPresenceActive(staleOp, nowMs))
        assertFalse(CloudOperatorRepository.isPresenceActive(explicitOfflineOp, nowMs))
    }
}

package com.example.data.geo

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class LatLon(
    val lat: Double,
    val lon: Double
)

enum class CityTier {
    CAPITAL,        // Kyiv
    METROPOLIS,     // 500k+ or major strategic hub
    REGIONAL_HUB,   // Oblast center / large city
    DISTRICT_TOWN   // Key raion / monitoring waypoint
}

data class OblastBoundary(
    val id: String,
    val nameRu: String,
    val nameUk: String,
    val shortCode: String,
    val capitalName: String,
    val center: LatLon,
    val polygon: List<LatLon>,
    val aliases: List<String>
)

data class CityBoundary(
    val id: String,
    val nameRu: String,
    val nameUk: String,
    val oblastId: String,
    val center: LatLon,
    val radiusKm: Double,
    val tier: CityTier,
    val boundaryPolygon: List<LatLon>,
    val aliases: List<String>
)

data class RiverPath(
    val name: String,
    val points: List<LatLon>
)

object GeoMath {
    private const val EARTH_RADIUS_KM = 6371.0

    fun distanceKm(a: LatLon, b: LatLon): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_KM * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Returns bearing in degrees (0 = North, 90 = East, 180 = South, 270 = West). */
    fun bearingDegrees(from: LatLon, to: LatLon): Float {
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLon = Math.toRadians(to.lon - from.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        return ((brng + 360.0) % 360.0).toFloat()
    }

    /** Project LatLon into normalized Mercator [0..1] space inside Ukraine viewport bounds. */
    fun projectNormalized(lat: Double, lon: Double): Pair<Float, Float> {
        val minLon = 21.6
        val maxLon = 40.7
        val minLat = 44.1
        val maxLat = 52.65

        val x = ((lon - minLon) / (maxLon - minLon)).toFloat()
        val mercY = ln(tan(PI / 4.0 + Math.toRadians(lat) / 2.0))
        val mercMin = ln(tan(PI / 4.0 + Math.toRadians(minLat) / 2.0))
        val mercMax = ln(tan(PI / 4.0 + Math.toRadians(maxLat) / 2.0))
        val y = (1.0 - (mercY - mercMin) / (mercMax - mercMin)).toFloat()
        return x to y
    }

    /** Ray-casting point-in-polygon check for tap hit-testing on oblasts and cities. */
    fun containsPoint(polygon: List<LatLon>, point: LatLon): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val pi = polygon[i]
            val pj = polygon[j]
            val intersect = ((pi.lat > point.lat) != (pj.lat > point.lat)) &&
                (point.lon < (pj.lon - pi.lon) * (point.lat - pi.lat) / ((pj.lat - pi.lat) + 1e-12) + pi.lon)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /** Generates an irregular realistic urban perimeter polygon around a city center. */
    fun generateUrbanPerimeter(
        center: LatLon,
        radiusKm: Double,
        seedHash: Int,
        vertices: Int = 14
    ): List<LatLon> {
        val kmPerLat = 111.0
        val kmPerLon = 111.0 * cos(Math.toRadians(center.lat)).coerceAtLeast(0.4)
        return (0 until vertices).map { idx ->
            val angle = (2.0 * PI * idx) / vertices
            // Deterministic harmonic irregularity so every city has an authentic urban contour
            val harmonic = 1.0 +
                0.18 * sin(angle * 2.0 + (seedHash % 7)) +
                0.11 * cos(angle * 3.0 + (seedHash % 11)) +
                0.07 * sin(angle * 5.0 + (seedHash % 5))
            val rKm = radiusKm * harmonic
            val dLat = (rKm * cos(angle)) / kmPerLat
            val dLon = (rKm * sin(angle)) / kmPerLon
            LatLon(center.lat + dLat, center.lon + dLon)
        }
    }
}

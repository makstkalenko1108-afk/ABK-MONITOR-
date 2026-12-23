package com.example.data.geo

import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Loads exact official post-2020 Ukraine administrative boundaries bundled offline in resources:
 * - `/ukraine_oblasts.tsv`: 26 regions (24 oblasts + Crimea/Sevastopol + exact Kyiv City enclave)
 * - `/ukraine_raions.tsv`: all 136 official post-2020 raions (topology-preserved, zero gaps/slivers)
 *
 * Source: OPORA / CVK post-2020 administrative reform GeoJSON, simplified with arc-consistent
 * Douglas-Peucker so adjacent polygons share identical boundary vertices.
 */
object BundledGeoBoundaries {

    val oblastRingsById: Map<String, List<List<LatLon>>> by lazy {
        loadTsv("/ukraine_oblasts.tsv")
    }

    val raionRingsById: Map<String, List<List<LatLon>>> by lazy {
        loadTsv("/ukraine_raions.tsv")
    }

    fun oblastRings(id: String): List<List<LatLon>>? = oblastRingsById[id]?.takeIf { it.isNotEmpty() }

    fun oblastPrimaryPolygon(id: String): List<LatLon>? = oblastRings(id)?.firstOrNull()

    fun raionRings(id: String): List<List<LatLon>>? = raionRingsById[id]?.takeIf { it.isNotEmpty() }

    fun raionPrimaryPolygon(id: String): List<LatLon>? = raionRings(id)?.firstOrNull()

    private fun loadTsv(resourcePath: String): Map<String, List<List<LatLon>>> {
        val stream = BundledGeoBoundaries::class.java.getResourceAsStream(resourcePath)
            ?: return emptyMap()
        val result = LinkedHashMap<String, MutableList<List<LatLon>>>()
        stream.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).useLines { lines ->
                for (rawLine in lines) {
                    val line = rawLine.trim()
                    if (line.isEmpty()) continue
                    val tabIdx = line.indexOf('\t')
                    if (tabIdx <= 0 || tabIdx >= line.lastIndex) continue
                    val id = line.substring(0, tabIdx)
                    val coordsPart = line.substring(tabIdx + 1)
                    val pts = parsePointList(coordsPart)
                    if (pts.size >= 3) {
                        result.getOrPut(id) { mutableListOf() }.add(pts)
                    }
                }
            }
        }
        return result
    }

    private fun parsePointList(encoded: String): List<LatLon> {
        val out = ArrayList<LatLon>(128)
        var start = 0
        val len = encoded.length
        while (start < len) {
            val semi = encoded.indexOf(';', start).let { if (it < 0) len else it }
            val comma = encoded.indexOf(',', start)
            if (comma in (start + 1) until semi) {
                val lat = encoded.substring(start, comma).toDoubleOrNull()
                val lon = encoded.substring(comma + 1, semi).toDoubleOrNull()
                if (lat != null && lon != null) {
                    out.add(LatLon(lat, lon))
                }
            }
            start = semi + 1
        }
        return out
    }
}

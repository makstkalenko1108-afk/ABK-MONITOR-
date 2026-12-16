package com.example.data.geo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class OsmShelterPoint(
    val id: String,
    val name: String,
    val categoryLabel: String,
    val coordinate: LatLon,
    val distanceKm: Double
)

object NearbySheltersClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchNearbyShelters(
        center: LatLon,
        radiusMeters: Int = 3500
    ): Result<List<OsmShelterPoint>> = withContext(Dispatchers.IO) {
        runCatching {
            val r = radiusMeters.coerceIn(500, 10_000)
            val query = """
                [out:json][timeout:8];
                (
                  node["amenity"="shelter"](around:$r,${center.lat},${center.lon});
                  node["bunker_type"](around:$r,${center.lat},${center.lon});
                  node["emergency"="assembly_point"](around:$r,${center.lat},${center.lon});
                  way["amenity"="shelter"](around:$r,${center.lat},${center.lon});
                );
                out center 25;
            """.trimIndent()
            val body = FormBody.Builder().add("data", query).build()
            val req = Request.Builder()
                .url("https://overpass-api.de/api/interpreter")
                .header("User-Agent", "ABKMonitorAndroid/1.0")
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Сервер OpenStreetMap тимчасово недоступний (HTTP ${resp.code})")
                }
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@runCatching emptyList()
                val elements = JSONObject(raw).optJSONArray("elements") ?: return@runCatching emptyList()
                val out = mutableListOf<OsmShelterPoint>()
                for (i in 0 until elements.length()) {
                    val el = elements.optJSONObject(i) ?: continue
                    val centerObj = el.optJSONObject("center")
                    val lat = el.optDouble("lat").takeIf { !it.isNaN() }
                        ?: centerObj?.optDouble("lat")?.takeIf { !it.isNaN() }
                        ?: continue
                    val lon = el.optDouble("lon").takeIf { !it.isNaN() }
                        ?: centerObj?.optDouble("lon")?.takeIf { !it.isNaN() }
                        ?: continue
                    val tags = el.optJSONObject("tags")
                    val name = tags?.optString("name:uk")
                        ?.takeIf { it.isNotBlank() }
                        ?: tags?.optString("name")?.takeIf { it.isNotBlank() }
                        ?: "Укриття / Пункт безпеки"
                    val category = when {
                        tags?.optString("bunker_type").orEmpty().isNotBlank() -> "Сховище / Бункер"
                        tags?.optString("emergency") == "assembly_point" -> "Пункт збору"
                        else -> "Укриття (OSM)"
                    }
                    val coord = LatLon(lat, lon)
                    out.add(
                        OsmShelterPoint(
                            id = el.optLong("id").toString(),
                            name = name,
                            categoryLabel = category,
                            coordinate = coord,
                            distanceKm = GeoMath.distanceKm(center, coord)
                        )
                    )
                }
                out.sortedBy { it.distanceKm }.take(20)
            }
        }
    }
}

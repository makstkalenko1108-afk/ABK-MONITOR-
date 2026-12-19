package com.example.data.geo

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

enum class TileStyle {
    DARK,
    LIGHT,
    SATELLITE
}

data class CachedOsmTile(
    val bitmap: ImageBitmap,
    val fromRawOsm: Boolean,
    val style: TileStyle = TileStyle.DARK
)

data class OsmTileRenderMatch(
    val tile: CachedOsmTile,
    val srcOffset: IntOffset,
    val srcSize: IntSize
)

private data class TileKey(
    val style: TileStyle,
    val z: Int,
    val x: Int,
    val y: Int
)

/**
 * Asynchronous Web Mercator (EPSG:3857) tile loader supporting:
 * - Dark Matter @2x (crisp night tactical map)
 * - OpenStreetMap Carto daylight map (streets & building numbers)
 * - Esri World Imagery satellite layer
 *
 * Uses a 256-tile RAM LRU cache, persistent disk cache for offline/poor internet,
 * and ancestor-tile crop fallback up to over-zoom level 20 so zooming never flickers.
 */
class OsmTileEngine private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val diskDir = File(appContext.cacheDir, "osm_tiles").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val netSemaphore = Semaphore(permits = 5)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()

    private val ramCache = LruCache<TileKey, CachedOsmTile>(256)
    private val inFlight = ConcurrentHashMap.newKeySet<TileKey>()
    private val failedUntil = ConcurrentHashMap<TileKey, Long>()

    private val _tileVersion = MutableStateFlow(0)
    val tileVersion: StateFlow<Int> = _tileVersion.asStateFlow()

    @Volatile
    private var lastPruneTimeMillis = 0L

    fun getTileOrAncestor(isLight: Boolean, z: Int, x: Int, y: Int): OsmTileRenderMatch? {
        return getTileOrAncestor(
            style = if (isLight) TileStyle.LIGHT else TileStyle.DARK,
            z = z,
            x = x,
            y = y
        )
    }

    fun getTileOrAncestor(
        style: TileStyle,
        z: Int,
        x: Int,
        y: Int,
        economyMode: Boolean = false
    ): OsmTileRenderMatch? {
        val nativeMax = maxNativeZoomFor(style)
        val clampedZ = z.coerceIn(0, nativeMax)
        val reqX: Int
        val reqY: Int
        if (z > nativeMax) {
            val shift = z - nativeMax
            reqX = x shr shift
            reqY = y shr shift
        } else {
            reqX = x
            reqY = y
        }

        val exactKey = TileKey(style, clampedZ, reqX, reqY)
        val exact = ramCache.get(exactKey)
        if (exact != null) {
            if (z <= nativeMax) {
                return OsmTileRenderMatch(
                    tile = exact,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(exact.bitmap.width, exact.bitmap.height)
                )
            }
            return cropFromAncestor(exact, z - nativeMax, x, y)
        }

        // Request exact native tile asynchronously (disk cache first, then network unless blocked)
        requestTileAsync(exactKey, economyMode = economyMode)

        // Check up to 6 ancestor zoom levels in RAM so zooming stays continuous and flicker-free
        var pz = z - 1
        var px = x shr 1
        var py = y shr 1
        var shift = 1
        while (pz >= 4 && shift <= 6) {
            if (pz <= nativeMax) {
                val parentKey = TileKey(style, pz, px, py)
                val parent = ramCache.get(parentKey)
                if (parent != null) {
                    return cropFromAncestor(parent, shift, x, y)
                }
            }
            pz--
            px = px shr 1
            py = py shr 1
            shift++
        }
        return null
    }

    private fun cropFromAncestor(
        parent: CachedOsmTile,
        shift: Int,
        targetX: Int,
        targetY: Int
    ): OsmTileRenderMatch {
        val scale = 1 shl shift
        val w = parent.bitmap.width
        val h = parent.bitmap.height
        val subW = (w / scale).coerceAtLeast(1)
        val subH = (h / scale).coerceAtLeast(1)
        val mask = scale - 1
        val subX = ((targetX and mask) * subW).coerceIn(0, (w - subW).coerceAtLeast(0))
        val subY = ((targetY and mask) * subH).coerceIn(0, (h - subH).coerceAtLeast(0))
        return OsmTileRenderMatch(
            tile = parent,
            srcOffset = IntOffset(subX, subY),
            srcSize = IntSize(subW, subH)
        )
    }

    private fun requestTileAsync(key: TileKey, economyMode: Boolean) {
        val retryAfter = failedUntil[key] ?: 0L
        if (System.currentTimeMillis() < retryAfter) return
        if (!inFlight.add(key)) return

        scope.launch {
            try {
                // 1. Always check persistent disk cache first (offline support)
                val diskHit = readFromDisk(key)
                if (diskHit != null) {
                    ramCache.put(key, diskHit)
                    _tileVersion.value = _tileVersion.value + 1
                    return@launch
                }

                // 2. Skip network download when economyMode throttles deep detail > z=14
                if (economyMode && key.z > 14) return@launch

                // 3. Fetch over HTTPS under concurrency semaphore
                val fetched = netSemaphore.withPermit {
                    fetchTileFromNetwork(key)
                }
                if (fetched != null) {
                    ramCache.put(key, fetched)
                    _tileVersion.value = _tileVersion.value + 1
                    maybePruneDiskCache()
                } else {
                    failedUntil[key] = System.currentTimeMillis() + 25_000L
                }
            } finally {
                inFlight.remove(key)
            }
        }
    }

    private fun diskFile(key: TileKey, variant: String): File {
        val theme = when (key.style) {
            TileStyle.DARK -> "dark"
            TileStyle.LIGHT -> "light"
            TileStyle.SATELLITE -> "sat"
        }
        return File(diskDir, "${theme}_${variant}_${key.z}_${key.x}_${key.y}.png")
    }

    private fun readFromDisk(key: TileKey): CachedOsmTile? {
        val variants = when (key.style) {
            TileStyle.DARK -> listOf("carto_v2" to false, "osm_std_v2" to true)
            TileStyle.LIGHT -> listOf("osm_std_v2" to true, "carto_v2" to false)
            TileStyle.SATELLITE -> listOf("esri_v1" to false)
        }
        for ((variant, isRawOsm) in variants) {
            val file = diskFile(key, variant)
            if (file.exists() && file.length() > 128L) {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) {
                    return CachedOsmTile(
                        bitmap = bmp.asImageBitmap(),
                        fromRawOsm = isRawOsm,
                        style = key.style
                    )
                }
            }
        }
        return null
    }

    private fun fetchTileFromNetwork(key: TileKey): CachedOsmTile? {
        val sub = when ((key.x + key.y) and 3) {
            0 -> "a"
            1 -> "b"
            2 -> "c"
            else -> "d"
        }
        return when (key.style) {
            TileStyle.SATELLITE -> {
                val esriUrl =
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/${key.z}/${key.y}/${key.x}"
                downloadAndDecode(esriUrl, key, variant = "esri_v1", isRawOsm = false)
            }
            TileStyle.LIGHT -> {
                val osmUrl = "https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png"
                downloadAndDecode(osmUrl, key, variant = "osm_std_v2", isRawOsm = true)?.let { return it }
                val voyagerFallback =
                    "https://$sub.basemaps.cartocdn.com/rastertiles/voyager/${key.z}/${key.x}/${key.y}@2x.png"
                downloadAndDecode(voyagerFallback, key, variant = "carto_v2", isRawOsm = false)
            }
            TileStyle.DARK -> {
                val darkUrl = "https://$sub.basemaps.cartocdn.com/dark_all/${key.z}/${key.x}/${key.y}@2x.png"
                downloadAndDecode(darkUrl, key, variant = "carto_v2", isRawOsm = false)?.let { return it }
                val osmUrl = "https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png"
                downloadAndDecode(osmUrl, key, variant = "osm_std_v2", isRawOsm = true)
            }
        }
    }

    private fun downloadAndDecode(
        url: String,
        key: TileKey,
        variant: String,
        isRawOsm: Boolean
    ): CachedOsmTile? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "ABK-Monitor-Radar/3.0 (Android; WebMercator)")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.size < 128) return@use null
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                runCatching { diskFile(key, variant).writeBytes(bytes) }
                CachedOsmTile(
                    bitmap = bmp.asImageBitmap(),
                    fromRawOsm = isRawOsm,
                    style = key.style
                )
            }
        }.getOrNull()
    }

    private fun maybePruneDiskCache() {
        val now = System.currentTimeMillis()
        if (now - lastPruneTimeMillis < 120_000L) return
        lastPruneTimeMillis = now
        val files = diskDir.listFiles() ?: return
        if (files.size <= 2200) return
        files.sortedBy { it.lastModified() }
            .take(files.size - 1600)
            .forEach { runCatching { it.delete() } }
    }

    fun clearMemoryCache() {
        ramCache.evictAll()
        failedUntil.clear()
    }

    fun diskCacheSizeBytes(): Long {
        return diskDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    companion object {
        const val MIN_TILE_ZOOM = 5
        const val MAX_RENDER_ZOOM = 20

        @Volatile
        private var INSTANCE: OsmTileEngine? = null

        fun getInstance(context: Context): OsmTileEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: OsmTileEngine(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun maxNativeZoomFor(style: TileStyle): Int = when (style) {
            TileStyle.DARK -> 19
            TileStyle.LIGHT -> 19
            TileStyle.SATELLITE -> 18
        }

        /** Double-precision Web Mercator tile X coordinate (fractional). */
        fun lonToExactTileX(lon: Double, zoom: Int): Double {
            val n = 2.0.pow(zoom.toDouble())
            return ((lon + 180.0) / 360.0) * n
        }

        /** Double-precision Web Mercator tile Y coordinate (fractional). */
        fun latToExactTileY(lat: Double, zoom: Int): Double {
            val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
            val rad = Math.toRadians(clampedLat)
            val n = 2.0.pow(zoom.toDouble())
            return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n
        }

        fun lonToTileX(lon: Double, zoom: Int): Int {
            val n = 1 shl zoom
            return floor(lonToExactTileX(lon, zoom)).toInt().coerceIn(0, n - 1)
        }

        fun latToTileY(lat: Double, zoom: Int): Int {
            val n = 1 shl zoom
            return floor(latToExactTileY(lat, zoom)).toInt().coerceIn(0, n - 1)
        }

        fun tileXToLon(x: Int, zoom: Int): Double {
            val n = (1 shl zoom).toDouble()
            return (x.toDouble() / n) * 360.0 - 180.0
        }

        fun tileYToLat(y: Int, zoom: Int): Double {
            val n = (1 shl zoom).toDouble()
            val mercN = PI - 2.0 * PI * y.toDouble() / n
            return Math.toDegrees(atan(sinh(mercN)))
        }
    }
}

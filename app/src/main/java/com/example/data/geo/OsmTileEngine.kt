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
import kotlin.math.sinh
import kotlin.math.tan

data class CachedOsmTile(
    val bitmap: ImageBitmap,
    val fromRawOsm: Boolean
)

data class OsmTileRenderMatch(
    val tile: CachedOsmTile,
    val srcOffset: IntOffset,
    val srcSize: IntSize
)

private data class TileKey(
    val isLight: Boolean,
    val z: Int,
    val x: Int,
    val y: Int
)

/**
 * Asynchronous OpenStreetMap / CartoDB Dark Matter Web Mercator (EPSG:3857) tile loader
 * with RAM LruCache, persistent disk cache, and ancestor-tile crop fallback during zooms.
 */
class OsmTileEngine private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val diskDir = File(appContext.cacheDir, "osm_tiles").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val netSemaphore = Semaphore(permits = 4)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()

    private val ramCache = LruCache<TileKey, CachedOsmTile>(192)
    private val inFlight = ConcurrentHashMap.newKeySet<TileKey>()
    private val failedUntil = ConcurrentHashMap<TileKey, Long>()

    private val _tileVersion = MutableStateFlow(0)
    val tileVersion: StateFlow<Int> = _tileVersion.asStateFlow()

    @Volatile
    private var lastPruneTimeMillis = 0L

    fun getTileOrAncestor(isLight: Boolean, z: Int, x: Int, y: Int): OsmTileRenderMatch? {
        val key = TileKey(isLight, z, x, y)
        ramCache.get(key)?.let { cached ->
            return OsmTileRenderMatch(
                tile = cached,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(cached.bitmap.width, cached.bitmap.height)
            )
        }

        // Kick off async disk read or network download for exact tile
        requestTileAsync(key)

        // Check up to 4 ancestor zoom levels in RAM so zooming never exposes blank grid squares
        var pz = z - 1
        var px = x shr 1
        var py = y shr 1
        var scale = 2
        while (pz >= 5 && scale <= 16) {
            val parentKey = TileKey(isLight, pz, px, py)
            val parent = ramCache.get(parentKey)
            if (parent != null) {
                val w = parent.bitmap.width
                val h = parent.bitmap.height
                val subW = (w / scale).coerceAtLeast(1)
                val subH = (h / scale).coerceAtLeast(1)
                val mask = scale - 1
                val subX = ((x and mask) * subW).coerceIn(0, (w - subW).coerceAtLeast(0))
                val subY = ((y and mask) * subH).coerceIn(0, (h - subH).coerceAtLeast(0))
                return OsmTileRenderMatch(
                    tile = parent,
                    srcOffset = IntOffset(subX, subY),
                    srcSize = IntSize(subW, subH)
                )
            }
            pz--
            px = px shr 1
            py = py shr 1
            scale = scale shl 1
        }
        return null
    }

    private fun requestTileAsync(key: TileKey) {
        val retryAfter = failedUntil[key] ?: 0L
        if (System.currentTimeMillis() < retryAfter) return
        if (!inFlight.add(key)) return

        scope.launch {
            try {
                // 1. Check disk cache first (supports standard OSM Carto or CartoDB)
                val diskHit = readFromDisk(key)
                if (diskHit != null) {
                    ramCache.put(key, diskHit)
                    _tileVersion.value = _tileVersion.value + 1
                    return@launch
                }

                // 2. Fetch over HTTPS under concurrency semaphore
                val fetched = netSemaphore.withPermit {
                    fetchTileFromNetwork(key)
                }
                if (fetched != null) {
                    ramCache.put(key, fetched)
                    _tileVersion.value = _tileVersion.value + 1
                    maybePruneDiskCache()
                } else {
                    failedUntil[key] = System.currentTimeMillis() + 30_000L
                }
            } finally {
                inFlight.remove(key)
            }
        }
    }

    private fun diskFile(key: TileKey, isRawOsm: Boolean): File {
        val theme = if (key.isLight) "light" else "dark"
        val src = if (isRawOsm) "osm_std_v2" else "carto_v2"
        return File(diskDir, "${theme}_${src}_${key.z}_${key.x}_${key.y}.png")
    }

    private fun readFromDisk(key: TileKey): CachedOsmTile? {
        if (key.isLight) {
            val osmFile = diskFile(key, isRawOsm = true)
            if (osmFile.exists() && osmFile.length() > 128L) {
                val bmp = BitmapFactory.decodeFile(osmFile.absolutePath)
                if (bmp != null) return CachedOsmTile(bmp.asImageBitmap(), fromRawOsm = true)
            }
            val cartoFile = diskFile(key, isRawOsm = false)
            if (cartoFile.exists() && cartoFile.length() > 128L) {
                val bmp = BitmapFactory.decodeFile(cartoFile.absolutePath)
                if (bmp != null) return CachedOsmTile(bmp.asImageBitmap(), fromRawOsm = false)
            }
        } else {
            val cartoFile = diskFile(key, isRawOsm = false)
            if (cartoFile.exists() && cartoFile.length() > 128L) {
                val bmp = BitmapFactory.decodeFile(cartoFile.absolutePath)
                if (bmp != null) return CachedOsmTile(bmp.asImageBitmap(), fromRawOsm = false)
            }
            val osmFile = diskFile(key, isRawOsm = true)
            if (osmFile.exists() && osmFile.length() > 128L) {
                val bmp = BitmapFactory.decodeFile(osmFile.absolutePath)
                if (bmp != null) return CachedOsmTile(bmp.asImageBitmap(), fromRawOsm = true)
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
        if (key.isLight) {
            // Standard OpenStreetMap Carto (osm-carto) full-color daylight layer
            val osmUrl = "https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png"
            downloadAndDecode(osmUrl, key, isRawOsm = true)?.let { return it }
            val voyagerFallback =
                "https://$sub.basemaps.cartocdn.com/rastertiles/voyager/${key.z}/${key.x}/${key.y}@2x.png"
            return downloadAndDecode(voyagerFallback, key, isRawOsm = false)
        } else {
            val darkUrl = "https://$sub.basemaps.cartocdn.com/dark_all/${key.z}/${key.x}/${key.y}@2x.png"
            downloadAndDecode(darkUrl, key, isRawOsm = false)?.let { return it }
            val osmUrl = "https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png"
            return downloadAndDecode(osmUrl, key, isRawOsm = true)
        }
    }

    private fun downloadAndDecode(url: String, key: TileKey, isRawOsm: Boolean): CachedOsmTile? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "ABK-Monitor-Radar/2.0 (Android; OpenStreetMap-Carto)")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.size < 128) return@use null
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                runCatching { diskFile(key, isRawOsm).writeBytes(bytes) }
                CachedOsmTile(bmp.asImageBitmap(), fromRawOsm = isRawOsm)
            }
        }.getOrNull()
    }

    private fun maybePruneDiskCache() {
        val now = System.currentTimeMillis()
        if (now - lastPruneTimeMillis < 120_000L) return
        lastPruneTimeMillis = now
        val files = diskDir.listFiles() ?: return
        if (files.size <= 1400) return
        files.sortedBy { it.lastModified() }
            .take(files.size - 1000)
            .forEach { runCatching { it.delete() } }
    }

    companion object {
        @Volatile
        private var INSTANCE: OsmTileEngine? = null

        fun getInstance(context: Context): OsmTileEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: OsmTileEngine(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun lonToTileX(lon: Double, zoom: Int): Int {
            val n = 1 shl zoom
            return floor(((lon + 180.0) / 360.0) * n).toInt().coerceIn(0, n - 1)
        }

        fun latToTileY(lat: Double, zoom: Int): Int {
            val clampedLat = lat.coerceIn(-85.0511, 85.0511)
            val rad = Math.toRadians(clampedLat)
            val n = 1 shl zoom
            val y = (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n
            return floor(y).toInt().coerceIn(0, n - 1)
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

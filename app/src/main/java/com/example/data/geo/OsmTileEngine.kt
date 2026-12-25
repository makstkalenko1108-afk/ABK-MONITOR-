package com.example.data.geo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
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
    BUILDINGS_LIGHT,
    BUILDINGS_DARK,
    SATELLITE,
    DARK_SATELLITE,
    MAPTILER_DARK,
    MAPTILER_LIGHT
}

enum class MapTilerStatus {
    IDLE,
    ACTIVE,
    ERROR_FALLBACK
}

data class CachedOsmTile(
    val bitmap: ImageBitmap,
    val fromRawOsm: Boolean,
    val style: TileStyle = TileStyle.DARK,
    val isMapTiler: Boolean = false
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
    private val netSemaphore = Semaphore(permits = 12)
    private val httpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 12
            }
        )
        .connectionPool(okhttp3.ConnectionPool(16, 4, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(3500, TimeUnit.MILLISECONDS)
        .readTimeout(4500, TimeUnit.MILLISECONDS)
        .build()

    // RGB_565 tiles use half the RAM, so 420 tiles stay warm with lower memory pressure
    private val ramCache = LruCache<TileKey, CachedOsmTile>(420)
    private val inFlight = ConcurrentHashMap.newKeySet<TileKey>()
    private val failedUntil = ConcurrentHashMap<TileKey, Long>()
    private val mirrorBlockedUntil = ConcurrentHashMap<String, Long>()
    private val notifyScheduled = AtomicBoolean(false)

    private data class ActiveTileViewport(
        val style: TileStyle,
        val z: Int,
        val minX: Int,
        val maxX: Int,
        val minY: Int,
        val maxY: Int
    )

    @Volatile
    private var activeViewport: ActiveTileViewport? = null

    private val _tileVersion = MutableStateFlow(0)
    val tileVersion: StateFlow<Int> = _tileVersion.asStateFlow()

    private val _mapTilerStatus = MutableStateFlow(MapTilerStatus.IDLE)
    val mapTilerStatus: StateFlow<MapTilerStatus> = _mapTilerStatus.asStateFlow()

    @Volatile
    private var mapTilerApiKey: String = ""

    @Volatile
    private var lastPruneTimeMillis = 0L

    private fun notifyTileReady() {
        if (notifyScheduled.compareAndSet(false, true)) {
            scope.launch {
                delay(55L)
                notifyScheduled.set(false)
                _tileVersion.value = _tileVersion.value + 1
            }
        }
    }

    fun updateViewport(style: TileStyle, z: Int, minX: Int, maxX: Int, minY: Int, maxY: Int) {
        val prev = activeViewport
        if (prev != null &&
            prev.style == style &&
            prev.z == z &&
            prev.minX == minX &&
            prev.maxX == maxX &&
            prev.minY == minY &&
            prev.maxY == maxY
        ) {
            return
        }
        activeViewport = ActiveTileViewport(style, z, minX, maxX, minY, maxY)
    }

    /**
     * Warms Ukraine overview tiles (z=6 and z=7) immediately on launch/style switch
     * so the map appears fast and zooming never hits empty backdrop squares.
     */
    fun prefetchUkraineOverview(style: TileStyle, economyMode: Boolean = false) {
        val zooms = if (economyMode) listOf(6) else listOf(6, 7)
        for (z in zooms) {
            val minX = lonToTileX(22.0, z)
            val maxX = lonToTileX(40.3, z)
            val minY = latToTileY(52.4, z)
            val maxY = latToTileY(44.3, z)
            for (x in minX..maxX) {
                for (y in minY..maxY) {
                    val key = TileKey(style, z, x, y)
                    if (ramCache.get(key) == null) {
                        requestTileAsync(key, economyMode = economyMode, isOverviewPrefetch = true)
                    }
                }
            }
        }
    }

    fun setMapTilerApiKey(apiKey: String) {
        val clean = apiKey.trim()
        if (clean != mapTilerApiKey) {
            mapTilerApiKey = clean
            failedUntil.clear()
            _mapTilerStatus.value = if (clean.isEmpty()) MapTilerStatus.IDLE else MapTilerStatus.ACTIVE
            _tileVersion.value = _tileVersion.value + 1
        }
    }

    fun hasMapTilerKey(): Boolean = mapTilerApiKey.isNotEmpty()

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

    private fun isKeyRelevantToViewport(key: TileKey, isOverviewPrefetch: Boolean): Boolean {
        if (isOverviewPrefetch || key.z <= 7) return true
        val vp = activeViewport ?: return true
        if (vp.style != key.style) return false
        if (kotlin.math.abs(vp.z - key.z) > 1) return false
        if (vp.z == key.z) {
            return key.x in (vp.minX - 1)..(vp.maxX + 1) && key.y in (vp.minY - 1)..(vp.maxY + 1)
        }
        return true
    }

    private fun requestTileAsync(
        key: TileKey,
        economyMode: Boolean,
        isOverviewPrefetch: Boolean = false
    ) {
        val retryAfter = failedUntil[key] ?: 0L
        if (System.currentTimeMillis() < retryAfter) return
        if (!inFlight.add(key)) return

        scope.launch {
            try {
                // 1. Always check persistent disk cache first (offline support)
                val diskHit = readFromDisk(key)
                if (diskHit != null) {
                    ramCache.put(key, diskHit)
                    notifyTileReady()
                    return@launch
                }

                // 2. Skip network download when economyMode throttles deep detail > z=14
                if (economyMode && key.z > 14) return@launch

                // 3. Drop stale off-screen / old-zoom requests immediately before waiting on network
                if (!isKeyRelevantToViewport(key, isOverviewPrefetch)) return@launch

                // 4. Fetch over HTTPS under concurrency semaphore
                val fetched = netSemaphore.withPermit {
                    if (!isKeyRelevantToViewport(key, isOverviewPrefetch)) return@withPermit null
                    fetchTileFromNetwork(key)
                }
                if (fetched != null) {
                    // Already inserted into ramCache & notified inside downloadAndDecode
                    maybePruneDiskCache()
                } else if (isKeyRelevantToViewport(key, isOverviewPrefetch)) {
                    failedUntil[key] = System.currentTimeMillis() + 6_000L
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
            TileStyle.BUILDINGS_LIGHT, TileStyle.BUILDINGS_DARK -> "bld"
            TileStyle.SATELLITE, TileStyle.DARK_SATELLITE -> "sat"
            TileStyle.MAPTILER_DARK -> "mt_dark"
            TileStyle.MAPTILER_LIGHT -> "mt_light"
        }
        return File(diskDir, "${theme}_${variant}_${key.z}_${key.x}_${key.y}.png")
    }

    private fun readFromDisk(key: TileKey): CachedOsmTile? {
        val variants = when (key.style) {
            TileStyle.DARK -> listOf("carto_v2" to false, "osm_std_v2" to true)
            TileStyle.LIGHT -> listOf("osm_bld_v3" to true, "osm_std_v2" to true, "carto_v2" to false)
            TileStyle.BUILDINGS_LIGHT, TileStyle.BUILDINGS_DARK -> listOf("osm_bld_v3" to true, "osm_std_v2" to true)
            TileStyle.SATELLITE, TileStyle.DARK_SATELLITE -> listOf("esri_v1" to false)
            TileStyle.MAPTILER_DARK -> listOf("maptiler_v1" to false, "carto_v2" to false)
            TileStyle.MAPTILER_LIGHT -> listOf("maptiler_v1" to false, "osm_bld_v3" to true, "osm_std_v2" to true)
        }
        for ((variant, isRawOsm) in variants) {
            val file = diskFile(key, variant)
            if (file.exists() && file.length() > 128L) {
                val bmp = decodeTileBitmapFast { opts -> BitmapFactory.decodeFile(file.absolutePath, opts) }
                if (bmp != null) {
                    val usedMt = variant == "maptiler_v1"
                    return CachedOsmTile(
                        bitmap = bmp.asImageBitmap(),
                        fromRawOsm = isRawOsm,
                        style = key.style,
                        isMapTiler = usedMt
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
            TileStyle.MAPTILER_DARK, TileStyle.MAPTILER_LIGHT -> {
                val isLightMt = key.style == TileStyle.MAPTILER_LIGHT
                val mtUrl = buildMapTilerTileUrl(
                    apiKey = mapTilerApiKey,
                    isLight = isLightMt,
                    z = key.z,
                    x = key.x,
                    y = key.y
                )
                if (mtUrl != null) {
                    val mtTile = downloadAndDecode(mtUrl, key, variant = "maptiler_v1", isRawOsm = false, isMapTiler = true)
                    if (mtTile != null) {
                        _mapTilerStatus.value = MapTilerStatus.ACTIVE
                        return mtTile
                    }
                    // Key invalid, quota exceeded, or network error -> smooth fallback
                    _mapTilerStatus.value = MapTilerStatus.ERROR_FALLBACK
                }
                val fallbackUrl = if (isLightMt) {
                    "https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png"
                } else {
                    "https://$sub.basemaps.cartocdn.com/dark_all/${key.z}/${key.x}/${key.y}@2x.png"
                }
                downloadAndDecode(
                    url = fallbackUrl,
                    key = key,
                    variant = if (isLightMt) "osm_std_v2" else "carto_v2",
                    isRawOsm = isLightMt,
                    isMapTiler = false
                )
            }
            TileStyle.SATELLITE, TileStyle.DARK_SATELLITE -> {
                val esriUrl =
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/${key.z}/${key.y}/${key.x}"
                downloadAndDecode(esriUrl, key, variant = "esri_v1", isRawOsm = false)
            }
            TileStyle.BUILDINGS_LIGHT, TileStyle.BUILDINGS_DARK, TileStyle.LIGHT -> {
                val urls = buildBuildingTileUrls(key.z, key.x, key.y)
                val now = System.currentTimeMillis()
                // Try healthy mirrors first; keep blocked mirrors as last-resort fallback
                val ordered = urls.sortedBy { url ->
                    val blockedUntil = mirrorBlockedUntil[hostOf(url)] ?: 0L
                    if (now < blockedUntil) 1 else 0
                }
                for ((idx, url) in ordered.withIndex()) {
                    val isVoyagerFallback = url.contains("cartocdn.com")
                    val variant = if (isVoyagerFallback) "voyager_v3" else "osm_bld_v3"
                    val tile = downloadAndDecode(url, key, variant = variant, isRawOsm = !isVoyagerFallback)
                    if (tile != null) return tile
                    if (idx == ordered.lastIndex) return null
                }
                null
            }
            TileStyle.DARK -> {
                val darkUrl = "https://$sub.basemaps.cartocdn.com/dark_all/${key.z}/${key.x}/${key.y}@2x.png"
                downloadAndDecode(darkUrl, key, variant = "carto_v2", isRawOsm = false)?.let { return it }
                val osmUrl = "https://tile.openstreetmap.de/${key.z}/${key.x}/${key.y}.png"
                downloadAndDecode(osmUrl, key, variant = "osm_std_v2", isRawOsm = true)
            }
        }
    }

    private fun hostOf(url: String): String =
        url.substringAfter("://", url).substringBefore('/')

    private fun decodeTileBitmapFast(decoder: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
        val fastOpts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            @Suppress("DEPRECATION")
            inDither = true
        }
        return decoder(fastOpts) ?: decoder(BitmapFactory.Options())
    }

    private fun downloadAndDecode(
        url: String,
        key: TileKey,
        variant: String,
        isRawOsm: Boolean,
        isMapTiler: Boolean = false
    ): CachedOsmTile? {
        val host = hostOf(url)
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "ABK-Monitor-Radar/3.2 (+https://t.me/UkraineAlarmSignal; Android)")
                .header("Accept", "image/png,image/*;q=0.8")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 403 || resp.code == 429 || resp.code >= 500) {
                        mirrorBlockedUntil[host] = System.currentTimeMillis() + 60_000L
                    }
                    return@use null
                }
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.size < 128) return@use null
                val bmp = decodeTileBitmapFast { opts ->
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                } ?: return@use null
                mirrorBlockedUntil.remove(host)
                val cached = CachedOsmTile(
                    bitmap = bmp.asImageBitmap(),
                    fromRawOsm = isRawOsm,
                    style = key.style,
                    isMapTiler = isMapTiler
                )
                // Publish immediately to RAM & schedule coalesced redraw BEFORE disk write
                ramCache.put(key, cached)
                notifyTileReady()
                scope.launch {
                    runCatching { diskFile(key, variant).writeBytes(bytes) }
                }
                cached
            }
        }.onFailure {
            mirrorBlockedUntil[host] = System.currentTimeMillis() + 45_000L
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

        const val MAPTILER_ATTRIBUTION = "© MapTiler © OpenStreetMap contributors"

        /**
         * Builds a MapTiler OpenMapTiles raster tile URL using the user-supplied API key.
         * Returns null when the key is blank (no hardcoded unrestricted keys are ever used).
         */
        fun buildMapTilerTileUrl(
            apiKey: String,
            isLight: Boolean,
            z: Int,
            x: Int,
            y: Int
        ): String? {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) return null
            val styleId = if (isLight) "dataviz-light" else "dataviz-dark"
            return "https://api.maptiler.com/maps/$styleId/256/$z/$x/$y@2x.png?key=$cleanKey"
        }

        /**
         * Keyless OpenStreetMap raster mirrors that render streets, building footprints, and house numbers.
         * Never falls back to Carto Dark Matter because Dark Matter strips building footprints.
         */
        fun buildBuildingTileUrls(z: Int, x: Int, y: Int): List<String> {
            val hotSub = when ((x + y) % 3) {
                0 -> "a"
                1 -> "b"
                else -> "c"
            }
            val cartoSub = when ((x + y) and 3) {
                0 -> "a"
                1 -> "b"
                2 -> "c"
                else -> "d"
            }
            return listOf(
                "https://tile.openstreetmap.de/$z/$x/$y.png",
                "https://$hotSub.tile.openstreetmap.fr/hot/$z/$x/$y.png",
                "https://tile.openstreetmap.org/$z/$x/$y.png",
                "https://$cartoSub.basemaps.cartocdn.com/rastertiles/voyager/$z/$x/$y@2x.png"
            )
        }

        fun maxNativeZoomFor(style: TileStyle): Int = when (style) {
            TileStyle.DARK -> 19
            TileStyle.LIGHT -> 19
            TileStyle.BUILDINGS_LIGHT, TileStyle.BUILDINGS_DARK -> 19
            TileStyle.SATELLITE, TileStyle.DARK_SATELLITE -> 18
            TileStyle.MAPTILER_DARK -> 19
            TileStyle.MAPTILER_LIGHT -> 19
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

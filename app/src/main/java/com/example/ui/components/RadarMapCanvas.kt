package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.CityMicrodistrictsData
import com.example.data.geo.CityTier
import com.example.data.geo.GeoMath
import com.example.data.geo.InfrastructureKind
import com.example.data.geo.LatLon
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.OsmBoundaryCache
import com.example.data.geo.OsmShelterPoint
import com.example.data.geo.OsmTileEngine
import com.example.data.geo.MapTilerStatus
import com.example.data.geo.GameFlightSteering
import com.example.data.geo.TargetFlightPhysics
import com.example.data.geo.TrackFlightState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.geo.TileStyle
import com.example.data.geo.UkrainianHighwaysData
import com.example.data.geo.UkrainianInfrastructureData
import com.example.data.model.AnimationQuality
import com.example.data.model.CorridorStat
import com.example.data.model.HeatmapPoint
import com.example.data.model.HomeLocation
import com.example.data.model.HomeRelevance
import com.example.data.model.IconSetVariant
import com.example.data.model.MapLayersConfig
import com.example.data.model.MapThemeMode
import com.example.data.model.MotionCue
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.SavedPlace
import com.example.data.model.TacticalEventMarker
import com.example.data.telegram.TargetGeoParser
import com.example.ui.MapFocusRequest
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.abs
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LightMapAlertFill
import com.example.ui.theme.LightMapGridStroke
import com.example.ui.theme.LightMapLandBase
import com.example.ui.theme.LightMapNationalBorderStroke
import com.example.ui.theme.LightMapNeighborBorderStroke
import com.example.ui.theme.LightMapNeighborLand
import com.example.ui.theme.LightMapOblastStroke
import com.example.ui.theme.LightMapRaionStroke
import com.example.ui.theme.LightMapReservoirFill
import com.example.ui.theme.LightMapReservoirStroke
import com.example.ui.theme.LightMapTextMuted
import com.example.ui.theme.LightMapWarningFill
import com.example.ui.theme.LightMapWatchFill
import com.example.ui.theme.LightMapWaterDeep
import com.example.ui.theme.LightMapWaterFill
import com.example.ui.theme.MapGridStroke
import com.example.ui.theme.MapLandAlertFill
import com.example.ui.theme.MapLandBase
import com.example.ui.theme.MapLandWarningFill
import com.example.ui.theme.MapLandWatchFill
import com.example.ui.theme.MapNationalBorderStroke
import com.example.ui.theme.MapNeighborBorderStroke
import com.example.ui.theme.MapNeighborLand
import com.example.ui.theme.MapOblastStroke
import com.example.ui.theme.MapRaionAlertBorder
import com.example.ui.theme.MapRaionStroke
import com.example.ui.theme.MapRaionWarningBorder
import com.example.ui.theme.MapReservoirFill
import com.example.ui.theme.MapReservoirStroke
import com.example.ui.theme.MapWaterDeep
import com.example.ui.theme.MapWaterFill
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.theme.VirazhAlertFill
import com.example.ui.theme.VirazhBg
import com.example.ui.theme.VirazhBorderNational
import com.example.ui.theme.VirazhBorderOblast
import com.example.ui.theme.VirazhBorderRaion
import com.example.ui.theme.VirazhGridStroke
import com.example.ui.theme.VirazhLand
import com.example.ui.theme.VirazhWarningFill
import com.example.ui.theme.VirazhWatchFill
import com.example.ui.theme.VirazhWater
import com.example.ui.util.compassDirectionShort
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.PI
import kotlin.math.tan

private const val MIN_CAMERA_ZOOM = 0.72f
private const val MAX_CAMERA_ZOOM = 14000.0f
private const val MAP_MIN_LON = 21.85
private const val MAP_MAX_LON = 40.50
private const val MAP_MIN_LAT = 44.20
private const val MAP_MAX_LAT = 52.55

private fun lonToNormXDouble(lon: Double): Double = (lon - MAP_MIN_LON) / (MAP_MAX_LON - MAP_MIN_LON)

private fun latToNormYDouble(lat: Double): Double {
    val clamped = lat.coerceIn(-85.0511, 85.0511)
    val mercY = ln(tan(PI / 4.0 + Math.toRadians(clamped) / 2.0))
    val mercMin = ln(tan(PI / 4.0 + Math.toRadians(MAP_MIN_LAT) / 2.0))
    val mercMax = ln(tan(PI / 4.0 + Math.toRadians(MAP_MAX_LAT) / 2.0))
    return 1.0 - (mercY - mercMin) / (mercMax - mercMin)
}

private fun normYToLatDouble(ny: Double): Double {
    val mercMin = ln(tan(PI / 4.0 + Math.toRadians(MAP_MIN_LAT) / 2.0))
    val mercMax = ln(tan(PI / 4.0 + Math.toRadians(MAP_MAX_LAT) / 2.0))
    val mercY = mercMin + (1.0 - ny) * (mercMax - mercMin)
    return Math.toDegrees(2.0 * kotlin.math.atan(kotlin.math.exp(mercY)) - PI / 2.0)
}

private fun normXToLonDouble(nx: Double): Double = MAP_MIN_LON + nx * (MAP_MAX_LON - MAP_MIN_LON)

private fun rotatePoint(p: Offset, pivot: Offset, deg: Float): Offset {
    if (abs(deg) < 0.01f) return p
    val rad = Math.toRadians(deg.toDouble())
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()
    val dx = p.x - pivot.x
    val dy = p.y - pivot.y
    return Offset(pivot.x + dx * c - dy * s, pivot.y + dx * s + dy * c)
}

private data class PreparedOblast(
    val oblast: OblastBoundary,
    val planarRings: List<List<Offset>>,
    val path: Path,
    val bounds: Rect,
    val center: Offset,
    val displayRegion: String
)

private data class PreparedRaion(
    val raion: RaionBoundary,
    val planarRings: List<List<Offset>>,
    val path: Path,
    val bounds: Rect,
    val center: Offset,
    val displayName: String
)

private data class PreparedCityLabel(
    val id: String,
    val nameUk: String,
    val lat: Double,
    val lon: Double,
    val normX: Double,
    val normY: Double,
    val planarPos: Offset,
    val tier: CityTier,
    val lightKey: String,
    val darkKey: String
)

private data class PreparedInfraLabel(
    val id: String,
    val shortName: String,
    val kind: InfrastructureKind,
    val minZoom: Float,
    val normX: Double,
    val normY: Double,
    val lightKey: String,
    val darkKey: String
)

private data class PreparedMicroLabel(
    val id: String,
    val nameUk: String,
    val isMajor: Boolean,
    val minZoom: Float,
    val normX: Double,
    val normY: Double,
    val lightKey: String,
    val darkKey: String
)

private data class PreparedAlertState(
    val oblastWideLevels: Map<String, com.example.data.model.AirAlertLevel>,
    val raionLevels: Map<String, com.example.data.model.AirAlertLevel>
)

private data class PreparedTarget(
    val target: RadarTarget,
    val stableTrackKey: String,
    val coordNormX: Double,
    val coordNormY: Double,
    val waypointPlanar: List<Offset>,
    val waypointPath: Path?,
    val waypointLabelLayouts: List<TextLayoutResult?>,
    val launchOriginPlanar: Offset?,
    val launchBadgeLayout: TextLayoutResult?,
    val formulaLayout: TextLayoutResult?,
    val relevance: HomeRelevance?,
    val compactBadge: String,
    val fullBadge: String,
    val isFresh: Boolean
)

private data class NeighborLabelItem(
    val name: String,
    val planarPos: Offset
)

private val neighborCountryCoords = listOf(
    "ПОЛЬЩА" to LatLon(50.85, 22.45),
    "БІЛОРУСЬ" to LatLon(52.32, 28.25),
    "РФ" to LatLon(51.45, 37.35),
    "СЛОВАЧЧИНА" to LatLon(48.92, 21.85),
    "УГОРЩИНА" to LatLon(47.82, 21.90),
    "РУМУНІЯ" to LatLon(46.75, 25.85),
    "МОЛДОВА" to LatLon(47.22, 28.42)
)

@Composable
fun RadarMapCanvas(
    targets: List<RadarTarget>,
    regionStatuses: Map<String, RegionStatus>,
    raionStatuses: Map<String, RaionStatus>,
    layers: MapLayersConfig,
    homeLocation: HomeLocation,
    watchlistKeys: Set<String>,
    selectedTargetId: String?,
    selectedCityId: String?,
    selectedRaionId: String?,
    selectedOblastId: String?,
    focusRequest: MapFocusRequest?,
    externalZoomTrigger: Float,
    targetScale: Float = 1.45f,
    animateTargetMotion: Boolean = true,
    onZoomChanged: (Float) -> Unit,
    onTargetTap: (RadarTarget) -> Unit,
    onCityTap: (CityBoundary) -> Unit,
    onRaionTap: (RaionBoundary) -> Unit,
    onOblastTap: (OblastBoundary) -> Unit,
    onEmptyTap: () -> Unit,
    isRulerActive: Boolean = false,
    rulerPointA: LatLon? = null,
    rulerPointB: LatLon? = null,
    onRulerTap: ((LatLon) -> Unit)? = null,
    tacticalEvents: List<TacticalEventMarker> = emptyList(),
    heatmapPoints: List<HeatmapPoint> = emptyList(),
    followedTargetId: String? = null,
    onBreakFollowMode: () -> Unit = {},
    customAlertRadiusKm: Int = 35,
    savedPlaces: List<SavedPlace> = emptyList(),
    economyModeEnabled: Boolean = false,
    approachCorridors: List<CorridorStat> = emptyList(),
    shelters: List<OsmShelterPoint> = emptyList(),
    selectedShelterId: String? = null,
    onShelterTap: (OsmShelterPoint) -> Unit = {},
    onViewportChanged: (Double, Double, Double, Double, Float) -> Unit = { _, _, _, _, _ -> },
    isLightTheme: Boolean = false,
    colorblindMode: Boolean = false,
    userGpsLocation: LatLon? = null,
    resetBearingTrigger: Int = 0,
    onBearingChanged: (Float) -> Unit = {},
    mapTilerApiKey: String = "",
    animationQuality: AnimationQuality = AnimationQuality.FULL,
    iconSetVariant: IconSetVariant = IconSetVariant.REALISTIC_WHITE,
    targetSpeedsByType: Map<String, Int> = emptyMap(),
    onMapTilerStatusChanged: (MapTilerStatus) -> Unit = {},
    airAlerts: Map<String, com.example.data.model.ActiveRegionAlertRecord> = emptyMap(),
    alertFillColorHex: String = "#E11D48",
    yellowAlertFillColorHex: String = "#F59E0B",
    alertFillOpacity: Float = 0.24f,
    isAlertSourceStale: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val osmBoundaryCache = remember(context) { OsmBoundaryCache.getInstance(context) }
    val osmTileEngine = remember(context) { OsmTileEngine.getInstance(context) }
    LaunchedEffect(osmBoundaryCache) {
        osmBoundaryCache.ensureLoaded()
    }
    LaunchedEffect(osmTileEngine, mapTilerApiKey) {
        osmTileEngine.setMapTilerApiKey(mapTilerApiKey)
    }
    val adminGeoSnapshot by osmBoundaryCache.snapshotFlow.collectAsStateWithLifecycle()
    val tileVersion by osmTileEngine.tileVersion.collectAsStateWithLifecycle()
    val mapTilerStatus by osmTileEngine.mapTilerStatus.collectAsStateWithLifecycle()
    LaunchedEffect(mapTilerStatus) {
        onMapTilerStatusChanged(mapTilerStatus)
    }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val zoomState = remember { mutableFloatStateOf(1.00f) }
    val bearingState = remember { mutableFloatStateOf(0f) }
    val centerNormX = remember { mutableDoubleStateOf(0.5) }
    val centerNormY = remember { mutableDoubleStateOf(0.5) }
    val tabloBoost = if (layers.themeMode == MapThemeMode.TABLO_BIG_SCREEN) 1.24f else 1.0f
    val scaleFactor = (targetScale * tabloBoost).coerceIn(0.75f, 2.0f)
    val animScope = rememberCoroutineScope()
    val cameraAnim = remember { Animatable(0f) }
    val bearingAnim = remember { Animatable(0f) }

    val textMeasurer = rememberTextMeasurer()
    val targetSprites = rememberTargetSpriteBitmaps()

    // Smooth coordinate + heading glide state across target updates + zero-allocation clustering buffers
    val glideAnim = remember { Animatable(1f) }
    val flightStatesByTrack = remember { mutableMapOf<String, TrackFlightState>() }
    val flightTick = remember { mutableLongStateOf(0L) }
    val prevCoordByTrack = remember { mutableStateMapOf<String, LatLon>() }
    val currentCoordSnapshot = remember { mutableMapOf<String, LatLon>() }
    val prevLastSeenByTrack = remember { mutableMapOf<String, Long>() }
    val prevHeadingByTrack = remember { mutableStateMapOf<String, Float>() }
    val currentHeadingSnapshot = remember { mutableMapOf<String, Float>() }
    // Pop-in animation on new target & gentle confirmation scale bump (zero brightness change!)
    val firstSeenUiMillisByTrack = remember { mutableStateMapOf<String, Long>() }
    val lastConfirmSigByTrack = remember { mutableMapOf<String, Long>() }
    val confirmPulseStartByTrack = remember { mutableStateMapOf<String, Long>() }
    // Exact rendered screen position per track (in unrotated canvas coordinates) so tapping a
    // far-flying/extrapolated animated target always hits what the user actually sees.
    val renderedTargetPositions = remember { mutableMapOf<String, Offset>() }
    val clusterScreenX = remember { FloatArray(128) }
    val clusterScreenY = remember { FloatArray(128) }
    val origClusterX = remember { FloatArray(128) }
    val origClusterY = remember { FloatArray(128) }
    val clusterUnits = remember { IntArray(128) }
    val clusterLeadIdx = remember { IntArray(128) }

    fun clampCenterNorm(nx: Double, ny: Double): Pair<Double, Double> {
        return nx.coerceIn(-0.45, 1.45) to ny.coerceIn(-0.45, 1.45)
    }

    fun screenPanFromCenter(nx: Double, ny: Double, z: Float, sz: IntSize): Offset {
        if (sz.width == 0 || sz.height == 0) return Offset.Zero
        val baseScale = min(sz.width.toFloat(), sz.height.toFloat() * 1.18f).toDouble().coerceAtLeast(1.0)
        val totalScale = baseScale * z.toDouble()
        val px = (0.5 - nx) * totalScale
        val py = (0.5 - ny) * totalScale * MERCATOR_HEIGHT_RATIO.toDouble()
        return Offset(px.toFloat(), py.toFloat())
    }

    fun computeProjectionDouble(sizeF: Size, z: Float, nx: Double, ny: Double): CameraProjection {
        val baseScale = min(sizeF.width, sizeF.height * 1.18f).coerceAtLeast(1f)
        val totalScale = baseScale * z
        val cx = sizeF.width / 2f
        val cy = sizeF.height / 2f
        val tx = (cx - nx * totalScale.toDouble()).toFloat()
        val ty = (cy - ny * MERCATOR_HEIGHT_RATIO.toDouble() * totalScale.toDouble()).toFloat()
        val pad = 48f / totalScale
        val viewport = Rect(
            left = (nx - (cx.toDouble() / totalScale.toDouble())).toFloat() - pad,
            top = (ny * MERCATOR_HEIGHT_RATIO.toDouble() - (cy.toDouble() / totalScale.toDouble())).toFloat() - pad,
            right = (nx + (cx.toDouble() / totalScale.toDouble())).toFloat() + pad,
            bottom = (ny * MERCATOR_HEIGHT_RATIO.toDouble() + (cy.toDouble() / totalScale.toDouble())).toFloat() + pad
        )
        return CameraProjection(totalScale, tx, ty, viewport)
    }

    suspend fun animateCameraToCenter(targetZoom: Float, targetNx: Double, targetNy: Double) {
        val startZoom = zoomState.floatValue
        val endZoom = targetZoom.coerceIn(MIN_CAMERA_ZOOM, MAX_CAMERA_ZOOM)
        val startNx = centerNormX.doubleValue
        val startNy = centerNormY.doubleValue
        val (endNx, endNy) = clampCenterNorm(targetNx, targetNy)
        cameraAnim.snapTo(0f)
        cameraAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        ) {
            val t = value.toDouble()
            val z = startZoom + (endZoom - startZoom) * value
            zoomState.floatValue = z
            centerNormX.doubleValue = startNx + (endNx - startNx) * t
            centerNormY.doubleValue = startNy + (endNy - startNy) * t
            onZoomChanged(z)
        }
    }

    LaunchedEffect(resetBearingTrigger) {
        if (resetBearingTrigger > 0) {
            val startB = bearingState.floatValue
            val shortestDelta = ((0f - startB + 540f) % 360f) - 180f
            bearingAnim.snapTo(0f)
            bearingAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            ) {
                val b = ((startB + shortestDelta * value) % 360f + 360f) % 360f
                bearingState.floatValue = if (abs(b) < 0.2f || abs(b - 360f) < 0.2f) 0f else b
                onBearingChanged(bearingState.floatValue)
            }
        }
    }

    // Build static cartographic Paths, Bounds & settlement lists off main thread so frame 1 never hits SurfaceSyncGroup 1000ms timeout
    val staticGeoState = produceState<StaticGeoBundle?>(initialValue = null, adminGeoSnapshot) {
        value = withContext(Dispatchers.Default) {
            val seaPts = OblastPolygonsData.seaBasinPolygon.map { toPlanarOffset(it.lat, it.lon) }
            val (seaPath, _) = buildPolygonPathAndBounds(seaPts)

            val natPts = OblastPolygonsData.nationalBorder.map { toPlanarOffset(it.lat, it.lon) }
            val (natPath, _) = buildPolygonPathAndBounds(natPts)

            val waterBodyPaths = OblastPolygonsData.waterBodies.map { poly ->
                buildPolygonPathAndBounds(poly.map { toPlanarOffset(it.lat, it.lon) })
            }

            val neighborPaths = OblastPolygonsData.neighborBorderLines.map { line ->
                buildPolylinePath(line.map { toPlanarOffset(it.lat, it.lon) })
            }

            val neighborLabels = neighborCountryCoords.map { (name, coord) ->
                NeighborLabelItem(
                    name = name,
                    planarPos = toPlanarOffset(coord.lat, coord.lon)
                )
            }

            val blackSeaPos = toPlanarOffset(44.45, 31.10)
            val azovSeaPos = toPlanarOffset(46.02, 36.45)

            val oblasts = OblastPolygonsData.oblasts.map { ob ->
                val ringsLatLon = adminGeoSnapshot.oblastPolygons[ob.id] ?: listOf(ob.polygon)
                val planarRings = ringsLatLon.map { ring -> ring.map { toPlanarOffset(it.lat, it.lon) } }
                val (path, bounds) = buildMultiPolygonPathAndBounds(planarRings)
                val displayRegion = ob.nameUk
                    .replace(" область", "")
                    .replace("м. ", "")
                    .uppercase()
                PreparedOblast(
                    oblast = ob,
                    planarRings = planarRings,
                    path = path,
                    bounds = bounds,
                    center = toPlanarOffset(ob.center.lat, ob.center.lon),
                    displayRegion = displayRegion
                )
            }

            val raions = RaionBoundariesData.raions.map { rn ->
                val ringsLatLon = adminGeoSnapshot.raionPolygons[rn.id] ?: listOf(rn.polygon)
                val planarRings = ringsLatLon.map { ring -> ring.map { toPlanarOffset(it.lat, it.lon) } }
                val (path, bounds) = buildMultiPolygonPathAndBounds(planarRings)
                PreparedRaion(
                    raion = rn,
                    planarRings = planarRings,
                    path = path,
                    bounds = bounds,
                    center = toPlanarOffset(rn.center.lat, rn.center.lon),
                    displayName = rn.nameUk.replace(" р-н", "")
                )
            }

            val rivers = OblastPolygonsData.majorRivers.map { river ->
                (river.name == "Дніпро") to buildPolylinePath(river.points.map { toPlanarOffset(it.lat, it.lon) })
            }

            val highwayPaths = UkrainianHighwaysData.routes.map { route ->
                route.code to buildPolylinePath(route.points.map { toPlanarOffset(it.lat, it.lon) })
            }
            val highwayAnchors = UkrainianHighwaysData.routes.map { route ->
                val mid = route.points[route.points.size / 2]
                route.code to toPlanarOffset(mid.lat, mid.lon)
            }

            val cityLabels = CityGazetteerData.cities
                .filter { (it.oblastId != "kyiv_city" || it.id == "kyiv") && !it.id.startsWith("gn_") }
                .sortedBy { it.tier.ordinal }
                .map { c ->
                    PreparedCityLabel(
                        id = c.id,
                        nameUk = c.nameUk,
                        lat = c.center.lat,
                        lon = c.center.lon,
                        normX = lonToNormXDouble(c.center.lon),
                        normY = latToNormYDouble(c.center.lat),
                        planarPos = toPlanarOffset(c.center.lat, c.center.lon),
                        tier = c.tier,
                        lightKey = "city:${c.id}:true",
                        darkKey = "city:${c.id}:false"
                    )
                }

            val trailingParenRegex = Regex("""\s*\([^)]*\)\s*$""")
            val infraLabels = UkrainianInfrastructureData.anchors.map { anchor ->
                val minZ = when (anchor.kind) {
                    InfrastructureKind.POWER_PLANT -> 2.8f
                    InfrastructureKind.ENERGY_SUBSTATION -> 3.8f
                    InfrastructureKind.BRIDGE -> when (anchor.id) {
                        "infra_bridge_kerch",
                        "infra_bridge_odesa_zatoka",
                        "infra_bridge_odesa_maiaky",
                        "infra_bridge_kherson_antonivskyi",
                        "infra_bridge_cherkasy_damba" -> 3.2f
                        else -> 4.8f
                    }
                }
                PreparedInfraLabel(
                    id = anchor.id,
                    shortName = anchor.nameUk.replace(trailingParenRegex, "").trim(),
                    kind = anchor.kind,
                    minZoom = minZ,
                    normX = lonToNormXDouble(anchor.center.lon),
                    normY = latToNormYDouble(anchor.center.lat),
                    lightKey = "infra:${anchor.id}:true",
                    darkKey = "infra:${anchor.id}:false"
                )
            }

            val microLabels = CityMicrodistrictsData.sortedForDisplay.map { md ->
                PreparedMicroLabel(
                    id = md.id,
                    nameUk = md.nameUk,
                    isMajor = md.isMajor,
                    minZoom = md.minZoom,
                    normX = lonToNormXDouble(md.center.lon),
                    normY = latToNormYDouble(md.center.lat),
                    lightKey = "md:${md.id}:true",
                    darkKey = "md:${md.id}:false"
                )
            }

            val orderedOblasts = oblasts.sortedBy { if (it.oblast.id == "kyiv_city") 1 else 0 }

            val latGridLines = listOf(45.0, 46.5, 48.0, 49.5, 51.0, 52.5).map { lat ->
                Triple(
                    toPlanarOffset(lat, 21.85),
                    toPlanarOffset(lat, 40.50),
                    "${lat.toInt()}°N"
                )
            }
            val lonGridLines = listOf(22.0, 25.0, 28.0, 31.0, 34.0, 37.0, 40.0).map { lon ->
                Triple(
                    toPlanarOffset(44.20, lon),
                    toPlanarOffset(52.55, lon),
                    "${lon.toInt()}°E"
                )
            }

            StaticGeoBundle(
                seaPath = seaPath,
                nationalBorderPath = natPath,
                waterBodyPaths = waterBodyPaths,
                neighborPaths = neighborPaths,
                neighborLabels = neighborLabels,
                blackSeaPos = blackSeaPos,
                azovSeaPos = azovSeaPos,
                oblasts = oblasts,
                orderedOblasts = orderedOblasts,
                raions = raions,
                rivers = rivers,
                highwayPaths = highwayPaths,
                highwayAnchors = highwayAnchors,
                cityLabels = cityLabels,
                infraLabels = infraLabels,
                microLabels = microLabels,
                latGridLines = latGridLines,
                lonGridLines = lonGridLines,
                ukraineRadarOrigin = toPlanarOffset(48.62, 31.35),
                kyivCenterPlanar = toPlanarOffset(50.4501, 30.5234),
                hasOsmOblastPolygons = adminGeoSnapshot.oblastPolygons.size >= 20
            )
        }
    }
    val staticGeo = staticGeoState.value
    val labelShadow = remember { Shadow(color = Color(0xF0040912), blurRadius = 4f) }
    val staticLabelCache = remember(textMeasurer) { HashMap<String, TextLayoutResult>(320) }
    fun getStaticLabelLayout(key: String, text: String, style: TextStyle): TextLayoutResult {
        return staticLabelCache[key] ?: textMeasurer.measure(text = text, style = style).also {
            if (staticLabelCache.size < 450) {
                staticLabelCache[key] = it
            }
        }
    }
    val neighborStyle = remember(labelShadow) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.5.sp,
            letterSpacing = 1.6.sp,
            color = TextMuted.copy(alpha = 0.50f),
            shadow = labelShadow
        )
    }
    val seaStyle = remember(labelShadow) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 9.0.sp,
            letterSpacing = 2.0.sp,
            color = TextMuted.copy(alpha = 0.34f),
            shadow = labelShadow
        )
    }
    val oblastNameStyle = remember(labelShadow) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.2.sp,
            letterSpacing = 1.1.sp,
            color = TextMuted,
            shadow = labelShadow
        )
    }
    val raionNameStyle = remember(labelShadow) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.6.sp,
            color = TextMuted,
            shadow = labelShadow
        )
    }
    val gridStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.sp,
            color = TextMuted.copy(alpha = 0.62f)
        )
    }
    val highwayTagStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            color = TextPrimary
        )
    }
    val darkSatelliteFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.272f, 0.171f, 0.017f, 0f, 0f,
                    0.054f, 0.417f, 0.018f, 0f, 2f,
                    0.061f, 0.205f, 0.285f, 0f, 9f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    // Clean tactical inversion for OSM streets, building footprints & house numbers in dark mode
    val darkBuildingsFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -0.88f, 0f, 0f, 0f, 225f,
                    0f, -0.85f, 0f, 0f, 228f,
                    0f, 0f, -0.75f, 0f, 222f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    val cityMajorStyle = remember(labelShadow, isLightTheme) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.8.sp,
            color = if (isLightTheme) Color(0xFF0F172A) else Color(0xFFF8FAFC),
            shadow = if (isLightTheme) Shadow(color = Color(0xE8FFFFFF), blurRadius = 4f) else Shadow(color = Color(0xFA020612), blurRadius = 6f)
        )
    }
    val cityTownStyle = remember(labelShadow, isLightTheme) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 8.6.sp,
            color = if (isLightTheme) Color(0xFF1E293B) else Color(0xFFE2E8F0),
            shadow = if (isLightTheme) Shadow(color = Color(0xE8FFFFFF), blurRadius = 3.5f) else Shadow(color = Color(0xF5020612), blurRadius = 5f)
        )
    }
    val cityVillageStyle = remember(labelShadow, isLightTheme) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 7.8.sp,
            color = if (isLightTheme) Color(0xFF334155) else Color(0xFFCBD5E1),
            shadow = if (isLightTheme) Shadow(color = Color(0xE8FFFFFF), blurRadius = 3f) else Shadow(color = Color(0xF0020612), blurRadius = 4f)
        )
    }
    val microMajorStyle = remember(isLightTheme) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 7.8.sp,
            color = if (isLightTheme) Color(0xE0334155) else Color(0xD8CBD5E1),
            shadow = if (isLightTheme) Shadow(color = Color(0xEEFFFFFF), blurRadius = 3.2f) else Shadow(color = Color(0xFA020612), blurRadius = 4.5f)
        )
    }
    val microSmallStyle = remember(isLightTheme) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 7.1.sp,
            color = if (isLightTheme) Color(0xD9475569) else Color(0xCC94A3B8),
            shadow = if (isLightTheme) Shadow(color = Color(0xEEFFFFFF), blurRadius = 3f) else Shadow(color = Color(0xF5020612), blurRadius = 4.2f)
        )
    }
    val bridgeLabelStyle = remember(isLightTheme) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 7.5.sp,
            color = if (isLightTheme) Color(0xFF0369A1) else Color(0xEB7DD3FC),
            shadow = if (isLightTheme) Shadow(color = Color(0xEEFFFFFF), blurRadius = 3.2f) else Shadow(color = Color(0xFA020612), blurRadius = 4.5f)
        )
    }
    val powerLabelStyle = remember(isLightTheme) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 7.5.sp,
            color = if (isLightTheme) Color(0xFF92400E) else Color(0xEBFCD34D),
            shadow = if (isLightTheme) Shadow(color = Color(0xEEFFFFFF), blurRadius = 3.2f) else Shadow(color = Color(0xFA020612), blurRadius = 4.5f)
        )
    }
    val substationLabelStyle = remember(isLightTheme) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 7.2.sp,
            color = if (isLightTheme) Color(0xFF5B21B6) else Color(0xE6C4B5FD),
            shadow = if (isLightTheme) Shadow(color = Color(0xEEFFFFFF), blurRadius = 3f) else Shadow(color = Color(0xFA020612), blurRadius = 4.2f)
        )
    }
    val occupiedCityRects = remember { ArrayList<Rect>(128) }

    val scaleBarCache = remember(textMeasurer) { ScaleBarLayoutCache(textMeasurer) }
    val clusterBadgeCache = remember(textMeasurer) { ClusterBadgeLayoutCache(textMeasurer) }
    val virazhGridCache = remember(textMeasurer) { VirazhGridLayoutCache(textMeasurer) }

    // Pre-compute PreparedTargets, Launch Origin Labels, Virazh Formulas & Home Relevance outside 60fps draw loop
    val preparedTargets = remember(targets, homeLocation, customAlertRadiusKm, textMeasurer) {
        val wpStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.2.sp,
            color = TextPrimary
        )
        val launchBadgeStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.8.sp,
            color = TextPrimary
        )
        val formulaStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 8.2.sp,
            lineHeight = 9.8.sp,
            color = TextPrimary
        )
        targets.mapIndexed { idx, target ->
            val splineGeo = if (target.waypoints.size >= 2) {
                TargetFlightPhysics.buildSmoothSplinePoints(target.waypoints, subdivisionsPerSegment = 6)
            } else {
                target.waypoints
            }
            val wpPlanar = splineGeo.map { toPlanarOffset(it.lat, it.lon) }
            val wpPath = if (wpPlanar.size >= 2) buildPolylinePath(wpPlanar) else null
            val wpLayouts = target.waypointLabels.mapIndexed { wpIdx, lbl ->
                if (lbl.isNotBlank()) textMeasurer.measure("${wpIdx + 1}.$lbl", wpStyle) else null
            }
            val launchPlanar = target.launchOriginCoord?.let { toPlanarOffset(it.lat, it.lon) }
            val launchLayout = target.launchOriginLabel?.takeIf { it.isNotBlank() }?.let { origin ->
                textMeasurer.measure("ПУСК: $origin", launchBadgeStyle)
            }
            val rel = if (homeLocation.isConfigured) {
                TargetGeoParser.evaluateHomeRelevance(target, homeLocation, customAlertRadiusKm)
            } else null

            val etaSuffix = when {
                rel?.isRelevant == true && rel.etaMinutes != null && rel.etaMinutes > 0 -> " (~${rel.etaMinutes}хв)"
                target.nextApproachingEtaMinutes != null -> " (${target.nextApproachingEtaMinutes}хв)"
                else -> ""
            }
            val qtyPrefix = if (target.quantity > 1) "${target.threatType.shortCode} ×${target.quantity}" else target.threatType.shortCode
            val compact = "$qtyPrefix$etaSuffix"
            val full = if (target.locationLabel.isNotBlank()) {
                "$qtyPrefix • ${target.locationLabel}$etaSuffix"
            } else {
                compact
            }
            val trackNo = String.format(Locale.US, "Ц-%02d", idx + 1)
            val sourceTag = "[${target.sourceKind.badgeShort}]"
            val speedKmh = target.calculatedSpeedKmh
            val downedPrefix = when {
                target.isDowned -> "ЗБИТО? "
                target.isFalling -> "ПАДАЄ! "
                else -> ""
            }
            val altM = target.effectiveAltitudeMeters
            val altShort = if (altM >= 1000) {
                "${String.format(Locale.US, "%.1f", altM / 1000f)}км"
            } else {
                "${altM}м"
            }
            val hdgText = target.headingDegrees?.let { deg ->
                val norm = ((deg.roundToInt() % 360) + 360) % 360
                " ${String.format(Locale.US, "%03d°", norm)}"
            } ?: target.headingLabel?.take(5)?.let { " $it" }.orEmpty()
            val line2 = if (speedKmh > 0) {
                "$downedPrefix${speedKmh}км/г$hdgText • $altShort"
            } else {
                "$downedPrefix${target.locationLabel.take(11)} • $altShort"
            }
            val formulaText = "$trackNo $qtyPrefix $sourceTag\n$line2"
            val formulaLayout = textMeasurer.measure(formulaText, formulaStyle)

            val nowPrep = System.currentTimeMillis()
            val trackKey = target.id
            PreparedTarget(
                target = target,
                stableTrackKey = trackKey,
                coordNormX = lonToNormXDouble(target.coordinate.lon),
                coordNormY = latToNormYDouble(target.coordinate.lat),
                waypointPlanar = wpPlanar,
                waypointPath = wpPath,
                waypointLabelLayouts = wpLayouts,
                launchOriginPlanar = launchPlanar,
                launchBadgeLayout = launchLayout,
                formulaLayout = formulaLayout,
                relevance = rel,
                compactBadge = compact,
                fullBadge = full,
                isFresh = (nowPrep - target.lastSeenMillis) <= 3 * 60_000L
            )
        }
    }

    val preparedEvents = remember(tacticalEvents, textMeasurer) {
        val evtStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            color = TextPrimary
        )
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
        tacticalEvents.map { evt ->
            val shortKind = when (evt.kind) {
                com.example.data.model.TacticalEventKind.DOWNED -> "ЗБИТО"
                com.example.data.model.TacticalEventKind.AIR_DEFENSE_WORK -> "ППО"
                com.example.data.model.TacticalEventKind.EXPLOSION_IMPACT -> "ПРИЛІТ"
                com.example.data.model.TacticalEventKind.FALLING_IMPACT -> "ПАДІННЯ"
                com.example.data.model.TacticalEventKind.LAUNCH_TAKEOFF -> "ПУСК"
            }
            val timeStr = com.example.data.geo.TargetAccuracyEngine.formatKyivHm(evt.timestampMillis)
            val lbl = "$timeStr • $shortKind"
            Triple(evt, toPlanarOffset(evt.coordinate.lat, evt.coordinate.lon), textMeasurer.measure(lbl, evtStyle))
        }
    }

    val preparedHeatmap = remember(heatmapPoints) {
        heatmapPoints.map { hp -> toPlanarOffset(hp.coordinate.lat, hp.coordinate.lon) to hp }
    }
    val preparedShelters = remember(shelters) {
        shelters.map { s -> s to toPlanarOffset(s.coordinate.lat, s.coordinate.lon) }
    }

    LaunchedEffect(preparedTargets) {
        var anyMoved = false
        val nextSnapshot = HashMap<String, LatLon>(preparedTargets.size)
        val nextHeadings = HashMap<String, Float>(preparedTargets.size)
        val nextLastSeen = HashMap<String, Long>(preparedTargets.size)
        for (pt in preparedTargets) {
            val newCoord = pt.target.coordinate
            nextSnapshot[pt.stableTrackKey] = newCoord
            nextLastSeen[pt.stableTrackKey] = pt.target.lastSeenMillis
            val oldCoord = currentCoordSnapshot[pt.stableTrackKey]
            val prevSeenMs = prevLastSeenByTrack[pt.stableTrackKey]
            val actualElapsedMs = if (prevSeenMs != null && pt.target.lastSeenMillis > prevSeenMs) {
                (pt.target.lastSeenMillis - prevSeenMs).coerceIn(15_000L, 600_000L)
            } else {
                90_000L
            }
            val segBearing = if (
                oldCoord != null &&
                GeoMath.distanceKm(oldCoord, newCoord) > 0.25 &&
                TargetFlightPhysics.isPlausibleStep(
                    from = oldCoord,
                    to = newCoord,
                    elapsedMillis = actualElapsedMs,
                    threatType = pt.target.threatType,
                    isReactiveFlag = pt.target.isReactiveUav,
                    speedOverrides = targetSpeedsByType,
                    knownSpeedKmh = pt.target.calculatedSpeedKmh.takeIf { it > 40 }
                )
            ) {
                prevCoordByTrack[pt.stableTrackKey] = oldCoord
                anyMoved = true
                TargetFlightPhysics.initialBearingDegrees(oldCoord, newCoord)
            } else {
                prevCoordByTrack.remove(pt.stableTrackKey)
                null
            }

            val oldHdg = currentHeadingSnapshot[pt.stableTrackKey]
            val targetHdg = pt.target.headingDegrees ?: segBearing
            if (targetHdg != null) {
                nextHeadings[pt.stableTrackKey] = targetHdg
                if (oldHdg != null && abs(TargetFlightPhysics.shortestAngleDelta(oldHdg, targetHdg)) > 2f) {
                    prevHeadingByTrack[pt.stableTrackKey] = oldHdg
                } else {
                    prevHeadingByTrack.remove(pt.stableTrackKey)
                }
            }
        }
        val uiNow = System.currentTimeMillis()
        for (pt in preparedTargets) {
            val key = pt.stableTrackKey
            if (key !in firstSeenUiMillisByTrack) {
                firstSeenUiMillisByTrack[key] = uiNow
            }
            val confirmSig = pt.target.lastSeenMillis * 31L + pt.target.corroboratingChannels.size.toLong()
            val prevSig = lastConfirmSigByTrack[key]
            if (prevSig != null && prevSig != confirmSig) {
                confirmPulseStartByTrack[key] = uiNow
            }
            lastConfirmSigByTrack[key] = confirmSig

            val t = pt.target
            val isStationary = t.isDowned ||
                t.isFalling ||
                t.isCircling ||
                t.isDirectionOnlyArrow ||
                t.status == com.example.data.model.TrackStatus.STALE ||
                t.threatType == com.example.data.model.ThreatType.ALL_CLEAR ||
                t.threatType == com.example.data.model.ThreatType.AIR_ALERT ||
                t.threatType == com.example.data.model.ThreatType.INFO
            flightStatesByTrack[key] = GameFlightSteering.applyTargetReport(
                existing = flightStatesByTrack[key],
                trackCoord = t.coordinate,
                headingDeg = t.headingDegrees ?: currentHeadingSnapshot[key],
                speedKmh = t.calculatedSpeedKmh,
                threatType = t.threatType,
                isReactive = t.isReactiveUav,
                isStationary = isStationary,
                lastReportMillis = t.lastSeenMillis,
                nowMillis = uiNow,
                speedOverrides = targetSpeedsByType
            )
        }
        flightStatesByTrack.keys.retainAll(nextSnapshot.keys)
        prevCoordByTrack.keys.retainAll(nextSnapshot.keys)
        prevHeadingByTrack.keys.retainAll(nextSnapshot.keys)
        firstSeenUiMillisByTrack.keys.retainAll(nextSnapshot.keys)
        lastConfirmSigByTrack.keys.retainAll(nextSnapshot.keys)
        confirmPulseStartByTrack.keys.retainAll(nextSnapshot.keys)
        currentCoordSnapshot.clear()
        currentCoordSnapshot.putAll(nextSnapshot)
        prevLastSeenByTrack.clear()
        prevLastSeenByTrack.putAll(nextLastSeen)
        currentHeadingSnapshot.clear()
        currentHeadingSnapshot.putAll(nextHeadings)

        // Independent per-track flight physics handles motion smoothly; keep glideAnim settled
        // so one target receiving a report never snaps other turning targets backward.
        if (anyMoved && animationQuality != AnimationQuality.OFF && animateTargetMotion) {
            flightTick.longValue = flightTick.longValue + 1L
        }
        glideAnim.snapTo(1f)
    }

    // Smooth ~30fps arcade/tactical flight steering loop (halves GPU/CPU pressure, zero recompositions!)
    LaunchedEffect(animateTargetMotion, animationQuality, economyModeEnabled, preparedTargets.isNotEmpty(), targetSpeedsByType) {
        if (!animateTargetMotion || animationQuality == AnimationQuality.OFF || economyModeEnabled || preparedTargets.isEmpty()) {
            return@LaunchedEffect
        }
        var lastNanos = 0L
        var frameCounter = 0
        val stride = if (animationQuality == AnimationQuality.LITE) 3 else 2
        while (true) {
            withFrameNanos { nowNanos ->
                if (lastNanos == 0L) {
                    lastNanos = nowNanos
                    return@withFrameNanos
                }
                val dtSec = ((nowNanos - lastNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.08f)
                lastNanos = nowNanos
                frameCounter++
                if (frameCounter % stride != 0) return@withFrameNanos
                val nowMs = System.currentTimeMillis()
                var anyActive = false
                for (st in flightStatesByTrack.values) {
                    val stepped = GameFlightSteering.step(st, (dtSec * stride).coerceAtMost(0.10f), nowMs, targetSpeedsByType)
                    if (stepped && st.currentCoord.lat.isFinite() && st.currentCoord.lon.isFinite()) {
                        anyActive = true
                    }
                }
                if (anyActive) {
                    flightTick.longValue = nowNanos
                }
            }
        }
    }

    LaunchedEffect(followedTargetId, preparedTargets, canvasSize) {
        if (followedTargetId != null && canvasSize.width > 0 && canvasSize.height > 0) {
            val followed = preparedTargets.firstOrNull { it.target.id == followedTargetId } ?: return@LaunchedEffect
            val targetZoom = zoomState.floatValue.coerceAtLeast(3.5f).coerceIn(MIN_CAMERA_ZOOM, MAX_CAMERA_ZOOM)
            val tx = lonToNormXDouble(followed.target.coordinate.lon)
            val ty = latToNormYDouble(followed.target.coordinate.lat)
            animateCameraToCenter(targetZoom, tx, ty)
        }
    }

    val homeCoord = remember(homeLocation) {
        TargetGeoParser.resolveHomeCoordinate(homeLocation)
    }
    val homeBeaconPlanar = remember(homeCoord) {
        homeCoord?.let { toPlanarOffset(it.lat, it.lon) }
    }
    val homeTagLayout = remember(homeLocation.displayLabel, textMeasurer) {
        if (homeLocation.isConfigured) {
            textMeasurer.measure(
                text = "ВИ: ${homeLocation.displayLabel}",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.2f.sp,
                    color = TextPrimary
                )
            )
        } else null
    }
    val ring15Label = remember(textMeasurer) {
        textMeasurer.measure(
            text = "15 км",
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 8.sp,
                color = RadarGreen.copy(alpha = 0.78f)
            )
        )
    }
    val customRadiusLabel = remember(customAlertRadiusKm, textMeasurer) {
        textMeasurer.measure(
            text = "${customAlertRadiusKm} км",
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 8.sp,
                color = RadarAmber.copy(alpha = 0.78f)
            )
        )
    }
    val preparedSavedPlaces = remember(savedPlaces, textMeasurer) {
        val placeStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.5.sp,
            color = TextPrimary
        )
        savedPlaces.mapNotNull { sp ->
            val c = TargetGeoParser.resolveHomeCoordinate(
                HomeLocation(sp.cityId, sp.raionId, sp.oblastId, sp.label)
            ) ?: return@mapNotNull null
            Triple(sp, toPlanarOffset(c.lat, c.lon), textMeasurer.measure(sp.label, placeStyle))
        }
    }
    val selectedHomeDistLayout = remember(selectedTargetId, preparedTargets, homeCoord, homeLocation, textMeasurer) {
        val sel = selectedTargetId?.let { id -> preparedTargets.firstOrNull { it.target.id == id } }
        if (sel != null && homeCoord != null && homeLocation.isConfigured) {
            val km = GeoMath.distanceKm(homeCoord, sel.target.coordinate).roundToInt()
            textMeasurer.measure(
                text = "$km км",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = TextPrimary
                )
            )
        } else null
    }

    val rulerLabelLayout = remember(rulerPointA, rulerPointB, textMeasurer) {
        if (rulerPointA != null && rulerPointB != null) {
            val km = GeoMath.distanceKm(rulerPointA, rulerPointB).roundToInt()
            val az = ((GeoMath.bearingDegrees(rulerPointA, rulerPointB).roundToInt() % 360) + 360) % 360
            val dir = compassDirectionShort(az.toFloat())
            textMeasurer.measure(
                text = "$km км • ${String.format(Locale.US, "%03d°", az)} $dir",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = TextPrimary
                )
            )
        } else null
    }

    LaunchedEffect(focusRequest, canvasSize) {
        if (focusRequest != null && canvasSize.width > 0 && canvasSize.height > 0) {
            val targetZoom = focusRequest.zoom.coerceIn(MIN_CAMERA_ZOOM, MAX_CAMERA_ZOOM)
            val tx = lonToNormXDouble(focusRequest.coordinate.lon)
            val ty = latToNormYDouble(focusRequest.coordinate.lat)
            animateCameraToCenter(targetZoom, tx, ty)
        }
    }

    LaunchedEffect(externalZoomTrigger) {
        if (externalZoomTrigger != 0f) {
            val next = (zoomState.floatValue * externalZoomTrigger).coerceIn(MIN_CAMERA_ZOOM, MAX_CAMERA_ZOOM)
            animateCameraToCenter(next, centerNormX.doubleValue, centerNormY.doubleValue)
        }
    }

    // Store animation states WITHOUT reading .value in Composable body!
    val infiniteTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulsePhaseState: State<Float> = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_phase"
    )
    val motionPhaseState: State<Float> = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 10_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "motion_phase"
    )

    // Keep latest callbacks/data in State holders so pointerInput(Unit) NEVER restarts mid-gesture
    val currentTargets by rememberUpdatedState(preparedTargets)
    val currentLayers by rememberUpdatedState(layers)
    val currentAnimateMotion by rememberUpdatedState(animateTargetMotion)
    val currentScaleFactor by rememberUpdatedState(scaleFactor)
    val currentOnTargetTap by rememberUpdatedState(onTargetTap)
    val currentOnCityTap by rememberUpdatedState(onCityTap)
    val currentOnRaionTap by rememberUpdatedState(onRaionTap)
    val currentOnOblastTap by rememberUpdatedState(onOblastTap)
    val currentOnEmptyTap by rememberUpdatedState(onEmptyTap)
    val currentOnZoomChanged by rememberUpdatedState(onZoomChanged)
    val currentIsRulerActive by rememberUpdatedState(isRulerActive)
    val currentOnRulerTap by rememberUpdatedState(onRulerTap)
    val currentOnBreakFollowMode by rememberUpdatedState(onBreakFollowMode)
    val currentShelters by rememberUpdatedState(preparedShelters)
    val currentOnShelterTap by rememberUpdatedState(onShelterTap)
    val currentOnViewportChanged by rememberUpdatedState(onViewportChanged)
    val currentOnBearingChanged by rememberUpdatedState(onBearingChanged)

    LaunchedEffect(canvasSize, zoomState.floatValue, centerNormX.doubleValue, centerNormY.doubleValue) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        delay(280L)
        val z = zoomState.floatValue
        val proj = computeProjectionDouble(
            Size(canvasSize.width.toFloat(), canvasSize.height.toFloat()),
            z,
            centerNormX.doubleValue,
            centerNormY.doubleValue
        )
        val tl = GeoMath.unprojectNormalized(
            proj.viewportPlanar.left,
            proj.viewportPlanar.top / MERCATOR_HEIGHT_RATIO
        )
        val br = GeoMath.unprojectNormalized(
            proj.viewportPlanar.right,
            proj.viewportPlanar.bottom / MERCATOR_HEIGHT_RATIO
        )
        currentOnViewportChanged(
            minOf(tl.lat, br.lat),
            minOf(tl.lon, br.lon),
            maxOf(tl.lat, br.lat),
            maxOf(tl.lon, br.lon),
            z
        )
    }

    // Pre-created PathEffects
    val dashSelection = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) }
    val dashHomeRing1 = remember { PathEffect.dashPathEffect(floatArrayOf(7f, 6f)) }
    val dashHomeRing2 = remember { PathEffect.dashPathEffect(floatArrayOf(9f, 8f)) }
    val dashTether = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) }
    val dashUnconfirmed = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f)) }

    val themeMode = MapThemeMode.DARK_TACTICAL
    val isVirazh = false
    val isLowLight = false
    val isSatellite = layers.showSatelliteBase
    val isLight = isLightTheme
    val isDarkSatellite = isSatellite && !isLight
    // All primary map layers (Dark Satellite, Street Map, Carto Dark) work keyless out of the box
    val hasMapTilerKey = mapTilerApiKey.isNotBlank()
    val useOsmTiles = layers.showSatelliteBase || layers.showOsmBaseMap
    val isBuildingsMap = layers.showOsmBaseMap && !isSatellite
    val tileStyle = when {
        isDarkSatellite -> TileStyle.DARK_SATELLITE
        isSatellite -> TileStyle.SATELLITE
        layers.showOsmBaseMap && hasMapTilerKey && isLight -> TileStyle.MAPTILER_LIGHT
        layers.showOsmBaseMap && hasMapTilerKey -> TileStyle.MAPTILER_DARK
        isBuildingsMap && isLight -> TileStyle.BUILDINGS_LIGHT
        isBuildingsMap -> TileStyle.BUILDINGS_DARK
        isLight -> TileStyle.LIGHT
        else -> TileStyle.DARK
    }
    LaunchedEffect(osmTileEngine, tileStyle, useOsmTiles, economyModeEnabled) {
        if (useOsmTiles) {
            osmTileEngine.prefetchUkraineOverview(tileStyle, economyModeEnabled)
        }
    }
    val preparedAlerts = remember(airAlerts) {
        val obLevels = HashMap<String, com.example.data.model.AirAlertLevel>(32)
        val rLevels = HashMap<String, com.example.data.model.AirAlertLevel>(64)
        for (rec in airAlerts.values) {
            if (!rec.active) continue
            if (rec.raionId == null) {
                val cur = obLevels[rec.oblastId]
                if (cur == null || rec.alertLevel == com.example.data.model.AirAlertLevel.RED) {
                    obLevels[rec.oblastId] = rec.alertLevel
                }
            } else {
                val cur = rLevels[rec.raionId]
                if (cur == null || rec.alertLevel == com.example.data.model.AirAlertLevel.RED) {
                    rLevels[rec.raionId] = rec.alertLevel
                }
            }
        }
        PreparedAlertState(obLevels, rLevels)
    }
    val useDarkBuildingsFilter = tileStyle == TileStyle.BUILDINGS_DARK
    val containerBg = if (isLight) Color(0xFFF3F5F8) else Color(0xFF0A0F18)
    val themeWater = if (isLight) Color(0xFFE7EDF4) else Color(0xFF070C14)
    val themeLand = if (isLight) Color(0xFFFFFFFF) else Color(0xFF101722)
    val themeGrid = if (isLight) LightMapGridStroke else MapGridStroke
    val themeOblastStroke = if (isLight) Color(0xFF475569) else Color(0x9E94A3B8)
    val themeRaionStroke = if (isLight) Color(0x6B64748B) else Color(0x5594A3B8)
    val themeAlertAlphaMul = 1.0f
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(containerBg)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, gestureZoom, rotation ->
                    if (abs(pan.x) > 3f || abs(pan.y) > 3f) {
                        currentOnBreakFollowMode()
                    }
                    val oldZoom = zoomState.floatValue
                    val newZoom = (oldZoom * gestureZoom).coerceIn(MIN_CAMERA_ZOOM, MAX_CAMERA_ZOOM)
                    val baseScale = min(size.width.toFloat(), size.height.toFloat() * 1.18f).toDouble().coerceAtLeast(1.0)
                    val oldTotal = baseScale * oldZoom.toDouble()
                    val newTotal = baseScale * newZoom.toDouble()
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Update bearing if user rotates with two fingers
                    val prevBearing = bearingState.floatValue
                    val nextBearing = if (abs(rotation) > 0.35f) {
                        ((prevBearing + rotation) % 360f + 360f) % 360f
                    } else prevBearing
                    if (nextBearing != prevBearing) {
                        bearingState.floatValue = nextBearing
                        currentOnBearingChanged(nextBearing)
                    }

                    // Transform pan & centroid delta into unrotated map space
                    val unrotPan = rotatePoint(pan, Offset.Zero, -nextBearing)
                    val unrotCentroid = rotatePoint(centroid - center, Offset.Zero, -nextBearing)

                    val anchorNx = centerNormX.doubleValue + (unrotCentroid.x.toDouble() / oldTotal)
                    val anchorNy = centerNormY.doubleValue + (unrotCentroid.y.toDouble() / (oldTotal * MERCATOR_HEIGHT_RATIO.toDouble()))

                    val rawNx = anchorNx - ((unrotCentroid.x.toDouble() + unrotPan.x.toDouble()) / newTotal)
                    val rawNy = anchorNy - ((unrotCentroid.y.toDouble() + unrotPan.y.toDouble()) / (newTotal * MERCATOR_HEIGHT_RATIO.toDouble()))
                    val (clampedNx, clampedNy) = clampCenterNorm(rawNx, rawNy)

                    zoomState.floatValue = newZoom
                    centerNormX.doubleValue = clampedNx
                    centerNormY.doubleValue = clampedNy
                    currentOnZoomChanged(newZoom)
                }
            }
            .pointerInput(staticGeo) {
                detectTapGestures(
                    onDoubleTap = { rawTap ->
                        val curZ = zoomState.floatValue
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val tap = rotatePoint(rawTap, center, -bearingState.floatValue)
                        val nextZoom = when {
                            curZ < 3.0f -> 5.0f
                            curZ < 14.0f -> 22.0f
                            curZ < 90.0f -> 160.0f
                            curZ < 800.0f -> 1800.0f
                            else -> 1.00f
                        }
                        if (nextZoom <= 1.05f) {
                            animScope.launch { animateCameraToCenter(1.00f, 0.5, 0.5) }
                        } else {
                            val baseScale = min(size.width.toFloat(), size.height.toFloat() * 1.18f).toDouble().coerceAtLeast(1.0)
                            val oldTotal = baseScale * curZ.toDouble()
                            val newTotal = baseScale * nextZoom.toDouble()
                            val dx = (tap.x - center.x).toDouble()
                            val dy = (tap.y - center.y).toDouble()
                            val anchorNx = centerNormX.doubleValue + dx / oldTotal
                            val anchorNy = centerNormY.doubleValue + dy / (oldTotal * MERCATOR_HEIGHT_RATIO.toDouble())
                            val targetNx = anchorNx - dx / newTotal
                            val targetNy = anchorNy - dy / (newTotal * MERCATOR_HEIGHT_RATIO.toDouble())
                            animScope.launch { animateCameraToCenter(nextZoom, targetNx, targetNy) }
                        }
                    },
                    onTap = { rawTap ->
                        val curZ = zoomState.floatValue
                        val sizeF = Size(size.width.toFloat(), size.height.toFloat())
                        val center = Offset(sizeF.width / 2f, sizeF.height / 2f)
                        val tap = rotatePoint(rawTap, center, -bearingState.floatValue)
                        val proj = computeProjectionDouble(sizeF, curZ, centerNormX.doubleValue, centerNormY.doubleValue)
                        val totalScaleD = proj.totalScale.toDouble()

                        fun screenOfLatLon(coord: LatLon): Offset {
                            val nx = lonToNormXDouble(coord.lon)
                            val ny = latToNormYDouble(coord.lat)
                            return Offset(
                                x = center.x + ((nx - centerNormX.doubleValue) * totalScaleD).toFloat(),
                                y = center.y + ((ny - centerNormY.doubleValue) * MERCATOR_HEIGHT_RATIO.toDouble() * totalScaleD).toFloat()
                            )
                        }

                        if (currentIsRulerActive && currentOnRulerTap != null) {
                            val planar = proj.toPlanar(tap)
                            val geo = GeoMath.unprojectNormalized(planar.x, planar.y / MERCATOR_HEIGHT_RATIO)
                            currentOnRulerTap?.invoke(geo)
                            return@detectTapGestures
                        }

                        val hitRadius = 60f * currentScaleFactor.coerceAtLeast(1.0f)
                        val glideNow = glideAnim.value.coerceIn(0f, 1f)

                        fun distanceToTarget(pt: PreparedTarget): Float {
                            // 1. Live animated/extrapolated position (exact match to rendered icon even if it flew far ahead!)
                            val livePos = renderedTargetPositions[pt.stableTrackKey]
                            val liveDist = livePos?.let { hypot(tap.x - it.x, tap.y - it.y) } ?: Float.MAX_VALUE
                            // 2. Fallback to last reported/interpolated coordinate
                            val prevCoord = prevCoordByTrack[pt.stableTrackKey]
                            val dispCoord = if (glideNow < 0.999f && prevCoord != null) {
                                LatLon(
                                    lat = prevCoord.lat + (pt.target.coordinate.lat - prevCoord.lat) * glideNow,
                                    lon = prevCoord.lon + (pt.target.coordinate.lon - prevCoord.lon) * glideNow
                                )
                            } else {
                                pt.target.coordinate
                            }
                            val anchorPos = screenOfLatLon(dispCoord)
                            val anchorDist = hypot(tap.x - anchorPos.x, tap.y - anchorPos.y)
                            return minOf(liveDist, anchorDist)
                        }

                        val hitTarget = currentTargets
                            .map { pt -> pt to distanceToTarget(pt) }
                            .filter { (_, dist) -> dist < hitRadius }
                            .minByOrNull { (_, dist) -> dist }
                            ?.first
                        if (hitTarget != null) {
                            currentOnTargetTap(hitTarget.target)
                            return@detectTapGestures
                        }

                        if (currentLayers.showShelters && curZ >= 1.40f && currentShelters.isNotEmpty()) {
                            val shelterHitRadius = 42f * currentScaleFactor.coerceAtLeast(1.0f)
                            val hitShelter = currentShelters.minByOrNull { (_, spPlanar) ->
                                val sc = proj.toScreen(spPlanar)
                                hypot(tap.x - sc.x, tap.y - sc.y)
                            }?.takeIf { (_, spPlanar) ->
                                val sc = proj.toScreen(spPlanar)
                                hypot(tap.x - sc.x, tap.y - sc.y) < shelterHitRadius
                            }
                            if (hitShelter != null) {
                                currentOnShelterTap(hitShelter.first)
                                return@detectTapGestures
                            }
                        }

                        val geo = staticGeo
                        val planarTap = proj.toPlanar(tap)
                        if (geo != null) {
                            // Check standalone Kyiv City FIRST so surrounding Kyiv Oblast raions/polygon never swallow taps inside Kyiv
                            val hitKyivCity = geo.orderedOblasts.firstOrNull { po ->
                                po.oblast.id == "kyiv_city" &&
                                    containsAnyPlanar(po.planarRings, po.bounds, planarTap)
                            }
                            if (hitKyivCity != null) {
                                currentOnOblastTap(hitKyivCity.oblast)
                                return@detectTapGestures
                            }

                            if (currentLayers.showRaionBorders) {
                                // Skip kyiv_city districts so individual Kyiv districts never highlight or capture taps
                                val hitRaion = geo.raions.firstOrNull { pr ->
                                    pr.raion.oblastId != "kyiv_city" &&
                                        containsAnyPlanar(pr.planarRings, pr.bounds, planarTap)
                                }
                                if (hitRaion != null) {
                                    currentOnRaionTap(hitRaion.raion)
                                    return@detectTapGestures
                                }
                            }

                            val hitOblast = geo.orderedOblasts.asReversed().firstOrNull { po ->
                                containsAnyPlanar(po.planarRings, po.bounds, planarTap)
                            }
                            if (hitOblast != null) {
                                currentOnOblastTap(hitOblast.oblast)
                            } else {
                                currentOnEmptyTap()
                            }
                        } else {
                            currentOnEmptyTap()
                        }
                    }
                )
            }
    ) {
        // LAYER 1: Isolated hardware-accelerated layer for Web Mercator Tiles + Cartographic Vectors
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer()) {
            val geo = staticGeo ?: return@Canvas
            val z = zoomState.floatValue
            val bearing = bearingState.floatValue
            val cNx = centerNormX.doubleValue
            val cNy = centerNormY.doubleValue
            val proj = computeProjectionDouble(size, z, cNx, cNy)
            val invScale = 1f / proj.totalScale
            val vp = proj.viewportPlanar
            @Suppress("UNUSED_VARIABLE")
            val tileRev = tileVersion

            withTransform({
                if (abs(bearing) > 0.05f) {
                    rotate(degrees = bearing, pivot = Offset(size.width / 2f, size.height / 2f))
                }
            }) {
                // 0. Live Web Mercator Tiles (Double-precision placement for zero jitter at z=19..20)
                if (useOsmTiles) {
                    val baseScaleD = min(size.width, size.height * 1.18f).toDouble().coerceAtLeast(1.0)
                    val totalScaleD = baseScaleD * z.toDouble()
                    val lonSpanFrac = (MAP_MAX_LON - MAP_MIN_LON) / 360.0
                    val exactZoom = log2((totalScaleD / lonSpanFrac) / 256.0)
                    val tileZ = exactZoom.roundToInt().coerceIn(OsmTileEngine.MIN_TILE_ZOOM, OsmTileEngine.MAX_RENDER_ZOOM)
                    val numTilesD = 2.0.pow(tileZ.toDouble())
                    val maxIdx = (1 shl tileZ) - 1
                    val tileWorldPxD = (totalScaleD / lonSpanFrac) / numTilesD

                    val centerLon = normXToLonDouble(cNx)
                    val centerLat = normYToLatDouble(cNy)
                    val centerTileX = OsmTileEngine.lonToExactTileX(centerLon, tileZ)
                    val centerTileY = OsmTileEngine.latToExactTileY(centerLat, tileZ)

                    // Account for rotation diagonal coverage so corners never show blank strips
                    val halfSpan = if (abs(bearing) > 1f) hypot(size.width, size.height).toDouble() * 0.56 else maxOf(size.width, size.height).toDouble() * 0.56
                    val halfW = (if (abs(bearing) > 1f) halfSpan else size.width.toDouble() * 0.55) / tileWorldPxD
                    val halfH = (if (abs(bearing) > 1f) halfSpan else size.height.toDouble() * 0.55) / tileWorldPxD
                    val minTx = floor(centerTileX - halfW).toInt().coerceIn(0, maxIdx)
                    val maxTx = floor(centerTileX + halfW).toInt().coerceIn(0, maxIdx)
                    val minTy = floor(centerTileY - halfH).toInt().coerceIn(0, maxIdx)
                    val maxTy = floor(centerTileY + halfH).toInt().coerceIn(0, maxIdx)
                    val cx = size.width.toDouble() / 2.0
                    val cy = size.height.toDouble() / 2.0

                    // Tell tile loader the active viewport so stale off-screen requests cancel fast
                    osmTileEngine.updateViewport(tileStyle, tileZ, minTx, maxTx, minTy, maxTy)

                    // Draw sea backdrop behind unloaded tiles
                    drawRect(color = containerBg, size = size)
                    val activeTileFilter = when {
                        isDarkSatellite -> darkSatelliteFilter
                        useDarkBuildingsFilter -> darkBuildingsFilter
                        else -> null
                    }
                    val tileAlpha = if (isSatellite) 0.96f else 0.98f

                    for (txIdx in minTx..maxTx) {
                        for (tyIdx in minTy..maxTy) {
                            val match = osmTileEngine.getTileOrAncestor(
                                style = tileStyle,
                                z = tileZ,
                                x = txIdx,
                                y = tyIdx,
                                economyMode = economyModeEnabled
                            ) ?: continue
                            val leftPx = (cx + (txIdx.toDouble() - centerTileX) * tileWorldPxD).floorToIntSafe()
                            val topPx = (cy + (tyIdx.toDouble() - centerTileY) * tileWorldPxD).floorToIntSafe()
                            val rightPx = (cx + ((txIdx + 1).toDouble() - centerTileX) * tileWorldPxD).ceilToIntSafe()
                            val bottomPx = (cy + ((tyIdx + 1).toDouble() - centerTileY) * tileWorldPxD).ceilToIntSafe()
                            val dstW = (rightPx - leftPx).coerceAtLeast(1)
                            val dstH = (bottomPx - topPx).coerceAtLeast(1)
                            drawImage(
                                image = match.tile.bitmap,
                                srcOffset = match.srcOffset,
                                srcSize = match.srcSize,
                                dstOffset = IntOffset(leftPx, topPx),
                                dstSize = IntSize(dstW, dstH),
                                alpha = tileAlpha,
                                colorFilter = activeTileFilter,
                                filterQuality = FilterQuality.Low
                            )
                        }
                    }
                    // Subtle scrim on satellite/buildings layer so borders, city names & alert fills stay ultra-legible
                    if (isDarkSatellite) {
                        drawRect(color = Color(0x22040812), size = size)
                    } else if (useDarkBuildingsFilter) {
                        drawRect(color = Color(0x14040A14), size = size)
                    } else if (isSatellite) {
                        drawRect(color = Color(0x18060B14), size = size)
                    }
                }

                // Transform-space vector geometry (skip heavy base fills when live tiles are active)
                if (z <= 28f || !useOsmTiles) withTransform({
                    translate(proj.tx, proj.ty)
                    scale(proj.totalScale, proj.totalScale, Offset.Zero)
                }) {
                    if (!useOsmTiles) {
                        // 1. Tactical Sea basin gradient
                        drawPath(
                            path = geo.seaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(themeWater, containerBg),
                                startY = MERCATOR_HEIGHT_RATIO * 0.45f,
                                endY = MERCATOR_HEIGHT_RATIO * 1.48f
                            )
                        )
                        // Clean borders-only backdrop: skip neighbor strokes, grid, and rivers per user request
                        // 4. Unified Landmass Base Fill
                        if (geo.hasOsmOblastPolygons) {
                            geo.oblasts.forEach { po ->
                                if (po.oblast.id != "kyiv_city" && vp.overlaps(po.bounds)) {
                                    drawPath(path = po.path, color = themeLand)
                                }
                            }
                            geo.oblasts.firstOrNull { it.oblast.id == "kyiv_city" }?.let { kyivPo ->
                                if (vp.overlaps(kyivPo.bounds)) {
                                    drawPath(path = kyivPo.path, color = themeLand)
                                }
                            }
                        } else {
                            drawPath(
                                path = geo.nationalBorderPath,
                                color = Color(0x5522C55E),
                                style = Stroke(width = 6f * invScale, join = StrokeJoin.Round)
                            )
                            drawPath(
                                path = geo.nationalBorderPath,
                                color = themeLand
                            )
                        }
                    }

                val fillAlphaScale = when {
                    isSatellite -> 0.68f
                    useOsmTiles && isLight -> 0.62f
                    useOsmTiles -> 0.72f
                    else -> 1.0f
                }

                val independentAlertColor = parseHexAlertColor(alertFillColorHex)
                val yellowAlertColor = parseHexAlertColor(yellowAlertFillColorHex)
                val independentBaseAlpha = alertFillOpacity.coerceIn(0.08f, 0.65f)
                val oblastWideLevels = preparedAlerts.oblastWideLevels
                val raionLevels = preparedAlerts.raionLevels
                fun alertColorFor(level: com.example.data.model.AirAlertLevel?): Color {
                    return if (level == com.example.data.model.AirAlertLevel.YELLOW) yellowAlertColor else independentAlertColor
                }
                val staleHatchColor = Color(0xFFF59E0B).copy(alpha = if (isLight) 0.42f else 0.34f)
                val strokeRaionNeutral = Stroke(width = 0.88f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeRaionParentAlert = Stroke(width = 1.0f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeRaionWatch = Stroke(width = 1.8f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeRaionAlert = Stroke(width = 1.9f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeRaionEmphasis = Stroke(width = 2.3f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeOblastNeutral = Stroke(width = 1.45f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeOblastWatch = Stroke(width = 2.0f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeOblastAlert = Stroke(width = 2.2f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeOblastSelected = Stroke(width = 2.6f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)

                // 5. Independent Oblast Alert Fills (kyiv_city is rendered separately ABOVE raions as a standalone city!)
                run {
                    geo.oblasts.forEach { po ->
                        val obId = po.oblast.id
                        if (obId == "kyiv_city") return@forEach
                        if (!vp.overlaps(po.bounds)) return@forEach
                        val isSelected = obId == selectedOblastId
                        val obLevel = oblastWideLevels[obId]
                        val isOblastWideAlert = obLevel != null
                        val renderOblastAlert = !layers.showRaionBorders || isOblastWideAlert
                        val obAlertColor = alertColorFor(obLevel)
                        val baseFill = when {
                            renderOblastAlert && isOblastWideAlert ->
                                obAlertColor.copy(alpha = if (obLevel == com.example.data.model.AirAlertLevel.YELLOW) (independentBaseAlpha * 0.92f).coerceIn(0.10f, 0.55f) else independentBaseAlpha)
                            isSelected -> RadarAmber.copy(alpha = 0.22f)
                            else -> Color.Transparent
                        }
                        if (baseFill != Color.Transparent) {
                            val minActiveAlpha = if (obLevel == com.example.data.model.AirAlertLevel.YELLOW) {
                                if (isLight) 0.14f else 0.16f
                            } else {
                                if (isLight) 0.15f else 0.18f
                            }
                            val finalColor = if (isSelected) {
                                baseFill
                            } else {
                                baseFill.copy(alpha = (baseFill.alpha * fillAlphaScale).coerceAtLeast(minActiveAlpha))
                            }
                            drawPath(path = po.path, color = finalColor)
                            if (isOblastWideAlert && isAlertSourceStale && !isSelected) {
                                drawStaleAlertHatching(po.path, po.bounds, staleHatchColor, invScale)
                            }
                        }
                    }
                }

                // 6. Independent Per-Raion Alert Fills & Raion Grid (Kyiv City internal districts are NEVER rendered on map)
                if (layers.showRaionBorders) {
                    geo.raions.forEach { pr ->
                        if (pr.raion.oblastId == "kyiv_city") return@forEach
                        if (!vp.overlaps(pr.bounds)) return@forEach
                        val isSelected = pr.raion.id == selectedRaionId
                        val isWatchlisted = watchlistKeys.contains("raion:${pr.raion.id}")
                        val rLevel = raionLevels[pr.raion.id]
                        val pLevel = oblastWideLevels[pr.raion.oblastId]
                        val isRaionAlertActive = rLevel != null
                        val isParentOblastAlert = pLevel != null
                        val effectiveRaionLevel = when {
                            rLevel == com.example.data.model.AirAlertLevel.RED || pLevel == com.example.data.model.AirAlertLevel.RED -> com.example.data.model.AirAlertLevel.RED
                            rLevel != null -> rLevel
                            else -> pLevel
                        }
                        val showAlertOnRaion = isRaionAlertActive || isParentOblastAlert
                        val rAlertColor = alertColorFor(effectiveRaionLevel)

                        if (showAlertOnRaion || isSelected) {
                            val baseRFill = when {
                                isSelected -> RadarAmber.copy(alpha = 0.24f)
                                isRaionAlertActive && (pLevel == null || effectiveRaionLevel != pLevel) ->
                                    rAlertColor.copy(alpha = if (effectiveRaionLevel == com.example.data.model.AirAlertLevel.YELLOW) (independentBaseAlpha * 0.92f).coerceIn(0.10f, 0.55f) else independentBaseAlpha)
                                else -> Color.Transparent // parent oblast fill already covers it cleanly without double-alpha
                            }
                            if (baseRFill != Color.Transparent) {
                                val minActiveAlpha = if (effectiveRaionLevel == com.example.data.model.AirAlertLevel.YELLOW) {
                                    if (isLight) 0.14f else 0.16f
                                } else {
                                    if (isLight) 0.15f else 0.18f
                                }
                                val finalColor = if (isSelected) {
                                    baseRFill
                                } else {
                                    baseRFill.copy(alpha = (baseRFill.alpha * fillAlphaScale).coerceAtLeast(minActiveAlpha))
                                }
                                drawPath(path = pr.path, color = finalColor)
                                if (isRaionAlertActive && isAlertSourceStale && !isSelected) {
                                    drawStaleAlertHatching(pr.path, pr.bounds, staleHatchColor, invScale)
                                }
                            }
                        }

                        val isHomeRaion = homeLocation.raionId == pr.raion.id
                        val neutralAlpha = if (z < 1.30f) 0.58f else 0.74f
                        val baseRaionStroke = themeRaionStroke
                        val strokeColor = when {
                            isSelected -> RadarAmber
                            isHomeRaion && !showAlertOnRaion -> RadarGreen
                            isWatchlisted -> RadarCyan
                            showAlertOnRaion && isAlertSourceStale -> Color(0xDDF59E0B)
                            isRaionAlertActive -> rAlertColor.copy(alpha = 0.92f)
                            isParentOblastAlert -> alertColorFor(pLevel).copy(alpha = 0.45f)
                            else -> baseRaionStroke.copy(alpha = neutralAlpha)
                        }
                        val raionStroke = when {
                            isSelected || isHomeRaion -> strokeRaionEmphasis
                            isWatchlisted -> strokeRaionWatch
                            isRaionAlertActive -> strokeRaionAlert
                            isParentOblastAlert -> strokeRaionParentAlert
                            else -> strokeRaionNeutral
                        }
                        drawPath(
                            path = pr.path,
                            color = strokeColor,
                            style = raionStroke
                        )
                    }
                }

                // 7b. Prepared Rivers & Major Highways overlays (when toggled on)
                if (layers.showRiversAndGrid && !useOsmTiles && geo.rivers.isNotEmpty()) {
                    val riverColor = if (isLight) Color(0x663B82F6) else Color(0x5538BDF8)
                    geo.rivers.forEach { (isMajor, riverPath) ->
                        drawPath(
                            path = riverPath,
                            color = riverColor,
                            style = Stroke(
                                width = (if (isMajor) 1.7f else 1.0f) * invScale,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
                if (layers.showHighways && geo.highwayPaths.isNotEmpty()) {
                    drawHighwaysLayer(
                        highwayPaths = geo.highwayPaths,
                        invScale = invScale,
                        isVirazh = isVirazh
                    )
                }

                // 8. Oblast Borders (draw surrounding oblasts first, then standalone Kyiv City enclave crisply ON TOP)
                if (layers.showOblastBorders || (layers.showNationalBorder && geo.hasOsmOblastPolygons)) {
                    geo.orderedOblasts.forEach { po ->
                        if (po.oblast.id == "kyiv_city") return@forEach
                        if (!vp.overlaps(po.bounds)) return@forEach
                        val isSelected = po.oblast.id == selectedOblastId
                        val isWatchlisted = watchlistKeys.contains("oblast:${po.oblast.id}")
                        val obLevel = oblastWideLevels[po.oblast.id]
                        val isObAlert = obLevel != null
                        val strokeColor = when {
                            isSelected -> RadarAmber
                            isWatchlisted -> RadarCyan
                            isObAlert && isAlertSourceStale -> Color(0xDDF59E0B)
                            isObAlert -> alertColorFor(obLevel).copy(alpha = 0.92f)
                            else -> themeOblastStroke
                        }
                        val oblastStroke = when {
                            isSelected -> strokeOblastSelected
                            isObAlert -> strokeOblastAlert
                            isWatchlisted -> strokeOblastWatch
                            else -> strokeOblastNeutral
                        }
                        drawPath(
                            path = po.path,
                            color = strokeColor,
                            style = oblastStroke
                        )
                    }
                }

                // 8b. Standalone Kyiv City enclave: independent fill + razor-sharp double-layered border above Kyiv Oblast
                geo.orderedOblasts.firstOrNull { it.oblast.id == "kyiv_city" }?.let { kyivPo ->
                    if (vp.overlaps(kyivPo.bounds)) {
                        val isKyivSelected = selectedOblastId == "kyiv_city" || selectedCityId == "kyiv"
                        val isKyivWatchlisted = watchlistKeys.contains("oblast:kyiv_city") || watchlistKeys.contains("city:kyiv")
                        val kyivLevel = oblastWideLevels["kyiv_city"]
                        val isKyivAlert = kyivLevel != null
                        val kyivAlertColor = alertColorFor(kyivLevel)

                        // Isolate Kyiv's base surface from surrounding Kyiv Oblast alert tint / raion grid
                        if (!useOsmTiles) {
                            drawPath(path = kyivPo.path, color = themeLand)
                        } else if (!isKyivAlert && !isKyivSelected) {
                            drawPath(
                                path = kyivPo.path,
                                color = if (isLight) Color(0x28FFFFFF) else Color(0x2A0B1220)
                            )
                        }

                        val kyivFill = when {
                            isKyivAlert -> kyivAlertColor.copy(
                                alpha = if (kyivLevel == com.example.data.model.AirAlertLevel.YELLOW) {
                                    (independentBaseAlpha * 1.05f).coerceIn(0.16f, 0.60f)
                                } else {
                                    (independentBaseAlpha * 1.12f).coerceIn(0.18f, 0.64f)
                                }
                            )
                            isKyivSelected -> RadarAmber.copy(alpha = 0.28f)
                            else -> Color.Transparent
                        }
                        if (kyivFill != Color.Transparent) {
                            val finalKyivFill = if (isKyivSelected) kyivFill else kyivFill.copy(alpha = (kyivFill.alpha * fillAlphaScale).coerceAtLeast(if (isSatellite) 0.16f else 0.14f))
                            drawPath(path = kyivPo.path, color = finalKyivFill)
                            if (isKyivAlert && isAlertSourceStale && !isKyivSelected) {
                                drawStaleAlertHatching(kyivPo.path, kyivPo.bounds, staleHatchColor, invScale)
                            }
                        }

                        // Sharp double-layered boundary halo + crisp inner stroke so Kyiv pops distinctly from Kyiv Oblast
                        val kyivHaloColor = if (isLight && !isSatellite) Color(0x88FFFFFF) else Color(0xCC060A12)
                        val kyivInnerStrokeColor = when {
                            isKyivSelected -> RadarAmber
                            isKyivAlert && isAlertSourceStale -> Color(0xFFF59E0B)
                            isKyivAlert -> kyivAlertColor
                            isKyivWatchlisted -> RadarCyan
                            isLight && !isSatellite -> Color(0xFF0F172A)
                            else -> Color(0xFFF8FAFC)
                        }
                        drawPath(
                            path = kyivPo.path,
                            color = kyivHaloColor,
                            style = Stroke(width = 4.0f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = kyivPo.path,
                            color = kyivInnerStrokeColor,
                            style = Stroke(
                                width = (if (isKyivSelected || isKyivAlert) 2.5f else 2.0f) * invScale,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }

                // 9. Clean National Border (use offline border only when OSM geoBoundaries ADM1 is not loaded)
                if (layers.showNationalBorder && !geo.hasOsmOblastPolygons) {
                    drawPath(
                        path = geo.nationalBorderPath,
                        color = if (isLight) Color(0x331E293B) else Color(0x990A0B0E),
                        style = Stroke(width = 3.2f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = geo.nationalBorderPath,
                        color = when {
                            isVirazh -> VirazhBorderNational
                            isLight -> LightMapNationalBorderStroke
                            else -> MapNationalBorderStroke
                        },
                        style = Stroke(width = 1.65f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // Screen-space lazy-cached text labels (measured only when visible on screen!)
            if (layers.showRiversAndGrid && z >= 1.35f) {
                geo.latGridLines.forEach { (p1, _, labelText) ->
                    val s1 = proj.toScreen(p1)
                    if (s1.y in 120f..(size.height - 120f)) {
                        val layout = getStaticLabelLayout("grid:$labelText", labelText, gridStyle)
                        drawText(
                            layout,
                            color = if (isVirazh) Color(0x9934D399) else Color.Unspecified,
                            topLeft = Offset(8.dp.toPx(), s1.y - layout.size.height - 2f)
                        )
                    }
                }
                geo.lonGridLines.forEach { (_, p2, labelText) ->
                    val s2 = proj.toScreen(p2)
                    if (s2.x in 36f..(size.width - 48f)) {
                        val layout = getStaticLabelLayout("grid:$labelText", labelText, gridStyle)
                        drawText(
                            layout,
                            color = if (isVirazh) Color(0x9934D399) else Color.Unspecified,
                            topLeft = Offset(s2.x + 4f, size.height - 134.dp.toPx())
                        )
                    }
                }
            }

            if (layers.showHighways && z >= 1.25f) {
                val hwAccent = if (isVirazh) RadarGreen else RadarCyan
                geo.highwayAnchors.forEach { (code, planarPos) ->
                    val sp = proj.toScreen(planarPos)
                    if (isInsideCanvas(sp, size, 40f)) {
                        val layout = getStaticLabelLayout("hw:$code", code, highwayTagStyle)
                        drawCachedPillTag(
                            layout = layout,
                            anchor = sp,
                            accentColor = hwAccent,
                            scale = 0.78f
                        )
                    }
                }
            }

            if (layers.showApproachCorridors && approachCorridors.isNotEmpty()) {
                val kyivCoord = LatLon(50.4501, 30.5234)
                val kyivScreen = proj.toScreen(geo.kyivCenterPlanar)
                val refScreen = proj.toScreen(toPlanarOffset(kyivCoord.lat, kyivCoord.lon + 0.5))
                val refKm = GeoMath.distanceKm(kyivCoord, LatLon(kyivCoord.lat, kyivCoord.lon + 0.5))
                val pxPerKm = if (refKm > 0.1) hypot(refScreen.x - kyivScreen.x, refScreen.y - kyivScreen.y) / refKm.toFloat() else 0f
                drawApproachCorridorsLayer(
                    corridors = approachCorridors,
                    kyivScreen = kyivScreen,
                    pxPerKm = pxPerKm,
                    isVirazh = isVirazh,
                    dashEffect = dashTether
                ) { text ->
                    getStaticLabelLayout("corridor:$text", text, highwayTagStyle)
                }
            }

            if (!useOsmTiles) {
                if (z >= 1.20f) {
                    val nbLabelColor = when {
                        isVirazh -> Color(0x6634D399)
                        isLight -> LightMapTextMuted.copy(alpha = 0.65f)
                        else -> null
                    }
                    geo.neighborLabels.forEach { item ->
                        val sp = proj.toScreen(item.planarPos)
                        if (isInsideCanvas(sp, size, 90f)) {
                            val layout = getStaticLabelLayout("nb:${item.name}", item.name, neighborStyle)
                            drawPreMeasuredCenteredLabel(layout, sp, nbLabelColor)
                        }
                    }
                }

                val seaLblColor = when {
                    isVirazh -> Color(0x552DD4BF)
                    isLight -> LightMapTextMuted.copy(alpha = 0.55f)
                    else -> null
                }
                val bsScreen = proj.toScreen(geo.blackSeaPos)
                if (isInsideCanvas(bsScreen, size, 120f)) {
                    val layout = getStaticLabelLayout("sea:black", "ЧОРНЕ МОРЕ", seaStyle)
                    drawPreMeasuredCenteredLabel(layout, bsScreen, seaLblColor)
                }
                val azScreen = proj.toScreen(geo.azovSeaPos)
                if (isInsideCanvas(azScreen, size, 120f)) {
                    val layout = getStaticLabelLayout("sea:azov", "АЗОВСЬКЕ МОРЕ", seaStyle)
                    drawPreMeasuredCenteredLabel(layout, azScreen, seaLblColor)
                }

                // Oblast watermarks when OSM basemap is disabled
                if (z in 1.35f..2.50f) {
                    geo.oblasts.forEach { po ->
                        if (po.oblast.id == "kyiv_city") return@forEach
                        val centerScreen = proj.toScreen(po.center)
                        if (!isInsideCanvas(centerScreen, size)) return@forEach
                        val status = regionStatuses[po.oblast.id]
                        val labelColor = when (status?.alertState) {
                            RegionAlertState.CRITICAL -> if (isLight) Color(0xFF9F1239) else Color(0xFFFFC1CB).copy(alpha = 0.62f)
                            RegionAlertState.WARNING -> if (isLight) Color(0xFF92400E) else Color(0xFFFDE68A).copy(alpha = 0.60f)
                            RegionAlertState.WATCH -> if (isLight) Color(0xFF0369A1) else RadarCyan.copy(alpha = 0.54f)
                            else -> when {
                                isVirazh -> Color(0x8A34D399)
                                isLight -> LightMapTextMuted.copy(alpha = 0.72f)
                                else -> TextMuted.copy(alpha = 0.48f)
                            }
                        }
                        val layout = getStaticLabelLayout("ob:${po.oblast.id}", po.displayRegion, oblastNameStyle)
                        drawPreMeasuredCenteredLabel(layout, centerScreen - Offset(0f, 12f), labelColor)
                    }
                }
            }

            if (layers.showRaionBorders && (!useOsmTiles || selectedRaionId != null)) {
                geo.raions.forEach { pr ->
                    if (pr.raion.oblastId == "kyiv_city") return@forEach
                    val status = raionStatuses[pr.raion.id]
                    val showName = if (useOsmTiles) {
                        pr.raion.id == selectedRaionId
                    } else {
                        z >= 1.70f || pr.raion.id == selectedRaionId
                    }
                    if (!showName) return@forEach

                    val centerScreen = proj.toScreen(pr.center)
                    if (!isInsideCanvas(centerScreen, size)) return@forEach

                    val nameColor = when {
                        pr.raion.id == selectedRaionId -> RadarAmber
                        status?.alertState == RegionAlertState.CRITICAL -> if (isLight) Color(0xFF881337) else Color(0xFFD5A6AE)
                        status?.alertState == RegionAlertState.WARNING -> if (isLight) Color(0xFF78350F) else Color(0xFFEBD999)
                        isVirazh -> Color(0x996EE7B7)
                        isLight -> LightMapTextMuted.copy(alpha = 0.88f)
                        else -> TextMuted.copy(alpha = 0.85f)
                    }
                    val layout = getStaticLabelLayout("rn:${pr.raion.id}", pr.displayName, raionNameStyle)
                    drawPreMeasuredCenteredLabel(
                        layout,
                        centerScreen + Offset(0f, -10f),
                        nameColor
                    )
                }
            }

            // Zoom-tiered decluttered city & village labels projected with Double-precision Web Mercator
            if (layers.showCityLabels && z >= 1.25f) {
                occupiedCityRects.clear()
                var drawnCityCount = 0
                val maxCityLabels = if (z >= 5.0f) 56 else 40
                val screenCx = size.width / 2f
                val screenCy = size.height / 2f
                val totalScaleD = proj.totalScale.toDouble()
                val mercRatioD = MERCATOR_HEIGHT_RATIO.toDouble()
                val cityDotOuterColor = if (isLight) Color(0xE8FFFFFF) else Color(0xF0020612)
                val cityDotInnerColor = if (isLight) Color(0xFF0F172A) else Color(0xFFE2E8F0)
                for (city in geo.cityLabels) {
                    if (drawnCityCount >= maxCityLabels) break
                    val visibleAtTier = when (city.tier) {
                        CityTier.CAPITAL, CityTier.METROPOLIS -> z >= 1.25f
                        CityTier.REGIONAL_HUB -> z >= 1.65f
                        CityTier.DISTRICT_TOWN -> z >= 2.35f
                        CityTier.VILLAGE -> z >= 3.80f
                    }
                    if (!visibleAtTier) break // cityLabels are sorted by tier.ordinal ascending
                    val sp = Offset(
                        x = screenCx + ((city.normX - cNx) * totalScaleD).toFloat(),
                        y = screenCy + ((city.normY - cNy) * mercRatioD * totalScaleD).toFloat()
                    )
                    if (!isInsideCanvas(sp, size, margin = 12f)) continue
                    val style = when (city.tier) {
                        CityTier.CAPITAL, CityTier.METROPOLIS, CityTier.REGIONAL_HUB -> cityMajorStyle
                        CityTier.DISTRICT_TOWN -> cityTownStyle
                        CityTier.VILLAGE -> cityVillageStyle
                    }
                    val layout = getStaticLabelLayout(if (isLight) city.lightKey else city.darkKey, city.nameUk, style)
                    val w = layout.size.width.toFloat()
                    val h = layout.size.height.toFloat()
                    val rect = Rect(
                        left = sp.x - w * 0.5f - 6f,
                        top = sp.y - h - 7f,
                        right = sp.x + w * 0.5f + 6f,
                        bottom = sp.y + 4f
                    )
                    val overlaps = occupiedCityRects.any { it.overlaps(rect) }
                    if (overlaps) continue
                    occupiedCityRects.add(rect)
                    drawnCityCount++

                    val dotR = if (city.tier <= CityTier.REGIONAL_HUB) 2.7f else 2.0f
                    drawCircle(color = cityDotOuterColor, radius = dotR + 1.3f, center = sp)
                    drawCircle(color = cityDotInnerColor, radius = dotR, center = sp)
                    drawText(
                        textLayoutResult = layout,
                        color = Color.Unspecified,
                        topLeft = Offset(sp.x - w * 0.5f, sp.y - h - 4f)
                    )
                }

                // Strategic bridges, HPPs/TPPs, and substations (zoom-tiered labels + tiny subtle markers)
                if (z >= 2.8f) {
                    val infraHaloColor = if (isLight) Color(0xE8FFFFFF) else Color(0xF0020612)
                    val bridgeMarkerColor = if (isLight) Color(0xFF0284C7) else Color(0xFF38BDF8)
                    val powerMarkerColor = if (isLight) Color(0xFFD97706) else Color(0xFFFBBF24)
                    val substationMarkerColor = if (isLight) Color(0xFF7C3AED) else Color(0xFFA78BFA)
                    var drawnInfraCount = 0
                    val maxInfraLabels = if (z >= 6.0f) 48 else 28
                    for (anchor in geo.infraLabels) {
                        if (drawnInfraCount >= maxInfraLabels) break
                        if (z < anchor.minZoom) continue
                        val sp = Offset(
                            x = screenCx + ((anchor.normX - cNx) * totalScaleD).toFloat(),
                            y = screenCy + ((anchor.normY - cNy) * mercRatioD * totalScaleD).toFloat()
                        )
                        if (!isInsideCanvas(sp, size, margin = 20f)) continue

                        val style = when (anchor.kind) {
                            InfrastructureKind.BRIDGE -> bridgeLabelStyle
                            InfrastructureKind.POWER_PLANT -> powerLabelStyle
                            InfrastructureKind.ENERGY_SUBSTATION -> substationLabelStyle
                        }
                        val layout = getStaticLabelLayout(if (isLight) anchor.lightKey else anchor.darkKey, anchor.shortName, style)
                        val w = layout.size.width.toFloat()
                        val h = layout.size.height.toFloat()
                        val rect = Rect(
                            left = sp.x - w * 0.5f - 4f,
                            top = sp.y + 3f,
                            right = sp.x + w * 0.5f + 4f,
                            bottom = sp.y + h + 7f
                        )
                        if (occupiedCityRects.any { it.overlaps(rect) }) continue
                        occupiedCityRects.add(rect)
                        drawnInfraCount++

                        when (anchor.kind) {
                            InfrastructureKind.BRIDGE -> {
                                drawRect(
                                    color = infraHaloColor,
                                    topLeft = Offset(sp.x - 4.5f, sp.y - 2.3f),
                                    size = androidx.compose.ui.geometry.Size(9.0f, 4.6f)
                                )
                                drawRect(
                                    color = bridgeMarkerColor,
                                    topLeft = Offset(sp.x - 3.3f, sp.y - 1.2f),
                                    size = androidx.compose.ui.geometry.Size(6.6f, 2.4f)
                                )
                            }
                            InfrastructureKind.POWER_PLANT -> {
                                drawRect(
                                    color = infraHaloColor,
                                    topLeft = Offset(sp.x - 3.6f, sp.y - 3.6f),
                                    size = androidx.compose.ui.geometry.Size(7.2f, 7.2f)
                                )
                                drawRect(
                                    color = powerMarkerColor,
                                    topLeft = Offset(sp.x - 2.4f, sp.y - 2.4f),
                                    size = androidx.compose.ui.geometry.Size(4.8f, 4.8f)
                                )
                            }
                            InfrastructureKind.ENERGY_SUBSTATION -> {
                                drawCircle(color = infraHaloColor, radius = 3.2f, center = sp)
                                drawCircle(color = substationMarkerColor, radius = 2.0f, center = sp)
                            }
                        }
                        drawText(
                            textLayoutResult = layout,
                            color = Color.Unspecified,
                            topLeft = Offset(sp.x - w * 0.5f, sp.y + 4.5f)
                        )
                    }
                }

                // Visual-only city microdistricts & small neighborhoods (e.g. Совки, Лук'янівка)
                if (z >= 5.5f) {
                    var drawnMicroCount = 0
                    val maxMicroLabels = if (z >= 9.0f) 64 else 38
                    for (md in geo.microLabels) {
                        if (drawnMicroCount >= maxMicroLabels) break
                        if (z < md.minZoom) break // sorted by minZoom ascending
                        val sp = Offset(
                            x = screenCx + ((md.normX - cNx) * totalScaleD).toFloat(),
                            y = screenCy + ((md.normY - cNy) * mercRatioD * totalScaleD).toFloat()
                        )
                        if (!isInsideCanvas(sp, size, margin = 16f)) continue

                        val style = if (md.isMajor) microMajorStyle else microSmallStyle
                        val layout = getStaticLabelLayout(if (isLight) md.lightKey else md.darkKey, md.nameUk, style)
                        val w = layout.size.width.toFloat()
                        val h = layout.size.height.toFloat()
                        val rect = Rect(
                            left = sp.x - w * 0.5f - 4f,
                            top = sp.y - h * 0.5f - 2f,
                            right = sp.x + w * 0.5f + 4f,
                            bottom = sp.y + h * 0.5f + 2f
                        )
                        if (occupiedCityRects.any { it.overlaps(rect) }) continue
                        occupiedCityRects.add(rect)
                        drawnMicroCount++

                        drawText(
                            textLayoutResult = layout,
                            color = Color.Unspecified,
                            topLeft = Offset(sp.x - w * 0.5f, sp.y - h * 0.5f)
                        )
                    }
                }
            }

            // Home 15 km + Custom Alert Radius Safety Rings
            if (layers.showAlertRadiusRing && homeBeaconPlanar != null && homeCoord != null && homeLocation.isConfigured) {
                val homePos = proj.toScreen(homeBeaconPlanar)
                val refScreen = proj.toScreen(toPlanarOffset(homeCoord.lat, homeCoord.lon + 0.25))
                val refDistKm = com.example.data.geo.GeoMath.distanceKm(homeCoord, LatLon(homeCoord.lat, homeCoord.lon + 0.25))
                val pxPerKm = if (refDistKm > 0.1) hypot(refScreen.x - homePos.x, refScreen.y - homePos.y) / refDistKm.toFloat() else 0f
                if (isInsideCanvas(homePos, size, margin = 240f) && pxPerKm > 0.2f) {
                    val r15 = 15f * pxPerKm
                    val rCustom = customAlertRadiusKm.coerceIn(10, 120).toFloat() * pxPerKm
                    if (r15 >= 24f && r15 <= size.maxDimension * 1.4f && customAlertRadiusKm != 15) {
                        drawCircle(
                            color = RadarGreen.copy(alpha = 0.28f * themeAlertAlphaMul),
                            radius = r15,
                            center = homePos,
                            style = Stroke(width = 1.2f, pathEffect = dashHomeRing1)
                        )
                        if (r15 >= 42f) {
                            val lblPos = Offset(homePos.x - ring15Label.size.width / 2f, homePos.y - r15 - ring15Label.size.height - 2f)
                            if (isInsideCanvas(lblPos, size, margin = 20f)) {
                                drawText(ring15Label, topLeft = lblPos)
                            }
                        }
                    }
                    if (rCustom >= 28f && rCustom <= size.maxDimension * 1.8f) {
                        drawCircle(
                            color = RadarAmber.copy(alpha = 0.30f * themeAlertAlphaMul),
                            radius = rCustom,
                            center = homePos,
                            style = Stroke(width = 1.35f, pathEffect = dashHomeRing2)
                        )
                        if (rCustom >= 48f) {
                            val lblPos = Offset(homePos.x - customRadiusLabel.size.width / 2f, homePos.y - rCustom - customRadiusLabel.size.height - 2f)
                            if (isInsideCanvas(lblPos, size, margin = 20f)) {
                                drawText(customRadiusLabel, topLeft = lblPos)
                            }
                        }
                    }
                }
            }

            // Additional Saved Places pins ("Дім", "Робота", "Рідні")
            if (z >= 1.1f && preparedSavedPlaces.isNotEmpty()) {
                preparedSavedPlaces.forEach { (_, spPlanar, spLayout) ->
                    val spScreen = proj.toScreen(spPlanar)
                    if (isInsideCanvas(spScreen, size, margin = 50f)) {
                        drawSavedPlacePin(center = spScreen, labelLayout = spLayout, accent = RadarCyan)
                    }
                }
            }

            // Flight route & waypoint nodes ONLY when user taps/selects a target
            if (layers.showTrajectoryVectors && selectedTargetId != null) {
                val selTarget = preparedTargets.firstOrNull { it.target.id == selectedTargetId }
                if (selTarget != null) {
                    selTarget.waypointPath?.let { wpPath ->
                        withTransform({
                            translate(proj.tx, proj.ty)
                            scale(proj.totalScale, proj.totalScale, Offset.Zero)
                        }) {
                            val threatColor = selTarget.target.threatType.color
                            if (isLight) {
                                drawPath(
                                    path = wpPath,
                                    color = Color(0xD8FFFFFF),
                                    style = Stroke(
                                        width = 5.8f * scaleFactor.coerceAtMost(1.3f) * invScale,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                            drawPath(
                                path = wpPath,
                                color = threatColor.copy(alpha = 0.36f),
                                style = Stroke(
                                    width = 4.5f * scaleFactor.coerceAtMost(1.3f) * invScale,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            drawPath(
                                path = wpPath,
                                color = threatColor.copy(alpha = 0.94f),
                                style = Stroke(
                                    width = 2.1f * scaleFactor.coerceAtMost(1.3f) * invScale,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                    if (selTarget.waypointPlanar.size >= 2) {
                        val threatColor = selTarget.target.threatType.color
                        selTarget.waypointPlanar.forEachIndexed { idx, wPlanar ->
                            val screenPt = proj.toScreen(wPlanar)
                            if (!isInsideCanvas(screenPt, size, margin = 60f)) return@forEachIndexed
                            val isEndpoint = idx == selTarget.waypointPlanar.lastIndex
                            val nodeR = (if (isEndpoint) 4.6f else 3.2f) * scaleFactor.coerceIn(0.85f, 1.3f)
                            drawCircle(color = RadarDeepBg, radius = nodeR, center = screenPt)
                            drawCircle(
                                color = threatColor.copy(alpha = 0.92f),
                                radius = nodeR,
                                center = screenPt,
                                style = Stroke(width = 1.6f)
                            )
                            selTarget.waypointLabelLayouts.getOrNull(idx)?.let { lblLayout ->
                                drawCachedPillTag(
                                    layout = lblLayout,
                                    anchor = screenPt + Offset(0f, -nodeR - 11f),
                                    accentColor = threatColor,
                                    scale = 0.85f
                                )
                            }
                        }
                    }
                }
            }

            // Geodesic Scale Bar (rotation-aware)
            drawGeodesicScaleBarAndCompassCached(scaleBarCache, proj)
            } // end Layer 1 rotation transform
        }

        // LAYER 2: Lightweight 60fps Live Targets (ZERO text beside icons!), Freshness Ring, Cone, GPS Dot & Tactical Ruler
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val z = zoomState.floatValue
                    val bearing = bearingState.floatValue
                    val cNx = centerNormX.doubleValue
                    val cNy = centerNormY.doubleValue
                    val proj = computeProjectionDouble(size, z, cNx, cNy)
                    val totalScaleD = proj.totalScale.toDouble()
                    val cx = size.width / 2f
                    val cy = size.height / 2f

                    fun screenOfDouble(coord: LatLon): Offset {
                        val nx = lonToNormXDouble(coord.lon)
                        val ny = latToNormYDouble(coord.lat)
                        return Offset(
                            x = cx + ((nx - cNx) * totalScaleD).toFloat(),
                            y = cy + ((ny - cNy) * MERCATOR_HEIGHT_RATIO.toDouble() * totalScaleD).toFloat()
                        )
                    }

                    val pulse = when {
                        economyModeEnabled || animationQuality == AnimationQuality.OFF -> 0.22f
                        animationQuality == AnimationQuality.LITE -> 0.22f
                        else -> pulsePhaseState.value
                    }
                    val activeMotion = when {
                        !animateTargetMotion || economyModeEnabled || animationQuality == AnimationQuality.OFF -> 0f
                        animationQuality == AnimationQuality.LITE -> 0f
                        else -> motionPhaseState.value
                    }
                    val glideT = if (animationQuality == AnimationQuality.OFF) 1f else glideAnim.value.coerceIn(0f, 1f)

                    withTransform({
                        if (abs(bearing) > 0.05f) {
                            rotate(degrees = bearing, pivot = Offset(cx, cy))
                        }
                    }) {

                    // PVO Azimuthal Range Rings & Degree Grid (static, no spinning sweep)
                    val geoNow = staticGeo
                    val originCoord = homeCoord ?: LatLon(48.62, 31.35)
                    val originPlanar = homeBeaconPlanar ?: geoNow?.ukraineRadarOrigin ?: toPlanarOffset(48.62, 31.35)
                    val originScreen = proj.toScreen(originPlanar)
                    val refScreen = proj.toScreen(toPlanarOffset(originCoord.lat, originCoord.lon + 0.5))
                    val refKm = GeoMath.distanceKm(originCoord, LatLon(originCoord.lat, originCoord.lon + 0.5))
                    val radarPxPerKm = if (refKm > 0.1) {
                        hypot(refScreen.x - originScreen.x, refScreen.y - originScreen.y) / refKm.toFloat()
                    } else 0f
                    if (isVirazh || (!useOsmTiles && layers.showRiversAndGrid)) {
                        drawVirazhRadarGrid(
                            cache = virazhGridCache,
                            origin = originScreen,
                            pxPerKm = radarPxPerKm,
                            isVirazhBoard = isVirazh
                        )
                    }

                    // 7-day Thermal Heatmap Layer (physically scaled ~24 km heat cells, rendered behind target icons)
                    if (layers.showWeeklyHeatmap && preparedHeatmap.isNotEmpty()) {
                        val heatRadiusPx = if (radarPxPerKm > 0.02f) {
                            (radarPxPerKm * 24f).coerceIn(22f, 130f)
                        } else {
                            38f
                        }
                        val screenHeatPoints = preparedHeatmap.map { (planarPos, hp) ->
                            proj.toScreen(planarPos) to hp
                        }
                        drawHeatmapOverlay(
                            screenPoints = screenHeatPoints,
                            baseRadiusPx = heatRadiusPx
                        )
                    }

                    // Home Beacon pulse
                    if (homeBeaconPlanar != null && homeLocation.isConfigured) {
                        val homePos = proj.toScreen(homeBeaconPlanar)
                        if (isInsideCanvas(homePos, size, margin = 60f)) {
                            val homePulse = 12f + pulse * 14f
                            drawCircle(
                                color = RadarGreen.copy(alpha = (1f - pulse) * 0.45f),
                                radius = homePulse,
                                center = homePos,
                                style = Stroke(width = 1.8f)
                            )
                            drawCircle(color = RadarDeepBg.copy(alpha = 0.92f), radius = 7.5f, center = homePos)
                            drawCircle(color = RadarGreen, radius = 7.5f, center = homePos, style = Stroke(width = 2.0f))
                            drawCircle(color = RadarGreen, radius = 3.2f, center = homePos)
                            if (z >= 1.25f) {
                                homeTagLayout?.let { layout ->
                                    drawCachedPillTag(
                                        layout = layout,
                                        anchor = homePos + Offset(0f, -19f),
                                        accentColor = RadarGreen
                                    )
                                }
                            }
                        }
                    }

                    // Shelters Layer (Kyiv GIS + Irpin KML + OSM) visible when layer enabled & zoomed in
                    if (layers.showShelters && z >= 1.40f && preparedShelters.isNotEmpty()) {
                        val declutterPx = if (z >= 4.0f) 14f else if (z >= 2.5f) 20f else 28f
                        val drawnShelterPositions = ArrayList<Offset>(64)
                        for ((shelter, spPlanar) in preparedShelters) {
                            val isSelectedShelter = shelter.id == selectedShelterId
                            val spScreen = proj.toScreen(spPlanar)
                            if (!isInsideCanvas(spScreen, size, margin = 40f)) continue
                            if (!isSelectedShelter && drawnShelterPositions.any { prev ->
                                    hypot(prev.x - spScreen.x, prev.y - spScreen.y) < declutterPx
                                }
                            ) {
                                continue
                            }
                            drawnShelterPositions.add(spScreen)
                            drawShelterMarker(
                                center = spScreen,
                                isSelected = isSelectedShelter,
                                isOfficialSource = shelter.isOfficialSource,
                                scale = scaleFactor
                            )
                        }
                    }

                    // Screen-space clustering across overview and mid-zoom levels (z < 3.4f) so close markers collapse with a counter
                    val nowDrawMillis = System.currentTimeMillis()
                    val clusterThresholdPx = 30.dp.toPx()
                    val shouldCluster = z < 3.4f
                    var clusterCount = 0
                    val maxProc = min(preparedTargets.size, 128)
                    val motionStates = arrayOfNulls<TargetMotionState>(maxProc)
                    val curveTangentByIdx = arrayOfNulls<Float>(maxProc)
                    val animFromCoordByIdx = arrayOfNulls<LatLon>(maxProc)
                    val animCtrlCoordByIdx = arrayOfNulls<LatLon>(maxProc)
                    val shouldAnimateCurves = animateTargetMotion && animationQuality != AnimationQuality.OFF
                    renderedTargetPositions.clear()

                    // Subscribe Layer 2 draw scope to smooth 60fps per-track flight physics
                    @Suppress("UNUSED_VARIABLE")
                    val liveFlightTick = flightTick.longValue

                    for (i in 0 until maxProc) {
                        val pt = preparedTargets[i]
                        val target = pt.target
                        val isSelected = target.id == selectedTargetId
                        val motionState = computeTargetMotionState(target, activeMotion, shouldAnimateCurves, nowDrawMillis)
                        motionStates[i] = motionState
                        val simState = if (shouldAnimateCurves && !economyModeEnabled) {
                            flightStatesByTrack[pt.stableTrackKey]
                        } else null

                        // Game-like smooth continuous steering: flies straight along heading, smoothly
                        // banks & arcs toward any newly reported city off to the side without snapping.
                        val smoothCoord = if (simState != null && !simState.isStationary) {
                            curveTangentByIdx[i] = simState.currentHeadingDeg
                            simState.currentCoord
                        } else {
                            motionState.coord
                        }

                        val pos = screenOfDouble(smoothCoord)
                        renderedTargetPositions[pt.stableTrackKey] = pos

                        // Render Ballistic Launcher Vehicle (ОТРК TEL) at launch origin; draw full launch arc ONLY on tap
                        val originPlanar = pt.launchOriginPlanar
                        val originCoord = target.launchOriginCoord
                        if (originPlanar != null && originCoord != null) {
                            val originScreen = proj.toScreen(originPlanar)
                            if (isInsideCanvas(originScreen, size, margin = 160f) || isInsideCanvas(pos, size, margin = 160f)) {
                                val launchColor = ThreatBallisticRed
                                if (isSelected) {
                                    drawBallisticLaunchArc(
                                        from = originScreen,
                                        to = pos,
                                        color = launchColor,
                                        pulse = pulse
                                    )
                                }
                                val bear = GeoMath.bearingDegrees(originCoord, smoothCoord)
                                drawBallisticLauncherVehicle(
                                    center = originScreen,
                                    headingDeg = bear,
                                    color = launchColor,
                                    pulse = pulse,
                                    scale = scaleFactor * 0.95f
                                )
                                if (isSelected) {
                                    pt.launchBadgeLayout?.let { badgeLayout ->
                                        drawCachedPillTag(
                                            layout = badgeLayout,
                                            anchor = originScreen + Offset(0f, -20f * scaleFactor.coerceAtMost(1.25f)),
                                            accentColor = launchColor,
                                            scale = 0.88f + 0.08f * scaleFactor
                                        )
                                    }
                                }
                            }
                        }

                        if (!isInsideCanvas(pos, size, margin = 120f)) continue

                        val units = target.quantity.coerceAtLeast(1)
                        var mergedIntoExisting = false
                        if (shouldCluster && !isSelected) {
                            for (c in 0 until clusterCount) {
                                if (hypot(pos.x - clusterScreenX[c], pos.y - clusterScreenY[c]) < clusterThresholdPx) {
                                    clusterUnits[c] += units
                                    mergedIntoExisting = true
                                    break
                                }
                            }
                        }
                        if (!mergedIntoExisting) {
                            clusterScreenX[clusterCount] = pos.x
                            clusterScreenY[clusterCount] = pos.y
                            clusterUnits[clusterCount] = units
                            clusterLeadIdx[clusterCount] = i
                            clusterCount++
                        }
                    }

                    // Anti-overlap de-confliction using reusable buffers (zero per-frame array allocation)
                    System.arraycopy(clusterScreenX, 0, origClusterX, 0, clusterCount)
                    System.arraycopy(clusterScreenY, 0, origClusterY, 0, clusterCount)
                    com.example.data.geo.TargetAccuracyEngine.resolveAntiOverlapPositions(
                        xs = clusterScreenX,
                        ys = clusterScreenY,
                        count = clusterCount,
                        minSeparationPx = 40f * scaleFactor.coerceIn(0.90f, 1.45f)
                    )

                    // Layer draw priority (#17): lowest priority first so closest & highest-danger draw ON TOP
                    val drawOrder = (0 until clusterCount).sortedWith(
                        compareBy<Int> { cIdx ->
                            val t = preparedTargets[clusterLeadIdx[cIdx]].target
                            t.threatType.priority
                        }.thenByDescending { cIdx ->
                            val t = preparedTargets[clusterLeadIdx[cIdx]].target
                            homeCoord?.let { GeoMath.distanceKm(it, t.coordinate) } ?: 1000.0
                        }.thenBy { cIdx ->
                            if (preparedTargets[clusterLeadIdx[cIdx]].target.id == selectedTargetId) 1 else 0
                        }
                    )

                    var selectedScreenPos: Offset? = null
                    for (c in drawOrder) {
                        val idx = clusterLeadIdx[c]
                        val pt = preparedTargets[idx]
                        val target = pt.target
                        val motionState = motionStates[idx]
                        val rawPos = Offset(clusterScreenX[c], clusterScreenY[c])
                        val origPos = Offset(origClusterX[c], origClusterY[c])
                        if (!rawPos.x.isFinite() || !rawPos.y.isFinite() || !origPos.x.isFinite() || !origPos.y.isFinite()) {
                            continue
                        }
                        val nudgeDist = hypot(rawPos.x - origPos.x, rawPos.y - origPos.y)
                        if (nudgeDist > 6f && nudgeDist.isFinite()) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.42f),
                                start = origPos,
                                end = rawPos,
                                strokeWidth = 1.0f
                            )
                            drawCircle(color = Color.White.copy(alpha = 0.65f), radius = 2.0f, center = origPos)
                        }
                        // Keep tap hit-testing aligned to the exact nudged/animated icon location!
                        renderedTargetPositions[pt.stableTrackKey] = rawPos
                        val isFalling = target.isFalling || target.motionCue == MotionCue.FALLING
                        val pos = if (isFalling) {
                            rawPos + Offset(0f, sin(pulse * 6.28318f) * 3.5f + 2.5f)
                        } else {
                            rawPos
                        }
                        val groupedUnits = clusterUnits[c]
                        val isSelected = target.id == selectedTargetId
                        if (isSelected) {
                            selectedScreenPos = pos
                        }
                        val isWhiteIconMode = iconSetVariant == IconSetVariant.REALISTIC_WHITE ||
                            iconSetVariant == IconSetVariant.HIGH_CONTRAST_OUTLINE
                        val threatColor = resolveThreatColor(target.threatType, colorblindMode)
                        val trailBaseColor = if (isWhiteIconMode) {
                            if (isLight && !isSatellite) Color(0xFF0F172A) else Color(0xFFF8FAFC)
                        } else {
                            speedToTrailColor(target.calculatedSpeedKmh, threatColor)
                        }
                        val accentRingColor = if (isWhiteIconMode) Color(0xFFF8FAFC) else threatColor
                        val highlightTarget = pt.relevance?.isRelevant == true
                        val ageMin = ((nowDrawMillis - target.lastSeenMillis).coerceAtLeast(0L)) / 60_000f
                        // ZERO fading / ZERO dimming / ZERO blinking by age or selection!
                        // Targets always stay 100% solid & bright until timer, downed, falling, or all-clear.
                        val glyphAlpha = 1.0f
                        val adaptiveBaseScale = computeAdaptiveTargetScale(z, scaleFactor)
                        // Pop-in scale (new target) + gentle confirmation scale bump (no brightness change!)
                        val popInScale = if (animationQuality == AnimationQuality.OFF) {
                            1.0f
                        } else {
                            val firstMs = firstSeenUiMillisByTrack[pt.stableTrackKey]
                            if (firstMs != null) {
                                val t = ((nowDrawMillis - firstMs).coerceAtLeast(0L) / 320f).coerceIn(0f, 1f)
                                0.18f + 0.82f * easeOutCubic(t)
                            } else 1.0f
                        }
                        val confirmBumpScale = if (animationQuality == AnimationQuality.OFF) {
                            1.0f
                        } else {
                            val confMs = confirmPulseStartByTrack[pt.stableTrackKey]
                            if (confMs != null) {
                                val t = ((nowDrawMillis - confMs).coerceAtLeast(0L) / 420f).coerceIn(0f, 1f)
                                if (t < 1f) 1.0f + sin(t * PI.toFloat()) * 0.18f else 1.0f
                            } else 1.0f
                        }
                        val adaptiveScale = (adaptiveBaseScale * popInScale * confirmBumpScale).coerceIn(0.18f, 2.85f)
                        val isEstimated = target.isUnconfirmed || (motionState?.isDashedExtrapolated == true)
                        val targetTuning = TargetFlightPhysics.defaultTuning(
                            threatType = target.threatType,
                            isReactiveFlag = target.isReactiveUav,
                            speedOverrides = targetSpeedsByType
                        )

                        // Uncertainty ring driven by BOTH wording precision radius (#3: над/біля/в районі/на області)
                        // AND extrapolation growth while awaiting fresh confirmation.
                        val uncertaintyKm = maxOf(motionState?.uncertaintyRadiusKm ?: 0.0, target.precisionRadiusKm)
                        if (uncertaintyKm.isFinite() && uncertaintyKm > 1.5 && radarPxPerKm.isFinite() && radarPxPerKm > 0.05f && !target.isDowned && (isSelected || uncertaintyKm >= 8.0)) {
                            val uRadiusPx = (uncertaintyKm.toFloat() * radarPxPerKm).coerceIn(4f, 260f)
                            if (uRadiusPx.isFinite()) {
                                drawUncertaintyCircle(
                                    center = pos,
                                    radiusPx = uRadiusPx,
                                    color = accentRingColor,
                                    dashEffect = dashUnconfirmed,
                                    alpha = if (isSelected) 0.86f else 0.30f
                                )
                            }
                        }

                        // Time-gradient trail (white/light gradient in REALISTIC_WHITE; REACTIVE_UAV longer & thinner!)
                        if (pt.waypointPlanar.size >= 2) {
                            val trailCount = min(pt.waypointPlanar.size, if (targetTuning.trailLengthFactor > 1.3f) 15 else 9)
                            val startIdx = (pt.waypointPlanar.size - trailCount).coerceAtLeast(0)
                            val trailW = targetTuning.trailWidthPx * (if (isSelected) 1.55f else 1.0f)
                            for (wIdx in startIdx until pt.waypointPlanar.lastIndex) {
                                val p1 = proj.toScreen(pt.waypointPlanar[wIdx])
                                val p2 = proj.toScreen(pt.waypointPlanar[wIdx + 1])
                                val frac = (wIdx - startIdx + 1).toFloat() / (pt.waypointPlanar.lastIndex - startIdx + 1).coerceAtLeast(1)
                                if (isSelected) {
                                    // Subtle dark halo behind highlighted selected trail for unmistakable pop
                                    drawLine(
                                        color = Color(0xAA060A12),
                                        start = p1,
                                        end = p2,
                                        strokeWidth = trailW * (0.70f + 0.45f * frac) + 2.6f,
                                        cap = StrokeCap.Round
                                    )
                                }
                                drawLine(
                                    color = trailBaseColor.copy(alpha = (0.14f + 0.78f * frac) * (if (isSelected) 1.0f else 0.78f)),
                                    start = p1,
                                    end = p2,
                                    strokeWidth = trailW * (0.65f + 0.45f * frac),
                                    cap = StrokeCap.Round
                                )
                            }
                            val prevScreenPt = proj.toScreen(pt.waypointPlanar[pt.waypointPlanar.lastIndex - 1])
                            drawDashedLastSegment(
                                prevPoint = prevScreenPt,
                                latestPoint = pos,
                                color = trailBaseColor,
                                alpha = if (isSelected) 0.96f else 0.68f
                            )
                        }

                        // Tactical forward 1-minute / 2-minute lead vector for moving threats when zoomed in
                        val activeHeading = motionState?.headingDeg ?: target.headingDegrees
                        val effSpeedKmh = target.calculatedSpeedKmh.takeIf { it in 60..6000 } ?: targetTuning.speedKmh
                        if (activeHeading != null && activeHeading.isFinite() && !target.isDowned && !isFalling &&
                            radarPxPerKm.isFinite() && radarPxPerKm > 0.08f && effSpeedKmh >= 120 &&
                            (isSelected || z >= 1.6f)
                        ) {
                            val leadMinutes = if (target.threatType == com.example.data.model.ThreatType.BALLISTIC) 0.75 else 2.0
                            val leadKm = (effSpeedKmh * (leadMinutes / 60.0)).coerceIn(3.0, 95.0)
                            val leadPx = (leadKm.toFloat() * radarPxPerKm).coerceIn(14f, 110f)
                            val hRad = Math.toRadians((activeHeading - 90f).toDouble())
                            val lx = pos.x + (cos(hRad) * leadPx).toFloat()
                            val ly = pos.y + (sin(hRad) * leadPx).toFloat()
                            if (lx.isFinite() && ly.isFinite()) {
                                val vecAlpha = if (isSelected) 0.90f else 0.48f
                                drawLine(
                                    color = threatColor.copy(alpha = vecAlpha),
                                    start = pos,
                                    end = Offset(lx, ly),
                                    strokeWidth = if (isSelected) 2.1f else 1.35f,
                                    pathEffect = dashUnconfirmed,
                                    cap = StrokeCap.Round
                                )
                                drawCircle(
                                    color = threatColor.copy(alpha = vecAlpha),
                                    radius = if (isSelected) 3.0f else 2.0f,
                                    center = Offset(lx, ly)
                                )
                            }
                        }

                        // Destination dot pop reveal after flight when MotionCue.NEXT_CITY_FLY_FIRST
                        if (target.motionCue == MotionCue.NEXT_CITY_FLY_FIRST && glideT >= 0.78f) {
                            val destRevealT = ((glideT - 0.78f) / 0.22f).coerceIn(0f, 1f)
                            val destScreen = pt.waypointPlanar.lastOrNull()?.let { proj.toScreen(it) } ?: pos
                            drawDestinationArrivalPulse(destScreen, accentRingColor, destRevealT)
                        }

                        // Group / Cluster double tactical halo for quantity > 1 or grouped stack
                        if (groupedUnits > 1) {
                            drawGroupHalo(
                                center = pos,
                                color = accentRingColor,
                                scale = adaptiveScale,
                                pulse = pulse,
                                alpha = 1.0f
                            )
                        }

                        if (isSelected) {
                            drawSelectedTargetReticle(
                                center = pos,
                                color = if (isWhiteIconMode) Color(0xFFFFFFFF) else threatColor,
                                pulse = pulse,
                                scale = adaptiveScale
                            )
                        } else if (target.isDowned) {
                            // Short crisp flash ring on downed target (no fading/dimming)
                            val flashR = (18f + pulse * 14f) * adaptiveScale.coerceAtMost(1.35f)
                            drawCircle(
                                color = Color.White.copy(alpha = (1f - pulse).coerceIn(0.25f, 0.95f)),
                                radius = flashR,
                                center = pos,
                                style = Stroke(width = 2.4f)
                            )
                            drawCircle(
                                color = ThreatBallisticRed.copy(alpha = 0.90f),
                                radius = 21f * adaptiveScale.coerceAtMost(1.35f),
                                center = pos,
                                style = Stroke(width = 1.8f, pathEffect = dashSelection)
                            )
                        } else if (highlightTarget) {
                            drawCircle(
                                color = threatColor.copy(alpha = 0.85f),
                                radius = 22.5f * adaptiveScale.coerceAtMost(1.4f),
                                center = pos,
                                style = Stroke(width = 1.7f, pathEffect = dashSelection)
                            )
                        }

                        // Live curved flight wake trail carved by the game-like steering autopilot
                        val simWake = if (shouldAnimateCurves && !economyModeEnabled) {
                            flightStatesByTrack[pt.stableTrackKey]
                        } else null
                        if (simWake != null && simWake.wakeTrail.size >= 2) {
                            val trail = simWake.wakeTrail
                            val wakeSize = trail.size
                            var prevWakePt: Offset? = null
                            for (wIdx in 0 until wakeSize) {
                                val curWakePt = screenOfDouble(trail[wIdx])
                                if (prevWakePt != null) {
                                    val frac = wIdx.toFloat() / (wakeSize - 1).coerceAtLeast(1)
                                    val wakeAlpha = (0.10f + 0.72f * frac) * (if (isSelected) 1.0f else 0.76f)
                                    drawLine(
                                        color = trailBaseColor.copy(alpha = wakeAlpha),
                                        start = prevWakePt,
                                        end = curWakePt,
                                        strokeWidth = targetTuning.trailWidthPx * (0.55f + 0.70f * frac) * (if (isSelected) 1.35f else 1.0f),
                                        cap = StrokeCap.Round
                                    )
                                }
                                prevWakePt = curWakePt
                            }
                            // Subtle dashed lead line when actively turning toward a newly reported city
                            if (simWake.isTurning && !simWake.hasAlignedWithGoal) {
                                val goalScreen = screenOfDouble(simWake.goalCoord)
                                if (hypot(goalScreen.x - pos.x, goalScreen.y - pos.y) > 10f) {
                                    drawLine(
                                        color = threatColor.copy(alpha = if (isSelected) 0.75f else 0.36f),
                                        start = pos,
                                        end = goalScreen,
                                        strokeWidth = 1.4f,
                                        pathEffect = dashUnconfirmed,
                                        cap = StrokeCap.Round
                                    )
                                    drawCircle(
                                        color = threatColor.copy(alpha = if (isSelected) 0.90f else 0.50f),
                                        radius = 3.2f,
                                        center = goalScreen
                                    )
                                }
                            }
                        } else if (motionState?.isExtrapolated == true) {
                            // Subtle live cruise connector from real reported city center to current visual position
                            val anchorScreen = Offset(
                                x = cx + ((pt.coordNormX - cNx) * totalScaleD).toFloat(),
                                y = cy + ((pt.coordNormY - cNy) * MERCATOR_HEIGHT_RATIO.toDouble() * totalScaleD).toFloat()
                            )
                            drawLine(
                                color = trailBaseColor.copy(alpha = if (isSelected) 0.85f else 0.50f),
                                start = anchorScreen,
                                end = pos,
                                strokeWidth = targetTuning.trailWidthPx * (if (isSelected) 1.35f else 1.0f),
                                cap = StrokeCap.Round
                            )
                        }

                        // Angular-rate-limited heading rotation — follows live Bezier curve tangent during turns!
                        val curveTangent = curveTangentByIdx[idx]
                        val targetHeading = when {
                            target.isCircling && !target.isDowned && animationQuality != AnimationQuality.OFF ->
                                com.example.data.geo.TargetAccuracyEngine.computeOrbitState(
                                    center = target.coordinate,
                                    radiusKm = target.precisionRadiusKm.coerceIn(2.5, 10.0),
                                    nowMillis = nowDrawMillis,
                                    periodSeconds = 30.0
                                ).tangentHeadingDeg
                            curveTangent != null -> curveTangent
                            else -> target.headingDegrees
                        }
                        val prevHdg = prevHeadingByTrack[pt.stableTrackKey]
                        val smoothHeading = when {
                            curveTangent != null -> curveTangent
                            targetHeading != null && prevHdg != null && glideT < 0.999f ->
                                TargetFlightPhysics.stepHeadingToward(
                                    currentDeg = prevHdg,
                                    targetDeg = targetHeading,
                                    dtSec = glideT * 4.5f,
                                    maxTurnRateDegPerSec = targetTuning.turnRateDegPerSec
                                )
                            else -> targetHeading
                        }
                        val renderHeading = if (isFalling) {
                            ((smoothHeading ?: 45f) + 52f + sin(pulse * 12.566f) * 8f)
                        } else {
                            smoothHeading?.let { TargetFlightPhysics.bearingAwareRotationDeg(it, bearing) }
                        }

                        // Directional uncertainty cone ahead of moving target (grows over time without new data)
                        if (layers.showPredictionCones && smoothHeading != null && target.calculatedSpeedKmh > 0 && !target.isDowned) {
                            drawUncertaintyCone(
                                origin = pos,
                                headingDeg = smoothHeading,
                                color = trailBaseColor,
                                speedKmh = target.calculatedSpeedKmh,
                                ageMinutes = ageMin,
                                cameraZoom = z,
                                scale = adaptiveBaseScale,
                                alpha = if (isSelected) 1.0f else 0.72f
                            )
                        }

                        if (isFalling) {
                            drawFallingEmberEffect(
                                center = pos,
                                pulse = pulse,
                                scale = adaptiveScale,
                                alpha = 1.0f
                            )
                        }

                        // Exact photo-extracted target sprite (or large border direction arrow when oblast-only)
                        // ZERO text labels on map!
                        val effectiveThreatType = if (target.threatType == com.example.data.model.ThreatType.UAV && target.isReactiveUav) {
                            com.example.data.model.ThreatType.REACTIVE_UAV
                        } else {
                            target.threatType
                        }
                        if (target.isDirectionOnlyArrow) {
                            drawDirectionOnlyArrow(
                                center = pos,
                                headingDeg = (renderHeading ?: 0f),
                                color = threatColor,
                                pulse = pulse,
                                scale = adaptiveScale
                            )
                        } else {
                            // Thin delicate ring for lost/stale targets — sprite stays 100% opaque bright white!
                            if (target.status == com.example.data.model.TrackStatus.STALE && !target.isDowned && !isFalling) {
                                drawStaleLastKnownRing(
                                    center = pos,
                                    color = threatColor,
                                    scale = adaptiveScale
                                )
                            }

                            val spriteHint = if (target.matchedKeywords.isEmpty()) {
                                target.latestSummary
                            } else {
                                "${target.latestSummary} ${target.matchedKeywords.joinToString(" ")}"
                            }
                            val spriteRes = resolveTargetSpriteRes(effectiveThreatType, spriteHint)
                            val spriteBmp = spriteRes?.let { targetSprites[it] }

                            val liveBankDeg = if (shouldAnimateCurves && !economyModeEnabled && !isFalling && !target.isDowned) {
                                flightStatesByTrack[pt.stableTrackKey]?.currentBankDeg ?: 0f
                            } else 0f

                            // Wingmen V-formation spread for multi-unit groups sharing one track & speed
                            if (target.quantity > 1 && z >= 1.45f && !isFalling && !target.isDowned) {
                                val wingOffsets = computeFormationWingmenOffsets(
                                    headingDeg = (renderHeading ?: 0f),
                                    unitCount = target.quantity,
                                    spacingPx = 18.0f * adaptiveScale.coerceIn(0.9f, 1.65f)
                                )
                                for (wOff in wingOffsets) {
                                    drawCleanTargetIcon(
                                        center = pos + wOff,
                                        threatType = effectiveThreatType,
                                        headingDeg = (renderHeading ?: 0f),
                                        color = threatColor,
                                        scale = adaptiveScale * 0.72f,
                                        alpha = 1.0f,
                                        isLightMap = isLight,
                                        isSatelliteMap = isSatellite,
                                        isUnconfirmed = isEstimated,
                                        colorblindMode = colorblindMode,
                                        dashedStrokeEffect = dashUnconfirmed,
                                        iconSetVariant = iconSetVariant,
                                        spriteBitmap = spriteBmp,
                                        bankAngleDeg = liveBankDeg
                                    )
                                }
                            }

                            drawCleanTargetIcon(
                                center = pos,
                                threatType = effectiveThreatType,
                                headingDeg = (renderHeading ?: 0f),
                                color = threatColor,
                                scale = adaptiveScale,
                                alpha = 1.0f,
                                isLightMap = isLight,
                                isSatelliteMap = isSatellite,
                                isUnconfirmed = isEstimated,
                                colorblindMode = colorblindMode,
                                dashedStrokeEffect = dashUnconfirmed,
                                iconSetVariant = iconSetVariant,
                                spriteBitmap = spriteBmp,
                                bankAngleDeg = liveBankDeg
                            )
                        }

                        // Crisp takedown cross flash indicator
                        if (target.isDowned) {
                            val cr = 10f * adaptiveScale.coerceAtMost(1.3f)
                            val xColor = ThreatBallisticRed.copy(alpha = 0.96f)
                            drawLine(xColor, Offset(pos.x - cr, pos.y - cr), Offset(pos.x + cr, pos.y + cr), strokeWidth = 2.2f, cap = StrokeCap.Round)
                            drawLine(xColor, Offset(pos.x + cr, pos.y - cr), Offset(pos.x - cr, pos.y + cr), strokeWidth = 2.2f, cap = StrokeCap.Round)
                        }

                        // Numeric-only group badge ("5") — zero words!
                        if (groupedUnits > 1 && !isSelected) {
                            drawNumericGroupBadge(
                                center = pos + Offset(12.5f * adaptiveScale.coerceAtMost(1.35f), -12.5f * adaptiveScale.coerceAtMost(1.35f)),
                                layout = clusterBadgeCache.layoutFor(groupedUnits),
                                accentColor = threatColor,
                                isLightMap = isLight,
                                scale = adaptiveScale
                            )
                        }
                    }

                    // Live GPS My Location dot (Idea #4)
                    if (userGpsLocation != null) {
                        val gpsPos = screenOfDouble(userGpsLocation)
                        if (isInsideCanvas(gpsPos, size, margin = 48f)) {
                            drawMyLocationDot(center = gpsPos, pulse = pulse)
                        }
                    }

                    // Draw timestamped Tactical Events
                    for ((evt, planarEvt, evtLabelLayout) in preparedEvents) {
                        val evtPos = proj.toScreen(planarEvt)
                        if (!isInsideCanvas(evtPos, size, margin = 80f)) continue
                        val ttl = (evt.expiresAtMillis - evt.timestampMillis).coerceAtLeast(1L).toFloat()
                        val lifeRatio = ((evt.expiresAtMillis - nowDrawMillis).coerceAtLeast(0L) / ttl).coerceIn(0.08f, 1f)
                        drawTacticalEventMarkerOnMap(
                            center = evtPos,
                            kind = evt.kind,
                            lifeRatio = lifeRatio,
                            pulse = pulse,
                            labelLayout = if (z >= 1.25f) evtLabelLayout else null
                        )
                    }

                    // Selected target-to-home dashed tactical range tether & distance pill
                    val selPos = selectedScreenPos
                    if (selPos != null && homeBeaconPlanar != null && homeCoord != null && homeLocation.isConfigured && selectedHomeDistLayout != null) {
                        val homePos = screenOfDouble(homeCoord)
                        val distPx = hypot(selPos.x - homePos.x, selPos.y - homePos.y)
                        if (distPx >= 28f) {
                            drawLine(
                                color = RadarCyan.copy(alpha = 0.72f),
                                start = homePos,
                                end = selPos,
                                strokeWidth = 1.6f,
                                pathEffect = dashTether
                            )
                            val mid = Offset(
                                x = (homePos.x + selPos.x) * 0.5f,
                                y = (homePos.y + selPos.y) * 0.5f
                            )
                            if (isInsideCanvas(mid, size, margin = 40f)) {
                                drawCachedPillTag(
                                    layout = selectedHomeDistLayout,
                                    anchor = mid,
                                    accentColor = RadarCyan,
                                    scale = 0.90f
                                )
                            }
                        }
                    }

                    // Closest active threat bearing vector to user's home sector
                    if (rulerPointA == null && homeCoord != null && homeLocation.isConfigured && targets.isNotEmpty()) {
                        val closest = com.example.data.geo.TargetAccuracyEngine.findClosestThreat(targets, homeCoord)
                        if (closest != null && (
                                closest.distanceKm <= 260 ||
                                    closest.target.threatType == com.example.data.model.ThreatType.BALLISTIC ||
                                    closest.target.threatType == com.example.data.model.ThreatType.CRUISE_MISSILE
                                )
                        ) {
                            val hScr = screenOfDouble(homeCoord)
                            val tScr = screenOfDouble(closest.target.coordinate)
                            val etaPart = closest.etaMinutes?.let { " · ~${it}хв" } ?: ""
                            drawClosestThreatApproachVector(
                                cache = scaleBarCache,
                                homeScreen = hScr,
                                targetScreen = tScr,
                                accent = resolveThreatColor(closest.target.threatType, colorblindMode),
                                label = "${closest.distanceKm}км$etaPart"
                            )
                        }
                    }

                    // Interactive PVO Tactical Ruler (A -> B vector)
                    if (rulerPointA != null) {
                        val screenA = screenOfDouble(rulerPointA)
                        val screenB = rulerPointB?.let { screenOfDouble(it) }
                        drawVirazhTacticalRuler(
                            pointA = screenA,
                            pointB = screenB,
                            labelLayout = rulerLabelLayout
                        )
                    }
                    } // end Layer 2 rotation transform
                    val isRulerActive = rulerPointA != null
                    drawCenterTacticalReticleAndCoords(
                        cache = scaleBarCache,
                        centerLat = normYToLatDouble(cNy),
                        centerLon = normXToLonDouble(cNx),
                        showReticle = isRulerActive || z >= 2.2f,
                        showCoords = isRulerActive || z >= 1.55f,
                        isRulerMode = isRulerActive
                    )
                }
        )
    }
}

private class StaticGeoBundle(
    val seaPath: Path,
    val nationalBorderPath: Path,
    val waterBodyPaths: List<Pair<Path, Rect>>,
    val neighborPaths: List<Path>,
    val neighborLabels: List<NeighborLabelItem>,
    val blackSeaPos: Offset,
    val azovSeaPos: Offset,
    val oblasts: List<PreparedOblast>,
    val orderedOblasts: List<PreparedOblast>,
    val raions: List<PreparedRaion>,
    val rivers: List<Pair<Boolean, Path>>,
    val highwayPaths: List<Pair<String, Path>>,
    val highwayAnchors: List<Pair<String, Offset>>,
    val cityLabels: List<PreparedCityLabel>,
    val infraLabels: List<PreparedInfraLabel>,
    val microLabels: List<PreparedMicroLabel>,
    val latGridLines: List<Triple<Offset, Offset, String>>,
    val lonGridLines: List<Triple<Offset, Offset, String>>,
    val ukraineRadarOrigin: Offset,
    val kyivCenterPlanar: Offset,
    val hasOsmOblastPolygons: Boolean = false
)

private fun Double.floorToIntSafe(): Int = floor(this).toInt()
private fun Double.ceilToIntSafe(): Int = kotlin.math.ceil(this).toInt()

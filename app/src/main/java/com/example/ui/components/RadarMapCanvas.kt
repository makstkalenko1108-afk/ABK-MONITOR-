package com.example.ui.components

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.isActive
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.CityTier
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.model.HomeLocation
import com.example.data.model.MapLayersConfig
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import com.example.ui.MapFocusRequest
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MapCityBorderStroke
import com.example.ui.theme.MapCityFill
import com.example.ui.theme.MapGridStroke
import com.example.ui.theme.MapLandAlertFill
import com.example.ui.theme.MapLandBase
import com.example.ui.theme.MapLandWarningFill
import com.example.ui.theme.MapLandWatchFill
import com.example.ui.theme.MapNeighborLand
import com.example.ui.theme.MapOblastStroke
import com.example.ui.theme.MapRaionStroke
import com.example.ui.theme.MapWaterFill
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.TacticalBadgeBg
import com.example.ui.theme.TacticalCoordBg
import com.example.ui.theme.TacticalCoordBorder
import com.example.ui.theme.TacticalPanelBorderRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAlertYellow
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val MERCATOR_HEIGHT_RATIO = 0.689f
private const val TACTICAL_VISUAL_TIME_SCALE = 15.0

private data class TargetKinematicState(
    var traveledKm: Double = 0.0,
    var lastFrameMillis: Long = 0L
)

private data class ProjectedOblast(
    val oblast: OblastBoundary,
    val points: List<Offset>,
    val center: Offset
)

private data class ProjectedRaion(
    val raion: RaionBoundary,
    val points: List<Offset>,
    val center: Offset
)

private data class ProjectedCity(
    val city: CityBoundary,
    val points: List<Offset>,
    val center: Offset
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
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1.04f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val scaleFactor = targetScale.coerceIn(0.8f, 2.2f)

    val projectedNationalBorder = remember {
        OblastPolygonsData.nationalBorder.map { p ->
            val (nx, ny) = GeoMath.projectNormalized(p.lat, p.lon)
            Offset(nx, ny)
        }
    }

    val projectedNeighborBorders = remember {
        OblastPolygonsData.neighborBorderLines.map { line ->
            line.map { p ->
                val (nx, ny) = GeoMath.projectNormalized(p.lat, p.lon)
                Offset(nx, ny)
            }
        }
    }

    val projectedSeaBasin = remember {
        OblastPolygonsData.seaBasinPolygon.map { p ->
            val (nx, ny) = GeoMath.projectNormalized(p.lat, p.lon)
            Offset(nx, ny)
        }
    }

    val projectedOblasts = remember {
        OblastPolygonsData.oblasts.map { ob ->
            val pts = ob.polygon.map { p ->
                val (nx, ny) = GeoMath.projectNormalized(p.lat, p.lon)
                Offset(nx, ny)
            }
            val (cx, cy) = GeoMath.projectNormalized(ob.center.lat, ob.center.lon)
            ProjectedOblast(ob, pts, Offset(cx, cy))
        }
    }

    val projectedRaions = remember {
        RaionBoundariesData.raions.map { rn ->
            val pts = rn.polygon.map { p ->
                val (nx, ny) = GeoMath.projectNormalized(p.lat, p.lon)
                Offset(nx, ny)
            }
            val (cx, cy) = GeoMath.projectNormalized(rn.center.lat, rn.center.lon)
            ProjectedRaion(rn, pts, Offset(cx, cy))
        }
    }

    val projectedCities = remember {
        CityGazetteerData.cities.map { city ->
            val pts = city.boundaryPolygon.map { p ->
                val (nx, ny) = GeoMath.projectNormalized(p.lat, p.lon)
                Offset(nx, ny)
            }
            val (cx, cy) = GeoMath.projectNormalized(city.center.lat, city.center.lon)
            ProjectedCity(city, pts, Offset(cx, cy))
        }
    }

    val projectedRivers = remember {
        OblastPolygonsData.majorRivers.map { river ->
            river.name to river.points.map { p ->
                val (nx, ny) = GeoMath.projectNormalized(p.lat, p.lon)
                Offset(nx, ny)
            }
        }
    }

    val blackSeaCenter = remember {
        val (nx, ny) = GeoMath.projectNormalized(44.85, 30.85)
        Offset(nx, ny)
    }
    val azovSeaCenter = remember {
        val (nx, ny) = GeoMath.projectNormalized(46.05, 36.35)
        Offset(nx, ny)
    }
    val homeCoord = remember(homeLocation) {
        TargetGeoParser.resolveHomeCoordinate(homeLocation)
    }
    val homeBeaconNorm = remember(homeCoord) {
        homeCoord?.let { coord ->
            val (nx, ny) = GeoMath.projectNormalized(coord.lat, coord.lon)
            Offset(nx, ny)
        }
    }

    LaunchedEffect(focusRequest, canvasSize) {
        if (focusRequest != null && canvasSize.width > 0 && canvasSize.height > 0) {
            val targetZoom = focusRequest.zoom.coerceIn(0.85f, 8.0f)
            val baseScale = min(canvasSize.width.toFloat(), canvasSize.height.toFloat() * 1.18f)
            val mapH = baseScale * MERCATOR_HEIGHT_RATIO
            val mapOriginX = (canvasSize.width - baseScale) / 2f
            val mapOriginY = (canvasSize.height - mapH) / 2f
            val (nx, ny) = GeoMath.projectNormalized(focusRequest.coordinate.lat, focusRequest.coordinate.lon)
            val basePoint = Offset(mapOriginX + nx * baseScale, mapOriginY + ny * mapH)
            val centerScreen = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
            zoom = targetZoom
            panOffset = centerScreen - (basePoint - centerScreen) * zoom - centerScreen
            onZoomChanged(zoom)
        }
    }

    LaunchedEffect(externalZoomTrigger) {
        if (externalZoomTrigger != 0f) {
            val next = (zoom * externalZoomTrigger).coerceIn(0.85f, 8.0f)
            val ratio = next / zoom
            zoom = next
            panOffset *= ratio
            onZoomChanged(zoom)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_phase"
    )

    val motionStates = remember { mutableMapOf<String, TargetKinematicState>() }
    var motionFrameTick by remember { mutableLongStateOf(0L) }
    val latestTargets by rememberUpdatedState(targets)

    LaunchedEffect(animateTargetMotion) {
        if (!animateTargetMotion) {
            motionStates.values.forEach { it.lastFrameMillis = 0L }
            return@LaunchedEffect
        }
        while (isActive) {
            withFrameMillis { frameMs ->
                val activeKeys = HashSet<String>(latestTargets.size * 2)
                for (target in latestTargets) {
                    val key = targetMotionKey(target)
                    activeKeys.add(key)
                    val state = motionStates.getOrPut(key) {
                        TargetKinematicState(traveledKm = 0.0, lastFrameMillis = frameMs)
                    }
                    val dtMs = if (state.lastFrameMillis > 0L) (frameMs - state.lastFrameMillis).coerceIn(0L, 120L) else 0L
                    state.lastFrameMillis = frameMs

                    val maxKm = maxTravelDistanceKm(target)
                    if (maxKm > 0.0 && target.estimatedSpeedKmh > 0 && state.traveledKm < maxKm) {
                        val stepKm = (target.estimatedSpeedKmh / 3600.0) * TACTICAL_VISUAL_TIME_SCALE * (dtMs / 1000.0)
                        state.traveledKm = (state.traveledKm + stepKm).coerceAtMost(maxKm)
                    } else if (state.traveledKm > maxKm) {
                        state.traveledKm = maxKm
                    }
                }
                if (motionStates.size > activeKeys.size + 16) {
                    motionStates.keys.retainAll(activeKeys)
                }
                motionFrameTick = frameMs
            }
        }
    }

    val latestAnimateMotion by rememberUpdatedState(animateTargetMotion)
    val latestScaleFactor by rememberUpdatedState(scaleFactor)

    val textMeasurer = rememberTextMeasurer()

    fun mapTransform(norm: Offset, size: Size, currentZoom: Float, currentPan: Offset): Offset {
        val baseScale = min(size.width, size.height * 1.18f)
        val mapH = baseScale * MERCATOR_HEIGHT_RATIO
        val originX = (size.width - baseScale) / 2f
        val originY = (size.height - mapH) / 2f
        val base = Offset(originX + norm.x * baseScale, originY + norm.y * mapH)
        val center = Offset(size.width / 2f, size.height / 2f)
        return center + (base - center) * currentZoom + currentPan
    }

    fun screenToNormalized(screen: Offset, size: Size, currentZoom: Float, currentPan: Offset): Offset {
        val baseScale = min(size.width, size.height * 1.18f)
        val mapH = baseScale * MERCATOR_HEIGHT_RATIO
        val originX = (size.width - baseScale) / 2f
        val originY = (size.height - mapH) / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val base = center + (screen - center - currentPan) / currentZoom
        return Offset((base.x - originX) / baseScale, (base.y - originY) / mapH)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MapNeighborLand)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    val oldZoom = zoom
                    val newZoom = (oldZoom * gestureZoom).coerceIn(0.85f, 8.0f)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val zoomRatio = newZoom / oldZoom
                    panOffset = (panOffset - (centroid - center)) * zoomRatio + (centroid - center) + pan
                    zoom = newZoom
                    onZoomChanged(newZoom)
                }
            }
            .pointerInput(targets, projectedCities, projectedRaions, projectedOblasts, layers.showRaionBorders, zoom, panOffset) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val nextZoom = if (zoom < 2.2f) 3.0f else 1.04f
                        val ratio = nextZoom / zoom
                        panOffset = if (nextZoom <= 1.1f) {
                            Offset.Zero
                        } else {
                            (panOffset - (tap - center)) * ratio + (tap - center)
                        }
                        zoom = nextZoom
                        onZoomChanged(nextZoom)
                    },
                    onTap = { tap ->
                        val sizeF = Size(size.width.toFloat(), size.height.toFloat())
                        val hitRadius = 58f * latestScaleFactor.coerceAtLeast(1.0f)
                        val motionNow = latestAnimateMotion

                        // 1. Hit-test active RadarTargets (accounting for animated waypoint coordinate)
                        val hitTarget = targets.minByOrNull { target ->
                            val traveled = motionStates[targetMotionKey(target)]?.traveledKm ?: 0.0
                            val dispCoord = computeDisplayCoordinateAtKm(target, traveled, motionNow)
                            val (nx, ny) = GeoMath.projectNormalized(dispCoord.lat, dispCoord.lon)
                            val screenPos = mapTransform(Offset(nx, ny), sizeF, zoom, panOffset)
                            hypot(tap.x - screenPos.x, tap.y - screenPos.y)
                        }?.takeIf { target ->
                            val traveled = motionStates[targetMotionKey(target)]?.traveledKm ?: 0.0
                            val dispCoord = computeDisplayCoordinateAtKm(target, traveled, motionNow)
                            val (nx, ny) = GeoMath.projectNormalized(dispCoord.lat, dispCoord.lon)
                            val screenPos = mapTransform(Offset(nx, ny), sizeF, zoom, panOffset)
                            hypot(tap.x - screenPos.x, tap.y - screenPos.y) < hitRadius
                        }
                        if (hitTarget != null) {
                            onTargetTap(hitTarget)
                            return@detectTapGestures
                        }

                        // 2. Hit-test visible Settlements (Cities & Villages)
                        val hitCity = projectedCities
                            .filter { pc ->
                                when (pc.city.tier) {
                                    CityTier.CAPITAL, CityTier.METROPOLIS -> true
                                    CityTier.REGIONAL_HUB -> zoom >= 1.25f
                                    CityTier.DISTRICT_TOWN -> zoom >= 1.75f
                                    CityTier.VILLAGE -> zoom >= 2.20f
                                }
                            }
                            .minByOrNull { pc ->
                                val screenPos = mapTransform(pc.center, sizeF, zoom, panOffset)
                                hypot(tap.x - screenPos.x, tap.y - screenPos.y)
                            }?.takeIf { pc ->
                                val screenPos = mapTransform(pc.center, sizeF, zoom, panOffset)
                                hypot(tap.x - screenPos.x, tap.y - screenPos.y) < 42f
                            }
                        if (hitCity != null) {
                            onCityTap(hitCity.city)
                            return@detectTapGestures
                        }

                        // 3. Hit-test Raion (District) polygons (Kyiv districts checked first inside Kyiv)
                        val normTap = screenToNormalized(tap, sizeF, zoom, panOffset)
                        if (layers.showRaionBorders) {
                            val hitKyivDistrict = projectedRaions.firstOrNull { pr ->
                                pr.raion.oblastId == "kyiv_city" && containsNormalized(pr.points, normTap)
                            }
                            val hitRaion = hitKyivDistrict ?: projectedRaions.firstOrNull { pr ->
                                containsNormalized(pr.points, normTap)
                            }
                            if (hitRaion != null) {
                                onRaionTap(hitRaion.raion)
                                return@detectTapGestures
                            }
                        }

                        // 4. Hit-test Oblast polygons
                        val hitOblast = projectedOblasts.firstOrNull { po ->
                            containsNormalized(po.points, normTap)
                        }
                        if (hitOblast != null) {
                            onOblastTap(hitOblast.oblast)
                        } else {
                            onEmptyTap()
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 1. Black Sea & Sea of Azov Water Basin
            if (projectedSeaBasin.size >= 3) {
                val seaPath = Path().apply {
                    projectedSeaBasin.forEachIndexed { idx, pt ->
                        val sp = mapTransform(pt, size, zoom, panOffset)
                        if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                    }
                    close()
                }
                drawPath(path = seaPath, color = MapWaterFill)
            }

            // 2. Tactical Coordinate Grid
            if (layers.showRiversAndGrid) {
                drawCoordinateGrid(size, zoom, panOffset, ::mapTransform)
            }

            // 3. Sea Labels
            val bsScreen = mapTransform(blackSeaCenter, size, zoom, panOffset)
            if (isInsideCanvas(bsScreen, size, 120f)) {
                drawCenteredLabel(
                    textMeasurer = textMeasurer,
                    text = "ЧОРНЕ МОРЕ",
                    center = bsScreen,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 2.sp,
                        color = Color(0x4538BDF8)
                    )
                )
            }
            val azScreen = mapTransform(azovSeaCenter, size, zoom, panOffset)
            if (isInsideCanvas(azScreen, size, 120f)) {
                drawCenteredLabel(
                    textMeasurer = textMeasurer,
                    text = "АЗОВСЬКЕ МОРЕ",
                    center = azScreen,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 9.sp,
                        letterSpacing = 1.4.sp,
                        color = Color(0x4538BDF8)
                    )
                )
            }

            // 3b. International Neighboring Borders (subtle dashed cartographic context outside Ukraine)
            projectedNeighborBorders.forEach { borderLine ->
                if (borderLine.size < 2) return@forEach
                val nPath = Path().apply {
                    borderLine.forEachIndexed { idx, pt ->
                        val sp = mapTransform(pt, size, zoom, panOffset)
                        if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                    }
                }
                drawPath(
                    path = nPath,
                    color = Color(0x55526B87),
                    style = Stroke(
                        width = 1.3f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
                    )
                )
            }

            // 4. Base Ukraine Oblast Land Fills
            projectedOblasts.forEach { po ->
                val status = regionStatuses[po.oblast.id]
                val isSelected = po.oblast.id == selectedOblastId

                val path = Path().apply {
                    po.points.forEachIndexed { i, pt ->
                        val sp = mapTransform(pt, size, zoom, panOffset)
                        if (i == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                    }
                    close()
                }

                val fillColor = when {
                    !layers.showRaionBorders && layers.showAlertFills && status?.alertState == RegionAlertState.CRITICAL -> MapLandAlertFill
                    !layers.showRaionBorders && layers.showAlertFills && status?.alertState == RegionAlertState.WARNING -> MapLandWarningFill
                    !layers.showRaionBorders && layers.showAlertFills && status?.alertState == RegionAlertState.WATCH -> MapLandWatchFill
                    isSelected -> Color(0x2800E5FF)
                    else -> MapLandBase
                }
                drawPath(path = path, color = fillColor)
            }

            // 5. Per-Raion Alert Fills & Organic Administrative District Borders (including 10 Kyiv City districts)
            if (layers.showRaionBorders) {
                projectedRaions.forEach { pr ->
                    val status = raionStatuses[pr.raion.id]
                    val isSelected = pr.raion.id == selectedRaionId
                    val isWatchlisted = watchlistKeys.contains("raion:${pr.raion.id}")
                    val isKyivDistrict = pr.raion.oblastId == "kyiv_city"
                    val state = status?.alertState ?: RegionAlertState.CLEAR

                    val centerScreen = mapTransform(pr.center, size, zoom, panOffset)
                    if (!isInsideCanvas(centerScreen, size, margin = 420f)) return@forEach

                    val rPath = Path().apply {
                        pr.points.forEachIndexed { idx, pt ->
                            val sp = mapTransform(pt, size, zoom, panOffset)
                            if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                        }
                        close()
                    }

                    if (layers.showAlertFills || isSelected) {
                        val rFill = when {
                            isSelected -> Color(0x4200E5FF)
                            layers.showAlertFills && state == RegionAlertState.CRITICAL -> MapLandAlertFill
                            layers.showAlertFills && state == RegionAlertState.WARNING -> MapLandWarningFill
                            layers.showAlertFills && state == RegionAlertState.WATCH -> MapLandWatchFill
                            else -> Color.Transparent
                        }
                        if (rFill != Color.Transparent) {
                            drawPath(path = rPath, color = rFill)
                        }
                    }

                    val isAlerted = state != RegionAlertState.CLEAR
                    val isHomeRaion = homeLocation.raionId == pr.raion.id
                    val borderAlpha = when {
                        isSelected || isHomeRaion || isWatchlisted -> 0.95f
                        state == RegionAlertState.CRITICAL -> 0.72f
                        state == RegionAlertState.WARNING -> 0.65f
                        state == RegionAlertState.WATCH -> 0.56f
                        isKyivDistrict && zoom >= 2.2f -> 0.72f
                        zoom >= 1.55f -> 0.52f
                        else -> 0.34f
                    }
                    val strokeColor = when {
                        isSelected -> RadarCyan
                        isHomeRaion && state == RegionAlertState.CLEAR -> RadarGreen
                        isWatchlisted -> Color(0xFF38BDF8)
                        state == RegionAlertState.CRITICAL -> Color(0xFFE5B5B5).copy(alpha = borderAlpha)
                        state == RegionAlertState.WARNING -> MapRaionStroke.copy(alpha = 0.76f)
                        state == RegionAlertState.WATCH -> MapRaionStroke.copy(alpha = 0.62f)
                        else -> MapRaionStroke.copy(alpha = borderAlpha)
                    }
                    val strokeW = when {
                        isSelected || isHomeRaion -> 2.3f
                        isWatchlisted -> 1.8f
                        isAlerted -> 1.2f
                        isKyivDistrict && zoom >= 2.2f -> 1.25f
                        else -> 0.9f
                    }
                    drawPath(
                        path = rPath,
                        color = strokeColor,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 6. Major River Network (Dnipro, Desna, Dniester, Southern Bug, Siverskyi Donets)
            if (layers.showRiversAndGrid) {
                projectedRivers.forEach { (name, pts) ->
                    if (pts.size < 2) return@forEach
                    val rPath = Path().apply {
                        pts.forEachIndexed { idx, pt ->
                            val sp = mapTransform(pt, size, zoom, panOffset)
                            if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                        }
                    }
                    val baseWidth = if (name == "Дніпро") 2.8f else 1.7f
                    drawPath(
                        path = rPath,
                        color = Color(0x5200B4D8),
                        style = Stroke(width = baseWidth * zoom.coerceIn(0.85f, 2.2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 7. Oblast Borders
            if (layers.showOblastBorders) {
                projectedOblasts.forEach { po ->
                    val status = regionStatuses[po.oblast.id]
                    val isSelected = po.oblast.id == selectedOblastId
                    val isWatchlisted = watchlistKeys.contains("oblast:${po.oblast.id}")

                    val path = Path().apply {
                        po.points.forEachIndexed { i, pt ->
                            val sp = mapTransform(pt, size, zoom, panOffset)
                            if (i == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                        }
                        close()
                    }
                    val strokeColor = when {
                        isSelected -> RadarCyan
                        isWatchlisted -> Color(0xFF38BDF8)
                        status?.alertState == RegionAlertState.CRITICAL -> Color(0xFFFCA5A5)
                        status?.alertState == RegionAlertState.WARNING -> MapOblastStroke
                        status?.alertState == RegionAlertState.WATCH -> MapOblastStroke.copy(alpha = 0.86f)
                        else -> MapOblastStroke.copy(alpha = 0.72f)
                    }
                    val strokeWidth = if (isSelected) 2.8f else if (isWatchlisted) 2.2f else 1.75f
                    drawPath(
                        path = path,
                        color = strokeColor,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 8. High-Resolution National State Border of Ukraine
            if (layers.showNationalBorder && projectedNationalBorder.size >= 3) {
                val borderPath = Path().apply {
                    projectedNationalBorder.forEachIndexed { idx, pt ->
                        val sp = mapTransform(pt, size, zoom, panOffset)
                        if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                    }
                    close()
                }
                drawPath(
                    path = borderPath,
                    color = Color(0x30E4ECC2),
                    style = Stroke(width = 5.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = borderPath,
                    color = Color(0xEEE4ECC2),
                    style = Stroke(width = 2.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 9. Settlement Administrative Boundaries (Cities, Towns & Villages — with viewport culling)
            if (layers.showCityBoundaries) {
                projectedCities.forEach { pc ->
                    val isSelectedCity = pc.city.id == selectedCityId
                    val isWatchCity = watchlistKeys.contains("city:${pc.city.id}")
                    val visible = when (pc.city.tier) {
                        CityTier.CAPITAL, CityTier.METROPOLIS -> true
                        CityTier.REGIONAL_HUB -> zoom >= 1.15f || isSelectedCity
                        CityTier.DISTRICT_TOWN -> zoom >= 1.55f || isSelectedCity || isWatchCity
                        CityTier.VILLAGE -> zoom >= 2.15f || isSelectedCity || isWatchCity
                    }
                    if (!visible) return@forEach

                    val centerScreen = mapTransform(pc.center, size, zoom, panOffset)
                    if (!isInsideCanvas(centerScreen, size, margin = 90f)) return@forEach

                    val cityPath = Path().apply {
                        pc.points.forEachIndexed { idx, pt ->
                            val sp = mapTransform(pt, size, zoom, panOffset)
                            if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                        }
                        close()
                    }
                    drawPath(
                        path = cityPath,
                        color = if (isSelectedCity) Color(0x4400E5FF) else MapCityFill
                    )
                    drawPath(
                        path = cityPath,
                        color = when {
                            isSelectedCity -> RadarCyan
                            isWatchCity -> Color(0xFF22C55E)
                            else -> MapCityBorderStroke.copy(
                                alpha = if (pc.city.tier == CityTier.CAPITAL || pc.city.tier == CityTier.METROPOLIS) 0.85f
                                else if (zoom >= 1.5f) 0.78f else 0.50f
                            )
                        },
                        style = Stroke(
                            width = if (isSelectedCity) 2.5f else if (pc.city.tier == CityTier.CAPITAL || pc.city.tier == CityTier.METROPOLIS) 1.65f else 1.25f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = if (pc.city.tier == CityTier.DISTRICT_TOWN || pc.city.tier == CityTier.VILLAGE) {
                                PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
                            } else null
                        )
                    )
                }
            }

            // 10. Oblast Labels (low zoom) + Raion Labels (incl. 10 Kyiv districts) & Approaching ETA Badges
            if (zoom < 1.8f) {
                projectedOblasts.forEach { po ->
                    if (po.oblast.id == "kyiv_city") return@forEach
                    val centerScreen = mapTransform(po.center, size, zoom, panOffset)
                    if (!isInsideCanvas(centerScreen, size)) return@forEach
                    val status = regionStatuses[po.oblast.id]
                    val labelColor = when (status?.alertState) {
                        RegionAlertState.CRITICAL -> Color(0xFFFFB3C1)
                        RegionAlertState.WARNING -> ThreatUavAmber
                        RegionAlertState.WATCH -> ThreatAlertYellow
                        else -> TextMuted.copy(alpha = 0.72f)
                    }
                    drawCenteredLabel(
                        textMeasurer = textMeasurer,
                        text = po.oblast.shortCode,
                        center = centerScreen,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            color = labelColor
                        )
                    )
                }
            }

            if (layers.showRaionBorders) {
                projectedRaions.forEach { pr ->
                    val status = raionStatuses[pr.raion.id]
                    val hasEta = status?.etaMinutes != null
                    val isAlerted = status != null && status.alertState != RegionAlertState.CLEAR
                    val isKyivDistrict = pr.raion.oblastId == "kyiv_city"
                    val showName = if (isKyivDistrict) {
                        zoom >= 2.75f ||
                            (homeLocation.oblastId == "kyiv_city" && zoom >= 2.10f) ||
                            pr.raion.id == selectedRaionId
                    } else {
                        zoom >= 1.85f || pr.raion.id == selectedRaionId
                    }
                    val showRaionBlock = showName || (hasEta && zoom >= 1.15f)
                    if (!showRaionBlock) return@forEach

                    val centerScreen = mapTransform(pr.center, size, zoom, panOffset)
                    if (!isInsideCanvas(centerScreen, size)) return@forEach

                    if (showName) {
                        val cleanName = pr.raion.nameUk.replace(" р-н", "")
                        drawCenteredLabel(
                            textMeasurer = textMeasurer,
                            text = cleanName,
                            center = centerScreen + Offset(0f, -10f),
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = if (isAlerted) FontWeight.Bold else FontWeight.Medium,
                                fontSize = if (isKyivDistrict) 8.4.sp else 8.8.sp,
                                color = when {
                                    pr.raion.id == selectedRaionId -> RadarCyan
                                    status?.alertState == RegionAlertState.CRITICAL -> Color(0xFFFFCDD5)
                                    status?.alertState == RegionAlertState.WARNING -> ThreatUavAmber
                                    status?.alertState == RegionAlertState.WATCH -> ThreatAlertYellow
                                    else -> TextMuted.copy(alpha = 0.88f)
                                }
                            )
                        )
                    }
                    if (hasEta) {
                        drawTargetTag(
                            textMeasurer = textMeasurer,
                            text = "⏱ ~${status.etaMinutes}хв",
                            anchor = centerScreen + Offset(0f, 8f),
                            accentColor = ThreatAlertYellow,
                            scale = 0.92f
                        )
                    }
                }
            }

            // 11. City & Village Beacons + Labels (with early viewport culling for 700+ villages)
            projectedCities.forEach { pc ->
                val isSelectedCity = pc.city.id == selectedCityId
                val isWatchCity = watchlistKeys.contains("city:${pc.city.id}")
                val showMarker = when (pc.city.tier) {
                    CityTier.CAPITAL, CityTier.METROPOLIS -> true
                    CityTier.REGIONAL_HUB -> zoom >= 1.25f || isSelectedCity
                    CityTier.DISTRICT_TOWN -> zoom >= 1.75f || isSelectedCity || isWatchCity
                    CityTier.VILLAGE -> zoom >= 2.20f || isSelectedCity || isWatchCity
                }
                if (!showMarker) return@forEach
                val centerScreen = mapTransform(pc.center, size, zoom, panOffset)
                if (!isInsideCanvas(centerScreen, size, margin = 60f)) return@forEach

                val dotRadius = when (pc.city.tier) {
                    CityTier.CAPITAL -> 4.5f
                    CityTier.METROPOLIS -> 3.8f
                    CityTier.REGIONAL_HUB -> 3.0f
                    CityTier.DISTRICT_TOWN -> 2.4f
                    CityTier.VILLAGE -> 2.0f
                }
                drawCircle(
                    color = if (isWatchCity) Color(0xFF22C55E) else if (isSelectedCity) RadarCyan else TextSecondary,
                    radius = dotRadius,
                    center = centerScreen
                )

                if (layers.showCityLabels) {
                    val showLabel = pc.city.tier == CityTier.CAPITAL ||
                        (pc.city.tier == CityTier.METROPOLIS && zoom >= 0.95f) ||
                        (pc.city.tier == CityTier.REGIONAL_HUB && zoom >= 1.40f) ||
                        (pc.city.tier == CityTier.DISTRICT_TOWN && zoom >= 1.90f) ||
                        (pc.city.tier == CityTier.VILLAGE && zoom >= 2.40f) ||
                        isSelectedCity || isWatchCity

                    if (showLabel) {
                        val labelText = if (pc.city.tier == CityTier.VILLAGE) "с. ${pc.city.nameUk}" else pc.city.nameUk
                        drawCenteredLabel(
                            textMeasurer = textMeasurer,
                            text = labelText,
                            center = centerScreen + Offset(0f, dotRadius + 12f),
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = if (pc.city.tier == CityTier.CAPITAL || isSelectedCity) FontWeight.Bold else FontWeight.Medium,
                                fontSize = when (pc.city.tier) {
                                    CityTier.CAPITAL -> 11.5.sp
                                    CityTier.VILLAGE -> 8.8.sp
                                    else -> 10.sp
                                },
                                color = if (isSelectedCity) RadarCyan else TextPrimary.copy(alpha = 0.88f)
                            )
                        )
                    }
                }
            }

            // 11b. User Home Beacon + 15 km / 35 km Proximity Safety Rings
            if (homeBeaconNorm != null && homeCoord != null && homeLocation.isConfigured) {
                val homePos = mapTransform(homeBeaconNorm, size, zoom, panOffset)
                val (refNx, refNy) = GeoMath.projectNormalized(homeCoord.lat, homeCoord.lon + 0.25)
                val refScreen = mapTransform(Offset(refNx, refNy), size, zoom, panOffset)
                val refDistKm = GeoMath.distanceKm(homeCoord, LatLon(homeCoord.lat, homeCoord.lon + 0.25))
                val pxPerKm = if (refDistKm > 0.1) hypot(refScreen.x - homePos.x, refScreen.y - homePos.y) / refDistKm.toFloat() else 0f

                if (isInsideCanvas(homePos, size, margin = 240f) && pxPerKm > 0.2f) {
                    val r15 = 15f * pxPerKm
                    val r35 = 35f * pxPerKm
                    if (r15 >= 24f && r15 <= size.maxDimension * 1.4f) {
                        drawCircle(
                            color = RadarGreen.copy(alpha = 0.26f),
                            radius = r15,
                            center = homePos,
                            style = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f)))
                        )
                        drawCenteredLabel(
                            textMeasurer = textMeasurer,
                            text = "15 км",
                            center = homePos + Offset(0f, r15 + 9f),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 8.sp,
                                color = RadarGreen.copy(alpha = 0.72f)
                            )
                        )
                    }
                    if (r35 >= 42f && r35 <= size.maxDimension * 1.6f) {
                        drawCircle(
                            color = RadarCyan.copy(alpha = 0.20f),
                            radius = r35,
                            center = homePos,
                            style = Stroke(width = 1.1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 8f)))
                        )
                        drawCenteredLabel(
                            textMeasurer = textMeasurer,
                            text = "35 км",
                            center = homePos + Offset(0f, r35 + 9f),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 8.sp,
                                color = RadarCyan.copy(alpha = 0.65f)
                            )
                        )
                    }
                }

                if (isInsideCanvas(homePos, size, margin = 60f)) {
                    val homePulse = 14f + pulsePhase * 16f
                    drawCircle(
                        color = RadarGreen.copy(alpha = (1f - pulsePhase) * 0.45f),
                        radius = homePulse,
                        center = homePos,
                        style = Stroke(width = 2.0f)
                    )
                    drawCircle(
                        color = RadarDeepBg.copy(alpha = 0.9f),
                        radius = 8.5f,
                        center = homePos
                    )
                    drawCircle(
                        color = RadarGreen,
                        radius = 8.5f,
                        center = homePos,
                        style = Stroke(width = 2.2f)
                    )
                    drawCircle(
                        color = RadarGreen,
                        radius = 3.5f,
                        center = homePos
                    )
                    drawTargetTag(
                        textMeasurer = textMeasurer,
                        text = "ВИ: ${homeLocation.displayLabel}",
                        anchor = homePos + Offset(0f, -20f),
                        accentColor = RadarGreen
                    )
                }
            }

            // 12. Point-to-Point Route Polylines, Waypoints & Monotonic Speed-Based Target Motion
            val frameNow = motionFrameTick // subscribe Canvas draw phase to 60fps motion ticker
            targets.forEach { target ->
                val isSelected = target.id == selectedTargetId
                val threatColor = target.threatType.color
                val isHighSpeedMissile = target.threatType == ThreatType.CRUISE_MISSILE ||
                    target.threatType == ThreatType.BALLISTIC
                val traveledKm = if (animateTargetMotion && frameNow >= 0L) {
                    motionStates[targetMotionKey(target)]?.traveledKm ?: 0.0
                } else 0.0
                val maxTravelKm = maxTravelDistanceKm(target)
                val hasReachedEndpoint = animateTargetMotion && maxTravelKm > 0.0 && traveledKm >= maxTravelKm - 0.05

                val relevance = if (homeLocation.isConfigured) {
                    TargetGeoParser.evaluateHomeRelevance(target, homeLocation)
                } else null
                val highlightTarget = relevance?.isRelevant == true

                // 12a. Draw multi-point route polyline & waypoint nodes (straight supersonic track for missiles)
                if (layers.showTrajectoryVectors && target.waypoints.size >= 2) {
                    val wpScreens = target.waypoints.map { wp ->
                        val (wx, wy) = GeoMath.projectNormalized(wp.lat, wp.lon)
                        mapTransform(Offset(wx, wy), size, zoom, panOffset)
                    }
                    if (wpScreens.any { isInsideCanvas(it, size, margin = 180f) }) {
                        val routePath = Path().apply {
                            wpScreens.forEachIndexed { idx, pt ->
                                if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                            }
                        }
                        drawPath(
                            path = routePath,
                            color = threatColor.copy(alpha = if (isSelected) 0.35f else 0.18f),
                            style = Stroke(width = 5.5f * scaleFactor.coerceAtMost(1.35f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = routePath,
                            color = threatColor.copy(alpha = if (isSelected) 0.95f else 0.76f),
                            style = Stroke(
                                width = (if (isHighSpeedMissile) 2.6f else 2.2f) * scaleFactor.coerceAtMost(1.35f),
                                cap = StrokeCap.Round,
                                pathEffect = if (isHighSpeedMissile) null else PathEffect.dashPathEffect(floatArrayOf(9f, 6f))
                            )
                        )
                        wpScreens.forEachIndexed { idx, pt ->
                            if (!isInsideCanvas(pt, size, margin = 60f)) return@forEachIndexed
                            val isEndpoint = idx == wpScreens.lastIndex
                            val nodeR = (if (isEndpoint) 4.8f else 3.6f) * scaleFactor.coerceIn(0.85f, 1.3f)
                            drawCircle(color = RadarDeepBg, radius = nodeR, center = pt)
                            drawCircle(
                                color = threatColor.copy(alpha = 0.9f),
                                radius = nodeR,
                                center = pt,
                                style = Stroke(width = 1.8f)
                            )
                            val lbl = target.waypointLabels.getOrNull(idx)
                            if (!lbl.isNullOrBlank() && (isSelected || zoom >= 2.2f)) {
                                drawCenteredLabel(
                                    textMeasurer = textMeasurer,
                                    text = "${idx + 1}.$lbl",
                                    center = pt + Offset(0f, -nodeR - 9f),
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 8.2.sp,
                                        color = threatColor.copy(alpha = 0.92f)
                                    )
                                )
                            }
                        }
                    }
                }

                // 12b. Monotonic position along waypoints based on message-calculated speed (holds at end point)
                val displayCoord = computeDisplayCoordinateAtKm(target, traveledKm, animateTargetMotion)
                val (nx, ny) = GeoMath.projectNormalized(displayCoord.lat, displayCoord.lon)
                val pos = mapTransform(Offset(nx, ny), size, zoom, panOffset)
                if (!isInsideCanvas(pos, size, margin = 110f)) return@forEach

                val auraRadius = (18f + pulsePhase * 24f) * scaleFactor
                drawCircle(
                    color = threatColor.copy(alpha = (1f - pulsePhase) * if (highlightTarget) 0.62f else 0.38f),
                    radius = auraRadius,
                    center = pos,
                    style = Stroke(width = (if (highlightTarget) 2.5f else 1.8f) * scaleFactor.coerceAtMost(1.5f))
                )
                if (isSelected || highlightTarget || hasReachedEndpoint) {
                    drawCircle(
                        color = (if (isSelected) TextPrimary else threatColor).copy(alpha = if (hasReachedEndpoint) 0.72f else 0.90f),
                        radius = (if (isSelected) 24f else 19f) * scaleFactor,
                        center = pos,
                        style = Stroke(
                            width = 2.0f,
                            pathEffect = if (hasReachedEndpoint) null else PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                        )
                    )
                }

                val liveHeading = if (animateTargetMotion && target.waypoints.size >= 2) {
                    computeSegmentHeadingAtKm(target, traveledKm) ?: target.headingDegrees
                } else {
                    target.headingDegrees
                }

                if (layers.showTrajectoryVectors && liveHeading != null && !hasReachedEndpoint) {
                    val vectorLen = if (isHighSpeedMissile) {
                        (76f + target.threatType.priority * 10f) * zoom.coerceIn(0.95f, 1.9f) * scaleFactor.coerceIn(0.85f, 1.4f)
                    } else {
                        (48f + target.threatType.priority * 8f) * zoom.coerceIn(0.9f, 1.8f) * scaleFactor.coerceIn(0.85f, 1.4f)
                    }
                    drawTrajectoryVector(
                        origin = pos,
                        headingDeg = liveHeading,
                        color = threatColor,
                        lengthPx = vectorLen,
                        isHighSpeedMissile = isHighSpeedMissile
                    )
                }

                drawTargetGlyph(
                    center = pos,
                    threatType = target.threatType,
                    headingDeg = liveHeading ?: 0f,
                    color = threatColor,
                    scale = scaleFactor,
                    isSelected = isSelected
                )

                val badge = buildString {
                    append(target.threatType.shortCode.uppercase(Locale.getDefault()))
                    if (target.quantity > 1) append(" ×${target.quantity}")
                    if (relevance?.isRelevant == true && relevance.etaMinutes != null && relevance.etaMinutes > 0) {
                        append(" ~${relevance.etaMinutes}хв")
                    } else if (target.nextApproachingEtaMinutes != null) {
                        append(" ${target.nextApproachingEtaMinutes}хв")
                    }
                }
                drawTargetTag(
                    textMeasurer = textMeasurer,
                    text = badge,
                    anchor = pos + Offset(0f, 18f * scaleFactor + 5f),
                    accentColor = threatColor,
                    scale = 0.85f + 0.14f * scaleFactor
                )
            }

            // 13. HUD Geodesic Scale Bar (bottom-left) & Live Coordinate Readout (bottom-right)
            drawGeodesicScaleBar(
                textMeasurer = textMeasurer,
                size = size,
                zoom = zoom,
                panOffset = panOffset,
                transform = ::mapTransform,
                screenToNorm = ::screenToNormalized
            )
            drawCenterCoordinateHud(
                textMeasurer = textMeasurer,
                size = size,
                zoom = zoom,
                panOffset = panOffset,
                screenToNorm = ::screenToNormalized
            )
        }
    }
}

private fun targetMotionKey(target: RadarTarget): String {
    val startCell = target.waypoints.firstOrNull()?.let {
        "${(it.lat * 20).toInt()}_${(it.lon * 20).toInt()}"
    } ?: "${(target.coordinate.lat * 20).toInt()}_${(target.coordinate.lon * 20).toInt()}"
    return "${target.threatType.name}:$startCell:${target.destinationLabel ?: target.locationLabel}"
}

private fun maxTravelDistanceKm(target: RadarTarget): Double {
    val pts = target.waypoints
    if (pts.size >= 2) {
        var total = 0.0
        for (i in 0 until pts.lastIndex) {
            total += GeoMath.distanceKm(pts[i], pts[i + 1]).coerceAtLeast(0.5)
        }
        return total
    }
    if (target.headingDegrees != null && target.estimatedSpeedKmh > 0) {
        return when (target.threatType) {
            ThreatType.BALLISTIC -> 72.0
            ThreatType.CRUISE_MISSILE -> 45.0
            ThreatType.AVIATION, ThreatType.CAB_GLIDE_BOMB -> 28.0
            else -> 16.0
        }
    }
    return 0.0
}

private fun computeDisplayCoordinateAtKm(
    target: RadarTarget,
    traveledKm: Double,
    animate: Boolean
): LatLon {
    if (!animate) return target.coordinate
    val pts = target.waypoints
    if (pts.size >= 2) {
        val segLengths = DoubleArray(pts.size - 1) { i ->
            GeoMath.distanceKm(pts[i], pts[i + 1]).coerceAtLeast(0.5)
        }
        val totalLen = segLengths.sum()
        if (totalLen <= 0.1) return target.coordinate
        val clampedDist = traveledKm.coerceIn(0.0, totalLen)
        if (clampedDist >= totalLen - 1e-4) return pts.last()
        var acc = 0.0
        for (i in segLengths.indices) {
            val seg = segLengths[i]
            if (acc + seg >= clampedDist || i == segLengths.lastIndex) {
                val localT = ((clampedDist - acc) / seg).coerceIn(0.0, 1.0)
                return LatLon(
                    lat = pts[i].lat + (pts[i + 1].lat - pts[i].lat) * localT,
                    lon = pts[i].lon + (pts[i + 1].lon - pts[i].lon) * localT
                )
            }
            acc += seg
        }
        return pts.last()
    }

    val heading = target.headingDegrees ?: return target.coordinate
    if (target.estimatedSpeedKmh <= 0) return target.coordinate
    val maxKm = maxTravelDistanceKm(target)
    val travelKm = traveledKm.coerceIn(0.0, maxKm)
    val rad = Math.toRadians(heading.toDouble())
    val dLat = (travelKm / 111.32) * cos(rad)
    val dLon = (travelKm / (111.32 * cos(Math.toRadians(target.coordinate.lat)).coerceAtLeast(0.3))) * sin(rad)
    return LatLon(target.coordinate.lat + dLat, target.coordinate.lon + dLon)
}

private fun computeSegmentHeadingAtKm(target: RadarTarget, traveledKm: Double): Float? {
    val pts = target.waypoints
    if (pts.size < 2) return target.headingDegrees
    val segLengths = DoubleArray(pts.size - 1) { i ->
        GeoMath.distanceKm(pts[i], pts[i + 1]).coerceAtLeast(0.5)
    }
    val totalLen = segLengths.sum()
    val clampedDist = traveledKm.coerceIn(0.0, totalLen)
    var acc = 0.0
    for (i in segLengths.indices) {
        val seg = segLengths[i]
        if (acc + seg >= clampedDist || i == segLengths.lastIndex) {
            return GeoMath.bearingDegrees(pts[i], pts[i + 1])
        }
        acc += seg
    }
    return GeoMath.bearingDegrees(pts[pts.lastIndex - 1], pts.last())
}

private fun DrawScope.drawGeodesicScaleBar(
    textMeasurer: TextMeasurer,
    size: Size,
    zoom: Float,
    panOffset: Offset,
    transform: (Offset, Size, Float, Offset) -> Offset,
    screenToNorm: (Offset, Size, Float, Offset) -> Offset
) {
    if (size.width < 100f || size.height < 200f) return
    val center = Offset(size.width / 2f, size.height / 2f)
    val normCenter = screenToNorm(center, size, zoom, panOffset)
    // Approximate inverse of GeoMath.projectNormalized around Ukraine
    val latCenter = (52.65 - normCenter.y * (52.65 - 44.10)).coerceIn(44.0, 53.0)
    val lonCenter = (21.85 + normCenter.x * (40.50 - 21.85)).coerceIn(21.0, 41.0)
    val (n1x, n1y) = GeoMath.projectNormalized(latCenter, lonCenter)
    val (n2x, n2y) = GeoMath.projectNormalized(latCenter, lonCenter + 0.5)
    val p1 = transform(Offset(n1x, n1y), size, zoom, panOffset)
    val p2 = transform(Offset(n2x, n2y), size, zoom, panOffset)
    val kmDelta = GeoMath.distanceKm(LatLon(latCenter, lonCenter), LatLon(latCenter, lonCenter + 0.5))
    val pxPerKm = if (kmDelta > 0.1) hypot(p2.x - p1.x, p2.y - p1.y) / kmDelta.toFloat() else return
    if (pxPerKm <= 0.05f) return

    val candidatesKm = intArrayOf(200, 100, 50, 25, 10, 5, 2, 1)
    val targetPx = 76.dp.toPx()
    val chosenKm = candidatesKm.minByOrNull { kotlin.math.abs(it * pxPerKm - targetPx) } ?: 50
    val barPx = (chosenKm * pxPerKm).coerceIn(32f, 150.dp.toPx())

    val startX = 16.dp.toPx()
    val baseY = size.height - 102.dp.toPx()
    val tickH = 5.dp.toPx()

    drawRoundRect(
        color = Color(0xD80A1110),
        topLeft = Offset(startX - 6f, baseY - 22f),
        size = Size(barPx + 14f, 32f),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawLine(RadarGreen, Offset(startX, baseY), Offset(startX + barPx, baseY), strokeWidth = 2.0f)
    drawLine(RadarGreen, Offset(startX, baseY - tickH), Offset(startX, baseY + 1f), strokeWidth = 2.0f)
    drawLine(RadarGreen, Offset(startX + barPx, baseY - tickH), Offset(startX + barPx, baseY + 1f), strokeWidth = 2.0f)

    val layout = textMeasurer.measure(
        text = "$chosenKm км",
        style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = TextPrimary
        )
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(startX + (barPx - layout.size.width) / 2f, baseY - layout.size.height - 4f)
    )
}

private fun DrawScope.drawCenterCoordinateHud(
    textMeasurer: TextMeasurer,
    size: Size,
    zoom: Float,
    panOffset: Offset,
    screenToNorm: (Offset, Size, Float, Offset) -> Offset
) {
    if (size.width < 180f || size.height < 200f) return
    val center = Offset(size.width / 2f, size.height / 2f)
    val normCenter = screenToNorm(center, size, zoom, panOffset)
    val latLon = GeoMath.unprojectNormalized(normCenter.x, normCenter.y)
    val coordText = String.format(Locale.US, "%.4f° E / %.4f° N", latLon.lon, latLon.lat)

    val layout = textMeasurer.measure(
        text = coordText,
        style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            color = RadarGreen
        )
    )
    val padH = 8.dp.toPx()
    val padV = 4.dp.toPx()
    val w = layout.size.width + padH * 2
    val h = layout.size.height + padV * 2
    val topLeft = Offset(size.width - w - 12.dp.toPx(), size.height - h - 92.dp.toPx())

    drawRoundRect(
        color = TacticalCoordBg,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawRoundRect(
        color = TacticalCoordBorder,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(4f, 4f),
        style = Stroke(width = 1.2f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(topLeft.x + padH, topLeft.y + padV)
    )
}

private fun DrawScope.drawCoordinateGrid(
    size: Size,
    zoom: Float,
    panOffset: Offset,
    transform: (Offset, Size, Float, Offset) -> Offset
) {
    val lats = listOf(45.0, 46.5, 48.0, 49.5, 51.0, 52.5)
    val lons = listOf(22.0, 25.0, 28.0, 31.0, 34.0, 37.0, 40.0)
    for (lat in lats) {
        val (x1, y1) = GeoMath.projectNormalized(lat, 21.85)
        val (x2, y2) = GeoMath.projectNormalized(lat, 40.50)
        val p1 = transform(Offset(x1, y1), size, zoom, panOffset)
        val p2 = transform(Offset(x2, y2), size, zoom, panOffset)
        drawLine(MapGridStroke, p1, p2, strokeWidth = 1f)
    }
    for (lon in lons) {
        val (x1, y1) = GeoMath.projectNormalized(44.20, lon)
        val (x2, y2) = GeoMath.projectNormalized(52.55, lon)
        val p1 = transform(Offset(x1, y1), size, zoom, panOffset)
        val p2 = transform(Offset(x2, y2), size, zoom, panOffset)
        drawLine(MapGridStroke, p1, p2, strokeWidth = 1f)
    }
}

private fun DrawScope.drawTrajectoryVector(
    origin: Offset,
    headingDeg: Float,
    color: Color,
    lengthPx: Float,
    isHighSpeedMissile: Boolean = false
) {
    val rad = Math.toRadians((headingDeg - 90f).toDouble())
    val end = Offset(
        origin.x + (cos(rad) * lengthPx).toFloat(),
        origin.y + (sin(rad) * lengthPx).toFloat()
    )
    val spread = if (isHighSpeedMissile) 0.14 else 0.24
    val cone1 = Offset(
        origin.x + (cos(rad - spread) * lengthPx * 0.94).toFloat(),
        origin.y + (sin(rad - spread) * lengthPx * 0.94).toFloat()
    )
    val cone2 = Offset(
        origin.x + (cos(rad + spread) * lengthPx * 0.94).toFloat(),
        origin.y + (sin(rad + spread) * lengthPx * 0.94).toFloat()
    )
    val conePath = Path().apply {
        moveTo(origin.x, origin.y)
        lineTo(cone1.x, cone1.y)
        lineTo(cone2.x, cone2.y)
        close()
    }
    drawPath(conePath, color = color.copy(alpha = if (isHighSpeedMissile) 0.18f else 0.14f))

    if (isHighSpeedMissile) {
        // Straight supersonic missile vector with glowing wake
        drawLine(
            color = color.copy(alpha = 0.28f),
            start = origin,
            end = end,
            strokeWidth = 6.0f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color.copy(alpha = 0.94f),
            start = origin,
            end = end,
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
        // Mid-vector chevron speed marker
        val mid = Offset(
            origin.x + (cos(rad) * lengthPx * 0.55).toFloat(),
            origin.y + (sin(rad) * lengthPx * 0.55).toFloat()
        )
        val tickSize = 7f
        drawLine(
            color = color.copy(alpha = 0.9f),
            start = mid,
            end = Offset(mid.x - (cos(rad - 0.55) * tickSize).toFloat(), mid.y - (sin(rad - 0.55) * tickSize).toFloat()),
            strokeWidth = 2.0f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color.copy(alpha = 0.9f),
            start = mid,
            end = Offset(mid.x - (cos(rad + 0.55) * tickSize).toFloat(), mid.y - (sin(rad + 0.55) * tickSize).toFloat()),
            strokeWidth = 2.0f,
            cap = StrokeCap.Round
        )
    } else {
        drawLine(
            color = color.copy(alpha = 0.85f),
            start = origin,
            end = end,
            strokeWidth = 2.4f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f))
        )
    }

    val headSize = if (isHighSpeedMissile) 11f else 9f
    val left = Offset(
        end.x - (cos(rad - 0.45) * headSize).toFloat(),
        end.y - (sin(rad - 0.45) * headSize).toFloat()
    )
    val right = Offset(
        end.x - (cos(rad + 0.45) * headSize).toFloat(),
        end.y - (sin(rad + 0.45) * headSize).toFloat()
    )
    drawLine(color, end, left, strokeWidth = 2.6f, cap = StrokeCap.Round)
    drawLine(color, end, right, strokeWidth = 2.6f, cap = StrokeCap.Round)
}

private fun DrawScope.drawTargetGlyph(
    center: Offset,
    threatType: ThreatType,
    headingDeg: Float,
    color: Color,
    scale: Float = 1.0f,
    isSelected: Boolean = false
) {
    // Clean white silhouette with sharp dark outline (matching screenshot markers)
    val outlineColor = Color(0xFF0A0D0E)
    if (isSelected) {
        drawCircle(
            color = color.copy(alpha = 0.25f),
            radius = 16f * scale,
            center = center
        )
    }

    rotate(degrees = headingDeg, pivot = center) {
        when (threatType) {
            ThreatType.UAV, ThreatType.RECON_DRONE -> {
                val fill = if (threatType == ThreatType.RECON_DRONE) Color(0xFFE2E8F0) else Color(0xFFF8FAFC)
                val delta = Path().apply {
                    moveTo(center.x, center.y - 10.5f * scale)
                    lineTo(center.x + 9.2f * scale, center.y + 7.2f * scale)
                    lineTo(center.x + 2.2f * scale, center.y + 4.4f * scale)
                    lineTo(center.x, center.y + 6.5f * scale)
                    lineTo(center.x - 2.2f * scale, center.y + 4.4f * scale)
                    lineTo(center.x - 9.2f * scale, center.y + 7.2f * scale)
                    close()
                }
                drawPath(delta, color = outlineColor, style = Stroke(width = 3.2f * scale, join = StrokeJoin.Round))
                drawPath(delta, color = fill)
            }
            ThreatType.CRUISE_MISSILE, ThreatType.BALLISTIC -> {
                // Supersonic exhaust flame + crisp rocket body
                drawLine(
                    color = color.copy(alpha = 0.85f),
                    start = Offset(center.x, center.y + 6f * scale),
                    end = Offset(center.x, center.y + 14f * scale),
                    strokeWidth = 2.8f * scale,
                    cap = StrokeCap.Round
                )
                val missile = Path().apply {
                    moveTo(center.x, center.y - 12f * scale)
                    lineTo(center.x + 4.8f * scale, center.y - 1f * scale)
                    lineTo(center.x + 6.2f * scale, center.y + 8f * scale)
                    lineTo(center.x, center.y + 4.8f * scale)
                    lineTo(center.x - 6.2f * scale, center.y + 8f * scale)
                    lineTo(center.x - 4.8f * scale, center.y - 1f * scale)
                    close()
                }
                drawPath(missile, color = outlineColor, style = Stroke(width = 3.0f * scale, join = StrokeJoin.Round))
                drawPath(missile, color = if (threatType == ThreatType.BALLISTIC) ThreatBallisticRed else Color(0xFFF8FAFC))
            }
            ThreatType.CAB_GLIDE_BOMB -> {
                val cab = Path().apply {
                    moveTo(center.x, center.y - 9f * scale)
                    lineTo(center.x + 9f * scale, center.y)
                    lineTo(center.x, center.y + 9f * scale)
                    lineTo(center.x - 9f * scale, center.y)
                    close()
                }
                drawPath(cab, color = outlineColor, style = Stroke(width = 2.8f * scale, join = StrokeJoin.Round))
                drawPath(cab, color = color)
            }
            else -> {
                drawCircle(color = outlineColor, radius = 7.5f * scale, center = center)
                drawCircle(color = color, radius = 5.5f * scale, center = center)
            }
        }
    }
}

private fun DrawScope.drawCenteredLabel(
    textMeasurer: TextMeasurer,
    text: String,
    center: Offset,
    style: TextStyle
) {
    val layout = textMeasurer.measure(text = text, style = style)
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f)
    )
}

private fun DrawScope.drawTargetTag(
    textMeasurer: TextMeasurer,
    text: String,
    anchor: Offset,
    accentColor: Color,
    scale: Float = 1.0f
) {
    val style = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = (9.0f * scale).sp,
        color = Color(0xFFFDE68A)
    )
    val layout = textMeasurer.measure(text = text, style = style)
    val padH = 5.5f * scale
    val padV = 2.0f * scale
    val w = layout.size.width + padH * 2
    val h = layout.size.height + padV * 2
    val topLeft = Offset(anchor.x - w / 2f, anchor.y - h / 2f)
    drawRoundRect(
        color = TacticalBadgeBg,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(3f, 3f)
    )
    drawRoundRect(
        color = if (accentColor == ThreatUavAmber) TacticalPanelBorderRed else accentColor.copy(alpha = 0.90f),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(3f, 3f),
        style = Stroke(width = 1.2f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(topLeft.x + padH, topLeft.y + padV)
    )
}

private fun containsNormalized(poly: List<Offset>, pt: Offset): Boolean {
    if (poly.size < 3) return false
    var inside = false
    var j = poly.lastIndex
    for (i in poly.indices) {
        val pi = poly[i]
        val pj = poly[j]
        val intersect = ((pi.y > pt.y) != (pj.y > pt.y)) &&
            (pt.x < (pj.x - pi.x) * (pt.y - pi.y) / ((pj.y - pi.y) + 1e-6f) + pi.x)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

private fun isInsideCanvas(pt: Offset, size: Size, margin: Float = 30f): Boolean {
    return pt.x in -margin..(size.width + margin) && pt.y in -margin..(size.height + margin)
}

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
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
import com.example.data.telegram.TargetGeoParser
import com.example.ui.MapFocusRequest
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MapCityBorderStroke
import com.example.ui.theme.MapCityFill
import com.example.ui.theme.MapLandAlertFill
import com.example.ui.theme.MapLandBase
import com.example.ui.theme.MapLandWarningFill
import com.example.ui.theme.MapLandWatchFill
import com.example.ui.theme.MapNeighborBorderStroke
import com.example.ui.theme.MapNeighborLand
import com.example.ui.theme.MapOblastStroke
import com.example.ui.theme.MapRaionStroke
import com.example.ui.theme.MapWaterDeep
import com.example.ui.theme.MapWaterFill
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.min

private const val MERCATOR_HEIGHT_RATIO = 0.689f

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

private data class NeighborLabel(
    val text: String,
    val coord: LatLon
)

private val neighborCountryLabels = listOf(
    NeighborLabel("ПОЛЬЩА", LatLon(50.85, 22.45)),
    NeighborLabel("БІЛОРУСЬ", LatLon(52.35, 28.10)),
    NeighborLabel("СЛОВАЧЧИНА", LatLon(48.92, 21.85)),
    NeighborLabel("УГОРЩИНА", LatLon(47.82, 21.90)),
    NeighborLabel("РУМУНІЯ", LatLon(46.75, 25.85)),
    NeighborLabel("МОЛДОВА", LatLon(47.25, 28.45))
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
    var zoom by remember { mutableFloatStateOf(1.06f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val scaleFactor = targetScale.coerceIn(0.8f, 2.2f)
    val animScope = rememberCoroutineScope()
    val cameraAnim = remember { Animatable(0f) }

    fun clampPan(rawPan: Offset, z: Float, sz: IntSize): Offset {
        if (sz.width == 0 || sz.height == 0) return rawPan
        val maxPanX = sz.width * 0.55f * z.coerceAtLeast(1f)
        val maxPanY = sz.height * 0.55f * z.coerceAtLeast(1f)
        return Offset(
            x = rawPan.x.coerceIn(-maxPanX, maxPanX),
            y = rawPan.y.coerceIn(-maxPanY, maxPanY)
        )
    }

    suspend fun animateCameraTo(targetZoom: Float, targetPan: Offset) {
        val startZoom = zoom
        val startPan = panOffset
        val endZoom = targetZoom.coerceIn(0.85f, 8.0f)
        val endPan = clampPan(targetPan, endZoom, canvasSize)
        cameraAnim.snapTo(0f)
        cameraAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        ) {
            val t = value
            zoom = startZoom + (endZoom - startZoom) * t
            panOffset = Offset(
                x = startPan.x + (endPan.x - startPan.x) * t,
                y = startPan.y + (endPan.y - startPan.y) * t
            )
            onZoomChanged(zoom)
        }
    }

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

    val projectedNeighborLabels = remember {
        neighborCountryLabels.map { nl ->
            val (nx, ny) = GeoMath.projectNormalized(nl.coord.lat, nl.coord.lon)
            nl.text to Offset(nx, ny)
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
        val (nx, ny) = GeoMath.projectNormalized(44.78, 30.95)
        Offset(nx, ny)
    }
    val azovSeaCenter = remember {
        val (nx, ny) = GeoMath.projectNormalized(46.05, 36.35)
        Offset(nx, ny)
    }
    val ukraineRadarOrigin = remember {
        val (nx, ny) = GeoMath.projectNormalized(48.62, 31.35)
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
            val targetPan = centerScreen - (basePoint - centerScreen) * targetZoom - centerScreen
            animateCameraTo(targetZoom, targetPan)
        }
    }

    LaunchedEffect(externalZoomTrigger) {
        if (externalZoomTrigger != 0f) {
            val next = (zoom * externalZoomTrigger).coerceIn(0.85f, 8.0f)
            val ratio = next / zoom
            animateCameraTo(next, panOffset * ratio)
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
    val animatedMotionPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "motion_phase"
    )
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_angle"
    )
    val latestMotionPhase by rememberUpdatedState(if (animateTargetMotion) animatedMotionPhase else 0f)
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
                    val rawPan = (panOffset - (centroid - center)) * zoomRatio + (centroid - center) + pan
                    zoom = newZoom
                    panOffset = clampPan(rawPan, newZoom, size)
                    onZoomChanged(newZoom)
                }
            }
            .pointerInput(targets, projectedCities, projectedRaions, projectedOblasts, layers.showRaionBorders, zoom, panOffset) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val nextZoom = if (zoom < 2.2f) 3.0f else 1.06f
                        val ratio = nextZoom / zoom
                        val nextPan = if (nextZoom <= 1.1f) {
                            Offset.Zero
                        } else {
                            (panOffset - (tap - center)) * ratio + (tap - center)
                        }
                        animScope.launch { animateCameraTo(nextZoom, nextPan) }
                    },
                    onTap = { tap ->
                        val sizeF = Size(size.width.toFloat(), size.height.toFloat())
                        val hitRadius = 58f * latestScaleFactor.coerceAtLeast(1.0f)
                        val phaseNow = latestMotionPhase
                        val motionNow = latestAnimateMotion

                        val hitTarget = targets.minByOrNull { target ->
                            val dispCoord = computeDisplayCoordinate(target, phaseNow, motionNow)
                            val (nx, ny) = GeoMath.projectNormalized(dispCoord.lat, dispCoord.lon)
                            val screenPos = mapTransform(Offset(nx, ny), sizeF, zoom, panOffset)
                            hypot(tap.x - screenPos.x, tap.y - screenPos.y)
                        }?.takeIf { target ->
                            val dispCoord = computeDisplayCoordinate(target, phaseNow, motionNow)
                            val (nx, ny) = GeoMath.projectNormalized(dispCoord.lat, dispCoord.lon)
                            val screenPos = mapTransform(Offset(nx, ny), sizeF, zoom, panOffset)
                            hypot(tap.x - screenPos.x, tap.y - screenPos.y) < hitRadius
                        }
                        if (hitTarget != null) {
                            onTargetTap(hitTarget)
                            return@detectTapGestures
                        }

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
            // 1. Bathymetric Black Sea & Sea of Azov Water Basin + Coastal Shelf Glow
            if (projectedSeaBasin.size >= 3) {
                val seaPath = Path().apply {
                    projectedSeaBasin.forEachIndexed { idx, pt ->
                        val sp = mapTransform(pt, size, zoom, panOffset)
                        if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                    }
                    close()
                }
                drawPath(
                    path = seaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(MapWaterFill, MapWaterDeep),
                        startY = size.height * 0.45f,
                        endY = size.height
                    )
                )
                drawPath(
                    path = seaPath,
                    color = RadarCyan.copy(alpha = 0.11f),
                    style = Stroke(width = 7f, join = StrokeJoin.Round)
                )
            }

            // 2. Neighboring Countries International Border Rays & Subtle Labels
            projectedNeighborBorders.forEach { pts ->
                if (pts.size < 2) return@forEach
                val nbPath = Path().apply {
                    pts.forEachIndexed { idx, pt ->
                        val sp = mapTransform(pt, size, zoom, panOffset)
                        if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                    }
                }
                drawPath(
                    path = nbPath,
                    color = MapNeighborBorderStroke,
                    style = Stroke(
                        width = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                    )
                )
            }
            projectedNeighborLabels.forEach { (label, normPos) ->
                val sp = mapTransform(normPos, size, zoom, panOffset)
                if (isInsideCanvas(sp, size, 90f)) {
                    drawCenteredLabel(
                        textMeasurer = textMeasurer,
                        text = label,
                        center = sp,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 8.5.sp,
                            letterSpacing = 1.6.sp,
                            color = TextMuted.copy(alpha = 0.48f)
                        )
                    )
                }
            }

            // 3. Tactical Coordinate Grid with Degree Margin Labels
            if (layers.showRiversAndGrid) {
                drawCoordinateGridWithLabels(textMeasurer, size, zoom, panOffset, ::mapTransform)
            }

            // 4. Sea Basin Labels
            val bsScreen = mapTransform(blackSeaCenter, size, zoom, panOffset)
            if (isInsideCanvas(bsScreen, size, 120f)) {
                drawCenteredLabel(
                    textMeasurer = textMeasurer,
                    text = "ЧОРНЕ МОРЕ",
                    center = bsScreen,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 2.2.sp,
                        color = RadarCyan.copy(alpha = 0.34f)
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
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 9.sp,
                        letterSpacing = 1.5.sp,
                        color = RadarCyan.copy(alpha = 0.34f)
                    )
                )
            }

            // 5. Unified Landmass Drop Shadow & Base Fill
            if (projectedNationalBorder.size >= 3) {
                val baseCountryPath = Path().apply {
                    projectedNationalBorder.forEachIndexed { idx, pt ->
                        val sp = mapTransform(pt, size, zoom, panOffset)
                        if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                    }
                    close()
                }
                drawPath(
                    path = baseCountryPath,
                    color = Color(0x55000000),
                    style = Stroke(width = 12f, join = StrokeJoin.Round)
                )
                drawPath(path = baseCountryPath, color = MapLandBase)
            }

            // 6. Oblast Alert Fills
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
                    isSelected -> RadarCyan.copy(alpha = 0.16f)
                    else -> MapLandBase
                }
                if (fillColor != MapLandBase || projectedNationalBorder.size < 3) {
                    drawPath(path = path, color = fillColor)
                }
            }

            // 7. Per-Raion Alert Fills & Administrative District Borders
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
                            isSelected -> RadarCyan.copy(alpha = 0.24f)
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
                        state == RegionAlertState.CRITICAL -> 0.88f
                        state == RegionAlertState.WARNING -> 0.80f
                        state == RegionAlertState.WATCH -> 0.65f
                        isKyivDistrict && zoom >= 2.2f -> 0.68f
                        zoom >= 1.55f -> 0.45f
                        else -> 0.18f
                    }
                    val strokeColor = when {
                        isSelected -> RadarCyan
                        isHomeRaion && state == RegionAlertState.CLEAR -> RadarGreen
                        isWatchlisted -> RadarCyan
                        state == RegionAlertState.CRITICAL -> ThreatBallisticRed.copy(alpha = borderAlpha)
                        state == RegionAlertState.WARNING -> ThreatUavAmber.copy(alpha = borderAlpha)
                        state == RegionAlertState.WATCH -> RadarCyan.copy(alpha = borderAlpha)
                        else -> MapRaionStroke.copy(alpha = borderAlpha)
                    }
                    val strokeW = when {
                        isSelected || isHomeRaion -> 2.4f
                        isWatchlisted -> 1.8f
                        isAlerted -> 1.55f
                        isKyivDistrict && zoom >= 2.2f -> 1.25f
                        else -> 0.8f
                    }
                    drawPath(
                        path = rPath,
                        color = strokeColor,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 8. Major River Network with Luminous Water Halo
            if (layers.showRiversAndGrid) {
                projectedRivers.forEach { (name, pts) ->
                    if (pts.size < 2) return@forEach
                    val rPath = Path().apply {
                        pts.forEachIndexed { idx, pt ->
                            val sp = mapTransform(pt, size, zoom, panOffset)
                            if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                        }
                    }
                    val baseWidth = if (name == "Дніпро") 2.7f else 1.6f
                    val scaledW = baseWidth * zoom.coerceIn(0.85f, 2.2f)
                    drawPath(
                        path = rPath,
                        color = RadarCyan.copy(alpha = 0.14f),
                        style = Stroke(width = scaledW * 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = rPath,
                        color = Color(0x7838BDF8),
                        style = Stroke(width = scaledW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 9. Oblast Borders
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
                        isWatchlisted -> RadarCyan
                        status?.alertState == RegionAlertState.CRITICAL -> ThreatBallisticRed.copy(alpha = 0.78f)
                        status?.alertState == RegionAlertState.WARNING -> ThreatUavAmber.copy(alpha = 0.72f)
                        else -> MapOblastStroke
                    }
                    val strokeWidth = if (isSelected) 2.8f else if (isWatchlisted) 2.2f else 1.45f
                    drawPath(
                        path = path,
                        color = strokeColor,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 10. High-Resolution National State Border of Ukraine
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
                    color = RadarCyan.copy(alpha = 0.24f),
                    style = Stroke(width = 5.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = borderPath,
                    color = Color(0xEE67E8F9),
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 10b. Live Tactical Radar Sweep Sector & Range Rings
            if (animateTargetMotion) {
                val sweepOrigin = homeBeaconNorm ?: ukraineRadarOrigin
                val sweepScreen = mapTransform(sweepOrigin, size, zoom, panOffset)
                val sweepAccent = if (homeLocation.isConfigured) RadarGreen else RadarCyan
                val maxSweepR = min(size.width, size.height) * 0.44f * zoom.coerceIn(0.9f, 1.45f)
                drawRadarSweepOverlay(
                    centerScreen = sweepScreen,
                    sweepAngleDeg = sweepAngle,
                    accentColor = sweepAccent,
                    maxRadiusPx = maxSweepR
                )
            }

            // 11. Settlement Administrative Boundaries
            if (layers.showCityBoundaries) {
                projectedCities.forEach { pc ->
                    val isSelectedCity = pc.city.id == selectedCityId
                    val isWatchCity = watchlistKeys.contains("city:${pc.city.id}")
                    val visible = when (pc.city.tier) {
                        CityTier.CAPITAL, CityTier.METROPOLIS -> true
                        CityTier.REGIONAL_HUB -> zoom >= 1.30f || isSelectedCity
                        CityTier.DISTRICT_TOWN -> zoom >= 1.75f || isSelectedCity || isWatchCity
                        CityTier.VILLAGE -> zoom >= 2.20f || isSelectedCity || isWatchCity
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
                        color = if (isSelectedCity) RadarCyan.copy(alpha = 0.25f) else MapCityFill
                    )
                    drawPath(
                        path = cityPath,
                        color = when {
                            isSelectedCity -> RadarCyan
                            isWatchCity -> RadarGreen
                            else -> MapCityBorderStroke.copy(alpha = if (zoom >= 1.6f) 0.72f else 0.42f)
                        },
                        style = Stroke(
                            width = if (isSelectedCity) 2.5f else 1.15f,
                            pathEffect = if (pc.city.tier == CityTier.DISTRICT_TOWN || pc.city.tier == CityTier.VILLAGE) {
                                PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
                            } else null
                        )
                    )
                }
            }

            // 12. Oblast Labels (low zoom) & Raion Labels
            if (zoom < 1.8f) {
                projectedOblasts.forEach { po ->
                    if (po.oblast.id == "kyiv_city") return@forEach
                    val centerScreen = mapTransform(po.center, size, zoom, panOffset)
                    if (!isInsideCanvas(centerScreen, size)) return@forEach
                    val status = regionStatuses[po.oblast.id]
                    val labelColor = when (status?.alertState) {
                        RegionAlertState.CRITICAL -> Color(0xFFFFB3C1)
                        RegionAlertState.WARNING -> Color(0xFFFDE68A)
                        RegionAlertState.WATCH -> RadarCyan
                        else -> TextMuted.copy(alpha = 0.74f)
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
                                    status?.alertState == RegionAlertState.WARNING -> Color(0xFFFDE68A)
                                    else -> TextMuted.copy(alpha = 0.88f)
                                }
                            )
                        )
                    }
                    if (hasEta) {
                        drawTargetTag(
                            textMeasurer = textMeasurer,
                            text = "~${status.etaMinutes}хв",
                            anchor = centerScreen + Offset(0f, 8f),
                            accentColor = ThreatUavAmber,
                            scale = 0.90f
                        )
                    }
                }
            }

            // 13. City & Village Beacons + Labels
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
                    CityTier.CAPITAL -> 4.6f
                    CityTier.METROPOLIS -> 3.8f
                    CityTier.REGIONAL_HUB -> 3.0f
                    CityTier.DISTRICT_TOWN -> 2.4f
                    CityTier.VILLAGE -> 2.0f
                }
                val dotColor = if (isWatchCity) RadarGreen else if (isSelectedCity) RadarCyan else TextSecondary
                drawCircle(color = RadarDeepBg, radius = dotRadius + 1.4f, center = centerScreen)
                drawCircle(color = dotColor, radius = dotRadius, center = centerScreen)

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
                                color = if (isSelectedCity) RadarCyan else TextPrimary.copy(alpha = 0.90f)
                            )
                        )
                    }
                }
            }

            // 14. User Home Beacon + 15 km / 35 km Proximity Safety Rings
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
                            color = RadarGreen.copy(alpha = 0.30f),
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
                                color = RadarGreen.copy(alpha = 0.78f)
                            )
                        )
                    }
                    if (r35 >= 42f && r35 <= size.maxDimension * 1.6f) {
                        drawCircle(
                            color = RadarCyan.copy(alpha = 0.22f),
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
                                color = RadarCyan.copy(alpha = 0.70f)
                            )
                        )
                    }
                }

                if (isInsideCanvas(homePos, size, margin = 60f)) {
                    val homePulse = 14f + pulsePhase * 16f
                    drawCircle(
                        color = RadarGreen.copy(alpha = (1f - pulsePhase) * 0.48f),
                        radius = homePulse,
                        center = homePos,
                        style = Stroke(width = 2.0f)
                    )
                    drawCircle(color = RadarDeepBg.copy(alpha = 0.92f), radius = 8.5f, center = homePos)
                    drawCircle(color = RadarGreen, radius = 8.5f, center = homePos, style = Stroke(width = 2.2f))
                    drawCircle(color = RadarGreen, radius = 3.5f, center = homePos)
                    drawTargetTag(
                        textMeasurer = textMeasurer,
                        text = "ВИ: ${homeLocation.displayLabel}",
                        anchor = homePos + Offset(0f, -20f),
                        accentColor = RadarGreen
                    )
                }
            }

            // 15. Route Polylines, Waypoints & Animated Target Markers
            val activeMotionPhase = if (animateTargetMotion) animatedMotionPhase else 0f
            targets.forEach { target ->
                val isSelected = target.id == selectedTargetId
                val threatColor = target.threatType.color
                val relevance = if (homeLocation.isConfigured) {
                    TargetGeoParser.evaluateHomeRelevance(target, homeLocation)
                } else null
                val highlightTarget = relevance?.isRelevant == true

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
                            color = threatColor.copy(alpha = if (isSelected) 0.36f else 0.18f),
                            style = Stroke(width = 5.5f * scaleFactor.coerceAtMost(1.35f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = routePath,
                            color = threatColor.copy(alpha = if (isSelected) 0.96f else 0.74f),
                            style = Stroke(
                                width = 2.2f * scaleFactor.coerceAtMost(1.35f),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f))
                            )
                        )
                        wpScreens.forEachIndexed { idx, pt ->
                            if (!isInsideCanvas(pt, size, margin = 60f)) return@forEachIndexed
                            val isEndpoint = idx == wpScreens.lastIndex
                            val nodeR = (if (isEndpoint) 4.8f else 3.6f) * scaleFactor.coerceIn(0.85f, 1.3f)
                            drawCircle(color = RadarDeepBg, radius = nodeR, center = pt)
                            drawCircle(
                                color = threatColor.copy(alpha = 0.92f),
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
                                        color = threatColor.copy(alpha = 0.94f)
                                    )
                                )
                            }
                        }
                    }
                }

                val displayCoord = computeDisplayCoordinate(target, activeMotionPhase, animateTargetMotion)
                val (nx, ny) = GeoMath.projectNormalized(displayCoord.lat, displayCoord.lon)
                val pos = mapTransform(Offset(nx, ny), size, zoom, panOffset)
                if (!isInsideCanvas(pos, size, margin = 110f)) return@forEach

                val auraRadius = (18f + pulsePhase * 24f) * scaleFactor
                drawCircle(
                    color = threatColor.copy(alpha = (1f - pulsePhase) * if (highlightTarget) 0.64f else 0.38f),
                    radius = auraRadius,
                    center = pos,
                    style = Stroke(width = (if (highlightTarget) 2.5f else 1.8f) * scaleFactor.coerceAtMost(1.5f))
                )
                if (isSelected || highlightTarget) {
                    drawCircle(
                        color = (if (isSelected) TextPrimary else threatColor).copy(alpha = 0.92f),
                        radius = (if (isSelected) 24f else 20f) * scaleFactor,
                        center = pos,
                        style = Stroke(width = 2.0f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                    )
                }

                val liveHeading = if (animateTargetMotion && target.waypoints.size >= 2) {
                    computeSegmentHeading(target, activeMotionPhase) ?: target.headingDegrees
                } else {
                    target.headingDegrees
                }

                if (layers.showTrajectoryVectors && liveHeading != null) {
                    drawTrajectoryVector(
                        origin = pos,
                        headingDeg = liveHeading,
                        color = threatColor,
                        lengthPx = (48f + (target.threatType.priority * 8f)) * zoom.coerceIn(0.9f, 1.8f) * scaleFactor.coerceIn(0.85f, 1.4f)
                    )
                }

                drawCircle(
                    color = threatColor,
                    radius = 2.6f * scaleFactor.coerceIn(0.85f, 1.3f),
                    center = pos
                )

                drawTargetGlyph(
                    center = pos,
                    threatType = target.threatType,
                    headingDeg = liveHeading ?: 0f,
                    color = threatColor,
                    scale = scaleFactor
                )

                val showPlaceName = isSelected || zoom >= 1.25f || targets.size <= 14
                val badge = buildString {
                    append(target.threatType.shortCode)
                    if (target.quantity > 1) append(" ×${target.quantity}")
                    if (showPlaceName && target.locationLabel.isNotBlank()) {
                        append(" • ${target.locationLabel}")
                    }
                    if (relevance?.isRelevant == true && relevance.etaMinutes != null && relevance.etaMinutes > 0) {
                        append(" (~${relevance.etaMinutes}хв)")
                    } else if (target.nextApproachingEtaMinutes != null) {
                        append(" (${target.nextApproachingEtaMinutes}хв)")
                    }
                }
                drawTargetTag(
                    textMeasurer = textMeasurer,
                    text = badge,
                    anchor = pos + Offset(0f, 22f * scaleFactor + 4f),
                    accentColor = threatColor,
                    scale = 0.85f + 0.15f * scaleFactor
                )
            }

            // 16. HUD Geodesic Scale Bar + North Compass
            drawGeodesicScaleBarAndCompass(
                textMeasurer = textMeasurer,
                size = size,
                zoom = zoom,
                panOffset = panOffset,
                transform = ::mapTransform,
                screenToNorm = ::screenToNormalized
            )
        }
    }
}

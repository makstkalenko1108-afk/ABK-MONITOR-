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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.sp
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.CityTier
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.model.MapLayersConfig
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.ThreatType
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
import com.example.ui.theme.MapOblastStroke
import com.example.ui.theme.MapWaterFill
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private data class ProjectedOblast(
    val oblast: OblastBoundary,
    val points: List<Offset>, // normalized [0..1]
    val center: Offset
)

private data class ProjectedCity(
    val city: CityBoundary,
    val points: List<Offset>, // normalized [0..1]
    val center: Offset
)

@Composable
fun RadarMapCanvas(
    targets: List<RadarTarget>,
    regionStatuses: Map<String, RegionStatus>,
    layers: MapLayersConfig,
    watchlistKeys: Set<String>,
    selectedTargetId: String?,
    selectedCityId: String?,
    selectedOblastId: String?,
    focusRequest: MapFocusRequest?,
    externalZoomTrigger: Float,
    onZoomChanged: (Float) -> Unit,
    onTargetTap: (RadarTarget) -> Unit,
    onCityTap: (CityBoundary) -> Unit,
    onOblastTap: (OblastBoundary) -> Unit,
    onEmptyTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1.05f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Pre-project all oblast & city polygons into normalized [0..1] Mercator space once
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

    val projectedRiver = remember {
        OblastPolygonsData.dniproRiver.points.map { p ->
            val (nx, ny) = GeoMath.projectNormalized(p.lat, p.lon)
            Offset(nx, ny)
        }
    }

    // Apply external focus requests (from Feed / Regions / Center button)
    LaunchedEffect(focusRequest, canvasSize) {
        if (focusRequest != null && canvasSize.width > 0 && canvasSize.height > 0) {
            val targetZoom = focusRequest.zoom.coerceIn(0.85f, 8.0f)
            val baseScale = min(canvasSize.width.toFloat(), canvasSize.height.toFloat() * 1.15f)
            val mapOriginX = (canvasSize.width - baseScale) / 2f
            val mapOriginY = (canvasSize.height - baseScale * 0.72f) / 2f
            val (nx, ny) = GeoMath.projectNormalized(focusRequest.coordinate.lat, focusRequest.coordinate.lon)
            val basePoint = Offset(mapOriginX + nx * baseScale, mapOriginY + ny * baseScale * 0.72f)
            val centerScreen = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
            zoom = targetZoom
            panOffset = centerScreen - (basePoint - centerScreen) * zoom - centerScreen
            onZoomChanged(zoom)
        }
    }

    // Apply zoom button adjustments
    LaunchedEffect(externalZoomTrigger) {
        if (externalZoomTrigger != 0f) {
            val next = (zoom * externalZoomTrigger).coerceIn(0.85f, 8.0f)
            val ratio = next / zoom
            zoom = next
            panOffset *= ratio
            onZoomChanged(zoom)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "radar_anim")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_angle"
    )
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_phase"
    )

    val textMeasurer = rememberTextMeasurer()

    fun mapTransform(norm: Offset, size: Size, currentZoom: Float, currentPan: Offset): Offset {
        val baseScale = min(size.width, size.height * 1.18f)
        val mapH = baseScale * 0.72f
        val originX = (size.width - baseScale) / 2f
        val originY = (size.height - mapH) / 2f
        val base = Offset(originX + norm.x * baseScale, originY + norm.y * mapH)
        val center = Offset(size.width / 2f, size.height / 2f)
        return center + (base - center) * currentZoom + currentPan
    }

    fun screenToNormalized(screen: Offset, size: Size, currentZoom: Float, currentPan: Offset): Offset {
        val baseScale = min(size.width, size.height * 1.18f)
        val mapH = baseScale * 0.72f
        val originX = (size.width - baseScale) / 2f
        val originY = (size.height - mapH) / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val base = center + (screen - center - currentPan) / currentZoom
        return Offset((base.x - originX) / baseScale, (base.y - originY) / mapH)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MapWaterFill)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    val oldZoom = zoom
                    val newZoom = (oldZoom * gestureZoom).coerceIn(0.85f, 8.0f)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val zoomRatio = newZoom / oldZoom
                    // Zoom around gesture centroid
                    panOffset = (panOffset - (centroid - center)) * zoomRatio + (centroid - center) + pan
                    zoom = newZoom
                    onZoomChanged(newZoom)
                }
            }
            .pointerInput(targets, projectedCities, projectedOblasts, zoom, panOffset) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val nextZoom = if (zoom < 2.2f) 2.8f else 1.05f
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
                        // 1. Hit-test active RadarTargets (generous 28dp / ~64px touch radius)
                        val hitTarget = targets.minByOrNull { target ->
                            val (nx, ny) = GeoMath.projectNormalized(target.coordinate.lat, target.coordinate.lon)
                            val screenPos = mapTransform(Offset(nx, ny), sizeF, zoom, panOffset)
                            hypot(tap.x - screenPos.x, tap.y - screenPos.y)
                        }?.takeIf { target ->
                            val (nx, ny) = GeoMath.projectNormalized(target.coordinate.lat, target.coordinate.lon)
                            val screenPos = mapTransform(Offset(nx, ny), sizeF, zoom, panOffset)
                            hypot(tap.x - screenPos.x, tap.y - screenPos.y) < 58f
                        }
                        if (hitTarget != null) {
                            onTargetTap(hitTarget)
                            return@detectTapGestures
                        }

                        // 2. Hit-test Cities (prefer visible cities or polygon match)
                        val hitCity = projectedCities
                            .filter { it.city.tier == CityTier.CAPITAL || it.city.tier == CityTier.METROPOLIS || zoom >= 1.4f }
                            .minByOrNull { pc ->
                                val screenPos = mapTransform(pc.center, sizeF, zoom, panOffset)
                                hypot(tap.x - screenPos.x, tap.y - screenPos.y)
                            }?.takeIf { pc ->
                                val screenPos = mapTransform(pc.center, sizeF, zoom, panOffset)
                                hypot(tap.x - screenPos.x, tap.y - screenPos.y) < 44f
                            }
                        if (hitCity != null) {
                            onCityTap(hitCity.city)
                            return@detectTapGestures
                        }

                        // 3. Hit-test Oblast polygons
                        val normTap = screenToNormalized(tap, sizeF, zoom, panOffset)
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
            // 1. Tactical Coordinate Grid
            if (layers.showRiversAndGrid) {
                drawCoordinateGrid(size, zoom, panOffset, ::mapTransform)
            }

            // 2. Oblast Polygons (fill + border)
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

                val fillColor = when {
                    layers.showAlertFills && status?.alertState == RegionAlertState.CRITICAL -> MapLandAlertFill
                    layers.showAlertFills && status?.alertState == RegionAlertState.WARNING -> MapLandWarningFill
                    layers.showAlertFills && status?.alertState == RegionAlertState.WATCH -> MapLandWatchFill
                    isSelected -> Color(0x2800E5FF)
                    else -> MapLandBase
                }
                drawPath(path = path, color = fillColor)

                if (layers.showOblastBorders) {
                    val strokeColor = when {
                        isSelected -> RadarCyan
                        isWatchlisted -> Color(0xFF38BDF8)
                        status?.alertState == RegionAlertState.CRITICAL -> Color(0x99FF3B5C)
                        status?.alertState == RegionAlertState.WARNING -> Color(0x88FFB020)
                        else -> MapOblastStroke
                    }
                    val strokeWidth = if (isSelected) 2.8f else if (isWatchlisted) 2.2f else 1.5f
                    drawPath(
                        path = path,
                        color = strokeColor,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 3. Dnipro River
            if (layers.showRiversAndGrid && projectedRiver.size >= 2) {
                val riverPath = Path().apply {
                    projectedRiver.forEachIndexed { idx, pt ->
                        val sp = mapTransform(pt, size, zoom, panOffset)
                        if (idx == 0) moveTo(sp.x, sp.y) else lineTo(sp.x, sp.y)
                    }
                }
                drawPath(
                    path = riverPath,
                    color = Color(0x4500B4D8),
                    style = Stroke(width = (3.2f * zoom.coerceAtMost(2.5f)), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 4. City Administrative Boundaries (LOD based on zoom!)
            if (layers.showCityBoundaries) {
                projectedCities.forEach { pc ->
                    val visible = when (pc.city.tier) {
                        CityTier.CAPITAL, CityTier.METROPOLIS -> true
                        CityTier.REGIONAL_HUB -> zoom >= 1.35f || pc.city.id == selectedCityId
                        CityTier.DISTRICT_TOWN -> zoom >= 2.15f || pc.city.id == selectedCityId || watchlistKeys.contains("city:${pc.city.id}")
                    }
                    if (!visible) return@forEach

                    val isSelectedCity = pc.city.id == selectedCityId
                    val isWatchCity = watchlistKeys.contains("city:${pc.city.id}")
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
                            else -> MapCityBorderStroke.copy(alpha = if (zoom >= 1.6f) 0.78f else 0.45f)
                        },
                        style = Stroke(
                            width = if (isSelectedCity) 2.5f else 1.3f,
                            pathEffect = if (pc.city.tier == CityTier.DISTRICT_TOWN) {
                                PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                            } else null
                        )
                    )
                }
            }

            // 5. Oblast Labels (at low-medium zoom)
            if (zoom < 2.6f) {
                projectedOblasts.forEach { po ->
                    if (po.oblast.id == "kyiv_city") return@forEach
                    val centerScreen = mapTransform(po.center, size, zoom, panOffset)
                    if (!isInsideCanvas(centerScreen, size)) return@forEach
                    val status = regionStatuses[po.oblast.id]
                    val labelColor = when (status?.alertState) {
                        RegionAlertState.CRITICAL -> Color(0xFFFF8FA3)
                        RegionAlertState.WARNING -> Color(0xFFFFD166)
                        else -> TextMuted.copy(alpha = 0.75f)
                    }
                    drawCenteredLabel(
                        textMeasurer = textMeasurer,
                        text = po.oblast.shortCode,
                        center = centerScreen,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 9.5.sp,
                            color = labelColor
                        )
                    )
                }
            }

            // 6. City Beacons & Labels
            projectedCities.forEach { pc ->
                val showMarker = when (pc.city.tier) {
                    CityTier.CAPITAL, CityTier.METROPOLIS -> true
                    CityTier.REGIONAL_HUB -> zoom >= 1.25f || pc.city.id == selectedCityId
                    CityTier.DISTRICT_TOWN -> zoom >= 1.95f || pc.city.id == selectedCityId || watchlistKeys.contains("city:${pc.city.id}")
                }
                if (!showMarker) return@forEach
                val centerScreen = mapTransform(pc.center, size, zoom, panOffset)
                if (!isInsideCanvas(centerScreen, size)) return@forEach

                val isSelectedCity = pc.city.id == selectedCityId
                val isWatchCity = watchlistKeys.contains("city:${pc.city.id}")
                val dotRadius = when (pc.city.tier) {
                    CityTier.CAPITAL -> 4.5f
                    CityTier.METROPOLIS -> 3.8f
                    CityTier.REGIONAL_HUB -> 3.0f
                    CityTier.DISTRICT_TOWN -> 2.4f
                }
                drawCircle(
                    color = if (isWatchCity) Color(0xFF22C55E) else if (isSelectedCity) RadarCyan else TextSecondary,
                    radius = dotRadius,
                    center = centerScreen
                )

                if (layers.showCityLabels) {
                    val showLabel = pc.city.tier == CityTier.CAPITAL ||
                        (pc.city.tier == CityTier.METROPOLIS && zoom >= 0.95f) ||
                        (pc.city.tier == CityTier.REGIONAL_HUB && zoom >= 1.45f) ||
                        (pc.city.tier == CityTier.DISTRICT_TOWN && zoom >= 2.25f) ||
                        isSelectedCity || isWatchCity

                    if (showLabel) {
                        drawCenteredLabel(
                            textMeasurer = textMeasurer,
                            text = pc.city.nameRu,
                            center = centerScreen + Offset(0f, dotRadius + 14f),
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = if (pc.city.tier == CityTier.CAPITAL || isSelectedCity) FontWeight.Bold else FontWeight.Medium,
                                fontSize = if (pc.city.tier == CityTier.CAPITAL) 11.5.sp else 10.sp,
                                color = if (isSelectedCity) RadarCyan else TextPrimary.copy(alpha = 0.88f)
                            )
                        )
                    }
                }
            }

            // 7. Radar Sweep Rings & Rotating Beam
            if (layers.showRadarSweep) {
                val radarCenter = Offset(size.width / 2f, size.height / 2f)
                val maxR = hypot(size.width, size.height) * 0.48f
                listOf(0.28f, 0.56f, 0.84f).forEach { factor ->
                    drawCircle(
                        color = RadarCyan.copy(alpha = 0.08f),
                        radius = maxR * factor,
                        center = radarCenter,
                        style = Stroke(width = 1.2f)
                    )
                }
                rotate(degrees = sweepAngle, pivot = radarCenter) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.84f to Color.Transparent,
                            0.98f to RadarCyan.copy(alpha = 0.14f),
                            1.0f to RadarCyan.copy(alpha = 0.42f),
                            center = radarCenter
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = true,
                        topLeft = Offset(radarCenter.x - maxR, radarCenter.y - maxR),
                        size = Size(maxR * 2f, maxR * 2f)
                    )
                    drawLine(
                        color = RadarCyan.copy(alpha = 0.45f),
                        start = radarCenter,
                        end = Offset(radarCenter.x + maxR, radarCenter.y),
                        strokeWidth = 1.8f
                    )
                }
            }

            // 8. Active Targets, Trajectory Vectors & Threat Symbols
            targets.forEach { target ->
                val (nx, ny) = GeoMath.projectNormalized(target.coordinate.lat, target.coordinate.lon)
                val pos = mapTransform(Offset(nx, ny), size, zoom, panOffset)
                if (!isInsideCanvas(pos, size, margin = 90f)) return@forEach

                val isSelected = target.id == selectedTargetId
                val threatColor = target.threatType.color

                // Pulsing aura
                val auraRadius = 16f + pulsePhase * 22f
                drawCircle(
                    color = threatColor.copy(alpha = (1f - pulsePhase) * 0.42f),
                    radius = auraRadius,
                    center = pos,
                    style = Stroke(width = 2.0f)
                )
                if (isSelected) {
                    drawCircle(
                        color = TextPrimary.copy(alpha = 0.9f),
                        radius = 22f,
                        center = pos,
                        style = Stroke(width = 2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                    )
                }

                // Trajectory vector & prediction cone
                if (layers.showTrajectoryVectors && target.headingDegrees != null) {
                    drawTrajectoryVector(
                        origin = pos,
                        headingDeg = target.headingDegrees,
                        color = threatColor,
                        lengthPx = (48f + (target.threatType.priority * 8f)) * zoom.coerceIn(0.9f, 1.8f)
                    )
                }

                // Distinct tactical target silhouette
                drawTargetGlyph(
                    center = pos,
                    threatType = target.threatType,
                    headingDeg = target.headingDegrees ?: 0f,
                    color = threatColor
                )

                // Quantity + label pill
                val badge = buildString {
                    append(target.threatType.shortCode)
                    if (target.quantity > 1) append(" ×${target.quantity}")
                }
                drawTargetTag(
                    textMeasurer = textMeasurer,
                    text = badge,
                    anchor = pos + Offset(0f, 20f),
                    accentColor = threatColor
                )
            }
        }
    }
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
        val (x1, y1) = GeoMath.projectNormalized(lat, 21.6)
        val (x2, y2) = GeoMath.projectNormalized(lat, 40.7)
        val p1 = transform(Offset(x1, y1), size, zoom, panOffset)
        val p2 = transform(Offset(x2, y2), size, zoom, panOffset)
        drawLine(MapGridStroke, p1, p2, strokeWidth = 1f)
    }
    for (lon in lons) {
        val (x1, y1) = GeoMath.projectNormalized(44.1, lon)
        val (x2, y2) = GeoMath.projectNormalized(52.65, lon)
        val p1 = transform(Offset(x1, y1), size, zoom, panOffset)
        val p2 = transform(Offset(x2, y2), size, zoom, panOffset)
        drawLine(MapGridStroke, p1, p2, strokeWidth = 1f)
    }
}

private fun DrawScope.drawTrajectoryVector(
    origin: Offset,
    headingDeg: Float,
    color: Color,
    lengthPx: Float
) {
    val rad = Math.toRadians((headingDeg - 90f).toDouble())
    val end = Offset(
        origin.x + (cos(rad) * lengthPx).toFloat(),
        origin.y + (sin(rad) * lengthPx).toFloat()
    )
    // Subtle prediction corridor cone
    val spread = 0.24
    val cone1 = Offset(
        origin.x + (cos(rad - spread) * lengthPx * 0.92).toFloat(),
        origin.y + (sin(rad - spread) * lengthPx * 0.92).toFloat()
    )
    val cone2 = Offset(
        origin.x + (cos(rad + spread) * lengthPx * 0.92).toFloat(),
        origin.y + (sin(rad + spread) * lengthPx * 0.92).toFloat()
    )
    val conePath = Path().apply {
        moveTo(origin.x, origin.y)
        lineTo(cone1.x, cone1.y)
        lineTo(cone2.x, cone2.y)
        close()
    }
    drawPath(conePath, color = color.copy(alpha = 0.14f))

    drawLine(
        color = color.copy(alpha = 0.85f),
        start = origin,
        end = end,
        strokeWidth = 2.4f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f))
    )
    // Arrow tip
    val headSize = 9f
    val left = Offset(
        end.x - (cos(rad - 0.45) * headSize).toFloat(),
        end.y - (sin(rad - 0.45) * headSize).toFloat()
    )
    val right = Offset(
        end.x - (cos(rad + 0.45) * headSize).toFloat(),
        end.y - (sin(rad + 0.45) * headSize).toFloat()
    )
    drawLine(color, end, left, strokeWidth = 2.4f, cap = StrokeCap.Round)
    drawLine(color, end, right, strokeWidth = 2.4f, cap = StrokeCap.Round)
}

private fun DrawScope.drawTargetGlyph(
    center: Offset,
    threatType: ThreatType,
    headingDeg: Float,
    color: Color
) {
    drawCircle(color = RadarDeepBg.copy(alpha = 0.85f), radius = 12f, center = center)
    drawCircle(color = color.copy(alpha = 0.9f), radius = 12f, center = center, style = Stroke(width = 1.6f))

    rotate(degrees = headingDeg, pivot = center) {
        when (threatType) {
            ThreatType.UAV, ThreatType.RECON_DRONE -> {
                // Delta-wing Shahed/UAV silhouette pointing North (0 deg)
                val delta = Path().apply {
                    moveTo(center.x, center.y - 8f)
                    lineTo(center.x + 7f, center.y + 6f)
                    lineTo(center.x, center.y + 3f)
                    lineTo(center.x - 7f, center.y + 6f)
                    close()
                }
                drawPath(delta, color = color)
            }
            ThreatType.CRUISE_MISSILE, ThreatType.BALLISTIC -> {
                // Sharp needle warhead diamond
                val missile = Path().apply {
                    moveTo(center.x, center.y - 9f)
                    lineTo(center.x + 4f, center.y)
                    lineTo(center.x + 5f, center.y + 7f)
                    lineTo(center.x, center.y + 4f)
                    lineTo(center.x - 5f, center.y + 7f)
                    lineTo(center.x - 4f, center.y)
                    close()
                }
                drawPath(missile, color = color)
            }
            ThreatType.CAB_GLIDE_BOMB -> {
                // Winged bomb diamond
                val cab = Path().apply {
                    moveTo(center.x, center.y - 7f)
                    lineTo(center.x + 7f, center.y)
                    lineTo(center.x, center.y + 7f)
                    lineTo(center.x - 7f, center.y)
                    close()
                }
                drawPath(cab, color = color)
            }
            else -> {
                // Aviation / cross
                drawCircle(color = color, radius = 5f, center = center)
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
    accentColor: Color
) {
    val style = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 9.5.sp,
        color = TextPrimary
    )
    val layout = textMeasurer.measure(text = text, style = style)
    val padH = 6f
    val padV = 2.5f
    val w = layout.size.width + padH * 2
    val h = layout.size.height + padV * 2
    val topLeft = Offset(anchor.x - w / 2f, anchor.y - h / 2f)
    drawRoundRect(
        color = Color(0xDD070E16),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
    )
    drawRoundRect(
        color = accentColor.copy(alpha = 0.7f),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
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

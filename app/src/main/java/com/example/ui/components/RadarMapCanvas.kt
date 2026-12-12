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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextLayoutResult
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
import com.example.data.model.HomeRelevance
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
import com.example.ui.theme.MapNeighborBorderStroke
import com.example.ui.theme.MapNeighborLand
import com.example.ui.theme.MapOblastStroke
import com.example.ui.theme.MapRaionStroke
import com.example.ui.theme.MapReservoirFill
import com.example.ui.theme.MapReservoirStroke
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

private data class PreparedOblast(
    val oblast: OblastBoundary,
    val planarPts: List<Offset>,
    val path: Path,
    val bounds: Rect,
    val center: Offset,
    val regionNameLayout: TextLayoutResult
)

private data class PreparedRaion(
    val raion: RaionBoundary,
    val planarPts: List<Offset>,
    val path: Path,
    val bounds: Rect,
    val center: Offset,
    val nameLayout: TextLayoutResult
)

private data class PreparedCity(
    val city: CityBoundary,
    val isOblastCapital: Boolean,
    val path: Path,
    val bounds: Rect,
    val center: Offset,
    val labelLayout: TextLayoutResult
)

private data class PreparedTarget(
    val target: RadarTarget,
    val waypointPlanar: List<Offset>,
    val waypointPath: Path?,
    val waypointLabelLayouts: List<TextLayoutResult?>,
    val relevance: HomeRelevance?,
    val compactBadge: String,
    val fullBadge: String
)

private data class NeighborLabelItem(
    val layout: TextLayoutResult,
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
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val zoomState = remember { mutableFloatStateOf(1.00f) }
    val panState = remember { mutableStateOf(Offset.Zero) }
    val scaleFactor = targetScale.coerceIn(0.8f, 2.2f)
    val animScope = rememberCoroutineScope()
    val cameraAnim = remember { Animatable(0f) }

    val textMeasurer = rememberTextMeasurer()

    // Pre-allocated collision array for city label de-overlapping (4 floats per box, zero per-frame allocs)
    val placedLabelBoxes = remember { FloatArray(4 * 120) }

    fun clampPan(rawPan: Offset, z: Float, sz: IntSize): Offset {
        if (sz.width == 0 || sz.height == 0) return rawPan
        val maxPanX = sz.width * 0.62f * z.coerceAtLeast(1f)
        val maxPanY = sz.height * 0.62f * z.coerceAtLeast(1f)
        return Offset(
            x = rawPan.x.coerceIn(-maxPanX, maxPanX),
            y = rawPan.y.coerceIn(-maxPanY, maxPanY)
        )
    }

    suspend fun animateCameraTo(targetZoom: Float, targetPan: Offset) {
        val startZoom = zoomState.floatValue
        val startPan = panState.value
        val endZoom = targetZoom.coerceIn(0.72f, 8.0f)
        val endPan = clampPan(targetPan, endZoom, canvasSize)
        cameraAnim.snapTo(0f)
        cameraAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
        ) {
            val t = value
            val z = startZoom + (endZoom - startZoom) * t
            zoomState.floatValue = z
            panState.value = Offset(
                x = startPan.x + (endPan.x - startPan.x) * t,
                y = startPan.y + (endPan.y - startPan.y) * t
            )
            onZoomChanged(z)
        }
    }

    // Pre-build ALL static cartographic Paths, Bounds & TextLayouts ONCE
    val staticGeo = remember(textMeasurer) {
        val labelShadow = Shadow(color = Color(0xF0040912), blurRadius = 4f)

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

        val neighborStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.5.sp,
            letterSpacing = 1.6.sp,
            color = TextMuted.copy(alpha = 0.50f),
            shadow = labelShadow
        )
        val neighborLabels = neighborCountryCoords.map { (name, coord) ->
            NeighborLabelItem(
                layout = textMeasurer.measure(name, neighborStyle),
                planarPos = toPlanarOffset(coord.lat, coord.lon)
            )
        }

        val seaStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.5.sp,
            letterSpacing = 2.2.sp,
            color = RadarCyan.copy(alpha = 0.38f),
            shadow = labelShadow
        )
        val blackSeaLabel = textMeasurer.measure("ЧОРНЕ МОРЕ", seaStyle)
        val azovSeaLabel = textMeasurer.measure("АЗОВСЬКЕ МОРЕ", seaStyle)
        val blackSeaPos = toPlanarOffset(44.45, 31.10)
        val azovSeaPos = toPlanarOffset(46.02, 36.45)

        val oblastNameStyle = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.2.sp,
            letterSpacing = 1.1.sp,
            color = TextMuted,
            shadow = labelShadow
        )
        val oblasts = OblastPolygonsData.oblasts.map { ob ->
            val pts = ob.polygon.map { toPlanarOffset(it.lat, it.lon) }
            val (path, bounds) = buildPolygonPathAndBounds(pts)
            val displayRegion = ob.nameUk
                .replace(" область", "")
                .replace("м. ", "")
                .uppercase()
            PreparedOblast(
                oblast = ob,
                planarPts = pts,
                path = path,
                bounds = bounds,
                center = toPlanarOffset(ob.center.lat, ob.center.lon),
                regionNameLayout = textMeasurer.measure(displayRegion, oblastNameStyle)
            )
        }

        val raionNameStyle = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.6.sp,
            color = TextMuted,
            shadow = labelShadow
        )
        val raions = RaionBoundariesData.raions.map { rn ->
            val pts = rn.polygon.map { toPlanarOffset(it.lat, it.lon) }
            val (path, bounds) = buildPolygonPathAndBounds(pts)
            PreparedRaion(
                raion = rn,
                planarPts = pts,
                path = path,
                bounds = bounds,
                center = toPlanarOffset(rn.center.lat, rn.center.lon),
                nameLayout = textMeasurer.measure(rn.nameUk.replace(" р-н", ""), raionNameStyle)
            )
        }

        val oblastCapitals = OblastPolygonsData.oblasts.map { it.capitalName }.toSet()

        val capitalStyle = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.2.sp,
            color = TextPrimary,
            shadow = labelShadow
        )
        val cityMajorStyle = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.0.sp,
            color = TextPrimary,
            shadow = labelShadow
        )
        val cityRegionalStyle = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 9.2.sp,
            color = TextPrimary,
            shadow = labelShadow
        )
        val villageStyle = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.5.sp,
            color = TextSecondary,
            shadow = labelShadow
        )

        val cities = CityGazetteerData.cities
            .map { city ->
                val pts = city.boundaryPolygon.map { toPlanarOffset(it.lat, it.lon) }
                val (path, bounds) = buildPolygonPathAndBounds(pts)
                val isCapital = city.nameUk in oblastCapitals
                val labelText = when {
                    city.tier == CityTier.VILLAGE -> "с. ${city.nameUk}"
                    city.id == "ivano_frankivsk" -> "Ів.-Франківськ"
                    else -> city.nameUk
                }
                val style = when {
                    city.tier == CityTier.CAPITAL -> capitalStyle
                    city.tier == CityTier.METROPOLIS -> cityMajorStyle
                    city.tier == CityTier.VILLAGE -> villageStyle
                    else -> cityRegionalStyle
                }
                PreparedCity(
                    city = city,
                    isOblastCapital = isCapital,
                    path = path,
                    bounds = bounds,
                    center = toPlanarOffset(city.center.lat, city.center.lon),
                    labelLayout = textMeasurer.measure(labelText, style)
                )
            }
            .sortedBy { pc ->
                when {
                    pc.city.tier == CityTier.CAPITAL -> 0
                    pc.city.tier == CityTier.METROPOLIS -> 1
                    pc.isOblastCapital -> 2
                    pc.city.tier == CityTier.REGIONAL_HUB -> 3
                    pc.city.tier == CityTier.DISTRICT_TOWN -> 4
                    else -> 5
                }
            }

        val rivers = OblastPolygonsData.majorRivers.map { river ->
            (river.name == "Дніпро") to buildPolylinePath(river.points.map { toPlanarOffset(it.lat, it.lon) })
        }

        val gridStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.sp,
            color = TextMuted.copy(alpha = 0.62f)
        )
        val latGridLines = listOf(45.0, 46.5, 48.0, 49.5, 51.0, 52.5).map { lat ->
            Triple(
                toPlanarOffset(lat, 21.85),
                toPlanarOffset(lat, 40.50),
                textMeasurer.measure("${lat.toInt()}°N", gridStyle)
            )
        }
        val lonGridLines = listOf(22.0, 25.0, 28.0, 31.0, 34.0, 37.0, 40.0).map { lon ->
            Triple(
                toPlanarOffset(44.20, lon),
                toPlanarOffset(52.55, lon),
                textMeasurer.measure("${lon.toInt()}°E", gridStyle)
            )
        }

        StaticGeoBundle(
            seaPath = seaPath,
            nationalBorderPath = natPath,
            waterBodyPaths = waterBodyPaths,
            neighborPaths = neighborPaths,
            neighborLabels = neighborLabels,
            blackSeaLabel = blackSeaLabel,
            azovSeaLabel = azovSeaLabel,
            blackSeaPos = blackSeaPos,
            azovSeaPos = azovSeaPos,
            oblasts = oblasts,
            raions = raions,
            cities = cities,
            rivers = rivers,
            latGridLines = latGridLines,
            lonGridLines = lonGridLines,
            ukraineRadarOrigin = toPlanarOffset(48.62, 31.35)
        )
    }

    val scaleBarCache = remember(textMeasurer) { ScaleBarLayoutCache(textMeasurer) }

    // Pre-compute PreparedTargets & Home Relevance outside 60fps draw loop
    val preparedTargets = remember(targets, homeLocation, textMeasurer) {
        val wpStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 8.2.sp,
            color = TextPrimary
        )
        targets.map { target ->
            val wpPlanar = target.waypoints.map { toPlanarOffset(it.lat, it.lon) }
            val wpPath = if (wpPlanar.size >= 2) buildPolylinePath(wpPlanar) else null
            val wpLayouts = target.waypointLabels.mapIndexed { idx, lbl ->
                if (lbl.isNotBlank()) textMeasurer.measure("${idx + 1}.$lbl", wpStyle) else null
            }
            val rel = if (homeLocation.isConfigured) {
                TargetGeoParser.evaluateHomeRelevance(target, homeLocation)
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
            PreparedTarget(
                target = target,
                waypointPlanar = wpPlanar,
                waypointPath = wpPath,
                waypointLabelLayouts = wpLayouts,
                relevance = rel,
                compactBadge = compact,
                fullBadge = full
            )
        }
    }

    val tagLayoutCache = remember(preparedTargets, scaleFactor, textMeasurer) {
        val cache = HashMap<String, TextLayoutResult>(preparedTargets.size * 2 + 8)
        val tagScale = 0.85f + 0.15f * scaleFactor
        val style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (9.2f * tagScale).sp,
            color = TextPrimary
        )
        preparedTargets.forEach { pt ->
            cache.getOrPut(pt.compactBadge) { textMeasurer.measure(pt.compactBadge, style) }
            cache.getOrPut(pt.fullBadge) { textMeasurer.measure(pt.fullBadge, style) }
        }
        cache
    }

    val etaTagCache = remember(raionStatuses, textMeasurer) {
        val cache = HashMap<Int, TextLayoutResult>()
        val style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (9.2f * 0.90f).sp,
            color = TextPrimary
        )
        raionStatuses.values.forEach { status ->
            val min = status.etaMinutes ?: return@forEach
            cache.getOrPut(min) { textMeasurer.measure("~${min}хв", style) }
        }
        cache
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

    LaunchedEffect(focusRequest, canvasSize) {
        if (focusRequest != null && canvasSize.width > 0 && canvasSize.height > 0) {
            val targetZoom = focusRequest.zoom.coerceIn(0.72f, 8.0f)
            val baseScale = min(canvasSize.width.toFloat(), canvasSize.height.toFloat() * 1.18f)
            val mapH = baseScale * MERCATOR_HEIGHT_RATIO
            val mapOriginX = (canvasSize.width - baseScale) / 2f
            val mapOriginY = (canvasSize.height - mapH) / 2f
            val planar = toPlanarOffset(focusRequest.coordinate.lat, focusRequest.coordinate.lon)
            val basePoint = Offset(mapOriginX + planar.x * baseScale, mapOriginY + planar.y * baseScale)
            val centerScreen = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
            val targetPan = centerScreen - (basePoint - centerScreen) * targetZoom - centerScreen
            animateCameraTo(targetZoom, targetPan)
        }
    }

    LaunchedEffect(externalZoomTrigger) {
        if (externalZoomTrigger != 0f) {
            val next = (zoomState.floatValue * externalZoomTrigger).coerceIn(0.72f, 8.0f)
            val ratio = next / zoomState.floatValue
            animateCameraTo(next, panState.value * ratio)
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
            animation = tween(durationMillis = 8500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "motion_phase"
    )
    val sweepAngleState: State<Float> = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_angle"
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

    // Pre-created PathEffects
    val dashNeighbor = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) }
    val dashTargetRoute = remember { PathEffect.dashPathEffect(floatArrayOf(9f, 6f)) }
    val dashSelection = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) }
    val dashHomeRing1 = remember { PathEffect.dashPathEffect(floatArrayOf(7f, 6f)) }
    val dashHomeRing2 = remember { PathEffect.dashPathEffect(floatArrayOf(9f, 8f)) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MapNeighborLand)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    val oldZoom = zoomState.floatValue
                    val newZoom = (oldZoom * gestureZoom).coerceIn(0.72f, 8.0f)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val zoomRatio = newZoom / oldZoom
                    val rawPan = (panState.value - (centroid - center)) * zoomRatio + (centroid - center) + pan
                    zoomState.floatValue = newZoom
                    panState.value = clampPan(rawPan, newZoom, size)
                    currentOnZoomChanged(newZoom)
                }
            }
            .pointerInput(staticGeo) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val curZ = zoomState.floatValue
                        val curP = panState.value
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val nextZoom = if (curZ < 2.2f) 3.0f else 1.00f
                        val ratio = nextZoom / curZ
                        val nextPan = if (nextZoom <= 1.05f) {
                            Offset.Zero
                        } else {
                            (curP - (tap - center)) * ratio + (tap - center)
                        }
                        animScope.launch { animateCameraTo(nextZoom, nextPan) }
                    },
                    onTap = { tap ->
                        val curZ = zoomState.floatValue
                        val curP = panState.value
                        val sizeF = Size(size.width.toFloat(), size.height.toFloat())
                        val proj = computeCameraProjection(sizeF, curZ, curP)
                        val hitRadius = 58f * currentScaleFactor.coerceAtLeast(1.0f)
                        val motionNow = if (currentAnimateMotion) motionPhaseState.value else 0f

                        val hitTarget = currentTargets.minByOrNull { pt ->
                            val dispCoord = computeDisplayCoordinate(pt.target, motionNow, currentAnimateMotion)
                            val screenPos = proj.toScreen(toPlanarOffset(dispCoord.lat, dispCoord.lon))
                            hypot(tap.x - screenPos.x, tap.y - screenPos.y)
                        }?.takeIf { pt ->
                            val dispCoord = computeDisplayCoordinate(pt.target, motionNow, currentAnimateMotion)
                            val screenPos = proj.toScreen(toPlanarOffset(dispCoord.lat, dispCoord.lon))
                            hypot(tap.x - screenPos.x, tap.y - screenPos.y) < hitRadius
                        }
                        if (hitTarget != null) {
                            currentOnTargetTap(hitTarget.target)
                            return@detectTapGestures
                        }

                        val hitCity = staticGeo.cities
                            .filter { pc ->
                                when (pc.city.tier) {
                                    CityTier.CAPITAL, CityTier.METROPOLIS -> true
                                    CityTier.REGIONAL_HUB -> pc.isOblastCapital || curZ >= 1.25f
                                    CityTier.DISTRICT_TOWN -> curZ >= 1.70f
                                    CityTier.VILLAGE -> curZ >= 2.20f
                                }
                            }
                            .minByOrNull { pc ->
                                val screenPos = proj.toScreen(pc.center)
                                hypot(tap.x - screenPos.x, tap.y - screenPos.y)
                            }?.takeIf { pc ->
                                val screenPos = proj.toScreen(pc.center)
                                hypot(tap.x - screenPos.x, tap.y - screenPos.y) < 42f
                            }
                        if (hitCity != null) {
                            currentOnCityTap(hitCity.city)
                            return@detectTapGestures
                        }

                        val planarTap = proj.toPlanar(tap)
                        if (currentLayers.showRaionBorders) {
                            val hitKyivDistrict = staticGeo.raions.firstOrNull { pr ->
                                pr.raion.oblastId == "kyiv_city" && containsPlanar(pr.planarPts, pr.bounds, planarTap)
                            }
                            val hitRaion = hitKyivDistrict ?: staticGeo.raions.firstOrNull { pr ->
                                containsPlanar(pr.planarPts, pr.bounds, planarTap)
                            }
                            if (hitRaion != null) {
                                currentOnRaionTap(hitRaion.raion)
                                return@detectTapGestures
                            }
                        }

                        val hitOblast = staticGeo.oblasts.firstOrNull { po ->
                            containsPlanar(po.planarPts, po.bounds, planarTap)
                        }
                        if (hitOblast != null) {
                            currentOnOblastTap(hitOblast.oblast)
                        } else {
                            currentOnEmptyTap()
                        }
                    }
                )
            }
    ) {
        // LAYER 1: Static & Camera-Transformed Cartography (does NOT redraw on pulse/sweep animation!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val z = zoomState.floatValue
            val pan = panState.value
            val proj = computeCameraProjection(size, z, pan)
            val invScale = 1f / proj.totalScale
            val vp = proj.viewportPlanar

            // Transform-space geometry (ZERO Path allocations per frame!)
            withTransform({
                translate(proj.tx, proj.ty)
                scale(proj.totalScale, proj.totalScale, Offset.Zero)
            }) {
                // 1. Complete Black Sea & Sea of Azov basin + subtle coastal shelf glow
                drawPath(
                    path = staticGeo.seaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(MapWaterFill, MapWaterDeep),
                        startY = MERCATOR_HEIGHT_RATIO * 0.45f,
                        endY = MERCATOR_HEIGHT_RATIO * 1.48f
                    )
                )
                drawPath(
                    path = staticGeo.seaPath,
                    color = RadarCyan.copy(alpha = 0.13f),
                    style = Stroke(width = 6.5f * invScale, join = StrokeJoin.Round)
                )

                // 2. Neighboring country borders
                staticGeo.neighborPaths.forEach { nbPath ->
                    drawPath(
                        path = nbPath,
                        color = MapNeighborBorderStroke,
                        style = Stroke(
                            width = 1.15f * invScale,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * invScale, 5f * invScale))
                        )
                    )
                }

                // 3. Tactical coordinate grid lines
                if (layers.showRiversAndGrid) {
                    val gridW = 0.9f * invScale
                    staticGeo.latGridLines.forEach { (p1, p2, _) ->
                        drawLine(MapGridStroke, p1, p2, strokeWidth = gridW)
                    }
                    staticGeo.lonGridLines.forEach { (p1, p2, _) ->
                        drawLine(MapGridStroke, p1, p2, strokeWidth = gridW)
                    }
                }

                // 4. Unified Landmass Drop Shadow & Base Fill
                drawPath(
                    path = staticGeo.nationalBorderPath,
                    color = Color(0x5A000000),
                    style = Stroke(width = 11f * invScale, join = StrokeJoin.Round)
                )
                drawPath(path = staticGeo.nationalBorderPath, color = MapLandBase)

                // 5. Oblast Alert Fills (only draw non-base fills!)
                if ((!layers.showRaionBorders && layers.showAlertFills) || selectedOblastId != null) {
                    staticGeo.oblasts.forEach { po ->
                        if (!vp.overlaps(po.bounds)) return@forEach
                        val status = regionStatuses[po.oblast.id]
                        val isSelected = po.oblast.id == selectedOblastId
                        val fillColor = when {
                            !layers.showRaionBorders && layers.showAlertFills && status?.alertState == RegionAlertState.CRITICAL -> MapLandAlertFill
                            !layers.showRaionBorders && layers.showAlertFills && status?.alertState == RegionAlertState.WARNING -> MapLandWarningFill
                            !layers.showRaionBorders && layers.showAlertFills && status?.alertState == RegionAlertState.WATCH -> MapLandWatchFill
                            isSelected -> RadarCyan.copy(alpha = 0.16f)
                            else -> Color.Transparent
                        }
                        if (fillColor != Color.Transparent) {
                            drawPath(path = po.path, color = fillColor)
                        }
                    }
                }

                // 6. Per-Raion Alert Fills & Smart Zoom-LOD Administrative Borders
                if (layers.showRaionBorders) {
                    staticGeo.raions.forEach { pr ->
                        if (!vp.overlaps(pr.bounds)) return@forEach
                        val status = raionStatuses[pr.raion.id]
                        val isSelected = pr.raion.id == selectedRaionId
                        val isWatchlisted = watchlistKeys.contains("raion:${pr.raion.id}")
                        val isKyivDistrict = pr.raion.oblastId == "kyiv_city"
                        val state = status?.alertState ?: RegionAlertState.CLEAR

                        if (layers.showAlertFills || isSelected) {
                            val rFill = when {
                                isSelected -> RadarCyan.copy(alpha = 0.24f)
                                layers.showAlertFills && state == RegionAlertState.CRITICAL -> MapLandAlertFill
                                layers.showAlertFills && state == RegionAlertState.WARNING -> MapLandWarningFill
                                layers.showAlertFills && state == RegionAlertState.WATCH -> MapLandWatchFill
                                else -> Color.Transparent
                            }
                            if (rFill != Color.Transparent) {
                                drawPath(path = pr.path, color = rFill)
                            }
                        }

                        val isAlerted = state != RegionAlertState.CLEAR
                        val isHomeRaion = homeLocation.raionId == pr.raion.id
                        val shouldDrawNeutralBorder = if (isKyivDistrict) {
                            z >= 2.15f
                        } else {
                            z >= 1.48f
                        }
                        if (!isSelected && !isHomeRaion && !isWatchlisted && !isAlerted && !shouldDrawNeutralBorder) {
                            return@forEach
                        }

                        val neutralFade = if (isKyivDistrict) {
                            ((z - 2.15f) / 0.55f).coerceIn(0f, 1f) * 0.65f
                        } else {
                            ((z - 1.48f) / 0.65f).coerceIn(0f, 1f) * 0.45f
                        }
                        val borderAlpha = when {
                            isSelected || isHomeRaion || isWatchlisted -> 0.95f
                            state == RegionAlertState.CRITICAL -> 0.88f
                            state == RegionAlertState.WARNING -> 0.80f
                            state == RegionAlertState.WATCH -> 0.65f
                            else -> neutralFade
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
                            isAlerted -> 1.5f
                            isKyivDistrict -> 1.2f
                            else -> 0.85f
                        }
                        drawPath(
                            path = pr.path,
                            color = strokeColor,
                            style = Stroke(width = strokeW * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }

                // 7. Dnipro Cascade Reservoirs, Estuaries & Major River Network
                if (layers.showRiversAndGrid) {
                    val zoomMul = z.coerceIn(0.85f, 2.2f)
                    staticGeo.rivers.forEach { (isDnieper, rPath) ->
                        val baseWidth = (if (isDnieper) 2.5f else 1.45f) * zoomMul
                        drawPath(
                            path = rPath,
                            color = RadarCyan.copy(alpha = 0.13f),
                            style = Stroke(width = baseWidth * 2.1f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = rPath,
                            color = Color(0x8038BDF8),
                            style = Stroke(width = baseWidth * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    staticGeo.waterBodyPaths.forEach { (wbPath, wbBounds) ->
                        if (!vp.overlaps(wbBounds)) return@forEach
                        drawPath(path = wbPath, color = MapReservoirFill)
                        drawPath(
                            path = wbPath,
                            color = MapReservoirStroke,
                            style = Stroke(width = 0.9f * invScale, join = StrokeJoin.Round)
                        )
                    }
                }

                // 8. Oblast Borders (drawn crisply over alert fills & reservoirs)
                if (layers.showOblastBorders) {
                    staticGeo.oblasts.forEach { po ->
                        if (!vp.overlaps(po.bounds)) return@forEach
                        val status = regionStatuses[po.oblast.id]
                        val isSelected = po.oblast.id == selectedOblastId
                        val isWatchlisted = watchlistKeys.contains("oblast:${po.oblast.id}")
                        val strokeColor = when {
                            isSelected || isWatchlisted -> RadarCyan
                            status?.alertState == RegionAlertState.CRITICAL -> ThreatBallisticRed.copy(alpha = 0.82f)
                            status?.alertState == RegionAlertState.WARNING -> ThreatUavAmber.copy(alpha = 0.74f)
                            else -> MapOblastStroke
                        }
                        val strokeWidth = if (isSelected) 2.8f else if (isWatchlisted) 2.2f else 1.45f
                        drawPath(
                            path = po.path,
                            color = strokeColor,
                            style = Stroke(width = strokeWidth * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }

                // 9. National Border
                if (layers.showNationalBorder) {
                    drawPath(
                        path = staticGeo.nationalBorderPath,
                        color = RadarCyan.copy(alpha = 0.24f),
                        style = Stroke(width = 5.4f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = staticGeo.nationalBorderPath,
                        color = Color(0xF067E8F9),
                        style = Stroke(width = 2.15f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // 10. City & Settlement Administrative Polygons
                if (layers.showCityBoundaries) {
                    staticGeo.cities.forEach { pc ->
                        val isSelectedCity = pc.city.id == selectedCityId
                        val isWatchCity = watchlistKeys.contains("city:${pc.city.id}")
                        val visible = when (pc.city.tier) {
                            CityTier.CAPITAL, CityTier.METROPOLIS -> true
                            CityTier.REGIONAL_HUB -> z >= 1.25f || isSelectedCity
                            CityTier.DISTRICT_TOWN -> z >= 1.70f || isSelectedCity || isWatchCity
                            CityTier.VILLAGE -> z >= 2.20f || isSelectedCity || isWatchCity
                        }
                        if (!visible || !vp.overlaps(pc.bounds)) return@forEach

                        drawPath(
                            path = pc.path,
                            color = if (isSelectedCity) RadarCyan.copy(alpha = 0.25f) else MapCityFill
                        )
                        drawPath(
                            path = pc.path,
                            color = when {
                                isSelectedCity -> RadarCyan
                                isWatchCity -> RadarGreen
                                else -> MapCityBorderStroke.copy(alpha = if (z >= 1.6f) 0.72f else 0.42f)
                            },
                            style = Stroke(width = (if (isSelectedCity) 2.5f else 1.15f) * invScale)
                        )
                    }
                }
            }

            // Screen-space pre-measured text labels (ZERO text measurement during draw!)
            if (layers.showRiversAndGrid) {
                staticGeo.latGridLines.forEach { (p1, _, layout) ->
                    val s1 = proj.toScreen(p1)
                    if (s1.y in 120f..(size.height - 120f)) {
                        drawText(layout, topLeft = Offset(8.dp.toPx(), s1.y - layout.size.height - 2f))
                    }
                }
                staticGeo.lonGridLines.forEach { (_, p2, layout) ->
                    val s2 = proj.toScreen(p2)
                    if (s2.x in 36f..(size.width - 48f)) {
                        drawText(layout, topLeft = Offset(s2.x + 4f, size.height - 134.dp.toPx()))
                    }
                }
            }

            staticGeo.neighborLabels.forEach { item ->
                val sp = proj.toScreen(item.planarPos)
                if (isInsideCanvas(sp, size, 90f)) {
                    drawPreMeasuredCenteredLabel(item.layout, sp)
                }
            }

            val bsScreen = proj.toScreen(staticGeo.blackSeaPos)
            if (isInsideCanvas(bsScreen, size, 120f)) {
                drawPreMeasuredCenteredLabel(staticGeo.blackSeaLabel, bsScreen)
            }
            val azScreen = proj.toScreen(staticGeo.azovSeaPos)
            if (isInsideCanvas(azScreen, size, 120f)) {
                drawPreMeasuredCenteredLabel(staticGeo.azovSeaLabel, azScreen)
            }

            // Readable oblast watermarks when zoomed in slightly (replaces cryptic 3-letter codes)
            if (z in 1.38f..2.35f) {
                staticGeo.oblasts.forEach { po ->
                    if (po.oblast.id == "kyiv_city") return@forEach
                    val centerScreen = proj.toScreen(po.center)
                    if (!isInsideCanvas(centerScreen, size)) return@forEach
                    val status = regionStatuses[po.oblast.id]
                    val labelColor = when (status?.alertState) {
                        RegionAlertState.CRITICAL -> Color(0xFFFFB3C1).copy(alpha = 0.65f)
                        RegionAlertState.WARNING -> Color(0xFFFDE68A).copy(alpha = 0.62f)
                        RegionAlertState.WATCH -> RadarCyan.copy(alpha = 0.58f)
                        else -> TextMuted.copy(alpha = 0.38f)
                    }
                    drawPreMeasuredCenteredLabel(po.regionNameLayout, centerScreen - Offset(0f, 12f), labelColor)
                }
            }

            if (layers.showRaionBorders) {
                staticGeo.raions.forEach { pr ->
                    val status = raionStatuses[pr.raion.id]
                    val etaMin = status?.etaMinutes
                    val isKyivDistrict = pr.raion.oblastId == "kyiv_city"
                    val showName = if (isKyivDistrict) {
                        z >= 2.60f ||
                            (homeLocation.oblastId == "kyiv_city" && z >= 2.10f) ||
                            pr.raion.id == selectedRaionId
                    } else {
                        z >= 1.90f || pr.raion.id == selectedRaionId
                    }
                    val showRaionBlock = showName || (etaMin != null && z >= 1.15f)
                    if (!showRaionBlock) return@forEach

                    val centerScreen = proj.toScreen(pr.center)
                    if (!isInsideCanvas(centerScreen, size)) return@forEach

                    if (showName) {
                        val nameColor = when {
                            pr.raion.id == selectedRaionId -> RadarCyan
                            status?.alertState == RegionAlertState.CRITICAL -> Color(0xFFFFCDD5)
                            status?.alertState == RegionAlertState.WARNING -> Color(0xFFFDE68A)
                            else -> TextMuted.copy(alpha = 0.88f)
                        }
                        drawPreMeasuredCenteredLabel(
                            pr.nameLayout,
                            centerScreen + Offset(0f, -10f),
                            nameColor
                        )
                    }
                    if (etaMin != null) {
                        etaTagCache[etaMin]?.let { layout ->
                            drawCachedPillTag(
                                layout = layout,
                                anchor = centerScreen + Offset(0f, 8f),
                                accentColor = ThreatUavAmber,
                                scale = 0.90f
                            )
                        }
                    }
                }
            }

            // Priority-sorted city markers & de-overlapped Ukrainian labels
            var placedBoxCount = 0
            staticGeo.cities.forEach { pc ->
                val isSelectedCity = pc.city.id == selectedCityId
                val isWatchCity = watchlistKeys.contains("city:${pc.city.id}")
                val showMarker = when (pc.city.tier) {
                    CityTier.CAPITAL, CityTier.METROPOLIS -> true
                    CityTier.REGIONAL_HUB -> pc.isOblastCapital || z >= 1.25f || isSelectedCity || isWatchCity
                    CityTier.DISTRICT_TOWN -> z >= 1.70f || isSelectedCity || isWatchCity
                    CityTier.VILLAGE -> z >= 2.20f || isSelectedCity || isWatchCity
                }
                if (!showMarker) return@forEach
                val centerScreen = proj.toScreen(pc.center)
                if (!isInsideCanvas(centerScreen, size, margin = 60f)) return@forEach

                val isCapitalDot = pc.city.tier == CityTier.CAPITAL
                val dotRadius = when {
                    isCapitalDot -> 5.0f
                    pc.city.tier == CityTier.METROPOLIS -> 3.8f
                    pc.isOblastCapital -> 3.3f
                    pc.city.tier == CityTier.REGIONAL_HUB -> 2.8f
                    pc.city.tier == CityTier.DISTRICT_TOWN -> 2.3f
                    else -> 1.9f
                }
                val dotColor = when {
                    isCapitalDot -> RadarCyan
                    isWatchCity -> RadarGreen
                    isSelectedCity -> RadarCyan
                    pc.city.tier == CityTier.METROPOLIS || pc.isOblastCapital -> TextPrimary
                    else -> TextSecondary
                }
                drawCircle(color = RadarDeepBg, radius = dotRadius + 1.6f, center = centerScreen)
                drawCircle(color = dotColor, radius = dotRadius, center = centerScreen)
                if (isCapitalDot) {
                    drawCircle(
                        color = RadarCyan.copy(alpha = 0.55f),
                        radius = dotRadius + 3.2f,
                        center = centerScreen,
                        style = Stroke(width = 1.2f)
                    )
                }

                if (layers.showCityLabels) {
                    val labelCandidate = pc.city.tier == CityTier.CAPITAL ||
                        pc.city.tier == CityTier.METROPOLIS ||
                        pc.isOblastCapital ||
                        (pc.city.tier == CityTier.REGIONAL_HUB && z >= 1.35f) ||
                        (pc.city.tier == CityTier.DISTRICT_TOWN && z >= 1.85f) ||
                        (pc.city.tier == CityTier.VILLAGE && z >= 2.35f) ||
                        isSelectedCity || isWatchCity

                    if (labelCandidate) {
                        val lw = pc.labelLayout.size.width.toFloat()
                        val lh = pc.labelLayout.size.height.toFloat()
                        val labelCenter = centerScreen + Offset(0f, dotRadius + lh * 0.5f + 3f)
                        val pad = 4f
                        val l = labelCenter.x - lw * 0.5f - pad
                        val t = labelCenter.y - lh * 0.5f - pad * 0.5f
                        val r = labelCenter.x + lw * 0.5f + pad
                        val b = labelCenter.y + lh * 0.5f + pad * 0.5f

                        var collides = false
                        if (!isSelectedCity && !isWatchCity && !isCapitalDot) {
                            for (i in 0 until placedBoxCount) {
                                val base = i * 4
                                val ol = placedLabelBoxes[base]
                                val ot = placedLabelBoxes[base + 1]
                                val orr = placedLabelBoxes[base + 2]
                                val ob = placedLabelBoxes[base + 3]
                                if (l < orr && r > ol && t < ob && b > ot) {
                                    collides = true
                                    break
                                }
                            }
                        }

                        if (!collides) {
                            if (placedBoxCount < 120) {
                                val base = placedBoxCount * 4
                                placedLabelBoxes[base] = l
                                placedLabelBoxes[base + 1] = t
                                placedLabelBoxes[base + 2] = r
                                placedLabelBoxes[base + 3] = b
                                placedBoxCount++
                            }
                            val lblColor = when {
                                isSelectedCity -> RadarCyan
                                isCapitalDot -> TextPrimary
                                pc.city.tier == CityTier.METROPOLIS || pc.isOblastCapital -> TextPrimary.copy(alpha = 0.94f)
                                else -> TextSecondary.copy(alpha = 0.90f)
                            }
                            drawPreMeasuredCenteredLabel(
                                pc.labelLayout,
                                labelCenter,
                                lblColor
                            )
                        }
                    }
                }
            }

            // Home 15 km / 35 km Safety Rings
            if (homeBeaconPlanar != null && homeCoord != null && homeLocation.isConfigured) {
                val homePos = proj.toScreen(homeBeaconPlanar)
                val refScreen = proj.toScreen(toPlanarOffset(homeCoord.lat, homeCoord.lon + 0.25))
                val refDistKm = com.example.data.geo.GeoMath.distanceKm(homeCoord, LatLon(homeCoord.lat, homeCoord.lon + 0.25))
                val pxPerKm = if (refDistKm > 0.1) hypot(refScreen.x - homePos.x, refScreen.y - homePos.y) / refDistKm.toFloat() else 0f
                if (isInsideCanvas(homePos, size, margin = 240f) && pxPerKm > 0.2f) {
                    val r15 = 15f * pxPerKm
                    val r35 = 35f * pxPerKm
                    if (r15 >= 24f && r15 <= size.maxDimension * 1.4f) {
                        drawCircle(
                            color = RadarGreen.copy(alpha = 0.30f),
                            radius = r15,
                            center = homePos,
                            style = Stroke(width = 1.2f, pathEffect = dashHomeRing1)
                        )
                    }
                    if (r35 >= 42f && r35 <= size.maxDimension * 1.6f) {
                        drawCircle(
                            color = RadarCyan.copy(alpha = 0.22f),
                            radius = r35,
                            center = homePos,
                            style = Stroke(width = 1.1f, pathEffect = dashHomeRing2)
                        )
                    }
                }
            }

            // Static Target Waypoint Polylines (transformed via GPU matrix!)
            if (layers.showTrajectoryVectors) {
                withTransform({
                    translate(proj.tx, proj.ty)
                    scale(proj.totalScale, proj.totalScale, Offset.Zero)
                }) {
                    preparedTargets.forEach { pt ->
                        val wpPath = pt.waypointPath ?: return@forEach
                        val isSelected = pt.target.id == selectedTargetId
                        val threatColor = pt.target.threatType.color
                        drawPath(
                            path = wpPath,
                            color = threatColor.copy(alpha = if (isSelected) 0.34f else 0.18f),
                            style = Stroke(
                                width = 5.0f * scaleFactor.coerceAtMost(1.35f) * invScale,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        drawPath(
                            path = wpPath,
                            color = threatColor.copy(alpha = if (isSelected) 0.94f else 0.72f),
                            style = Stroke(
                                width = 2.0f * scaleFactor.coerceAtMost(1.35f) * invScale,
                                cap = StrokeCap.Round
                            )
                        )
                    }
                }
                preparedTargets.forEach { pt ->
                    if (pt.waypointPlanar.size < 2) return@forEach
                    val isSelected = pt.target.id == selectedTargetId
                    val threatColor = pt.target.threatType.color
                    pt.waypointPlanar.forEachIndexed { idx, wPlanar ->
                        val screenPt = proj.toScreen(wPlanar)
                        if (!isInsideCanvas(screenPt, size, margin = 60f)) return@forEachIndexed
                        val isEndpoint = idx == pt.waypointPlanar.lastIndex
                        val nodeR = (if (isEndpoint) 4.6f else 3.4f) * scaleFactor.coerceIn(0.85f, 1.3f)
                        drawCircle(color = RadarDeepBg, radius = nodeR, center = screenPt)
                        drawCircle(
                            color = threatColor.copy(alpha = 0.92f),
                            radius = nodeR,
                            center = screenPt,
                            style = Stroke(width = 1.7f)
                        )
                        if (isSelected || z >= 2.2f) {
                            pt.waypointLabelLayouts.getOrNull(idx)?.let { lblLayout ->
                                drawPreMeasuredCenteredLabel(
                                    layout = lblLayout,
                                    center = screenPt + Offset(0f, -nodeR - 9f),
                                    color = threatColor.copy(alpha = 0.94f)
                                )
                            }
                        }
                    }
                }
            }

            // Geodesic Scale Bar & North Compass
            drawGeodesicScaleBarAndCompassCached(scaleBarCache, proj)
        }

        // LAYER 2: Lightweight 60fps Live Targets, Home Beacon Pulse & Radar Sweep Overlay
        // Uses drawBehind so animated state reads NEVER trigger Composable recomposition!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val z = zoomState.floatValue
                    val pan = panState.value
                    val proj = computeCameraProjection(size, z, pan)
                    val pulse = pulsePhaseState.value
                    val activeMotion = if (animateTargetMotion) motionPhaseState.value else 0f
                    val sweepDeg = sweepAngleState.value

                    // Live sweeping radar beam
                    if (animateTargetMotion) {
                        val sweepOrigin = homeBeaconPlanar ?: staticGeo.ukraineRadarOrigin
                        val sweepScreen = proj.toScreen(sweepOrigin)
                        val sweepAccent = if (homeLocation.isConfigured) RadarGreen else RadarCyan
                        val maxSweepR = min(size.width, size.height) * 0.44f * z.coerceIn(0.9f, 1.45f)
                        drawRadarSweepOverlay(
                            centerScreen = sweepScreen,
                            sweepAngleDeg = sweepDeg,
                            accentColor = sweepAccent,
                            maxRadiusPx = maxSweepR
                        )
                    }

                    // Home Beacon pulse
                    if (homeBeaconPlanar != null && homeLocation.isConfigured) {
                        val homePos = proj.toScreen(homeBeaconPlanar)
                        if (isInsideCanvas(homePos, size, margin = 60f)) {
                            val homePulse = 14f + pulse * 16f
                            drawCircle(
                                color = RadarGreen.copy(alpha = (1f - pulse) * 0.48f),
                                radius = homePulse,
                                center = homePos,
                                style = Stroke(width = 2.0f)
                            )
                            drawCircle(color = RadarDeepBg.copy(alpha = 0.92f), radius = 8.5f, center = homePos)
                            drawCircle(color = RadarGreen, radius = 8.5f, center = homePos, style = Stroke(width = 2.2f))
                            drawCircle(color = RadarGreen, radius = 3.5f, center = homePos)
                            homeTagLayout?.let { layout ->
                                drawCachedPillTag(
                                    layout = layout,
                                    anchor = homePos + Offset(0f, -20f),
                                    accentColor = RadarGreen
                                )
                            }
                        }
                    }

                    // Active Targets
                    val showPlaceName = z >= 1.25f || preparedTargets.size <= 14
                    val tagScale = 0.85f + 0.15f * scaleFactor

                    preparedTargets.forEach { pt ->
                        val target = pt.target
                        val isSelected = target.id == selectedTargetId
                        val threatColor = target.threatType.color
                        val highlightTarget = pt.relevance?.isRelevant == true

                        val displayCoord = computeDisplayCoordinate(target, activeMotion, animateTargetMotion)
                        val pos = proj.toScreen(toPlanarOffset(displayCoord.lat, displayCoord.lon))
                        if (!isInsideCanvas(pos, size, margin = 110f)) return@forEach

                        val auraRadius = (18f + pulse * 24f) * scaleFactor
                        drawCircle(
                            color = threatColor.copy(alpha = (1f - pulse) * if (highlightTarget) 0.62f else 0.36f),
                            radius = auraRadius,
                            center = pos,
                            style = Stroke(width = (if (highlightTarget) 2.4f else 1.7f) * scaleFactor.coerceAtMost(1.5f))
                        )
                        if (isSelected || highlightTarget) {
                            drawCircle(
                                color = (if (isSelected) TextPrimary else threatColor).copy(alpha = 0.92f),
                                radius = (if (isSelected) 24f else 20f) * scaleFactor,
                                center = pos,
                                style = Stroke(width = 2.0f, pathEffect = dashSelection)
                            )
                        }

                        val liveHeading = if (animateTargetMotion && target.waypoints.size >= 2) {
                            computeSegmentHeading(target, activeMotion) ?: target.headingDegrees
                        } else {
                            target.headingDegrees
                        }

                        if (layers.showTrajectoryVectors && liveHeading != null) {
                            drawTrajectoryVector(
                                origin = pos,
                                headingDeg = liveHeading,
                                color = threatColor,
                                lengthPx = (48f + (target.threatType.priority * 8f)) * z.coerceIn(0.9f, 1.8f) * scaleFactor.coerceIn(0.85f, 1.4f)
                            )
                        }

                        drawCircle(
                            color = threatColor,
                            radius = 2.5f * scaleFactor.coerceIn(0.85f, 1.3f),
                            center = pos
                        )

                        drawTargetGlyph(
                            center = pos,
                            threatType = target.threatType,
                            headingDeg = liveHeading ?: 0f,
                            color = threatColor,
                            scale = scaleFactor
                        )

                        val badgeKey = if (isSelected || showPlaceName) pt.fullBadge else pt.compactBadge
                        tagLayoutCache[badgeKey]?.let { layout ->
                            drawCachedPillTag(
                                layout = layout,
                                anchor = pos + Offset(0f, 22f * scaleFactor + 4f),
                                accentColor = threatColor,
                                scale = tagScale
                            )
                        }
                    }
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
    val blackSeaLabel: TextLayoutResult,
    val azovSeaLabel: TextLayoutResult,
    val blackSeaPos: Offset,
    val azovSeaPos: Offset,
    val oblasts: List<PreparedOblast>,
    val raions: List<PreparedRaion>,
    val cities: List<PreparedCity>,
    val rivers: List<Pair<Boolean, Path>>,
    val latGridLines: List<Triple<Offset, Offset, TextLayoutResult>>,
    val lonGridLines: List<Triple<Offset, Offset, TextLayoutResult>>,
    val ukraineRadarOrigin: Offset
)

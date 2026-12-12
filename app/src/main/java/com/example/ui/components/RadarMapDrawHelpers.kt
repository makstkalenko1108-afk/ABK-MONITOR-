package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.TextPrimary
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal const val MERCATOR_HEIGHT_RATIO = 0.676f

internal fun toPlanarOffset(lat: Double, lon: Double): Offset {
    val (nx, ny) = GeoMath.projectNormalized(lat, lon)
    return Offset(nx, ny * MERCATOR_HEIGHT_RATIO)
}

internal fun buildPolygonPathAndBounds(pts: List<Offset>): Pair<Path, Rect> {
    val path = Path()
    if (pts.isEmpty()) return path to Rect.Zero
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    pts.forEachIndexed { idx, p ->
        if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        minX = min(minX, p.x)
        minY = min(minY, p.y)
        maxX = max(maxX, p.x)
        maxY = max(maxY, p.y)
    }
    path.close()
    return path to Rect(minX, minY, maxX, maxY)
}

internal fun buildPolylinePath(pts: List<Offset>): Path {
    val path = Path()
    pts.forEachIndexed { idx, p ->
        if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    return path
}

internal data class CameraProjection(
    val totalScale: Float,
    val tx: Float,
    val ty: Float,
    val viewportPlanar: Rect
) {
    fun toScreen(planar: Offset): Offset = Offset(
        x = tx + planar.x * totalScale,
        y = ty + planar.y * totalScale
    )

    fun toPlanar(screen: Offset): Offset = Offset(
        x = (screen.x - tx) / totalScale,
        y = (screen.y - ty) / totalScale
    )
}

internal fun computeCameraProjection(
    size: Size,
    zoom: Float,
    panOffset: Offset
): CameraProjection {
    val baseScale = min(size.width, size.height * 1.18f).coerceAtLeast(1f)
    val mapH = baseScale * MERCATOR_HEIGHT_RATIO
    val originX = (size.width - baseScale) / 2f
    val originY = (size.height - mapH) / 2f
    val totalScale = baseScale * zoom
    val cx = size.width / 2f
    val cy = size.height / 2f
    val tx = cx + (originX - cx) * zoom + panOffset.x
    val ty = cy + (originY - cy) * zoom + panOffset.y
    val pad = 48f / totalScale
    val viewport = Rect(
        left = (0f - tx) / totalScale - pad,
        top = (0f - ty) / totalScale - pad,
        right = (size.width - tx) / totalScale + pad,
        bottom = (size.height - ty) / totalScale + pad
    )
    return CameraProjection(totalScale, tx, ty, viewport)
}

internal fun computeDisplayCoordinate(
    target: RadarTarget,
    motionPhase: Float,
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
        val targetDist = motionPhase.toDouble().coerceIn(0.0, 1.0) * totalLen
        var acc = 0.0
        for (i in segLengths.indices) {
            val seg = segLengths[i]
            if (acc + seg >= targetDist || i == segLengths.lastIndex) {
                val localT = ((targetDist - acc) / seg).coerceIn(0.0, 1.0)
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
    if (target.threatType.estimatedSpeedKmh <= 0) return target.coordinate
    val rad = Math.toRadians(heading.toDouble())
    val maxKm = if (target.threatType.estimatedSpeedKmh >= 700) 24.0 else 14.0
    val travelKm = maxKm * motionPhase
    val dLat = (travelKm / 111.32) * cos(rad)
    val dLon = (travelKm / (111.32 * cos(Math.toRadians(target.coordinate.lat)).coerceAtLeast(0.3))) * sin(rad)
    return LatLon(target.coordinate.lat + dLat, target.coordinate.lon + dLon)
}

internal fun computeSegmentHeading(target: RadarTarget, motionPhase: Float): Float? {
    val pts = target.waypoints
    if (pts.size < 2) return target.headingDegrees
    val segLengths = DoubleArray(pts.size - 1) { i ->
        GeoMath.distanceKm(pts[i], pts[i + 1]).coerceAtLeast(0.5)
    }
    val totalLen = segLengths.sum()
    val targetDist = motionPhase.toDouble().coerceIn(0.0, 1.0) * totalLen
    var acc = 0.0
    for (i in segLengths.indices) {
        val seg = segLengths[i]
        if (acc + seg >= targetDist || i == segLengths.lastIndex) {
            return GeoMath.bearingDegrees(pts[i], pts[i + 1])
        }
        acc += seg
    }
    return target.headingDegrees
}

internal fun DrawScope.drawRadarSweepOverlay(
    centerScreen: Offset,
    sweepAngleDeg: Float,
    accentColor: Color,
    maxRadiusPx: Float
) {
    if (!isInsideCanvas(centerScreen, size, margin = maxRadiusPx)) return

    val ringRatios = floatArrayOf(0.28f, 0.56f, 0.85f)
    for (ratio in ringRatios) {
        drawCircle(
            color = accentColor.copy(alpha = 0.08f),
            radius = maxRadiusPx * ratio,
            center = centerScreen,
            style = Stroke(
                width = 1.0f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))
            )
        )
    }

    rotate(degrees = sweepAngleDeg, pivot = centerScreen) {
        drawCircle(
            brush = Brush.sweepGradient(
                0.0f to Color.Transparent,
                0.82f to Color.Transparent,
                0.96f to accentColor.copy(alpha = 0.055f),
                1.0f to accentColor.copy(alpha = 0.13f),
                center = centerScreen
            ),
            radius = maxRadiusPx * 0.85f,
            center = centerScreen
        )
        drawLine(
            color = accentColor.copy(alpha = 0.15f),
            start = centerScreen,
            end = Offset(centerScreen.x + maxRadiusPx * 0.85f, centerScreen.y),
            strokeWidth = 1.1f
        )
    }
}

internal class ScaleBarLayoutCache(textMeasurer: TextMeasurer) {
    val northLayout: TextLayoutResult = textMeasurer.measure(
        text = "N",
        style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            color = RadarGreen
        )
    )
    val distanceLayouts: Map<Int, TextLayoutResult> = intArrayOf(200, 100, 50, 25, 10, 5, 2, 1)
        .associateWith { km ->
            textMeasurer.measure(
                text = "$km км",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = TextPrimary
                )
            )
        }
}

internal fun DrawScope.drawGeodesicScaleBarAndCompassCached(
    cache: ScaleBarLayoutCache,
    projection: CameraProjection
) {
    if (size.width < 100f || size.height < 200f) return
    val center = Offset(size.width / 2f, size.height / 2f)
    val planarCenter = projection.toPlanar(center)
    val normY = (planarCenter.y / MERCATOR_HEIGHT_RATIO).coerceIn(0f, 1f)
    val latCenter = (52.65 - normY * (52.65 - 44.10)).coerceIn(44.0, 53.0)
    val lonCenter = (21.85 + planarCenter.x * (40.50 - 21.85)).coerceIn(21.0, 41.0)
    val p1 = projection.toScreen(toPlanarOffset(latCenter, lonCenter))
    val p2 = projection.toScreen(toPlanarOffset(latCenter, lonCenter + 0.5))
    val kmDelta = GeoMath.distanceKm(LatLon(latCenter, lonCenter), LatLon(latCenter, lonCenter + 0.5))
    val pxPerKm = if (kmDelta > 0.1) hypot(p2.x - p1.x, p2.y - p1.y) / kmDelta.toFloat() else return
    if (pxPerKm <= 0.05f) return

    val candidatesKm = intArrayOf(200, 100, 50, 25, 10, 5, 2, 1)
    val targetPx = 74.dp.toPx()
    val chosenKm = candidatesKm.minByOrNull { abs(it * pxPerKm - targetPx) } ?: 50
    val barPx = (chosenKm * pxPerKm).coerceIn(36f, 136.dp.toPx())

    val startX = 14.dp.toPx()
    val baseY = size.height - 96.dp.toPx()
    val tickH = 5.dp.toPx()

    val compassWidth = 24.dp.toPx()
    val totalPillW = compassWidth + barPx + 22.dp.toPx()
    drawRoundRect(
        color = Color(0xCC060D1A),
        topLeft = Offset(startX - 6f, baseY - 24f),
        size = Size(totalPillW, 34f),
        cornerRadius = CornerRadius(10f, 10f)
    )
    drawRoundRect(
        color = Color(0x4D38BDF8),
        topLeft = Offset(startX - 6f, baseY - 24f),
        size = Size(totalPillW, 34f),
        cornerRadius = CornerRadius(10f, 10f),
        style = Stroke(width = 1f)
    )

    val compassX = startX + 8.dp.toPx()
    val compassY = baseY - 7f
    val arrow = Path().apply {
        moveTo(compassX, compassY - 9f)
        lineTo(compassX + 4.5f, compassY + 3f)
        lineTo(compassX, compassY + 0.5f)
        lineTo(compassX - 4.5f, compassY + 3f)
        close()
    }
    drawPath(arrow, color = RadarGreen)
    drawText(
        cache.northLayout,
        topLeft = Offset(compassX - cache.northLayout.size.width / 2f, compassY + 3.5f)
    )

    val barStartX = startX + compassWidth + 2.dp.toPx()
    drawLine(RadarCyan, Offset(barStartX, baseY), Offset(barStartX + barPx, baseY), strokeWidth = 2.0f)
    drawLine(RadarCyan, Offset(barStartX, baseY - tickH), Offset(barStartX, baseY + 1f), strokeWidth = 2.0f)
    drawLine(RadarCyan, Offset(barStartX + barPx, baseY - tickH), Offset(barStartX + barPx, baseY + 1f), strokeWidth = 2.0f)

    cache.distanceLayouts[chosenKm]?.let { layout ->
        drawText(
            textLayoutResult = layout,
            topLeft = Offset(barStartX + (barPx - layout.size.width) / 2f, baseY - layout.size.height - 4f)
        )
    }
}

internal fun DrawScope.drawTrajectoryVector(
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
    drawPath(
        path = conePath,
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.20f), color.copy(alpha = 0.02f)),
            center = origin,
            radius = lengthPx
        )
    )

    drawLine(
        color = color.copy(alpha = 0.88f),
        start = origin,
        end = end,
        strokeWidth = 2.2f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f))
    )
    val headSize = 9.0f
    val left = Offset(
        end.x - (cos(rad - 0.45) * headSize).toFloat(),
        end.y - (sin(rad - 0.45) * headSize).toFloat()
    )
    val right = Offset(
        end.x - (cos(rad + 0.45) * headSize).toFloat(),
        end.y - (sin(rad + 0.45) * headSize).toFloat()
    )
    drawLine(color, end, left, strokeWidth = 2.2f, cap = StrokeCap.Round)
    drawLine(color, end, right, strokeWidth = 2.2f, cap = StrokeCap.Round)
}

internal fun DrawScope.drawTargetGlyph(
    center: Offset,
    threatType: ThreatType,
    headingDeg: Float,
    color: Color,
    scale: Float = 1.0f
) {
    val circleR = 13.0f * scale
    drawCircle(
        color = color.copy(alpha = 0.14f),
        radius = circleR * 1.45f,
        center = center
    )
    drawCircle(color = RadarDeepBg.copy(alpha = 0.92f), radius = circleR, center = center)
    drawCircle(
        color = color.copy(alpha = 0.96f),
        radius = circleR,
        center = center,
        style = Stroke(width = (1.9f * scale).coerceIn(1.4f, 3.0f))
    )

    rotate(degrees = headingDeg, pivot = center) {
        when (threatType) {
            ThreatType.UAV, ThreatType.RECON_DRONE -> {
                val delta = Path().apply {
                    moveTo(center.x, center.y - 8.5f * scale)
                    lineTo(center.x + 7.5f * scale, center.y + 6.2f * scale)
                    lineTo(center.x, center.y + 3.0f * scale)
                    lineTo(center.x - 7.5f * scale, center.y + 6.2f * scale)
                    close()
                }
                drawPath(delta, color = color)
            }
            ThreatType.CRUISE_MISSILE, ThreatType.BALLISTIC -> {
                val missile = Path().apply {
                    moveTo(center.x, center.y - 9.5f * scale)
                    lineTo(center.x + 4.2f * scale, center.y)
                    lineTo(center.x + 5.2f * scale, center.y + 7.2f * scale)
                    lineTo(center.x, center.y + 4.0f * scale)
                    lineTo(center.x - 5.2f * scale, center.y + 7.2f * scale)
                    lineTo(center.x - 4.2f * scale, center.y)
                    close()
                }
                drawPath(missile, color = color)
            }
            ThreatType.CAB_GLIDE_BOMB -> {
                val cab = Path().apply {
                    moveTo(center.x, center.y - 7.5f * scale)
                    lineTo(center.x + 7.5f * scale, center.y)
                    lineTo(center.x, center.y + 7.5f * scale)
                    lineTo(center.x - 7.5f * scale, center.y)
                    close()
                }
                drawPath(cab, color = color)
            }
            else -> {
                drawCircle(color = color, radius = 5.2f * scale, center = center)
            }
        }
    }
}

internal fun DrawScope.drawPreMeasuredCenteredLabel(
    layout: TextLayoutResult,
    center: Offset,
    color: Color? = null
) {
    val topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f)
    if (color != null) {
        drawText(textLayoutResult = layout, color = color, topLeft = topLeft)
    } else {
        drawText(textLayoutResult = layout, topLeft = topLeft)
    }
}

internal fun DrawScope.drawCachedPillTag(
    layout: TextLayoutResult,
    anchor: Offset,
    accentColor: Color,
    scale: Float = 1.0f
) {
    val padH = 6.5f * scale
    val padV = 2.8f * scale
    val dotSpace = 7f * scale
    val w = layout.size.width + padH * 2 + dotSpace
    val h = layout.size.height + padV * 2
    val topLeft = Offset(anchor.x - w / 2f, anchor.y - h / 2f)
    drawRoundRect(
        color = Color(0xE6060D1A),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawRoundRect(
        color = accentColor.copy(alpha = 0.78f),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(width = 1.15f)
    )
    drawCircle(
        color = accentColor,
        radius = 2.5f * scale,
        center = Offset(topLeft.x + padH + 1.5f * scale, topLeft.y + h / 2f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(topLeft.x + padH + dotSpace, topLeft.y + padV)
    )
}

internal fun containsPlanar(poly: List<Offset>, bounds: Rect, pt: Offset): Boolean {
    if (poly.size < 3 || !bounds.contains(pt)) return false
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

internal fun isInsideCanvas(pt: Offset, size: Size, margin: Float = 30f): Boolean {
    return pt.x in -margin..(size.width + margin) && pt.y in -margin..(size.height + margin)
}

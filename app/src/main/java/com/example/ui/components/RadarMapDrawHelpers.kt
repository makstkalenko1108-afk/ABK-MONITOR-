package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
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
import com.example.ui.theme.MapGridStroke
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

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

    // Concentric tactical range arcs
    val ringRatios = floatArrayOf(0.28f, 0.56f, 0.85f)
    ringRatios.forEach { ratio ->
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

    // Subtle live sweeping beam sector
    rotate(degrees = sweepAngleDeg, pivot = centerScreen) {
        drawCircle(
            brush = Brush.sweepGradient(
                0.0f to Color.Transparent,
                0.80f to Color.Transparent,
                0.96f to accentColor.copy(alpha = 0.06f),
                1.0f to accentColor.copy(alpha = 0.14f),
                center = centerScreen
            ),
            radius = maxRadiusPx * 0.85f,
            center = centerScreen
        )
        drawLine(
            color = accentColor.copy(alpha = 0.16f),
            start = centerScreen,
            end = Offset(centerScreen.x + maxRadiusPx * 0.85f, centerScreen.y),
            strokeWidth = 1.2f
        )
    }
}

internal fun DrawScope.drawCoordinateGridWithLabels(
    textMeasurer: TextMeasurer,
    size: Size,
    zoom: Float,
    panOffset: Offset,
    transform: (Offset, Size, Float, Offset) -> Offset
) {
    val lats = listOf(45.0, 46.5, 48.0, 49.5, 51.0, 52.5)
    val lons = listOf(22.0, 25.0, 28.0, 31.0, 34.0, 37.0, 40.0)
    val labelStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 8.sp,
        color = TextMuted.copy(alpha = 0.65f)
    )

    for (lat in lats) {
        val (x1, y1) = GeoMath.projectNormalized(lat, 21.85)
        val (x2, y2) = GeoMath.projectNormalized(lat, 40.50)
        val p1 = transform(Offset(x1, y1), size, zoom, panOffset)
        val p2 = transform(Offset(x2, y2), size, zoom, panOffset)
        drawLine(MapGridStroke, p1, p2, strokeWidth = 1f)

        if (p1.y in 120f..(size.height - 120f)) {
            val lbl = "${lat.toInt()}°N"
            val layout = textMeasurer.measure(lbl, labelStyle)
            drawText(layout, topLeft = Offset(8.dp.toPx(), p1.y - layout.size.height - 2f))
        }
    }
    for (lon in lons) {
        val (x1, y1) = GeoMath.projectNormalized(44.20, lon)
        val (x2, y2) = GeoMath.projectNormalized(52.55, lon)
        val p1 = transform(Offset(x1, y1), size, zoom, panOffset)
        val p2 = transform(Offset(x2, y2), size, zoom, panOffset)
        drawLine(MapGridStroke, p1, p2, strokeWidth = 1f)

        if (p2.x in 36f..(size.width - 48f)) {
            val lbl = "${lon.toInt()}°E"
            val layout = textMeasurer.measure(lbl, labelStyle)
            drawText(layout, topLeft = Offset(p2.x + 4f, size.height - 134.dp.toPx()))
        }
    }
}

internal fun DrawScope.drawGeodesicScaleBarAndCompass(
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
    val barPx = (chosenKm * pxPerKm).coerceIn(36f, 140.dp.toPx())

    val startX = 14.dp.toPx()
    val baseY = size.height - 96.dp.toPx()
    val tickH = 5.dp.toPx()

    // Compact glass pill containing North Arrow + Scale bar
    val compassWidth = 24.dp.toPx()
    val totalPillW = compassWidth + barPx + 22.dp.toPx()
    drawRoundRect(
        color = Color(0xCC070F1B),
        topLeft = Offset(startX - 6f, baseY - 24f),
        size = Size(totalPillW, 34f),
        cornerRadius = CornerRadius(10f, 10f)
    )
    drawRoundRect(
        color = Color(0x5538BDF8),
        topLeft = Offset(startX - 6f, baseY - 24f),
        size = Size(totalPillW, 34f),
        cornerRadius = CornerRadius(10f, 10f),
        style = Stroke(width = 1f)
    )

    // North Indicator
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
    val nLayout = textMeasurer.measure(
        text = "N",
        style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            color = RadarGreen
        )
    )
    drawText(nLayout, topLeft = Offset(compassX - nLayout.size.width / 2f, compassY + 3.5f))

    // Scale Line
    val barStartX = startX + compassWidth + 2.dp.toPx()
    drawLine(RadarCyan, Offset(barStartX, baseY), Offset(barStartX + barPx, baseY), strokeWidth = 2.0f)
    drawLine(RadarCyan, Offset(barStartX, baseY - tickH), Offset(barStartX, baseY + 1f), strokeWidth = 2.0f)
    drawLine(RadarCyan, Offset(barStartX + barPx, baseY - tickH), Offset(barStartX + barPx, baseY + 1f), strokeWidth = 2.0f)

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
        topLeft = Offset(barStartX + (barPx - layout.size.width) / 2f, baseY - layout.size.height - 4f)
    )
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
    val spread = 0.25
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
            colors = listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.03f)),
            center = origin,
            radius = lengthPx
        )
    )

    drawLine(
        color = color.copy(alpha = 0.88f),
        start = origin,
        end = end,
        strokeWidth = 2.4f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f))
    )
    val headSize = 9.5f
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

internal fun DrawScope.drawTargetGlyph(
    center: Offset,
    threatType: ThreatType,
    headingDeg: Float,
    color: Color,
    scale: Float = 1.0f
) {
    val circleR = 13.5f * scale
    // Ambient outer tactical halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.28f), Color.Transparent),
            center = center,
            radius = circleR * 1.65f
        ),
        radius = circleR * 1.65f,
        center = center
    )
    drawCircle(color = RadarDeepBg.copy(alpha = 0.92f), radius = circleR, center = center)
    drawCircle(
        color = color.copy(alpha = 0.96f),
        radius = circleR,
        center = center,
        style = Stroke(width = (1.9f * scale).coerceIn(1.4f, 3.2f))
    )

    rotate(degrees = headingDeg, pivot = center) {
        when (threatType) {
            ThreatType.UAV, ThreatType.RECON_DRONE -> {
                val delta = Path().apply {
                    moveTo(center.x, center.y - 9f * scale)
                    lineTo(center.x + 8f * scale, center.y + 6.5f * scale)
                    lineTo(center.x, center.y + 3.2f * scale)
                    lineTo(center.x - 8f * scale, center.y + 6.5f * scale)
                    close()
                }
                drawPath(delta, color = color)
            }
            ThreatType.CRUISE_MISSILE, ThreatType.BALLISTIC -> {
                val missile = Path().apply {
                    moveTo(center.x, center.y - 10f * scale)
                    lineTo(center.x + 4.5f * scale, center.y)
                    lineTo(center.x + 5.5f * scale, center.y + 7.5f * scale)
                    lineTo(center.x, center.y + 4.2f * scale)
                    lineTo(center.x - 5.5f * scale, center.y + 7.5f * scale)
                    lineTo(center.x - 4.5f * scale, center.y)
                    close()
                }
                drawPath(missile, color = color)
            }
            ThreatType.CAB_GLIDE_BOMB -> {
                val cab = Path().apply {
                    moveTo(center.x, center.y - 8f * scale)
                    lineTo(center.x + 8f * scale, center.y)
                    lineTo(center.x, center.y + 8f * scale)
                    lineTo(center.x - 8f * scale, center.y)
                    close()
                }
                drawPath(cab, color = color)
            }
            else -> {
                drawCircle(color = color, radius = 5.5f * scale, center = center)
            }
        }
    }
}

internal fun DrawScope.drawCenteredLabel(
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

internal fun DrawScope.drawTargetTag(
    textMeasurer: TextMeasurer,
    text: String,
    anchor: Offset,
    accentColor: Color,
    scale: Float = 1.0f
) {
    val style = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = (9.2f * scale).sp,
        color = TextPrimary
    )
    val layout = textMeasurer.measure(text = text, style = style)
    val padH = 6.5f * scale
    val padV = 2.8f * scale
    val dotSpace = 7f * scale
    val w = layout.size.width + padH * 2 + dotSpace
    val h = layout.size.height + padV * 2
    val topLeft = Offset(anchor.x - w / 2f, anchor.y - h / 2f)
    drawRoundRect(
        color = Color(0xE6070F1C),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawRoundRect(
        color = accentColor.copy(alpha = 0.78f),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(width = 1.2f)
    )
    drawCircle(
        color = accentColor,
        radius = 2.6f * scale,
        center = Offset(topLeft.x + padH + 1.5f * scale, topLeft.y + h / 2f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(topLeft.x + padH + dotSpace, topLeft.y + padV)
    )
}

internal fun containsNormalized(poly: List<Offset>, pt: Offset): Boolean {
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

internal fun isInsideCanvas(pt: Offset, size: Size, margin: Float = 30f): Boolean {
    return pt.x in -margin..(size.width + margin) && pt.y in -margin..(size.height + margin)
}

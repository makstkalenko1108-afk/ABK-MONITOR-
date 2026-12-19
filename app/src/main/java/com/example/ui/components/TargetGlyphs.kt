package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.IconSetVariant
import com.example.data.model.ThreatType
import com.example.ui.theme.CbAviation
import com.example.ui.theme.CbBallistic
import com.example.ui.theme.CbCab
import com.example.ui.theme.CbCruiseMissile
import com.example.ui.theme.CbRecon
import com.example.ui.theme.CbUav
import com.example.ui.theme.CbUnknown
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAviationPurple
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatCabBlue
import com.example.ui.theme.ThreatMissileOrange
import com.example.ui.theme.ThreatReconTeal
import com.example.ui.theme.ThreatUavAmber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val TargetBlackFill = Color(0xFF0B0E14)

/**
 * Only cruise missiles, ballistic missiles, and glide bombs (KAB) keep their original color
 * in the default black icon set. All other target types render in crisp black with light casing.
 */
fun shouldKeepOriginalThreatColor(type: ThreatType): Boolean {
    return type == ThreatType.BALLISTIC ||
        type == ThreatType.CRUISE_MISSILE ||
        type == ThreatType.CAB_GLIDE_BOMB
}

/**
 * Resolves the canonical threat accent color for trails, reticles, rings, and legend badges.
 * Uses original colors for BALLISTIC, CRUISE_MISSILE, and CAB_GLIDE_BOMB.
 */
fun resolveThreatColor(type: ThreatType, colorblindMode: Boolean): Color {
    return if (colorblindMode) {
        when (type) {
            ThreatType.BALLISTIC -> CbBallistic
            ThreatType.CRUISE_MISSILE -> CbCruiseMissile
            ThreatType.AVIATION, ThreatType.HELICOPTER -> CbAviation
            ThreatType.CAB_GLIDE_BOMB -> CbCab
            ThreatType.REACTIVE_UAV, ThreatType.UAV -> CbUav
            ThreatType.RECON_DRONE -> CbRecon
            else -> CbUnknown
        }
    } else {
        when (type) {
            ThreatType.BALLISTIC -> ThreatBallisticRed
            ThreatType.CRUISE_MISSILE -> ThreatMissileOrange
            ThreatType.AVIATION, ThreatType.HELICOPTER -> ThreatAviationPurple
            ThreatType.CAB_GLIDE_BOMB -> ThreatCabBlue
            ThreatType.REACTIVE_UAV, ThreatType.UAV -> ThreatUavAmber
            ThreatType.RECON_DRONE -> ThreatReconTeal
            else -> TextSecondary
        }
    }
}

/**
 * Resolves the actual silhouette fill color according to the active [iconSetVariant].
 * In [IconSetVariant.CLASSIC_BLACK], ONLY missiles, ballistics, and KABs keep their color;
 * every other threat renders in deep black for instant silhouette recognition.
 */
fun resolveIconFillColor(
    type: ThreatType,
    colorblindMode: Boolean,
    iconSetVariant: IconSetVariant
): Color {
    val accent = resolveThreatColor(type, colorblindMode)
    return when (iconSetVariant) {
        IconSetVariant.CLASSIC_BLACK -> if (shouldKeepOriginalThreatColor(type)) accent else TargetBlackFill
        IconSetVariant.HIGH_CONTRAST_OUTLINE -> if (shouldKeepOriginalThreatColor(type)) accent else Color(0xFF141821)
        IconSetVariant.TACTICAL_FILLED -> accent
    }
}

/**
 * Computes zoom-adaptive target icon scale factor:
 * - At far country zoom (z ~ 1.0), icons stay bold and clearly readable.
 * - At street/building zoom (z >= 20), icons stay compact so they don't bury street details.
 * Always bounded within safe min/max limits multiplied by the user's icon-size preference.
 */
fun computeAdaptiveTargetScale(cameraZoom: Float, userScale: Float): Float {
    val safeUser = userScale.coerceIn(0.75f, 1.80f)
    val zoomFactor = when {
        cameraZoom <= 1.2f -> 1.18f
        cameraZoom <= 3.5f -> 1.18f - ((cameraZoom - 1.2f) / 2.3f) * 0.14f
        cameraZoom <= 14f -> 1.04f - ((cameraZoom - 3.5f) / 10.5f) * 0.16f
        else -> 0.88f
    }
    return (zoomFactor * safeUser).coerceIn(0.72f, 2.05f)
}

/**
 * Draws a directional uncertainty cone ahead of a moving target.
 * Widens subtly with target age and extends proportionally to speed.
 */
fun DrawScope.drawUncertaintyCone(
    origin: Offset,
    headingDeg: Float,
    color: Color,
    speedKmh: Int,
    ageMinutes: Float,
    cameraZoom: Float,
    scale: Float,
    alpha: Float
) {
    if (speedKmh <= 0 || alpha <= 0.08f) return
    val baseLen = when {
        speedKmh >= 900 -> 112f
        speedKmh >= 500 -> 88f
        else -> 66f
    }
    val zoomMul = when {
        cameraZoom < 2f -> 0.90f
        cameraZoom < 12f -> 1.05f
        else -> 1.20f
    }
    val len = (baseLen * zoomMul * scale.coerceIn(0.8f, 1.35f)).coerceIn(38f, 165f)
    val halfSpreadDeg = (11f + ageMinutes.coerceIn(0f, 12f) * 1.4f).coerceIn(11f, 28f)
    val startAngle = headingDeg - 90f - halfSpreadDeg
    val sweepAngle = halfSpreadDeg * 2f

    val rad1 = Math.toRadians(startAngle.toDouble())
    val rad2 = Math.toRadians((startAngle + sweepAngle).toDouble())
    val p1 = Offset(origin.x + (cos(rad1) * len).toFloat(), origin.y + (sin(rad1) * len).toFloat())
    val p2 = Offset(origin.x + (cos(rad2) * len).toFloat(), origin.y + (sin(rad2) * len).toFloat())

    val conePath = Path().apply {
        moveTo(origin.x, origin.y)
        lineTo(p1.x, p1.y)
        arcTo(
            rect = androidx.compose.ui.geometry.Rect(
                left = origin.x - len,
                top = origin.y - len,
                right = origin.x + len,
                bottom = origin.y + len
            ),
            startAngleDegrees = startAngle,
            sweepAngleDegrees = sweepAngle,
            forceMoveTo = false
        )
        close()
    }

    drawPath(
        path = conePath,
        brush = Brush.radialGradient(
            colors = listOf(
                color.copy(alpha = 0.24f * alpha),
                color.copy(alpha = 0.08f * alpha),
                Color.Transparent
            ),
            center = origin,
            radius = len
        )
    )
    val edgeColor = color.copy(alpha = 0.28f * alpha)
    drawLine(edgeColor, origin, p1, strokeWidth = 1.0f)
    drawLine(edgeColor, origin, p2, strokeWidth = 1.0f)
}

/**
 * Draws the subtle freshness ring around a target icon (Idea #1).
 * A full bright arc = just confirmed; shorter/thinner/dimmer arc = aging data. No text.
 */
fun DrawScope.drawFreshnessRing(
    center: Offset,
    color: Color,
    radiusPx: Float,
    freshnessRatio: Float, // 1.0 = brand new, 0.0 = stale (>15 min)
    isLightMap: Boolean,
    isUnconfirmed: Boolean,
    dashedEffect: PathEffect
) {
    val clamped = freshnessRatio.coerceIn(0.08f, 1f)
    val trackColor = if (isLightMap) Color(0x280F172A) else Color(0x26FFFFFF)
    drawCircle(
        color = trackColor,
        radius = radiusPx,
        center = center,
        style = Stroke(width = 1.3f, pathEffect = if (isUnconfirmed) dashedEffect else null)
    )
    val arcWidth = 1.5f + clamped * 1.4f
    val arcAlpha = 0.28f + clamped * 0.62f
    drawArc(
        color = color.copy(alpha = arcAlpha),
        startAngle = -90f,
        sweepAngle = 360f * clamped,
        useCenter = false,
        topLeft = Offset(center.x - radiusPx, center.y - radiusPx),
        size = Size(radiusPx * 2f, radiusPx * 2f),
        style = Stroke(
            width = arcWidth,
            cap = StrokeCap.Round,
            pathEffect = if (isUnconfirmed) dashedEffect else null
        )
    )
}

/**
 * Draws a clean, high-contrast vector target silhouette with ZERO adjacent text.
 * Supports:
 * - Soft drop shadow + dark/light casing stroke for satellite, dark, and light basemaps
 * - Solid fill (confirmed) vs semi-transparent + dashed halo (estimated/unconfirmed)
 * - Colorblind distinct inner geometric marks
 * - Smooth heading rotation
 */
fun DrawScope.drawCleanTargetIcon(
    center: Offset,
    threatType: ThreatType,
    headingDeg: Float,
    color: Color,
    scale: Float,
    alpha: Float,
    isLightMap: Boolean,
    isSatelliteMap: Boolean,
    isUnconfirmed: Boolean,
    colorblindMode: Boolean,
    dashedStrokeEffect: PathEffect,
    iconSetVariant: IconSetVariant = IconSetVariant.CLASSIC_BLACK
) {
    val isColoredException = shouldKeepOriginalThreatColor(threatType)
    val isBlackIcon = iconSetVariant != IconSetVariant.TACTICAL_FILLED && !isColoredException
    val fillBaseColor = when {
        isBlackIcon && iconSetVariant == IconSetVariant.HIGH_CONTRAST_OUTLINE -> Color(0xFF141821)
        isBlackIcon -> TargetBlackFill
        else -> color
    }
    val casingColor = when {
        isBlackIcon && !isLightMap -> Color(0xFFF8FAFC)
        isBlackIcon && isLightMap -> Color(0xFFFFFFFF)
        isSatelliteMap -> Color(0xEB070C14)
        isLightMap -> Color(0xF5FFFFFF)
        else -> Color(0xE8060A12)
    }
    val shadowColor = Color(0x78000000)
    val fillAlpha = (if (isUnconfirmed) 0.58f else 1.0f) * alpha
    val effectiveFill = fillBaseColor.copy(alpha = fillAlpha)

    // Dashed outer halo specifically for estimated/unconfirmed positions
    if (isUnconfirmed) {
        drawCircle(
            color = (if (isBlackIcon && !isLightMap) Color(0xFFE2E8F0) else color).copy(alpha = 0.68f * alpha),
            radius = 20.5f * scale.coerceAtMost(1.35f),
            center = center,
            style = Stroke(width = 1.6f, pathEffect = dashedStrokeEffect)
        )
    }

    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = headingDeg, pivot = Offset.Zero)
        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
    }) {
        val bodyPath = buildThreatSilhouettePath(threatType)

        // 1. Soft drop shadow offset downward for crisp figure-ground pop on light & dark borders
        withTransform({ translate(left = 0f, top = 2.0f) }) {
            drawPath(
                path = bodyPath,
                color = shadowColor.copy(alpha = 0.44f * alpha),
                style = Stroke(width = 5.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(path = bodyPath, color = shadowColor.copy(alpha = 0.34f * alpha))
        }

        // 2. High-contrast casing outline (white halo around black targets on dark map!)
        drawPath(
            path = bodyPath,
            color = casingColor.copy(alpha = if (isBlackIcon) 0.96f * alpha else 0.94f * alpha),
            style = Stroke(
                width = if (iconSetVariant == IconSetVariant.HIGH_CONTRAST_OUTLINE && isBlackIcon) 4.4f else 3.6f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // 3. Main silhouette fill (solid for confirmed, semi-transparent for estimated)
        drawPath(path = bodyPath, color = effectiveFill)

        // 4. Crisp inner highlight / border
        drawPath(
            path = bodyPath,
            color = when {
                isBlackIcon -> Color.White.copy(alpha = 0.55f * alpha)
                isLightMap && !isSatelliteMap -> casingColor.copy(alpha = 0.85f * alpha)
                else -> Color.White.copy(alpha = 0.42f * alpha)
            },
            style = Stroke(width = 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // 5. Distinct inner mark for immediate shape/colorblind recognition
        val innerContrast = if (isBlackIcon) Color(0xF0FFFFFF) else if (isLightMap && !isSatelliteMap) Color(0xD80B1220) else Color(0xE0050911)
        when (threatType) {
            ThreatType.UAV -> {
                // Center fuselage spine (delta piston Shahed)
                drawLine(innerContrast, Offset(0f, -6.5f), Offset(0f, 5.2f), strokeWidth = 1.6f, cap = StrokeCap.Round)
                if (colorblindMode) {
                    drawCircle(Color.White.copy(alpha = 0.92f * alpha), radius = 1.9f, center = Offset(0f, 1.5f))
                }
            }
            ThreatType.REACTIVE_UAV -> {
                // Jet intake / nozzle flare mark so reactive UAV is unmistakable from piston Shahed
                drawLine(innerContrast, Offset(0f, -9.5f), Offset(0f, 7.2f), strokeWidth = 1.4f, cap = StrokeCap.Round)
                drawCircle(Color.White.copy(alpha = 0.96f * alpha), radius = 1.8f, center = Offset(0f, 9.8f))
                drawLine(Color.White.copy(alpha = 0.86f * alpha), Offset(-2.6f, 10.6f), Offset(-1.2f, 13.8f), strokeWidth = 1.3f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.86f * alpha), Offset(2.6f, 10.6f), Offset(1.2f, 13.8f), strokeWidth = 1.3f, cap = StrokeCap.Round)
            }
            ThreatType.HELICOPTER -> {
                // Crossed main rotor blades + tail rotor tick
                drawLine(innerContrast, Offset(-9.5f, -3.5f), Offset(9.5f, 3.5f), strokeWidth = 1.5f, cap = StrokeCap.Round)
                drawLine(innerContrast, Offset(-9.5f, 3.5f), Offset(9.5f, -3.5f), strokeWidth = 1.5f, cap = StrokeCap.Round)
                drawCircle(Color.White.copy(alpha = 0.95f * alpha), radius = 1.7f, center = Offset(0f, 0f))
            }
            ThreatType.RECON_DRONE -> {
                drawCircle(Color.White.copy(alpha = 0.92f * alpha), radius = 2.0f, center = Offset(0f, -1.5f))
            }
            ThreatType.CRUISE_MISSILE -> {
                drawLine(Color.White.copy(alpha = 0.85f * alpha), Offset(0f, -8.5f), Offset(0f, 7.5f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                if (colorblindMode) {
                    drawLine(innerContrast, Offset(-3.5f, 1.2f), Offset(3.5f, 1.2f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                }
            }
            ThreatType.BALLISTIC -> {
                // Bright warhead band
                drawLine(Color.White.copy(alpha = 0.95f * alpha), Offset(-2.6f, -5.0f), Offset(2.6f, -5.0f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                if (colorblindMode) {
                    drawLine(Color.White.copy(alpha = 0.95f * alpha), Offset(-3.0f, 0.5f), Offset(3.0f, 0.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                }
            }
            ThreatType.AVIATION -> {
                // Cockpit canopy mark
                drawLine(Color.White.copy(alpha = 0.90f * alpha), Offset(0f, -7.0f), Offset(0f, -2.5f), strokeWidth = 2.0f, cap = StrokeCap.Round)
            }
            ThreatType.CAB_GLIDE_BOMB -> {
                // Inner diamond / dot
                drawCircle(innerContrast, radius = 2.2f, center = Offset(0f, 0f))
                if (colorblindMode) {
                    drawCircle(Color.White.copy(alpha = 0.92f * alpha), radius = 1.1f, center = Offset(0f, 0f))
                }
            }
            else -> {
                drawCircle(Color.White.copy(alpha = 0.92f * alpha), radius = 2.6f, center = Offset.Zero)
            }
        }
    }
}

private fun buildThreatSilhouettePath(threatType: ThreatType): Path {
    return when (threatType) {
        ThreatType.REACTIVE_UAV -> Path().apply {
            // Sharp swept reactive dart with narrow fuselage & jet nozzle tail (unmistakable vs Shahed)
            moveTo(0f, -15.8f)
            lineTo(2.4f, -7.0f)
            lineTo(10.8f, 5.2f)
            lineTo(9.4f, 8.2f)
            lineTo(3.2f, 4.4f)
            lineTo(2.8f, 11.4f)
            lineTo(0f, 9.2f)
            lineTo(-2.8f, 11.4f)
            lineTo(-3.2f, 4.4f)
            lineTo(-9.4f, 8.2f)
            lineTo(-10.8f, 5.2f)
            lineTo(-2.4f, -7.0f)
            close()
        }
        ThreatType.UAV -> Path().apply {
            // Iconic piston Shahed / broad delta wing silhouette
            moveTo(0f, -13.0f)
            lineTo(12.2f, 8.8f)
            lineTo(4.2f, 6.2f)
            lineTo(1.8f, 10.2f)
            lineTo(0f, 8.4f)
            lineTo(-1.8f, 10.2f)
            lineTo(-4.2f, 6.2f)
            lineTo(-12.2f, 8.8f)
            close()
        }
        ThreatType.HELICOPTER -> Path().apply {
            // Compact helicopter fuselage + tail boom + tail stabilizer
            moveTo(0f, -10.8f)
            lineTo(4.2f, -6.2f)
            lineTo(4.8f, 0.2f)
            lineTo(2.0f, 3.8f)
            lineTo(1.6f, 11.0f)
            lineTo(4.6f, 12.6f)
            lineTo(4.2f, 14.0f)
            lineTo(-4.2f, 14.0f)
            lineTo(-4.6f, 12.6f)
            lineTo(-1.6f, 11.0f)
            lineTo(-2.0f, 3.8f)
            lineTo(-4.8f, 0.2f)
            lineTo(-4.2f, -6.2f)
            close()
        }
        ThreatType.RECON_DRONE -> Path().apply {
            // Slender high-aspect swept wing recon glider
            moveTo(0f, -11.5f)
            lineTo(2.0f, -2.8f)
            lineTo(13.8f, 1.0f)
            lineTo(13.0f, 3.6f)
            lineTo(2.2f, 2.2f)
            lineTo(1.6f, 8.4f)
            lineTo(5.0f, 10.6f)
            lineTo(0f, 9.6f)
            lineTo(-5.0f, 10.6f)
            lineTo(-1.6f, 8.4f)
            lineTo(-2.2f, 2.2f)
            lineTo(-13.0f, 3.6f)
            lineTo(-13.8f, 1.0f)
            lineTo(-2.0f, -2.8f)
            close()
        }
        ThreatType.CRUISE_MISSILE -> Path().apply {
            // Sleek winged cruise missile
            moveTo(0f, -14.8f)
            lineTo(2.6f, -9.2f)
            lineTo(2.6f, -2.0f)
            lineTo(12.2f, 3.0f)
            lineTo(11.6f, 5.4f)
            lineTo(2.6f, 3.4f)
            lineTo(2.2f, 9.8f)
            lineTo(5.6f, 12.6f)
            lineTo(4.2f, 13.8f)
            lineTo(0f, 12.0f)
            lineTo(-4.2f, 13.8f)
            lineTo(-5.6f, 12.6f)
            lineTo(-2.2f, 9.8f)
            lineTo(-2.6f, 3.4f)
            lineTo(-11.6f, 5.4f)
            lineTo(-12.2f, 3.0f)
            lineTo(-2.6f, -2.0f)
            lineTo(-2.6f, -9.2f)
            close()
        }
        ThreatType.BALLISTIC -> Path().apply {
            // Sharp vertical ballistic rocket + double stabilizer fins
            moveTo(0f, -16.0f)
            lineTo(4.2f, -6.5f)
            lineTo(3.8f, 5.8f)
            lineTo(8.8f, 11.4f)
            lineTo(6.2f, 13.2f)
            lineTo(2.2f, 10.6f)
            lineTo(0f, 14.2f)
            lineTo(-2.2f, 10.6f)
            lineTo(-6.2f, 13.2f)
            lineTo(-8.8f, 11.4f)
            lineTo(-3.8f, 5.8f)
            lineTo(-4.2f, -6.5f)
            close()
        }
        ThreatType.AVIATION -> Path().apply {
            // Fighter jet silhouette
            moveTo(0f, -14.2f)
            lineTo(2.4f, -6.2f)
            lineTo(13.2f, 3.4f)
            lineTo(12.2f, 6.2f)
            lineTo(3.2f, 4.0f)
            lineTo(2.8f, 8.8f)
            lineTo(7.0f, 11.6f)
            lineTo(6.0f, 13.4f)
            lineTo(0f, 11.2f)
            lineTo(-6.0f, 13.4f)
            lineTo(-7.0f, 11.6f)
            lineTo(-2.8f, 8.8f)
            lineTo(-3.2f, 4.0f)
            lineTo(-12.2f, 6.2f)
            lineTo(-13.2f, 3.4f)
            lineTo(-2.4f, -6.2f)
            close()
        }
        ThreatType.CAB_GLIDE_BOMB -> Path().apply {
            // Compact diamond glide bomb with stubby wing kit
            moveTo(0f, -12.6f)
            lineTo(4.6f, -3.5f)
            lineTo(11.0f, 1.0f)
            lineTo(4.6f, 4.2f)
            lineTo(0f, 11.8f)
            lineTo(-4.6f, 4.2f)
            lineTo(-11.0f, 1.0f)
            lineTo(-4.6f, -3.5f)
            close()
        }
        else -> Path().apply {
            // Crisp hexagonal unknown-target marker
            val r = 10.6f
            for (i in 0 until 6) {
                val angle = Math.toRadians((i * 60 - 90).toDouble())
                val x = (cos(angle) * r).toFloat()
                val y = (sin(angle) * r).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
}

/**
 * Pure numeric-only group badge placed tightly on the target icon (ZERO words, only digits).
 */
fun DrawScope.drawNumericGroupBadge(
    center: Offset,
    layout: TextLayoutResult,
    accentColor: Color,
    isLightMap: Boolean,
    scale: Float
) {
    val tw = layout.size.width.toFloat()
    val th = layout.size.height.toFloat()
    val padX = 5.5f * scale.coerceIn(0.85f, 1.2f)
    val padY = 2.0f * scale.coerceIn(0.85f, 1.2f)
    val badgeW = maxOf(tw + padX * 2f, th + padY * 2f)
    val badgeH = th + padY * 2f
    val topLeft = Offset(center.x - badgeW / 2f, center.y - badgeH / 2f)
    val bg = if (isLightMap) Color(0xF50F172A) else Color(0xF50B111B)
    val border = accentColor.copy(alpha = 0.92f)
    drawRoundRect(
        color = Color(0x55000000),
        topLeft = topLeft + Offset(0f, 1.5f),
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(badgeH / 2f, badgeH / 2f)
    )
    drawRoundRect(
        color = bg,
        topLeft = topLeft,
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(badgeH / 2f, badgeH / 2f)
    )
    drawRoundRect(
        color = border,
        topLeft = topLeft,
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(badgeH / 2f, badgeH / 2f),
        style = Stroke(width = 1.4f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(center.x - tw / 2f, center.y - th / 2f)
    )
}

/**
 * Draws the user's live GPS location dot (Idea #4) with subtle accuracy pulse.
 */
fun DrawScope.drawMyLocationDot(
    center: Offset,
    pulse: Float
) {
    val gpsBlue = Color(0xFF3B82F6)
    val ringRadius = 12f + pulse * 14f
    val ringAlpha = (1f - pulse).coerceIn(0f, 1f) * 0.42f
    drawCircle(
        color = gpsBlue.copy(alpha = ringAlpha),
        radius = ringRadius,
        center = center
    )
    drawCircle(
        color = gpsBlue.copy(alpha = 0.16f),
        radius = 16f,
        center = center
    )
    drawCircle(
        color = Color.White,
        radius = 7.5f,
        center = center
    )
    drawCircle(
        color = gpsBlue,
        radius = 5.4f,
        center = center
    )
}

/**
 * Reusable vector glyph Composable shared by the Icon Legend sheet and Operator Panel picker.
 */
@Composable
fun TargetLegendGlyph(
    threatType: ThreatType,
    colorblindMode: Boolean = false,
    isLightSurface: Boolean = false,
    isUnconfirmed: Boolean = false,
    headingDeg: Float = 0f,
    glyphSize: Dp = 32.dp,
    iconSetVariant: IconSetVariant = IconSetVariant.CLASSIC_BLACK,
    modifier: Modifier = Modifier
) {
    val color = resolveThreatColor(threatType, colorblindMode)
    val dashed = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
    Canvas(modifier = modifier.size(glyphSize)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val scale = (minOf(size.width, size.height) / 40f).coerceIn(0.6f, 1.8f)
        drawCleanTargetIcon(
            center = Offset(cx, cy),
            threatType = threatType,
            headingDeg = headingDeg,
            color = color,
            scale = scale,
            alpha = 1f,
            isLightMap = isLightSurface,
            isSatelliteMap = false,
            isUnconfirmed = isUnconfirmed,
            colorblindMode = colorblindMode,
            dashedStrokeEffect = dashed,
            iconSetVariant = iconSetVariant
        )
    }
}

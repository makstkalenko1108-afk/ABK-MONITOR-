package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.geo.LatLon
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private data class SnowFlake(
    val startX: Float,
    val startY: Float,
    val speedY: Float,
    val driftAmp: Float,
    val driftFreq: Float,
    val phase: Float,
    val radiusDp: Float,
    val alpha: Float,
    val isIceCrystal: Boolean
)

/**
 * Lightweight original snowfall overlay — soft tiny falling dots and simple 4-line ice crystals.
 * Zero shader allocations, zero complex geometry, ultra-smooth on all phones and emulators.
 */
@Composable
fun NewYearSnowfallOverlay(
    enabled: Boolean,
    isLightTheme: Boolean,
    economyModeEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled || economyModeEnabled) return

    val flakes = remember {
        val rng = Random(2027)
        List(44) { idx ->
            SnowFlake(
                startX = rng.nextFloat(),
                startY = rng.nextFloat(),
                speedY = 0.045f + rng.nextFloat() * 0.095f,
                driftAmp = 0.008f + rng.nextFloat() * 0.020f,
                driftFreq = 0.6f + rng.nextFloat() * 1.4f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radiusDp = 1.4f + rng.nextFloat() * 2.4f,
                alpha = if (idx % 5 == 0) 0.58f else 0.24f + rng.nextFloat() * 0.30f,
                isIceCrystal = idx % 7 == 0
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "ny_snow")
    val timeSec by transition.animateFloat(
        initialValue = 0f,
        targetValue = 60f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 60_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ny_snow_time"
    )

    val flakeTint = if (isLightTheme) Color(0xFF0284C7) else Color(0xFFE0F2FE)
    val goldTint = if (isLightTheme) Color(0xFFD97706) else Color(0xFFFDE68A)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        for (i in flakes.indices) {
            val f = flakes[i]
            val yFrac = (f.startY + timeSec * f.speedY) % 1f
            val xFrac = ((f.startX + sin(timeSec * f.driftFreq + f.phase) * f.driftAmp) % 1f + 1f) % 1f
            val cx = xFrac * w
            val cy = yFrac * h
            val r = f.radiusDp.dp.toPx().coerceAtLeast(1.0f)
            val twinkle = 0.72f + 0.28f * sin(timeSec * 2.2f + f.phase)
            val color = if (f.isIceCrystal) {
                goldTint.copy(alpha = (f.alpha * twinkle * 0.78f).coerceIn(0f, 1f))
            } else {
                flakeTint.copy(alpha = (f.alpha * twinkle).coerceIn(0f, 1f))
            }

            if (f.isIceCrystal) {
                val arm = r * 1.7f
                drawLine(color, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = 1.2f, cap = StrokeCap.Round)
                drawLine(color, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = 1.2f, cap = StrokeCap.Round)
                val d = arm * 0.7f
                drawLine(color, Offset(cx - d, cy - d), Offset(cx + d, cy + d), strokeWidth = 0.9f, cap = StrokeCap.Round)
                drawLine(color, Offset(cx - d, cy + d), Offset(cx + d, cy - d), strokeWidth = 0.9f, cap = StrokeCap.Round)
            } else {
                drawCircle(color = color, radius = r, center = Offset(cx, cy))
            }
        }
    }
}

/**
 * Geographic endpoints of Kyiv's Dnipro bridges dressed in festive hanging garlands.
 */
internal data class KyivBridgeGarlandSpec(
    val name: String,
    val start: LatLon,
    val end: LatLon,
    val catenarySwags: Int = 4
)

internal val KYIV_BRIDGES_FOR_GARLANDS: List<KyivBridgeGarlandSpec> = listOf(
    KyivBridgeGarlandSpec("Північний міст", LatLon(50.4906, 30.5347), LatLon(50.4907, 30.5562), 5),
    KyivBridgeGarlandSpec("Подільсько-Воскресенський міст", LatLon(50.4716, 30.5205), LatLon(50.4773, 30.5485), 5),
    KyivBridgeGarlandSpec("Пішохідний міст", LatLon(50.4570, 30.5290), LatLon(50.4577, 30.5364), 3),
    KyivBridgeGarlandSpec("Міст Метро", LatLon(50.4430, 30.5623), LatLon(50.4455, 30.5762), 4),
    KyivBridgeGarlandSpec("Міст Патона", LatLon(50.4272, 30.5724), LatLon(50.4282, 30.5916), 5),
    KyivBridgeGarlandSpec("Дарницький міст", LatLon(50.4158, 30.5740), LatLon(50.4170, 30.5944), 5),
    KyivBridgeGarlandSpec("Південний міст", LatLon(50.3946, 30.5877), LatLon(50.3972, 30.6104), 5)
)

private val GARLAND_BULB_PALETTE = listOf(
    Color(0xFFFCD34D), // warm gold
    Color(0xFF38BDF8), // frost cyan
    Color(0xFFFB7185), // festive ruby
    Color(0xFF34D399)  // pine emerald
)

/**
 * Draws twinkling hanging New Year garlands draped in catenary arcs along Kyiv's Dnipro bridges.
 * Accepts a caller-owned [reusablePath] to guarantee zero per-frame Path allocations.
 */
fun DrawScope.drawKyivBridgeGarlands(
    screenOf: (LatLon) -> Offset,
    zoom: Float,
    animPhase: Float,
    isLightTheme: Boolean,
    economyModeEnabled: Boolean,
    reusablePath: Path
) {
    val phaseRad = if (economyModeEnabled) 0.5f else animPhase * (2f * PI.toFloat())
    val wireColor = if (isLightTheme) Color(0x880F172A) else Color(0x88CBD5E1)
    val glowMult = if (isLightTheme) 0.72f else 1.0f
    val wireWidth = (1.1f + (zoom * 0.14f)).coerceIn(1.0f, 2.2f)

    for (bridgeIdx in KYIV_BRIDGES_FOR_GARLANDS.indices) {
        val bridge = KYIV_BRIDGES_FOR_GARLANDS[bridgeIdx]
        val p1 = screenOf(bridge.start)
        val p2 = screenOf(bridge.end)
        if (maxOf(p1.x, p2.x) < -60f || minOf(p1.x, p2.x) > size.width + 60f ||
            maxOf(p1.y, p2.y) < -60f || minOf(p1.y, p2.y) > size.height + 60f
        ) continue

        val dx = p2.x - p1.x
        val dy = p2.y - p1.y
        val lenPx = hypot(dx, dy)
        if (lenPx < 4f) {
            val mid = Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f)
            val tw = 0.65f + 0.35f * sin(phaseRad + bridgeIdx * 1.1f)
            val c = GARLAND_BULB_PALETTE[bridgeIdx % GARLAND_BULB_PALETTE.size]
            drawCircle(c.copy(alpha = (0.30f * tw * glowMult).coerceIn(0f, 1f)), radius = 5.5f, center = mid)
            drawCircle(c.copy(alpha = (0.92f * tw).coerceIn(0f, 1f)), radius = 2.0f, center = mid)
            continue
        }

        val nx = -dy / lenPx
        val ny = dx / lenPx
        val sagSign = if (ny >= 0f) 1f else -1f
        val swags = bridge.catenarySwags
        val swagSpan = lenPx / swags.toFloat()
        val sagDepth = (swagSpan * 0.34f).coerceIn(2.5f, 16f)

        reusablePath.rewind()
        reusablePath.moveTo(p1.x, p1.y)
        for (s in 0 until swags) {
            val t0 = s / swags.toFloat()
            val t1 = (s + 1) / swags.toFloat()
            val tm = (t0 + t1) * 0.5f
            reusablePath.quadraticTo(
                p1.x + dx * tm + nx * sagSign * sagDepth * 1.45f,
                p1.y + dy * tm + ny * sagSign * sagDepth * 1.45f,
                p1.x + dx * t1,
                p1.y + dy * t1
            )
        }
        drawPath(path = reusablePath, color = wireColor, style = Stroke(width = wireWidth))

        val bulbsPerSwag = when {
            lenPx > 140f -> 4
            lenPx > 70f -> 3
            lenPx > 28f -> 2
            else -> 1
        }
        val bulbCoreR = (1.9f + (zoom - 1.5f).coerceAtLeast(0f) * 0.42f).coerceIn(1.6f, 4.0f)
        val bulbGlowR = bulbCoreR * 3.0f
        val totalBulbs = swags * bulbsPerSwag

        for (b in 0..totalBulbs) {
            val s = (b / bulbsPerSwag).coerceAtMost(swags - 1)
            val localU = if (b == totalBulbs) 1f else (b % bulbsPerSwag) / bulbsPerSwag.toFloat()
            val t = (s + localU) / swags.toFloat()
            val sagFactor = 4f * localU * (1f - localU)
            val bx = p1.x + dx * t + nx * sagSign * sagDepth * sagFactor
            val by = p1.y + dy * t + ny * sagSign * sagDepth * sagFactor
            val bulbColor = GARLAND_BULB_PALETTE[(b + bridgeIdx) % GARLAND_BULB_PALETTE.size]
            val wave = 0.58f + 0.42f * cos(phaseRad * 1.5f + b * 0.72f + bridgeIdx * 1.3f)

            drawCircle(
                color = bulbColor.copy(alpha = (0.34f * wave * glowMult).coerceIn(0f, 1f)),
                radius = bulbGlowR,
                center = Offset(bx, by)
            )
            drawCircle(
                color = bulbColor.copy(alpha = (0.80f + 0.20f * wave).coerceIn(0f, 1f)),
                radius = bulbCoreR,
                center = Offset(bx, by)
            )
        }
    }
}

/**
 * Scenic closed geographic loop across Ukraine for Santa Claus & his reindeer team.
 * Smooth Catmull-Rom interpolation keeps turns sweeping and natural without sharp kinks.
 */
internal val SANTA_FLIGHT_WAYPOINTS: List<LatLon> = listOf(
    LatLon(50.4501, 30.5234), // Kyiv
    LatLon(50.2547, 28.6587), // Zhytomyr
    LatLon(49.8397, 24.0297), // Lviv
    LatLon(48.2921, 25.9358), // Chernivtsi
    LatLon(49.2331, 28.4682), // Vinnytsia
    LatLon(46.4825, 30.7233), // Odesa
    LatLon(46.9750, 31.9946), // Mykolaiv
    LatLon(48.4647, 35.0462), // Dnipro
    LatLon(49.9935, 36.2304), // Kharkiv
    LatLon(49.5883, 34.5514), // Poltava
    LatLon(50.9077, 34.7981), // Sumy
    LatLon(51.4982, 31.2893)  // Chernihiv
)

/**
 * Smoothly interpolates Santa's geographic position along [SANTA_FLIGHT_WAYPOINTS]
 * for normalized progress in `[0f, 1f)` using a closed Catmull-Rom spline.
 */
internal fun sampleSantaPosition(progress: Float): LatLon {
    val pts = SANTA_FLIGHT_WAYPOINTS
    val n = pts.size
    val wrapped = ((progress % 1f) + 1f) % 1f
    val scaled = wrapped * n.toFloat()
    val idx = scaled.toInt() % n
    val t = scaled - scaled.toInt()

    val p0 = pts[(idx - 1 + n) % n]
    val p1 = pts[idx]
    val p2 = pts[(idx + 1) % n]
    val p3 = pts[(idx + 2) % n]

    val t2 = t * t
    val t3 = t2 * t

    val lat = 0.5 * (
        (2.0 * p1.lat) +
            (-p0.lat + p2.lat) * t +
            (2.0 * p0.lat - 5.0 * p1.lat + 4.0 * p2.lat - p3.lat) * t2 +
            (-p0.lat + 3.0 * p1.lat - 3.0 * p2.lat + p3.lat) * t3
        )
    val lon = 0.5 * (
        (2.0 * p1.lon) +
            (-p0.lon + p2.lon) * t +
            (2.0 * p0.lon - 5.0 * p1.lon + 4.0 * p2.lon - p3.lon) * t2 +
            (-p0.lon + 3.0 * p1.lon - 3.0 * p2.lon + p3.lon) * t3
        )
    return LatLon(lat = lat, lon = lon)
}

private val SANTA_RED = Color(0xFFDC2626)
private val SANTA_DARK_RED = Color(0xFF991B1B)
private val SANTA_GOLD = Color(0xFFFCD34D)
private val SANTA_GOLD_WARM = Color(0xFFF59E0B)
private val SANTA_FUR = Color(0xFFF8FAFC)
private val REINDEER_FUR = Color(0xFF92400E)
private val REINDEER_BELLY = Color(0xFFD97706)
private val REINDEER_ANTLER = Color(0xFF78350F)
private val RUDOLPH_NOSE = Color(0xFFEF4444)

/**
 * Draws Santa Claus in his festive sleigh pulled by 3 galloping reindeer (led by Rudolph)
 * with a sparkling golden stardust trail over Ukraine.
 * Uses [reusablePath] to ensure zero per-frame Path or shader allocations.
 */
fun DrawScope.drawSantaSleighOnMap(
    screenOf: (LatLon) -> Offset,
    flightProgress: Float,
    zoom: Float,
    isLightTheme: Boolean,
    reusablePath: Path
) {
    val headGeo = sampleSantaPosition(flightProgress)
    val aheadGeo = sampleSantaPosition(flightProgress + 0.004f)
    val headPos = screenOf(headGeo)
    val aheadPos = screenOf(aheadGeo)

    // Cull cleanly if Santa is well outside the viewport
    val cullMargin = 160f * density
    if (headPos.x < -cullMargin || headPos.x > size.width + cullMargin ||
        headPos.y < -cullMargin || headPos.y > size.height + cullMargin
    ) {
        return
    }

    val dx = aheadPos.x - headPos.x
    val dy = aheadPos.y - headPos.y
    val headingRad = if (dx * dx + dy * dy > 0.0001f) atan2(dy, dx) else 0f
    val headingDeg = headingRad * (180f / PI.toFloat())
    val facingLeft = cos(headingRad) < 0f

    val px = density
    val s = (0.72f + (zoom - 1.0f) * 0.20f).coerceIn(0.68f, 1.35f) * px
    val twoPi = 2f * PI.toFloat()
    val bobOffset = sin(flightProgress * 54f * twoPi) * 2.2f * s
    val gallopPhase = flightProgress * 68f * twoPi

    // 1. Delicate sparkling stardust trail behind the sleigh
    val trailCount = 10
    val trailStep = 0.0042f
    for (i in 1..trailCount) {
        val frac = i / trailCount.toFloat()
        val tp = screenOf(sampleSantaPosition(flightProgress - i * trailStep))
        if (tp.x < -40f || tp.x > size.width + 40f || tp.y < -40f || tp.y > size.height + 40f) continue
        val jitterY = sin(gallopPhase * 0.35f + i * 1.4f) * (2.5f + frac * 4.5f) * s
        val alpha = ((1f - frac) * if (isLightTheme) 0.72f else 0.85f).coerceIn(0f, 1f)
        val dotR = ((1f - frac * 0.65f) * 2.3f * s).coerceAtLeast(1.0f)
        val sparkColor = if (i % 3 == 0) Color(0xFF7DD3FC) else SANTA_GOLD
        drawCircle(
            color = sparkColor.copy(alpha = alpha * 0.42f),
            radius = dotR * 2.1f,
            center = Offset(tp.x, tp.y + jitterY)
        )
        drawCircle(
            color = sparkColor.copy(alpha = alpha),
            radius = dotR,
            center = Offset(tp.x, tp.y + jitterY)
        )
    }

    // 2. Soft halo behind the sleigh for instant readability against busy radar layers
    drawCircle(
        color = SANTA_GOLD.copy(alpha = if (isLightTheme) 0.14f else 0.18f),
        radius = 22f * s,
        center = Offset(headPos.x, headPos.y + bobOffset)
    )

    // 3. Sleigh, Santa, golden reins, and 3 galloping reindeer in local flight coordinates (+X = forward)
    withTransform({
        translate(left = headPos.x, top = headPos.y + bobOffset)
        rotate(degrees = headingDeg, pivot = Offset.Zero)
        if (facingLeft) {
            scale(scaleX = 1f, scaleY = -1f, pivot = Offset.Zero)
        }
    }) {
        val outlineColor = if (isLightTheme) Color(0x990F172A) else Color(0x88000000)

        // Golden reins connecting Santa to all 3 reindeer
        drawLine(
            color = SANTA_GOLD.copy(alpha = 0.90f),
            start = Offset(-9f * s, -3f * s),
            end = Offset(10f * s, -2.5f * s),
            strokeWidth = (1.1f * s).coerceAtLeast(1f)
        )
        drawLine(
            color = SANTA_GOLD.copy(alpha = 0.90f),
            start = Offset(10f * s, -2.5f * s),
            end = Offset(24f * s, -3.5f * s),
            strokeWidth = (1.0f * s).coerceAtLeast(0.9f)
        )
        drawLine(
            color = SANTA_GOLD.copy(alpha = 0.90f),
            start = Offset(24f * s, -3.5f * s),
            end = Offset(38f * s, -4.5f * s),
            strokeWidth = (1.0f * s).coerceAtLeast(0.9f)
        )

        // Sleigh curved golden runner
        reusablePath.rewind()
        reusablePath.moveTo(-26f * s, 5.5f * s)
        reusablePath.lineTo(-4f * s, 5.5f * s)
        reusablePath.quadraticTo(1.5f * s, 5.5f * s, 2.5f * s, 1.5f * s)
        reusablePath.quadraticTo(3.2f * s, -0.5f * s, 0.8f * s, -0.8f * s)
        drawPath(path = reusablePath, color = outlineColor, style = Stroke(width = (2.8f * s).coerceAtLeast(1.8f), cap = StrokeCap.Round))
        drawPath(path = reusablePath, color = SANTA_GOLD, style = Stroke(width = (1.7f * s).coerceAtLeast(1.2f), cap = StrokeCap.Round))
        // Runner struts
        drawLine(SANTA_GOLD, Offset(-21f * s, 2.5f * s), Offset(-21f * s, 5.5f * s), strokeWidth = (1.2f * s).coerceAtLeast(1f))
        drawLine(SANTA_GOLD, Offset(-9f * s, 2.5f * s), Offset(-9f * s, 5.5f * s), strokeWidth = (1.2f * s).coerceAtLeast(1f))

        // Gift sack behind Santa
        drawCircle(color = Color(0xFF15803D), radius = 4.6f * s, center = Offset(-20f * s, -3.5f * s))
        drawCircle(color = SANTA_GOLD_WARM, radius = 2.0f * s, center = Offset(-18.5f * s, -6.2f * s))
        drawCircle(color = Color(0xFF38BDF8), radius = 1.7f * s, center = Offset(-21.8f * s, -5.8f * s))

        // Santa Claus torso, face, beard & hat
        drawCircle(color = SANTA_RED, radius = 4.0f * s, center = Offset(-12.5f * s, -4.0f * s))
        // Head
        drawCircle(color = Color(0xFFFED7AA), radius = 2.4f * s, center = Offset(-12.0f * s, -8.5f * s))
        // White beard
        drawCircle(color = SANTA_FUR, radius = 2.0f * s, center = Offset(-10.8f * s, -7.2f * s))
        // Pointed red hat + white trim + pom-pom
        reusablePath.rewind()
        reusablePath.moveTo(-14.6f * s, -9.6f * s)
        reusablePath.lineTo(-9.6f * s, -9.6f * s)
        reusablePath.lineTo(-15.5f * s, -13.2f * s)
        reusablePath.close()
        drawPath(path = reusablePath, color = SANTA_RED)
        drawLine(SANTA_FUR, Offset(-14.8f * s, -9.6f * s), Offset(-9.4f * s, -9.6f * s), strokeWidth = (1.5f * s).coerceAtLeast(1f), cap = StrokeCap.Round)
        drawCircle(color = SANTA_FUR, radius = 1.2f * s, center = Offset(-15.8f * s, -13.3f * s))

        // Sleigh main body
        reusablePath.rewind()
        reusablePath.moveTo(-25f * s, -5.5f * s)
        reusablePath.quadraticTo(-25.5f * s, 3.0f * s, -19f * s, 3.0f * s)
        reusablePath.lineTo(-5.5f * s, 3.0f * s)
        reusablePath.quadraticTo(-1.0f * s, 3.0f * s, -1.0f * s, -2.2f * s)
        reusablePath.lineTo(-7.5f * s, -1.6f * s)
        reusablePath.lineTo(-17.5f * s, -1.6f * s)
        reusablePath.close()
        drawPath(path = reusablePath, color = SANTA_RED)
        drawPath(path = reusablePath, color = SANTA_DARK_RED, style = Stroke(width = (1.1f * s).coerceAtLeast(0.9f)))
        // Gold trim along sleigh rim
        drawLine(
            color = SANTA_GOLD,
            start = Offset(-24.8f * s, -5.0f * s),
            end = Offset(-1.4f * s, -2.0f * s),
            strokeWidth = (1.2f * s).coerceAtLeast(1f),
            cap = StrokeCap.Round
        )

        // 3 galloping reindeer in formation (Rudolph leads at index 2)
        for (rIdx in 0..2) {
            val rx = (10f + rIdx * 14f) * s
            val rBob = sin(gallopPhase + rIdx * 1.1f) * 1.6f * s
            val ry = (-1.0f - rIdx * 0.45f) * s + rBob
            val stride = sin(gallopPhase + rIdx * 1.1f) * 3.0f * s
            val isRudolph = rIdx == 2

            // Back legs
            drawLine(
                color = REINDEER_FUR,
                start = Offset(rx - 3.6f * s, ry + 1.0f * s),
                end = Offset(rx - 6.2f * s - stride, ry + 5.6f * s),
                strokeWidth = (1.35f * s).coerceAtLeast(1f),
                cap = StrokeCap.Round
            )
            // Front legs
            drawLine(
                color = REINDEER_FUR,
                start = Offset(rx + 2.8f * s, ry + 1.0f * s),
                end = Offset(rx + 5.4f * s + stride, ry + 5.4f * s),
                strokeWidth = (1.35f * s).coerceAtLeast(1f),
                cap = StrokeCap.Round
            )
            // Body (sleek oval capsule)
            drawLine(
                color = outlineColor,
                start = Offset(rx - 4.0f * s, ry),
                end = Offset(rx + 3.2f * s, ry - 0.6f * s),
                strokeWidth = (4.8f * s).coerceAtLeast(3.0f),
                cap = StrokeCap.Round
            )
            drawLine(
                color = REINDEER_FUR,
                start = Offset(rx - 4.0f * s, ry),
                end = Offset(rx + 3.2f * s, ry - 0.6f * s),
                strokeWidth = (3.8f * s).coerceAtLeast(2.4f),
                cap = StrokeCap.Round
            )
            // Warm belly highlight
            drawLine(
                color = REINDEER_BELLY,
                start = Offset(rx - 2.6f * s, ry + 0.8f * s),
                end = Offset(rx + 2.0f * s, ry + 0.4f * s),
                strokeWidth = (1.3f * s).coerceAtLeast(0.8f),
                cap = StrokeCap.Round
            )
            // White fluffy tail
            drawCircle(color = SANTA_FUR, radius = 1.0f * s, center = Offset(rx - 5.2f * s, ry - 1.2f * s))
            // Neck & head
            drawLine(
                color = REINDEER_FUR,
                start = Offset(rx + 2.6f * s, ry - 0.6f * s),
                end = Offset(rx + 5.6f * s, ry - 4.4f * s),
                strokeWidth = (2.4f * s).coerceAtLeast(1.6f),
                cap = StrokeCap.Round
            )
            drawCircle(color = REINDEER_FUR, radius = 1.85f * s, center = Offset(rx + 6.0f * s, ry - 4.6f * s))
            // Little antlers
            drawLine(
                color = REINDEER_ANTLER,
                start = Offset(rx + 5.2f * s, ry - 5.8f * s),
                end = Offset(rx + 3.4f * s, ry - 9.4f * s),
                strokeWidth = (1.1f * s).coerceAtLeast(0.8f),
                cap = StrokeCap.Round
            )
            drawLine(
                color = REINDEER_ANTLER,
                start = Offset(rx + 4.3f * s, ry - 7.5f * s),
                end = Offset(rx + 6.2f * s, ry - 9.0f * s),
                strokeWidth = (0.95f * s).coerceAtLeast(0.75f),
                cap = StrokeCap.Round
            )
            // Festive red collar bell
            drawCircle(color = SANTA_GOLD, radius = 0.9f * s, center = Offset(rx + 3.8f * s, ry - 1.8f * s))

            // Rudolph's glowing red nose!
            if (isRudolph) {
                val noseCenter = Offset(rx + 7.9f * s, ry - 4.4f * s)
                drawCircle(
                    color = RUDOLPH_NOSE.copy(alpha = 0.34f),
                    radius = 4.0f * s,
                    center = noseCenter
                )
                drawCircle(
                    color = RUDOLPH_NOSE,
                    radius = 1.35f * s,
                    center = noseCenter
                )
            }
        }
    }
}

/**
 * Sleek, aviation-console-compatible New Year micro-garland strip drawn along the HUD card edge.
 */
@Composable
fun NewYearGarlandStrip(
    enabled: Boolean,
    economyModeEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val pulseState = if (economyModeEnabled) 0.5f else rememberGarlandPulsePhase()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(5.dp)
            .padding(horizontal = 8.dp)
    ) {
        val count = (size.width / 22.dp.toPx()).toInt().coerceIn(8, 22)
        val step = size.width / count.toFloat()
        val wireY = size.height * 0.35f
        drawLine(
            color = Color(0x4494A3B8),
            start = Offset(0f, wireY),
            end = Offset(size.width, wireY),
            strokeWidth = 1.0f
        )
        val glowR = 4.6.dp.toPx()
        val coreR = 1.8.dp.toPx()
        val bulbY = size.height * 0.60f
        for (i in 0..count) {
            val x = (i * step + step * 0.5f).coerceIn(4f, size.width - 4f)
            val bulbColor = GARLAND_BULB_PALETTE[i % GARLAND_BULB_PALETTE.size]
            val wave = 0.55f + 0.45f * cos(pulseState + i * 0.85f)
            drawCircle(
                color = bulbColor.copy(alpha = (0.26f * wave).coerceIn(0f, 1f)),
                radius = glowR,
                center = Offset(x, bulbY)
            )
            drawCircle(
                color = bulbColor.copy(alpha = (0.70f + 0.30f * wave).coerceIn(0f, 1f)),
                radius = coreR,
                center = Offset(x, bulbY)
            )
        }
    }
}

/**
 * Compact festive New Year countdown / greeting badge.
 * Stays visible even when radar map buttons are collapsed into the left curtain!
 */
@Composable
fun NewYearCountdownPill(
    enabled: Boolean,
    isLightTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val label = remember(nowMs / 10_000L) { formatNewYearBadgeLabel(nowMs) }
    val gold = Color(0xFFFCD34D)
    val ice = Color(0xFF7DD3FC)
    val bg = if (isLightTheme) Color(0xF50F172A) else Color(0xD90F172A)

    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.95.dp, gold.copy(alpha = 0.72f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("new_year_badge_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AcUnit,
                contentDescription = "До 2027",
                tint = ice,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                ),
                fontWeight = FontWeight.Bold,
                color = gold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Clean, lightweight "До 2027" menu showing live second-by-second countdown before 00:00.
 * The full 2026->2027 celebration animation does NOT play before 00:00.
 */
@Composable
fun NewYearCountdownMenuDialog(
    newYearThemeEnabled: Boolean,
    onToggleNewYearTheme: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val midnight = remember { newYear2027MidnightMillis() }
    val diffMs = (midnight - nowMs).coerceAtLeast(0L)
    val totalSec = diffMs / 1_000L
    val days = totalSec / 86_400L
    val hours = (totalSec % 86_400L) / 3_600L
    val mins = (totalSec % 3_600L) / 60L
    val secs = totalSec % 60L
    val reached = diffMs == 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xF50F172A),
        titleContentColor = Color(0xFFFCD34D),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AcUnit,
                    contentDescription = null,
                    tint = Color(0xFF7DD3FC),
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (reached) "З Новим 2027!" else "До 2027",
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (reached) {
                    Text(
                        text = "Новий 2027 рік вже настав!",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Surface(
                        color = Color(0xFF1E293B),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0x66FCD34D)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (days > 0L) {
                                    String.format(Locale.US, "%dд  %02d:%02d:%02d", days, hours, mins, secs)
                                } else {
                                    String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
                                },
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFCD34D),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Святкова анімація 2027 запуститься рівно о 00:00",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                NewYearGarlandStrip(
                    enabled = true,
                    economyModeEnabled = false,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Сніг та гірлянди",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Switch(
                        checked = newYearThemeEnabled,
                        onCheckedChange = onToggleNewYearTheme
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFCD34D),
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("new_year_menu_close_button")
            ) {
                Text("Закрити", fontWeight = FontWeight.Bold)
            }
        }
    )
}

internal fun formatNewYearBadgeLabel(nowMillis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val month = cal.get(Calendar.MONTH)
    val year = cal.get(Calendar.YEAR)
    return if (month == Calendar.DECEMBER) {
        val nextYear = year + 1
        val target = Calendar.getInstance().apply {
            set(nextYear, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = (target.timeInMillis - nowMillis).coerceAtLeast(0L)
        val totalHours = diffMs / 3_600_000L
        val days = totalHours / 24L
        val hours = totalHours % 24L
        val mins = (diffMs / 60_000L) % 60L
        when {
            days > 0L -> "До $nextYear: ${days}д ${hours}г"
            totalHours > 0L -> "До $nextYear: ${hours}г ${mins}хв"
            else -> "До $nextYear: ${mins}хв!"
        }
    } else {
        "З Новим $year!"
    }
}

@Composable
private fun rememberGarlandPulsePhase(): Float {
    val transition = rememberInfiniteTransition(label = "ny_garland")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ny_garland_phase"
    )
    return phase
}

/**
 * Local midnight epoch millis for 2027-01-01 00:00:00.000.
 */
internal fun newYear2027MidnightMillis(): Long {
    return Calendar.getInstance().apply {
        set(2027, Calendar.JANUARY, 1, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

/**
 * Shows the 2027 midnight celebration STRICTLY at/after 2027-01-01 00:00:00 local time
 * and keeps it visible until the user explicitly taps Skip (persisted).
 * Never displays before 00:00!
 */
internal fun shouldShowNewYear2027Celebration(
    nowMillis: Long,
    dismissed: Boolean,
    midnightMillis: Long = newYear2027MidnightMillis()
): Boolean {
    if (dismissed) return false
    return nowMillis >= midnightMillis
}

enum class NewYear2027Scene(val label: String, val subtitle: String, val accent: Color) {
    FIREWORKS("Салют", "Святковий феєрверк над опівнічним небом", Color(0xFFFCD34D)),
    AURORA("Сяйво", "Північне сяйво та зорепад бажань", Color(0xFF34D399)),
    GOLDEN_CASCADE("Золото", "Золотий зорепад і святкові ліхтарики", Color(0xFFFBBF24)),
    SNOWSTORM("Хуртовина", "Зимова хуртовина та морозне сяйво", Color(0xFF7DD3FC))
}

private data class FireworkBurst(
    val centerX: Float,
    val centerY: Float,
    val startOffsetSec: Float,
    val periodSec: Float,
    val maxRadiusFraction: Float,
    val color: Color,
    val secondaryColor: Color,
    val sparkCount: Int,
    val seed: Int
)

private data class StarSpec(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val phase: Float,
    val twinkleSpeed: Float
)

private data class ConfettiSpec(
    val startX: Float,
    val startY: Float,
    val speedY: Float,
    val driftAmp: Float,
    val driftFreq: Float,
    val phase: Float,
    val spinSpeed: Float,
    val widthDp: Float,
    val heightDp: Float,
    val color: Color
)

private val AURORA_RIBBON_COLORS = listOf(
    Color(0x3634D399),
    Color(0x2E38BDF8),
    Color(0x26C084FC)
)

/**
 * Full-screen festive New Year 2027 celebration overlay with 4 distinct auto-cycling animations.
 * Tuned for low CPU/GPU overhead so it stays smooth on older phones and emulators.
 * Unlocked strictly at 2027-01-01 00:00:00 and stays until the user taps Skip.
 */
@Composable
fun NewYear2027CelebrationOverlay(
    visible: Boolean,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    var sceneIndex by remember { mutableIntStateOf(0) }
    val scenes = remember { NewYear2027Scene.entries }
    LaunchedEffect(sceneIndex) {
        delay(11_000L)
        sceneIndex = (sceneIndex + 1) % scenes.size
    }
    val activeScene = scenes[sceneIndex]

    val stars = remember {
        val rng = Random(202701)
        List(28) {
            StarSpec(
                x = rng.nextFloat(),
                y = rng.nextFloat() * 0.78f,
                radiusDp = 0.9f + rng.nextFloat() * 1.5f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                twinkleSpeed = 0.9f + rng.nextFloat() * 1.5f
            )
        }
    }

    val bursts = remember {
        listOf(
            FireworkBurst(0.24f, 0.25f, 0.0f, 4.4f, 0.21f, Color(0xFFFCD34D), Color(0xFFFEF08A), 14, 1),
            FireworkBurst(0.76f, 0.22f, 1.1f, 4.7f, 0.22f, Color(0xFF38BDF8), Color(0xFFE0F2FE), 14, 2),
            FireworkBurst(0.50f, 0.20f, 2.2f, 5.0f, 0.24f, Color(0xFFFB7185), Color(0xFFFCD34D), 14, 3),
            FireworkBurst(0.26f, 0.46f, 3.1f, 5.4f, 0.18f, Color(0xFF34D399), Color(0xFFA7F3D0), 12, 4)
        )
    }

    val confetti = remember {
        val rng = Random(202702)
        val palette = listOf(
            Color(0xFFFCD34D),
            Color(0xFF38BDF8),
            Color(0xFFFB7185),
            Color(0xFF34D399),
            Color(0xFFE0F2FE),
            Color(0xFFFDE68A)
        )
        List(18) { i ->
            ConfettiSpec(
                startX = rng.nextFloat(),
                startY = rng.nextFloat(),
                speedY = 0.045f + rng.nextFloat() * 0.060f,
                driftAmp = 0.010f + rng.nextFloat() * 0.016f,
                driftFreq = 0.6f + rng.nextFloat() * 1.0f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                spinSpeed = 0f,
                widthDp = 3.2f + rng.nextFloat() * 3.0f,
                heightDp = 2.0f + rng.nextFloat() * 1.8f,
                color = palette[i % palette.size]
            )
        }
    }

    val heroFlakes = remember {
        val rng = Random(202709)
        List(24) { idx ->
            SnowFlake(
                startX = rng.nextFloat(),
                startY = rng.nextFloat(),
                speedY = 0.038f + rng.nextFloat() * 0.065f,
                driftAmp = 0.010f + rng.nextFloat() * 0.018f,
                driftFreq = 0.55f + rng.nextFloat() * 1.0f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radiusDp = 1.4f + rng.nextFloat() * 2.2f,
                alpha = if (idx % 5 == 0) 0.66f else 0.30f + rng.nextFloat() * 0.28f,
                isIceCrystal = idx % 8 == 0
            )
        }
    }

    val reusableAuroraPath = remember { Path() }

    val morphProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        morphProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1_500, easing = FastOutSlowInEasing)
        )
    }

    val infinite = rememberInfiniteTransition(label = "ny2027_show")
    val showTimeSec by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 120f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 120_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ny2027_time"
    )
    val glowPulse by infinite.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ny2027_glow"
    )

    val heroBrush = remember(activeScene) {
        when (activeScene) {
            NewYear2027Scene.FIREWORKS -> Brush.linearGradient(
                listOf(Color(0xFFFFF7C2), Color(0xFFFCD34D), Color(0xFFF59E0B), Color(0xFFFEF08A))
            )
            NewYear2027Scene.AURORA -> Brush.linearGradient(
                listOf(Color(0xFFA7F3D0), Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFFC084FC))
            )
            NewYear2027Scene.GOLDEN_CASCADE -> Brush.linearGradient(
                listOf(Color(0xFFFFFBEB), Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFFD97706))
            )
            NewYear2027Scene.SNOWSTORM -> Brush.linearGradient(
                listOf(Color(0xFFFFFFFF), Color(0xFFBAE6FD), Color(0xFF38BDF8), Color(0xFFE0F2FE))
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("ny2027_celebration_overlay")
    ) {
        Crossfade(
            targetState = activeScene,
            animationSpec = tween(durationMillis = 450),
            label = "ny2027_scene_fade"
        ) { scene ->
            val bgBrush = remember(scene) {
                val colors = when (scene) {
                    NewYear2027Scene.FIREWORKS -> listOf(Color(0xF5111B36), Color(0xFC04060D))
                    NewYear2027Scene.AURORA -> listOf(Color(0xF507212B), Color(0xFC040812))
                    NewYear2027Scene.GOLDEN_CASCADE -> listOf(Color(0xF5261A09), Color(0xFC080503))
                    NewYear2027Scene.SNOWSTORM -> listOf(Color(0xF50D223A), Color(0xFC040912))
                }
                Brush.verticalGradient(colors = colors)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgBrush)
            ) {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas
                val minDim = minOf(w, h)
                val pxPerDp = density

                val center = Offset(w * 0.5f, h * 0.45f)
                drawCircle(scene.accent.copy(alpha = 0.08f), radius = minDim * 0.42f * glowPulse, center = center)

                for (i in stars.indices) {
                    val s = stars[i]
                    val tw = 0.30f + 0.70f * (0.5f + 0.5f * sin(showTimeSec * s.twinkleSpeed + s.phase))
                    drawCircle(
                        color = Color(0xFFE0F2FE).copy(alpha = (tw * 0.80f).coerceIn(0f, 1f)),
                        radius = (s.radiusDp * pxPerDp).coerceAtLeast(0.8f),
                        center = Offset(s.x * w, s.y * h)
                    )
                }

                when (scene) {
                    NewYear2027Scene.FIREWORKS -> {
                        val riseTailPx = 20f * pxPerDp
                        val riseHeadPx = 2.6f * pxPerDp
                        for (bIdx in bursts.indices) {
                            val b = bursts[bIdx]
                            val cycle = ((showTimeSec + b.startOffsetSec) % b.periodSec) / b.periodSec
                            val cx = b.centerX * w
                            val cy = b.centerY * h
                            if (cycle < 0.22f) {
                                val rise = cycle / 0.22f
                                val ry = h * 0.96f + (cy - h * 0.96f) * (1f - (1f - rise) * (1f - rise))
                                drawLine(
                                    color = b.secondaryColor.copy(alpha = 0.80f),
                                    start = Offset(cx, ry + riseTailPx),
                                    end = Offset(cx, ry),
                                    strokeWidth = 2.2f,
                                    cap = StrokeCap.Round
                                )
                                drawCircle(Color.White, radius = riseHeadPx, center = Offset(cx, ry))
                            } else {
                                val t = ((cycle - 0.22f) / 0.78f).coerceIn(0f, 1f)
                                val ease = 1f - (1f - t) * (1f - t)
                                val fade = ((1f - t) * (1f - t)).coerceIn(0f, 1f)
                                val maxR = minDim * b.maxRadiusFraction
                                val gravity = t * t * minDim * 0.09f
                                val strokeW = (2.8f - t * 1.4f).coerceAtLeast(1.0f)
                                if (t < 0.16f) {
                                    drawCircle(
                                        color = Color.White.copy(alpha = ((1f - t / 0.16f) * 0.50f).coerceIn(0f, 1f)),
                                        radius = (maxR * 0.22f * (0.4f + t * 3f)).coerceAtLeast(1f),
                                        center = Offset(cx, cy)
                                    )
                                }
                                for (i in 0 until b.sparkCount) {
                                    val angle = (2.0 * PI * i / b.sparkCount) + (b.seed * 0.37)
                                    val jitter = 0.76f + 0.30f * sin(i * 3.1f + b.seed).let { (it + 1f) * 0.5f }
                                    val dist = maxR * ease * jitter
                                    val tailDist = (dist - maxR * 0.15f * (1f - t * 0.5f)).coerceAtLeast(0f)
                                    val cosA = cos(angle).toFloat()
                                    val sinA = sin(angle).toFloat()
                                    val sparkColor = if (i % 3 == 0) b.secondaryColor else b.color
                                    drawLine(
                                        color = sparkColor.copy(alpha = (fade * 0.88f).coerceIn(0f, 1f)),
                                        start = Offset(cx + cosA * tailDist, cy + sinA * tailDist + gravity * 0.72f),
                                        end = Offset(cx + cosA * dist, cy + sinA * dist + gravity),
                                        strokeWidth = strokeW,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                        for (i in confetti.indices) {
                            val c = confetti[i]
                            val yFrac = (c.startY + showTimeSec * c.speedY) % 1f
                            val xFrac = ((c.startX + sin(showTimeSec * c.driftFreq + c.phase) * c.driftAmp) % 1f + 1f) % 1f
                            val px = xFrac * w
                            val py = yFrac * h
                            val cw = c.widthDp * pxPerDp
                            val ch = c.heightDp * pxPerDp
                            drawRect(
                                color = c.color.copy(alpha = 0.72f),
                                topLeft = Offset(px - cw * 0.5f, py - ch * 0.5f),
                                size = Size(cw, ch)
                            )
                        }
                    }

                    NewYear2027Scene.AURORA -> {
                        val steps = 10
                        for (idx in AURORA_RIBBON_COLORS.indices) {
                            val rc = AURORA_RIBBON_COLORS[idx]
                            reusableAuroraPath.rewind()
                            val baseY = h * (0.22f + idx * 0.11f)
                            reusableAuroraPath.moveTo(0f, baseY)
                            for (st in 0..steps) {
                                val u = st / steps.toFloat()
                                val x = u * w
                                val wave = sin(u * 5.0f + showTimeSec * (0.40f + idx * 0.10f) + idx * 1.4f) * h * 0.055f
                                reusableAuroraPath.lineTo(x, baseY + wave)
                            }
                            reusableAuroraPath.lineTo(w, baseY + h * 0.20f)
                            reusableAuroraPath.lineTo(0f, baseY + h * 0.20f)
                            reusableAuroraPath.close()
                            drawPath(path = reusableAuroraPath, color = rc)
                        }
                        val tailLenPx = 56f * pxPerDp
                        val headRadiusPx = 2.6f * pxPerDp
                        for (m in 0 until 2) {
                            val period = 4.0f + m * 1.4f
                            val cyc = ((showTimeSec + m * 1.9f) % period) / period
                            if (cyc < 0.34f) {
                                val t = cyc / 0.34f
                                val startX = w * (0.18f + m * 0.34f)
                                val startY = h * (0.08f + m * 0.12f)
                                val travel = minDim * 0.38f * t
                                val hx = startX + travel
                                val hy = startY + travel * 0.55f
                                val fade = sin(t * PI.toFloat()).coerceIn(0f, 1f)
                                drawLine(
                                    color = Color(0xFF7DD3FC).copy(alpha = 0.52f * fade),
                                    start = Offset(hx - tailLenPx, hy - tailLenPx * 0.55f),
                                    end = Offset(hx, hy),
                                    strokeWidth = 2.0f,
                                    cap = StrokeCap.Round
                                )
                                drawCircle(Color.White.copy(alpha = fade), radius = headRadiusPx, center = Offset(hx, hy))
                            }
                        }
                    }

                    NewYear2027Scene.GOLDEN_CASCADE -> {
                        for (l in 0 until 6) {
                            val spd = 0.028f + (l % 3) * 0.010f
                            val yFrac = 1.08f - ((showTimeSec * spd + l * 0.17f) % 1.16f)
                            val xFrac = (0.10f + (l * 0.15f) % 0.80f) + sin(showTimeSec * 0.8f + l * 1.7f) * 0.020f
                            val lx = xFrac * w
                            val ly = yFrac * h
                            val lr = (6.5f + (l % 3) * 2.5f) * pxPerDp
                            drawCircle(Color(0x30FDE68A), radius = lr * 1.8f, center = Offset(lx, ly))
                            drawCircle(Color(0xCCF59E0B), radius = lr * 0.65f, center = Offset(lx, ly))
                        }
                        for (i in confetti.indices) {
                            val c = confetti[i]
                            val yFrac = (c.startY + showTimeSec * c.speedY * 1.15f) % 1f
                            val xFrac = ((c.startX + sin(showTimeSec * c.driftFreq + c.phase) * c.driftAmp * 0.5f) % 1f + 1f) % 1f
                            val px = xFrac * w
                            val py = yFrac * h
                            val tw = 0.55f + 0.45f * sin(showTimeSec * 2.8f + c.phase)
                            val dropColor = if (c.phase > 3.1f) Color(0xFFFFF7C2) else Color(0xFFFBBF24)
                            drawLine(
                                color = dropColor.copy(alpha = (0.72f * tw).coerceIn(0f, 1f)),
                                start = Offset(px, py - (8f + c.heightDp * 2.5f)),
                                end = Offset(px, py),
                                strokeWidth = 2.0f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    NewYear2027Scene.SNOWSTORM -> {
                        val ringR = (minDim * 0.35f * glowPulse).coerceAtLeast(10f)
                        drawCircle(
                            color = Color(0x387DD3FC),
                            radius = ringR,
                            center = Offset(w * 0.5f, h * 0.44f),
                            style = Stroke(width = 1.8f)
                        )
                        for (i in heroFlakes.indices) {
                            val f = heroFlakes[i]
                            val yFrac = (f.startY + showTimeSec * f.speedY) % 1f
                            val xFrac = ((f.startX + sin(showTimeSec * f.driftFreq + f.phase) * f.driftAmp) % 1f + 1f) % 1f
                            val cx = xFrac * w
                            val cy = yFrac * h
                            val r = (f.radiusDp * pxPerDp).coerceAtLeast(1.0f)
                            val col = (if (f.isIceCrystal) Color(0xFFFEF08A) else Color(0xFFE0F2FE)).copy(alpha = f.alpha)
                            if (f.isIceCrystal) {
                                val arm = r * 1.7f
                                drawLine(col, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = 1.2f, cap = StrokeCap.Round)
                                drawLine(col, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = 1.2f, cap = StrokeCap.Round)
                                val d = arm * 0.7f
                                drawLine(col, Offset(cx - d, cy - d), Offset(cx + d, cy + d), strokeWidth = 0.9f, cap = StrokeCap.Round)
                                drawLine(col, Offset(cx - d, cy + d), Offset(cx + d, cy - d), strokeWidth = 0.9f, cap = StrokeCap.Round)
                            } else {
                                drawCircle(color = col, radius = r, center = Offset(cx, cy))
                            }
                        }
                    }
                }
            }
        }

        // Skip button pinned safely in the top-right corner — the ONLY way to close the celebration
        Surface(
            color = Color(0xCC0F172A),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.1.dp, activeScene.accent.copy(alpha = 0.72f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .minimumInteractiveComponentSize()
                .clickable(onClick = onSkip)
                .testTag("ny2027_skip_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Пропустити",
                    style = MaterialTheme.typography.labelLarge,
                    color = activeScene.accent,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Пропустити привітання 2027",
                    tint = activeScene.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Center hero: animated 2026 -> 2027 celebration centerpiece
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val mp = morphProgress.value

            Surface(
                color = activeScene.accent.copy(alpha = 0.20f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, activeScene.accent.copy(alpha = 0.65f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = activeScene.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "00:00 • НОВИЙ РІК",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            letterSpacing = 1.6.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Box(contentAlignment = Alignment.Center) {
                if (mp < 0.99f) {
                    Text(
                        text = "2026",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 68.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 4.sp,
                            color = Color(0xFF94A3B8)
                        ),
                        modifier = Modifier.graphicsLayer {
                            alpha = (1f - mp).coerceIn(0f, 1f) * 0.8f
                            translationY = -mp * 70f
                            scaleX = 1f - mp * 0.25f
                            scaleY = 1f - mp * 0.25f
                        }
                    )
                }

                Text(
                    text = "2027",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 86.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 6.sp,
                        brush = heroBrush
                    ),
                    modifier = Modifier.graphicsLayer {
                        val enter = mp.coerceIn(0f, 1f)
                        alpha = enter
                        translationY = (1f - enter) * 60f
                        val scale = (0.72f + 0.28f * enter) * glowPulse
                        scaleX = scale
                        scaleY = scale
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "З Новим 2027 роком!",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = ((mp - 0.25f) / 0.75f).coerceIn(0f, 1f)
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = activeScene.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFE2E8F0),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = ((mp - 0.45f) / 0.55f).coerceIn(0f, 1f)
                }
            )

            Spacer(modifier = Modifier.height(18.dp))

            NewYearGarlandStrip(
                enabled = true,
                economyModeEnabled = false,
                modifier = Modifier.fillMaxWidth(0.72f)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                scenes.forEachIndexed { idx, scene ->
                    val selected = idx == sceneIndex
                    Surface(
                        color = if (selected) scene.accent.copy(alpha = 0.26f) else Color(0xAA0F172A),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (selected) scene.accent else Color(0x44FFFFFF)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { sceneIndex = idx }
                            .testTag("ny2027_scene_${scene.name.lowercase()}")
                    ) {
                        Text(
                            text = scene.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) scene.accent else Color(0xFFCBD5E1),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Text(
                text = "Анімації змінюються автоматично • Натисніть «Пропустити», щоб повернутися до мапи",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center
            )
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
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
 * Pure non-interactive falling snow overlay for the New Year seasonal update.
 * Uses a single Canvas with zero pointer interception and respects economy mode.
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

    val flakeTint = if (isLightTheme) Color(0xFF38BDF8) else Color(0xFFE0F2FE)
    val goldTint = Color(0xFFFDE68A)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        for (f in flakes) {
            val yFrac = (f.startY + timeSec * f.speedY) % 1f
            val xFrac = (f.startX + sin(timeSec * f.driftFreq + f.phase) * f.driftAmp + 1f) % 1f
            val cx = xFrac * w
            val cy = yFrac * h
            val r = f.radiusDp.dp.toPx()
            val twinkle = 0.72f + 0.28f * sin(timeSec * 2.2f + f.phase)
            val color = if (f.isIceCrystal) goldTint.copy(alpha = f.alpha * twinkle * 0.75f)
            else flakeTint.copy(alpha = f.alpha * twinkle)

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
 * Sleek, aviation-console-compatible New Year micro-garland strip drawn along the HUD card edge.
 */
@Composable
fun NewYearGarlandStrip(
    enabled: Boolean,
    economyModeEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val bulbs = remember {
        listOf(
            Color(0xFFFBBF24), // warm gold
            Color(0xFF38BDF8), // frost ice blue
            Color(0xFFF43F5E), // festive ruby
            Color(0xFF34D399)  // pine emerald
        )
    }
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
        for (i in 0..count) {
            val x = (i * step + step * 0.5f).coerceIn(4f, size.width - 4f)
            val bulbColor = bulbs[i % bulbs.size]
            val wave = 0.55f + 0.45f * cos(pulseState + i * 0.85f)
            // Soft outer glow
            drawCircle(
                color = bulbColor.copy(alpha = 0.24f * wave),
                radius = 4.6.dp.toPx(),
                center = Offset(x, size.height * 0.60f)
            )
            // Crisp bulb core
            drawCircle(
                color = bulbColor.copy(alpha = 0.68f + 0.32f * wave),
                radius = 1.8.dp.toPx(),
                center = Offset(x, size.height * 0.60f)
            )
        }
    }
}

/**
 * Compact festive New Year countdown / greeting badge.
 * Shows live countdown before Jan 1, then switches automatically to the New Year greeting.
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
            delay(30_000L)
        }
    }
    val label = remember(nowMs) { formatNewYearBadgeLabel(nowMs) }
    val gold = if (isLightTheme) Color(0xFFB45309) else Color(0xFFFCD34D)
    val ice = if (isLightTheme) Color(0xFF0284C7) else Color(0xFF7DD3FC)
    val bg = if (isLightTheme) Color(0xE8F0F9FF) else Color(0xD90F172A)

    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.9.dp, gold.copy(alpha = 0.65f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("new_year_badge_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AcUnit,
                contentDescription = "Новорічний режим",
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

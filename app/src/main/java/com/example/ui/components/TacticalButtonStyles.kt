package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import com.example.ui.theme.LocalIsLightTheme

/**
 * Machined matte instrument button container modeled on real aviation/radar consoles:
 * - Anodized dark slate surface (or crisp matte alabaster in light theme)
 * - Hairline top-edge bevel highlight border (zero neon glow blur)
 * - Subtle accent rim and inner tint only when active
 * - Crisp tactile spring press-scale feedback
 */
@Composable
fun TacticalGlassIconButton(
    onClick: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    glow: Boolean = false,
    size: Dp = 48.dp,
    shape: Shape = RoundedCornerShape(12.dp),
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isLight = LocalIsLightTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "tactical_btn_scale"
    )
    val bgTop = when {
        active && isLight -> accent.copy(alpha = 0.16f)
        active -> accent.copy(alpha = 0.20f)
        isLight -> Color(0xF5F8FAFC)
        else -> Color(0xF2181C24)
    }
    val bgBottom = when {
        active && isLight -> accent.copy(alpha = 0.10f)
        active -> Color(0xF212161E)
        isLight -> Color(0xF5EDF1F7)
        else -> Color(0xF70E1117)
    }
    val rimStart = when {
        active || glow -> accent.copy(alpha = 0.88f)
        isLight -> Color(0x440F172A)
        else -> Color(0x42CBD5E1)
    }
    val rimEnd = when {
        active || glow -> accent.copy(alpha = 0.48f)
        isLight -> Color(0x1F0F172A)
        else -> Color(0x1F475569)
    }
    val shadowElev = if (pressed) 1.dp else if (active || glow) 5.dp else 3.dp
    val shadowColor = if (isLight) Color.Black.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.58f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = shadowElev,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .border(
                border = BorderStroke(
                    width = if (active || glow) 1.15.dp else 0.85.dp,
                    brush = Brush.verticalGradient(listOf(rimStart, rimEnd))
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accent),
                onClick = onClick
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .defaultMinSize(minWidth = size, minHeight = size),
        content = content
    )
}

/**
 * Matte anodized instrument container for floating zoom controls, threat counters, and quick utilities.
 */
@Composable
fun TacticalGlassPillSurface(
    accent: Color,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    glow: Boolean = false,
    cornerRadius: Dp = 10.dp,
    onClick: (() -> Unit)? = null,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isLight = LocalIsLightTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "tactical_pill_scale"
    )
    val effectiveRadius = if (cornerRadius > 16.dp) 12.dp else cornerRadius
    val shape = RoundedCornerShape(effectiveRadius)
    val bgTop = when {
        active && isLight -> accent.copy(alpha = 0.16f)
        active -> accent.copy(alpha = 0.20f)
        isLight -> Color(0xF5F8FAFC)
        else -> Color(0xF2171B23)
    }
    val bgBottom = when {
        active && isLight -> accent.copy(alpha = 0.10f)
        active -> Color(0xF411151C)
        isLight -> Color(0xF5ECEFF5)
        else -> Color(0xF70D1016)
    }
    val rimStart = when {
        active || glow -> accent.copy(alpha = 0.86f)
        isLight -> Color(0x400F172A)
        else -> Color(0x3DCBD5E1)
    }
    val rimEnd = when {
        active || glow -> accent.copy(alpha = 0.45f)
        isLight -> Color(0x1C0F172A)
        else -> Color(0x1E475569)
    }
    val shadowColor = if (isLight) Color.Black.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.56f)

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = true, color = accent),
            onClick = onClick
        )
    } else Modifier

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (onClick != null && pressed) 1.dp else if (active || glow) 5.dp else 3.dp,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .border(
                border = BorderStroke(
                    width = if (active || glow) 1.15.dp else 0.85.dp,
                    brush = Brush.verticalGradient(listOf(rimStart, rimEnd))
                ),
                shape = shape
            )
            .then(clickMod)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        content = content
    )
}

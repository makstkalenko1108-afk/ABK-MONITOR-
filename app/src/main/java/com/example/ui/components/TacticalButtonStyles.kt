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

/**
 * Glassmorphic tactical button container with:
 * - Soft vertical depth gradient
 * - Specular top-edge inner highlight border
 * - Subtle colored aura glow when active or carrying a threat accent
 * - Smooth spring press-scale feedback
 */
@Composable
fun TacticalGlassIconButton(
    onClick: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    glow: Boolean = false,
    size: Dp = 48.dp,
    shape: Shape = CircleShape,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "tactical_btn_scale"
    )
    val bgTop = if (active) accent.copy(alpha = 0.30f) else Color(0xE6152236)
    val bgBottom = if (active) accent.copy(alpha = 0.14f) else Color(0xF00A111E)
    val rimStart = if (active || glow) accent.copy(alpha = 0.92f) else Color(0x6694A3B8)
    val rimEnd = if (active || glow) accent.copy(alpha = 0.36f) else Color(0x22334155)
    val shadowElev = if (active || glow) 10.dp else 6.dp
    val shadowColor = if (active || glow) accent.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.65f)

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
                    width = if (active || glow) 1.25.dp else 0.9.dp,
                    brush = Brush.linearGradient(listOf(rimStart, rimEnd))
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
 * Elevated glass pill container for floating zoom controls, threat counters, and quick utilities.
 */
@Composable
fun TacticalGlassPillSurface(
    accent: Color,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    glow: Boolean = false,
    cornerRadius: Dp = 26.dp,
    onClick: (() -> Unit)? = null,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
        label = "tactical_pill_scale"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val bgTop = if (active) accent.copy(alpha = 0.28f) else Color(0xE8142033)
    val bgBottom = if (active) accent.copy(alpha = 0.13f) else Color(0xF209101C)
    val rimStart = if (active || glow) accent.copy(alpha = 0.92f) else Color(0x6194A3B8)
    val rimEnd = if (active || glow) accent.copy(alpha = 0.30f) else Color(0x22334155)
    val shadowColor = if (active || glow) accent.copy(alpha = 0.48f) else Color.Black.copy(alpha = 0.65f)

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
                elevation = if (active || glow) 10.dp else 6.dp,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .border(
                border = BorderStroke(
                    width = if (active || glow) 1.25.dp else 0.9.dp,
                    brush = Brush.linearGradient(listOf(rimStart, rimEnd))
                ),
                shape = shape
            )
            .then(clickMod)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        content = content
    )
}

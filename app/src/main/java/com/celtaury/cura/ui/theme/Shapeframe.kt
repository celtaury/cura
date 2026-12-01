package com.celtaury.cura.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val ShapeframeLime = Color(0xFF9AEB72)
val ShapeframeMint = Color(0xFF65E4B5)
val ShapeframeTeal = Color(0xFF38B291)

// Double-gradient illuminated border for light mode
val ShapeframeStrokeLight = Brush.linearGradient(
    colors = listOf(
        Color(0xFF86E88B).copy(alpha = 0.85f),
        Color(0xFF5CD596).copy(alpha = 0.70f),
        Color(0xFF8AE8C4).copy(alpha = 0.45f)
    )
)

// Double-gradient illuminated border for dark mode
val ShapeframeStrokeDark = Brush.linearGradient(
    colors = listOf(
        Color(0xFF4CAE6D).copy(alpha = 0.80f),
        Color(0xFF329074).copy(alpha = 0.60f),
        Color(0xFF225B4C).copy(alpha = 0.40f)
    )
)

// Subtle ambient card shapeframe for hero/feature cards
val ShapeframeCardStrokeLight = Brush.linearGradient(
    colors = listOf(
        Color(0xFF8CEFA2).copy(alpha = 0.65f),
        Color(0xFF62DCB6).copy(alpha = 0.45f),
        Color(0xFFE2EFE9).copy(alpha = 0.30f)
    )
)

val ShapeframeCardStrokeDark = Brush.linearGradient(
    colors = listOf(
        Color(0xFF3B8A5A).copy(alpha = 0.55f),
        Color(0xFF2B6B58).copy(alpha = 0.40f),
        Color(0xFF1E3A33).copy(alpha = 0.25f)
    )
)

/**
 * Adds Duolingo-style spring-squish micro-animation + tactile haptic tick
 * to any clickable element.
 */
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    onClick: () -> Unit
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "bouncyScale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        }
}

/**
 * Shapeframe border modifier: applies the luminous double-gradient stroke
 * with optional subtle ambient glow.
 */
fun Modifier.shapeframe(
    shape: Shape = RoundedCornerShape(24.dp),
    strokeWidth: Dp = 1.2.dp,
    strokeBrush: Brush = ShapeframeCardStrokeLight,
    glowColor: Color? = null,
    glowRadius: Dp = 8.dp
): Modifier = composed {
    val base = if (glowColor != null) {
        this.shadow(
            elevation = glowRadius,
            shape = shape,
            ambientColor = glowColor.copy(alpha = 0.35f),
            spotColor = glowColor.copy(alpha = 0.50f)
        )
    } else {
        this
    }

    base
        .clip(shape)
        .border(BorderStroke(strokeWidth, strokeBrush), shape)
}

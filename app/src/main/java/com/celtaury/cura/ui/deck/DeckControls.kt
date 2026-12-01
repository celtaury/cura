package com.celtaury.cura.ui.deck

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.celtaury.cura.R
import com.celtaury.cura.ui.components.CuraHaptics
import com.celtaury.cura.ui.components.rememberCuraHaptics
import com.celtaury.cura.ui.theme.CuraDesign

/**
 * Shared round icon button + uppercase label underneath used across every
 * deck screen (Swipe Up gallery, Large Files deck, Suggest deck, Social deck)
 * so button geometry, weights, and haptics stay identical everywhere.
 */
@Composable
internal fun DeckRoundAction(
    label: String,
    color: Color,
    size: Dp,
    onClick: () -> Unit,
    enabled: Boolean = true,
    filled: Boolean = false,
    hapticOnClick: (CuraHaptics) -> Unit = { it.click() },
    icon: @Composable () -> Unit
) {
    val haptics = rememberCuraHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "deckActionScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .then(
                    if (filled) Modifier.background(color.copy(alpha = if (enabled) 1f else 0.35f), CircleShape)
                    else Modifier.border(
                        1.5.dp,
                        color.copy(alpha = if (enabled) 1f else 0.35f),
                        CircleShape
                    )
                )
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled
                ) {
                    hapticOnClick(haptics)
                    onClick()
                },
            contentAlignment = Alignment.Center
        ) { icon() }
        Spacer(Modifier.height(5.dp))
        Text(
            label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = color.copy(alpha = if (enabled) 1f else 0.4f)
        )
    }
}

/**
 * Shared thumb-zone purge CTA pill for deck screens — pulses gently whenever
 * the delete queue grows and fires a crisp click haptic on press.
 */
@Composable
internal fun DeckPurgePill(
    queueSize: Int,
    onPurge: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (queueSize <= 0) return
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    val purgePulse = remember { Animatable(1f) }
    var lastQueueSize by remember { mutableIntStateOf(0) }
    LaunchedEffect(queueSize) {
        if (queueSize > lastQueueSize) {
            purgePulse.snapTo(1.22f)
            purgePulse.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 320f))
        }
        lastQueueSize = queueSize
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        val purgeInteraction = remember { MutableInteractionSource() }
        val purgePressed by purgeInteraction.collectIsPressedAsState()
        val purgePressScale by animateFloatAsState(
            targetValue = if (purgePressed) 0.92f else 1f,
            animationSpec = spring(dampingRatio = 0.55f, stiffness = 450f),
            label = "purgePressScale"
        )
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = purgePulse.value * purgePressScale
                    scaleY = purgePulse.value * purgePressScale
                }
                .shadow(
                    6.dp,
                    CircleShape,
                    ambientColor = cs.error.copy(alpha = 0.25f),
                    spotColor = cs.error.copy(alpha = 0.4f)
                )
                .clip(CircleShape)
                .background(cs.errorContainer)
                .clickable(
                    interactionSource = purgeInteraction,
                    indication = null,
                    onClick = {
                        haptics.click()
                        onPurge()
                    }
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.common_queued_purge, queueSize),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = cs.onErrorContainer
            )
        }
    }
}

/**
 * Swipe-side glow state shared across all deck screens.
 */
class DeckGlowState {
    var dragValue by mutableFloatStateOf(0f)
        private set
    var dragTick by mutableIntStateOf(0)
        private set
    var releaseTick by mutableIntStateOf(0)
        private set
    var releaseStart = 0f
        private set
    var killTick by mutableIntStateOf(0)
        private set

    fun kill() {
        dragValue = 0f
        releaseStart = 0f
        killTick += 1
    }

    fun onDrag(value: Float) {
        if (value == 0f) {
            if (dragValue != 0f) {
                releaseStart = dragValue
                dragValue = 0f
                releaseTick += 1
            }
        } else {
            dragValue = value
            dragTick += 1
        }
    }
}

/**
 * Radial side glow behind the active deck card (red left = clean, green right = keep).
 */
@Composable
internal fun DeckSideGlow(
    state: DeckGlowState,
    modifier: Modifier = Modifier
) {
    var display by remember { mutableFloatStateOf(0f) }
    var seenRelease by remember { mutableIntStateOf(0) }
    var seenKill by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.dragTick, state.releaseTick, state.killTick) {
        when {
            state.releaseTick > seenRelease -> {
                seenRelease = state.releaseTick
                animate(
                    initialValue = state.releaseStart,
                    targetValue = 0f,
                    animationSpec = tween(CuraDesign.glowFadeMs, easing = FastOutSlowInEasing)
                ) { value, _ -> display = value }
                display = 0f
            }
            state.killTick > seenKill -> {
                seenKill = state.killTick
                animate(
                    initialValue = display,
                    targetValue = 0f,
                    animationSpec = tween(CuraDesign.glowFadeMs, easing = FastOutSlowInEasing)
                ) { value, _ -> display = value }
                display = 0f
            }
            else -> display = state.dragValue
        }
    }

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = (-display).coerceIn(0f, 1f)
                    alpha = p * p * CuraDesign.glowMaxAlpha
                }
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(CuraDesign.glowDelete, Color.Transparent),
                            center = Offset(0f, size.height / 2f),
                            radius = size.height * 0.85f
                        )
                    )
                }
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = display.coerceIn(0f, 1f)
                    alpha = p * p * CuraDesign.glowMaxAlpha
                }
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(CuraDesign.glowSave, Color.Transparent),
                            center = Offset(size.width, size.height / 2f),
                            radius = size.height * 0.85f
                        )
                    )
                }
        )
    }
}

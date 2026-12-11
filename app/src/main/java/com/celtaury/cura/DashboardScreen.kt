package com.celtaury.cura

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.celtaury.cura.core.KeepSafe
import com.celtaury.cura.core.MediaItem
import com.celtaury.cura.core.PhotoMind
import com.celtaury.cura.core.SavedStats
import com.celtaury.cura.core.Scanner
import com.celtaury.cura.core.SuggestEngine
import com.celtaury.cura.core.SuggestionEngine
import com.celtaury.cura.core.hasMediaAccess
import com.celtaury.cura.core.humanBytes
import com.celtaury.cura.core.mediaPermissions
import com.celtaury.cura.core.relativeDays
import com.celtaury.cura.core.rememberConfirmableDelete
import com.celtaury.cura.ui.components.CuraHeroBadge
import com.celtaury.cura.ui.components.curaCardBorder
import com.celtaury.cura.ui.components.rememberCuraHaptics
import com.celtaury.cura.ui.theme.AccentOrange
import com.celtaury.cura.ui.theme.AccentOrangeContainer
import com.celtaury.cura.ui.theme.AccentOrangeContainerDark
import com.celtaury.cura.ui.theme.CuraDesign
import com.celtaury.cura.ui.theme.InterBlack
import com.celtaury.cura.ui.theme.KeepGreen
import com.celtaury.cura.ui.theme.KeepGreenContainer
import com.celtaury.cura.ui.theme.KeepGreenContainerDark
import com.celtaury.cura.ui.theme.LocalCuraDark
import com.celtaury.cura.ui.theme.OnAccentOrangeDark
import com.celtaury.cura.ui.theme.OnKeepGreenDark
import com.celtaury.cura.ui.theme.QuickCleanShapeframeStroke
import com.celtaury.cura.ui.theme.StorageBadgeBg
import com.celtaury.cura.ui.theme.StorageBadgeBgDark
import com.celtaury.cura.ui.theme.StorageFillGradient
import com.celtaury.cura.ui.theme.bouncyClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private data class FeatureTile(
    val title: String,
    val icon: ImageVector,
    val route: String,
    val iconBg: Color,
    val iconTint: Color
)

@Composable
fun DashboardScreen(onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val dark = LocalCuraDark.current
    val haptics = rememberCuraHaptics()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val orangeContainer = if (dark) AccentOrangeContainerDark else AccentOrangeContainer
    val orangeTint = if (dark) OnAccentOrangeDark else AccentOrange
    val socialContainer = if (dark) KeepGreenContainerDark else KeepGreenContainer
    val socialTint = if (dark) OnKeepGreenDark else KeepGreen
    val storageBadgeBg = if (dark) StorageBadgeBgDark else StorageBadgeBg

    val undoLabel = stringResource(R.string.common_btn_undo)

    var storageInfo by remember { mutableStateOf<StorageInfo?>(null) }
    var savedBytes by remember { mutableLongStateOf(0L) }
    var pick by remember { mutableStateOf<SuggestionEngine.Pick?>(null) }
    var peekingItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var pickVersion by remember { mutableIntStateOf(0) }
    var sheetItem by remember { mutableStateOf<MediaItem?>(null) }
    var mediaOk by remember { mutableStateOf(hasMediaAccess(context)) }
    var hasResumedOnce by remember { mutableStateOf(false) }

    val grantLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        mediaOk = hasMediaAccess(context)
        pickVersion++
    }

    var refreshJob by remember { mutableStateOf<Job?>(null) }

    suspend fun refreshAll() {
        val hasAccess = hasMediaAccess(context)
        coroutineScope {
            val savedDef = async(Dispatchers.IO) { SavedStats.savedBytes(context) }
            val storageDef = async(Dispatchers.IO) { getDeviceStorageInfo(context) }
            val pickDef = async { SuggestionEngine.pick(context) }
            val peekDef = async(Dispatchers.IO) {
                if (hasAccess) Scanner.galleryPeek(context, limit = 2) else emptyList()
            }
            savedBytes = savedDef.await()
            storageInfo = storageDef.await()
            pick = pickDef.await()
            peekingItems = peekDef.await()
        }
        if (hasAccess) {
            PhotoMind.warmUp(context)
        }
    }

    fun refreshNow() {
        refreshJob?.cancel()
        refreshJob = scope.launch { refreshAll() }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (hasResumedOnce) {
            mediaOk = hasMediaAccess(context)
            refreshNow()
        } else {
            hasResumedOnce = true
        }
    }

    LaunchedEffect(pickVersion, mediaOk) {
        refreshNow()
    }

    val targetProgress = storageInfo?.percentageUsed ?: 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 1200, easing = EaseOutCubic),
        label = "storageProgress"
    )

    val confirmDelete = rememberConfirmableDelete(onCleaned = { cleaned ->
        cleaned.firstOrNull()?.let {
            SavedStats.addClean(context, it.sizeBytes)
            SuggestionEngine.observe(it, "queued")
        }
        pickVersion++
        refreshNow()
        Toast.makeText(context, context.getString(R.string.dash_cleaned_memory), Toast.LENGTH_SHORT).show()
    })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        // Soft dual-point radial atmosphere at top
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .drawBehind {
                    val w = size.width
                    val h = size.height

                    val leftCenter = Offset(w * 0.18f, h * 0.12f)
                    val leftRadius = w * 0.72f
                    val leftColors = if (dark) {
                        listOf(Color(0xFF2E5738).copy(alpha = 0.34f), Color.Transparent)
                    } else {
                        listOf(Color(0xFFD6F882).copy(alpha = 0.38f), Color.Transparent)
                    }

                    drawRect(
                        brush = Brush.radialGradient(
                            colors = leftColors,
                            center = leftCenter,
                            radius = leftRadius
                        )
                    )

                    val rightCenter = Offset(w * 0.82f, h * 0.08f)
                    val rightRadius = w * 0.70f
                    val rightColors = if (dark) {
                        listOf(Color(0xFF1E5B4B).copy(alpha = 0.30f), Color.Transparent)
                    } else {
                        listOf(Color(0xFF7AE7BC).copy(alpha = 0.32f), Color.Transparent)
                    }

                    drawRect(
                        brush = Brush.radialGradient(
                            colors = rightColors,
                            center = rightCenter,
                            radius = rightRadius
                        )
                    )
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CuraDesign.spaceXl)
                .padding(bottom = 32.dp)
        ) {
            Spacer(Modifier.height(14.dp))

            // ── Header ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "CURA",
                    fontSize = 26.sp,
                    fontFamily = InterBlack,
                    letterSpacing = 1.4.sp,
                    color = cs.onBackground
                )
                IconButton(
                    onClick = {
                        haptics.click()
                        onNavigate("settings")
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(cs.surface.copy(alpha = 0.85f))
                        .border(curaCardBorder(0.8f), CircleShape)
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = stringResource(R.string.common_settings_cd),
                        tint = cs.onBackground,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // ── Permission Notice ──
            if (!mediaOk) {
                Spacer(Modifier.height(14.dp))
                Card(
                    shape = RoundedCornerShape(CuraDesign.radiusCardLg),
                    colors = CardDefaults.cardColors(containerColor = cs.errorContainer),
                    border = BorderStroke(1.dp, cs.error.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.dash_perm_title),
                                fontWeight = FontWeight.Bold,
                                color = cs.onErrorContainer
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                stringResource(R.string.dash_perm_body),
                                fontSize = 12.sp,
                                color = cs.onErrorContainer.copy(alpha = 0.9f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = {
                                haptics.click()
                                grantLauncher.launch(mediaPermissions())
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.onErrorContainer,
                                contentColor = cs.errorContainer
                            )
                        ) {
                            Text(stringResource(R.string.dash_grant), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (savedBytes > 0L) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(cs.tertiaryContainer)
                        .border(1.dp, cs.tertiary.copy(alpha = 0.2f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        stringResource(R.string.dash_saved_so_far, humanBytes(savedBytes)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onTertiaryContainer
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── Storage Hero Card ──
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CuraDesign.radiusSheet),
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                border = curaCardBorder()
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(CuraDesign.spaceXl)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.dash_device_storage),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurfaceVariant
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(storageBadgeBg)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                if (storageInfo != null)
                                    stringResource(R.string.dash_full_pct, (storageInfo!!.percentageUsed * 100).toInt())
                                else "…",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (storageInfo != null)
                            stringResource(R.string.common_used_of, humanBytes(storageInfo!!.usedBytes), humanBytes(storageInfo!!.totalBytes))
                        else "…",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(cs.surfaceVariant.copy(alpha = 0.7f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                                .clip(CircleShape)
                                .background(StorageFillGradient)
                        )
                    }
                    if (storageInfo != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.common_free, humanBytes(storageInfo!!.freeBytes)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            val qcPulse = rememberInfiniteTransition(label = "qcPulse")
            val qcPulseAlpha by qcPulse.animateFloat(
                initialValue = 0.55f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(2000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "qcPulseAlpha"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth(0.74f)
                    .padding(vertical = 8.dp)
                    .height(CuraDesign.controlHeight)
                    .align(Alignment.CenterHorizontally)
                    .bouncyClickable(pressedScale = 0.94f) {
                        onNavigate("quick_clean")
                    }
                    .drawBehind {
                        val spread = 2.5.dp.toPx()
                        val leftColor = (if (dark) Color(0xFF9AEB72) else Color(0xFF5CD63D))
                            .copy(alpha = 0.38f * qcPulseAlpha)
                        val rightColor = (if (dark) Color(0xFF65E4B5) else Color(0xFF17C98B))
                            .copy(alpha = 0.38f * qcPulseAlpha)

                        drawIntoCanvas { canvas ->
                            val paint = android.graphics.Paint().apply {
                                isAntiAlias = true
                                maskFilter = android.graphics.BlurMaskFilter(
                                    spread * 2.4f,
                                    android.graphics.BlurMaskFilter.Blur.NORMAL
                                )
                                shader = android.graphics.LinearGradient(
                                    0f, 0f, size.width, 0f,
                                    leftColor.toArgb(),
                                    rightColor.toArgb(),
                                    android.graphics.Shader.TileMode.CLAMP
                                )
                            }
                            val radius = (size.height + spread * 2) / 2f
                            canvas.nativeCanvas.drawRoundRect(
                                -spread,
                                -spread,
                                size.width + spread,
                                size.height + spread,
                                radius,
                                radius,
                                paint
                            )
                        }
                    }
                    .clip(CircleShape)
                    .background(cs.surface)
                    .border(curaCardBorder(), CircleShape),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.dash_quick_clean),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── Discovery Row: Recommendation Card + 2 Stacked Feature Cards ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val recInteraction = remember { MutableInteractionSource() }
                val recPressed by recInteraction.collectIsPressedAsState()
                val recScale by animateFloatAsState(
                    targetValue = if (recPressed) 0.97f else 1f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
                    label = "recScale"
                )
                Card(
                    modifier = Modifier
                        .weight(1.06f)
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = recScale
                            scaleY = recScale
                        }
                        .clickable(
                            interactionSource = recInteraction,
                            indication = null,
                            enabled = pick != null
                        ) {
                            val p = pick ?: return@clickable
                            haptics.click()
                            if (p.deckRoute.isEmpty()) {
                                sheetItem = p.item
                            } else {
                                SuggestEngine.Session.seed(p.item)
                                onNavigate("suggest")
                            }
                        },
                    shape = RoundedCornerShape(CuraDesign.radiusSheet),
                    colors = CardDefaults.cardColors(containerColor = cs.surface),
                    border = curaCardBorder()
                ) {
                    Box(Modifier.fillMaxSize()) {
                        val p = pick
                        if (p != null) {
                            AsyncImage(
                                model = p.item.uri,
                                contentDescription = p.reason,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(0.65f)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.84f)
                                            )
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(14.dp)
                            ) {
                                Text(
                                    when {
                                        p.deckRoute.isEmpty() -> stringResource(R.string.family_abandoned)
                                        else -> p.familyTitle
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    when {
                                        p.deckRoute.isEmpty() ->
                                            stringResource(R.string.dash_tile_name, p.item.displayName, relativeDays(p.item.dateAddedSec))
                                        else ->
                                            pluralStringResource(R.plurals.dash_tile_meta, p.familyCount, p.reason, p.familyCount, humanBytes(p.familyBytes))
                                    },
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CuraHeroBadge(
                                    icon = Icons.Default.CheckCircle,
                                    containerColor = cs.tertiaryContainer,
                                    contentColor = cs.onTertiaryContainer,
                                    size = 64.dp,
                                    iconSize = 30.dp
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(R.string.dash_all_caught),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = cs.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    stringResource(R.string.dash_fresh),
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MiniFeatureCard(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.soc_title),
                        icon = Icons.AutoMirrored.Filled.Message,
                        iconBg = socialContainer,
                        iconTint = socialTint
                    ) { onNavigate("social") }

                    MiniFeatureCard(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.dash_open_compress),
                        icon = Icons.Default.AutoAwesome,
                        iconBg = orangeContainer,
                        iconTint = orangeTint
                    ) { onNavigate("compress") }
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Secondary tiles ──
            val tiles = listOf(
                FeatureTile(
                    stringResource(R.string.dash_open_summary),
                    Icons.Default.Insights,
                    "summary",
                    cs.secondaryContainer,
                    cs.onSecondaryContainer
                ),
                FeatureTile(
                    stringResource(R.string.dash_open_large),
                    Icons.Default.Storage,
                    "large_files",
                    cs.tertiaryContainer,
                    cs.onTertiaryContainer
                ),
                FeatureTile(
                    stringResource(R.string.dash_open_more),
                    Icons.Default.Delete,
                    "more",
                    cs.surfaceVariant,
                    cs.onSurfaceVariant
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                tiles.forEach { tile ->
                    FeatureItem(
                        tile = tile,
                        modifier = Modifier.weight(1f)
                    ) {
                        onNavigate(tile.route)
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            // ── Bottom Peeking Gallery Deck: "Swipe Up" ──
            val liftY = remember { Animatable(0f) }
            var navigating by remember { mutableStateOf(false) }
            val bob = rememberInfiniteTransition(label = "peekBob")
            val bobT by bob.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1100, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "peekBobT"
            )

            fun springBack() {
                scope.launch {
                    liftY.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 380f))
                }
            }

            val cardFrameBorder = BorderStroke(
                1.5.dp,
                if (dark) cs.outlineVariant.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.9f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = (bobT - 0.5f) * 10f + liftY.value
                        val pull = (-liftY.value / 700f).coerceIn(0f, 1f)
                        val s = 1f + pull * 0.04f
                        scaleX = s
                        scaleY = s
                    }
                    .pointerInput(navigating) {
                        if (navigating) return@pointerInput
                        var crossedUp = false
                        detectVerticalDragGestures(
                            onDragStart = { crossedUp = false },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                val next = (liftY.value + amount).coerceIn(-420f, 26f)
                                if (!crossedUp && next <= -120f) {
                                    crossedUp = true
                                    haptics.threshold()
                                } else if (crossedUp && next > -100f) {
                                    crossedUp = false
                                }
                                scope.launch { liftY.snapTo(next) }
                            },
                            onDragEnd = {
                                if (!navigating) {
                                    if (liftY.value < -120f) {
                                        haptics.click()
                                        navigating = true
                                        scope.launch {
                                            liftY.animateTo(
                                                -700f,
                                                tween(240, easing = FastOutSlowInEasing)
                                            )
                                            onNavigate("deck_gallery")
                                        }
                                    } else {
                                        springBack()
                                    }
                                }
                            },
                            onDragCancel = { springBack() }
                        )
                    }
                    .clickable {
                        if (!navigating) {
                            haptics.click()
                            onNavigate("deck_gallery")
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Default.KeyboardArrowUp,
                    contentDescription = null,
                    tint = cs.onBackground,
                    modifier = Modifier.graphicsLayer {
                        translationY = (1f - bobT) * 12f
                        alpha = 0.45f + 0.55f * bobT
                    }
                )
                Text(
                    stringResource(R.string.dash_swipe_up),
                    fontSize = 22.sp,
                    fontFamily = InterBlack,
                    fontWeight = FontWeight.Black,
                    color = cs.onBackground
                )
                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val backItem = peekingItems.getOrNull(1) ?: peekingItems.firstOrNull()
                    val frontItem = peekingItems.firstOrNull()

                    Box(
                        modifier = Modifier
                            .size(width = 206.dp, height = 146.dp)
                            .offset(x = (-20).dp, y = 18.dp)
                            .graphicsLayer { rotationZ = -7f }
                            .shadow(8.dp, RoundedCornerShape(CuraDesign.radiusSheet))
                            .clip(RoundedCornerShape(CuraDesign.radiusSheet))
                            .background(cs.surfaceVariant)
                            .border(cardFrameBorder, RoundedCornerShape(CuraDesign.radiusSheet))
                    ) {
                        if (backItem != null) {
                            AsyncImage(
                                model = backItem.uri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(width = 216.dp, height = 156.dp)
                            .offset(x = 18.dp, y = 8.dp)
                            .graphicsLayer { rotationZ = 5f }
                            .shadow(14.dp, RoundedCornerShape(CuraDesign.radiusSheet))
                            .clip(RoundedCornerShape(CuraDesign.radiusSheet))
                            .background(cs.surfaceVariant)
                            .border(cardFrameBorder, RoundedCornerShape(CuraDesign.radiusSheet))
                    ) {
                        if (frontItem != null) {
                            AsyncImage(
                                model = frontItem.uri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        )
    }

    sheetItem?.let { item ->
        ForgottenPhotoSheet(
            item = item,
            onKeep = {
                val kept = item
                KeepSafe.add(context, kept.uri, "Suggestions")
                SuggestionEngine.observe(kept, "kept")
                sheetItem = null
                pickVersion++
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.common_saved_ks),
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        KeepSafe.remove(context, kept.uri)
                        pickVersion++
                        Toast.makeText(context, context.getString(R.string.common_prot_removed_one), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onClean = {
                val candidate = sheetItem
                sheetItem = null
                if (candidate != null) {
                    confirmDelete(listOf(candidate))
                }
            },
            onDismiss = { sheetItem = null }
        )
    }
}

@Composable
private fun MiniFeatureCard(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    Card(
        modifier = modifier
            .fillMaxWidth()
            .bouncyClickable(pressedScale = 0.95f, onClick = onClick),
        shape = RoundedCornerShape(CuraDesign.radiusSheet),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = curaCardBorder()
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(CuraDesign.iconTile)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FeatureItem(
    tile: FeatureTile,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    Card(
        modifier = modifier
            .height(108.dp)
            .bouncyClickable(pressedScale = 0.93f, onClick = onClick),
        shape = RoundedCornerShape(CuraDesign.radiusCardLg),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = curaCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tile.iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    tile.icon,
                    contentDescription = null,
                    tint = tile.iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                tile.title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForgottenPhotoSheet(
    item: MediaItem,
    onKeep: () -> Unit,
    onClean: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CuraDesign.spaceXl)
                .navigationBarsPadding()
        ) {
            AsyncImage(
                model = item.uri,
                contentDescription = item.displayName,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(CuraDesign.radiusSheet)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.family_abandoned),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.dash_photo_meta, item.displayName, humanBytes(item.sizeBytes), relativeDays(item.dateAddedSec)),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.dash_forgotten_body),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.confirm()
                        onKeep()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.common_keep_btn), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        haptics.reject()
                        onClean()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.common_delete_btn), fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

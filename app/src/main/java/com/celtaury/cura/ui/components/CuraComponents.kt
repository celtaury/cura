package com.celtaury.cura.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.celtaury.cura.R
import com.celtaury.cura.core.MediaItem
import com.celtaury.cura.ui.theme.CuraDesign
import com.celtaury.cura.ui.theme.InterBlack
import com.celtaury.cura.ui.theme.LocalCuraDark
import com.celtaury.cura.ui.theme.bouncyClickable

/**
 * Shared card border consistent across every surface in Cura.
 */
@Composable
fun curaCardBorder(alphaMultiplier: Float = 1f): BorderStroke {
    val dark = LocalCuraDark.current
    val baseAlpha = if (dark) 0.28f else 0.36f
    return BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = baseAlpha * alphaMultiplier))
}

/**
 * Unified TopAppBar used across all sub-screens so headers, back buttons,
 * and subtitle hierarchy never drift between screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuraTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    TopAppBar(
        title = {
            Column(modifier = Modifier.padding(start = 4.dp)) {
                Text(
                    text = title,
                    fontFamily = InterBlack,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    color = cs.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            val haptics = rememberCuraHaptics()
            IconButton(
                onClick = {
                    haptics.click()
                    onBack()
                },
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cs.surfaceVariant.copy(alpha = 0.75f))
                    .border(curaCardBorder(0.7f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back_cd),
                    tint = cs.onBackground,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = cs.background,
            scrolledContainerColor = cs.background
        )
    )
}

/**
 * Layered icon badge replacing raw system emojis in empty states,
 * onboarding pages, dialogs, and summary screens.
 */
@Composable
fun CuraHeroBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    size: Dp = 84.dp,
    iconSize: Dp = 38.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor.copy(alpha = 0.42f))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Unified loading screen body.
 */
@Composable
fun CuraLoadingState(
    message: String,
    modifier: Modifier = Modifier,
    subMessage: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(56.dp),
            color = accentColor,
            trackColor = cs.surfaceVariant,
            strokeWidth = 4.dp
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
            textAlign = TextAlign.Center
        )
        if (!subMessage.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subMessage,
                fontSize = 12.sp,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Unified empty / completed / permission-needed screen body.
 */
@Composable
fun CuraStatusState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onTertiaryContainer,
    highlightText: String? = null,
    highlightColor: Color = MaterialTheme.colorScheme.primary,
    primaryLabel: String? = null,
    onPrimaryClick: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CuraHeroBadge(
            icon = icon,
            containerColor = containerColor,
            contentColor = contentColor
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = cs.onBackground,
            textAlign = TextAlign.Center
        )
        if (!highlightText.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = highlightText,
                fontFamily = InterBlack,
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                color = highlightColor,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (primaryLabel != null && onPrimaryClick != null) {
            val haptics = rememberCuraHaptics()
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    haptics.click()
                    onPrimaryClick()
                },
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(CuraDesign.controlHeight),
                shape = CircleShape
            ) {
                Text(primaryLabel, fontWeight = FontWeight.Bold)
            }
        }
        if (secondaryLabel != null && onSecondaryClick != null) {
            val haptics = rememberCuraHaptics()
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = {
                haptics.click()
                onSecondaryClick()
            }) {
                Text(secondaryLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Shared media thumbnail supporting images, videos (with play indicator),
 * audio files, and generic/APK documents with clean extension chips.
 */
@Composable
fun CuraMediaThumb(
    item: MediaItem,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    cornerRadius: Dp = 14.dp,
    onClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    val shape = RoundedCornerShape(cornerRadius)
    val isImage = item.mime.startsWith("image/")
    val isVideo = item.mime.startsWith("video/")
    val isAudio = item.mime.startsWith("audio/")

    val baseMod = modifier
        .size(size)
        .clip(shape)
        .then(
            if (onClick != null) Modifier.clickable {
                haptics.click()
                onClick()
            } else Modifier
        )

    when {
        isImage || isVideo -> {
            Box(modifier = baseMod.background(cs.surfaceVariant)) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (isVideo) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        isAudio -> {
            Box(
                modifier = baseMod.background(cs.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.AudioFile,
                    contentDescription = item.displayName,
                    tint = cs.onSecondaryContainer,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }
        else -> {
            val ext = item.displayName.substringAfterLast('.', "").uppercase().take(4)
            Box(
                modifier = baseMod.background(cs.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (ext.length in 2..4) {
                    Text(
                        text = ext,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurfaceVariant
                    )
                } else {
                    Icon(
                        Icons.Default.Description,
                        contentDescription = item.displayName,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(size * 0.46f)
                    )
                }
            }
        }
    }
}

/**
 * Shared floating pill bottom bar for queue-based list screens.
 */
@Composable
fun CuraFloatingActionBar(
    title: String,
    subtitle: String,
    isQueueActive: Boolean,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    primaryIcon: ImageVector? = null,
    primaryEnabled: Boolean = true,
    leadingActions: @Composable RowScope.() -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .shadow(12.dp, CircleShape),
        shape = CircleShape,
        color = cs.surface,
        border = curaCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isQueueActive) cs.error else cs.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = cs.onSurfaceVariant
                )
            }
            leadingActions()
            val haptics = rememberCuraHaptics()
            Button(
                onClick = {
                    haptics.click()
                    onPrimaryClick()
                },
                enabled = primaryEnabled,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isQueueActive) cs.error else cs.primary
                )
            ) {
                if (primaryIcon != null) {
                    Icon(
                        imageVector = primaryIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = primaryLabel,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Consistent clickable navigation row with an optional leading icon tile.
 */
@Composable
fun CuraMenuRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconBg: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .bouncyClickable(pressedScale = 0.97f, onClick = onClick),
        shape = RoundedCornerShape(CuraDesign.radiusCard),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = curaCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = cs.onSurfaceVariant
            )
        }
    }
}

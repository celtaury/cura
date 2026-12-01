package com.celtaury.cura.ui.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.celtaury.cura.R
import com.celtaury.cura.core.MediaItem
import com.celtaury.cura.core.humanBytes
import com.celtaury.cura.core.relativeDays
import com.celtaury.cura.ui.components.CuraMediaThumb
import com.celtaury.cura.ui.components.curaCardBorder
import com.celtaury.cura.ui.components.rememberCuraHaptics
import com.celtaury.cura.ui.theme.CuraDesign

/**
 * List mode for the scanner-backed decks (Batch H) — Large Files first.
 * Same state as the deck (queue of URIs to clean, KeepSafe for keeps), a
 * different body: scannable rows instead of one big card. The toggle lives
 * in the tool's top bar ([ViewModeToggle]).
 *
 * Batch K: rows judge with THE shared gesture now ([SwipeActionItem]) —
 * swipe left queues / un-queues, swipe right keeps safe, tap previews —
 * exactly like the Social Cleaner, everywhere.
 *
 * Row semantics mirror the deck gestures exactly:
 *   · Keep → KeepSafe (the deck keeps skipping kept items after a reload);
 *   · Clean → queue toggle; queued rows carry a chip so the choice is loud;
 *   · Confirm & Clean runs the same confirm sheet as the deck's summary.
 */
@Composable
fun DeckListMode(
    items: List<MediaItem>,
    queuedUris: Set<String>,
    onKeep: (MediaItem) -> Unit,
    onToggleQueue: (MediaItem) -> Unit,
    onConfirm: () -> Unit,
    onPreview: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    // 1.0.3 (user report: "swiping a card into keep safe and then switching
    // to list mode, the previous image keep-safed still present there"):
    // the caller hands in every KeepSafe'd URI (deck swipes + past sessions)
    // and those rows leave the list.
    hiddenUris: Set<String> = emptySet(),
    // 1.0.3 (user report: "also it lack the undo button"): list mode shares
    // the deck's single-step undo.
    canUndo: Boolean = false,
    onUndo: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    var keptUris by remember { mutableStateOf(setOf<String>()) }
    val shown = items.filter {
        val uri = it.uri.toString()
        uri !in hiddenUris && (uri !in keptUris || uri in queuedUris)
    }
    val queuedCount = shown.count { it.uri.toString() in queuedUris }
    val queuedBytes = shown.filter { it.uri.toString() in queuedUris }.sumOf { it.sizeBytes }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.list_header_shown, shown.size, humanBytes(shown.sumOf { it.sizeBytes })),
                fontSize = 12.sp,
                color = cs.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (queuedCount > 0)
                    stringResource(R.string.list_header_queued, queuedCount, humanBytes(queuedBytes))
                else "",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = cs.error
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 16.dp, vertical = 4.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(shown, key = { it.uri.toString() }) { item ->
                SwipeActionItem(
                    isQueued = item.uri.toString() in queuedUris,
                    onSwipeLeft = { onToggleQueue(item) },
                    onSwipeRight = {
                        keptUris = keptUris + item.uri.toString()
                        onKeep(item)
                    }
                ) {
                    ListModeRow(
                        item = item,
                        queued = item.uri.toString() in queuedUris,
                        kept = item.uri.toString() in keptUris,
                        onPreview = { onPreview(item) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onUndo != null) {
                OutlinedButton(
                    onClick = {
                        haptics.click()
                        onUndo()
                    },
                    enabled = canUndo,
                    shape = CircleShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 14.dp, vertical = 10.dp
                    )
                ) {
                    Text(stringResource(R.string.common_btn_undo), fontSize = 12.sp)
                }
            }
            OutlinedButton(
                onClick = {
                    haptics.click()
                    val uris = shown.map { it.uri.toString() }.toSet()
                    val allQueued = uris.isNotEmpty() && uris.all { it in queuedUris }
                    shown.forEach { item ->
                        val q = item.uri.toString() in queuedUris
                        if (allQueued && q) onToggleQueue(item)
                        if (!allQueued && !q) onToggleQueue(item)
                    }
                },
                enabled = shown.isNotEmpty(),
                shape = CircleShape,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 14.dp, vertical = 10.dp
                )
            ) {
                Text(
                    stringResource(
                        if (shown.isNotEmpty() && shown.all { it.uri.toString() in queuedUris })
                            R.string.common_clear_queue else R.string.common_queue_all
                    ),
                    fontSize = 12.sp
                )
            }
            Button(
                onClick = {
                    haptics.click()
                    onConfirm()
                },
                enabled = queuedCount > 0,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.errorContainer,
                    contentColor = cs.onErrorContainer
                )
            ) {
                Text(
                    stringResource(R.string.list_confirm_n, queuedCount, humanBytes(queuedBytes)),
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ListModeRow(
    item: MediaItem,
    queued: Boolean,
    kept: Boolean,
    onPreview: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    val shape = RoundedCornerShape(CuraDesign.radiusCard)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surface)
            .border(curaCardBorder(), shape)
            .clickable {
                haptics.click()
                onPreview()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CuraMediaThumb(item = item, size = 56.dp, cornerRadius = 14.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.displayName, maxLines = 1, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.deck_card_meta, humanBytes(item.sizeBytes), relativeDays(item.dateAddedSec)),
                fontSize = 12.sp,
                color = cs.onSurfaceVariant
            )
            if (queued || kept) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(if (kept) R.string.list_chip_kept else R.string.list_chip_queued),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = if (kept) cs.onTertiaryContainer else cs.onErrorContainer,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (kept) cs.tertiaryContainer else cs.errorContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

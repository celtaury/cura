package com.celtaury.cura.ui.deck

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.celtaury.cura.core.DeckPrefs
import com.celtaury.cura.core.DonationPrefs
import com.celtaury.cura.core.KeepSafe
import com.celtaury.cura.core.MediaItem
import com.celtaury.cura.core.PhotoMind
import com.celtaury.cura.core.PermissionGate
import com.celtaury.cura.core.SavedStats
import com.celtaury.cura.core.Scanner
import com.celtaury.cura.core.SuggestionEngine
import com.celtaury.cura.core.CompressResult
import com.celtaury.cura.core.compressImage
import com.celtaury.cura.core.humanBytes
import com.celtaury.cura.core.monthLabelOf
import com.celtaury.cura.core.relativeDays
import com.celtaury.cura.core.rememberConfirmableDelete
import com.celtaury.cura.core.RemindersPrefs
import com.celtaury.cura.ui.components.CuraHeroBadge
import com.celtaury.cura.ui.components.CuraLoadingState
import com.celtaury.cura.ui.components.CuraMediaThumb
import com.celtaury.cura.ui.components.CuraStatusState
import com.celtaury.cura.ui.components.CuraTopBar
import com.celtaury.cura.ui.components.curaCardBorder
import com.celtaury.cura.ui.components.rememberCuraHaptics
import com.celtaury.cura.ui.preview.MediaPreviewDialog
import com.celtaury.cura.ui.theme.CuraDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.celtaury.cura.R

private class DeckSpec(
    val titleRes: Int,
    val subtitleRes: Int,
    val loader: (suspend (Context) -> List<MediaItem>)? = null
)

/** One judged card in the in-memory undo trail (newest last). */
private data class DeckDecision(
    val item: MediaItem,
    val action: String,
    /** Whole burst judged with one swipe (empty = a single card). */
    val group: List<MediaItem> = emptyList(),
    /** Batch L "mixed": the burst picker split one group into keeps + deletes. */
    val keptUris: Set<String> = emptySet(),
    val queuedUris: Set<String> = emptySet()
)

/**
 * 1.0.3 (user report: "the undo does not work if we switched month"): the
 * undo history now persists per deck (DeckPrefs raw JSON) — leaving via the
 * month gate's "Later", or a process death mid-deck, no longer kills the
 * Undo button. Entries re-hydrate against the freshly loaded items; any
 * decision whose item no longer scans (deleted, trashed) is dropped.
 */
private fun historyToJson(history: List<DeckDecision>): String? {
    if (history.isEmpty()) return null
    val arr = org.json.JSONArray()
    history.forEach { d ->
        arr.put(
            org.json.JSONObject().apply {
                put("uri", d.item.uri.toString())
                put("action", d.action)
                put("group", org.json.JSONArray(d.group.map { it.uri.toString() }))
                put("kept", org.json.JSONArray(d.keptUris.toList()))
                put("queued", org.json.JSONArray(d.queuedUris.toList()))
            }
        )
    }
    return arr.toString()
}

private fun historyFromJson(raw: String, byUri: Map<String, MediaItem>): List<DeckDecision> =
    runCatching {
        val arr = org.json.JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val item = byUri[o.optString("uri")] ?: return@mapNotNull null
            val uris = { key: String ->
                o.optJSONArray(key)?.let { ja ->
                    (0 until ja.length()).mapNotNull { ja.optString(it) }
                } ?: emptyList()
            }
            DeckDecision(
                item = item,
                action = o.optString("action", "queued"),
                group = uris("group").mapNotNull { byUri[it] },
                keptUris = uris("kept").toSet(),
                queuedUris = uris("queued").toSet()
            )
        }
    }.getOrDefault(emptyList())

/**
 * Route → deck registry. Every deck is scanner-backed; the eleven
 * never-navigated memory-backed routes (deck_qc_all, deck_soc_*, …) were
 * removed in Batch F — they could only ever render an empty deck.
 */
private val deckSpecs = mapOf(
    "deck_gallery" to DeckSpec(R.string.deck_gallery_title, R.string.deck_gallery_subtitle) { Scanner.galleryDeck(it) },
    "deck_oldmedia" to DeckSpec(R.string.deck_oldmedia_title, R.string.deck_oldmedia_subtitle) { Scanner.oldMedia(it) }
)

/** Entry used by MainActivity for every "deck_" route. */
@Composable
fun DeckFlowForRoute(route: String, onBack: () -> Unit) {
    val spec = deckSpecs[route] ?: DeckSpec(R.string.deck_fb_title, R.string.deck_fb_subtitle)
    DeckFlow(
        route = route,
        title = stringResource(spec.titleRes),
        subtitle = stringResource(spec.subtitleRes),
        loader = spec.loader,
        onBack = onBack
    )
}

/** Public entry for tool screens that own their scan (Large Files, Old Screenshots). */
@Composable
fun DeckFlow(
    route: String,
    title: String,
    subtitle: String,
    loader: (suspend (Context) -> List<MediaItem>)?,
    onBack: () -> Unit
) {
    PermissionGate(
        title = title,
        description = stringResource(R.string.deck_perm_desc)
    ) {
        DeckContent(
            route = route,
            title = title,
            subtitle = subtitle,
            loader = loader,
            onBack = onBack
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckContent(
    route: String,
    title: String,
    subtitle: String,
    loader: (suspend (Context) -> List<MediaItem>)?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val haptics = rememberCuraHaptics()

    var allItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    val isMonthlyDeck = route != "large_files"
    val monthBuckets = remember(allItems, isMonthlyDeck) {
        if (!isMonthlyDeck) {
            emptyList()
        } else {
            val byKey = LinkedHashMap<String, MutableList<MediaItem>>()
            allItems.forEach { m ->
                byKey.getOrPut(Scanner.monthKeyOf(m)) { mutableListOf() }.add(m)
            }
            byKey.entries.sortedBy { it.key }
                .map { (k, list) -> k to list.toList() }
        }
    }
    var activeMonthKey by remember { mutableStateOf<String?>(null) }
    val items = remember(allItems, monthBuckets, activeMonthKey, isMonthlyDeck) {
        if (isMonthlyDeck) {
            monthBuckets.firstOrNull { it.first == activeMonthKey }?.second ?: emptyList()
        } else {
            allItems
        }
    }
    val itemIndexByUri = remember(items) {
        items.withIndex().associate { (i, m) -> m.uri.toString() to i }
    }
    var loading by remember { mutableStateOf(true) }
    var index by remember { mutableStateOf(0) }
    var queue by remember { mutableStateOf(listOf<MediaItem>()) }
    var phase by remember { mutableStateOf("loading") } // deck / summary / done / empty
    var history by remember { mutableStateOf(listOf<DeckDecision>()) }
    var resumedAt by remember { mutableStateOf(-1) }
    var previewItem by remember { mutableStateOf<MediaItem?>(null) }
    var sessionSaved by remember { mutableStateOf(0L) }
    var allTimeSaved by remember { mutableStateOf(0L) }
    var pickerOpen by remember { mutableStateOf(false) }
    // 1.0.3: list mode hides KeepSafe'd files (deck swipes, past sessions,
    // and list swipes). Refreshed by undo() so an undone keep reappears.
    var listKeptHide by remember { mutableStateOf(KeepSafe.all(context)) }
    // Batch L: the burst stack currently open in the keep-picker (null = closed).
    var pickingBurst by remember { mutableStateOf<List<MediaItem>?>(null) }
    // 1.0.1 (user report: keep marks vanished on reopen): the picker's keep
    // verdicts survive close/reopen within the session — keyed by the
    // burst's representative uri. Cleared when the verdict is applied.
    val burstKeepPrefs = remember { mutableStateMapOf<String, Set<String>>() }

    // Per-month slices of the deck (#7): every calendar month in the deck
    // stays reachable in MonthSidebar (all years, never truncated).
    val monthSlices = remember(allItems, monthBuckets, isMonthlyDeck) {
        if (isMonthlyDeck) {
            monthBuckets.map { (k, list) -> MonthSlice(k, list.indices.toList()) }
        } else {
            val byKey = LinkedHashMap<String, MutableList<Int>>()
            allItems.forEachIndexed { i, m ->
                byKey.getOrPut(Scanner.monthKeyOf(m)) { mutableListOf() }.add(i)
            }
            byKey.entries.sortedBy { it.key }
                .map { (k, idxs) -> MonthSlice(k, idxs.toList()) }
        }
    }

    // Burst groups (Batch H, gallery deck): uri → the burst it belongs to.
    // Scoped to the ACTIVE month so look-alike dHash budgets never burn out
    // on older years and skip recent months.
    var burstIndex by remember { mutableStateOf<Map<String, List<MediaItem>>>(emptyMap()) }

    // Month-end gate (Batch H): the month key that was just finished, or
    // null while no gate is showing.
    var monthGate by remember { mutableStateOf<String?>(null) }

    // List ⇄ deck view (Batch H): Large Files can be judged as rows too.
    var deckView by remember { mutableStateOf(DeckPrefs.isDeck(context, route)) }

    // ── load: scanner-backed or memory-backed, then resume position + queue ──
    LaunchedEffect(route) {
        val loaded = withContext(Dispatchers.IO) {
            loader?.invoke(context)
                ?.filter { !KeepSafe.contains(context, it.uri) }
                ?: emptyList()
        }
        val savedIndex = DeckPrefs.index(context, route)
        val savedQueueUris = DeckPrefs.queue(context, route).toSet()
        val restoredQueue = loaded.filter { it.uri.toString() in savedQueueUris }
        val byUri = loaded.associateBy { it.uri.toString() }

        if (isMonthlyDeck) {
            val buckets = LinkedHashMap<String, MutableList<MediaItem>>().apply {
                loaded.forEach { m -> getOrPut(Scanner.monthKeyOf(m)) { mutableListOf() }.add(m) }
            }.entries.sortedBy { it.key }.map { (k, list) -> k to list.toList() }

            val savedMonth = DeckPrefs.month(context, route)
            val savedUri = DeckPrefs.resumeUri(context, route)

            var targetBucketIdx = if (savedMonth != null) {
                buckets.indexOfFirst { it.first == savedMonth }
            } else -1
            var targetIdx = 0

            if (targetBucketIdx >= 0) {
                val bItems = buckets[targetBucketIdx].second
                val byResumeUri = savedUri?.let { u ->
                    bItems.indexOfFirst { it.uri.toString() == u }
                } ?: -1
                if (byResumeUri >= 0) {
                    targetIdx = byResumeUri
                } else if (savedIndex >= bItems.size && targetBucketIdx + 1 < buckets.size) {
                    targetBucketIdx += 1
                    targetIdx = 0
                } else {
                    targetIdx = savedIndex.coerceIn(0, bItems.size)
                }
            } else if (buckets.isNotEmpty()) {
                val legacyItem = loaded.getOrNull(savedIndex)
                if (legacyItem != null) {
                    val mKey = Scanner.monthKeyOf(legacyItem)
                    val bIdx = buckets.indexOfFirst { it.first == mKey }.coerceAtLeast(0)
                    targetBucketIdx = bIdx
                    val bItems = buckets[bIdx].second
                    targetIdx = bItems.indexOfFirst { it.uri == legacyItem.uri }.coerceAtLeast(0)
                } else if (savedIndex >= loaded.size && loaded.isNotEmpty()) {
                    targetBucketIdx = buckets.lastIndex
                    targetIdx = buckets.last().second.size
                } else {
                    targetBucketIdx = 0
                    targetIdx = 0
                }
            }

            val resolvedBucket = buckets.getOrNull(targetBucketIdx)
            val initialItems = resolvedBucket?.second ?: emptyList()
            val groups = if (route == "deck_gallery" && initialItems.isNotEmpty()) {
                PhotoMind.burstGroupsOf(context, initialItems)
            } else {
                emptyList()
            }

            activeMonthKey = resolvedBucket?.first
            index = targetIdx
            queue = restoredQueue
            history = DeckPrefs.historyRaw(context, route)
                ?.let { historyFromJson(it, byUri) }
                ?: emptyList()
            allItems = loaded
            burstIndex = groups
                .flatMap { g -> g.map { m -> m.uri.toString() to g } }
                .toMap()
            resumedAt = if (targetIdx in 1 until initialItems.size) targetIdx else -1
            loading = false
            phase = when {
                loaded.isEmpty() -> "empty"
                resolvedBucket == null || targetIdx >= initialItems.size ->
                    if (queue.isNotEmpty()) "summary" else "empty"
                else -> "deck"
            }
        } else {
            index = savedIndex.coerceIn(0, loaded.size)
            queue = restoredQueue
            // 1.0.3: undo survives exits (the month gate's "Later", recents).
            history = DeckPrefs.historyRaw(context, route)
                ?.let { historyFromJson(it, byUri) }
                ?: emptyList()
            allItems = loaded
            burstIndex = emptyMap()
            resumedAt = if (savedIndex in 1 until loaded.size) savedIndex else -1
            loading = false
            phase = when {
                loaded.isEmpty() -> "empty"
                index >= loaded.size -> if (queue.isNotEmpty()) "summary" else "empty"
                else -> "deck"
            }
        }
    }

    // Recompute bursts whenever the user switches to a different month in deck_gallery.
    LaunchedEffect(route, activeMonthKey, items, loading) {
        if (!loading && route == "deck_gallery") {
            burstIndex = if (items.isNotEmpty()) {
                PhotoMind.burstGroupsOf(context, items)
                    .flatMap { g -> g.map { m -> m.uri.toString() to g } }
                    .toMap()
            } else {
                emptyMap()
            }
        }
    }

    LaunchedEffect(phase) {
        if (phase == "done") {
            allTimeSaved = withContext(Dispatchers.IO) { SavedStats.savedBytes(context) }
            // Batch M: a finished clean session counts toward the one-time
            // donation prompt (shows after the 2nd completed session).
            DonationPrefs.noteSessionDone(context)
            RemindersPrefs.noteSessionDone(context)
        }
    }

    fun persist(
        targetMonthKey: String? = activeMonthKey,
        targetIndex: Int = index,
        targetItems: List<MediaItem> = if (isMonthlyDeck) {
            monthBuckets.firstOrNull { it.first == targetMonthKey }?.second ?: emptyList()
        } else {
            allItems
        }
    ) {
        DeckPrefs.setIndex(context, route, targetIndex)
        DeckPrefs.setQueue(context, route, queue.map { it.uri.toString() })
        DeckPrefs.setHistoryRaw(context, route, historyToJson(history))
        if (isMonthlyDeck) {
            DeckPrefs.setMonth(context, route, targetMonthKey)
            DeckPrefs.setResumeUri(
                context,
                route,
                targetItems.getOrNull(targetIndex)?.uri?.toString()
            )
        }
    }

    fun advanceDeck(nextIndex: Int) {
        if (!isMonthlyDeck) {
            index = nextIndex
            persist(targetIndex = nextIndex)
            phase = if (index >= items.size) {
                if (queue.isNotEmpty()) "summary" else "empty"
            } else "deck"
            return
        }
        if (nextIndex < items.size) {
            index = nextIndex
            persist(targetMonthKey = activeMonthKey, targetIndex = nextIndex)
            phase = "deck"
        } else {
            val curPos = monthBuckets.indexOfFirst { it.first == activeMonthKey }
            val nextBucket = if (curPos >= 0) monthBuckets.getOrNull(curPos + 1) else null
            if (nextBucket != null) {
                monthGate = activeMonthKey
                activeMonthKey = nextBucket.first
                index = 0
                resumedAt = -1
                persist(
                    targetMonthKey = nextBucket.first,
                    targetIndex = 0,
                    targetItems = nextBucket.second
                )
                phase = "deck"
            } else {
                index = nextIndex
                persist(targetMonthKey = activeMonthKey, targetIndex = nextIndex)
                phase = if (queue.isNotEmpty()) "summary" else "empty"
            }
        }
    }

    fun decide(item: MediaItem, action: String) {
        // Same-card double-fire guard: during the 230 ms fly-off the gesture
        // is still live on the old card, and a preview tap can race a swipe —
        // a second decide() for the card already being judged would advance
        // the index twice and, before the dedupe below, put the same URI
        // twice into a LazyRow keyed by URI (an instant Compose crash).
        // One card, one decision per visit — a legit re-decide always passes
        // through undo() first, which pops the matching history entry.
        if (history.lastOrNull()?.item?.uri == item.uri) return
        // Burst grouping (Batch H): one swipe judges every still-pending
        // shot of the burst the current card belongs to. All members share
        // the verdict; undo rewinds the whole burst as one decision.
        val burst = burstIndex[item.uri.toString()]
            ?.filter { m -> (itemIndexByUri[m.uri.toString()] ?: -1) >= index }
            ?.sortedBy { m -> itemIndexByUri[m.uri.toString()] ?: Int.MAX_VALUE }
            .orEmpty()
        // Batch M hotfix: a burst is never bulk-cleaned by ONE action — a
        // Clean button or a list row lands here too, and one misflick must
        // not queue a whole shoot (or a trip) for deletion. The keep-picker
        // decides what survives; Keep stays group-wide (the safe direction).
        if (action == "queued" && burst.size > 1) {
            pickingBurst = burst
            return
        }
        val members = if (burst.size > 1) burst else listOf(item)
        for (m in members) {
            if (m.uri != item.uri) SuggestionEngine.observe(m, action)
            if (action == "kept") {
                KeepSafe.add(context, m.uri)
            } else if (queue.none { it.uri == m.uri }) {
                queue = queue + m
            }
        }
        history = history + DeckDecision(item, action, if (burst.size > 1) burst else emptyList())
        val nextIndex = members.maxOf { m -> (itemIndexByUri[m.uri.toString()] ?: index) + 1 }
        advanceDeck(nextIndex)
    }

    fun undo() {
        if (history.isEmpty()) return
        // Single-card undo: every tap rewinds EXACTLY ONE decision — the
        // newest. Tap again to step back another card. No volley grouping:
        // one action, one undo, fully predictable.
        val last = history.last()
        // Batch H: a burst judgement is ONE decision covering every member.
        val members = last.group.ifEmpty { listOf(last.item) }
        if (last.action == "mixed") {
            // Batch L: the burst picker split ONE group into keeps and deletes
            // — rewind each member to its own side of the verdict.
            for (m in members) {
                when {
                    m.uri.toString() in last.keptUris -> KeepSafe.remove(context, m.uri)
                    m.uri.toString() in last.queuedUris ->
                        queue = queue.filterNot { it.uri == m.uri }
                }
            }
        } else for (m in members) {
            if (last.action == "queued" || last.action == "compressed") {
                queue = queue.filterNot { it.uri == m.uri }
            } else {
                KeepSafe.remove(context, m.uri)
            }
        }
        val targetMonthKey = if (isMonthlyDeck) Scanner.monthKeyOf(last.item) else activeMonthKey
        val targetItems = if (isMonthlyDeck) {
            monthBuckets.firstOrNull { it.first == targetMonthKey }?.second ?: items
        } else {
            allItems
        }
        val targetIdx = members.mapNotNull { m ->
            val u = m.uri.toString()
            targetItems.indexOfFirst { it.uri.toString() == u }.takeIf { it >= 0 }
        }.minOrNull() ?: 0
        if (isMonthlyDeck) activeMonthKey = targetMonthKey
        monthGate = null
        index = targetIdx
        history = history.dropLast(1)
        persist(targetMonthKey = targetMonthKey, targetIndex = targetIdx, targetItems = targetItems)
        phase = "deck"
        // 1.0.3: an undone keep must REAPPEAR in list mode.
        listKeptHide = KeepSafe.all(context)
        scope.launch {
            snack.showSnackbar(context.getString(R.string.deck_back_one))
        }
    }

    // Summary "Confirm & Clean" routes through the same in-app confirm sheet
    // as every other flow — thumbnails + size before the system dialog.
    val confirmDelete = rememberConfirmableDelete(onCleaned = { cleaned ->
        // `cleaned` is what Android ACTUALLY deleted — a half-denied batch
        // must not credit the denied bytes or clear a queue still holding them.
        val bytes = cleaned.sumOf { it.sizeBytes }
        SavedStats.addClean(context, bytes)
        sessionSaved += bytes
        val grantedUris = cleaned.map { it.uri }.toSet()
        queue = queue.filterNot { it.uri in grantedUris }
        if (queue.isEmpty()) {
            DeckPrefs.clear(context, route)
            phase = "done"
        } else {
            persist()          // denied items stay queued for another confirm
            phase = "summary"
        }
    })

    // Mid-deck purge: tap the queued pill → confirm sheet → blast, keep judging.
    val purge = rememberConfirmableDelete(onCleaned = { cleaned ->
        val bytes = cleaned.sumOf { it.sizeBytes }
        val count = cleaned.size
        SavedStats.addClean(context, bytes)
        sessionSaved += bytes
        val grantedUris = cleaned.map { it.uri }.toSet()
        queue = queue.filterNot { it.uri in grantedUris }
        val currentUri = items.getOrNull(index)?.uri
        val updatedAll = allItems.filterNot { it.uri in grantedUris }
        allItems = updatedAll
        if (isMonthlyDeck && currentUri != null && currentUri !in grantedUris) {
            val remainingInMonth = updatedAll.filter { Scanner.monthKeyOf(it) == activeMonthKey }
            val newIdx = remainingInMonth.indexOfFirst { it.uri == currentUri }
            if (newIdx >= 0) index = newIdx
        } else if (!isMonthlyDeck && currentUri != null && currentUri !in grantedUris) {
            val newIdx = updatedAll.indexOfFirst { it.uri == currentUri }
            if (newIdx >= 0) index = newIdx
        }
        history = emptyList()
        DeckPrefs.setHistoryRaw(context, route, null)
        DeckPrefs.setQueue(context, route, queue.map { it.uri.toString() })
        scope.launch {
            snack.showSnackbar(
                context.resources.getQuantityString(R.plurals.common_purged_n, count, count, humanBytes(bytes))
            )
        }
    })

    // Batch L: burst picker verdict — one group, two fates. Keeps land in
    // Keep Safe immediately; deletes join the queue and open THE SAME
    // confirm sheet as every other delete in the app (the safety retreat
    // holds: nothing leaves the device without the thumbnail sheet).
    fun applyBurstPick(members: List<MediaItem>, keep: List<MediaItem>) {
        val rep = members.first()
        var deletes: List<MediaItem> = emptyList()
        if (history.lastOrNull()?.item?.uri != rep.uri) {
            val keepUris = keep.map { it.uri.toString() }.toSet()
            deletes = members.filter { it.uri.toString() !in keepUris }
            keep.forEach { KeepSafe.add(context, it.uri) }
            for (m in deletes) {
                if (queue.none { it.uri == m.uri }) queue = queue + m
            }
            history = history + DeckDecision(
                rep, "mixed", members,
                keepUris, deletes.map { it.uri.toString() }.toSet()
            )
            val nextIndex = members.maxOf { m -> (itemIndexByUri[m.uri.toString()] ?: index) + 1 }
            advanceDeck(nextIndex)
        }
        pickingBurst = null
        burstKeepPrefs.remove(members.first().uri.toString())
        if (deletes.isNotEmpty()) purge(deletes)
    }

    // 1.0.1 (user request: "compress button on all deck mode — more granular
    // control"): compress THIS photo into Pictures/Cura Compressed and queue
    // the ORIGINAL for the normal confirm-sheet delete — the gallery ends up
    // with the light copy instead of the heavy one. Undo rewinds the
    // queueing; the copy is a real file and stays. Bursts keep using the
    // picker; the button hides on them.
    var compressingUri by remember { mutableStateOf<String?>(null) }
    fun compressCurrent(item: MediaItem) {
        if (compressingUri != null) return
        compressingUri = item.uri.toString()
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                compressImage(context, item, 75, 1600)
            }
            compressingUri = null
            when (res) {
                is CompressResult.Done -> {
                    if (history.lastOrNull()?.item?.uri != item.uri) {
                        queue = queue + item
                        history = history + DeckDecision(item, "compressed")
                        advanceDeck(index + 1)
                    }
                    snack.showSnackbar(
                        context.getString(R.string.deck_comp_saved, humanBytes(res.savedBytes))
                    )
                }
                CompressResult.AlreadySmall ->
                    snack.showSnackbar(context.getString(R.string.deck_comp_small))
                is CompressResult.Failed ->
                    snack.showSnackbar(context.getString(R.string.deck_comp_fail))
            }
        }
    }

    // First-run coach marks (Batch C): teach the three gestures once, ever.
    var showCoach by remember { mutableStateOf(!DeckPrefs.coachDone(context)) }
    if (showCoach && phase == "deck") {
        DeckCoachMarks(onDone = {
            showCoach = false
            DeckPrefs.setCoachDone(context)
        })
    }

    Scaffold(
        containerColor = cs.background,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            Column {
                CuraTopBar(
                    title = title,
                    subtitle = subtitle,
                    onBack = onBack,
                    actions = {
                        if (phase == "deck" && monthSlices.isNotEmpty()) {
                            IconButton(onClick = {
                                haptics.click()
                                pickerOpen = true
                            }) {
                                Icon(
                                    Icons.Default.CalendarMonth,
                                    contentDescription = stringResource(R.string.deck_jump_month)
                                )
                            }
                        }
                        if (route == "large_files" && phase == "deck") {
                            ViewModeToggle(route = "large_files") { deckView = it }
                        }
                    }
                )
                if (phase == "deck" && items.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LinearProgressIndicator(
                            progress = { index.toFloat() / items.size },
                            modifier = Modifier.weight(1f),
                            color = cs.primary,
                            trackColor = cs.surfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            (if (queue.isNotEmpty())
                                stringResource(R.string.common_counter_q, index + 1, items.size, queue.size)
                            else
                                stringResource(R.string.common_counter, index + 1, items.size)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant
                        )
                    }
                    if (monthSlices.isNotEmpty()) {
                        val curKey = if (isMonthlyDeck) {
                            activeMonthKey
                        } else {
                            items.getOrNull(index)?.let { Scanner.monthKeyOf(it) }
                        }
                        val curSlice = monthSlices.firstOrNull { s -> s.key == curKey }
                        val curLeft = if (isMonthlyDeck) {
                            (items.size - index).coerceAtLeast(0)
                        } else {
                            curSlice?.indexes?.count { p -> p >= index } ?: 0
                        }
                        val curLabel = curSlice?.let { s -> monthLabelOf(s.key) } ?: ""
                        Row(
                            modifier = Modifier
                                .padding(start = 20.dp, top = 6.dp)
                                .clip(CircleShape)
                                .background(cs.surfaceVariant)
                                .border(curaCardBorder(0.7f), CircleShape)
                                .clickable {
                                    haptics.click()
                                    pickerOpen = true
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.deck_month_pill, curLabel, curLeft),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    ) { padding ->
        when (phase) {
            "loading" -> CuraLoadingState(
                message = stringResource(R.string.deck_loading),
                modifier = Modifier.padding(padding)
            )

            "empty" -> CuraStatusState(
                icon = Icons.Default.CheckCircle,
                title = if (sessionSaved > 0L) stringResource(R.string.common_deck_cleared) else stringResource(R.string.common_all_clean),
                subtitle = stringResource(R.string.common_nothing_left),
                modifier = Modifier.padding(padding),
                primaryLabel = stringResource(R.string.common_back_home),
                onPrimaryClick = onBack
            )

            "deck" -> if (!deckView && route == "large_files") {
                // Large Files list mode (Batch H): same queue & confirm
                // state as the deck, scannable rows instead of the card.
                Box(modifier = Modifier.padding(padding)) {
                    DeckListMode(
                        items = items,
                        queuedUris = queue.map { it.uri.toString() }.toSet(),
                        // 1.0.3: keep-safed files (deck swipes, past sessions)
                        // leave the list — plus undo, which the list lacked.
                        hiddenUris = listKeptHide,
                        canUndo = history.isNotEmpty(),
                        onUndo = ::undo,
                        onKeep = { item ->
                            KeepSafe.add(context, item.uri)
                            listKeptHide = listKeptHide + item.uri.toString()
                        },
                        onToggleQueue = { item ->
                            queue = if (queue.any { it.uri == item.uri }) {
                                queue.filterNot { it.uri == item.uri }
                            } else {
                                queue + item
                            }
                            persist()
                        },
                        onConfirm = { confirmDelete(queue) },
                        onPreview = { previewItem = it }
                    )
                }
            } else {
                // H fix: the deck phase applies the FULL scaffold padding —
                // bottom-only padding let the deck measure the space behind
                // the top bar too, so the card centered over the wrong
                // region: it rode up under the progress bar and pooled all
                // its slack above the buttons (0.9.10 screenshots).
                Box(modifier = Modifier.padding(padding)) {
                    DeckPhase(
                        items = items,
                        index = index,
                        queueSize = queue.size,
                        resumedAt = resumedAt,
                        canUndo = history.isNotEmpty(),
                        burstIndex = burstIndex,
                        onSwipeUp = if (monthSlices.isNotEmpty()) ({ pickerOpen = true }) else null,
                        onOpenBurstPick = { pickingBurst = it },
                        onDecide = ::decide,
                        onUndo = ::undo,
                        onPreview = { previewItem = it },
                        onPurge = { purge(queue) },
                        compressing = items.getOrNull(index)
                            ?.let { compressingUri == it.uri.toString() } ?: false,
                        onCompress = { items.getOrNull(index)?.let { compressCurrent(it) } }
                    )
                }
            }

            "summary" -> Box(
                modifier = Modifier.padding(padding)
            ) {
                SummaryPhase(
                    queued = queue,
                    onConfirm = { confirmDelete(queue) },
                    onLater = onBack
                )
            }

            "done" -> DonePhase(
                sessionSaved = sessionSaved,
                allTimeSaved = allTimeSaved,
                onBack = onBack
            )
        }
    }

    previewItem?.let { item ->
        // Quick Look-style preview for EVERY mime — videos play inline now.
        // Its quick actions map to deck semantics — "Queue Delete" acts as
        // swipe left, "Keep Safe" as swipe right, so undo/history stay in sync.
        MediaPreviewDialog(
            item = item,
            isQueued = queue.any { it.uri == item.uri },
            onToggleQueue = {
                previewItem = null
                if (queue.any { it.uri == item.uri }) {
                    // "Release" must actually release: remove the item from
                    // the queue and rewind the matching decision (the card
                    // under preview is the one the deck is showing). Before,
                    // this path called decide() again — re-queueing the very
                    // item it promised to un-queue and skipping a card.
                    queue = queue.filterNot { it.uri == item.uri }
                    val last = history.lastOrNull()
                    if (last?.item?.uri == item.uri && last.action == "queued") {
                        history = history.dropLast(1)
                        index = (index - 1).coerceAtLeast(0)
                        SuggestionEngine.forget(item)
                    }
                    persist()
                    phase = if (index >= items.size) {
                        if (queue.isNotEmpty()) "summary" else "empty"
                    } else "deck"
                } else {
                    decide(item, "queued")
                }
            },
            onKeepSafe = {
                previewItem = null
                decide(item, "kept")
            },
            onDismiss = { previewItem = null }
        )
    }

    // Month sidebar (Batch H): opens from the month pill OR a swipe UP on
    // the card. Shows every month in the library; jumping switches the
    // active month window directly.
    val activeMonthPos = monthBuckets.indexOfFirst { it.first == activeMonthKey }
    MonthSidebar(
        visible = pickerOpen,
        slices = monthSlices,
        currentIndex = index,
        currentKey = if (isMonthlyDeck) activeMonthKey else items.getOrNull(index)?.let { Scanner.monthKeyOf(it) },
        sliceDetail = { slice ->
            if (isMonthlyDeck) {
                val slicePos = monthSlices.indexOfFirst { it.key == slice.key }
                when {
                    slice.key == activeMonthKey -> stringResource(R.string.deck_here)
                    slicePos > activeMonthPos -> stringResource(R.string.deck_n_to_judge, slice.indexes.size)
                    else -> stringResource(R.string.deck_month_revisit)
                }
            } else {
                val curKey = items.getOrNull(index)?.let { Scanner.monthKeyOf(it) }
                val left = slice.indexes.count { it >= index }
                when {
                    slice.key == curKey -> stringResource(R.string.deck_here)
                    left > 0 -> stringResource(R.string.deck_n_to_judge, left)
                    else -> stringResource(R.string.deck_month_revisit)
                }
            }
        },
        detailColor = { slice ->
            val csLocal = MaterialTheme.colorScheme
            if (isMonthlyDeck) {
                val slicePos = monthSlices.indexOfFirst { it.key == slice.key }
                when {
                    slice.key == activeMonthKey -> csLocal.onSurfaceVariant
                    slicePos > activeMonthPos -> csLocal.primary
                    else -> csLocal.tertiary
                }
            } else {
                val curKey = items.getOrNull(index)?.let { Scanner.monthKeyOf(it) }
                val left = slice.indexes.count { it >= index }
                when {
                    left > 0 && slice.key != curKey -> csLocal.primary
                    slice.key != curKey -> csLocal.tertiary
                    else -> csLocal.onSurfaceVariant
                }
            }
        },
        onPick = { slice ->
            pickerOpen = false
            if (isMonthlyDeck) {
                activeMonthKey = slice.key
                index = 0
                monthGate = null
                resumedAt = -1
                phase = "deck"
                persist(targetMonthKey = slice.key, targetIndex = 0)
            } else {
                val forward = slice.indexes.filter { p -> p >= index }.minOrNull()
                val target = if (forward == null || forward == index) {
                    slice.indexes.first()
                } else forward
                if (target != index) {
                    index = target
                    persist()
                }
            }
        },
        enabled = { true },
        onDismiss = { pickerOpen = false }
    )

    // Batch L: the burst keep-picker — one stack card, N photos, choose the
    // survivors. Deletes route through the same confirm sheet as everything.
    pickingBurst?.let { members ->
        val repKey = members.first().uri.toString()
        BurstPicker(
            members = members,
            initialKeep = burstKeepPrefs[repKey].orEmpty(),
            onKeeps = { burstKeepPrefs[repKey] = it },
            onConfirm = { keep -> applyBurstPick(members, keep) },
            onDismiss = { pickingBurst = null }
        )
    }

    // Month-end gate (Batch H): finishing a month pauses the deck —
    // "October is clean → continue?" — instead of silently sliding into
    // the next one. The deck is ALREADY showing the next month's first
    // card behind the gate; Continue just reveals it.
    monthGate?.let { doneKey ->
        val nextKey = items.getOrNull(index)
            ?.let { Scanner.monthKeyOf(it) }
        if (nextKey != null) {
            MonthGateOverlay(
                doneLabel = monthLabelOf(doneKey),
                nextLabel = monthLabelOf(nextKey),
                nextCount = items.drop(index)
                    .takeWhile { Scanner.monthKeyOf(it) == nextKey }
                    .size,
                onContinue = { monthGate = null },
                onLater = {
                    monthGate = null
                    onBack()
                }
            )
        } else {
            monthGate = null
        }
    }
}

// ───────────────────────── deck phase ─────────────────────────

@Composable
private fun DeckPhase(
    items: List<MediaItem>,
    index: Int,
    queueSize: Int,
    resumedAt: Int,
    canUndo: Boolean,
    burstIndex: Map<String, List<MediaItem>> = emptyMap(),
    onSwipeUp: (() -> Unit)? = null,
    onDecide: (MediaItem, String) -> Unit,
    onUndo: () -> Unit,
    onPreview: (MediaItem) -> Unit,
    // Batch L: called with the current card's pending burst members when
    // the stack card is tapped — opens the keep-picker.
    onOpenBurstPick: (List<MediaItem>) -> Unit = {},
    onPurge: () -> Unit,
    // 1.0.1: deck compress — null hides the button entirely.
    compressing: Boolean = false,
    onCompress: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val current = items.getOrNull(index)
    // Batch L: the pending members of the current card's burst — non-empty
    // turns the card into a STACK: tap opens the keep-picker, the sheets
    // behind are plain stand-ins, and one verdict covers every member.
    val burstMembers = current?.let { cur ->
        burstIndex[cur.uri.toString()]
            ?.filter { m -> items.indexOfFirst { it.uri == m.uri } >= index }
            ?.sortedBy { m -> items.indexOfFirst { it.uri == m.uri } }
            ?.takeIf { it.size > 1 }
    } ?: emptyList()
    val burstCount = burstMembers.size

    // Swipe side glow: -1f = card being thrown left (clean → red), +1f =
    // thrown right (keep → green). DeckCard reports drag frames and a 0f
    // release; the state fades the glow out on release (Batch F — it used
    // to pop off instantly).
    val glowState = remember { DeckGlowState() }
    LaunchedEffect(index) { glowState.kill() }

    Column(Modifier.fillMaxSize()) {
        if (resumedAt in 1 until items.size && index == resumedAt) {
            Text(
                stringResource(R.string.common_resumed_card, index + 1),
                fontSize = 12.sp,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        // (purge pill moved to the thumb zone below the action buttons)
        Spacer(Modifier.height(10.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            // Card sizing (Batch H — reverts the Batch F rule): pick the
            // HEIGHT first (the whole visible deck area minus breathing
            // room) and derive the width from the 0.72 aspect. Batch F
            // computed a width from `maxHeight * 0.72f` and let aspectRatio
            // turn it right back into a ~full-area height — on a fullscreen
            // phone that, plus the top padding being ignored, pushed the
            // card over the progress bar and left a dead gap above the
            // buttons. Height-derived sizing can never do either.
            val cardHeight = minOf(maxHeight - 24.dp, (maxWidth - 48.dp) / 0.72f)
            val cardWidth = cardHeight * 0.72f
            // the side being thrown toward lights up (Batch F: radial wash,
            // no more top/bottom clipping; knobs live in CuraDesign)
            DeckSideGlow(state = glowState)
            // next cards peeking behind. Batch L: while a burst stack is on
            // top, the members behind it are NOT real previews — plain
            // sheets stand in until the whole group is judged.
            if (burstMembers.isEmpty()) {
                for (depth in 2 downTo 1) {
                    val next = items.getOrNull(index + depth)
                    if (next != null) {
                        DeckCard(
                            item = next,
                            modifier = Modifier
                                .width(cardWidth)
                                .aspectRatio(0.72f)
                                .graphicsLayer {
                                    val shrink = 1f - 0.05f * depth
                                    scaleX = shrink
                                    scaleY = shrink
                                    translationY = 40f * depth
                                    alpha = 1f - 0.25f * depth
                                },
                            interactive = false,
                            onDecide = { _, _ -> },
                            onPreview = onPreview
                        )
                    }
                }
            } else {
                for (depth in 2 downTo 1) {
                    Box(
                        modifier = Modifier
                            .width(cardWidth)
                            .aspectRatio(0.72f)
                            .graphicsLayer {
                                val shrink = 1f - 0.05f * depth
                                scaleX = shrink
                                scaleY = shrink
                                translationY = 40f * depth
                                alpha = 1f - 0.25f * depth
                            }
                            .clip(RoundedCornerShape(CuraDesign.radiusDeckCard))
                            .background(cs.surfaceVariant)
                    )
                }
            }
            if (current != null) {
                key(index) {
                    DeckCard(
                        item = current,
                        modifier = Modifier
                            .width(cardWidth)
                            .aspectRatio(0.72f),
                        interactive = true,
                        onDecide = onDecide,
                        onPreview = onPreview,
                        onDragProgress = { glowState.onDrag(it) },
                        onSwipeUp = onSwipeUp,
                        burstCount = burstCount,
                        onOpenBurst = if (burstMembers.isNotEmpty())
                            ({ onOpenBurstPick(burstMembers) }) else null
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1.0.2 (user report: the Q row "looks ugly and no one knows
            // what the button will do" — mockup provided): round icon
            // buttons with LABELS underneath, weight by importance —
            // Keep filled and biggest (the safe direction), Clean outlined
            // red, Undo and Shrink small and quiet. No more cryptic icon
            // wedged between two wide buttons.
            val canCompress = onCompress != null && current != null &&
                current.mime.startsWith("image/") && current.sizeBytes >= 250_000 &&
                burstCount <= 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DeckRoundAction(
                    label = stringResource(R.string.deck_row_clean),
                    color = cs.error,
                    size = 56.dp,
                    onClick = { current?.let { onDecide(it, "queued") } },
                    enabled = current != null,
                    hapticOnClick = { it.reject() }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = cs.error)
                }
                DeckRoundAction(
                    label = stringResource(R.string.deck_row_undo),
                    color = cs.onSurfaceVariant,
                    size = 44.dp,
                    onClick = onUndo,
                    enabled = canUndo
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = cs.onSurfaceVariant)
                }
                if (canCompress) {
                    DeckRoundAction(
                        label = stringResource(R.string.deck_row_shrink),
                        color = cs.primary,
                        size = 44.dp,
                        onClick = { onCompress?.invoke() },
                        enabled = !compressing
                    ) {
                        if (compressing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = cs.primary
                            )
                        } else {
                            Icon(Icons.Default.Compress, contentDescription = null, tint = cs.primary)
                        }
                    }
                }
                DeckRoundAction(
                    label = stringResource(R.string.deck_row_keep),
                    color = cs.primary,
                    size = 64.dp,
                    filled = true,
                    onClick = { current?.let { onDecide(it, "kept") } },
                    enabled = current != null,
                    hapticOnClick = { it.confirm() }
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = cs.onPrimary)
                }
            }
        }
        if (queueSize > 0) {
            Spacer(Modifier.height(10.dp))
            DeckPurgePill(queueSize = queueSize, onPurge = onPurge)
        }
    }
}

@Composable
internal fun DeckCard(
    item: MediaItem,
    modifier: Modifier = Modifier,
    interactive: Boolean,
    onDecide: (MediaItem, String) -> Unit,
    onPreview: (MediaItem) -> Unit,
    onDragProgress: ((Float) -> Unit)? = null,
    onSwipeUp: (() -> Unit)? = null,
    burstCount: Int = 0,
    // Batch L: non-null on a burst stack — the media tap opens the
    // keep-picker instead of the single-photo preview.
    onOpenBurst: (() -> Unit)? = null,
    // Batch K (Suggest redesign): the WHY rides ON the card — a colored tag
    // pill plus the engine's one-line reason, rendered in the info strip.
    // Null for every other deck, which keeps their info strips unchanged.
    badgeLabel: String? = null,
    badgeReason: String? = null
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) { 70.dp.toPx() }
    val swipeUp = onSwipeUp
    val offsetX = remember { Animatable(0f) }
    val liveDecide by rememberUpdatedState(onDecide)
    val liveItem by rememberUpdatedState(item)
    val liveDragProgress by rememberUpdatedState(onDragProgress)
    val liveOpenBurst by rememberUpdatedState(onOpenBurst)
    val isVideo = item.mime.startsWith("video/")
    val isMedia = item.mime.startsWith("image/") || isVideo

    val cardModifier = if (interactive) {
        modifier
            .graphicsLayer {
                translationX = offsetX.value
                rotationZ = (offsetX.value / 40f).coerceIn(-10f, 10f)
            }
            .pointerInput(Unit) {
                var dragX = 0f
                var crossedThreshold = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragX = 0f
                        crossedThreshold = false
                        scope.launch { offsetX.snapTo(0f) }
                    },
                    onDragEnd = {
                        liveDragProgress?.invoke(0f)
                        val x = dragX
                        scope.launch {
                            when {
                                x > thresholdPx -> {
                                    haptics.confirm()
                                    offsetX.animateTo(2200f, tween(230))
                                    liveDecide(liveItem, "kept")
                                }
                                x < -thresholdPx -> {
                                    val openBurst = liveOpenBurst
                                    if (openBurst != null) {
                                        haptics.click()
                                        offsetX.animateTo(0f, spring())
                                        openBurst()
                                    } else {
                                        haptics.reject()
                                        offsetX.animateTo(-2200f, tween(230))
                                        liveDecide(liveItem, "queued")
                                    }
                                }
                                else -> offsetX.animateTo(0f, spring())
                            }
                        }
                    },
                    onDragCancel = {
                        liveDragProgress?.invoke(0f)
                        scope.launch { offsetX.animateTo(0f, spring()) }
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragX += amount
                        val absX = kotlin.math.abs(dragX)
                        if (!crossedThreshold && absX >= thresholdPx) {
                            crossedThreshold = true
                            haptics.threshold()
                        } else if (crossedThreshold && absX < thresholdPx * 0.85f) {
                            crossedThreshold = false
                        }
                        liveDragProgress?.invoke(
                            (dragX / thresholdPx).coerceIn(-1f, 1f)
                        )
                        scope.launch {
                            offsetX.snapTo(dragX)
                        }
                    }
                )
            }
            .then(
                if (swipeUp != null) {
                    Modifier.pointerInput(swipeUp) {
                        var totalY = 0f
                        var crossedUp = false
                        val upThresholdPx = 96.dp.toPx()
                        detectVerticalDragGestures(
                            onDragStart = {
                                totalY = 0f
                                crossedUp = false
                            },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                totalY += amount
                                if (!crossedUp && -totalY >= upThresholdPx) {
                                    crossedUp = true
                                    haptics.threshold()
                                } else if (crossedUp && -totalY < upThresholdPx * 0.85f) {
                                    crossedUp = false
                                }
                            },
                            onDragEnd = {
                                if (-totalY > upThresholdPx) {
                                    haptics.click()
                                    swipeUp()
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
    } else modifier

    Box(
        cardModifier
            .clip(RoundedCornerShape(CuraDesign.radiusDeckCard))
            .border(curaCardBorder(0.75f), RoundedCornerShape(CuraDesign.radiusDeckCard))
    ) {
        // colored reveal behind the card while dragging
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    when {
                        offsetX.value > 20f -> cs.tertiaryContainer
                        offsetX.value < -20f -> cs.errorContainer
                        else -> cs.surface
                    }
                )
        )
        // card content fades out as the swipe reveal takes over
        Column(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = when {
                        offsetX.value > 20f ->
                            1f - (offsetX.value / thresholdPx).coerceIn(0f, 1f) * 0.9f
                        offsetX.value < -20f ->
                            1f - (kotlin.math.abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f) * 0.9f
                        else -> 1f
                    }
                }
                .background(cs.surface)
        ) {
            // media area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(cs.surfaceVariant)
                    // tap the media to Quick Look it (only the active card);
                    // Batch L: on a burst stack the tap opens the keep-picker
                    .clickable(enabled = interactive) {
                        haptics.click()
                        if (onOpenBurst != null) onOpenBurst() else onPreview(item)
                    }
            ) {
                if (isMedia) {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.displayName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    if (isVideo) {
                        // purely decorative — the parent media Box handles the tap
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.PlayCircle,
                                contentDescription = stringResource(R.string.common_preview_video_cd),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(56.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.Description,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.deck_no_preview),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            // info strip
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                if (badgeLabel != null) {
                    Text(
                        badgeLabel.uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = cs.onPrimaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(cs.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    if (badgeReason != null) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            badgeReason,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                }
                if (burstCount > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.deck_burst_badge, burstCount),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = cs.onPrimaryContainer,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(cs.primaryContainer)
                                .clickable(enabled = onOpenBurst != null) {
                                    haptics.click()
                                    onOpenBurst?.invoke()
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.deck_burst_hint),
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Text(item.displayName, maxLines = 1, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.deck_card_meta, humanBytes(item.sizeBytes), relativeDays(item.dateAddedSec)) +
                        if (!isMedia) " · " + stringResource(R.string.common_file_word) else "",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant
                )
            }
        }
        // swipe hints
        if (offsetX.value > 20f) {
            SwipeHint(
                text = stringResource(R.string.deck_label_keep),
                color = cs.onTertiaryContainer,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(20.dp),
                alpha = (offsetX.value / thresholdPx).coerceIn(0f, 1f)
            )
        }
        if (offsetX.value < -20f) {
            SwipeHint(
                text = stringResource(R.string.deck_label_clean),
                color = cs.onErrorContainer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(20.dp),
                alpha = (kotlin.math.abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
            )
        }
    }
}

/**
 * 1.0.2: one round icon button + its label underneath (the deck action
 * mockup). Filled variant = primary actions (Keep); outlined = the rest.
 * The label is the feature — every action says what it does.
 */
@Composable
private fun SwipeHint(text: String, color: Color, modifier: Modifier = Modifier, alpha: Float) {
    Text(
        text,
        color = color,
        fontWeight = FontWeight.Black,
        fontSize = 22.sp,
        modifier = modifier.graphicsLayer { this.alpha = alpha }
    )
}

@Composable
private fun MonthGateOverlay(
    doneLabel: String,
    nextLabel: String,
    nextCount: Int,
    onContinue: () -> Unit,
    onLater: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    Dialog(
        onDismissRequest = onContinue,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(cs.scrim.copy(alpha = 0.6f))
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CuraDesign.radiusSheet),
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                border = curaCardBorder()
            ) {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    CuraHeroBadge(
                        icon = Icons.Default.CheckCircle,
                        containerColor = cs.tertiaryContainer,
                        contentColor = cs.onTertiaryContainer,
                        size = 64.dp,
                        iconSize = 30.dp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        stringResource(R.string.deck_month_done_title, doneLabel),
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.deck_month_done_next, nextLabel, nextCount),
                        fontSize = 15.sp,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            haptics.click()
                            onContinue()
                        },
                        modifier = Modifier.fillMaxWidth().height(CuraDesign.controlHeight),
                        shape = CircleShape
                    ) { Text(stringResource(R.string.common_continue), fontWeight = FontWeight.Bold) }
                    TextButton(
                        onClick = {
                            haptics.click()
                            onLater()
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            stringResource(R.string.deck_month_done_later),
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ───────────────────────── summary phase ─────────────────────────

@Composable
internal fun SummaryPhase(
    queued: List<MediaItem>,
    onConfirm: () -> Unit,
    onLater: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    val bytes = queued.sumOf { it.sizeBytes }
    val risky = queued.any {
        !(it.mime.startsWith("image/") || it.mime.startsWith("video/"))
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        CuraHeroBadge(
            icon = Icons.Default.CleaningServices,
            containerColor = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer,
            size = 84.dp,
            iconSize = 38.dp
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.deck_ready), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            pluralStringResource(R.plurals.deck_queue_summary, queued.size, queued.size, humanBytes(bytes)),
            style = MaterialTheme.typography.titleLarge,
            color = cs.primary,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(queued, key = { it.uri.toString() }) { item ->
                CuraMediaThumb(item = item, size = 72.dp, cornerRadius = 14.dp)
            }
        }
        if (risky) {
            Spacer(Modifier.height(14.dp))
            Card(
                shape = RoundedCornerShape(CuraDesign.radiusCard),
                colors = CardDefaults.cardColors(containerColor = cs.errorContainer)
            ) {
                Text(
                    stringResource(R.string.deck_mixed_warning),
                    fontSize = 13.sp,
                    color = cs.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = {
                haptics.click()
                onConfirm()
            },
            enabled = queued.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(CuraDesign.controlHeight),
            shape = CircleShape
        ) { Text(stringResource(R.string.common_confirm_clean), fontWeight = FontWeight.Bold) }
        TextButton(
            onClick = {
                haptics.click()
                onLater()
            },
            modifier = Modifier.padding(top = 6.dp)
        ) {
            Text(stringResource(R.string.deck_keep_later))
        }
        Spacer(Modifier.height(18.dp))
    }
}

// ───────────────────────── done phase ─────────────────────────

@Composable
private fun DonePhase(sessionSaved: Long, allTimeSaved: Long, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    var pop by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { pop = true }
    val scale by animateFloatAsState(
        targetValue = if (pop) 1f else 0.4f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "doneScale"
    )
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = cs.tertiary,
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.common_cleaned_done), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.common_freed_now, humanBytes(sessionSaved)),
            style = MaterialTheme.typography.titleMedium,
            color = cs.onSurfaceVariant
        )
        Text(
            stringResource(R.string.common_freed_all, humanBytes(allTimeSaved)),
            style = MaterialTheme.typography.bodyMedium,
            color = cs.tertiary,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                haptics.click()
                onBack()
            },
            modifier = Modifier.fillMaxWidth().height(CuraDesign.controlHeight),
            shape = CircleShape
        ) { Text(stringResource(R.string.common_done), fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun DeckCoachMarks(onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    Dialog(
        onDismissRequest = onDone,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(cs.scrim.copy(alpha = 0.6f))
                .pointerInput(Unit) { detectTapGestures { onDone() } }
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CuraDesign.radiusSheet),
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                border = curaCardBorder()
            ) {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    Text(
                        stringResource(R.string.deck_coach_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.deck_coach_body),
                        fontSize = 15.sp,
                        lineHeight = 26.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.deck_coach_note),
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            haptics.click()
                            onDone()
                        },
                        modifier = Modifier.fillMaxWidth().height(CuraDesign.controlHeight),
                        shape = CircleShape
                    ) { Text(stringResource(R.string.deck_coach_ok), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

// ───────────────────────── end of SwipeDeckScreen ─────────────────────────

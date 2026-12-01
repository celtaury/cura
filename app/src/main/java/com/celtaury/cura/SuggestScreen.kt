package com.celtaury.cura

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.celtaury.cura.core.DeckPrefs
import com.celtaury.cura.core.DonationPrefs
import com.celtaury.cura.core.KeepSafe
import com.celtaury.cura.core.MediaItem
import com.celtaury.cura.core.PermissionGate
import com.celtaury.cura.core.PhotoMind
import com.celtaury.cura.core.RemindersPrefs
import com.celtaury.cura.core.SavedStats
import com.celtaury.cura.core.Scanner
import com.celtaury.cura.core.SuggestEngine
import com.celtaury.cura.core.SuggestPrefs
import com.celtaury.cura.core.SuggestionEngine
import com.celtaury.cura.core.humanBytes
import com.celtaury.cura.core.relativeDays
import com.celtaury.cura.core.rememberConfirmableDelete
import com.celtaury.cura.ui.components.CuraLoadingState
import com.celtaury.cura.ui.components.CuraMediaThumb
import com.celtaury.cura.ui.components.CuraStatusState
import com.celtaury.cura.ui.components.CuraTopBar
import com.celtaury.cura.ui.components.curaCardBorder
import com.celtaury.cura.ui.components.rememberCuraHaptics
import com.celtaury.cura.ui.deck.BurstPicker
import com.celtaury.cura.ui.deck.DeckCard
import com.celtaury.cura.ui.deck.DeckGlowState
import com.celtaury.cura.ui.deck.DeckPurgePill
import com.celtaury.cura.ui.deck.DeckRoundAction
import com.celtaury.cura.ui.deck.DeckSideGlow
import com.celtaury.cura.ui.deck.SummaryPhase
import com.celtaury.cura.ui.deck.SwipeActionItem
import com.celtaury.cura.ui.deck.ViewModeToggle
import com.celtaury.cura.ui.preview.MediaPreviewDialog
import com.celtaury.cura.ui.theme.CuraDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Suggested for you — the reason-first deck (overhaul round 1).
 *
 * Not a list of junk (Quick Clean owns that) — a daily dose of ~10 cards the
 * engine can best justify, each led by a WHY ("Dusty screenshot — saved 8
 * months ago") instead of a category. Judge with the same gestures and buttons
 * as every other deck: swipe right 🛡️ / left 🧹, or tap the buttons.
 *
 * Looks & navigation deliberately mirror SwipeDeckScreen: same phases, same
 * card composable (DeckCard), same summary/done flow, same resume behavior.
 */
private const val DECK_ID = "suggest"

/** One Suggest decision — a burst GROUP card judges (or hand-picks) every
 *  member at once, so undo must rewind the whole group, not just the rep.
 *  Batch M: "mixed" carries the exact keep/delete split from the picker.
 *  Batch M hotfix: a picker verdict opened from a LIST row removes the rep
 *  card in place — undo needs the card AND its slot to restore it. */
private data class SugDecision(
    val item: MediaItem,
    val action: String,              // "kept" · "queued" · "mixed"
    val group: List<MediaItem> = emptyList(),
    val keptUris: Set<String> = emptySet(),
    val queuedUris: Set<String> = emptySet(),
    val repCard: SuggestEngine.Suggestion? = null,
    val repIndex: Int = -1
)

/**
 * Chip labels for the deck's internal tag keys — localized (v2: the chip
 * finally speaks the user's language instead of raw English keys).
 * 0 = unknown tag (forward compatibility) → the raw key is shown as-is.
 */
@StringRes
private fun tagLabelRes(tag: String): Int = when (tag) {
    "Old screenshot" -> R.string.tag_old_screenshot
    "Duplicate" -> R.string.tag_duplicate
    "Stray installer" -> R.string.tag_stray_installer
    "Old photo" -> R.string.tag_old_photo
    "Burst extra" -> R.string.tag_burst_extra
    "Blurry photo" -> R.string.tag_blurry_photo
    "Plain screenshot" -> R.string.tag_plain_screenshot
    "Scanned document" -> R.string.tag_scanned_document
    else -> 0
}

@Composable
fun SuggestScreen(onBack: () -> Unit) {
    PermissionGate(
        title = stringResource(R.string.sug_title),
        description = stringResource(R.string.sug_perm_desc)
    ) {
        SuggestContent(onBack = onBack)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestContent(onBack: () -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }

    var phase by remember { mutableStateOf("loading") }
    var cards by remember { mutableStateOf<List<SuggestEngine.Suggestion>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var queue by remember { mutableStateOf(listOf<MediaItem>()) }
    var history by remember { mutableStateOf(listOf<SugDecision>()) }
    var resumedAt by remember { mutableStateOf(-1) }
    var sessionSaved by remember { mutableStateOf(0L) }
    var allTimeSaved by remember { mutableStateOf(0L) }
    var previewItem by remember { mutableStateOf<MediaItem?>(null) }
    var pickingBurst by remember { mutableStateOf<List<MediaItem>?>(null) }
    var autoOpenedBurstUri by remember { mutableStateOf<String?>(null) }
    val burstKeepPrefs = remember { mutableStateMapOf<String, Set<String>>() }
    var deckView by remember { mutableStateOf(DeckPrefs.isDeck(context, DECK_ID)) }

    // ── load: restore the resting session, else deal a fresh one ──
    LaunchedEffect(Unit) {
        SuggestPrefs.ensureEngineFresh(context, 2)
        val seed = SuggestEngine.Session.consume()
        val saved = SuggestPrefs.savedCards(context)
        var restored: List<SuggestEngine.Suggestion> = emptyList()
        if (seed == null && saved.isNotEmpty()) {
            val items = Scanner.itemsByIds(context, saved.map { it.first })
            val byId = items.associateBy { it.id }
            restored = saved.mapNotNull { (id, tag) ->
                val item = byId[id] ?: return@mapNotNull null
                if (KeepSafe.contains(context, item.uri)) return@mapNotNull null
                SuggestEngine.Suggestion(item, tag, SuggestEngine.reasonFor(context, item, tag), 0)
            }
            if (restored.any { it.tag == "Burst extra" }) {
                val byUri = HashMap<String, List<MediaItem>>()
                for (g in PhotoMind.burstGroupsForRestore(context)) {
                    for (m in g) byUri[m.uri.toString()] = g
                }
                restored = restored.map { s ->
                    if (s.tag == "Burst extra") {
                        s.copy(group = byUri[s.item.uri.toString()].orEmpty())
                    } else {
                        s
                    }
                }
            }
        }
        if (seed == null && restored.size >= 2) {
            val savedIndex = DeckPrefs.index(context, DECK_ID)
            val savedQueueUris = DeckPrefs.queue(context, DECK_ID).toSet()
            queue = restored.filter { it.item.uri.toString() in savedQueueUris }.map { it.item }
            index = savedIndex.coerceIn(0, restored.size)
            resumedAt = if (savedIndex in 1 until restored.size) savedIndex else -1
            cards = restored
            phase = when {
                index >= restored.size && queue.isNotEmpty() -> "summary"
                index >= restored.size -> "empty"
                else -> "deck"
            }
        } else {
            dealFresh(context, seed) { fresh ->
                autoOpenedBurstUri = null
                cards = fresh
                queue = emptyList()
                index = 0
                history = emptyList()
                resumedAt = -1
                phase = if (fresh.isEmpty()) "empty" else "deck"
            }
        }
    }

    // Auto-open burst picker whenever Suggest deck mode lands on a burst group card.
    val currentDeckCard = cards.getOrNull(index)
    LaunchedEffect(phase, deckView, index, currentDeckCard?.item?.uri, currentDeckCard?.group?.size) {
        val cur = currentDeckCard
        val uriKey = cur?.item?.uri?.toString()
        if (phase == "deck" && deckView && cur != null && cur.group.size > 1 && pickingBurst == null && autoOpenedBurstUri != uriKey) {
            autoOpenedBurstUri = uriKey
            pickingBurst = cur.group
        }
    }

    LaunchedEffect(phase) {
        if (phase == "done") {
            allTimeSaved = withContext(Dispatchers.IO) { SavedStats.savedBytes(context) }
            // Batch M: a finished Suggest round counts toward the one-time
            // donation prompt (shows after the 2nd completed session).
            DonationPrefs.noteSessionDone(context)
            RemindersPrefs.noteSessionDone(context)
        }
    }

    fun persist() {
        DeckPrefs.setIndex(context, DECK_ID, index)
        DeckPrefs.setQueue(context, DECK_ID, queue.map { it.uri.toString() })
    }

    fun decide(item: MediaItem, action: String) {
        // Batch M: a burst GROUP card judges the whole burst — every member
        // gets the verdict, marked judged, and one undo rewinds them all.
        val group = cards.getOrNull(index)
            ?.takeIf { it.item.uri == item.uri }
            ?.group
            .orEmpty()
        // Batch M hotfix: a burst is never bulk-cleaned by ONE swipe or
        // button — the keep-picker decides what survives. One misflick must
        // not queue a whole shoot (or a trip) for deletion.
        if (action == "queued" && group.size > 1) {
            pickingBurst = group
            return
        }
        val members = if (group.size > 1) group else listOf(item)
        for (m in members) {
            SuggestPrefs.markJudged(context, m.uri.toString())
            if (action == "kept") {
                KeepSafe.add(context, m.uri, "Suggestions")
            } else if (queue.none { it.uri == m.uri }) {
                queue = queue + m
            }
        }
        SuggestionEngine.observe(item, action)   // the tile's brain learns too
        history = history + SugDecision(item, action, if (group.size > 1) group else emptyList())
        index += 1
        persist()
        phase = if (index >= cards.size) {
            if (queue.isNotEmpty()) "summary" else "empty"
        } else "deck"
    }

    /** "Not today" — no judgment, the card just sinks in future rankings. */
    fun skip(item: MediaItem) {
        SuggestPrefs.markSkipped(context, item.uri.toString())
        index += 1
        persist()
        phase = if (index >= cards.size) {
            if (queue.isNotEmpty()) "summary" else "empty"
        } else "deck"
    }

    /**
     * Un-burial: a cancel or an undo must NOT permanently hide a file from
     * future suggestions — it is still on the device, so it stays eligible.
     * (decide() judges eagerly; this is the reverse lever.)
     */
    fun unbury(items: List<MediaItem>) {
        items.forEach {
            SuggestPrefs.unjudge(context, it.uri.toString())
            SuggestionEngine.forget(it)
        }
    }

    /**
     * Batch H: list-mode judgement — the deck's side effects, minus the
     * index arithmetic. The card leaves the deal instead, so the deck
     * resumes exactly at cards[index] when you switch back. Undo stays a
     * deck-gesture feature; the list is for fast row-by-row triage.
     */
    fun listDecide(item: MediaItem, action: String) {
        // Batch M: a burst row judges the whole group, same as the deck card.
        val group = cards.firstOrNull { it.item.uri == item.uri }?.group.orEmpty()
        // Batch M hotfix: same rule as the deck — a burst row is never
        // bulk-cleaned by one swipe; the keep-picker opens instead.
        if (action == "queued" && group.size > 1) {
            pickingBurst = group
            return
        }
        val members = if (group.size > 1) group else listOf(item)
        if (action != "skip") {
            SuggestionEngine.observe(item, action)
        }
        for (m in members) {
            when (action) {
                "kept" -> KeepSafe.add(context, m.uri, "Suggestions")
                "queued" -> if (queue.none { it.uri == m.uri }) queue = queue + m
            }
            if (action == "skip") {
                SuggestPrefs.markSkipped(context, m.uri.toString())
            } else {
                SuggestPrefs.markJudged(context, m.uri.toString())
            }
        }
        // Batch N hotfix: removing a card AHEAD of the deck pointer shifts
        // the deal left — keep the pointer on the same next card, or the
        // deck silently skips one on return.
        val removedAt = cards.indexOfFirst { it.item.uri == item.uri }
        cards = cards.filterNot { it.item.uri == item.uri }
        if (removedAt in 0 until index) index -= 1
        SuggestPrefs.setCards(context, cards.map { it.item.id to it.tag })
        persist()
        phase = if (index >= cards.size) {
            if (queue.isNotEmpty()) "summary" else "empty"
        } else "deck"
    }

    fun undo() {
        val last = history.lastOrNull() ?: return
        history = history.dropLast(1)
        // Batch M: a burst decision rewinds EVERY member; "mixed" rewinds
        // each member to its own side of the picker's split.
        val members = last.group.ifEmpty { listOf(last.item) }
        if (last.repCard != null && last.repIndex >= 0) {
            val at = last.repIndex.coerceIn(0, cards.size)
            val card = last.repCard
            cards = cards.toMutableList().apply { add(at, card) }
            index = at
            autoOpenedBurstUri = card.item.uri.toString()
        } else {
            index = (index - 1).coerceAtLeast(0)
            cards.getOrNull(index)?.takeIf { it.group.size > 1 }?.let {
                autoOpenedBurstUri = it.item.uri.toString()
            }
        }
        unbury(members)
        if (last.action == "mixed") {
            for (m in members) {
                when {
                    m.uri.toString() in last.keptUris -> KeepSafe.remove(context, m.uri)
                    m.uri.toString() in last.queuedUris ->
                        queue = queue.filterNot { it.uri == m.uri }
                }
            }
        } else for (m in members) {
            if (last.action == "queued") {
                queue = queue.filterNot { it.uri == m.uri }
            } else {
                KeepSafe.remove(context, m.uri)
            }
        }
        persist()
        phase = "deck"
    }

    /**
     * Batch M: burst picker verdict in Suggest — one group, two fates.
     * Keeps land in Keep Safe immediately; deletes join the queue and open
     * THE SAME confirm sheet as every other delete in the app (the safety
     * retreat holds: nothing leaves the device without the thumbnail sheet).
     */
    fun applyBurstPick(members: List<MediaItem>, keep: List<MediaItem>) {
        val keepUris = keep.map { it.uri.toString() }.toSet()
        val deletes = members.filter { it.uri.toString() !in keepUris }
        for (m in members) {
            SuggestPrefs.markJudged(context, m.uri.toString())
        }
        keep.forEach { KeepSafe.add(context, it.uri, "Suggestions") }
        for (m in deletes) {
            if (queue.none { it.uri == m.uri }) queue = queue + m
        }
        // Batch N hotfix: find the DEALT card by membership — exactly ONE
        // card per burst is in the deal, but it is the group's first VIABLE
        // EXTRA, not members.first() (that frame is usually the burst's
        // cover/keeper and is not dealt at all). The old lookup returned -1,
        // so the rep card was never removed and the deck never advanced:
        // the same burst card stayed current, every further Clean swipe
        // re-refused into the SAME unchecked picker — the user's "it refused
        // and displayed the burst selection again, preference not saved".
        // Undo still gets the card + slot back via repCard/repIndex.
        val memberUris = members.mapTo(HashSet()) { it.uri.toString() }
        val repIndex = cards.indexOfFirst { it.item.uri.toString() in memberUris }
        val rep = if (repIndex >= 0) cards[repIndex] else null
        history = history + SugDecision(
            rep?.item ?: members.first(), "mixed", members,
            keepUris, deletes.map { it.uri.toString() }.toSet(),
            repCard = rep, repIndex = repIndex
        )
        if (rep != null) cards = cards.filterNot { it.item.uri == rep.item.uri }
        if (repIndex in 0 until index) index -= 1
        persist()
        pickingBurst = null
        burstKeepPrefs.remove(members.first().uri.toString())
        phase = if (index >= cards.size) {
            if (queue.isNotEmpty()) "summary" else "empty"
        } else "deck"
    }

    // Summary "Confirm & Clean" routes through the same in-app confirm sheet
    // as every other flow — thumbnails + size before the system dialog.
    val confirmDelete = rememberConfirmableDelete(
        onCleaned = { cleaned ->
            // Only what Android actually deleted is credited and released;
            // denied items stay queued (and buried) for another confirm.
            val grantedUris = cleaned.map { it.uri }.toSet()
            val bytes = cleaned.sumOf { it.sizeBytes }
            SavedStats.addClean(context, bytes)
            sessionSaved += bytes
            queue = queue.filterNot { it.uri in grantedUris }
            if (queue.isEmpty()) {
                DeckPrefs.clear(context, DECK_ID)
                SuggestPrefs.clearSession(context)
                phase = "done"
            } else {
                persist()
                phase = "summary"
            }
        },
        onCancelled = { unbury(queue) }   // sheet or system dialog dismissed — retryable
    )

    val purge = rememberConfirmableDelete(
        onCleaned = { cleaned ->
            val grantedUris = cleaned.map { it.uri }.toSet()
            val bytes = cleaned.sumOf { it.sizeBytes }
            val count = cleaned.size
            SavedStats.addClean(context, bytes)
            sessionSaved += bytes
            queue = queue.filterNot { it.uri in grantedUris }
            history = emptyList()
            DeckPrefs.setQueue(context, DECK_ID, queue.map { it.uri.toString() })
            scope.launch {
                snack.showSnackbar(
                    context.resources.getQuantityString(R.plurals.common_purged_n, count, count, humanBytes(bytes))
                )
            }
        },
        onCancelled = { unbury(queue) }   // confirm sheet dismissed — retryable
    )

    /** Deal a fresh 10 — keeps freed-total for the visit, like a new round. */
    fun dealMore() {
        scope.launch {
            SuggestPrefs.clearSession(context)
            DeckPrefs.clear(context, DECK_ID)
            autoOpenedBurstUri = null
            dealFresh(context, null) { fresh ->
                if (fresh.isEmpty()) {
                    scope.launch {
                        snack.showSnackbar(context.getString(R.string.sug_all_caught))
                    }
                    if (sessionSaved > 0L) phase = "done" else phase = "empty"
                } else {
                    cards = fresh
                    queue = emptyList()
                    index = 0
                    history = emptyList()
                    resumedAt = -1
                    phase = "deck"
                }
            }
        }
    }

    Scaffold(
        containerColor = cs.background,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            Column {
                val currentCard = cards.getOrNull(index)
                val why = if (phase == "deck") currentCard?.let { s ->
                    tagLabelRes(s.tag).takeIf { it != 0 }
                        ?.let { stringResource(it) } ?: s.tag
                } else null
                CuraTopBar(
                    title = stringResource(R.string.sug_title),
                    subtitle = why ?: stringResource(R.string.sug_sub),
                    onBack = onBack,
                    actions = {
                        if (phase == "deck") {
                            ViewModeToggle(route = DECK_ID) { deckView = it }
                        }
                    }
                )
                if (phase == "deck" && cards.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LinearProgressIndicator(
                            progress = { index.toFloat() / cards.size },
                            modifier = Modifier.weight(1f),
                            color = cs.primary,
                            trackColor = cs.surfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            (if (queue.isNotEmpty())
                                stringResource(R.string.common_counter_q, index + 1, cards.size, queue.size)
                            else
                                stringResource(R.string.common_counter, index + 1, cards.size)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    ) { padding ->
        when (phase) {
            "loading" -> CuraLoadingState(
                message = stringResource(R.string.sug_loading),
                modifier = Modifier.padding(padding)
            )

            "empty" -> CuraStatusState(
                icon = Icons.Default.CheckCircle,
                title = if (sessionSaved > 0L) stringResource(R.string.common_deck_cleared) else stringResource(R.string.common_all_clean),
                subtitle = stringResource(R.string.common_nothing_left),
                modifier = Modifier.padding(padding),
                primaryLabel = stringResource(R.string.sug_more),
                onPrimaryClick = { dealMore() },
                secondaryLabel = stringResource(R.string.common_back_home),
                onSecondaryClick = onBack
            )

            "deck" -> if (deckView) {
                Box(modifier = Modifier.padding(padding)) {
                    DeckPhase(
                        cards = cards,
                        index = index,
                        queueSize = queue.size,
                        resumedAt = resumedAt,
                        canUndo = history.isNotEmpty(),
                        onDecide = ::decide,
                        onUndo = ::undo,
                        onSkip = ::skip,
                        onPreview = { previewItem = it },
                        onOpenBurstPick = { pickingBurst = it },
                        onPurge = { purge(queue) }
                    )
                }
            } else {
                Box(modifier = Modifier.padding(padding)) {
                    SuggestListPhase(
                        cards = cards,
                        index = index,
                        queue = queue,
                        onDecide = ::listDecide,
                        onPreview = { previewItem = it },
                        onConfirm = { confirmDelete(queue) }
                    )
                }
            }

            "summary" -> Box(modifier = Modifier.padding(padding)) {
                SummaryPhase(
                    queued = queue,
                    onConfirm = { confirmDelete(queue) },
                    onLater = onBack
                )
            }

            "done" -> SuggestDonePhase(
                sessionSaved = sessionSaved,
                allTimeSaved = allTimeSaved,
                onDealMore = { dealMore() },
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
                decide(item, "queued")
            },
            onKeepSafe = {
                previewItem = null
                decide(item, "kept")
            },
            onDismiss = { previewItem = null }
        )
    }

    // Batch M: the burst keep-picker — one group card, N photos, choose the
    // keepers; the rest join the queue and open the same confirm sheet as
    // every other delete in the app.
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
}

/**
 * Shared dealing logic for first load and "give me 10 more". Hands the result
 * back through [onDealt] so callers keep their own state fields.
 */
private suspend fun dealFresh(
    context: Context,
    seed: MediaItem?,
    onDealt: (List<SuggestEngine.Suggestion>) -> Unit
) {
    val fresh = SuggestEngine.buildSession(context, startItem = seed)
    SuggestPrefs.setCards(context, fresh.map { it.item.id to it.tag })
    DeckPrefs.setIndex(context, DECK_ID, 0)
    DeckPrefs.setQueue(context, DECK_ID, emptyList())
    onDealt(fresh)
}

// ───────────────────────── deck phase ─────────────────────────

@Composable
private fun DeckPhase(
    cards: List<SuggestEngine.Suggestion>,
    index: Int,
    queueSize: Int,
    resumedAt: Int,
    canUndo: Boolean,
    onDecide: (MediaItem, String) -> Unit,
    onUndo: () -> Unit,
    onSkip: (MediaItem) -> Unit,
    onPreview: (MediaItem) -> Unit,
    // Batch M: called with the current card's burst members when the stack
    // card is tapped — opens the keep-picker.
    onOpenBurstPick: (List<MediaItem>) -> Unit = {},
    onPurge: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    val current = cards.getOrNull(index)
    val burstMembers = current?.group.orEmpty()
    val burstUp = burstMembers.size > 1
    val glowState = remember { DeckGlowState() }
    LaunchedEffect(index) { glowState.kill() }

    Column(Modifier.fillMaxSize()) {
        if (resumedAt in 1 until cards.size && index == resumedAt) {
            Text(
                stringResource(R.string.common_resumed_card, index + 1),
                fontSize = 12.sp,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        Spacer(Modifier.height(10.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            val cardHeight = minOf(maxHeight - 24.dp, (maxWidth - 48.dp) / 0.72f)
            val cardWidth = cardHeight * 0.72f
            DeckSideGlow(state = glowState)
            if (!burstUp) {
                for (depth in 2 downTo 1) {
                    val next = cards.getOrNull(index + depth)
                    if (next != null) {
                        DeckCard(
                            item = next.item,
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
                        item = current.item,
                        modifier = Modifier
                            .width(cardWidth)
                            .aspectRatio(0.72f),
                        interactive = true,
                        onDecide = onDecide,
                        onPreview = onPreview,
                        onDragProgress = { glowState.onDrag(it) },
                        badgeLabel = tagLabelRes(current.tag).takeIf { it != 0 }
                            ?.let { stringResource(it) } ?: current.tag,
                        badgeReason = current.reason,
                        burstCount = burstMembers.size,
                        onOpenBurst = if (burstUp) ({ onOpenBurstPick(burstMembers) }) else null
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 30.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DeckRoundAction(
                label = stringResource(R.string.deck_row_clean),
                color = cs.error,
                size = 56.dp,
                onClick = { current?.let { onDecide(it.item, "queued") } },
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
                enabled = canUndo && index > 0
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = cs.onSurfaceVariant)
            }
            DeckRoundAction(
                label = stringResource(R.string.deck_row_keep),
                color = cs.primary,
                size = 64.dp,
                filled = true,
                onClick = { current?.let { onDecide(it.item, "kept") } },
                enabled = current != null,
                hapticOnClick = { it.confirm() }
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = cs.onPrimary)
            }
        }
        TextButton(
            onClick = {
                haptics.click()
                current?.let { onSkip(it.item) }
            },
            enabled = current != null,
            shape = CircleShape,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text(
                stringResource(R.string.sug_not_today),
                fontSize = 12.sp,
                color = cs.onSurfaceVariant
            )
        }
        if (queueSize > 0) {
            DeckPurgePill(queueSize = queueSize, onPurge = onPurge)
        }
    }
}

// ───────────────────────── done phase ─────────────────────────

@Composable
private fun SuggestDonePhase(
    sessionSaved: Long,
    allTimeSaved: Long,
    onDealMore: () -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    var pop by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { pop = true }
    val scale by animateFloatAsState(
        targetValue = if (pop) 1f else 0.4f,
        animationSpec = spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessLow
        ),
        label = "suggestDoneScale"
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
                onDealMore()
            },
            modifier = Modifier.fillMaxWidth().height(CuraDesign.controlHeight),
            shape = CircleShape
        ) { Text(stringResource(R.string.sug_more), fontWeight = FontWeight.Bold) }
        TextButton(
            onClick = {
                haptics.click()
                onBack()
            },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.common_back_home)) }
    }
}

// ───────────────────────── list mode (Batch H) ─────────────────────────

@Composable
private fun SuggestListPhase(
    cards: List<SuggestEngine.Suggestion>,
    index: Int,
    queue: List<MediaItem>,
    onDecide: (MediaItem, String) -> Unit,
    onPreview: (MediaItem) -> Unit,
    onConfirm: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberCuraHaptics()
    val pending = cards.drop(index)
    val queuedUris = queue.map { it.uri.toString() }.toSet()

    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.sug_list_header, pending.size),
            fontSize = 12.sp,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(pending, key = { it.item.uri.toString() }) { s ->
                val item = s.item
                val queued = item.uri.toString() in queuedUris
                val rowShape = RoundedCornerShape(CuraDesign.radiusCard)
                SwipeActionItem(
                    isQueued = queued,
                    onSwipeLeft = { onDecide(item, "queued") },
                    onSwipeRight = { onDecide(item, "kept") }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(cs.surface)
                            .border(curaCardBorder(), rowShape)
                            .clickable {
                                haptics.click()
                                onPreview(item)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CuraMediaThumb(item = item, size = 56.dp, cornerRadius = 14.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                tagLabelRes(s.tag).takeIf { it != 0 }
                                    ?.let { stringResource(it) } ?: s.tag,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = cs.onPrimaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(cs.primaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                s.reason,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                item.displayName + " · " +
                                    stringResource(R.string.deck_card_meta, humanBytes(item.sizeBytes), relativeDays(item.dateAddedSec))
                                        .substringAfter("· "),
                                fontSize = 11.sp,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (queued) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.list_chip_queued),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = cs.onErrorContainer,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(cs.errorContainer)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        Button(
            onClick = {
                haptics.click()
                onConfirm()
            },
            enabled = queue.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .height(48.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = cs.errorContainer,
                contentColor = cs.onErrorContainer
            )
        ) {
            Text(
                stringResource(R.string.list_confirm_n, queue.size, humanBytes(queue.sumOf { it.sizeBytes })),
                fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1
            )
        }
    }
}


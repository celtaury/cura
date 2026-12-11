package com.celtaury.cura.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Batch E — the photo mind (SuggestionEngine v2).
 *
 * The old scanners only knew WHERE a file lives (folder names, file age).
 * This one also looks AT the pixels: one downsampled decode per image feeds
 * every verdict — blurry, boring, document-like — while burst shots are
 * detected for free from filename + timestamp patterns, no decode at all.
 *
 * Budget: the pixel pass is capped at [MAX_ANALYZE] images and [BUDGET_MS]
 * milliseconds, so a scan never wedges the UI on a huge gallery. Verdicts
 * are cached in-process (keyed by "id|size", so edited or replaced files
 * re-analyze), meaning Quick Clean warms the cache and the Suggest deck
 * reuses it — and vice versa — without re-decoding anything.
 *
 * One file, one surface: keep-safe items and chat-app folders (WhatsApp /
 * Telegram / Instagram — the Social Cleaner owns those) are never analyzed,
 * because [Scanner.imageInventory] filters them before we ever decode.
 */
object PhotoMind {

    // ── tunables — thresholds measured on [THUMB]-px thumbnails ─────
    private const val THUMB = 128
    private const val MIN_ANALYZE_BYTES = 64L * 1024        // icons are not photos
    private const val MAX_FILE_BYTES = 24L * 1024 * 1024    // giants read too slow
    private const val MAX_ANALYZE = 240                     // decode cap per pass
    private const val BUDGET_MS = 2500L                     // wall-clock cap per pass

    private const val BLURRY_LAP_VAR = 35.0                 // below = nothing in focus
    private const val BLURRY_MIN_BYTES = 300L * 1024        // small files are cheap junk
    private const val BORING_TOP_BUCKET = 0.80              // ≥80% one colour bucket
    private const val BORING_MIN_AGE_DAYS = 7               // don't nag about yesterday
    private const val DOC_MAX_SAT = 0.16                    // paper is colourless…
    private const val DOC_MIN_VAL = 0.55                    // …bright…
    private const val DOC_MIN_EDGE = 0.05                   // …with text-like strokes
    private const val EDGE_ABS = 24.0                       // |Laplacian| edge cutoff

    private const val BURST_MIN_GROUP = 3                   // fewer shots = a photo, not a burst
    private const val BURST_WINDOW_SEC = 15L                // burst frames share a moment
    private const val BURST_GAP_SEC = 2L                    // consecutive burst frames sit THIS close together (Batch K)

    /** Filename hints that scream "scanned paper" — free, no decode needed. */
    private val DOC_NAME_HINT = Regex("scan|receipt|kuitansi|dokumen|document|nota")

    /** `…_001` / `…-01` numeric tails (Samsung & friends burst naming). */
    private val BURST_TAIL = Regex("^(.+?)[-_](\\d{1,3})$")
    private val BURST_MARK = Regex("burst", RegexOption.IGNORE_CASE)

    // Batch M — signal 4: look-alike chains.
    private const val LOOKALIKE_GAP_SEC = 300L
    private const val LOOKALIKE_MIN_BYTES = 50_000L
    private const val LOOKALIKE_BITS = 28
    private const val LOOKALIKE_BUDGET_MS = 3500L
    private const val LOOKALIKE_MAX_GROUP = 12
    private const val LEGACY_CACHE_TTL_MS = 15_000L

    /** dHash cache — "id|size" so edited files re-hash. Shared deck ⇄ scan. */
    private val hashCache = ConcurrentHashMap<String, LongArray>()

    private val CAMERA_MIMES = setOf("image/jpeg", "image/heic", "image/heif", "image/webp")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val workerDispatcher = Dispatchers.IO.limitedParallelism(4)
    private val bgScope = CoroutineScope(SupervisorJob() + workerDispatcher)
    private val scanMutex = Mutex()

    private data class CachedFamilies(
        val signature: String,
        val generation: Long,
        val families: PhotoFamilies,
        val createdAtMs: Long
    )

    @Volatile
    private var cacheGeneration = 0L

    @Volatile
    private var cachedFamilies: CachedFamilies? = null
    private var inFlightScan: Deferred<PhotoFamilies>? = null
    private var inFlightSig: String? = null
    private var inFlightGen: Long = -1L

    /** What the pixels said about one image. Content-only — family rules decide. */
    private data class Verdict(
        val blurry: Boolean = false,
        val boring: Boolean = false,
        val document: Boolean = false
    )

    /** The four v2 families, ready for Quick Clean and the Suggest deck. */
    class PhotoFamilies(
        val burstExtras: List<MediaItem> = emptyList(),
        val blurry: List<MediaItem> = emptyList(),
        val boringShots: List<MediaItem> = emptyList(),
        val documents: List<MediaItem> = emptyList(),
        /** Batch M: every full burst group (cover included) — the Suggest
         *  deck collapses each into ONE group card instead of one per extra. */
        val burstGroupsFull: List<List<MediaItem>> = emptyList()
    )

    // verdict cache — "id|size" so edited/replaced files re-analyze
    private val cache = ConcurrentHashMap<String, Verdict>()

    fun invalidate() {
        cacheGeneration += 1L
        cachedFamilies = null
    }

    private fun cacheSignature(context: Context): String {
        val mediaVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.getVersion(context, MediaStore.VOLUME_EXTERNAL) }.getOrDefault("")
        } else {
            ""
        }
        val kept = KeepSafe.all(context)
        val cleans = SavedStats.cleanSessions(context)
        return "$mediaVersion|${kept.size}:${kept.hashCode()}|$cleans"
    }

    private fun isCacheValid(entry: CachedFamilies?, sig: String): Boolean {
        if (entry == null) return false
        if (entry.generation != cacheGeneration || entry.signature != sig) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (System.currentTimeMillis() - entry.createdAtMs > LEGACY_CACHE_TTL_MS) return false
        }
        return true
    }

    /**
     * Gentle background pre-warming (e.g. from Dashboard after initial paint).
     * Shares single-flight work with [scan] so navigating to Suggest awaits it
     * instead of duplicating scans.
     */
    suspend fun warmUp(context: Context) {
        runCatching { scan(context.applicationContext) }
    }

    /**
     * Fast burst group lookup for restoring saved Suggest sessions: reuses
     * already-cached [PhotoFamilies] if valid instead of rescanning the gallery.
     */
    suspend fun burstGroupsForRestore(context: Context): List<List<MediaItem>> {
        val sig = cacheSignature(context)
        cachedFamilies?.takeIf { isCacheValid(it, sig) }?.let { cached ->
            return cached.families.burstGroupsFull
        }
        val inventory = Scanner.imageInventory(context)
        return burstGroupsOf(context, inventory)
    }

    /**
     * One full pass over the gallery. Burst grouping first (free), then the
     * shared pixel pass for everything the burst logic left unclaimed.
     * Single-flight + result-cached so repeat opens are instant.
     */
    suspend fun scan(
        context: Context,
        excludeFromPixelPass: Set<String> = emptySet()
    ): PhotoFamilies = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (excludeFromPixelPass.isNotEmpty()) {
            return@withContext computeFamilies(appContext, excludeFromPixelPass)
        }
        val sig = cacheSignature(appContext)
        cachedFamilies?.takeIf { isCacheValid(it, sig) }?.let { return@withContext it.families }

        var launchGen = cacheGeneration
        val deferred = scanMutex.withLock {
            cachedFamilies?.takeIf { isCacheValid(it, sig) }?.let { return@withContext it.families }
            val gen = cacheGeneration
            val active = inFlightScan
            if (active != null && active.isActive && inFlightSig == sig && inFlightGen == gen) {
                launchGen = gen
                active
            } else {
                launchGen = gen
                bgScope.async { computeFamilies(appContext) }.also {
                    inFlightScan = it
                    inFlightSig = sig
                    inFlightGen = gen
                }
            }
        }

        val result = deferred.await()
        scanMutex.withLock {
            if (inFlightScan === deferred) {
                inFlightScan = null
                inFlightSig = null
            }
            if (launchGen == cacheGeneration) {
                cachedFamilies = CachedFamilies(sig, launchGen, result, System.currentTimeMillis())
            }
        }
        result
    }

    private suspend fun computeFamilies(
        context: Context,
        excludeFromPixelPass: Set<String> = emptySet()
    ): PhotoFamilies {
        val all = Scanner.imageInventory(context)

        // ── 1. burst groups — naming rules + Batch M look-alike chains ──
        val claimed = HashSet<String>()
        val burstExtras = mutableListOf<MediaItem>()
        val groups = burstGroups(all, context)
        val extrasSeen = HashSet<String>()
        for (group in groups) {
            val cover = group.firstOrNull { it.displayName.contains("cover", true) }
                ?: group.maxByOrNull { it.sizeBytes }
                ?: continue
            for (member in group) {
                if (member.uri == cover.uri) continue
                val key = member.uri.toString()
                if (key in extrasSeen) continue
                extrasSeen += key
                claimed += key
                burstExtras += member
            }
        }

        // ── 2. shared pixel pass (oldest first — old junk leads) ────
        if (cache.size > 4096) cache.clear()
        val candidates = all.asSequence()
            .filter {
                val uri = it.uri.toString()
                uri !in claimed && uri !in excludeFromPixelPass
            }
            .filter { it.sizeBytes >= MIN_ANALYZE_BYTES && it.sizeBytes <= MAX_FILE_BYTES }
            .sortedBy { Scanner.captureSecOf(it) }
            .take(MAX_ANALYZE)
            .toList()

        val deadline = System.currentTimeMillis() + BUDGET_MS
        val uncached = candidates.filter { !cache.containsKey("${it.id}|${it.sizeBytes}") }
        if (uncached.isNotEmpty()) {
            coroutineScope {
                val sem = Semaphore(4)
                uncached.map { item ->
                    async(workerDispatcher) {
                        if (System.currentTimeMillis() > deadline) return@async
                        sem.withPermit {
                            if (System.currentTimeMillis() <= deadline) {
                                cache.getOrPut("${item.id}|${item.sizeBytes}") {
                                    analyze(context, item.uri) ?: Verdict()
                                }
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        val blurry = mutableListOf<MediaItem>()
        val boringShots = mutableListOf<MediaItem>()
        val documents = mutableListOf<MediaItem>()

        for (item in candidates) {
            val verdict = cache["${item.id}|${item.sizeBytes}"] ?: continue
            val shot = Scanner.isScreenshotLike(item)
            if (verdict.blurry && !shot && looksLikeCameraPhoto(item) &&
                item.sizeBytes >= BLURRY_MIN_BYTES
            ) blurry += item
            if (verdict.boring && shot &&
                Scanner.captureSecOf(item) <= System.currentTimeMillis() / 1000 - BORING_MIN_AGE_DAYS * 86400L
            ) boringShots += item
            if (verdict.document && !shot) documents += item
        }

        // ── 3. name-hint documents — free, never budget-bound ───────
        val docSeen = documents.mapTo(HashSet()) { it.uri.toString() }
        for (item in all) {
            if (Scanner.isScreenshotLike(item)) continue
            val uriKey = item.uri.toString()
            if (uriKey in claimed || uriKey in docSeen) continue
            if (item.sizeBytes < MIN_ANALYZE_BYTES) continue
            if (DOC_NAME_HINT.containsMatchIn(item.displayName.lowercase())) {
                docSeen += uriKey
                documents += item
            }
        }

        return PhotoFamilies(burstExtras, blurry, boringShots, documents, groups)
    }

    // ── burst grouping ───────────────────────────────────────────────

    suspend fun burstGroupsOf(
        context: Context,
        items: List<MediaItem>
    ): List<List<MediaItem>> = withContext(Dispatchers.IO) {
        val seen = HashSet<String>()
        val out = mutableListOf<List<MediaItem>>()
        for (group in burstGroups(items.filter { it.mime.startsWith("image/") }, context)
            .sortedByDescending { it.size }
        ) {
            val fresh = group.filter { it.uri.toString() !in seen }
            if (fresh.size >= BURST_MIN_GROUP) {
                fresh.forEach { seen += it.uri.toString() }
                out += fresh
            }
        }
        out
    }

    private suspend fun burstGroups(all: List<MediaItem>, context: Context): List<List<MediaItem>> {
        val photos = all.filter { !Scanner.isScreenshotLike(it) }
        val groups = mutableListOf<List<MediaItem>>()
        val folders = photos.groupBy { it.path.substringBeforeLast('/') }
        for ((folder, files) in folders) {
            // 1. explicit BURST marks
            val marked = files.filter { BURST_MARK.containsMatchIn(it.displayName) }
            for ((_, run) in marked.groupBy { baseOfBurstName(it.displayName) }) {
                if (run.size >= BURST_MIN_GROUP) groups += run
            }
            // 2. numeric tails within one moment
            val tailed = files.filter { !BURST_MARK.containsMatchIn(it.displayName) }
                .mapNotNull { f ->
                    val stem = f.displayName.substringBeforeLast('.', f.displayName)
                    BURST_TAIL.matchEntire(stem)?.let { m -> m.groupValues[1] to f }
                }
                .groupBy({ it.first }, { it.second })
                .filterValues { g ->
                    g.size >= BURST_MIN_GROUP &&
                        g.maxOf { Scanner.captureSecOf(it) } - g.minOf { Scanner.captureSecOf(it) } <= BURST_WINDOW_SEC
                }
            for (run in tailed.values) groups += run
            // 3. time-gap clustering in camera folders only
            if (folder.lowercase().contains("dcim") || folder.lowercase().contains("camera")) {
                var run = mutableListOf<MediaItem>()
                fun flush() {
                    if (run.size >= BURST_MIN_GROUP) groups += run.toList()
                    run = mutableListOf()
                }
                for (f in files.sortedBy { Scanner.captureSecOf(it) }) {
                    if (!Scanner.captureSecIsFine(f)) continue
                    if (run.isEmpty()) {
                        run += f
                        continue
                    }
                    val gap = Scanner.captureSecOf(f) - Scanner.captureSecOf(run.last())
                    if (gap in 0..BURST_GAP_SEC) {
                        run += f
                    } else {
                        flush()
                        run += f
                    }
                }
                flush()
            }
        }

        // ── 4. look-alike chains (Batch M/N) — parallelized thumbnail dHash ──
        val hashDeadline = System.currentTimeMillis() + LOOKALIKE_BUDGET_MS
        val toHash = folders.values
            .flatten()
            .filter {
                Scanner.captureSecIsFine(it) &&
                    it.sizeBytes >= LOOKALIKE_MIN_BYTES &&
                    it.mime.startsWith("image/") &&
                    !hashCache.containsKey("${it.id}|${it.sizeBytes}")
            }
            .sortedBy { Scanner.captureSecOf(it) }

        if (toHash.isNotEmpty()) {
            coroutineScope {
                val sem = Semaphore(4)
                toHash.map { f ->
                    async(workerDispatcher) {
                        if (System.currentTimeMillis() > hashDeadline) return@async
                        sem.withPermit {
                            if (System.currentTimeMillis() <= hashDeadline) {
                                dHashOf(context, f)
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        for ((_, files) in folders) {
            val hashed = mutableListOf<Pair<MediaItem, LongArray>>()
            for (f in files.sortedBy { Scanner.captureSecOf(it) }) {
                if (!Scanner.captureSecIsFine(f)) continue
                if (f.sizeBytes < LOOKALIKE_MIN_BYTES) continue
                if (!f.mime.startsWith("image/")) continue
                val h = hashCache["${f.id}|${f.sizeBytes}"] ?: continue
                hashed += f to h
            }
            var run = mutableListOf<Pair<MediaItem, LongArray>>()
            fun flushLook() {
                if (run.size in BURST_MIN_GROUP..LOOKALIKE_MAX_GROUP) {
                    groups += run.map { it.first }
                }
                run = mutableListOf()
            }
            for (pair in hashed) {
                if (run.isEmpty()) {
                    run += pair
                    continue
                }
                val gap = Scanner.captureSecOf(pair.first) - Scanner.captureSecOf(run.last().first)
                val okTime = gap in 0..LOOKALIKE_GAP_SEC
                val okLook = bitsDiff(pair.second, run.first().second) <= LOOKALIKE_BITS &&
                    bitsDiff(pair.second, run.last().second) <= LOOKALIKE_BITS
                if (okTime && okLook) {
                    run += pair
                } else {
                    flushLook()
                    run += pair
                }
            }
            flushLook()
        }
        return groups
    }

    /** "IMG_20231024_123456789_BURST004.jpg" → "img_20231024_123456789_" */
    private fun baseOfBurstName(name: String): String {
        val stem = name.substringBeforeLast('.', name).lowercase()
        val cut = stem.indexOf("burst")
        return if (cut > 0) stem.substring(0, cut) else stem
    }

    private fun dHashOf(context: Context, item: MediaItem): LongArray? {
        val key = "${item.id}|${item.sizeBytes}"
        hashCache[key]?.let { return it }
        return try {
            val bmp = decodeThumb(context, item.uri) ?: return null
            val scaled = Bitmap.createScaledBitmap(bmp, 17, 16, true)
            val lum = IntArray(16 * 17)
            for (y in 0 until 16) for (x in 0 until 17) {
                val p = scaled.getPixel(x, y)
                lum[y * 17 + x] = ((p shr 16 and 0xFF) * 299 +
                    (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            }
            val hash = LongArray(4)
            for (y in 0 until 16) for (x in 0 until 16) {
                val idx = y * 16 + x
                hash[idx / 64] = (hash[idx / 64] shl 1) or
                    (if (lum[y * 17 + x] < lum[y * 17 + x + 1]) 1L else 0L)
            }
            if (scaled !== bmp) scaled.recycle()
            bmp.recycle()
            hashCache[key] = hash
            hash
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /** Hamming distance across the four 64-bit dHash lanes. */
    private fun bitsDiff(a: LongArray, b: LongArray): Int {
        var n = 0
        for (i in a.indices) n += java.lang.Long.bitCount(a[i] xor b[i])
        return n
    }

    // ── pixel pass ───────────────────────────────────────────────────

    private fun looksLikeCameraPhoto(item: MediaItem): Boolean {
        val n = item.displayName.lowercase()
        return item.mime in CAMERA_MIMES ||
            n.endsWith(".jpg") || n.endsWith(".jpeg") ||
            n.endsWith(".heic") || n.endsWith(".webp")
    }

    private fun analyze(context: Context, uri: Uri): Verdict? {
        val bmp = decodeThumb(context, uri) ?: return null
        val w = bmp.width
        val h = bmp.height
        if (w < 8 || h < 8) {
            bmp.recycle()
            return null
        }
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()

        val gray = DoubleArray(w * h)
        var satSum = 0.0
        var valSum = 0.0
        val buckets = IntArray(4096)
        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = (r * 299 + g * 587 + b * 114) / 1000.0
            val mx = maxOf(r, g, b)
            val mn = minOf(r, g, b)
            valSum += mx / 255.0
            satSum += if (mx == 0) 0.0 else (mx - mn).toDouble() / mx
            buckets[((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)]++
        }
        val n = px.size
        val meanSat = satSum / n
        val meanVal = valSum / n
        var top = 0
        for (share in buckets) if (share > top) top = share
        val topShare = top.toDouble() / n

        var sum = 0.0
        var sumSq = 0.0
        var edges = 0
        var count = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val lap = 4.0 * gray[i] - gray[i - 1] - gray[i + 1] - gray[i - w] - gray[i + w]
                sum += lap
                sumSq += lap * lap
                if (abs(lap) > EDGE_ABS) edges++
                count++
            }
        }
        val mean = sum / count
        val lapVar = sumSq / count - mean * mean
        val edgeShare = edges.toDouble() / count

        return Verdict(
            blurry = lapVar < BLURRY_LAP_VAR,
            boring = topShare >= BORING_TOP_BUCKET,
            document = meanSat < DOC_MAX_SAT && meanVal > DOC_MIN_VAL && edgeShare > DOC_MIN_EDGE
        )
    }

    /**
     * Thumbnail decode: prefers MediaStore's cached thumbnail via `loadThumbnail`
     * on Android 10+ (single IPC call, OS-cached) with software copy when
     * returned as HARDWARE, falling back to two-pass [BitmapFactory].
     */
    private fun decodeThumb(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumb = try {
                context.contentResolver.loadThumbnail(uri, Size(THUMB, THUMB), null)
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
            if (thumb != null) {
                if (thumb.config == Bitmap.Config.HARDWARE) {
                    val soft = try {
                        thumb.copy(Bitmap.Config.ARGB_8888, false)
                    } catch (_: Exception) {
                        null
                    } catch (_: OutOfMemoryError) {
                        null
                    }
                    thumb.recycle()
                    if (soft != null) return soft
                } else {
                    return thumb
                }
            }
        }

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= THUMB &&
                bounds.outHeight / (sample * 2) >= THUMB
            ) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: SecurityException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }
}

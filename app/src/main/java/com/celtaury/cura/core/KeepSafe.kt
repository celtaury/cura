package com.celtaury.cura.core

import android.content.Context
import android.net.Uri

/**
 * The "Keep-safe" list: files the user marked as protected.
 * Every cleaner in Cura respects this list — nothing on it ever gets suggested for deletion.
 * Stores protected URIs along with saved timestamps and source origins.
 */
object KeepSafe {

    private const val PREFS = "cura_keepsafe"
    private const val KEY = "protected_uris"
    private const val KEY_META = "meta_"

    private val lock = Any()
    @Volatile
    private var cachedSet: Set<String>? = null
    @Volatile
    private var cachedIds: Set<Long>? = null

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** MediaStore `_ID` when [uri] is a MediaStore content URI, else null. */
    private fun mediaIdOf(uri: Uri): Long? {
        if (uri.scheme != "content") return null
        if (uri.authority != "media") return null
        return uri.lastPathSegment?.toLongOrNull()
    }

    private fun idsFrom(uris: Set<String>): Set<Long> =
        uris.mapNotNullTo(HashSet()) { str ->
            runCatching { mediaIdOf(Uri.parse(str)) }.getOrNull()
        }

    fun all(context: Context): Set<String> {
        cachedSet?.let { return it }
        return synchronized(lock) {
            cachedSet ?: (prefs(context).getStringSet(KEY, emptySet())?.toSet() ?: emptySet())
                .also {
                    cachedSet = it
                    cachedIds = idsFrom(it)
                }
        }
    }

    fun contains(context: Context, uri: Uri): Boolean {
        val uris = all(context)
        if (uris.contains(uri.toString())) return true
        val id = mediaIdOf(uri) ?: return false
        return (cachedIds ?: idsFrom(uris)).contains(id)
    }

    fun add(context: Context, uri: Uri, source: String = "Manual") {
        val uriStr = uri.toString()
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val next = all(context).toMutableSet().apply { add(uriStr) }.toSet()
            cachedSet = next
            cachedIds = idsFrom(next)
            prefs(context).edit()
                .putStringSet(KEY, next)
                .putString("$KEY_META${uri}", "$now|$source")
                .apply()
        }
        PhotoMind.invalidate()
    }

    fun remove(context: Context, uri: Uri) {
        val uriStr = uri.toString()
        val id = mediaIdOf(uri)
        synchronized(lock) {
            val current = all(context)
            val matching = if (id == null) {
                listOf(uriStr)
            } else {
                current.filter { str ->
                    str == uriStr || runCatching { mediaIdOf(Uri.parse(str)) == id }.getOrDefault(false)
                }.ifEmpty { listOf(uriStr) }
            }
            val next = current.toMutableSet().apply { removeAll(matching.toSet()) }.toSet()
            cachedSet = next
            cachedIds = idsFrom(next)
            val editor = prefs(context).edit().putStringSet(KEY, next)
            matching.forEach { editor.remove("$KEY_META$it") }
            editor.apply()
        }
        PhotoMind.invalidate()
    }

    private fun metaKeyFor(context: Context, uri: Uri): String {
        val p = prefs(context)
        val direct = "$KEY_META$uri"
        if (p.contains(direct)) return direct
        val id = mediaIdOf(uri) ?: return direct
        val alias = all(context).firstOrNull { str ->
            runCatching { mediaIdOf(Uri.parse(str)) == id }.getOrDefault(false)
        }
        return if (alias != null) "$KEY_META$alias" else direct
    }

    fun sourceOf(context: Context, uri: Uri): String? {
        val meta = prefs(context).getString(metaKeyFor(context, uri), null) ?: return null
        return meta.substringAfter('|', "")
    }

    fun savedTimeOf(context: Context, uri: Uri): Long {
        val meta = prefs(context).getString(metaKeyFor(context, uri), null) ?: return 0L
        return meta.substringBefore('|').toLongOrNull() ?: 0L
    }
}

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

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(context: Context): Set<String> {
        cachedSet?.let { return it }
        return synchronized(lock) {
            cachedSet ?: (prefs(context).getStringSet(KEY, emptySet())?.toSet() ?: emptySet())
                .also { cachedSet = it }
        }
    }

    fun contains(context: Context, uri: Uri): Boolean = all(context).contains(uri.toString())

    fun add(context: Context, uri: Uri, source: String = "Manual") {
        val uriStr = uri.toString()
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val next = all(context).toMutableSet().apply { add(uriStr) }.toSet()
            cachedSet = next
            prefs(context).edit()
                .putStringSet(KEY, next)
                .putString("$KEY_META${uri}", "$now|$source")
                .apply()
        }
        PhotoMind.invalidate()
    }

    fun remove(context: Context, uri: Uri) {
        val uriStr = uri.toString()
        synchronized(lock) {
            val next = all(context).toMutableSet().apply { remove(uriStr) }.toSet()
            cachedSet = next
            prefs(context).edit()
                .putStringSet(KEY, next)
                .remove("$KEY_META${uri}")
                .apply()
        }
        PhotoMind.invalidate()
    }

    fun sourceOf(context: Context, uri: Uri): String? {
        val meta = prefs(context).getString("$KEY_META${uri}", null) ?: return null
        return meta.substringAfter('|', "")
    }

    fun savedTimeOf(context: Context, uri: Uri): Long {
        val meta = prefs(context).getString("$KEY_META${uri}", null) ?: return 0L
        return meta.substringBefore('|').toLongOrNull() ?: 0L
    }
}

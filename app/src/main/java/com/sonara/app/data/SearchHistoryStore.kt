package com.sonara.app.data

import android.content.Context
import org.json.JSONArray

/**
 * Local search history, stored the way md3Music stores it: a plain string
 * list in SharedPreferences (md3's `search_history` key), newest first,
 * deduplicated, capped at [MAX_ITEMS]. Android's putStringSet is unordered,
 * so the list is kept as a JSON array string under the same key name.
 */
class SearchHistoryStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("aura.search", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): List<String> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optString(it).takeIf { word -> word.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(words: List<String>) {
        val array = JSONArray()
        words.take(MAX_ITEMS).forEach { array.put(it) }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    companion object {
        private const val KEY = "search_history"
        const val MAX_ITEMS = 10
    }
}

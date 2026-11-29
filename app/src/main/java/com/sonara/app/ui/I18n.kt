package com.sonara.app.ui

/**
 * All UI text goes through tr. Since r7 the app ships Chinese-only: the
 * language is pinned to Simplified Chinese, no language packs are loaded,
 * and tr always returns the Chinese fallback passed at the call site.
 */
object I18n {
    val language: String = "zh"
    fun text(key: String, fallback: String): String = fallback
}
fun tr(key: String, fallback: String): String = I18n.text(key, fallback)

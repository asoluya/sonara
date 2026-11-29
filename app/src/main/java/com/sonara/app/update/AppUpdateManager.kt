// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.sonara.app.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class UpdateInfo(
    val versionName: String,
    val releaseNoteUrl: String,
    val apkUrl: String,
    val apkSize: Long,
)

/**
 * Update checks read the latest GitHub Release of the user's own repo
 * (asoluya/sonara). The upstream AuraPlayer endpoints are gone: ColdP's
 * update.json (GitHub Pages + raw fallback) and the Gitee cloud-disk channel.
 * In the new scheme the release tag carries the version, the release body is
 * the changelog and the APK is a release asset; versions are compared by
 * dotted version name because GitHub releases have no versionCode.
 */
internal object AppUpdateManager {
    private const val RELEASES_LATEST_URL = "https://api.github.com/repos/asoluya/sonara/releases/latest"

    @Volatile
    var startupUpdateChecked: Boolean = false

    @Volatile
    var startupUpdatePending: UpdateInfo? = null

    fun fetchUpdateInfo(): UpdateInfo = parseUpdateInfo(httpGet(RELEASES_LATEST_URL, acceptJson = true))

    fun parseUpdateInfo(raw: String): UpdateInfo {
        val json = JSONObject(raw)
        val versionName = json.optString("tag_name").trim().removePrefix("v").removePrefix("V")
        require(versionName.isNotBlank()) { "Release has no tag" }
        val assets = json.optJSONArray("assets")
        var apkUrl = ""
        var apkSize = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                apkUrl = asset.optString("browser_download_url")
                apkSize = asset.optLong("size", 0L)
                if (name.startsWith("Sonara", ignoreCase = true)) break
            }
        }
        require(apkUrl.isNotBlank()) { "Release has no APK asset" }
        return UpdateInfo(
            versionName = versionName,
            releaseNoteUrl = json.optString("html_url"),
            apkUrl = apkUrl,
            apkSize = apkSize,
        )
    }

    /** The changelog is the release body itself; [url] (the release page) is kept for signature compatibility. */
    fun fetchReleaseNote(url: String): String =
        JSONObject(httpGet(RELEASES_LATEST_URL, acceptJson = true)).optString("body").trim()

    fun isUpdateAvailable(info: UpdateInfo): Boolean =
        compareVersions(info.versionName, BuildConfig.VERSION_NAME) > 0

    private fun compareVersions(a: String, b: String): Int {
        val pa = versionParts(a)
        val pb = versionParts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    private fun versionParts(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '+')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    fun stripMarkdown(value: String): String = value
        .replace(Regex("^\\s{0,3}#{1,6}\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("[*_~`]+"), "")
        .replace(Regex("!\\[([^]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("^\\s*[-+*]\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("^\\s*\\d+[.)]\\s+", RegexOption.MULTILINE), "")

    fun formatApkSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024f)
        else -> "$bytes B"
    }

    fun hasRootAccess(): Boolean = runCatching {
        Runtime.getRuntime().exec(arrayOf("su", "-c", "id")).let { process ->
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.errorStream.close()
            process.waitFor(2, TimeUnit.SECONDS) && output.contains("uid=0")
        }
    }.getOrDefault(false)

    fun installDownloadedApk(context: Context, downloadId: Long): Boolean = runCatching {
        val manager = context.getSystemService(DownloadManager::class.java) ?: return@runCatching false
        val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId)) ?: return@runCatching false
        val uri = cursor.use {
            if (!it.moveToFirst()) return@use null
            it.getString(it.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
        } ?: return@runCatching false
        val path = Uri.parse(uri).path ?: return@runCatching false
        val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "pm install -r $path"))
        process.inputStream.close()
        process.errorStream.close()
        process.waitFor() == 0
    }.getOrDefault(false)

    private fun httpGet(url: String, acceptJson: Boolean): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            requestMethod = "GET"
            if (acceptJson) setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Sonara/${BuildConfig.VERSION_NAME}")
        }
        return try {
            check(connection.responseCode in 200..299) { "HTTP ${connection.responseCode}" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

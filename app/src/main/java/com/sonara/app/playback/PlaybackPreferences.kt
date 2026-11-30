package com.sonara.app.playback

import android.content.Context
import com.sonara.app.data.kugouHash

enum class StreamQuality(val level: String) { STANDARD("standard"), HIGHER("higher"), HIGH("exhigh"), LOSSLESS("lossless"), HIRES("hires"), SPATIAL("jyeffect"), SURROUND("sky"), DOLBY("dolby"), VIVID("vivid"), MASTER("jymaster") }

/** Kept separate from appearance/library preferences; shared with the playback service. */
class PlaybackPreferences(context: Context) {
    companion object {
        const val CELLULAR_QUALITY_FOLLOW = "follow"
        const val DEFAULT_AUDIO_CACHE_MAX_MB = 2048
        val AUDIO_CACHE_LIMIT_OPTIONS_MB = listOf(512, 1024, 2048, 4096, 8192)
    }

    private val prefs = context.getSharedPreferences("aura.playback", Context.MODE_PRIVATE)
    private val bootCount = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
    var quality: StreamQuality
        get() = StreamQuality.entries.firstOrNull { it.level == prefs.getString("quality", "standard") } ?: StreamQuality.STANDARD
        set(value) { prefs.edit().putString("quality", value.level).apply() }
    /** The single cloud (Kugou) stream quality. The stored key predates the Kugou-only cleanup and is kept so existing installs keep their choice. */
    var cloudQuality: StreamQuality
        get() {
            val raw = prefs.getString("netease_quality", null) ?: prefs.getString("quality", StreamQuality.STANDARD.level)
            return StreamQuality.entries.firstOrNull { it.level == raw } ?: StreamQuality.STANDARD
        }
        set(value) { prefs.edit().putString("netease_quality", value.level).putString("quality", value.level).apply() }

    fun defaultQuality(): StreamQuality = cloudQuality
    /** Maximum stream quality allowed on metered (cellular) networks; null means follow [quality]. */
    var cellularQuality: StreamQuality?
        get() {
            val raw = prefs.getString("cellular_quality", StreamQuality.STANDARD.level)
            if (raw == CELLULAR_QUALITY_FOLLOW) return null
            return StreamQuality.entries.firstOrNull { it.level == raw } ?: StreamQuality.STANDARD
        }
        set(value) {
            prefs.edit().putString("cellular_quality", value?.level ?: CELLULAR_QUALITY_FOLLOW).apply()
        }
    /**
     * The stream quality used on metered (mobile data) networks (r32).
     * The dual per-network settings replaced the former cellular cap:
     * unmetered streams take [cloudQuality] (the 「WiFi 下音质」 row),
     * metered streams take this value outright. Until the user picks a
     * tier here, the getter falls back to the legacy effective value —
     * [cloudQuality] capped by the former [cellularQuality] — so an
     * upgraded install streams exactly as before.
     */
    var mobileQuality: StreamQuality
        get() {
            prefs.getString("mobile_quality", null)?.let { raw ->
                return StreamQuality.entries.firstOrNull { it.level == raw } ?: StreamQuality.STANDARD
            }
            val cap = cellularQuality ?: return cloudQuality
            return if (cloudQuality.ordinal <= cap.ordinal) cloudQuality else cap
        }
        set(value) { prefs.edit().putString("mobile_quality", value.level).apply() }
    var wifiOnlyMotionCover: Boolean
        get() = prefs.getBoolean("wifi_only_motion_cover", true)
        set(value) { prefs.edit().putBoolean("wifi_only_motion_cover", value).apply() }
    var audioCacheMaxMb: Int
        get() = prefs.getInt("audio_cache_max_mb", DEFAULT_AUDIO_CACHE_MAX_MB).coerceIn(512, 8192)
        set(value) { prefs.edit().putInt("audio_cache_max_mb", value.coerceIn(512, 8192)).apply() }

    /**
     * The single network decision point for stream quality (r32): a
     * metered connection streams at [mobileQuality], anything else at
     * the requested quality (which the queue stamps from [cloudQuality],
     * the 「WiFi 下音质」 row). Manual per-song picks bypass this in the
     * playback service and always win.
     */
    fun effectiveQuality(requested: StreamQuality, metered: Boolean): StreamQuality {
        if (!metered) return requested
        return mobileQuality
    }
    var translation: Boolean
        get() = prefs.getBoolean("translation", true)
        set(value) { prefs.edit().putBoolean("translation", value).apply() }
    var pronunciation: Boolean
        get() = prefs.getBoolean("pronunciation", true)
        set(value) { prefs.edit().putBoolean("pronunciation", value).apply() }
    var speed: Float
        get() = prefs.getFloat("speed", 1f).coerceIn(.5f, 3f)
        set(value) { prefs.edit().putFloat("speed", value.coerceIn(.5f, 3f)).apply() }
    var sleepDeadline: Long
        get() = if (prefs.getInt("sleepBootCount", -2) == bootCount) prefs.getLong("sleepDeadline", 0L) else 0L
        set(value) { prefs.edit().putLong("sleepDeadline", value).putInt("sleepBootCount", bootCount).apply() }
    var sleepMinutes: Int
        get() = prefs.getInt("sleepMinutes", 0)
        set(value) { prefs.edit().putInt("sleepMinutes", value).apply() }
}


data class StreamInfo(val level: String, val codec: String, val bitrate: Int, val sampleRate: Int, val bits: Int = 0, val isTrial: Boolean = false)
data class CloudQuality(val quality: StreamQuality, val audio: AudioDetails)
data class DownloadSource(val url: String, val codec: String, val quality: StreamQuality)
object PlaybackStreams {
    val kugouRecords = java.util.concurrent.ConcurrentHashMap<String, StreamInfo>()

    fun forSong(song: com.sonara.app.data.Song): StreamInfo? =
        if (song.provider == com.sonara.app.data.PROVIDER_KUGOU) {
            val hash = song.kugouHash()
            if (hash.isNotEmpty()) kugouRecords[hash.lowercase()] else null
        } else {
            null
        }
}

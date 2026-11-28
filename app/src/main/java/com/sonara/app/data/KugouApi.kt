package com.sonara.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Provider id stored on [Song.provider] / [CloudPlaylist.provider] for the Kugou source. */
const val PROVIDER_KUGOU = "kugou"

val Song.isKugou: Boolean get() = cloud && provider == PROVIDER_KUGOU

/** The Kugou track hash: the song's string identity ([Song.sourceId]), with the uri as fallback. */
fun Song.kugouHash(): String = sourceId.ifBlank {
    uri.substringAfter("aura://kugou/", "").substringBefore('?').trim('/')
}

/** A Kugou chart from /rank/list. Rank ids are numeric strings upstream. */
data class KugouRank(val id: Long, val name: String, val artwork: String)

/** Outcome of one automatic daily check-in attempt (see [KugouApi.autoCheckInIfNeeded]). */
enum class KugouCheckInResult { SKIPPED_DISABLED, SKIPPED_NOT_LOGGED_IN, SKIPPED_ALREADY, SKIPPED_UNAVAILABLE, SUCCESS, ALREADY, FAILED }

/**
 * Kotlin client for the Kugou （酷狗概念版） source, talking to the on-device Rust
 * API server ([KugouServer], vendored from md3Music's kugou_api_server) over
 * http://127.0.0.1:<port>. Mirrors the shape of [QqMusicApi]: blocking IO
 * resolvers for the playback layer plus suspend functions for the UI layer.
 *
 * Session state (token / userid / nickname / avatar / dfid) and the daily
 * check-in record live in the "aura.kugou" SharedPreferences. Auth travels
 * as a `cookie` query parameter, exactly like md3's Dart client.
 */
class KugouApi(
    context: Context,
    private val client: OkHttpClient = CloudHttpClient.api,
) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("aura.kugou", Context.MODE_PRIVATE)

    companion object {
        private const val URL_CACHE_MS = 8L * 60 * 1000

        /** Standalone lyric lookup for the lyrics layer; never throws. Blocking: the lyrics race runs its sources on IO threads. */
        fun lyricFor(context: Context, song: Song): String? = runCatching {
            KugouApi(context).lyricBlocking(song.kugouHash(), song.title)
        }.getOrNull()
    }

    // ------------------------------------------------------------- session

    fun token(): String = prefs.getString("token", "").orEmpty()
    fun userId(): String = prefs.getString("userid", "").orEmpty()
    fun hasSession(): Boolean = token().isNotBlank() && userId().isNotBlank()

    fun savedAccount(): CloudAccount? {
        val id = userId().toLongOrNull() ?: return null
        if (id <= 0L || token().isBlank()) return null
        return CloudAccount(id, prefs.getString("nickname", "").orEmpty().ifBlank { "酷狗用户 $id" },
            prefs.getString("avatar", "").orEmpty())
    }

    fun saveSession(token: String, userId: String, nickname: String = "", avatar: String = "") {
        prefs.edit().putString("token", token.trim()).putString("userid", userId.trim())
            .putString("nickname", nickname).putString("avatar", avatar).apply()
    }

    fun clearSession() {
        prefs.edit().remove("token").remove("userid").remove("nickname").remove("avatar").apply()
    }

    private fun cookieParam(): String? {
        val token = token()
        if (token.isBlank()) return null
        val parts = mutableListOf("token=$token", "userid=${userId()}")
        prefs.getString("dfid", "")?.takeIf { it.isNotBlank() }?.let { parts += "dfid=$it" }
        return parts.joinToString(";")
    }

    // ------------------------------------------------------------- transport

    private fun base(): String = KugouServer.baseUrl()
        ?: run {
            KugouServer.ensureStarted(appContext)
            KugouServer.baseUrl()
        }
        ?: throw CloudApiException(0, "KUGOU_SERVER_UNAVAILABLE")

    private fun requestBlocking(
        path: String,
        values: Map<String, String> = emptyMap(),
        jsonBody: JSONObject? = null,
        auth: Boolean = true,
    ): JSONObject {
        val builder = (base() + "/" + path.trimStart('/')).toHttpUrl().newBuilder()
        values.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        if (auth) cookieParam()?.let { builder.addQueryParameter("cookie", it) }
        val request = Request.Builder().url(builder.build()).header("Accept", "application/json")
        if (jsonBody != null) {
            request.post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
        }
        client.newCall(request.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful && text.isBlank()) throw CloudApiException(response.code, "HTTP ${response.code}")
            return try { JSONObject(text) } catch (_: Exception) { throw IOException("INVALID_RESPONSE") }
        }
    }

    private suspend fun request(
        path: String,
        values: Map<String, String> = emptyMap(),
        jsonBody: JSONObject? = null,
        auth: Boolean = true,
    ): JSONObject = withContext(Dispatchers.IO) { requestBlocking(path, values, jsonBody, auth) }

    /** Registers the device with the local server once; stores the dfid for the auth cookie. */
    suspend fun registerDevice() = withContext(Dispatchers.IO) {
        if (prefs.getString("dfid", "")?.isNotBlank() == true) return@withContext
        runCatching {
            val data = requestBlocking("register/dev", auth = false).optJSONObject("data")
            data?.optString("dfid")?.takeIf { it.isNotBlank() }?.let {
                prefs.edit().putString("dfid", it).apply()
            }
        }
        Unit
    }

    // ------------------------------------------------------------- account / login

    suspend fun account(): CloudAccount = withContext(Dispatchers.IO) {
        if (!hasSession()) throw CloudApiException(301, "LOGIN_REQUIRED")
        val detail = runCatching { requestBlocking("user/detail") }.getOrNull()
        val data = detail?.optJSONObject("data")
        val nickname = data?.optString("nickname")?.takeIf { it.isNotBlank() }
            ?: data?.optString("nick_name")?.takeIf { it.isNotBlank() }
            ?: prefs.getString("nickname", "").orEmpty()
        val avatar = data?.optString("pic")?.takeIf { it.isNotBlank() }
            ?: data?.optString("avatar")?.takeIf { it.isNotBlank() }
            ?: prefs.getString("avatar", "").orEmpty()
        val account = CloudAccount(userId().toLongOrNull() ?: 0L, nickname.ifBlank { "酷狗用户 ${userId()}" }, avatar)
        if (nickname.isNotBlank() || avatar.isNotBlank()) {
            prefs.edit().putString("nickname", account.nickname).putString("avatar", account.avatar).apply()
        }
        account
    }

    /** Step 1 of QR login: returns the QR session key. */
    suspend fun loginQrKey(): String = withContext(Dispatchers.IO) {
        val data = requestBlocking("login/qr/key",
            mapOf("timestamp" to System.currentTimeMillis().toString()), auth = false).optJSONObject("data")
        data?.optString("qrcode")?.takeIf { it.isNotBlank() }
            ?: throw CloudApiException(0, "QR_KEY_MISSING")
    }

    /** Step 2 of QR login: returns the QR code image (base64 PNG, data URI, or http URL). */
    suspend fun loginQrImage(key: String): String = withContext(Dispatchers.IO) {
        val data = requestBlocking("login/qr/create",
            mapOf("key" to key, "qrimg" to "true", "timestamp" to System.currentTimeMillis().toString()),
            auth = false).optJSONObject("data")
        val base64 = data?.optString("base64").orEmpty()
        if (base64.isNotBlank()) return@withContext if (base64.startsWith("data:")) base64 else "data:image/png;base64,$base64"
        data?.optString("url")?.takeIf { it.isNotBlank() } ?: throw CloudApiException(0, "QR_IMAGE_MISSING")
    }

    /**
     * Step 3 of QR login: polls the scan state. Returns the saved [CloudAccount]
     * once the user confirms on their phone, or null while still waiting.
     * Status convention (KuGouMusicApi): 0 expired, 1 waiting, 2 scanned, 4 success.
     */
    suspend fun loginQrCheck(key: String): CloudAccount? = withContext(Dispatchers.IO) {
        val json = requestBlocking("login/qr/check",
            mapOf("key" to key, "timestamp" to System.currentTimeMillis().toString()), auth = false)
        val data = json.optJSONObject("data") ?: json
        val token = data.optString("token").takeIf { it.isNotBlank() }
            ?: data.optString("access_token").takeIf { it.isNotBlank() }
        val userid = data.optString("userid").takeIf { it.isNotBlank() }
            ?: data.optLong("userid", 0L).takeIf { it > 0L }?.toString()
        if (token != null && userid != null) {
            saveSession(token, userid)
            runCatching { account() }.getOrNull() ?: savedAccount()
        } else {
            if (data.optInt("status", -1) == 0) throw CloudApiException(0, "QR_EXPIRED")
            null
        }
    }

    // ------------------------------------------------------------- catalogue

    /** [offset] is a zero-based page index, like [QqMusicApi.search]. */
    suspend fun search(query: String, offset: Int = 0, pageSize: Int = 30): CloudPage<Song> = withContext(Dispatchers.IO) {
        registerDevice()
        val page = offset + 1
        val json = requestBlocking("search", mapOf(
            "keywords" to query, "page" to "$page", "pagesize" to "$pageSize", "type" to "song"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("lists") ?: data.optJSONArray("songs") ?: data.optJSONArray("info") ?: JSONArray()
        val songs = parseSongs(list)
        val total = data.optInt("total", 0)
        CloudPage(songs, page, songs.isNotEmpty() && (total == 0 || page * pageSize < total), total.takeIf { it > 0 })
    }

    suspend fun searchPlaylists(query: String, offset: Int = 0, pageSize: Int = 30): CloudPage<CloudPlaylist> = withContext(Dispatchers.IO) {
        registerDevice()
        val page = offset + 1
        val json = requestBlocking("search", mapOf(
            "keywords" to query, "page" to "$page", "pagesize" to "$pageSize", "type" to "special"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("lists") ?: data.optJSONArray("info") ?: JSONArray()
        val items = parsePlaylists(list)
        val total = data.optInt("total", 0)
        CloudPage(items, page, items.isNotEmpty() && (total == 0 || page * pageSize < total), total.takeIf { it > 0 })
    }

    suspend fun playlistSongs(id: Long, offset: Int = 0, pageSize: Int = 100): CloudPage<Song> = withContext(Dispatchers.IO) {
        val page = offset + 1
        val json = requestBlocking("playlist/track/all", mapOf(
            "listid" to "$id", "page" to "$page", "pagesize" to "$pageSize"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("list") ?: data.optJSONArray("songs") ?: data.optJSONArray("info") ?: JSONArray()
        val songs = parseSongs(list).distinctBy { it.key }
        val total = data.optInt("total", data.optInt("song_count", 0))
        CloudPage(songs, page, songs.isNotEmpty() && (total == 0 || page * pageSize < total), total.takeIf { it > 0 })
    }

    suspend fun recommendedPlaylists(pageSize: Int = 30): List<CloudPlaylist> = withContext(Dispatchers.IO) {
        val json = requestBlocking("top/playlist", mapOf("page" to "1", "pagesize" to "$pageSize"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("list") ?: data.optJSONArray("info") ?: data.optJSONArray("playlists") ?: JSONArray()
        parsePlaylists(list)
    }

    suspend fun recommendSongs(pageSize: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        registerDevice()
        val json = requestBlocking("recommend/songs")
        val data = json.optJSONObject("data") ?: json
        val list = when {
            data.optJSONArray("list") != null -> data.optJSONArray("list")
            data.optJSONArray("songs") != null -> data.optJSONArray("songs")
            data.optJSONArray("song_list") != null -> data.optJSONArray("song_list")
            json.optJSONArray("data") != null -> json.optJSONArray("data")
            else -> JSONArray()
        }
        parseSongs(list ?: JSONArray()).take(pageSize)
    }

    suspend fun ranks(): List<KugouRank> = withContext(Dispatchers.IO) {
        val json = requestBlocking("rank/list", mapOf("withsong" to "0"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("list") ?: data.optJSONArray("info") ?: JSONArray()
        (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optLong("rankid", o.optLong("rank_id", o.optLong("id", 0L)))
            val name = o.optString("rankname", o.optString("rank_name", o.optString("name")))
            if (id <= 0L || name.isBlank()) return@mapNotNull null
            val artwork = o.optString("imgurl", o.optString("pic", o.optString("cover"))).replace("{size}", "480")
            KugouRank(id, name, artwork)
        }
    }

    suspend fun rankSongs(rankId: Long, offset: Int = 0, pageSize: Int = 100): CloudPage<Song> = withContext(Dispatchers.IO) {
        val page = offset + 1
        val json = requestBlocking("rank/audio", mapOf(
            "rankid" to "$rankId", "rank_cid" to "0", "page" to "$page", "pagesize" to "$pageSize"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("songlist") ?: data.optJSONArray("list") ?: data.optJSONArray("songs")
            ?: data.optJSONArray("info") ?: JSONArray()
        val songs = parseSongs(list).distinctBy { it.key }
        CloudPage(songs, page, songs.isNotEmpty() && songs.size >= pageSize, null)
    }

    suspend fun songDetail(hash: String): Song? = withContext(Dispatchers.IO) {
        val json = requestBlocking("audio", mapOf("hash" to hash.lowercase()))
        val data = json.optJSONObject("data") ?: return@withContext null
        parseSongs(JSONArray().put(data)).firstOrNull()
    }

    /** Plain LRC text for [hash] from /lyric, or null when the server has none. */
    suspend fun lyric(hash: String, songName: String = ""): String? = withContext(Dispatchers.IO) { lyricBlocking(hash, songName) }

    fun lyricBlocking(hash: String, songName: String = ""): String? {
        if (hash.isBlank()) return null
        val json = runCatching {
            requestBlocking("lyric", mapOf("hash" to hash.lowercase(), "fmt" to "lrc", "decode" to "true"))
        }.getOrNull() ?: return null
        val data = json.optJSONObject("data") ?: json
        val text = data.optString("lyric").takeIf { it.isNotBlank() }
            ?: data.optString("content").takeIf { it.isNotBlank() }
            ?: data.optString("lrc").takeIf { it.isNotBlank() }
        return text?.takeIf { it.contains('[') }
    }

    // ------------------------------------------------------------- playback

    private data class CachedUrl(val url: String, val info: com.sonara.app.playback.StreamInfo, val expiresAtMs: Long)

    private val resolvedUrlCache = object : LinkedHashMap<String, CachedUrl>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedUrl>?) = size > 128
    }

    /** Quality ladder for a requested Aura level, best first (Kugou quality codes). */
    private fun qualityChain(level: String): List<String> = when (level) {
        "hires", "jymaster", "vivid", "jyeffect", "sky", "dolby" -> listOf("high", "flac", "320", "128")
        "lossless" -> listOf("flac", "320", "128")
        "exhigh", "higher" -> listOf("320", "128")
        else -> listOf("128")
    }

    fun resolveBlocking(hash: String, level: String = "standard"): String {
        val cleanHash = hash.trim().lowercase()
        if (cleanHash.isBlank()) throw IOException("INVALID_SONG")
        val cacheKey = "$cleanHash:$level"
        val now = System.currentTimeMillis()
        synchronized(resolvedUrlCache) {
            resolvedUrlCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let { cached ->
                com.sonara.app.playback.PlaybackStreams.kugouRecords[cleanHash] = cached.info
                return cached.url
            }
        }
        if (prefs.getString("dfid", "")?.isBlank() != false) {
            runCatching { requestBlocking("register/dev", auth = false) }
                .getOrNull()?.optJSONObject("data")?.optString("dfid")
                ?.takeIf { it.isNotBlank() }?.let { prefs.edit().putString("dfid", it).apply() }
        }
        var failure: Throwable? = null
        for (quality in qualityChain(level)) {
            val json = runCatching {
                requestBlocking("song/url", mapOf("hash" to cleanHash, "quality" to quality))
            }.getOrElse { failure = it; null } ?: continue
            val data = json.optJSONObject("data") ?: json
            val rawUrl = data.opt("url") ?: data.opt("play_url")
            val url = when (rawUrl) {
                is JSONArray -> rawUrl.optString(0)
                else -> rawUrl?.toString().orEmpty()
            }.takeIf { it.startsWith("http") } ?: continue
            val fileSize = data.optLong("fileSize", data.optLong("file_size", data.optLong("FileSize", 0L)))
            val failProcess = data.optJSONArray("fail_process")
            val trial = (0 until (failProcess?.length() ?: 0)).any { failProcess?.optString(it) == "buy" } ||
                (fileSize in 1 until 200L * 1024)
            val bitrate = data.optInt("bitRate", data.optInt("bitrate", 0))
            val info = when (quality) {
                "128" -> com.sonara.app.playback.StreamInfo("standard", "MP3", bitrate.takeIf { it > 0 } ?: 128_000, 0, isTrial = trial)
                "320" -> com.sonara.app.playback.StreamInfo("exhigh", "MP3", bitrate.takeIf { it > 0 } ?: 320_000, 0, isTrial = trial)
                "flac" -> com.sonara.app.playback.StreamInfo("lossless", "FLAC", bitrate, 0, isTrial = trial)
                else -> com.sonara.app.playback.StreamInfo("hires", "FLAC", bitrate, 0, isTrial = trial)
            }
            com.sonara.app.playback.PlaybackStreams.kugouRecords[cleanHash] = info
            synchronized(resolvedUrlCache) {
                resolvedUrlCache[cacheKey] = CachedUrl(url, info, now + URL_CACHE_MS)
            }
            return url
        }
        throw failure ?: IOException("UNAVAILABLE_SONG")
    }

    // ------------------------------------------------------------- daily check-in （概念版双签到）

    /** Server time in epoch seconds (GET /server/now), or 0 when unavailable. */
    suspend fun serverNow(): Long = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestBlocking("server/now", auth = false)
            val data = json.optJSONObject("data") ?: json
            data.optLong("timestamp", 0L).let { if (it > 1_000_000_000_000L) it / 1000 else it }
        }.getOrDefault(0L)
    }

    private fun todayString(serverSec: Long): String {
        val ms = if (serverSec > 0L) serverSec * 1000 else System.currentTimeMillis()
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
    }

    /** Step 1: claim today's listening VIP. Returns the raw response for code inspection. */
    suspend fun claimDayVip(receiveDay: String): JSONObject = request(
        "youth/day/vip", jsonBody = JSONObject().put("receive_day", receiveDay))

    /** Step 2: upgrade today's VIP to the concept-edition SVIP. */
    suspend fun upgradeDayVip(): JSONObject = request("youth/day/vip/upgrade")

    fun lastCheckInDate(): String = prefs.getString("checkInDate", "").orEmpty()
    fun lastCheckInStatus(): String = prefs.getString("checkInStatus", "").orEmpty()

    private fun recordCheckIn(date: String, status: String) {
        prefs.edit().putString("checkInDate", date).putString("checkInStatus", status)
            .putLong("checkInTime", System.currentTimeMillis()).apply()
    }

    /**
     * The concept edition's daily double check-in, run silently at app start:
     * claim the listening VIP, then upgrade it to concept SVIP. Mirrors
     * md3Music's autoReceiveVipIfNeeded semantics, including its success
     * codes (131001 already claimed; 20030/297002 already upgraded).
     * Never throws; the outcome is persisted for the settings page.
     */
    suspend fun autoCheckInIfNeeded(enabled: Boolean): KugouCheckInResult = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext KugouCheckInResult.SKIPPED_DISABLED
        if (!hasSession()) return@withContext KugouCheckInResult.SKIPPED_NOT_LOGGED_IN
        val today = todayString(serverNow())
        if (lastCheckInDate() == today) return@withContext KugouCheckInResult.SKIPPED_ALREADY
        try {
            registerDevice()
            val claim = claimDayVip(today)
            val claimCode = claim.optInt("error_code", -1)
            val claimOk = claim.optInt("status", 0) == 1 || claimCode == 0
            val already = claimCode == 131001
            if (!claimOk && !already) {
                recordCheckIn(today, "failed:$claimCode")
                return@withContext KugouCheckInResult.FAILED
            }
            var upgraded = false
            runCatching { upgradeDayVip() }.getOrNull()?.let { upgrade ->
                val code = upgrade.optInt("error_code", -1)
                val msg = upgrade.optString("error_msg", upgrade.optString("msg"))
                upgraded = upgrade.optInt("status", 0) == 1 || code == 0 || code == 20030 ||
                    code == 131001 || code == 297002 ||
                    listOf("已升级", "已领取", "已签到", "升级过", "已领取过", "已是").any { msg.contains(it) } ||
                    msg.lowercase().contains("already")
            }
            recordCheckIn(today, if (already) "already" else if (upgraded) "success+svip" else "success")
            if (already) KugouCheckInResult.ALREADY else KugouCheckInResult.SUCCESS
        } catch (e: Exception) {
            // Silent by design (e.g. error_code 20028 asks for a captcha the
            // automatic path must never surface). The date is NOT recorded,
            // so a later cold start today may retry.
            if (e is CloudApiException && e.message == "KUGOU_SERVER_UNAVAILABLE") {
                KugouCheckInResult.SKIPPED_UNAVAILABLE
            } else {
                KugouCheckInResult.FAILED
            }
        }
    }

    // ------------------------------------------------------------- parsing

    private fun flatten(o: JSONObject): JSONObject {
        val merged = JSONObject()
        for (key in listOf("album_info", "albuminfo", "audio", "audio_info", "song_info", "base", "rec_song_info")) {
            val nested = o.optJSONObject(key) ?: continue
            val names = nested.names() ?: continue
            for (i in 0 until names.length()) {
                val k = names.getString(i)
                if (!merged.has(k)) merged.put(k, nested.opt(k))
            }
        }
        val names = o.names() ?: return merged
        for (i in 0 until names.length()) {
            val k = names.getString(i)
            merged.put(k, o.opt(k))
        }
        return merged
    }

    private fun JSONObject.str(vararg keys: String): String {
        for (k in keys) {
            val v = opt(k) ?: continue
            if (v is JSONArray) {
                if (v.length() > 0) return v.optString(0)
                continue
            }
            val s = v.toString()
            if (s.isNotBlank() && s != "null") return s
        }
        return ""
    }

    internal fun parseSongs(array: JSONArray): List<Song> = (0 until array.length()).mapNotNull { i ->
        val raw = array.optJSONObject(i) ?: return@mapNotNull null
        val o = flatten(raw)
        val hash = o.str("hash", "FileHash", "Hash128", "SQFileHash", "HQFileHash", "sd_hash")
        if (hash.isBlank()) return@mapNotNull null
        var title = o.str("songname", "SongName", "name", "ori_audio_name")
        var artist = singerNames(o)
        if (title.isBlank()) {
            val fileName = o.str("FileName", "filename")
            val sep = fileName.indexOf(" - ")
            if (sep > 0) {
                if (artist.isBlank()) artist = fileName.substring(0, sep).trim()
                title = fileName.substring(sep + 3).trim()
            } else {
                title = fileName
            }
        }
        if (title.isBlank()) return@mapNotNull null
        val album = o.str("album_name", "AlbumName", "albumname")
        val albumId = o.str("album_id", "AlbumID", "albumid").toLongOrNull() ?: 0L
        val artistId = o.str("artist_id", "SingerId", "singerid", "AuthorID").toLongOrNull() ?: 0L
        val rawDuration = o.optLong("duration", o.optLong("Duration", o.optLong("timeLength", 0L)))
        val durationMs = when {
            rawDuration <= 0L -> 0L
            rawDuration < 20_000L -> rawDuration * 1000L
            else -> rawDuration
        }
        val artwork = o.str("sizable_cover", "cover", "img", "Image", "album_img").replace("{size}", "480")
        val vip = o.optInt("privilege", 0) >= 10 || o.optInt("is_vip", 0) == 1
        val numericId = o.str("album_audio_id", "AlbumAudioID", "audio_id").toLongOrNull()?.takeIf { it > 0L }
            ?: (hash.hashCode().toLong() and 0x7fffffffL)
        Song(
            id = numericId,
            title = title,
            artist = artist,
            album = album,
            albumId = albumId,
            artistId = artistId,
            duration = durationMs,
            uri = "aura://kugou/$hash",
            artwork = artwork,
            cloud = true,
            provider = PROVIDER_KUGOU,
            vip = vip,
            sourceId = hash,
        )
    }

    private fun singerNames(o: JSONObject): String {
        for (key in listOf("Singers", "singers", "singerinfo", "authors")) {
            val arr = o.optJSONArray(key) ?: continue
            val names = (0 until arr.length()).mapNotNull { j ->
                arr.optJSONObject(j)?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: arr.optJSONObject(j)?.optString("author_name")?.takeIf { it.isNotBlank() }
            }
            if (names.isNotEmpty()) return names.joinToString(" / ")
        }
        return o.str("author_name", "SingerName", "singername", "artist_name")
    }

    internal fun parsePlaylists(array: JSONArray): List<CloudPlaylist> = (0 until array.length()).mapNotNull { i ->
        val raw = array.optJSONObject(i) ?: return@mapNotNull null
        val o = flatten(raw)
        val id = o.str("listid", "list_id", "specialid", "special_id", "id").toLongOrNull() ?: return@mapNotNull null
        val name = o.str("specialname", "special_name", "name", "title", "list_name")
        if (name.isBlank()) return@mapNotNull null
        val count = o.optInt("song_count", o.optInt("songcount", o.optInt("count", 0)))
        val artwork = o.str("imgurl", "img", "pic", "cover", "sizable_cover").replace("{size}", "480")
        CloudPlaylist(id, name, count, artwork, provider = PROVIDER_KUGOU)
    }
}

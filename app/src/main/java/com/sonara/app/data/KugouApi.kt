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

/** One hot-search board from /search/hot (md3's HotSearchBoard): a named
 * chart （热搜榜 / 飙升榜 / …) with its hot words in rank order. */
data class KugouHotBoard(val name: String, val keywords: List<String>)

data class KugouArtist(val id: Long, val name: String, val artwork: String, val songCount: Int = 0)

/** One /search/album hit (r20): the album name-resolution fallback's currency. */
data class KugouAlbum(val id: Long, val name: String, val artist: String, val artwork: String)

/** One /user/playlist row: the parsed playlist plus the fields md3 uses to
 * split created vs collected (see [KugouApi.userPlaylists]). */
data class KugouUserPlaylist(val playlist: CloudPlaylist, val type: Int, val source: Int, val listCreateUserid: String, val isDef: Int = 0)

data class KugouRadio(val id: String, val name: String, val artwork: String, val description: String = "")

/**
 * Outcome of one /user/cloud/upload call (r19). [ok] only when the
 * server's result line carried status 1 — any failed step of its five-step
 * flow (authorization, multipart, add_files) reports status 0 instead.
 * [busy] is the server's global one-upload-at-a-time rejection
 * (503 upload_busy), which the queue retries a few times before failing.
 * [matched] mirrors the result's matchInfo (KMR library match applied).
 */
data class CloudUploadOutcome(val ok: Boolean, val busy: Boolean, val matched: Boolean, val message: String)

/** Union VIP state from /user/vip/detail; [endTime] is the raw "yyyy-MM-dd HH:mm:ss" string. */
data class KugouVipInfo(val isVip: Boolean, val productName: String, val endTime: String)

/** One quality tier a song actually has (see [KugouApi.songQualityAccess]);
 * [locked] when this account cannot obtain the tier (VIP/paid gate). */
data class KugouQualityOption(val quality: com.sonara.app.playback.StreamQuality, val locked: Boolean)

/** Outcome of one automatic daily check-in attempt (see [KugouApi.autoCheckInIfNeeded]). */
enum class KugouCheckInResult { SKIPPED_DISABLED, SKIPPED_NOT_LOGGED_IN, SKIPPED_ALREADY, SKIPPED_UNAVAILABLE, SUCCESS, ALREADY, FAILED }

/** One candidate account when a phone number is bound to several Kugou accounts (cellphone login). */
data class KugouLoginAccount(val userId: String, val nickname: String, val avatar: String)

/** Outcome of an SMS-code login attempt (see [KugouApi.loginByCellphone]). */
sealed interface KugouCellphoneResult {
    data class Success(val account: CloudAccount) : KugouCellphoneResult
    data class ChooseAccount(val accounts: List<KugouLoginAccount>) : KugouCellphoneResult
}

/** A WeChat QR login session from /login/wx/create; [image] is base64 (JPEG) or an http URL. */
data class KugouWxSession(val uuid: String, val image: String)

/** One WeChat QR poll outcome (see [KugouApi.wxQrCheck]). */
sealed interface KugouWxCheck {
    data object Waiting : KugouWxCheck
    data object Scanned : KugouWxCheck
    data class Success(val account: CloudAccount) : KugouWxCheck
}

/** A QQ QR login session from /login/qq/qr/create; every field must be echoed back to the check call verbatim. */
data class KugouQqSession(
    val image: String,
    val qrsig: String,
    val ptqrtoken: String,
    val ptLoginSig: String,
    val ptOpenloginData: String,
    val xloginUrl: String,
    val cookie: String,
)

/** One QQ QR poll outcome (see [KugouApi.qqQrCheck]). */
sealed interface KugouQqCheck {
    data object Waiting : KugouQqCheck
    data object Scanned : KugouQqCheck
    data class Success(val account: CloudAccount) : KugouQqCheck
}

/** Trailing audio-file extension (md3's Song.displayName set). */
private val audioExtensionRegex = Regex("""\.(mp3|flac|wav|m4a|ogg|aac|ape|wma|opus)$""", RegexOption.IGNORE_CASE)

/** [name] without a trailing audio extension; unchanged when it has none. */
internal fun stripAudioExtension(name: String): String = name.replace(audioExtensionRegex, "").trim()

/**
 * [title] without a leading "<artist>" prefix (the merged
 * "歌手 - 歌名" form some Kugou payloads ship as the only title).
 * The guard is exact-match only — the full artist string or its
 * first-singer head, anchored at the title start, followed by a
 * separator, with a non-blank remainder (whose own trailing audio
 * extension also goes) — so a real title that merely contains
 * " - ", or whose head differs from the artist field, is kept
 * verbatim. Written for parseSongs in r26/r40; shared since r41
 * with the lyric search, which must query with the same clean
 * title the catalogue shows.
 *
 * r44: matching runs on outer-whitespace-trimmed copies (singer
 * names parsed out of singer arrays reach here untrimmed), while a
 * non-matching title is returned byte-identical. File-level since
 * r44 so every choke point cleans through this one implementation:
 * parseSongs, the playback queue restore (PlaybackService), the
 * MediaItem -> Song derivation (AuraViewModel.songFor / mediaItem)
 * and the downloads registry read (MusicDownloads) — persisted
 * titles written before the parse-side clean existed are washed
 * when they are read back, never re-parsed.
 */
internal fun stripArtistPrefix(title: String, artist: String): String {
    val cleanTitle = title.trim()
    val cleanArtist = artist.trim()
    if (cleanArtist.isBlank() || cleanTitle.isBlank()) return title
    val prefixCandidates = listOf(cleanArtist, cleanArtist.substringBefore(" / ")).distinct()
    for (candidate in prefixCandidates) {
        for (separator in listOf(" - ", "-")) {
            val prefix = candidate + separator
            if (!cleanTitle.startsWith(prefix)) continue
            val rest = cleanTitle.substring(prefix.length).trim()
            if (rest.isBlank()) continue
            return stripAudioExtension(rest)
        }
    }
    return title
}

/**
 * Kotlin client for the Kugou （酷狗概念版） source, talking to the on-device Rust
 * API server ([KugouServer], vendored from md3Music's kugou_api_server) over
 * http://127.0.0.1:<port>. Mirrors the shape of QQ 音乐接口: blocking IO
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

        /** Login create/poll calls must not be served from the local server's apicache (md3Music's noCache). */
        private val APICACHE_BYPASS = mapOf("x-apicache-bypass" to "1")

        /** Standalone lyric lookup for the lyrics layer; never throws. Blocking: the lyrics race runs its sources on IO threads. */
        fun lyricFor(context: Context, song: Song): String? = runCatching {
            KugouApi(context).lyricBlocking(song.kugouHash(), song.title, song.artist)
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
        headers: Map<String, String> = emptyMap(),
    ): JSONObject {
        val builder = (base() + "/" + path.trimStart('/')).toHttpUrl().newBuilder()
        values.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        if (auth) cookieParam()?.let { builder.addQueryParameter("cookie", it) }
        val request = Request.Builder().url(builder.build()).header("Accept", "application/json")
        headers.forEach { (k, v) -> request.header(k, v) }
        // r21: authenticated requests bypass the local server's apicache
        // (md3's caliber — its client sets x-apicache-bypass on EVERY
        // authed request). The cache key is host+url and any 200 response
        // is stored for 120s, so without this the collect/uncollect loop
        // read its own pre-change /user/playlist snapshot back: the
        // server-side write succeeded, the reload re-served the stale
        // list, and the UI state never moved — on device both directions
        // looked completely dead. Write calls themselves (playlist/add,
        // playlist/del, tracks/add) also re-dispatched instead of being
        // replayed from cache on a retry.
        if (auth && cookieParam() != null) request.header("x-apicache-bypass", "1")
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

    /** Server-provided error text (error_msg / msg), so login failures can surface the real reason. */
    private fun serverMessage(json: JSONObject, fallback: String): String =
        json.optString("error_msg").takeIf { it.isNotBlank() }
            ?: json.optString("msg").takeIf { it.isNotBlank() }
            ?: fallback

    /**
     * Shared login finish for the non-QR flows: reads token/userid out of a
     * login response's data object, persists them exactly like [loginQrCheck]
     * does, and resolves the account. Returns null when the credentials are
     * absent (caller decides whether that means "pick an account" or failure).
     */
    private suspend fun finishLogin(data: JSONObject): CloudAccount? {
        val token = data.optString("token").takeIf { it.isNotBlank() }
            ?: data.optString("access_token").takeIf { it.isNotBlank() }
        val userid = data.optString("userid").takeIf { it.isNotBlank() }
            ?: data.optLong("userid", 0L).takeIf { it > 0L }?.toString()
        if (token == null || userid == null) return null
        saveSession(token, userid)
        return runCatching { account() }.getOrNull() ?: savedAccount()
            ?: CloudAccount(userid.toLongOrNull() ?: 0L, "酷狗用户 $userid", "")
    }

    // ------------------------------------------------- cellphone (SMS code) login

    /**
     * Sends an SMS login code to [phone] via /captcha/sent.
     * Throws a [CloudApiException] carrying the server's message on failure.
     */
    suspend fun sendCaptcha(phone: String) = withContext(Dispatchers.IO) {
        val json = requestBlocking("captcha/sent", mapOf("mobile" to phone), auth = false)
        if (json.optInt("status", 0) != 1) {
            throw CloudApiException(json.optInt("error_code", 0), serverMessage(json, "CAPTCHA_SEND_FAILED"))
        }
    }

    /**
     * Logs in with a phone number + SMS code via /login/cellphone
     * (login_by_verifycode upstream). When the number is bound to several
     * accounts the upstream answers with an account list instead of a token
     * (wrapped by the local server as a non-1 status with data.info_list);
     * the caller then retries with the chosen [userId]. On success the
     * session is persisted exactly like the QR flow.
     */
    suspend fun loginByCellphone(phone: String, code: String, userId: String? = null): KugouCellphoneResult =
        withContext(Dispatchers.IO) {
            val values = mutableMapOf("mobile" to phone, "code" to code)
            userId?.takeIf { it.isNotBlank() }?.let { values["userid"] = it }
            val json = requestBlocking("login/cellphone", values, auth = false)
            val data = json.optJSONObject("data") ?: json
            if (json.optInt("status", 0) == 1) {
                finishLogin(data)?.let { return@withContext KugouCellphoneResult.Success(it) }
            }
            val candidates = parseLoginAccounts(data)
            if (candidates.isNotEmpty()) return@withContext KugouCellphoneResult.ChooseAccount(candidates)
            throw CloudApiException(json.optInt("error_code", 0), serverMessage(json, "LOGIN_FAILED"))
        }

    /** Parses the multi-account candidate list of a cellphone login response (md3Music field fallbacks). */
    private fun parseLoginAccounts(data: JSONObject): List<KugouLoginAccount> {
        val raw = data.optJSONArray("info_list") ?: data.optJSONArray("user_list")
            ?: data.optJSONArray("userList") ?: data.optJSONArray("lists") ?: data.optJSONArray("list")
            ?: return emptyList()
        return (0 until raw.length()).mapNotNull { i ->
            val o = raw.optJSONObject(i) ?: return@mapNotNull null
            val id = o.str("userid", "userId", "id", "user_id")
            if (id.isBlank()) return@mapNotNull null
            KugouLoginAccount(
                userId = id,
                nickname = o.str("nickname", "user_name", "name"),
                avatar = o.str("avatar", "pic", "img", "imgurl"),
            )
        }
    }

    // ------------------------------------------------------------- WeChat QR login

    /**
     * Creates a WeChat QR login session via /login/wx/create. The response is
     * root-level: {uuid, qrcode:{qrcodebase64, qrcodeurl}}; the image is JPEG.
     * The local server's apicache is bypassed, like md3Music's noCache calls.
     */
    suspend fun wxQrCreate(): KugouWxSession = withContext(Dispatchers.IO) {
        val json = requestBlocking("login/wx/create", auth = false, headers = APICACHE_BYPASS)
        val root = json.optJSONObject("data") ?: json
        val uuid = root.optString("uuid").takeIf { it.isNotBlank() }
            ?: throw CloudApiException(0, serverMessage(json, "WX_QR_MISSING"))
        val qr = root.optJSONObject("qrcode")
        val image = qr?.optString("qrcodebase64")?.takeIf { it.isNotBlank() }
            ?: qr?.optString("qrcodeurl")?.takeIf { it.isNotBlank() }
            ?: throw CloudApiException(0, "WX_QR_MISSING")
        KugouWxSession(uuid, image)
    }

    /**
     * Polls /login/wx/check once. Upstream wx_errcode: 408 waiting, 404
     * scanned, 403 rejected, 402 expired, 405 confirmed (carries wx_code,
     * exchanged for a Kugou session via /login/openplat). Unknown codes are
     * treated as "still waiting", mirroring md3Music.
     */
    suspend fun wxQrCheck(uuid: String): KugouWxCheck = withContext(Dispatchers.IO) {
        val json = requestBlocking("login/wx/check",
            mapOf("uuid" to uuid, "timestamp" to System.currentTimeMillis().toString()),
            auth = false, headers = APICACHE_BYPASS)
        when (val code = if (json.has("wx_errcode")) json.optInt("wx_errcode", -1) else json.optInt("status", -1)) {
            405 -> {
                val wxCode = json.optString("wx_code").takeIf { it.isNotBlank() }
                    ?: throw CloudApiException(0, "WX_CODE_MISSING")
                KugouWxCheck.Success(loginByOpenplat(wxCode))
            }
            404 -> KugouWxCheck.Scanned
            403 -> throw CloudApiException(0, "WX_QR_REJECTED")
            402 -> throw CloudApiException(0, "WX_QR_EXPIRED")
            else -> KugouWxCheck.Waiting
        }
    }

    /** Exchanges a WeChat auth code for a Kugou session via /login/openplat and persists it. */
    private suspend fun loginByOpenplat(code: String): CloudAccount = withContext(Dispatchers.IO) {
        val json = requestBlocking("login/openplat", mapOf("code" to code), auth = false)
        val data = json.optJSONObject("data") ?: json
        if (json.optInt("status", 0) == 1) {
            finishLogin(data)?.let { return@withContext it }
        }
        throw CloudApiException(json.optInt("error_code", 0), serverMessage(json, "WX_LOGIN_FAILED"))
    }

    // ------------------------------------------------------------- QQ QR login

    /**
     * Creates a QQ QR login session via /login/qq/qr/create. The response is
     * root-level and flat (not wrapped in data): the QR image plus the six
     * session fields that [qqQrCheck] must echo back verbatim.
     */
    suspend fun qqQrCreate(): KugouQqSession = withContext(Dispatchers.IO) {
        val json = requestBlocking("login/qq/qr/create", auth = false, headers = APICACHE_BYPASS)
        val root = json.optJSONObject("data") ?: json
        fun field(name: String): String = root.opt(name)?.toString()?.takeIf { it.isNotBlank() && it != "null" }
            ?: throw CloudApiException(0, serverMessage(json, "QQ_QR_MISSING"))
        KugouQqSession(
            image = field("qrcode"),
            qrsig = field("qrsig"),
            ptqrtoken = field("ptqrtoken"),
            ptLoginSig = field("pt_login_sig"),
            ptOpenloginData = field("pt_openlogin_data"),
            xloginUrl = field("xlogin_url"),
            cookie = field("cookie"),
        )
    }

    /**
     * Polls /login/qq/qr/check once with the session fields echoed verbatim.
     * In-progress states come back as a string status (wait / scanned /
     * expired / blocked); on success the local server transparently returns
     * the /login/openplat response (numeric status 1 + data.token), which is
     * persisted exactly like the QR flow.
     */
    suspend fun qqQrCheck(session: KugouQqSession): KugouQqCheck = withContext(Dispatchers.IO) {
        val values = mapOf(
            "qrsig" to session.qrsig,
            "ptqrtoken" to session.ptqrtoken,
            "pt_login_sig" to session.ptLoginSig,
            "pt_openlogin_data" to session.ptOpenloginData,
            "xlogin_url" to session.xloginUrl,
            "cookie" to session.cookie,
            "timestamp" to System.currentTimeMillis().toString(),
        )
        val json = requestBlocking("login/qq/qr/check", values, auth = false, headers = APICACHE_BYPASS)
        if (json.optInt("status", -1) == 1) {
            val data = json.optJSONObject("data") ?: json
            finishLogin(data)?.let { return@withContext KugouQqCheck.Success(it) }
            throw CloudApiException(json.optInt("error_code", 0), serverMessage(json, "QQ_LOGIN_FAILED"))
        }
        when (json.optString("status")) {
            "wait" -> KugouQqCheck.Waiting
            "scanned" -> KugouQqCheck.Scanned
            "expired" -> throw CloudApiException(0, "QQ_QR_EXPIRED")
            "blocked" -> throw CloudApiException(0, serverMessage(json, "QQ_BLOCKED"))
            else -> throw CloudApiException(0, serverMessage(json, "QQ_CHECK_FAILED"))
        }
    }

    // ------------------------------------------------------------- catalogue

    /** [offset] is a zero-based page index, like the other search endpoints. */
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

    suspend fun playlistSongs(playlist: CloudPlaylist, offset: Int = 0, pageSize: Int = 100): CloudPage<Song> = withContext(Dispatchers.IO) {
        val page = offset + 1
        // Routed the way md3 routes playlist songs (r18): a row from the
        // user's own list carries a subscription listId and goes to
        // /playlist/track/all/new (the cloudlist channel — the only one
        // that serves own/private lists); a public (special) row has no
        // listId and goes to /playlist/track/all, whose server handler
        // reads ONLY global_collection_id (or "id" as the same value). The
        // old code sent the numeric id as "listid" to track/all — a
        // parameter that handler never reads — so the gid went in empty
        // and every special playlist opened with 0 songs.
        val json = when {
            hasSession() && playlist.listId > 0 -> requestBlocking("playlist/track/all/new", mapOf(
                "listid" to "${playlist.listId}", "page" to "$page", "pagesize" to "$pageSize"))
            playlist.gid.isNotBlank() -> requestBlocking("playlist/track/all", mapOf(
                "global_collection_id" to playlist.gid, "page" to "$page", "pagesize" to "$pageSize"))
            hasSession() && playlist.id > 0 -> requestBlocking("playlist/track/all/new", mapOf(
                "listid" to "${playlist.id}", "page" to "$page", "pagesize" to "$pageSize"))
            else -> requestBlocking("playlist/track/all", mapOf(
                "id" to "${playlist.id}", "page" to "$page", "pagesize" to "$pageSize"))
        }
        // r19 (item 10): an upstream business failure (token rejected,
        // risk control, gateway error) comes back as HTTP 200 with
        // status != 1 / error_code != 0 and an empty data object. The old
        // code parsed that as a successful empty page, which the
        // ViewModel then cached as the playlist's terminal state. md3
        // distinguishes the two with isBizOk; do the same here and let
        // the caller mark the load failed (visible, retryable).
        if (json.has("status") && json.optInt("status", 1) != 1 ||
            json.has("error_code") && json.optInt("error_code", 0) != 0) {
            throw CloudApiException(json.optInt("error_code", -1),
                json.optString("msg").ifBlank { "PLAYLIST_SONGS_BIZ_ERROR" })
        }
        val data = json.optJSONObject("data") ?: json
        // md3's candidate caliber (KugouPlaylistSongs.fromJson): the
        // first NON-EMPTY of info / songs / list / tracks wins. The old
        // chain took the first key that merely existed, so a response
        // carrying an empty array under an earlier key (the nofilt
        // gateway emits several) short-circuited to zero songs.
        val list = listOf("info", "songs", "list", "tracks")
            .firstNotNullOfOrNull { key -> data.optJSONArray(key)?.takeIf { it.length() > 0 } }
            ?: JSONArray()
        val songs = parseSongs(list).distinctBy { it.key }
        val total = data.optInt("total", data.optInt("total_count", data.optInt("count", data.optInt("song_count", 0))))
        CloudPage(songs, page, songs.isNotEmpty() && (total == 0 || page * pageSize < total), total.takeIf { it > 0 })
    }

    /**
     * Every blacklisted song hash (lowercase FileHash) from
     * /blacklist/list (label=song), paged at the server maximum of 500
     * with md3's BlacklistProvider caps (stop when page*pagesize >=
     * total, hard cap 20 pages). Rows carry the hash in `song_k`.
     * Empty set on any failure — callers treat unknown as not-marked.
     */
    fun blacklistSongHashesBlocking(): Set<String> {
        if (!hasSession()) return emptySet()
        val hashes = linkedSetOf<String>()
        var page = 1
        while (page <= 20) {
            val json = try {
                requestBlocking("blacklist/list", mapOf(
                    "label" to "song", "page" to "$page", "pagesize" to "500"))
            } catch (e: Exception) {
                return hashes
            }
            if (json.has("status") && json.optInt("status", 1) != 1) return hashes
            val data = json.optJSONObject("data") ?: json
            val items = data.optJSONArray("items") ?: data.optJSONArray("list") ?: JSONArray()
            for (i in 0 until items.length()) {
                val key = items.optJSONObject(i)?.optString("song_k").orEmpty().trim().lowercase()
                if (key.isNotBlank()) hashes += key
            }
            val total = data.optInt("total", 0)
            if (items.length() == 0 || total == 0 || page * 500 >= total) break
            page++
        }
        return hashes
    }

    /**
     * Mark or unmark a song as 不感兴趣 via GET /blacklist (md3's
     * editBlacklist caliber: hash lowercased, mixsongid = the song's
     * album_audio_id when known (Sonara stores it as the cloud song's
     * `id`), name = "歌手 - 歌名", label=song,
     * isDelete=1 removes). Blacklisted songs are excluded by Kugou's
     * servers from recommendation surfaces （猜你喜欢 / 每日推荐）.
     * True only on a business-ok response.
     */
    fun editBlacklistSongBlocking(song: Song, delete: Boolean): Boolean {
        if (!hasSession() || song.kugouHash().isBlank()) return false
        val values = linkedMapOf(
            "hash" to song.kugouHash().trim().lowercase(),
            "name" to "${song.artist} - ${song.title}",
            "label" to "song",
        )
        if (song.cloud && song.id > 0) values["mixsongid"] = "${song.id}"
        if (delete) values["isDelete"] = "1"
        val json = try {
            requestBlocking("blacklist", values)
        } catch (e: Exception) {
            return false
        }
        val statusOk = !json.has("status") || json.optInt("status", 1) == 1
        val codeOk = !json.has("error_code") || json.optInt("error_code", 0) == 0
        return statusOk && codeOk
    }

    suspend fun recommendedPlaylists(pageSize: Int = 30): List<CloudPlaylist> = withContext(Dispatchers.IO) {
        val json = requestBlocking("top/playlist", mapOf("page" to "1", "pagesize" to "$pageSize"))
        val data = json.optJSONObject("data") ?: json
        // The server forwards upstream /v2/special_recommend verbatim; its
        // payload carries the playlists in data.special_list (md3's
        // KugouPlaylistCategory reads special_list ?? plist ?? list). The
        // old candidate chain here never named special_list, so the parse
        // fell through to an empty array and every consumer of
        // kugouRecommended (home 推荐， search landing, hot_playlists) starved
        // silently — refreshKugou saw a non-null empty list, not a failure.
        val list = data.optJSONArray("special_list") ?: data.optJSONArray("plist")
            ?: data.optJSONArray("list") ?: data.optJSONArray("info")
            ?: data.optJSONArray("playlists") ?: JSONArray()
        parsePlaylists(list)
    }

    /**
     * The signed-in user's own Kugou playlists from /user/playlist (md3's
     * getUserPlaylist: page/pagesize/userid over the same session cookie),
     * split into (created, collected) with md3's favorites-page rule: an
     * explicit list_create_userid wins; else type==0 && source!=2 counts as
     * created, as do the 我喜欢 / 默认收藏 lists; everything else is
     * collected. Rows parse through [parsePlaylists]; the subscription
     * listid each row carries is stamped on here (it is the id
     * /playlist/track/all/new takes — public rows have none and open by
     * gid instead, see [playlistSongs]).
     */
    suspend fun userPlaylists(pageSize: Int = 30): Pair<List<CloudPlaylist>, List<CloudPlaylist>> = withContext(Dispatchers.IO) {
        if (!hasSession()) return@withContext Pair(emptyList(), emptyList())
        val uid = userId()
        val rows = mutableListOf<KugouUserPlaylist>()
        var page = 1
        while (page <= 5) {
            val json = requestBlocking("user/playlist", mapOf(
                "page" to "$page", "pagesize" to "$pageSize", "userid" to uid))
            val data = json.optJSONObject("data") ?: json
            val list = data.optJSONArray("info") ?: data.optJSONArray("list") ?: JSONArray()
            if (list.length() == 0) break
            for (i in 0 until list.length()) {
                val raw = list.optJSONObject(i) ?: continue
                val parsed = parsePlaylists(JSONArray().put(raw)).firstOrNull() ?: continue
                val flat = flatten(raw)
                val listId = flat.str("listid", "list_id").toLongOrNull() ?: 0L
                rows += KugouUserPlaylist(parsed.copy(listId = listId), flat.optInt("type", 0), flat.optInt("source", 0), flat.str("list_create_userid"), flat.optInt("is_def", 0))
            }
            if (list.length() < pageSize) break
            page++
        }
        // r18: the system 「我喜欢」 list duplicates the 我的 page's 收藏
        // shortcut card — hide it from the created list. Its system marker
        // is is_def == 2 (md3's mcp_library_source skips the same rows);
        // the exact name is the fallback. Display-only: no server call,
        // and the row joins NEITHER split (it is not a collected playlist
        // either), so the group header count — created.size — follows the
        // visible rows.
        // r19: 「默认收藏」 goes too. It is the same favorites mechanism's
        // second server entry (md3's favorites page _isCreated accepts
        // both names identically, and its playlist page calls 「我喜欢」
        // the （默认收藏） list); Sonara's favorites live behind the heart
        // mechanism with no path that files songs into it as a playlist,
        // so as a standalone row it only duplicates. The user confirmed
        // on 2026-11-30 that it is useless and should be removed. With
        // both system rows hidden, a user with no self-created playlists
        // sees a created count of 0 — the expected outcome.
        val visible = rows.filterNot {
            it.isDef == 2 || it.playlist.name == "我喜欢" || it.playlist.name == "默认收藏"
        }
        fun isCreated(row: KugouUserPlaylist): Boolean = when {
            row.listCreateUserid.isNotBlank() -> row.listCreateUserid == uid
            row.type == 0 && row.source != 2 -> true
            row.playlist.name == "我喜欢" || row.playlist.name == "默认收藏" -> true
            else -> false
        }
        val created = visible.filter(::isCreated)
        val createdIds = created.mapTo(HashSet()) { it.playlist.id }
        Pair(created.map { it.playlist }, visible.filterNot { it.playlist.id in createdIds }.map { it.playlist })
    }

    /**
     * The signed-in user's server-side favorites playlist — the
     * 「我喜欢」 system list (r22). [userPlaylists] deliberately hides
     * its row from the created/collected split (r18/r19: it duplicated
     * the 我的 page's 收藏 shortcut), which also cut the only channel
     * that could see it; this accessor pages the same /user/playlist
     * response and returns just that row, subscription listid stamped
     * on like every other row, so [playlistSongs] can page its songs
     * through the usual track/all/new channel. Row preference follows
     * md3's favorites-page caliber: the is_def == 2 system marker
     * first, then the exact name 「我喜欢」, then 「默认收藏」 (md3
     * treats the two names as the same favorites list under two
     * titles). Returns null when signed out or the account has no
     * such list.
     */
    suspend fun favoritesPlaylist(): CloudPlaylist? = withContext(Dispatchers.IO) {
        if (!hasSession()) return@withContext null
        val uid = userId()
        var byMarker: CloudPlaylist? = null
        var byName: CloudPlaylist? = null
        var byFallbackName: CloudPlaylist? = null
        var page = 1
        while (page <= 5) {
            val json = requestBlocking("user/playlist", mapOf(
                "page" to "$page", "pagesize" to "50", "userid" to uid))
            val data = json.optJSONObject("data") ?: json
            val list = data.optJSONArray("info") ?: data.optJSONArray("list") ?: JSONArray()
            if (list.length() == 0) break
            for (i in 0 until list.length()) {
                val raw = list.optJSONObject(i) ?: continue
                val parsed = parsePlaylists(JSONArray().put(raw)).firstOrNull() ?: continue
                val flat = flatten(raw)
                val row = parsed.copy(listId = flat.str("listid", "list_id").toLongOrNull() ?: 0L)
                when {
                    flat.optInt("is_def", 0) == 2 -> if (byMarker == null) byMarker = row
                    row.name == "我喜欢" -> if (byName == null) byName = row
                    row.name == "默认收藏" -> if (byFallbackName == null) byFallbackName = row
                }
            }
            if (byMarker != null) break
            if (list.length() < 50) break
            page++
        }
        byMarker ?: byName ?: byFallbackName
    }

    /**
     * Collects a public playlist into the signed-in user's list via
     * /playlist/add with type=1 (md3's createPlaylist collect form — a real
     * server-side collect, not a local bookmark). The server wants the
     * ORIGINAL list's list_create_userid / list_create_listid /
     * list_create_gid; the gid itself embeds creator and list id in its
     * 3rd/4th `_` segments (md3's parse), which win when they parse, with
     * the row's own fields as the base values. Success is the status /
     * error_code double check md3 uses (a business failure can still come
     * back as HTTP 200 with status 0). Returns the new subscription
     * listid, -1 when the collect succeeded but no id was parseable from
     * the response, or null on failure.
     */
    suspend fun collectPlaylist(playlist: CloudPlaylist): Long? = withContext(Dispatchers.IO) {
        if (!hasSession() || playlist.gid.isBlank()) return@withContext null
        var createUserid = playlist.creatorId
        var createListid = playlist.id
        val parts = playlist.gid.split('_')
        if (parts.size >= 4) {
            parts[2].toLongOrNull()?.let { createUserid = it }
            parts[3].toLongOrNull()?.let { createListid = it }
        }
        val json = request("playlist/add", mapOf(
            "name" to playlist.name, "type" to "1", "source" to "1", "is_pri" to "0",
            "list_create_userid" to "$createUserid", "list_create_listid" to "$createListid",
            "list_create_gid" to playlist.gid))
        if (json.optInt("status", 0) != 1 && json.optInt("error_code", -1) != 0) return@withContext null
        val data = json.optJSONObject("data")
        val newId = listOf(data?.opt("listid"), data?.opt("list_id"), data?.opt("id"),
            json.opt("listid"), json.opt("list_id"), json.opt("id"))
            .firstNotNullOfOrNull { it?.toString()?.toLongOrNull() }
        newId ?: -1L
    }

    /** Removes a collected playlist via /playlist/del with type=0 (md3's uncollect form). */
    suspend fun uncollectPlaylist(listId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasSession() || listId <= 0) return@withContext false
        val json = request("playlist/del", mapOf("listid" to "$listId", "type" to "0"))
        json.optInt("status", 0) == 1 || json.optInt("error_code", -1) == 0
    }

    // ------------------------------------- collected store (r25)
    // md3's CollectedPlaylistStore, ported: the upstream user/playlist
    // list lags a collect / uncollect by a minute or more (md3
    // documents ~1–2 min), so any collect state DERIVED from that list
    // flips back as soon as a lagging fetch lands — r23's local upsert
    // was overwritten by its own immediate reload exactly this way.
    // md3 therefore keeps a persistent local record of what the user
    // just did and lets it outrank the fetched list until the fetch
    // catches up. Rows are keyed by the original list's gid (the same
    // identity isPlaylistCollected matches on); an uncollect writes a
    // tombstone instead of a row, so a lagging fetch that still
    // carries the row cannot resurrect it either. The ViewModel prunes
    // an entry once an authoritative fetch confirms it (row present
    // for a store entry, row absent for a tombstone).

    private val collectedStoreKey = "collected_store_v1"
    private val collectedTombstoneKey = "collected_tombstones_v1"

    /** Locally recorded collected rows (gid → row snapshot incl. the subscription listId). */
    fun collectedStoreRows(): List<CloudPlaylist> {
        val raw = prefs.getString(collectedStoreKey, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val gid = o.optString("gid")
            if (gid.isBlank()) return@mapNotNull null
            CloudPlaylist(
                id = o.optLong("id"), name = o.optString("name"), count = o.optInt("count"),
                artwork = o.optString("artwork"), creatorId = o.optLong("creatorId"),
                gid = gid, listId = o.optLong("listId"),
            )
        }
    }

    /** Records (or refreshes) a just-collected row and clears any tombstone for its gid. */
    fun putCollectedStoreRow(row: CloudPlaylist) {
        if (row.gid.isBlank()) return
        val rows = collectedStoreRows().filterNot { it.gid == row.gid } + row
        val array = JSONArray()
        rows.forEach { r ->
            array.put(JSONObject()
                .put("gid", r.gid).put("listId", r.listId).put("id", r.id)
                .put("name", r.name).put("count", r.count).put("artwork", r.artwork)
                .put("creatorId", r.creatorId))
        }
        prefs.edit().putString(collectedStoreKey, array.toString()).apply()
        removeCollectedTombstone(row.gid)
    }

    fun removeCollectedStoreRow(gid: String) {
        if (gid.isBlank()) return
        val current = collectedStoreRows()
        val rows = current.filterNot { it.gid == gid }
        if (rows.size == current.size) return
        val array = JSONArray()
        rows.forEach { r ->
            array.put(JSONObject()
                .put("gid", r.gid).put("listId", r.listId).put("id", r.id)
                .put("name", r.name).put("count", r.count).put("artwork", r.artwork)
                .put("creatorId", r.creatorId))
        }
        prefs.edit().putString(collectedStoreKey, array.toString()).apply()
    }

    /** Gids the user uncollected locally that a lagging fetch may still report as collected. */
    fun collectedTombstones(): Set<String> =
        prefs.getStringSet(collectedTombstoneKey, emptySet()).orEmpty()

    fun putCollectedTombstone(gid: String) {
        if (gid.isBlank()) return
        prefs.edit().putStringSet(collectedTombstoneKey, collectedTombstones() + gid).apply()
    }

    fun removeCollectedTombstone(gid: String) {
        if (gid.isBlank() || gid !in collectedTombstones()) return
        prefs.edit().putStringSet(collectedTombstoneKey, collectedTombstones() - gid).apply()
    }

    /** Drops the whole local collect record (logout / pure-local shutdown). */
    fun clearCollectedStore() {
        prefs.edit().remove(collectedStoreKey).remove(collectedTombstoneKey).apply()
    }

    /**
     * Copies [songs] into a freshly collected playlist (md3's documented
     * follow-up: without it the collected list exists server-side but is
     * empty). Batches are submitted sequentially — add_song is a
     * read-modify-write per list, so parallel batches would overwrite
     * each other — and the copy stops at the first failed batch.
     * Returns false when any batch fails so the caller can surface
     * md3's partial-sync message instead of a silent empty copy.
     *
     * The per-song data segment is md3's buildTrackAddData verbatim:
     * `标题|hash|专辑id|album_audio_id` — the server's tracks/add
     * handler parses segment 4 as the mixsongid (the song's
     * album_audio_id), and md3 documents that omitting the trailing
     * segments makes some catalogs reject the write. r25: this used to
     * hard-code segment 4 to 0, so every migrated row landed with a
     * bogus mixsongid and the collected copy stayed empty (r23
     * on-device verdict). Sonara's [Song.id] IS the album_audio_id in
     * the dominant parse case (parseSongs' numericId), so it fills the
     * segment directly; the title keeps its defensive |/, scrub (md3
     * sends the raw title — a title containing ',' would corrupt the
     * comma-joined payload either way, so the scrub only removes a
     * failure mode md3 happens not to hit).
     */
    suspend fun addPlaylistTracks(listId: Long, songs: List<Song>): Boolean = withContext(Dispatchers.IO) {
        if (!hasSession() || listId <= 0 || songs.isEmpty()) return@withContext false
        fun clean(value: String): String = value.replace('|', ' ').replace(',', ' ')
        for (batch in songs.chunked(20)) {
            val data = batch.joinToString(",") { song ->
                "${clean(song.title)}|${song.kugouHash()}|${song.albumId}|${song.id}"
            }
            val json = request("playlist/tracks/add", mapOf("listid" to "$listId", "data" to data))
            if (json.optInt("status", 0) != 1 && json.optInt("error_code", -1) != 0) return@withContext false
        }
        true
    }

    /**
     * The user's Kugou cloud-drive songs from /user/cloud (md3's
     * getUserCloud: page/pagesize over the same session). Cloud rows carry
     * hash + songname/filename like catalog rows, so [parseSongs] handles
     * them (its filename fallback covers the "歌手 - 歌名.ext" form).
     */
    suspend fun userCloudSongs(page: Int = 1, pageSize: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        if (!hasSession()) return@withContext emptyList()
        val json = requestBlocking("user/cloud", mapOf("page" to "$page", "pagesize" to "$pageSize"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("list") ?: data.optJSONArray("info") ?: data.optJSONArray("songs") ?: JSONArray()
        registerCloudFiles(list)
        parseSongs(list)
    }

    // ------------------------------------------------- cloud drive (r19)

    /**
     * Playback identity of one cloud-drive file, captured from its
     * /user/cloud row: /user/cloud/url keys on the file's own
     * album_audio_id / kv_id, which [parseSongs] does not carry into the
     * Song model. Keyed by lowercase hash in [cloudFileRefs]; populated as
     * a side effect of [userCloudSongs], mirroring md3's Song.isCloud —
     * a hash present here resolves through the cloud channel first.
     */
    private data class CloudFileRef(val albumAudioId: String, val audioId: String, val kvId: String, val name: String)

    private val cloudFileRefs = java.util.concurrent.ConcurrentHashMap<String, CloudFileRef>()

    private fun registerCloudFiles(list: JSONArray) {
        for (i in 0 until list.length()) {
            val raw = list.optJSONObject(i) ?: continue
            val o = flatten(raw)
            val hash = o.str("hash", "FileHash", "hash_128").lowercase()
            if (hash.isBlank()) continue
            cloudFileRefs[hash] = CloudFileRef(
                albumAudioId = o.str("album_audio_id", "AlbumAudioID"),
                audioId = o.str("audio_id"),
                kvId = o.str("kv_id"),
                name = o.str("filename", "FileName", "name"),
            )
        }
    }

    /** Whether [hash] is a known cloud-drive file (see [registerCloudFiles]). */
    fun isCloudDriveFile(hash: String): Boolean = cloudFileRefs.containsKey(hash.trim().lowercase())

    /**
     * The dedicated cloud-drive URL fetch (md3's getUserCloudUrl →
     * /user/cloud/url). Blocking; null on any failure so the caller can
     * fall back to the generic /song/url ladder, exactly md3's order.
     */
    fun cloudUrlBlocking(hash: String): String? {
        val cleanHash = hash.trim().lowercase()
        val ref = cloudFileRefs[cleanHash] ?: return null
        val values = mutableMapOf("hash" to cleanHash)
        if (ref.albumAudioId.isNotBlank()) values["album_audio_id"] = ref.albumAudioId
        if (ref.audioId.isNotBlank()) values["audio_id"] = ref.audioId
        if (ref.kvId.isNotBlank()) values["kv_id"] = ref.kvId
        if (ref.name.isNotBlank()) values["name"] = ref.name
        val json = runCatching { requestBlocking("user/cloud/url", values) }.getOrNull() ?: return null
        val data = json.optJSONObject("data") ?: json
        val rawUrl = data.opt("url") ?: data.opt("play_url")
        return when (rawUrl) {
            is JSONArray -> rawUrl.optString(0)
            else -> rawUrl?.toString().orEmpty()
        }.takeIf { it.startsWith("http") }
    }

    /** The 「匹配官方曲库」 upload toggle (md3's settings_cloud_upload_match): standalone bool, default on. */
    fun cloudUploadMatchEnabled(): Boolean = prefs.getBoolean("cloud_upload_match", true)

    fun setCloudUploadMatchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("cloud_upload_match", enabled).apply()
    }

    /**
     * Uploads one local audio file to the cloud drive (md3's
     * uploadCloudSong → POST /user/cloud/upload, raw octet-stream body).
     * The local server runs the whole five-step flow itself (upload
     * authorization, 4MB multipart with instant-upload detection, then the
     * AES/RSA add_files) and streams NDJSON progress lines back:
     * stage(matching|finalizing), progress(uploaded/total, maybe
     * stage=instant), and a final result line whose data decides success
     * (status 1 only). With [match] the server matches the file's MD5
     * against the KMR library before add_files and reports matchInfo.
     * Blocking: run on an IO thread. Progress/stage callbacks fire on
     * that same thread.
     */
    fun uploadCloudSongBlocking(
        bytes: ByteArray,
        extendname: String,
        name: String,
        authorName: String,
        timelenMs: Long,
        match: Boolean,
        onProgress: (uploaded: Long, total: Long) -> Unit,
        onStage: (String) -> Unit,
    ): CloudUploadOutcome {
        if (!hasSession()) return CloudUploadOutcome(false, false, false, "未登录")
        val builder = (base() + "/user/cloud/upload").toHttpUrl().newBuilder()
        builder.addQueryParameter("extendname", extendname.ifBlank { "mp3" })
        builder.addQueryParameter("bitrate", "4")
        if (name.isNotBlank()) builder.addQueryParameter("name", name)
        if (authorName.isNotBlank()) builder.addQueryParameter("author_name", authorName)
        if (timelenMs > 0) builder.addQueryParameter("timelen", "$timelenMs")
        if (match) builder.addQueryParameter("match", "1")
        cookieParam()?.let { builder.addQueryParameter("cookie", it) }
        val request = Request.Builder().url(builder.build())
            .header("Content-Type", "application/octet-stream")
            .header("x-apicache-bypass", "1")
            .post(bytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        // The shared api client caps reads at 25s; an NDJSON progress
        // stream may legitimately idle longer between lines on a slow
        // uplink, so the upload call gets its own read window (md3
        // tolerates a 120s line stall).
        val uploadClient = client.newBuilder().readTimeout(180, java.util.concurrent.TimeUnit.SECONDS).build()
        return try {
            uploadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val text = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(text) }.getOrNull()
                    val error = json?.optString("error").orEmpty()
                    return CloudUploadOutcome(
                        ok = false,
                        busy = error == "upload_busy",
                        matched = false,
                        message = json?.optString("msg")?.takeIf { it.isNotBlank() }
                            ?: error.takeIf { it.isNotBlank() }
                            ?: "HTTP ${response.code}",
                    )
                }
                var result: JSONObject? = null
                val source = response.body?.source()
                while (source != null && !source.exhausted()) {
                    val line = source.readUtf8Line()?.trim().orEmpty()
                    if (line.isEmpty()) continue
                    val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    when (obj.optString("type")) {
                        "progress" -> {
                            onProgress(obj.optLong("uploaded"), obj.optLong("total"))
                            obj.optString("stage").takeIf { it.isNotBlank() }?.let(onStage)
                        }
                        "stage" -> onStage(obj.optString("name"))
                        "result" -> result = obj.optJSONObject("data") ?: obj
                        else -> if (obj.has("status")) result = obj // legacy whole-JSON reply
                    }
                }
                val data = result ?: return CloudUploadOutcome(false, false, false, "上传响应中断")
                val matched = data.optJSONObject("matchInfo")?.optBoolean("matched", false) == true
                if (data.optInt("status", 0) == 1) {
                    CloudUploadOutcome(true, false, matched, "")
                } else {
                    CloudUploadOutcome(
                        ok = false,
                        busy = data.optString("error") == "upload_busy",
                        matched = matched,
                        message = data.optString("msg").takeIf { it.isNotBlank() }
                            ?: data.optString("error_msg").takeIf { it.isNotBlank() }
                            ?: "上传失败",
                    )
                }
            }
        } catch (e: Exception) {
            CloudUploadOutcome(false, false, false, e.message?.takeIf { it.isNotBlank() } ?: "上传失败")
        }
    }

    /** Daily recommended songs via /everyday/recommend (everyday_song_recommend). */
    suspend fun everydayRecommend(pageSize: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        registerDevice()
        val json = requestBlocking("everyday/recommend", mapOf("platform" to "ios"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("song_list") ?: data.optJSONArray("list") ?: data.optJSONArray("songs")
            ?: data.optJSONArray("info") ?: json.optJSONArray("data") ?: JSONArray()
        completeCatalogIds(parseSongs(list).distinctBy { it.key }).take(pageSize)
    }

    /** Recommended radios via /fm/recommend. */
    suspend fun fmRecommend(): List<KugouRadio> = withContext(Dispatchers.IO) {
        registerDevice()
        val json = requestBlocking("fm/recommend")
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("list") ?: data.optJSONArray("info") ?: data.optJSONArray("fms")
            ?: json.optJSONArray("data") ?: JSONArray()
        (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("fmid", o.optString("fm_id", o.optString("id")))
            // The live /fm/recommend payload names the field "fmname".
            val name = o.optString("fmname", o.optString("name", o.optString("fm_name")))
            if (id.isBlank() || name.isBlank()) return@mapNotNull null
            val artwork = o.optString("imgurl", o.optString("img", o.optString("cover"))).replace("{size}", "480")
            KugouRadio(id, name, artwork, o.optString("desc", o.optString("description")))
        }
    }

    /** Songs of one radio via /fm/songs (fmid, batch size 20 by default upstream). */
    suspend fun fmSongs(radioId: String, size: Int = 20): List<Song> = withContext(Dispatchers.IO) {
        val json = requestBlocking("fm/songs", mapOf("fmid" to radioId, "size" to "$size"))
        val data = json.optJSONObject("data") ?: json
        val rawList = data.optJSONArray("list") ?: data.optJSONArray("songs") ?: data.optJSONArray("info")
            ?: json.optJSONArray("data") ?: JSONArray()
        // The live /fm/songs payload wraps the songs: data is an array of
        // batch objects {fmid, …, songs: [...]}, not the songs themselves.
        // Unwrap any element carrying a "songs" array; keep flat elements
        // as-is for back-compat with the flat shape.
        val list = JSONArray()
        for (i in 0 until rawList.length()) {
            val el = rawList.optJSONObject(i) ?: continue
            val inner = el.optJSONArray("songs")
            if (inner != null) {
                for (j in 0 until inner.length()) inner.optJSONObject(j)?.let { list.put(splitMergedName(it)) }
            } else {
                list.put(splitMergedName(el))
            }
        }
        parseSongs(list).distinctBy { it.key }
    }

    /**
     * Radio songs arrive as flat old-style items whose only title field is
     * "name" in the merged "歌手 - 歌名" form, with no artist fields at all.
     * Split it into songname/author_name so [parseSongs] picks up both (its
     * own split fallback never fires because "name" is a primary title
     * candidate). Objects already carrying a songname are returned untouched.
     */
    private fun splitMergedName(o: JSONObject): JSONObject {
        if (o.optString("songname").isBlank() && o.optString("SongName").isBlank()) {
            val name = o.optString("name")
            val sep = name.indexOf(" - ")
            if (sep > 0) {
                o.put("songname", name.substring(sep + 3).trim())
                if (o.optString("author_name").isBlank() && o.optString("SingerName").isBlank()) {
                    o.put("author_name", name.substring(0, sep).trim())
                }
            }
        }
        return o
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
        completeCatalogIds(parseSongs(list ?: JSONArray())).take(pageSize)
    }

    /**
     * The home 刷歌推荐 feed via /home/discover (r20, md3's
     * getHomeDiscover caliber). The upstream has no page/offset: the
     * only cursor is [todayPlayNum] — how many songs the client has
     * already consumed today — which the caller owns and advances by
     * each returned batch's size. The response's `data` is the song
     * array itself (the same envelope md3's parseHomeDiscoverSongs
     * reads defensively); the object-envelope keys are kept as a
     * fallback chain. Ids are completed via [completeCatalogIds]
     * because this feed, per md3, "只给歌手名".
     */
    suspend fun homeDiscover(todayPlayNum: Int, pageSize: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        registerDevice()
        val json = requestBlocking("home/discover", mapOf(
            "today_play_num" to "$todayPlayNum", "pagesize" to "$pageSize", "recall_type" to "song"))
        val dataList = json.optJSONArray("data")
        val list = dataList ?: run {
            val data = json.optJSONObject("data") ?: json
            data.optJSONArray("song_list") ?: data.optJSONArray("songs") ?: data.optJSONArray("list")
                ?: data.optJSONArray("info") ?: data.optJSONArray("items") ?: JSONArray()
        }
        completeCatalogIds(parseSongs(list).distinctBy { it.key })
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

    /**
     * Hot-search boards via /search/hot — the built-in server's md3 channel
     * (upstream GET /api/v3/search/hot_tab, no extra params; the handler
     * injects navid/plat). Parsing mirrors md3's HotSearchBoard.parseList:
     * `data.list` is the board array and the words live in
     * `list[i].keywords[j].keyword` — reading `data.list` itself as the word
     * list is md3's documented regression, do not repeat it.
     */
    suspend fun hotSearch(): List<KugouHotBoard> = withContext(Dispatchers.IO) {
        registerDevice()
        val json = requestBlocking("search/hot")
        val data = json.optJSONObject("data") ?: return@withContext emptyList()
        val list = data.optJSONArray("list") ?: return@withContext emptyList()
        (0 until list.length()).mapNotNull { i ->
            val board = list.optJSONObject(i) ?: return@mapNotNull null
            val name = board.optString("name")
            val rawWords = board.optJSONArray("keywords") ?: return@mapNotNull null
            val words = (0 until rawWords.length()).mapNotNull { j ->
                val item = rawWords.opt(j)
                when (item) {
                    is JSONObject -> item.optString("keyword").takeIf { it.isNotBlank() }
                    is String -> item.takeIf { it.isNotBlank() }
                    else -> null
                }
            }
            if (name.isBlank() || words.isEmpty()) null else KugouHotBoard(name, words)
        }
    }

    /** Artist search via /search/artist (upstream /api/v3/search/singer). */
    suspend fun searchArtists(query: String, offset: Int = 0, pageSize: Int = 30): CloudPage<KugouArtist> = withContext(Dispatchers.IO) {
        registerDevice()
        val page = offset + 1
        val json = requestBlocking("search/artist", mapOf(
            "keywords" to query, "page" to "$page", "pagesize" to "$pageSize"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("info") ?: data.optJSONArray("list") ?: JSONArray()
        val artists = (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optLong("singerid", o.optLong("singer_id", o.optLong("author_id", o.optLong("id", 0L))))
            val name = o.optString("singername", o.optString("singer_name", o.optString("author_name", o.optString("name"))))
            if (id <= 0L || name.isBlank()) return@mapNotNull null
            val artwork = o.optString("imgurl", o.optString("pic", o.optString("avatar"))).replace("{size}", "480")
            KugouArtist(id, name, artwork, o.optInt("songcount", o.optInt("song_count", 0)))
        }
        val total = data.optInt("total", 0)
        CloudPage(artists, page, artists.isNotEmpty() && (total == 0 || page * pageSize < total), total.takeIf { it > 0 })
    }

    /** An artist's songs via /artist/audios (upstream kmr audio_group/author). */
    suspend fun artistSongs(artistId: Long, offset: Int = 0, pageSize: Int = 100): CloudPage<Song> = withContext(Dispatchers.IO) {
        val page = offset + 1
        val json = requestBlocking("artist/audios", mapOf(
            "id" to "$artistId", "page" to "$page", "pagesize" to "$pageSize", "sort" to "hot"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("list") ?: data.optJSONArray("songs") ?: data.optJSONArray("info")
            ?: data.optJSONArray("songlist") ?: JSONArray()
        val songs = parseSongs(list).distinctBy { it.key }
        val total = data.optInt("total", 0)
        CloudPage(songs, page, songs.isNotEmpty() && (total == 0 || page * pageSize < total), total.takeIf { it > 0 })
    }

    /**
     * An album's songs via /album/songs (r20). The server handler reshapes
     * the upstream /v1/album_audio/lite response into flat rows under
     * data.songs (hash / songname / singerinfo / album_id — the exact
     * dialect [parseSongs] reads), so no client-side reshaping is needed.
     * This is the channel md3's AlbumDetailPage loads through
     * (getAlbumSongsAll); Sonara's cloud album pages had no channel at
     * all before this — openSongCatalog's cloud album branch dead-ended.
     */
    suspend fun albumSongs(albumId: Long, offset: Int = 0, pageSize: Int = 30): CloudPage<Song> = withContext(Dispatchers.IO) {
        val page = offset + 1
        val json = requestBlocking("album/songs", mapOf(
            "album_id" to "$albumId", "page" to "$page", "pagesize" to "$pageSize"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("songs") ?: data.optJSONArray("list") ?: data.optJSONArray("info") ?: JSONArray()
        val songs = parseSongs(list).distinctBy { it.key }
        val total = data.optInt("total", data.optInt("count", 0))
        CloudPage(songs, page, songs.isNotEmpty() && (total == 0 || page * pageSize < total), total.takeIf { it > 0 })
    }

    /**
     * Album search via /search/album (r20): the name-resolution fallback
     * for cloud songs whose payload carried an album name but no album
     * id — the album twin of [searchArtists]. The msearch response wraps
     * names in <em> highlight tags; they are stripped here.
     */
    suspend fun searchAlbums(query: String, offset: Int = 0, pageSize: Int = 20): CloudPage<KugouAlbum> = withContext(Dispatchers.IO) {
        val page = offset + 1
        val json = requestBlocking("search/album", mapOf(
            "keyword" to query, "page" to "$page", "pagesize" to "$pageSize"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("info") ?: data.optJSONArray("list") ?: data.optJSONArray("albums") ?: JSONArray()
        fun clean(s: String) = s.replace("<em>", "").replace("</em>", "").trim()
        val albums = (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optLong("albumid", o.optLong("album_id", o.optLong("AlbumID", o.optLong("id", 0L))))
            val name = clean(o.optString("album_name", o.optString("AlbumName", o.optString("albumname", o.optString("name")))))
            if (id <= 0L || name.isBlank()) return@mapNotNull null
            KugouAlbum(id, name,
                clean(o.optString("singername", o.optString("SingerName", o.optString("author_name")))),
                o.optString("imgurl", o.optString("img", o.optString("sizable_cover"))).replace("{size}", "480"))
        }
        val total = data.optInt("total", 0)
        CloudPage(albums, page, albums.isNotEmpty() && (total == 0 || page * pageSize < total), total.takeIf { it > 0 })
    }

    /**
     * Backfills missing artist/album ids on recommend-family songs (r20),
     * mirroring md3's _completeHomeDiscoverDetails: those payloads often
     * carry only names ("刷歌推荐只给歌手名"), and an id-less song's
     * 查看歌手 / 查看专辑 either dead-ends or falls back to a same-name
     * search that can mis-match. The authoritative completion is a batch
     * /krm/audio lookup keyed by album_audio_id (which [parseSongs]
     * already stores as [Song.id]): one request per batch, only the
     * songs missing an id, and only the missing fields are filled.
     * Best-effort — any failure returns the songs untouched.
     *
     * r22: the completion set also admits songs whose artwork parsed
     * blank. Before this, a rec item that carried its artist/album ids
     * (so it never entered the set) but lost its cover to the flatten
     * shadowing described in [parseSongs] got no krm rescue either —
     * the detail rows carry the album cover under album_info, which
     * the fixed parse chain reads, so the backfill below now closes
     * that hole too. Songs without an album_audio_id still cannot be
     * completed (their [Song.id] is a hash-code fallback the krm rows
     * never match) — the same limit md3 has.
     */
    suspend fun completeCatalogIds(songs: List<Song>): List<Song> = withContext(Dispatchers.IO) {
        val missing = songs.filter { (it.artistId <= 0L || it.albumId <= 0L || it.artwork.isBlank()) && it.id > 0L }
        if (missing.isEmpty()) return@withContext songs
        val ids = missing.map { it.id }.distinct().take(50)
        val json = runCatching {
            requestBlocking("krm/audio", mapOf(
                "album_audio_id" to ids.joinToString(","), "fields" to "album_info,base,authors.base"))
        }.getOrNull() ?: return@withContext songs
        val data = json.optJSONArray("data") ?: json.optJSONObject("data")?.optJSONArray("list")
            ?: return@withContext songs
        // md3 unwraps each author's `base` object before parsing; the
        // flattened entries then read like any other kmr song row.
        val unwrapped = JSONArray()
        for (i in 0 until data.length()) {
            val entry = data.optJSONObject(i) ?: continue
            val authors = entry.optJSONArray("authors")
            if (authors != null) {
                val flat = JSONArray()
                for (j in 0 until authors.length()) {
                    val author = authors.optJSONObject(j) ?: continue
                    flat.put(author.optJSONObject("base") ?: author)
                }
                entry.put("authors", flat)
            }
            unwrapped.put(entry)
        }
        val details = parseSongs(unwrapped).associateBy { it.id }
        if (details.isEmpty()) return@withContext songs
        songs.map { song ->
            val detail = details[song.id] ?: return@map song
            song.copy(
                artistId = if (song.artistId > 0L) song.artistId else detail.artistId,
                albumId = if (song.albumId > 0L) song.albumId else detail.albumId,
                artists = if (song.artists.isEmpty()) detail.artists else song.artists,
                // r21: the krm detail rows carry the album cover
                // (album_info.sizable_cover, surfaced by parseSongs) —
                // fill a blank artwork from it so a rec item whose raw
                // form has no cover key of its own still renders its
                // album cover instead of the placeholder.
                artwork = if (song.artwork.isNotBlank()) song.artwork else detail.artwork,
            )
        }
    }

    /** Union VIP info via /user/vip/detail; the concept edition (product_type "svip") wins for display. */
    suspend fun userVipDetail(): KugouVipInfo? = withContext(Dispatchers.IO) {
        if (!hasSession()) return@withContext null
        val json = runCatching { requestBlocking("user/vip/detail") }.getOrNull() ?: return@withContext null
        val data = json.optJSONObject("data") ?: json
        val busi = data.optJSONArray("busi_vip") ?: JSONArray()
        var conceptEnd = ""
        var latestEnd = ""
        for (i in 0 until busi.length()) {
            val entry = busi.optJSONObject(i) ?: continue
            if (entry.optInt("is_vip", 0) != 1) continue
            val end = entry.optString("vip_end_time")
            if (end.isBlank()) continue
            if (end > latestEnd) latestEnd = end
            if (entry.optString("product_type") == "svip") conceptEnd = end
        }
        when {
            conceptEnd.isNotBlank() -> KugouVipInfo(true, "概念版VIP", conceptEnd)
            latestEnd.isNotBlank() -> KugouVipInfo(true, "VIP", latestEnd)
            data.optInt("is_vip", 0) == 1 -> KugouVipInfo(true, "VIP", "")
            else -> KugouVipInfo(false, "", "")
        }
    }

    /** Kugou's per-tier flags arrive as booleans, numbers or "1"/"true" strings. */
    private fun JSONObject.truthy(key: String): Boolean = when (val v = opt(key)) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> v == "1" || v.equals("true", ignoreCase = true)
        else -> false
    }

    /**
     * Maps one upstream quality code onto the app's tiers. The privilege
     * vocabulary is numeric/viper ("128", "320", "flac", "high",
     * "viper_tape", "viper_atmos"); the /audio relate_goods vocabulary is
     * level-style and is covered by the level-equality fallback. Codes with
     * no tier counterpart ("viper_clear", "super", "multitrack") map to
     * nothing: the stream layer cannot request them distinctly (the
     * quality chain tops out at high/flac/320/128), so listing them would
     * promise a file the player cannot fetch. One 320 file backs both
     * inherited 320 tiers, as the old /audio enumeration had it.
     */
    private fun streamQualitiesForCode(code: String): List<com.sonara.app.playback.StreamQuality> =
        when (code.trim().lowercase()) {
            "128" -> listOf(com.sonara.app.playback.StreamQuality.STANDARD)
            "320" -> listOf(
                com.sonara.app.playback.StreamQuality.HIGHER,
                com.sonara.app.playback.StreamQuality.HIGH,
            )
            "flac" -> listOf(com.sonara.app.playback.StreamQuality.LOSSLESS)
            "high" -> listOf(com.sonara.app.playback.StreamQuality.HIRES)
            "viper_tape" -> listOf(com.sonara.app.playback.StreamQuality.MASTER)
            "viper_atmos" -> listOf(com.sonara.app.playback.StreamQuality.VIVID)
            else -> com.sonara.app.playback.StreamQuality.entries.filter { it.level == code.trim().lowercase() }
        }

    /**
     * Qualities the song actually has, with per-tier lock state — the data
     * the player page's quality menu lists. Primary source is
     * /privilege/lite (md3's source for the same job; the server route is
     * md3's own): its response carries the song record at data[0] and, at
     * the top level, a quality_vip array whose per-song entry lists every
     * tier with exists / obtainable / free_listen / need_vip flags. A tier
     * counts as obtainable when obtainable or free_listen is set (md3's
     * caliber); existing-but-unobtainable tiers come back locked so the
     * menu can gray them instead of failing on tap. When the quality_vip
     * entry for this hash is absent, the record's relate_goods (existence
     * only, lock unknown → obtainable) plus its audio_info hash family
     * stand in. When /privilege/lite itself fails or parses empty, the
     * /audio detail payload is the fallback (see [audioQualityOptions]).
     * Throws only when every source failed, so the caller can tell a
     * lookup failure from a song that genuinely lists no tiers.
     *
     * The pre-r45 code read /audio only and took `data` as an object —
     * the payload's data is an ARRAY whose first element is the record,
     * so the lookup silently found nothing for every song and the menu
     * always fell back to the single playing tier.
     */
    suspend fun songQualityAccess(hash: String): List<KugouQualityOption> = withContext(Dispatchers.IO) {
        val clean = hash.trim().lowercase()
        val privilege = runCatching { requestBlocking("privilege/lite", mapOf("hash" to clean)) }.getOrNull()
        val parsed = privilege?.let { parsePrivilegeQualities(it, clean) }.orEmpty()
        if (parsed.isNotEmpty()) return@withContext parsed
        if (privilege != null && privilege.optInt("status", 0) == 1) {
            // The privilege lookup answered but lists no tiers for this
            // song; a second source disagreeing would be noise.
            return@withContext emptyList()
        }
        audioQualityOptions(clean)
    }

    private fun parsePrivilegeQualities(json: JSONObject, hash: String): List<KugouQualityOption> {
        if (json.optInt("status", 0) != 1) return emptyList()
        val record = json.optJSONArray("data")?.optJSONObject(0) ?: return emptyList()
        val lockedByTier = linkedMapOf<com.sonara.app.playback.StreamQuality, Boolean>()
        fun offer(code: String, locked: Boolean) {
            for (tier in streamQualitiesForCode(code)) {
                // Obtainable anywhere wins: never gray a tier one source
                // says the account can have.
                lockedByTier[tier] = lockedByTier[tier]?.let { it && locked } ?: locked
            }
        }
        var vipMatched = false
        val vip = json.optJSONArray("quality_vip")
        for (i in 0 until (vip?.length() ?: 0)) {
            val entry = vip?.optJSONObject(i) ?: continue
            if (!entry.optString("hash").trim().equals(hash, ignoreCase = true)) continue
            vipMatched = true
            val qualities = entry.optJSONArray("qualities") ?: continue
            for (j in 0 until qualities.length()) {
                val q = qualities.optJSONObject(j) ?: continue
                if (!q.truthy("exists")) continue
                val obtainable = q.truthy("obtainable") || q.truthy("free_listen")
                offer(q.optString("quality"), locked = !obtainable)
            }
        }
        if (!vipMatched) {
            val goods = record.optJSONArray("relate_goods")
            for (i in 0 until (goods?.length() ?: 0)) {
                offer(goods?.optJSONObject(i)?.optString("quality").orEmpty(), locked = false)
            }
            val info = flatten(record)
            if (info.optString("hash_128").isNotBlank()) offer("128", locked = false)
            if (info.optString("hash_320").isNotBlank()) offer("320", locked = false)
            if (info.optString("hash_flac").isNotBlank()) offer("flac", locked = false)
            if (info.optString("hash_high").isNotBlank()) offer("high", locked = false)
        }
        return com.sonara.app.playback.StreamQuality.entries
            .filter { it in lockedByTier }
            .map { KugouQualityOption(it, lockedByTier.getValue(it)) }
    }

    /**
     * Fallback enumeration off the /audio detail payload: the hash family
     * (hash_128 / hash_320 / hash_flac / hash_high) plus any special tiers
     * in relate_goods. The payload's data is an array — the record is its
     * first element (an object-shaped data is still accepted). No lock
     * information exists on this source, so tiers report obtainable.
     */
    private fun audioQualityOptions(hash: String): List<KugouQualityOption> {
        val json = requestBlocking("audio", mapOf("hash" to hash))
        val record = json.optJSONArray("data")?.optJSONObject(0)
            ?: json.optJSONObject("data")
            ?: json
        val o = flatten(record)
        fun has(vararg keys: String): Boolean = keys.any { o.optString(it).isNotBlank() }
        val found = mutableSetOf<com.sonara.app.playback.StreamQuality>()
        if (has("hash_128", "Hash128", "128Hash")) found += com.sonara.app.playback.StreamQuality.STANDARD
        if (has("hash_320", "Hash320", "320Hash", "HQFileHash", "hq_hash")) {
            found += com.sonara.app.playback.StreamQuality.HIGHER
            found += com.sonara.app.playback.StreamQuality.HIGH
        }
        if (has("hash_flac", "SQFileHash", "sq_hash")) found += com.sonara.app.playback.StreamQuality.LOSSLESS
        if (has("hash_high", "HashHigh", "high_hash")) found += com.sonara.app.playback.StreamQuality.HIRES
        val goods = record.optJSONArray("relate_goods") ?: o.optJSONArray("relate_goods")
        for (i in 0 until (goods?.length() ?: 0)) {
            found += streamQualitiesForCode(goods?.optJSONObject(i)?.optString("quality").orEmpty())
        }
        return com.sonara.app.playback.StreamQuality.entries
            .filter { it in found }
            .map { KugouQualityOption(it, locked = false) }
    }

    suspend fun songDetail(hash: String): Song? = withContext(Dispatchers.IO) {
        val json = requestBlocking("audio", mapOf("hash" to hash.lowercase()))
        val data = json.optJSONObject("data") ?: return@withContext null
        parseSongs(JSONArray().put(data)).firstOrNull()
    }

    /** Decoded lyric text for the song behind [hash], or null when Kugou has none. */
    suspend fun lyric(hash: String, songName: String = "", artist: String = ""): String? =
        withContext(Dispatchers.IO) { lyricBlocking(hash, songName, artist) }

    /**
     * md3's lyric chain (kugou_api_client.dart, getLyricResult), adapted
     * to this client's single-text contract:
     *  1. /search/lyric by hash (man=yes) — the official candidate list,
     *     score-sorted; the first usable candidate's id+accesskey win.
     *  2. Hash missed (stale or foreign hash): recover the current hash
     *     via the song search on the "title artist" keyword, then search
     *     by that hash (a keyword lyric search can land on a version
     *     without the official lyric, the hash search usually does not).
     *  3. Still nothing: /search/lyric by keyword only — a dead hash
     *     must NOT ride along, Kugou filters keyword results by it and
     *     the search comes back empty (md3's note, learned on device).
     *  4. /lyric download of the winning candidate by id+accesskey:
     *     KRC first (word timings plus the [language:] translation
     *     block LyricParse reads), LRC as the fallback format.
     *
     * The pre-r41 code skipped the search entirely and called /lyric
     * with the song hash — a parameter that route never reads (it
     * takes the candidate's id/accesskey, and the decoded text rides
     * in `decodeContent`, not the raw base64 `content` it read), so
     * the Kugou source answered empty for EVERY song and only the
     * cross-catalogue race ever produced lyrics — the intermittent
     * "sometimes no lyrics" the user hit. Outcomes are logged under
     * KugouLyric as found / no_match / failed (with the failing step),
     * so a transport failure is never recorded as a genuine no-lyric.
     */
    fun lyricBlocking(hash: String, songName: String = "", artist: String = ""): String? {
        val cleanHash = hash.trim().lowercase()
        val keyword = lyricSearchKeyword(songName, artist)
        var failed = false
        fun searchLyric(values: Map<String, String>): JSONArray? = try {
            val json = requestBlocking("search/lyric", values)
            (json.optJSONObject("data") ?: json).optJSONArray("candidates")
        } catch (e: Exception) {
            failed = true
            android.util.Log.w("KugouLyric", "search/lyric $values failed", e)
            null
        }
        // md3's resolveCandidate caliber: the list is score-sorted with
        // the official version first; a candidate is usable once it
        // carries an id (its accesskey may legitimately be absent).
        fun firstCandidate(candidates: JSONArray?): Pair<String, String?>? {
            if (candidates == null) return null
            for (i in 0 until candidates.length()) {
                val c = candidates.optJSONObject(i) ?: continue
                val id = c.optString("id").takeIf { it.isNotBlank() } ?: continue
                return id to c.optString("accesskey").takeIf { it.isNotBlank() }
            }
            return null
        }
        var candidate: Pair<String, String?>? = null
        if (cleanHash.isNotBlank()) {
            candidate = firstCandidate(searchLyric(mapOf("hash" to cleanHash, "man" to "yes")))
        }
        if (candidate == null && cleanHash.isNotBlank() && keyword.isNotBlank()) {
            val recovered = recoverHashBySongSearch(keyword)
            if (!recovered.isNullOrBlank() && recovered != cleanHash) {
                candidate = firstCandidate(searchLyric(mapOf("hash" to recovered, "man" to "yes")))
            }
        }
        if (candidate == null && keyword.isNotBlank()) {
            candidate = firstCandidate(searchLyric(mapOf("keywords" to keyword, "man" to "yes")))
        }
        if (candidate == null) {
            android.util.Log.i("KugouLyric",
                "outcome=${if (failed) "failed" else "no_match"} step=search hash=$cleanHash")
            return null
        }
        val (lyricId, accesskey) = candidate
        for (fmt in listOf("krc", "lrc")) {
            val text = try {
                downloadLyric(lyricId, accesskey, fmt)
            } catch (e: Exception) {
                failed = true
                android.util.Log.w("KugouLyric", "lyric download fmt=$fmt id=$lyricId failed", e)
                null
            }
            if (!text.isNullOrBlank()) {
                android.util.Log.i("KugouLyric", "outcome=found fmt=$fmt hash=$cleanHash")
                return text
            }
        }
        android.util.Log.i("KugouLyric",
            "outcome=${if (failed) "failed" else "no_match"} step=download id=$lyricId")
        return null
    }

    /** md3's searchName: the r40-clean title plus the artist, as one keyword string. */
    private fun lyricSearchKeyword(songName: String, artist: String): String {
        val title = stripAudioExtension(stripArtistPrefix(songName.trim(), artist.trim()))
        val singer = artist.trim()
        return when {
            title.isBlank() -> ""
            singer.isNotBlank() -> "$title $singer"
            else -> title
        }
    }

    /** md3's hash recovery: song search on [keyword], the first hit's FileHash. */
    private fun recoverHashBySongSearch(keyword: String): String? = try {
        val json = requestBlocking("search", mapOf(
            "keywords" to keyword, "page" to "1", "pagesize" to "5", "type" to "song"))
        val data = json.optJSONObject("data") ?: json
        val list = data.optJSONArray("lists") ?: data.optJSONArray("songs") ?: data.optJSONArray("info")
        parseSongs(list ?: JSONArray()).firstOrNull()?.kugouHash()
            ?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        android.util.Log.w("KugouLyric", "hash recovery failed", e)
        null
    }

    /** One /lyric download; the decoded text rides in `decodeContent` (raw `content` is base64 / KRC ciphertext). */
    private fun downloadLyric(lyricId: String, accesskey: String?, fmt: String): String? {
        val values = mutableMapOf("id" to lyricId, "fmt" to fmt, "decode" to "true")
        accesskey?.let { values["accesskey"] = it }
        val json = requestBlocking("lyric", values)
        val node = json.optJSONObject("data") ?: json
        return node.optString("decodeContent").takeIf { it.isNotBlank() && it.contains('[') }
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
        // r19: cloud-drive files resolve through their dedicated channel
        // first (md3's playCloudPlaylist order: /user/cloud/url, generic
        // /song/url as fallback). Any failure falls through to the ladder.
        if (cloudFileRefs.containsKey(cleanHash)) {
            cloudUrlBlocking(cleanHash)?.let { url ->
                val format = if (url.substringBefore('?').endsWith(".flac", ignoreCase = true)) "FLAC" else "MP3"
                val info = com.sonara.app.playback.StreamInfo("standard", format, 0, 0)
                com.sonara.app.playback.PlaybackStreams.kugouRecords[cleanHash] = info
                synchronized(resolvedUrlCache) {
                    resolvedUrlCache[cacheKey] = CachedUrl(url, info, now + URL_CACHE_MS)
                }
                return url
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

    // stripAudioExtension / stripArtistPrefix / audioExtensionRegex moved to
    // file level above (r44) so the playback and downloads layers clean
    // persisted titles through the same implementation; the call sites in
    // this class (parseSongs, the lyric keyword builder) resolve to them.

    /** union_cover out of an item's trans_param, which rec-family
     * payloads carry either as a nested object or as a stringified
     * JSON blob (optJSONObject drops the string form silently). */
    private fun transParamUnionCover(raw: JSONObject): String {
        raw.optJSONObject("trans_param")?.optString("union_cover")?.takeIf { it.isNotBlank() }?.let { return it }
        val asString = raw.optString("trans_param")
        if (asString.isNotBlank()) {
            runCatching { JSONObject(asString).optString("union_cover") }.getOrNull()
                ?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return ""
    }

    internal fun parseSongs(array: JSONArray): List<Song> = (0 until array.length()).mapNotNull { i ->
        val raw = array.optJSONObject(i) ?: return@mapNotNull null
        val o = flatten(raw)
        // kmr-shaped items (e.g. /rank/audio) carry no plain "hash": their
        // audio_info only has the hash_128 / hash_320 / hash_flac family,
        // which flatten() merges to the top level. hash_128 is the canonical
        // playback identity (the usual 128k hash), so it heads this fallback.
        val hash = o.str("hash", "FileHash", "Hash128", "SQFileHash", "HQFileHash", "sd_hash", "hash_128", "hash_320", "hash_flac")
        if (hash.isBlank()) return@mapNotNull null
        var title = o.str("songname", "SongName", "name", "ori_audio_name")
        var artist = singerNames(o)
        if (title.isBlank()) {
            // kmr endpoints (e.g. /artist/audios) only carry base.audio_name in
            // the merged "歌手 - 歌名" form; treat it like FileName as a last resort.
            val fileName = o.str("FileName", "filename").ifBlank { o.str("audio_name") }
            val sep = fileName.indexOf(" - ")
            if (sep > 0) {
                if (artist.isBlank()) artist = fileName.substring(0, sep).trim()
                title = fileName.substring(sep + 3).trim()
            } else {
                title = fileName
            }
            // r26: this title IS a filename by construction — drop its
            // audio extension ("玻璃.mp3" -> "玻璃"), the same name the
            // playback side shows from the /audio detail's songname.
            title = stripAudioExtension(title)
        }
        // r26: some list payloads (the /playlist/track/all/new family that
        // serves the server 「我喜欢」 list) carry the track's only title
        // in `name` as a raw filename — "Gareth.T - 玻璃.mp3" — while the
        // artist arrives separately in the singer fields. The split
        // fallback above never fires (the primary chain found a title),
        // so the favorites page rendered the whole filename, extension
        // and all, where the mini player (fed by songDetail's clean
        // songname) shows just "玻璃". Clean it the conservative way,
        // md3's toSong() prefix caliber narrowed to the filename form:
        // only when the title starts with the exact "<artist> - " prefix
        // AND the remainder ends in an audio extension are both stripped;
        // anything else (real titles containing " - " or dots) is kept
        // verbatim.
        // r40: the extension condition was the leak — the same merged
        // "歌手 - 歌名" form also arrives WITHOUT an extension (this
        // track's "郑秀文 - 天下看娃娃", artist field 郑秀文）, and on
        // channels whose title the r26 block never cleaned it reached
        // the player page verbatim, duplicating the artist row. Every
        // Kugou channel (search, playlists, album/artist/catalog,
        // batch detail backfill, and songDetail itself, which wraps
        // its /audio payload through this same parser) funnels through
        // parseSongs, so the clean converges here: an exact "<artist>"
        // prefix followed by a separator is the merged form by
        // construction and is stripped with or without an extension
        // (a trailing extension on the remainder still goes, preserving
        // r26). The guard stays exact-match only — full artist string
        // or its first-singer head, prefix anchored at the title start,
        // non-blank remainder — so a real title that merely contains
        // " - ", or whose head differs from the artist field, is kept
        // verbatim.
        // The strip itself lives in stripArtistPrefix (extracted in r41,
        // shared with the lyric search keyword builder).
        title = stripArtistPrefix(title, artist)
        if (title.isBlank()) return@mapNotNull null
        val album = o.str("album_name", "AlbumName", "albumname")
        val albumId = o.str("album_id", "AlbumID", "albumid").toLongOrNull() ?: 0L
        // Most list payloads carry the singer id only inside the
        // singerinfo/authors arrays (the same arrays singerNames reads the
        // display name from); the flat keys below miss on those payloads and
        // used to leave artistId = 0, which disabled artist navigation for
        // the song everywhere (player action sheet, player page).
        val flatArtistId = o.str("artist_id", "SingerId", "singerid", "singer_id", "AuthorID").toLongOrNull() ?: 0L
        val credits = singerCredits(o)
        val artistId = if (flatArtistId > 0L) flatArtistId else credits.firstOrNull()?.id ?: 0L
        // r26: timelength / time_length join the chain (md3's duration
        // caliber) — the track/all/new family carries the length ONLY
        // under the lowercase timelength (ms), which the old chain
        // missed, leaving favorites rows at 0:00. Appended after the
        // existing keys so working payloads keep their precedence; the
        // shared normalization below treats it like every other key
        // (ms values clear the 20s threshold untouched, second values
        // are scaled up).
        val rawDuration = o.optLong("duration", o.optLong("Duration", o.optLong("timeLength", o.optLong("timelength", o.optLong("time_length", o.optLong("duration_128", 0L))))))
        val durationMs = when {
            rawDuration <= 0L -> 0L
            rawDuration < 20_000L -> rawDuration * 1000L
            else -> rawDuration
        }
        // Artwork candidate chain aligned to md3's KugouSongDetail.fromJson.
        // r21 aligned the key NAMES but read them only off the flattened
        // object — and flatten() is lossy for exactly the rec-family
        // shape /home/discover （刷歌推荐） ships: the item carries its
        // cover inside audio_info / album_info while a same-named
        // top-level key sits blank ("" img / sizable_cover), and
        // flatten()'s top-level pass overwrites the merged nested value
        // with that blank, destroying the only copy before the chain
        // ever runs. md3 survives the same merge because its chain ends
        // with explicit reads of the RAW nested objects
        // (audio_info.img, album_info.sizable_cover, album_info.cover);
        // r21 shipped without those reads, so on device every brush row
        // still parsed blank and rendered the note placeholder, while
        // /everyday/recommend items (real top-level sizable_cover) were
        // never affected. r22: the flattened chain stays first (it is
        // what every working surface parses through), then md3's raw
        // nested reads land as the rescue, plus audio_info.union_cover
        // (the recognition caliber) and a stringified-trans_param
        // tolerance (some rec payloads carry trans_param as a JSON
        // string, which optJSONObject silently drops).
        // r25: r22's rescue still missed the path md3's chain actually
        // ends on. In the discover item the album_info object lives
        // INSIDE audio_info; flatten() spreads audio_info's keys into
        // the merged object, so that object lands under the merged
        // object's own "album_info" key as a JSONObject value — which
        // str() cannot read into — while the raw top level has no
        // album_info at all, so r22's raw reads missed too. md3 reads
        // json2['album_info'] (the MERGED object's entry) directly.
        // Both reads land here: the merged object's album_info object,
        // and the raw two-level audio_info.album_info path (which also
        // covers the case where a blank top-level album_info object
        // shadowed the spread one in flatten()'s top-level pass). The
        // merged trans_param read joins the raw one for the same
        // reason — md3 reads trans_param off the merged object.
        val artwork = o.str("sizable_cover", "album_sizable_cover", "Image", "ImgUrl", "img", "pic", "cover",
            "image", "cover_pic", "union_cover")
            .ifBlank { transParamUnionCover(raw) }
            .ifBlank { transParamUnionCover(o) }
            .ifBlank { raw.optJSONObject("audio_info")?.optString("img").orEmpty() }
            .ifBlank { o.optJSONObject("album_info")?.optString("sizable_cover").orEmpty() }
            .ifBlank { o.optJSONObject("album_info")?.optString("cover").orEmpty() }
            .ifBlank { raw.optJSONObject("album_info")?.optString("sizable_cover").orEmpty() }
            .ifBlank { raw.optJSONObject("album_info")?.optString("cover").orEmpty() }
            .ifBlank { raw.optJSONObject("audio_info")?.optJSONObject("album_info")?.optString("sizable_cover").orEmpty() }
            .ifBlank { raw.optJSONObject("audio_info")?.optJSONObject("album_info")?.optString("cover").orEmpty() }
            .ifBlank { raw.optJSONObject("audio_info")?.optString("union_cover").orEmpty() }
            .ifBlank { o.str("album_img") }
            .replace("{size}", "480")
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
            artists = credits,
        )
    }

    /** Per-singer credits (id + name) from the singerinfo/authors arrays. */
    private fun singerCredits(o: JSONObject): List<SongArtist> {
        for (key in listOf("singerinfo", "authors", "singers", "Singers")) {
            val arr = o.optJSONArray(key) ?: continue
            val credits = (0 until arr.length()).mapNotNull { j ->
                val entry = arr.optJSONObject(j) ?: return@mapNotNull null
                val name = entry.optString("name").ifBlank { entry.optString("author_name") }
                if (name.isBlank()) return@mapNotNull null
                SongArtist(
                    entry.optLong("id", entry.optLong("author_id", 0L)),
                    name,
                    entry.optString("imgurl", entry.optString("avatar")).replace("{size}", "480"),
                )
            }
            if (credits.isNotEmpty()) return credits
        }
        return emptyList()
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
        // r18: keep the row's global_collection_id — for public playlists it
        // is the ONLY id the songs endpoint accepts (see playlistSongs).
        // The subscription listId is deliberately NOT filled here: only
        // /user/playlist rows own one, and userPlaylists stamps it on.
        // r43: a COLLECTED row in /user/playlist carries the ORIGINAL
        // list's global_collection_id in list_create_gid; the row's own
        // global_collection_id is the subscription entry's own gid
        // (md3 keeps the two in separate fields and treats listCreateGid
        // as a collected playlist's gid — its songs-loader gid fallback
        // and its comment id both use it). Prefer list_create_gid so a
        // collected row's gid IS the original's: the identity the
        // collected store, the heart derivation and the gid fallback
        // all key on. Reading only the row's own global_collection_id
        // left collected rows with a gid nothing else recognised — the
        // merge in AuraViewModel.applyCollectedState never matched
        // them against their stored rows (duplicate list rows) and the
        // gid fallback opened a non-public gid (empty shell). Public
        // rows carry no list_create_gid and a created row's is its own
        // gid, so both are unchanged.
        val gid = o.str("list_create_gid").ifBlank { o.str("global_collection_id", "gid") }
        val creatorId = o.str("list_create_userid", "list_create_user_id").toLongOrNull() ?: 0L
        CloudPlaylist(id, name, count, artwork, creatorId = creatorId, provider = PROVIDER_KUGOU, gid = gid)
    }
}

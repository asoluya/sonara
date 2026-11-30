package com.sonara.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sonara.app.AuraApplication
import com.sonara.app.MainActivity
import com.sonara.app.auramix.AuraMixManager
import com.sonara.app.data.LocalAudioArtwork
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import okhttp3.OkHttpClient
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel

@UnstableApi
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var playerInstance: ExoPlayer? = null
    private var transportInstance: com.sonara.app.audio.FadingPlayer? = null
    private val serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    private val state by lazy { getSharedPreferences("aura.playback.queue", MODE_PRIVATE) }
    private var auraMix: AuraMixManager? = null
    override fun onCreate() {
        super.onCreate()
        val app = application as AuraApplication
        val http = OkHttpDataSource.Factory(com.sonara.app.data.CloudHttpClient.media)
        val audioCache = PlaybackAudioCache.get(this)
        val resolving = ResolvingDataSource.Factory(http) { spec ->
            if (spec.uri.scheme == "aura" && spec.uri.host == "kugou") {
                val hash = spec.uri.lastPathSegment ?: throw java.io.IOException("INVALID_SONG")
                val level = spec.uri.getQueryParameter("quality") ?: PlaybackPreferences(this).defaultQuality().level
                val resolvedUrl = app.kugou.resolveBlocking(hash, level)
                val cacheKey = playbackAudioCacheKey("kugou", hash.lowercase(), level, app.kugouAudioCacheScope())
                val resolvedInfo = PlaybackStreams.kugouRecords[hash.lowercase()]
                if (cacheKey != null) {
                    if (resolvedInfo?.isTrial == true) {
                        PlaybackAudioCache.markTrialKey(cacheKey)
                        PlaybackAudioCache.removeStreamInfo(this, cacheKey)
                    } else {
                        PlaybackAudioCache.clearTrialKey(cacheKey)
                        if (resolvedInfo != null) {
                            PlaybackAudioCache.saveStreamInfo(this, cacheKey, resolvedInfo)
                        }
                    }
                }
                spec.withUri(Uri.parse(resolvedUrl))
            } else spec
        }
        val cacheSource = androidx.media3.datasource.cache.CacheDataSource.Factory()
            .setCache(audioCache)
            .setUpstreamDataSourceFactory(resolving)
            .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val cloudSource = ResolvingDataSource.Factory(cacheSource) { spec ->
            val uri = spec.uri
            if (uri.scheme == "aura") {
                val host = uri.host.orEmpty()
                val trackId = uri.lastPathSegment
                if (trackId != null && host == "kugou") {
                    val prefs = PlaybackPreferences(this)
                    val requestedLevel = uri.getQueryParameter("quality") ?: prefs.defaultQuality().level
                    val manualOverride = uri.getQueryParameter("manual") == "1"
                    val requestedQuality = StreamQuality.entries.firstOrNull { it.level == requestedLevel } ?: StreamQuality.STANDARD
                    val metered = !manualOverride && com.sonara.app.data.NetworkTrafficPolicy.isMetered(this)
                    val targetQuality = prefs.effectiveQuality(requestedQuality, metered)
                    val scope = app.kugouAudioCacheScope()
                    val effectiveLevel = targetQuality.level
                    val key = playbackAudioCacheKey(host, trackId, effectiveLevel, scope)
                    if (key != null && PlaybackAudioCache.isTrialKey(key)) {
                        runCatching { audioCache.removeResource(key) }
                    }
                    if (key != null && PlaybackAudioCache.isFullyCached(this, key)) {
                        val restored = PlaybackAudioCache.readStreamInfo(this, key)
                            ?: StreamInfo(level = effectiveLevel, codec = "", bitrate = 0, sampleRate = 0)
                        PlaybackStreams.kugouRecords[trackId.lowercase()] = restored
                    }
                    val effectiveUri = if (effectiveLevel != uri.getQueryParameter("quality") || manualOverride) {
                        uri.buildUpon().clearQuery().appendQueryParameter("quality", effectiveLevel).build()
                    } else {
                        uri
                    }
                    if (key != null) {
                        spec.buildUpon().setUri(effectiveUri).setKey(key).setFlags(playbackAudioCacheFlags(spec.flags)).build()
                    } else {
                        spec.withUri(effectiveUri)
                    }
                } else {
                    spec
                }
            } else {
                spec
            }
        }
        val source = DefaultDataSource.Factory(this, cloudSource)
        val mediaSourceFactory = DefaultMediaSourceFactory(source, AuraExtractorsFactory())
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 30_000, 1_500, 3_000)
            .setBackBuffer(0, false)
            .build()
        val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(this).apply {
            // Audio decoding is pinned to FFmpeg-first (extension renderers preferred).
            setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        }
        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            setHandleAudioBecomingNoisy(true)
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL
            setPlaybackSpeed(PlaybackPreferences(this@PlaybackService).speed)
        }
        restoreState(player)
        player.repeatMode = state.getInt("repeatMode", androidx.media3.common.Player.REPEAT_MODE_ALL)
            .coerceIn(androidx.media3.common.Player.REPEAT_MODE_OFF, androidx.media3.common.Player.REPEAT_MODE_ALL)
        player.shuffleModeEnabled = state.getBoolean("shuffle", false)
        auraMix = AuraMixManager(this, player, mediaSourceFactory, app.auraMix, serviceScope)
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onEvents(player: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                if (events.containsAny(
                        androidx.media3.common.Player.EVENT_TIMELINE_CHANGED,
                        androidx.media3.common.Player.EVENT_MEDIA_ITEM_TRANSITION,
                        androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY,
                        androidx.media3.common.Player.EVENT_PLAYBACK_STATE_CHANGED,
                        androidx.media3.common.Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        androidx.media3.common.Player.EVENT_MEDIA_METADATA_CHANGED,
                        androidx.media3.common.Player.EVENT_REPEAT_MODE_CHANGED,
                        androidx.media3.common.Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    )) {
                    saveState(player)
                }
            }
        })
        val activity = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java)
            .setAction(MainActivity.ACTION_MEDIA_PLAYER)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val transport = com.sonara.app.audio.FadingPlayer(player)
        playerInstance = player
        transportInstance = transport
        val bitmapLoader = CacheBitmapLoader(AuraMediaBitmapLoader(this, DataSourceBitmapLoader(this)))
        session = MediaSession.Builder(this, transport)
            .setSessionActivity(activity)
            .setBitmapLoader(bitmapLoader)
            .build()
        serviceScope.launch {
            val prefs = PlaybackPreferences(this@PlaybackService)
            var lastSavedPosition = -1L
            var elapsedTicks = 0
            while (true) {
                val deadline = prefs.sleepDeadline
                if (deadline > 0 && android.os.SystemClock.elapsedRealtime() >= deadline) {
                    prefs.sleepDeadline = 0L
                    transport.pause()
                }
                elapsedTicks++
                if (elapsedTicks >= 4 && player.isPlaying) {
                    elapsedTicks = 0
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    if (kotlin.math.abs(pos - lastSavedPosition) >= 1500L) {
                        lastSavedPosition = pos
                        state.edit().putLong("position", pos).apply()
                    }
                }
                kotlinx.coroutines.delay(500)
            }
        }
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session
    override fun onTaskRemoved(rootIntent: Intent?) {
        session?.player?.let(::saveState)
        if (session?.player?.playWhenReady != true) {
            stopSelf()
        }
    }
    override fun onDestroy() {
        serviceScope.cancel()
        auraMix?.close(); auraMix = null
        playerInstance = null
        transportInstance = null
        session?.run { saveState(player); player.release(); release() }
        session = null
        super.onDestroy()
    }

    private fun trackKey(item: MediaItem?): String =
        item?.let { it.mediaId.ifBlank { it.localConfiguration?.uri?.toString().orEmpty() } }.orEmpty()

    private fun restoreState(player: androidx.media3.exoplayer.ExoPlayer) {
        val count = state.getInt("count", 0)
        if (count <= 0) return
        // r44: queue entries persisted before the parse-side title clean
        // (r40) carry the merged "歌手 - 歌名" title verbatim, and nothing
        // on the restore path re-parses them — the restored queue showed
        // the dirty title forever. Wash cloud items through the same
        // stripArtistPrefix as parseSongs on the way out (the stored
        // artist is present, so the exact-match guard can fire), and
        // write the cleaned title back so the stored queue itself heals.
        var healEditor: android.content.SharedPreferences.Editor? = null
        val items = buildList<MediaItem> {
            repeat(count) { index ->
                val raw = state.getString("item.$index", null) ?: return@repeat
                runCatching {
                    val item = JSONObject(raw)
                    val uri = item.optString("uri").takeIf(String::isNotBlank) ?: return@runCatching
                    val storedArtist = item.optString("artist")
                    val storedTitle = item.optString("title")
                    val title = if (item.optString("id").startsWith("cloud:")) {
                        com.sonara.app.data.stripArtistPrefix(storedTitle, storedArtist)
                    } else storedTitle
                    if (title != storedTitle) {
                        val editor = healEditor ?: state.edit().also { healEditor = it }
                        editor.putString("item.$index", item.put("title", title).toString())
                    }
                    add(MediaItem.Builder().setMediaId(item.optString("id"))
                        .setUri(uri)
                        .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder()
                            .setTitle(title)
                            .setArtist(storedArtist)
                            .setAlbumTitle(item.optString("album"))
                            .setExtras(android.os.Bundle().apply {
                                putLong("albumId", item.optLong("albumId")); putLong("artistId", item.optLong("artistId"))
                                putLong("sourceId", item.optLong("sourceId"))
                                putString("artists", item.optString("artists", "[]"))
                            })
                            .setDurationMs(item.optLong("duration", 0L))
                            .setArtworkUri(item.optString("artwork").takeIf(String::isNotBlank)?.let(Uri::parse))
                            .build())
                        .build())
                }
            }
        }
        healEditor?.apply()
        if (items.isEmpty()) return
        val index = state.getInt("index", 0).coerceIn(items.indices)
        val position = state.getLong("position", 0L).coerceAtLeast(0L)
        player.setMediaItems(items, index, position)
        // Avoid eagerly buffering cloud streams on cold start until the user explicitly resumes playback.
        val restoredScheme = items[index].localConfiguration?.uri?.scheme
        if (!restoredScheme.equals("aura", ignoreCase = true)) {
            player.prepare()
        }
        // Never resume auto-play on cold relaunch after exiting while playing; keep restored track and progress.
        player.playWhenReady = false
    }

    private fun saveState(player: androidx.media3.common.Player) {
        val editor = state.edit().clear().putInt("count", player.mediaItemCount)
            .putInt("index", player.currentMediaItemIndex)
            .putLong("position", player.currentPosition.coerceAtLeast(0L))
            .putBoolean("playing", player.playWhenReady && player.playbackState != androidx.media3.common.Player.STATE_ENDED)
            .putInt("repeatMode", player.repeatMode)
            .putBoolean("shuffle", player.shuffleModeEnabled)
        repeat(player.mediaItemCount) { index ->
            val item = player.getMediaItemAt(index)
            val md = item.mediaMetadata
            val rawUri = item.localConfiguration?.uri
            val savedUri = if (rawUri != null && rawUri.scheme == "aura" && rawUri.getQueryParameter("manual") != null) {
                val q = rawUri.getQueryParameter("quality")
                rawUri.buildUpon().clearQuery().apply {
                    if (!q.isNullOrBlank()) appendQueryParameter("quality", q)
                }.build().toString()
            } else {
                rawUri?.toString().orEmpty()
            }
            editor.putString("item.$index", JSONObject().apply {
                put("id", item.mediaId)
                put("uri", savedUri)
                put("title", md.title?.toString().orEmpty())
                put("artist", md.artist?.toString().orEmpty())
                put("album", md.albumTitle?.toString().orEmpty())
                put("albumId", md.extras?.getLong("albumId") ?: 0L)
                put("artistId", md.extras?.getLong("artistId") ?: 0L)
                put("sourceId", md.extras?.getLong("sourceId") ?: 0L)
                put("artists", md.extras?.getString("artists") ?: "[]")
                put("duration", md.durationMs ?: 0L)
                put("artwork", md.artworkUri?.toString().orEmpty())
            }.toString())
        }
        editor.apply()
    }

    private inner class AuraMediaBitmapLoader(
        private val context: android.content.Context,
        private val fallback: DataSourceBitmapLoader,
    ) : BitmapLoader {
        override fun supportsMimeType(mimeType: String): Boolean = fallback.supportsMimeType(mimeType)

        override fun decodeBitmap(data: ByteArray): ListenableFuture<android.graphics.Bitmap> =
            fallback.decodeBitmap(data)

        override fun loadBitmap(uri: Uri): ListenableFuture<android.graphics.Bitmap> {
            val scheme = uri.scheme?.lowercase()
            if (scheme == LocalAudioArtwork.SCHEME || scheme == "http" || scheme == "https") {
                val future = SettableFuture.create<android.graphics.Bitmap>()
                serviceScope.launch(Dispatchers.IO) {
                    val targetSize = if (scheme == LocalAudioArtwork.SCHEME) 1024 else 640
                    val bitmap = runCatching {
                        val result = SingletonImageLoader.get(context).execute(
                            ImageRequest.Builder(context)
                                .data(uri.toString())
                                .size(targetSize)
                                .allowHardware(false)
                                .build(),
                        ) as? SuccessResult
                        result?.image?.toBitmap()
                    }.getOrNull()
                    if (bitmap != null) {
                        future.set(bitmap)
                    } else {
                        val fallbackUri = if (scheme == LocalAudioArtwork.SCHEME) {
                            LocalAudioArtwork.parse(uri.toString())?.albumArtUri
                                ?.takeIf { it.isNotBlank() }
                                ?.let(Uri::parse)
                        } else {
                            uri
                        }
                        if (fallbackUri != null) {
                            runCatching { fallback.loadBitmap(fallbackUri).get() }
                                .onSuccess(future::set)
                                .onFailure(future::setException)
                        } else {
                            future.setException(java.io.IOException("ARTWORK_UNAVAILABLE"))
                        }
                    }
                }
                return future
            }
            return fallback.loadBitmap(uri)
        }
    }
}

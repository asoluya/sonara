package com.sonara.app

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.compose.runtime.*
import com.sonara.app.data.*
import com.sonara.app.playback.PlaybackService
import com.sonara.app.ui.tr
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import coil3.SingletonImageLoader
import coil3.request.ImageRequest

class AuraViewModel(application: Application) : AndroidViewModel(application) {

    val app = application as AuraApplication
    val settings get() = app.settings
    val history get() = app.history
    val songSort = SongSortSettings(application)
    val playlistSort = PlaylistSortSettings(application)
    var sortedSongs by mutableStateOf<List<Song>>(emptyList()); private set
    private var sortJob: Job? = null
    fun sortSongs(order: SongSort) { songSort.update(order); updateSortedSongs() }
    fun playlistSortOrder(collectionKey: String): SongSort = playlistSort.orderFor(collectionKey)
    fun setPlaylistSortOrder(collectionKey: String, order: SongSort) { playlistSort.update(collectionKey, order) }
    private fun updateSortedSongs() {
        sortJob?.cancel()
        val source = songs
        val order = songSort.order
        sortJob = viewModelScope.launch { sortedSongs = withContext(Dispatchers.Default) { order.apply(source) } }
    }
    var songs by mutableStateOf<List<Song>>(emptyList()); private set
    private val blockedSongsStore = BlockedSongsStore(application)
    var blockedSongs by mutableStateOf(blockedSongsStore.load()); private set
    var manualImportCount by mutableIntStateOf(ManualImportStore(application).count()); private set
    var scanning by mutableStateOf(false); private set
    var hasPermission by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var cloudCollection by mutableStateOf<CloudPlaylistContent?>(null); private set
    private val cloudContents = linkedMapOf<Long, CloudPlaylistContent>()
    private var cloudQueue: CloudPlaylistContent? = null
    /** r46: rank / radio / album / artist contents live in their own
     * cache, keyed "source:id" — the cloudContents key space is
     * playlist ids offset by contentKey(), so catalog ids would
     * collide with playlist ids there. These four sources' pages used
     * to build a fresh content on every open (see openKugouAlbum), so
     * nothing a background pass loaded could ever be handed to the
     * page; with the cache, the open functions and the r46 preload
     * passes share one content per catalog page. */
    private val catalogContents = linkedMapOf<String, CloudPlaylistContent>()
    private val catalogSources = setOf("rank", "radio", "album", "artist")
    var cloudBusy by mutableStateOf(false); private set
    var current by mutableStateOf<Song?>(null); private set
    var playing by mutableStateOf(false); private set
    var playbackRequested by mutableStateOf(false); private set
    val playbackPreferences = com.sonara.app.playback.PlaybackPreferences(application)
    var cloudQuality by mutableStateOf(playbackPreferences.cloudQuality); private set
    val quality: com.sonara.app.playback.StreamQuality
        get() = cloudQuality
    var mobileQuality by mutableStateOf(playbackPreferences.mobileQuality); private set
    var wifiOnlyMotionCover by mutableStateOf(playbackPreferences.wifiOnlyMotionCover); private set
    var audioCacheMaxMb by mutableIntStateOf(playbackPreferences.audioCacheMaxMb); private set
    var showTranslation by mutableStateOf(playbackPreferences.translation); private set
    var showPronunciation by mutableStateOf(playbackPreferences.pronunciation); private set
    private val lyricPreferences = com.sonara.app.lyrics.LyricPreferences(application)
    var lyricSize by mutableStateOf(lyricPreferences.size); private set
    fun changeLyricSize(value: com.sonara.app.lyrics.LyricSize) {
        lyricSize = value; lyricPreferences.size = value
    }
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var queue by mutableStateOf<List<Song>>(emptyList()); private set
    var queueIndex by mutableIntStateOf(-1); private set
    var playbackMode by mutableIntStateOf(0); private set
    var availableQualities by mutableStateOf<List<com.sonara.app.playback.StreamQuality>>(emptyList()); private set
    var qualityLoading by mutableStateOf(false); private set
    var qualityError by mutableStateOf(false); private set
    var qualityDetails by mutableStateOf<List<com.sonara.app.playback.CloudQuality>>(emptyList()); private set
    /** Tiers the current song has but this account cannot obtain (VIP/paid);
     * the quality menus render them grayed and [selectQuality] refuses them. */
    var qualityLocked by mutableStateOf<Set<com.sonara.app.playback.StreamQuality>>(emptySet()); private set
    var playbackSpeed by mutableFloatStateOf(playbackPreferences.speed); private set
    var sleepRemaining by mutableLongStateOf(0L); private set
    var downloadBusy by mutableStateOf(false); private set
    var downloadedSongs by mutableStateOf<List<Song>>(emptyList()); private set
    private val downloadsPreferences = com.sonara.app.download.MusicDownloads.completedPreferences(application)
    private val downloadsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshDownloadedSongs() }
    var streamInfo by mutableStateOf<com.sonara.app.playback.StreamInfo?>(null); private set
    private var qualityJob: Job? = null
    private var qualitySongKey: String? = null
    var localAudioDetails by mutableStateOf<com.sonara.app.playback.AudioDetails?>(null); private set
    private var localAudioBase: com.sonara.app.playback.AudioDetails? = null
    private var audioJob: Job? = null
    var audioFormat by mutableStateOf<androidx.media3.common.Format?>(null); private set
    var lyrics by mutableStateOf<List<com.sonara.app.lyrics.LyricLine>>(emptyList()); private set
    var lyricShareInitialIndex by mutableIntStateOf(-1); private set
    fun prepareLyricShare(index: Int) { lyricShareInitialIndex = index }
    var lyricsLoading by mutableStateOf(false); private set
    private val lyricRepository = com.sonara.app.lyrics.LyricsRepository(
        context = application,
    )
    private var lyricJob: Job? = null
    private var lyricKey: String? = null
    var buffering by mutableStateOf(false); private set
    var collection by mutableStateOf<MusicCollection?>(null); private set
    private val collectionDestinations = mutableStateMapOf<Long, CollectionDestination>()
    private var collectionSerial = 0L
    var activeCollectionId by mutableLongStateOf(0L); private set
    val collectionDestinationIds get() = collectionDestinations.keys.toSet()
    fun collectionDestination(id: Long) = collectionDestinations[id]
    var directory by mutableStateOf<MusicDirectory?>(null); private set
    var searchQuery by mutableStateOf(""); private set
    var searchResults by mutableStateOf<List<Song>>(emptyList()); private set
    var searching by mutableStateOf(false); private set
    var searchHasMore by mutableStateOf(false); private set
    private var cloudSearchOffset = 0
    private var searchJob: Job? = null
    private var cloudJob: Job? = null
    private var scanJob: Job? = null
    var searchCloud by mutableStateOf(settings.value.searchCloud); private set
    var searchCategory by mutableStateOf(
        (SearchCategory.entries.firstOrNull { it.name == settings.value.searchCategory } ?: SearchCategory.ALL)
            .let { saved -> if (settings.value.searchCloud && saved !in listOf(SearchCategory.ALL, SearchCategory.SONG, SearchCategory.ARTIST)) SearchCategory.ALL else saved }
    ); private set
    var searchHits by mutableStateOf<List<MusicSearchHit>>(emptyList()); private set
    // r13: search-page discovery state — local history (md3's storage rules:
    // SharedPreferences list, newest first, deduped, cap 10) and the hot
    // boards from the built-in server's /search/hot channel.
    private val searchHistoryStore = SearchHistoryStore(application)
    var searchHistory by mutableStateOf(searchHistoryStore.load()); private set
    var hotSearchBoards by mutableStateOf<List<KugouHotBoard>>(emptyList()); private set
    var hotSearchLoading by mutableStateOf(false); private set
    var hotSearchFailed by mutableStateOf(false); private set
    private var hotSearchJob: Job? = null
    private val queries = MutableStateFlow(MusicSearchRequest())
    private var searchRevision = 0
    private var cloudGeneration = 0
    val cloudEnabled get() = !settings.value.cloudDisabled



    // ------------------------------------------------------------ Kugou source
    var kugouAccount by mutableStateOf<CloudAccount?>(null); private set
    var kugouRecommended by mutableStateOf<List<CloudPlaylist>>(emptyList()); private set
    var kugouRanks by mutableStateOf<List<KugouRank>>(emptyList()); private set
    /** r12 （我的 page): the user's collected Kugou playlists from /user/playlist. (The created half of the same response lost its only consumer when r19 removed the 「我创建的歌单」 section; the channel still returns both.) */
    var kugouCollectedPlaylists by mutableStateOf<List<CloudPlaylist>>(emptyList()); private set
    /** r22: the server 「我喜欢」 playlist's songs, paged in whole by
     * [loadKugouFavoriteSongs] on every refreshKugou. Sonara's hearts
     * are a local-only history set and never imported this list, so
     * the 我的喜欢 card counted only songs hearted inside Sonara
     * (2 on the user's device) against a Kugou-side favorites list
     * built up over years — the "wrong number" he reported. */
    var kugouFavoriteSongs by mutableStateOf<List<Song>>(emptyList()); private set
    var kugouCloudSongs by mutableStateOf<List<Song>>(emptyList()); private set
    var kugouCloudLoaded by mutableStateOf(false); private set
    var kugouCloudLoading by mutableStateOf(false); private set
    var kugouLoading by mutableStateOf(false); private set
    var kugouFailed by mutableStateOf(false); private set
    var kugouMessage by mutableStateOf(""); private set
    var kugouCheckInStatus by mutableStateOf(""); private set
    var kugouVip by mutableStateOf<KugouVipInfo?>(null); private set
    private var kugouJob: Job? = null
    private var kugouGeneration = 0

    fun refreshKugou() {
        if (!cloudEnabled || kugouLoading) return
        val generation = kugouGeneration
        kugouLoading = true; kugouFailed = false
        kugouAccount = app.kugou.savedAccount()
        warmMineArtwork()
        kugouCheckInStatus = app.kugou.lastCheckInStatus()
        kugouJob = viewModelScope.launch {
            try {
                val rec = async { runCatching { app.kugou.recommendedPlaylists() }.getOrNull() }
                val ranks = async { runCatching { app.kugou.ranks() }.getOrNull() }
                val recList = rec.await(); val rankList = ranks.await()
                ensureActive()
                if (generation != kugouGeneration) return@launch
                if (recList == null && rankList == null) {
                    kugouFailed = true
                    kugouMessage = tr("kugou_request_failed", "酷狗请求失败，请检查网络")
                } else {
                    kugouRecommended = recList.orEmpty(); kugouRanks = rankList.orEmpty()
                    warmSearchLandingArtwork()
                    prefetchRecommendedPlaylists()
                    prefetchHomeCatalogFull()
                }
                if (app.kugou.hasSession()) {
                    runCatching { app.kugou.account() }.getOrNull()?.let { kugouAccount = it }
                    kugouVip = runCatching { app.kugou.userVipDetail() }.getOrNull()
                    runCatching { app.kugou.userPlaylists() }.getOrNull()?.let { (_, collected) ->
                        applyCollectedState(collected)
                    }
                    warmMineArtwork()
                    loadKugouFavoriteSongs()
                    refreshDislikeState()
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (generation == kugouGeneration) kugouFailed = true }
            finally { if (generation == kugouGeneration) kugouLoading = false }
        }
    }

    // ---- 不感兴趣 (Kugou content blacklist, r19 item 4) ----
    // md3's BlacklistProvider caliber: the song bucket is fetched whole
    // (hashes only) and cached per login session; the grid menu's cell
    // reads membership, the toggle goes through /blacklist and updates
    // the set only on a business-ok response.

    var kugouDislikedHashes by mutableStateOf<Set<String>>(emptySet()); private set
    private var dislikeLoaded = false
    private var dislikeLoading = false

    fun isSongDisliked(song: Song): Boolean =
        song.kugouHash().isNotBlank() && song.kugouHash().trim().lowercase() in kugouDislikedHashes

    /** Lazy whole-bucket load; safe to call on every menu open. */
    fun refreshDislikeState() {
        if (!cloudEnabled || dislikeLoaded || dislikeLoading || !app.kugou.hasSession()) return
        dislikeLoading = true
        viewModelScope.launch {
            try {
                val hashes = withContext(Dispatchers.IO) { app.kugou.blacklistSongHashesBlocking() }
                kugouDislikedHashes = hashes
                dislikeLoaded = true
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* unknown state reads as not-marked; a later open retries */ }
            finally { dislikeLoading = false }
        }
    }

    fun toggleSongDislike(song: Song) {
        if (!app.kugou.hasSession() || song.kugouHash().isBlank()) return
        val hash = song.kugouHash().trim().lowercase()
        val delete = hash in kugouDislikedHashes
        viewModelScope.launch {
            // md3 marks only against a fully loaded bucket, so a stale
            // "not present" can never double-mark.
            if (!dislikeLoaded) {
                runCatching {
                    kugouDislikedHashes = withContext(Dispatchers.IO) { app.kugou.blacklistSongHashesBlocking() }
                    dislikeLoaded = true
                }
            }
            val ok = withContext(Dispatchers.IO) { app.kugou.editBlacklistSongBlocking(song, delete) }
            if (ok) {
                kugouDislikedHashes = if (delete) kugouDislikedHashes - hash else kugouDislikedHashes + hash
            }
        }
    }

    /** Reloads the collected list so 我的 and the detail page's collect state stay in sync. */
    private fun reloadUserPlaylists() {
        if (!app.kugou.hasSession()) return
        viewModelScope.launch {
            fetchCollectedPlaylists()?.let { applyCollectedState(it) }
        }
    }

    /**
     * The single writer for authoritative collected-list fetches (r25).
     * The upstream list lags a collect / uncollect by a minute or more
     * (md3 documents ~1–2 min and keeps a persistent CollectedPlaylistStore
     * for exactly this reason), so a raw assignment lets a lagging
     * snapshot erase a just-collected row — r23's heart flipped back
     * within seconds because the toggle's own immediate reload landed
     * a pre-collect snapshot over its local upsert. Every fetch now
     * merges through here: tombstoned gids are filtered out of the
     * fetch, locally stored rows the fetch does not carry yet are
     * appended, and store entries the fetch has caught up with are
     * pruned (a store row the fetch now carries, by gid or by
     * subscription listId; a tombstone whose gid the fetch no longer
     * carries).
     */
    private fun applyCollectedState(authoritative: List<CloudPlaylist>) {
        val authGids = authoritative.mapNotNull { it.gid.takeIf { g -> g.isNotBlank() } }.toSet()
        val authListIds = authoritative.mapNotNull { it.listId.takeIf { id -> id > 0L } }.toSet()
        app.kugou.collectedTombstones()
            .filter { it !in authGids }
            .forEach { app.kugou.removeCollectedTombstone(it) }
        // r43: prune / dedupe on the SAME identity the rest of the
        // collect chain matches on — gid OR subscription listId
        // (isPlaylistCollected, the toggle's listedRow and
        // upsertCollectedRow all use both). This merge used gid alone,
        // so whenever a stored row's gid string differed from its
        // authoritative twin's (a collected row's own
        // global_collection_id is the subscription entry's gid, not
        // the original's — see parsePlaylists), the prune never fired
        // and the append never deduped: the collected list showed the
        // playlist twice on every refresh, permanently. The listId leg
        // also self-heals rows stored by older builds on their next
        // refresh — no data wipe, no store-format change.
        app.kugou.collectedStoreRows()
            .filter { it.gid in authGids || (it.listId > 0L && it.listId in authListIds) }
            .forEach { app.kugou.removeCollectedStoreRow(it.gid) }
        val tombstones = app.kugou.collectedTombstones()
        val base = authoritative.filterNot { it.gid.isNotBlank() && it.gid in tombstones }
        val pending = app.kugou.collectedStoreRows()
            .filter { row ->
                base.none {
                    (row.gid.isNotBlank() && it.gid == row.gid) ||
                        (row.listId > 0L && it.listId == row.listId)
                }
            }
        kugouCollectedPlaylists = base + pending
        // r46: with the collected list settled, read every collected
        // playlist's full song list in the background (see
        // prefetchCollectedPlaylists). Idempotent and job-guarded, so
        // riding this single writer costs nothing on later refreshes
        // or collect / uncollect merges.
        prefetchCollectedPlaylists()
    }

    /** One authoritative fetch of the collected partition, or null on failure. */
    private suspend fun fetchCollectedPlaylists(): List<CloudPlaylist>? =
        runCatching { app.kugou.userPlaylists() }.getOrNull()?.second

    /**
     * Inserts or replaces [row] in the collected list (matched by gid or
     * subscription listId), so a just-collected playlist is reflected
     * locally in the same frame its success is reported (r23).
     */
    private fun upsertCollectedRow(row: CloudPlaylist) {
        kugouCollectedPlaylists = kugouCollectedPlaylists.filterNot {
            (row.gid.isNotBlank() && it.gid == row.gid) || (row.listId > 0L && it.listId == row.listId)
        } + row
    }

    /**
     * Whether [playlist] already sits in the user's collected list.
     * Matching is by gid: a collected row's global_collection_id IS the
     * original list's gid (the same field md3's _findCollectedListId
     * matches on). r25: the local collected store outranks the derived
     * list in both directions — md3 never derives its collect button
     * from the (lagging) server list at all, it keeps page-local state
     * backed by its persistent store; a tombstone therefore reads
     * "not collected" and a stored row reads "collected" even while
     * every fetch still shows the pre-toggle world. The list
     * derivation below stays as the fallback for rows collected
     * outside this session (other devices, pre-r25 installs).
     */
    fun isPlaylistCollected(playlist: CloudPlaylist): Boolean {
        if (playlist.gid.isNotBlank()) {
            if (playlist.gid in app.kugou.collectedTombstones()) return false
            if (app.kugou.collectedStoreRows().any { it.gid == playlist.gid }) return true
        }
        return (playlist.gid.isNotBlank() && kugouCollectedPlaylists.any { it.gid == playlist.gid }) ||
            (playlist.listId > 0L && kugouCollectedPlaylists.any { it.listId == playlist.listId })
    }

    /**
     * Whether the collect button's COLLECT direction applies to
     * [playlist]: signed in, a public playlist (carries a gid), and
     * reached by its public identity (no subscription listId). The
     * uncollect direction has its own gate — see [togglePlaylistCollect]:
     * a playlist already in the collected list can always be
     * uncollected, including when opened from 我的 (r20).
     */
    fun canCollectPlaylist(playlist: CloudPlaylist): Boolean =
        app.kugou.hasSession() && playlist.gid.isNotBlank() && playlist.listId == 0L

    private var collectJob: Job? = null

    /**
     * One-shot outcome message for collect / uncollect (r21). Before
     * this, both directions swallowed every failure in runCatching and
     * reported success only implicitly through the derived list state —
     * when that state was pinned by the server's apicache (see
     * KugouApi.requestBlocking), a press produced no visible change at
     * all and read as "no reaction". md3 toasts both outcomes; the root
     * shell consumes this state into a Toast and clears it.
     */
    var actionMessage by mutableStateOf<String?>(null); private set
    fun clearActionMessage() { actionMessage = null }

    /** Collect / uncollect toggle for the playlist detail page (r18). */
    fun togglePlaylistCollect(content: CloudPlaylistContent) {
        val playlist = content.playlist
        if (collectJob?.isActive == true) return
        // The collected row itself is the delete handle: matched by gid
        // (public identity) or by subscription listId (the identity a
        // row opened from 我的 carries). r20: a collected row must be
        // uncollectable even though canCollectPlaylist excludes it —
        // before this, opening a collected playlist from 我的 showed
        // no button at all and the list row had no menu either, so a
        // collected playlist could never be uncollected in-app.
        val listedRow = kugouCollectedPlaylists.firstOrNull {
            (playlist.gid.isNotBlank() && it.gid == playlist.gid) ||
                (playlist.listId > 0L && it.listId == playlist.listId)
        }
        // r25: the persistent collected store is the second source for
        // the uncollect handle — while the server list still lags, the
        // row may exist ONLY there. A tombstone vetoes a listed row, so
        // a just-uncollected playlist cannot be "uncollected" a second
        // time off a stale snapshot.
        val tombstoned = playlist.gid.isNotBlank() && playlist.gid in app.kugou.collectedTombstones()
        val collectedRow = when {
            tombstoned -> null
            listedRow != null -> listedRow
            else -> app.kugou.collectedStoreRows().firstOrNull {
                playlist.gid.isNotBlank() && it.gid == playlist.gid
            }
        }
        if (collectedRow == null && !canCollectPlaylist(playlist)) return
        collectJob = viewModelScope.launch {
            if (collectedRow != null) {
                // /playlist/del wants the SUBSCRIPTION listid, which only
                // the collected row carries. r25: a row whose listId was
                // never resolved (the collect response carried none and
                // the recovery fetch raced the server lag) resolves it
                // now from a fresh fetch — md3's _findCollectedListId
                // fallback (match by gid, then by name) — instead of
                // calling del with 0 and failing invisibly.
                var deleteListId = collectedRow.listId
                if (deleteListId <= 0) {
                    fetchCollectedPlaylists()?.let { fresh ->
                        applyCollectedState(fresh)
                        deleteListId = fresh.firstOrNull {
                            (playlist.gid.isNotBlank() && it.gid == playlist.gid) || it.name == playlist.name
                        }?.listId ?: deleteListId
                    }
                }
                if (deleteListId > 0 && runCatching { app.kugou.uncollectPlaylist(deleteListId) }.getOrDefault(false)) {
                    actionMessage = tr("uncollect_success", "已取消收藏")
                    // r23: drop the row locally at once. The detail
                    // button derives from this list, so it flips in the
                    // same frame as the toast instead of waiting on the
                    // reload below.
                    val rowGid = collectedRow.gid.ifBlank { playlist.gid }
                    kugouCollectedPlaylists = kugouCollectedPlaylists.filterNot {
                        it.listId == deleteListId || (rowGid.isNotBlank() && it.gid == rowGid)
                    }
                    // r25: record the uncollect in the persistent
                    // store too, so a lagging reload cannot resurrect
                    // the row (md3's store discipline, mirrored for
                    // the delete direction).
                    if (rowGid.isNotBlank()) {
                        app.kugou.removeCollectedStoreRow(rowGid)
                        app.kugou.putCollectedTombstone(rowGid)
                    }
                    reloadUserPlaylists()
                } else {
                    actionMessage = tr("uncollect_failed", "取消收藏失败，请重试")
                }
            } else {
                val newListId = runCatching { app.kugou.collectPlaylist(playlist) }.getOrNull()
                if (newListId != null) {
                    actionMessage = tr("collect_success", "收藏成功")
                    // r23: reflect the collect locally at once. Before
                    // this, the toggle's only post-collect writer was the
                    // fire-and-forget reloadUserPlaylists — a full
                    // re-fetch whose failures are swallowed and which a
                    // concurrently finishing refreshKugou can overwrite
                    // with its pre-collect snapshot — so the detail
                    // page's derived heart stayed hollow until some later
                    // refresh landed (r22 on-device verdict: the toast
                    // showed, the heart flipped only after leaving and
                    // re-entering). md3 sets its page state
                    // synchronously on success for the same reason. The
                    // reload still runs and re-syncs authoritative rows.
                    upsertCollectedRow(playlist.copy(listId = if (newListId > 0) newListId else playlist.listId))
                    // r25: persist the same row in the local collected
                    // store in the same frame. r23's upsert alone was
                    // not enough — the reload fired just below (and any
                    // concurrently finishing refreshKugou) assigns the
                    // fetched list wholesale, and the server list lags
                    // a collect by a minute or more, so the pre-collect
                    // snapshot erased the upsert and the heart flipped
                    // back hollow in the same screenshot that toasted
                    // success. The store is what survives those writes:
                    // applyCollectedState re-appends it over every
                    // lagging fetch, and isPlaylistCollected consults
                    // it before the derived list (md3's
                    // CollectedPlaylistStore discipline).
                    app.kugou.putCollectedStoreRow(playlist.copy(listId = if (newListId > 0) newListId else playlist.listId))
                    // md3's follow-up: copy the tracks over, else the new
                    // list is an empty shell server-side. Background and
                    // best-effort — the collect itself already stands.
                    // r23: when the add response carried no parseable
                    // listid (collectPlaylist's documented -1 outcome),
                    // recover the subscription id from a fresh user-list
                    // fetch first (md3's _findCollectedListId fallback:
                    // match by gid, then by name) — before this, the
                    // migration was silently skipped in exactly that
                    // case and the collected copy stayed empty forever.
                    var targetListId = newListId
                    if (targetListId > 0) {
                        reloadUserPlaylists()
                    } else {
                        fetchCollectedPlaylists()?.let { fresh ->
                            applyCollectedState(fresh)
                            targetListId = fresh.firstOrNull {
                                (playlist.gid.isNotBlank() && it.gid == playlist.gid) || it.name == playlist.name
                            }?.listId ?: targetListId
                        }
                    }
                    val resolvedListId = targetListId
                    if (resolvedListId != null && resolvedListId > 0) {
                        // Keep the stored row's listId current so a
                        // later uncollect never has to re-resolve it.
                        app.kugou.putCollectedStoreRow(playlist.copy(listId = resolvedListId))
                        if (content.songs.isNotEmpty()) {
                            // r25: the migration result is no longer
                            // discarded — md3 checks every batch and
                            // tells the user when the copy only partly
                            // landed, instead of leaving a silently
                            // empty shell behind a success toast.
                            val migrated = runCatching {
                                app.kugou.addPlaylistTracks(resolvedListId, content.songs)
                            }.getOrDefault(false)
                            if (!migrated) {
                                actionMessage = tr("collect_partial", "收藏成功，但部分歌曲未同步完成")
                            }
                        }
                    }
                } else {
                    actionMessage = tr("collect_failed", "收藏失败，请重试")
                }
            }
        }
    }

    /**
     * Uncollects one row of the 我的-「我收藏的歌单」 list (r20). The
     * delete is the same /playlist/del subscription form the detail
     * page's toggle uses (type=0 — it removes only the collection
     * relation, never the original playlist or its songs). On success
     * the row leaves the local list at once and a reload re-syncs, so
     * the detail page's derived collect state follows immediately.
     */
    fun uncollectCollectedPlaylist(playlist: CloudPlaylist) {
        if (playlist.listId <= 0L || collectJob?.isActive == true) return
        collectJob = viewModelScope.launch {
            if (runCatching { app.kugou.uncollectPlaylist(playlist.listId) }.getOrDefault(false)) {
                actionMessage = tr("uncollect_success", "已取消收藏")
                kugouCollectedPlaylists = kugouCollectedPlaylists.filterNot { it.listId == playlist.listId }
                // r25: same store bookkeeping as the detail toggle —
                // drop the stored row and tombstone the gid so a
                // lagging reload cannot bring the row back.
                if (playlist.gid.isNotBlank()) {
                    app.kugou.removeCollectedStoreRow(playlist.gid)
                    app.kugou.putCollectedTombstone(playlist.gid)
                }
                reloadUserPlaylists()
            } else {
                actionMessage = tr("uncollect_failed", "取消收藏失败，请重试")
            }
        }
    }

    /**
     * Warms the search landing page while the home shell idles (r18).
     * The landing's three data channels were previously fetched only when
     * the search page first composed, so every cold start paid the
     * requests, the landing's section-by-section recomposition and the
     * first artwork decodes inside the page transition — one dropped
     * frame burst per process, gone on the second entry because
     * everything was cached by then. loadHotSearch is already
     * once-per-process and anonymous; recommended/ranks normally ride
     * the home page's own refreshKugou and are only kicked here when
     * they have not started yet.
     */
    fun prefetchSearchLanding() {
        if (!cloudEnabled) return
        loadHotSearch()
        if (kugouRecommended.isEmpty() || kugouRanks.isEmpty()) refreshKugou()
    }

    /** Enqueues the landing rows' artwork into Coil's cache ahead of the
     * search page, so its first composition decodes from local cache.
     * r37: both takes go to 12 — the 热门歌单 page and the home 排行
     * grid both render twelve covers, so warming six still left the
     * back half of each surface decoding cold on first paint. */
    private fun warmSearchLandingArtwork() {
        warmArtwork(kugouRecommended.take(12).map { it.artwork } + kugouRanks.take(12).map { it.artwork })
    }

    /** 「我的」 first-screen artwork (r37): the profile avatar and the
     * collected-playlist rows' covers. The r22/r25 warm-ups covered the
     * home surfaces and the search landing but never this page's own
     * images, so its first composition paid the avatar fetch + decode
     * and every collected row's cover decode inside the tab transition.
     * Called wherever the underlying data lands (the account is known
     * synchronously from prefs; the collected covers only exist after
     * refreshKugou's session block), and again from the startup
     * prefetch — [warmArtwork] enqueues are cheap no-ops for URLs
     * already in Coil's caches. */
    private fun warmMineArtwork() {
        warmArtwork(
            listOfNotNull(kugouAccount?.avatar?.takeIf { it.isNotBlank() }) +
                kugouCollectedPlaylists.take(12).map { it.artwork } +
                kugouRecommended.take(12).map { it.artwork },
        )
    }

    /** Enqueues artwork URLs into Coil's cache ahead of their surface,
     * so the surface's first composition decodes from local cache
     * instead of paying the fetch + decode in its first frames. The
     * enqueue is asynchronous (Coil fetches on its own dispatchers);
     * nothing here touches the main thread beyond the call itself. */
    private fun warmArtwork(urls: List<String>) {
        val distinct = urls.filter { it.isNotBlank() }.distinct()
        if (distinct.isEmpty()) return
        runCatching {
            val loader = SingletonImageLoader.get(app)
            distinct.forEach { url ->
                loader.enqueue(ImageRequest.Builder(app).data(url).build())
            }
        }
    }

    /** Home first-screen covers (r22): the daily + brush rows and the
     * radio tiles of the 电台 tab — the three home surfaces whose
     * artwork previously decoded cold inside their first paint. */
    private fun warmHomeArtwork() {
        warmArtwork(
            homeDaily.take(8).map { it.artwork } + homeBrush.take(8).map { it.artwork } +
                kugouRadios.take(6).map { it.artwork },
        )
    }

    /**
     * Startup warm-up for the home and 我的 first screens (r22),
     * called from the shell's existing delayed prefetch point next to
     * [prefetchSearchLanding]. Everything kicked here is an existing
     * idempotent loader with its own in-flight guard, and all of the
     * work runs on viewModelScope / IO: refreshHome is the same call
     * the home tab makes on first composition (this just makes its
     * timing deterministic and lets its covers warm inside the job),
     * and loadKugouCloud is the once-per-session cloud-drive load
     * whose absence left the 我的 page's 云盘音乐 card sitting at
     * its initial 0 until the cloud page itself was first opened.
     * The 我的 page's other data (collected playlists, favorites,
     * account) already rides refreshKugou, which the search prefetch
     * kicks in the same delayed block.
     */
    fun prefetchHomeAndMine() {
        if (!cloudEnabled) return
        refreshHome()
        if (app.kugou.hasSession()) loadKugouCloud()
        prefetchRecommendedPlaylists()
        prefetchHomeCatalogFull()
        prefetchCollectedPlaylists()
        warmMineArtwork()
    }

    private val prefetchedPlaylistKeys = mutableSetOf<Long>()
    private var playlistPrefetchJob: Job? = null

    /**
     * Recommended-playlist prefetch (r25, extended to a FULL read in
     * r46 per the user's 「推荐歌单也读取完」): r25 pulled the first
     * six playlists' first pages; r46 walks EVERY recommended playlist
     * and pages each one to the end through [loadAllPages] — the same
     * [loadCloudSongs] loader, into the same [cloudContents] entry
     * [openCloudPlaylist] hands out — so opening any recommended
     * playlist, and paging inside it, hits warm data instead of the
     * network, and each loaded playlist's song covers join the Coil
     * warm-up.
     *
     * Discipline: strictly sequential (one playlist at a time, never a
     * burst), idempotent per playlist per process (a playlist counts
     * as done only once a pass settles it non-failed with songs), and
     * a no-op while a previous pass is still running. The r19
     * poisoned-cache guard is inherited, not bypassed: songs only ever
     * land in a content through loadCloudSongs' success path, a failed
     * / empty prefetch writes no songs, and openCloudPlaylist's
     * stale-content rule drops a failed prefetch entry (empty +
     * loaded + count > 0) and reloads fresh when the user opens it.
     */
    fun prefetchRecommendedPlaylists() {
        if (!cloudEnabled || playlistPrefetchJob?.isActive == true) return
        val targets = kugouRecommended
            .filter { it.gid.isNotBlank() || it.id > 0 }
        if (targets.isEmpty()) return
        playlistPrefetchJob = viewModelScope.launch {
            for (playlist in targets) {
                val key = contentKey(playlist)
                if (key in prefetchedPlaylistKeys) continue
                val content = cloudContents.getOrPut(key) { CloudPlaylistContent(playlist) }
                loadAllPages(content)
                if (!content.failed && content.songs.isNotEmpty()) {
                    prefetchedPlaylistKeys += key
                    warmArtwork(content.songs.take(12).map { it.artwork })
                }
            }
        }
    }

    /**
     * Pages [content] through the one loader every cloud detail page
     * reads until it settles: no more pages, a failure, or a page that
     * made no progress (same offset, same song count — a cancelled or
     * generation-stale load, or a server page that stops advancing).
     * Capped at 50 pages per pass so a misbehaving nextOffset cannot
     * spin forever. A failure stays a failure: nothing here marks the
     * content loaded, and the r19 guard inside [loadCloudSongs] keeps
     * an empty first page against a known count from settling as a
     * success. If the user opens the page mid-pass, the open reuses
     * this very content and its in-flight job — the loader's own
     * loading flag dedupes the two.
     */
    private suspend fun loadAllPages(content: CloudPlaylistContent) {
        var pages = 0
        while (pages++ < 50) {
            val offsetBefore = content.offset
            val countBefore = content.songs.size
            loadCloudSongs(content)
            content.job?.join() ?: break
            if (content.failed || !content.hasMore) break
            if (content.offset == offsetBefore && content.songs.size == countBefore) break
        }
    }

    private var homeCatalogPrefetchJob: Job? = null
    private val homeCatalogDone = mutableSetOf<String>()

    /**
     * Startup full read of the home 排行榜 / 电台 surfaces (r46, the
     * user's 「打开app就应该把推荐，排行，电台，歌单，全部读取完」).
     * The two 推荐 sections are already whole (everydayRecommend is a
     * single full response; the 刷歌 feed accumulates in refreshHome),
     * and 歌单 are covered by [prefetchRecommendedPlaylists] — what
     * was missing is the CONTENTS behind the rank and radio lists:
     * the lists themselves land with refreshKugou / refreshHome, but
     * every rank's songs and every radio's songs were fetched only
     * when its page was opened. This pass pages every rank to the end
     * and loads every radio's (single-shot) song list into the shared
     * catalog contents the pages now open from. Sequential, one
     * content at a time, behind a short delay so the shell's own
     * first-screen loads keep priority; a surface counts as done only
     * once settled non-failed with songs, so a later trigger resumes
     * whatever an earlier pass could not finish.
     */
    fun prefetchHomeCatalogFull() {
        if (!cloudEnabled || homeCatalogPrefetchJob?.isActive == true) return
        if (kugouRanks.isEmpty() && kugouRadios.isEmpty()) return
        homeCatalogPrefetchJob = viewModelScope.launch {
            delay(400)
            for (rank in kugouRanks) {
                val key = catalogKey("rank", rank.id)
                if (key in homeCatalogDone) continue
                val content = catalogContent(key) {
                    CloudPlaylistContent(CloudPlaylist(rank.id, rank.name, 0, rank.artwork), source = "rank")
                }
                loadAllPages(content)
                if (!content.failed && content.songs.isNotEmpty()) {
                    homeCatalogDone += key
                    warmArtwork(content.songs.take(12).map { it.artwork })
                }
            }
            for (radio in kugouRadios) {
                val numericId = radio.id.toLongOrNull() ?: continue
                val key = catalogKey("radio", numericId)
                if (key in homeCatalogDone) continue
                val content = catalogContent(key) {
                    CloudPlaylistContent(CloudPlaylist(numericId, radio.name, 0, radio.artwork), source = "radio")
                }
                loadAllPages(content)
                if (!content.failed && content.songs.isNotEmpty()) {
                    homeCatalogDone += key
                    warmArtwork(content.songs.take(8).map { it.artwork })
                }
            }
        }
    }

    private var collectedPrefetchJob: Job? = null
    private val collectedPrefetchDone = mutableSetOf<Long>()

    /**
     * Full read of the collected playlists (r46, the user's 「进入我的
     * 页面就应该把歌单内歌曲列表读取完」): every playlist in
     * [kugouCollectedPlaylists] is paged to the end through the SAME
     * chain its detail page uses — [loadAllPages] over the
     * [cloudContents] entry [openCloudPlaylist] hands out, so the
     * r23/r25 subscription-vs-gid routing and the r43 gid caliber
     * apply unchanged, and a tap on any collected row opens warm.
     * Triggered from [applyCollectedState] (the collected list's
     * single writer) and from the startup prefetch, so by the time
     * the user reaches 我的 the pass has run or is running; it never
     * gates the page itself. 「我的喜欢」 needs no pass here —
     * [loadKugouFavoriteSongs] already pages the server favorites
     * playlist in whole on every refreshKugou.
     */
    fun prefetchCollectedPlaylists() {
        if (!cloudEnabled || collectedPrefetchJob?.isActive == true) return
        val targets = kugouCollectedPlaylists.filter { it.gid.isNotBlank() || it.id > 0 }
        if (targets.isEmpty()) return
        collectedPrefetchJob = viewModelScope.launch {
            delay(400)
            for (playlist in targets) {
                val key = contentKey(playlist)
                if (key in collectedPrefetchDone) continue
                val content = cloudContents.getOrPut(key) { CloudPlaylistContent(playlist) }
                loadAllPages(content)
                if (!content.failed && content.songs.isNotEmpty()) {
                    collectedPrefetchDone += key
                    warmArtwork(content.songs.take(12).map { it.artwork })
                }
            }
        }
    }

    private var playbackPrefetchJob: Job? = null
    private val resolvedCatalogIds = mutableMapOf<String, Pair<Long, Long>>()

    /**
     * Playback-start preload (r46, the user's 「歌曲播放时，右上角的
     * 专辑和艺术家就应该加载好」 plus his strengthened preload rule):
     * when the current song changes, the destinations a listener is
     * most likely to tap next are read in the background — the current
     * song's album and artist pages (the player ⋯ sheet's two rows),
     * the next queue entries' covers and catalog pages, the next
     * song's lyrics (into the same LyricsRepository cache [loadLyrics]
     * reads), and the covers of the surrounding list context. Lists
     * and metadata ONLY: no stream URL is resolved and no audio byte
     * is fetched here — playback still resolves its stream at play
     * time under the r32 quality rules. The pass starts behind a
     * delay so the start-of-playback stream resolution wins the
     * network, runs strictly sequentially, and is cancelled wholesale
     * when the song changes again; every step is idempotent (shared
     * contents, the loader's loading flag, Coil's own cache), so a
     * replayed song costs nothing.
     */
    private fun onCurrentSongChanged(song: Song) {
        playbackPrefetchJob?.cancel()
        if (!cloudEnabled || !song.cloud) return
        playbackPrefetchJob = viewModelScope.launch {
            delay(900)
            if (current?.key != song.key) return@launch
            prefetchCatalogFor(song)
            val index = queue.indexOfFirst { it.key == song.key }
            val upcoming = if (index >= 0) queue.drop(index + 1) else emptyList()
            warmArtwork(upcoming.take(5).map { it.artwork })
            upcoming.firstOrNull()?.let { next ->
                runCatching { lyricRepository.resolveLyrics(next).collect { } }
            }
            for (next in upcoming.take(2)) {
                if (current?.key != song.key) return@launch
                if (next.cloud) prefetchCatalogFor(next)
            }
            cloudQueue?.songs?.let { tracks ->
                val at = tracks.indexOfFirst { it.key == song.key }
                if (at >= 0) warmArtwork(
                    tracks.subList((at - 3).coerceAtLeast(0), (at + 6).coerceAtMost(tracks.size))
                        .map { it.artwork })
            }
        }
    }

    /**
     * Loads one cloud song's album + artist first pages into the
     * shared catalog contents (see [onCurrentSongChanged]). A song
     * whose payload carried no catalog id is first resolved by name —
     * the same search channels and exact-match caliber as the tap-time
     * fallback in [openSongCatalog] — and the resolved ids are kept in
     * [resolvedCatalogIds] so the tap itself also skips the search
     * round trip. Failures are silent: the tap-time path still loads
     * (or resolves) on demand exactly as before.
     */
    private suspend fun prefetchCatalogFor(song: Song) {
        var albumId = song.albumId
        var artistId = song.artistId
        if (albumId <= 0 || artistId <= 0) {
            resolvedCatalogIds[song.key]?.let { (cachedAlbum, cachedArtist) ->
                if (albumId <= 0) albumId = cachedAlbum
                if (artistId <= 0) artistId = cachedArtist
            }
        }
        if (albumId <= 0 && song.album.isNotBlank()) {
            val albums = runCatching { app.kugou.searchAlbums(song.album, 0, 10).items }.getOrNull().orEmpty()
            val match = albums.firstOrNull { it.name.equals(song.album, ignoreCase = true) } ?: albums.firstOrNull()
            if (match != null && match.id > 0) albumId = match.id
        }
        if (artistId <= 0 && song.artist.isNotBlank()) {
            val artists = runCatching { app.kugou.searchArtists(song.artist, 0, 10).items }.getOrNull().orEmpty()
            val match = artists.firstOrNull { it.name.equals(song.artist, ignoreCase = true) } ?: artists.firstOrNull()
            if (match != null && match.id > 0) artistId = match.id
        }
        if (albumId > 0 || artistId > 0) resolvedCatalogIds[song.key] = albumId to artistId
        if (albumId > 0) {
            val content = catalogContent(catalogKey("album", albumId)) {
                CloudPlaylistContent(CloudPlaylist(albumId, song.album, 0, song.artwork), source = "album")
            }
            if (content.songs.isEmpty() && !content.loading) {
                loadCloudSongs(content)
                content.job?.join()
                if (content.songs.isNotEmpty()) warmArtwork(content.songs.take(8).map { it.artwork })
            }
        }
        if (artistId > 0) {
            val content = catalogContent(catalogKey("artist", artistId)) {
                CloudPlaylistContent(CloudPlaylist(artistId, song.artist, 0, song.artwork), source = "artist")
            }
            if (content.songs.isEmpty() && !content.loading) {
                loadCloudSongs(content)
                content.job?.join()
                if (content.songs.isNotEmpty()) warmArtwork(content.songs.take(8).map { it.artwork })
            }
        }
    }

    /**
     * Pages the server 「我喜欢」 playlist's songs in whole (r22) —
     * the favorites list is a card-count + page source, so a partial
     * first page would understate both; the loop follows the
     * playlistSongs paging caliber and caps at 1000 songs. Runs
     * inside refreshKugou's session block, on its IO context.
     */
    private suspend fun loadKugouFavoriteSongs() {
        val playlist = runCatching { app.kugou.favoritesPlaylist() }.getOrNull() ?: return
        val all = mutableListOf<Song>()
        var offset = 0
        while (all.size < 1000) {
            val page = runCatching { app.kugou.playlistSongs(playlist, offset, 100) }.getOrNull() ?: break
            if (page.items.isEmpty()) break
            all += page.items
            offset = page.nextOffset
            if (!page.hasMore) break
        }
        kugouFavoriteSongs = all
        knownSongs.putAll(all.associateBy { it.key })
    }

    /** Loads the Kugou cloud-drive songs once per session （我的云盘 page); [force] re-fetches (upload completion refresh). */
    fun loadKugouCloud(force: Boolean = false) {
        if (kugouCloudLoading || !app.kugou.hasSession()) return
        if (kugouCloudLoaded && !force) return
        kugouCloudLoading = true
        viewModelScope.launch {
            try {
                val all = mutableListOf<Song>()
                for (page in 1..5) {
                    val songs = runCatching { app.kugou.userCloudSongs(page) }.getOrNull() ?: break
                    if (songs.isEmpty()) break
                    all += songs
                    if (songs.size < 30) break
                }
                kugouCloudSongs = all
                kugouCloudLoaded = true
            } finally { kugouCloudLoading = false }
        }
    }

    // ------------------------------------------------- cloud upload (r19)

    /**
     * The cloud-drive upload queue (md3's CloudUploadProvider, folded
     * into the ViewModel so it outlives the cloud-drive page): strictly
     * serial processing — the local server admits one upload at a time —
     * with per-task byte progress and visible failures.
     */
    val cloudUploadTasks = mutableStateListOf<CloudUploadTask>()
    var cloudUploadMatchEnabled by mutableStateOf(app.kugou.cloudUploadMatchEnabled()); private set
    private var cloudUploadJob: Job? = null
    private var cloudUploadSuccessSinceIdle = 0

    val cloudUploadWaitingCount: Int get() = cloudUploadTasks.count { it.status == CloudUploadStatus.WAITING }
    val cloudUploadSuccessCount: Int get() = cloudUploadTasks.count { it.status == CloudUploadStatus.SUCCESS }
    val cloudUploadFailedCount: Int get() = cloudUploadTasks.count { it.status == CloudUploadStatus.FAILED }
    val cloudUploadCurrentTask: CloudUploadTask? get() = cloudUploadTasks.firstOrNull { it.status == CloudUploadStatus.UPLOADING }

    /** The match toggle applies live to tasks that have not started yet and persists (md3 semantics). */
    fun updateCloudUploadMatchEnabled(enabled: Boolean) {
        cloudUploadMatchEnabled = enabled
        app.kugou.setCloudUploadMatchEnabled(enabled)
    }

    /**
     * Enqueues upload items, deduped by uri (a failed task re-selected
     * resets to waiting in place). Returns how many were newly queued.
     */
    fun enqueueCloudUploads(items: List<CloudUploadItem>): Int {
        var added = 0
        for (item in items) {
            if (item.uri.isBlank()) continue
            val existing = cloudUploadTasks.firstOrNull { it.id == item.uri }
            if (existing != null) {
                if (existing.status == CloudUploadStatus.FAILED) {
                    existing.resetForRetry()
                    added++
                }
                continue
            }
            cloudUploadTasks += CloudUploadTask(item)
            added++
        }
        if (added > 0) kickCloudUploadQueue()
        return added
    }

    /** 「从音乐库选择」 entry: the scanned local library's songs. */
    fun enqueueLocalSongsForCloudUpload(songs: List<Song>): Int =
        enqueueCloudUploads(songs.filter { !it.cloud }.map { it.toCloudUploadItem() })

    /** 「上传文件夹」 scan: every readable audio file under the picked tree (no library filters). */
    suspend fun scanCloudUploadFolder(treeUri: android.net.Uri): List<Song> =
        MediaLibrary(app).scanTreeForUpload(treeUri)

    fun enqueueFolderSongsForCloudUpload(songs: List<Song>): Int =
        enqueueCloudUploads(songs.map { it.toCloudUploadItem() })

    private fun kickCloudUploadQueue() {
        if (cloudUploadJob?.isActive == true) return
        cloudUploadSuccessSinceIdle = 0
        cloudUploadJob = viewModelScope.launch { processCloudUploadQueue() }
    }

    private suspend fun processCloudUploadQueue() {
        try {
            while (true) {
                val task = cloudUploadTasks.firstOrNull { it.status == CloudUploadStatus.WAITING } ?: break
                processCloudUploadTask(task)
            }
        } finally {
            if (cloudUploadSuccessSinceIdle > 0) {
                cloudUploadSuccessSinceIdle = 0
                // md3: once the queue drains with new successes, the
                // cloud list refreshes (debounced) so uploads show up.
                delay(2000)
                loadKugouCloud(force = true)
            }
        }
    }

    private suspend fun processCloudUploadTask(task: CloudUploadTask) {
        task.status = CloudUploadStatus.UPLOADING
        val bytes = readCloudUploadBytes(task.uri)
        if (task.status != CloudUploadStatus.UPLOADING) return // reset while reading
        if (bytes == null || bytes.isEmpty()) {
            failCloudUpload(task, tr("cloud_upload_read_failed", "读取文件失败"))
            return
        }
        task.total = bytes.size.toLong()
        task.uploaded = 0L
        if (!app.kugou.hasSession()) {
            failCloudUpload(task, tr("cloud_upload_not_logged_in", "未登录"))
            return
        }
        val outcome = withContext(Dispatchers.IO) {
            app.kugou.uploadCloudSongBlocking(
                bytes = bytes,
                extendname = task.ext,
                name = task.title,
                authorName = task.artist,
                timelenMs = task.durationMs,
                match = cloudUploadMatchEnabled,
                onProgress = { uploaded, total ->
                    task.uploaded = uploaded
                    if (total > 0) task.total = total
                    task.matching = false
                },
                onStage = { stage ->
                    when (stage) {
                        "matching" -> task.matching = true
                        "instant" -> task.instant = true
                    }
                },
            )
        }
        when {
            outcome.ok -> {
                task.status = CloudUploadStatus.SUCCESS
                task.uploaded = bytes.size.toLong()
                task.matching = false
                task.matched = outcome.matched
                cloudUploadSuccessSinceIdle++
            }
            outcome.busy && task.busyAttempts < 3 -> {
                // The server admits one upload at a time; wait and retry
                // in place instead of failing (md3's upload_busy rule).
                task.busyAttempts++
                task.status = CloudUploadStatus.WAITING
                task.matching = false
                delay(1000)
            }
            outcome.busy -> failCloudUpload(task, tr("cloud_upload_busy", "服务器上传通道忙"))
            else -> failCloudUpload(task, outcome.message.ifBlank { tr("cloud_upload_failed", "上传失败") })
        }
    }

    private fun failCloudUpload(task: CloudUploadTask, message: String) {
        task.status = CloudUploadStatus.FAILED
        task.matching = false
        task.error = message
    }

    /** Reads one queued file's bytes (content:// / file:// / plain path); 30s cap, like md3. */
    private suspend fun readCloudUploadBytes(uriString: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            withTimeoutOrNull(30_000) {
                when {
                    uriString.startsWith("/") -> java.io.File(uriString).readBytes()
                    else -> app.contentResolver.openInputStream(android.net.Uri.parse(uriString))?.use { it.readBytes() }
                }
            }
        }.getOrNull()
    }

    fun retryCloudUpload(task: CloudUploadTask) {
        if (task.status != CloudUploadStatus.FAILED) return
        task.resetForRetry()
        kickCloudUploadQueue()
    }

    fun retryFailedCloudUploads() {
        var any = false
        cloudUploadTasks.forEach {
            if (it.status == CloudUploadStatus.FAILED) {
                it.resetForRetry()
                any = true
            }
        }
        if (any) kickCloudUploadQueue()
    }

    /** Drops tasks that have not started; an in-flight upload cannot be interrupted (md3 parity). */
    fun cancelWaitingCloudUploads() {
        cloudUploadTasks.removeAll { it.status == CloudUploadStatus.WAITING }
    }

    fun clearFinishedCloudUploads() {
        cloudUploadTasks.removeAll { it.status == CloudUploadStatus.SUCCESS || it.status == CloudUploadStatus.FAILED }
    }

    /** Daily recommendations shown on the home 推荐 tab. */
    var homeDaily by mutableStateOf<List<Song>>(emptyList()); private set
    /**
     * The home 刷歌推荐 feed (r20, /home/discover). One accumulator for
     * the section and its full page: [brushConsumed] is the upstream's
     * only cursor (today's consumed count), advanced by every fetched
     * batch's raw size; batches append deduped by song key. In-memory
     * only — md3 persists its discover progress across restarts, this
     * feed simply starts fresh each process.
     */
    var homeBrush by mutableStateOf<List<Song>>(emptyList()); private set
    private var brushConsumed = 0
    var kugouRadios by mutableStateOf<List<KugouRadio>>(emptyList()); private set
    private var homeJob: Job? = null

    /** Home tab data: daily recommendations, the 刷歌 feed and radios. */
    fun refreshHome() {
        if (!cloudEnabled || homeJob?.isActive == true) return
        homeJob = viewModelScope.launch {
            val daily = async { runCatching { app.kugou.everydayRecommend() }.getOrNull() }
            val brush = async {
                if (homeBrush.size >= 120) null
                else runCatching { app.kugou.homeDiscover(brushConsumed, 30) }.getOrNull()
            }
            val radios = async { runCatching { app.kugou.fmRecommend() }.getOrNull() }
            // r31: an empty result never overwrites data already on
            // screen. everydayRecommend parses leniently — an error- or
            // empty-shaped payload comes back as an empty list, not a
            // failure — and this refresh re-runs every time the home tab
            // recomposes (e.g. 我的 → 首页）, so the second fetch wiped
            // 每日推荐 while the append-only 刷歌 feed below survived.
            // Same guard as r19's "empty first page is not a success"
            // rule for playlist loads; radios share the pattern.
            daily.await()?.takeIf { it.isNotEmpty() }?.let { homeDaily = it }
            brush.await()?.let { batch ->
                if (batch.isNotEmpty()) {
                    brushConsumed += batch.size
                    homeBrush = (homeBrush + batch).distinctBy { it.key }
                }
            }
            radios.await()?.takeIf { it.isNotEmpty() }?.let { kugouRadios = it }
            warmHomeArtwork()
            prefetchHomeCatalogFull()
        }
    }

    /** The 每日推荐 full page: the daily list on the shared collection skeleton. */
    fun openHomeDaily() {
        if (homeDaily.isEmpty()) return
        pushCollection(MusicCollection("cloud:daily", tr("daily_recommend", "每日推荐"), "", homeDaily, homeDaily.firstOrNull()?.artwork.orEmpty()), null)
    }

    /** The 刷歌推荐 full page: everything the feed has accumulated so far. */
    fun openHomeBrush() {
        if (homeBrush.isEmpty()) return
        pushCollection(MusicCollection("cloud:brush", tr("brush_recommend", "刷歌推荐"), "", homeBrush, homeBrush.firstOrNull()?.artwork.orEmpty()), null)
    }

    private fun catalogKey(source: String, id: Long) = "$source:$id"

    /**
     * The shared content behind a rank / radio / album / artist page
     * (r46). Until now every open built a fresh content, so the page
     * always started cold and no background pass could warm it; now
     * the open functions and the r46 preload passes meet on one cached
     * instance per page. A cached entry that settled failed with
     * nothing to show is poison, not a warm start (the r19 rule): it
     * is dropped so the caller recreates and reloads instead of
     * re-serving the failure. The cache is capped, evicting the oldest
     * entry that is neither on screen, nor the playback queue, nor
     * mid-load.
     */
    private fun catalogContent(key: String, create: () -> CloudPlaylistContent): CloudPlaylistContent {
        catalogContents[key]?.let { cached ->
            if (!(cached.failed && cached.songs.isEmpty())) return cached
            catalogContents.remove(key)
        }
        val content = create()
        catalogContents[key] = content
        while (catalogContents.size > 24) {
            val old = catalogContents.entries.firstOrNull {
                it.value !== content && it.value !== cloudCollection && it.value !== cloudQueue && !it.value.loading
            } ?: break
            catalogContents.remove(old.key)
        }
        return content
    }

    /** Resumes a shared catalog content on open, the way
     * [openCloudPlaylist] resumes a playlist content: a settled one is
     * left alone; an empty, non-failed one (never loaded, or its load
     * was cancelled when its page closed) continues through the same
     * loader. */
    private fun resumeCatalogLoad(content: CloudPlaylistContent) {
        if (content.songs.isEmpty() && !content.failed) loadCloudSongs(content)
    }

    /** Opens a Kugou radio as a cloud collection filled via /fm/songs. */
    fun openRadio(radio: KugouRadio) {
        if (!cloudEnabled) return
        val numericId = radio.id.toLongOrNull() ?: return
        val content = catalogContent(catalogKey("radio", numericId)) {
            CloudPlaylistContent(CloudPlaylist(numericId, radio.name, 0, radio.artwork), source = "radio")
        }
        pushCollection(MusicCollection("kugou:radio:$numericId", radio.name, "酷狗电台", content.songs, radio.artwork), content)
        resumeCatalogLoad(content)
    }

    /**
     * Opens a Kugou chart as a paged cloud collection. The page is pushed
     * immediately (with loading/failed states) and filled by loadCloudSongs
     * via rank/audio — the old fetch-first version silently did nothing
     * whenever the fetch came back empty or failed.
     */
    fun openKugouRank(rank: KugouRank) {
        if (!cloudEnabled) return
        val content = catalogContent(catalogKey("rank", rank.id)) {
            CloudPlaylistContent(CloudPlaylist(rank.id, rank.name, 0, rank.artwork), source = "rank")
        }
        pushCollection(MusicCollection("kugou:rank:${rank.id}", rank.name, "酷狗音乐", content.songs, rank.artwork), content)
        resumeCatalogLoad(content)
    }

    /** Opens a Kugou artist's song list as a paged cloud collection (artist/audios). */
    fun openKugouArtist(artistId: Long, name: String, artwork: String) {
        if (!cloudEnabled || artistId <= 0L) return
        val content = catalogContent(catalogKey("artist", artistId)) {
            CloudPlaylistContent(CloudPlaylist(artistId, name, 0, artwork), source = "artist")
        }
        pushCollection(MusicCollection("kugou:artist:$artistId", name, "酷狗音乐", content.songs, artwork), content)
        resumeCatalogLoad(content)
    }

    /** Opens a Kugou album's song list as a paged cloud collection (album/songs, r20). */
    fun openKugouAlbum(albumId: Long, name: String, artwork: String) {
        if (!cloudEnabled || albumId <= 0L) return
        val content = catalogContent(catalogKey("album", albumId)) {
            CloudPlaylistContent(CloudPlaylist(albumId, name, 0, artwork), source = "album")
        }
        pushCollection(MusicCollection("kugou:album:$albumId", name, "酷狗音乐", content.songs, artwork), content)
        resumeCatalogLoad(content)
    }

    fun logoutKugou() {
        kugouGeneration++; kugouJob?.cancel(); kugouLoading = false
        app.kugou.clearSession()
        app.kugou.clearCollectedStore()
        kugouAccount = null; kugouMessage = ""; kugouVip = null
        kugouCollectedPlaylists = emptyList()
        kugouDislikedHashes = emptySet(); dislikeLoaded = false
        kugouCloudSongs = emptyList(); kugouCloudLoaded = false
        controller?.let { player ->
            if (player.currentMediaItem?.mediaId?.startsWith("cloud:kugou:") == true) player.pause()
            for (index in player.mediaItemCount - 1 downTo 0) {
                if (player.getMediaItemAt(index).mediaId.startsWith("cloud:kugou:")) player.removeMediaItem(index)
            }
        }
    }

    /** Silent daily concept-edition check-in; see [KugouApi.autoCheckInIfNeeded]. */
    fun runKugouAutoCheckIn() {
        if (!cloudEnabled) return
        viewModelScope.launch {
            runCatching { app.kugou.autoCheckInIfNeeded(settings.value.kugouAutoCheckIn) }
            kugouCheckInStatus = app.kugou.lastCheckInStatus()
            if (app.kugou.hasSession()) kugouAccount = app.kugou.savedAccount()
        }
    }

    /** Called by the Kugou QR login dialog after a successful scan. */
    fun onKugouLoginSuccess(account: CloudAccount) {
        kugouAccount = account
        kugouMessage = tr("login_success", "登录成功")
        refreshKugou()
        runKugouAutoCheckIn()
    }





    /** Pure local mode: stop every cloud job, drop cloud queue entries and forget in-memory cloud state. */
    private fun shutdownCloud() {
        cloudGeneration++
        cloudJob?.cancel()
        kugouGeneration++; kugouJob?.cancel(); kugouLoading = false
        queries.value.takeIf { it.cloud }?.let { searchCloud = false; submitSearch() }
        controller?.let { player ->
            val keep = (0 until player.mediaItemCount).filter { !songFor(player.getMediaItemAt(it)).cloud }
            if (keep.size != player.mediaItemCount) {
                if (current?.cloud == true) player.stop()
                for (index in (0 until player.mediaItemCount).reversed()) if (index !in keep) player.removeMediaItem(index)
            }
        }
        resetCloudPaging()
        kugouRecommended = emptyList(); kugouRanks = emptyList(); cloudBusy = false
        app.kugou.clearCollectedStore()
        kugouCollectedPlaylists = emptyList()
        kugouDislikedHashes = emptySet(); dislikeLoaded = false
        kugouCloudSongs = emptyList(); kugouCloudLoaded = false
    }
    private var controller: MediaController? = null
    private val knownSongs = mutableMapOf<String, Song>()
    private val artistArtworkCache = mutableStateMapOf<Long, String>()
    private val songArtistCache = mutableMapOf<String, List<SongArtist>>()
    private val prefetchedArtists = mutableSetOf<Long>()
    private var lastCurrentKey: String? = null
    private val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            current = player.currentMediaItem?.let(::songFor)
            if (current?.key != lastCurrentKey) {
                lastCurrentKey = current?.key
                qualityJob?.cancel()
                qualitySongKey = null
                qualityLoading = false
                qualityError = false
                availableQualities = emptyList()
                qualityDetails = emptyList()
                streamInfo = current?.let(com.sonara.app.playback.PlaybackStreams::forSong)
                // r46: a new current song is the playback-start
                // preload trigger (album / artist pages, next-song
                // covers and lyrics — lists and metadata only).
                current?.let { onCurrentSongChanged(it) }
            }
            queue = (0 until player.mediaItemCount).map { songFor(player.getMediaItemAt(it)) }
            queueIndex = player.currentMediaItemIndex
            playbackMode = when {
                player.repeatMode == Player.REPEAT_MODE_ONE -> 2
                player.shuffleModeEnabled -> 1
                else -> 0
            }
            duration = player.duration.takeIf { it > 0 } ?: current?.duration ?: 0
            position = player.currentPosition.coerceAtLeast(0)
            audioFormat = player.currentTracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && it.isSelected }
                ?.let { group -> (0 until group.length).firstOrNull(group::isTrackSelected)?.let(group::getTrackFormat) }
            loadLyrics(current)
            if (current?.cloud == false) localAudioDetails = (localAudioBase ?: com.sonara.app.playback.AudioDetails()).withFormat(audioFormat)
            playing = player.isPlaying
            playbackRequested = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            buffering = player.playbackState == Player.STATE_BUFFERING
            playbackSpeed = player.playbackParameters.speed
            cloudQueue?.takeIf { !it.failed && player.currentMediaItemIndex >= player.mediaItemCount - 5 }
                ?.let { loadCloudSongs(it) }
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            knownSongs[mediaItem?.mediaId]?.let(history::record)
        }
        override fun onPlayerError(e: PlaybackException) {
            error = tr("playback_error", "播放失败，请检查文件、网络或歌曲播放权限")
        }
    }
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refreshLibrary(debounce = true) }
    }
    init {
        app.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer)
        future.addListener({
            runCatching { future.get() }.onSuccess { controller = it; it.addListener(listener); listener.onEvents(it, Player.Events(androidx.media3.common.FlagSet.Builder().build())) }
                .onFailure { error = tr("player_connect_error", "无法连接播放服务") }
        }, ContextCompat.getMainExecutor(app))
        viewModelScope.launch {
            while (isActive) {
                controller?.let { player ->
                    streamInfo = current?.let(com.sonara.app.playback.PlaybackStreams::forSong)
                    position = player.currentPosition.coerceAtLeast(0)
                    duration = player.duration.takeIf { it > 0 } ?: current?.duration ?: 0
                    sleepRemaining = (playbackPreferences.sleepDeadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                }
                delay(100)
            }
        }
        refreshLibrary()
        refreshKugou()
        runKugouAutoCheckIn()
        refreshDownloadedSongs()
        downloadsPreferences.registerOnSharedPreferenceChangeListener(downloadsListener)
        viewModelScope.launch {
            @OptIn(FlowPreview::class)
            queries.debounce(300).collectLatest { request ->
                searchJob?.cancel()
                searching = request.query.isNotBlank()
                try {
                    if (request.query.isBlank()) { searchHits = emptyList(); searchResults = emptyList(); searchHasMore = false }
                    else {
                        val page = if (request.cloud) cloudSearch(request.query, request.category, 0) else localSearch(request)
                        ensureActive()
                        if (request != queries.value) return@collectLatest
                        searchHits = page.items; searchHasMore = page.hasMore; cloudSearchOffset = page.nextOffset
                        searchResults = page.items.filter { it.kind == SearchCategory.SONG || it.kind == SearchCategory.LYRICS }.mapNotNull { it.song }
                        knownSongs.putAll(searchResults.associateBy { it.key })
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = tr("cloud_search_failed", "云端搜索失败，请重试") }
                finally { if (queries.value == request) searching = false }
            }
        }
    }
    fun dismissError() { error = null }
    fun localSong(uri: String): Song = songs.firstOrNull { it.uri == uri }
        ?: queue.firstOrNull { !it.cloud && it.uri == uri }
        ?: current?.takeIf { !it.cloud && it.uri == uri }
        ?: Song(0, "", "", "", uri = uri)

    fun localTagsSaved(song: Song, tags: com.sonara.app.tags.AudioTagDocument) {
        val freshVersion = System.currentTimeMillis()
        val updatedArtwork = if (!song.cloud) {
            LocalAudioArtwork.bumpVersion(song.artwork, song.uri, freshVersion)
        } else {
            song.artwork
        }
        val updated = song.copy(title = tags[com.sonara.app.tags.AudioTagField.TITLE],
            artist = tags[com.sonara.app.tags.AudioTagField.ARTIST], album = tags[com.sonara.app.tags.AudioTagField.ALBUM],
            composer = tags[com.sonara.app.tags.AudioTagField.COMPOSER], albumArtist = tags[com.sonara.app.tags.AudioTagField.ALBUM_ARTIST],
            year = tags[com.sonara.app.tags.AudioTagField.YEAR].take(4).toIntOrNull() ?: 0,
            track = tags[com.sonara.app.tags.AudioTagField.TRACK].toIntOrNull() ?: 0,
            artwork = updatedArtwork,
            modified = freshVersion / 1000L,
            artists = emptyList())
        knownSongs[song.key] = updated
        songs = songs.map { if (it.key == song.key) updated else it }
        queue = queue.map { if (it.key == song.key) updated else it }
        searchResults = searchResults.map { if (it.key == song.key) updated else it }
        songArtistCache.remove(song.key)
        lyricRepository.invalidate(song.key)
        if (current?.key == song.key) { current = updated; lyricKey = null; loadLyrics(updated) }
        controller?.let { player ->
            val playingNow = player.isPlaying
            val positionNow = player.currentPosition.coerceAtLeast(0)
            val currentWasEdited = player.currentMediaItem?.mediaId == song.key
            val currentIndex = player.currentMediaItemIndex
            // Tag sizes can change the byte offsets of the current audio stream. Reopen it
            // after writing, retaining its position and playback intent.
            if (currentWasEdited) player.stop()
            for (index in 0 until player.mediaItemCount) if (player.getMediaItemAt(index).mediaId == song.key) {
                player.replaceMediaItem(index, mediaItem(updated))
            }
            if (currentWasEdited) {
                player.prepare()
                player.seekTo(currentIndex, positionNow)
                if (playingNow) player.play()
            }
        }
        updateSortedSongs()
        refreshLibrary()
    }
    fun updateSettings(transform: (Appearance) -> Appearance) {
        val before = settings.value
        settings.update(transform)
        val after = settings.value
        if (!before.cloudDisabled && after.cloudDisabled) shutdownCloud()
        else if (before.cloudDisabled && !after.cloudDisabled) { refreshKugou(); runKugouAutoCheckIn() }
        if (before.whitelist != after.whitelist || before.blacklist != after.blacklist || before.filenameBlockRules != after.filenameBlockRules ||
            before.durationFilter != after.durationFilter || before.minimumSeconds != after.minimumSeconds) refreshLibrary(debounce = true)
    }
    fun refreshLibrary(debounce: Boolean = false, onComplete: ((Int) -> Unit)? = null) {
        hasPermission = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            if (debounce) delay(300)
            scanning = true
            try {
                val blockedUris = withContext(Dispatchers.IO) { blockedSongsStore.blockedUris() }
                val scanned = if (hasPermission) MediaLibrary(app).scan(settings.value, blockedUris) else emptyList()
                val manual = withContext(Dispatchers.IO) { ManualImportStore(app).load() }
                manualImportCount = manual.size
                val merged = mergeSongLists(scanned, manual).filterNot { it.uri in blockedUris }
                songs = merged
                updateSortedSongs()
                if (error == tr("scan_error", "读取音乐失败，请重新扫描")) error = null
                knownSongs.putAll(merged.associateBy { it.key })
                onComplete?.invoke(merged.size)
            } catch (e: CancellationException) { throw e }
            catch (_: SecurityException) {
                hasPermission = false
                val blockedUris = withContext(Dispatchers.IO) { blockedSongsStore.blockedUris() }
                val manual = withContext(Dispatchers.IO) { ManualImportStore(app).load() }.filterNot { it.uri in blockedUris }
                manualImportCount = manual.size
                songs = manual
                updateSortedSongs()
                knownSongs.putAll(manual.associateBy { it.key })
                onComplete?.invoke(manual.size)
            }
            catch (e: Exception) { android.util.Log.e("AuraMediaLibrary", "MediaStore scan failed", e); error = tr("scan_error", "读取音乐失败，请重新扫描") }
            finally { scanning = false }
        }
    }

    fun importManualSongs(drafts: List<ManualAudioDraft>, onComplete: (Int) -> Unit = {}) {
        if (drafts.isEmpty()) {
            onComplete(0)
            return
        }
        viewModelScope.launch {
            val (addedCount, manualSongs, blockedUris) = withContext(Dispatchers.IO) {
                val store = ManualImportStore(app)
                val count = store.addAll(drafts)
                Triple(count, store.load(), blockedSongsStore.blockedUris())
            }
            manualImportCount = manualSongs.size
            val merged = mergeSongLists(songs, manualSongs).filterNot { it.uri in blockedUris }
            songs = merged
            updateSortedSongs()
            knownSongs.putAll(merged.associateBy { it.key })
            onComplete(addedCount)
        }
    }

    fun scanFolder(treeUri: android.net.Uri, onComplete: (Int) -> Unit = {}) {
        hasPermission = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            scanning = true
            try {
                val blockedUris = withContext(Dispatchers.IO) { blockedSongsStore.blockedUris() }
                val result = MediaLibrary(app).scanTree(treeUri, settings.value, blockedUris)
                val manual = withContext(Dispatchers.IO) { ManualImportStore(app).load() }
                manualImportCount = manual.size
                val folderUris = result.folderSongs.mapTo(hashSetOf()) { it.uri }
                val retained = songs.filterNot { existing ->
                    if (existing.cloud || existing.uri in folderUris || existing.uri in blockedUris) return@filterNot true
                    if (result.volume.isNotBlank() && result.relativePrefix.isNotBlank()) {
                        val sameVolume = existing.volume.equals(result.volume, ignoreCase = true)
                        val normPath = LibraryFilter.normalize(existing.relativePath)
                        sameVolume && normPath.startsWith(result.relativePrefix, ignoreCase = true)
                    } else if (result.volume.isNotBlank() && result.relativePrefix.isEmpty()) {
                        existing.volume.equals(result.volume, ignoreCase = true)
                    } else {
                        false
                    }
                }
                val merged = mergeSongLists(retained + result.folderSongs, manual).filterNot { it.uri in blockedUris }
                songs = merged
                updateSortedSongs()
                if (error == tr("scan_error", "读取音乐失败，请重新扫描")) error = null
                knownSongs.putAll(merged.associateBy { it.key })
                onComplete(result.folderSongs.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("AuraMediaLibrary", "Partial folder scan failed", e)
                error = tr("scan_error", "读取音乐失败，请重新扫描")
            } finally {
                scanning = false
            }
        }
    }

    fun blockSong(song: Song) {
        blockSongs(listOf(song))
    }

    fun blockSongs(tracks: List<Song>) {
        val targets = tracks.filter { !it.cloud && it.uri.isNotBlank() }.distinctBy { it.uri }
        if (targets.isEmpty()) return
        val targetUris = targets.mapTo(hashSetOf()) { it.uri }
        val targetKeys = targets.mapTo(hashSetOf()) { it.key }
        songs = songs.filterNot { it.uri in targetUris }
        updateSortedSongs()
        searchResults = searchResults.filterNot { !it.cloud && it.uri in targetUris }
        searchHits = searchHits.filterNot { !it.cloud && it.song?.uri in targetUris }
        controller?.let { player ->
            if (player.currentMediaItem?.mediaId in targetKeys) player.pause()
            for (index in player.mediaItemCount - 1 downTo 0) {
                if (player.getMediaItemAt(index).mediaId in targetKeys) player.removeMediaItem(index)
            }
        }
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                var latest: List<BlockedSong>? = null
                for (song in targets) {
                    val fileName = blockedSongsStore.resolveFileName(song)
                    latest = blockedSongsStore.add(song, fileName)
                }
                latest
            }
            if (updated != null) blockedSongs = updated
        }
    }

    fun unblockSong(uri: String) {
        if (uri.isBlank()) return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                blockedSongsStore.remove(uri)
            }
            blockedSongs = updated
            refreshLibrary(debounce = false)
        }
    }

    fun resolveBlockedSongFileName(uri: String) {
        if (uri.isBlank()) return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                val resolved = blockedSongsStore.resolveFileNameFromUri(uri)
                if (resolved.isNotBlank()) blockedSongsStore.updateFileName(uri, resolved) else null
            }
            if (updated != null) blockedSongs = updated
        }
    }

    private fun mergeSongLists(primary: List<Song>, secondary: List<Song>): List<Song> {
        val byUri = linkedMapOf<String, Song>()
        for (song in primary) byUri[song.uri] = song
        for (song in secondary) byUri.putIfAbsent(song.uri, song)
        val collator = java.text.Collator.getInstance()
        return byUri.values.sortedWith { first, second -> collator.compare(first.title, second.title) }
    }
    fun play(queue: List<Song>, start: Int = 0, shuffle: Boolean = false, sourceId: Long = 0L) {
        if (queue.isEmpty()) return
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        cloudQueue = null
        knownSongs.putAll(queue.associateBy { it.key })
        val items = queue.map { mediaItem(it, sourceId) }
        val startIndex = if (shuffle) items.indices.random() else start.coerceIn(0, items.lastIndex)
        if (shuffle) {
            player.repeatMode = Player.REPEAT_MODE_ALL
            player.shuffleModeEnabled = true
            playbackMode = 1
        } else {
            playbackMode = when {
                player.repeatMode == Player.REPEAT_MODE_ONE -> 2
                player.shuffleModeEnabled -> 1
                else -> 0
            }
        }
        player.setMediaItems(items, startIndex, 0)
        player.prepare()
        player.play()
    }
    private fun mediaItem(song: Song): MediaItem = mediaItem(song, 0L, false, null)
    private fun mediaItem(
        song: Song,
        sourceId: Long = 0L,
        manualQuality: Boolean = false,
        qualityOverride: com.sonara.app.playback.StreamQuality? = null,
    ): MediaItem {
        val targetQuality = qualityOverride ?: cloudQuality
        val uri = if (song.cloud) {
            val base = android.net.Uri.parse(song.uri)
            base.buildUpon().clearQuery().apply {
                for (name in base.queryParameterNames) {
                    if (name != "quality" && name != "manual") {
                        base.getQueryParameters(name).forEach { value -> appendQueryParameter(name, value) }
                    }
                }
                appendQueryParameter("quality", targetQuality.level)
                if (manualQuality) appendQueryParameter("manual", "1")
            }.build().toString()
        } else song.uri
        // r44: every Song entering the player passes through here; wash a
        // cloud title through stripArtistPrefix before it lands in the
        // MediaMetadata (and from there in the persisted queue), so no
        // construction path can reintroduce the merged "歌手 - 歌名" form.
        val displayTitle = if (song.cloud) stripArtistPrefix(song.title, song.artist) else song.title
        return MediaItem.Builder().setMediaId(song.key).setUri(uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(displayTitle).setArtist(song.artist).setAlbumTitle(song.album)
            .setExtras(android.os.Bundle().apply {
                putLong("albumId", song.albumId); putLong("artistId", song.artistId)
                putLong("sourceId", if (sourceId > 0L) sourceId else song.albumId)
                putString("artists", encodeSongArtists(song.artists))
            })
            .setDurationMs(song.duration).setArtworkUri(song.artwork.takeIf { it.isNotBlank() }?.let(android.net.Uri::parse)).build()).build()
    }

    /** Retro home suggestions queue immediately after the current song. */
    fun playNext(tracks: List<Song>) {
        if (tracks.isEmpty()) return
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        knownSongs.putAll(tracks.associateBy { it.key })
        if (player.mediaItemCount == 0) { play(tracks); return }
        val next = (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
        player.addMediaItems(next, tracks.map(::mediaItem))
        if (!player.isPlaying) {
            player.seekToDefaultPosition(next)
            player.prepare()
            player.play()
        }
    }
    private fun songFor(item: MediaItem): Song = knownSongs.getOrPut(item.mediaId) {
        val md = item.mediaMetadata
        val cloud = item.mediaId.startsWith("cloud:")
        val isKugou = item.mediaId.startsWith("cloud:kugou:")
        val itemUri = item.localConfiguration?.uri
        val cleanUri = when {
            !cloud -> item.mediaId.removePrefix("local:")
            itemUri != null && itemUri.scheme == "aura" -> itemUri.buildUpon().clearQuery().build().toString()
            isKugou -> "aura://kugou/${item.mediaId.removePrefix("cloud:kugou:")}"
            else -> item.mediaId
        }
        val numericId = item.mediaId.removePrefix("cloud:kugou:").removePrefix("cloud:").toLongOrNull()
            ?: item.mediaId.hashCode().toLong()
        // r44: this fallback is the derivation every restored or foreign
        // MediaItem reaches the player page / queue UI through (current is
        // songFor-derived, and so is the queue list). Items whose metadata
        // was persisted before the parse-side title clean (r40) carry the
        // merged "歌手 - 歌名" title; wash cloud items through the same
        // stripArtistPrefix as parseSongs so a restored queue shows the
        // clean title even if the metadata itself is stale stock.
        val itemArtist = md.artist?.toString().orEmpty()
        val itemTitle = if (cloud) stripArtistPrefix(md.title?.toString().orEmpty(), itemArtist)
            else md.title?.toString().orEmpty()
        Song(numericId,
            itemTitle, itemArtist, md.albumTitle?.toString().orEmpty(),
            albumId = md.extras?.getLong("albumId") ?: 0L, artistId = md.extras?.getLong("artistId") ?: 0L,
            duration = item.mediaMetadata.durationMs ?: 0,
            uri = cleanUri,
            artwork = md.artworkUri?.toString().orEmpty(), cloud = cloud,
            artists = decodeSongArtists(md.extras?.getString("artists")),
            provider = if (isKugou) PROVIDER_KUGOU else "",
            sourceId = if (isKugou) item.mediaId.removePrefix("cloud:kugou:") else "")
    }
    private fun loadLyrics(song: Song?) {
        if (lyricKey == song?.key) return
        audioJob?.cancel(); localAudioBase = null; localAudioDetails = null
        if (song != null && !song.cloud) audioJob = viewModelScope.launch {
            val detail = withContext(Dispatchers.IO) { com.sonara.app.playback.AudioDetails.inspect(app, song) }
            if (current?.key == song.key) { localAudioBase = detail; localAudioDetails = detail.withFormat(audioFormat) }
        }
        lyricKey = song?.key; lyricJob?.cancel(); lyrics = emptyList(); lyricsLoading = song != null
        if (song == null) return
        lyricJob = viewModelScope.launch {
            try {
                lyricRepository.resolveLyrics(song).collect { resolved ->
                    lyrics = resolved.displayLines
                    if (lyrics.isNotEmpty()) lyricsLoading = false
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { android.util.Log.w("AuraLyrics", "Lyrics lookup failed", e) }
            finally { if (lyricKey == song.key) lyricsLoading = false }
        }
    }
    fun lyricsOptions(translation: Boolean, pronunciation: Boolean) {
        showTranslation = translation; showPronunciation = pronunciation
        playbackPreferences.translation = translation; playbackPreferences.pronunciation = pronunciation
    }
    fun seekTo(value: Long) { controller?.seekTo(value.coerceIn(0L, duration.coerceAtLeast(0))); position = value.coerceIn(0L, duration.coerceAtLeast(0)) }
    fun queueTo(index: Int) { controller?.let { if (index in 0 until it.mediaItemCount) { it.seekToDefaultPosition(index); it.play() } } }
    fun removeQueue(index: Int) { controller?.let { if (index in 0 until it.mediaItemCount) it.removeMediaItem(index) } }
    fun moveQueue(from: Int, to: Int) { controller?.let {
        if (from in 0 until it.mediaItemCount && to in 0 until it.mediaItemCount && from != to) it.moveMediaItem(from, to)
    } }
    fun cyclePlaybackMode() {
        val player = controller ?: return
        when (playbackMode) {
            0 -> { player.repeatMode = Player.REPEAT_MODE_ALL; player.shuffleModeEnabled = true }
            1 -> { player.shuffleModeEnabled = false; player.repeatMode = Player.REPEAT_MODE_ONE }
            else -> setListRepeat(player)
        }
    }

    private fun setListRepeat(player: Player) {
        player.shuffleModeEnabled = false
        player.repeatMode = Player.REPEAT_MODE_ALL
    }
    fun refreshQualities() {
        val song = current?.takeIf { it.cloud } ?: return
        qualityJob?.cancel()
        val sameSong = qualitySongKey == song.key
        qualityJob = viewModelScope.launch {
            qualityLoading = true; qualityError = false
            if (!sameSong) {
                availableQualities = emptyList()
                qualityDetails = emptyList()
                qualityLocked = emptySet()
            }
            qualitySongKey = song.key
            val streamFallback = streamInfo?.let { stream ->
                com.sonara.app.playback.StreamQuality.entries.firstOrNull { it.level == stream.level }?.let {
                    listOf(com.sonara.app.playback.CloudQuality(it, com.sonara.app.playback.AudioDetails(
                        codec = stream.codec, sampleRate = stream.sampleRate, bits = stream.bits, bitrate = stream.bitrate)))
                }
            }.orEmpty()
            // Only offer the qualities this song actually has, read from
            // /privilege/lite's per-song quality_vip entry (hash family,
            // special tiers, and which of them this account may obtain) —
            // see KugouApi.songQualityAccess. When the lookup fails, fall
            // back to the live stream's level only.
            val detected = try {
                app.kugou.songQualityAccess(song.kugouHash())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                qualityError = true
                emptyList()
            }
            if (current?.key == song.key) {
                val offered = detected.map { it.quality }
                    .ifEmpty { streamFallback.map { it.quality } }
                availableQualities = offered
                qualityLocked = detected.filter { it.locked }.map { it.quality }.toSet()
                qualityDetails = offered.map { level ->
                    streamFallback.firstOrNull { it.quality == level }
                        ?: com.sonara.app.playback.CloudQuality(level, com.sonara.app.playback.AudioDetails())
                }
            }
            qualityLoading = false
        }
    }
    fun selectQuality(value: com.sonara.app.playback.StreamQuality) {
        // Locked tiers are grayed in the menus; refuse them here too so no
        // caller can switch into a tier the account cannot obtain.
        if (value in qualityLocked) return
        val player = controller
        val activeSong = current
        val currentUriQuality = player?.currentMediaItem?.localConfiguration?.uri?.getQueryParameter("quality")
        val actualLevel = streamInfo?.level
        val metered = com.sonara.app.data.NetworkTrafficPolicy.isMetered(app)
        val cappedByCellular = metered && value.ordinal > mobileQuality.ordinal
        val needsReload = cloudQuality != value ||
            (activeSong?.cloud == true && (currentUriQuality != value.level || (actualLevel != null && actualLevel != value.level))) ||
            cappedByCellular
        if (!needsReload) return
        cloudQuality = value
        playbackPreferences.cloudQuality = value
        if (player == null) return
        activeSong?.let { active ->
            if (active.isKugou) com.sonara.app.playback.PlaybackStreams.kugouRecords.remove(active.kugouHash().lowercase())
            streamInfo = null
        }
        val index = player.currentMediaItemIndex
        val pos = player.currentPosition
        val resume = player.playWhenReady
        // Replace cloud URIs so ExoPlayer resolves the newly requested level, preserving queue/time.
        val items = (0 until player.mediaItemCount).map { i ->
            val itemSong = songFor(player.getMediaItemAt(i))
            mediaItem(itemSong, manualQuality = itemSong.cloud, qualityOverride = if (itemSong.cloud) value else null)
        }
        if (items.isNotEmpty()) { player.setMediaItems(items, index.coerceIn(items.indices), pos); player.prepare(); player.playWhenReady = resume }
    }
    fun changeCloudQuality(value: com.sonara.app.playback.StreamQuality) {
        if (cloudQuality == value) return
        cloudQuality = value
        playbackPreferences.cloudQuality = value
        applyDefaultQualityToQueue(value)
    }
    private fun applyDefaultQualityToQueue(value: com.sonara.app.playback.StreamQuality) {
        val player = controller ?: return
        if (player.mediaItemCount == 0) return
        val index = player.currentMediaItemIndex
        val currentSong = player.currentMediaItem?.let(::songFor)
        if (currentSong?.cloud == true) {
            currentSong.let { active ->
                if (active.isKugou) com.sonara.app.playback.PlaybackStreams.kugouRecords.remove(active.kugouHash().lowercase())
                streamInfo = null
            }
            val pos = player.currentPosition
            val resume = player.playWhenReady
            val items = (0 until player.mediaItemCount).map { i -> mediaItem(songFor(player.getMediaItemAt(i))) }
            player.setMediaItems(items, index.coerceIn(items.indices), pos)
            player.prepare()
            player.playWhenReady = resume
        } else {
            for (i in 0 until player.mediaItemCount) {
                val itemSong = songFor(player.getMediaItemAt(i))
                if (itemSong.cloud) {
                    player.replaceMediaItem(i, mediaItem(itemSong, qualityOverride = value))
                }
            }
        }
    }
    fun changeMobileQuality(value: com.sonara.app.playback.StreamQuality) {
        mobileQuality = value
        playbackPreferences.mobileQuality = value
    }
    fun changeWifiOnlyMotionCover(enabled: Boolean) {
        wifiOnlyMotionCover = enabled
        playbackPreferences.wifiOnlyMotionCover = enabled
    }
    fun changeAudioCacheMaxMb(mb: Int) {
        val clamped = mb.coerceIn(512, 8192)
        audioCacheMaxMb = clamped
        playbackPreferences.audioCacheMaxMb = clamped
        viewModelScope.launch(Dispatchers.IO) {
            com.sonara.app.playback.PlaybackAudioCache.trimToLimit(app, clamped * 1024L * 1024L)
        }
    }
    fun togglePlayback() { controller?.let { if (it.playWhenReady) it.pause() else it.play() } }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPrevious() }
    fun enqueueNext(song: Song) {
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        if (player.mediaItemCount == 0) { play(listOf(song)); return }
        knownSongs[song.key] = song
        player.addMediaItem((player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount), mediaItem(song))
    }
    fun enqueue(song: Song) {
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        knownSongs[song.key] = song
        player.addMediaItem(mediaItem(song))
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }
    fun enqueueAll(tracks: List<Song>): Boolean {
        if (tracks.isEmpty()) return false
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return false }
        knownSongs.putAll(tracks.associateBy { it.key })
        player.addMediaItems(tracks.map(::mediaItem))
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        return true
    }
    fun refreshDownloadedSongs() { downloadedSongs = com.sonara.app.download.MusicDownloads.downloadedSongs(app) }
    fun changePlaybackSpeed(value: Float) {
        if (value !in listOf(.5f, .75f, 1f, 1.5f, 2f, 3f)) return
        controller?.setPlaybackSpeed(value)
        playbackPreferences.speed = value; playbackSpeed = value
    }
    fun setSleepTimer(minutes: Int) {
        playbackPreferences.sleepMinutes = minutes
        playbackPreferences.sleepDeadline = if (minutes > 0) android.os.SystemClock.elapsedRealtime() + minutes * 60_000L else 0L
        sleepRemaining = if (minutes > 0) minutes * 60_000L else 0L
    }
    fun openSongAlbum(song: Song) = openSongCatalog(song, false)
    fun openSongArtist(song: Song) = openSongCatalog(song, true)
    fun openSongArtist(song: Song, artist: SongArtist) {
        if (song.cloud && artist.artwork.isNotBlank()) artistArtworkCache[artist.id] = artist.artwork
        openSongArtist(song.copy(artist = artist.name, artistId = artist.id, artists = listOf(artist)))
    }
    /** Artists for a song: local songs match the local library; cloud songs carry their credits inline. */
    suspend fun resolveSongArtists(song: Song): List<SongArtist> = coroutineScope {
        val credits = song.creditedArtists()
        credits.map { artist -> async {
            if (!song.cloud) {
                val local = songs.firstOrNull { it.artist.equals(artist.name, ignoreCase = true) }
                artist.copy(id = local?.artistId ?: artist.id, artwork = local?.artwork.orEmpty())
            } else {
                val artwork = artistArtworkCache[artist.id] ?: artist.artwork
                if (artwork.isNotBlank()) {
                    artistArtworkCache[artist.id] = artwork
                    if (prefetchedArtists.add(artist.id)) SingletonImageLoader.get(app).enqueue(
                        ImageRequest.Builder(app).data(artwork).size(512).build())
                }
                artist.copy(artwork = artwork)
            }
        } }.awaitAll()
    }
    private fun openSongCatalog(song: Song, artist: Boolean) {
        val rawId = if (artist) song.artistId else song.albumId
        // r46: the playback-start pass may already have resolved this
        // song's missing catalog id by name — reuse it so the tap
        // opens the (also preloaded) page directly instead of paying
        // the search round trip here first.
        val id = if (rawId > 0 || !song.cloud) rawId
            else resolvedCatalogIds[song.key]?.let { if (artist) it.second else it.first }?.takeIf { it > 0 } ?: rawId
        val title = if (artist) song.artist else song.album
        val nextKey = "${if (song.cloud) "cloud:" else ""}${if (artist) "artist" else "album"}:$id"
        if (collection?.key == nextKey) return
        // Cloud songs with no catalog id used to dead-end here (the action
        // sheet's artist row was disabled on exactly this condition). A
        // name can still be resolved through the Kugou search channels —
        // /search/artist for singers, /search/album for albums (r20).
        if (song.cloud && id <= 0 && title.isBlank()) return
        if (!song.cloud) {
            val tracks = songs.filter { if (artist) if (id > 0) it.artistId == id else it.creditedArtists().any { credit -> credit.name.equals(title, true) }
                else if (id > 0) it.albumId == id else it.album == title }
            pushCollection(MusicCollection(nextKey, title, song.artist, tracks, song.artwork), null)
        } else if (artist) {
            // Kugou artist pages are backed by /artist/audios.
            if (id > 0) openKugouArtist(id, title, song.artwork)
            else resolveKugouArtistByName(song, title)
        } else {
            // Kugou album pages are backed by /album/songs (r20 — this
            // branch used to fall through and do nothing at all, which
            // is why 查看专辑 looked dead for every cloud song).
            if (id > 0) openKugouAlbum(id, title, song.artwork)
            else resolveKugouAlbumByName(song, title)
        }
    }

    /**
     * Name fallback for cloud songs whose payload carried no singer id:
     * resolve the singer through the Kugou artist search (singer id first
     * class, name as the lookup key) and open the same artist page. An
     * exact name match wins; otherwise the first hit is used. The shell
     * pushes the collection route itself when the page lands.
     */
    private fun resolveKugouArtistByName(song: Song, name: String) {
        if (!cloudEnabled) return
        viewModelScope.launch {
            val artists = runCatching { app.kugou.searchArtists(name, 0, 10).items }.getOrNull().orEmpty()
            val match = artists.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: artists.firstOrNull()
            if (match != null && match.id > 0) {
                openKugouArtist(match.id, match.name, match.artwork.ifBlank { song.artwork })
            }
        }
    }

    /** The album twin of [resolveKugouArtistByName] (r20), via /search/album. */
    private fun resolveKugouAlbumByName(song: Song, name: String) {
        if (!cloudEnabled) return
        viewModelScope.launch {
            val albums = runCatching { app.kugou.searchAlbums(name, 0, 10).items }.getOrNull().orEmpty()
            val match = albums.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: albums.firstOrNull()
            if (match != null && match.id > 0) {
                openKugouAlbum(match.id, match.name, match.artwork.ifBlank { song.artwork })
            }
        }
    }
    private fun pushCollection(value: MusicCollection, content: CloudPlaylistContent?) {
        val id = ++collectionSerial
        collectionDestinations[id] = CollectionDestination(id, value, content)
        collection = value; cloudCollection = content; activeCollectionId = id
    }
    fun openCollection(value: MusicCollection) { pushCollection(value, null) }
    fun closeCollection(id: Long) {
        val removed = collectionDestinations.remove(id)
        val cloud = removed?.cloud
        if (cloud != null && collectionDestinations.values.none { it.cloud === cloud }) {
            if (cloud !== cloudQueue && cloud.source != "playlist") cloud.job?.cancel()
        }
        val previous = collectionDestinations.maxByOrNull { it.key }?.value
        collection = previous?.collection; cloudCollection = previous?.cloud; activeCollectionId = previous?.id ?: 0L
    }
    fun openDirectory(value: MusicDirectory) { directory = value }
    fun closeDirectory() { directory = null }
    private fun contentKey(playlist: CloudPlaylist) = playlist.id + 4_000_000_000_000_000L
    fun openCloudPlaylist(playlist: CloudPlaylist) {
        if (!cloudEnabled) return
        val contentKey = contentKey(playlist)
        cloudContents[contentKey]?.let { old ->
            if (!old.loading && (old.playlist.count != playlist.count ||
                    old.loadedAt > 0 && System.currentTimeMillis() - old.loadedAt > CloudMetadataCache.FRESH_MS ||
                    // r19 (item 10): never reuse a content that settled
                    // empty against a counted playlist — drop it so the
                    // reopen loads fresh instead of re-showing the
                    // poisoned empty state.
                    old.songs.isEmpty() && old.loadedAt > 0 && playlist.count > 0)) {
                cloudContents.remove(contentKey)
            }
        }
        val content = cloudContents.getOrPut(contentKey) { CloudPlaylistContent(playlist) }
        // Keep only a few visited playlists in RAM. Their pages remain in the disk cache.
        while (cloudContents.size > 8) {
            val old = cloudContents.entries.firstOrNull { it.value !== content && it.value !== cloudQueue } ?: break
            old.value.job?.cancel(); cloudContents.remove(old.key)
        }
        pushCollection(MusicCollection("cloud:kugou:pl:${playlist.id}", playlist.name, "", content.songs, playlist.artwork), content)
        if (content.songs.isEmpty() && !content.failed) loadCloudSongs(content)
    }



    fun loadMoreCloudSongs() { cloudCollection?.let { loadCloudSongs(it) } }
    fun loadMoreCloudSongsFor(content: CloudPlaylistContent) { loadCloudSongs(content) }
    fun refreshCloudSongs() {
        val old = cloudCollection ?: return
        if (old.loading) return
        val content = CloudPlaylistContent(old.playlist, old.source)
        if (old.source == "playlist") cloudContents[contentKey(old.playlist)] = content
        else if (old.source in catalogSources) catalogContents[catalogKey(old.source, old.playlist.id)] = content
        cloudCollection = content
        collectionDestinations[activeCollectionId]?.cloud = content
        loadCloudSongs(content, refresh = true)
    }
    /**
     * One page of an artist collection (r20). md3's artist page never
     * trusts /artist/audios alone: when the first page comes back empty
     * (or the request fails), it supplements from song search, matched
     * strictly by artist id or exact artist name (_searchArtistSongs).
     * Sonara's artist pages used to settle into 加载失败 in exactly
     * that situation — the r19-verdict failure on 五月天. The supplement
     * only replaces an EMPTY first page; a healthy audios page is
     * returned untouched, and if both channels yield nothing the
     * original failure/empty page stands (retry stays possible).
     */
    private suspend fun loadArtistPage(content: CloudPlaylistContent): CloudPage<Song> {
        val result = runCatching { app.kugou.artistSongs(content.playlist.id, content.offset) }
        val page = result.getOrNull()
        if (content.offset == 0 && (page == null || page.items.isEmpty())) {
            val supplements = runCatching {
                searchArtistSupplements(content.playlist.id, content.playlist.name)
            }.getOrDefault(emptyList())
            if (supplements.isNotEmpty()) return CloudPage(supplements, 1, false, supplements.size)
        }
        return page ?: throw result.exceptionOrNull() ?: IllegalStateException("artist audios failed")
    }

    /** md3's search supplement: song search by artist name, kept only on an id or exact-name match. */
    private suspend fun searchArtistSupplements(artistId: Long, artistName: String): List<Song> {
        if (artistName.isBlank()) return emptyList()
        val matched = mutableListOf<Song>()
        val seen = hashSetOf<String>()
        for (pageIndex in 0 until 5) {
            val result = app.kugou.search(artistName, pageIndex, 30)
            if (result.items.isEmpty()) break
            var foundAny = false
            for (song in result.items) {
                if (song.key in seen) continue
                val idMatch = artistId > 0L && song.artistId == artistId
                val nameMatch = song.artist.equals(artistName, ignoreCase = true) ||
                    song.creditedArtists().any { it.name.equals(artistName, ignoreCase = true) }
                if (idMatch || nameMatch) {
                    matched += song; seen += song.key; foundAny = true
                }
            }
            if (!foundAny && pageIndex > 0) break
            if (result.items.size < 30) break
        }
        return matched
    }

    /**
     * One page of a playlist collection (r23). A row from the user's own
     * list loads through its subscription listId (track/all/new) — but a
     * freshly collected copy is empty server-side until the track
     * migration lands, and stays empty if the migration could not run,
     * while the same songs remain readable through the public gid
     * channel that served this playlist before it was collected. When
     * the own-list first page comes back empty and a gid is available,
     * fall back to that channel for display; the content remembers the
     * fallback so later pages stay on the channel that served page one.
     * (r25 widened the trigger: a business-ERROR first page falls back
     * too — see the note inside.)
     */
    private suspend fun loadPlaylistPage(content: CloudPlaylistContent): CloudPage<Song> {
        val routed = if (content.gidFallback) content.playlist.copy(listId = 0) else content.playlist
        val primary = runCatching { app.kugou.playlistSongs(routed, content.offset) }
        val page = primary.getOrNull()
        // r25: the gid fallback now also fires when the subscription
        // channel THROWS, not only when it returns a biz-OK empty page.
        // md3's PlaylistSongsLoader treats both the same way (any
        // listid-channel failure or empty result falls through to the
        // gid channel); r23 only handled the empty case, so a
        // subscription copy whose track/all/new answered with a
        // business error (the server wraps upstream biz errors as
        // HTTP 502 + body, which playlistSongs surfaces as a
        // CloudApiException — the 「酷狗请求失败 (-1)」 dialog in the
        // r23 verdict) never reached the fallback and the page settled
        // on 加载失败 even though the same songs were servable through
        // the public gid channel. The primary failure still propagates
        // when the gid channel also fails or comes back empty-handed
        // in the throw case (md3 settles its error state the same way);
        // a biz-OK empty primary keeps settling as an empty page.
        if (content.offset == 0 && !content.gidFallback &&
            content.playlist.listId > 0 && content.playlist.gid.isNotBlank() &&
            (page == null || page.items.isEmpty())) {
            val pub = runCatching { app.kugou.playlistSongs(content.playlist.copy(listId = 0), 0) }.getOrNull()
            if (pub != null && pub.items.isNotEmpty()) {
                content.gidFallback = true
                return pub
            }
        }
        return page ?: throw primary.exceptionOrNull() ?: IllegalStateException("PLAYLIST_SONGS_FAILED")
    }

    private fun loadCloudSongs(content: CloudPlaylistContent, refresh: Boolean = false) {
        if (!cloudEnabled || content.loading || !content.hasMore) return
        val generation = cloudGeneration
        content.loading = true; content.failed = false
        content.job = viewModelScope.launch {
            try {
                val page = when (content.source) {
                    "rank" -> app.kugou.rankSongs(content.playlist.id, content.offset)
                    "artist" -> loadArtistPage(content)
                    "album" -> app.kugou.albumSongs(content.playlist.id, content.offset)
                    "radio" -> app.kugou.fmSongs(content.playlist.id.toString())
                        .let { songs -> CloudPage(songs, content.offset + 1, false, songs.size) }
                    else -> loadPlaylistPage(content)
                }
                ensureActive()
                if (generation != cloudGeneration) return@launch
                val existing = content.songs.mapTo(hashSetOf()) { it.key }
                val newSongs = page.items.distinctBy { it.key }.filterNot { it.key in existing }
                // r19 (item 10): a first page that comes back empty while
                // the playlist's known count says it holds songs is a
                // failed load, not an empty playlist. Settling it as a
                // success used to poison the cached content — hasMore
                // latched false and the offset advanced, so the detail
                // page showed 没有找到歌曲 with no way to retry until
                // the cache went stale. Mark it failed and leave
                // offset/hasMore untouched, so the paging footer's
                // retry refetches page one.
                // r23: rows from the user's own list (listId > 0, the
                // track/all/new channel) are exempt — a business-OK empty
                // page there is a true empty (a freshly collected copy
                // before its track migration lands, an emptied list),
                // and playlistSongs already throws on business errors,
                // so failure visibility is not lost. On r22 this guard
                // condemned exactly that legitimate state: the collected
                // row carries the original's count (104), its copy was
                // still empty, and every open/retry settled into
                // 加载失败. The guard keeps covering public playlists,
                // whose empty first page against a known count is never
                // legitimate.
                if (content.offset == 0 && content.songs.isEmpty() && newSongs.isEmpty() &&
                    content.playlist.listId == 0L &&
                    (page.total ?: content.playlist.count) > 0) {
                    content.failed = true
                    content.loadedAt = System.currentTimeMillis()
                    return@launch
                }
                content.songs = content.songs + newSongs
                content.offset = page.nextOffset
                content.loadedAt = System.currentTimeMillis()
                content.hasMore = page.hasMore
                page.total?.let { content.total = it }
                if (page.total == null) content.total = maxOf(content.total, content.songs.size)
                knownSongs.putAll(newSongs.associateBy { it.key })
                if (cloudQueue === content && newSongs.isNotEmpty()) {
                    val srcId = content.playlist.id.takeIf { content.source == "playlist" } ?: 0L
                    controller?.addMediaItems(newSongs.map { mediaItem(it, srcId) })
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (generation == cloudGeneration) { content.failed = true; cloudFailure(e) }
            }
            finally { content.loading = false }
            // An unavailable slice can be empty despite further pages being available.
            if (!content.failed && content.hasMore && (content.songs.isEmpty() ||
                    cloudQueue === content && queueIndex >= queue.size - 5)) loadCloudSongs(content)
        }
    }
    fun playCollection(
        tracks: List<Song>,
        index: Int = 0,
        content: CloudPlaylistContent? = cloudCollection,
        shuffle: Boolean = false,
    ) {
        val sourceId = content?.playlist?.id?.takeIf { content.source in setOf("playlist", "album") } ?: 0L
        play(tracks, index, shuffle = shuffle, sourceId = sourceId)
        if (controller != null && tracks.isNotEmpty() && content != null) {
            cloudQueue = content
            val activeIndex = controller?.currentMediaItemIndex ?: index
            if (shuffle || activeIndex >= tracks.size - 5) loadCloudSongs(content)
        }
    }
    /** Cloud search uses its own provider preference, independent of the Cloud tab's display. */
    /** Cloud search is Kugou-only now: songs for ALL/SONG, artists for ARTIST (/search/artist). */
    private suspend fun cloudSearch(query: String, category: SearchCategory, offset: Int): CloudPage<MusicSearchHit> {
        if (!cloudEnabled) return CloudPage(emptyList(), 0, false)
        return when (category) {
            SearchCategory.ALL, SearchCategory.SONG -> app.kugou.search(query, offset).let { page ->
                CloudPage(page.items.map { MusicSearchHit(it.id, SearchCategory.SONG, it.title, it.artist, it.artwork, it) }, page.nextOffset, page.hasMore, page.total)
            }
            SearchCategory.ARTIST -> app.kugou.searchArtists(query, offset).let { page ->
                CloudPage(page.items.map { artist ->
                    MusicSearchHit(artist.id, SearchCategory.ARTIST, artist.name,
                        if (artist.songCount > 0) "${artist.songCount} 首" else "", artist.artwork, null, cloud = true)
                }, page.nextOffset, page.hasMore, page.total)
            }
            else -> CloudPage(emptyList(), 0, false)
        }
    }
    private suspend fun localSearch(request: MusicSearchRequest): CloudPage<MusicSearchHit> = withContext(Dispatchers.Default) {
        localMusicSearch(songs, request)
    }

    fun search(query: String) { if (query != searchQuery) { searchQuery = query; submitSearch() } }

    /** md3's history rule: on submit, the term goes to the front, deduped. */
    fun recordSearchHistory(query: String) {
        val term = query.trim()
        if (term.isBlank()) return
        val updated = (listOf(term) + searchHistory.filter { it != term }).take(SearchHistoryStore.MAX_ITEMS)
        if (updated == searchHistory) return
        searchHistory = updated
        searchHistoryStore.save(updated)
    }

    fun removeSearchHistory(term: String) {
        val updated = searchHistory.filter { it != term }
        if (updated == searchHistory) return
        searchHistory = updated
        searchHistoryStore.save(updated)
    }

    fun clearSearchHistory() {
        if (searchHistory.isEmpty()) return
        searchHistory = emptyList()
        searchHistoryStore.save(emptyList())
    }

    /** Loads the hot-search boards once (md3's loadHotSearch: idle → loading
     * → ready/failed; a failed load may be retried with force = true). */
    fun loadHotSearch(force: Boolean = false) {
        if (hotSearchLoading) return
        if (!force && hotSearchBoards.isNotEmpty()) return
        hotSearchLoading = true
        hotSearchFailed = false
        hotSearchJob = viewModelScope.launch {
            val boards = runCatching { app.kugou.hotSearch() }.getOrNull()
            hotSearchLoading = false
            if (boards.isNullOrEmpty()) {
                if (hotSearchBoards.isEmpty()) hotSearchFailed = true
            } else {
                hotSearchBoards = boards
            }
        }
    }
    fun changeSearchScope(cloud: Boolean) {
        searchCloud = cloud
        if (cloud && searchCategory !in listOf(SearchCategory.ALL, SearchCategory.SONG, SearchCategory.ARTIST)) searchCategory = SearchCategory.ALL
        if (!cloud && searchCategory.apiType > 100) searchCategory = SearchCategory.ALL
        updateSettings { it.copy(searchCloud = searchCloud, searchCategory = searchCategory.name) }
        submitSearch()
    }
    fun changeSearchCategory(category: SearchCategory) {
        searchCategory = category
        updateSettings { it.copy(searchCategory = category.name) }
        submitSearch()
    }
    private fun submitSearch() {
        searchJob?.cancel(); searchHits = emptyList(); searchResults = emptyList(); searchHasMore = false
        searching = searchQuery.isNotBlank()
        queries.value = MusicSearchRequest(searchQuery, searchCloud, searchCategory, "kugou", ++searchRevision)
    }
    fun loadMoreSearch() {
        if (searching || !searchHasMore || !searchCloud) return
        val request = queries.value
        searchJob = viewModelScope.launch {
            searching = true
            try {
                val page = cloudSearch(request.query, request.category, cloudSearchOffset)
                if (request == queries.value) {
                    cloudSearchOffset = page.nextOffset; searchHasMore = page.hasMore
                    searchHits = (searchHits + page.items).distinctBy { it.key }
                    searchResults = searchHits.filter { it.kind == SearchCategory.SONG || it.kind == SearchCategory.LYRICS }.mapNotNull { it.song }
                    knownSongs.putAll(searchResults.associateBy { it.key })
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = tr("cloud_search_failed", "云端搜索失败，请重试") }
            finally { if (queries.value == request) searching = false }
        }
    }
    fun openSearchHit(hit: MusicSearchHit) {
        when (hit.kind) {
            SearchCategory.SONG, SearchCategory.LYRICS -> hit.song?.let { song -> play(searchResults, searchResults.indexOf(song)) }
            SearchCategory.ALBUM -> openSongAlbum(hit.song ?: Song(0, "", hit.subtitle, hit.title, hit.id, hit.artistId, uri = "", artwork = hit.artwork, cloud = hit.cloud))
            SearchCategory.ARTIST -> openSongArtist(hit.song ?: Song(0, "", hit.title, "", artistId = hit.id, uri = "", artwork = hit.artwork, cloud = hit.cloud))
            else -> Unit
        }
    }





    /** Album favorites are local-only now that the cloud subscribe APIs are gone. */
    fun toggleAlbumFavorite(
        collection: MusicCollection,
        albumId: Long,
        isQq: Boolean,
        tracks: List<Song> = emptyList(),
        onResult: (Boolean) -> Unit = {},
    ) {
        val target = !isAlbumFavorite(collection.key, albumId, isQq)
        app.history.setFavoriteAlbum(collection.key, target)
        onResult(true)
    }
    fun addSongsToLocalPlaylist(playlistId: String, tracks: List<Song>) {
        val keys = tracks.filter { !it.cloud }.map { it.key }.distinct()
        if (keys.isEmpty()) return
        history.savePlaylists(history.playlists().map { playlist ->
            if (playlist.id == playlistId) playlist.copy(songKeys = (playlist.songKeys + keys).distinct()) else playlist
        })
    }

    fun createLocalPlaylistWithSongs(name: String, tracks: List<Song>) {
        val trimmed = name.trim()
        val keys = tracks.filter { !it.cloud }.map { it.key }.distinct()
        if (trimmed.isEmpty()) return
        history.savePlaylists(history.playlists() + LocalPlaylist(java.util.UUID.randomUUID().toString(), trimmed, keys))
    }

    fun removeSongsFromLocalPlaylist(playlistId: String, songKeys: Set<String>) {
        if (songKeys.isEmpty()) return
        history.savePlaylists(history.playlists().map { playlist ->
            if (playlist.id == playlistId) playlist.copy(songKeys = playlist.songKeys.filterNot { it in songKeys }) else playlist
        })
    }

    fun reorderLocalPlaylist(playlistId: String, orderedSongKeys: List<String>) {
        val orderedSet = orderedSongKeys.toSet()
        history.savePlaylists(history.playlists().map { playlist ->
            if (playlist.id == playlistId) {
                val hiddenKeys = playlist.songKeys.filterNot { it in orderedSet }
                playlist.copy(songKeys = orderedSongKeys + hiddenKeys)
            } else playlist
        })
    }


    /** Favorites resolved to songs: the local library plus every cloud song seen this session. */
    fun favoriteTracks(): List<Song> {
        val favorites = history.favorites()
        return (songs + knownSongs.values).distinctBy { it.key }.filter { it.key in favorites }
    }

    /**
     * What the 我的 page's 我的喜欢 card counts and opens (r22): the
     * server 「我喜欢」 songs ([kugouFavoriteSongs]) merged ahead of
     * the local heart history ([favoriteTracks]), deduped by key — one
     * list, so the card's number is the page's song count by
     * construction, from the same source, with no metadata count
     * field involved. Songs hearted only inside Sonara still appear
     * (the local half); when signed out or before the first
     * refreshKugou lands, the merged list is exactly the local half,
     * which is the pre-r22 behavior.
     */
    fun favoriteDisplayTracks(): List<Song> =
        (kugouFavoriteSongs + favoriteTracks()).distinctBy { it.key }

    /** Recently played songs, newest first, resolved like [favoriteTracks]. */
    fun recentTracks(): List<Song> =
        (songs + knownSongs.values).distinctBy { it.key }
            .filter { history.recent(it) > 0L }
            .sortedByDescending { history.recent(it) }

    fun isFavorite(song: Song): Boolean = song.key in history.favorites()
    fun toggleFavorite(song: Song) { history.toggle(song) }
    fun isAlbumFavorite(collectionKey: String, albumId: Long, isQq: Boolean): Boolean {
        val rev = app.history.revision
        return rev >= 0 && collectionKey in app.history.favoriteAlbums()
    }




    private fun cloudFailure(e: Exception) {
        val message = when {
            e is CloudApiException && e.status == 301 -> tr("session_expired", "登录已过期，请重新登录")
            e is CloudApiException -> tr("cloud_request_failed", "酷狗请求失败") + " (${e.status})"
            else -> tr("cloud_network_error", "连接失败，请检查网络后重试")
        }
        error = message
    }





    /** Drops every in-memory cloud collection and cancels its loading jobs. */
    private fun resetCloudPaging() {
        cloudContents.values.forEach { it.job?.cancel() }
        catalogContents.values.forEach { it.job?.cancel() }
        catalogContents.clear()
        val cloudIds = collectionDestinations.filterValues { it.cloud != null }.keys.toList()
        cloudIds.forEach { collectionDestinations[it]?.cloud?.job?.cancel(); collectionDestinations.remove(it) }
        cloudCollection?.job?.cancel()
        cloudQueue?.job?.cancel()
        cloudQueue = null; cloudCollection = null; cloudContents.clear()
        val previous = collectionDestinations.maxByOrNull { it.key }?.value
        collection = previous?.collection; cloudCollection = previous?.cloud; activeCollectionId = previous?.id ?: 0L
    }

    fun forgetCloudMetadataCache(categories: Set<CloudCacheCategory>) {
        if (CloudCacheCategory.METADATA in categories) {
            cloudContents.clear()
            lyricRepository.clear()
        }
    }
    private fun clearCloudQueue() {
        resetCloudPaging()
        controller?.let { player ->
            if (player.currentMediaItem?.mediaId?.startsWith("cloud:") == true) player.pause()
            for (index in player.mediaItemCount - 1 downTo 0) {
                if (player.getMediaItemAt(index).mediaId.startsWith("cloud:")) player.removeMediaItem(index)
            }
        }
    }
    override fun onCleared() {
        downloadsPreferences.unregisterOnSharedPreferenceChangeListener(downloadsListener)
        app.contentResolver.unregisterContentObserver(observer)
        controller?.removeListener(listener)
        MediaController.releaseFuture(future)
        super.onCleared()
    }
}

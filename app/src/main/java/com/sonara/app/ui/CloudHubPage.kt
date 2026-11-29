package com.sonara.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.MusicCollection
import com.sonara.app.data.SearchCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CloudHubPage(model: AuraViewModel, padding: PaddingValues, open: (String) -> Unit) {
    var showKugouLogin by remember { mutableStateOf(false) }
    val pullToRefreshState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            model.refreshLibrary()
            model.refreshKugou()
            snapshotFlow { model.kugouLoading }.first { !it }
            val elapsed = System.currentTimeMillis() - start
            if (elapsed < 350L) delay(350L - elapsed)
        } finally {
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) { if (model.kugouRecommended.isEmpty() && model.kugouRanks.isEmpty()) model.refreshKugou() }
    LaunchedEffect(Unit) { model.refreshDownloadedSongs() }
    PullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = { isRefreshing = true },
        modifier = Modifier.fillMaxSize(),
        pullToRefreshState = pullToRefreshState,
        contentPadding = padding,
        topAppBarScrollBehavior = LocalPageScroll.current,
        color = MiuixTheme.colorScheme.primary,
        refreshTexts = listOf(
            tr("pull_to_refresh", "下拉刷新"),
            tr("release_to_refresh", "松开刷新"),
            tr("refreshing", "正在刷新…"),
            tr("refresh_completed", "刷新完成"),
        ),
    ) {
        LazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            kugouSection(model, open) { showKugouLogin = true }
        }
    }
    if (showKugouLogin) KugouLoginDialog(model) { showKugouLogin = false }
}

/** Readable label for the persisted Kugou check-in status code. */
internal fun kugouCheckInStatusText(status: String): String = when {
    status == "success" -> "已签到"
    status == "success+svip" -> "已签到（概念版 SVIP）"
    status == "already" -> "今日已领取"
    status.startsWith("failed") -> "签到失败"
    else -> status
}

/** 「我的」页 (the former cloud hub), md3 layout (r12): account header + shortcut grid, 我创建的歌单， 我收藏的歌单， 我的云盘 — data comes over md3's Kugou channels (/user/playlist, /user/cloud), the components are Sonara's own. The old hub groups the md3 layout has no place for （推荐歌单， 签到， 流量与缓存） are preserved at the page tail, untouched. (The charts group is gone — rankings live only in the home 顶栏's 排行 tab now.) */
private fun androidx.compose.foundation.lazy.LazyListScope.kugouSection(model: AuraViewModel, open: (String) -> Unit, loginKugou: () -> Unit) {
    val kugouUser = model.kugouAccount
    item("kugou_account") {
        if (kugouUser == null) {
            SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                ArrowPreference(
                    title = tr("kugou_music", "酷狗音乐"),
                    summary = tr("kugou_login_hint", "扫码登录酷狗音乐"),
                    onClick = loginKugou,
                )
            }
        } else {
            Column {
                KugouProfileHeader(model)
                KugouShortcutGrid(model, open)
            }
        }
    }
    if (kugouUser != null) item("kugou_created") { MineCreatedPlaylistsGroup(model) }
    if (kugouUser != null) item("kugou_collected") { MineCollectedPlaylistsGroup(model) }
    if (kugouUser != null) item("kugou_cloud_drive") {
        Group(tr("mine_cloud_drive", "我的云盘")) {
            ArrowPreference(
                title = tr("cloud_drive_music", "云盘音乐"),
                summary = tr("cloud_drive_music_summary", "随时随地，同步云端音乐资产"),
                onClick = { open("cloud_drive") },
            )
        }
    }
    if (model.kugouRecommended.isNotEmpty()) item("kugou_recommended") {
        Group(tr("recommended_playlists", "推荐歌单")) {
            model.kugouRecommended.take(12).forEach { playlist ->
                ArrowPreference(title = playlist.name, summary = if (playlist.count > 0) "${playlist.count} ${tr("song_count", "首歌曲")}" else null,
                    onClick = { model.openCloudPlaylist(playlist) },
                    startAction = { Artwork(playlist.artwork, Modifier.padding(end = 12.dp).size(48.dp), cornerRadius = ListArtworkCornerRadius) })
            }
        }
    }
    if (kugouUser == null && model.kugouRecommended.isEmpty() && model.kugouRanks.isEmpty()) item("kugou_empty") {
        Group(tr("kugou_music", "酷狗音乐")) {
            if (model.kugouFailed) Text(model.kugouMessage.ifBlank { tr("kugou_request_failed", "酷狗请求失败，请检查网络") }, Modifier.padding(20.dp))
            else Preference(tr("kugou_login_required", "请先登录酷狗音乐"), onClick = loginKugou)
        }
    }
    kugouSettingsItems(model)
    cloudGeneralItems(model)
}

/** Profile header of the cloud tab: avatar, nickname, VIP badge and expiry; tapping it opens the account panel (logout lives there). */
@Composable
private fun KugouProfileHeader(model: AuraViewModel) {
    val account = model.kugouAccount ?: return
    val vip = model.kugouVip
    var showMenu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable { showMenu = true }.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(account.avatar, Modifier.size(64.dp), circular = true)
        Column(Modifier.padding(start = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(account.nickname, style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.Bold, maxLines = 1)
                if (vip?.isVip == true) {
                    Box(
                        Modifier.padding(start = 10.dp).clip(RoundedCornerShape(50)).background(Color(0xFFF2CE7B))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(vip.productName, style = MiuixTheme.textStyles.body2, color = Color(0xFF7A5200), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (vip?.isVip == true && vip.endTime.isNotBlank()) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF34B36B)))
                    Text(
                        "${vip.productName} · ${vip.endTime} ${tr("vip_until", "到期")}",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            } else if (account.userId > 0L) {
                Text(
                    "酷狗 ${account.userId}",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
    if (showMenu) {
        WindowDialog(
            show = true,
            title = account.nickname,
            summary = if (account.userId > 0L) "酷狗 ${account.userId}" else null,
            onDismissRequest = { showMenu = false },
        ) {
            GlassDialogButton(
                { showMenu = false; model.logoutKugou() },
                Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) { Text(tr("logout", "退出登录")) }
            GlassDialogButton({ showMenu = false }, Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(tr("cancel", "取消"))
            }
        }
    }
}

/** 2×2 shortcut grid under the profile header: favorites / recent / local / downloaded. */
@Composable
private fun KugouShortcutGrid(model: AuraViewModel, open: (String) -> Unit) {
    val revision = model.history.revision
    val favoriteTracks = remember(revision, model.songs) { model.favoriteTracks() }
    val recentTracks = remember(revision, model.songs) { model.recentTracks() }
    val favoriteCount = model.history.favorites().size
    val favoritesTitle = tr("favorites", "我的收藏")
    val recentTitle = tr("history", "最近播放")
    val localTitle = tr("local", "本地")
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShortcutCard(Modifier.weight(1f), Color(0xFFF5516C), MiuixIcons.Regular.FavoritesFill,
                tr("grid_favorites", "收藏"), "$favoriteCount ${tr("song_count_unit", "首")}") {
                model.openCollection(MusicCollection("favorites", favoritesTitle, "", favoriteTracks, favoriteTracks.firstOrNull()?.artwork.orEmpty()))
            }
            ShortcutCard(Modifier.weight(1f), Color(0xFF4A90E2), MiuixIcons.Regular.Recent,
                tr("grid_recent", "最近"), tr("playback_history", "播放历史")) {
                model.openCollection(MusicCollection("recent", recentTitle, "", recentTracks, recentTracks.firstOrNull()?.artwork.orEmpty()))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShortcutCard(Modifier.weight(1f), Color(0xFF35BFA5), MiuixIcons.Regular.Music,
                localTitle, "${model.songs.size} ${tr("song_count_unit", "首")}") {
                // r12: opens the real local library page (stack route "local" —
                // the former bottom-bar local tab, moved under this page); it
                // used to open a plain "local_all" collection of every song.
                open("local")
            }
            ShortcutCard(Modifier.weight(1f), Color(0xFF5B8DEF), MiuixIcons.Regular.Download,
                tr("grid_downloaded", "已下载"), "${model.downloadedSongs.size} ${tr("song_count_unit", "首")}") {
                open("downloads")
            }
        }
    }
}

@Composable
private fun ShortcutCard(
    modifier: Modifier,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    SeamlessCard(modifier, cornerRadius = 22.5.dp, insideMargin = PaddingValues(16.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(color), contentAlignment = Alignment.Center) {
                Image(icon, null, Modifier.size(26.dp), colorFilter = ColorFilter.tint(Color.White))
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, style = MiuixTheme.textStyles.title4, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(subtitle, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1)
            }
        }
    }
}

/**
 * 「我创建的歌单」group （我的 page, md3 layout): the header carries the
 * count, a create (+) entry and a sort entry; rows open the shared cloud
 * playlist page. The sort entry only re-orders the display （默认顺序 /
 * 名称升序 / 名称降序） — md3's drag-reorder mode with its /playlist/sort
 * cloud sync was not ported. Creating goes through md3's data channel
 * (/playlist/add) and reloads the lists.
 */
@Composable
private fun MineCreatedPlaylistsGroup(model: AuraViewModel) {
    var sortMode by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    val created = model.kugouCreatedPlaylists
    val shown = when (sortMode) {
        1 -> created.sortedBy { it.name }
        2 -> created.sortedByDescending { it.name }
        else -> created
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SmallTitle(tr("mine_created_playlists", "我创建的歌单"), insideMargin = PaddingValues(start = 12.dp, top = 4.dp, end = 4.dp, bottom = 4.dp))
            }
            Text("${created.size}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            IconButton(onClick = { newName = ""; creating = true }) {
                Image(MiuixIcons.Regular.Add, tr("new_playlist", "新建歌单"), Modifier.size(20.dp), colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurface))
            }
            GlassIconDropdownMenu(
                DropdownEntry(listOf(
                    DropdownItem(tr("sort_default", "默认顺序"), onClick = { sortMode = 0 }),
                    DropdownItem(tr("sort_name_asc", "名称升序"), onClick = { sortMode = 1 }),
                    DropdownItem(tr("sort_name_desc", "名称降序"), onClick = { sortMode = 2 }),
                )),
                LocalToolbarBackdrop.current,
            ) {
                Image(MiuixIcons.Regular.Sort, tr("sort", "排序"), Modifier.size(20.dp), colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurface))
            }
        }
        SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
            if (shown.isEmpty()) {
                Text(tr("mine_empty_content", "这里还没有内容"), Modifier.padding(20.dp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            } else {
                shown.forEach { playlist ->
                    ArrowPreference(title = playlist.name, summary = if (playlist.count > 0) "${playlist.count} ${tr("song_count", "首歌曲")}" else null,
                        onClick = { model.openCloudPlaylist(playlist) },
                        startAction = { Artwork(playlist.artwork, Modifier.padding(end = 12.dp).size(48.dp), cornerRadius = ListArtworkCornerRadius) })
                }
            }
        }
    }
    WindowDialog(creating, title = tr("new_playlist", "新建歌单"), onDismissRequest = { creating = false }) {
        AuraTextField(newName, { newName = it }, label = tr("playlist_name", "歌单名称"), singleLine = true, modifier = Modifier.fillMaxWidth())
        GlassDialogButton({
            model.createKugouPlaylist(newName.trim())
            creating = false
        }, Modifier.fillMaxWidth().padding(top = 16.dp), enabled = newName.isNotBlank(), colors = ButtonDefaults.buttonColorsPrimary()) { Text(tr("create", "创建")) }
    }
}

/** 「我收藏的歌单」group （我的 page, md3 layout): count in the header, the md3 empty text when there is nothing collected yet. */
@Composable
private fun MineCollectedPlaylistsGroup(model: AuraViewModel) {
    val collected = model.kugouCollectedPlaylists
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SmallTitle(tr("mine_collected_playlists", "我收藏的歌单"), insideMargin = PaddingValues(start = 12.dp, top = 4.dp, end = 4.dp, bottom = 4.dp))
            }
            Text("${collected.size}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(end = 12.dp))
        }
        SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
            if (collected.isEmpty()) {
                Text(tr("mine_empty_content", "这里还没有内容"), Modifier.padding(20.dp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            } else {
                collected.forEach { playlist ->
                    ArrowPreference(title = playlist.name, summary = if (playlist.count > 0) "${playlist.count} ${tr("song_count", "首歌曲")}" else null,
                        onClick = { model.openCloudPlaylist(playlist) },
                        startAction = { Artwork(playlist.artwork, Modifier.padding(end = 12.dp).size(48.dp), cornerRadius = ListArtworkCornerRadius) })
                }
            }
        }
    }
}

/** Kugou settings groups at the bottom of the cloud tab (the former cloud-settings tab page). */
private fun androidx.compose.foundation.lazy.LazyListScope.kugouSettingsItems(model: AuraViewModel) {
    item(key = "kugou_checkin") {
        Group(tr("kugou_checkin_group", "概念版签到")) {
            SwitchPreference(
                title = tr("kugou_auto_checkin", "自动签到"),
                checked = model.settings.value.kugouAutoCheckIn,
                onCheckedChange = { enabled -> model.updateSettings { it.copy(kugouAutoCheckIn = enabled) } },
            )
            val lastDate = model.app.kugou.lastCheckInDate()
            val lastStatus = model.app.kugou.lastCheckInStatus()
            Text(
                text = if (lastDate.isBlank()) tr("kugou_checkin_never", "上次签到：暂无记录")
                else "${tr("kugou_last_checkin", "上次签到")}：$lastDate · ${kugouCheckInStatusText(lastStatus)}",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
    if (model.kugouMessage.isNotBlank()) item(key = "kugou_message") {
        Text(model.kugouMessage, color = MiuixTheme.colorScheme.primary, modifier = Modifier.padding(16.dp))
    }
}

/** The former "通用" tab items, moved into the cloud tab unchanged (same keys and behavior). */
private fun androidx.compose.foundation.lazy.LazyListScope.cloudGeneralItems(model: AuraViewModel) {
    item(key = "cloud_general_cache") {
        Group(tr("cache_and_traffic", "流量与缓存")) {
            val cellularOptions = listOf(
                com.sonara.app.playback.StreamQuality.STANDARD,
                com.sonara.app.playback.StreamQuality.HIGHER,
                com.sonara.app.playback.StreamQuality.HIGH,
                com.sonara.app.playback.StreamQuality.LOSSLESS,
                null,
            )
            val cellularLabels = listOf(
                tr("quality_standard", "标准"),
                tr("quality_higher", "较高"),
                tr("quality_high", "极高"),
                tr("quality_lossless", "无损"),
                tr("cellular_quality_follow", "跟随默认音质"),
            )
            val defaultQualityOptions = com.sonara.app.playback.StreamQuality.entries
            GlassDropdownPreference(
                title = tr("default_quality", "默认音质"),
                items = defaultQualityOptions.map { com.sonara.app.ui.player.qualityName(it) },
                selectedIndex = defaultQualityOptions.indexOf(model.cloudQuality).coerceAtLeast(0),
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeCloudQuality(defaultQualityOptions[index])
            }
            GlassDropdownPreference(
                title = tr("cellular_quality", "移动网络音质"),
                items = cellularLabels,
                selectedIndex = cellularOptions.indexOf(model.cellularQuality).coerceAtLeast(0),
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeCellularQuality(cellularOptions[index])
            }
            SwitchPreference(
                title = tr("wifi_only_motion_cover", "仅在 Wi-Fi 下加载动态封面"),
                summary = tr("wifi_only_motion_cover_summary", "避免使用移动数据时下载大体积动态封面视频"),
                checked = model.wifiOnlyMotionCover,
                onCheckedChange = model::changeWifiOnlyMotionCover,
            )
            val cacheOptions = com.sonara.app.playback.PlaybackPreferences.AUDIO_CACHE_LIMIT_OPTIONS_MB
            val cacheLabels = cacheOptions.map { mb -> if (mb >= 1024) "${mb / 1024} GB" else "$mb MB" }
            GlassDropdownPreference(
                title = tr("audio_cache_limit", "音频缓存上限"),
                items = cacheLabels,
                selectedIndex = cacheOptions.indexOf(model.audioCacheMaxMb).coerceAtLeast(2),
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeAudioCacheMaxMb(cacheOptions[index])
            }
            CloudCachePreference(model)
        }
    }
}



@Composable
internal fun searchCategoryLabel(category: SearchCategory): String = when (category) {
    SearchCategory.ALL -> tr("search_all", "综合")
    SearchCategory.SONG -> tr("search_song", "单曲")
    SearchCategory.ALBUM -> tr("albums", "专辑")
    SearchCategory.ARTIST -> tr("artists", "艺术家")
    SearchCategory.LYRICS -> tr("lyrics", "歌词")
    SearchCategory.VOICE -> tr("search_voice", "声音")
    SearchCategory.BLOG -> tr("search_blog", "博客")
}

@Composable
internal fun SearchFilters(model: AuraViewModel) {
    val types = if (!model.searchCloud) SearchCategory.entries.take(4)
        else listOf(SearchCategory.ALL, SearchCategory.SONG, SearchCategory.ARTIST)
    val navigationStyle = model.settings.value.navigation
    val material = rememberModuleNavigationMaterial(navigationStyle)
    Column {
        if (model.cloudEnabled) SoftGlassHeaderTabs(listOf(tr("local", "本地"), tr("cloud", "云端")), if (model.searchCloud) 1 else 0,
            material = material) { model.changeSearchScope(it == 1) }
        SoftGlassHeaderTabs(types.map { searchCategoryLabel(it) }, types.indexOf(model.searchCategory).coerceAtLeast(0),
            widthScale = 1f, scrollable = true, material = material) { model.changeSearchCategory(types[it]) }
    }
}

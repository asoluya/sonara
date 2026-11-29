package com.sonara.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.SearchCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CloudHubPage(model: AuraViewModel, padding: PaddingValues) {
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
            kugouSection(model) { showKugouLogin = true }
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

/** Kugou section of the Cloud tab: account entry, recommended playlists, then charts. */
private fun androidx.compose.foundation.lazy.LazyListScope.kugouSection(model: AuraViewModel, loginKugou: () -> Unit) {
    val kugouUser = model.kugouAccount
    item("kugou_account") {
        SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
            ArrowPreference(
                title = kugouUser?.let { if (it.userId > 0L) "${it.nickname} · ${it.userId}" else it.nickname } ?: tr("kugou_music", "酷狗音乐"),
                summary = when {
                    kugouUser == null -> tr("kugou_login_hint", "扫码登录酷狗音乐")
                    model.kugouCheckInStatus.isNotBlank() -> "${tr("kugou_last_checkin", "上次签到")}：${kugouCheckInStatusText(model.kugouCheckInStatus)}"
                    else -> tr("account_manage", "管理账号与连接")
                },
                onClick = { if (kugouUser == null) loginKugou() },
                startAction = { kugouUser?.avatar?.takeIf { it.isNotBlank() }?.let { Artwork(it, Modifier.padding(end = 12.dp).size(44.dp), true) } },
            )
            if (kugouUser != null) ArrowPreference(
                title = tr("logout", "退出登录"),
                onClick = { model.logoutKugou() },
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
    if (model.kugouRanks.isNotEmpty()) item("kugou_ranks") {
        Group(tr("kugou_charts", "酷狗排行榜")) {
            model.kugouRanks.take(12).forEach { rank ->
                ArrowPreference(title = rank.name, summary = tr("kugou_music", "酷狗音乐"),
                    onClick = { model.openKugouRank(rank) },
                    startAction = { Artwork(rank.artwork, Modifier.padding(end = 12.dp).size(48.dp), cornerRadius = ListArtworkCornerRadius) })
            }
        }
    }
    if (kugouUser == null && model.kugouRecommended.isEmpty() && model.kugouRanks.isEmpty()) item("kugou_empty") {
        Group(tr("kugou_music", "酷狗音乐")) {
            if (model.kugouFailed) Text(model.kugouMessage.ifBlank { tr("kugou_request_failed", "酷狗请求失败，请检查网络") }, Modifier.padding(20.dp))
            else Preference(tr("kugou_login_required", "请先登录酷狗音乐"), onClick = loginKugou)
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
        else listOf(SearchCategory.ALL, SearchCategory.SONG)
    val navigationStyle = model.settings.value.navigation
    val material = rememberModuleNavigationMaterial(navigationStyle)
    Column {
        if (model.cloudEnabled) SoftGlassHeaderTabs(listOf(tr("local", "本地"), tr("cloud", "云端")), if (model.searchCloud) 1 else 0,
            navigationStyle = navigationStyle, material = material) { model.changeSearchScope(it == 1) }
        SoftGlassHeaderTabs(types.map { searchCategoryLabel(it) }, types.indexOf(model.searchCategory).coerceAtLeast(0),
            widthScale = 1f, scrollable = true, navigationStyle = navigationStyle, material = material) { model.changeSearchCategory(types[it]) }
    }
}

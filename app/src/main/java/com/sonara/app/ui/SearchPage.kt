// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import com.sonara.app.AuraViewModel
import com.sonara.app.data.CloudPlaylist
import com.sonara.app.data.KugouRank
import com.sonara.app.data.MusicSearchHit
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Full-screen search page (r10 item 3; landing rebuilt in r13). Search is a
 * regular pushed page — DetailPage supplies the top bar, and since r13 the
 * PlaylistHeaderSearchBar capsule sits on that title row itself, next to the
 * back button (md3Music's search layout), instead of in the header slot
 * below it.
 *
 * Two states:
 *  - blank query → the discovery landing, laid out after md3Music's search
 *    page: 搜索历史 (local store) / 热门搜索 (the built-in server's
 *    /search/hot boards) / 推荐歌单 (the recommended-playlists channel),
 *    plus the tail 排行榜 section (r13; its 查看全部 opens the rank_list
 *    page). r14 removed the 探索音乐 entry row the r13 landing carried —
 *    热门歌单 is reached through 推荐歌单's 查看全部 instead. Layout from
 *    md3, components and the neutral selection recipe from Sonara itself.
 *  - non-blank query → the results state, unchanged since r10: the
 *    scope/category filter bars over the hit list.
 */
@Composable
internal fun SearchPage(model: AuraViewModel, padding: PaddingValues, open: (String) -> Unit) {
    // r15: the search capsule sits in DetailPage's title row, and its text
    // field's focus belongs to the window-level focus manager — the query
    // itself is ViewModel state that deliberately survives the page. The
    // pop path (dismissPage -> composition disposal) never cleared that
    // focus, so the input session (cursor + keyboard) outlived the page
    // and was still attached when search was re-opened. Clear it at this
    // page's own dispose point: leaving search drops the focus and hides
    // the keyboard; a fresh entry starts unfocused, with no pre-placed
    // cursor.
    val focusManager = LocalFocusManager.current
    DisposableEffect(Unit) {
        onDispose { focusManager.clearFocus() }
    }
    if (model.searchQuery.isBlank()) {
        SearchDiscoveryPage(model, padding, open)
        return
    }
    Column(Modifier.padding(padding).fillMaxSize()) {
        // SearchFilters' SoftGlassHeaderTabs sample LocalToolbarBackdrop when the
        // advanced material is on. This body lives INSIDE the AppPage content that
        // the AppPage backdrop records, so sampling it here is a RenderNode
        // self-reference (infinite prepareTree recursion, RenderThread stack
        // overflow — the r10 search crash). Null it like the home tabs do (r7
        // precedent): the filter chips fall back to their solid tint, which over
        // this page's plain surface is visually equivalent.
        CompositionLocalProvider(LocalToolbarBackdrop provides null) {
            SearchFilters(model)
        }
        val hits = model.searchHits
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            when {
                model.searching && hits.isEmpty() -> item {
                    SearchHint(tr("category_search_searching", "正在搜索…"))
                }
                hits.isEmpty() -> item {
                    SearchHint(tr("category_search_empty", "没有找到匹配的音乐"))
                }
                else -> {
                    items(hits, key = { it.key }) { hit ->
                        val song = hit.song
                        if (song != null) {
                            SongRow(song, model, onClick = { model.openSearchHit(hit) })
                        } else {
                            SearchCategoryRow(hit) { model.openSearchHit(hit) }
                        }
                    }
                    if (model.searchHasMore) item {
                        Row(
                            Modifier.fillMaxWidth().clickable(onClick = model::loadMoreSearch)
                                .padding(horizontal = 4.dp, vertical = 14.dp),
                        ) {
                            Text(
                                text = tr("load_more", "加载更多"),
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val HOT_WORDS_PER_PAGE = 10

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchDiscoveryPage(model: AuraViewModel, padding: PaddingValues, open: (String) -> Unit) {
    LaunchedEffect(Unit) {
        model.loadHotSearch()
        if (model.kugouRecommended.isEmpty() || model.kugouRanks.isEmpty()) model.refreshKugou()
    }
    // Tapping a history word or a hot word runs the search and re-files the
    // word at the front of the history (md3's _searchFromKeyword behaviour).
    val pick: (String) -> Unit = { word ->
        model.search(word)
        model.recordSearchHistory(word)
    }
    var boardIndex by remember { mutableIntStateOf(0) }
    var hotPage by remember { mutableIntStateOf(0) }
    val boards = model.hotSearchBoards
    val board = boards.getOrNull(boardIndex.coerceIn(0, (boards.size - 1).coerceAtLeast(0)))
    val pageCount = board?.let { (it.keywords.size + HOT_WORDS_PER_PAGE - 1) / HOT_WORDS_PER_PAGE } ?: 0
    val page = if (pageCount > 0) hotPage % pageCount else 0
    val visibleWords = board?.keywords?.drop(page * HOT_WORDS_PER_PAGE)?.take(HOT_WORDS_PER_PAGE).orEmpty()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        if (model.searchHistory.isNotEmpty()) {
            item(key = "history") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SearchSectionHeader(tr("search_history", "搜索历史"), tr("clear", "清空")) {
                        model.clearSearchHistory()
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        model.searchHistory.forEach { word ->
                            SearchHistoryChip(
                                word,
                                onClick = { pick(word) },
                                onLongClick = { model.removeSearchHistory(word) },
                            )
                        }
                    }
                }
            }
        }
        item(key = "hot") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    boards.isEmpty() && model.hotSearchFailed -> SearchSectionHeader(
                        tr("search_hot", "热门搜索"), tr("retry", "重试"),
                    ) { model.loadHotSearch(force = true) }
                    pageCount > 1 -> SearchSectionHeader(
                        tr("search_hot", "热门搜索"), tr("search_hot_more", "换一批"),
                    ) { hotPage++ }
                    else -> SearchSectionHeader(tr("search_hot", "热门搜索"))
                }
                when {
                    boards.isEmpty() && model.hotSearchLoading -> Text(
                        text = tr("loading", "加载中"),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    boards.isEmpty() && model.hotSearchFailed -> Text(
                        text = tr("search_hot_failed", "热搜加载失败，点右上角重试"),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    board != null -> {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            boards.forEachIndexed { index, item ->
                                SearchBoardChip(item.name, index == boardIndex.coerceIn(0, (boards.size - 1).coerceAtLeast(0))) {
                                    boardIndex = index
                                    hotPage = 0
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                visibleWords.take(5).forEachIndexed { i, word ->
                                    HotWordRow(page * HOT_WORDS_PER_PAGE + i + 1, word) { pick(word) }
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                visibleWords.drop(5).forEachIndexed { i, word ->
                                    HotWordRow(page * HOT_WORDS_PER_PAGE + 5 + i + 1, word) { pick(word) }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (model.kugouRecommended.isNotEmpty()) {
            item(key = "recommended") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SearchSectionHeader(tr("recommended_playlists", "推荐歌单"), tr("view_all", "查看全部")) {
                        open("hot_playlists")
                    }
                    model.kugouRecommended.take(6).chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { playlist ->
                                SearchPlaylistCard(playlist, Modifier.weight(1f)) { model.openCloudPlaylist(playlist) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        if (model.kugouRanks.isNotEmpty()) {
            item(key = "ranks") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SearchSectionHeader(tr("search_charts", "排行榜"), tr("view_all", "查看全部")) {
                        open("rank_list")
                    }
                    model.kugouRanks.take(6).chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { rank ->
                                SearchRankCard(rank, Modifier.weight(1f)) { model.openKugouRank(rank) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/** Section title in the home page's group-title type style (title4 SemiBold,
 * as in DiscoverSectionTitle), with an optional trailing text action. */
@Composable
private fun SearchSectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.title4,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchHistoryChip(word: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Box(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(scheme.surfaceContainer)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = word,
            style = MiuixTheme.textStyles.body2,
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}

/** Board switch chip; the selected state is the app's neutral recipe from
 * the shared resolver — the exact source the home top tab strip and the
 * search filter tabs use — never a colour of its own. */
@Composable
private fun SearchBoardChip(name: String, active: Boolean, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val colors = resolveSoftGlassHeaderTabsColors(
        surface = scheme.surface,
        surfaceContainer = scheme.surfaceContainer,
        onSurface = scheme.onSurface,
    )
    Box(
        Modifier.clip(Capsule())
            .background(if (active) colors.selectedContainer else colors.surfaceTint)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = name,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            color = if (active) colors.selectedContent else colors.unselectedContent,
            maxLines = 1,
        )
    }
}

/** One numbered hot word (md3's 36dp row extent; ranks 1–3 in primary). */
@Composable
private fun HotWordRow(rank: Int, word: String, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$rank",
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.SemiBold,
            color = if (rank <= 3) scheme.primary else scheme.onSurfaceVariantSummary,
            modifier = Modifier.width(26.dp),
        )
        Text(
            text = word,
            style = MiuixTheme.textStyles.body1,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Two-column rank card for the landing page's tail charts section: the
 * playlist card's metrics, fed with a chart row. */
@Composable
private fun SearchRankCard(rank: KugouRank, modifier: Modifier, onClick: () -> Unit) {
    SeamlessCard(modifier = modifier, onClick = onClick) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(rank.artwork, Modifier.size(48.dp), cornerRadius = 10.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = rank.name,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Two-column playlist card (md3's shape: cover left, name right), built from
 * the home song row's metrics (SeamlessCard, 48dp artwork, 10dp corner).
 * The 排行榜 page's rank cards are this same card (r27): the (name,
 * artwork) overload at the bottom is the one implementation, and the
 * playlist / rank overloads only adapt their models onto it. */
@Composable
private fun SearchPlaylistCard(playlist: CloudPlaylist, modifier: Modifier, onClick: () -> Unit) {
    SearchPlaylistCard(playlist.name, playlist.artwork, modifier, onClick)
}

@Composable
private fun SearchPlaylistCard(rank: KugouRank, modifier: Modifier, onClick: () -> Unit) {
    SearchPlaylistCard(rank.name, rank.artwork, modifier, onClick)
}

@Composable
private fun SearchPlaylistCard(name: String, artwork: String, modifier: Modifier, onClick: () -> Unit) {
    SeamlessCard(modifier = modifier, onClick = onClick) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(artwork, Modifier.size(48.dp), cornerRadius = 10.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = name,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The 探索音乐 / 查看全部 destination: every recommended playlist, two per row. */
@Composable
internal fun SearchPlaylistsPage(model: AuraViewModel, padding: PaddingValues) {
    LaunchedEffect(Unit) {
        if (model.kugouRecommended.isEmpty()) model.refreshKugou()
    }
    val playlists = model.kugouRecommended
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (playlists.isEmpty()) {
            item { SearchHint(tr("no_recommended_playlists", "暂无推荐歌单")) }
        } else {
            items(playlists.chunked(2), key = { row -> row.first().id }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { playlist ->
                        SearchPlaylistCard(playlist, Modifier.weight(1f)) { model.openCloudPlaylist(playlist) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** The 排行榜 full page, opened from the search landing's tail charts
 * section （查看全部）. Since r27 it lays the ranks out as the 热门歌单
 * page's two-column card grid (SearchPlaylistCard, two per row) instead
 * of the rank group's single-column ArrowPreference rows — so the
 * constant 「酷狗音乐」 summary and the chevrons are gone here. Data and
 * navigation are unchanged: the same take(12) over model.kugouRanks in
 * the same order, each card opening model.openKugouRank. The home 排行
 * tab keeps the group form (KugouRanksGroup). */
@Composable
internal fun SearchRanksPage(model: AuraViewModel, padding: PaddingValues) {
    LaunchedEffect(Unit) {
        if (model.kugouRanks.isEmpty()) model.refreshKugou()
    }
    val ranks = model.kugouRanks.take(12)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (ranks.isEmpty()) {
            item { SearchHint(tr("no_rankings", "暂无排行榜")) }
        } else {
            items(ranks.chunked(2), key = { row -> row.first().id }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { rank ->
                        SearchPlaylistCard(rank, Modifier.weight(1f)) { model.openKugouRank(rank) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SearchHint(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.body1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 24.dp),
    )
}

/** Album/artist/lyrics hits: same row family as SongRow (artwork + title + subtitle). */
@Composable
private fun SearchCategoryRow(hit: MusicSearchHit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hit.artwork.isNotBlank()) {
            Artwork(hit.artwork, Modifier.padding(end = 12.dp).size(44.dp), cornerRadius = ListArtworkCornerRadius)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = hit.title,
                style = MiuixTheme.textStyles.body1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOf(hit.subtitle, searchCategoryLabel(hit.kind))
                .filter { it.isNotBlank() }.joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

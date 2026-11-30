// SPDX-License-Identifier: GPL-3.0-or-later
package com.sonara.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.Song
import com.sonara.app.ui.player.LocalSongGridMenu
import com.sonara.app.ui.player.SongGridMenuRequest
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Discover tabs of the home page （推荐 / 排行 / 电台）, fed by the Kugou cloud endpoints. */

/**
 * A home section header (r20): the section title with md3's trailing
 * ">" affordance that opens the section's full page. Type and color
 * stay Sonara's own section-title caliber — only the layout (title +
 * trailing chevron into a full page) follows md3.
 */
@Composable
private fun DiscoverSectionHeader(title: String, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen() }.padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MiuixTheme.textStyles.title4,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            "›",
            style = MiuixTheme.textStyles.title4,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun DiscoverSongRow(song: Song, model: AuraViewModel, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // r19 (item 4): the bare rows grew the same trailing pair the
    // library rows carry — a real favorite toggle (the shared heart
    // mechanism) and a ⋮ that opens the md3-style grid menu
    // (SongGridMenuSheet). The backdrop read mirrors SongRow: rows on
    // the home tabs sit under the r7 null-provider, so this is null
    // here and the sheet falls back to its opaque recipe.
    val revision = model.history.revision
    val favorite = model.isFavorite(song)
    val openGridMenu = LocalSongGridMenu.current
    val backdrop = LocalToolbarBackdrop.current
    SeamlessCard(modifier, onClick = onClick) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(song.artwork, Modifier.size(48.dp), cornerRadius = 10.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MiuixTheme.textStyles.body1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    song.artist,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { model.toggleFavorite(song) }, modifier = Modifier.size(36.dp)) {
                Image(
                    if (favorite) MiuixIcons.Regular.FavoritesFill else MiuixIcons.Regular.Favorites,
                    if (favorite) tr("unfavorite", "取消收藏") else tr("favorite", "收藏"),
                    Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(
                        if (favorite) FavoriteActiveColor else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    ),
                )
            }
            IconButton(onClick = { openGridMenu(SongGridMenuRequest(song, backdrop)) }, modifier = Modifier.size(36.dp)) {
                Image(
                    AuraMoreHorizontalIcon,
                    tr("more", "更多"),
                    Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
                )
            }
        }
    }
}

@Composable
internal fun HomeRecommendTab(model: AuraViewModel, padding: PaddingValues) {
    LaunchedEffect(Unit) {
        model.refreshHome()
        // kugouRecommended no longer renders on this tab (r20), but the
        // search landing prefetch reads it — keep the channel warm.
        if (model.kugouRecommended.isEmpty()) model.refreshKugou()
    }
    val daily = model.homeDaily
    val brush = model.homeBrush
    val listState = rememberLazyListState()
    // r18's top pin, unchanged in mechanism: the tab's data channels
    // land in waves and a later wave can insert a section above the
    // anchored first item, gluing the opening view to the bottom.
    // Re-pin to index 0 on every data change until the user's first
    // scroll releases the pin for good. With only two sections the
    // race is narrower than r18's four, but daily and the 刷歌 feed
    // still land independently, so the pin stays.
    var topPinReleased by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) topPinReleased = true
    }
    LaunchedEffect(daily.size, brush.size) {
        if (!topPinReleased && (daily.isNotEmpty() || brush.isNotEmpty())) {
            listState.scrollToItem(0)
        }
    }
    // r49: fillMaxSize (was fillMaxWidth) — the column fills the page
    // from the first frame so sections render at their final top
    // position while loading; see the pager's note in HomePage.
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // r20: the tab is exactly md3's two discover sections — 每日推荐
        // and 刷歌推荐 — each a header (title + ">" into the full page)
        // over its first four songs in the app's existing card rows.
        // The hero card, 大家都在听， 推荐歌曲 and 推荐歌单 sections
        // left this tab; their data channels are untouched (the hot
        // feed's channel stays in KugouApi, the playlist channel still
        // feeds the search landing prefetch above).
        // r38: the login-hint empty text may only render for a genuinely
        // logged-out user. Both sections are memory-only channels that
        // start empty on every cold start and land with refreshHome's
        // fetch, so the old unconditional branch showed a logged-in user
        // a "登录酷狗后…" message for the whole first load — a
        // logged-out look flashing on the first screen. Logged in +
        // still loading now renders nothing (neutral blank); the
        // sections pop in when their data lands, as before.
        if (daily.isEmpty() && brush.isEmpty() && model.kugouAccount == null) {
            item("empty") {
                Text(
                    tr("home_discover_empty", "登录酷狗后，这里会显示每日推荐与刷歌推荐"),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        }
        if (daily.isNotEmpty()) {
            item("daily_title") {
                DiscoverSectionHeader(tr("daily_recommend", "每日推荐")) { model.openHomeDaily() }
            }
            itemsIndexed(daily.take(4), key = { _, song -> "daily:${song.key}" }) { index, song ->
                DiscoverSongRow(song, model, Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { model.play(daily, index) }
            }
        }
        if (brush.isNotEmpty()) {
            item("brush_title") {
                DiscoverSectionHeader(tr("brush_recommend", "刷歌推荐")) { model.openHomeBrush() }
            }
            itemsIndexed(brush.take(4), key = { _, song -> "brush:${song.key}" }) { index, song ->
                DiscoverSongRow(song, model, Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { model.play(brush, index) }
            }
        }
    }
}

/**
 * The Kugou charts on the home 顶栏's 排行 tab. Until r29 this was a
 * single-column group of ArrowPreference rows (KugouRanksGroup, held by
 * this tab since r12); it now lays the same charts out as the 排行榜
 * page's two-column card grid — the shared [PlaylistCard], two per row,
 * so the group title, the constant 「酷狗音乐」 summary and the chevrons
 * are gone here too. Data and navigation are unchanged: the same
 * take(12) over model.kugouRanks in the same order, each card opening
 * [AuraViewModel.openKugouRank].
 *
 * r50: the grid's rows are individual LazyColumn items (the 排行榜
 * page's SearchRanksPage already emitted them this way). The whole
 * grid used to be ONE item holding a plain Column of all six rows, so
 * the pager's first composition of this tab composed and measured all
 * twelve cards in a single shot inside the swipe; per-row items let
 * the column compose and measure only the rows near the viewport and
 * prefetch the next row while scrolling, like every other list in the
 * app. Row spacing is unchanged — the column's own spacedBy(12.dp)
 * now separates the row items where the inner Column's did.
 */
@Composable
internal fun HomeRankingTab(model: AuraViewModel, padding: PaddingValues) {
    var showKugouLogin by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (model.kugouRanks.isEmpty()) model.refreshKugou() }
    val rankRows = model.kugouRanks.take(12).chunked(2)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rankRows.isNotEmpty()) {
            itemsIndexed(rankRows, key = { _, row -> "rankrow:${row.first().id}" }) { _, row ->
                Box(Modifier.padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { rank ->
                            PlaylistCard(rank, Modifier.weight(1f)) { model.openKugouRank(rank) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else if (model.kugouAccount == null) {
            item("ranks_empty") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    Group(tr("kugou_music", "酷狗音乐")) {
                        if (model.kugouFailed) Text(model.kugouMessage.ifBlank { tr("kugou_request_failed", "酷狗请求失败，请检查网络") }, Modifier.padding(20.dp))
                        else Preference(tr("kugou_login_required", "请先登录酷狗音乐")) { showKugouLogin = true }
                    }
                }
            }
        } else {
            item("ranks_empty") {
                Text(
                    tr("home_ranks_empty", "暂无榜单数据"),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        }
    }
    if (showKugouLogin) KugouLoginDialog(model) { showKugouLogin = false }
}

/**
 * The Kugou radios on the home 顶栏's 电台 tab. Until r42 this was a
 * single-column list of full-width rows (cover + name + one-line
 * description); it now lays the same radios out as the 排行 tab's
 * two-column card grid — the shared [PlaylistCard], two per row, so
 * the description line is gone here too, matching the rank cards.
 * Data and navigation are unchanged: the same model.kugouRadios in
 * the same order (no take() cap — the tab always showed every radio),
 * each card opening [AuraViewModel.openRadio].
 *
 * r50: per-row LazyColumn items instead of one item holding the whole
 * grid, same as the 排行 tab above (whose note has the reasoning).
 * The visible row gap stays the grid's 12.dp: it used to come from
 * the inner Column's spacedBy(12.dp), so the LazyColumn's own spacing
 * — 10.dp until now, inert while the grid was its only item — becomes
 * 12.dp to take over the same job between the row items.
 */
@Composable
internal fun HomeRadioTab(model: AuraViewModel, padding: PaddingValues) {
    LaunchedEffect(Unit) { model.refreshHome() }
    val radioRows = model.kugouRadios.chunked(2)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (radioRows.isEmpty()) {
            item("empty") {
                Text(
                    tr("home_radio_empty", "暂无电台数据"),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        } else {
            itemsIndexed(radioRows, key = { _, row -> "radiorow:${row.first().id}" }) { _, row ->
                Box(Modifier.padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { radio ->
                            PlaylistCard(radio, Modifier.weight(1f)) { model.openRadio(radio) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

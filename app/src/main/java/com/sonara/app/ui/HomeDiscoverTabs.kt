// SPDX-License-Identifier: GPL-3.0-or-later
package com.sonara.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Discover tabs of the home page （推荐 / 排行 / 电台）, fed by the Kugou cloud endpoints. */

@Composable
private fun DiscoverSectionTitle(title: String) {
    Text(
        title,
        style = MiuixTheme.textStyles.title4,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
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
                        if (favorite) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
        if (model.kugouRecommended.isEmpty()) model.refreshKugou()
    }
    val daily = model.homeDaily
    val hot = model.homeHot
    val playlists = model.kugouRecommended
    val listState = rememberLazyListState()
    // r18: pin the opening view to the top while the tab's data is still
    // landing. refreshHome and refreshKugou are separate channels and
    // race: when the playlists wave lands first it composes alone at
    // index 0, and the daily/hot wave then inserts its sections ABOVE
    // it — LazyList preserves the anchored first visible item, so the
    // page opened glued to the bottom （推荐歌单） section even though
    // nothing ever scrolled. Re-pin to index 0 on every data change
    // until the user's first scroll releases the pin for good.
    var topPinReleased by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) topPinReleased = true
    }
    LaunchedEffect(daily.size, hot.size, playlists.size) {
        if (!topPinReleased && (daily.isNotEmpty() || hot.isNotEmpty() || playlists.isNotEmpty())) {
            listState.scrollToItem(0)
        }
    }
    LazyColumn(
        Modifier.fillMaxWidth(),
        state = listState,
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (daily.isEmpty() && hot.isEmpty() && playlists.isEmpty()) {
            item("empty") {
                Text(
                    tr("home_discover_empty", "登录酷狗后，这里会显示每日推荐与热门歌曲"),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        }
        daily.firstOrNull()?.let { hero ->
            item("hero") {
                SeamlessCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), onClick = { model.play(daily, 0) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Artwork(hero.artwork, Modifier.size(84.dp), cornerRadius = 14.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                tr("home_daily_badge", "猜你喜欢 · 每日推荐"),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(hero.title, style = MiuixTheme.textStyles.title4, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                hero.artist,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (hot.isNotEmpty()) {
            item("hot_title") { DiscoverSectionTitle(tr("home_hot_title", "大家都在听")) }
            item("hot_pages") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(hot.chunked(3), key = { it.firstOrNull()?.key ?: "empty" }) { page ->
                        Column(Modifier.width(292.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            page.forEach { song ->
                                DiscoverSongRow(song, model, Modifier.fillMaxWidth()) { model.play(hot, hot.indexOf(song)) }
                            }
                        }
                    }
                }
            }
        }
        if (daily.size > 1) {
            item("daily_title") { DiscoverSectionTitle(tr("home_daily_title", "推荐歌曲")) }
            itemsIndexed(daily.drop(1), key = { _, song -> song.key }) { index, song ->
                DiscoverSongRow(song, model, Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { model.play(daily, index + 1) }
            }
        }
        if (playlists.isNotEmpty()) {
            item("playlists_title") { DiscoverSectionTitle(tr("home_playlists_title", "推荐歌单")) }
            item("playlists_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        SeamlessCard(Modifier.width(128.dp), onClick = { model.openCloudPlaylist(playlist) }) {
                            Column(Modifier.padding(10.dp)) {
                                Artwork(playlist.artwork, Modifier.size(108.dp), cornerRadius = 12.dp)
                                Spacer(Modifier.height(8.dp))
                                Text(playlist.name, style = MiuixTheme.textStyles.body2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The Kugou charts group, held by the home 顶栏's 排行 tab (r12). The rows
 * are the cloud hub's former charts rows verbatim — same model state, same
 * take(12), rows open the same rank detail via
 * [AuraViewModel.openKugouRank] — but rankings now have exactly one home:
 * the hub's own charts section was deleted in the same round.
 */
@Composable
internal fun KugouRanksGroup(model: AuraViewModel) {
    Group(tr("kugou_charts", "酷狗排行榜")) {
        model.kugouRanks.take(12).forEach { rank ->
            ArrowPreference(title = rank.name, summary = tr("kugou_music", "酷狗音乐"),
                onClick = { model.openKugouRank(rank) },
                startAction = { Artwork(rank.artwork, Modifier.padding(end = 12.dp).size(48.dp), cornerRadius = ListArtworkCornerRadius) })
        }
    }
}

@Composable
internal fun HomeRankingTab(model: AuraViewModel, padding: PaddingValues) {
    var showKugouLogin by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (model.kugouRanks.isEmpty()) model.refreshKugou() }
    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (model.kugouRanks.isNotEmpty()) {
            item("ranks") {
                Box(Modifier.padding(horizontal = 16.dp)) { KugouRanksGroup(model) }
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

@Composable
internal fun HomeRadioTab(model: AuraViewModel, padding: PaddingValues) {
    LaunchedEffect(Unit) { model.refreshHome() }
    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (model.kugouRadios.isEmpty()) {
            item("empty") {
                Text(
                    tr("home_radio_empty", "暂无电台数据"),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        }
        items(model.kugouRadios, key = { it.id }) { radio ->
            SeamlessCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), onClick = { model.openRadio(radio) }) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(radio.artwork, Modifier.size(48.dp), cornerRadius = 10.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(radio.name, style = MiuixTheme.textStyles.body1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (radio.description.isNotBlank()) {
                            Text(
                                radio.description,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

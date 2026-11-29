// SPDX-License-Identifier: GPL-3.0-or-later
package com.sonara.app.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.Song
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Discover tabs of the home page （推荐 / 排行榜 / 电台）, fed by the Kugou cloud endpoints. */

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
private fun DiscoverSongRow(song: Song, modifier: Modifier = Modifier, onClick: () -> Unit) {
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
    LazyColumn(
        Modifier.fillMaxWidth(),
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
                    items(hot.chunked(3)) { page ->
                        Column(Modifier.width(292.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            page.forEach { song ->
                                DiscoverSongRow(song, Modifier.fillMaxWidth()) { model.play(hot, hot.indexOf(song)) }
                            }
                        }
                    }
                }
            }
        }
        if (daily.size > 1) {
            item("daily_title") { DiscoverSectionTitle(tr("home_daily_title", "推荐歌曲")) }
            itemsIndexed(daily.drop(1), key = { _, song -> song.key }) { index, song ->
                DiscoverSongRow(song, Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { model.play(daily, index + 1) }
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

@Composable
internal fun HomeRankTab(model: AuraViewModel, padding: PaddingValues) {
    LaunchedEffect(Unit) { if (model.kugouRanks.isEmpty()) model.refreshKugou() }
    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (model.kugouRanks.isEmpty()) {
            item("empty") {
                Text(
                    tr("home_rank_empty", "暂无排行榜数据"),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        }
        items(model.kugouRanks, key = { it.id }) { rank ->
            SeamlessCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), onClick = { model.openKugouRank(rank) }) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(rank.artwork, Modifier.size(48.dp), cornerRadius = 10.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(rank.name, style = MiuixTheme.textStyles.body1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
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

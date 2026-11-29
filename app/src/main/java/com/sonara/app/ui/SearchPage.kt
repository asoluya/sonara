// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.MusicSearchHit
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Full-screen search page (r10 item 3). Replaces the HomeSearchOverlay: search is
 * a regular pushed page — DetailPage supplies the top bar (back arrow + title)
 * and, through its header slot, the PlaylistHeaderSearchBar capsule, the same
 * in-page search component the playlist/rank detail pages use. The search box
 * lives in that header; this body carries the scope/category filters and the
 * results, rendered with the detail pages' SongRow.
 */
@Composable
internal fun SearchPage(model: AuraViewModel, padding: PaddingValues) {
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
        val query = model.searchQuery
        val hits = model.searchHits
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            when {
                query.isBlank() -> item {
                    SearchHint(tr("category_search_start", "搜索本地与酷狗歌曲、歌手或专辑"))
                }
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
                                .padding(horizontal = 20.dp, vertical = 14.dp),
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

@Composable
private fun SearchHint(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.body1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
    )
}

/** Album/artist/lyrics hits: same row family as SongRow (artwork + title + subtitle). */
@Composable
private fun SearchCategoryRow(hit: MusicSearchHit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 6.dp),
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

// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonara.app.data.CloudPlaylist
import com.sonara.app.data.KugouRadio
import com.sonara.app.data.KugouRank
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Two-column playlist card (md3's shape: cover left, name right), built from
 * the home song row's metrics (SeamlessCard, 48dp artwork, 10dp corner).
 * One shared implementation for every two-column card grid: the 热门歌单
 * page and the 排行榜 page (r27), the home 排行 tab (r29) and the home
 * 电台 tab (r42). The (name, artwork) overload at the bottom is the one
 * implementation, and the playlist / rank / radio overloads only adapt
 * their models onto it. */
@Composable
internal fun PlaylistCard(playlist: CloudPlaylist, modifier: Modifier, onClick: () -> Unit) {
    PlaylistCard(playlist.name, playlist.artwork, modifier, onClick)
}

@Composable
internal fun PlaylistCard(rank: KugouRank, modifier: Modifier, onClick: () -> Unit) {
    PlaylistCard(rank.name, rank.artwork, modifier, onClick)
}

@Composable
internal fun PlaylistCard(radio: KugouRadio, modifier: Modifier, onClick: () -> Unit) {
    PlaylistCard(radio.name, radio.artwork, modifier, onClick)
}

@Composable
internal fun PlaylistCard(name: String, artwork: String, modifier: Modifier, onClick: () -> Unit) {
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

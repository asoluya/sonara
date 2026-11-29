package com.sonara.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「我的云盘」page (r12): the user's Kugou cloud-drive songs, loaded over
 * md3's data channel (/user/cloud) into [AuraViewModel.kugouCloudSongs].
 * Rows mirror the home discover rows; tapping plays the list from that
 * song through the shared playback path. Note: playback URL resolution
 * for cloud-drive files still goes through the generic Kugou resolver —
 * md3's dedicated /user/cloud/url fetch is not wired yet.
 */
@Composable
internal fun CloudDrivePage(model: AuraViewModel, padding: PaddingValues) {
    val songs = model.kugouCloudSongs
    LaunchedEffect(Unit) { model.loadKugouCloud() }
    LazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (songs.isEmpty()) {
            item("cloud_drive_empty") {
                EmptyState(
                    if (model.kugouCloudLoading) tr("loading", "正在加载…") else tr("cloud_drive_empty", "云盘暂无音乐"),
                    tr("cloud_drive_empty_hint", "在酷狗云盘中保存的音乐会出现在这里"),
                )
            }
        } else {
            itemsIndexed(songs, key = { _, song -> song.key }) { index, song ->
                SeamlessCard(Modifier.fillMaxWidth(), onClick = { model.play(songs, index) }) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Artwork(song.artwork, Modifier.size(48.dp), cornerRadius = 10.dp)
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(song.title, style = MiuixTheme.textStyles.body1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

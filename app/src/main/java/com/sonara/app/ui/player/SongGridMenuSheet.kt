package com.sonara.app.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.sonara.app.AuraViewModel
import com.sonara.app.data.Song
import com.sonara.app.ui.Artwork
import com.sonara.app.ui.FavoriteActiveColor
import com.sonara.app.ui.ListArtworkCornerRadius
import com.sonara.app.ui.tr
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.AddFolder
import top.yukonga.miuix.kmp.icon.extended.Album
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The md3-style grid song menu (r19 item 4), opened from the home
 * 推荐 rows' ⋮ button. The grouping follows md3's song menu — a
 * primary action row （收藏 / 下一首播放 / 添加到歌单 / 不感兴趣） and a
 * navigation row （查看歌手 / 查看专辑） — while the sheet material,
 * colors and typography are Sonara's own (the same neutral sheet
 * recipe as [SongActionsSheet]).
 *
 * Only actions with a real backend are present: favorites and play
 * next are the app's existing mechanisms, 添加到歌单 reuses
 * [SongPlaylistPicker] (local playlists, the same picker the list
 * menu uses), 不感兴趣 goes through Kugou's content blacklist
 * (/blacklist — see AuraViewModel.toggleSongDislike), and the
 * navigation cells reuse openSongArtist / openSongAlbum. md3's MV /
 * 评论 / 成绩单 / 曲谱 cells are deliberately absent: their server
 * routes exist in the vendored backend, but Sonara has no MV player
 * page, comments sheet, ranking sheet or sheet-music viewer to land
 * on (audited in R19.md item 4).
 */
internal data class SongGridMenuRequest(val song: Song, val backdrop: Backdrop?)
internal val LocalSongGridMenu = staticCompositionLocalOf<(SongGridMenuRequest) -> Unit> { {} }

@Composable
internal fun SongGridMenuSheet(
    model: AuraViewModel,
    request: SongGridMenuRequest,
    show: Boolean,
    dismiss: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val song = request.song
    val foreground = sheetForeground()
    val revision = model.history.revision
    val favorite = model.isFavorite(song)
    val disliked = model.isSongDisliked(song)
    var playlistOpen by remember(song.key) { mutableStateOf(false) }
    var playlistMounted by remember(song.key) { mutableStateOf(false) }
    LaunchedEffect(song.key) { model.refreshDislikeState() }

    @Composable
    fun RowScope.cell(icon: ImageVector, label: String, active: Boolean = false, enabled: Boolean = true, activeColor: Color = MiuixTheme.colorScheme.primary, onClick: () -> Unit) {
        val tint = when {
            !enabled -> foreground.copy(alpha = .35f)
            active -> activeColor
            else -> foreground
        }
        Column(
            Modifier.weight(1f).clickable(enabled = enabled, onClick = onClick).padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Image(icon, null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
            Text(
                label,
                fontSize = 12.sp,
                color = tint,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    OverlayBottomSheet(
        show = show, onDismissRequest = dismiss, onDismissFinished = onDismissFinished,
        modifier = Modifier.neutralSheetMaterial(request.backdrop),
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
        dragHandleColor = foreground.copy(alpha = .45f), allowDismiss = true,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(song.artwork, Modifier.size(58.dp), cornerRadius = ListArtworkCornerRadius)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(song.title, color = foreground, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(song.artist, song.album).filter(String::isNotBlank).joinToString(" · "),
                        color = foreground.copy(alpha = .68f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = foreground.copy(alpha = .14f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                cell(
                    if (favorite) MiuixIcons.Regular.FavoritesFill else MiuixIcons.Regular.Favorites,
                    if (favorite) tr("unfavorite", "取消收藏") else tr("favorite", "收藏"),
                    active = favorite,
                    activeColor = FavoriteActiveColor,
                ) { model.toggleFavorite(song) }
                cell(MiuixIcons.Regular.Layers, tr("play_next", "下一首播放")) { model.enqueueNext(song); dismiss() }
                cell(MiuixIcons.Regular.AddFolder, tr("add_to_playlist", "收藏到歌单")) { playlistMounted = true; playlistOpen = true }
                if (song.cloud) {
                    cell(
                        MiuixIcons.Regular.Hide,
                        if (disliked) tr("undo_dislike", "取消不感兴趣") else tr("dislike", "不感兴趣"),
                        active = disliked,
                    ) { model.toggleSongDislike(song); dismiss() }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                cell(
                    MiuixIcons.Regular.ContactsCircle, tr("view_artist", "查看歌手"),
                    enabled = !song.cloud || song.artistId > 0 || song.artist.isNotBlank(),
                ) { model.openSongArtist(song); dismiss() }
                cell(
                    MiuixIcons.Regular.Album, tr("view_album", "查看专辑"),
                    enabled = song.albumId > 0 || song.album.isNotBlank() || !song.cloud,
                ) { model.openSongAlbum(song); dismiss() }
                // Keep the navigation row's rhythm at four columns even
                // though it holds two cells (md3 groups are rows of ≤4).
                Column(Modifier.weight(1f)) {}
                Column(Modifier.weight(1f)) {}
            }
        }
    }
    if (playlistMounted) SongPlaylistPicker(model, song, playlistOpen, request.backdrop,
        dismiss = { playlistOpen = false }, onDismissFinished = { playlistMounted = false })
}

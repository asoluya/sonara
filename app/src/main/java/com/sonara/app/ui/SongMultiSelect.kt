// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.CloudPlaylistContent
import com.sonara.app.data.Song
import com.sonara.app.data.SongSort
import com.sonara.app.download.MusicDownloads
import com.sonara.app.playback.CloudQuality
import com.sonara.app.playback.StreamQuality
import com.sonara.app.ui.navigation.InteractiveHighlight
import com.sonara.app.ui.player.SheetActionRow
import com.sonara.app.ui.player.SheetItemPosition
import com.sonara.app.ui.player.cloudDownloadText
import com.sonara.app.ui.player.neutralSheetMaterial
import com.sonara.app.ui.player.qualityName
import com.sonara.app.ui.player.sheetForeground
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.FloatingToolbar
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.AddCircle
import top.yukonga.miuix.kmp.icon.extended.AddFolder
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.ConvertFile
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SongMultiSelectFloatingToolbar(
    visible: Boolean,
    hasTracks: Boolean,
    selectedCount: Int,
    showDownload: Boolean,
    downloadEnabled: Boolean,
    showDelete: Boolean,
    deleteAsHide: Boolean = false,
    busy: Boolean,
    bottomPadding: Dp,
    onSelectAll: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onClose: () -> Unit,
) {
    Box(Modifier.padding(bottom = bottomPadding)) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(SonaraMotion.fadeTween(180)) + scaleIn(SonaraMotion.smallSpring(), initialScale = .86f),
            exit = fadeOut(SonaraMotion.fadeTween(140)) + scaleOut(SonaraMotion.smallSpring(), targetScale = .9f),
        ) {
            GlassLyricFloatingToolbar {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        enabled = hasTracks && !busy,
                        onClick = onSelectAll,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            MiuixIcons.Regular.SelectAll,
                            tr("select_all", "全选"),
                            Modifier.size(24.dp),
                        )
                    }
                    if (showDownload) {
                        IconButton(
                            enabled = downloadEnabled && !busy,
                            onClick = onDownload,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                MiuixIcons.Regular.Download,
                                tr("download", "下载"),
                                Modifier.size(24.dp),
                            )
                        }
                    }
                    if (showDelete) {
                        IconButton(
                            enabled = selectedCount > 0 && !busy,
                            onClick = onDelete,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                if (deleteAsHide) MiuixIcons.Regular.Hide else MiuixIcons.Regular.Delete,
                                if (deleteAsHide) tr("block_song", "屏蔽该歌曲") else tr("delete", "删除"),
                                Modifier.size(24.dp),
                                tint = if (selectedCount > 0 && !busy) {
                                    Color(0xFFD32F2F)
                                } else {
                                    Color(0xFFD32F2F).copy(alpha = 0.38f)
                                },
                            )
                        }
                    }
                    IconButton(
                        enabled = selectedCount > 0 && !busy,
                        onClick = onAddToQueue,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            MiuixIcons.Regular.AddCircle,
                            tr("add_to_queue", "添加到播放队列"),
                            Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        enabled = selectedCount > 0 && !busy,
                        onClick = onAddToPlaylist,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            MiuixIcons.Regular.AddFolder,
                            tr("add_to_playlist", "收藏到歌单"),
                            Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        enabled = !busy,
                        onClick = onClose,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            MiuixIcons.Regular.Close,
                            tr("close", "关闭"),
                            Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Copied from HyperChanger's GlassLyricFloatingToolbar with Backdrop vibrancy + blur + lens. */
@Composable
internal fun GlassLyricFloatingToolbar(
    content: @Composable () -> Unit,
) {
    val backdrop = LocalToolbarBackdrop.current
    val animationScope = rememberCoroutineScope()
    val touchHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            radiusMultiplier = .4f,
            surfaceAlpha = 0f,
            falloffMultiplier = .25f,
        ) { size, offset ->
            Offset(
                offset.x.coerceIn(0f, size.width),
                offset.y.coerceIn(0f, size.height),
            )
        }
    }
    val surface = MiuixTheme.colorScheme.surfaceContainer
    val isLightTheme = surface.luminance() > .5f
    val tint = (if (isLightTheme) Color(0xFFF8F8F8) else surface).copy(alpha = .80f)
    val shadowColor = if (isLightTheme) Color.Gray else Color.Black
    val shape = RoundedCornerShape(50.dp)
    val glassModifier = if (backdrop != null && LocalAdvancedMaterialEnabled.current && isRuntimeShaderSupported()) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(3.dp.toPx())
                lens(12.dp.toPx(), 32.dp.toPx(), chromaticAberration = true)
            },
            highlight = { Highlight.Default.copy(alpha = .70f) },
            shadow = {
                Shadow.Default.copy(
                    radius = 12.dp,
                    color = shadowColor,
                    alpha = .35f,
                )
            },
            innerShadow = null,
            onDrawSurface = { drawRect(tint) },
        )
    } else {
        Modifier.clip(shape).background(tint)
    }
    FloatingToolbar(
        modifier = glassModifier
            .then(touchHighlight.gestureModifier)
            .then(touchHighlight.modifier),
        color = Color.Transparent,
        cornerRadius = 50.dp,
        shadowElevation = 0.dp,
        showDivider = false,
        content = content,
    )
}
@Composable
internal fun BatchDeleteConfirmDialog(
    show: Boolean,
    title: String,
    summary: String,
    confirmLabel: String,
    busy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    WindowDialog(
        show = show,
        title = title,
        summary = summary,
        titleTextAlign = TextAlign.Start,
        summaryTextAlign = TextAlign.Start,
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassDialogButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                enabled = !busy,
            ) {
                Text(tr("cancel", "取消"))
            }
            GlassDialogButton(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                enabled = !busy,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(if (busy) tr("saving", "正在保存…") else confirmLabel)
            }
        }
    }
}


@Composable
private fun BatchQualityOptionRow(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    expressive: com.sonara.app.ui.player.PlayerExpressiveColors?,
    foreground: Color,
    position: SheetItemPosition,
    onClick: () -> Unit,
) {
    if (expressive != null || LocalAppUiStyle.current == AppUiStyle.ONE) {
        SheetActionRow(
            icon = MiuixIcons.Regular.Download,
            title = title,
            summary = if (selected) tr("current_default_quality", "当前默认音质") else null,
            enabled = enabled,
            expressive = expressive,
            position = position,
            onClick = onClick,
        )
    } else {
        BasicComponent(
            title = title,
            summary = if (selected) tr("current_default_quality", "当前默认音质") else null,
            titleColor = BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
            summaryColor = BasicComponentColors(foreground.copy(alpha = .68f), foreground.copy(alpha = .3f)),
            startAction = {
                Image(
                    MiuixIcons.Regular.Download,
                    null,
                    Modifier.padding(end = 14.dp).size(22.dp),
                    colorFilter = ColorFilter.tint(foreground),
                )
            },
            insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            enabled = enabled,
            onClick = onClick,
        )
    }
}

@Composable
internal fun BatchPlaylistPickerSheet(
    model: AuraViewModel,
    songs: List<Song>,
    show: Boolean,
    backdrop: Backdrop?,
    dismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onCompleted: () -> Unit,
) {
    val context = LocalContext.current
    val foreground = sheetForeground()
    val revision = model.history.revision
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var createOpen by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val localSongs = remember(songs) { songs.filter { !it.cloud } }
    val cloudSongs = remember(songs) { songs.filter { it.cloud } }
    val isCloudMode = cloudSongs.isNotEmpty() && localSongs.isEmpty()

    val expressive = if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        LocalAuraExpressiveScheme.current?.toPlayerExpressiveColors()
    } else null
    val sheetModifier = if (expressive != null) {
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Modifier.clip(sheetShape).background(expressive.surfaceContainerLow, sheetShape)
    } else {
        Modifier.neutralSheetMaterial(backdrop)
    }

    OverlayBottomSheet(
        show = show,
        title = if (isCloudMode) tr("add_to_cloud_playlist", "收藏到云端歌单") else tr("add_to_local_playlist", "添加到本地歌单"),
        onDismissRequest = { if (!busy) dismiss() },
        onDismissFinished = onDismissFinished,
        modifier = sheetModifier,
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
        allowDismiss = !busy,
        dragHandleColor = expressive?.dragHandleColor ?: foreground.copy(alpha = .45f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            if (isCloudMode) {
                Text(
                    tr("cloud_playlist_add_unsupported", "云端歌曲暂不支持收藏到歌单"),
                    Modifier.padding(20.dp),
                    color = foreground.copy(alpha = .68f),
                )
            } else {
                val localPlaylists = remember(revision) { model.history.playlists() }
                localPlaylists.forEach { playlist ->
                    val tracks = model.songs.filter { it.key in playlist.songKeys }
                    BasicComponent(
                        title = playlist.name,
                        summary = "${tracks.size} ${tr("song_count", "首歌曲")}",
                        titleColor = BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                        summaryColor = BasicComponentColors(foreground.copy(alpha = .68f), foreground.copy(alpha = .3f)),
                        startAction = {
                            Artwork(
                                tracks.firstOrNull()?.artwork.orEmpty(),
                                Modifier.padding(end = 12.dp).size(44.dp),
                                cornerRadius = ListArtworkCornerRadius,
                            )
                        },
                        onClick = {
                            model.addSongsToLocalPlaylist(playlist.id, localSongs)
                            Toast.makeText(
                                context,
                                tr("added_to_playlist_count", "已添加到歌单（%d 首）").format(localSongs.size),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onCompleted()
                            dismiss()
                        },
                    )
                }
                if (localPlaylists.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = foreground.copy(alpha = .12f))
                }
                BasicComponent(
                    title = tr("new_playlist", "新建歌单"),
                    titleColor = BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                    startAction = {
                        Image(
                            MiuixIcons.Regular.Add,
                            null,
                            Modifier.padding(end = 12.dp).size(22.dp),
                            colorFilter = ColorFilter.tint(foreground),
                        )
                    },
                    onClick = {
                        newPlaylistName = ""
                        createOpen = true
                    },
                )
            }
            if (busy) Text(tr("saving", "正在保存…"), Modifier.padding(20.dp), color = foreground)
            if (failed) Text(tr("playlist_add_failed", "添加失败，请点击歌单重试"), Modifier.padding(20.dp), color = foreground)
        }
    }

    WindowDialog(
        createOpen,
        title = tr("new_playlist", "新建歌单"),
        titleTextAlign = TextAlign.Start,
        onDismissRequest = { createOpen = false },
    ) {
        AuraTextField(
            newPlaylistName,
            { newPlaylistName = it },
            singleLine = true,
            label = tr("playlist_name", "歌单名称"),
            modifier = Modifier.fillMaxWidth(),
        )
        GlassDialogButton(
            onClick = {
                model.createLocalPlaylistWithSongs(newPlaylistName, localSongs)
                createOpen = false
                Toast.makeText(
                    context,
                    tr("added_to_playlist_count", "已添加到歌单（%d 首）").format(localSongs.size),
                    Toast.LENGTH_SHORT,
                ).show()
                onCompleted()
                dismiss()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            enabled = newPlaylistName.isNotBlank(),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text(tr("create", "创建"))
        }
    }
}

@Composable
internal fun PlaylistToolbarMenu(
    model: AuraViewModel,
    isLocalUserPlaylist: Boolean,
    cloud: CloudPlaylistContent?,
    isDailyCollection: Boolean,
    tracks: List<Song>,
    sortOrder: SongSort,
    onAddSongs: () -> Unit,
    onEnterMultiSelect: () -> Unit,
    onSelectSort: (SongSort) -> Unit,
) {
    val iconColor = MiuixTheme.colorScheme.onSurface
    var menuOpen by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val colors = glassDropdownColors()
    fun dismiss() {
        sortExpanded = false
        menuOpen = false
    }
    fun select(action: () -> Unit) {
        if (!menuOpen || pendingAction != null) return
        pendingAction = action
        dismiss()
    }
    val items = listOf(
        if (isLocalUserPlaylist) {
            DropdownItem(
                tr("add_songs", "添加歌曲"),
                icon = { modifier -> Image(MiuixIcons.Regular.Add, null, modifier.size(22.dp), colorFilter = ColorFilter.tint(iconColor)) },
            )
        } else {
            DropdownItem(
                tr("refresh", "刷新"),
                icon = { modifier -> Image(MiuixIcons.Regular.Refresh, null, modifier.size(22.dp), colorFilter = ColorFilter.tint(iconColor)) },
            )
        },
        DropdownItem(
            tr("shuffle", "随机播放"),
            icon = { modifier -> Image(MiuixIcons.Regular.ConvertFile, null, modifier.size(22.dp), colorFilter = ColorFilter.tint(iconColor)) },
        ),
        DropdownItem(
            tr("multi_select", "多选"),
            icon = { modifier -> Image(MiuixIcons.Regular.SelectAll, null, modifier.size(22.dp), colorFilter = ColorFilter.tint(iconColor)) },
        ),
        DropdownItem(
            tr("sort", "排序"),
            icon = { modifier -> Image(MiuixIcons.Regular.Sort, null, modifier.size(22.dp), colorFilter = ColorFilter.tint(iconColor)) },
        ),
    )
    Box {
        GlassToolbarIconButton(AuraMoreHorizontalIcon, tr("more", "更多")) {
            if (pendingAction == null) {
                if (menuOpen) dismiss() else menuOpen = true
            }
        }
        GlassDropdownPopup(
            entries = emptyList(),
            show = menuOpen,
            onDismiss = ::dismiss,
            onBack = { if (sortExpanded) sortExpanded = false else dismiss() },
            onDismissFinished = {
                val action = pendingAction
                pendingAction = null
                action?.invoke()
            },
            dropdownColors = colors,
            backdrop = LocalToolbarBackdrop.current,
            maxHeight = 440.dp,
            horizontalOffset = 0.dp,
            trailingScreenInset = 12.dp,
            growFromAnchor = true,
        ) {
            Column(Modifier.width(200.dp).verticalScroll(rememberScrollState())) {
                items.forEachIndexed { index, item ->
                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) {
                        DropdownImpl(
                            item = item,
                            optionSize = items.size,
                            index = index,
                            isSelected = false,
                            dropdownColors = colors,
                            enabled = menuOpen,
                            hasSubmenu = false,
                            isFirst = index == 0,
                            isLast = index == items.lastIndex && !sortExpanded,
                            onSelectedIndexChange = {
                                when (index) {
                                    0 -> select {
                                        when {
                                            isLocalUserPlaylist -> onAddSongs()
                                            cloud != null -> if (!cloud.loading) model.refreshCloudSongs()
                                            else -> model.refreshLibrary()
                                        }
                                    }
                                    1 -> select {
                                        if (tracks.isNotEmpty()) {
                                            model.playCollection(tracks, shuffle = true, content = cloud)
                                        }
                                    }
                                    2 -> select(onEnterMultiSelect)
                                    else -> sortExpanded = !sortExpanded
                                }
                            },
                        )
                    }
                }
                AnimatedVisibility(
                    visible = sortExpanded,
                    modifier = Modifier.fillMaxWidth(),
                    enter = expandVertically(SonaraMotion.standardSpring(), expandFrom = Alignment.Top) +
                        fadeIn(SonaraMotion.fadeTween(240)) + scaleIn(SonaraMotion.standardSpring(), initialScale = .9f, transformOrigin = TransformOrigin(.5f, 0f)),
                    exit = shrinkVertically(SonaraMotion.standardSpring(), shrinkTowards = Alignment.Top) +
                        fadeOut(SonaraMotion.fadeTween(200)) + scaleOut(SonaraMotion.standardSpring(), targetScale = .9f, transformOrigin = TransformOrigin(.5f, 0f)),
                ) {
                    val blur by transition.animateFloat(transitionSpec = { SonaraMotion.fadeTween(240) }, label = "playlistSortOptionsBlur") { state ->
                        if (state == EnterExitState.Visible) 0f else 10f
                    }
                    Column(
                        Modifier.fillMaxWidth().graphicsLayer {
                            val radius = blur.dp.toPx()
                            renderEffect = if (radius > .01f) BlurEffect(radius, radius, TileMode.Decal) else null
                        },
                    ) {
                        SongSort.entries.forEachIndexed { index, sort ->
                            key(sort) {
                                Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) {
                                    DropdownImpl(
                                        item = DropdownItem(songSortLabel(sort)),
                                        optionSize = SongSort.entries.size,
                                        index = index,
                                        isSelected = sortOrder == sort,
                                        dropdownColors = colors,
                                        enabled = menuOpen && sortExpanded,
                                        isFirst = false,
                                        isLast = index == SongSort.entries.lastIndex,
                                        onSelectedIndexChange = { select { onSelectSort(sort) } },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

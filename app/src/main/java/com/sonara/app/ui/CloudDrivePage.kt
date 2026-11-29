package com.sonara.app.ui

import android.content.Intent
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.CloudUploadStatus
import com.sonara.app.data.CloudUploadTask
import com.sonara.app.data.Song
import com.sonara.app.ui.player.neutralSheetMaterial
import com.sonara.app.ui.player.sheetForeground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.UploadCloud
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「我的云盘」page (r12): the user's Kugou cloud-drive songs, loaded over
 * md3's data channel (/user/cloud) into [AuraViewModel.kugouCloudSongs].
 * Rows mirror the home discover rows; tapping plays the list from that
 * song through the shared playback path. Playback resolves cloud-drive
 * files through the dedicated /user/cloud/url channel first (r19, see
 * KugouApi.cloudUrlBlocking), with the generic resolver as fallback.
 *
 * r19 adds md3's upload flow: an upload menu （从音乐库选择 / 上传文件夹 /
 * 匹配官方曲库 toggle) feeding the ViewModel's serial upload queue, and a
 * queue sheet with per-task progress and failures. The menu layout
 * follows md3's; the components and materials are Sonara's own.
 */
@Composable
internal fun CloudDrivePage(model: AuraViewModel, padding: PaddingValues) {
    val songs = model.kugouCloudSongs
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadKugouCloud() }

    var menuMounted by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var pickerMounted by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    var queueMounted by remember { mutableStateOf(false) }
    var queueOpen by remember { mutableStateOf(false) }
    var folderConfirm by remember { mutableStateOf<List<Song>?>(null) }
    var folderName by remember { mutableStateOf("") }
    var folderBytes by remember { mutableStateOf(0L) }
    var folderScanning by remember { mutableStateOf(false) }

    fun openQueue() {
        queueMounted = true
        queueOpen = true
    }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        folderScanning = true
        scope.launch {
            val found = runCatching { model.scanCloudUploadFolder(uri) }.getOrDefault(emptyList())
            folderScanning = false
            if (found.isEmpty()) {
                Toast.makeText(context, tr("cloud_upload_folder_empty", "该文件夹内没有音频文件"), Toast.LENGTH_SHORT).show()
            } else {
                folderName = folderDisplayName(uri)
                folderBytes = withContext(Dispatchers.IO) { found.sumOf { contentSize(context, it.uri) } }
                folderConfirm = found
            }
        }
    }

    LazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("cloud_drive_actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SeamlessCard(Modifier.weight(1f), onClick = { menuMounted = true; menuOpen = true }) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(MiuixIcons.Regular.UploadCloud, null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.primary))
                        Text(tr("cloud_upload", "上传"), style = MiuixTheme.textStyles.body1, modifier = Modifier.padding(start = 10.dp))
                    }
                }
                val tasks = model.cloudUploadTasks
                SeamlessCard(Modifier.weight(1f), onClick = { openQueue() }) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(MiuixIcons.Regular.Refresh, null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.primary))
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(tr("cloud_upload_queue", "上传队列"), style = MiuixTheme.textStyles.body1)
                            if (tasks.isNotEmpty()) {
                                Text(
                                    "${tr("cloud_upload_success", "成功")} ${model.cloudUploadSuccessCount} · ${tr("cloud_upload_failed_count", "失败")} ${model.cloudUploadFailedCount} · ${tr("cloud_upload_waiting", "等待")} ${model.cloudUploadWaitingCount}",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (songs.isEmpty()) {
            item("cloud_drive_empty") {
                EmptyState(
                    if (model.kugouCloudLoading) tr("loading", "正在加载…") else tr("cloud_drive_empty", "云盘暂无音乐"),
                    tr("cloud_drive_empty_hint", "在酷狗云盘中保存的音乐会出现在这里，也可以点上方「上传」添加本地歌曲"),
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

    if (menuMounted) {
        CloudUploadMenuSheet(
            model = model,
            show = menuOpen,
            dismiss = { menuOpen = false },
            onDismissFinished = { if (!menuOpen) menuMounted = false },
            onPickLibrary = { pickerMounted = true; pickerOpen = true },
            onPickFolder = { folderLauncher.launch(null) },
        )
    }
    if (pickerMounted) {
        CloudUploadPickerSheet(
            model = model,
            show = pickerOpen,
            dismiss = { pickerOpen = false },
            onDismissFinished = { if (!pickerOpen) pickerMounted = false },
            onEnqueued = { openQueue() },
        )
    }
    if (queueMounted) {
        CloudUploadQueueSheet(
            model = model,
            show = queueOpen,
            dismiss = { queueOpen = false },
            onDismissFinished = { if (!queueOpen) queueMounted = false },
        )
    }
    if (folderScanning) {
        WindowDialog(show = true, title = tr("cloud_upload_scanning", "正在扫描文件夹…"), onDismissRequest = {}) {}
    }
    WindowDialog(
        show = folderConfirm != null,
        title = tr("cloud_upload_folder_title", "上传「%s」？").format(folderName),
        onDismissRequest = { folderConfirm = null },
    ) {
        val found = folderConfirm.orEmpty()
        Text(
            tr("cloud_upload_folder_summary", "共找到 %d 个音频文件%s，将加入上传队列逐个上传。").format(
                found.size,
                if (folderBytes > 0) "（${tr("cloud_upload_folder_size", "约")} ${formatCloudBytes(folderBytes)}）" else "",
            ) + "\n" + tr("cloud_upload_folder_match_state", "匹配官方曲库：%s（可在上传菜单或队列面板中切换）。").format(
                if (model.cloudUploadMatchEnabled) tr("cloud_upload_on", "开") else tr("cloud_upload_off", "关"),
            ),
            style = MiuixTheme.textStyles.body1,
        )
        GlassDialogButton(
            onClick = {
                val added = model.enqueueFolderSongsForCloudUpload(found)
                folderConfirm = null
                Toast.makeText(
                    context,
                    if (added > 0) tr("cloud_upload_enqueued", "已加入上传队列 %d 首").format(added)
                    else tr("cloud_upload_already_queued", "音频文件已在队列中"),
                    Toast.LENGTH_SHORT,
                ).show()
                if (added > 0) openQueue()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) { Text(tr("cloud_upload_join_queue", "加入队列")) }
        GlassDialogButton(
            onClick = { folderConfirm = null },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) { Text(tr("cancel", "取消")) }
    }
}

/** The upload menu (md3's sheet): two entry rows plus the match toggle. */
@Composable
private fun CloudUploadMenuSheet(
    model: AuraViewModel,
    show: Boolean,
    dismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onPickLibrary: () -> Unit,
    onPickFolder: () -> Unit,
) {
    val backdrop = LocalDialogBackdrop.current
    val foreground = sheetForeground()
    OverlayBottomSheet(
        show = show,
        title = tr("cloud_upload", "上传"),
        onDismissRequest = dismiss,
        onDismissFinished = onDismissFinished,
        modifier = Modifier.neutralSheetMaterial(backdrop),
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            ArrowPreference(
                title = tr("cloud_upload_from_library", "从音乐库选择"),
                summary = tr("cloud_upload_from_library_summary", "上传已扫描的本地歌曲，支持多选"),
                titleColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                summaryColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground.copy(alpha = .68f), foreground.copy(alpha = .3f)),
                startAction = { Image(MiuixIcons.Regular.Music, null, Modifier.padding(end = 14.dp).size(24.dp), colorFilter = ColorFilter.tint(foreground)) },
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                onClick = { dismiss(); onPickLibrary() },
            )
            ArrowPreference(
                title = tr("cloud_upload_from_folder", "上传文件夹"),
                summary = tr("cloud_upload_from_folder_summary", "选择文件夹，音频文件全部加入上传队列"),
                titleColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                summaryColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground.copy(alpha = .68f), foreground.copy(alpha = .3f)),
                startAction = { Image(MiuixIcons.Regular.Folder, null, Modifier.padding(end = 14.dp).size(24.dp), colorFilter = ColorFilter.tint(foreground)) },
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                onClick = { dismiss(); onPickFolder() },
            )
            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), thickness = 0.75.dp, color = foreground.copy(alpha = .14f))
            SwitchPreference(
                title = tr("cloud_upload_match", "匹配官方曲库"),
                summary = tr("cloud_upload_match_summary", "上传前按文件哈希匹配，命中后显示官方歌名、歌手与歌词"),
                checked = model.cloudUploadMatchEnabled,
                onCheckedChange = { model.updateCloudUploadMatchEnabled(it) },
                titleColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                summaryColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground.copy(alpha = .68f), foreground.copy(alpha = .3f)),
            )
        }
    }
}

/** Multi-select picker over the scanned local library (md3's local-song picker, as a checkbox sheet). */
@Composable
private fun CloudUploadPickerSheet(
    model: AuraViewModel,
    show: Boolean,
    dismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onEnqueued: () -> Unit,
) {
    val backdrop = LocalDialogBackdrop.current
    val foreground = sheetForeground()
    val context = LocalContext.current
    val localSongs = remember(model.songs) { model.songs.filter { !it.cloud } }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    OverlayBottomSheet(
        show = show,
        title = tr("cloud_upload_pick_songs", "选择本地歌曲上传"),
        onDismissRequest = dismiss,
        onDismissFinished = onDismissFinished,
        modifier = Modifier.neutralSheetMaterial(backdrop),
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            if (localSongs.isEmpty()) {
                Text(tr("cloud_upload_no_local", "暂无本地歌曲"), Modifier.padding(20.dp), color = foreground.copy(alpha = .68f))
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(localSongs, key = { it.key }) { song ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                selected = if (song.key in selected) selected - song.key else selected + song.key
                            }.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(song.artwork, Modifier.size(44.dp), cornerRadius = 8.dp)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(song.title, style = MiuixTheme.textStyles.body1, color = foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, style = MiuixTheme.textStyles.body2, color = foreground.copy(alpha = .68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            AuraCheckbox(
                                checked = song.key in selected,
                                onCheckedChange = {
                                    selected = if (song.key in selected) selected - song.key else selected + song.key
                                },
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        val batch = localSongs.filter { it.key in selected }
                        val added = model.enqueueLocalSongsForCloudUpload(batch)
                        val skipped = batch.size - added
                        Toast.makeText(
                            context,
                            when {
                                added > 0 && skipped > 0 -> tr("cloud_upload_enqueued_skipped", "已加入 %d 首，%d 首已在队列中").format(added, skipped)
                                added > 0 -> tr("cloud_upload_enqueued", "已加入上传队列 %d 首").format(added)
                                else -> tr("cloud_upload_already_queued_songs", "所选歌曲已在队列中")
                            },
                            Toast.LENGTH_SHORT,
                        ).show()
                        selected = emptySet()
                        dismiss()
                        if (added > 0) onEnqueued()
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    enabled = selected.isNotEmpty(),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) { Text(tr("cloud_upload_selected", "上传已选 %d 首").format(selected.size)) }
            }
        }
    }
}

/** The upload queue sheet: counts, overall progress, per-task rows, batch actions. */
@Composable
private fun CloudUploadQueueSheet(
    model: AuraViewModel,
    show: Boolean,
    dismiss: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val backdrop = LocalDialogBackdrop.current
    val foreground = sheetForeground()
    val tasks = model.cloudUploadTasks
    val doneBytes = tasks.sumOf { it.uploaded }
    val totalBytes = tasks.sumOf { it.total }
    val overall = if (totalBytes > 0) (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val current = model.cloudUploadCurrentTask
    OverlayBottomSheet(
        show = show,
        title = tr("cloud_upload_queue", "上传队列"),
        onDismissRequest = dismiss,
        onDismissFinished = onDismissFinished,
        modifier = Modifier.neutralSheetMaterial(backdrop),
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                "${tr("cloud_upload_success", "成功")} ${model.cloudUploadSuccessCount} · ${tr("cloud_upload_failed_count", "失败")} ${model.cloudUploadFailedCount} · ${tr("cloud_upload_waiting", "等待")} ${model.cloudUploadWaitingCount}",
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MiuixTheme.textStyles.body2,
                color = foreground.copy(alpha = .68f),
            )
            CloudProgressBar(overall, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            Text(
                when {
                    current == null -> tr("cloud_upload_idle", "队列空闲")
                    current.matching -> tr("cloud_upload_matching_now", "匹配中：%s").format(current.title)
                    current.status == CloudUploadStatus.UPLOADING -> tr("cloud_upload_uploading_now", "上传中：%s").format(current.title)
                    else -> tr("cloud_upload_preparing_now", "准备上传：%s").format(current.title)
                },
                Modifier.padding(horizontal = 20.dp),
                style = MiuixTheme.textStyles.body2,
                color = foreground.copy(alpha = .68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            SwitchPreference(
                title = tr("cloud_upload_match", "匹配官方曲库"),
                summary = tr("cloud_upload_match_summary", "上传前按文件哈希匹配，命中后显示官方歌名、歌手与歌词"),
                checked = model.cloudUploadMatchEnabled,
                onCheckedChange = { model.updateCloudUploadMatchEnabled(it) },
                titleColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                summaryColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground.copy(alpha = .68f), foreground.copy(alpha = .3f)),
            )
            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), thickness = 0.75.dp, color = foreground.copy(alpha = .14f))
            if (tasks.isEmpty()) {
                Text(tr("cloud_upload_queue_empty", "暂无上传任务"), Modifier.padding(20.dp), color = foreground.copy(alpha = .68f))
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(tasks, key = { it.uri }) { task ->
                        CloudUploadTaskRow(task, onRetry = { model.retryCloudUpload(task) })
                    }
                }
            }
            if (model.cloudUploadFailedCount > 0) {
                ArrowPreference(
                    title = tr("cloud_upload_retry_failed", "重试全部失败"),
                    titleColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                    startAction = { Image(MiuixIcons.Regular.Refresh, null, Modifier.padding(end = 14.dp).size(24.dp), colorFilter = ColorFilter.tint(foreground)) },
                    insideMargin = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    onClick = { model.retryFailedCloudUploads() },
                )
            }
            if (model.cloudUploadWaitingCount > 0) {
                ArrowPreference(
                    title = tr("cloud_upload_cancel_waiting", "取消全部等待"),
                    titleColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                    startAction = { Image(MiuixIcons.Regular.Close, null, Modifier.padding(end = 14.dp).size(24.dp), colorFilter = ColorFilter.tint(foreground)) },
                    insideMargin = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    onClick = { model.cancelWaitingCloudUploads() },
                )
            }
            if (tasks.any { it.status == CloudUploadStatus.SUCCESS || it.status == CloudUploadStatus.FAILED }) {
                ArrowPreference(
                    title = tr("cloud_upload_clear_finished", "清除已完成"),
                    titleColor = top.yukonga.miuix.kmp.basic.BasicComponentColors(foreground, foreground.copy(alpha = .35f)),
                    startAction = { Image(MiuixIcons.Regular.Delete, null, Modifier.padding(end = 14.dp).size(24.dp), colorFilter = ColorFilter.tint(foreground)) },
                    insideMargin = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    onClick = { model.clearFinishedCloudUploads() },
                )
            }
        }
    }
}

@Composable
private fun CloudUploadTaskRow(task: CloudUploadTask, onRetry: () -> Unit) {
    val foreground = sheetForeground()
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(task.title, style = MiuixTheme.textStyles.body1, color = foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (task.artist.isNotBlank()) {
                    Text(task.artist, style = MiuixTheme.textStyles.body2, color = foreground.copy(alpha = .68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (task.status == CloudUploadStatus.FAILED) {
                IconButton(onClick = onRetry) {
                    Image(MiuixIcons.Regular.Refresh, tr("cloud_upload_retry", "重试"), Modifier.size(20.dp), colorFilter = ColorFilter.tint(foreground))
                }
            }
        }
        val statusText = when (task.status) {
            CloudUploadStatus.WAITING -> tr("cloud_upload_waiting", "等待")
            CloudUploadStatus.UPLOADING -> when {
                task.matching -> tr("cloud_upload_matching", "匹配中…")
                task.instant -> tr("cloud_upload_instant", "秒传")
                task.progress != null -> tr("cloud_upload_uploading_pct", "上传中 %d%%").format((task.progress!! * 100).toInt())
                else -> tr("cloud_upload_uploading", "上传中…")
            }
            CloudUploadStatus.SUCCESS -> tr("cloud_upload_done", "成功") +
                if (task.matched) " · " + tr("cloud_upload_matched", "已匹配官方曲库") else ""
            CloudUploadStatus.FAILED -> tr("cloud_upload_failed", "失败") +
                (task.error?.takeIf { it.isNotBlank() }?.let { "：$it" } ?: "")
        }
        Text(statusText, style = MiuixTheme.textStyles.body2, color = foreground.copy(alpha = .68f))
        if (task.status == CloudUploadStatus.UPLOADING && task.progress != null) {
            CloudProgressBar(task.progress!!, Modifier.padding(top = 6.dp))
        }
    }
}

/** Slim progress track (the app has no shared progress-bar component). */
@Composable
private fun CloudProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val foreground = sheetForeground()
    Box(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(foreground.copy(alpha = .18f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(MiuixTheme.colorScheme.primary))
    }
}

/** Display name for a picked SAF tree: its document path's last segment. */
private fun folderDisplayName(treeUri: android.net.Uri): String {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrDefault("")
    val name = docId.substringAfterLast('/').substringAfterLast(':')
    return name.ifBlank { tr("cloud_upload_folder_fallback", "所选文件夹") }
}

/** Content size of a content:// or file uri via the SIZE column; 0 when unknown. */
private fun contentSize(context: android.content.Context, uriText: String): Long {
    val uri = android.net.Uri.parse(uriText)
    if (uri.scheme == "file" || uriText.startsWith("/")) {
        return runCatching { java.io.File(uri.path ?: uriText).length() }.getOrDefault(0L)
    }
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)
}

/** md3's size caliber: B/KB/MB/GB with two decimals above bytes. */
private fun formatCloudBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.2f KB".format(bytes / 1024.0)
    bytes < 1024 * 1024 * 1024 -> "%.2f MB".format(bytes / 1024.0 / 1024.0)
    else -> "%.2f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
}

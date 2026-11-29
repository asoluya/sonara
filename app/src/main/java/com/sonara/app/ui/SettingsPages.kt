package com.sonara.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.CloudAccount
import com.sonara.app.data.HomeBannerTarget
import com.sonara.app.data.LibraryFilter
import com.sonara.app.data.NAVIGATION_OFFSET_DP_RANGE
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun SettingsPage(model: AuraViewModel, padding: PaddingValues, open: (String) -> Unit) {
    val value = model.settings.value
    LazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Group(tr("appearance", "外观")) {
                Preference(tr("theme_color", "主题与颜色")) { open("theme") }
                val navOptions = listOf(
                    tr("nav_hyper", "HyperOS 悬浮导航栏"),
                    tr("nav_harmony", "HarmonyOS 悬浮导航栏"),
                    tr("nav_liquid", "液态玻璃导航栏"),
                    tr("nav_material", "Material 导航栏"),
                    tr("nav_one", "One UI 导航栏"),
                )
                val navValues = listOf("hyper_os_floating", "harmony_os_floating", "liquid_glass", "material", "one")
                GlassDropdownPreference(tr("navigation_style", "底部导航栏样式"),
                    navOptions,
                    navValues.indexOf(value.navigation).coerceAtLeast(0),
                    backdrop = LocalToolbarBackdrop.current) { index -> model.updateSettings { it.copy(navigation = navValues[index]) } }
                BlurAnimatedVisibility(visible = value.navigation !in setOf("material", "one"), label = "nav-material-setting") {
                    Preference(tr("nav_material_title", "底部导航栏材质参数调整")) { open("navigation_material") }
                }
                SliderPreference(tr("nav_vertical_offset", "底部导航栏垂直偏移"), value.navigationOffsetDp.toFloat(),
                    NAVIGATION_OFFSET_DP_RANGE.first.toFloat()..NAVIGATION_OFFSET_DP_RANGE.last.toFloat(),
                    "${value.navigationOffsetDp} dp", steps = NAVIGATION_OFFSET_DP_RANGE.last - NAVIGATION_OFFSET_DP_RANGE.first - 1,
                    defaultValue = 0f, centerValue = 0f) { offset ->
                    model.updateSettings { it.copy(navigationOffsetDp = offset.roundToInt()) }
                }
                GlassDropdownPreference(tr("navigation_labels", "底部导航栏标签显示方式"),
                    listOf(tr("icons_and_text", "图标和文本"), tr("icons_only", "仅图标"), tr("text_only", "仅文本")),
                    listOf("icon_and_text", "icon_only", "text_only").indexOf(value.labels).coerceAtLeast(0), backdrop = LocalToolbarBackdrop.current) { index ->
                    model.updateSettings { it.copy(labels = listOf("icon_and_text", "icon_only", "text_only")[index]) }
                }
                SwitchPreference(tr("predictive_back", "预测性返回动画"), checked = value.predictive, onCheckedChange = { checked -> model.updateSettings { it.copy(predictive = checked) } })
                SliderPreference(tr("back_maximum", "预测性返回动画最大进度"), value.maxBackProgress, .1f..1f,
                    "${(value.maxBackProgress * 100).roundToInt()}%", value.predictive, steps = 89, defaultValue = .9f) { progress -> model.updateSettings { it.copy(maxBackProgress = progress) } }
                SwitchPreference(
                    title = tr("adapt_irregular_covers", "适配不规则封面"),
                    summary = tr("adapt_irregular_covers_summary", "非 1:1 比例的封面将按原图比例自适应容器尺寸，不再强制裁剪为正方形"),
                    checked = value.adaptIrregularCovers,
                    onCheckedChange = { checked -> model.updateSettings { it.copy(adaptIrregularCovers = checked) } },
                )
            }
        }
        item {
            Group(tr("features", "功能")) {
                SwitchPreference(tr("disable_cloud", "关闭所有云端功能"),
                    tr("disable_cloud_summary", "开启后隐藏并关闭酷狗音乐等所有云端功能，成为纯本地播放器"),
                    checked = value.cloudDisabled, onCheckedChange = { checked -> model.updateSettings { it.copy(cloudDisabled = checked) } })
                BlurAnimatedVisibility(visible = !value.cloudDisabled, label = "cloud-settings-entry") {
                    Preference(tr("cloud", "云端")) { open("cloud_settings") }
                }
                Preference(tr("local", "本地")) { open("local_settings") }
                Preference(tr("artist_and_album", "艺术家与专辑")) { open("artist_album_settings") }
                GlassDropdownPreference(tr("select_language", "选择语言"), listOf(tr("chinese", "简体中文"), tr("english", "English")),
                    if (value.language == "en") 1 else 0, backdrop = LocalToolbarBackdrop.current) { index ->
                    model.updateSettings { it.copy(language = if (index == 0) "zh" else "en") }; I18n.language = model.settings.value.language
                }
                val llmState by model.app.llmTranslation.state.collectAsState()
                Preference(
                    tr("llm_translation", "大模型翻译"),
                    summary = if (llmState.enabled) {
                        llmState.activeModel().ifBlank { tr("llm_translation_enabled_summary", "使用兼容大模型智能翻译歌词") }
                    } else null,
                ) { open("llm_translation") }
            }
        }
        item {
            Group(tr("playback", "播放")) {
                Preference(tr("audio_effects", "音效")) { open("audio_effects") }
                Preference(tr("now_playing_page", "正在播放界面")) { open("now_playing_settings") }
                Preference(tr("audio_settings", "音频")) { open("audio_settings") }
                val cutoutRingState by model.app.cutoutRing.state.collectAsState()
                Preference(
                    title = tr("cutout_ring", "挖孔光环"),
                    summary = if (cutoutRingState.enabled) {
                        when (cutoutRingState.content) {
                            com.sonara.app.data.CutoutRingContent.SONG_PROGRESS -> tr("cutout_ring_content_progress", "歌曲进度")
                            com.sonara.app.data.CutoutRingContent.VOLUME -> tr("cutout_ring_content_volume", "媒体音量")
                            com.sonara.app.data.CutoutRingContent.AUDIO_LEVEL -> tr("cutout_ring_content_audio_level", "音频律动")
                            com.sonara.app.data.CutoutRingContent.SLEEP_TIMER -> tr("cutout_ring_content_sleep_timer", "睡眠定时")
                        }
                    } else null,
                ) { open("cutout_ring") }
                if (com.sonara.app.rear.RearScreenDevice.isSupported()) {
                    Preference(tr("rear_screen", "背屏")) { open("rear_screen") }
                }
            }
        }
        item {
            Group(tr("information", "信息")) {
                Preference(tr("about", "关于")) { open("about") }
                Preference(tr("software_update", "软件更新")) { open("software_update") }
                Preference(tr("donate", "捐赠")) { open("donate") }
            }
        }
    }
}

@Composable
internal fun BlacklistDialog(model: AuraViewModel, close: () -> Unit) {
    val context = LocalContext.current
    var folders by remember { mutableStateOf(model.settings.value.blacklist) }
    var confirmClear by remember { mutableStateOf(false) }
    var folderError by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("")
            val path = id.substringAfter(':', "")
            val volume = id.substringBefore(':').let { if (it == "primary") "external_primary" else it.lowercase() }
            if (path.isNotBlank() && uri.authority == "com.android.externalstorage.documents") {
                folders = folders + "$volume:${LibraryFilter.normalize(path)}"
                saved = false
                folderError = ""
            } else folderError = tr("unsupported_folder", "请选择手机或存储卡中的音乐文件夹")
        }
    }
    WindowDialog(true, title = tr("blacklist", "黑名单"), summary = tr("blacklist_summary", "媒体库中将会隐藏黑名单文件夹中的内容"),
        titleTextAlign = TextAlign.Start, summaryTextAlign = TextAlign.Start, onDismissRequest = close) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
            if (folders.isEmpty()) item { Text(tr("blacklist_empty", "尚未添加文件夹"), color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(vertical = 18.dp)) }
            items(folders.sorted()) { folder ->
                val volume = folder.substringBefore(':', "")
                val path = folder.substringAfter(':', folder)
                val storage = if (volume == "external_primary") tr("internal_storage", "内部存储") else tr("storage_card", "存储卡")
                BasicComponent(title = path, summary = storage, onClick = {}, endActions = {
                    IconButton(onClick = { folders = folders - folder; saved = false }) { Text("×") }
                })
            }
        }
        if (folderError.isNotBlank()) Text(folderError, color = MiuixTheme.colorScheme.error, style = MiuixTheme.textStyles.body2)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ confirmClear = true }, Modifier.weight(1f), enabled = folders.isNotEmpty()) { Text(tr("clear", "清空")) }
            GlassDialogButton({ picker.launch(null) }, Modifier.weight(1f)) { Text(tr("add", "添加")) }
        }
        GlassDialogButton({ model.updateSettings { it.copy(blacklist = folders) }; saved = true }, Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.buttonColorsPrimary()) {
            Text(if (saved) tr("saved", "已保存") else tr("save", "保存"))
        }
        GlassDialogButton({ model.updateSettings { it.copy(blacklist = folders) }; close() }, Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(tr("done", "完成")) }
    }
    WindowDialog(confirmClear, title = tr("clear_blacklist", "清空黑名单？"), summary = tr("clear_blacklist_summary", "保存后，这些文件夹中的音乐将重新出现在媒体库"), onDismissRequest = { confirmClear = false }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ confirmClear = false }, Modifier.weight(1f)) { Text(tr("cancel", "取消")) }
            GlassDialogButton({ folders = emptySet(); saved = false; confirmClear = false }, Modifier.weight(1f)) { Text(tr("clear", "清空")) }
        }
    }
}

@Composable
fun ThemePage(model: AuraViewModel, padding: PaddingValues) {
    val value = model.settings.value
    DisposableEffect(Unit) { onDispose { model.settings.previewColor = null } }
    val colorIds = listOf("system", "cover") + colorPresets.map { it.first } + "custom"
    val colorNames = listOf(tr("follow_system", "跟随系统"), tr("follow_cover", "跟随封面")) + colorPresets.map { tr("color_${it.first}", it.second) } + tr("custom", "自定义")
    LazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Group(tr("theme", "主题")) {
                val styleOptions = listOf(tr("style_hyper", "Hyper"), tr("style_material", "Material"), tr("style_one", "One"))
                val styleValues = listOf("hyper", "material", "one")
                GlassDropdownPreference(tr("interface_style", "界面风格"), styleOptions,
                    styleValues.indexOf(value.uiStyle).coerceAtLeast(0), backdrop = LocalToolbarBackdrop.current) { index ->
                    model.updateSettings { it.copy(uiStyle = styleValues[index]) }
                }
                GlassDropdownPreference(tr("theme_mode", "主题模式"), listOf(tr("follow_system", "跟随系统"), tr("light_mode", "浅色模式"), tr("dark_mode", "深色模式")),
                    listOf("system", "light", "dark").indexOf(value.theme).coerceAtLeast(0), backdrop = LocalToolbarBackdrop.current) { index ->
                    model.updateSettings { it.copy(theme = listOf("system", "light", "dark")[index]) }
                }
                SwitchPreference(
                    tr("disable_advanced_material", "关闭高级材质"),
                    tr("disable_advanced_material_summary", "开启后，玻璃、流光等高级材质（包括关于界面）自动回退为纯色"),
                    value.disableAdvancedMaterial,
                ) { checked -> model.updateSettings { it.copy(disableAdvancedMaterial = checked) } }
            }
        }
        item {
            Group(tr("colors", "颜色")) {
                val extractionModes = listOf(
                    com.sonara.app.data.ColorExtractionMode.OFF,
                    com.sonara.app.data.ColorExtractionMode.OKLAB,
                    com.sonara.app.data.ColorExtractionMode.MONET,
                )
                val extractionLabels = listOf(
                    tr("color_extraction_off", "关闭"),
                    tr("color_extraction_oklab", "Oklab 颜色"),
                    tr("color_extraction_monet", "Monet 颜色"),
                )
                GlassDropdownPreference(
                    tr("color_extraction_mode", "取色模式"),
                    extractionLabels,
                    extractionModes.indexOf(value.colorExtractionMode).coerceAtLeast(0),
                    backdrop = LocalToolbarBackdrop.current,
                ) { index ->
                    val nextMode = extractionModes[index]
                    if (nextMode == com.sonara.app.data.ColorExtractionMode.OFF) {
                        model.settings.previewColor = null
                    }
                    model.updateSettings { it.copy(colorExtractionMode = nextMode) }
                }
                AnimatedVisibility(value.dynamicColorEnabled,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = .96f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .96f)) {
                    Column {
                        GlassDropdownPreference(tr("color_theme", "颜色主题"), colorNames, colorIds.indexOf(value.color).coerceAtLeast(0), backdrop = LocalToolbarBackdrop.current) { index ->
                            model.settings.previewColor = null
                            model.updateSettings { it.copy(color = colorIds[index]) }
                        }
                        GlassDropdownPreference(tr("palette", "调色盘"), listOf(tr("palette_tonal", "柔和彩调"), tr("palette_neutral", "中性"), tr("palette_vibrant", "鲜艳"),
                            tr("palette_expressive", "丰富表现"), tr("palette_rainbow", "彩虹"), tr("palette_fruit", "水果沙拉"), tr("palette_mono", "单色"), tr("palette_fidelity", "保真"), tr("palette_content", "内容")),
                            value.palette.coerceIn(0, 8), backdrop = LocalToolbarBackdrop.current) { index -> model.updateSettings { it.copy(palette = index) } }
                        AnimatedVisibility(value.colorExtractionMode == com.sonara.app.data.ColorExtractionMode.MONET,
                            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = .96f),
                            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .96f)) {
                            GlassDropdownPreference(tr("color_spec", "色彩规范"), listOf(tr("spec_2021", "经典（2021）"), tr("spec_2025", "丰富表现（2025）")),
                                value.colorSpec.coerceIn(0, 1), backdrop = LocalToolbarBackdrop.current) { index -> model.updateSettings { it.copy(colorSpec = index) } }
                        }
                        AnimatedVisibility(value.color == "custom",
                            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = .96f),
                            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .96f)) {
                            ThemeSeedColorPreference(tr("choose_color", "选择颜色"), model.settings.previewColor ?: value.customColor,
                                onPreviewColor = { model.settings.previewColor = it },
                                onDismissPreview = { model.settings.previewColor = null },
                                onColorChange = { color -> model.updateSettings { it.copy(customColor = color, color = "custom") } })
                        }
                    }
                }
            }
        }
        if (value.colorExtractionMode == com.sonara.app.data.ColorExtractionMode.MONET && value.colorSpec == 1) item {
            SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(16.dp)) {
                Text(tr("spec_summary", "2025 规范适用于柔和彩调、中性、鲜艳和丰富表现，其余调色盘使用 2021 规范。"), style = MiuixTheme.textStyles.body2)
            }
        }
    }

}





/** 云端设置二级页面，按「通用 / 酷狗音乐」分页承载全部云端相关配置。 */
@Composable
fun CloudSettingsPage(
    model: AuraViewModel,
    padding: PaddingValues,
    selectedTab: Int,
    open: (String) -> Unit,
) {
    var showKugouLogin by remember { mutableStateOf(false) }
    LazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (selectedTab) {
            0 -> cloudGeneralItems(model)
            else -> kugouCloudItems(model) { showKugouLogin = true }
        }
    }
    if (showKugouLogin) KugouLoginDialog(model) { showKugouLogin = false }
}

private fun LazyListScope.kugouCloudItems(model: AuraViewModel, loginKugou: () -> Unit) {
    val kugouAccount = model.kugouAccount
    if (kugouAccount == null) item(key = "kugou_login") {
        SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
            Preference(tr("kugou_qr_login", "酷狗音乐扫码登录"), tr("kugou_qr_login_summary", "使用酷狗音乐 App 扫码，无需配置服务器")) {
                loginKugou()
            }
        }
    }
    if (kugouAccount != null) item(key = "kugou_account") {
        Group(tr("account", "账号")) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(kugouAccount.avatar, Modifier.size(60.dp), circular = true)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(kugouAccount.nickname)
                    if (kugouAccount.userId > 0L) Text("酷狗 ${kugouAccount.userId}", style = MiuixTheme.textStyles.body2)
                }
            }
            Preference(tr("logout", "退出登录")) { model.logoutKugou() }
        }
    }
    item(key = "kugou_checkin") {
        Group(tr("kugou_checkin_group", "概念版签到")) {
            SwitchPreference(
                title = tr("kugou_auto_checkin", "自动签到"),
                checked = model.settings.value.kugouAutoCheckIn,
                onCheckedChange = { enabled -> model.updateSettings { it.copy(kugouAutoCheckIn = enabled) } },
            )
            val lastDate = model.app.kugou.lastCheckInDate()
            val lastStatus = model.app.kugou.lastCheckInStatus()
            Text(
                text = if (lastDate.isBlank()) tr("kugou_checkin_never", "上次签到：暂无记录")
                else "${tr("kugou_last_checkin", "上次签到")}：$lastDate · ${kugouCheckInStatusText(lastStatus)}",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
    if (model.kugouMessage.isNotBlank()) item(key = "kugou_message") {
        Text(model.kugouMessage, color = MiuixTheme.colorScheme.primary, modifier = Modifier.padding(16.dp))
    }
}

private fun LazyListScope.cloudGeneralItems(model: AuraViewModel) {
    item(key = "cloud_general_cache") {
        Group(tr("cache_and_traffic", "流量与缓存")) {
            val cellularOptions = listOf(
                com.sonara.app.playback.StreamQuality.STANDARD,
                com.sonara.app.playback.StreamQuality.HIGHER,
                com.sonara.app.playback.StreamQuality.HIGH,
                com.sonara.app.playback.StreamQuality.LOSSLESS,
                null,
            )
            val cellularLabels = listOf(
                tr("quality_standard", "标准"),
                tr("quality_higher", "较高"),
                tr("quality_high", "极高"),
                tr("quality_lossless", "无损"),
                tr("cellular_quality_follow", "跟随默认音质"),
            )
            val defaultQualityOptions = com.sonara.app.playback.StreamQuality.entries
            GlassDropdownPreference(
                title = tr("default_quality", "默认音质"),
                items = defaultQualityOptions.map { com.sonara.app.ui.player.qualityName(it) },
                selectedIndex = defaultQualityOptions.indexOf(model.cloudQuality).coerceAtLeast(0),
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeCloudQuality(defaultQualityOptions[index])
            }
            GlassDropdownPreference(
                title = tr("cellular_quality", "移动网络音质"),
                items = cellularLabels,
                selectedIndex = cellularOptions.indexOf(model.cellularQuality).coerceAtLeast(0),
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeCellularQuality(cellularOptions[index])
            }
            SwitchPreference(
                title = tr("wifi_only_motion_cover", "仅在 Wi-Fi 下加载动态封面"),
                summary = tr("wifi_only_motion_cover_summary", "避免使用移动数据时下载大体积动态封面视频"),
                checked = model.wifiOnlyMotionCover,
                onCheckedChange = model::changeWifiOnlyMotionCover,
            )
            val cacheOptions = com.sonara.app.playback.PlaybackPreferences.AUDIO_CACHE_LIMIT_OPTIONS_MB
            val cacheLabels = cacheOptions.map { mb -> if (mb >= 1024) "${mb / 1024} GB" else "$mb MB" }
            GlassDropdownPreference(
                title = tr("audio_cache_limit", "音频缓存上限"),
                items = cacheLabels,
                selectedIndex = cacheOptions.indexOf(model.audioCacheMaxMb).coerceAtLeast(2),
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeAudioCacheMaxMb(cacheOptions[index])
            }
            CloudCachePreference(model)
        }
    }
}




fun openUrl(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

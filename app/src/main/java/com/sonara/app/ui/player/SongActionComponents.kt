package com.sonara.app.ui.player

import android.content.SharedPreferences
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.Song
import com.sonara.app.data.qqMid
import com.sonara.app.download.MusicDownloads
import com.sonara.app.playback.*
import com.sonara.app.ui.*
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun sheetForeground(): Color = when (LocalAppUiStyle.current) {
    AppUiStyle.ONE -> Color(rememberActiveOneUiPalette().text)
    else -> if (MiuixTheme.colorScheme.surface.luminance() > .5f) Color(0xFF191919) else Color.White
}

/** Same sampling and edge light as glass dialogs, with a neutral surface in either theme. */
@Composable
internal fun Modifier.neutralSheetMaterial(backdrop: Backdrop?): Modifier {
    if (LocalAppUiStyle.current == AppUiStyle.ONE) {
        val palette = rememberActiveOneUiPalette()
        val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        return clip(shape).background(Color(palette.card), shape)
    }
    val light = MiuixTheme.colorScheme.surface.luminance() > .5f
    val solidSurface = if (light) Color(0xFFF5F5F5) else Color(0xFF202022)
    val tint = solidSurface.copy(alpha = .80f)
    val shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
    return if (backdrop == null || !LocalAdvancedMaterialEnabled.current) {
        clip(shape).background(if (!LocalAdvancedMaterialEnabled.current) solidSurface else tint, shape)
    } else drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = { vibrancy(); blur(8.dp.toPx()); lens(14.dp.toPx(), 22.dp.toPx(), chromaticAberration = true) },
        highlight = { Highlight.Default.copy(alpha = .55f) },
        onDrawSurface = { drawRect(tint) },
    )
}

internal fun streamQuality(stream: StreamInfo?): CloudQuality? {
    stream ?: return null
    val quality = StreamQuality.entries.firstOrNull { it.level == stream.level } ?: return null
    return CloudQuality(quality, AudioDetails(stream.codec, stream.sampleRate, stream.bits, stream.bitrate))
}

internal enum class SheetItemPosition { SINGLE, TOP, MIDDLE, BOTTOM }

private fun sheetGroupShape(position: SheetItemPosition): RoundedCornerShape = when (position) {
    SheetItemPosition.SINGLE -> RoundedCornerShape(22.dp)
    SheetItemPosition.TOP -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    SheetItemPosition.MIDDLE -> RoundedCornerShape(6.dp)
    SheetItemPosition.BOTTOM -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
}

@Composable
internal fun SheetActionRow(
    icon: ImageVector,
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    expressive: PlayerExpressiveColors? = null,
    position: SheetItemPosition = SheetItemPosition.SINGLE,
    isDropdown: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val errorColor = MiuixTheme.colorScheme.error
    if (expressive != null) {
        val disabledAlpha = if (enabled) 1f else .38f
        val iconContainerColor = if (destructive) errorColor.copy(alpha = 0.14f * disabledAlpha) else expressive.secondaryContainer.copy(alpha = disabledAlpha)
        val iconTint = if (destructive) errorColor.copy(alpha = disabledAlpha) else expressive.onSecondaryContainer.copy(alpha = disabledAlpha)
        val titleTextColor = if (destructive) errorColor.copy(alpha = disabledAlpha) else expressive.onSurface.copy(alpha = disabledAlpha)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(sheetGroupShape(position))
                .background(expressive.surfaceContainer)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    colorFilter = ColorFilter.tint(iconTint),
                )
            }
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                Text(
                    text = title,
                    color = titleTextColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        color = expressive.secondaryInk.copy(alpha = disabledAlpha),
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val arrowTint = expressive.onSurfaceVariant.copy(alpha = if (enabled) .75f else .35f)
            if (isDropdown) {
                DropdownArrowEndAction(arrowTint)
            } else if (!destructive) {
                Image(
                    imageVector = MiuixIcons.Basic.ArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(DropdownDefaults.ArrowSize),
                    colorFilter = ColorFilter.tint(arrowTint),
                )
            }
        }
        return
    }
    if (LocalAppUiStyle.current == AppUiStyle.ONE) {
        val palette = rememberActiveOneUiPalette()
        val disabledAlpha = if (enabled) 1f else .42f
        val iconContainerColor = if (destructive) errorColor.copy(alpha = 0.14f * disabledAlpha) else Color(palette.chip).copy(alpha = disabledAlpha)
        val iconTint = if (destructive) errorColor.copy(alpha = disabledAlpha) else Color(palette.onChip).copy(alpha = disabledAlpha)
        val titleTextColor = if (destructive) errorColor.copy(alpha = disabledAlpha) else Color(palette.text).copy(alpha = disabledAlpha)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    colorFilter = ColorFilter.tint(iconTint),
                )
            }
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                Text(
                    text = title,
                    color = titleTextColor,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        color = Color(palette.subText).copy(alpha = disabledAlpha),
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val arrowTint = Color(palette.subText).copy(alpha = if (enabled) .75f else .35f)
            if (isDropdown) {
                DropdownArrowEndAction(arrowTint)
            } else if (!destructive) {
                Image(
                    imageVector = MiuixIcons.Basic.ArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(DropdownDefaults.ArrowSize),
                    colorFilter = ColorFilter.tint(arrowTint),
                )
            }
        }
        return
    }
    val foreground = sheetForeground()
    val resolvedTitleColor = if (destructive) errorColor else foreground
    val resolvedIconColor = if (destructive) errorColor else foreground
    BasicComponent(
        title = title,
        summary = summary,
        titleColor = BasicComponentColors(resolvedTitleColor, resolvedTitleColor.copy(alpha = .35f)),
        summaryColor = BasicComponentColors(foreground.copy(alpha = .68f), foreground.copy(alpha = .3f)),
        startAction = { Image(icon, null, Modifier.padding(end = 14.dp).size(24.dp), colorFilter = ColorFilter.tint(resolvedIconColor)) },
        endActions = {
            if (isDropdown) DropdownArrowEndAction(foreground.copy(alpha = .7f))
        },
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        onClick = onClick,
        enabled = enabled,
    )
}

@Composable
internal fun SheetDropdown(
    icon: ImageVector,
    title: String,
    summary: String,
    backdrop: Backdrop?,
    entry: DropdownEntry,
    expressive: PlayerExpressiveColors? = null,
    position: SheetItemPosition = SheetItemPosition.SINGLE,
) {
    GlassIconDropdownMenu(entry, backdrop, trigger = { toggle, enabled ->
        SheetActionRow(
            icon = icon,
            title = title,
            summary = summary,
            enabled = enabled,
            expressive = expressive,
            position = position,
            isDropdown = true,
            onClick = toggle,
        )
    })
}


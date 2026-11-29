// SPDX-License-Identifier: AGPL-3.0-or-later
// Ported from HyperChanger MainActivity.kt; renderer retained.
package com.sonara.app.ui
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.sonara.app.ui.navigation.NavigationMaterial
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import kotlin.math.roundToInt

internal data class SoftGlassHeaderTabsColors(
    val surfaceTint: Color,
    val selectedContainer: Color,
    val selectedContent: Color,
    val unselectedContent: Color,
)

internal fun resolveSoftGlassHeaderTabsColors(
    surface: Color,
    surfaceContainer: Color,
    onSurface: Color,
    selectionOpacity: Int = 100,
): SoftGlassHeaderTabsColors {
    val dark = surface.luminance() < .5f
    // r13: the app's neutral selection recipe — the one the home top tab
    // strip and the bottom bar's pill have used since r12: a translucent
    // neutral fill (white α.18 in dark, black α.08 in light) scaled by the
    // shared material's selectionOpacity, no coloured outline, and the
    // selected label in plain content colour. The old recipe lerped the
    // container and the pill toward primary, which painted these bars
    // Material blue against the rest of the app.
    val selectedBase = if (dark) Color.White.copy(alpha = .18f) else Color.Black.copy(alpha = .08f)
    return SoftGlassHeaderTabsColors(
        surfaceTint = surfaceContainer,
        selectedContainer = selectedBase.copy(
            alpha = (selectedBase.alpha * selectionOpacity / 100f).coerceIn(0f, 1f),
        ),
        selectedContent = if (dark) Color.White else Color.Black,
        unselectedContent = onSurface.copy(alpha = .72f),
    )
}

@Composable
internal fun SoftGlassHeaderTabs(
    tabs: List<String>,
    selected: Int,
    material: NavigationMaterial? = null,
    onSelected: (Int) -> Unit,
) = SoftGlassHeaderTabs(tabs, selected, 1f, material = material, onSelected = onSelected)

@Composable
internal fun SoftGlassHeaderTabs(
    tabs: List<String>,
    selected: Int,
    widthScale: Float,
    finalWidthScale: Float = 1f,
    scrollable: Boolean = false,
    material: NavigationMaterial? = null,
    onSelected: (Int) -> Unit,
) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            OneUiSegmentedTabs(
                tabs = tabs,
                selected = selected,
                scrollable = scrollable,
                onSelected = onSelected,
            )
            return
        }
        AppUiStyle.MATERIAL, AppUiStyle.HYPER -> Unit
    }
    val backdrop = LocalToolbarBackdrop.current
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val colorStyle = LocalAppInterfaceStyle.current == AppInterfaceStyle.COLOR
    val glassSpec = material?.let {
        resolveFloatingGlassMaterialSpec(it, dark, colorStyle)
    }
    val colors = resolveSoftGlassHeaderTabsColors(
        surface = scheme.surface,
        surfaceContainer = scheme.surfaceContainer,
        onSurface = scheme.onSurface,
        selectionOpacity = material?.selectionOpacity ?: 100,
    )
    val surfaceTint = colors.surfaceTint
    val shape = remember { Capsule() }
    val advancedMaterial = LocalAdvancedMaterialEnabled.current
    val glass = if (advancedMaterial && backdrop != null && isRuntimeShaderSupported()) Modifier.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            if (glassSpec != null) {
                blur(glassSpec.blurRadius.toPx())
                lens(
                    glassSpec.refractionHeight.toPx(),
                    glassSpec.refractionAmount.toPx(),
                    depthEffect = glassSpec.depthEffect,
                    chromaticAberration = glassSpec.chromaticAberration,
                )
            } else {
                blur(3.dp.toPx())
                lens(10.dp.toPx(), 24.dp.toPx(), depthEffect = true, chromaticAberration = true)
            }
        },
        highlight = { Highlight.Default.copy(alpha = glassSpec?.highlightAlpha ?: .62f) },
        onDrawSurface = { drawRect(surfaceTint.copy(alpha = glassSpec?.surfaceAlpha ?: .6f)) },
    ) else Modifier.background(if (!advancedMaterial) surfaceTint.copy(alpha = 1f) else surfaceTint, shape)
    // r13: the selection is a sliding pill on the shared spring, exactly like
    // the home top tab strip (MiboStyleSegmentedTabs) and the bottom bar —
    // SonaraMotion.smallSpring with the same velocity stretch (×0.12, capped
    // at 0.6 tab widths). The per-tab colour fades it replaces never matched
    // the rest of the app's indicator language.
    val position = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        position.animateTo(selected.toFloat(), SonaraMotion.smallSpring())
    }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The bar spans the width its parent gives it; the parent owns the
        // page inset (the old formula subtracted the page margin a second
        // time, leaving these bars narrower than everything around them).
        val tabsWidth = (maxWidth * widthScale).coerceAtMost(maxWidth) * finalWidthScale
        Box(Modifier.align(Alignment.Center).width(tabsWidth).padding(vertical = 8.dp)) {
        Box(
            Modifier.matchParentSize()
                .clip(shape)
                .then(glass),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
            val tabWidth = if (scrollable) 80.dp else maxWidth / tabs.size.coerceAtLeast(1)
            val tabWidthPx = with(density) { tabWidth.toPx() }
            val contentWidth = tabWidth * tabs.size
            Box(
                Modifier.height(53.dp * 0.93f * 0.97f * 0.92f - 8.dp)
                    .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
            ) {
                Box(Modifier.width(contentWidth).fillMaxHeight()) {
                    val pos = position.value.coerceIn(0f, (tabs.size - 1).coerceAtLeast(0).toFloat())
                    val stretch = (position.velocity * 0.12f).coerceIn(-0.6f, 0.6f)
                    val start = pos + minOf(stretch, 0f)
                    val end = pos + 1f + maxOf(stretch, 0f)
                    Box(
                        Modifier
                            .offset { IntOffset((start * tabWidthPx).roundToInt(), 0) }
                            .width(tabWidth * (end - start))
                            .fillMaxHeight()
                            .clip(shape)
                            .background(colors.selectedContainer),
                    )
                    Row(Modifier.fillMaxSize()) {
                        tabs.forEachIndexed { index, label ->
                            Box(
                                Modifier.width(tabWidth)
                                    .fillMaxHeight()
                                    .clip(shape)
                                    .clickable { onSelected(index) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    color = if (index == selected) colors.selectedContent else colors.unselectedContent,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp),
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

// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (c) Hemanth Savarala and Retro Music contributors.
// HomeFragment, abs_playlists, item_suggestions and HomeAdapter ported to MIUIX Compose.
package com.sonara.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * Home shell (md3-style): two tabs — 推荐 / 电台 — in Mibo's top-tab style
 * (see [MiboStyleSegmentedTabs]); 推荐 is the default tab. (r9: the old
 * in-page search bar is gone — the bottom bar's search button opens the
 * same overlay; the 排行榜 tab moved out, rankings live in the cloud hub;
 * the pre-r6 local home page was deleted along with this shell's
 * requestPermission / immersiveTopPadding parameters.)
 */
@Composable
fun HomePage(
    model: AuraViewModel,
    padding: PaddingValues,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        tr("home_tab_recommend", "推荐"),
        tr("home_tab_radio", "电台"),
    )
    // Persisted indices from older builds: 1 used to be 排行榜 (now 电台,
    // harmless), 2 was 电台 and 3 the long-gone 本地 tab — both are out of
    // range now: clamp to 推荐 and write back once, so the stored state
    // converges instead of re-clamping on every recomposition.
    val activeTab = if (tab in tabs.indices) tab else 0
    LaunchedEffect(activeTab) {
        if (tab != activeTab) tab = activeTab
    }
    val bottomPad = padding.calculateBottomPadding()
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        // r7 crash fix: these tabs are composed inside AppPage's content, and
        // AppPage records that content into the same backdrop it provides via
        // LocalToolbarBackdrop. Letting the tabs sample it makes the recorded
        // layer draw itself — a RenderNode cycle that stack-overflows
        // RenderThread (SIGSEGV in prepareTreeImpl) on the Compose 1.13 stack.
        // Behind the tabs is only the opaque page surface, so the component's
        // solid-tint fallback (backdrop == null) is visually equivalent.
        CompositionLocalProvider(LocalToolbarBackdrop provides null) {
            HomeTopTabs(tabs, activeTab) { tab = it }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val inner = PaddingValues(bottom = bottomPad)
            when (activeTab) {
                1 -> HomeRadioTab(model, inner)
                else -> HomeRecommendTab(model, inner)
            }
        }
    }
}

/**
 * Home top tabs. Keeps [SoftGlassHeaderTabs]' AppUiStyle dispatch — the
 * MATERIAL and ONE styles keep their own segmented renderers — but the
 * HYPER style (the default look, and the one the bottom bar follows) now
 * renders in Mibo's top-tab style via [MiboStyleSegmentedTabs] instead of
 * the glass pill. Tab state and click handling are unchanged.
 */
@Composable
private fun HomeTopTabs(
    tabs: List<String>,
    selected: Int,
    onSelected: (Int) -> Unit,
) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            OneUiSegmentedTabs(tabs = tabs, selected = selected, onSelected = onSelected)
            return
        }
        AppUiStyle.MATERIAL, AppUiStyle.HYPER -> Unit
    }
    MiboStyleSegmentedTabs(tabs, selected, onSelected)
}

/**
 * Mibo-style segmented tabs: visual spec taken from Mibo's timeline top
 * tabs (关注/推荐…), re-implemented with Sonara's own Miuix components —
 * a content-width, fully rounded capsule (solid surfaceContainer fill,
 * 5.dp inner padding, 45.dp total height) with equal-width segments sized
 * for "4 characters + arrow" of label room (total width capped at
 * screen width − 64.dp, shrinking evenly). The selection indicator is a
 * sliding pill driven by a spring (dampingRatio 0.7, stiffness 380) that
 * stretches with animation velocity (×0.12, capped at 0.6 segment widths),
 * filled primary α0.15 and outlined 1.5.dp primary α0.55. Labels are
 * 14.sp Medium; the selected label is primary, the rest onSurface.
 *
 * This composable never reads LocalToolbarBackdrop and samples no
 * backdrop at all (solid fill only), so the r7 anti-cycle arrangement —
 * the home call site providing a null backdrop — is preserved by
 * construction: the tabs cannot record or sample themselves.
 */
@Composable
private fun MiboStyleSegmentedTabs(
    tabs: List<String>,
    selected: Int,
    onSelected: (Int) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val shape = RoundedCornerShape(50)
    val position = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        position.animateTo(selected.toFloat(), spring(dampingRatio = 0.7f, stiffness = 380f))
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val wanted = with(density) { (14.sp * 4).toDp() } + 34.dp
        val segment = minOf(wanted, (maxWidth - 64.dp) / tabs.size)
        val segmentPx = with(density) { segment.toPx() }
        Box(
            Modifier
                .clip(shape)
                .background(scheme.surfaceContainer)
                .padding(5.dp),
        ) {
            val pos = position.value.coerceIn(0f, (tabs.size - 1).toFloat())
            val stretch = (position.velocity * 0.12f).coerceIn(-0.6f, 0.6f)
            val start = pos + minOf(stretch, 0f)
            val end = pos + 1f + maxOf(stretch, 0f)
            Box(
                Modifier
                    .offset { IntOffset((start * segmentPx).roundToInt(), 0) }
                    .width(segment * (end - start))
                    .height(35.dp)
                    .clip(shape)
                    .background(scheme.primary.copy(alpha = 0.15f))
                    .border(1.5.dp, scheme.primary.copy(alpha = 0.55f), shape),
            )
            Row {
                tabs.forEachIndexed { index, label ->
                    Box(
                        Modifier
                            .width(segment)
                            .height(35.dp)
                            .clip(shape)
                            .clickable { onSelected(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (index == selected) scheme.primary else scheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ImmersiveBannerSurfaceBackdrop(
    bannerTheme: HomeBannerTheme,
    backgroundStyle: HomeBackgroundStyle = HomeBackgroundStyle.COLOR,
    modifier: Modifier = Modifier,
    backdropContent: @Composable BoxScope.() -> Unit,
) {
    val surface = MiuixTheme.colorScheme.surface
    val dark = surface.luminance() < .5f
    val accentMix = bannerTheme.heroMixTint
    val fadeTarget = when (backgroundStyle) {
        HomeBackgroundStyle.DEFAULT -> surface
        HomeBackgroundStyle.COLOR -> bannerTheme.surfaceColor
        HomeBackgroundStyle.COLOR_BLUR -> Color.Transparent
    }
    val heroBackdrop = rememberMiuixLayerBackdrop { drawContent() }
    val featheredModifier = if (backgroundStyle == HomeBackgroundStyle.COLOR_BLUR) {
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black,
                        0.42f to Color.Black,
                        0.54f to Color.Black.copy(alpha = 0.93f),
                        0.65f to Color.Black.copy(alpha = 0.78f),
                        0.76f to Color.Black.copy(alpha = 0.54f),
                        0.86f to Color.Black.copy(alpha = 0.28f),
                        0.94f to Color.Black.copy(alpha = 0.08f),
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
    } else {
        modifier
    }
    Box(featheredModifier) {
        Box(Modifier.matchParentSize().miuixLayerBackdrop(heroBackdrop), content = backdropContent)
        if (LocalAdvancedMaterialEnabled.current) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .progressiveTextureBlur(
                        backdrop = heroBackdrop,
                        shape = RectangleShape,
                        blurRadius = if (backgroundStyle == HomeBackgroundStyle.COLOR_BLUR) 7.5f else 5.8f,
                        gradient = ProgressiveBlur.Bottom.copy(startFraction = 0.22f, endFraction = 0.96f),
                    )
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.26f to Color.Transparent,
                                0.40f to Color.White.copy(alpha = 0.12f),
                                0.54f to Color.White.copy(alpha = 0.38f),
                                0.68f to Color.White.copy(alpha = 0.68f),
                                0.82f to Color.White.copy(alpha = 0.90f),
                                0.94f to Color.White.copy(alpha = 0.98f),
                                1f to Color.White,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .background(
                    if (backgroundStyle == HomeBackgroundStyle.COLOR_BLUR) {
                        Brush.verticalGradient(
                            0f to surface.copy(alpha = if (dark) 0.10f else 0.16f),
                            0.14f to surface.copy(alpha = if (dark) 0.03f else 0.05f),
                            0.28f to accentMix.copy(alpha = 0f),
                            0.48f to accentMix.copy(alpha = 0.10f),
                            0.66f to lerp(accentMix, bannerTheme.surfaceColor, 0.35f).copy(alpha = 0.20f),
                            0.82f to bannerTheme.surfaceColor.copy(alpha = 0.14f),
                            0.93f to bannerTheme.surfaceColor.copy(alpha = 0.05f),
                            1f to bannerTheme.surfaceColor.copy(alpha = 0f),
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to fadeTarget.copy(alpha = if (dark) 0.10f else 0.16f),
                            0.14f to fadeTarget.copy(alpha = if (dark) 0.03f else 0.05f),
                            0.26f to accentMix.copy(alpha = 0f),
                            0.40f to accentMix.copy(alpha = 0.07f),
                            0.54f to lerp(accentMix, fadeTarget, 0.28f).copy(alpha = 0.22f),
                            0.66f to lerp(accentMix, fadeTarget, 0.50f).copy(alpha = 0.44f),
                            0.78f to lerp(accentMix, fadeTarget, 0.74f).copy(alpha = 0.70f),
                            0.88f to lerp(accentMix, fadeTarget, 0.90f).copy(alpha = 0.89f),
                            0.95f to fadeTarget.copy(alpha = 0.97f),
                            1f to fadeTarget,
                        )
                    },
                ),
        )
    }
}

@Composable
private fun HomeCollection(collection: MusicCollection, artists: Boolean, onClick: () -> Unit) {
    val tile = LocalAuraLayout.current.homeTileWidth
    Column(Modifier.width(tile).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        Artwork(collection.artwork, Modifier.size(tile), circular = artists)
            Text(collection.title, Modifier.fillMaxWidth().padding(top = 9.dp, start = if (artists) 0.dp else 9.dp, end = if (artists) 0.dp else 9.dp, bottom = 6.dp),
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (artists) TextAlign.Center else TextAlign.Start, style = MiuixTheme.textStyles.body1)
    }
}

@Composable
fun DirectoryPage(model: AuraViewModel, padding: PaddingValues) {
    val directory = model.directory ?: return
    val layout = LocalAuraLayout.current
    LazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items(directory.collections.chunked(layout.gridColumns), key = { it.firstOrNull()?.key ?: "empty" }) { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                pair.forEach { collection -> HomeCollection(collection, directory.artists) { model.openCollection(collection) } }
                repeat(layout.gridColumns - pair.size) { Spacer(Modifier.width(layout.homeTileWidth)) }
            }
        }
    }
}

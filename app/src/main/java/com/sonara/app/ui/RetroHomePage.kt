// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (c) Hemanth Savarala and Retro Music contributors.
// HomeFragment, abs_playlists, item_suggestions and HomeAdapter ported to MIUIX Compose.
package com.sonara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Home shell (md3-style): three pages — 推荐 / 排行 / 电台; 推荐 is the
 * default page.
 * (r9: the old in-page search bar is gone — the bottom bar's search button
 * opens the same overlay; the 排行榜 tab moved out, rankings live in the
 * cloud hub; the pre-r6 local home page was deleted along with this shell's
 * requestPermission / immersiveTopPadding parameters.)
 *
 * r12: 排行 is back as the middle page (superseding the r9 move-out) and is
 * now the rankings' only home — the hub's own charts section was deleted;
 * see [HomeRankingTab].
 *
 * r24: the top tab strip that used to switch these pages (r11–r23, in
 * AuraRoot's header slot) is gone at the user's order, and so is the
 * home title row — this body is pure pager content and [pagerState] is
 * the only switching state left.
 */
@Composable
fun HomePage(
    model: AuraViewModel,
    padding: PaddingValues,
    pagerState: PagerState,
    userScrollEnabled: Boolean,
) {
    val bottomPad = padding.calculateBottomPadding()
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val inner = PaddingValues(bottom = bottomPad)
            // r22: the three tabs live in a HorizontalPager so the
            // content swipes between them; the pager is the codebase's
            // existing foundation pager (the player coverflow's), no
            // new dependency. Gesture arbitration is the pager's own:
            // it only claims drags that pass touch slop as
            // predominantly horizontal, so the tabs' vertical
            // LazyColumns keep their scrolls and a page turn never
            // starts from a list scroll. userScrollEnabled is the
            // stack-base gate from AuraRoot (locked while any page is
            // pushed). The pages themselves sit under this subtree's
            // existing null-toolbar-backdrop context, so two pages
            // being visible mid-swipe records nothing — no new
            // backdrop surface is created by the swipe.
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = userScrollEnabled,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                when (page) {
                    1 -> HomeRankingTab(model, inner)
                    2 -> HomeRadioTab(model, inner)
                    else -> HomeRecommendTab(model, inner)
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

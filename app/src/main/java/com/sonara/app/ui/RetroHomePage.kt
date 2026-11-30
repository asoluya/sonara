// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (c) Hemanth Savarala and Retro Music contributors.
// HomeFragment, abs_playlists, item_suggestions and HomeAdapter ported to MIUIX Compose.
package com.sonara.app.ui

import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.*
import com.sonara.app.ui.player.miniPlayerMaterial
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
 * AuraRoot's header slot) was removed at the user's order, and so was
 * the home title row — this body became pure pager content.
 *
 * r25: the user reversed the strip removal the same day — the strip is
 * back (AuraRoot's header slot, through the chrome-free top bar's
 * header rendering), while the title-row removal stands: no "Sonara"
 * title, no gear on the home tab (the gear stays on 我的). The body
 * below is unchanged; the strip's state lives in AuraRoot, two-way
 * synced with [pagerState] exactly as in r22.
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
            // r49: verticalAlignment = Top. The pager's default is
            // CenterVertically, and each tab's LazyColumn only wraps its
            // content height, so a partially loaded tab (每日推荐 landed,
            // 刷歌推荐 still in flight) was placed in the MIDDLE of the
            // page and jumped to the top once the rest of the data made
            // the column fill the page. Pages now anchor to the top from
            // the first frame; the tabs' LazyColumns also fillMaxSize
            // (HomeDiscoverTabs) so their items start at the top in any
            // host. Data arriving only fills content — it can no longer
            // move a section.
            // r50: beyondViewportPageCount = 2 — with only three pages
            // in the pager, every page stays composed once it has been
            // composed at all. The default (0) disposed a page the
            // moment it left the viewport, so EVERY entry into 排行/电台
            // paid that page's first composition + full measure inside
            // the swipe's first frames (the bottom bar's destinations
            // never pay this: they stay resident and only their layers
            // animate). A count of 1 would still dispose the far page
            // whenever the user settles at the opposite end; 2 makes
            // residency total, matching the bottom bar's model. The
            // one-time first composition of each page is already
            // pre-paid at startup by the r37 warm-up host, and the two
            // grid tabs now emit per-row items (HomeDiscoverTabs), so a
            // resident page's off-screen rows cost nothing per frame.
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = userScrollEnabled,
                verticalAlignment = Alignment.Top,
                beyondViewportPageCount = 2,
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

/**
 * Home top tabs, rendered by AuraRoot in the root AppPage's header slot
 * (r11). Keeps [SoftGlassHeaderTabs]' AppUiStyle dispatch — the MATERIAL
 * and ONE styles keep their own segmented renderers — but the HYPER style
 * (the default look, and the one the bottom bar follows) renders in Mibo's
 * top-tab style via [MiboStyleSegmentedTabs].
 */
@Composable
internal fun HomeTopTabs(
    tabs: List<String>,
    selected: Int,
    navigationStyle: String,
    pagerState: PagerState?,
    onSelected: (Int) -> Unit,
) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            OneUiSegmentedTabs(tabs = tabs, selected = selected, onSelected = onSelected)
            return
        }
        AppUiStyle.HYPER -> Unit
    }
    MiboStyleSegmentedTabs(tabs, selected, navigationStyle, pagerState, onSelected)
}

/**
 * Mibo-style segmented tabs: visual spec taken from Mibo's timeline top
 * tabs (关注/推荐…), re-implemented with Sonara's own Miuix components —
 * a content-width, fully rounded capsule (5.dp inner padding, 45.dp total
 * height) with equal-width segments sized for "4 characters + arrow" of
 * label room (total width capped at screen width − 64.dp, shrinking
 * evenly). The selection indicator is a sliding pill driven by a spring
 * (dampingRatio 0.7, stiffness 380) that stretches with animation velocity
 * (×0.12, capped at 0.6 segment widths). Labels are 14.sp Medium.
 *
 * r12: the pill's selected recipe matches the bottom bar
 * (HyperFloatingNavigationBar) instead of Mibo's primary-tinted one — a
 * neutral translucent fill (white α0.18 in dark, black α0.08 in light,
 * scaled by the shared material's selectionOpacity), no coloured outline,
 * and the selected label in plain content colour (white in dark, black in
 * light); unselected labels stay onSurface.
 *
 * r11: the capsule's fill is the bottom bar's glass — miniPlayerMaterial
 * over the shared NavigationMaterial chain (the same recipe and material
 * data source as the mini player / bottom bar), so the material sliders
 * drive this strip and the bottom bar together, with no shadow, matching
 * the bottom bar. Sampling LocalToolbarBackdrop is legal here ONLY
 * because the strip is composed in the root AppPage's header slot, which
 * sits in the Scaffold top bar OUTSIDE the content the AppPage backdrop
 * records (the PlaylistHeaderSearchBar precedent). Inside page content
 * this same sampling is the r7/r10 RenderNode self-reference crash; the
 * old in-body call site's null-backdrop provider is gone with the move.
 * If no backdrop is in scope the strip falls back to the pre-r11 solid
 * surfaceContainer fill.
 */
@Composable
private fun MiboStyleSegmentedTabs(
    tabs: List<String>,
    selected: Int,
    navigationStyle: String,
    pagerState: PagerState?,
    onSelected: (Int) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val shape = RoundedCornerShape(50)
    val backdrop = LocalToolbarBackdrop.current
    val material = rememberModuleNavigationMaterial(navigationStyle)
    val dark = scheme.surface.luminance() < .5f
    val selectedSurface = if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.08f)
    val contentColor = if (dark) Color.White else Color.Black
    val position = remember { Animatable(selected.toFloat()) }
    // r22: with a pager in play the pill is driven by the pager's
    // fractional position — the same 0.7/380 spring Animatable chases
    // (currentPage + offsetFraction), so the indicator follows the
    // finger mid-swipe with its velocity (and the velocity stretch
    // below) intact, and a strip click lands through the pager's own
    // animateScrollToPage along the identical path. The settled-page
    // LaunchedEffect driver remains only as the no-pager fallback.
    if (pagerState != null) {
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage + pagerState.currentPageOffsetFraction }
                .collect { target ->
                    position.animateTo(
                        target.coerceIn(0f, (tabs.size - 1).toFloat()),
                        SonaraMotion.smallSpring(),
                    )
                }
        }
    } else {
        LaunchedEffect(selected) {
            position.animateTo(selected.toFloat(), SonaraMotion.smallSpring())
        }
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
                .then(
                    if (backdrop != null) {
                        Modifier.miniPlayerMaterial(backdrop, navigationStyle, shape)
                    } else {
                        Modifier.clip(shape).background(scheme.surfaceContainer)
                    },
                )
                .padding(5.dp),
        ) {
            // r50: the pill is DRAWN, not composed. It used to be a real
            // Box whose offset/width were computed from position.value
            // and position.velocity read in composition, so every frame
            // of the 0.7/380 chase spring recomposed this whole capsule
            // subtree and re-measured it with a new pill width — main-
            // thread work stacked on top of the pager's own scroll
            // frames. The pill is a plain rounded rect, so it now lives
            // in the draw phase of an underlay sized exactly like the
            // label row: the same position/velocity reads subscribe
            // only to redraw, and neither the capsule nor the labels
            // recompose or re-measure while the pill moves. The spring,
            // the ×0.12 stretch (capped 0.6) and the fill recipe are
            // unchanged.
            Box(
                Modifier
                    .width(segment * tabs.size)
                    .height(35.dp)
                    .drawBehind {
                        val pos = position.value.coerceIn(0f, (tabs.size - 1).toFloat())
                        val stretch = (position.velocity * 0.12f).coerceIn(-0.6f, 0.6f)
                        val start = pos + minOf(stretch, 0f)
                        val end = pos + 1f + maxOf(stretch, 0f)
                        drawRoundRect(
                            color = selectedSurface.copy(alpha = (selectedSurface.alpha * material.selectionOpacity / 100f).coerceIn(0f, 1f)),
                            topLeft = Offset(start * segmentPx, 0f),
                            size = Size((end - start) * segmentPx, size.height),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    },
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
                            color = if (index == selected) contentColor else scheme.onSurface,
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

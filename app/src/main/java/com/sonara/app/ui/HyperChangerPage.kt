// SPDX-License-Identifier: AGPL-3.0-or-later
// Ported directly from HyperChanger MainActivity.kt; Xposed restart actions excluded.
package com.sonara.app.ui
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.sonara.app.ui.navigation.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.ProvideCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
internal val LocalAuraCouiBackdrop = staticCompositionLocalOf<CouiBackdrop?> { null }

@Composable
internal fun AppPage(
    title: String,
    onBack: (() -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    compactTopBar: Boolean = false,
    // r24: render no chrome row at all — the Scaffold top bar shrinks to
    // the status-bar inset, so content starts directly under it (the
    // home tab's chrome-free look). Title/actions are skipped; the
    // header slot still renders (r25: it carries the restored home tab
    // strip, which must sit in the top bar for its glass sampling).
    hideTopBar: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    // Actions rendered at the right end of the LARGE title's own row
    // (non-compact pages only), fading out with the title as the bar
    // collapses — distinct from [actions], which sit on the collapsed
    // row up top. Null everywhere except the 我的 tab's settings gear.
    largeTitleActions: (@Composable RowScope.() -> Unit)? = null,
    floatingToolbarPosition: ToolbarPosition = ToolbarPosition.BottomCenter,
    floatingToolbar: @Composable () -> Unit = {},
    showLargeTitle: Boolean = true,
    // Compact row only: replaces the title Text when set (r13: the search
    // page puts its search capsule on the title row, next to the back
    // button). Null everywhere else — the plain title row is unchanged.
    titleContent: (@Composable RowScope.() -> Unit)? = null,
    onLargeTitleClick: (() -> Unit)? = null,
    pageBackground: (@Composable BoxScope.() -> Unit)? = null,
    useLegacyTopBarBackdrop: Boolean = pageBackground != null,
    topBarTint: ComposeColor? = null,
    recordCouiBackdrop: Boolean = false,
    header: @Composable () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    coveredBlur: Dp = 0.dp,
    content: @Composable (PaddingValues, ScrollBehavior) -> Unit,
) {
    val scroll = MiuixScrollBehavior()
    val uiStyle = LocalAppUiStyle.current
    val isOne = uiStyle == AppUiStyle.ONE
    val onePalette = if (isOne) rememberActiveOneUiPalette() else null
    val surface = MiuixTheme.colorScheme.surface
    val resolvedSurface = if (isOne && onePalette != null) ComposeColor(onePalette.background) else surface
    val materialTint = topBarTint ?: resolvedSurface
    val backdrop = rememberLayerBackdrop { drawRect(materialTint); drawContent() }
    val couiBackdrop = if (recordCouiBackdrop) rememberCouiBackdrop {
        drawRect(materialTint)
        drawContent()
    } else null
    val collapsedFraction = scroll.state.collapsedFraction.coerceIn(0f, 1f)
    val provideScope: @Composable (@Composable () -> Unit) -> Unit = { inner ->
        if (couiBackdrop != null) ProvideCouiBackdrop(couiBackdrop, inner) else inner()
    }
    CompositionLocalProvider(
        LocalToolbarBackdrop provides backdrop,
        LocalToolbarCollapsed provides collapsedFraction,
        LocalDialogBackdrop provides backdrop,
        LocalAuraCouiBackdrop provides couiBackdrop,
    ) {
    provideScope {
    Box(Modifier.fillMaxSize().background(resolvedSurface)) {
    if (useLegacyTopBarBackdrop) pageBackground?.let {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) { it() }
    }
    Scaffold(
        modifier = Modifier.blur(coveredBlur),
        containerColor = ComposeColor.Transparent,
        floatingToolbar = floatingToolbar,
        floatingToolbarPosition = floatingToolbarPosition,
        topBar = {
            if (hideTopBar) {
                // The spacer's height is exactly the status-bar inset,
                // so the Scaffold content padding still clears the
                // status bar. r25: the header slot renders below the
                // spacer — the restored home tab strip lives there (the
                // title row stays gone), and the Scaffold top bar is
                // still the one place its glass may legally sample the
                // AppPage backdrop (outside the recorded content).
                Column(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars))
                    header()
                }
            } else {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth()) {
                    // Plain collapsed row (r11): the r10 floating glass capsule on
                    // this row is removed — the user's "top bar" is the home tab
                    // strip, which now carries the bottom bar's glass instead. The
                    // row itself stays a plain row (r10 item 1: title at the start,
                    // actions at the end), its horizontal inset aligned to the
                    // page margin so the title's left edge is flush with the
                    // content below.
                    if (compactTopBar) {
                        Row(
                            Modifier.fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .then(
                                    if (titleContent != null) Modifier.heightIn(min = TopAppBarDefaults.CollapsedHeight)
                                    else Modifier.height(TopAppBarDefaults.CollapsedHeight)
                                )
                                .padding(horizontal = LocalAuraLayout.current.pageMargin),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            navigationIcon?.invoke() ?: onBack?.let { GlassBackButton(backdrop, 1f, it) }
                            if (titleContent != null) {
                                Row(
                                    Modifier.weight(1f)
                                        .padding(start = if (navigationIcon != null || onBack != null) 6.dp else 0.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) { titleContent() }
                            } else {
                                Text(
                                    text = title,
                                    style = MiuixTheme.textStyles.title3,
                                    color = if (isOne && onePalette != null) ComposeColor(onePalette.text) else ComposeColor.Unspecified,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                        .padding(start = if (navigationIcon != null || onBack != null) 6.dp else 0.dp, end = 8.dp),
                                )
                            }
                            actions()
                        }
                    } else {
                        Box(Modifier.fillMaxWidth()) {
                            TopAppBar(
                                title = "",
                                largeTitle = if (showLargeTitle) title else "",
                                color = ComposeColor.Transparent,
                                scrollBehavior = scroll,
                                navigationIcon = {
                                    navigationIcon?.invoke() ?: onBack?.let { GlassBackButton(backdrop, collapsedFraction, it) }
                                },
                                actions = {
                                actions()
                                },
                            )
                            // Overlay the collapsed title without contributing another row's height.
                            Box(Modifier.matchParentSize()) {
                                if (showLargeTitle && onLargeTitleClick != null && collapsedFraction < 1f / 3f) {
                                    // Restrict taps to the expanded title area, below navigation/actions.
                                    Box(
                                        Modifier.matchParentSize()
                                            .windowInsetsPadding(WindowInsets.statusBars)
                                            .padding(top = TopAppBarDefaults.CollapsedHeight)
                                            .padding(horizontal = TopAppBarDefaults.TitlePadding)
                                            .clickable(
                                                interactionSource = null,
                                                indication = null,
                                                onClickLabel = title,
                                                onClick = onLargeTitleClick,
                                            ),
                                    )
                                }
                                Box(
                                    Modifier.windowInsetsPadding(WindowInsets.statusBars).height(52.dp).fillMaxWidth()
                                        .graphicsLayer { alpha = scroll.state.collapsedFraction }
                                        .padding(horizontal = 64.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = title,
                                        style = MiuixTheme.textStyles.title3,
                                        color = if (isOne && onePalette != null) ComposeColor(onePalette.text) else ComposeColor.Unspecified,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                // r24: actions level with the large title
                                // itself — a row starting exactly where
                                // the title's line box starts (status bar
                                // + collapsed row height), as tall as the
                                // title1 line, end-aligned at the page
                                // margin. It fades with the title's own
                                // collapse alpha and leaves composition
                                // once the bar is fully collapsed.
                                if (showLargeTitle && largeTitleActions != null && collapsedFraction < 1f) {
                                    Row(
                                        Modifier.windowInsetsPadding(WindowInsets.statusBars)
                                            .padding(top = TopAppBarDefaults.CollapsedHeight)
                                            .height(40.dp)
                                            .fillMaxWidth()
                                            .graphicsLayer { alpha = 1f - collapsedFraction }
                                            .padding(horizontal = LocalAuraLayout.current.pageMargin),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) { largeTitleActions() }
                                }
                            }
                        }
                    }
                }
                header()
            }
            }
        }
    ) { padding ->
        // Legacy pages already record their background above. A LayerBackdrop must
        // have a single writer; recording content into it too includes its readers.
        val baseContentModifier = Modifier.fillMaxSize().then(
            if (useLegacyTopBarBackdrop && pageBackground != null) Modifier else Modifier.layerBackdrop(backdrop)
        )
        val contentModifier = if (couiBackdrop != null) baseContentModifier.couiBackdrop(couiBackdrop) else baseContentModifier
        Box(contentModifier) {
            if (!useLegacyTopBarBackdrop) pageBackground?.invoke(this)
            CompositionLocalProvider(LocalPageScroll provides scroll) { content(padding, scroll) }
        }
    }
    overlay()
    }
    }
    }
}

private const val TOOLBAR_GLASS_SURFACE_ALPHA = .80f
internal val TOOLBAR_GLASS_BLUR_RADIUS = 2.dp
private val ONE_TOOLBAR_GLASS_BLUR_RADIUS = 12.dp
private val TOOLBAR_GLASS_LENS_HEIGHT = 16.dp
private val TOOLBAR_GLASS_LENS_AMOUNT = 32.dp

internal fun BackdropEffectScope.toolbarGlassLens(progress: Float = 0f) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    lens(
        (TOOLBAR_GLASS_LENS_HEIGHT + 4.dp * clampedProgress).toPx(),
        (TOOLBAR_GLASS_LENS_AMOUNT + 8.dp * clampedProgress).toPx(),
        depthEffect = true,
        chromaticAberration = true,
    )
}

internal fun toolbarGlassHighlight(progress: Float = 0f): Highlight {
    val clampedProgress = progress.coerceIn(0f, 1f)
    return Highlight.Default.copy(
        width = .75.dp,
        blurRadius = .4.dp,
        alpha = .76f + clampedProgress * .24f,
    )
}

@Composable
private fun GlassBackButton(backdrop: LayerBackdrop, collapsedFraction: Float, onClick: () -> Unit) {
    GlassToolbarIconButton(
        icon = MiuixIcons.Regular.ChevronBackward,
        description = tr("\u8fd4\u56de", "\u8fd4\u56de"),
        onClick = onClick,
        backdrop = backdrop,
        collapsedFraction = collapsedFraction,
        containerPadding = PaddingValues(start = 8.dp),
        iconTranslationX = -1.15.dp,
    )
}

@Composable
internal fun GlassToolbarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    backdrop: Backdrop? = LocalToolbarBackdrop.current,
    collapsedFraction: Float = LocalToolbarCollapsed.current,
    containerPadding: PaddingValues = PaddingValues(horizontal = 2.dp),
    iconTranslationX: Dp = 0.dp,
    surfaceAlpha: Float = TOOLBAR_GLASS_SURFACE_ALPHA,
    buttonSize: Dp = 46.dp,
    iconSize: Dp = 22.dp,
    onClick: () -> Unit,
) {
    val uiStyle = LocalAppUiStyle.current
    val isOne = uiStyle == AppUiStyle.ONE
    val onePalette = if (isOne) rememberActiveOneUiPalette() else null
    val iconColor = if (isOne && onePalette != null) ComposeColor(onePalette.text) else MiuixTheme.colorScheme.onSurface
    val glassAlpha by animateFloatAsState(collapsedFraction, SonaraMotion.fadeTween(180), label = "toolbarButtonGlassAlpha")
    val glassSurface = if (isOne && onePalette != null) ComposeColor(onePalette.background) else MiuixTheme.colorScheme.surface
    InteractiveToolbarGlass(
        modifier = Modifier.padding(containerPadding).size(buttonSize),
        backdrop = backdrop,
        tint = glassSurface.copy(alpha = surfaceAlpha.coerceIn(0f, 1f)),
        glassAlpha = glassAlpha,
        blurRadius = if (isOne) ONE_TOOLBAR_GLASS_BLUR_RADIUS else TOOLBAR_GLASS_BLUR_RADIUS,
        refractionScale = if (isOne) 0f else 1f,
        onClick = onClick,
    ) {
        Image(icon, description,
            Modifier.size(iconSize).graphicsLayer { translationX = iconTranslationX.toPx() },
            colorFilter = ColorFilter.tint(iconColor))
    }
}

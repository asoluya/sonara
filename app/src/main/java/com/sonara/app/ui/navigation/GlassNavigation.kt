// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package com.sonara.app.ui.navigation

import androidx.compose.runtime.getValue
import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.abs
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.sonara.app.ui.LocalGlassMotionActive
import com.sonara.app.ui.SonaraMotion
import com.sonara.app.ui.navigation.LabelMode
import com.sonara.app.ui.navigation.NavigationStyle
import com.sonara.app.ui.navigation.NavigationScaleSettings
import com.sonara.app.ui.navigation.NavigationCornerSettings
import com.kyant.shapes.RoundedRectangularShape
import com.sonara.app.ui.navigation.AppColorMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

data class HostTab(
    val label: String,
    val className: String,
    val icon: ImageVector? = null,
    val iconBitmap: ImageBitmap? = null,
    val badge: Boolean = false,
    val actionBackgroundColor: Color? = null,
    val actionIconColor: Color? = null,
    val actionFollowsNavigationBackground: Boolean = false,
    val iconOnly: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun BadgeDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(8.dp)
            .background(Color(0xFFFF3B30), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape)
    )
}

private val LocalNavigationMaterial = androidx.compose.runtime.staticCompositionLocalOf { com.sonara.app.ui.navigation.NavigationMaterial() }
private val LocalNavigationCornerShape = staticCompositionLocalOf<RoundedRectangularShape> { Capsule() }

/** Measure the surface at its real new width so gestures and backdrop coordinates agree. */
private fun Modifier.floatingNavigationWidth(fraction: Float, factor: Float): Modifier {
    if (factor == 1f) return fillMaxWidth(fraction)
    return layout { measurable, constraints ->
        if (!constraints.hasBoundedWidth) {
            val child = measurable.measure(constraints)
            layout(child.width, child.height) { child.placeRelative(0, 0) }
        } else {
            val width = (constraints.maxWidth * fraction * factor).fastRoundToInt().coerceAtLeast(1)
            val child = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
            // Compose centers any excess width within the available parent viewport.
            layout(child.width, child.height) { child.placeRelative(0, 0) }
        }
    }
}

@Composable
internal fun CustomNavigation(
    sourceView: View,
    tabs: List<HostTab>,
    selectedIndex: MutableIntState,
    blurRadius: Int,
    labelMode: String,
    navigationStyle: String,
    advancedMaterial: Boolean,
    colorMode: String,
    liquidBottomSpacingDp: Int = 8,
    liquidBarWidthFraction: Float = 1f,
    liquidBarAlignment: Alignment = Alignment.BottomCenter,
    concealHostBottomBar: Boolean = false,
    forceFloatingGlass: Boolean = false,
    adaptiveFloatingWidth: Boolean = false,
    dragWholeFloatingBar: Boolean = false,
    adaptiveLiquidWidth: Boolean = false,
    accentColorOverride: Color? = null,
    hyperFloatingAccentEnabled: Boolean = false,
    hyperDockedAccentEnabled: Boolean = false,
    hyperDockedLiquidGlassEnabled: Boolean = false,
    applyNavigationBarInsets: Boolean = true,
    material: com.sonara.app.ui.navigation.NavigationMaterial = com.sonara.app.ui.navigation.NavigationMaterialSettings.defaults(NavigationStyle.fromPreference(navigationStyle)),
    dimensionScale: NavigationScaleSettings.Settings = NavigationScaleSettings.Settings(),
    cornerSettings: NavigationCornerSettings.Settings = NavigationCornerSettings.Settings(),
    redrawNativeText: Boolean = false,
    onHostPreDraw: () -> Unit,
    backdropOverride: Backdrop? = null,
    recordBackdropChildren: Boolean = false,
    tabImageVector: ((Int) -> ImageVector)? = null,
    tabIconContent: (@Composable (Int, Color) -> Unit)? = null,
    trailingAction: HostTab? = null,
    onColorSearchPositioned: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    hideColorTrailingAction: Boolean = false,
    colorSearchProgress: Float = 0f,
    suppressFloatingShadow: Boolean = false,
    floatingShadow: Shadow = Shadow.Default,
    softBackdropShadow: Boolean = false
) {
    val cornerShape = remember(navigationStyle, cornerSettings) {
        navigationCornerShape(
            if (NavigationCornerSettings.supports(NavigationStyle.fromPreference(navigationStyle)))
                cornerSettings else NavigationCornerSettings.Settings()
        )
    }
    CompositionLocalProvider(
        LocalNavigationMaterial provides material.normalized(),
        LocalNavigationCornerShape provides cornerShape,
    ) {
    if (tabs.isEmpty()) return@CompositionLocalProvider
    val style = NavigationStyle.fromPreference(navigationStyle)
    val scale = if (NavigationScaleSettings.supports(style)) dimensionScale else NavigationScaleSettings.Settings()
    val requestedMode = LabelMode.fromPreference(labelMode)
    val effectiveMode = requestedMode
    val systemIsDarkTheme = LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val hostIsDarkTheme = when (AppColorMode.fromPreference(colorMode)) {
        AppColorMode.SYSTEM -> systemIsDarkTheme
        AppColorMode.LIGHT -> false
        AppColorMode.DARK -> true
    }
    val backdrop = requireNotNull(backdropOverride)
    val density = LocalDensity.current
    if (scale.widthFactor == 0f || scale.heightFactor == 0f) return@CompositionLocalProvider
    Box(Modifier.fillMaxSize()) {
        HyperNavigation(
            tabs = tabs,
            selectedIndex = selectedIndex,
            backdrop = backdrop,
            blurRadius = blurRadius,
            showIcons = effectiveMode != LabelMode.TEXT_ONLY,
            showLabels = effectiveMode != LabelMode.ICON_ONLY,
            advancedMaterial = advancedMaterial,
            hostIsDarkTheme = hostIsDarkTheme,
            accentColorOverride = if (hyperFloatingAccentEnabled) accentColorOverride else null,
            adaptiveFloatingWidth = adaptiveFloatingWidth,
            dragWholeFloatingBar = dragWholeFloatingBar,
            tabImageVector = tabImageVector,
            tabIconContent = tabIconContent,
            trailingAction = trailingAction,
            suppressFloatingShadow = suppressFloatingShadow,
            floatingShadow = floatingShadow,
            softBackdropShadow = softBackdropShadow,
            dimensionScale = scale,
        )
    }
    }
}

@Composable
private fun TrailingActionButton(
    action: HostTab,
    backdrop: Backdrop,
    blurRadius: Int,
    advancedMaterial: Boolean,
    isDarkTheme: Boolean,
    floatingShadow: Shadow,
    softBackdropShadow: Boolean,
    modifier: Modifier = Modifier
) {
    val material = LocalNavigationMaterial.current
    val glassMotionActive = LocalGlassMotionActive.current
    val view = LocalView.current
    val density = LocalDensity.current
    val useEffects = advancedMaterial && isRuntimeShaderSupported()
    val surfaceColor = action.actionBackgroundColor ?: if (action.actionFollowsNavigationBackground) {
        when {
            !useEffects -> if (isDarkTheme) Color(0xFF242424).copy(alpha = .88f) else Color(0xFFF5F5F5).copy(alpha = .82f)
            else -> if (isDarkTheme) Color.Black.copy(alpha = .36f) else Color(0xFFF5F5F5).copy(alpha = .48f)
        }
    } else if (isDarkTheme) {
        Color.Black.copy(alpha = 0.30f)
    } else {
        Color(0xFFF5F5F5).copy(alpha = 0.42f)
    }
    val actionInteractionSource = remember { MutableInteractionSource() }
    val actionPressed by actionInteractionSource.collectIsPressedAsState()
    val actionPressProgress by animateFloatAsState(
        targetValue = if (actionPressed) 1f else 0f,
        animationSpec = SonaraMotion.smallSpring(),
        label = "trailingActionPressProgress",
    )
    val surface = if (useEffects) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                val radius = blurRadius.coerceIn(0, 40)
                blur(with(density) {
                    (radius * 0.29f).dp.toPx() * material.blur / 100f
                })
                // r11: no lens re-sampling while shell motion runs (see
                // LocalGlassMotionActive); restored verbatim at rest.
                if (!glassMotionActive) {
                    lens(16.dp.toPx() * material.thickness / 100f, 32.dp.toPx() * material.refraction / 100f, depthEffect = true, chromaticAberration = material.dispersion ?: false)
                }
            },
            highlight = {
                Highlight.Default.copy(
                    alpha = material.light(if (isDarkTheme) 0.78f else 0.96f)
                )
            },
            shadow = { floatingShadow },
            innerShadow = if (softBackdropShadow) ({
                InnerShadow(
                    radius = 8.dp * actionPressProgress,
                    alpha = actionPressProgress,
                )
            }) else null,
            onDrawSurface = { drawRect(surfaceColor.copy(alpha = if (action.actionBackgroundColor == null) material.alpha(surfaceColor.alpha) else surfaceColor.alpha)) }
        )
    } else {
        val solidColor = action.actionBackgroundColor ?: if (isDarkTheme) Color(0xFF242424) else Color(0xFFF5F5F5)
        Modifier.background(solidColor, CircleShape)
    }
    val floatingShadowModifier = if (!softBackdropShadow || !useEffects) {
        val shadowColor = Color.Black.copy(alpha = if (softBackdropShadow) 0.1f else 0.35f)
        Modifier.shadow(
            elevation = if (softBackdropShadow) 2.dp else 6.dp,
            shape = CircleShape,
            clip = false,
            ambientColor = shadowColor,
            spotColor = shadowColor,
        )
    } else Modifier
    Box(
        modifier
            .then(floatingShadowModifier)
            .clip(CircleShape)
            .then(surface)
            .clickable(
                interactionSource = actionInteractionSource,
                indication = null,
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                action.onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        val color = action.actionIconColor ?: if (isDarkTheme) Color.White else Color.Black
        action.iconBitmap?.let { bitmap ->
            Image(bitmap, action.label, Modifier.size(24.dp), colorFilter = ColorFilter.tint(color))
        } ?: Image(
            imageVector = action.icon ?: HyperIcons.Search,
            contentDescription = action.label,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(color)
        )
    }
}

@Composable
private fun HyperNavigation(
    tabs: List<HostTab>,
    selectedIndex: MutableIntState,
    backdrop: Backdrop,
    blurRadius: Int,
    showIcons: Boolean,
    showLabels: Boolean,
    advancedMaterial: Boolean,
    hostIsDarkTheme: Boolean,
    accentColorOverride: Color? = null,
    adaptiveFloatingWidth: Boolean = false,
    dragWholeFloatingBar: Boolean = false,
    enableDrag: Boolean = true,
    tabImageVector: ((Int) -> ImageVector)? = null,
    tabIconContent: (@Composable (Int, Color) -> Unit)? = null,
    trailingAction: HostTab? = null,
    suppressFloatingShadow: Boolean = false,
    floatingShadow: Shadow = Shadow.Default,
    softBackdropShadow: Boolean = false,
    dimensionScale: NavigationScaleSettings.Settings = NavigationScaleSettings.Settings(),
) {
    val controller = remember(hostIsDarkTheme) {
        ThemeController(
            if (hostIsDarkTheme) ColorSchemeMode.Dark else ColorSchemeMode.Light
        )
    }
    val view = LocalView.current
    MiuixTheme(controller = controller) {
        val isDarkTheme = hostIsDarkTheme
        val useAdvancedMaterial = advancedMaterial && isRuntimeShaderSupported()
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            if (trailingAction == null) HyperFloatingNavigationBar(
                tabs = tabs,
                selectedIndex = selectedIndex,
                backdrop = backdrop,
                blurRadius = blurRadius.coerceIn(0, 40).toFloat(),
                showIcons = showIcons,
                showLabels = showLabels,
                advancedMaterial = useAdvancedMaterial,
                isDarkTheme = isDarkTheme,
                accentColorOverride = accentColorOverride,
                adaptiveFloatingWidth = adaptiveFloatingWidth,
                dragWholeFloatingBar = dragWholeFloatingBar,
                suppressShadow = suppressFloatingShadow,
                floatingShadow = floatingShadow,
                softBackdropShadow = softBackdropShadow,
                dimensionScale = dimensionScale,
                enableDrag = enableDrag,
                tabImageVector = tabImageVector,
                tabIconContent = tabIconContent,
                    onTabSelected = { index ->
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    tabs[index].onClick()
                }
            )
            else Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 6.dp)
                    .floatingNavigationWidth(1f, dimensionScale.widthFactor)
                    .height(72.dp * 0.82f * dimensionScale.heightFactor),
                horizontalArrangement = Arrangement.spacedBy(8.dp * dimensionScale.widthFactor),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HyperFloatingNavigationBar(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    backdrop = backdrop,
                    blurRadius = blurRadius.coerceIn(0, 40).toFloat(),
                    showIcons = showIcons,
                    showLabels = showLabels,
                    advancedMaterial = useAdvancedMaterial,
                    isDarkTheme = isDarkTheme,
                    accentColorOverride = accentColorOverride,
                    adaptiveFloatingWidth = adaptiveFloatingWidth,
                    dragWholeFloatingBar = dragWholeFloatingBar,
                    suppressShadow = suppressFloatingShadow,
                    floatingShadow = floatingShadow,
                    softBackdropShadow = softBackdropShadow,
                    dimensionScale = dimensionScale,
                    enableDrag = enableDrag,
                    tabImageVector = tabImageVector,
                    tabIconContent = tabIconContent,
                            modifier = Modifier.weight(1f),
                    fillAvailableWidth = true,
                    onTabSelected = { index ->
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        tabs[index].onClick()
                    }
                )
                TrailingActionButton(
                    action = trailingAction,
                    backdrop = backdrop,
                    blurRadius = blurRadius,
                    advancedMaterial = useAdvancedMaterial,
                    isDarkTheme = isDarkTheme,
                    floatingShadow = floatingShadow,
                    softBackdropShadow = softBackdropShadow,
                    modifier = Modifier.requiredSize(54.dp * dimensionScale.heightFactor)
                )
            }
        }
    }
}

@Composable
private fun HyperFloatingNavigationBar(
    tabs: List<HostTab>,
    selectedIndex: MutableIntState,
    backdrop: Backdrop,
    blurRadius: Float,
    showIcons: Boolean,
    showLabels: Boolean,
    advancedMaterial: Boolean,
    isDarkTheme: Boolean,
    accentColorOverride: Color?,
    adaptiveFloatingWidth: Boolean,
    dragWholeFloatingBar: Boolean,
    colorOs: Boolean = false,
    suppressShadow: Boolean = false,
    floatingShadow: Shadow = Shadow.Default,
    softBackdropShadow: Boolean = false,
    dimensionScale: NavigationScaleSettings.Settings = NavigationScaleSettings.Settings(),
    enableDrag: Boolean,
    tabImageVector: ((Int) -> ImageVector)?,
    tabIconContent: (@Composable (Int, Color) -> Unit)?,
    modifier: Modifier = Modifier,
    fillAvailableWidth: Boolean = false,
    onTabSelected: (Int) -> Unit,
) {
    val material = LocalNavigationMaterial.current
    val glassMotionActive = LocalGlassMotionActive.current
    // Keep the OS4 floating bar compact without changing the other navigation styles.
    val floatingScale = 0.82f
    val density = LocalDensity.current
    val animationScope = rememberCoroutineScope()
    val tabCount = tabs.size.coerceAtLeast(1)
    val initialIndex = selectedIndex.intValue.coerceIn(0, tabCount - 1)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentSelectedIndex by rememberUpdatedState(initialIndex)
    val dragAnimation = remember(tabCount) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = initialIndex.toFloat(),
            valueRange = 0f..(tabCount - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            // OS4 compresses the floating pill while it is held, then springs back on release.
            pressedScale = 0.9f,
            onDragStopped = {
                val target = targetValue.fastRoundToInt().fastCoerceIn(0, tabCount - 1)
                animateToValue(target.toFloat())
                if (target != currentSelectedIndex) currentOnTabSelected(target)
            },
            onDrag = { size, amount ->
                val slotWidth = size.width.toFloat() / tabCount.coerceAtLeast(1)
                if (slotWidth > 0f) {
                    updateValue((targetValue + amount.x / slotWidth).fastCoerceIn(0f, (tabCount - 1).toFloat()))
                }
            },
            // OS4 restores the pressed scale as soon as the finger is released.
            awaitTargetBeforeRelease = false,
            followFingerImmediately = true,
            // Mibo-aligned indicator motion: an underdamped spring glides the
            // selection capsule instead of the default critically damped snap.
            valueDampingRatio = SonaraMotion.SMALL_DAMPING,
            valueStiffness = SonaraMotion.SMALL_STIFFNESS,
            onDragStarted = { size, position ->
                val slotWidth = size.width.toFloat() / tabCount
                if (slotWidth > 0f) updateValue((position.x / slotWidth - .5f).fastCoerceIn(0f, (tabCount - 1).toFloat()))
            },
            onTap = { size, position ->
                val slotWidth = size.width.toFloat() / tabCount
                if (slotWidth > 0f) {
                    val target = (position.x / slotWidth).toInt().fastCoerceIn(0, tabCount - 1)
                    animateToValue(target.toFloat())
                    currentOnTabSelected(target)
                }
            },
            onDragCancelled = { animateToValue(currentSelectedIndex.toFloat()) },
        )
    }
    val visualPressProgress = dragAnimation.pressProgress
    LaunchedEffect(dragAnimation, selectedIndex.intValue) {
        if (!dragAnimation.isDragging) dragAnimation.animateToValue(selectedIndex.intValue.coerceIn(0, tabCount - 1).toFloat())
    }
    val contentColor = if (isDarkTheme) Color.White else Color.Black
    val selectedContentColor = accentColorOverride ?: if (colorOs) Color.Black else contentColor
    val pressedIndex by remember(dragAnimation, tabCount) {
        derivedStateOf {
            if (dragAnimation.pressProgress > 0.001f) {
                dragAnimation.value.fastRoundToInt().fastCoerceIn(0, tabCount - 1)
            } else -1
        }
    }
    val selectedSurface = if (isDarkTheme) {
        Color.White.copy(alpha = 0.18f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }
    val containerSurface = if (isDarkTheme) {
        Color.Black.copy(alpha = 0.30f)
    } else {
        Color(0xFFF5F5F5).copy(alpha = 0.42f)
    }
    val fallbackSurface = if (isDarkTheme) {
        Color(0xFF242424).copy(alpha = 0.88f)
    } else {
        Color(0xFFF5F5F5).copy(alpha = 0.82f)
    }
    val capsule = LocalNavigationCornerShape.current
    val shadowColor = Color.Black.copy(alpha = 0.35f)

    val widthFraction = if (adaptiveFloatingWidth) {
        (0.25f + tabCount * 0.135f).coerceIn(0.53f, 0.92f)
    } else {
        0.53f * floatingScale
    }
    val barModifier = if (fillAvailableWidth) {
        modifier.fillMaxWidth().height(72.dp * floatingScale * dimensionScale.heightFactor)
    } else {
        modifier.floatingNavigationWidth(widthFraction, dimensionScale.widthFactor)
            .navigationBarsPadding()
            .padding(bottom = 8.dp * floatingScale)
            .height(72.dp * floatingScale * dimensionScale.heightFactor)
    }
    BoxWithConstraints(
        barModifier,
        contentAlignment = Alignment.CenterStart,
    ) {
        val innerPadding = 4.dp * floatingScale
        val innerWidthPx = with(density) { (maxWidth - innerPadding * 2).toPx().coerceAtLeast(0f) }
        val tabWidthPx = innerWidthPx / tabCount
        val tabWidth = with(density) { tabWidthPx.toDp() }
        Box(
            Modifier
                .fillMaxSize()
                .then(if (suppressShadow || (softBackdropShadow && advancedMaterial)) Modifier else Modifier.shadow(
                    elevation = if (softBackdropShadow) 2.dp else 6.dp,
                    shape = capsule,
                    clip = false,
                    ambientColor = if (softBackdropShadow) Color.Black.copy(alpha = 0.1f) else shadowColor,
                    spotColor = if (softBackdropShadow) Color.Black.copy(alpha = 0.1f) else shadowColor,
                ))
                .then(
                    if (advancedMaterial) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { capsule },
                            effects = {
                                vibrancy()
                                blur(with(density) {
                                    (blurRadius * material.blur / 100f * 0.24f).dp.toPx()
                                })
                                // r11: no lens re-sampling while shell motion runs
                                // (see LocalGlassMotionActive); restored at rest.
                                if (!glassMotionActive) {
                                    lens(
                                            refractionHeight = 16.dp.toPx() * material.thickness / 100f,
                                            refractionAmount = 32.dp.toPx() * material.refraction / 100f,
                                            depthEffect = true,
                                            chromaticAberration = material.dispersion ?: false,
                                        )
                                }
                            },
                            highlight = {
                                Highlight.Default.copy(
                                    alpha = material.light(if (isDarkTheme) 0.78f else 0.96f)
                                )
                            },
                            shadow = if (suppressShadow) null else ({ floatingShadow }),
                            onDrawSurface = {
                                drawRect(containerSurface.copy(alpha = material.alpha(containerSurface.alpha)))
                            },
                        )
                    } else {
                        val solidBar = if (isDarkTheme) Color(0xFF242424) else Color(0xFFF5F5F5)
                        Modifier.clip(capsule).background(solidBar, capsule)
                    }
                )
        )
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            // Draw the selection behind labels, while a transparent overlay below captures drag.
            Box(
                Modifier
                    .width(tabWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = dragAnimation.value * tabWidthPx
                        // Jelly stretch: the faster the capsule travels, the wider it
                        // gets (velocity x 0.12, capped at +60%), settling back at rest.
                        val stretch = (abs(dragAnimation.animationVelocity) * 0.12f).coerceAtMost(0.6f)
                        scaleX = dragAnimation.scaleX * (1f + stretch)
                        scaleY = dragAnimation.scaleY
                    }
                    .clip(capsule)
                    .background(selectedSurface.copy(alpha = (selectedSurface.alpha * material.selectionOpacity / 100f).coerceIn(0f, 1f)))
            )
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    val pressedProgress = if (pressedIndex == index) dragAnimation.pressProgress else 0f
                    val color = if (accentColorOverride != null && (index == selectedIndex.intValue || pressedProgress > 0f)) {
                        selectedContentColor
                    } else if (pressedProgress > 0f) {
                        Color.Gray
                    } else {
                        // OS4 uses the hover capsule, rather than a different tint, to show selection.
                        contentColor
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val scale = lerp(1f, 0.85f, pressedProgress)
                                scaleX = scale
                                scaleY = scale
                            }
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                role = Role.Tab,
                            ) {
                                if (index != selectedIndex.intValue) onTabSelected(index)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (showIcons || tab.iconOnly) {
                            val icon = tab.icon ?: tabImageVector?.invoke(index) ?: hyperIcon(tab.label)
                            if (tabIconContent != null) {
                                Box {
                                    tabIconContent(index, color)
                                    if (tab.badge) BadgeDot(Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-2).dp))
                                }
                            } else {
                                Image(icon, null, Modifier.size(28.dp * floatingScale), colorFilter = ColorFilter.tint(color))
                            }
                        }
                        if (showLabels && !tab.iconOnly && tab.label != "+") {
                            BasicText(
                                tab.label,
                                style = TextStyle(
                                    color = color,
                                    fontSize = if (showIcons) 15.sp * floatingScale else 17.sp * floatingScale,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                ),
                                modifier = if (showIcons) Modifier.padding(top = 2.dp * floatingScale) else Modifier,
                            )
                        }
                    }
                }
            }
            if (enableDrag) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(dragAnimation.modifier)
                )
            }
        }
    }
}

private fun hyperIcon(label: String): ImageVector = when {
    label == "+" -> HyperIcons.Add
    label.contains("\u9996\u9875") || label.contains("\u5065\u5eb7") -> HyperIcons.Home
    label.contains("\u5206\u7c7b") || label.contains("\u83dc\u5355") || label.contains("\u6d4f\u89c8") ||
        label.contains("\u8d44\u6599\u5e93") || label.contains("\u8bbe\u5907") -> HyperIcons.Category
    label.contains("\u670d\u52a1") -> HyperIcons.Service
    label.contains("\u8d2d\u7269\u8f66") -> HyperIcons.Cart
    label.contains("\u89c6\u9891") || label.contains("\u77ed\u5267") -> HyperIcons.Video
    label.contains("\u7701\u94b1") -> HyperIcons.Savings
    label.contains("\u501f\u94b1") -> HyperIcons.Loan
    label.contains("\u53d1\u73b0") || label.contains("\u5e7f\u573a") ||
        label.contains("\u641c\u7d22") || label.contains("\u96f7\u8fbe") -> HyperIcons.Search
    label.contains("\u6211") || label.contains("\u4e2a\u4eba") -> HyperIcons.Profile
    label.contains("\u6d88\u606f") || label.contains("\u804a\u5929") ||
        label.contains("\u6536\u4ef6\u7bb1") -> HyperIcons.Messages
    label.contains("\u8054\u7cfb") || label.contains("\u793e\u533a") -> HyperIcons.Contacts
    label.contains("\u5373\u4eab") || label.contains("\u4f1a\u5458\u5361") -> HyperIcons.Channels
    label.contains("\u9891\u9053") || label.contains("\u5e7f\u64ad") ||
        label.contains("\u7acb\u5373\u8046\u542c") || label.contains("\u8fd0\u52a8") -> HyperIcons.Channels
    else -> HyperIcons.Dynamic
}

fun appleMusicTabIcon(index: Int): ImageVector = when (index) {
    0 -> AppleMusicIcons.ListenNow
    1 -> AppleMusicIcons.Browse
    2 -> AppleMusicIcons.Radio
    3 -> AppleMusicIcons.Library
    else -> AppleMusicIcons.Search
}

private object AppleMusicIcons {
    val ListenNow = appleMusicVector(
        name = "AppleMusicListenNow",
        pathData = "M11.035,50C9.436,50 8.197,49.574 7.318,48.722C6.439,47.87 6,46.686 6,45.17L6,25.242C6,24.344 6.14,23.598 6.419,23.005C6.698,22.412 7.187,21.828 7.886,21.254L25.189,7.097C25.642,6.732 26.097,6.457 26.554,6.274C27.011,6.091 27.493,6 28,6C28.507,6 28.989,6.091 29.446,6.274C29.903,6.457 30.359,6.732 30.812,7.097L48.114,21.254C48.813,21.828 49.302,22.412 49.581,23.005C49.86,23.598 50,24.344 50,25.242L50,45.17C50,46.686 49.561,47.87 48.682,48.722C47.803,49.574 46.564,50 44.965,50L35.709,50C35.279,50 34.921,49.863 34.637,49.59C34.353,49.316 34.211,48.966 34.211,48.539L34.211,35.506C34.211,35.057 34.068,34.693 33.782,34.414C33.496,34.135 33.117,33.995 32.646,33.995L23.354,33.995C22.89,33.995 22.513,34.135 22.223,34.414C21.934,34.693 21.789,35.057 21.789,35.506L21.789,48.539C21.789,48.966 21.648,49.316 21.368,49.59C21.088,49.863 20.729,50 20.291,50L11.035,50Z"
    )

    val Browse = appleMusicVector(
        name = "AppleMusicBrowse",
        pathData = "M43.6693,26.2536C46.5564,26.2536 48,24.843 48,21.8539L48,12.3829C48,9.3938 46.5564,8 43.6693,8L34.068,8C31.1809,8 29.7373,9.3938 29.7373,12.3829L29.7373,21.8539C29.7373,24.843 31.1809,26.2536 34.068,26.2536L43.6693,26.2536ZM21.9152,26.2536C24.8191,26.2536 26.2459,24.843 26.2459,21.8539L26.2459,12.3829C26.2459,9.3938 24.8191,8 21.9152,8L12.3307,8C9.4436,8 8,9.3938 8,12.3829L8,21.8539C8,24.843 9.4436,26.2536 12.3307,26.2536L21.9152,26.2536ZM21.9152,48C24.8191,48 26.2459,46.6062 26.2459,43.6003L26.2459,34.1461C26.2459,31.1402 24.8191,29.7464 21.9152,29.7464L12.3307,29.7464C9.4436,29.7464 8,31.1402 8,34.1461L8,43.6003C8,46.6062 9.4436,48 12.3307,48L21.9152,48ZM43.6693,48C46.5564,48 48,46.6062 48,43.6003L48,34.1461C48,31.1402 46.5564,29.7464 43.6693,29.7464L34.068,29.7464C31.1809,29.7464 29.7373,31.1402 29.7373,34.1461L29.7373,43.6003C29.7373,46.6062 31.1809,48 34.068,48L43.6693,48Z"
    )

    val Radio = appleMusicVector(
        name = "AppleMusicRadio",
        viewportWidth = 58f,
        fillType = PathFillType.EvenOdd,
        pathData = "M46.6772,45.3217C56.4988,35.4566 56.2474,19.1738 46.7062,9.6496C45.7524,8.7179 45.6396,7.4714 46.5386,6.5949C47.4086,5.7185 48.6138,5.8321 49.5418,6.793C60.5943,17.9306 61.0422,36.5895 49.5418,48.2076C48.6138,49.1392 47.4086,49.2528 46.5386,48.3731C45.6396,47.4707 45.7524,46.2534 46.6772,45.3217M40.8706,39.4689C47.4634,32.8564 47.2669,21.9753 40.8706,15.5284C39.9716,14.5675 39.8298,13.3502 40.703,12.4478C41.5988,11.5421 42.833,11.6849 43.79,12.6166C51.7008,20.5307 52.0649,34.0153 43.79,42.3839C42.862,43.2864 41.6278,43.4292 40.7288,42.5495C39.8588,41.6471 39.9426,40.4038 40.8706,39.4689M35.1188,33.6453C38.4861,30.253 38.4281,24.6891 35.1188,21.3228C34.1617,20.3879 34.0522,19.1738 34.948,18.2422C35.818,17.3657 37.0521,17.4793 37.9802,18.4402C42.862,23.3581 43.0005,31.5288 37.9802,36.5603C37.0521,37.492 35.847,37.6056 34.977,36.7031C34.0522,35.8234 34.1907,34.5802 35.1188,33.6453M24.9298,27.5132C24.9298,25.2799 26.7536,23.3874 28.9996,23.3874C31.2455,23.3874 33.0984,25.2799 33.0984,27.5132C33.0984,29.7466 31.2455,31.6099 28.9996,31.6099C26.7536,31.6099 24.9298,29.7466 24.9298,27.5132M20.0222,36.5603C15.1372,31.6683 15.0277,23.4718 20.0222,18.4694C20.947,17.5345 22.1522,17.3917 23.0512,18.3006C23.9502,19.1738 23.8085,20.4171 22.8837,21.352C19.5163,24.7443 19.5711,30.3407 22.8837,33.6745C23.8375,34.6386 23.9502,35.8234 23.0802,36.7551C22.1812,37.6348 20.947,37.5212 20.0222,36.5603M14.2414,42.4132C6.2984,34.4665 5.9343,20.9852 14.2414,12.6166C15.1372,11.7109 16.4004,11.5713 17.2704,12.477C18.1694,13.3794 18.0566,14.6227 17.1318,15.5284C10.5358,22.17 10.7613,33.0252 17.1318,39.4689C18.0566,40.433 18.1984,41.6471 17.2994,42.5787C16.4004,43.4584 15.1952,43.3156 14.2414,42.4132M8.4606,48.2076C-2.5951,37.0959 -3.043,18.411 8.4606,6.8222C9.3854,5.8905 10.6228,5.7477 11.4928,6.6242C12.3596,7.5266 12.2468,8.7731 11.322,9.7048C1.5294,19.5439 1.755,35.8234 11.2962,45.3509C12.2468,46.2826 12.3596,47.5291 11.4638,48.4023C10.6228,49.282 9.3854,49.1684 8.4606,48.2076"
    )

    val Library = appleMusicVector(
        name = "AppleMusicLibrary",
        pathData = "M37.3076,2.402C37.2092,0.8448 36.3236,0 34.6671,0L19.9721,0C18.3156,0 17.43,0.8448 17.3316,2.402L37.3076,2.402ZM40.7846,8.0341C40.5386,6.3942 39.7349,5.4334 37.9473,5.4334L16.5443,5.4334C14.7566,5.4334 13.953,6.3942 13.707,8.0341L40.7846,8.0341ZM40.1121,49C43.8515,49 46,46.83 46,42.6058L46,18.0064C46,13.7989 43.8351,11.6288 39.6037,11.6288L15.3799,11.6288C11.1485,11.6288 9,13.7657 9,18.0064L9,42.6058C9,46.8465 11.1485,49 15.3799,49L40.1121,49ZM20.2673,41.9763C18.4304,41.9763 17.1348,40.7671 17.1348,39.0609C17.1348,37.3215 18.2172,36.1951 20.3657,35.7644L22.055,35.4165C22.465,35.3337 22.6618,35.0686 22.6618,34.5717L22.6126,22.2637C22.6126,21.6011 23.039,21.187 23.777,21.0213L33.9947,18.8844C35.2411,18.6193 35.766,18.9838 35.766,20.0605L35.766,35.2508C35.766,38.4645 33.3387,39.5909 31.7642,39.5909C29.9109,39.5909 28.566,38.3651 28.566,36.6755C28.566,34.9858 29.6649,33.9422 31.8626,33.4452L33.4699,33.0974C33.9455,32.998 34.1915,32.6667 34.1915,32.1863L34.1423,25.3283C34.1423,24.9141 33.9455,24.8147 33.4535,24.9141L24.8103,26.7197C24.3675,26.8191 24.3183,26.8854 24.3183,27.3824L24.3183,37.5865C24.3183,40.7671 21.8418,41.9763 20.2673,41.9763Z"
    )

    val Search = appleMusicVector(
        name = "AppleMusicSearch",
        pathData = "M46.2722,48C47.862,48 49,46.7892 49,45.2799C49,44.5502 48.7657,43.8701 48.2302,43.3394L38.2396,33.4377C40.298,30.6679 41.5196,27.2678 41.5196,23.6023C41.5196,14.4802 33.9722,7 24.7514,7C15.5473,7 8,14.4636 8,23.6023C8,32.7411 15.5473,40.2213 24.7514,40.2213C28.2824,40.2213 31.5624,39.1266 34.2735,37.2524L44.3143,47.2205C44.8331,47.7346 45.5359,48 46.2722,48ZM24.7514,36.39C17.6727,36.39 11.849,30.6181 11.849,23.6023C11.849,16.5866 17.6727,10.8147 24.7514,10.8147C31.8469,10.8147 37.6539,16.5866 37.6539,23.6023C37.6539,30.6181 31.8469,36.39 24.7514,36.39Z"
    )
}

private fun appleMusicVector(
    name: String,
    pathData: String,
    viewportWidth: Float = 56f,
    fillType: PathFillType = PathFillType.NonZero
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 28.dp,
    defaultHeight = 28.dp,
    viewportWidth = viewportWidth,
    viewportHeight = 56f
).addPath(
    pathData = PathParser().parsePathString(pathData).toNodes(),
    pathFillType = fillType,
    fill = SolidColor(Color.Black)
).build()

private object HyperIcons {
    val Empty: ImageVector = lineIcon("Empty") {}
    val Add: ImageVector = lineIcon("Add") {
        moveTo(12f, 4f); lineTo(12f, 20f)
        moveTo(4f, 12f); lineTo(20f, 12f)
    }
    val Home: ImageVector = lineIcon("Home") {
        moveTo(3f, 11f); lineTo(12f, 3f); lineTo(21f, 11f)
        lineTo(19f, 11f); lineTo(19f, 21f); lineTo(5f, 21f)
        lineTo(5f, 11f); close()
        moveTo(9f, 21f); lineTo(9f, 14f); lineTo(15f, 14f); lineTo(15f, 21f)
    }
    val Category: ImageVector = lineIcon("GridView") {
        moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
        moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
        moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
        moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
    }
    val Service: ImageVector = lineIcon("Store") {
        moveTo(4f, 10f); lineTo(20f, 10f); lineTo(18f, 20f); lineTo(6f, 20f); close()
        moveTo(3f, 10f); lineTo(5f, 4f); lineTo(19f, 4f); lineTo(21f, 10f)
        moveTo(8f, 10f); curveTo(8f, 12f, 10f, 13f, 12f, 13f)
        curveTo(14f, 13f, 16f, 12f, 16f, 10f)
    }
    val Cart: ImageVector = lineIcon("ShoppingCart") {
        moveTo(3f, 4f); lineTo(5f, 4f); lineTo(7.5f, 16f); lineTo(19f, 16f); lineTo(21f, 8f); lineTo(6f, 8f)
        moveTo(9f, 20f); curveTo(9f, 20.6f, 8.6f, 21f, 8f, 21f); curveTo(7.4f, 21f, 7f, 20.6f, 7f, 20f); curveTo(7f, 19.4f, 7.4f, 19f, 8f, 19f); curveTo(8.6f, 19f, 9f, 19.4f, 9f, 20f)
        moveTo(19f, 20f); curveTo(19f, 20.6f, 18.6f, 21f, 18f, 21f); curveTo(17.4f, 21f, 17f, 20.6f, 17f, 20f); curveTo(17f, 19.4f, 17.4f, 19f, 18f, 19f); curveTo(18.6f, 19f, 19f, 19.4f, 19f, 20f)
    }
    val Video: ImageVector = lineIcon("Video") {
        moveTo(4f, 6f); lineTo(15f, 6f); curveTo(16.1f, 6f, 17f, 6.9f, 17f, 8f)
        lineTo(17f, 16f); curveTo(17f, 17.1f, 16.1f, 18f, 15f, 18f)
        lineTo(4f, 18f); curveTo(2.9f, 18f, 2f, 17.1f, 2f, 16f)
        lineTo(2f, 8f); curveTo(2f, 6.9f, 2.9f, 6f, 4f, 6f); close()
        moveTo(17f, 10f); lineTo(22f, 7f); lineTo(22f, 17f); lineTo(17f, 14f)
    }
    val Savings: ImageVector = lineIcon("Savings") {
        moveTo(21f, 12f); curveTo(21f, 17f, 17f, 21f, 12f, 21f)
        curveTo(7f, 21f, 3f, 17f, 3f, 12f); curveTo(3f, 7f, 7f, 3f, 12f, 3f)
        curveTo(17f, 3f, 21f, 7f, 21f, 12f); close()
        moveTo(8f, 9f); lineTo(12f, 12f); lineTo(16f, 9f)
        moveTo(8f, 14f); lineTo(16f, 14f)
        moveTo(12f, 12f); lineTo(12f, 18f)
    }
    val Loan: ImageVector = lineIcon("Loan") {
        moveTo(3f, 6f); lineTo(21f, 6f); lineTo(21f, 18f); lineTo(3f, 18f); close()
        moveTo(15f, 12f); curveTo(15f, 13.7f, 13.7f, 15f, 12f, 15f)
        curveTo(10.3f, 15f, 9f, 13.7f, 9f, 12f); curveTo(9f, 10.3f, 10.3f, 9f, 12f, 9f)
        curveTo(13.7f, 9f, 15f, 10.3f, 15f, 12f); close()
        moveTo(6f, 12f); lineTo(6.1f, 12f)
        moveTo(18f, 12f); lineTo(18.1f, 12f)
    }
    val Search: ImageVector = lineIcon("Search") {
        moveTo(19f, 11f); curveTo(19f, 15.4f, 15.4f, 19f, 11f, 19f)
        curveTo(6.6f, 19f, 3f, 15.4f, 3f, 11f); curveTo(3f, 6.6f, 6.6f, 3f, 11f, 3f)
        curveTo(15.4f, 3f, 19f, 6.6f, 19f, 11f); close()
        moveTo(17f, 17f); lineTo(22f, 22f)
    }
    val Profile: ImageVector = lineIcon("Profile") {
        moveTo(16f, 8f); curveTo(16f, 10.2f, 14.2f, 12f, 12f, 12f)
        curveTo(9.8f, 12f, 8f, 10.2f, 8f, 8f); curveTo(8f, 5.8f, 9.8f, 4f, 12f, 4f)
        curveTo(14.2f, 4f, 16f, 5.8f, 16f, 8f); close()
        moveTo(4f, 21f); curveTo(4.8f, 16.8f, 7.5f, 14.5f, 12f, 14.5f)
        curveTo(16.5f, 14.5f, 19.2f, 16.8f, 20f, 21f)
    }
    val Messages: ImageVector = ImageVector.Builder(
        name = "Messages",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        ) {
            moveTo(5f, 5f)
            curveTo(3.9f, 5f, 3f, 5.9f, 3f, 7f)
            lineTo(3f, 15f)
            curveTo(3f, 16.1f, 3.9f, 17f, 5f, 17f)
            lineTo(8f, 17f)
            lineTo(6f, 21f)
            lineTo(12f, 17f)
            lineTo(19f, 17f)
            curveTo(20.1f, 17f, 21f, 16.1f, 21f, 15f)
            lineTo(21f, 7f)
            curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f)
            close()
        }
    }.build()

    val Contacts: ImageVector = ImageVector.Builder(
        name = "Contacts",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        ) {
            moveTo(16f, 8f)
            curveTo(16f, 10.2f, 14.2f, 12f, 12f, 12f)
            curveTo(9.8f, 12f, 8f, 10.2f, 8f, 8f)
            curveTo(8f, 5.8f, 9.8f, 4f, 12f, 4f)
            curveTo(14.2f, 4f, 16f, 5.8f, 16f, 8f)
            close()
            moveTo(4f, 21f)
            curveTo(4.8f, 16.8f, 7.5f, 14.5f, 12f, 14.5f)
            curveTo(16.5f, 14.5f, 19.2f, 16.8f, 20f, 21f)
        }
    }.build()

    val Channels: ImageVector = ImageVector.Builder(
        name = "Channels",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        ) {
            moveTo(21f, 12f)
            curveTo(21f, 17f, 17f, 21f, 12f, 21f)
            curveTo(7f, 21f, 3f, 17f, 3f, 12f)
            curveTo(3f, 7f, 7f, 3f, 12f, 3f)
            curveTo(17f, 3f, 21f, 7f, 21f, 12f)
            close()
            moveTo(14.8f, 8.2f)
            lineTo(12.7f, 13.1f)
            lineTo(8.2f, 15.8f)
            lineTo(10.3f, 10.9f)
            close()
        }
    }.build()

    val Dynamic: ImageVector = ImageVector.Builder(
        name = "Dynamic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        ) {
            moveTo(12f, 2f)
            lineTo(14.2f, 9.8f)
            lineTo(22f, 12f)
            lineTo(14.2f, 14.2f)
            lineTo(12f, 22f)
            lineTo(9.8f, 14.2f)
            lineTo(2f, 12f)
            lineTo(9.8f, 9.8f)
            close()
        }
    }.build()
}

private fun lineIcon(
    name: String,
    block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.9f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block
    )
}.build()


// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.VerticalAlignmentLine
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonara.app.data.Appearance
import com.sonara.app.data.ColorExtractionMode
import com.sonara.app.ui.player.PlayerExpressiveColors
import com.sonara.app.ui.player.rememberSmoothArtworkColorSeed
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeExpressive
import dev.pascal.oneuikit.MonetTones
import dev.pascal.oneuikit.OneUiPalette
import dev.pascal.oneuikit.OneUiWidgets
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.basic.ButtonColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import kotlin.math.roundToInt

enum class AppUiStyle { HYPER, MATERIAL, ONE }

val LocalAppUiStyle = staticCompositionLocalOf { AppUiStyle.HYPER }

val LocalAdvancedMaterialEnabled = staticCompositionLocalOf { true }


@Immutable
internal data class AuraExpressiveScheme(
    val dark: Boolean,
    val surface: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val outline: Color,
    val outlineVariant: Color,
) {
    fun toPlayerExpressiveColors(): PlayerExpressiveColors = PlayerExpressiveColors(
        dark = dark,
        surface = surface,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        outlineVariant = outlineVariant,
        activeInk = onSurface,
        secondaryInk = lerp(onSurfaceVariant, primary, if (dark) .40f else .32f),
        timeInk = lerp(onSurfaceVariant, primary, .24f),
        iconInk = lerp(onSurfaceVariant, secondary, .28f),
        dragHandleColor = lerp(onSurfaceVariant, primary, .35f).copy(alpha = if (dark) .70f else .56f),
    )
}

internal val LocalAuraExpressiveScheme = staticCompositionLocalOf<AuraExpressiveScheme?> { null }
internal val LocalAuraOklabScheme = staticCompositionLocalOf<OklabColorScheme?> { null }

internal fun <T> m3ExpressiveSpatialSpring() = spring<T>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

internal fun <T> m3ExpressiveEffectsSpring() = spring<T>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
)

internal const val DEFAULT_MATERIAL_EXPRESSIVE_SEED: Int = 0xFF6750A4.toInt()
internal val ThemeColorTransitionEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal const val THEME_COLOR_TRANSITION_MS: Int = 520
internal const val THEME_COLOR_PREVIEW_MS: Int = 90

internal fun lerpAuraExpressiveScheme(
    start: AuraExpressiveScheme,
    stop: AuraExpressiveScheme,
    fraction: Float,
): AuraExpressiveScheme {
    val t = fraction.coerceIn(0f, 1f)
    return AuraExpressiveScheme(
        dark = stop.dark,
        surface = lerp(start.surface, stop.surface, t),
        surfaceContainerLowest = lerp(start.surfaceContainerLowest, stop.surfaceContainerLowest, t),
        surfaceContainerLow = lerp(start.surfaceContainerLow, stop.surfaceContainerLow, t),
        surfaceContainer = lerp(start.surfaceContainer, stop.surfaceContainer, t),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, stop.surfaceContainerHigh, t),
        surfaceContainerHighest = lerp(start.surfaceContainerHighest, stop.surfaceContainerHighest, t),
        onSurface = lerp(start.onSurface, stop.onSurface, t),
        onSurfaceVariant = lerp(start.onSurfaceVariant, stop.onSurfaceVariant, t),
        primary = lerp(start.primary, stop.primary, t),
        onPrimary = lerp(start.onPrimary, stop.onPrimary, t),
        primaryContainer = lerp(start.primaryContainer, stop.primaryContainer, t),
        onPrimaryContainer = lerp(start.onPrimaryContainer, stop.onPrimaryContainer, t),
        secondary = lerp(start.secondary, stop.secondary, t),
        onSecondary = lerp(start.onSecondary, stop.onSecondary, t),
        secondaryContainer = lerp(start.secondaryContainer, stop.secondaryContainer, t),
        onSecondaryContainer = lerp(start.onSecondaryContainer, stop.onSecondaryContainer, t),
        tertiary = lerp(start.tertiary, stop.tertiary, t),
        onTertiary = lerp(start.onTertiary, stop.onTertiary, t),
        tertiaryContainer = lerp(start.tertiaryContainer, stop.tertiaryContainer, t),
        onTertiaryContainer = lerp(start.onTertiaryContainer, stop.onTertiaryContainer, t),
        error = lerp(start.error, stop.error, t),
        onError = lerp(start.onError, stop.onError, t),
        errorContainer = lerp(start.errorContainer, stop.errorContainer, t),
        onErrorContainer = lerp(start.onErrorContainer, stop.onErrorContainer, t),
        outline = lerp(start.outline, stop.outline, t),
        outlineVariant = lerp(start.outlineVariant, stop.outlineVariant, t),
    )
}

internal fun lerpMiuixColors(start: Colors, stop: Colors, fraction: Float): Colors {
    val t = fraction.coerceIn(0f, 1f)
    return stop.copy(
        primary = lerp(start.primary, stop.primary, t),
        onPrimary = lerp(start.onPrimary, stop.onPrimary, t),
        primaryVariant = lerp(start.primaryVariant, stop.primaryVariant, t),
        onPrimaryVariant = lerp(start.onPrimaryVariant, stop.onPrimaryVariant, t),
        error = lerp(start.error, stop.error, t),
        onError = lerp(start.onError, stop.onError, t),
        errorContainer = lerp(start.errorContainer, stop.errorContainer, t),
        onErrorContainer = lerp(start.onErrorContainer, stop.onErrorContainer, t),
        disabledPrimary = lerp(start.disabledPrimary, stop.disabledPrimary, t),
        disabledOnPrimary = lerp(start.disabledOnPrimary, stop.disabledOnPrimary, t),
        disabledPrimaryButton = lerp(start.disabledPrimaryButton, stop.disabledPrimaryButton, t),
        disabledOnPrimaryButton = lerp(start.disabledOnPrimaryButton, stop.disabledOnPrimaryButton, t),
        disabledPrimarySlider = lerp(start.disabledPrimarySlider, stop.disabledPrimarySlider, t),
        primaryContainer = lerp(start.primaryContainer, stop.primaryContainer, t),
        onPrimaryContainer = lerp(start.onPrimaryContainer, stop.onPrimaryContainer, t),
        secondary = lerp(start.secondary, stop.secondary, t),
        onSecondary = lerp(start.onSecondary, stop.onSecondary, t),
        secondaryVariant = lerp(start.secondaryVariant, stop.secondaryVariant, t),
        onSecondaryVariant = lerp(start.onSecondaryVariant, stop.onSecondaryVariant, t),
        disabledSecondary = lerp(start.disabledSecondary, stop.disabledSecondary, t),
        disabledOnSecondary = lerp(start.disabledOnSecondary, stop.disabledOnSecondary, t),
        disabledSecondaryVariant = lerp(start.disabledSecondaryVariant, stop.disabledSecondaryVariant, t),
        disabledOnSecondaryVariant = lerp(start.disabledOnSecondaryVariant, stop.disabledOnSecondaryVariant, t),
        secondaryContainer = lerp(start.secondaryContainer, stop.secondaryContainer, t),
        onSecondaryContainer = lerp(start.onSecondaryContainer, stop.onSecondaryContainer, t),
        secondaryContainerVariant = lerp(start.secondaryContainerVariant, stop.secondaryContainerVariant, t),
        onSecondaryContainerVariant = lerp(start.onSecondaryContainerVariant, stop.onSecondaryContainerVariant, t),
        tertiaryContainer = lerp(start.tertiaryContainer, stop.tertiaryContainer, t),
        onTertiaryContainer = lerp(start.onTertiaryContainer, stop.onTertiaryContainer, t),
        tertiaryContainerVariant = lerp(start.tertiaryContainerVariant, stop.tertiaryContainerVariant, t),
        background = lerp(start.background, stop.background, t),
        onBackground = lerp(start.onBackground, stop.onBackground, t),
        onBackgroundVariant = lerp(start.onBackgroundVariant, stop.onBackgroundVariant, t),
        surface = lerp(start.surface, stop.surface, t),
        onSurface = lerp(start.onSurface, stop.onSurface, t),
        surfaceVariant = lerp(start.surfaceVariant, stop.surfaceVariant, t),
        onSurfaceSecondary = lerp(start.onSurfaceSecondary, stop.onSurfaceSecondary, t),
        onSurfaceVariantSummary = lerp(start.onSurfaceVariantSummary, stop.onSurfaceVariantSummary, t),
        onSurfaceVariantActions = lerp(start.onSurfaceVariantActions, stop.onSurfaceVariantActions, t),
        disabledOnSurface = lerp(start.disabledOnSurface, stop.disabledOnSurface, t),
        surfaceContainer = lerp(start.surfaceContainer, stop.surfaceContainer, t),
        onSurfaceContainer = lerp(start.onSurfaceContainer, stop.onSurfaceContainer, t),
        onSurfaceContainerVariant = lerp(start.onSurfaceContainerVariant, stop.onSurfaceContainerVariant, t),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, stop.surfaceContainerHigh, t),
        onSurfaceContainerHigh = lerp(start.onSurfaceContainerHigh, stop.onSurfaceContainerHigh, t),
        surfaceContainerHighest = lerp(start.surfaceContainerHighest, stop.surfaceContainerHighest, t),
        onSurfaceContainerHighest = lerp(start.onSurfaceContainerHighest, stop.onSurfaceContainerHighest, t),
        outline = lerp(start.outline, stop.outline, t),
        dividerLine = lerp(start.dividerLine, stop.dividerLine, t),
        windowDimming = lerp(start.windowDimming, stop.windowDimming, t),
        sliderKeyPoint = lerp(start.sliderKeyPoint, stop.sliderKeyPoint, t),
        sliderKeyPointForeground = lerp(start.sliderKeyPointForeground, stop.sliderKeyPointForeground, t),
        sliderBackground = lerp(start.sliderBackground, stop.sliderBackground, t),
    )
}

private fun miuixColorsFingerprint(c: Colors): Long {
    var h = -0x340d631b7bdddcdbL
    fun mix(color: Color) {
        h = (h xor color.value.toLong()) * 0x100000001b3L
    }
    mix(c.primary); mix(c.onPrimary); mix(c.primaryVariant); mix(c.onPrimaryVariant)
    mix(c.error); mix(c.onError); mix(c.errorContainer); mix(c.onErrorContainer)
    mix(c.disabledPrimary); mix(c.disabledOnPrimary); mix(c.disabledPrimaryButton)
    mix(c.disabledOnPrimaryButton); mix(c.disabledPrimarySlider)
    mix(c.primaryContainer); mix(c.onPrimaryContainer)
    mix(c.secondary); mix(c.onSecondary); mix(c.secondaryVariant); mix(c.onSecondaryVariant)
    mix(c.disabledSecondary); mix(c.disabledOnSecondary); mix(c.disabledSecondaryVariant)
    mix(c.disabledOnSecondaryVariant); mix(c.secondaryContainer); mix(c.onSecondaryContainer)
    mix(c.secondaryContainerVariant); mix(c.onSecondaryContainerVariant)
    mix(c.tertiaryContainer); mix(c.onTertiaryContainer); mix(c.tertiaryContainerVariant)
    mix(c.background); mix(c.onBackground); mix(c.onBackgroundVariant)
    mix(c.surface); mix(c.onSurface); mix(c.surfaceVariant); mix(c.onSurfaceSecondary)
    mix(c.onSurfaceVariantSummary); mix(c.onSurfaceVariantActions); mix(c.disabledOnSurface)
    mix(c.surfaceContainer); mix(c.onSurfaceContainer); mix(c.onSurfaceContainerVariant)
    mix(c.surfaceContainerHigh); mix(c.onSurfaceContainerHigh)
    mix(c.surfaceContainerHighest); mix(c.onSurfaceContainerHighest)
    mix(c.outline); mix(c.dividerLine); mix(c.windowDimming)
    mix(c.sliderKeyPoint); mix(c.sliderKeyPointForeground); mix(c.sliderBackground)
    return h
}

@Composable
internal fun rememberAnimatedMiuixColors(
    target: Colors,
    durationMillis: Int = THEME_COLOR_TRANSITION_MS,
): Colors {
    val targetKey = miuixColorsFingerprint(target)
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    var toKey by remember { mutableStateOf(targetKey) }
    val progress = remember { Animatable(1f) }
    val current = if (progress.value >= 1f) to else lerpMiuixColors(from, to, progress.value)
    val latestCurrent by rememberUpdatedState(current)
    val latestTarget by rememberUpdatedState(target)
    LaunchedEffect(targetKey) {
        if (toKey != targetKey) {
            from = latestCurrent
            to = latestTarget
            toKey = targetKey
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMillis, easing = ThemeColorTransitionEasing),
            )
        }
    }
    return current
}

@Composable
internal fun rememberAuraExpressiveScheme(
    seed: Int,
    isDark: Boolean,
    durationMillis: Int = THEME_COLOR_TRANSITION_MS,
): AuraExpressiveScheme {
    val target = remember(seed, isDark) {
        val scheme = SchemeExpressive(Hct.fromInt(seed), isDark, 0.0, ColorSpec.SpecVersion.SPEC_2025)
        AuraExpressiveScheme(
            dark = isDark,
            surface = Color(scheme.surface),
            surfaceContainerLowest = Color(scheme.surfaceContainerLowest),
            surfaceContainerLow = Color(scheme.surfaceContainerLow),
            surfaceContainer = Color(scheme.surfaceContainer),
            surfaceContainerHigh = Color(scheme.surfaceContainerHigh),
            surfaceContainerHighest = Color(scheme.surfaceContainerHighest),
            onSurface = Color(scheme.onSurface),
            onSurfaceVariant = Color(scheme.onSurfaceVariant),
            primary = Color(scheme.primary),
            onPrimary = Color(scheme.onPrimary),
            primaryContainer = Color(scheme.primaryContainer),
            onPrimaryContainer = Color(scheme.onPrimaryContainer),
            secondary = Color(scheme.secondary),
            onSecondary = Color(scheme.onSecondary),
            secondaryContainer = Color(scheme.secondaryContainer),
            onSecondaryContainer = Color(scheme.onSecondaryContainer),
            tertiary = Color(scheme.tertiary),
            onTertiary = Color(scheme.onTertiary),
            tertiaryContainer = Color(scheme.tertiaryContainer),
            onTertiaryContainer = Color(scheme.onTertiaryContainer),
            error = Color(scheme.error),
            onError = Color(scheme.onError),
            errorContainer = Color(scheme.errorContainer),
            onErrorContainer = Color(scheme.onErrorContainer),
            outline = Color(scheme.outline),
            outlineVariant = Color(scheme.outlineVariant),
        )
    }
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val current = if (progress.value >= 1f) to else lerpAuraExpressiveScheme(from, to, progress.value)
    val latestCurrent by rememberUpdatedState(current)
    LaunchedEffect(target) {
        if (to != target) {
            from = latestCurrent
            to = target
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMillis, easing = ThemeColorTransitionEasing),
            )
        }
    }
    return current
}

internal fun Colors.withExpressiveColors(e: AuraExpressiveScheme): Colors = copy(
    primary = e.primary,
    onPrimary = e.onPrimary,
    primaryVariant = e.primaryContainer,
    onPrimaryVariant = e.onPrimaryContainer,
    error = e.error,
    onError = e.onError,
    errorContainer = e.errorContainer,
    onErrorContainer = e.onErrorContainer,
    disabledPrimary = e.onSurface.copy(alpha = 0.12f),
    disabledOnPrimary = e.onSurface.copy(alpha = 0.38f),
    disabledPrimaryButton = e.onSurface.copy(alpha = 0.12f),
    disabledOnPrimaryButton = e.onSurface.copy(alpha = 0.38f),
    disabledPrimarySlider = e.onSurface.copy(alpha = 0.38f),
    primaryContainer = e.primaryContainer,
    onPrimaryContainer = e.onPrimaryContainer,
    secondary = e.secondary,
    onSecondary = e.onSecondary,
    secondaryVariant = e.secondaryContainer,
    onSecondaryVariant = e.onSecondaryContainer,
    secondaryContainer = e.secondaryContainer,
    onSecondaryContainer = e.onSecondaryContainer,
    secondaryContainerVariant = e.secondaryContainer,
    onSecondaryContainerVariant = e.onSecondaryContainer,
    tertiaryContainer = e.tertiaryContainer,
    onTertiaryContainer = e.onTertiaryContainer,
    tertiaryContainerVariant = e.tertiaryContainer,
    background = e.surface,
    onBackground = e.onSurface,
    onBackgroundVariant = e.onSurfaceVariant,
    surface = e.surface,
    onSurface = e.onSurface,
    surfaceVariant = e.surfaceContainerHigh,
    onSurfaceSecondary = e.onSurfaceVariant,
    onSurfaceVariantSummary = e.onSurfaceVariant,
    onSurfaceVariantActions = e.onSurfaceVariant,
    disabledOnSurface = e.onSurface.copy(alpha = 0.38f),
    surfaceContainer = e.surfaceContainer,
    onSurfaceContainer = e.onSurface,
    onSurfaceContainerVariant = e.onSurfaceVariant,
    surfaceContainerHigh = e.surfaceContainerHigh,
    onSurfaceContainerHigh = e.onSurface,
    surfaceContainerHighest = e.surfaceContainerHighest,
    onSurfaceContainerHighest = e.onSurface,
    outline = e.outline,
    dividerLine = e.outlineVariant.copy(alpha = 0.55f),
    sliderKeyPoint = e.primary.copy(alpha = 0.35f),
    sliderKeyPointForeground = e.primary,
    sliderBackground = e.secondaryContainer,
)

@Composable
internal fun ProvideAuraAppTheme(
    settings: Appearance,
    previewColor: Int? = null,
    coverArtwork: String = "",
    textStyles: TextStyles = remember { auraTextStyles() },
    content: @Composable () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val systemSeed = MonetTones.seedOf(context).takeIf { it != 0 }
        ?: context.getColor(android.R.color.system_accent1_500)
    val coverSeed = if (settings.dynamicColorEnabled && settings.color == "cover") {
        rememberSmoothArtworkColorSeed(
            artwork = coverArtwork,
            useOklab = settings.isOklabColor,
            fallbackSeed = systemSeed,
        )
    } else {
        null
    }
    val seed = when (settings.color) {
        "custom" -> previewColor ?: settings.customColor
        "cover" -> coverSeed ?: systemSeed
        "system" -> systemSeed
        else -> colorPresets.firstOrNull { it.first == settings.color }?.third?.toInt()
    }
    val controller = remember(
        settings.theme,
        settings.colorExtractionMode,
        seed,
        settings.palette,
        settings.colorSpec,
    ) {
        val mode = if (settings.colorExtractionMode == ColorExtractionMode.MONET) when (settings.theme) {
            "light" -> ColorSchemeMode.MonetLight
            "dark" -> ColorSchemeMode.MonetDark
            else -> ColorSchemeMode.MonetSystem
        } else when (settings.theme) {
            "light" -> ColorSchemeMode.Light
            "dark" -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        }
        ThemeController(
            mode,
            keyColor = seed?.let(::Color),
            paletteStyle = paletteStyles[settings.palette.coerceIn(paletteStyles.indices)],
            colorSpec = if (settings.colorSpec == 0) ThemeColorSpec.Spec2021 else ThemeColorSpec.Spec2025,
        )
    }
    val colorStyle = remember(settings.colorExtractionMode, settings.palette) {
        AuraColorStyle(mode = settings.colorExtractionMode, palette = settings.palette)
    }
    val colorTransitionMs = if (previewColor != null) THEME_COLOR_PREVIEW_MS else THEME_COLOR_TRANSITION_MS
    CompositionLocalProvider(
        LocalAdvancedMaterialEnabled provides !settings.disableAdvancedMaterial,
        LocalAuraColorStyle provides colorStyle,
    ) {
        AuraUiTheme(
            themeMode = settings.theme,
            uiStyle = settings.uiStyle,
            colorExtractionMode = settings.colorExtractionMode,
            paletteIndex = settings.palette,
            seed = seed,
            useSystemSeed = settings.color == "system",
            colorTransitionMs = colorTransitionMs,
            controller = controller,
            textStyles = textStyles,
        ) {
            ProvideAuraCouiTheme(settings.dynamicColorEnabled, content)
        }
    }
}

@Composable
internal fun AuraUiTheme(
    themeMode: String,
    uiStyle: String,
    colorExtractionMode: ColorExtractionMode,
    paletteIndex: Int,
    seed: Int?,
    useSystemSeed: Boolean = false,
    colorTransitionMs: Int = THEME_COLOR_TRANSITION_MS,
    controller: ThemeController,
    textStyles: TextStyles,
    content: @Composable () -> Unit,
) {
    val style = when (uiStyle) {
        "material" -> AppUiStyle.MATERIAL
        "one" -> AppUiStyle.ONE
        else -> AppUiStyle.HYPER
    }
    val isDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val isOklab = colorExtractionMode == ColorExtractionMode.OKLAB
    val isMonet = colorExtractionMode == ColorExtractionMode.MONET
    val oklabScheme = if (isOklab) {
        rememberOklabScheme(seed ?: DEFAULT_OKLAB_SEED, isDark, paletteIndex, durationMillis = colorTransitionMs)
    } else null
    val expressiveSeed = if (colorExtractionMode != ColorExtractionMode.OFF && seed != null) seed else DEFAULT_MATERIAL_EXPRESSIVE_SEED
    val expressiveScheme = if (isOklab && oklabScheme != null) {
        oklabScheme.toAuraExpressiveScheme()
    } else {
        rememberAuraExpressiveScheme(expressiveSeed, isDark, durationMillis = colorTransitionMs)
    }
    when (style) {
        AppUiStyle.MATERIAL -> {
            val base = if (isDark) darkColorScheme() else lightColorScheme()
            val mapped = base.withExpressiveColors(expressiveScheme)
            MiuixTheme(colors = mapped, textStyles = textStyles) {
                CompositionLocalProvider(
                    LocalAppUiStyle provides AppUiStyle.MATERIAL,
                    LocalAuraExpressiveScheme provides expressiveScheme,
                    LocalAuraOklabScheme provides oklabScheme,
                    content = content,
                )
            }
        }
        AppUiStyle.ONE -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            val targetOnePalette = if (isOklab) {
                val targetOklabTones = remember(seed, isDark, paletteIndex) {
                    OklabThemeEngine.generateScheme(seed ?: DEFAULT_OKLAB_SEED, isDark, paletteIndex).toOneUiMonetTones()
                }
                remember(context, isDark, targetOklabTones) {
                    OneUiPalette(
                        context = context,
                        forceDark = isDark,
                        useMonet = true,
                        overrideTones = targetOklabTones,
                    )
                }
            } else {
                val customSeed = if (useSystemSeed) null else seed
                remember(context, isDark, isMonet, customSeed) {
                    OneUiPalette(
                        context = context,
                        forceDark = isDark,
                        useMonet = isMonet,
                        customSeed = customSeed,
                    )
                }
            }
            val onePalette = rememberAnimatedOneUiPalette(targetOnePalette, durationMillis = colorTransitionMs)
            val oneWidgets = remember(context, onePalette) {
                OneUiWidgets(context, onePalette)
            }
            val base = if (isDark) darkColorScheme() else lightColorScheme()
            val mapped = base.withOneUiColors(onePalette)
            MiuixTheme(colors = mapped, textStyles = textStyles) {
                CompositionLocalProvider(
                    LocalAppUiStyle provides AppUiStyle.ONE,
                    LocalAuraOneUiPalette provides onePalette,
                    LocalAuraOneUiWidgets provides oneWidgets,
                    LocalAuraOklabScheme provides oklabScheme,
                    LocalAuraExpressiveScheme provides onePalette.toPlayerExpressiveColors().let { p ->
                        expressiveScheme.copy(
                            dark = p.dark,
                            surface = p.surface,
                            surfaceContainerLowest = p.surfaceContainerLow,
                            surfaceContainerLow = p.surfaceContainerLow,
                            surfaceContainer = p.surfaceContainer,
                            surfaceContainerHigh = p.surfaceContainerHigh,
                            surfaceContainerHighest = p.surfaceContainerHighest,
                            onSurface = p.onSurface,
                            onSurfaceVariant = p.onSurfaceVariant,
                            primary = p.primary,
                            onPrimary = p.onPrimary,
                            primaryContainer = p.primaryContainer,
                            onPrimaryContainer = p.onPrimaryContainer,
                            secondary = p.secondary,
                            secondaryContainer = p.secondaryContainer,
                            onSecondaryContainer = p.onSecondaryContainer,
                            tertiaryContainer = p.tertiaryContainer,
                            onTertiaryContainer = p.onTertiaryContainer,
                            outlineVariant = p.outlineVariant,
                        )
                    },
                    content = content,
                )
            }
        }
        AppUiStyle.HYPER -> {
            val targetColors = if (isOklab) {
                val rawOklab = remember(seed, isDark, paletteIndex) {
                    OklabThemeEngine.generateScheme(seed ?: DEFAULT_OKLAB_SEED, isDark, paletteIndex)
                }
                val base = if (isDark) darkColorScheme() else lightColorScheme()
                remember(base, rawOklab) { base.withOklabColors(rawOklab) }
            } else {
                controller.currentColors()
            }
            val animatedColors = rememberAnimatedMiuixColors(targetColors, durationMillis = colorTransitionMs)
            MiuixTheme(colors = animatedColors, textStyles = textStyles) {
                CompositionLocalProvider(
                    LocalAppUiStyle provides AppUiStyle.HYPER,
                    LocalAuraExpressiveScheme provides expressiveScheme,
                    LocalAuraOklabScheme provides if (isOklab) oklabScheme else null,
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun rememberActiveExpressiveScheme(): AuraExpressiveScheme {
    LocalAuraExpressiveScheme.current?.let { return it }
    val isDark = MiuixTheme.colorScheme.surface.luminance() < .5f
    return rememberAuraExpressiveScheme(DEFAULT_MATERIAL_EXPRESSIVE_SEED, isDark)
}

private object ExpressiveColumnScope : ColumnScope {
    override fun Modifier.weight(weight: Float, fill: Boolean): Modifier = this
    override fun Modifier.align(alignment: Alignment.Horizontal): Modifier = this
    override fun Modifier.alignBy(alignmentLine: VerticalAlignmentLine): Modifier = this
    override fun Modifier.alignBy(alignmentLineBlock: (Measured) -> Int): Modifier = this
}



@Composable
internal fun MaterialExpressivePreferenceRow(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = {
        val scheme = rememberActiveExpressiveScheme()
        Image(
            imageVector = MiuixIcons.Basic.ArrowRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            colorFilter = ColorFilter.tint(scheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else .38f)),
        )
    },
) {
    val scheme = rememberActiveExpressiveScheme()
    val alpha = if (enabled) 1f else .38f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = scheme.onSurface.copy(alpha = alpha),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!summary.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = scheme.onSurfaceVariant.copy(alpha = alpha),
                    fontSize = 13.sp,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
internal fun MaterialExpressiveSwitch(
    checked: Boolean,
    enabled: Boolean = true,
    pressed: Boolean = false,
) {
    val scheme = rememberActiveExpressiveScheme()
    val alpha = if (enabled) 1f else .38f
    val trackColor by animateColorAsState(
        targetValue = if (checked) scheme.primary else scheme.surfaceContainerHighest,
        animationSpec = m3ExpressiveEffectsSpring(),
        label = "m3eSwitchTrack",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) Color.Transparent else scheme.outline,
        animationSpec = m3ExpressiveEffectsSpring(),
        label = "m3eSwitchBorder",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) scheme.onPrimary else scheme.outline,
        animationSpec = m3ExpressiveEffectsSpring(),
        label = "m3eSwitchThumbColor",
    )
    val thumbProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = m3ExpressiveSpatialSpring(),
        label = "m3eSwitchProgress",
    )
    val thumbSize by animateDpAsState(
        targetValue = when {
            pressed -> 28.dp
            checked -> 24.dp
            else -> 16.dp
        },
        animationSpec = m3ExpressiveSpatialSpring(),
        label = "m3eSwitchThumbSize",
    )
    val trackWidth = 52.dp
    val trackHeight = 32.dp
    Box(
        modifier = Modifier
            .size(trackWidth, trackHeight)
            .alpha(alpha)
            .clip(CircleShape)
            .background(trackColor)
            .then(
                if (checked) Modifier else Modifier.border(2.dp, borderColor, CircleShape)
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val minOffsetPx = with(density) { (16.dp - thumbSize / 2).toPx() }
        val maxOffsetPx = with(density) { (trackWidth - 16.dp - thumbSize / 2).toPx() }
        val offsetPx = minOffsetPx + (maxOffsetPx - minOffsetPx) * thumbProgress
        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(offsetPx.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Canvas(Modifier.size(14.dp)) {
                    val stroke = 2.dp.toPx()
                    drawLine(
                        color = scheme.primary,
                        start = Offset(size.width * .18f, size.height * .52f),
                        end = Offset(size.width * .42f, size.height * .76f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = scheme.primary,
                        start = Offset(size.width * .42f, size.height * .76f),
                        end = Offset(size.width * .84f, size.height * .26f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}


@Composable
internal fun MaterialExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = rememberActiveExpressiveScheme()
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val normalized = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val haptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(normalized) }
    val onChangeState by rememberUpdatedState(onValueChange)
    val onFinishedState by rememberUpdatedState(onValueChangeFinished)
    val displayed = if (dragging) dragFraction else normalized
    val animatedHandleWidth by animateDpAsState(
        targetValue = if (dragging) 2.5.dp else 4.dp,
        animationSpec = m3ExpressiveSpatialSpring(),
        label = "m3eSliderHandle",
    )

    fun mapFraction(fraction: Float): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        val raw = valueRange.start + clamped * span
        if (steps <= 0) return raw
        val interval = span / (steps + 1)
        if (interval <= 0f) return raw
        return (valueRange.start + ((raw - valueRange.start) / interval).roundToInt() * interval)
            .coerceIn(valueRange.start, valueRange.endInclusive)
    }

    val activeColor = if (enabled) scheme.primary else scheme.onSurface.copy(alpha = .38f)
    val inactiveColor = if (enabled) scheme.secondaryContainer else scheme.onSurface.copy(alpha = .12f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .semantics {
                if (!enabled) disabled()
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                setProgress { target ->
                    onChangeState(target.coerceIn(valueRange.start, valueRange.endInclusive))
                    onFinishedState()
                    true
                }
            }
            .pointerInput(enabled, valueRange, steps) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    dragging = true
                    dragFraction = (down.position.x / w).coerceIn(0f, 1f)
                    onChangeState(mapFraction(dragFraction))
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        dragFraction = (change.position.x / w).coerceIn(0f, 1f)
                        onChangeState(mapFraction(dragFraction))
                    }
                    dragging = false
                    onFinishedState()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackHeight = 14.dp.toPx()
            val thumbW = animatedHandleWidth.toPx()
            val thumbH = 34.dp.toPx()
            val gap = 5.dp.toPx()
            val thumbX = (displayed * size.width).coerceIn(thumbW / 2f, (size.width - thumbW / 2f).coerceAtLeast(thumbW / 2f))
            val activeEnd = (thumbX - thumbW / 2f - gap).coerceAtLeast(0f)
            val inactiveStart = (thumbX + thumbW / 2f + gap).coerceAtMost(size.width)
            if (activeEnd > 2f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, cy - trackHeight / 2f),
                    size = Size(activeEnd, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f),
                )
            }
            val inactiveW = (size.width - inactiveStart).coerceAtLeast(0f)
            if (inactiveW > 2f) {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(inactiveStart, cy - trackHeight / 2f),
                    size = Size(inactiveW, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f),
                )
                // Expressive track end stop indicator dot
                if (inactiveW > trackHeight) {
                    drawCircle(
                        color = activeColor,
                        radius = 2.dp.toPx(),
                        center = Offset(size.width - trackHeight / 2f, cy),
                    )
                }
            }
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(thumbX - thumbW / 2f, cy - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f),
            )
        }
    }
}

@Composable
internal fun MaterialExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = rememberActiveExpressiveScheme()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 12.dp else 28.dp,
        animationSpec = m3ExpressiveSpatialSpring(),
        label = "m3eBtnCorner",
    )
    val defaultColors = colors ?: if (primary) {
        ButtonDefaults.buttonColors(
            color = scheme.primary,
            disabledColor = scheme.onSurface.copy(alpha = 0.12f),
            contentColor = scheme.onPrimary,
            disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
        )
    } else {
        ButtonDefaults.buttonColors(
            color = scheme.secondaryContainer,
            disabledColor = scheme.onSurface.copy(alpha = 0.12f),
            contentColor = scheme.onSecondaryContainer,
            disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
        )
    }
    top.yukonga.miuix.kmp.basic.Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        cornerRadius = corner,
        colors = defaultColors,
        content = content,
    )
}



internal const val MATERIAL_NAV_BASE_LABEL_SP: Float = 11f
internal const val MATERIAL_NAV_SELECTED_LABEL_SP: Float = MATERIAL_NAV_BASE_LABEL_SP * 1.08f

internal data class MaterialTabItemPlacement(
    val iconX: Int,
    val iconY: Int,
    val labelX: Int,
    val labelY: Int,
)

internal fun computeMaterialTabPlacement(
    slotWidth: Int,
    slotHeight: Int,
    iconWidth: Int,
    iconHeight: Int,
    labelWidth: Int,
    labelHeight: Int,
    gapPx: Int,
    slideOffsetPx: Float,
    spatialReveal: Float,
): MaterialTabItemPlacement {
    val iconX = ((slotWidth - iconWidth - (gapPx + labelWidth) * spatialReveal) / 2f).roundToInt()
    val iconY = (slotHeight - iconHeight) / 2
    val labelX = (iconX + iconWidth + gapPx - (1f - spatialReveal) * slideOffsetPx).roundToInt()
    val labelY = (slotHeight - labelHeight) / 2
    return MaterialTabItemPlacement(iconX, iconY, labelX, labelY)
}


@Composable
internal fun AuraCheckbox(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            OneUiCheckbox(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange, modifier = modifier)
            return
        }
        AppUiStyle.HYPER -> {
            Checkbox(
                state = ToggleableState(checked),
                enabled = enabled,
                onClick = onCheckedChange,
                modifier = modifier,
            )
            return
        }
        AppUiStyle.MATERIAL -> Unit
    }
    val scheme = rememberActiveExpressiveScheme()
    val haptics = LocalHapticFeedback.current
    val fill by animateColorAsState(
        targetValue = if (checked) scheme.primary else Color.Transparent,
        animationSpec = m3ExpressiveEffectsSpring(),
        label = "m3eCheckFill",
    )
    val border by animateColorAsState(
        targetValue = if (checked) scheme.primary else scheme.onSurfaceVariant,
        animationSpec = m3ExpressiveEffectsSpring(),
        label = "m3eCheckBorder",
    )
    val scale by animateFloatAsState(
        targetValue = if (checked) 1f else 0.94f,
        animationSpec = m3ExpressiveSpatialSpring(),
        label = "m3eCheckScale",
    )
    val alpha = if (enabled) 1f else .38f
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Checkbox) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .alpha(alpha)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(5.dp))
                .background(fill)
                .border(BorderStroke(2.dp, border), RoundedCornerShape(5.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Canvas(Modifier.size(13.dp)) {
                    val stroke = 2.dp.toPx()
                    drawLine(
                        color = scheme.onPrimary,
                        start = Offset(size.width * .18f, size.height * .52f),
                        end = Offset(size.width * .42f, size.height * .76f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = scheme.onPrimary,
                        start = Offset(size.width * .42f, size.height * .76f),
                        end = Offset(size.width * .84f, size.height * .26f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AuraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    useLabelAsPlaceholder: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    cornerRadius: Dp = 16.dp,
) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            OneUiTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = modifier,
                label = label,
                useLabelAsPlaceholder = useLabelAsPlaceholder,
                enabled = enabled,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                cornerRadius = cornerRadius,
            )
            return
        }
        AppUiStyle.HYPER -> {
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = modifier,
                label = label,
                useLabelAsPlaceholder = useLabelAsPlaceholder,
                enabled = enabled,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                cornerRadius = cornerRadius,
            )
            return
        }
        AppUiStyle.MATERIAL -> Unit
    }
    val scheme = rememberActiveExpressiveScheme()
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(cornerRadius.coerceAtMost(28.dp))
    val borderColor by animateColorAsState(
        targetValue = if (focused) scheme.primary else scheme.outlineVariant.copy(alpha = 0.7f),
        animationSpec = m3ExpressiveEffectsSpring(),
        label = "m3eFieldBorder",
    )
    val bgColor by animateColorAsState(
        targetValue = if (focused) scheme.surfaceContainerHigh else scheme.surfaceContainerHighest,
        animationSpec = m3ExpressiveEffectsSpring(),
        label = "m3eFieldBg",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (focused) 2.dp else 1.dp,
        animationSpec = m3ExpressiveSpatialSpring(),
        label = "m3eFieldBorderWidth",
    )
    val showTopLabel = label.isNotBlank() && (!useLabelAsPlaceholder || value.isNotEmpty() || focused)
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(shape)
            .background(bgColor, shape)
            .border(BorderStroke(borderWidth, borderColor), shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (showTopLabel) {
            Text(
                text = label,
                color = if (focused) scheme.primary else scheme.onSurfaceVariant,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            interactionSource = interactionSource,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            textStyle = TextStyle(
                color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f),
                fontSize = 15.5.sp,
            ),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && !showTopLabel && label.isNotBlank()) {
                        Text(
                            text = label,
                            color = scheme.onSurfaceVariant,
                            fontSize = 15.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

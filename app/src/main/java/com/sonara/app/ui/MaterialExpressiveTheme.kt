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

enum class AppUiStyle { HYPER, ONE }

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
    }
}

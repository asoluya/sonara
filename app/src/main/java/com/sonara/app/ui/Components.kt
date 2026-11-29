package com.sonara.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.luminance
import com.sonara.app.ui.navigation.NavigationMaterial
import com.sonara.app.ui.navigation.NavigationMaterialSettings
import com.sonara.app.ui.navigation.NavigationStyle
import com.sonara.app.ui.player.playerMiniBlurRadius
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

val LocalToolbarBackdrop = staticCompositionLocalOf<Backdrop?> { null }
val LocalDialogBackdrop = staticCompositionLocalOf<Backdrop?> { null }
/**
 * True while shell-level motion is running — page-stack transitions, root tab
 * transitions, the player morph, predictive-back gestures (r11). Glass surfaces
 * that sample the shell backdrop (bottom bar, mini player, home top tabs) skip
 * their kyant lens refraction while this is set: the backdrop texture changes
 * every frame during motion, so the lens would re-sample it per frame for a
 * refraction nobody can discern mid-animation. Blur/vibrancy/highlight stay
 * live; the lens returns untouched the moment motion settles, so the resting
 * look is unchanged. Non-static local: toggling it must recompose only the
 * readers, never the whole shell.
 */
internal val LocalGlassMotionActive = compositionLocalOf { false }
internal val LocalToolbarCollapsed = compositionLocalOf { 0f }
internal val LocalPageScroll = compositionLocalOf<ScrollBehavior?> { null }

@Composable
internal fun pageContentModifier(): Modifier {
    val scroll = LocalPageScroll.current
    return Modifier.fillMaxSize().then(if (scroll != null) Modifier.nestedScroll(scroll.nestedScrollConnection) else Modifier)
}
// Compatibility with imported MIUIX components. Aura always uses the MIUIX branch.
enum class AppInterfaceStyle { MIUIX, COLOR }
val LocalAppInterfaceStyle = staticCompositionLocalOf { AppInterfaceStyle.MIUIX }

@Composable
internal fun rememberModuleNavigationMaterial(style: String): com.sonara.app.ui.navigation.NavigationMaterial {
    val store = (LocalContext.current.applicationContext as com.sonara.app.AuraApplication).navigationMaterial
    val materials by store.state.collectAsState()
    val selected = NavigationStyle.fromPreference(style)
    return materials[selected] ?: NavigationMaterialSettings.defaults(selected)
}

internal data class FloatingGlassMaterialSpec(
    val blurRadius: Dp,
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val depthEffect: Boolean,
    val chromaticAberration: Boolean,
    val highlightAlpha: Float,
    val surfaceAlpha: Float,
)

internal fun resolveFloatingGlassMaterialSpec(
    material: NavigationMaterial,
    dark: Boolean,
    colorStyle: Boolean = false,
): FloatingGlassMaterialSpec {
    // Single material recipe shared by the top header tabs and the search glass;
    // it reads the same NavigationMaterial as the bottom navigation bar, so the
    // material parameters page steers both from one source.
    val baseSurfaceAlpha = if (colorStyle) .58f else if (dark) .30f else .42f
    val baseHighlightAlpha = if (colorStyle) .78f else if (dark) .78f else .96f
    return FloatingGlassMaterialSpec(
        blurRadius = if (colorStyle) 14.dp else playerMiniBlurRadius(material.blur),
        refractionHeight = 16.dp * material.thickness / 100f,
        refractionAmount = if (colorStyle) 0.dp else 32.dp * material.refraction / 100f,
        depthEffect = true,
        chromaticAberration = material.dispersion ?: false,
        highlightAlpha = if (colorStyle) baseHighlightAlpha else material.light(baseHighlightAlpha),
        surfaceAlpha = material.alpha(baseSurfaceAlpha),
    )
}

@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            OneUiGroup(title, content)
            return
        }
        AppUiStyle.MATERIAL, AppUiStyle.HYPER -> Unit
    }
    Column(Modifier.fillMaxWidth()) {
        SmallTitle(title, insideMargin = PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 4.dp))
        SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp), content = content)
    }
}

@Composable
fun Preference(title: String, summary: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            OneUiPreferenceRow(title = title, summary = summary, enabled = enabled, onClick = onClick)
            return
        }
        AppUiStyle.MATERIAL, AppUiStyle.HYPER -> Unit
    }
    top.yukonga.miuix.kmp.preference.ArrowPreference(title = title, summary = summary, enabled = enabled, onClick = onClick, insideMargin = CompactPreferencePadding)
}

@Composable
fun SwitchPreference(title: String, summary: String? = null, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            OneUiSwitchPreference(title = title, summary = summary, checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
            return
        }
        AppUiStyle.MATERIAL, AppUiStyle.HYPER -> Unit
    }
    top.yukonga.miuix.kmp.preference.SwitchPreference(checked = checked, onCheckedChange = onCheckedChange, title = title, summary = summary, enabled = enabled, insideMargin = CompactPreferencePadding)
}

@Composable
fun BlurAnimatedVisibility(visible: Boolean, label: String, content: @Composable () -> Unit) {
    val transition = updateTransition(visible, label = label)
    val blur by transition.animateFloat(transitionSpec = { SonaraMotion.fadeTween(220) }, label = "blur") { if (it) 0f else 8f }
    transition.AnimatedVisibility(
        visible = { it },
        enter = fadeIn(SonaraMotion.fadeTween(220)) + expandVertically(SonaraMotion.standardSpring()),
        exit = fadeOut(SonaraMotion.fadeTween(220)) + shrinkVertically(SonaraMotion.standardSpring()),
    ) {
        Box(Modifier.blur(blur.dp)) {
            content()
        }
    }
}

internal fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun SliderPreference(title: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, enabled: Boolean = true, steps: Int = 0, defaultValue: Float = range.start, centerValue: Float? = null, onChange: (Float) -> Unit) {
    EditableSliderPreference(value = value, onValueChange = onChange, onValueChangeFinished = {},
        title = title, valueText = valueText, valueRange = range, enabled = enabled, steps = steps, defaultValue = defaultValue, centerValue = centerValue)
}

@Composable
fun EmptyState(title: String, summary: String = "", action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("♫", fontSize = 48.sp, color = MiuixTheme.colorScheme.primary)
        Text(title, style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.SemiBold)
        if (summary.isNotBlank()) Text(summary, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = MiuixTheme.textStyles.body2)
        if (action != null) GlassDialogButton(onClick = onAction, colors = ButtonDefaults.buttonColorsPrimary()) { Text(action) }
    }
}

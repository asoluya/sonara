// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.sonara.app.ui.rememberModuleNavigationMaterial
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** One recipe for the real mini player and the material settings preview. */
@Composable
internal fun Modifier.miniPlayerMaterial(
    backdrop: Backdrop,
    style: String,
    shape: Shape,
    expansion: Float = 0f,
    settledBaseColor: Color? = null,
): Modifier {
    val dark = MiuixTheme.colorScheme.surface.luminance() < .5f
    if (!com.sonara.app.ui.LocalAdvancedMaterialEnabled.current) {
        val solidContainer = if (dark) Color(0xFF242424) else Color(0xFFF5F5F5)
        return this.background(solidContainer, shape)
    }
    // Skip expensive full-screen backdrop blur/refraction once the expanding container
    // has transitioned to the player's base surface.
    val progress = expansion.coerceIn(0f, 1f)
    if (progress >= .24f && settledBaseColor != null) {
        return background(settledBaseColor, shape)
    }
    val isMorphing = progress > .001f
    val glassFade = (1f - progress / .24f).coerceIn(0f, 1f)
    // r11: while shell motion runs (page/tab transitions, back gestures — and
    // this surface's own morph via the progress term below), the backdrop
    // texture changes every frame; skip the lens re-sampling entirely and
    // restore it verbatim when motion settles. See LocalGlassMotionActive.
    val shellMotion = com.sonara.app.ui.LocalGlassMotionActive.current
    val lensFade = if (shellMotion) 0f else (1f - progress / .12f).coerceIn(0f, 1f)
    val backingAlpha = if (settledBaseColor != null) (progress / .24f).coerceIn(0f, 1f) else 0f
    val material = rememberModuleNavigationMaterial(style)
    val tint = if (dark) Color.Black.copy(alpha = .30f)
        else Color(0xFFF5F5F5).copy(alpha = .42f)
    return drawBackdrop(backdrop = backdrop, shape = { shape }, effects = {
        vibrancy()
        blur(playerMiniBlurRadius(material.blur).toPx())
        if (lensFade > .01f) {
            val chromatic = !isMorphing && (material.dispersion ?: false)
            lens(
                16.dp.toPx() * material.thickness / 100f * lensFade,
                32.dp.toPx() * material.refraction / 100f * lensFade,
                depthEffect = !isMorphing,
                chromaticAberration = chromatic,
            )
        }
    }, highlight = if (glassFade > .01f) ({
        Highlight.Default.copy(alpha = material.light(if (dark) .78f else .96f) * glassFade)
    }) else null,
        shadow = null,
        onDrawSurface = {
            if (glassFade > .001f) drawRect(tint.copy(alpha = material.alpha(tint.alpha) * glassFade))
            if (settledBaseColor != null && backingAlpha > .001f) drawRect(settledBaseColor.copy(alpha = backingAlpha))
        })
}

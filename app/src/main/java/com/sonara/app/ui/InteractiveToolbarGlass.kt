// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sonara.app.ui.navigation.DampedDragAnimation
import com.sonara.app.ui.navigation.InteractiveHighlight
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import kotlin.math.abs

/** Shared toolbar material and touch/drag behavior, also used by the morphing lyric menu. */
@Composable
internal fun InteractiveToolbarGlass(
    modifier: Modifier,
    backdrop: Backdrop?,
    tint: Color,
    shape: Shape = CircleShape,
    glassAlpha: Float = 1f,
    opticalStrength: Float = 1f,
    blurRadius: Dp = TOOLBAR_GLASS_BLUR_RADIUS,
    refractionScale: Float = 1f,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val animationScope = rememberCoroutineScope()
    val drag = remember(animationScope) {
        DampedDragAnimation(animationScope, 0f, -1f..1f, .001f, 1f, 1.08f,
            onDragStopped = { animateToValue(0f) },
            onDrag = { size, amount -> updateValue((targetValue + amount.x / size.width.coerceAtLeast(1)).coerceIn(-1f, 1f)) },
            valueDampingRatio = SonaraMotion.SMALL_DAMPING,
            valueStiffness = SonaraMotion.SMALL_STIFFNESS)
    }
    val highlight = remember(animationScope) {
        InteractiveHighlight(animationScope) { size, offset ->
            Offset(offset.x.coerceIn(0f, size.width), offset.y.coerceIn(0f, size.height))
        }
    }
    val advancedMaterial = LocalAdvancedMaterialEnabled.current && top.yukonga.miuix.kmp.material.isRuntimeShaderSupported()
    val surfaceModifier = if (backdrop == null || !advancedMaterial) {
        Modifier.background(tint.copy(alpha = if (!LocalAdvancedMaterialEnabled.current) 1f else tint.alpha), shape)
    } else {
        Modifier.drawBackdrop(
            backdrop = backdrop, shape = { shape },
            effects = {
                vibrancy(); blur(blurRadius.toPx())
                lens((16.dp + 4.dp * drag.pressProgress).toPx(),
                    (32.dp + 8.dp * drag.pressProgress).toPx() * opticalStrength * refractionScale,
                    depthEffect = true,
                    chromaticAberration = opticalStrength >= .75f && refractionScale >= .75f)
            },
            highlight = { toolbarGlassHighlight(drag.pressProgress).let { it.copy(alpha = it.alpha * opticalStrength) } },
            // r35: no kyant Shadow element. It records its own offscreen layer
            // OUTSIDE this node's shape-clipped layer — a black shape fill in a
            // square-bounded layer, hollowed out only by a second Clear-mask
            // pass in the same record. On the first frame of a predictive-back
            // drag (the page subtree re-composites as the shell motion state
            // flips) that layer can present unmasked for one frame: a square
            // black block behind the round button. The halo is drawn by the
            // sibling below instead, in the normal composition pass.
            shadow = { null },
            innerShadow = null,
            layerBlock = {
                scaleX = drag.scaleX; scaleY = drag.scaleY
                val velocity = abs(drag.velocity.coerceIn(-1f, 1f))
                scaleX *= 1f + velocity * .12f; scaleY /= 1f + velocity * .08f
                translationX = drag.value * 5.dp.toPx()
            }, onDrawSurface = { drawRect(tint) },
        )
    }
    Box(modifier.then(highlight.gestureModifier).then(drag.modifier)
        .clickable(interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center) {
        if (backdrop != null && advancedMaterial) {
            // r35: the drop halo, replacing the kyant Shadow element — a plain
            // black circle, slightly larger than the button and blurred in
            // its own layer, so only the soft falloff ring shows around the
            // surface. Same resting read as the old shadow (black, ~5dp
            // falloff, slight downward bias), but it is ordinary content in
            // the composition pass: no separate record, no mask pass, and its
            // corners are transparent by construction — it can never present
            // as a square block on a gesture's first frame.
            Box(Modifier.matchParentSize().graphicsLayer {
                alpha = glassAlpha
                scaleX = 1.14f
                scaleY = 1.14f
                translationY = 1.dp.toPx()
            }.blur(5.dp).background(Color.Black.copy(alpha = .18f), CircleShape))
        }
        Box(Modifier.matchParentSize().graphicsLayer { alpha = glassAlpha }
            .then(surfaceModifier).then(highlight.modifier))
        content()
    }
}

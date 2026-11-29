package com.sonara.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.*
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.material.edgeStroke

/** All player menu surfaces share the same native MIUIX blur, Monet mixing and soft edge light. */
@Composable
internal fun Modifier.playerMenuMaterial(backdrop: Backdrop, tint: Color, radius: androidx.compose.ui.unit.Dp = 26.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val isLight = tint.luminance() >= 0.5f
    if (!com.sonara.app.ui.LocalAdvancedMaterialEnabled.current) {
        val fallbackBase = if (isLight) Color(0xFFF3F3F7) else Color(0xFF222226)
        val solidColor = if (tint.alpha >= .99f) tint else lerp(fallbackBase, tint.copy(alpha = 1f), tint.alpha)
        return background(solidColor, shape)
    }
    val colors = BlurDefaults.blurColors(listOf(BlendColorEntry(tint.copy(alpha = if (isLight) .72f else .62f))), saturation = 1.12f)
    return drawBackdrop(backdrop, shape = { shape }, effects = {
        blur(7.dp.toPx()); blendColors(colors); noiseDither(.004f)
    }).edgeStroke(
        shape = shape,
        stroke = if (isLight) EdgeStrokes.MiddleLight else EdgeStrokes.MiddleDark,
        alpha = if (isLight) .55f else .32f,
    )
}

/** Draws a native MIUIX [EdgeStroke] rim (0.9.5 successor of the removed blur Highlight API). */
internal fun DrawScope.drawMiuixEdgeStroke(
    stroke: EdgeStroke,
    shape: Shape,
    alpha: Float,
) {
    if (stroke.width <= 0.dp || alpha <= 0f) return
    if (size.width <= 0f || size.height <= 0f) return
    drawEdgeStroke(shape = shape, stroke = stroke, alpha = alpha)
}

package com.sonara.app.ui.player

import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import kotlin.math.max

/**
 * 封面取色用的六组色板（a1/a2/a3/n1/n2/error）。
 *
 * materialkolor 6.0.0 删除了 5.0.0 的 `com.materialkolor.palettes.CorePalette`，
 * 本类按 5.0.0 `CorePalette.of(argb)` 的原始语义复刻（常量经 javap 核对 5.0.0
 * 字节码：a1 色度取 max(种子色度, 48)、a2=16、a3 色相 +60 色度 24、n1=4、n2=8、
 * error 固定色相 25 色度 84），改用 6.0.0 仍在的 [TonalPalette] 实现，取色结果
 * 与旧版逐值一致。
 */
class AuraCorePalette private constructor(
    val a1: TonalPalette,
    val a2: TonalPalette,
    val a3: TonalPalette,
    val n1: TonalPalette,
    val n2: TonalPalette,
    val error: TonalPalette,
) {
    companion object {
        fun of(argb: Int): AuraCorePalette {
            val seed = Hct.fromInt(argb)
            val hue = seed.hue
            val chroma = seed.chroma
            return AuraCorePalette(
                a1 = TonalPalette.fromHueAndChroma(hue, max(chroma, 48.0)),
                a2 = TonalPalette.fromHueAndChroma(hue, 16.0),
                a3 = TonalPalette.fromHueAndChroma(hue + 60.0, 24.0),
                n1 = TonalPalette.fromHueAndChroma(hue, 4.0),
                n2 = TonalPalette.fromHueAndChroma(hue, 8.0),
                error = TonalPalette.fromHueAndChroma(25.0, 84.0),
            )
        }
    }
}

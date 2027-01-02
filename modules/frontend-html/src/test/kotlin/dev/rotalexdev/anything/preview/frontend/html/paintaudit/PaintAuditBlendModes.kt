package dev.rotalexdev.anything.preview.frontend.html.paintaudit

import dev.rotalexdev.anything.preview.unified.render.BlendMode
import kotlin.math.max
import kotlin.math.min

/*
 * Separable blend-mode formulas for the paint-audit rasterizer,
 * split from PaintAuditBlend.kt for the per-file function limit.
 */

/** Per-channel (separable) blend modes; null for the HSL modes. */
internal fun separableBlend(back: DoubleArray, src: DoubleArray, mode: BlendMode): DoubleArray? = when (mode) {
    BlendMode.Normal -> src
    BlendMode.Multiply -> DoubleArray(3) { back[it] * src[it] }
    BlendMode.Screen -> DoubleArray(3) { back[it] + src[it] - back[it] * src[it] }
    BlendMode.Overlay -> DoubleArray(3) { hardLight(src[it], back[it]) }
    BlendMode.Darken -> DoubleArray(3) { min(back[it], src[it]) }
    BlendMode.Lighten -> DoubleArray(3) { max(back[it], src[it]) }
    BlendMode.ColorDodge -> DoubleArray(3) { colorDodge(back[it], src[it]) }
    BlendMode.ColorBurn -> DoubleArray(3) { colorBurn(back[it], src[it]) }
    BlendMode.HardLight -> DoubleArray(3) { hardLight(back[it], src[it]) }
    BlendMode.SoftLight -> DoubleArray(3) { softLight(back[it], src[it]) }
    BlendMode.Difference -> DoubleArray(3) { kotlin.math.abs(back[it] - src[it]) }
    BlendMode.Exclusion -> DoubleArray(3) { back[it] + src[it] - 2 * back[it] * src[it] }
    BlendMode.PlusDarker -> DoubleArray(3) { max(0.0, back[it] + src[it] - 1) }
    BlendMode.PlusLighter -> DoubleArray(3) { min(1.0, back[it] + src[it]) }
    else -> null
}

internal fun colorDodge(backdrop: Double, source: Double): Double = when {
    backdrop == 0.0 -> 0.0
    source >= 1.0 -> 1.0
    else -> min(1.0, backdrop / (1 - source))
}

internal fun colorBurn(backdrop: Double, source: Double): Double = when {
    backdrop >= 1.0 -> 1.0
    source == 0.0 -> 0.0
    else -> 1 - min(1.0, (1 - backdrop) / source)
}

internal fun hardLight(backdrop: Double, source: Double): Double =
    if (source <= 0.5) 2 * backdrop * source else 1 - 2 * (1 - backdrop) * (1 - source)

internal fun softLight(backdrop: Double, source: Double): Double = if (source <= 0.5) {
    backdrop - (1 - 2 * source) * backdrop * (1 - backdrop)
} else {
    val d = if (backdrop <= 0.25) {
        ((16 * backdrop - 12) * backdrop + 4) * backdrop
    } else {
        kotlin.math.sqrt(backdrop)
    }
    backdrop + (2 * source - 1) * (d - backdrop)
}

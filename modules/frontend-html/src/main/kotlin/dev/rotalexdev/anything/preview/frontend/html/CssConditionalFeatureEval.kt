package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Viewport
import kotlin.math.abs

/*
 * Feature-level evaluation for @container/@media conditions: one
 * feature (width, height, aspect-ratio, orientation) against a
 * QuerySize, tri-state when an axis is undetermined. Split from
 * CssConditionalEval.kt for the per-file function limit; the
 * condition-tree evaluation lives there.
 */

internal fun CssQueryFeature.evaluateFeature(size: QuerySize, viewport: Viewport): Boolean? {
    if (kind == CssQueryFeature.Kind.ORIENTATION) {
        val width = size.widthDp ?: return null
        val height = size.heightDp ?: return null
        // Portrait includes square, per spec.
        val actual = if (width > height) "landscape" else "portrait"
        return actual == orientation
    }
    val actual = actualValue(size) ?: return null
    if (booleanContext) return actual > 0.0
    return comparisons.all { comparison ->
        val expected = expectedValue(comparison.value, size, viewport) ?: return null
        compare(actual, comparison.operator, expected)
    }
}

/** The feature's actual value: an axis size, or width/height for aspect-ratio. */
private fun CssQueryFeature.actualValue(size: QuerySize): Double? = when (kind) {
    CssQueryFeature.Kind.WIDTH -> size.widthDp
    CssQueryFeature.Kind.HEIGHT -> size.heightDp
    CssQueryFeature.Kind.ASPECT_RATIO -> {
        val width = size.widthDp ?: return null
        val height = size.heightDp ?: return null
        when {
            height > 0.0 -> width / height
            width > 0.0 -> Double.POSITIVE_INFINITY
            else -> null
        }
    }
    CssQueryFeature.Kind.ORIENTATION -> null
}

/**
 * A declared comparison value in dp (or a ratio for aspect-ratio).
 * Container units (`cqw` and friends) resolve against the query
 * container's own size — for `@media` there is none, so they are
 * undetermined there. `em` resolves against the 16dp base, not the
 * container's font size (declared approximation); `rem` likewise.
 */
private fun CssQueryFeature.expectedValue(value: String, size: QuerySize, viewport: Viewport): Double? {
    if (kind == CssQueryFeature.Kind.ASPECT_RATIO) return parseAspectRatio(value)
    val text = value.trim().lowercase()
    val unit = CONTAINER_LENGTH_UNITS.firstOrNull { text.endsWith(it) }
    if (unit != null) {
        val amount = parseCssNumber(text.dropLast(unit.length)) ?: return null
        val basis = when (unit) {
            "cqw", "cqi" -> size.widthDp
            "cqh", "cqb" -> size.heightDp
            "cqmin" -> if (size.widthDp != null && size.heightDp != null) {
                minOf(size.widthDp, size.heightDp)
            } else {
                null
            }
            else -> if (size.widthDp != null && size.heightDp != null) {
                maxOf(size.widthDp, size.heightDp)
            } else {
                null
            }
        } ?: return null
        return amount * basis / 100.0
    }
    return (parseCssSize(text, viewport) as? CssSize.Dp)?.value
}

private fun compare(actual: Double, operator: String, expected: Double): Boolean = when (operator) {
    "<" -> actual < expected - EPSILON
    "<=" -> actual <= expected + EPSILON
    ">" -> actual > expected + EPSILON
    ">=" -> actual >= expected - EPSILON
    else -> abs(actual - expected) <= EPSILON
}

private const val EPSILON: Double = 1e-9

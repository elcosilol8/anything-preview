package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Viewport
import kotlin.math.abs

/**
 * One ancestor that establishes a query container (`container-type:
 * size` or `inline-size`), with the content-box size the converter
 * computed for it (see `HtmlContainerContext.kt` for how that size is
 * derived and where it is an approximation). A null axis means the
 * converter could not determine that axis without layout; features
 * reading it do not match, including under `not`.
 */
internal data class QueryContainer(
    val names: List<String>,
    val type: String,
    val widthDp: Double?,
    val heightDp: Double?,
)

/**
 * What conditional rules evaluate against for one element: the request
 * [viewport] for `@media`, and the ancestor [containers] (outermost
 * first, the element itself excluded — a container query applies to
 * descendants of the container, never to the container) for
 * `@container`. Generated `::before`/`::after` boxes pass their
 * originating element's container list plus the element itself when it
 * is a container, because the pseudo box is its child.
 */
internal data class CssQueryContext(val viewport: Viewport, val containers: List<QueryContainer> = emptyList())

/** The content-box size a condition reads; a null axis is undetermined. */
private data class QuerySize(val widthDp: Double?, val heightDp: Double?)

/** True when every condition matches [context]; an empty list always matches. */
internal fun List<CssConditional>.allMatch(context: CssQueryContext): Boolean = all { it.matches(context) }

private fun CssConditional.matches(context: CssQueryContext): Boolean = when (this) {
    is CssConditional.Media -> queries.any { it.matches(context.viewport) }
    is CssConditional.Container -> matchesContainer(context)
}

private fun CssMediaQuery.matches(viewport: Viewport): Boolean {
    if (unknown || condition?.containsUnknown() == true) return false
    val size = QuerySize(viewport.widthDp, viewport.heightDp)
    val base = typeMatches && (condition == null || condition.evaluate(size, viewport) == true)
    return base != negated
}

/**
 * `@container` matching: the query container is the nearest ancestor
 * container with the queried name (any name when unnamed) that is
 * eligible for the axes the condition reads — a condition reading the
 * block axis (`height`, `block-size`, `aspect-ratio`, `orientation`)
 * skips `inline-size` containers and keeps searching outward for a
 * `size` container, as CSS requires. No eligible container, an
 * unknown feature, or an undetermined axis all mean no match.
 */
private fun CssConditional.Container.matchesContainer(context: CssQueryContext): Boolean {
    if (condition.containsUnknown()) return false
    val needsBlockAxis = condition.axes().any { it != CssQueryAxis.INLINE }
    val container = context.containers.asReversed().firstOrNull { candidate ->
        (name == null || name in candidate.names) &&
            (!needsBlockAxis || candidate.type == "size")
    } ?: return false
    val size = QuerySize(container.widthDp, container.heightDp)
    return condition.evaluate(size, context.viewport) == true
}

private fun CssQueryCondition.containsUnknown(): Boolean = when (this) {
    is CssQueryCondition.Unknown -> true
    is CssQueryCondition.And -> parts.any { it.containsUnknown() }
    is CssQueryCondition.Or -> parts.any { it.containsUnknown() }
    is CssQueryCondition.Not -> inner.containsUnknown()
    is CssQueryCondition.Feature -> false
}

private fun CssQueryCondition.axes(): Set<CssQueryAxis> = when (this) {
    is CssQueryCondition.Unknown -> emptySet()
    is CssQueryCondition.And -> parts.flatMap { it.axes() }.toSet()
    is CssQueryCondition.Or -> parts.flatMap { it.axes() }.toSet()
    is CssQueryCondition.Not -> inner.axes()
    is CssQueryCondition.Feature -> setOf(feature.axis)
}

/**
 * Tri-state evaluation: true/false, or null when a feature reads an
 * axis whose size is undetermined. `and`/`or`/`not` combine with
 * Kleene logic, so `not (min-height: 100px)` over an undetermined
 * height stays undetermined instead of flipping to a match; callers
 * treat null as no match.
 */
private fun CssQueryCondition.evaluate(size: QuerySize, viewport: Viewport): Boolean? = when (this) {
    is CssQueryCondition.Unknown -> false
    is CssQueryCondition.Not -> evaluateNot(size, viewport)
    is CssQueryCondition.And -> evaluateAnd(size, viewport)
    is CssQueryCondition.Or -> evaluateOr(size, viewport)
    is CssQueryCondition.Feature -> feature.evaluate(size, viewport)
}

private fun CssQueryCondition.Not.evaluateNot(size: QuerySize, viewport: Viewport): Boolean? =
    inner.evaluate(size, viewport)?.let { !it }

private fun CssQueryCondition.And.evaluateAnd(size: QuerySize, viewport: Viewport): Boolean? {
    var undetermined = false
    for (part in parts) {
        when (part.evaluate(size, viewport)) {
            false -> return false
            null -> undetermined = true
            true -> Unit
        }
    }
    return if (undetermined) null else true
}

private fun CssQueryCondition.Or.evaluateOr(size: QuerySize, viewport: Viewport): Boolean? {
    var undetermined = false
    for (part in parts) {
        when (part.evaluate(size, viewport)) {
            true -> return true
            null -> undetermined = true
            false -> Unit
        }
    }
    return if (undetermined) null else false
}

private fun CssQueryFeature.evaluate(size: QuerySize, viewport: Viewport): Boolean? {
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

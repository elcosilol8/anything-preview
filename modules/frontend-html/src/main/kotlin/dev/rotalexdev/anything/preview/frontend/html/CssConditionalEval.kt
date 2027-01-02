package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Viewport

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
internal data class QuerySize(val widthDp: Double?, val heightDp: Double?)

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
    is CssQueryCondition.Feature -> feature.evaluateFeature(size, viewport)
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

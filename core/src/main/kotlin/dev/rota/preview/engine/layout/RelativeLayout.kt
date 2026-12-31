package dev.rota.preview.engine.layout

/**
 * RelativeLayout as a topological solver (proposal 4): horizontal and
 * vertical rule graphs are sorted independently (as Android does), cycles
 * are reported with the offending ids instead of looping, and each widget
 * is placed from its resolved anchors with margins, parent alignment,
 * centering and match-parent/wrap sizing.
 */
public enum class RelativeRule {
    LEFT_OF,
    RIGHT_OF,
    ABOVE,
    BELOW,
    ALIGN_LEFT,
    ALIGN_RIGHT,
    ALIGN_TOP,
    ALIGN_BOTTOM,
    ALIGN_BASELINE,
    ALIGN_PARENT_LEFT,
    ALIGN_PARENT_RIGHT,
    ALIGN_PARENT_TOP,
    ALIGN_PARENT_BOTTOM,
    CENTER_HORIZONTAL,
    CENTER_VERTICAL,
    CENTER_IN_PARENT,
    START_OF,
    END_OF,
    ALIGN_START,
    ALIGN_END,
    ALIGN_PARENT_START,
    ALIGN_PARENT_END,
}

public data class RelativeChild(
    public val id: String,
    public val widthDp: Float,
    public val heightDp: Float,
    public val matchParentWidth: Boolean = false,
    public val matchParentHeight: Boolean = false,
    public val rules: Map<RelativeRule, String?> = emptyMap(),
    public val marginLeftDp: Float = 0f,
    public val marginTopDp: Float = 0f,
    public val marginRightDp: Float = 0f,
    public val marginBottomDp: Float = 0f,
    public val baselineOffsetDp: Float = 0f,
    public val visibility: Visibility = Visibility.VISIBLE,
) {
    public fun has(rule: RelativeRule): Boolean = rules.containsKey(rule)
    public fun target(rule: RelativeRule): String? = rules[rule]
}

public data class RelativeSolution(
    public val bounds: Map<String, WidgetBounds>,
    public val cycles: List<List<String>>,
)

public class RelativeLayoutEngine(private val rtl: Boolean = false) {
    public fun solve(
        children: List<RelativeChild>,
        parentWidthDp: Float,
        parentHeightDp: Float,
        paddingLeftDp: Float = 0f,
        paddingTopDp: Float = 0f,
        paddingRightDp: Float = 0f,
        paddingBottomDp: Float = 0f,
    ): RelativeSolution {
        val byId = children.associateBy { it.id }
        val cycles = mutableListOf<List<String>>()
        val horizontalOrder = topologicalOrder(children, horizontal = true, cycles)
        val verticalOrder = topologicalOrder(children, horizontal = false, cycles)
        val lefts = mutableMapOf<String, Float>()
        val tops = mutableMapOf<String, Float>()
        val widths = children.associate { child ->
            child.id to when {
                child.visibility == Visibility.GONE -> 0f
                child.matchParentWidth ->
                    parentWidthDp - paddingLeftDp - paddingRightDp -
                        child.marginLeftDp - child.marginRightDp
                else -> child.widthDp
            }
        }
        val heights = children.associate { child ->
            child.id to when {
                child.visibility == Visibility.GONE -> 0f
                child.matchParentHeight ->
                    parentHeightDp - paddingTopDp - paddingBottomDp -
                        child.marginTopDp - child.marginBottomDp
                else -> child.heightDp
            }
        }
        for (id in horizontalOrder) {
            val child = byId.getValue(id)
            lefts[id] = resolveLeft(
                child,
                byId,
                lefts,
                widths,
                parentWidthDp,
                paddingLeftDp,
                paddingRightDp,
            )
        }
        for (id in verticalOrder) {
            val child = byId.getValue(id)
            tops[id] = resolveTop(
                child,
                byId,
                tops,
                heights,
                parentHeightDp,
                paddingTopDp,
                paddingBottomDp,
            )
        }
        val bounds = children.associate { child ->
            child.id to WidgetBounds(
                id = child.id,
                left = lefts[child.id] ?: paddingLeftDp,
                top = tops[child.id] ?: paddingTopDp,
                width = widths.getValue(child.id),
                height = heights.getValue(child.id),
                visibility = child.visibility,
            )
        }
        return RelativeSolution(bounds, cycles)
    }

    private fun dependencies(child: RelativeChild, horizontal: Boolean): List<String> {
        val rules = if (horizontal) HORIZONTAL_RULES else VERTICAL_RULES
        return rules.mapNotNull { rule -> child.target(rule) }
            .filter { it != child.id }
            .distinct()
    }

    /** Kahn's algorithm; leftover nodes form (or hang off) a cycle. */
    private fun topologicalOrder(
        children: List<RelativeChild>,
        horizontal: Boolean,
        cycles: MutableList<List<String>>,
    ): List<String> {
        val ids = children.map { it.id }.toSet()
        val pending = children.associate { child ->
            child.id to dependencies(child, horizontal).filter { it in ids }.toMutableSet()
        }.toMutableMap()
        val order = mutableListOf<String>()
        val queue = ArrayDeque(children.map { it.id }.filter { pending[it].isNullOrEmpty() })
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (id in order) continue
            order += id
            for ((other, deps) in pending) {
                if (deps.remove(id) && deps.isEmpty() && other !in order) {
                    queue += other
                }
            }
        }
        val leftover = children.map { it.id }.filter { it !in order }
        if (leftover.isNotEmpty()) {
            cycles += leftover
            order += leftover
        }
        return order
    }

    private fun resolveLeft(
        child: RelativeChild,
        byId: Map<String, RelativeChild>,
        lefts: Map<String, Float>,
        widths: Map<String, Float>,
        parentWidth: Float,
        paddingLeft: Float,
        paddingRight: Float,
    ): Float {
        val width = widths.getValue(child.id)
        fun targetLeft(rule: RelativeRule): Float? =
            child.target(rule)?.let { lefts[it] }
        fun targetRight(rule: RelativeRule): Float? =
            child.target(rule)?.let { id -> lefts[id]?.plus(widths[id] ?: 0f) }
        val startOf = if (rtl) RelativeRule.END_OF else RelativeRule.START_OF
        val endOf = if (rtl) RelativeRule.START_OF else RelativeRule.END_OF
        val alignStart = if (rtl) RelativeRule.ALIGN_END else RelativeRule.ALIGN_START
        val alignEnd = if (rtl) RelativeRule.ALIGN_START else RelativeRule.ALIGN_END
        val parentStart = if (rtl) RelativeRule.ALIGN_PARENT_END else RelativeRule.ALIGN_PARENT_START
        val parentEnd = if (rtl) RelativeRule.ALIGN_PARENT_START else RelativeRule.ALIGN_PARENT_END
        val candidates = listOfNotNull(
            targetLeft(RelativeRule.LEFT_OF)?.let { it - child.marginRightDp - width },
            targetLeft(startOf)?.let { it - child.marginRightDp - width },
            targetRight(RelativeRule.RIGHT_OF)?.let { it + child.marginLeftDp },
            targetRight(endOf)?.let { it + child.marginLeftDp },
            targetLeft(RelativeRule.ALIGN_LEFT)?.let { it + child.marginLeftDp },
            targetLeft(alignStart)?.let { it + child.marginLeftDp },
            targetRight(RelativeRule.ALIGN_RIGHT)?.let { it - child.marginRightDp - width },
            targetRight(alignEnd)?.let { it - child.marginRightDp - width },
        )
        if (candidates.isNotEmpty()) {
            // Both-side rules stretch: left from the left rule, width was
            // fixed by the caller, so the first candidate wins as in
            // Android's getRelatedViewParams resolution order.
            return candidates.first()
        }
        return when {
            child.has(RelativeRule.ALIGN_PARENT_LEFT) || child.has(parentStart) ->
                paddingLeft + child.marginLeftDp
            child.has(RelativeRule.ALIGN_PARENT_RIGHT) || child.has(parentEnd) ->
                parentWidth - paddingRight - child.marginRightDp - width
            child.has(RelativeRule.CENTER_HORIZONTAL) || child.has(RelativeRule.CENTER_IN_PARENT) ->
                paddingLeft + (parentWidth - paddingLeft - paddingRight - width) / 2f +
                    (child.marginLeftDp - child.marginRightDp) / 2f
            else -> paddingLeft + child.marginLeftDp
        }
    }

    private fun resolveTop(
        child: RelativeChild,
        byId: Map<String, RelativeChild>,
        tops: Map<String, Float>,
        heights: Map<String, Float>,
        parentHeight: Float,
        paddingTop: Float,
        paddingBottom: Float,
    ): Float {
        val height = heights.getValue(child.id)
        fun targetTop(rule: RelativeRule): Float? = child.target(rule)?.let { tops[it] }
        fun targetBottom(rule: RelativeRule): Float? =
            child.target(rule)?.let { id -> tops[id]?.plus(heights[id] ?: 0f) }
        val baseline = child.target(RelativeRule.ALIGN_BASELINE)?.let { id ->
            val other = byId[id]
            val otherTop = tops[id]
            if (other != null && otherTop != null) {
                otherTop + other.baselineOffsetDp - child.baselineOffsetDp
            } else {
                null
            }
        }
        val candidates = listOfNotNull(
            baseline,
            targetTop(RelativeRule.ABOVE)?.let { it - child.marginBottomDp - height },
            targetBottom(RelativeRule.BELOW)?.let { it + child.marginTopDp },
            targetTop(RelativeRule.ALIGN_TOP)?.let { it + child.marginTopDp },
            targetBottom(RelativeRule.ALIGN_BOTTOM)?.let { it - child.marginBottomDp - height },
        )
        if (candidates.isNotEmpty()) return candidates.first()
        return when {
            child.has(RelativeRule.ALIGN_PARENT_TOP) -> paddingTop + child.marginTopDp
            child.has(RelativeRule.ALIGN_PARENT_BOTTOM) ->
                parentHeight - paddingBottom - child.marginBottomDp - height
            child.has(RelativeRule.CENTER_VERTICAL) || child.has(RelativeRule.CENTER_IN_PARENT) ->
                paddingTop + (parentHeight - paddingTop - paddingBottom - height) / 2f +
                    (child.marginTopDp - child.marginBottomDp) / 2f
            else -> paddingTop + child.marginTopDp
        }
    }

    public companion object {
        private val HORIZONTAL_RULES = setOf(
            RelativeRule.LEFT_OF,
            RelativeRule.RIGHT_OF,
            RelativeRule.ALIGN_LEFT,
            RelativeRule.ALIGN_RIGHT,
            RelativeRule.START_OF,
            RelativeRule.END_OF,
            RelativeRule.ALIGN_START,
            RelativeRule.ALIGN_END,
        )
        private val VERTICAL_RULES = setOf(
            RelativeRule.ABOVE,
            RelativeRule.BELOW,
            RelativeRule.ALIGN_TOP,
            RelativeRule.ALIGN_BOTTOM,
            RelativeRule.ALIGN_BASELINE,
        )
    }
}

package dev.rota.preview.engine.layout

/**
 * Translates a [ConstraintSet] into weighted linear constraints and solves
 * it (proposal 4). Supported, with Android ConstraintLayout semantics:
 * connections to parent/widgets/guidelines/barriers on both axes, margins
 * and gone margins, bias, dimension ratio, percent dimensions,
 * match-constraint min/max, wrap sizing, baseline alignment, barriers over
 * referenced widgets, guidelines (begin/end/percent), and chains
 * (spread / spread-inside / packed, weighted match-constraint members).
 * Chains are taken from [ConstraintSet.chains] or auto-detected from
 * mutual connections, as ConstraintLayout does.
 *
 * Declared limits: no circular (angle) constraints, no Flow helper, no
 * Group/Layer helpers; those are data transforms a caller can expand into
 * plain connections before solving.
 */
public class ConstraintEngine(
    internal val rtl: Boolean = false,
) {
    public fun solve(
        set: ConstraintSet,
        parentWidthDp: Float,
        parentHeightDp: Float,
    ): LayoutSolution {
        val session = Session(set, parentWidthDp, parentHeightDp)
        return session.solve()
    }

    internal inner class Session(
        internal val set: ConstraintSet,
        internal val parentWidth: Float,
        internal val parentHeight: Float,
    ) {
        internal val rtl: Boolean get() = this@ConstraintEngine.rtl

        internal val widgetIndex: Map<String, Int> =
            set.widgets.mapIndexed { index, widget -> widget.id to index }.toMap()
        internal val guidelineIndex: Map<String, Int> =
            set.guidelines.mapIndexed { index, guideline -> guideline.id to index }.toMap()
        internal val barrierIndex: Map<String, Int> =
            set.barriers.mapIndexed { index, barrier -> barrier.id to index }.toMap()
        internal val chains: List<ChainSpec> = set.chains.ifEmpty { detectChains() }
        internal val chainedMembers: Set<Pair<String, Boolean>> =
            chains.flatMap { chain -> chain.memberIds.map { it to chain.horizontal } }.toSet()

        internal val widgetVarBase = 0
        internal val guidelineVarBase = set.widgets.size * 4
        internal val barrierVarBase = guidelineVarBase + set.guidelines.size
        internal val gapVarBase = barrierVarBase + set.barriers.size
        internal val solver = WeightedSolver(gapVarBase + chains.size)

        fun solve(): LayoutSolution {
            suggestInitialValues()
            addGuidelineConstraints()
            addBarrierConstraints()
            for (widget in set.widgets) addWidgetConstraints(widget)
            for ((index, chain) in chains.withIndex()) addChainConstraints(chain, index)
            val result = solver.solve()
            return buildSolution(result)
        }

        internal fun leftVar(id: String): Int = widgetVarBase + widgetIndex.getValue(id) * 4
        internal fun topVar(id: String): Int = leftVar(id) + 1
        internal fun widthVar(id: String): Int = leftVar(id) + 2
        internal fun heightVar(id: String): Int = leftVar(id) + 3

        internal fun suggestInitialValues() {
            for (widget in set.widgets) {
                solver.suggest(leftVar(widget.id), 0.0)
                solver.suggest(topVar(widget.id), 0.0)
                solver.suggest(widthVar(widget.id), widget.intrinsicWidthDp.toDouble())
                solver.suggest(heightVar(widget.id), widget.intrinsicHeightDp.toDouble())
            }
        }

        /** Expression for an anchor position of [target]. */
        internal fun anchorExpr(target: String, anchor: Anchor): LinExpr? {
            if (target == ConstraintSet.PARENT) return parentAnchor(anchor)
            guidelineIndex[target]?.let { index ->
                return LinExpr.variable(guidelineVarBase + index)
            }
            barrierIndex[target]?.let { index ->
                return LinExpr.variable(barrierVarBase + index)
            }
            val widget = set.widget(target) ?: return null
            val left = LinExpr.variable(leftVar(target))
            val top = LinExpr.variable(topVar(target))
            val width = LinExpr.variable(widthVar(target))
            val height = LinExpr.variable(heightVar(target))
            return when (resolveAnchor(anchor)) {
                Anchor.LEFT, Anchor.START -> left
                Anchor.RIGHT, Anchor.END -> left + width
                Anchor.TOP -> top
                Anchor.BOTTOM -> top + height
                Anchor.BASELINE -> top + widget.baselineOffsetDp.toDouble()
            }
        }

        internal fun parentAnchor(anchor: Anchor): LinExpr = when (resolveAnchor(anchor)) {
            Anchor.LEFT, Anchor.START, Anchor.TOP -> LinExpr.constant(0.0)
            Anchor.RIGHT, Anchor.END -> LinExpr.constant(parentWidth.toDouble())
            Anchor.BOTTOM -> LinExpr.constant(parentHeight.toDouble())
            Anchor.BASELINE -> LinExpr.constant(0.0)
        }

        /** START/END resolve against layout direction; LEFT/RIGHT are physical. */
        internal fun resolveAnchor(anchor: Anchor): Anchor = when (anchor) {
            Anchor.START -> if (rtl) Anchor.RIGHT else Anchor.LEFT
            Anchor.END -> if (rtl) Anchor.LEFT else Anchor.RIGHT
            else -> anchor
        }

        internal fun isHorizontal(anchor: Anchor): Boolean =
            anchor in setOf(Anchor.START, Anchor.END, Anchor.LEFT, Anchor.RIGHT)

        internal fun marginFor(widget: WidgetSpec, connection: Connection): Float {
            val targetGone = set.widget(connection.target)?.isGone == true
            return if ((targetGone || widget.isGone) && connection.goneMarginDp != null) {
                connection.goneMarginDp
            } else {
                connection.marginDp
            }
        }

        internal fun addGuidelineConstraints() {
            for (guideline in set.guidelines) {
                val variable = LinExpr.variable(
                    guidelineVarBase + guidelineIndex.getValue(guideline.id),
                )
                val extent = if (guideline.orientation == GuidelineOrientation.VERTICAL) {
                    parentWidth
                } else {
                    parentHeight
                }
                val position = when {
                    guideline.percent != null -> extent * guideline.percent
                    guideline.beginDp != null -> guideline.beginDp
                    guideline.endDp != null -> extent - guideline.endDp
                    else -> 0f
                }
                solver.addEq(
                    variable - position.toDouble(),
                    Strength.REQUIRED,
                    "guideline ${guideline.id}",
                )
            }
        }

        internal fun addBarrierConstraints() {
            for (barrier in set.barriers) {
                val variable = LinExpr.variable(barrierVarBase + barrierIndex.getValue(barrier.id))
                val referenced = barrier.referencedIds
                    .mapNotNull { set.widget(it) }
                    .filter { barrier.allowsGoneWidgets || !it.isGone }
                if (referenced.isEmpty()) {
                    solver.addEq(variable, Strength.WEAK, "empty barrier ${barrier.id}")
                    continue
                }
                val maximize = barrier.direction in setOf(
                    BarrierDirection.END,
                    BarrierDirection.BOTTOM,
                    BarrierDirection.RIGHT,
                )
                for (widget in referenced) {
                    val edge = barrierEdge(widget, barrier.direction)
                    val margin = barrier.marginDp.toDouble()
                    if (maximize) {
                        solver.addGe(variable - edge - margin, Strength.REQUIRED, "barrier ${barrier.id}")
                    } else {
                        solver.addLe(variable - edge + margin, Strength.REQUIRED, "barrier ${barrier.id}")
                    }
                }
                // Pull the barrier onto the extreme edge (weakly, so real
                // constraints on connected widgets win over the pull).
                val pullTarget = if (maximize) 0.0 else parentExtent(barrier.direction).toDouble()
                solver.addEq(
                    variable - pullTarget,
                    Strength.WEAK,
                    "barrier pull ${barrier.id}",
                )
            }
        }

        internal fun parentExtent(direction: BarrierDirection): Float =
            if (direction == BarrierDirection.TOP || direction == BarrierDirection.BOTTOM) {
                parentHeight
            } else {
                parentWidth
            }

        internal fun barrierEdge(widget: WidgetSpec, direction: BarrierDirection): LinExpr {
            val anchor = when (direction) {
                BarrierDirection.START -> Anchor.START
                BarrierDirection.END -> Anchor.END
                BarrierDirection.LEFT -> Anchor.LEFT
                BarrierDirection.RIGHT -> Anchor.RIGHT
                BarrierDirection.TOP -> Anchor.TOP
                BarrierDirection.BOTTOM -> Anchor.BOTTOM
            }
            return anchorExpr(widget.id, anchor) ?: LinExpr.constant(0.0)
        }

        internal fun addWidgetConstraints(widget: WidgetSpec) {
            addSizeConstraints(widget)
            if ((widget.id to true) !in chainedMembers) addAxisConstraints(widget, horizontal = true)
            if ((widget.id to false) !in chainedMembers) addAxisConstraints(widget, horizontal = false)
            addBaselineConstraint(widget)
            addRatioConstraint(widget)
        }

        internal fun addSizeConstraints(widget: WidgetSpec) {
            val width = LinExpr.variable(widthVar(widget.id))
            val height = LinExpr.variable(heightVar(widget.id))
            if (widget.isGone) {
                solver.addEq(width, Strength.REQUIRED, "${widget.id} gone width")
                solver.addEq(height, Strength.REQUIRED, "${widget.id} gone height")
                return
            }
            addDimension(widget, width, widget.width, widget.intrinsicWidthDp, parentWidth, "width")
            addDimension(widget, height, widget.height, widget.intrinsicHeightDp, parentHeight, "height")
            solver.addGe(width - widget.minWidthDp.toDouble(), Strength.REQUIRED, "${widget.id} minW")
            solver.addGe(height - widget.minHeightDp.toDouble(), Strength.REQUIRED, "${widget.id} minH")
            if (widget.maxWidthDp != Float.MAX_VALUE) {
                solver.addLe(width - widget.maxWidthDp.toDouble(), Strength.REQUIRED, "${widget.id} maxW")
            }
            if (widget.maxHeightDp != Float.MAX_VALUE) {
                solver.addLe(height - widget.maxHeightDp.toDouble(), Strength.REQUIRED, "${widget.id} maxH")
            }
        }

        internal fun addDimension(
            widget: WidgetSpec,
            variable: LinExpr,
            dimension: Dimension,
            intrinsic: Float,
            parentExtent: Float,
            axis: String,
        ) {
            when (dimension) {
                is Dimension.Fixed -> solver.addEq(
                    variable - dimension.dp.toDouble(),
                    Strength.REQUIRED,
                    "${widget.id} $axis fixed",
                )
                is Dimension.Percent -> solver.addEq(
                    variable - (parentExtent * dimension.fraction).toDouble(),
                    Strength.STRONG,
                    "${widget.id} $axis percent",
                )
                Dimension.Wrap -> solver.addEq(
                    variable - intrinsic.toDouble(),
                    Strength.MEDIUM,
                    "${widget.id} $axis wrap",
                )
                Dimension.MatchConstraint -> solver.addGe(
                    variable,
                    Strength.REQUIRED,
                    "${widget.id} $axis match>=0",
                )
            }
        }

        internal fun addRatioConstraint(widget: WidgetSpec) {
            val ratio = widget.dimensionRatio ?: return
            if (ratio <= 0f || widget.isGone) return
            val width = LinExpr.variable(widthVar(widget.id))
            val height = LinExpr.variable(heightVar(widget.id))
            // Ratio only drives the match-constraint axis, as in Android.
            when {
                widget.width == Dimension.MatchConstraint &&
                    widget.height != Dimension.MatchConstraint ->
                    solver.addEq(width - height * ratio.toDouble(), Strength.STRONG, "${widget.id} ratio")
                widget.height == Dimension.MatchConstraint &&
                    widget.width != Dimension.MatchConstraint ->
                    solver.addEq(height - width * (1.0 / ratio), Strength.STRONG, "${widget.id} ratio")
                widget.width == Dimension.MatchConstraint &&
                    widget.height == Dimension.MatchConstraint ->
                    solver.addEq(width - height * ratio.toDouble(), Strength.STRONG, "${widget.id} ratio")
            }
        }

        internal fun addBaselineConstraint(widget: WidgetSpec) {
            val connection = widget.connection(Anchor.BASELINE) ?: return
            val target = anchorExpr(connection.target, Anchor.BASELINE) ?: return
            val own = LinExpr.variable(topVar(widget.id)) + widget.baselineOffsetDp.toDouble()
            solver.addEq(own - target, Strength.REQUIRED, "${widget.id} baseline")
        }

        /**
         * One axis of connections. Single-sided: exact position. Two-sided:
         * inside the span (required), positioned by bias (medium), unless
         * the size is match-constraint, which fills the span exactly.
         */
        internal fun addAxisConstraints(widget: WidgetSpec, horizontal: Boolean) {
            val startAnchor = if (horizontal) Anchor.START else Anchor.TOP
            val endAnchor = if (horizontal) Anchor.END else Anchor.BOTTOM
            val start = widget.connection(startAnchor)
                ?: if (horizontal) widget.connection(Anchor.LEFT) else null
            val end = widget.connection(endAnchor)
                ?: if (horizontal) widget.connection(Anchor.RIGHT) else null
            if (start == null && end == null) {
                val position = LinExpr.variable(
                    if (horizontal) leftVar(widget.id) else topVar(widget.id),
                )
                solver.addEq(position, Strength.WEAK, "${widget.id} unconstrained")
                return
            }
            val size = LinExpr.variable(
                if (horizontal) widthVar(widget.id) else heightVar(widget.id),
            )
            val position = LinExpr.variable(
                if (horizontal) leftVar(widget.id) else topVar(widget.id),
            )
            val dimension = if (horizontal) widget.width else widget.height
            val startEdge = start?.let { connectionEdge(widget, it, isStart = true) }
            val endEdge = end?.let { connectionEdge(widget, it, isStart = false) }
            when {
                startEdge != null && endEdge != null ->
                    addTwoSided(widget, horizontal, position, size, dimension, startEdge, endEdge)
                startEdge != null -> {
                    val physicalRight = horizontal && rtl
                    val expr = if (physicalRight) position + size - startEdge else position - startEdge
                    solver.addEq(expr, Strength.REQUIRED, "${widget.id} start")
                }
                endEdge != null -> {
                    val physicalLeft = horizontal && rtl
                    val expr = if (physicalLeft) position - endEdge else position + size - endEdge
                    solver.addEq(expr, Strength.REQUIRED, "${widget.id} end")
                }
            }
        }

        /** Anchor position adjusted by the connection margin, in physical terms. */
        internal fun connectionEdge(
            widget: WidgetSpec,
            connection: Connection,
            isStart: Boolean,
        ): LinExpr? {
            val anchor = anchorExpr(connection.target, connection.targetAnchor) ?: return null
            val margin = marginFor(widget, connection).toDouble()
            val physicalStart = when (resolveAnchor(connection.anchor)) {
                Anchor.LEFT, Anchor.TOP -> true
                else -> false
            }
            // Margin pushes away from the target edge: + for start-side
            // anchors in LTR/top, - for end-side anchors. In RTL the start
            // anchor is physically right, so its margin subtracts.
            val sign = if (physicalStart) 1.0 else -1.0
            return anchor + sign * margin
        }

        internal fun addTwoSided(
            widget: WidgetSpec,
            horizontal: Boolean,
            position: LinExpr,
            size: LinExpr,
            dimension: Dimension,
            startEdge: LinExpr,
            endEdge: LinExpr,
        ) {
            val axis = if (horizontal) "h" else "v"
            // Physical span: in RTL the logical start edge is the larger x.
            val lowEdge = if (horizontal && rtl) endEdge else startEdge
            val highEdge = if (horizontal && rtl) startEdge else endEdge
            val capped = (if (horizontal) widget.maxWidthDp else widget.maxHeightDp) != Float.MAX_VALUE ||
                (if (horizontal) widget.minWidthDp else widget.minHeightDp) > 0f
            if (dimension == Dimension.MatchConstraint && widget.dimensionRatio == null && capped) {
                solver.addGe(position - lowEdge, Strength.REQUIRED, "${widget.id} $axis inside start")
                solver.addLe(position + size - highEdge, Strength.REQUIRED, "${widget.id} $axis inside end")
                solver.addEq(size - (highEdge - lowEdge), Strength.STRONG, "${widget.id} $axis fill capped")
                val bias = (if (horizontal) widget.horizontalBias else widget.verticalBias)
                    .coerceIn(0f, 1f).toDouble()
                val effectiveBias = if (horizontal && rtl) 1.0 - bias else bias
                val expr = position + size * effectiveBias -
                    lowEdge * (1.0 - effectiveBias) - highEdge * effectiveBias
                solver.addEq(expr, Strength.MEDIUM, "${widget.id} $axis bias")
                return
            }
            if (dimension == Dimension.MatchConstraint && widget.dimensionRatio == null) {
                solver.addEq(position - lowEdge, Strength.REQUIRED, "${widget.id} $axis fill start")
                solver.addEq(position + size - highEdge, Strength.REQUIRED, "${widget.id} $axis fill end")
                return
            }
            solver.addGe(position - lowEdge, Strength.REQUIRED, "${widget.id} $axis inside start")
            solver.addLe(position + size - highEdge, Strength.REQUIRED, "${widget.id} $axis inside end")
            val bias = (if (horizontal) widget.horizontalBias else widget.verticalBias)
                .coerceIn(0f, 1f).toDouble()
            val effectiveBias = if (horizontal && rtl) 1.0 - bias else bias
            // pos - low = bias * (high - low - size): bias is the fraction
            // of the slack placed before the widget.
            val expr = position + size * effectiveBias -
                lowEdge * (1.0 - effectiveBias) - highEdge * effectiveBias
            solver.addEq(expr, Strength.MEDIUM, "${widget.id} $axis bias")
        }


        /**
         * A chain head connects its start to a non-member and its end to the
         * next member's start, mutually, until a tail whose end connects
         * outside the chain.
         */


        internal fun chainPosition(widget: WidgetSpec, horizontal: Boolean): LinExpr =
            LinExpr.variable(if (horizontal) leftVar(widget.id) else topVar(widget.id))

        internal fun chainSize(widget: WidgetSpec, horizontal: Boolean): LinExpr =
            LinExpr.variable(if (horizontal) widthVar(widget.id) else heightVar(widget.id))





        /** Weighted match-constraint chain members share space by weight. */

    }
}

private fun ConstraintEngine.Session.detectChains(): List<ChainSpec> {
    val detected = mutableListOf<ChainSpec>()
    detected += detectAxisChains(horizontal = true)
    detected += detectAxisChains(horizontal = false)
    return detected
}

private fun ConstraintEngine.Session.detectAxisChains(horizontal: Boolean): List<ChainSpec> {
    val startAnchor = if (horizontal) Anchor.START else Anchor.TOP
    val endAnchor = if (horizontal) Anchor.END else Anchor.BOTTOM
    val nextOf = mutableMapOf<String, String>()
    for (widget in set.widgets) {
        val end = widget.connection(endAnchor) ?: continue
        val target = set.widget(end.target) ?: continue
        val back = target.connection(startAnchor)
        if (back != null && back.target == widget.id) {
            nextOf[widget.id] = target.id
        }
    }
    val hasPredecessor = nextOf.values.toSet()
    val chains = mutableListOf<ChainSpec>()
    for (head in nextOf.keys) {
        if (head in hasPredecessor) continue
        val members = mutableListOf(head)
        var current = head
        while (nextOf[current] != null && nextOf[current] !in members) {
            current = nextOf.getValue(current)
            members += current
        }
        if (members.size >= 2) chains += ChainSpec(members, horizontal)
    }
    return chains
}

private fun ConstraintEngine.Session.addChainConstraints(chain: ChainSpec, chainIndex: Int) {
    val members = chain.memberIds.mapNotNull { set.widget(it) }
    if (members.size < 2) return
    val horizontal = chain.horizontal
    val gap = LinExpr.variable(gapVarBase + chainIndex)
    solver.suggest(gapVarBase + chainIndex, 0.0)
    addChainMemberSizes(members, horizontal)
    val hasWeighted = members.any { member ->
        val dimension = if (horizontal) member.width else member.height
        val weight = if (horizontal) member.horizontalWeight else member.verticalWeight
        dimension == Dimension.MatchConstraint && weight > 0f
    }
    if (hasWeighted) {
        solver.addEq(gap, Strength.REQUIRED, "weighted chain gap")
    }
    val head = members.first()
    val tail = members.last()
    val startAnchor = if (horizontal) Anchor.START else Anchor.TOP
    val endAnchor = if (horizontal) Anchor.END else Anchor.BOTTOM
    val headEdge = head.connection(startAnchor)?.let { connectionEdge(head, it, true) }
        ?: LinExpr.constant(0.0)
    val tailEdge = tail.connection(endAnchor)?.let { connectionEdge(tail, it, false) }
        ?: LinExpr.constant((if (horizontal) parentWidth else parentHeight).toDouble())
    val lowEdge = if (horizontal && rtl) tailEdge else headEdge
    val highEdge = if (horizontal && rtl) headEdge else tailEdge
    val ordered = if (horizontal && rtl) members.asReversed() else members
    when (chain.style) {
        ChainStyle.SPREAD -> addSpreadChain(ordered, horizontal, lowEdge, highEdge, gap)
        ChainStyle.SPREAD_INSIDE ->
            addSpreadInsideChain(ordered, horizontal, lowEdge, highEdge, gap)
        ChainStyle.PACKED -> addPackedChain(ordered, horizontal, lowEdge, highEdge, chain.bias)
    }
}

private fun ConstraintEngine.Session.chainMargin(widget: WidgetSpec, horizontal: Boolean, start: Boolean): Double {
    val anchor = when {
        horizontal && start -> Anchor.START
        horizontal -> Anchor.END
        start -> Anchor.TOP
        else -> Anchor.BOTTOM
    }
    val connection = widget.connection(anchor) ?: return 0.0
    return marginFor(widget, connection).toDouble()
}

private fun ConstraintEngine.Session.addSpreadChain(
    members: List<WidgetSpec>,
    horizontal: Boolean,
    lowEdge: LinExpr,
    highEdge: LinExpr,
    gap: LinExpr,
) {
    solver.addGe(gap, Strength.REQUIRED, "chain gap >= 0")
    var cursor = lowEdge + gap
    for (member in members) {
        val position = chainPosition(member, horizontal)
        solver.addEq(position - cursor, Strength.REQUIRED, "chain ${member.id}")
        cursor = position + chainSize(member, horizontal) + gap
    }
    solver.addEq(cursor - gap + gap - highEdge, Strength.REQUIRED, "chain tail")
}

private fun ConstraintEngine.Session.addSpreadInsideChain(
    members: List<WidgetSpec>,
    horizontal: Boolean,
    lowEdge: LinExpr,
    highEdge: LinExpr,
    gap: LinExpr,
) {
    solver.addGe(gap, Strength.REQUIRED, "chain gap >= 0")
    val first = members.first()
    solver.addEq(
        chainPosition(first, horizontal) - lowEdge,
        Strength.REQUIRED,
        "chain head flush",
    )
    var cursor = chainPosition(first, horizontal) + chainSize(first, horizontal)
    for (member in members.drop(1)) {
        val position = chainPosition(member, horizontal)
        solver.addEq(position - cursor - gap, Strength.REQUIRED, "chain ${member.id}")
        cursor = position + chainSize(member, horizontal)
    }
    solver.addEq(cursor - highEdge, Strength.REQUIRED, "chain tail flush")
}

private fun ConstraintEngine.Session.addPackedChain(
    members: List<WidgetSpec>,
    horizontal: Boolean,
    lowEdge: LinExpr,
    highEdge: LinExpr,
    bias: Float,
) {
    var cursor: LinExpr? = null
    for (member in members) {
        val position = chainPosition(member, horizontal)
        val previous = cursor
        if (previous != null) {
            val margin = chainMargin(member, horizontal, start = true)
            solver.addEq(position - previous - margin, Strength.REQUIRED, "packed ${member.id}")
        }
        cursor = position + chainSize(member, horizontal)
    }
    val headPosition = chainPosition(members.first(), horizontal)
    val tailEnd = cursor ?: headPosition
    val effectiveBias = (if (horizontal && rtl) 1f - bias else bias).coerceIn(0f, 1f).toDouble()
    solver.addGe(headPosition - lowEdge, Strength.REQUIRED, "packed inside start")
    solver.addLe(tailEnd - highEdge, Strength.REQUIRED, "packed inside end")
    val expr = headPosition + (tailEnd - headPosition) * effectiveBias -
        lowEdge * (1.0 - effectiveBias) - highEdge * effectiveBias
    solver.addEq(expr, Strength.MEDIUM, "packed bias")
}

private fun ConstraintEngine.Session.addChainMemberSizes(members: List<WidgetSpec>, horizontal: Boolean) {
    val weighted = members.filter { member ->
        val dimension = if (horizontal) member.width else member.height
        val weight = if (horizontal) member.horizontalWeight else member.verticalWeight
        dimension == Dimension.MatchConstraint && weight > 0f && !member.isGone
    }
    if (weighted.size < 2) return
    val first = weighted.first()
    val firstWeight = if (horizontal) first.horizontalWeight else first.verticalWeight
    for (member in weighted.drop(1)) {
        val weight = if (horizontal) member.horizontalWeight else member.verticalWeight
        val expr = chainSize(member, horizontal) * firstWeight.toDouble() -
            chainSize(first, horizontal) * weight.toDouble()
        solver.addEq(expr, Strength.STRONG, "chain weight ${member.id}")
    }
}

private fun ConstraintEngine.Session.buildSolution(result: SolveResult): LayoutSolution {
    val bounds = linkedMapOf<String, WidgetBounds>()
    for (widget in set.widgets) {
        bounds[widget.id] = WidgetBounds(
            id = widget.id,
            left = result.value(leftVar(widget.id)).toFloat(),
            top = result.value(topVar(widget.id)).toFloat(),
            width = result.value(widthVar(widget.id)).toFloat().coerceAtLeast(0f),
            height = result.value(heightVar(widget.id)).toFloat().coerceAtLeast(0f),
            visibility = widget.visibility,
        )
    }
    val guidelinePositions = set.guidelines.associate { guideline ->
        guideline.id to result.value(
            guidelineVarBase + guidelineIndex.getValue(guideline.id),
        ).toFloat()
    }
    val barrierPositions = set.barriers.associate { barrier ->
        barrier.id to result.value(
            barrierVarBase + barrierIndex.getValue(barrier.id),
        ).toFloat()
    }
    return LayoutSolution(
        bounds = bounds,
        guidelinePositions = guidelinePositions,
        barrierPositions = barrierPositions,
        unsatisfied = result.unsatisfiedRequired.map { it.label },
        parentWidthDp = parentWidth,
        parentHeightDp = parentHeight,
    )
}

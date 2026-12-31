package dev.rota.preview.engine.oracle

/**
 * Bounds comparison for L1: nodes are matched by tree path (structure is
 * part of the claim — a node in the wrong parent with the right rect is
 * still wrong), with id-based matching as a diagnostic aid when paths drift.
 * The criterion is the proposal's ±1 px on every edge.
 */
public data class BoundsMismatch(
    public val path: String,
    public val kind: String,
    public val expected: IntRect?,
    public val actual: IntRect?,
    public val reason: String,
) {
    public val maxEdgeDelta: Int?
        get() = if (expected != null && actual != null) expected.maxEdgeDelta(actual) else null

    override fun toString(): String =
        "$path $kind: $reason (expected=$expected actual=$actual)"
}

public data class BoundsDiff(
    public val matched: Int,
    public val mismatches: List<BoundsMismatch>,
    public val maxEdgeDelta: Int,
    public val meanIou: Double,
    public val tolerancePx: Int,
) {
    public val passes: Boolean get() = mismatches.isEmpty()

    public val total: Int get() = matched + mismatches.size
}

public object BoundsCompare {
    public const val DEFAULT_TOLERANCE_PX: Int = 1

    public fun compare(
        expected: NodeBounds,
        actual: NodeBounds,
        tolerancePx: Int = DEFAULT_TOLERANCE_PX,
    ): BoundsDiff {
        val expectedByPath = expected.flatten().associateBy { it.path }
        val actualByPath = actual.flatten().associateBy { it.path }
        val mismatches = mutableListOf<BoundsMismatch>()
        var matched = 0
        var maxDelta = 0
        var iouSum = 0.0
        var iouCount = 0
        for ((path, expectedNode) in expectedByPath) {
            val actualNode = actualByPath[path]
            if (actualNode == null) {
                mismatches += BoundsMismatch(
                    path,
                    expectedNode.kind,
                    expectedNode.rect,
                    null,
                    missingReason(expectedNode, actual),
                )
                continue
            }
            val delta = expectedNode.rect.maxEdgeDelta(actualNode.rect)
            if (delta > maxDelta) maxDelta = delta
            iouSum += expectedNode.rect.iou(actualNode.rect)
            iouCount++
            when {
                expectedNode.kind != actualNode.kind -> mismatches += BoundsMismatch(
                    path,
                    expectedNode.kind,
                    expectedNode.rect,
                    actualNode.rect,
                    "kind differs: oracle=${expectedNode.kind} subject=${actualNode.kind}",
                )
                delta > tolerancePx -> mismatches += BoundsMismatch(
                    path,
                    expectedNode.kind,
                    expectedNode.rect,
                    actualNode.rect,
                    "edge delta ${delta}px exceeds tolerance ${tolerancePx}px",
                )
                else -> matched++
            }
        }
        for ((path, actualNode) in actualByPath) {
            if (path !in expectedByPath) {
                mismatches += BoundsMismatch(
                    path,
                    actualNode.kind,
                    null,
                    actualNode.rect,
                    "extra node not present in oracle tree",
                )
            }
        }
        return BoundsDiff(
            matched = matched,
            mismatches = mismatches.sortedBy { it.path },
            maxEdgeDelta = maxDelta,
            meanIou = if (iouCount == 0) 1.0 else iouSum / iouCount,
            tolerancePx = tolerancePx,
        )
    }

    private fun missingReason(expectedNode: NodeBounds, actual: NodeBounds): String {
        val byId = expectedNode.id?.let { id ->
            actual.flatten().firstOrNull { it.id == id }
        }
        return if (byId != null) {
            "node with id '${expectedNode.id}' exists at ${byId.path}, expected at ${expectedNode.path}"
        } else {
            "missing node"
        }
    }
}

/** Semantics-tree comparison for L5 (role, label, state, actions, order). */
public data class SemanticsMismatch(
    public val path: String,
    public val reason: String,
)

public data class SemanticsDiff(
    public val matched: Int,
    public val mismatches: List<SemanticsMismatch>,
) {
    public val passes: Boolean get() = mismatches.isEmpty()
}

public object SemanticsCompare {
    public fun compare(expected: SemanticNode, actual: SemanticNode): SemanticsDiff {
        val mismatches = mutableListOf<SemanticsMismatch>()
        var matched = 0
        fun visit(expectedNode: SemanticNode, actualNode: SemanticNode?, path: String) {
            if (actualNode == null) {
                mismatches += SemanticsMismatch(path, "missing ${expectedNode.role} node")
                return
            }
            val problems = nodeProblems(expectedNode, actualNode)
            if (problems.isEmpty()) {
                matched++
            } else {
                mismatches += SemanticsMismatch(path, problems.joinToString("; "))
            }
            val childCount = maxOf(expectedNode.children.size, actualNode.children.size)
            for (index in 0 until childCount) {
                val expectedChild = expectedNode.children.getOrNull(index)
                val actualChild = actualNode.children.getOrNull(index)
                if (expectedChild == null && actualChild != null) {
                    mismatches += SemanticsMismatch(
                        "$path/$index",
                        "extra ${actualChild.role} node",
                    )
                } else if (expectedChild != null) {
                    visit(expectedChild, actualChild, "$path/$index")
                }
            }
        }
        visit(expected, actual, "0")
        return SemanticsDiff(matched, mismatches)
    }

    private fun nodeProblems(expected: SemanticNode, actual: SemanticNode): List<String> {
        val problems = mutableListOf<String>()
        if (expected.role != actual.role) {
            problems += "role oracle=${expected.role} subject=${actual.role}"
        }
        if (expected.label != actual.label) {
            problems += "label oracle='${expected.label}' subject='${actual.label}'"
        }
        if (expected.actions != actual.actions) {
            problems += "actions oracle=${expected.actions.sorted()} subject=${actual.actions.sorted()}"
        }
        for ((key, value) in expected.state) {
            if (actual.state[key] != value) {
                problems += "state[$key] oracle='$value' subject='${actual.state[key]}'"
            }
        }
        return problems
    }
}

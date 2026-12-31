package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Reference graph: reachability, SCC, topo order, impact analysis.
 */

/** Directed graph over string node ids with deterministic traversals. */
public class ReferenceGraph {
    private val outgoing = mutableMapOf<String, MutableSet<String>>()
    private val incoming = mutableMapOf<String, MutableSet<String>>()
    private val labels = mutableMapOf<String, String>()

    /** Number of nodes. */
    public val nodeCount: Int get() = labels.size

    /** Number of edges. */
    public val edgeCount: Int get() = outgoing.values.sumOf { targets -> targets.size }

    /** Add a node with an optional label. */
    public fun addNode(id: String, label: String = id) {
        require(id.isNotBlank()) { "node id must not be blank" }
        labels[id] = label
        if (id !in outgoing) outgoing[id] = mutableSetOf()
        if (id !in incoming) incoming[id] = mutableSetOf()
    }

    /** Add edge [from] -> [to], creating nodes as needed. */
    public fun addEdge(from: String, to: String) {
        addNode(from, labels[from] ?: from)
        addNode(to, labels[to] ?: to)
        outgoing.getValue(from) += to
        incoming.getValue(to) += from
    }

    /** Remove a node and its edges. */
    public fun removeNode(id: String) {
        labels.remove(id)
        outgoing.remove(id)?.forEach { target -> incoming[target]?.remove(id) }
        incoming.remove(id)?.forEach { source -> outgoing[source]?.remove(id) }
    }

    /** Clear everything. */
    public fun clear() {
        outgoing.clear()
        incoming.clear()
        labels.clear()
    }

    /** All node ids, sorted. */
    public fun nodes(): List<String> = labels.keys.sorted()

    /** Label of a node, or its id. */
    public fun label(id: String): String = labels[id] ?: id

    /** Direct successors. */
    public fun successors(id: String): List<String> = (outgoing[id] ?: emptySet()).sorted()

    /** Direct predecessors. */
    public fun predecessors(id: String): List<String> = (incoming[id] ?: emptySet()).sorted()

    /** Out-degree. */
    public fun outDegree(id: String): Int = outgoing[id]?.size ?: 0

    /** In-degree. */
    public fun inDegree(id: String): Int = incoming[id]?.size ?: 0

    /** Nodes reachable from [start], breadth-first, excluding start. */
    public fun reachableFrom(start: String): List<String> {
        val result = mutableListOf<String>()
        val seen = mutableSetOf(start)
        val queue = ArrayDeque<String>()
        queue.add(start)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (next in successors(current)) {
                if (seen.add(next)) {
                    result += next
                    queue.add(next)
                }
            }
        }
        return result
    }

    /** Nodes that can reach [target] (impact set), breadth-first. */
    public fun impactOf(target: String): List<String> {
        val result = mutableListOf<String>()
        val seen = mutableSetOf(target)
        val queue = ArrayDeque<String>()
        queue.add(target)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (previous in predecessors(current)) {
                if (seen.add(previous)) {
                    result += previous
                    queue.add(previous)
                }
            }
        }
        return result
    }

    /** Shortest path from [from] to [to], inclusive, or empty. */
    public fun shortestPath(from: String, to: String): List<String> {
        if (from == to) return listOf(from)
        val parent = mutableMapOf<String, String>()
        val seen = mutableSetOf(from)
        val queue = ArrayDeque<String>()
        queue.add(from)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (next in successors(current)) {
                if (seen.add(next)) {
                    parent[next] = current
                    if (next == to) return reconstructPath(parent, from, to)
                    queue.add(next)
                }
            }
        }
        return emptyList()
    }

    private fun reconstructPath(parent: Map<String, String>, from: String, to: String): List<String> {
        val path = mutableListOf(to)
        var cursor = to
        while (cursor != from) {
            cursor = parent.getValue(cursor)
            path += cursor
        }
        return path.reversed()
    }

    /** True when [to] is reachable from [from]. */
    public fun canReach(from: String, to: String): Boolean = from == to || to in reachableFrom(from)

    /**
     * Strongly connected components (Tarjan), each sorted, components
     * ordered by their first node. Cycles are components of size > 1
     * or single nodes with a self-edge.
     */
    public fun stronglyConnectedComponents(): List<List<String>> {
        val indexByNode = mutableMapOf<String, Int>()
        val lowLink = mutableMapOf<String, Int>()
        val onStack = mutableSetOf<String>()
        val stack = ArrayDeque<String>()
        val components = mutableListOf<List<String>>()
        var counter = 0
        fun visit(node: String) {
            indexByNode[node] = counter
            lowLink[node] = counter
            counter++
            stack.addLast(node)
            onStack += node
            for (next in successors(node)) {
                if (next !in indexByNode) {
                    visit(next)
                    lowLink[node] = minOf(lowLink.getValue(node), lowLink.getValue(next))
                } else if (next in onStack) {
                    lowLink[node] = minOf(lowLink.getValue(node), indexByNode.getValue(next))
                }
            }
            if (lowLink.getValue(node) == indexByNode.getValue(node)) {
                val component = mutableListOf<String>()
                while (true) {
                    val member = stack.removeLast()
                    onStack -= member
                    component += member
                    if (member == node) break
                }
                components += component.sorted()
            }
        }
        for (node in nodes()) {
            if (node !in indexByNode) visit(node)
        }
        return components.sortedBy { component -> component.first() }
    }

    /** Cyclic components only. */
    public fun cycles(): List<List<String>> = stronglyConnectedComponents().filter { component ->
        component.size > 1 || component.first() in successors(component.first())
    }

    /** True when the graph has any cycle. */
    public fun hasCycle(): Boolean = cycles().isNotEmpty()

    /**
     * Topological order (Kahn), deterministic; empty when cyclic.
     * Edges point from dependent to dependency, so dependencies
     * come last; reverse for build order.
     */
    public fun topologicalOrder(): List<String> {
        val inDegrees = nodes().associateWith { node -> inDegree(node) }.toMutableMap()
        val ready = ArrayDeque<String>()
        ready.addAll(nodes().filter { node -> inDegrees.getValue(node) == 0 })
        val order = mutableListOf<String>()
        while (ready.isNotEmpty()) {
            val current = ready.removeFirst()
            order += current
            for (next in successors(current)) {
                val updated = inDegrees.getValue(next) - 1
                inDegrees[next] = updated
                if (updated == 0) ready.add(next)
            }
        }
        return if (order.size == nodeCount) order else emptyList()
    }

    /** Nodes with no outgoing edges. */
    public fun sinks(): List<String> = nodes().filter { node -> outDegree(node) == 0 }

    /** Nodes with no incoming edges. */
    public fun sources(): List<String> = nodes().filter { node -> inDegree(node) == 0 }

    /** Most referenced nodes by in-degree, descending. */
    public fun mostReferenced(limit: Int = 20): List<Pair<String, Int>> {
        require(limit > 0) { "limit must be > 0" }
        return nodes().map { node -> node to inDegree(node) }
            .sortedWith(
                compareByDescending<Pair<String, Int>> { pair -> pair.second }
                    .thenBy { pair -> pair.first },
            )
            .take(limit)
    }

    /** DOT rendering for external graph tools. */
    public fun toDot(graphName: String = "references"): String = buildString {
        appendLine("digraph $graphName {")
        for (node in nodes()) {
            appendLine("  \"${escapeDot(node)}\" [label=\"${escapeDot(label(node))}\"];")
        }
        for (node in nodes()) {
            for (target in successors(node)) {
                appendLine("  \"${escapeDot(node)}\" -> \"${escapeDot(target)}\";")
            }
        }
        appendLine("}")
    }

    private fun escapeDot(text: String): String = text.replace("\\", "\\\\").replace("\"", "\\\"")

    /** Companion builders. */
    public companion object {
        /** Graph of symbol containers and supertypes. */
        public fun fromSymbols(symbols: List<SymbolRecord>): ReferenceGraph {
            val graph = ReferenceGraph()
            for (symbol in symbols) {
                graph.addNode(symbol.qualifiedName, symbol.simpleName)
                symbol.containerQualifiedName?.let { container ->
                    graph.addEdge(symbol.qualifiedName, container)
                }
                symbol.supertypes.forEach { supertype -> graph.addEdge(symbol.qualifiedName, supertype) }
            }
            return graph
        }

        /** Call graph: caller -> callee. */
        public fun fromCalls(calls: List<CallRecord>): ReferenceGraph {
            val graph = ReferenceGraph()
            for (call in calls) {
                graph.addEdge(call.callerQualifiedName, call.calleeQualifiedName)
            }
            return graph
        }

        /** Document dependency graph as a reference graph. */
        public fun fromDependencies(graph: DocumentDependencyGraph, documents: List<IndexDocumentId>): ReferenceGraph {
            val result = ReferenceGraph()
            for (document in documents) {
                result.addNode(document.value, document.fileName)
                graph.dependenciesOf(document).forEach { dependency ->
                    result.addEdge(document.value, dependency.value)
                }
            }
            return result
        }
    }
}

/** Impact analysis over a reference graph, for rename/delete safety. */
public class ImpactAnalyzer(public val graph: ReferenceGraph) {
    /** Everything affected by changing [nodeId], with distances. */
    public fun impactWithDistance(nodeId: String): List<Pair<String, Int>> {
        val distances = mutableMapOf(nodeId to 0)
        val queue = ArrayDeque<String>()
        queue.add(nodeId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (previous in graph.predecessors(current)) {
                if (previous !in distances) {
                    distances[previous] = distances.getValue(current) + 1
                    queue.add(previous)
                }
            }
        }
        return distances.entries
            .filter { entry -> entry.key != nodeId }
            .map { entry -> entry.key to entry.value }
            .sortedWith(compareBy<Pair<String, Int>> { pair -> pair.second }.thenBy { pair -> pair.first })
    }

    /** Nodes nothing references (dead-code candidates), excluding [roots]. */
    public fun unreferenced(roots: Set<String> = emptySet()): List<String> =
        graph.sources().filter { node -> node !in roots }

    /** True when removing [nodeId] would break a cycle-free order. */
    public fun participatesInCycle(nodeId: String): Boolean = graph.cycles().any { component -> nodeId in component }
}

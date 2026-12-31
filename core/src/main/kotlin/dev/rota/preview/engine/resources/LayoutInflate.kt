package dev.rota.preview.engine.resources

import dev.rota.preview.xml.PreviewResult
import dev.rota.preview.xml.XmlElement
import dev.rota.preview.xml.XmlParser

/**
 * Layout inflation semantics for `<include>`, `<merge>` and `<view>`
 * (proposal 3): the tree transforms Android's LayoutInflater performs
 * before any view exists.
 *
 * Rules implemented, matching LayoutInflater:
 * - `<include layout="@layout/x">` splices the referenced layout's root;
 *   `android:id`, `layout_width/height` and `visibility` on the include
 *   override the included root's attributes.
 * - `<merge>` as an included root (or inflated into a parent) contributes
 *   its children directly, with no wrapper node.
 * - `<view class="com.example.Foo">` becomes a node of that class.
 * - `<requestFocus/>` and other inflater directives are recorded, not
 *   turned into views.
 * Cycles through includes are diagnostics, not stack overflows.
 */
public data class InflatedNode(
    public val tag: String,
    public val id: String? = null,
    public val attributes: Map<String, String> = emptyMap(),
    public val children: List<InflatedNode> = emptyList(),
    public val text: String = "",
    /** Layout file this node came from, when it arrived via `<include>`. */
    public val includedFrom: String? = null,
) {
    public fun findById(id: String): InflatedNode? {
        if (this.id == id) return this
        for (child in children) {
            child.findById(id)?.let { return it }
        }
        return null
    }

    public fun findAll(tag: String): List<InflatedNode> {
        val result = mutableListOf<InflatedNode>()
        fun walk(node: InflatedNode) {
            if (node.tag == tag) result += node
            node.children.forEach { walk(it) }
        }
        walk(this)
        return result
    }

    public fun allIds(): List<String> {
        val result = mutableListOf<String>()
        fun walk(node: InflatedNode) {
            node.id?.let { result += it }
            node.children.forEach { walk(it) }
        }
        walk(this)
        return result
    }

    public fun count(): Int = 1 + children.sumOf { it.count() }
}

public data class InflateResult(
    public val root: InflatedNode?,
    public val diagnostics: List<LinkDiagnostic>,
    /** Id of the view that requested focus, when `<requestFocus/>` appears. */
    public val focusRequestId: String? = null,
)

public class LayoutInflaterEngine(
    private val layoutSource: (String) -> String?,
) {
    public fun inflate(xml: String): InflateResult {
        val document = when (val result = XmlParser.parse(xml)) {
            is PreviewResult.Success -> result.value
            is PreviewResult.Failure -> return InflateResult(
                null,
                result.diagnostics.map {
                    LinkDiagnostic(LinkCode.UNRESOLVED_RESOURCE, it.message)
                },
            )
        }
        val state = State()
        val nodes = state.expand(document.root, includedFrom = null, visiting = emptySet())
        return InflateResult(nodes.firstOrNull(), state.diagnostics, state.focusRequestId)
    }

    /** Inflates a named layout resource (`@layout/name`). */
    public fun inflateLayout(name: String): InflateResult {
        val source = layoutSource(name)
            ?: return InflateResult(
                null,
                listOf(
                    LinkDiagnostic(
                        LinkCode.UNRESOLVED_RESOURCE,
                        "layout/$name not found",
                        "@layout/$name",
                    ),
                ),
            )
        return inflate(source)
    }

    private inner class State {
        val diagnostics = mutableListOf<LinkDiagnostic>()
        var focusRequestId: String? = null
        private var lastSeenId: String? = null

        /** Expands one element into 0..n nodes (merge/include splice). */
        fun expand(
            element: XmlElement,
            includedFrom: String?,
            visiting: Set<String>,
        ): List<InflatedNode> = when (element.localName) {
            "merge" -> element.children.flatMap { expand(it, includedFrom, visiting) }
            "include" -> expandInclude(element, visiting)
            "requestFocus" -> {
                focusRequestId = lastSeenId
                emptyList()
            }
            else -> listOf(expandView(element, includedFrom, visiting))
        }

        private fun expandInclude(element: XmlElement, visiting: Set<String>): List<InflatedNode> {
            val layoutRef = element.attributeValue("layout")
            val name = layoutRef?.substringAfterLast('/')
            if (name == null) {
                diagnostics += LinkDiagnostic(
                    LinkCode.UNRESOLVED_RESOURCE,
                    "<include> without layout attribute",
                )
                return emptyList()
            }
            if (name in visiting) {
                diagnostics += LinkDiagnostic(
                    LinkCode.RESOURCE_CYCLE,
                    "include cycle through @layout/$name",
                    "@layout/$name",
                )
                return emptyList()
            }
            val source = layoutSource(name)
            if (source == null) {
                diagnostics += LinkDiagnostic(
                    LinkCode.UNRESOLVED_RESOURCE,
                    "included layout/$name not found",
                    "@layout/$name",
                )
                return emptyList()
            }
            val document = (XmlParser.parse(source) as? PreviewResult.Success)?.value
            if (document == null) {
                diagnostics += LinkDiagnostic(
                    LinkCode.UNRESOLVED_RESOURCE,
                    "included layout/$name does not parse",
                    "@layout/$name",
                )
                return emptyList()
            }
            val expanded = expand(document.root, name, visiting + name)
            if (document.root.localName == "merge") return expanded
            val root = expanded.firstOrNull() ?: return emptyList()
            return listOf(applyIncludeOverrides(root, element))
        }

        /**
         * LayoutInflater override rule: id, layout_width, layout_height and
         * visibility on `<include>` replace the included root's values;
         * every other include attribute is ignored.
         */
        private fun applyIncludeOverrides(
            root: InflatedNode,
            include: XmlElement,
        ): InflatedNode {
            val attributes = root.attributes.toMutableMap()
            var id = root.id
            for (attribute in include.attributes) {
                when (attribute.localName) {
                    "id" -> id = attribute.value.substringAfterLast('/')
                    "layout_width", "layout_height", "visibility" ->
                        attributes[attribute.localName] = attribute.value
                }
            }
            if (id != null) lastSeenId = id
            return root.copy(id = id, attributes = attributes)
        }

        private fun expandView(
            element: XmlElement,
            includedFrom: String?,
            visiting: Set<String>,
        ): InflatedNode {
            val tag = if (element.localName == "view") {
                element.attributeValue("class") ?: "View"
            } else {
                element.localName
            }
            val attributes = linkedMapOf<String, String>()
            var id: String? = null
            for (attribute in element.attributes) {
                if (attribute.localName.startsWith("xmlns")) continue
                if (attribute.localName == "id") {
                    id = attribute.value.substringAfterLast('/')
                }
                attributes[attribute.localName] = attribute.value
            }
            if (id != null) lastSeenId = id
            val children = element.children.flatMap { expand(it, includedFrom, visiting) }
            return InflatedNode(
                tag = tag,
                id = id,
                attributes = attributes,
                children = children,
                text = element.text.trim(),
                includedFrom = includedFrom,
            )
        }
    }
}

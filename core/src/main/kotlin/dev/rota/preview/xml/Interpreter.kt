package dev.rota.preview.xml

/**
 * Interprets an Android layout document into the [UiNode] IR.
 *
 * Supported structure: LinearLayout, FrameLayout, ConstraintLayout,
 * ScrollView / HorizontalScrollView, `<include>`, `<merge>`, `<view>` and
 * the common leaf widgets (TextView, Button/MaterialButton, EditText,
 * CheckBox, RadioButton, Switch, ImageView, ProgressBar, View, Space).
 * Fully-qualified class names are matched by their simple name, so
 * `androidx.constraintlayout.widget.ConstraintLayout` and
 * `com.google.android.material.button.MaterialButton` work as written.
 * Anything else becomes an [UnknownNode] with a warning — the preview keeps
 * rendering instead of failing on a custom view it does not model.
 *
 * This is an original implementation written for preview purposes; it does
 * not reproduce any existing layout-inflation codebase.
 */

public data class InterpreterOptions(
    public val density: Density = Density.MDPI,
    /** Warn on attributes the interpreter does not understand. */
    public val reportUnknownAttributes: Boolean = true,
    /** Treat unknown tags as errors instead of [UnknownNode] warnings. */
    public val strictUnknownTags: Boolean = false,
    public val maxDepth: Int = 64,
    public val maxNodes: Int = 10_000,
    /** Extra layout sources for `<include>`, layered over the table. */
    public val layoutProvider: (String) -> String? = { null },
)

public class XmlLayoutInterpreter(
    public val resources: ResourceTable = ResourceTable.EMPTY,
    public val theme: Theme = Themes.Light,
    public val options: InterpreterOptions = InterpreterOptions(),
) {
    private class State(val bag: DiagnosticBag) {
        var nodeCount: Int = 0
        val declaredIds = linkedMapOf<String, SourceSpan?>()
        val includeStack = mutableListOf<String>()
    }

    /** Parses and interprets [xml]; parse failures are [PreviewResult.Failure]. */
    public fun interpret(xml: String): PreviewResult<UiNode> {
        val document = when (val parsed = XmlParser.parse(xml)) {
            is PreviewResult.Success -> parsed.value
            is PreviewResult.Failure -> return parsed
        }
        return interpret(document.root)
    }

    public fun interpret(root: XmlElement): PreviewResult<UiNode> {
        val bag = DiagnosticBag()
        val state = State(bag)
        val node = interpretElement(
            element = root,
            path = "/${root.localName}",
            depth = 0,
            parentIsConstraint = false,
            state = state,
            isRoot = true,
        )
        return if (node == null || bag.hasErrors()) {
            PreviewResult.Failure(
                bag.snapshot().ifEmpty {
                    listOf(Diagnostic(Severity.ERROR, DiagnosticCode.XML_MALFORMED, "no root node produced"))
                },
            )
        } else {
            PreviewResult.Success(node, bag.snapshot())
        }
    }

    private fun resolver(state: State): ResourceResolver = ResourceResolver(resources, theme, state.bag)

    private fun reader(element: XmlElement, path: String, state: State): AttributeReader {
        val styleItems = element.attributeValue("style")
            ?.let { raw ->
                val ref = ResourceRef.parse(raw.trim())
                if (ref != null && ref.type == ResourceType.STYLE) {
                    flattenStyle(ref.name, resources.styles, state.bag, element.span, path)
                } else {
                    state.bag.warning(
                        DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                        "style '$raw' is not a @style/... reference",
                        element.span,
                        path,
                    )
                    emptyMap()
                }
            }
            ?: emptyMap()
        return AttributeReader(element, resolver(state), state.bag, path, styleItems)
    }

    private fun interpretChildren(
        element: XmlElement,
        path: String,
        depth: Int,
        parentIsConstraint: Boolean,
        state: State,
    ): List<UiNode> {
        val children = mutableListOf<UiNode>()
        val counters = mutableMapOf<String, Int>()
        for (child in element.children) {
            val index = counters.merge(child.localName, 1, Int::plus)?.minus(1) ?: 0
            val childPath = "$path/${child.localName}[$index]"
            if (child.localName == "merge") {
                // Nested <merge> flattens into the parent, like inflation.
                state.bag.info(
                    DiagnosticCode.MERGE_NOT_ROOT,
                    "<merge> nested inside <${element.localName}>; children inlined",
                    child.span,
                    childPath,
                )
                children += interpretChildren(child, childPath, depth + 1, parentIsConstraint, state)
                continue
            }
            interpretElement(child, childPath, depth + 1, parentIsConstraint, state, isRoot = false)
                ?.let { children += it }
        }
        return children
    }

    private fun interpretElement(
        element: XmlElement,
        path: String,
        depth: Int,
        parentIsConstraint: Boolean,
        state: State,
        isRoot: Boolean,
    ): UiNode? {
        if (depth > options.maxDepth) {
            state.bag.error(
                DiagnosticCode.LIMIT_EXCEEDED,
                "layout nesting deeper than ${options.maxDepth}",
                element.span,
                path,
            )
            return null
        }
        if (++state.nodeCount > options.maxNodes) {
            state.bag.error(
                DiagnosticCode.LIMIT_EXCEEDED,
                "layout has more than ${options.maxNodes} nodes",
                element.span,
                path,
            )
            return null
        }

        val tag = element.localName.substringAfterLast('.')
        val attrs = reader(element, path, state)
        val density = options.density

        fun finish(node: UiNode): UiNode {
            registerId(node, state, path)
            if (options.reportUnknownAttributes) attrs.reportUnknown()
            return node
        }

        fun common(): CommonProps = attrs.common(density)
        fun params(): LayoutParams = attrs.layoutParams(density, parentIsConstraint)
        fun kids(constraint: Boolean = false): List<UiNode> = interpretChildren(element, path, depth, constraint, state)

        return when (tag) {
            "merge" -> {
                if (!isRoot) {
                    state.bag.warning(
                        DiagnosticCode.MERGE_NOT_ROOT,
                        "<merge> is only valid as a root element",
                        element.span,
                        path,
                    )
                }
                finish(
                    FrameNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = LayoutParams.MATCH,
                        span = element.span,
                        children = kids(parentIsConstraint),
                    ),
                )
            }

            "include" -> interpretInclude(element, attrs, path, depth, parentIsConstraint, state)

            "LinearLayout" -> finish(
                LinearNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    orientation = attrs.orientation(),
                    gravity = attrs.gravity("gravity") ?: Gravity.TOP_START,
                    weightSum = attrs.float("weightSum"),
                    baselineAligned = attrs.bool("baselineAligned", default = true),
                    children = kids(),
                ),
            )

            "FrameLayout", "RelativeLayout", "CoordinatorLayout", "DrawerLayout" -> {
                if (tag != "FrameLayout") {
                    state.bag.info(
                        DiagnosticCode.UNKNOWN_TAG,
                        "<$tag> is previewed as a FrameLayout (children stack)",
                        element.span,
                        path,
                    )
                }
                finish(
                    FrameNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        gravity = attrs.gravity("gravity") ?: Gravity.TOP_START,
                        children = kids(),
                    ),
                )
            }

            "ConstraintLayout" -> {
                val children = kids(constraint = true)
                validateConstraints(children, state, path)
                finish(
                    ConstraintNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        children = children,
                    ),
                )
            }

            "ScrollView", "NestedScrollView", "HorizontalScrollView" -> finish(
                ScrollNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    horizontal = tag == "HorizontalScrollView",
                    fillViewport = attrs.bool("fillViewport"),
                    children = kids(),
                ),
            )

            "TextView" -> finish(
                TextNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    text = attrs.string("text") ?: element.text.trim(),
                    hint = attrs.string("hint"),
                    style = textStyleWithThemeDefaults(attrs),
                ),
            )

            "Button", "MaterialButton", "AppCompatButton", "ImageButton" -> {
                val style = textStyleWithThemeDefaults(attrs)
                val common = common()
                finish(
                    ButtonNode(
                        id = attrs.id(),
                        common = if (common.background == null) {
                            common.copy(
                                background = themeColor("colorPrimary")?.let { Background.Color(it) },
                            )
                        } else {
                            common
                        },
                        layoutParams = params(),
                        span = element.span,
                        text = attrs.string("text") ?: element.text.trim(),
                        style = style.copy(
                            textColor = style.textColor ?: themeColor("colorOnPrimary"),
                            gravity = Gravity.CENTER,
                            allCaps = attrs.bool("textAllCaps", default = true),
                        ),
                        icon = attrs.drawable("icon"),
                    ),
                )
            }

            "EditText", "TextInputEditText", "AppCompatEditText", "AutoCompleteTextView" -> finish(
                EditTextNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    text = attrs.string("text") ?: "",
                    hint = attrs.string("hint"),
                    inputType = attrs.rawString("inputType"),
                    style = textStyleWithThemeDefaults(attrs),
                ),
            )

            "CheckBox", "AppCompatCheckBox", "MaterialCheckBox" -> compound(
                CompoundKind.CHECKBOX,
                element,
                attrs,
                parentIsConstraint,
                ::finish,
            )

            "RadioButton", "AppCompatRadioButton", "MaterialRadioButton" -> compound(
                CompoundKind.RADIO,
                element,
                attrs,
                parentIsConstraint,
                ::finish,
            )

            "Switch", "SwitchCompat", "SwitchMaterial" -> compound(
                CompoundKind.SWITCH,
                element,
                attrs,
                parentIsConstraint,
                ::finish,
            )

            "ToggleButton" -> compound(
                CompoundKind.TOGGLE,
                element,
                attrs,
                parentIsConstraint,
                ::finish,
            )

            "ImageView", "AppCompatImageView", "ShapeableImageView" -> finish(
                ImageNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    source = attrs.drawable("srcCompat") ?: attrs.drawable("src"),
                    scaleType = scaleType(attrs.rawString("scaleType")),
                    tint = attrs.color("tint"),
                    adjustViewBounds = attrs.bool("adjustViewBounds"),
                ),
            )

            "ProgressBar", "CircularProgressIndicator", "LinearProgressIndicator" -> finish(
                ProgressNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    indeterminate = attrs.bool("indeterminate", default = true),
                    progress = attrs.int("progress"),
                    max = attrs.int("max", 100).coerceAtLeast(1),
                    horizontal = tag == "LinearProgressIndicator" ||
                        (attrs.rawString("style")?.contains("Horizontal") == true),
                ),
            )

            "View", "Space" -> finish(
                ViewNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    isSpace = tag == "Space",
                ),
            )

            "view" -> {
                // <view class="com.example.Widget">: preview as unknown.
                val className = attrs.rawString("class") ?: "view"
                unknown(className, element, attrs, state, path, depth, parentIsConstraint, ::finish)
            }

            "fragment", "FragmentContainerView" -> {
                val className = attrs.rawString("name") ?: attrs.rawString("class") ?: tag
                unknown(className, element, attrs, state, path, depth, parentIsConstraint, ::finish)
            }

            else -> unknown(tag, element, attrs, state, path, depth, parentIsConstraint, ::finish)
        }
    }

    private fun compound(
        kind: CompoundKind,
        element: XmlElement,
        attrs: AttributeReader,
        parentIsConstraint: Boolean,
        finish: (UiNode) -> UiNode,
    ): UiNode {
        val density = options.density
        return finish(
            CompoundNode(
                id = attrs.id(),
                common = attrs.common(density),
                layoutParams = attrs.layoutParams(density, parentIsConstraint),
                span = element.span,
                kind = kind,
                text = attrs.string("text") ?: "",
                checked = attrs.bool("checked"),
                style = textStyleWithThemeDefaults(attrs),
            ),
        )
    }

    private fun unknown(
        tagName: String,
        element: XmlElement,
        attrs: AttributeReader,
        state: State,
        path: String,
        depth: Int,
        parentIsConstraint: Boolean,
        finish: (UiNode) -> UiNode,
    ): UiNode {
        val message = "<$tagName> is not modeled by the preview; rendered as a container"
        if (options.strictUnknownTags) {
            state.bag.error(DiagnosticCode.UNKNOWN_TAG, message, element.span, path)
        } else {
            state.bag.warning(DiagnosticCode.UNKNOWN_TAG, message, element.span, path)
        }
        val density = options.density
        return finish(
            UnknownNode(
                id = attrs.id(),
                common = attrs.common(density),
                layoutParams = attrs.layoutParams(density, parentIsConstraint),
                span = element.span,
                tagName = tagName,
                rawAttributes = element.attributes.associate { it.qualifiedName to it.value },
                children = interpretChildren(element, path, depth, parentIsConstraint, state),
            ),
        )
    }

    private fun interpretInclude(
        element: XmlElement,
        attrs: AttributeReader,
        path: String,
        depth: Int,
        parentIsConstraint: Boolean,
        state: State,
    ): UiNode? {
        val layoutRef = attrs.rawString("layout")
        val name = layoutRef?.let { ResourceRef.parse(it.trim()) }
            ?.takeIf { it.type == ResourceType.LAYOUT }?.name
        if (name == null) {
            state.bag.error(
                DiagnosticCode.MISSING_ATTRIBUTE,
                "<include> needs layout=\"@layout/name\"",
                element.span,
                path,
            )
            return null
        }
        if (name in state.includeStack) {
            state.bag.error(
                DiagnosticCode.RESOURCE_CYCLE,
                "include cycle: ${(state.includeStack + name).joinToString(" -> ")}",
                element.span,
                path,
            )
            return null
        }
        val source = resources.layouts[name] ?: options.layoutProvider(name)
        if (source == null) {
            state.bag.error(
                DiagnosticCode.INCLUDE_NOT_FOUND,
                "included layout '@layout/$name' was not provided",
                element.span,
                path,
            )
            return null
        }
        val document = when (val parsed = XmlParser.parse(source)) {
            is PreviewResult.Success -> parsed.value

            is PreviewResult.Failure -> {
                state.bag.absorb(parsed.diagnostics)
                return null
            }
        }
        state.includeStack += name
        val included = interpretElement(
            element = document.root,
            path = "$path/include($name)",
            depth = depth + 1,
            parentIsConstraint = parentIsConstraint,
            state = state,
            isRoot = false,
        )
        state.includeStack.removeAt(state.includeStack.lastIndex)
        if (included == null) return null

        // <include> may override id and size of the included root.
        val overrideId = attrs.id()
        val overrideWidth = attrs.dimension("layout_width")
        val overrideHeight = attrs.dimension("layout_height")
        val overridden = if (overrideId == null && overrideWidth == null && overrideHeight == null) {
            included
        } else {
            withIdentity(
                included,
                id = overrideId ?: included.id,
                layoutParams = included.layoutParams.copy(
                    width = overrideWidth ?: included.layoutParams.width,
                    height = overrideHeight ?: included.layoutParams.height,
                ),
            )
        }
        if (options.reportUnknownAttributes) attrs.reportUnknown()
        return overridden
    }

    private fun withIdentity(node: UiNode, id: String?, layoutParams: LayoutParams): UiNode = when (node) {
        is LinearNode -> node.copy(id = id, layoutParams = layoutParams)
        is FrameNode -> node.copy(id = id, layoutParams = layoutParams)
        is ConstraintNode -> node.copy(id = id, layoutParams = layoutParams)
        is ScrollNode -> node.copy(id = id, layoutParams = layoutParams)
        is UnknownNode -> node.copy(id = id, layoutParams = layoutParams)
        is TextNode -> node.copy(id = id, layoutParams = layoutParams)
        is ButtonNode -> node.copy(id = id, layoutParams = layoutParams)
        is EditTextNode -> node.copy(id = id, layoutParams = layoutParams)
        is CompoundNode -> node.copy(id = id, layoutParams = layoutParams)
        is ImageNode -> node.copy(id = id, layoutParams = layoutParams)
        is ProgressNode -> node.copy(id = id, layoutParams = layoutParams)
        is ViewNode -> node.copy(id = id, layoutParams = layoutParams)
    }

    private fun registerId(node: UiNode, state: State, path: String) {
        val id = node.id ?: return
        val previous = state.declaredIds.put(id, node.span)
        if (previous != null) {
            state.bag.warning(
                DiagnosticCode.DUPLICATE_ID,
                "id '@+id/$id' is declared more than once",
                node.span,
                path,
            )
        }
    }

    private fun validateConstraints(children: List<UiNode>, state: State, path: String) {
        val siblingIds = children.mapNotNull { it.id }.toSet()
        for (child in children) {
            val constraint = child.layoutParams.constraint ?: continue
            for (target in constraint.targets()) {
                when {
                    target == "parent" -> Unit

                    target == child.id -> state.bag.error(
                        DiagnosticCode.SELF_CONSTRAINT,
                        "view '${child.id}' constrains itself to itself",
                        child.span,
                        path,
                    )

                    target !in siblingIds -> state.bag.warning(
                        DiagnosticCode.UNRESOLVED_CONSTRAINT_TARGET,
                        "constraint target '@id/$target' is not a sibling in this ConstraintLayout",
                        child.span,
                        path,
                    )
                }
            }
            val startAnchors = listOfNotNull(constraint.startToStartOf, constraint.startToEndOf)
            val endAnchors = listOfNotNull(constraint.endToStartOf, constraint.endToEndOf)
            if (startAnchors.size > 1 || endAnchors.size > 1) {
                state.bag.warning(
                    DiagnosticCode.CONFLICTING_CONSTRAINTS,
                    "view '${child.id ?: child.debugName}' has conflicting horizontal anchors",
                    child.span,
                    path,
                )
            }
            if (!constraint.hasHorizontalAnchor && !constraint.hasVerticalAnchor) {
                state.bag.info(
                    DiagnosticCode.UNRESOLVED_CONSTRAINT_TARGET,
                    "view '${child.id ?: child.debugName}' has no constraints; placed at top-start",
                    child.span,
                    path,
                )
            }
        }
    }

    private fun themeColor(attr: String): ColorValue? = theme.lookup(attr)?.let { raw ->
        // Theme values may themselves be @color references.
        val bag = DiagnosticBag()
        ResourceResolver(resources, theme, bag).resolveColor(raw)
    }

    private fun textStyleWithThemeDefaults(attrs: AttributeReader): TextStyleProps {
        val style = attrs.textStyle(options.density)
        return if (style.textColor == null) {
            style.copy(textColor = themeColor("textColorPrimary"))
        } else {
            style
        }
    }

    private fun scaleType(raw: String?): ScaleType = when (raw?.trim()) {
        "fitXY" -> ScaleType.FIT_XY
        "fitStart" -> ScaleType.FIT_START
        "fitEnd" -> ScaleType.FIT_END
        "center" -> ScaleType.CENTER
        "centerCrop" -> ScaleType.CENTER_CROP
        "centerInside" -> ScaleType.CENTER_INSIDE
        "matrix" -> ScaleType.MATRIX
        else -> ScaleType.FIT_CENTER
    }
}

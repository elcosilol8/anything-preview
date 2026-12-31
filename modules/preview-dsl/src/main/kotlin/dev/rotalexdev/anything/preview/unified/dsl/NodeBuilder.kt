package dev.rotalexdev.anything.preview.unified.dsl

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeAction
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.RefKind
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Semantics
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/** Marks the unified preview DSL so nested builders cannot capture each other. */
@DslMarker
public annotation class PreviewDsl

/**
 * Builder for one [UiNode]: the shared construction path both frontends
 * (and tests, fixtures and coverage oracles) use instead of hand-assembling
 * props maps and children lists. Typed [prop] overloads wrap raw values in
 * [PropValue]s; [style] and [semantics] open sub-builders for the factored
 * concepts; [child] nests.
 *
 * ```
 * val tree = node(NodeKinds.Column) {
 *     id("root")
 *     style { padding(16.0) }
 *     child(NodeKinds.Text) { prop("text", "Save") }
 *     child(NodeKinds.Button) {
 *         prop("text", "Save")
 *         action("save", label = "Save")
 *     }
 * }
 * ```
 */
@PreviewDsl
public class NodeBuilder(public val kind: NodeKind) {
    private var id: String? = null
    private val props: Props.Builder = Props.builder()
    private var style: Style = Style.EMPTY
    private var semantics: Semantics = Semantics.EMPTY
    private val children: MutableList<UiNode> = mutableListOf()
    private var span: SourceSpan? = null
    private val actions: MutableList<NodeAction> = mutableListOf()

    public fun id(id: String): NodeBuilder = apply { this.id = id }

    public fun prop(key: String, value: PropValue): NodeBuilder = apply { props.put(key, value) }

    public fun prop(key: String, value: String): NodeBuilder = prop(key, PropValue.Str(value))

    public fun prop(key: String, value: Int): NodeBuilder = prop(key, PropValue.Num(value.toDouble()))

    public fun prop(key: String, value: Long): NodeBuilder = prop(key, PropValue.Num(value.toDouble()))

    public fun prop(key: String, value: Double): NodeBuilder = prop(key, PropValue.Num(value))

    public fun prop(key: String, value: Boolean): NodeBuilder = prop(key, PropValue.Bool(value))

    /** Color prop from a packed ARGB long, e.g. `color("tint", 0xFF6200EE)`. */
    public fun color(key: String, argb: Long): NodeBuilder = prop(key, PropValue.Color(argb))

    /** Dimension prop; [unit] defaults to dp, the IR's native unit. */
    public fun dim(key: String, value: Double, unit: DimUnit = DimUnit.DP): NodeBuilder =
        prop(key, PropValue.Dim(value, unit))

    public fun enumProp(key: String, type: String, name: String): NodeBuilder = prop(key, PropValue.EnumVal(type, name))

    public fun ref(key: String, kind: RefKind, name: String): NodeBuilder = prop(key, PropValue.Ref(kind, name))

    /** Merges already-built [props] over the props set so far. */
    public fun props(props: Props): NodeBuilder = apply { this.props.putAll(props) }

    public fun style(style: Style): NodeBuilder = apply { this.style = this.style.mergedWith(style) }

    public fun style(block: StyleBuilder.() -> Unit): NodeBuilder = style(StyleBuilder().apply(block).build())

    public fun semantics(semantics: Semantics): NodeBuilder = apply { this.semantics = semantics }

    public fun semantics(block: SemanticsBuilder.() -> Unit): NodeBuilder =
        semantics(SemanticsBuilder().apply(block).build())

    /** Adds a dispatchable action; see [NodeAction]. */
    public fun action(id: String, label: String? = null): NodeBuilder = apply { actions += NodeAction(id, label) }

    public fun span(span: SourceSpan): NodeBuilder = apply { this.span = span }

    public fun child(node: UiNode): NodeBuilder = apply { children += node }

    public fun child(kind: NodeKind, block: NodeBuilder.() -> Unit = {}): NodeBuilder =
        child(NodeBuilder(kind).apply(block).build())

    public fun children(nodes: Iterable<UiNode>): NodeBuilder = apply { children += nodes }

    public fun build(): UiNode = UiNode(
        kind = kind,
        id = id,
        props = props.build(),
        style = style,
        semantics = semantics,
        children = children.toList(),
        span = span,
        actions = actions.toList(),
    )
}

/** Builds a [UiNode] of [kind] with the [NodeBuilder] DSL. */
public fun node(kind: NodeKind, block: NodeBuilder.() -> Unit = {}): UiNode = NodeBuilder(kind).apply(block).build()

/** Builds a [UiNode] from a kind id, for namespaced/custom kinds. */
public fun node(kind: String, block: NodeBuilder.() -> Unit = {}): UiNode = node(NodeKind(kind), block)

// Generic layout/content sugar over the shared kinds: the constructions
// every frontend and fixture repeats, spelled once.

public fun column(block: NodeBuilder.() -> Unit = {}): UiNode = node(NodeKinds.Column, block)

public fun row(block: NodeBuilder.() -> Unit = {}): UiNode = node(NodeKinds.Row, block)

public fun box(block: NodeBuilder.() -> Unit = {}): UiNode = node(NodeKinds.Box, block)

public fun text(value: String, block: NodeBuilder.() -> Unit = {}): UiNode = node(NodeKinds.Text) {
    prop("text", value)
    block()
}

/** Builder for [Style]; every setter maps to one nullable [Style] field. */
@PreviewDsl
public class StyleBuilder {
    private var padding: Insets? = null
    private var margin: Insets? = null
    private var background: PropValue.Color? = null
    private var cornerRadius: Double? = null
    private var alpha: Float? = null
    private var elevation: Double? = null
    private var border: Border? = null
    private var width: SizeSpec? = null
    private var height: SizeSpec? = null
    private var weight: Float? = null

    public fun padding(all: Double): StyleBuilder = apply { padding = Insets.all(all) }

    public fun padding(horizontal: Double, vertical: Double): StyleBuilder =
        apply { padding = Insets.symmetric(horizontal, vertical) }

    public fun padding(insets: Insets): StyleBuilder = apply { padding = insets }

    public fun margin(all: Double): StyleBuilder = apply { margin = Insets.all(all) }

    public fun margin(horizontal: Double, vertical: Double): StyleBuilder =
        apply { margin = Insets.symmetric(horizontal, vertical) }

    public fun margin(insets: Insets): StyleBuilder = apply { margin = insets }

    public fun background(argb: Long): StyleBuilder = apply { background = PropValue.Color(argb) }

    public fun background(color: PropValue.Color): StyleBuilder = apply { background = color }

    public fun cornerRadius(dp: Double): StyleBuilder = apply { cornerRadius = dp }

    public fun alpha(alpha: Float): StyleBuilder = apply { this.alpha = alpha }

    public fun elevation(dp: Double): StyleBuilder = apply { elevation = dp }

    public fun border(widthDp: Double, argb: Long): StyleBuilder =
        apply { border = Border(widthDp, PropValue.Color(argb)) }

    public fun width(spec: SizeSpec): StyleBuilder = apply { width = spec }

    public fun widthDp(dp: Double): StyleBuilder = width(SizeSpec.Fixed(dp))

    public fun height(spec: SizeSpec): StyleBuilder = apply { height = spec }

    public fun heightDp(dp: Double): StyleBuilder = height(SizeSpec.Fixed(dp))

    public fun fillWidth(): StyleBuilder = width(SizeSpec.Fill)

    public fun fillHeight(): StyleBuilder = height(SizeSpec.Fill)

    public fun weight(weight: Float): StyleBuilder = apply { this.weight = weight }

    public fun build(): Style = Style(
        padding = padding,
        margin = margin,
        background = background,
        cornerRadius = cornerRadius,
        alpha = alpha,
        elevation = elevation,
        border = border,
        width = width,
        height = height,
        weight = weight,
    )
}

/** Builder for [Semantics]. */
@PreviewDsl
public class SemanticsBuilder {
    private var role: Role? = null
    private var label: String? = null
    private var testTag: String? = null
    private var stateDescription: String? = null
    private var heading: Boolean = false
    private var disabled: Boolean = false
    private val actions: MutableList<NodeAction> = mutableListOf()

    public fun role(role: Role): SemanticsBuilder = apply { this.role = role }

    public fun label(label: String): SemanticsBuilder = apply { this.label = label }

    public fun testTag(testTag: String): SemanticsBuilder = apply { this.testTag = testTag }

    public fun stateDescription(description: String): SemanticsBuilder = apply { stateDescription = description }

    public fun heading(heading: Boolean = true): SemanticsBuilder = apply { this.heading = heading }

    public fun disabled(disabled: Boolean = true): SemanticsBuilder = apply { this.disabled = disabled }

    public fun action(id: String, label: String? = null): SemanticsBuilder = apply { actions += NodeAction(id, label) }

    public fun build(): Semantics = Semantics(
        role = role,
        label = label,
        testTag = testTag,
        stateDescription = stateDescription,
        heading = heading,
        disabled = disabled,
        actions = actions.toList(),
    )
}

/**
 * Builds [Props] with infix pairs:
 *
 * ```
 * val props = props {
 *     "text" to "Save"
 *     "enabled" to true
 *     "textSize" to PropValue.Dim(16.0, DimUnit.SP)
 * }
 * ```
 */
@PreviewDsl
public class PropsBuilder {
    private val builder: Props.Builder = Props.builder()

    public infix fun String.to(value: PropValue) {
        builder.put(this, value)
    }

    public infix fun String.to(value: String) {
        builder.put(this, PropValue.Str(value))
    }

    public infix fun String.to(value: Int) {
        builder.put(this, PropValue.Num(value.toDouble()))
    }

    public infix fun String.to(value: Double) {
        builder.put(this, PropValue.Num(value))
    }

    public infix fun String.to(value: Boolean) {
        builder.put(this, PropValue.Bool(value))
    }

    public fun build(): Props = builder.build()
}

/** Builds [Props] with the [PropsBuilder] infix DSL. */
public fun props(block: PropsBuilder.() -> Unit): Props = PropsBuilder().apply(block).build()

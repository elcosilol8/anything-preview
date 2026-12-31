package dev.rota.preview.xml

/**
 * The intermediate representation (IR) a layout is interpreted into.
 *
 * [UiNode] is a sealed hierarchy: containers ([LinearNode], [FrameNode],
 * [ConstraintNode], [ScrollNode], [UnknownNode]) and leaves ([TextNode],
 * [ButtonNode], [ImageNode], …). Every node carries the properties common to
 * all views in [CommonProps] plus its parent-specific [LayoutParams], so the
 * layout engine and any renderer can handle nodes exhaustively with `when`.
 * Nodes are immutable values; a preview can be diffed, dumped and snapshotted.
 */

public sealed interface Background {
    public data class Color(public val color: ColorValue) : Background
    public data class Drawable(public val name: String) : Background

    /** `?attr/selectableItemBackground` and friends: drawn as a faint tint. */
    public data class Themed(public val attribute: String) : Background
}

public data class CommonProps(
    public val padding: Insets = Insets.ZERO,
    public val background: Background? = null,
    public val visibility: Visibility = Visibility.VISIBLE,
    public val alpha: Float = 1f,
    public val minWidthDp: Float = 0f,
    public val minHeightDp: Float = 0f,
    public val clickable: Boolean = false,
    public val enabled: Boolean = true,
    public val contentDescription: String? = null,
    public val tag: String? = null,
    public val elevationDp: Float = 0f,
)

/**
 * Anchors for one child of a [ConstraintNode]. Target values are sibling ids
 * or the literal `"parent"`. A `null` anchor means "not constrained".
 */
public data class ConstraintParams(
    public val startToStartOf: String? = null,
    public val startToEndOf: String? = null,
    public val endToStartOf: String? = null,
    public val endToEndOf: String? = null,
    public val topToTopOf: String? = null,
    public val topToBottomOf: String? = null,
    public val bottomToTopOf: String? = null,
    public val bottomToBottomOf: String? = null,
    public val baselineToBaselineOf: String? = null,
    public val horizontalBias: Float = 0.5f,
    public val verticalBias: Float = 0.5f,
    /** e.g. `"16:9"` or `"H,16:9"`; width/height derived from the other axis. */
    public val dimensionRatio: String? = null,
    public val horizontalChainStyle: ChainStyle = ChainStyle.SPREAD,
    public val verticalChainStyle: ChainStyle = ChainStyle.SPREAD,
    public val horizontalWeight: Float = 0f,
    public val verticalWeight: Float = 0f,
    public val goneMarginStartDp: Float? = null,
    public val goneMarginEndDp: Float? = null,
    public val goneMarginTopDp: Float? = null,
    public val goneMarginBottomDp: Float? = null,
) {
    public val hasHorizontalAnchor: Boolean
        get() = startToStartOf != null ||
            startToEndOf != null ||
            endToStartOf != null ||
            endToEndOf != null

    public val hasVerticalAnchor: Boolean
        get() = topToTopOf != null ||
            topToBottomOf != null ||
            bottomToTopOf != null ||
            bottomToBottomOf != null

    public fun targets(): List<String> = listOfNotNull(
        startToStartOf, startToEndOf, endToStartOf, endToEndOf,
        topToTopOf, topToBottomOf, bottomToTopOf, bottomToBottomOf,
        baselineToBaselineOf,
    )
}

public data class LayoutParams(
    public val width: Dimension = Dimension.WrapContent,
    public val height: Dimension = Dimension.WrapContent,
    public val margin: Insets = Insets.ZERO,
    /** LinearLayout weight; `0f` means fixed along the main axis. */
    public val weight: Float = 0f,
    /** `layout_gravity`: how this child sits inside its parent. */
    public val gravity: Gravity? = null,
    /** Present when the parent is a [ConstraintNode]. */
    public val constraint: ConstraintParams? = null,
) {
    public companion object {
        public val WRAP: LayoutParams = LayoutParams()
        public val MATCH: LayoutParams =
            LayoutParams(Dimension.MatchParent, Dimension.MatchParent)
    }
}

public sealed interface UiNode {
    public val id: String?
    public val common: CommonProps
    public val layoutParams: LayoutParams
    public val span: SourceSpan?

    /** Short tag used in dumps, e.g. `LinearLayout`. */
    public val debugName: String

    public val children: List<UiNode> get() = emptyList()
    public val isGone: Boolean get() = common.visibility == Visibility.GONE
}

public sealed interface ContainerNode : UiNode {
    override val children: List<UiNode>
}

public data class LinearNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val orientation: Orientation = Orientation.HORIZONTAL,
    /** `android:gravity`: alignment of children as a group. */
    public val gravity: Gravity = Gravity.TOP_START,
    public val weightSum: Float = 0f,
    public val baselineAligned: Boolean = true,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "LinearLayout"
}

public data class FrameNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val gravity: Gravity = Gravity.TOP_START,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "FrameLayout"
}

public data class ConstraintNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "ConstraintLayout"
}

public data class ScrollNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val horizontal: Boolean = false,
    public val fillViewport: Boolean = false,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String
        get() = if (horizontal) "HorizontalScrollView" else "ScrollView"
}

/**
 * Fallback for custom views and tags the preview does not model. Children are
 * still interpreted so the subtree stays visible in the preview.
 */
public data class UnknownNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val tagName: String,
    public val rawAttributes: Map<String, String> = emptyMap(),
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = tagName
}

public data class TextStyleProps(
    public val textSizeSp: Float = 14f,
    public val textColor: ColorValue? = null,
    public val hintColor: ColorValue? = null,
    public val bold: Boolean = false,
    public val italic: Boolean = false,
    public val gravity: Gravity = Gravity.TOP_START,
    public val maxLines: Int = Int.MAX_VALUE,
    public val minLines: Int = 0,
    public val ellipsize: Ellipsize = Ellipsize.NONE,
    public val singleLine: Boolean = false,
    public val letterSpacing: Float = 0f,
    public val lineSpacingMultiplier: Float = 1f,
    public val allCaps: Boolean = false,
)

public data class TextNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val text: String = "",
    public val hint: String? = null,
    public val style: TextStyleProps = TextStyleProps(),
) : UiNode {
    override val debugName: String get() = "TextView"
}

public data class ButtonNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val text: String = "",
    public val style: TextStyleProps = TextStyleProps(),
    /** MaterialButton icon drawable name, when declared. */
    public val icon: String? = null,
) : UiNode {
    override val debugName: String get() = "Button"
}

public data class EditTextNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val text: String = "",
    public val hint: String? = null,
    public val inputType: String? = null,
    public val style: TextStyleProps = TextStyleProps(),
) : UiNode {
    override val debugName: String get() = "EditText"
}

public enum class CompoundKind { CHECKBOX, RADIO, SWITCH, TOGGLE }

public data class CompoundNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val kind: CompoundKind,
    public val text: String = "",
    public val checked: Boolean = false,
    public val style: TextStyleProps = TextStyleProps(),
) : UiNode {
    override val debugName: String get() = when (kind) {
        CompoundKind.CHECKBOX -> "CheckBox"
        CompoundKind.RADIO -> "RadioButton"
        CompoundKind.SWITCH -> "Switch"
        CompoundKind.TOGGLE -> "ToggleButton"
    }
}

public data class ImageNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** Drawable name from `src`/`srcCompat`, or `null` for an empty image. */
    public val source: String? = null,
    public val scaleType: ScaleType = ScaleType.FIT_CENTER,
    public val tint: ColorValue? = null,
    public val adjustViewBounds: Boolean = false,
) : UiNode {
    override val debugName: String get() = "ImageView"
}

public data class ProgressNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val indeterminate: Boolean = true,
    public val progress: Int = 0,
    public val max: Int = 100,
    public val horizontal: Boolean = false,
) : UiNode {
    override val debugName: String get() = "ProgressBar"
}

/** Plain `View` / `Space`: a colored (or empty) rectangle. */
public data class ViewNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val isSpace: Boolean = false,
) : UiNode {
    override val debugName: String get() = if (isSpace) "Space" else "View"
}

/** Depth-first walk including this node. */
public fun UiNode.walk(): Sequence<UiNode> = sequence {
    yield(this@walk)
    for (child in children) yieldAll(child.walk())
}

public fun UiNode.findById(id: String): UiNode? = walk().firstOrNull { it.id == id }

public fun UiNode.countNodes(): Int = walk().count()

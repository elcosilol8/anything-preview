package dev.rotalexdev.anything.preview.xml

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

/**
 * Rules for one child of a [RelativeNode], mirroring `RelativeLayout.LayoutParams`.
 * Sibling targets are ids; a `null` target means the rule was not declared.
 * Start/end are resolved as left/right (previews assume LTR, like margins).
 */
public data class RelativeParams(
    public val below: String? = null,
    public val above: String? = null,
    public val toStartOf: String? = null,
    public val toEndOf: String? = null,
    public val toLeftOf: String? = null,
    public val toRightOf: String? = null,
    public val alignTop: String? = null,
    public val alignBottom: String? = null,
    public val alignStart: String? = null,
    public val alignEnd: String? = null,
    public val alignLeft: String? = null,
    public val alignRight: String? = null,
    public val alignBaseline: String? = null,
    public val alignParentTop: Boolean = false,
    public val alignParentBottom: Boolean = false,
    public val alignParentStart: Boolean = false,
    public val alignParentEnd: Boolean = false,
    public val alignParentLeft: Boolean = false,
    public val alignParentRight: Boolean = false,
    public val centerInParent: Boolean = false,
    public val centerHorizontal: Boolean = false,
    public val centerVertical: Boolean = false,
    /** `layout_alignWithParentIfMissing`: fall back to the parent edge. */
    public val alignWithParentIfMissing: Boolean = false,
) {
    public val hasHorizontalRule: Boolean
        get() = toStartOf != null ||
            toEndOf != null ||
            toLeftOf != null ||
            toRightOf != null ||
            alignStart != null ||
            alignEnd != null ||
            alignLeft != null ||
            alignRight != null ||
            alignParentStart ||
            alignParentEnd ||
            alignParentLeft ||
            alignParentRight ||
            centerInParent ||
            centerHorizontal

    public val hasVerticalRule: Boolean
        get() = below != null ||
            above != null ||
            alignTop != null ||
            alignBottom != null ||
            alignBaseline != null ||
            alignParentTop ||
            alignParentBottom ||
            centerInParent ||
            centerVertical

    public fun targets(): List<String> = listOfNotNull(
        below, above, toStartOf, toEndOf, toLeftOf, toRightOf,
        alignTop, alignBottom, alignStart, alignEnd, alignLeft, alignRight, alignBaseline,
    )
}

/**
 * Child params declared by `CoordinatorLayout`, `CollapsingToolbarLayout`
 * and `AppBarLayout` (`layout_anchor`, `layout_behavior`,
 * `layout_collapseMode`, `layout_scrollFlags`, …). The anchor is resolved
 * for real by the layout engine; behavior/scroll semantics are recorded by
 * name only — a static preview has no scroll position to simulate.
 */
public data class CoordinatorParams(
    /** Sibling id from `layout_anchor`, when declared. */
    public val anchorId: String? = null,
    /** `layout_anchorGravity`; `null` means the CoordinatorLayout default (center). */
    public val anchorGravity: Gravity? = null,
    /** Simple name of `app:layout_behavior`, e.g. `AppBarLayout$ScrollingViewBehavior`. */
    public val behavior: String? = null,
    /** `layout_insetEdge` as written: `top`, `bottom`, `start`, … */
    public val insetEdge: String? = null,
    /** `layout_collapseMode` as written: `pin`, `parallax` or `none`. */
    public val collapseMode: String? = null,
    public val collapseParallaxMultiplier: Float = 0.5f,
    /** `layout_scrollFlags` as written, e.g. `scroll|exitUntilCollapsed`. */
    public val scrollFlags: String? = null,
)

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
    /** `layout_column` in a [GridLayoutNode] or [TableRowNode]; `null` = auto-flow. */
    public val layoutColumn: Int? = null,
    /** `layout_row` in a [GridLayoutNode]; `null` = auto-flow. */
    public val layoutRow: Int? = null,
    /** `layout_columnSpan` in a [GridLayoutNode]. */
    public val layoutColumnSpan: Int = 1,
    /** `layout_rowSpan` in a [GridLayoutNode]. */
    public val layoutRowSpan: Int = 1,
    /** `layout_columnWeight` in a [GridLayoutNode]; `0f` = fixed column. */
    public val layoutColumnWeight: Float = 0f,
    /** `layout_rowWeight` in a [GridLayoutNode]; `0f` = fixed row. */
    public val layoutRowWeight: Float = 0f,
    /** Present when the parent is a [RelativeNode]. */
    public val relative: RelativeParams? = null,
    /** Present under Coordinator/Collapsing/AppBar parents when declared. */
    public val coordinator: CoordinatorParams? = null,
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

public enum class CompoundKind { CHECKBOX, RADIO, SWITCH, TOGGLE, CHECKED_TEXT }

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
        CompoundKind.CHECKED_TEXT -> "CheckedTextView"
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

/** Card surface properties (`cardCornerRadius`, stroke, checkable state). */
public data class CardProps(
    public val cornerRadiusDp: Float = 4f,
    public val strokeWidthDp: Float = 0f,
    public val strokeColor: ColorValue? = null,
    public val checkable: Boolean = false,
    public val checked: Boolean = false,
)

/** `CardView` / `MaterialCardView`: a frame with a rounded, elevated surface. */
public data class CardNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** `true` for `MaterialCardView`, `false` for the AndroidX `CardView`. */
    public val material: Boolean = true,
    public val card: CardProps = CardProps(),
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = if (material) "MaterialCardView" else "CardView"
}

public enum class RecyclerKind { RECYCLER, LIST, GRID }

/**
 * Adapter-list placeholder: `RecyclerView`, `ListView` and `GridView` share
 * this typed node because none of them can inflate adapter items at preview
 * time (they need code). The node carries every declared property that
 * shapes the placeholder — layout manager/span/item layout for
 * [RecyclerKind.RECYCLER], divider/choice mode for [RecyclerKind.LIST],
 * column count/spacing for [RecyclerKind.GRID] — so each tag previews as
 * itself instead of as an anonymous box.
 */
public data class RecyclerNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val kind: RecyclerKind = RecyclerKind.RECYCLER,
    /** Simple name of `app:layoutManager`, e.g. `LinearLayoutManager`. */
    public val layoutManager: String? = null,
    public val orientation: Orientation = Orientation.VERTICAL,
    public val spanCount: Int = 1,
    public val reverseLayout: Boolean = false,
    /** Layout name from `tools:listitem`, when declared. */
    public val itemLayout: String? = null,
    /** `android:dividerHeight` of a [RecyclerKind.LIST], in dp. */
    public val dividerHeightDp: Float = 0f,
    /** `android:numColumns` of a [RecyclerKind.GRID]; -1 means `auto_fit`. */
    public val numColumns: Int = 1,
    /** `android:choiceMode` as written: `none`, `singleChoice`, `multipleChoice`. */
    public val choiceMode: String = "none",
    /** `android:horizontalSpacing` of a [RecyclerKind.GRID], in dp. */
    public val horizontalSpacingDp: Float = 0f,
    /** `android:verticalSpacing` of a [RecyclerKind.GRID], in dp. */
    public val verticalSpacingDp: Float = 0f,
    /** `android:columnWidth` of a [RecyclerKind.GRID] (`auto_fit`), in dp. */
    public val columnWidthDp: Float = 0f,
) : UiNode {
    override val debugName: String get() = when (kind) {
        RecyclerKind.RECYCLER -> "RecyclerView"
        RecyclerKind.LIST -> "ListView"
        RecyclerKind.GRID -> "GridView"
    }

    /** `true` when items flow in a grid (grid manager or [RecyclerKind.GRID]). */
    public val isGrid: Boolean
        get() = kind == RecyclerKind.GRID ||
            layoutManager?.contains("Grid") == true ||
            layoutManager?.contains("Staggered") == true
}

/** Material `Chip`: a compact checkable label with an optional icon. */
public data class ChipNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val text: String = "",
    public val checked: Boolean = false,
    public val checkable: Boolean = false,
    /** Drawable name from `app:chipIcon`, when declared. */
    public val icon: String? = null,
    public val closeIconVisible: Boolean = false,
    public val style: TextStyleProps = TextStyleProps(),
) : UiNode {
    override val debugName: String get() = "Chip"
}

/** `ChipGroup`: chips flow left-to-right and wrap to the next row. */
public data class ChipGroupNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val singleSelection: Boolean = false,
    public val selectionRequired: Boolean = false,
    /** Id from `app:checkedChip`, when declared. */
    public val checkedChipId: String? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "ChipGroup"
}

/** `Toolbar` / `MaterialToolbar`: title bar; children are custom views. */
public data class ToolbarNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** `true` for `MaterialToolbar`, `false` for AppCompat `Toolbar`. */
    public val material: Boolean = true,
    public val title: String? = null,
    public val subtitle: String? = null,
    /** Drawable name from `app:navigationIcon`, when declared. */
    public val navigationIcon: String? = null,
    /** Menu resource name from `app:menu`, when declared. */
    public val menu: String? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = if (material) "MaterialToolbar" else "Toolbar"
}

public enum class NavigationKind { BOTTOM_BAR, RAIL }

/**
 * `BottomNavigationView` / `NavigationRailView` placeholder: menu items live
 * in a `@menu` resource the preview does not inflate, so the node carries the
 * declared menu name and selection instead of inventing items.
 */
public data class BottomNavigationNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val kind: NavigationKind = NavigationKind.BOTTOM_BAR,
    /** Menu resource name from `app:menu`, when declared. */
    public val menu: String? = null,
    /** `app:labelVisibilityMode` as written, e.g. `labeled`. */
    public val labelVisibilityMode: String? = null,
    /** Id from `app:selectedItemId`, when declared. */
    public val selectedItemId: String? = null,
) : UiNode {
    override val debugName: String
        get() = if (kind == NavigationKind.RAIL) "NavigationRailView" else "BottomNavigationView"
}

/** Material `NavigationView` (drawer content) placeholder with menu/header. */
public data class NavigationViewNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** Menu resource name from `app:menu`, when declared. */
    public val menu: String? = null,
    /** Layout name from `app:headerLayout`, when declared. */
    public val headerLayout: String? = null,
) : UiNode {
    override val debugName: String get() = "NavigationView"
}

/** `TabLayout`: tabs come from `TabItem` children (interpreted as text). */
public data class TabLayoutNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** `app:tabMode` as written: `fixed` (default) or `scrollable`. */
    public val tabMode: String = "fixed",
    /** `app:tabGravity` as written: `fill` (default) or `center`. */
    public val tabGravity: String = "fill",
    public val selectedTabIndex: Int = 0,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "TabLayout"
}

/** `ViewPager2` placeholder: pages are adapter-driven and not inflated. */
public data class ViewPagerNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val orientation: Orientation = Orientation.HORIZONTAL,
    public val offscreenPageLimit: Int = -1,
) : UiNode {
    override val debugName: String get() = "ViewPager2"
}

/** `RadioGroup`: a linear group enforcing single checked radio button. */
public data class RadioGroupNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val orientation: Orientation = Orientation.VERTICAL,
    /** Id from `android:checkedButton`, when declared. */
    public val checkedButtonId: String? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "RadioGroup"
}

/** `SeekBar` / `AppCompatSeekBar`: a slider over `[min, max]`. */
public data class SeekBarNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val progress: Int = 0,
    public val min: Int = 0,
    public val max: Int = 100,
) : UiNode {
    override val debugName: String get() = "SeekBar"
}

/** `RatingBar`: stars over `[0, numStars]` in [stepSize] increments. */
public data class RatingBarNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val rating: Float = 0f,
    public val numStars: Int = 5,
    public val stepSize: Float = 0.5f,
    public val isIndicator: Boolean = false,
) : UiNode {
    override val debugName: String get() = "RatingBar"
}

/** `Spinner`: entries resolve from `android:entries="@array/..."` when known. */
public data class SpinnerNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val entries: List<String> = emptyList(),
    public val prompt: String? = null,
    /** `android:spinnerMode` as written: `dropdown` or `dialog`. */
    public val mode: String? = null,
) : UiNode {
    override val debugName: String get() = "Spinner"

    /** First entry, shown as the closed spinner's value. */
    public val selectedEntry: String? get() = entries.firstOrNull()
}

/**
 * Material `TextInputLayout`: wraps an edit text with hint/helper/error
 * chrome. Children are interpreted normally (usually one [EditTextNode]).
 */
public data class TextInputLayoutNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val hint: String? = null,
    public val helperText: String? = null,
    public val errorText: String? = null,
    /** `app:boxBackgroundMode` as written: `filled`, `outline` or `none`. */
    public val boxBackgroundMode: String = "filled",
    /** `app:endIconMode` as written, e.g. `password_toggle`, `clear_text`. */
    public val endIconMode: String? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "TextInputLayout"
}

/** `FloatingActionButton` / `ExtendedFloatingActionButton`. */
public data class FabNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** Drawable name from `app:srcCompat`/`android:src`, when declared. */
    public val icon: String? = null,
    /** Label of the extended variant; empty for the plain FAB. */
    public val text: String = "",
    public val extended: Boolean = false,
    /** `app:fabSize` as written: `auto`, `mini` or `normal`. */
    public val size: String = "auto",
) : UiNode {
    override val debugName: String
        get() = if (extended) "ExtendedFloatingActionButton" else "FloatingActionButton"
}

/** Material `AppBarLayout`: vertical stack of app-bar children. */
public data class AppBarLayoutNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val expanded: Boolean = true,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "AppBarLayout"
}

/** `SwipeRefreshLayout`: frame-like host for one scrollable child. */
public data class SwipeRefreshNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "SwipeRefreshLayout"
}

/**
 * `GridLayout`: children flow into [columnCount] columns (or declare
 * `layout_column`/`layout_row`/spans/weights in their [LayoutParams]).
 */
public data class GridLayoutNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val columnCount: Int = 1,
    public val rowCount: Int = 0,
    public val orientation: Orientation = Orientation.HORIZONTAL,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "GridLayout"
}

/** `TableLayout`: rows stack vertically; see [TableRowNode] for cell sizing. */
public data class TableLayoutNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** Column indexes from `android:stretchColumns` (`*` becomes -1). */
    public val stretchColumns: List<Int> = emptyList(),
    /** Column indexes from `android:shrinkColumns` (`*` becomes -1). */
    public val shrinkColumns: List<Int> = emptyList(),
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "TableLayout"
}

/** `TableRow`: cells share the row width (fixed-dp cells keep their size). */
public data class TableRowNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "TableRow"
}

/** `MaterialDivider`: a hairline, horizontal unless declared vertical. */
public data class DividerNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val vertical: Boolean = false,
    public val thicknessDp: Float = 1f,
    public val insetStartDp: Float = 0f,
    public val insetEndDp: Float = 0f,
    public val color: ColorValue? = null,
) : UiNode {
    override val debugName: String get() = "MaterialDivider"
}

public enum class ConstraintHelperKind { GUIDELINE, BARRIER, GROUP }

public enum class BarrierDirection { START, END, TOP, BOTTOM, LEFT, RIGHT }

/** Guideline position: exactly one of begin/end/percent is normally set. */
public data class GuideSpec(
    public val beginDp: Float? = null,
    public val endDp: Float? = null,
    /** `layout_constraintGuide_percent`, `0f..1f`. */
    public val percent: Float? = null,
)

/**
 * ConstraintLayout helpers (`Guideline`, `Barrier`, `Group`). They occupy no
 * space of their own: a guideline/barrier is an anchor other children
 * constrain to, and a group propagates its visibility to [referencedIds].
 */
public data class ConstraintHelperNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val kind: ConstraintHelperKind,
    public val orientation: Orientation = Orientation.VERTICAL,
    public val guide: GuideSpec = GuideSpec(),
    public val barrierDirection: BarrierDirection = BarrierDirection.END,
    /** Ids from `app:constraint_referenced_ids`, in declared order. */
    public val referencedIds: List<String> = emptyList(),
) : UiNode {
    override val debugName: String get() = when (kind) {
        ConstraintHelperKind.GUIDELINE -> "Guideline"
        ConstraintHelperKind.BARRIER -> "Barrier"
        ConstraintHelperKind.GROUP -> "Group"
    }
}

/**
 * `ViewStub`: lazy-inflation placeholder. When the stubbed layout source is
 * available it is interpreted as the single child so the preview shows the
 * eventual content; otherwise the node stays an empty placeholder.
 */
public data class ViewStubNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** Layout name from `android:layout="@layout/..."`, when declared. */
    public val inflatedLayout: String? = null,
    /** Id the inflated root receives, from `android:inflatedId`. */
    public val inflatedId: String? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "ViewStub"
}

/** Depth-first walk including this node. */
public fun UiNode.walk(): Sequence<UiNode> = sequence {
    yield(this@walk)
    for (child in children) yieldAll(child.walk())
}

public fun UiNode.findById(id: String): UiNode? = walk().firstOrNull { it.id == id }

public fun UiNode.countNodes(): Int = walk().count()

// ---------------------------------------------------------------------------
// Relative / drawer / coordinator containers
// ---------------------------------------------------------------------------

/**
 * `RelativeLayout`: children carry [RelativeParams] in their
 * [LayoutParams.relative] and the layout engine resolves the sibling/parent
 * rules for real (dependency order, cycles broken and diagnosed at
 * interpretation time).
 */
public data class RelativeNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "RelativeLayout"
}

/**
 * `DrawerLayout`: the child with `layout_gravity="start"|"end"` is the
 * drawer, the rest is the main content. The drawer previews as an overlay
 * at its declared width. [openDrawer] comes from `tools:openDrawer`:
 * `null` shows every drawer as an overlay (preview convention so the drawer
 * content is visible), `"start"`/`"end"` shows only that side and parks the
 * other off-canvas, `"none"` parks all of them.
 */
public data class DrawerNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val openDrawer: String? = null,
    /** `app:scrimColor` shown over the main content behind an open drawer. */
    public val scrimColor: ColorValue? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "DrawerLayout"

    /** Children that are drawers (declared `layout_gravity` start/end). */
    public val drawerChildren: List<UiNode> get() = children.filter { it.isDrawerChild }

    /** Children that are main content (no drawer gravity). */
    public val mainChildren: List<UiNode> get() = children.filterNot { it.isDrawerChild }
}

/** `true` when this node's `layout_gravity` makes it a [DrawerNode] drawer. */
public val UiNode.isDrawerChild: Boolean
    get() = layoutParams.gravity?.horizontal.let {
        it == HorizontalAlignment.START || it == HorizontalAlignment.END
    } &&
        layoutParams.gravity?.vertical == VerticalAlignment.TOP

/** Which edge a drawer child attaches to: `"start"`, `"end"` or `null`. */
public val UiNode.drawerEdge: String?
    get() = when {
        !isDrawerChild -> null
        layoutParams.gravity?.horizontal == HorizontalAlignment.END -> "end"
        else -> "start"
    }

/**
 * `CoordinatorLayout`: children stack frame-style, `layout_anchor` children
 * are positioned against their anchor sibling by `layout_anchorGravity`,
 * and `layout_behavior` names are recorded in [CoordinatorParams]. Scroll
 * behaviors are not simulated — there is no scroll position at preview time.
 */
public data class CoordinatorNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** `app:statusBarBackground`, when declared as a color. */
    public val statusBarBackground: ColorValue? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "CoordinatorLayout"
}

/**
 * `CollapsingToolbarLayout` in its expanded state: children stack
 * frame-style (the pinned toolbar and the parallax backdrop coincide, as
 * they do before any scroll), the declared [title] and scrims are carried
 * for the renderer, and each child's `layout_collapseMode` is recorded in
 * [CoordinatorParams]. The collapse animation itself is not simulated.
 */
public data class CollapsingToolbarNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val title: String? = null,
    /** `app:contentScrim` color shown once collapsed, when declared. */
    public val contentScrim: ColorValue? = null,
    /** `app:statusBarScrim` color, when declared. */
    public val statusBarScrim: ColorValue? = null,
    public val scrimAnimationDurationMs: Int = 600,
    /** `app:expandedTitleGravity` as written, e.g. `bottom|start`. */
    public val expandedTitleGravity: Gravity? = null,
    override val children: List<UiNode> = emptyList(),
) : ContainerNode {
    override val debugName: String get() = "CollapsingToolbarLayout"
}

// ---------------------------------------------------------------------------
// Search / web / video leaves
// ---------------------------------------------------------------------------

/** `SearchView` / AppCompat `SearchView`: query field with its chrome props. */
public data class SearchViewNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val queryHint: String? = null,
    /** Initial query from `tools:query` (or `android:query`), when declared. */
    public val query: String = "",
    public val iconifiedByDefault: Boolean = true,
    public val submitButtonEnabled: Boolean = false,
    /** `android:maxWidth` cap for the expanded field, in dp; 0 = uncapped. */
    public val maxWidthDp: Float = 0f,
    public val style: TextStyleProps = TextStyleProps(),
) : UiNode {
    override val debugName: String get() = "SearchView"

    /** Collapsed to just the search icon (iconified and nothing typed). */
    public val isIconified: Boolean get() = iconifiedByDefault && query.isEmpty()
}

/**
 * `WebView` placeholder: web content needs a browser engine, so the node
 * carries the declared URL (`tools:url`, falling back to a URL-shaped
 * `android:src`) and the renderer draws browser chrome around it.
 */
public data class WebViewNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val url: String? = null,
    /** `android:initialScale` percent; 0 means the WebView default. */
    public val initialScale: Int = 0,
) : UiNode {
    override val debugName: String get() = "WebView"

    /** Host part of [url] for the address bar, or `null` when unknown. */
    public val host: String?
        get() = url?.substringAfter("://", "")?.substringBefore('/')?.substringBefore('?')
            ?.takeIf { it.isNotEmpty() }
}

/**
 * `VideoView` placeholder: playback needs a media engine, so the node
 * carries the declared source (`tools:src`/`android:src` as written) and
 * the renderer draws the video surface with transport controls.
 */
public data class VideoViewNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val source: String? = null,
) : UiNode {
    override val debugName: String get() = "VideoView"

    /** File name part of [source] for the surface label, when present. */
    public val sourceLabel: String?
        get() = source?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }
}

// ---------------------------------------------------------------------------
// Date / time pickers
// ---------------------------------------------------------------------------

/**
 * A calendar date with the arithmetic a picker preview needs (month
 * lengths, weekday of the 1st, week rows). Pure integer math, so results
 * are identical on every machine and no clock is consulted: a picker with
 * no declared date stays dateless instead of showing "today".
 */
public data class PreviewDate(
    public val year: Int,
    /** 1..12. */
    public val month: Int,
    /** 1..[daysInMonth]. */
    public val day: Int,
) {
    init {
        require(month in 1..12) { "month $month out of range" }
        require(day in 1..daysInMonth(year, month)) { "day $day out of range for $year-$month" }
    }

    public val daysInMonth: Int get() = daysInMonth(year, month)

    /** Weekday of this date, 1 = Sunday .. 7 = Saturday (Calendar style). */
    public val dayOfWeek: Int get() = weekdayOf(year, month, day)

    /** Weekday of the 1st of this month, 1 = Sunday .. 7 = Saturday. */
    public val firstWeekdayOfMonth: Int get() = weekdayOf(year, month, 1)

    /**
     * Week rows for a calendar grid whose first column is [firstDayOfWeek]
     * (1 = Sunday .. 7 = Saturday). Cells outside the month are `null`.
     */
    public fun weeks(firstDayOfWeek: Int = 1): List<List<Int?>> {
        val first = firstDayOfWeek.coerceIn(1, 7)
        val leadingBlanks = (firstWeekdayOfMonth - first + 7) % 7
        val cells = List<Int?>(leadingBlanks) { null } + (1..daysInMonth).toList()
        return cells.chunked(7).map { week -> week + List(7 - week.size) { null } }
    }

    /** `2026-12-31` form, for dumps and labels. */
    public fun toIsoString(): String = "%04d-%02d-%02d".format(java.util.Locale.ROOT, year, month, day)

    public companion object {
        public fun isLeapYear(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

        public fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 0
        }

        /** Sakamoto's algorithm; 1 = Sunday .. 7 = Saturday. */
        public fun weekdayOf(year: Int, month: Int, day: Int): Int {
            val offsets = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
            val adjustedYear = if (month < 3) year - 1 else year
            val sundayZero = (
                adjustedYear + adjustedYear / 4 - adjustedYear / 100 +
                    adjustedYear / 400 + offsets[month - 1] + day
                ) % 7
            return sundayZero + 1
        }

        /**
         * Parses the two date spellings layouts use: ISO `yyyy-MM-dd`
         * (`tools:date`) and Android's `MM/dd/yyyy` (`android:minDate`,
         * `CalendarView`'s `android:date`). `null` when unparseable or the
         * day does not exist in that month.
         */
        public fun parseOrNull(raw: String): PreviewDate? {
            val value = raw.trim()
            val iso = ISO_DATE.matchEntire(value)
            val us = US_DATE.matchEntire(value)
            val (year, month, day) = when {
                iso != null -> Triple(
                    iso.groupValues[1].toInt(),
                    iso.groupValues[2].toInt(),
                    iso.groupValues[3].toInt(),
                )
                us != null -> Triple(
                    us.groupValues[3].toInt(),
                    us.groupValues[1].toInt(),
                    us.groupValues[2].toInt(),
                )
                else -> return null
            }
            if (month !in 1..12 || day !in 1..daysInMonth(year, month)) return null
            return PreviewDate(year, month, day)
        }

        private val ISO_DATE = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")
        private val US_DATE = Regex("""(\d{1,2})/(\d{1,2})/(\d{4})""")
    }
}

public enum class DatePickerMode { CALENDAR, SPINNER }

/**
 * `DatePicker`: initial date from `tools:date`/`android:date` when declared
 * (otherwise dateless — the preview does not invent "today"), mode from
 * `android:datePickerMode`, bounds from `android:minDate`/`maxDate`.
 */
public data class DatePickerNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val date: PreviewDate? = null,
    public val mode: DatePickerMode = DatePickerMode.CALENDAR,
    public val minDate: PreviewDate? = null,
    public val maxDate: PreviewDate? = null,
    public val startYear: Int? = null,
    public val endYear: Int? = null,
    public val calendarViewShown: Boolean = true,
    public val spinnersShown: Boolean = true,
) : UiNode {
    override val debugName: String get() = "DatePicker"
}

public enum class TimePickerMode { CLOCK, SPINNER }

/**
 * `TimePicker`: initial time from `tools:time="HH:mm"` (or
 * `android:hour`/`android:minute`) when declared, mode from
 * `android:timePickerMode`, 24-hour display from `android:is24HourView`.
 */
public data class TimePickerNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    /** 0..23, or `null` when no initial time was declared. */
    public val hour: Int? = null,
    /** 0..59, or `null` when no initial time was declared. */
    public val minute: Int? = null,
    public val is24HourView: Boolean = false,
    public val mode: TimePickerMode = TimePickerMode.CLOCK,
) : UiNode {
    override val debugName: String get() = "TimePicker"

    /** Hour as shown on a 12-hour clock face (1..12), when declared. */
    public val hour12: Int? get() = hour?.let { ((it + 11) % 12) + 1 }

    /** `true` for PM, `false` for AM, `null` when no time was declared. */
    public val isPm: Boolean? get() = hour?.let { it >= 12 }

    /** `14:05` / `2:05 PM` label, or `null` when no time was declared. */
    public fun timeLabel(): String? {
        val h = hour ?: return null
        val m = minute ?: 0
        return if (is24HourView) {
            "%02d:%02d".format(java.util.Locale.ROOT, h, m)
        } else {
            "%d:%02d %s".format(java.util.Locale.ROOT, hour12, m, if (isPm == true) "PM" else "AM")
        }
    }
}

/**
 * `CalendarView`: month grid for the declared `android:date` (dateless
 * otherwise), first column from `android:firstDayOfWeek` (1 = Sunday).
 */
public data class CalendarViewNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val date: PreviewDate? = null,
    public val firstDayOfWeek: Int = 1,
    public val minDate: PreviewDate? = null,
    public val maxDate: PreviewDate? = null,
    public val showWeekNumber: Boolean = false,
) : UiNode {
    override val debugName: String get() = "CalendarView"
}

/**
 * `NumberPicker`: wheel over `[minValue, maxValue]`; the selected value
 * comes from `tools:value`/`android:value` and defaults to [minValue],
 * matching the widget. [wrapSelectorWheel] is `android:wrapSelectorWheel`.
 */
public data class NumberPickerNode(
    override val id: String? = null,
    override val common: CommonProps = CommonProps(),
    override val layoutParams: LayoutParams = LayoutParams.WRAP,
    override val span: SourceSpan? = null,
    public val minValue: Int = 0,
    public val maxValue: Int = 100,
    public val value: Int = 0,
    public val wrapSelectorWheel: Boolean = true,
) : UiNode {
    override val debugName: String get() = "NumberPicker"

    /**
     * The [count] values visible on the wheel centered on [value], wrapping
     * around the range when [wrapSelectorWheel] and clamping (with `null`
     * blanks past the ends) when not.
     */
    public fun visibleValues(count: Int = 5): List<Int?> {
        require(count > 0) { "count must be positive" }
        val range = maxValue - minValue + 1
        if (range <= 0) return List(count) { null }
        val half = count / 2
        return (-half until count - half).map { offset ->
            val candidate = value + offset
            when {
                candidate in minValue..maxValue -> candidate
                wrapSelectorWheel -> minValue + Math.floorMod(candidate - minValue, range)
                else -> null
            }
        }
    }
}

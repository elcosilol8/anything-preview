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
 * `RecyclerView` placeholder: adapter items are not inflated (they need code),
 * so the node carries the declared layout-manager properties and the
 * `tools:listitem` layout name when present. Legacy `ListView`/`GridView`
 * map here as a declared degradation ([RecyclerKind.LIST]/[RecyclerKind.GRID]).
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

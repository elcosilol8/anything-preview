package dev.rotalexdev.anything.preview.analysis.expansion

/*
 * Compose modifier and Android layout-attribute catalogs, used by the
 * Compose and layout rules to recognize APIs and value types.
 */

/**
 * What a Compose modifier affects; order between categories matters.
 */
public enum class ModifierCategory(public val label: String) {
    LAYOUT("layout"),
    DRAW("draw"),
    INPUT("input"),
    SEMANTICS("semantics"),
    OTHER("other"),
}

/**
 * One Compose modifier from the catalog.
 */
public data class ModifierInfo(public val name: String, public val category: ModifierCategory)

/**
 * Modifier catalog chunk 1 of 3.
 */
internal object ModifierCatalogChunk1 {
    public val entries: List<ModifierInfo> = listOf(
        ModifierInfo(
            name = "padding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "size",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "width",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "height",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "fillMaxSize",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "fillMaxWidth",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "fillMaxHeight",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "wrapContentSize",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "wrapContentWidth",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "wrapContentHeight",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "requiredSize",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "requiredWidth",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "requiredHeight",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "sizeIn",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "widthIn",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "heightIn",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "aspectRatio",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "offset",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "absoluteOffset",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "align",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "alignBy",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "alignByBaseline",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "weight",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "layout",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "onSizeChanged",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "onGloballyPositioned",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "onPlaced",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "background",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "border",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "clip",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "shadow",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "alpha",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "graphicsLayer",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "drawBehind",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "drawWithContent",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "drawWithCache",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "blur",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "clickable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "combinedClickable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "selectable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "toggleable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "draggable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "scrollable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "verticalScroll",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "horizontalScroll",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "nestedScroll",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "pointerInput",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "hoverable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "focusable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "focusTarget",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "focusRequester",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "onFocusChanged",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "semantics",
            category = ModifierCategory.SEMANTICS,
        ),
        ModifierInfo(
            name = "clearAndSetSemantics",
            category = ModifierCategory.SEMANTICS,
        ),
        ModifierInfo(
            name = "contentDescription",
            category = ModifierCategory.SEMANTICS,
        ),
        ModifierInfo(
            name = "testTag",
            category = ModifierCategory.SEMANTICS,
        ),
        ModifierInfo(
            name = "progressSemantics",
            category = ModifierCategory.SEMANTICS,
        ),
        ModifierInfo(
            name = "invisibleToUser",
            category = ModifierCategory.SEMANTICS,
        ),
        ModifierInfo(
            name = "animateContentSize",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "animateItemPlacement",
            category = ModifierCategory.LAYOUT,
        ),
    )
}

/**
 * Modifier catalog chunk 2 of 3.
 */
internal object ModifierCatalogChunk2 {
    public val entries: List<ModifierInfo> = listOf(
        ModifierInfo(
            name = "sharedElement",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "sharedBounds",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "windowInsetsPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "statusBarsPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "navigationBarsPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "imePadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "systemBarsPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "safeDrawingPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "safeGesturesPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "safeContentPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "displayCutoutPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "captionBarPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "mandatorySystemGesturesPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "waterfallPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "consumeWindowInsets",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "zIndex",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "rotate",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "scale",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "translate",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "transformable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "detectTapGestures",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "detectDragGestures",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "detectTransformGestures",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "swipeable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "anchoredDraggable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "pullToRefresh",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "indication",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "interactionSource",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "minimumInteractiveComponentSize",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "defaultMinSize",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "intrinsicWidth",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "intrinsicHeight",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "fillParentMaxSize",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "fillParentMaxWidth",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "fillParentMaxHeight",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "alignParent",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "layoutId",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "constrainAs",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "constrainWidth",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "constrainHeight",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "bias",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "chain",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "barrier",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "guideline",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createGuidelineFromStart",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createGuidelineFromEnd",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createGuidelineFromTop",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createGuidelineFromBottom",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createBarrier",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createHorizontalChain",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createVerticalChain",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createRef",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "createRefs",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "onPreviewKeyEvent",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "onKeyEvent",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "onRotaryScrollEvent",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "rotaryScrollable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "focusGroup",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "focusProperties",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "bringIntoViewRequester",
            category = ModifierCategory.LAYOUT,
        ),
    )
}

/**
 * Modifier catalog chunk 3 of 3.
 */
internal object ModifierCatalogChunk3 {
    public val entries: List<ModifierInfo> = listOf(
        ModifierInfo(
            name = "recomposeHighlighter",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "debugInspectorInfo",
            category = ModifierCategory.OTHER,
        ),
        ModifierInfo(
            name = "then",
            category = ModifierCategory.OTHER,
        ),
        ModifierInfo(
            name = "composed",
            category = ModifierCategory.OTHER,
        ),
        ModifierInfo(
            name = "modifierLocalProvider",
            category = ModifierCategory.OTHER,
        ),
        ModifierInfo(
            name = "onVisibilityChanged",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "onFirstVisible",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "onLayoutRectChanged",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "clipToBounds",
            category = ModifierCategory.DRAW,
        ),
        ModifierInfo(
            name = "clipToPadding",
            category = ModifierCategory.LAYOUT,
        ),
        ModifierInfo(
            name = "overscroll",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "mouseClickable",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "contextClick",
            category = ModifierCategory.INPUT,
        ),
        ModifierInfo(
            name = "rightClick",
            category = ModifierCategory.INPUT,
        ),
    )
}

/**
 * Lookup over the Compose modifier catalog.
 */
public object ModifierCatalog {
    public val entries: List<ModifierInfo> =
        ModifierCatalogChunk1.entries +
            ModifierCatalogChunk2.entries +
            ModifierCatalogChunk3.entries

    private val byName: Map<String, ModifierInfo> =
        entries.associateBy { it.name }

    public val size: Int get() = entries.size

    public fun find(name: String): ModifierInfo? = byName[name]

    public fun isKnown(name: String): Boolean = name in byName

    public fun categoryOf(name: String): ModifierCategory? = byName[name]?.category

    public fun inCategory(category: ModifierCategory): List<ModifierInfo> = entries.filter { it.category == category }

    /** Modifier names in a chain expression like `Modifier.padding(8.dp).clickable {}`. */
    public fun chainIn(expression: String): List<String> = Regex("""\.([A-Za-z_]\w*)\s*\(""")
        .findAll(expression)
        .map { it.groupValues[1] }
        .filter { isKnown(it) }
        .toList()
}

/**
 * One Android layout attribute: where it applies and what value it takes.
 */
public data class LayoutAttrInfo(public val name: String, public val appliesTo: String, public val valueType: String) {
    public val isDimension: Boolean get() = valueType == "dimension"

    public val isReference: Boolean get() = valueType == "reference"

    public val isConstraint: Boolean get() = appliesTo == "constraint"

    public val isRelative: Boolean get() = appliesTo == "relative"
}

/**
 * Layout attribute catalog chunk 1 of 4.
 */
internal object LayoutAttrChunk1 {
    public val entries: List<LayoutAttrInfo> = listOf(
        LayoutAttrInfo(
            name = "layout_width",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_height",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_margin",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_marginStart",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_marginEnd",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_marginTop",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_marginBottom",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_marginLeft",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_marginRight",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_gravity",
            appliesTo = "all",
            valueType = "gravity",
        ),
        LayoutAttrInfo(
            name = "layout_weight",
            appliesTo = "linear",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "layout_x",
            appliesTo = "absolute",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_y",
            appliesTo = "absolute",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_alignParentTop",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_alignParentBottom",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_alignParentStart",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_alignParentEnd",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_alignParentLeft",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_alignParentRight",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_centerInParent",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_centerHorizontal",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_centerVertical",
            appliesTo = "relative",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layout_below",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_above",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_toStartOf",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_toEndOf",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_toLeftOf",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_toRightOf",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_alignStart",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_alignEnd",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_alignTop",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_alignBottom",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_alignBaseline",
            appliesTo = "relative",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintStart_toStartOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintStart_toEndOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintEnd_toStartOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintEnd_toEndOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintTop_toTopOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintTop_toBottomOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintBottom_toTopOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintBottom_toBottomOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintBaseline_toBaselineOf",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintHorizontal_bias",
            appliesTo = "constraint",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "layout_constraintVertical_bias",
            appliesTo = "constraint",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "layout_constraintWidth_percent",
            appliesTo = "constraint",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "layout_constraintHeight_percent",
            appliesTo = "constraint",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "layout_constraintDimensionRatio",
            appliesTo = "constraint",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "layout_constraintCircle",
            appliesTo = "constraint",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "layout_constraintCircleRadius",
            appliesTo = "constraint",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_constraintCircleAngle",
            appliesTo = "constraint",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "layout_editor_absoluteX",
            appliesTo = "constraint",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "layout_editor_absoluteY",
            appliesTo = "constraint",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "id",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "visibility",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "alpha",
            appliesTo = "all",
            valueType = "float",
        ),
    )
}

/**
 * Layout attribute catalog chunk 2 of 4.
 */
internal object LayoutAttrChunk2 {
    public val entries: List<LayoutAttrInfo> = listOf(
        LayoutAttrInfo(
            name = "background",
            appliesTo = "all",
            valueType = "drawable",
        ),
        LayoutAttrInfo(
            name = "foreground",
            appliesTo = "all",
            valueType = "drawable",
        ),
        LayoutAttrInfo(
            name = "padding",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "paddingStart",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "paddingEnd",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "paddingTop",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "paddingBottom",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "paddingLeft",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "paddingRight",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "minWidth",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "minHeight",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "maxWidth",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "maxHeight",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "clickable",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "focusable",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "focusableInTouchMode",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "enabled",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "selected",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "checked",
            appliesTo = "checkable",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "contentDescription",
            appliesTo = "all",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "importantForAccessibility",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "labelFor",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "accessibilityTraversalBefore",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "accessibilityTraversalAfter",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "screenReaderFocusable",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "accessibilityHeading",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "accessibilityLiveRegion",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "tooltipText",
            appliesTo = "all",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "text",
            appliesTo = "text",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "textSize",
            appliesTo = "text",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "textColor",
            appliesTo = "text",
            valueType = "color",
        ),
        LayoutAttrInfo(
            name = "textStyle",
            appliesTo = "text",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "textAlignment",
            appliesTo = "text",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "textDirection",
            appliesTo = "text",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "typeface",
            appliesTo = "text",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "fontFamily",
            appliesTo = "text",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "lineSpacingExtra",
            appliesTo = "text",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "lineSpacingMultiplier",
            appliesTo = "text",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "letterSpacing",
            appliesTo = "text",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "maxLines",
            appliesTo = "text",
            valueType = "integer",
        ),
        LayoutAttrInfo(
            name = "minLines",
            appliesTo = "text",
            valueType = "integer",
        ),
        LayoutAttrInfo(
            name = "lines",
            appliesTo = "text",
            valueType = "integer",
        ),
        LayoutAttrInfo(
            name = "ellipsize",
            appliesTo = "text",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "singleLine",
            appliesTo = "text",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "hint",
            appliesTo = "text",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "textColorHint",
            appliesTo = "text",
            valueType = "color",
        ),
        LayoutAttrInfo(
            name = "inputType",
            appliesTo = "text",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "imeOptions",
            appliesTo = "text",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "digits",
            appliesTo = "text",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "password",
            appliesTo = "text",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "autoLink",
            appliesTo = "text",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "linksClickable",
            appliesTo = "text",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "selectable",
            appliesTo = "text",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "textIsSelectable",
            appliesTo = "text",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "drawableStart",
            appliesTo = "text",
            valueType = "drawable",
        ),
    )
}

/**
 * Layout attribute catalog chunk 3 of 4.
 */
internal object LayoutAttrChunk3 {
    public val entries: List<LayoutAttrInfo> = listOf(
        LayoutAttrInfo(
            name = "drawableEnd",
            appliesTo = "text",
            valueType = "drawable",
        ),
        LayoutAttrInfo(
            name = "drawableTop",
            appliesTo = "text",
            valueType = "drawable",
        ),
        LayoutAttrInfo(
            name = "drawableBottom",
            appliesTo = "text",
            valueType = "drawable",
        ),
        LayoutAttrInfo(
            name = "drawablePadding",
            appliesTo = "text",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "compoundDrawablePadding",
            appliesTo = "text",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "src",
            appliesTo = "image",
            valueType = "drawable",
        ),
        LayoutAttrInfo(
            name = "scaleType",
            appliesTo = "image",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "adjustViewBounds",
            appliesTo = "image",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "tint",
            appliesTo = "image",
            valueType = "color",
        ),
        LayoutAttrInfo(
            name = "cropToPadding",
            appliesTo = "image",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "orientation",
            appliesTo = "linear",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "gravity",
            appliesTo = "all",
            valueType = "gravity",
        ),
        LayoutAttrInfo(
            name = "weightSum",
            appliesTo = "linear",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "baselineAligned",
            appliesTo = "linear",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "divider",
            appliesTo = "linear",
            valueType = "drawable",
        ),
        LayoutAttrInfo(
            name = "showDividers",
            appliesTo = "linear",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "dividerPadding",
            appliesTo = "linear",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "measureWithLargestChild",
            appliesTo = "linear",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "columnCount",
            appliesTo = "grid",
            valueType = "integer",
        ),
        LayoutAttrInfo(
            name = "rowCount",
            appliesTo = "grid",
            valueType = "integer",
        ),
        LayoutAttrInfo(
            name = "numColumns",
            appliesTo = "grid",
            valueType = "integer",
        ),
        LayoutAttrInfo(
            name = "horizontalSpacing",
            appliesTo = "grid",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "verticalSpacing",
            appliesTo = "grid",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "stretchMode",
            appliesTo = "grid",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "columnWidth",
            appliesTo = "grid",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "scrollbars",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "scrollbarStyle",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "fadingEdge",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "requiresFadingEdge",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "overScrollMode",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "nestedScrollingEnabled",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "clipChildren",
            appliesTo = "group",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "clipToPadding",
            appliesTo = "group",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "descendantFocusability",
            appliesTo = "group",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "addStatesFromChildren",
            appliesTo = "group",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "animateLayoutChanges",
            appliesTo = "group",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layoutAnimation",
            appliesTo = "group",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "persistentDrawingCache",
            appliesTo = "group",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "splitMotionEvents",
            appliesTo = "group",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "motionEventSplittingEnabled",
            appliesTo = "group",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "alwaysDrawnWithCache",
            appliesTo = "group",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "childrenDrawingOrderEnabled",
            appliesTo = "group",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "transitionName",
            appliesTo = "all",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "elevation",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "translationX",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "translationY",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "translationZ",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "rotation",
            appliesTo = "all",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "rotationX",
            appliesTo = "all",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "rotationY",
            appliesTo = "all",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "scaleX",
            appliesTo = "all",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "scaleY",
            appliesTo = "all",
            valueType = "float",
        ),
        LayoutAttrInfo(
            name = "pivotX",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "pivotY",
            appliesTo = "all",
            valueType = "dimension",
        ),
        LayoutAttrInfo(
            name = "stateListAnimator",
            appliesTo = "all",
            valueType = "reference",
        ),
    )
}

/**
 * Layout attribute catalog chunk 4 of 4.
 */
internal object LayoutAttrChunk4 {
    public val entries: List<LayoutAttrInfo> = listOf(
        LayoutAttrInfo(
            name = "outlineProvider",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "backgroundTint",
            appliesTo = "all",
            valueType = "color",
        ),
        LayoutAttrInfo(
            name = "foregroundTint",
            appliesTo = "all",
            valueType = "color",
        ),
        LayoutAttrInfo(
            name = "tintMode",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "contextClickable",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "hapticFeedbackEnabled",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "soundEffectsEnabled",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "keepScreenOn",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "filterTouchesWhenObscured",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "nextFocusDown",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "nextFocusUp",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "nextFocusLeft",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "nextFocusRight",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "nextFocusForward",
            appliesTo = "all",
            valueType = "reference",
        ),
        LayoutAttrInfo(
            name = "onClick",
            appliesTo = "all",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "tag",
            appliesTo = "all",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "saveEnabled",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "duplicateParentState",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "accessibilityPaneTitle",
            appliesTo = "all",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "accessibilityTraversalGroup",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "accessibilityDataSensitive",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "autofillHints",
            appliesTo = "all",
            valueType = "string",
        ),
        LayoutAttrInfo(
            name = "importantForAutofill",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "isScrollContainer",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "scrollIndicators",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "keyboardNavigationCluster",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "focusedByDefault",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "defaultFocusHighlightEnabled",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "forceDarkAllowed",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "scrollCaptureHint",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "preferKeepClear",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "windowInsets",
            appliesTo = "all",
            valueType = "enum",
        ),
        LayoutAttrInfo(
            name = "fitsSystemWindows",
            appliesTo = "all",
            valueType = "boolean",
        ),
        LayoutAttrInfo(
            name = "layoutInDisplayCutoutMode",
            appliesTo = "all",
            valueType = "enum",
        ),
    )
}

/**
 * Lookup over the layout attribute catalog. Names are local (no android: prefix).
 */
public object LayoutAttrCatalog {
    public val entries: List<LayoutAttrInfo> =
        LayoutAttrChunk1.entries +
            LayoutAttrChunk2.entries +
            LayoutAttrChunk3.entries +
            LayoutAttrChunk4.entries

    private val byName: Map<String, LayoutAttrInfo> =
        entries.associateBy { it.name }

    public val size: Int get() = entries.size

    public fun find(name: String): LayoutAttrInfo? = byName[name.substringAfterLast(':')]

    public fun isKnown(name: String): Boolean = find(name) != null

    public fun dimensionAttrs(): List<LayoutAttrInfo> = entries.filter { it.isDimension }

    public fun constraintAttrs(): List<LayoutAttrInfo> = entries.filter { it.isConstraint }
}

package dev.rotalexdev.anything.preview.compose

/*
 * Lane B — original, self-contained Compose-preview interpreter.
 *
 * Everything in this package was written from scratch for this project:
 * the lexer, parser, evaluator and the [UiNode] intermediate representation
 * below are our own design and depend on nothing outside the Kotlin
 * standard library. No third-party (GPL or otherwise) code was copied,
 * translated or adapted; the only thing mirrored is the *surface syntax*
 * of Jetpack Compose source snippets that users type into a preview
 * (component names such as `Column` / `Text` and `Modifier` chains),
 * which is an input format, not an implementation.
 *
 * The IR is deliberately renderer-agnostic: a node tree plus an ordered
 * list of [ModifierSpec]s is everything a renderer (canvas, HTML, native
 * view, golden-file dump) needs, and nothing in it assumes a platform.
 */

// ---------------------------------------------------------------------------
// Scalar value types carried by the IR
// ---------------------------------------------------------------------------

/** Density-independent pixel amount, as written `16.dp` in source. */
@JvmInline
public value class Dp(public val value: Double) : Comparable<Dp> {
    override fun compareTo(other: Dp): Int = value.compareTo(other.value)
    public operator fun plus(other: Dp): Dp = Dp(value + other.value)
    public operator fun minus(other: Dp): Dp = Dp(value - other.value)
    public operator fun times(factor: Double): Dp = Dp(value * factor)
    public operator fun div(factor: Double): Dp = Dp(value / factor)
    override fun toString(): String = "${formatNumber(value)}.dp"

    public companion object {
        public val Zero: Dp = Dp(0.0)
    }
}

/** Scale-independent pixel amount (font sizes), as written `18.sp`. */
@JvmInline
public value class Sp(public val value: Double) : Comparable<Sp> {
    override fun compareTo(other: Sp): Int = value.compareTo(other.value)
    public operator fun plus(other: Sp): Sp = Sp(value + other.value)
    public operator fun minus(other: Sp): Sp = Sp(value - other.value)
    public operator fun times(factor: Double): Sp = Sp(value * factor)
    override fun toString(): String = "${formatNumber(value)}.sp"

    public companion object {
        public val Zero: Sp = Sp(0.0)
    }
}

public val Int.dp: Dp get() = Dp(toDouble())
public val Double.dp: Dp get() = Dp(this)
public val Float.dp: Dp get() = Dp(toDouble())
public val Int.sp: Sp get() = Sp(toDouble())
public val Double.sp: Sp get() = Sp(this)
public val Float.sp: Sp get() = Sp(toDouble())

/**
 * An ARGB color. [name] preserves a symbolic origin such as `Color.Red`
 * or `MaterialTheme.colorScheme.primary` when the source used one, so a
 * renderer/theme can still resolve it; [argb] is the best-known value
 * (opaque black for purely symbolic colors).
 */
public data class ColorValue(public val argb: Long, public val name: String? = null) {
    public val alpha: Int get() = ((argb shr 24) and 0xFF).toInt()
    public val red: Int get() = ((argb shr 16) and 0xFF).toInt()
    public val green: Int get() = ((argb shr 8) and 0xFF).toInt()
    public val blue: Int get() = (argb and 0xFF).toInt()

    /** `#AARRGGBB`, always eight uppercase hex digits. */
    public fun toHex(): String = "#" + (argb and 0xFFFF_FFFFL).toString(16).uppercase().padStart(8, '0')

    override fun toString(): String = name ?: toHex()

    public companion object {
        public fun rgb(red: Int, green: Int, blue: Int): ColorValue = ColorValue(
            0xFF00_0000L or (red.coerceIn(0, 255).toLong() shl 16) or
                (green.coerceIn(0, 255).toLong() shl 8) or blue.coerceIn(0, 255).toLong(),
        )

        /** Well-known `Color.<Name>` constants of the Compose surface syntax. */
        public val NAMED: Map<String, ColorValue> = linkedMapOf(
            "Black" to ColorValue(0xFF00_0000L, "Color.Black"),
            "White" to ColorValue(0xFFFF_FFFFL, "Color.White"),
            "Red" to ColorValue(0xFFFF_0000L, "Color.Red"),
            "Green" to ColorValue(0xFF00_FF00L, "Color.Green"),
            "Blue" to ColorValue(0xFF00_00FFL, "Color.Blue"),
            "Yellow" to ColorValue(0xFFFF_FF00L, "Color.Yellow"),
            "Cyan" to ColorValue(0xFF00_FFFFL, "Color.Cyan"),
            "Magenta" to ColorValue(0xFFFF_00FFL, "Color.Magenta"),
            "Gray" to ColorValue(0xFF88_8888L, "Color.Gray"),
            "LightGray" to ColorValue(0xFFCC_CCCCL, "Color.LightGray"),
            "DarkGray" to ColorValue(0xFF44_4444L, "Color.DarkGray"),
            "Transparent" to ColorValue(0x0000_0000L, "Color.Transparent"),
            "Unspecified" to ColorValue(0x0000_0000L, "Color.Unspecified"),
        )
    }
}

/** Horizontal/vertical alignment tokens (`Alignment.CenterHorizontally`, …). */
public enum class AlignmentToken {
    Start,
    Center,
    End,
    Top,
    Bottom,
    CenterHorizontally,
    CenterVertically,
    TopStart,
    TopCenter,
    TopEnd,
    CenterStart,
    CenterEnd,
    BottomStart,
    BottomCenter,
    BottomEnd,
    ;

    public companion object {
        public fun fromName(name: String): AlignmentToken? = entries.firstOrNull { it.name == name }
    }
}

/** Arrangement tokens (`Arrangement.SpaceBetween`, `Arrangement.spacedBy(8.dp)`, …). */
public sealed interface ArrangementToken {
    public data object Start : ArrangementToken
    public data object End : ArrangementToken
    public data object Top : ArrangementToken
    public data object Bottom : ArrangementToken
    public data object Center : ArrangementToken
    public data object SpaceBetween : ArrangementToken
    public data object SpaceAround : ArrangementToken
    public data object SpaceEvenly : ArrangementToken
    public data class SpacedBy(public val space: Dp) : ArrangementToken

    /** Any other `Arrangement.<Name>` we keep verbatim instead of dropping. */
    public data class Named(public val name: String) : ArrangementToken

    public companion object {
        public fun fromName(name: String): ArrangementToken = when (name) {
            "Start" -> Start
            "End" -> End
            "Top" -> Top
            "Bottom" -> Bottom
            "Center" -> Center
            "SpaceBetween" -> SpaceBetween
            "SpaceAround" -> SpaceAround
            "SpaceEvenly" -> SpaceEvenly
            else -> Named(name)
        }
    }
}

public enum class FontWeightToken {
    Thin,
    ExtraLight,
    Light,
    Normal,
    Medium,
    SemiBold,
    Bold,
    ExtraBold,
    Black,
    ;

    public companion object {
        public fun fromName(name: String): FontWeightToken? = entries.firstOrNull { it.name == name }
    }
}

public enum class TextAlignToken {
    Left,
    Right,
    Center,
    Justify,
    Start,
    End,
    ;

    public companion object {
        public fun fromName(name: String): TextAlignToken? = entries.firstOrNull { it.name == name }
    }
}

// ---------------------------------------------------------------------------
// Generic property values (for props we keep but do not type individually)
// ---------------------------------------------------------------------------

/** A typed, renderer-friendly property value attached to a node. */
public sealed interface PropValue {
    public data class Str(public val value: String) : PropValue
    public data class Num(public val value: Double) : PropValue
    public data class Bool(public val value: Boolean) : PropValue
    public data class DpVal(public val value: Dp) : PropValue
    public data class SpVal(public val value: Sp) : PropValue
    public data class ColorVal(public val value: ColorValue) : PropValue

    /** A dotted enum/constant path, e.g. `Icons.Default.Add`. */
    public data class EnumVal(public val path: String) : PropValue
    public data class ListVal(public val values: List<PropValue>) : PropValue
    public data object Null : PropValue

    /** Deterministic one-line rendering, used by dumps and goldens. */
    public fun render(): String = when (this) {
        is Str -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
        is Num -> formatNumber(value)
        is Bool -> value.toString()
        is DpVal -> value.toString()
        is SpVal -> value.toString()
        is ColorVal -> value.toString()
        is EnumVal -> path
        is ListVal -> values.joinToString(prefix = "[", postfix = "]") { it.render() }
        Null -> "null"
    }
}

/** `16` rather than `16.0`; `0.5` stays `0.5`. Locale-independent. */
internal fun formatNumber(value: Double): String = when {
    value.isNaN() -> "NaN"
    value.isInfinite() -> if (value > 0) "Infinity" else "-Infinity"
    value == value.toLong().toDouble() && kotlin.math.abs(value) < 1e15 -> value.toLong().toString()
    else -> value.toString()
}

// ---------------------------------------------------------------------------
// Modifiers — ordered; chain order is semantic (padding before background
// paints differently from background before padding), so we never sort.
// ---------------------------------------------------------------------------

public sealed interface ModifierSpec {
    public data class Padding(
        public val start: Dp = Dp.Zero,
        public val top: Dp = Dp.Zero,
        public val end: Dp = Dp.Zero,
        public val bottom: Dp = Dp.Zero,
    ) : ModifierSpec {
        public constructor(all: Dp) : this(all, all, all, all)
    }

    public data class Background(public val color: ColorValue, public val shape: String? = null) : ModifierSpec
    public data class FillMaxSize(public val fraction: Double = 1.0) : ModifierSpec
    public data class FillMaxWidth(public val fraction: Double = 1.0) : ModifierSpec
    public data class FillMaxHeight(public val fraction: Double = 1.0) : ModifierSpec
    public data class Width(public val width: Dp) : ModifierSpec
    public data class Height(public val height: Dp) : ModifierSpec
    public data class Size(public val width: Dp, public val height: Dp) : ModifierSpec
    public data class RequiredWidth(public val width: Dp) : ModifierSpec
    public data class RequiredHeight(public val height: Dp) : ModifierSpec
    public data class RequiredSize(public val width: Dp, public val height: Dp) : ModifierSpec
    public data class Weight(public val weight: Double, public val fill: Boolean = true) : ModifierSpec
    public data class Border(public val width: Dp, public val color: ColorValue, public val shape: String? = null) :
        ModifierSpec
    public data class Clip(public val shape: String) : ModifierSpec
    public data class Alpha(public val alpha: Double) : ModifierSpec
    public data class Offset(public val x: Dp = Dp.Zero, public val y: Dp = Dp.Zero) : ModifierSpec
    public data class AspectRatio(public val ratio: Double) : ModifierSpec
    public data class Align(public val alignment: AlignmentToken) : ModifierSpec
    public data object WrapContentSize : ModifierSpec
    public data object WrapContentWidth : ModifierSpec
    public data object WrapContentHeight : ModifierSpec
    public data class WidthIn(public val min: Dp? = null, public val max: Dp? = null) : ModifierSpec
    public data class HeightIn(public val min: Dp? = null, public val max: Dp? = null) : ModifierSpec
    public data class SizeIn(
        public val minWidth: Dp? = null,
        public val minHeight: Dp? = null,
        public val maxWidth: Dp? = null,
        public val maxHeight: Dp? = null,
    ) : ModifierSpec
    public data class DefaultMinSize(public val minWidth: Dp? = null, public val minHeight: Dp? = null) : ModifierSpec

    /** `verticalScroll` ([vertical] true) or `horizontalScroll`. */
    public data class Scroll(public val vertical: Boolean, public val reverseScrolling: Boolean = false) : ModifierSpec
    public data class Shadow(public val elevation: Dp, public val shape: String? = null) : ModifierSpec
    public data class Rotate(public val degrees: Double) : ModifierSpec
    public data class Scale(public val scaleX: Double, public val scaleY: Double) : ModifierSpec

    /** Numeric `graphicsLayer` properties (`alpha`, `rotationZ`, `scaleX`, …). */
    public data class GraphicsLayer(public val properties: Map<String, Double> = emptyMap()) : ModifierSpec
    public data class ZIndex(public val zIndex: Double) : ModifierSpec

    /**
     * Semantics captured from source. [contentDescription] is typed;
     * [properties] keeps the other assigned names (`role`, `stateDescription`,
     * …) rendered as written, in source order.
     */
    public data class Semantics(
        public val contentDescription: String? = null,
        public val properties: Map<String, String> = emptyMap(),
    ) : ModifierSpec

    /** `clearAndSetSemantics { … }`: replaces the subtree semantics. */
    public data class ClearAndSetSemantics(
        public val contentDescription: String? = null,
        public val properties: Map<String, String> = emptyMap(),
    ) : ModifierSpec
    public data class TestTag(public val tag: String) : ModifierSpec

    /** Degraded: the callback is not invoked in a static preview. */
    public data object OnSizeChanged : ModifierSpec

    /** Degraded: the callback is not invoked in a static preview. */
    public data object OnGloballyPositioned : ModifierSpec
    public data object AnimateContentSize : ModifierSpec
    public data class CombinedClickable(public val actionId: String) : ModifierSpec
    public data class Selectable(public val actionId: String, public val selected: Boolean) : ModifierSpec
    public data class Toggleable(public val actionId: String, public val value: Boolean) : ModifierSpec

    /** `triStateToggleable(state = ToggleableState.On, onClick = …)`, dispatchable. */
    public data class TriStateToggleable(public val actionId: String, public val state: String) : ModifierSpec
    public data object SelectableGroup : ModifierSpec

    /** `progressSemantics(value = 0.5f)`; [value] is null for the indeterminate form. */
    public data class ProgressSemantics(public val value: Double? = null) : ModifierSpec

    /** Degraded: drag gestures are not simulated; [orientation] is kept. */
    public data class Draggable(public val orientation: String) : ModifierSpec

    /** Degraded: anchor dragging is not simulated; [orientation] is kept. */
    public data class AnchoredDraggable(public val orientation: String) : ModifierSpec

    /** Degraded: nested-scroll connection is registered, not simulated. */
    public data object NestedScroll : ModifierSpec
    public data object Focusable : ModifierSpec

    /** `focusProperties { canFocus = false; … }`, assignments kept verbatim. */
    public data class FocusProperties(public val properties: Map<String, String> = emptyMap()) : ModifierSpec
    public data object FocusRequester : ModifierSpec

    /** Degraded: the callback is not invoked in a static preview. */
    public data object OnFocusChanged : ModifierSpec

    /** Degraded: key events are not simulated in a static preview. */
    public data object OnPreviewKeyEvent : ModifierSpec

    /** Degraded: hover is not simulated; the interaction source is registered. */
    public data object Hoverable : ModifierSpec

    /** Degraded: bring-into-view requests are not simulated in a static preview. */
    public data object BringIntoViewRequester : ModifierSpec

    /**
     * `windowInsetsPadding(WindowInsets.statusBars)` and the dedicated
     * `statusBarsPadding()` / `navigationBarsPadding()` / `imePadding()` /
     * `safeDrawingPadding()` forms; [name] is the source form, [insets]
     * the inset set when written explicitly.
     */
    public data class WindowInsetsPadding(public val name: String, public val insets: String? = null) : ModifierSpec
    public data class Blur(public val radius: Dp) : ModifierSpec

    /**
     * Custom drawing recorded at evaluation time: the lambda ran against
     * the declared canvas space and [commands] is what it drew (see
     * Draw.kt). A renderer replays them behind the content.
     */
    public data class DrawBehind(public val commands: List<DrawCommand> = emptyList()) : ModifierSpec

    /**
     * Like [DrawBehind], but [commands] may contain [DrawCommand.Content]
     * marking where the wrapped content paints.
     */
    public data class DrawWithContent(public val commands: List<DrawCommand> = emptyList()) : ModifierSpec

    /**
     * `drawWithCache { onDrawBehind { … } }`: the cache lambda ran once
     * and the recorded [commands] are what its draw block drew.
     */
    public data class DrawWithCache(public val commands: List<DrawCommand> = emptyList()) : ModifierSpec

    /** Degraded: pointer gestures are not simulated in a static preview. */
    public data object PointerInput : ModifierSpec

    /** Degraded: custom measurement is not executed in a static preview. */
    public data object Layout : ModifierSpec

    /**
     * A click handler captured from source. [actionId] is stable for a
     * given tree shape (`click@0/2` from a `Button`, `click#3` from a
     * `Modifier.clickable`), so a session can dispatch it later.
     */
    public data class Clickable(public val actionId: String) : ModifierSpec

    /** An unrecognised modifier kept verbatim under the lenient policy. */
    public data class Generic(public val name: String, public val args: List<PropValue> = emptyList()) : ModifierSpec

    /** Deterministic one-line rendering, e.g. `padding(16.dp)`. */
    public fun render(): String = when (this) {
        is Padding ->
            if (start == top && top == end && end == bottom) {
                "padding($start)"
            } else {
                "padding(start=$start, top=$top, end=$end, bottom=$bottom)"
            }
        is Background -> "background($color" + (shape?.let { ", shape=$it" } ?: "") + ")"
        is FillMaxSize -> if (fraction == 1.0) "fillMaxSize()" else "fillMaxSize(${formatNumber(fraction)})"
        is FillMaxWidth -> if (fraction == 1.0) "fillMaxWidth()" else "fillMaxWidth(${formatNumber(fraction)})"
        is FillMaxHeight -> if (fraction == 1.0) "fillMaxHeight()" else "fillMaxHeight(${formatNumber(fraction)})"
        is Width -> "width($width)"
        is Height -> "height($height)"
        is Size -> "size($width, $height)"
        is RequiredWidth -> "requiredWidth($width)"
        is RequiredHeight -> "requiredHeight($height)"
        is RequiredSize -> "requiredSize($width, $height)"
        is Weight -> "weight(${formatNumber(weight)}" + (if (fill) "" else ", fill=false") + ")"
        is Border -> "border($width, $color" + (shape?.let { ", shape=$it" } ?: "") + ")"
        is Clip -> "clip($shape)"
        is Alpha -> "alpha(${formatNumber(alpha)})"
        is Offset -> "offset(x=$x, y=$y)"
        is AspectRatio -> "aspectRatio(${formatNumber(ratio)})"
        is Align -> "align(Alignment.${alignment.name})"
        WrapContentSize -> "wrapContentSize()"
        WrapContentWidth -> "wrapContentWidth()"
        WrapContentHeight -> "wrapContentHeight()"
        is WidthIn -> "widthIn(min=$min, max=$max)"
        is HeightIn -> "heightIn(min=$min, max=$max)"
        is SizeIn -> "sizeIn(minWidth=$minWidth, minHeight=$minHeight, maxWidth=$maxWidth, maxHeight=$maxHeight)"
        is DefaultMinSize -> "defaultMinSize(minWidth=$minWidth, minHeight=$minHeight)"
        is Scroll -> (if (vertical) "verticalScroll" else "horizontalScroll") +
            (if (reverseScrolling) "(reverseScrolling=true)" else "()")
        is Shadow -> "shadow($elevation" + (shape?.let { ", shape=$it" } ?: "") + ")"
        is Rotate -> "rotate(${formatNumber(degrees)})"
        is Scale -> "scale(scaleX=${formatNumber(scaleX)}, scaleY=${formatNumber(scaleY)})"
        is GraphicsLayer ->
            "graphicsLayer(" +
                properties.entries.joinToString(", ") { "${it.key}=${formatNumber(it.value)}" } + ")"
        is ZIndex -> "zIndex(${formatNumber(zIndex)})"
        is Semantics ->
            "semantics(contentDescription=" +
                (contentDescription?.let { PropValue.Str(it).render() } ?: "null") +
                properties.entries.joinToString("") { ", ${it.key}=${it.value}" } + ")"
        is ClearAndSetSemantics ->
            "clearAndSetSemantics(contentDescription=" +
                (contentDescription?.let { PropValue.Str(it).render() } ?: "null") +
                properties.entries.joinToString("") { ", ${it.key}=${it.value}" } + ")"
        is TestTag -> "testTag(${PropValue.Str(tag).render()})"
        OnSizeChanged -> "onSizeChanged()"
        OnGloballyPositioned -> "onGloballyPositioned()"
        AnimateContentSize -> "animateContentSize()"
        is CombinedClickable -> "combinedClickable($actionId)"
        is Selectable -> "selectable(selected=$selected, $actionId)"
        is Toggleable -> "toggleable(value=$value, $actionId)"
        is TriStateToggleable -> "triStateToggleable(state=$state, $actionId)"
        SelectableGroup -> "selectableGroup()"
        is ProgressSemantics -> "progressSemantics(value=${value?.let { formatNumber(it) }})"
        is Draggable -> "draggable(orientation=$orientation)"
        is AnchoredDraggable -> "anchoredDraggable(orientation=$orientation)"
        NestedScroll -> "nestedScroll()"
        Focusable -> "focusable()"
        is FocusProperties ->
            "focusProperties(" + properties.entries.joinToString(", ") { "${it.key}=${it.value}" } + ")"
        FocusRequester -> "focusRequester()"
        OnFocusChanged -> "onFocusChanged()"
        OnPreviewKeyEvent -> "onPreviewKeyEvent()"
        Hoverable -> "hoverable()"
        BringIntoViewRequester -> "bringIntoViewRequester()"
        is WindowInsetsPadding -> if (insets == null) "$name()" else "$name($insets)"
        is Blur -> "blur($radius)"
        is DrawBehind -> "drawBehind(${commands.size} commands)"
        is DrawWithContent -> "drawWithContent(${commands.size} commands)"
        is DrawWithCache -> "drawWithCache(${commands.size} commands)"
        PointerInput -> "pointerInput()"
        Layout -> "layout()"
        is Clickable -> "clickable($actionId)"
        is Generic -> name + args.joinToString(prefix = "(", postfix = ")") { it.render() }
    }
}

// ---------------------------------------------------------------------------
// Nodes
// ---------------------------------------------------------------------------

/**
 * One node of preview UI. [id] is the deterministic tree path (`"0"`,
 * `"0/2"`, `"0/2/1"`); it is assigned by the evaluator/DSL builder and is
 * what click dispatch and hooks key on. [props] holds every argument we
 * did not promote to a typed field, in source order.
 */
public sealed interface UiNode {
    public val id: String
    public val modifiers: List<ModifierSpec>
    public val props: Map<String, PropValue>
    public val children: List<UiNode>

    /** Stable kind name: `Column`, `Text`, … or the generic component name. */
    public val kind: String

    public fun withId(newId: String): UiNode
    public fun withChildren(newChildren: List<UiNode>): UiNode

    /** Depth-first pre-order traversal, self first. */
    public fun walk(): Sequence<UiNode> = sequence {
        yield(this@UiNode)
        for (child in children) yieldAll(child.walk())
    }

    public fun findById(target: String): UiNode? = walk().firstOrNull { it.id == target }
    public fun findAll(kind: String): List<UiNode> = walk().filter { it.kind == kind }.toList()
    public fun count(): Int = walk().count()

    /** Click action ids present in this subtree, in tree order. */
    public fun actionIds(): List<String> = walk()
        .flatMap { node -> node.modifiers.filterIsInstance<ModifierSpec.Clickable>().map { it.actionId } }
        .toList()

    public data class Fragment(
        override val id: String = "0",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = "Fragment"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    public data class Column(
        override val id: String = "0",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        public val verticalArrangement: ArrangementToken? = null,
        public val horizontalAlignment: AlignmentToken? = null,
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = "Column"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    public data class Row(
        override val id: String = "0",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        public val horizontalArrangement: ArrangementToken? = null,
        public val verticalAlignment: AlignmentToken? = null,
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = "Row"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    public data class Box(
        override val id: String = "0",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        public val contentAlignment: AlignmentToken? = null,
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = "Box"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    public data class Text(
        public val text: String,
        override val id: String = "0",
        override val modifiers: List<ModifierSpec> = emptyList(),
        public val color: ColorValue? = null,
        public val fontSize: Sp? = null,
        public val fontWeight: FontWeightToken? = null,
        public val textAlign: TextAlignToken? = null,
        public val maxLines: Int? = null,
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val children: List<UiNode> get() = emptyList()
        override val kind: String get() = "Text"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = this
    }

    public data class Button(
        override val id: String = "0",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        /** `Button`, `OutlinedButton`, `TextButton`, `ElevatedButton`, … */
        public val variant: String = "Button",
        public val enabled: Boolean = true,
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = variant
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    public data class Spacer(
        override val id: String = "0",
        override val modifiers: List<ModifierSpec> = emptyList(),
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val children: List<UiNode> get() = emptyList()
        override val kind: String get() = "Spacer"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = this
    }

    public data class Card(
        override val id: String = "0",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        public val variant: String = "Card",
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = variant
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    public data class Surface(
        override val id: String = "0",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        public val color: ColorValue? = null,
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = "Surface"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    public data class Divider(
        override val id: String = "0",
        override val modifiers: List<ModifierSpec> = emptyList(),
        public val thickness: Dp? = null,
        public val color: ColorValue? = null,
        public val variant: String = "HorizontalDivider",
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val children: List<UiNode> get() = emptyList()
        override val kind: String get() = variant
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = this
    }

    /**
     * `Canvas(modifier) { … }` with the draw lambda already recorded:
     * [commands] in source order, geometry in the declared space
     * [declaredSize] (from `Modifier.size(...)` when written, otherwise
     * [DrawSize.DEFAULT]). A renderer scales declared → real size.
     */
    public data class Canvas(
        override val id: String = "0",
        public val commands: List<DrawCommand> = emptyList(),
        public val declaredSize: DrawSize = DrawSize.DEFAULT,
        override val modifiers: List<ModifierSpec> = emptyList(),
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val children: List<UiNode> get() = emptyList()
        override val kind: String get() = "Canvas"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = this
    }

    /**
     * `DatePicker(state = rememberDatePickerState(...))` with the initial
     * state extracted. [selectedDateMillis] is null when the source
     * selected nothing (no date is invented); [displayedMonthMillis] is
     * null when the source did not pin a month, in which case a renderer
     * shows the selected month, or the current month like the real
     * default. [showModeToggle] mirrors the source argument. Slot
     * lambdas (`title = { … }`) are [children].
     */
    public data class DatePicker(
        override val id: String = "0",
        public val selectedDateMillis: Long? = null,
        public val displayedMonthMillis: Long? = null,
        public val showModeToggle: Boolean = true,
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = "DatePicker"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    /**
     * `DateRangePicker(state = rememberDateRangePickerState(...))`; both
     * ends are null when the source selected nothing.
     */
    public data class DateRangePicker(
        override val id: String = "0",
        public val selectedStartDateMillis: Long? = null,
        public val selectedEndDateMillis: Long? = null,
        public val displayedMonthMillis: Long? = null,
        public val showModeToggle: Boolean = true,
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = "DateRangePicker"
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    /**
     * `TimePicker` / `TimeInput` (`variant`) with the initial state
     * extracted from `rememberTimePickerState(initialHour, initialMinute,
     * is24Hour)`. [hour]/[minute] are null when the source gave no state
     * at all; a renderer then shows the current time, like the real
     * default, instead of an invented one.
     */
    public data class TimePicker(
        override val id: String = "0",
        public val hour: Int? = null,
        public val minute: Int? = null,
        public val is24Hour: Boolean = true,
        public val variant: String = "TimePicker",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = variant
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }

    /** `Image`, `Icon`, `Checkbox`, `Switch`, `LazyColumn`, user components, … */
    public data class Generic(
        public val name: String,
        override val id: String = "0",
        override val children: List<UiNode> = emptyList(),
        override val modifiers: List<ModifierSpec> = emptyList(),
        override val props: Map<String, PropValue> = emptyMap(),
    ) : UiNode {
        override val kind: String get() = name
        override fun withId(newId: String): UiNode = copy(id = newId)
        override fun withChildren(newChildren: List<UiNode>): UiNode = copy(children = newChildren)
    }
}

/**
 * Returns a copy of the tree with path ids (`"0"`, `"0/1"`, …) assigned
 * pre-order. Used by the DSL builder; the evaluator assigns the same ids
 * incrementally while emitting, so both paths produce identical ids.
 */
public fun UiNode.assignPathIds(): UiNode {
    fun rec(node: UiNode, path: String): UiNode =
        node.withId(path).withChildren(node.children.mapIndexed { index, child -> rec(child, "$path/$index") })
    return rec(this, "0")
}

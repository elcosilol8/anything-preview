package dev.rotalexdev.anything.preview.compose

/**
 * Kotlin DSL that builds the exact same [UiNode] IR as the source
 * interpreter, so tooling can mix both:
 *
 * ```
 * val spec = preview {
 *     name = "Saludo"
 *     widthDp = 360
 *     compose {
 *         column(modifier = modifier { padding(16); fillMaxSize() }) {
 *             text("Hola", fontSize = 20.sp, fontWeight = FontWeightToken.Bold)
 *             spacer(height = 8.dp)
 *             button(onClick = { /* … */ }) { text("OK") }
 *         }
 *     }
 * }
 * val result = spec.render()
 * ```
 *
 * Or embed source instead of building nodes:
 *
 * ```
 * val spec = preview {
 *     name = "Desde fuente"
 *     composeSource("Column { Text(\"Hola\") }")
 * }
 * ```
 */

@DslMarker
public annotation class PreviewDsl

/** Immutable description of one preview: metadata + content (DSL or source). */
public class PreviewSpec internal constructor(
    public val name: String,
    public val widthDp: Int?,
    public val heightDp: Int?,
    public val darkTheme: Boolean,
    public val config: PreviewConfig,
    public val hooks: PreviewHooks,
    /** Compose source, when built via `composeSource(…)`; null for DSL content. */
    public val source: String?,
    internal val contentBuilder: (ComposeScope.() -> Unit)?,
) {
    /** Root built from DSL content (rebuilt on each call), or null for source specs. */
    public val builtRoot: UiNode? get() = buildDsl()?.first

    internal fun buildDsl(): Pair<UiNode, Map<String, CapturedHandler>>? {
        val builder = contentBuilder ?: return null
        val registry = DslClickRegistry()
        val scope = ComposeScope(registry)
        scope.builder()
        val roots = scope.roots()
        val assigned = when (roots.size) {
            0 -> UiNode.Fragment()
            1 -> roots.single()
            else -> UiNode.Fragment(children = roots)
        }.assignPathIds()
        // Re-key temporary DSL click ids to stable click@<path> ids,
        // the same shape the source interpreter produces.
        val handlers = LinkedHashMap<String, CapturedHandler>()
        fun remap(node: UiNode): UiNode {
            var clickIndex = 0
            val specs = node.modifiers.map { spec ->
                if (spec is ModifierSpec.Clickable) {
                    val handler = registry.handlers[spec.actionId]
                    val newId = if (clickIndex == 0) "click@${node.id}" else "click@${node.id}~$clickIndex"
                    clickIndex++
                    if (handler != null) handlers[newId] = handler
                    ModifierSpec.Clickable(newId)
                } else {
                    spec
                }
            }
            return node.withModifiers(specs).withChildren(node.children.map(::remap))
        }
        return remap(assigned) to handlers
    }

    /** Renders in a fresh session using this spec's config and hooks. */
    public fun render(): PreviewResult = createSession().evaluate(this)

    /** A session bound to this spec's config/hooks, for click dispatch. */
    public fun createSession(): ComposePreviewSession = ComposePreviewSession(config, hooks)
}

@PreviewDsl
public class PreviewBuilder {
    public var name: String = "Preview"
    public var widthDp: Int? = null
    public var heightDp: Int? = null
    public var darkTheme: Boolean = false
    public var config: PreviewConfig = PreviewConfig()
    public var hooks: PreviewHooks = PreviewHooks.NONE

    private var source: String? = null
    private var content: (ComposeScope.() -> Unit)? = null

    public fun maxSteps(value: Long) {
        config = config.copy(maxSteps = value)
    }

    public fun inputs(values: Map<String, Any?>) {
        config = config.copy(inputs = values)
    }

    public fun hooks(block: HookBuilder.() -> Unit) {
        hooks = dev.rotalexdev.anything.preview.compose.hooks(block)
    }

    /** DSL content. Last of [compose]/[composeSource] wins. */
    public fun compose(block: ComposeScope.() -> Unit) {
        content = block
        source = null
    }

    /** Source content, interpreted by the lane-B evaluator. Last wins. */
    public fun composeSource(source: String) {
        this.source = source
        content = null
    }

    internal fun build(): PreviewSpec = PreviewSpec(
        name = name,
        widthDp = widthDp,
        heightDp = heightDp,
        darkTheme = darkTheme,
        config = config,
        hooks = hooks,
        source = source,
        contentBuilder = content,
    )
}

/** Entry point of the DSL: `preview { name = "…"; compose { … } }`. */
public fun preview(block: PreviewBuilder.() -> Unit): PreviewSpec = PreviewBuilder().apply(block).build()

// ---------------------------------------------------------------------------
// Modifier builder
// ---------------------------------------------------------------------------

/**
 * Fluent modifier chain builder; order of calls is the chain order.
 * Obtain one via [ComposeScope.modifier] or [modifiers].
 */
@PreviewDsl
public class ModifierBuilder {
    private val specs = ArrayList<ModifierSpec>()

    public fun padding(all: Dp): ModifierBuilder = apply { specs += ModifierSpec.Padding(all) }
    public fun padding(all: Int): ModifierBuilder = padding(all.dp)
    public fun padding(horizontal: Dp, vertical: Dp): ModifierBuilder = apply {
        specs += ModifierSpec.Padding(horizontal, vertical, horizontal, vertical)
    }
    public fun padding(start: Dp, top: Dp, end: Dp, bottom: Dp): ModifierBuilder = apply {
        specs += ModifierSpec.Padding(start, top, end, bottom)
    }

    public fun background(color: ColorValue, shape: String? = null): ModifierBuilder =
        apply { specs += ModifierSpec.Background(color, shape) }
    public fun background(argb: Long): ModifierBuilder = background(ColorValue(argb))

    public fun fillMaxSize(fraction: Double = 1.0): ModifierBuilder =
        apply { specs += ModifierSpec.FillMaxSize(fraction) }
    public fun fillMaxWidth(fraction: Double = 1.0): ModifierBuilder =
        apply { specs += ModifierSpec.FillMaxWidth(fraction) }
    public fun fillMaxHeight(fraction: Double = 1.0): ModifierBuilder =
        apply { specs += ModifierSpec.FillMaxHeight(fraction) }

    public fun width(width: Dp): ModifierBuilder = apply { specs += ModifierSpec.Width(width) }
    public fun width(width: Int): ModifierBuilder = width(width.dp)
    public fun height(height: Dp): ModifierBuilder = apply { specs += ModifierSpec.Height(height) }
    public fun height(height: Int): ModifierBuilder = height(height.dp)
    public fun size(width: Dp, height: Dp): ModifierBuilder = apply { specs += ModifierSpec.Size(width, height) }
    public fun size(size: Dp): ModifierBuilder = size(size, size)

    public fun weight(weight: Double, fill: Boolean = true): ModifierBuilder =
        apply { specs += ModifierSpec.Weight(weight, fill) }
    public fun border(width: Dp, color: ColorValue, shape: String? = null): ModifierBuilder =
        apply { specs += ModifierSpec.Border(width, color, shape) }
    public fun clip(shape: String): ModifierBuilder = apply { specs += ModifierSpec.Clip(shape) }
    public fun alpha(alpha: Double): ModifierBuilder = apply { specs += ModifierSpec.Alpha(alpha) }
    public fun offset(x: Dp = Dp.Zero, y: Dp = Dp.Zero): ModifierBuilder = apply { specs += ModifierSpec.Offset(x, y) }
    public fun aspectRatio(ratio: Double): ModifierBuilder = apply { specs += ModifierSpec.AspectRatio(ratio) }
    public fun align(alignment: AlignmentToken): ModifierBuilder = apply { specs += ModifierSpec.Align(alignment) }
    public fun wrapContentSize(): ModifierBuilder = apply { specs += ModifierSpec.WrapContentSize }
    public fun widthIn(min: Dp? = null, max: Dp? = null): ModifierBuilder =
        apply { specs += ModifierSpec.WidthIn(min, max) }
    public fun heightIn(min: Dp? = null, max: Dp? = null): ModifierBuilder =
        apply { specs += ModifierSpec.HeightIn(min, max) }
    public fun sizeIn(
        minWidth: Dp? = null,
        minHeight: Dp? = null,
        maxWidth: Dp? = null,
        maxHeight: Dp? = null,
    ): ModifierBuilder = apply { specs += ModifierSpec.SizeIn(minWidth, minHeight, maxWidth, maxHeight) }
    public fun defaultMinSize(minWidth: Dp? = null, minHeight: Dp? = null): ModifierBuilder =
        apply { specs += ModifierSpec.DefaultMinSize(minWidth, minHeight) }
    public fun verticalScroll(): ModifierBuilder = apply { specs += ModifierSpec.Scroll(vertical = true) }
    public fun horizontalScroll(): ModifierBuilder = apply { specs += ModifierSpec.Scroll(vertical = false) }
    public fun shadow(elevation: Dp, shape: String? = null): ModifierBuilder =
        apply { specs += ModifierSpec.Shadow(elevation, shape) }
    public fun rotate(degrees: Double): ModifierBuilder = apply { specs += ModifierSpec.Rotate(degrees) }
    public fun scale(scaleX: Double, scaleY: Double = scaleX): ModifierBuilder =
        apply { specs += ModifierSpec.Scale(scaleX, scaleY) }
    public fun graphicsLayer(properties: Map<String, Double>): ModifierBuilder =
        apply { specs += ModifierSpec.GraphicsLayer(properties) }
    public fun zIndex(zIndex: Double): ModifierBuilder = apply { specs += ModifierSpec.ZIndex(zIndex) }
    public fun semantics(contentDescription: String?): ModifierBuilder =
        apply { specs += ModifierSpec.Semantics(contentDescription) }
    public fun testTag(tag: String): ModifierBuilder = apply { specs += ModifierSpec.TestTag(tag) }
    public fun animateContentSize(): ModifierBuilder = apply { specs += ModifierSpec.AnimateContentSize }
    public fun blur(radius: Dp): ModifierBuilder = apply { specs += ModifierSpec.Blur(radius) }
    public fun focusable(): ModifierBuilder = apply { specs += ModifierSpec.Focusable }
    public fun clearAndSetSemantics(contentDescription: String?): ModifierBuilder =
        apply { specs += ModifierSpec.ClearAndSetSemantics(contentDescription) }
    public fun onSizeChanged(): ModifierBuilder = apply { specs += ModifierSpec.OnSizeChanged }
    public fun onGloballyPositioned(): ModifierBuilder = apply { specs += ModifierSpec.OnGloballyPositioned }
    public fun selectableGroup(): ModifierBuilder = apply { specs += ModifierSpec.SelectableGroup }
    public fun progressSemantics(value: Double? = null): ModifierBuilder =
        apply { specs += ModifierSpec.ProgressSemantics(value) }
    public fun nestedScroll(): ModifierBuilder = apply { specs += ModifierSpec.NestedScroll }
    public fun anchoredDraggable(orientation: String = "Orientation.Vertical"): ModifierBuilder =
        apply { specs += ModifierSpec.AnchoredDraggable(orientation) }
    public fun hoverable(): ModifierBuilder = apply { specs += ModifierSpec.Hoverable }
    public fun bringIntoViewRequester(): ModifierBuilder = apply { specs += ModifierSpec.BringIntoViewRequester }
    public fun focusProperties(properties: Map<String, String> = emptyMap()): ModifierBuilder =
        apply { specs += ModifierSpec.FocusProperties(properties) }
    public fun focusRequester(): ModifierBuilder = apply { specs += ModifierSpec.FocusRequester }
    public fun onFocusChanged(): ModifierBuilder = apply { specs += ModifierSpec.OnFocusChanged }
    public fun onPreviewKeyEvent(): ModifierBuilder = apply { specs += ModifierSpec.OnPreviewKeyEvent }
    public fun windowInsetsPadding(insets: String? = null): ModifierBuilder =
        apply { specs += ModifierSpec.WindowInsetsPadding("windowInsetsPadding", insets) }
    public fun statusBarsPadding(): ModifierBuilder =
        apply { specs += ModifierSpec.WindowInsetsPadding("statusBarsPadding") }
    public fun imePadding(): ModifierBuilder = apply { specs += ModifierSpec.WindowInsetsPadding("imePadding") }
    public fun drawBehind(commands: List<DrawCommand>): ModifierBuilder =
        apply { specs += ModifierSpec.DrawBehind(commands) }
    public fun drawWithContent(commands: List<DrawCommand>): ModifierBuilder =
        apply { specs += ModifierSpec.DrawWithContent(commands) }
    public fun drawWithCache(commands: List<DrawCommand>): ModifierBuilder =
        apply { specs += ModifierSpec.DrawWithCache(commands) }
    public fun clickable(onClick: () -> Unit): ModifierBuilder = apply {
        // Re-keyed by ComposeScope when the node is emitted.
        specs += ModifierSpec.Clickable(PENDING_CLICK)
        pendingClicks += onClick
    }
    public fun generic(name: String, args: List<PropValue> = emptyList()): ModifierBuilder =
        apply { specs += ModifierSpec.Generic(name, args) }

    internal val pendingClicks: MutableList<() -> Unit> = ArrayList()

    public fun build(): List<ModifierSpec> = specs.toList()

    internal companion object {
        const val PENDING_CLICK: String = "click@pending"
    }
}

/** Standalone modifier chain: `modifiers().padding(16).fillMaxWidth()`. */
public fun modifiers(): ModifierBuilder = ModifierBuilder()

// ---------------------------------------------------------------------------
// Compose scope
// ---------------------------------------------------------------------------

/** Shared click-handler registry for one DSL build (all nested scopes). */
internal class DslClickRegistry {
    private var next = 0
    val handlers: LinkedHashMap<String, CapturedHandler> = LinkedHashMap()

    fun register(block: () -> Unit): String {
        val id = "click@dsl-${next++}"
        handlers[id] = CapturedHandler.Kotlin(block)
        return id
    }
}

@PreviewDsl
public class ComposeScope internal constructor(private val registry: DslClickRegistry = DslClickRegistry()) {
    private val children = ArrayList<UiNode>()

    internal fun roots(): List<UiNode> = children.toList()

    /**
     * Emits [node]; placeholder clickables in its modifiers are bound, in
     * spec order, to [modifier]'s pending clicks followed by [extraClicks].
     */
    private fun emit(node: UiNode, modifier: ModifierBuilder?, extraClicks: List<() -> Unit> = emptyList()): UiNode {
        val queue = ArrayDeque<() -> Unit>()
        modifier?.pendingClicks?.let { queue.addAll(it) }
        queue.addAll(extraClicks)
        val specs = node.modifiers.map { spec ->
            if (spec is ModifierSpec.Clickable && spec.actionId == ModifierBuilder.PENDING_CLICK) {
                val block = queue.removeFirstOrNull()
                ModifierSpec.Clickable(if (block != null) registry.register(block) else "click@unbound")
            } else {
                spec
            }
        }
        val placed = node.withModifiers(specs)
        children += placed
        return placed
    }

    private fun childScope(block: ComposeScope.() -> Unit): List<UiNode> {
        val scope = ComposeScope(registry)
        scope.block()
        return scope.roots()
    }

    /** `modifier { padding(16); background(0xFF112233) }` */
    public fun modifier(block: ModifierBuilder.() -> Unit): ModifierBuilder = ModifierBuilder().apply(block)

    public fun column(
        modifier: ModifierBuilder? = null,
        verticalArrangement: ArrangementToken? = null,
        horizontalAlignment: AlignmentToken? = null,
        props: Map<String, PropValue> = emptyMap(),
        content: ComposeScope.() -> Unit = {},
    ): UiNode = emit(
        UiNode.Column(
            children = childScope(content),
            modifiers = modifier?.build() ?: emptyList(),
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            props = props,
        ),
        modifier,
    )

    public fun row(
        modifier: ModifierBuilder? = null,
        horizontalArrangement: ArrangementToken? = null,
        verticalAlignment: AlignmentToken? = null,
        props: Map<String, PropValue> = emptyMap(),
        content: ComposeScope.() -> Unit = {},
    ): UiNode = emit(
        UiNode.Row(
            children = childScope(content),
            modifiers = modifier?.build() ?: emptyList(),
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            props = props,
        ),
        modifier,
    )

    public fun box(
        modifier: ModifierBuilder? = null,
        contentAlignment: AlignmentToken? = null,
        props: Map<String, PropValue> = emptyMap(),
        content: ComposeScope.() -> Unit = {},
    ): UiNode = emit(
        UiNode.Box(
            children = childScope(content),
            modifiers = modifier?.build() ?: emptyList(),
            contentAlignment = contentAlignment,
            props = props,
        ),
        modifier,
    )

    public fun text(
        text: String,
        modifier: ModifierBuilder? = null,
        color: ColorValue? = null,
        fontSize: Sp? = null,
        fontWeight: FontWeightToken? = null,
        textAlign: TextAlignToken? = null,
        maxLines: Int? = null,
        props: Map<String, PropValue> = emptyMap(),
    ): UiNode = emit(
        UiNode.Text(
            text = text,
            modifiers = modifier?.build() ?: emptyList(),
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = maxLines,
            props = props,
        ),
        modifier,
    )

    public fun button(
        modifier: ModifierBuilder? = null,
        variant: String = "Button",
        enabled: Boolean = true,
        onClick: (() -> Unit)? = null,
        props: Map<String, PropValue> = emptyMap(),
        content: ComposeScope.() -> Unit = {},
    ): UiNode {
        val specs = (modifier?.build() ?: emptyList()).toMutableList()
        if (onClick != null) specs += ModifierSpec.Clickable(ModifierBuilder.PENDING_CLICK)
        return emit(
            UiNode.Button(
                children = childScope(content),
                modifiers = specs,
                variant = variant,
                enabled = enabled,
                props = props,
            ),
            modifier,
            extraClicks = listOfNotNull(onClick),
        )
    }

    public fun spacer(modifier: ModifierBuilder? = null, width: Dp? = null, height: Dp? = null): UiNode {
        val specs = (modifier?.build() ?: emptyList()).toMutableList()
        if (width != null) specs += ModifierSpec.Width(width)
        if (height != null) specs += ModifierSpec.Height(height)
        return emit(UiNode.Spacer(modifiers = specs), modifier)
    }

    public fun card(
        modifier: ModifierBuilder? = null,
        variant: String = "Card",
        props: Map<String, PropValue> = emptyMap(),
        content: ComposeScope.() -> Unit = {},
    ): UiNode = emit(
        UiNode.Card(
            children = childScope(content),
            modifiers = modifier?.build() ?: emptyList(),
            variant = variant,
            props = props,
        ),
        modifier,
    )

    public fun surface(
        modifier: ModifierBuilder? = null,
        color: ColorValue? = null,
        props: Map<String, PropValue> = emptyMap(),
        content: ComposeScope.() -> Unit = {},
    ): UiNode = emit(
        UiNode.Surface(
            children = childScope(content),
            modifiers = modifier?.build() ?: emptyList(),
            color = color,
            props = props,
        ),
        modifier,
    )

    public fun divider(
        modifier: ModifierBuilder? = null,
        thickness: Dp? = null,
        color: ColorValue? = null,
        variant: String = "HorizontalDivider",
    ): UiNode = emit(
        UiNode.Divider(
            modifiers = modifier?.build() ?: emptyList(),
            thickness = thickness,
            color = color,
            variant = variant,
        ),
        modifier,
    )

    /** Any other component, by name — same node the interpreter emits. */
    public fun generic(
        name: String,
        modifier: ModifierBuilder? = null,
        props: Map<String, PropValue> = emptyMap(),
        content: ComposeScope.() -> Unit = {},
    ): UiNode = emit(
        UiNode.Generic(
            name = name,
            children = childScope(content),
            modifiers = modifier?.build() ?: emptyList(),
            props = props,
        ),
        modifier,
    )

    /** `Canvas` with already-recorded [commands] in [declaredSize] space. */
    public fun canvas(
        commands: List<DrawCommand>,
        declaredSize: DrawSize = DrawSize.DEFAULT,
        modifier: ModifierBuilder? = null,
    ): UiNode = emit(
        UiNode.Canvas(
            commands = commands,
            declaredSize = declaredSize,
            modifiers = modifier?.build() ?: emptyList(),
        ),
        modifier,
    )

    /** `DatePicker` with extracted initial state (nulls = declared default). */
    public fun datePicker(
        selectedDateMillis: Long? = null,
        displayedMonthMillis: Long? = null,
        modifier: ModifierBuilder? = null,
    ): UiNode = emit(
        UiNode.DatePicker(
            selectedDateMillis = selectedDateMillis,
            displayedMonthMillis = displayedMonthMillis,
            modifiers = modifier?.build() ?: emptyList(),
        ),
        modifier,
    )

    /** `TimePicker`/`TimeInput` with extracted initial state. */
    public fun timePicker(
        hour: Int? = null,
        minute: Int? = null,
        is24Hour: Boolean = true,
        variant: String = "TimePicker",
        modifier: ModifierBuilder? = null,
    ): UiNode = emit(
        UiNode.TimePicker(
            hour = hour,
            minute = minute,
            is24Hour = is24Hour,
            variant = variant,
            modifiers = modifier?.build() ?: emptyList(),
        ),
        modifier,
    )

    /** Emits a pre-built node verbatim. */
    public fun node(node: UiNode): UiNode = emit(node, null)
}

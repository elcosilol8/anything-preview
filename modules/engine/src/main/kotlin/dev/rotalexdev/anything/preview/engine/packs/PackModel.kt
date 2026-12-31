package dev.rotalexdev.anything.preview.engine.packs

import dev.rotalexdev.anything.preview.engine.a11y.NodeState
import dev.rotalexdev.anything.preview.engine.a11y.Role
import dev.rotalexdev.anything.preview.engine.a11y.SemanticsAction
import dev.rotalexdev.anything.preview.engine.a11y.SemanticsNode
import dev.rotalexdev.anything.preview.engine.paint.ArgbColor
import dev.rotalexdev.anything.preview.engine.paint.BitmapFont
import dev.rotalexdev.anything.preview.engine.paint.Brush
import dev.rotalexdev.anything.preview.engine.paint.CornerRadii
import dev.rotalexdev.anything.preview.engine.paint.DrawOp
import dev.rotalexdev.anything.preview.engine.paint.Paint
import dev.rotalexdev.anything.preview.engine.paint.PaintStyle
import dev.rotalexdev.anything.preview.engine.paint.Point
import dev.rotalexdev.anything.preview.engine.paint.Rect
import dev.rotalexdev.anything.preview.engine.paint.Shadow
import dev.rotalexdev.anything.preview.engine.paint.Size
import dev.rotalexdev.anything.preview.engine.paint.TextAlign
import dev.rotalexdev.anything.preview.engine.paint.TextStyle

/*
 * Typed pack model (proposal 12). A pack component is not a name in a
 * catalog: it carries typed props with defaults, a measure function, a
 * paint function emitting display-list ops, a semantics function, and a
 * declared fidelity coverage. If it cannot measure/paint/describe itself,
 * it does not belong in a pack.
 */

/** Fidelity levels from proposal 0. */
public enum class FidelityLevel(public val description: String) {
    L0_PARSE("parses without error"),
    L1_LAYOUT("bounds correct vs oracle"),
    L2_PAINT("pixels close vs oracle"),
    L3_INTERACTION("click/scroll/focus change state like the real thing"),
    L4_TIME("deterministic seek(t) animation"),
    L5_SEMANTICS("equivalent accessibility tree"),
}

/** Declared coverage: levels this component is proven at (by tests). */
public data class CoverageDecl(public val proven: Set<FidelityLevel>, public val note: String? = null) {
    public val highest: FidelityLevel? get() = proven.maxByOrNull { it.ordinal }

    public fun covers(level: FidelityLevel): Boolean = level in proven

    public companion object {
        public fun upTo(level: FidelityLevel, note: String? = null): CoverageDecl =
            CoverageDecl(FidelityLevel.entries.filter { it.ordinal <= level.ordinal }.toSet(), note)

        public val PARSE_ONLY: CoverageDecl = upTo(FidelityLevel.L0_PARSE)
    }
}

public enum class PropType { STRING, INT, FLOAT, BOOLEAN, COLOR, DP, ENUM, CALLBACK }

public sealed interface PropValue {
    public data class Text(public val value: String) : PropValue
    public data class IntValue(public val value: Int) : PropValue
    public data class FloatValue(public val value: Float) : PropValue
    public data class BoolValue(public val value: Boolean) : PropValue
    public data class ColorValue(public val value: ArgbColor) : PropValue
    public data class EnumValue(public val value: String) : PropValue

    /** A callback prop: presence matters, body is opaque to preview. */
    public data class Callback(public val id: String) : PropValue
}

public data class PropSpec(
    public val name: String,
    public val type: PropType,
    public val required: Boolean = false,
    public val default: PropValue? = null,
    public val enumValues: List<String> = emptyList(),
) {
    init {
        require(name.isNotBlank()) { "prop name must not be blank" }
        if (type == PropType.ENUM) {
            require(enumValues.isNotEmpty()) { "enum prop '$name' needs values" }
        }
    }

    public fun accepts(value: PropValue): Boolean = when (type) {
        PropType.STRING -> value is PropValue.Text
        PropType.INT -> value is PropValue.IntValue
        PropType.FLOAT, PropType.DP -> value is PropValue.FloatValue || value is PropValue.IntValue
        PropType.BOOLEAN -> value is PropValue.BoolValue
        PropType.COLOR -> value is PropValue.ColorValue
        PropType.ENUM -> value is PropValue.EnumValue && value.value in enumValues
        PropType.CALLBACK -> value is PropValue.Callback
    }
}

/** Measure constraints in px (density already applied by the caller). */
public data class Constraints(
    public val minWidth: Float = 0f,
    public val maxWidth: Float = Float.POSITIVE_INFINITY,
    public val minHeight: Float = 0f,
    public val maxHeight: Float = Float.POSITIVE_INFINITY,
) {
    public fun constrain(size: Size): Size = Size(
        size.width.coerceIn(minWidth, maxWidth),
        size.height.coerceIn(minHeight, maxHeight),
    )

    public companion object {
        public fun fixed(width: Float, height: Float): Constraints = Constraints(width, width, height, height)
    }
}

/** Resolved props with typed accessors; defaults already applied. */
public class Props(private val values: Map<String, PropValue>) {
    public fun text(name: String, fallback: String = ""): String = (values[name] as? PropValue.Text)?.value ?: fallback

    public fun bool(name: String, fallback: Boolean = false): Boolean =
        (values[name] as? PropValue.BoolValue)?.value ?: fallback

    public fun float(name: String, fallback: Float = 0f): Float = when (val value = values[name]) {
        is PropValue.FloatValue -> value.value
        is PropValue.IntValue -> value.value.toFloat()
        else -> fallback
    }

    public fun int(name: String, fallback: Int = 0): Int = (values[name] as? PropValue.IntValue)?.value ?: fallback

    public fun color(name: String, fallback: ArgbColor): ArgbColor =
        (values[name] as? PropValue.ColorValue)?.value ?: fallback

    public fun enum(name: String, fallback: String): String = (values[name] as? PropValue.EnumValue)?.value ?: fallback

    public fun has(name: String): Boolean = name in values
    public fun names(): Set<String> = values.keys
    public fun toMap(): Map<String, PropValue> = values
}

/** A component with real behavior: measure + paint + semantics. */
public class ComponentSpec(
    public val name: String,
    public val props: List<PropSpec> = emptyList(),
    public val coverage: CoverageDecl = CoverageDecl.PARSE_ONLY,
    public val role: Role = Role.CONTAINER,
    private val measureFn: (Props, Constraints) -> Size,
    private val paintFn: (Props, Rect) -> List<DrawOp>,
    private val semanticsFn: ((Props, Rect, String) -> SemanticsNode)? = null,
) {
    init {
        require(name.isNotBlank()) { "component name must not be blank" }
        require(props.map { it.name }.distinct().size == props.size) {
            "duplicate prop names in $name"
        }
    }

    /** Validation errors for [values]; empty means the call is well-typed. */
    public fun validate(values: Map<String, PropValue>): List<String> {
        val errors = mutableListOf<String>()
        val byName = props.associateBy { it.name }
        for ((name, value) in values) {
            val spec = byName[name]
            if (spec == null) {
                errors += "$name is not a prop of ${this.name}"
            } else if (!spec.accepts(value)) {
                errors += "prop '$name' expects ${spec.type}"
            }
        }
        for (spec in props) {
            if (spec.required && spec.name !in values && spec.default == null) {
                errors += "missing required prop '${spec.name}' of $name"
            }
        }
        return errors
    }

    /** Applies defaults; unknown props are dropped, missing stay missing. */
    public fun resolve(values: Map<String, PropValue>): Props {
        val resolved = mutableMapOf<String, PropValue>()
        for (spec in props) {
            val value = values[spec.name] ?: spec.default
            if (value != null) resolved[spec.name] = value
        }
        return Props(resolved)
    }

    public fun measure(values: Map<String, PropValue>, constraints: Constraints): Size =
        constraints.constrain(measureFn(resolve(values), constraints))

    public fun paint(values: Map<String, PropValue>, bounds: Rect): List<DrawOp> = paintFn(resolve(values), bounds)

    public fun semantics(values: Map<String, PropValue>, bounds: Rect, id: String): SemanticsNode {
        val props = resolve(values)
        semanticsFn?.let { return it(props, bounds, id) }
        return SemanticsNode(
            id = id,
            role = role,
            label = props.text("text").ifBlank { props.text("label") }.ifBlank { null },
            bounds = bounds,
            focusable = role in FOCUSABLE_ROLES,
            actions = if (role in CLICKABLE_ROLES) setOf(SemanticsAction.CLICK) else emptySet(),
            state = NodeState(
                enabled = props.bool("enabled", fallback = true),
                checked = if (props.has("checked")) props.bool("checked") else null,
            ),
        )
    }

    private companion object {
        val CLICKABLE_ROLES = setOf(
            Role.BUTTON,
            Role.CHECKBOX,
            Role.SWITCH,
            Role.RADIO_BUTTON,
            Role.TAB,
            Role.LINK,
        )
        val FOCUSABLE_ROLES = CLICKABLE_ROLES + Role.TEXT_FIELD + Role.SLIDER
    }
}

/** A versioned pack: components plus declared coverage. */
public data class Pack(
    public val id: String,
    public val version: SemVer,
    public val components: List<ComponentSpec>,
    public val description: String = "",
) {
    init {
        require(id.isNotBlank()) { "pack id must not be blank" }
        require(components.map { it.name }.distinct().size == components.size) {
            "duplicate component names in pack $id"
        }
    }

    private val byName: Map<String, ComponentSpec> = components.associateBy { it.name }

    public fun component(name: String): ComponentSpec? = byName[name]
    public fun componentNames(): List<String> = components.map { it.name }

    /** Fraction of components proven at [level] or beyond... exactly at it. */
    public fun coverageAt(level: FidelityLevel): Float {
        if (components.isEmpty()) return 0f
        return components.count { it.coverage.covers(level) }.toFloat() / components.size
    }

    public fun coverageReport(): String {
        val out = StringBuilder()
        out.appendLine("pack $id $version (${components.size} components)")
        for (level in FidelityLevel.entries) {
            val percent = (coverageAt(level) * 100).toInt()
            out.appendLine("  ${level.name} ${level.description}: $percent%")
        }
        return out.toString().trimEnd()
    }
}

/*
 * Shared component templates. Packs differ in metrics/colors/roles, not in
 * kind: a button measures its label, paints a rounded container + centered
 * text, and exposes a BUTTON semantics node in every pack. Templates keep
 * that behavior in one place while each pack entry stays a typed spec.
 */
public object ComponentTemplates {
    public fun textWidth(text: String, fontSize: Float): Float =
        BitmapFont.lineWidth(text, TextStyle(fontSize = fontSize))

    public fun labelProps(defaultText: String = ""): List<PropSpec> = listOf(
        PropSpec("text", PropType.STRING, default = PropValue.Text(defaultText)),
        PropSpec("enabled", PropType.BOOLEAN, default = PropValue.BoolValue(true)),
        PropSpec("onClick", PropType.CALLBACK),
    )

    /** Button-like: pill/rounded container, centered label, min height. */
    public fun button(
        name: String,
        container: ArgbColor,
        content: ArgbColor,
        cornerRadius: Float,
        minHeight: Float,
        horizontalPadding: Float,
        fontSize: Float = 14f,
        coverage: CoverageDecl = CoverageDecl.upTo(FidelityLevel.L3_INTERACTION),
        outlined: Boolean = false,
        elevation: Float = 0f,
    ): ComponentSpec = ComponentSpec(
        name = name,
        props = labelProps() + PropSpec(
            "containerColor",
            PropType.COLOR,
            default = PropValue.ColorValue(container),
        ),
        coverage = coverage,
        role = Role.BUTTON,
        measureFn = { props, _ ->
            val label = props.text("text")
            Size(
                maxOf(textWidth(label, fontSize) + horizontalPadding * 2, minHeight * 1.5f),
                minHeight,
            )
        },
        paintFn = { props, bounds ->
            val enabled = props.bool("enabled", fallback = true)
            val bg = props.color("containerColor", container)
                .let { if (enabled) it else it.modulateAlpha(0.38f) }
            val ops = mutableListOf<DrawOp>()
            val paint = if (outlined) {
                Paint(Brush.Solid(bg), PaintStyle.Stroke(1f))
            } else {
                Paint(Brush.Solid(bg), shadow = if (elevation > 0f) Shadow.elevation(elevation) else null)
            }
            ops += DrawOp.RoundRect(bounds, CornerRadii.all(cornerRadius), paint)
            ops += centeredText(props.text("text"), bounds, content, fontSize, enabled)
            ops
        },
    )

    /** Switch/checkbox/radio-like toggle with checked state painting. */
    public fun toggle(
        name: String,
        role: Role,
        trackOn: ArgbColor,
        trackOff: ArgbColor,
        thumb: ArgbColor,
        width: Float,
        height: Float,
        coverage: CoverageDecl = CoverageDecl.upTo(FidelityLevel.L3_INTERACTION),
    ): ComponentSpec = ComponentSpec(
        name = name,
        props = listOf(
            PropSpec("checked", PropType.BOOLEAN, required = true),
            PropSpec("enabled", PropType.BOOLEAN, default = PropValue.BoolValue(true)),
            PropSpec("label", PropType.STRING, default = PropValue.Text("")),
            PropSpec("onCheckedChange", PropType.CALLBACK),
        ),
        coverage = coverage,
        role = role,
        measureFn = { props, _ ->
            val label = props.text("label")
            val labelWidth = if (label.isBlank()) 0f else textWidth(label, 14f) + 8f
            Size(width + labelWidth, maxOf(height, 24f))
        },
        paintFn = { props, bounds ->
            val checked = props.bool("checked")
            val enabled = props.bool("enabled", fallback = true)
            val alpha = if (enabled) 1f else 0.38f
            val track = Rect(
                bounds.left,
                bounds.center.y - height / 2,
                bounds.left + width,
                bounds.center.y + height / 2,
            )
            val ops = mutableListOf<DrawOp>()
            when (role) {
                Role.SWITCH -> {
                    ops += DrawOp.RoundRect(
                        track,
                        CornerRadii.all(height / 2),
                        Paint.solid((if (checked) trackOn else trackOff).modulateAlpha(alpha)),
                    )
                    val thumbRadius = height / 2 - 4f
                    val thumbX = if (checked) track.right - height / 2 else track.left + height / 2
                    ops += DrawOp.Circle(
                        Point(thumbX, bounds.center.y),
                        thumbRadius,
                        Paint.solid(thumb.modulateAlpha(alpha)),
                    )
                }
                Role.CHECKBOX -> {
                    val box = Rect.fromCenter(Point(bounds.left + width / 2, bounds.center.y), Size(height, height))
                    ops += DrawOp.RoundRect(
                        box,
                        CornerRadii.all(2f),
                        Paint.solid((if (checked) trackOn else trackOff).modulateAlpha(alpha)),
                    )
                    if (checked) {
                        val check = dev.rotalexdev.anything.preview.engine.paint.path {
                            moveTo(box.left + height * 0.22f, box.center.y)
                            lineTo(box.left + height * 0.42f, box.bottom - height * 0.25f)
                            lineTo(box.right - height * 0.2f, box.top + height * 0.25f)
                        }
                        ops += DrawOp.PathOp(
                            check,
                            Paint(Brush.Solid(thumb), PaintStyle.Stroke(2f)),
                        )
                    }
                }
                else -> {
                    val center = Point(bounds.left + width / 2, bounds.center.y)
                    ops += DrawOp.Circle(
                        center,
                        height / 2,
                        Paint(
                            Brush.Solid((if (checked) trackOn else trackOff).modulateAlpha(alpha)),
                            PaintStyle.Stroke(2f),
                        ),
                    )
                    if (checked) {
                        ops += DrawOp.Circle(center, height / 4, Paint.solid(trackOn.modulateAlpha(alpha)))
                    }
                }
            }
            val label = props.text("label")
            if (label.isNotBlank()) {
                ops += DrawOp.Text(
                    label,
                    Point(bounds.left + width + 8f, bounds.center.y - 7f),
                    TextStyle(color = ArgbColor.BLACK.modulateAlpha(alpha), fontSize = 14f),
                )
            }
            ops
        },
    )

    /** Card-like container with optional title text. */
    public fun card(
        name: String,
        container: ArgbColor,
        cornerRadius: Float,
        elevation: Float,
        coverage: CoverageDecl = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        outlined: Boolean = false,
    ): ComponentSpec = ComponentSpec(
        name = name,
        props = listOf(
            PropSpec("title", PropType.STRING, default = PropValue.Text("")),
            PropSpec("containerColor", PropType.COLOR, default = PropValue.ColorValue(container)),
            PropSpec("onClick", PropType.CALLBACK),
        ),
        coverage = coverage,
        role = Role.CONTAINER,
        measureFn = { props, constraints ->
            val title = props.text("title")
            val width = if (constraints.maxWidth.isFinite()) {
                constraints.maxWidth
            } else {
                maxOf(textWidth(title, 16f) + 32f, 160f)
            }
            Size(width, 96f)
        },
        paintFn = { props, bounds ->
            val bg = props.color("containerColor", container)
            val paint = if (outlined) {
                Paint(Brush.Solid(bg), PaintStyle.Stroke(1f))
            } else {
                Paint(
                    Brush.Solid(bg),
                    shadow = if (elevation > 0f) Shadow.elevation(elevation) else null,
                )
            }
            val ops = mutableListOf<DrawOp>(
                DrawOp.RoundRect(bounds, CornerRadii.all(cornerRadius), paint),
            )
            val title = props.text("title")
            if (title.isNotBlank()) {
                ops += DrawOp.Text(
                    title,
                    Point(bounds.left + 16f, bounds.top + 16f),
                    TextStyle(fontSize = 16f),
                    maxWidth = bounds.width - 32f,
                )
            }
            ops
        },
    )

    /** Slider/progress-like track with filled fraction. */
    public fun slider(
        name: String,
        active: ArgbColor,
        inactive: ArgbColor,
        thumb: ArgbColor?,
        coverage: CoverageDecl = CoverageDecl.upTo(FidelityLevel.L3_INTERACTION),
        role: Role = Role.SLIDER,
    ): ComponentSpec = ComponentSpec(
        name = name,
        props = listOf(
            PropSpec("value", PropType.FLOAT, default = PropValue.FloatValue(0f)),
            PropSpec("enabled", PropType.BOOLEAN, default = PropValue.BoolValue(true)),
            PropSpec("label", PropType.STRING, default = PropValue.Text("")),
        ),
        coverage = coverage,
        role = role,
        measureFn = { _, constraints ->
            Size(if (constraints.maxWidth.isFinite()) constraints.maxWidth else 200f, 32f)
        },
        paintFn = { props, bounds ->
            val fraction = props.float("value").coerceIn(0f, 1f)
            val trackY = bounds.center.y - 2f
            val ops = mutableListOf<DrawOp>(
                DrawOp.RoundRect(
                    Rect(bounds.left, trackY, bounds.right, trackY + 4f),
                    CornerRadii.all(2f),
                    Paint.solid(inactive),
                ),
                DrawOp.RoundRect(
                    Rect(bounds.left, trackY, bounds.left + bounds.width * fraction, trackY + 4f),
                    CornerRadii.all(2f),
                    Paint.solid(active),
                ),
            )
            if (thumb != null) {
                ops += DrawOp.Circle(
                    Point(bounds.left + bounds.width * fraction, bounds.center.y),
                    10f,
                    Paint.solid(thumb),
                )
            }
            ops
        },
        semanticsFn = { props, bounds, id ->
            SemanticsNode(
                id = id,
                role = role,
                label = props.text("label").ifBlank { null },
                bounds = bounds,
                focusable = role == Role.SLIDER,
                actions = if (role == Role.SLIDER) {
                    setOf(SemanticsAction.SET_PROGRESS)
                } else {
                    emptySet()
                },
                state = NodeState(
                    enabled = props.bool("enabled", fallback = true),
                    progress = props.float("value").coerceIn(0f, 1f),
                ),
            )
        },
    )

    /** Text-field-like: outlined box, label above value, cursor line. */
    public fun textField(
        name: String,
        border: ArgbColor,
        coverage: CoverageDecl = CoverageDecl.upTo(FidelityLevel.L3_INTERACTION),
    ): ComponentSpec = ComponentSpec(
        name = name,
        props = listOf(
            PropSpec("value", PropType.STRING, default = PropValue.Text("")),
            PropSpec("label", PropType.STRING, default = PropValue.Text("")),
            PropSpec("enabled", PropType.BOOLEAN, default = PropValue.BoolValue(true)),
            PropSpec("isError", PropType.BOOLEAN, default = PropValue.BoolValue(false)),
            PropSpec("onValueChange", PropType.CALLBACK),
        ),
        coverage = coverage,
        role = Role.TEXT_FIELD,
        measureFn = { _, constraints ->
            Size(if (constraints.maxWidth.isFinite()) constraints.maxWidth else 240f, 56f)
        },
        paintFn = { props, bounds ->
            val isError = props.bool("isError")
            val borderColor = if (isError) ArgbColor.rgb(186, 26, 26) else border
            val ops = mutableListOf<DrawOp>(
                DrawOp.RoundRect(
                    bounds,
                    CornerRadii.all(4f),
                    Paint(Brush.Solid(borderColor), PaintStyle.Stroke(1f)),
                ),
            )
            val label = props.text("label")
            if (label.isNotBlank()) {
                ops += DrawOp.Text(
                    label,
                    Point(bounds.left + 16f, bounds.top + 8f),
                    TextStyle(color = borderColor, fontSize = 12f),
                )
            }
            val value = props.text("value")
            ops += DrawOp.Text(
                value,
                Point(bounds.left + 16f, bounds.top + 28f),
                TextStyle(fontSize = 16f),
                maxWidth = bounds.width - 32f,
            )
            ops
        },
        semanticsFn = { props, bounds, id ->
            SemanticsNode(
                id = id,
                role = Role.TEXT_FIELD,
                label = props.text("label").ifBlank { null },
                text = props.text("value"),
                bounds = bounds,
                focusable = true,
                actions = setOf(SemanticsAction.CLICK, SemanticsAction.SET_TEXT),
                state = NodeState(
                    enabled = props.bool("enabled", fallback = true),
                    error = if (props.bool("isError")) "error" else null,
                ),
            )
        },
    )

    /** Plain text block. */
    public fun text(
        name: String,
        fontSize: Float,
        color: ArgbColor = ArgbColor.BLACK,
        coverage: CoverageDecl = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        heading: Boolean = false,
    ): ComponentSpec = ComponentSpec(
        name = name,
        props = listOf(
            PropSpec("text", PropType.STRING, required = true),
            PropSpec("color", PropType.COLOR, default = PropValue.ColorValue(color)),
        ),
        coverage = coverage,
        role = if (heading) Role.HEADING else Role.TEXT,
        measureFn = { props, constraints ->
            val maxWidth = if (constraints.maxWidth.isFinite()) {
                constraints.maxWidth
            } else {
                Float.POSITIVE_INFINITY
            }
            BitmapFont.measure(props.text("text"), TextStyle(fontSize = fontSize), maxWidth)
        },
        paintFn = { props, bounds ->
            listOf(
                DrawOp.Text(
                    props.text("text"),
                    bounds.topLeft,
                    TextStyle(color = props.color("color", color), fontSize = fontSize),
                    maxWidth = bounds.width,
                ),
            )
        },
    )

    public fun centeredText(
        text: String,
        bounds: Rect,
        color: ArgbColor,
        fontSize: Float,
        enabled: Boolean = true,
    ): DrawOp.Text {
        val width = textWidth(text, fontSize)
        return DrawOp.Text(
            text,
            Point(bounds.center.x - width / 2, bounds.center.y - fontSize / 2),
            TextStyle(
                color = if (enabled) color else color.modulateAlpha(0.38f),
                fontSize = fontSize,
                align = TextAlign.CENTER,
            ),
        )
    }
}

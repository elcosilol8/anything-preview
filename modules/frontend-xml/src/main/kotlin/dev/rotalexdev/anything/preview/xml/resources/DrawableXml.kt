package dev.rotalexdev.anything.preview.xml.resources

/**
 * XML drawable + color-state-list resolution: `selector`, `shape`,
 * `layer-list`, `inset`, `ripple`, `vector`, `bitmap`, `nine-patch`,
 * `clip`, `scale`, `rotate`, `animated-selector`/`animated-vector`
 * (first frame), and `<selector>` of colors for `res/color`.
 *
 * Output is a render-ready [DrawableSpec] tree with every color/dimen
 * already resolved through [ResourceResolver2] (so `?attr/` and `@color/`
 * inside a drawable work). Unknown drawable tags degrade to
 * [DrawableSpec.Placeholder] with a diagnostic — never an exception, never
 * a blank preview (10A).
 */

public data class StateSpec(
    public val pressed: Boolean? = null,
    public val focused: Boolean? = null,
    public val enabled: Boolean? = null,
    public val selected: Boolean? = null,
    public val checked: Boolean? = null,
    public val activated: Boolean? = null,
    public val hovered: Boolean? = null,
) {
    public fun matches(state: ViewState): Boolean = (pressed == null || pressed == state.pressed) &&
        (focused == null || focused == state.focused) &&
        (enabled == null || enabled == state.enabled) &&
        (selected == null || selected == state.selected) &&
        (checked == null || checked == state.checked) &&
        (activated == null || activated == state.activated) &&
        (hovered == null || hovered == state.hovered)

    public companion object {
        public fun fromAttrs(el: XmlElement): StateSpec {
            fun flag(name: String): Boolean? = el.attrValue(name)?.toBooleanStrictOrNull()
            return StateSpec(
                pressed = flag("state_pressed"),
                focused = flag("state_focused"),
                enabled = flag("state_enabled"),
                selected = flag("state_selected"),
                checked = flag("state_checked"),
                activated = flag("state_activated"),
                hovered = flag("state_hovered"),
            )
        }
    }
}

public data class ViewState(
    public val pressed: Boolean = false,
    public val focused: Boolean = false,
    public val enabled: Boolean = true,
    public val selected: Boolean = false,
    public val checked: Boolean = false,
    public val activated: Boolean = false,
    public val hovered: Boolean = false,
)

public data class GradientSpec(
    public val kind: String, // linear | radial | sweep
    public val startColor: Int?,
    public val centerColor: Int?,
    public val endColor: Int?,
    public val angle: Int = 0,
    public val centerX: Float = 0.5f,
    public val centerY: Float = 0.5f,
    public val radiusPx: Float? = null,
)

public sealed interface DrawableSpec {
    public data class Solid(public val argb: Int) : DrawableSpec
    public data class Shape(
        public val shape: String, // rectangle | oval | line | ring
        public val fillColor: Int?,
        public val gradient: GradientSpec?,
        public val strokeColor: Int?,
        public val strokeWidthPx: Float,
        public val dashWidthPx: Float?,
        public val dashGapPx: Float?,
        public val cornerRadiusPx: Float,
        public val cornersPx: List<Float>, // tl, tr, br, bl when per-corner radii given
        public val paddingPx: List<Float>, // l, t, r, b
        public val widthPx: Float?,
        public val heightPx: Float?,
        public val innerRadiusRatio: Float? = null,
        public val thicknessRatio: Float? = null,
    ) : DrawableSpec

    public data class Selector(public val items: List<Pair<StateSpec, DrawableSpec>>) : DrawableSpec {
        /** First matching item wins, exactly like Android state lists. */
        public fun pick(state: ViewState): DrawableSpec? =
            items.firstOrNull { it.first.matches(state) }?.second ?: items.lastOrNull()?.second
    }

    public data class LayerList(public val layers: List<Layer>) : DrawableSpec {
        public data class Layer(
            public val drawable: DrawableSpec,
            public val id: String?,
            public val insetPx: List<Float>, // l, t, r, b
            public val gravity: String?,
        )
    }

    public data class Inset(public val drawable: DrawableSpec, public val insetPx: List<Float>) : DrawableSpec

    public data class Ripple(public val colorArgb: Int?, public val content: DrawableSpec?) : DrawableSpec
    public data class BitmapRef(public val source: String, public val tileMode: String?, public val gravity: String?) :
        DrawableSpec
    public data class Vector(
        public val widthDp: Float,
        public val heightDp: Float,
        public val viewportWidth: Float,
        public val viewportHeight: Float,
        public val paths: List<VectorPath>,
        public val tintArgb: Int?,
    ) : DrawableSpec {
        public data class VectorPath(
            public val name: String?,
            public val pathData: String,
            public val fillColor: Int?,
            public val strokeColor: Int?,
            public val strokeWidth: Float,
            public val fillAlpha: Float,
            public val strokeAlpha: Float,
        )
    }

    public data class Clip(
        public val drawable: DrawableSpec,
        public val gravity: String?,
        public val orientation: String?,
    ) : DrawableSpec
    public data class Scale(
        public val drawable: DrawableSpec,
        public val scaleWidth: Float?,
        public val scaleHeight: Float?,
    ) : DrawableSpec
    public data class Rotate(
        public val drawable: DrawableSpec,
        public val fromDegrees: Float,
        public val toDegrees: Float,
    ) : DrawableSpec

    /** Degraded stand-in: label + reason, sized by the host like a missing image. */
    public data class Placeholder(public val label: String, public val reason: String) : DrawableSpec
}

public data class DrawableResolution(public val spec: DrawableSpec, public val diagnostics: List<ResDiagnostic>)

public class DrawableResolver(private val resolver: ResourceResolver2) {

    /** Resolves `@drawable/name` (or a raw name) to a spec; binary files become [DrawableSpec.BitmapRef]. */
    public fun resolveDrawable(name: String, span: ResSpan? = null): DrawableResolution {
        val clean = name.removePrefix("@drawable/").removePrefix("@mipmap/")
        val entry = resolver.table.lookup(ResourceKey(ResType.DRAWABLE, clean), resolver.device)
            ?: resolver.table.lookup(ResourceKey(ResType.MIPMAP, clean), resolver.device)
        if (entry == null) {
            return DrawableResolution(
                DrawableSpec.Placeholder(clean, "unresolved drawable"),
                listOf(
                    ResDiagnostic(
                        ResSeverity.ERROR,
                        ResCodes.UNRESOLVED_RESOURCE,
                        "unresolved drawable '@drawable/$clean'",
                        span,
                    ),
                ),
            )
        }
        val file = entry.value as? ResValue.FileRes
        val root = file?.xml?.root
        if (file == null || root == null) {
            // PNG/JPG/WebP/nine-patch: existence is known, pixels are the host's job.
            return DrawableResolution(DrawableSpec.BitmapRef(file?.path ?: clean, null, null), emptyList())
        }
        val diags = mutableListOf<ResDiagnostic>()
        val spec = convert(root, diags, depth = 0)
        return DrawableResolution(spec, diags)
    }

    /** Resolves a color that may be a state-list selector (`res/color/x.xml`). */
    public fun resolveColorStateList(name: String, state: ViewState, span: ResSpan? = null): Resolution {
        val clean = name.removePrefix("@color/")
        val entry = resolver.table.lookup(ResourceKey(ResType.COLOR, clean), resolver.device)
        val root = (entry?.value as? ResValue.FileRes)?.xml?.root
        if (root == null || root.localName != "selector") {
            return resolver.resolve("@color/$clean", ResType.COLOR, span)
        }
        val diags = mutableListOf<ResDiagnostic>()
        for (item in root.childrenNamed("item")) {
            if (!StateSpec.fromAttrs(item).matches(state)) continue
            val raw = item.attrValue("color") ?: continue
            val resolved = resolver.resolve(raw, ResType.COLOR, item.span)
            return Resolution(resolved.value, diags + resolved.diagnostics, resolved.chain)
        }
        diags += ResDiagnostic(
            ResSeverity.WARNING,
            ResCodes.INVALID_VALUE,
            "color selector '@color/$clean' has no item matching the current state",
            span,
        )
        return Resolution(TypedValue.Color(ResourceResolver2.PLACEHOLDER_COLOR), diags)
    }

    private fun color(raw: String?, span: ResSpan?, diags: MutableList<ResDiagnostic>): Int? {
        if (raw == null) return null
        val r = resolver.resolve(raw, ResType.COLOR, span)
        diags += r.diagnostics
        return (r.value as? TypedValue.Color)?.argb
    }

    private fun dimenPx(raw: String?, span: ResSpan?, diags: MutableList<ResDiagnostic>): Float? {
        if (raw == null) return null
        val r = resolver.resolve(raw, ResType.DIMEN, span)
        diags += r.diagnostics
        return (r.value as? TypedValue.DimenPx)?.px
    }

    private fun drawableRef(raw: String?, span: ResSpan?, diags: MutableList<ResDiagnostic>): DrawableSpec? {
        if (raw == null) return null
        val ref = ResRef.parse(raw)
        if (ref == null || (ref.type != ResType.DRAWABLE && ref.type != ResType.MIPMAP && ref.type != ResType.COLOR)) {
            diags += ResDiagnostic(
                ResSeverity.WARNING,
                ResCodes.INVALID_VALUE,
                "'$raw' is not a drawable reference",
                span,
            )
            return DrawableSpec.Placeholder(raw, "invalid drawable reference")
        }
        if (ref.type == ResType.COLOR) {
            return DrawableSpec.Solid(color(raw, span, diags) ?: ResourceResolver2.PLACEHOLDER_COLOR)
        }
        val resolved = resolveDrawable(ref.name, span)
        diags += resolved.diagnostics
        return resolved.spec
    }

    private fun convert(el: XmlElement, diags: MutableList<ResDiagnostic>, depth: Int): DrawableSpec {
        if (depth > 16) {
            diags += ResDiagnostic(ResSeverity.ERROR, ResCodes.RESOURCE_CYCLE, "drawable nesting too deep", el.span)
            return DrawableSpec.Placeholder(el.localName, "nesting too deep")
        }
        // <item android:drawable="@drawable/x"/> and friends delegate to the reference.
        el.attrValue("drawable")?.let { ref ->
            if (el.localName == "item" || el.children.isEmpty()) {
                drawableRef(ref, el.span, diags)?.let { return it }
            }
        }
        return when (el.localName) {
            "selector", "animated-selector" -> DrawableSpec.Selector(
                el.childrenNamed("item").map { item ->
                    val inner = item.children.firstOrNull()
                    val spec = when {
                        inner != null -> convert(inner, diags, depth + 1)
                        item.attrValue("drawable") != null ->
                            drawableRef(item.attrValue("drawable"), item.span, diags)
                                ?: DrawableSpec.Placeholder("item", "missing drawable")
                        item.attrValue("color") != null ->
                            DrawableSpec.Solid(
                                color(item.attrValue("color"), item.span, diags) ?: ResourceResolver2.PLACEHOLDER_COLOR,
                            )
                        else -> DrawableSpec.Placeholder("item", "empty selector item")
                    }
                    StateSpec.fromAttrs(item) to spec
                },
            )
            "shape" -> convertShape(el, diags)
            "layer-list" -> DrawableSpec.LayerList(
                el.childrenNamed("item").map { item ->
                    val inner = item.children.firstOrNull()
                    val spec = when {
                        inner != null -> convert(inner, diags, depth + 1)
                        else -> drawableRef(item.attrValue("drawable"), item.span, diags)
                            ?: DrawableSpec.Placeholder("layer", "missing drawable")
                    }
                    DrawableSpec.LayerList.Layer(
                        drawable = spec,
                        id = item.attrValue("id")?.let { ResRef.parse(it)?.name },
                        insetPx = listOf(
                            dimenPx(item.attrValue("left"), item.span, diags) ?: 0f,
                            dimenPx(item.attrValue("top"), item.span, diags) ?: 0f,
                            dimenPx(item.attrValue("right"), item.span, diags) ?: 0f,
                            dimenPx(item.attrValue("bottom"), item.span, diags) ?: 0f,
                        ),
                        gravity = item.attrValue("gravity"),
                    )
                },
            )
            "inset" -> DrawableSpec.Inset(
                drawable = el.children.firstOrNull()?.let { convert(it, diags, depth + 1) }
                    ?: drawableRef(el.attrValue("drawable"), el.span, diags)
                    ?: DrawableSpec.Placeholder("inset", "missing drawable"),
                insetPx = listOf(
                    dimenPx(el.attrValue("insetLeft"), el.span, diags) ?: 0f,
                    dimenPx(el.attrValue("insetTop"), el.span, diags) ?: 0f,
                    dimenPx(el.attrValue("insetRight"), el.span, diags) ?: 0f,
                    dimenPx(el.attrValue("insetBottom"), el.span, diags) ?: 0f,
                ),
            )
            "ripple" -> DrawableSpec.Ripple(
                colorArgb = color(el.attrValue("color"), el.span, diags),
                content = el.children.firstOrNull { it.localName == "item" }?.let { item ->
                    item.children.firstOrNull()?.let { convert(it, diags, depth + 1) }
                        ?: drawableRef(item.attrValue("drawable"), item.span, diags)
                },
            )
            "vector" -> convertVector(el, diags)
            "animated-vector" -> {
                val target = el.attrValue("drawable")
                if (target != null) {
                    drawableRef(target, el.span, diags)
                        ?: DrawableSpec.Placeholder("animated-vector", "missing drawable")
                } else {
                    DrawableSpec.Placeholder("animated-vector", "no android:drawable")
                }
            }
            "bitmap" -> DrawableSpec.BitmapRef(
                source = el.attrValue("src") ?: "",
                tileMode = el.attrValue("tileMode"),
                gravity = el.attrValue("gravity"),
            )
            "nine-patch" -> DrawableSpec.BitmapRef(el.attrValue("src") ?: "", null, el.attrValue("gravity"))
            "clip" -> DrawableSpec.Clip(
                drawable = el.children.firstOrNull()?.let { convert(it, diags, depth + 1) }
                    ?: drawableRef(el.attrValue("drawable"), el.span, diags)
                    ?: DrawableSpec.Placeholder("clip", "missing drawable"),
                gravity = el.attrValue("gravity"),
                orientation = el.attrValue("clipOrientation"),
            )
            "scale" -> DrawableSpec.Scale(
                drawable = el.children.firstOrNull()?.let { convert(it, diags, depth + 1) }
                    ?: drawableRef(el.attrValue("drawable"), el.span, diags)
                    ?: DrawableSpec.Placeholder("scale", "missing drawable"),
                scaleWidth = el.attrValue("scaleWidth")?.let { resolver.parseFraction(it) },
                scaleHeight = el.attrValue("scaleHeight")?.let { resolver.parseFraction(it) },
            )
            "rotate" -> DrawableSpec.Rotate(
                drawable = el.children.firstOrNull()?.let { convert(it, diags, depth + 1) }
                    ?: drawableRef(el.attrValue("drawable"), el.span, diags)
                    ?: DrawableSpec.Placeholder("rotate", "missing drawable"),
                fromDegrees = el.attrValue("fromDegrees")?.toFloatOrNull() ?: 0f,
                toDegrees = el.attrValue("toDegrees")?.toFloatOrNull() ?: 360f,
            )
            "color" -> DrawableSpec.Solid(
                color(el.attrValue("color"), el.span, diags) ?: ResourceResolver2.PLACEHOLDER_COLOR,
            )
            else -> {
                diags += ResDiagnostic(
                    ResSeverity.WARNING,
                    ResCodes.UNKNOWN_DRAWABLE,
                    "unknown drawable <${el.localName}>; placeholder shown, preview continues",
                    el.span,
                )
                DrawableSpec.Placeholder(el.localName, "unknown drawable tag")
            }
        }
    }

    private fun convertShape(el: XmlElement, diags: MutableList<ResDiagnostic>): DrawableSpec.Shape {
        val corners = el.child("corners")
        val gradientEl = el.child("gradient")
        val stroke = el.child("stroke")
        val padding = el.child("padding")
        val size = el.child("size")
        return DrawableSpec.Shape(
            shape = el.attrValue("shape") ?: "rectangle",
            fillColor = color(el.child("solid")?.attrValue("color"), el.span, diags),
            gradient = gradientEl?.let { g ->
                GradientSpec(
                    kind = g.attrValue("type") ?: "linear",
                    startColor = color(g.attrValue("startColor"), g.span, diags),
                    centerColor = color(g.attrValue("centerColor"), g.span, diags),
                    endColor = color(g.attrValue("endColor"), g.span, diags),
                    angle = g.attrValue("angle")?.toIntOrNull() ?: 0,
                    centerX = g.attrValue("centerX")?.toFloatOrNull() ?: 0.5f,
                    centerY = g.attrValue("centerY")?.toFloatOrNull() ?: 0.5f,
                    radiusPx = dimenPx(g.attrValue("gradientRadius"), g.span, diags),
                )
            },
            strokeColor = color(stroke?.attrValue("color"), el.span, diags),
            strokeWidthPx = dimenPx(stroke?.attrValue("width"), el.span, diags) ?: 0f,
            dashWidthPx = dimenPx(stroke?.attrValue("dashWidth"), el.span, diags),
            dashGapPx = dimenPx(stroke?.attrValue("dashGap"), el.span, diags),
            cornerRadiusPx = dimenPx(corners?.attrValue("radius"), el.span, diags) ?: 0f,
            cornersPx = listOf(
                dimenPx(corners?.attrValue("topLeftRadius"), el.span, diags) ?: 0f,
                dimenPx(corners?.attrValue("topRightRadius"), el.span, diags) ?: 0f,
                dimenPx(corners?.attrValue("bottomRightRadius"), el.span, diags) ?: 0f,
                dimenPx(corners?.attrValue("bottomLeftRadius"), el.span, diags) ?: 0f,
            ),
            paddingPx = listOf(
                dimenPx(padding?.attrValue("left"), el.span, diags) ?: 0f,
                dimenPx(padding?.attrValue("top"), el.span, diags) ?: 0f,
                dimenPx(padding?.attrValue("right"), el.span, diags) ?: 0f,
                dimenPx(padding?.attrValue("bottom"), el.span, diags) ?: 0f,
            ),
            widthPx = dimenPx(size?.attrValue("width"), el.span, diags),
            heightPx = dimenPx(size?.attrValue("height"), el.span, diags),
            innerRadiusRatio = el.attrValue("innerRadiusRatio")?.toFloatOrNull(),
            thicknessRatio = el.attrValue("thicknessRatio")?.toFloatOrNull(),
        )
    }

    private fun convertVector(el: XmlElement, diags: MutableList<ResDiagnostic>): DrawableSpec.Vector {
        val paths = mutableListOf<DrawableSpec.Vector.VectorPath>()
        fun collect(node: XmlElement) {
            for (child in node.children) {
                when (child.localName) {
                    "path" -> paths += DrawableSpec.Vector.VectorPath(
                        name = child.attrValue("name"),
                        pathData = child.attrValue("pathData") ?: "",
                        fillColor = color(child.attrValue("fillColor"), child.span, diags),
                        strokeColor = color(child.attrValue("strokeColor"), child.span, diags),
                        strokeWidth = child.attrValue("strokeWidth")?.toFloatOrNull() ?: 0f,
                        fillAlpha = child.attrValue("fillAlpha")?.toFloatOrNull() ?: 1f,
                        strokeAlpha = child.attrValue("strokeAlpha")?.toFloatOrNull() ?: 1f,
                    )
                    "group", "clip-path" -> collect(child)
                    else -> diags += ResDiagnostic(
                        ResSeverity.WARNING,
                        ResCodes.UNKNOWN_DRAWABLE,
                        "unknown vector child <${child.localName}>; skipped",
                        child.span,
                    )
                }
            }
        }
        collect(el)
        return DrawableSpec.Vector(
            widthDp = dimenPx(el.attrValue("width"), el.span, diags)?.div(resolver.device.density) ?: 24f,
            heightDp = dimenPx(el.attrValue("height"), el.span, diags)?.div(resolver.device.density) ?: 24f,
            viewportWidth = el.attrValue("viewportWidth")?.toFloatOrNull() ?: 24f,
            viewportHeight = el.attrValue("viewportHeight")?.toFloatOrNull() ?: 24f,
            paths = paths,
            tintArgb = color(el.attrValue("tint"), el.span, diags),
        )
    }
}

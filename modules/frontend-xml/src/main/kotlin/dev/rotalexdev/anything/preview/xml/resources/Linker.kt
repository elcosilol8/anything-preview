package dev.rotalexdev.anything.preview.xml.resources

/**
 * Link step + typed resolution.
 *
 * [ResourceLinker.link] merges source sets with overlay priority, reports
 * same-priority duplicates as errors and cross-priority shadowing as info,
 * and allocates stable ids. [ResourceResolver2] then turns raw attribute
 * strings into typed values following reference chains (`@color/a` ->
 * `?attr/colorPrimary` -> `@color/brand` -> `#FF…`), with cycle detection.
 *
 * Degradation contract (10A): resolution NEVER throws on user input and
 * never returns "nothing" — an unresolvable reference yields a visible
 * placeholder value plus a diagnostic carrying the span, so the preview
 * renders and the IDE can offer a quick fix at the exact text.
 */
public object ResourceLinker {

    public fun link(sourceSets: List<SourceSet>): LinkResult {
        val diags = mutableListOf<ResDiagnostic>()
        // Group by (key, qualifiers): variants coexist, exact duplicates merge by priority.
        val byVariant = linkedMapOf<Pair<ResourceKey, QualifierSet>, MutableList<ResourceEntry>>()
        for (set in sourceSets) {
            for (entry in set.entries) {
                byVariant.getOrPut(entry.key to entry.qualifiers) { mutableListOf() } += entry
            }
        }
        val variants = linkedMapOf<ResourceKey, MutableList<ResourceEntry>>()
        for ((variantKey, group) in byVariant) {
            val sorted = group.sortedByDescending { it.priority }
            val winner = sorted.first()
            for (loser in sorted.drop(1)) {
                if (loser.priority == winner.priority) {
                    diags += ResDiagnostic(
                        ResSeverity.ERROR,
                        ResCodes.DUPLICATE_RESOURCE,
                        "duplicate ${winner.key} (${winner.variantLabel}) also defined in ${loser.origin}; first wins",
                        loser.span,
                    )
                } else {
                    diags += ResDiagnostic(
                        ResSeverity.INFO,
                        ResCodes.SHADOWED_RESOURCE,
                        "${loser.key} from ${loser.origin} shadowed by ${winner.origin} (overlay priority)",
                        loser.span,
                    )
                }
            }
            variants.getOrPut(variantKey.first) { mutableListOf() } += winner
        }
        // Deterministic variant order: overlay priority first (best-match tie-break).
        val finalVariants = variants.mapValues { (_, list) ->
            list.sortedWith(compareByDescending<ResourceEntry> { it.priority }.thenBy { it.qualifiers.suffix() })
        }
        val allocated = IdAllocator.allocate(finalVariants.keys)
        val ids = finalVariants.keys
            .filter { it.type == ResType.ID }
            .associate { it.name to allocated.getValue(it) }
        val attrDefs = mutableMapOf<String, AttrDef>()
        val styleables = mutableMapOf<String, List<String>>()
        for ((key, list) in finalVariants) {
            for (entry in list) {
                when (val v = entry.value) {
                    is ResValue.Attr -> attrDefs.putIfAbsent(v.def.name, v.def)
                    is ResValue.Styleable -> styleables.putIfAbsent(key.name, v.attrNames)
                    else -> Unit
                }
            }
        }
        return LinkResult(LinkedResources(finalVariants, ids, attrDefs, styleables), diags)
    }

    /** Convenience: compile + link several `res/` trees in overlay order (highest priority first). */
    public fun linkTrees(trees: List<Triple<String, Int, Map<String, String?>>>): LinkResult {
        val diags = mutableListOf<ResDiagnostic>()
        val sets = trees.map { (name, priority, files) ->
            val compiled = ValuesXml.compileResTree(files, name, priority)
            diags += compiled.diagnostics
            SourceSet(name, priority, compiled.entries)
        }
        val linked = link(sets)
        return LinkResult(linked.table, diags + linked.diagnostics)
    }
}

/** A theme: attr name -> raw value, with parent chain and overlay support. */
public data class ResTheme(
    public val name: String,
    public val attributes: Map<String, String> = emptyMap(),
    public val parent: ResTheme? = null,
    public val isDark: Boolean = false,
) {
    public fun lookup(attr: String): String? {
        var current: ResTheme? = this
        val seen = mutableSetOf<String>()
        while (current != null && seen.add(current.name)) {
            current.attributes[attr]?.let { return it }
            current = current.parent
        }
        return null
    }

    public fun overlay(overrides: Map<String, String>, name: String = this.name): ResTheme =
        copy(name = name, attributes = attributes + overrides)

    /**
     * Builds a theme from a linked `@style/Theme.X` entry: the style chain is
     * flattened (child wins) and becomes the attribute map. This is how an
     * app theme defined in `values/themes.xml` drives `?attr/...`.
     */
    public companion object {
        public fun fromStyle(
            styleName: String,
            table: LinkedResources,
            device: DeviceConfig,
            diagnostics: MutableList<ResDiagnostic>? = null,
        ): ResTheme {
            val flat = StyleFlattener.flatten(styleName, table, device, diagnostics)
            return ResTheme(name = styleName, attributes = flat, isDark = "Dark" in styleName)
        }
    }
}

public object StyleFlattener {
    /**
     * Flattens a style inheritance chain (explicit `parent=`, implicit dotted
     * parent, `@style/` prefix tolerated) into attr -> raw value, child wins.
     * Cycles and missing parents are diagnostics; whatever resolved is kept.
     */
    public fun flatten(
        styleName: String,
        table: LinkedResources,
        device: DeviceConfig,
        diagnostics: MutableList<ResDiagnostic>? = null,
        span: ResSpan? = null,
    ): Map<String, String> {
        val chain = mutableListOf<StyleValue>()
        val seen = mutableSetOf<String>()
        var current: String? = styleName.removePrefix("@style/").removePrefix("@android:style/")
        while (current != null) {
            if (!seen.add(current)) {
                diagnostics?.add(
                    ResDiagnostic(
                        ResSeverity.ERROR,
                        ResCodes.RESOURCE_CYCLE,
                        "style parent cycle at '@style/$current'",
                        span,
                    ),
                )
                break
            }
            val entry = table.lookup(ResourceKey(ResType.STYLE, current), device)
            val style = (entry?.value as? ResValue.Style)?.style
            if (style == null) {
                // A missing leaf style is an error at the use site; a missing
                // parent (often a platform/library theme) is a warning.
                val severity = if (chain.isEmpty()) ResSeverity.ERROR else ResSeverity.WARNING
                diagnostics?.add(
                    ResDiagnostic(
                        severity,
                        ResCodes.UNRESOLVED_STYLE_PARENT,
                        "style '@style/$current' is not defined",
                        span,
                    ),
                )
                break
            }
            chain += style
            current = style.effectiveParent?.removePrefix("@style/")?.removePrefix("@android:style/")
        }
        val merged = linkedMapOf<String, String>()
        for (style in chain.asReversed()) {
            for (item in style.items) merged[item.attrName] = item.rawValue
        }
        return merged
    }
}

/** Typed result of resolving one raw attribute value. Placeholders are values, not failures. */
public sealed interface TypedValue {
    public data class Text(public val value: String) : TypedValue
    public data class Color(public val argb: Int) : TypedValue
    public data class DimenPx(public val px: Float, public val raw: String) : TypedValue
    public data class Bool(public val value: Boolean) : TypedValue
    public data class IntValue(public val value: Int) : TypedValue
    public data class FloatValue(public val value: Float) : TypedValue
    public data class Fraction(public val value: Float) : TypedValue
    public data class DrawableRef(public val name: String, public val entry: ResourceEntry?) : TypedValue
    public data class LayoutRef(public val name: String, public val entry: ResourceEntry?) : TypedValue
    public data class IdRef(public val name: String, public val id: Int?) : TypedValue
    public data class EnumValue(public val symbol: String, public val value: Int) : TypedValue

    /** Visible stand-in for anything unresolvable; [reason] explains, [raw] is the source text. */
    public data class Placeholder(public val raw: String, public val reason: String) : TypedValue

    public val isPlaceholder: Boolean get() = this is Placeholder
}

public data class Resolution(
    public val value: TypedValue,
    public val diagnostics: List<ResDiagnostic>,
    /** Reference chain followed, e.g. `[@color/a, ?attr/colorPrimary, @color/brand]`. */
    public val chain: List<String> = emptyList(),
)

public class ResourceResolver2(
    public val table: LinkedResources,
    public val device: DeviceConfig = DeviceConfig.PHONE,
    public val theme: ResTheme? = null,
    public val fontScale: Float = 1f,
) {
    /** Resolves any raw attribute value; [expected] steers literal coercion. */
    public fun resolve(raw: String, expected: ResType? = null, span: ResSpan? = null): Resolution {
        val diags = mutableListOf<ResDiagnostic>()
        val chain = mutableListOf<String>()
        val value = resolveInner(raw.trim(), expected, span, diags, chain, depth = 0)
        return Resolution(value, diags, chain)
    }

    private fun resolveInner(
        raw: String,
        expected: ResType?,
        span: ResSpan?,
        diags: MutableList<ResDiagnostic>,
        chain: MutableList<String>,
        depth: Int,
    ): TypedValue {
        if (depth > MAX_DEPTH) {
            diags +=
                ResDiagnostic(ResSeverity.ERROR, ResCodes.RESOURCE_CYCLE, "reference chain too deep at '$raw'", span)
            return TypedValue.Placeholder(raw, "reference cycle")
        }
        val ref = ResRef.parse(raw)
        if (ref == null) return coerceLiteral(raw, expected, span, diags)
        if (raw in chain) {
            diags += ResDiagnostic(
                ResSeverity.ERROR,
                ResCodes.RESOURCE_CYCLE,
                "resource reference cycle: ${(chain + raw).joinToString(" -> ")}",
                span,
            )
            return TypedValue.Placeholder(raw, "reference cycle")
        }
        chain += raw
        if (ref.themeAttr) {
            val themed = theme?.lookup(ref.name)
            if (themed == null) {
                diags += ResDiagnostic(
                    ResSeverity.WARNING,
                    ResCodes.UNRESOLVED_THEME_ATTR,
                    "theme attribute '?attr/${ref.name}' is not defined by theme '${theme?.name ?: "<none>"}'",
                    span,
                )
                return TypedValue.Placeholder(raw, "unresolved theme attribute")
            }
            return resolveInner(themed, expected, span, diags, chain, depth + 1)
        }
        if (ref.platform) {
            platformValue(ref)?.let { return coerceLiteral(it, expected ?: ref.type, span, diags) }
            diags += ResDiagnostic(
                ResSeverity.WARNING,
                ResCodes.UNRESOLVED_RESOURCE,
                "platform resource '$raw' has no preview stub; placeholder shown",
                span,
            )
            return placeholderFor(ref, raw)
        }
        if (ref.type == ResType.ID) {
            val id = table.idOf(ref.name)
            if (id == null && !ref.create) {
                diags += ResDiagnostic(
                    ResSeverity.WARNING,
                    ResCodes.UNRESOLVED_RESOURCE,
                    "id '@id/${ref.name}' was never declared with @+id/${ref.name}",
                    span,
                )
            }
            return TypedValue.IdRef(ref.name, id)
        }
        val entry = table.lookup(ref.key, device)
        if (entry == null) {
            val existsButContradicts = table.contains(ref.key)
            diags += ResDiagnostic(
                ResSeverity.ERROR,
                ResCodes.UNRESOLVED_RESOURCE,
                if (existsButContradicts) {
                    "'$raw' exists but no variant matches this device (${deviceSummary()})"
                } else {
                    "unresolved resource '$raw'"
                },
                span,
            )
            return placeholderFor(ref, raw)
        }
        return when (val v = entry.value) {
            is ResValue.Scalar -> resolveInner(v.raw, expected ?: ref.type, span, diags, chain, depth + 1)
            is ResValue.FileRes -> when (ref.type) {
                ResType.DRAWABLE, ResType.MIPMAP -> TypedValue.DrawableRef(ref.name, entry)
                ResType.LAYOUT -> TypedValue.LayoutRef(ref.name, entry)
                else -> TypedValue.Text(v.path)
            }
            is ResValue.Id -> TypedValue.IdRef(ref.name, table.idOf(ref.name))
            is ResValue.Style -> TypedValue.Placeholder(raw, "style used as a value")
            is ResValue.StringArray -> TypedValue.Text(v.items.joinToString(", "))
            is ResValue.TypedArray -> TypedValue.Text(v.items.joinToString(", "))
            is ResValue.Plurals -> TypedValue.Text(v.items.firstOrNull()?.rawValue ?: "")
            is ResValue.Attr, is ResValue.Styleable -> TypedValue.Placeholder(raw, "attr used as a value")
        }
    }

    private fun placeholderFor(ref: ResRef, raw: String): TypedValue = when (ref.type) {
        ResType.DRAWABLE, ResType.MIPMAP -> TypedValue.DrawableRef(ref.name, null)
        ResType.LAYOUT -> TypedValue.LayoutRef(ref.name, null)
        ResType.COLOR -> TypedValue.Color(PLACEHOLDER_COLOR)
        ResType.DIMEN -> TypedValue.DimenPx(0f, raw)
        ResType.STRING -> TypedValue.Text("@${ref.name}")
        else -> TypedValue.Placeholder(raw, "unresolved ${ref.type.dirName}")
    }

    private fun deviceSummary(): String =
        "${device.locale}, ${if (device.nightMode == NightMode.NIGHT) "night" else "notnight"}, " +
            "${device.orientation.name.lowercase()}, sw${device.smallestWidthDp}dp, api ${device.apiLevel}"

    /** Coerces a literal (`#RGB`, `16dp`, `true`, `50%`, …) to the expected type. */
    public fun coerceLiteral(
        raw: String,
        expected: ResType?,
        span: ResSpan? = null,
        diags: MutableList<ResDiagnostic> = mutableListOf(),
    ): TypedValue {
        val value = raw.trim()
        return when (expected) {
            ResType.COLOR -> parseColor(value)?.let { TypedValue.Color(it) } ?: invalid(raw, "color", span, diags)
            ResType.DIMEN -> parseDimenPx(value)?.let { TypedValue.DimenPx(it, value) }
                ?: invalid(raw, "dimen", span, diags)
            ResType.BOOL -> value.toBooleanStrictOrNull()?.let { TypedValue.Bool(it) }
                ?: invalid(raw, "bool", span, diags)
            ResType.INTEGER -> ValuesXml.parseIntLiteral(value)?.let { TypedValue.IntValue(it) }
                ?: invalid(raw, "integer", span, diags)
            ResType.FRACTION -> parseFraction(value)?.let { TypedValue.Fraction(it) }
                ?: invalid(raw, "fraction", span, diags)
            else -> when {
                value.startsWith("#") -> parseColor(value)?.let { TypedValue.Color(it) } ?: TypedValue.Text(value)
                DIMEN_PATTERN.matches(value) -> TypedValue.DimenPx(parseDimenPx(value) ?: 0f, value)
                value == "true" || value == "false" -> TypedValue.Bool(value.toBoolean())
                else -> TypedValue.Text(value)
            }
        }
    }

    private fun invalid(raw: String, what: String, span: ResSpan?, diags: MutableList<ResDiagnostic>): TypedValue {
        diags += ResDiagnostic(ResSeverity.ERROR, ResCodes.INVALID_VALUE, "'$raw' is not a valid $what", span)
        return TypedValue.Placeholder(raw, "invalid $what")
    }

    /** `#RGB`, `#ARGB`, `#RRGGBB`, `#AARRGGBB` -> ARGB int. */
    public fun parseColor(raw: String): Int? {
        val hex = raw.trim().removePrefix("#")
        if (hex.isEmpty() || hex.any { it !in "0123456789abcdefABCDEF" }) return null
        val v = hex.toLongOrNull(16) ?: return null
        return when (hex.length) {
            3 -> { // RGB -> FFRRGGBB, nibbles doubled
                val r = (v shr 8) and 0xF
                val g = (v shr 4) and 0xF
                val b = v and 0xF
                (0xFF shl 24) or ((r * 17).toInt() shl 16) or ((g * 17).toInt() shl 8) or (b * 17).toInt()
            }
            4 -> {
                val a = (v shr 12) and 0xF
                val r = (v shr 8) and 0xF
                val g = (v shr 4) and 0xF
                val b = v and 0xF
                ((a * 17).toInt() shl 24) or ((r * 17).toInt() shl 16) or ((g * 17).toInt() shl 8) or (b * 17).toInt()
            }
            6 -> (0xFF shl 24) or v.toInt()
            8 -> v.toInt()
            else -> null
        }
    }

    /** `16dp`, `14sp`, `2px`, `12pt`, `0.5in`, `10mm` -> px for this device. */
    public fun parseDimenPx(raw: String): Float? {
        val m = DIMEN_PATTERN.matchEntire(raw.trim()) ?: return null
        val amount = m.groupValues[1].toFloatOrNull() ?: return null
        return when (m.groupValues[2]) {
            "px" -> amount
            "dp", "dip" -> amount * device.density
            "sp" -> amount * device.density * fontScale
            "pt" -> amount * device.densityDpi / 72f
            "in" -> amount * device.densityDpi
            "mm" -> amount * device.densityDpi / 25.4f
            else -> null
        }
    }

    /** `50%` (of parent) and `50%p` both parse to 0.5; distinction kept by caller if needed. */
    public fun parseFraction(raw: String): Float? {
        val v = raw.trim()
        val percent = when {
            v.endsWith("%p") -> v.dropLast(2).toFloatOrNull()
            v.endsWith("%") -> v.dropLast(1).toFloatOrNull()
            else -> return v.toFloatOrNull()
        }
        return percent?.div(100f)
    }

    /** Resolves `@string/x` and applies `String.format`-style `%1$s` / `%d` args. */
    public fun resolveString(raw: String, args: List<Any> = emptyList(), span: ResSpan? = null): Resolution {
        val base = resolve(raw, ResType.STRING, span)
        val text = (base.value as? TypedValue.Text)?.value ?: return base
        if (args.isEmpty() || '%' !in text) return base
        val formatted = try {
            String.format(text, *args.toTypedArray())
        } catch (e: Exception) {
            return Resolution(
                TypedValue.Text(text),
                base.diagnostics + ResDiagnostic(
                    ResSeverity.WARNING,
                    ResCodes.INVALID_VALUE,
                    "string format failed for '$text': ${e.message}",
                    span,
                ),
                base.chain,
            )
        }
        return Resolution(TypedValue.Text(formatted), base.diagnostics, base.chain)
    }

    /** Picks the plurals form for [quantity] (`one`/`other`/… simplified CLDR for preview). */
    public fun resolvePlural(name: String, quantity: Int, span: ResSpan? = null): Resolution {
        val entry = table.lookup(ResourceKey(ResType.PLURALS, name), device)
        val plurals = (entry?.value as? ResValue.Plurals)?.items
        if (plurals == null) {
            return Resolution(
                TypedValue.Placeholder("@plurals/$name", "unresolved plurals"),
                listOf(
                    ResDiagnostic(
                        ResSeverity.ERROR,
                        ResCodes.UNRESOLVED_RESOURCE,
                        "unresolved plurals '@plurals/$name'",
                        span,
                    ),
                ),
            )
        }
        val wanted = when (quantity) {
            0 -> "zero";
            1 -> "one";
            2 -> "two";
            else -> "other"
        }
        val picked = plurals.firstOrNull { it.quantity == wanted }
            ?: plurals.firstOrNull { it.quantity == "other" }
            ?: plurals.firstOrNull()
        val text = picked?.rawValue ?: ""
        return resolveString(text, listOf(quantity), span)
    }

    /** Small built-in stub set so `@android:color/white` etc. preview sensibly. */
    private fun platformValue(ref: ResRef): String? = when (ref.type to ref.name) {
        ResType.COLOR to "white" -> "#FFFFFFFF"
        ResType.COLOR to "black" -> "#FF000000"
        ResType.COLOR to "transparent" -> "#00000000"
        ResType.COLOR to "darker_gray" -> "#FFAAAAAA"
        ResType.COLOR to "background_dark" -> "#FF000000"
        ResType.COLOR to "background_light" -> "#FFFFFFFF"
        ResType.STRING to "ok" -> "OK"
        ResType.STRING to "cancel" -> "Cancel"
        ResType.STRING to "yes" -> "Yes"
        ResType.STRING to "no" -> "No"
        else -> null
    }

    public companion object {
        public const val MAX_DEPTH: Int = 32

        /** Magenta: the classic "missing texture" signal, impossible to mistake for design. */
        public const val PLACEHOLDER_COLOR: Int = 0xFFFF00FF.toInt()
        private val DIMEN_PATTERN = Regex("""(-?\d+(?:\.\d+)?)(px|dp|dip|sp|pt|in|mm)""")
    }
}

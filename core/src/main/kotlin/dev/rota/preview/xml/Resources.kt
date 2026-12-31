package dev.rota.preview.xml

/**
 * Resource table and reference resolution.
 *
 * A [ResourceTable] is an immutable snapshot of everything a layout can
 * reference: strings, colors, dimensions, booleans, integers, styles,
 * drawable names and nested layout sources (for `<include>`). It can be
 * built with the DSL, parsed from a `res/values XML files` document, or layered
 * with [ResourceTable.overlay] so app resources win over library ones.
 *
 * [ResourceResolver] turns raw attribute strings (`@string/title`,
 * `?attr/colorPrimary`, `#FF0000`, `16dp`, …) into typed values, following
 * reference chains with cycle detection.
 */

public enum class ResourceType { STRING, COLOR, DIMEN, BOOL, INTEGER, STYLE, DRAWABLE, LAYOUT, ID, ATTR, UNKNOWN }

/** A parsed `@type/name`, `@+id/name`, `@android:type/name` or `?attr/name`. */
public data class ResourceRef(
    public val type: ResourceType,
    public val name: String,
    /** `true` for `@+id/...` declarations. */
    public val create: Boolean = false,
    /** `true` for `@android:...` platform resources. */
    public val platform: Boolean = false,
    /** `true` for `?attr/...` theme references. */
    public val themeAttribute: Boolean = false,
) {
    override fun toString(): String = when {
        themeAttribute -> "?attr/$name"
        platform -> "@android:${type.name.lowercase()}/$name"
        create -> "@+${type.name.lowercase()}/$name"
        else -> "@${type.name.lowercase()}/$name"
    }

    public companion object {
        private val REFERENCE = Regex(
            """^([@?])(\+)?(?:(android):)?(?:([A-Za-z_][\w.]*)/)?([A-Za-z_][\w.]*)$""",
        )

        /** Parses a reference, or returns `null` when [raw] is a literal. */
        public fun parse(raw: String): ResourceRef? {
            val value = raw.trim()
            if (!value.startsWith("@") && !value.startsWith("?")) return null
            val match = REFERENCE.matchEntire(value) ?: return null
            val sigil = match.groupValues[1]
            val plus = match.groupValues[2]
            val platform = match.groupValues[3]
            val typeName = match.groupValues[4]
            val name = match.groupValues[5]
            if (sigil == "?") {
                // ?attr/name and the shorthand ?name are both theme lookups.
                return ResourceRef(ResourceType.ATTR, name, themeAttribute = true)
            }
            val type = when (typeName) {
                "string" -> ResourceType.STRING
                "color" -> ResourceType.COLOR
                "dimen" -> ResourceType.DIMEN
                "bool" -> ResourceType.BOOL
                "integer" -> ResourceType.INTEGER
                "style" -> ResourceType.STYLE
                "drawable", "mipmap" -> ResourceType.DRAWABLE
                "layout" -> ResourceType.LAYOUT
                "id" -> ResourceType.ID
                "attr" -> ResourceType.ATTR
                "" -> return null
                else -> ResourceType.UNKNOWN
            }
            return ResourceRef(
                type = type,
                name = name,
                create = plus == "+",
                platform = platform == "android",
            )
        }

        /** The id name declared by `@+id/name` / referenced by `@id/name`. */
        public fun idName(raw: String): String? = parse(raw)?.takeIf { it.type == ResourceType.ID }?.name
    }
}

public data class ResourceTable(
    public val strings: Map<String, String> = emptyMap(),
    public val colors: Map<String, String> = emptyMap(),
    public val dimens: Map<String, String> = emptyMap(),
    public val bools: Map<String, Boolean> = emptyMap(),
    public val integers: Map<String, Int> = emptyMap(),
    public val styles: Map<String, StyleDef> = emptyMap(),
    /** Drawable names known to exist; previews render a placeholder box. */
    public val drawables: Set<String> = emptySet(),
    /** Layout name to XML source, used to resolve `<include>`. */
    public val layouts: Map<String, String> = emptyMap(),
    public val stringArrays: Map<String, List<String>> = emptyMap(),
) {
    /** Layers [other] over this table; entries in [other] win. */
    public fun overlay(other: ResourceTable): ResourceTable = ResourceTable(
        strings = strings + other.strings,
        colors = colors + other.colors,
        dimens = dimens + other.dimens,
        bools = bools + other.bools,
        integers = integers + other.integers,
        styles = styles + other.styles,
        drawables = drawables + other.drawables,
        layouts = layouts + other.layouts,
        stringArrays = stringArrays + other.stringArrays,
    )

    public companion object {
        public val EMPTY: ResourceTable = ResourceTable()

        /**
         * Parses a `res/values` document:
         * `<resources><string name="x">…</string><color …/><dimen …/>
         * <bool …/><integer …/><style …><item name="…">…</item></style>
         * <string-array …><item>…</item></string-array></resources>`.
         * Unknown entries are warnings, not failures.
         */
        public fun fromValuesXml(source: String): PreviewResult<ResourceTable> {
            val bag = DiagnosticBag()
            val document = when (val parsed = XmlParser.parse(source)) {
                is PreviewResult.Success -> parsed.value
                is PreviewResult.Failure -> return parsed
            }
            val root = document.root
            if (root.localName != "resources") {
                bag.error(
                    DiagnosticCode.XML_MALFORMED,
                    "values document root must be <resources>, found <${root.localName}>",
                    root.span,
                )
                return PreviewResult.Failure(bag.snapshot())
            }
            val builder = ResourceTableBuilder()
            for (child in root.children) {
                val name = child.attributeValue("name")
                if (name.isNullOrBlank()) {
                    bag.warning(
                        DiagnosticCode.MISSING_ATTRIBUTE,
                        "<${child.localName}> in values file has no name; skipped",
                        child.span,
                    )
                    continue
                }
                when (child.localName) {
                    "string" -> builder.string(name, unescapeAndroidString(child.text.trim()))

                    "color" -> builder.color(name, child.text.trim())

                    "dimen" -> builder.dimen(name, child.text.trim())

                    "bool" -> child.text.trim().toBooleanStrictOrNull()?.let { builder.bool(name, it) }
                        ?: bag.warning(
                            DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                            "bool '$name' is not true/false: '${child.text.trim()}'",
                            child.span,
                        )

                    "integer" -> child.text.trim().toIntOrNull()?.let { builder.integer(name, it) }
                        ?: bag.warning(
                            DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                            "integer '$name' is not a number: '${child.text.trim()}'",
                            child.span,
                        )

                    "style" -> {
                        val items = child.children
                            .filter { it.localName == "item" }
                            .mapNotNull { item ->
                                val itemName = item.attributeValue("name") ?: return@mapNotNull null
                                // Item names may be android:textSize or textSize.
                                itemName.substringAfter(':') to item.text.trim()
                            }
                            .toMap()
                        builder.style(
                            StyleDef(name, child.attributeValue("parent"), items),
                        )
                    }

                    "string-array", "array" -> builder.stringArray(
                        name,
                        child.children.filter { it.localName == "item" }
                            .map { unescapeAndroidString(it.text.trim()) },
                    )

                    "item" -> when (child.attributeValue("type")) {
                        "color" -> builder.color(name, child.text.trim())

                        "dimen" -> builder.dimen(name, child.text.trim())

                        "bool" -> child.text.trim().toBooleanStrictOrNull()
                            ?.let { builder.bool(name, it) }

                        "integer" -> child.text.trim().toIntOrNull()
                            ?.let { builder.integer(name, it) }

                        "drawable" -> builder.drawable(name)

                        else -> bag.warning(
                            DiagnosticCode.UNKNOWN_TAG,
                            "unsupported <item type=\"${child.attributeValue("type")}\"> '$name'; skipped",
                            child.span,
                        )
                    }

                    else -> bag.warning(
                        DiagnosticCode.UNKNOWN_TAG,
                        "unsupported values entry <${child.localName}> '$name'; skipped",
                        child.span,
                    )
                }
            }
            return PreviewResult.Success(builder.build(), bag.snapshot())
        }
    }
}

/** Android string escapes: `\n`, `\t`, `\'`, `\"`, `\\`, `\@`, `\?`, `\uXXXX`. */
internal fun unescapeAndroidString(raw: String): String {
    if ('\\' !in raw) return raw.removeSurrounding("\"")
    val out = StringBuilder(raw.length)
    var i = 0
    val value = raw.removeSurrounding("\"")
    while (i < value.length) {
        val c = value[i]
        if (c == '\\' && i + 1 < value.length) {
            when (val next = value[i + 1]) {
                'n' -> {
                    out.append('\n')
                    i += 2
                }

                't' -> {
                    out.append('\t')
                    i += 2
                }

                'r' -> {
                    out.append('\r')
                    i += 2
                }

                'u' -> {
                    val hex = value.substring(i + 2, minOf(i + 6, value.length))
                    val code = hex.toIntOrNull(16)
                    if (code != null && hex.length == 4) {
                        out.append(code.toChar())
                        i += 6
                    } else {
                        out.append(next)
                        i += 2
                    }
                }

                else -> {
                    out.append(next)
                    i += 2
                }
            }
        } else {
            out.append(c)
            i++
        }
    }
    return out.toString()
}

@DslMarker
public annotation class PreviewDslMarker

@PreviewDslMarker
public class ResourceTableBuilder {
    private val strings = linkedMapOf<String, String>()
    private val colors = linkedMapOf<String, String>()
    private val dimens = linkedMapOf<String, String>()
    private val bools = linkedMapOf<String, Boolean>()
    private val integers = linkedMapOf<String, Int>()
    private val styles = linkedMapOf<String, StyleDef>()
    private val drawables = linkedSetOf<String>()
    private val layouts = linkedMapOf<String, String>()
    private val stringArrays = linkedMapOf<String, List<String>>()

    public fun string(name: String, value: String) {
        strings[requireName(name)] = value
    }
    public fun color(name: String, value: String) {
        colors[requireName(name)] = value
    }
    public fun color(name: String, value: ColorValue) {
        colors[requireName(name)] = value.toHexString()
    }
    public fun dimen(name: String, value: String) {
        dimens[requireName(name)] = value
    }
    public fun dimen(name: String, dp: Float) {
        dimens[requireName(name)] = "${dp}dp"
    }
    public fun bool(name: String, value: Boolean) {
        bools[requireName(name)] = value
    }
    public fun integer(name: String, value: Int) {
        integers[requireName(name)] = value
    }
    public fun drawable(name: String) {
        drawables += requireName(name)
    }
    public fun layout(name: String, xml: String) {
        layouts[requireName(name)] = xml
    }
    public fun stringArray(name: String, values: List<String>) {
        stringArrays[requireName(name)] = values.toList()
    }
    public fun style(def: StyleDef) {
        styles[def.name] = def
    }

    public fun style(name: String, parent: String? = null, block: StyleBuilder.() -> Unit) {
        val builder = StyleBuilder()
        builder.block()
        styles[requireName(name)] = StyleDef(name, parent, builder.build())
    }

    /** Merges an existing table (for example parsed from a values file). */
    public fun include(table: ResourceTable) {
        strings.putAll(table.strings)
        colors.putAll(table.colors)
        dimens.putAll(table.dimens)
        bools.putAll(table.bools)
        integers.putAll(table.integers)
        styles.putAll(table.styles)
        drawables.addAll(table.drawables)
        layouts.putAll(table.layouts)
        stringArrays.putAll(table.stringArrays)
    }

    public fun build(): ResourceTable = ResourceTable(
        strings = strings.toMap(),
        colors = colors.toMap(),
        dimens = dimens.toMap(),
        bools = bools.toMap(),
        integers = integers.toMap(),
        styles = styles.toMap(),
        drawables = drawables.toSet(),
        layouts = layouts.toMap(),
        stringArrays = stringArrays.toMap(),
    )

    private fun requireName(name: String): String {
        require(name.isNotBlank()) { "resource name must not be blank" }
        return name
    }
}

@PreviewDslMarker
public class StyleBuilder {
    private val items = linkedMapOf<String, String>()

    /** `item("textSize", "16sp")`, or use the [set] operator sugar below. */
    public fun item(name: String, value: String) {
        items[name.substringAfter(':')] = value
    }

    public operator fun String.invoke(value: String) {
        item(this, value)
    }

    internal fun build(): Map<String, String> = items.toMap()
}

public fun resourceTable(block: ResourceTableBuilder.() -> Unit): ResourceTable =
    ResourceTableBuilder().apply(block).build()

/**
 * Resolves raw attribute values against a [ResourceTable] and [Theme].
 * Every method returns `null` and records a diagnostic when a reference
 * cannot be resolved; literals always resolve.
 */
public class ResourceResolver internal constructor(
    public val table: ResourceTable,
    public val theme: Theme,
    internal val bag: DiagnosticBag,
) {
    public constructor(
        table: ResourceTable,
        theme: Theme = Themes.Light,
    ) : this(table, theme, DiagnosticBag())

    /** Diagnostics recorded by resolution calls on this resolver. */
    public val diagnostics: List<Diagnostic> get() = bag.snapshot()

    /**
     * Follows `@type/name` and `?attr/name` chains until a literal remains.
     * [expected] restricts which resource types may appear in the chain.
     */
    internal fun dereference(raw: String, expected: ResourceType?, span: SourceSpan?, path: String?): String? {
        var current = raw.trim()
        val seen = mutableSetOf<String>()
        while (true) {
            val ref = ResourceRef.parse(current) ?: return current
            if (!seen.add(current)) {
                bag.error(DiagnosticCode.RESOURCE_CYCLE, "resource reference cycle at '$current'", span, path)
                return null
            }
            if (ref.themeAttribute) {
                val themed = theme.lookup(ref.name)
                if (themed == null) {
                    bag.warning(
                        DiagnosticCode.UNRESOLVED_THEME_ATTRIBUTE,
                        "theme '${theme.name}' has no attribute '${ref.name}'",
                        span,
                        path,
                    )
                    return null
                }
                current = themed
                continue
            }
            if (expected != null && ref.type != expected && ref.type != ResourceType.ATTR) {
                bag.warning(
                    DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                    "'$current' is a ${ref.type.name.lowercase()} reference, expected ${expected.name.lowercase()}",
                    span,
                    path,
                )
                return null
            }
            current = lookup(ref, span, path) ?: return null
        }
    }

    private fun lookup(ref: ResourceRef, span: SourceSpan?, path: String?): String? {
        if (ref.platform) {
            return PLATFORM_VALUES["${ref.type.name.lowercase()}/${ref.name}"] ?: run {
                bag.warning(
                    DiagnosticCode.UNRESOLVED_RESOURCE,
                    "platform resource '$ref' is not known to the preview",
                    span,
                    path,
                )
                null
            }
        }
        val value: String? = when (ref.type) {
            ResourceType.STRING -> table.strings[ref.name]
            ResourceType.COLOR -> table.colors[ref.name]
            ResourceType.DIMEN -> table.dimens[ref.name]
            ResourceType.BOOL -> table.bools[ref.name]?.toString()
            ResourceType.INTEGER -> table.integers[ref.name]?.toString()
            ResourceType.DRAWABLE -> if (ref.name in table.drawables) ref.name else null
            ResourceType.LAYOUT -> table.layouts[ref.name]
            ResourceType.STYLE, ResourceType.ID, ResourceType.ATTR, ResourceType.UNKNOWN -> null
        }
        if (value == null) {
            bag.warning(
                DiagnosticCode.UNRESOLVED_RESOURCE,
                "resource '$ref' is not defined",
                span,
                path,
            )
        }
        return value
    }

    public fun resolveString(raw: String, span: SourceSpan? = null, path: String? = null): String? =
        dereference(raw, ResourceType.STRING, span, path)?.let(::unescapeAndroidString)

    public fun resolveColor(raw: String, span: SourceSpan? = null, path: String? = null): ColorValue? {
        val literal = dereference(raw, ResourceType.COLOR, span, path) ?: return null
        return ColorValue.parse(literal) ?: run {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "'$raw' is not a valid color",
                span,
                path,
            )
            null
        }
    }

    public fun resolveDimension(raw: String, span: SourceSpan? = null, path: String? = null): Dimension? {
        val literal = dereference(raw, ResourceType.DIMEN, span, path) ?: return null
        return Dimension.parse(literal) ?: run {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "'$raw' is not a valid dimension",
                span,
                path,
            )
            null
        }
    }

    public fun resolveBool(raw: String, span: SourceSpan? = null, path: String? = null): Boolean? {
        val literal = dereference(raw, ResourceType.BOOL, span, path) ?: return null
        return literal.trim().toBooleanStrictOrNull() ?: run {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "'$raw' is not a boolean",
                span,
                path,
            )
            null
        }
    }

    public fun resolveInt(raw: String, span: SourceSpan? = null, path: String? = null): Int? {
        val literal = dereference(raw, ResourceType.INTEGER, span, path) ?: return null
        return literal.trim().toIntOrNull() ?: run {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "'$raw' is not an integer",
                span,
                path,
            )
            null
        }
    }

    public fun resolveFloat(raw: String, span: SourceSpan? = null, path: String? = null): Float? {
        val literal = dereference(raw, null, span, path) ?: return null
        return literal.trim().toFloatOrNull() ?: run {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "'$raw' is not a number",
                span,
                path,
            )
            null
        }
    }

    /** Drawable references resolve to their name; the preview draws a box. */
    public fun resolveDrawableName(raw: String, span: SourceSpan? = null, path: String? = null): String? {
        val ref = ResourceRef.parse(raw.trim())
        if (ref == null) return raw.trim()
        if (ref.themeAttribute) {
            val themed = theme.lookup(ref.name) ?: run {
                bag.warning(
                    DiagnosticCode.UNRESOLVED_THEME_ATTRIBUTE,
                    "theme '${theme.name}' has no attribute '${ref.name}'",
                    span,
                    path,
                )
                return null
            }
            return resolveDrawableName(themed, span, path)
        }
        if (ref.type != ResourceType.DRAWABLE) {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "'$raw' is not a drawable reference",
                span,
                path,
            )
            return null
        }
        if (!ref.platform && ref.name !in table.drawables) {
            bag.info(
                DiagnosticCode.UNRESOLVED_RESOURCE,
                "drawable '${ref.name}' is not in the resource table; placeholder will be drawn",
                span,
                path,
            )
        }
        return ref.name
    }

    private companion object {
        /** The handful of `@android:` values layouts reference constantly. */
        val PLATFORM_VALUES: Map<String, String> = mapOf(
            "string/ok" to "OK",
            "string/cancel" to "Cancel",
            "string/yes" to "Yes",
            "string/no" to "No",
            "color/white" to "#FFFFFFFF",
            "color/black" to "#FF000000",
            "color/transparent" to "#00000000",
            "color/darker_gray" to "#FFAAAAAA",
            "color/holo_blue_light" to "#FF33B5E5",
            "color/holo_green_light" to "#FF99CC00",
            "color/holo_red_light" to "#FFFF4444",
            "dimen/app_icon_size" to "48dp",
        )
    }
}

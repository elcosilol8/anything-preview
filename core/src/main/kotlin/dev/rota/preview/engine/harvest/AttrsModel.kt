package dev.rota.preview.engine.harvest

/**
 * Typed model of an Android `attrs.xml` (the `res/values/attrs.xml` of the
 * framework or of an AAR): top-level `<attr>` declarations with their
 * formats and enum/flag values, and `<declare-styleable>` groupings that say
 * which attributes a widget actually accepts.
 *
 * The styleable grouping is the denominator-relevant part: the framework
 * declares thousands of attributes, but `LinearLayout` only accepts the ones
 * in its styleable (plus the common `View`/`ViewGroup` sets it inherits
 * through `declare-styleable` references in practice). Counting every attr
 * against every tag would be as dishonest as the curated set, in the other
 * direction.
 */
public enum class AttrFormat(public val xmlName: String) {
    REFERENCE("reference"),
    STRING("string"),
    COLOR("color"),
    BOOLEAN("boolean"),
    DIMENSION("dimension"),
    FLOAT("float"),
    INTEGER("integer"),
    FRACTION("fraction"),
    ENUM("enum"),
    FLAGS("flags"),
    ;

    public companion object {
        public fun parse(xmlName: String): AttrFormat? =
            entries.firstOrNull { it.xmlName == xmlName.trim() }

        /** Parses an AAPT `format="reference|color"` attribute value. */
        public fun parseList(raw: String?): Set<AttrFormat> =
            raw?.split('|')?.mapNotNull { parse(it) }?.toSet() ?: emptySet()
    }
}

/** One `<enum name="vertical" value="1"/>` or `<flag .../>` child. */
public data class AttrValueDef(
    public val name: String,
    public val value: Long?,
    public val isFlag: Boolean,
)

/** One `<attr>` declaration, top-level or inline inside a styleable. */
public data class AttrDef(
    public val name: String,
    public val formats: Set<AttrFormat> = emptySet(),
    public val enumValues: List<AttrValueDef> = emptyList(),
    public val flagValues: List<AttrValueDef> = emptyList(),
    /** `min`/`max` of integer/float attrs when declared (AAPT2 extension). */
    public val minValue: Double? = null,
    public val maxValue: Double? = null,
) {
    public val isEnum: Boolean get() = AttrFormat.ENUM in formats || enumValues.isNotEmpty()
    public val isFlags: Boolean get() = AttrFormat.FLAGS in formats || flagValues.isNotEmpty()

    /** Human detail string stored on the surface entry, e.g. `dimension|reference`. */
    public fun detail(): String {
        val base = formats.sortedBy { it.ordinal }.joinToString("|") { it.xmlName }
        return when {
            enumValues.isNotEmpty() -> "$base enum(${enumValues.joinToString(",") { it.name }})"
            flagValues.isNotEmpty() -> "$base flags(${flagValues.joinToString(",") { it.name }})"
            else -> base
        }
    }

    /** Merges a reference (`<attr name="x"/>` in a styleable) with its declaration. */
    public fun mergedWith(declaration: AttrDef?): AttrDef {
        if (declaration == null) return this
        return AttrDef(
            name = name,
            formats = formats.ifEmpty { declaration.formats },
            enumValues = enumValues.ifEmpty { declaration.enumValues },
            flagValues = flagValues.ifEmpty { declaration.flagValues },
            minValue = minValue ?: declaration.minValue,
            maxValue = maxValue ?: declaration.maxValue,
        )
    }
}

/** One `<declare-styleable name="LinearLayout">` with its attribute refs. */
public data class StyleableDef(
    public val name: String,
    public val attributes: List<AttrDef>,
)

/** A whole parsed attrs.xml, with non-fatal problems kept as diagnostics. */
public data class AttrsDocument(
    public val attributes: Map<String, AttrDef>,
    public val styleables: List<StyleableDef>,
    public val diagnostics: List<HarvestDiagnostic> = emptyList(),
) {
    public fun styleable(name: String): StyleableDef? = styleables.firstOrNull { it.name == name }

    /** Styleable attributes resolved against top-level declarations. */
    public fun resolvedAttributes(styleable: StyleableDef): List<AttrDef> =
        styleable.attributes.map { it.mergedWith(attributes[it.name]) }
}

/** A harvest problem that did not stop the harvest (bad line, unknown format…). */
public data class HarvestDiagnostic(
    public val source: String,
    public val line: Int,
    public val message: String,
) {
    override fun toString(): String = "$source:$line: $message"
}

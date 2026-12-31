package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Typed resource records: one record type per resource type, with parsed values.
 */

/** Parse `quantity=text;quantity=text` plurals payloads. */
public fun parsePlurals(value: String): Map<String, String> = value.split(';').mapNotNull { part ->
    val eq = part.indexOf('=')
    if (eq < 0) null else part.substring(0, eq).trim() to part.substring(eq + 1).trim()
}.toMap()

/** Render a plurals payload in quantity order. */
public fun renderPlurals(items: Map<String, String>): String = listOf("zero", "one", "two", "few", "many", "other")
    .mapNotNull { quantity -> items[quantity]?.let { text -> "$quantity=$text" } }
    .joinToString(";")

/** Format argument placeholders in a string resource, in order. */
public fun formatArguments(text: String): List<String> =
    Regex("""%(\d+\$)?[sdf%]""").findAll(text).map { match -> match.value }.toList()

/** Localized string resource with format-argument analysis. */
public data class StringResourceRecord(
    public val name: String,
    public val text: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "StringResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `string/name`. */
    public val key: String get() = "string/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.STRING,
        name = name,
        value = text,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Format placeholders such as `%1$s`, in order. */
    public fun formatArguments(): List<String> = formatArguments(text)

    /** True when the string takes format arguments. */
    public val hasFormatArguments: Boolean get() = formatArguments().isNotEmpty()

    /** True when the string contains HTML markup. */
    public val hasMarkup: Boolean get() = text.contains('<') && text.contains('>')

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): StringResourceRecord {
            require(record.type == ResourceType.STRING) {
                "expected STRING resource, got ${record.type}"
            }
            return StringResourceRecord(
                name = record.name,
                text = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Color resource parsed to ARGB. */
public data class ColorResourceRecord(
    public val name: String,
    public val color: ColorValue,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "ColorResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `color/name`. */
    public val key: String get() = "color/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.COLOR,
        name = name,
        value = color.toHex(),
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** True when the color is fully opaque. */
    public val isOpaque: Boolean get() = color.alpha == 255

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): ColorResourceRecord {
            require(record.type == ResourceType.COLOR) {
                "expected COLOR resource, got ${record.type}"
            }
            return ColorResourceRecord(
                name = record.name,
                color = ColorValue.parse(record.value) ?: ColorValue(0xFF000000),
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Dimension resource parsed to amount and unit. */
public data class DimenResourceRecord(
    public val name: String,
    public val dimension: DimensionValue,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "DimenResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `dimen/name`. */
    public val key: String get() = "dimen/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.DIMEN,
        name = name,
        value = dimension.render(),
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): DimenResourceRecord {
            require(record.type == ResourceType.DIMEN) {
                "expected DIMEN resource, got ${record.type}"
            }
            return DimenResourceRecord(
                name = record.name,
                dimension = DimensionValue.parse(record.value) ?: DimensionValue(0.0, "dp"),
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Boolean resource. */
public data class BoolResourceRecord(
    public val name: String,
    public val value: Boolean,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "BoolResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `bool/name`. */
    public val key: String get() = "bool/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.BOOL,
        name = name,
        value = value.toString(),
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): BoolResourceRecord {
            require(record.type == ResourceType.BOOL) {
                "expected BOOL resource, got ${record.type}"
            }
            return BoolResourceRecord(
                name = record.name,
                value = record.value.equals("true", ignoreCase = true),
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Integer resource. */
public data class IntegerResourceRecord(
    public val name: String,
    public val value: Int,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "IntegerResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `integer/name`. */
    public val key: String get() = "integer/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.INTEGER,
        name = name,
        value = value.toString(),
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): IntegerResourceRecord {
            require(record.type == ResourceType.INTEGER) {
                "expected INTEGER resource, got ${record.type}"
            }
            return IntegerResourceRecord(
                name = record.name,
                value = record.value.toIntOrNull() ?: 0,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Fraction resource as a percentage. */
public data class FractionResourceRecord(
    public val name: String,
    public val percent: Double,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "FractionResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
        require(percent in 0.0..100.0) { "percent must be in [0, 100]" }
    }

    /** Lookup key such as `fraction/name`. */
    public val key: String get() = "fraction/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.FRACTION,
        name = name,
        value = "$percent%",
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): FractionResourceRecord {
            require(record.type == ResourceType.FRACTION) {
                "expected FRACTION resource, got ${record.type}"
            }
            return FractionResourceRecord(
                name = record.name,
                percent = record.value.removeSuffix("%").toDoubleOrNull() ?: 0.0,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Drawable resource file. */
public data class DrawableResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "DrawableResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `drawable/name`. */
    public val key: String get() = "drawable/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.DRAWABLE,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): DrawableResourceRecord {
            require(record.type == ResourceType.DRAWABLE) {
                "expected DRAWABLE resource, got ${record.type}"
            }
            return DrawableResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Layout resource file. */
public data class LayoutResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "LayoutResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `layout/name`. */
    public val key: String get() = "layout/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.LAYOUT,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): LayoutResourceRecord {
            require(record.type == ResourceType.LAYOUT) {
                "expected LAYOUT resource, got ${record.type}"
            }
            return LayoutResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Menu resource file. */
public data class MenuResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "MenuResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `menu/name`. */
    public val key: String get() = "menu/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.MENU,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): MenuResourceRecord {
            require(record.type == ResourceType.MENU) {
                "expected MENU resource, got ${record.type}"
            }
            return MenuResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Navigation graph resource file. */
public data class NavigationResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "NavigationResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `navigation/name`. */
    public val key: String get() = "navigation/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.NAVIGATION,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): NavigationResourceRecord {
            require(record.type == ResourceType.NAVIGATION) {
                "expected NAVIGATION resource, got ${record.type}"
            }
            return NavigationResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Font family resource. */
public data class FontResourceRecord(
    public val name: String,
    public val family: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "FontResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `font/name`. */
    public val key: String get() = "font/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.FONT,
        name = name,
        value = family,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): FontResourceRecord {
            require(record.type == ResourceType.FONT) {
                "expected FONT resource, got ${record.type}"
            }
            return FontResourceRecord(
                name = record.name,
                family = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Raw resource file. */
public data class RawResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "RawResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `raw/name`. */
    public val key: String get() = "raw/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.RAW,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): RawResourceRecord {
            require(record.type == ResourceType.RAW) {
                "expected RAW resource, got ${record.type}"
            }
            return RawResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Arbitrary XML resource file. */
public data class XmlResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "XmlResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `xml/name`. */
    public val key: String get() = "xml/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.XML,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): XmlResourceRecord {
            require(record.type == ResourceType.XML) {
                "expected XML resource, got ${record.type}"
            }
            return XmlResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Mipmap launcher-icon resource. */
public data class MipmapResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "MipmapResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `mipmap/name`. */
    public val key: String get() = "mipmap/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.MIPMAP,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): MipmapResourceRecord {
            require(record.type == ResourceType.MIPMAP) {
                "expected MIPMAP resource, got ${record.type}"
            }
            return MipmapResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Style resource with a parent style name. */
public data class StyleResourceRecord(
    public val name: String,
    public val parent: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "StyleResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `style/name`. */
    public val key: String get() = "style/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.STYLE,
        name = name,
        value = parent,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** True when this style inherits from a Material theme. */
    public val inheritsMaterial: Boolean
        get() = parent.startsWith("Theme.Material") ||
            parent.startsWith("Theme.Material3") ||
            parent.startsWith("@android:style/Theme.Material")

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): StyleResourceRecord {
            require(record.type == ResourceType.STYLE) {
                "expected STYLE resource, got ${record.type}"
            }
            return StyleResourceRecord(
                name = record.name,
                parent = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Custom attribute declaration with its format. */
public data class AttrResourceRecord(
    public val name: String,
    public val format: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "AttrResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `attr/name`. */
    public val key: String get() = "attr/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.ATTR,
        name = name,
        value = format,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): AttrResourceRecord {
            require(record.type == ResourceType.ATTR) {
                "expected ATTR resource, got ${record.type}"
            }
            return AttrResourceRecord(
                name = record.name,
                format = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Id resource. */
public data class IdResourceRecord(
    public val name: String,
    public val value: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "IdResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `id/name`. */
    public val key: String get() = "id/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.ID,
        name = name,
        value = value,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): IdResourceRecord {
            require(record.type == ResourceType.ID) {
                "expected ID resource, got ${record.type}"
            }
            return IdResourceRecord(
                name = record.name,
                value = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Plurals resource keyed by quantity. */
public data class PluralsResourceRecord(
    public val name: String,
    public val items: Map<String, String>,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "PluralsResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `plurals/name`. */
    public val key: String get() = "plurals/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.PLURALS,
        name = name,
        value = renderPlurals(items),
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Quantities present, in CLDR order. */
    public fun quantities(): List<String> =
        listOf("zero", "one", "two", "few", "many", "other").filter { quantity -> quantity in items }

    /** Text for [quantity], falling back to `other`. */
    public fun textFor(quantity: String): String? = items[quantity] ?: items["other"]

    /** True when the mandatory `other` quantity exists. */
    public val hasOther: Boolean get() = "other" in items

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): PluralsResourceRecord {
            require(record.type == ResourceType.PLURALS) {
                "expected PLURALS resource, got ${record.type}"
            }
            return PluralsResourceRecord(
                name = record.name,
                items = parsePlurals(record.value),
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Array resource as an ordered item list. */
public data class ArrayResourceRecord(
    public val name: String,
    public val items: List<String>,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "ArrayResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `array/name`. */
    public val key: String get() = "array/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.ARRAY,
        name = name,
        value = items.joinToString("|"),
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Number of items. */
    public val size: Int get() = items.size

    /** True when every item parses as an integer. */
    public val isIntegerArray: Boolean get() = items.all { item -> item.toIntOrNull() != null }

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): ArrayResourceRecord {
            require(record.type == ResourceType.ARRAY) {
                "expected ARRAY resource, got ${record.type}"
            }
            return ArrayResourceRecord(
                name = record.name,
                items = record.value.split('|').filter { item -> item.isNotEmpty() },
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Animator resource file. */
public data class AnimatorResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "AnimatorResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `animator/name`. */
    public val key: String get() = "animator/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.ANIMATOR,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): AnimatorResourceRecord {
            require(record.type == ResourceType.ANIMATOR) {
                "expected ANIMATOR resource, got ${record.type}"
            }
            return AnimatorResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Transition resource file. */
public data class TransitionResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "TransitionResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `transition/name`. */
    public val key: String get() = "transition/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.TRANSITION,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): TransitionResourceRecord {
            require(record.type == ResourceType.TRANSITION) {
                "expected TRANSITION resource, got ${record.type}"
            }
            return TransitionResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Color state list resource file. */
public data class ColorStateListRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "ColorStateListRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `color-state-list/name`. */
    public val key: String get() = "color-state-list/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.COLOR_STATE_LIST,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): ColorStateListRecord {
            require(record.type == ResourceType.COLOR_STATE_LIST) {
                "expected COLOR_STATE_LIST resource, got ${record.type}"
            }
            return ColorStateListRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** Interpolator resource file. */
public data class InterpolatorResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "InterpolatorResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `interpolator/name`. */
    public val key: String get() = "interpolator/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.INTERPOLATOR,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): InterpolatorResourceRecord {
            require(record.type == ResourceType.INTERPOLATOR) {
                "expected INTERPOLATOR resource, got ${record.type}"
            }
            return InterpolatorResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

/** View animation resource file. */
public data class AnimResourceRecord(
    public val name: String,
    public val path: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "AnimResourceRecord.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `anim/name`. */
    public val key: String get() = "anim/$name"

    /** Convert to the generic resource record. */
    public fun toRecord(): ResourceRecord = ResourceRecord(
        type = ResourceType.ANIM,
        name = name,
        value = path,
        documentId = documentId,
        qualifiers = qualifiers,
        span = span,
        translatable = translatable,
        version = version,
    )

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = toRecord().toEntry()

    /** Companion conversion. */
    public companion object {
        /** Parse from a generic record of the matching type. */
        public fun from(record: ResourceRecord): AnimResourceRecord {
            require(record.type == ResourceType.ANIM) {
                "expected ANIM resource, got ${record.type}"
            }
            return AnimResourceRecord(
                name = record.name,
                path = record.value,
                documentId = record.documentId,
                qualifiers = record.qualifiers,
                span = record.span,
                translatable = record.translatable,
                version = record.version,
            )
        }
    }
}

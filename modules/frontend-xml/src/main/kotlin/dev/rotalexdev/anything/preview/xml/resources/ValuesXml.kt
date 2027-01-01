package dev.rotalexdev.anything.preview.xml.resources

/**
 * Compile step: `res/` files -> [ResourceEntry]s.
 *
 * Covers the full values vocabulary AAPT2 accepts — string (with Android
 * escapes, `formatted`/`translatable`), color, dimen, bool, integer,
 * fraction, style, attr, declare-styleable, string-array / integer-array /
 * array, plurals, and `<item type="...">` aliases including `id` and
 * `drawable` — plus file-based resources (layout, drawable, menu, …) where
 * the directory suffix supplies the qualifiers and the file name the key.
 * Unknown entries are warnings with spans, never failures: one bad entry
 * must not blank the preview.
 */
public object ValuesXml {

    public data class CompileResult(
        public val entries: List<ResourceEntry>,
        public val diagnostics: List<ResDiagnostic>,
    )

    /**
     * Compiles one values file. [dirName] is the containing directory
     * (`values`, `values-es`, `values-night-v21`) and supplies qualifiers.
     */
    public fun compileValues(
        file: String,
        dirName: String,
        source: String,
        origin: String = "app",
        priority: Int = 0,
    ): CompileResult {
        val (qualifiers, qualifierDiags) = QualifierSet.parseChecked(dirName)
        val doc = SpanXml.parse(file, source)
        val diags = (qualifierDiags + doc.diagnostics).toMutableList()
        val root = doc.root ?: return CompileResult(emptyList(), diags)
        if (root.localName != "resources") {
            diags += ResDiagnostic(
                ResSeverity.ERROR,
                ResCodes.MALFORMED_XML,
                "values document root must be <resources>, found <${root.localName}>",
                root.span,
            )
            return CompileResult(emptyList(), diags)
        }
        val entries = mutableListOf<ResourceEntry>()
        fun add(type: ResType, name: String, value: ResValue, el: XmlElement) {
            entries += ResourceEntry(
                key = ResourceKey(type, name),
                value = value,
                qualifiers = qualifiers,
                origin = origin,
                priority = priority,
                span = el.span,
                translatable = el.attrValue("translatable") != "false",
            )
        }
        for (child in root.children) {
            val name = child.attrValue("name")
            if (name.isNullOrBlank()) {
                diags += ResDiagnostic(
                    ResSeverity.WARNING,
                    ResCodes.MISSING_NAME,
                    "<${child.localName}> in $file has no name; skipped",
                    child.span,
                )
                continue
            }
            val text = child.text.trim()
            when (child.localName) {
                "string" -> add(ResType.STRING, name, ResValue.Scalar(unescapeAndroidString(child.text.trim())), child)
                "color" -> add(ResType.COLOR, name, ResValue.Scalar(text), child)
                "dimen" -> add(ResType.DIMEN, name, ResValue.Scalar(text), child)
                "bool" -> add(ResType.BOOL, name, ResValue.Scalar(text), child)
                "integer" -> add(ResType.INTEGER, name, ResValue.Scalar(text), child)
                "fraction" -> add(ResType.FRACTION, name, ResValue.Scalar(text), child)
                "style" -> {
                    val items = child.childrenNamed("item").mapNotNull { item ->
                        val itemName = item.attrValue("name") ?: run {
                            diags += ResDiagnostic(
                                ResSeverity.WARNING,
                                ResCodes.MISSING_NAME,
                                "<item> in style '$name' has no name; skipped",
                                item.span,
                            )
                            return@mapNotNull null
                        }
                        StyleItem(itemName.substringAfter(':'), item.text.trim(), item.span)
                    }
                    add(ResType.STYLE, name, ResValue.Style(StyleValue(name, child.attrValue("parent"), items)), child)
                }
                "attr" -> add(ResType.ATTR, name, ResValue.Attr(parseAttrDef(child)), child)
                "declare-styleable" -> {
                    val attrs = child.childrenNamed("attr").mapNotNull { attrEl ->
                        val attrName = attrEl.attrValue("name") ?: return@mapNotNull null
                        // Inline <attr> inside a styleable also defines the attr.
                        if (attrEl.children.isNotEmpty() || attrEl.attrValue("format") != null) {
                            add(ResType.ATTR, attrName.substringAfter(':'), ResValue.Attr(parseAttrDef(attrEl)), attrEl)
                        }
                        attrName.substringAfter(':')
                    }
                    // Styleables live in the attr namespace for lookup purposes.
                    add(ResType.ATTR, name, ResValue.Styleable(attrs), child)
                }
                "string-array" -> add(
                    ResType.ARRAY,
                    name,
                    ResValue.StringArray(child.childrenNamed("item").map { unescapeAndroidString(it.text.trim()) }),
                    child,
                )
                "integer-array", "array" -> add(
                    ResType.ARRAY,
                    name,
                    ResValue.TypedArray(child.childrenNamed("item").map { it.text.trim() }),
                    child,
                )
                "plurals" -> add(
                    ResType.PLURALS,
                    name,
                    ResValue.Plurals(
                        child.childrenNamed("item").mapNotNull { item ->
                            val q = item.attrValue("quantity") ?: return@mapNotNull null
                            PluralItem(q, unescapeAndroidString(item.text.trim()))
                        },
                    ),
                    child,
                )
                "item" -> {
                    val type = ResType.fromName(child.attrValue("type") ?: "")
                    when (type) {
                        ResType.ID -> add(ResType.ID, name, ResValue.Id(), child)
                        ResType.UNKNOWN -> diags += ResDiagnostic(
                            ResSeverity.WARNING,
                            ResCodes.UNKNOWN_TAG,
                            "unsupported <item type=\"${child.attrValue("type")}\"> '$name'; skipped",
                            child.span,
                        )
                        else -> add(type, name, ResValue.Scalar(text), child)
                    }
                }
                "eat-comment" -> Unit // explicitly ignored by AAPT2
                else -> diags += ResDiagnostic(
                    ResSeverity.WARNING,
                    ResCodes.UNKNOWN_TAG,
                    "unsupported values entry <${child.localName}> '$name'; skipped, preview continues",
                    child.span,
                )
            }
        }
        return CompileResult(entries, diags)
    }

    private fun parseAttrDef(el: XmlElement): AttrDef {
        val name = (el.attrValue("name") ?: "").substringAfter(':')
        val formats = (el.attrValue("format") ?: "").split('|')
            .map { it.trim() }.filter { it.isNotEmpty() }
            .mapNotNull { token ->
                when (token) {
                    "reference" -> AttrFormat.REFERENCE;
                    "color" -> AttrFormat.COLOR
                    "boolean" -> AttrFormat.BOOLEAN;
                    "dimension" -> AttrFormat.DIMENSION
                    "float" -> AttrFormat.FLOAT;
                    "integer" -> AttrFormat.INTEGER
                    "fraction" -> AttrFormat.FRACTION;
                    "string" -> AttrFormat.STRING
                    "enum" -> AttrFormat.ENUM;
                    "flags" -> AttrFormat.FLAGS
                    else -> null
                }
            }.toSet()
        val symbols = el.children
            .filter { it.localName == "enum" || it.localName == "flag" }
            .mapNotNull { sym ->
                val symName = sym.attrValue("name") ?: return@mapNotNull null
                val value = sym.attrValue("value")?.let { parseIntLiteral(it) } ?: return@mapNotNull null
                symName to value
            }.toMap()
        return AttrDef(name, formats, symbols, el.span)
    }

    /** `0x10`, `#10` is not an int; plain decimal and hex are. */
    public fun parseIntLiteral(raw: String): Int? {
        val v = raw.trim()
        return when {
            v.startsWith("0x", ignoreCase = true) -> v.drop(2).toIntOrNull(16)
            v.startsWith("-0x", ignoreCase = true) -> v.drop(3).toIntOrNull(16)?.unaryMinus()
            else -> v.toIntOrNull()
        }
    }

    /**
     * Compiles one file-based resource: `res/layout-land/main.xml`,
     * `res/drawable-xxhdpi/ic_logo.png`, `res/menu/main.xml`. XML files are
     * parsed (span tree kept for include/drawable resolution); binary files
     * register existence only. Nine-patch `.9.png` keeps the base name.
     */
    public fun compileFile(
        path: String,
        dirName: String,
        source: String?,
        origin: String = "app",
        priority: Int = 0,
    ): CompileResult {
        val (baseType, qualifiers) = QualifierSet.parseDirectory(dirName)
        val type = ResType.fromName(baseType)
        val fileName = path.substringAfterLast('/')
        val name = fileName.removeSuffix(".9.png").substringBefore('.')
        val diags = mutableListOf<ResDiagnostic>()
        if (type == ResType.UNKNOWN) {
            diags += ResDiagnostic(
                ResSeverity.WARNING,
                ResCodes.UNKNOWN_TAG,
                "unknown resource directory '$dirName'; '$path' registered as raw",
                null,
            )
        }
        val xml = if (source != null && fileName.endsWith(".xml")) {
            SpanXml.parse(path, source).also { diags += it.diagnostics }
        } else {
            null
        }
        val entry = ResourceEntry(
            key = ResourceKey(if (type == ResType.UNKNOWN) ResType.RAW else type, name),
            value = ResValue.FileRes(path, xml),
            qualifiers = qualifiers,
            origin = origin,
            priority = priority,
        )
        return CompileResult(listOf(entry), diags)
    }

    /**
     * Compiles a whole `res/` tree given as path -> text (null text = binary).
     * Paths look like `res/values/strings.xml`, `res/layout/main.xml`.
     */
    public fun compileResTree(files: Map<String, String?>, origin: String = "app", priority: Int = 0): CompileResult {
        val entries = mutableListOf<ResourceEntry>()
        val diags = mutableListOf<ResDiagnostic>()
        for ((path, source) in files.toSortedMap()) {
            val parts = path.split('/').filter { it.isNotEmpty() }
            val dir = parts.getOrNull(parts.size - 2) ?: continue
            val base = dir.substringBefore('-')
            val result = if (base == "values" && source != null) {
                compileValues(path, dir, source, origin, priority)
            } else {
                compileFile(path, dir, source, origin, priority)
            }
            entries += result.entries
            diags += result.diagnostics
        }
        return CompileResult(entries, diags)
    }

    /** Android string escapes: `\n \t \r \' \" \\ \@ \? \uXXXX`, surrounding quotes keep spaces. */
    public fun unescapeAndroidString(raw: String): String {
        val value = raw.removeSurrounding("\"")
        if ('\\' !in value) return value
        val out = StringBuilder(value.length)
        var i = 0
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
                        val code = if (hex.length == 4) hex.toIntOrNull(16) else null
                        if (code != null) {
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
}

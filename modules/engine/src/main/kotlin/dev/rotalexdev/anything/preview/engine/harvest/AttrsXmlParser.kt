package dev.rotalexdev.anything.preview.engine.harvest

import dev.rotalexdev.anything.preview.xml.PreviewResult
import dev.rotalexdev.anything.preview.xml.XmlElement
import dev.rotalexdev.anything.preview.xml.XmlParser

/**
 * Parses a real `attrs.xml` into an [AttrsDocument], reusing the repo's own
 * XML parser (zero new dependencies) and interpreting the AAPT vocabulary:
 * `<resources>`, `<attr>` with `format`, `<enum>`/`<flag>` children,
 * `<declare-styleable>` with inline declarations and bare references, and
 * `parent`-style namespaced attribute names (`android:orientation` is stored
 * under its local name, matching how layouts write it after the prefix).
 *
 * Malformed input is a diagnostic, not a throw: a harvest over a dozen AARs
 * should report the one broken file and still produce the denominator of the
 * other eleven. Unknown elements (`<eat-comment>`, `<public>`, …) are ignored
 * silently because real attrs.xml files contain them legitimately.
 */
public object AttrsXmlParser {
    public fun parse(source: String, sourceName: String = "attrs.xml"): AttrsDocument {
        val document = when (val parsed = XmlParser.parse(source)) {
            is PreviewResult.Success -> parsed.value
            is PreviewResult.Failure -> return AttrsDocument(
                attributes = emptyMap(),
                styleables = emptyList(),
                diagnostics = parsed.diagnostics.map {
                    HarvestDiagnostic(sourceName, it.span?.line ?: 1, it.message)
                },
            )
        }
        val diagnostics = mutableListOf<HarvestDiagnostic>()
        val attributes = LinkedHashMap<String, AttrDef>()
        val styleables = mutableListOf<StyleableDef>()
        for (child in document.root.children) {
            when (child.localName) {
                "attr" -> parseAttr(child, sourceName, diagnostics)?.let { attr ->
                    val previous = attributes.put(attr.name, attr)
                    if (previous != null && previous != attr) {
                        diagnostics += HarvestDiagnostic(
                            sourceName,
                            child.span.line,
                            "duplicate <attr name=\"${attr.name}\"> with different definition; last wins",
                        )
                    }
                }
                "declare-styleable" -> parseStyleable(child, sourceName, diagnostics)?.let(styleables::add)
                else -> Unit // eat-comment, public, skip, …: legitimate, not surface.
            }
        }
        return AttrsDocument(attributes, styleables, diagnostics)
    }

    private fun parseStyleable(
        element: XmlElement,
        sourceName: String,
        diagnostics: MutableList<HarvestDiagnostic>,
    ): StyleableDef? {
        val name = element.attributeValue("name")?.trim()
        if (name.isNullOrEmpty()) {
            diagnostics += HarvestDiagnostic(
                sourceName,
                element.span.line,
                "<declare-styleable> without name skipped",
            )
            return null
        }
        val attrs = element.children
            .filter { it.localName == "attr" }
            .mapNotNull { parseAttr(it, sourceName, diagnostics) }
        return StyleableDef(name, attrs)
    }

    private fun parseAttr(
        element: XmlElement,
        sourceName: String,
        diagnostics: MutableList<HarvestDiagnostic>,
    ): AttrDef? {
        val rawName = element.attributeValue("name")?.trim()
        if (rawName.isNullOrEmpty()) {
            diagnostics += HarvestDiagnostic(sourceName, element.span.line, "<attr> without name skipped")
            return null
        }
        val name = rawName.substringAfterLast(':')
        val formatRaw = element.attributeValue("format")
        val formats = AttrFormat.parseList(formatRaw)
        if (formatRaw != null) {
            val unknown = formatRaw.split('|').map { it.trim() }
                .filter { it.isNotEmpty() && AttrFormat.parse(it) == null }
            for (token in unknown) {
                diagnostics += HarvestDiagnostic(
                    sourceName,
                    element.span.line,
                    "attr '$name': unknown format '$token'",
                )
            }
        }
        val enums = mutableListOf<AttrValueDef>()
        val flags = mutableListOf<AttrValueDef>()
        for (child in element.children) {
            when (child.localName) {
                "enum" -> parseValue(child, isFlag = false, sourceName, diagnostics)?.let(enums::add)
                "flag" -> parseValue(child, isFlag = true, sourceName, diagnostics)?.let(flags::add)
                else -> Unit
            }
        }
        return AttrDef(
            name = name,
            formats = formats,
            enumValues = enums,
            flagValues = flags,
            minValue = element.attributeValue("min")?.toDoubleOrNull(),
            maxValue = element.attributeValue("max")?.toDoubleOrNull(),
        )
    }

    private fun parseValue(
        element: XmlElement,
        isFlag: Boolean,
        sourceName: String,
        diagnostics: MutableList<HarvestDiagnostic>,
    ): AttrValueDef? {
        val name = element.attributeValue("name")?.trim()
        if (name.isNullOrEmpty()) {
            diagnostics += HarvestDiagnostic(
                sourceName,
                element.span.line,
                "<${element.localName}> without name skipped",
            )
            return null
        }
        val rawValue = element.attributeValue("value")?.trim()
        val value = rawValue?.let { parseAaptLong(it) }
        if (rawValue != null && value == null) {
            diagnostics += HarvestDiagnostic(
                sourceName,
                element.span.line,
                "value '$rawValue' of '$name' is not an integer",
            )
        }
        return AttrValueDef(name, value, isFlag)
    }

    /** AAPT integers: decimal, `0x` hex, optionally negative. */
    internal fun parseAaptLong(raw: String): Long? {
        val trimmed = raw.trim()
        val negative = trimmed.startsWith("-")
        val body = trimmed.removePrefix("-").removePrefix("+")
        val parsed = if (body.startsWith("0x") || body.startsWith("0X")) {
            body.substring(2).toLongOrNull(HEX_RADIX)
        } else {
            body.toLongOrNull()
        } ?: return null
        return if (negative) -parsed else parsed
    }

    private const val HEX_RADIX: Int = 16
}

package dev.rotalexdev.anything.preview.apisurface.extract

import dev.rotalexdev.anything.preview.apisurface.ApiAttribute
import dev.rotalexdev.anything.preview.apisurface.ApiDeclaration
import dev.rotalexdev.anything.preview.apisurface.AttrFormat
import dev.rotalexdev.anything.preview.apisurface.DeclKind
import dev.rotalexdev.anything.preview.apisurface.Origin
import dev.rotalexdev.anything.preview.apisurface.OriginKind

/**
 * Extracts Android attributes from `res/values/attrs.xml` (or any values XML
 * carrying them): standalone `<attr>` declarations with `format`, and
 * `<declare-styleable>` groups whose `<attr>` children (with `<enum>` /
 * `<flag>` value lists) become attributes owned by that styleable — which
 * is also emitted as a component [ApiDeclaration], because a styleable is
 * how a widget declares "these attributes apply to me".
 *
 * This replaces hand-maintained attribute catalogs with the file the
 * library itself ships: add an attribute upstream, re-extract, and the
 * support registry / coverage denominator grow by themselves.
 *
 * Parsing is a small tag scanner, not a DOM: values files are machine
 * generated, attribute order varies, and a full XML parser dependency (or
 * `javax.xml`, absent on Android) would be the tail wagging the dog.
 * Malformed tags are skipped; extraction degrades, never throws.
 */
public object AttrsXmlExtractor {

    public data class Result(public val attributes: List<ApiAttribute>, public val styleables: List<ApiDeclaration>)

    private val TAG = Regex("""<([A-Za-z_][\w.-]*)((?:\s+[\w:.-]+\s*=\s*"[^"]*")*)\s*(/?)>""")
    private val ATTR = Regex("""([\w:.-]+)\s*=\s*"([^"]*)"""")
    private val CLOSE = Regex("""</([A-Za-z_][\w.-]*)\s*>""")

    public fun extract(
        xml: String,
        path: String,
        namespace: String = "",
        originKind: OriginKind = OriginKind.ATTRS_XML,
    ): Result {
        val attributes = LinkedHashMap<String, ApiAttribute>()
        val styleables = ArrayList<ApiDeclaration>()
        // Stack of open elements we care about: styleable name or attr name.
        var currentStyleable: String? = null
        var currentAttr: PendingAttr? = null
        var i = 0
        while (i < xml.length) {
            val lt = xml.indexOf('<', i)
            if (lt < 0) break
            if (xml.startsWith("<!--", lt)) {
                val end = xml.indexOf("-->", lt + 4)
                i = if (end < 0) xml.length else end + 3
                continue
            }
            val close = CLOSE.find(xml, lt)?.takeIf { it.range.first == lt }
            if (close != null) {
                when (close.groupValues[1]) {
                    "declare-styleable" -> currentStyleable = null
                    "attr" -> {
                        currentAttr?.let { pending ->
                            val built = pending.build(namespace, Origin(originKind, path, lineOf(xml, pending.offset)))
                            val existing = attributes[built.id]
                            attributes[built.id] = if (existing == null) {
                                built
                            } else {
                                existing.copy(
                                    formats = existing.formats + built.formats,
                                    enumValues = (existing.enumValues + built.enumValues).distinct(),
                                    owners = existing.owners + built.owners,
                                )
                            }
                        }
                        currentAttr = null
                    }
                }
                i = close.range.last + 1
                continue
            }
            val tag = TAG.find(xml, lt)?.takeIf { it.range.first == lt }
            if (tag == null) {
                i = lt + 1
                continue
            }
            val name = tag.groupValues[1]
            val attrs = ATTR.findAll(tag.groupValues[2])
                .associate { it.groupValues[1] to it.groupValues[2] }
            val selfClosing = tag.groupValues[3] == "/"
            when (name) {
                "declare-styleable" -> {
                    val styleable = attrs["name"] ?: ""
                    if (styleable.isNotEmpty()) {
                        styleables += ApiDeclaration(
                            kind = DeclKind.ELEMENT,
                            name = styleable,
                            namespace = namespace,
                            origin = Origin(originKind, path, lineOf(xml, lt)),
                        )
                        if (!selfClosing) currentStyleable = styleable
                    }
                }
                "attr" -> {
                    val attrName = attrs["name"] ?: ""
                    if (attrName.isNotEmpty()) {
                        val pending = PendingAttr(
                            name = attrName.substringAfter(':'),
                            namespace = attrName.substringBefore(':', "").ifEmpty { namespace },
                            formats = parseFormats(attrs["format"]),
                            owner = currentStyleable,
                            offset = lt,
                        )
                        if (selfClosing) {
                            val built = pending.build(namespace, Origin(originKind, path, lineOf(xml, lt)))
                            val existing = attributes[built.id]
                            attributes[built.id] = if (existing == null) {
                                built
                            } else {
                                existing.copy(
                                    formats = existing.formats + built.formats,
                                    owners = existing.owners + built.owners,
                                )
                            }
                        } else {
                            currentAttr = pending
                        }
                    }
                }
                "enum", "flag" -> {
                    val valueName = attrs["name"]
                    if (valueName != null && currentAttr != null) {
                        currentAttr.values += valueName
                        currentAttr.formats = currentAttr.formats +
                            if (name == "enum") AttrFormat.ENUM else AttrFormat.FLAGS
                    }
                }
            }
            i = tag.range.last + 1
        }
        return Result(attributes.values.toList(), styleables)
    }

    private class PendingAttr(
        val name: String,
        val namespace: String,
        var formats: Set<AttrFormat>,
        val owner: String?,
        val offset: Int,
    ) {
        val values = ArrayList<String>()
        fun build(fallbackNamespace: String, origin: Origin): ApiAttribute = ApiAttribute(
            name = name,
            namespace = namespace.ifEmpty { fallbackNamespace },
            formats = formats,
            enumValues = values.toList(),
            owners = owner?.let { setOf(it) } ?: emptySet(),
            origin = origin,
        )
    }

    /** `format="dimension|reference"` -> {DIMENSION, REFERENCE}. */
    public fun parseFormats(format: String?): Set<AttrFormat> {
        if (format.isNullOrBlank()) return emptySet()
        return format.split('|').map { token ->
            when (token.trim().lowercase()) {
                "boolean" -> AttrFormat.BOOLEAN
                "color" -> AttrFormat.COLOR
                "dimension" -> AttrFormat.DIMENSION
                "float" -> AttrFormat.FLOAT
                "integer" -> AttrFormat.INTEGER
                "string" -> AttrFormat.STRING
                "reference" -> AttrFormat.REFERENCE
                "enum" -> AttrFormat.ENUM
                "flags" -> AttrFormat.FLAGS
                "fraction" -> AttrFormat.FRACTION
                else -> AttrFormat.UNKNOWN
            }
        }.toSet()
    }
}

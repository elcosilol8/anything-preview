package dev.rotalexdev.anything.preview.apisurface.extract

import dev.rotalexdev.anything.preview.apisurface.ApiAttribute
import dev.rotalexdev.anything.preview.apisurface.ApiDeclaration
import dev.rotalexdev.anything.preview.apisurface.AttrFormat
import dev.rotalexdev.anything.preview.apisurface.DeclKind
import dev.rotalexdev.anything.preview.apisurface.Origin
import dev.rotalexdev.anything.preview.apisurface.OriginKind

/**
 * Proof that the architecture is frontend-generic: a future HTML/CSS
 * frontend plugs in by writing an extractor like this one plus an adapter
 * (see `adapters.HtmlCssAdapter`) — the surface model, derivation, cache
 * and diagnostics do not change at all.
 *
 * [extractCss] reads a stylesheet / spec-like CSS text and extracts the
 * property surface actually used or defined: property names with value
 * formats inferred from values, `--custom-properties` with their defaults,
 * and `@property` registrations. [extractHtml] reads HTML text and
 * extracts the element surface (tags) and per-element attributes present.
 * For a real HTML frontend the input would be the spec/IDL-derived lists
 * shipped as data files; the extraction shape is identical.
 */
public object CssHtmlExtractor {

    private val PROPERTY = Regex("""(?m)(--[A-Za-z_][\w-]*|[a-z][a-z-]*)\s*:\s*([^;{}]+);""")
    private val AT_PROPERTY = Regex("""@property\s+(--[\w-]+)\s*\{([^}]*)\}""")
    private val TAG = Regex("""<([a-zA-Z][\w-]*)((?:\s+[\w-]+(?:\s*=\s*"[^"]*")?)*)\s*/?>""")
    private val HTML_ATTR = Regex("""([\w-]+)(?:\s*=\s*"[^"]*")?""")

    public fun extractCss(css: String, path: String): Pair<List<ApiDeclaration>, List<ApiAttribute>> {
        val masked = maskSource(css)
        val attributes = LinkedHashMap<String, ApiAttribute>()
        for (match in AT_PROPERTY.findAll(css)) {
            val name = match.groupValues[1]
            val body = match.groupValues[2]
            val initial = Regex("""initial-value\s*:\s*([^;]+);""").find(body)?.groupValues?.get(1)?.trim()
            attributes[name] = ApiAttribute(
                name = name,
                namespace = "css",
                formats = setOf(inferFormat(initial ?: "")),
                defaultValue = initial,
                origin = Origin(OriginKind.SPEC_TEXT, path, lineOf(css, match.range.first)),
            )
        }
        for (match in PROPERTY.findAll(masked)) {
            val name = match.groupValues[1]
            if (name in setOf("http", "https")) continue
            val value = css.substring(match.range).substringAfter(':').removeSuffix(";").trim()
            val existing = attributes[name]
            attributes[name] = ApiAttribute(
                name = name,
                namespace = "css",
                formats = (existing?.formats ?: emptySet()) + inferFormat(value),
                defaultValue = existing?.defaultValue
                    ?: if (name.startsWith("--")) value else null,
                origin = existing?.origin
                    ?: Origin(OriginKind.SPEC_TEXT, path, lineOf(css, match.range.first)),
            )
        }
        return emptyList<ApiDeclaration>() to attributes.values.toList()
    }

    public fun extractHtml(html: String, path: String): Pair<List<ApiDeclaration>, List<ApiAttribute>> {
        val elements = LinkedHashMap<String, ApiDeclaration>()
        val attributes = LinkedHashMap<String, ApiAttribute>()
        for (match in TAG.findAll(html)) {
            val tag = match.groupValues[1].lowercase()
            if (tag !in elements) {
                elements[tag] = ApiDeclaration(
                    kind = DeclKind.ELEMENT,
                    name = tag,
                    namespace = "html",
                    origin = Origin(OriginKind.SPEC_TEXT, path, lineOf(html, match.range.first)),
                )
            }
            for (attr in HTML_ATTR.findAll(match.groupValues[2])) {
                val name = attr.groupValues[1].lowercase()
                val existing = attributes[name]
                attributes[name] = ApiAttribute(
                    name = name,
                    namespace = "html",
                    formats = setOf(AttrFormat.STRING),
                    owners = (existing?.owners ?: emptySet()) + tag,
                    origin = existing?.origin
                        ?: Origin(OriginKind.SPEC_TEXT, path, lineOf(html, match.range.first)),
                )
            }
        }
        return elements.values.toList() to attributes.values.toList()
    }

    private fun inferFormat(value: String): AttrFormat {
        val v = value.trim().lowercase()
        return when {
            v.startsWith("#") || v.startsWith("rgb") || v.startsWith("hsl") -> AttrFormat.COLOR
            v.endsWith("%") -> AttrFormat.PERCENTAGE
            Regex("""^-?[\d.]+(px|dp|sp|em|rem|vw|vh|pt|cm|mm|in)$""").matches(v) -> AttrFormat.DIMENSION
            Regex("""^-?\d+$""").matches(v) -> AttrFormat.INTEGER
            Regex("""^-?[\d.]+$""").matches(v) -> AttrFormat.FLOAT
            v == "true" || v == "false" -> AttrFormat.BOOLEAN
            v.isEmpty() -> AttrFormat.UNKNOWN
            else -> AttrFormat.STRING
        }
    }
}

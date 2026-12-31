package dev.rotalexdev.anything.preview.engine.resources

import dev.rotalexdev.anything.preview.xml.PreviewResult
import dev.rotalexdev.anything.preview.xml.XmlElement
import dev.rotalexdev.anything.preview.xml.XmlParser

/**
 * Parses `res/values/…xml` and `res/color/…xml` documents into resource
 * entries: strings (with xliff-style nested markup flattened to text),
 * colors, dimens, bools, integers, fractions, styles, plurals, arrays,
 * attr/styleable declarations and color state lists.
 */
public object ValuesXmlParser {
    public data class Parsed(
        public val entries: List<ResourceEntry>,
        public val attrDefs: List<AttrDef>,
        public val styleables: List<StyleableDef>,
        public val diagnostics: List<LinkDiagnostic>,
    )

    public fun parse(xml: String, qualifiers: QualifierSet = QualifierSet.DEFAULT, source: String = ""): Parsed {
        val document = when (val result = XmlParser.parse(xml)) {
            is PreviewResult.Success -> result.value
            is PreviewResult.Failure -> return Parsed(
                emptyList(),
                emptyList(),
                emptyList(),
                result.diagnostics.map {
                    LinkDiagnostic(LinkCode.UNRESOLVED_RESOURCE, it.message, source)
                },
            )
        }
        val collector = Collector(qualifiers, source)
        for (child in document.root.children) {
            collector.consume(child)
        }
        return collector.result()
    }

    /** Parses a `res/color/name.xml` selector into a [ColorStateList]. */
    public fun parseColorStateList(xml: String): ColorStateList? {
        val document = (XmlParser.parse(xml) as? PreviewResult.Success)?.value ?: return null
        if (document.root.localName != "selector") return null
        val items = mutableListOf<ColorStateItem>()
        for (child in document.root.children) {
            if (child.localName != "item") continue
            val colorRaw = child.attributeValue("color") ?: continue
            val color = Colors.parse(colorRaw) ?: continue
            val alpha = child.attributeValue("alpha")?.toFloatOrNull() ?: 1f
            items += ColorStateItem(
                spec = DrawableXmlParser.stateSpecOf(child),
                color = if (alpha < 1f) {
                    Colors.withAlpha(color, (Colors.alpha(color) * alpha).toInt())
                } else {
                    color
                },
                alpha = alpha,
            )
        }
        val default = items.lastOrNull { it.spec.isDefault }?.color
            ?: items.lastOrNull()?.color
            ?: return null
        return ColorStateList(items, default)
    }

    private class Collector(private val qualifiers: QualifierSet, private val source: String) {
        private val entries = mutableListOf<ResourceEntry>()
        private val attrDefs = mutableListOf<AttrDef>()
        private val styleables = mutableListOf<StyleableDef>()
        private val diagnostics = mutableListOf<LinkDiagnostic>()

        fun result(): Parsed = Parsed(entries, attrDefs, styleables, diagnostics)

        fun consume(element: XmlElement) {
            when (element.localName) {
                "string" -> addNamed(element, ResType.STRING) {
                    ResValue.Str(ValueParser.unescapeString(textOf(element)))
                }
                "color" -> addTyped(element, ResType.COLOR)
                "dimen" -> addTyped(element, ResType.DIMEN)
                "bool" -> addTyped(element, ResType.BOOL)
                "integer" -> addTyped(element, ResType.INTEGER)
                "fraction" -> addTyped(element, ResType.FRACTION)
                "item" -> consumeItem(element)
                "style" -> consumeStyle(element)
                "plurals" -> consumePlurals(element)
                "string-array" -> consumeStringArray(element)
                "integer-array" -> consumeIntegerArray(element)
                "array" -> consumeTypedArray(element)
                "attr" -> attrDefs += parseAttr(element)
                "declare-styleable" -> consumeStyleable(element)
                "eat-comment" -> Unit
                else -> diagnostics += LinkDiagnostic(
                    LinkCode.UNRESOLVED_RESOURCE,
                    "unsupported values element <${element.localName}>",
                    source,
                )
            }
        }

        private fun addNamed(element: XmlElement, type: ResType, value: () -> ResValue) {
            val name = element.attributeValue("name") ?: return missingName(element)
            entries += ResourceEntry(type, name, qualifiers, value(), source)
        }

        private fun addTyped(element: XmlElement, type: ResType) {
            addNamed(element, type) { ValueParser.parse(type, textOf(element)) }
        }

        private fun missingName(element: XmlElement) {
            diagnostics += LinkDiagnostic(
                LinkCode.UNRESOLVED_RESOURCE,
                "<${element.localName}> without android:name/name",
                source,
            )
        }

        private fun consumeItem(element: XmlElement) {
            val name = element.attributeValue("name") ?: return missingName(element)
            val typeName = element.attributeValue("type") ?: "string"
            val type = ResType.fromName(typeName)
            val format = element.attributeValue("format")
            val value = if (type == ResType.ID) {
                ResValue.Integer(0)
            } else if (format != null && type == ResType.STRING) {
                ValueParser.parseUntyped(textOf(element))
            } else {
                ValueParser.parse(type, textOf(element))
            }
            entries += ResourceEntry(type, name, qualifiers, value, source)
        }

        private fun consumeStyle(element: XmlElement) {
            val name = element.attributeValue("name") ?: return missingName(element)
            val parent = element.attributeValue("parent")
                ?.removePrefix("@style/")
                ?.removePrefix("@android:style/")
            val items = linkedMapOf<String, ResValue>()
            for (child in element.children) {
                if (child.localName != "item") continue
                val attrName = child.attributeValue("name") ?: continue
                items[attrName.removePrefix("android:")] =
                    ValueParser.parseUntyped(textOf(child))
            }
            val style = StyleDef(name, parent, items)
            entries += ResourceEntry(ResType.STYLE, name, qualifiers, ResValue.Style(style), source)
        }

        private fun consumePlurals(element: XmlElement) {
            val name = element.attributeValue("name") ?: return missingName(element)
            val items = linkedMapOf<PluralCategory, String>()
            for (child in element.children) {
                if (child.localName != "item") continue
                val quantity = child.attributeValue("quantity") ?: continue
                val category = PluralCategory.entries
                    .firstOrNull { it.name.equals(quantity, ignoreCase = true) }
                    ?: continue
                items[category] = ValueParser.unescapeString(textOf(child))
            }
            entries += ResourceEntry(
                ResType.PLURALS,
                name,
                qualifiers,
                ResValue.Plurals(items),
                source,
            )
        }

        private fun consumeStringArray(element: XmlElement) {
            val name = element.attributeValue("name") ?: return missingName(element)
            val items = element.children
                .filter { it.localName == "item" }
                .map { ValueParser.unescapeString(textOf(it)) }
            entries += ResourceEntry(ResType.ARRAY, name, qualifiers, ResValue.StrArray(items), source)
        }

        private fun consumeIntegerArray(element: XmlElement) {
            val name = element.attributeValue("name") ?: return missingName(element)
            val items = element.children
                .filter { it.localName == "item" }
                .mapNotNull { textOf(it).trim().toIntOrNull() }
            entries += ResourceEntry(
                ResType.ARRAY,
                name,
                qualifiers,
                ResValue.IntArrayValue(items),
                source,
            )
        }

        private fun consumeTypedArray(element: XmlElement) {
            val name = element.attributeValue("name") ?: return missingName(element)
            val items = element.children
                .filter { it.localName == "item" }
                .map { ValueParser.parseUntyped(textOf(it)) }
            entries += ResourceEntry(ResType.ARRAY, name, qualifiers, ResValue.TypedArray(items), source)
        }

        private fun parseAttr(element: XmlElement): AttrDef {
            val name = element.attributeValue("name").orEmpty().removePrefix("android:")
            val formats = element.attributeValue("format")
                ?.let { AttrFormat.parse(it) }
                ?: emptySet()
            val enums = linkedMapOf<String, Int>()
            val flags = linkedMapOf<String, Int>()
            for (child in element.children) {
                val childName = child.attributeValue("name") ?: continue
                val childValue = child.attributeValue("value")?.let { parseIntLiteral(it) } ?: continue
                when (child.localName) {
                    "enum" -> enums[childName] = childValue
                    "flag" -> flags[childName] = childValue
                }
            }
            return AttrDef(name, formats, enums, flags)
        }

        private fun consumeStyleable(element: XmlElement) {
            val name = element.attributeValue("name") ?: return missingName(element)
            val attributes = mutableListOf<String>()
            for (child in element.children) {
                if (child.localName != "attr") continue
                val attr = parseAttr(child)
                if (attr.name.isNotEmpty()) {
                    attributes += attr.name
                    if (attr.formats.isNotEmpty() || attr.enumValues.isNotEmpty()) {
                        attrDefs += attr
                    }
                }
            }
            styleables += StyleableDef(name, attributes)
        }

        /** Text content with nested markup (xliff:g, b, i) flattened. */
        private fun textOf(element: XmlElement): String {
            if (element.children.isEmpty()) return element.text
            val out = StringBuilder(element.text)
            for (child in element.children) {
                out.append(textOf(child))
            }
            return out.toString()
        }

        private fun parseIntLiteral(raw: String): Int? {
            val value = raw.trim()
            return when {
                value.startsWith("0x", ignoreCase = true) -> value.drop(2).toIntOrNull(16)
                else -> value.toIntOrNull()
            }
        }
    }
}

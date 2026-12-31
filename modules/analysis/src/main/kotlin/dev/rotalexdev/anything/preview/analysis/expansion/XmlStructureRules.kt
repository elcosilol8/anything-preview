package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.TextEdit

/*
 * XML structure rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Resource XML should start with the xml declaration.
 */
public class XmlNoDeclarationRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-no-declaration",
        code = "XML_NO_DECLARATION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "Missing XML declaration",
        description = "Resource XML should start with the xml declaration.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "<LinearLayout> as first line",
        goodExample = "<?xml version=\"1.0\" encoding=\"utf-8\"?>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if (file.text.trimStart().startsWith("<?xml")) return
        context.reportFile(descriptor, "Missing <?xml?> declaration")
    }
}

/**
 * Non-UTF-8 XML encoding causes tooling surprises.
 */
public class XmlEncodingNotUtf8Rule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-encoding-not-utf8",
        code = "XML_ENCODING_NOT_UTF8",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "Encoding not UTF-8",
        description = "Non-UTF-8 XML encoding causes tooling surprises.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "encoding=\"ISO-8859-1\"",
        goodExample = "encoding=\"utf-8\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "XML encoding is not UTF-8")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("encoding=\\\"(?!utf-8|UTF-8)[^\\\"]+\\\"")
    }
}

/**
 * android: attributes without xmlns:android declaration fail to compile.
 */
public class XmlNamespaceMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-namespace-missing",
        code = "XML_NAMESPACE_MISSING",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Android namespace missing",
        description = "android: attributes without xmlns:android declaration fail to compile.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "android:text without xmlns:android",
        goodExample = "declare xmlns:android on root",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("android:" in file.text && "xmlns:android" !in file.text) {
            context.reportFile(
                descriptor,
                "android: attributes used without xmlns:android declaration",
            )
        }
    }
}

/**
 * Declared namespace never used in the file.
 */
public class XmlNamespaceUnusedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-namespace-unused",
        code = "XML_NAMESPACE_UNUSED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "Unused namespace",
        description = "Declared namespace never used in the file.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "xmlns:app declared, no app: attrs",
        goodExample = "remove declaration",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""xmlns:(\w+)="""")
        for (match in pattern.findAll(file.text)) {
            context.checkCancelled()
            val prefix = match.groupValues[1]
            if (prefix == "android") continue
            val uses = Regex("""$prefix:""").findAll(file.text).count()
            if (uses <= 1) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Namespace $prefix declared but unused",
                )
            }
        }
    }
}

/**
 * tools: attributes are design-time only; verify they are not load-bearing.
 */
public class XmlToolsNamespaceProductionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-tools-namespace-production",
        code = "XML_TOOLS_NAMESPACE_PRODUCTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "tools: attribute in production",
        description = "tools: attributes are design-time only; verify they are not load-bearing.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "tools:text=\"Preview\"",
        goodExample = "keep only for preview",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 6) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many tools: attributes; verify design-time only (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\btools:\\w+=")
    }
}

/**
 * Same attribute twice on one tag is invalid XML.
 */
public class XmlDuplicateAttributeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-duplicate-attribute",
        code = "XML_DUPLICATE_ATTRIBUTE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Duplicate attribute",
        description = "Same attribute twice on one tag is invalid XML.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "android:text twice",
        goodExample = "keep one",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val names = tag.attributes.map { it.name }
            val duplicates = names.groupBy { it }.filter { it.value.size > 1 }.keys
            for (duplicate in duplicates) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Duplicate attribute $duplicate on ${tag.localName}",
                )
            }
        }
    }
}

/**
 * Tag opened but never closed; XML is malformed.
 */
public class XmlUnclosedTagRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-unclosed-tag",
        code = "XML_UNCLOSED_TAG",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Unclosed tag",
        description = "Tag opened but never closed; XML is malformed.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "<LinearLayout> without </LinearLayout>",
        goodExample = "close every tag",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val stack = ArrayDeque<String>()
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.selfClosing) continue
            if (tag.isEndTag) {
                if (stack.isNotEmpty() && stack.last() == tag.name) {
                    stack.removeLast()
                } else {
                    context.report(
                        descriptor,
                        tag.span(file),
                        "End tag </${tag.name}> does not match open tags $stack",
                    )
                }
            } else {
                stack.addLast(tag.name)
            }
        }
        if (stack.isNotEmpty()) {
            context.reportFile(descriptor, "Unclosed tags: ${stack.joinToString()}")
        }
    }
}

/**
 * Attribute values must be quoted in XML.
 */
public class XmlAttributeNoQuotesRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-attribute-no-quotes",
        code = "XML_ATTRIBUTE_NO_QUOTES",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Attribute without quotes",
        description = "Attribute values must be quoted in XML.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "android:text=Hello",
        goodExample = "android:text=\"Hello\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Attribute value without quotes")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\s\\w+=[^\\\"'\\s>][^\\s>]*")
    }
}

/**
 * Double quotes are the XML convention in Android resources.
 */
public class XmlSingleQuoteAttrRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-single-quote-attr",
        code = "XML_SINGLE_QUOTE_ATTR",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.XML,
        title = "Single-quoted attribute",
        description = "Double quotes are the XML convention in Android resources.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "android:text='Hello'",
        goodExample = "android:text=\"Hello\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 4) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Single-quoted attributes; use double quotes (" + matches.size + " occurrences, limit 4)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("=\\'[^\\']*\\'")
    }
}

/**
 * TODO in layout comments tends to be forgotten.
 */
public class XmlCommentTodoRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-comment-todo",
        code = "XML_COMMENT_TODO",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "TODO in XML comment",
        description = "TODO in layout comments tends to be forgotten.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "<!-- TODO fix -->",
        goodExample = "track in issue tracker",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "TODO/FIXME in XML comment")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<!--[^>]*\\b(TODO|FIXME)\\b")
    }
}

/**
 * CDATA in resources is unusual and may confuse translators.
 */
public class XmlCdataUsageRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-cdata-usage",
        code = "XML_CDATA_USAGE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "CDATA section",
        description = "CDATA in resources is unusual and may confuse translators.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "<![CDATA[...]]>",
        goodExample = "escaped text",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "CDATA section in resource XML")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<!\\[CDATA\\[")
    }
}

/**
 * Named entities beyond the five XML ones are not defined in Android resources.
 */
public class XmlEntityUsageRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-entity-usage",
        code = "XML_ENTITY_USAGE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "Named entity",
        description = "Named entities beyond the five XML ones are not defined in Android resources.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "&nbsp;",
        goodExample = "&#160; or literal",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Undefined XML entity " + match.value)
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("&(nbsp|copy|reg|trade|hellip|mdash|ndash);")
    }
}

/**
 * XML document must have exactly one root element.
 */
public class XmlRootMultipleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-root-multiple",
        code = "XML_ROOT_MULTIPLE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Multiple root elements",
        description = "XML document must have exactly one root element.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "two top-level layouts",
        goodExample = "wrap in one root",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val tags = XmlScanner.tags(file.text)
        var depth = 0
        var roots = 0
        for (tag in tags) {
            context.checkCancelled()
            if (!tag.isEndTag && depth == 0) roots++
            if (tag.isEndTag) {
                depth = maxOf(0, depth - 1)
            } else if (!tag.selfClosing) {
                depth++
            }
        }
        if (roots > 1) {
            context.reportFile(descriptor, "XML has $roots root elements")
        }
    }
}

/**
 * Convention: android:id first, then layout params, then the rest.
 */
public class XmlAttrOrderIdFirstRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-attr-order-id-first",
        code = "XML_ATTR_ORDER_ID_FIRST",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.XML,
        title = "android:id not first attribute",
        description = "Convention: android:id first, then layout params, then the rest.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "layout_width before android:id",
        goodExample = "id first",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val idIndex = tag.attributes.indexOfFirst { it.name == "android:id" }
            if (idIndex > 0) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "android:id should be the first attribute of ${tag.localName}",
                )
            }
        }
    }
}

/**
 * android: attribute not in the known catalog; likely a typo.
 */
public class XmlUnknownAndroidAttrRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-unknown-android-attr",
        code = "XML_UNKNOWN_ANDROID_ATTR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "Unknown android attribute",
        description = "android: attribute not in the known catalog; likely a typo.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "android:layout_widht",
        goodExample = "android:layout_width",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            for (attribute in tag.attributes) {
                if (!attribute.name.startsWith("android:")) continue
                val local = attribute.name.removePrefix("android:")
                if (!LayoutAttrCatalog.isKnown(local) && local !in KNOWN_EXTRA) {
                    context.report(
                        descriptor,
                        file.span(attribute.nameStart, attribute.valueEnd),
                        "Unknown android attribute $local",
                    )
                }
            }
        }
    }

    private companion object {
        val KNOWN_EXTRA: Set<String> = setOf(
            "name", "label", "icon", "theme", "exported", "permission",
            "value", "resource", "authorities", "scheme", "host", "path",
            "mimeType", "action", "category", "priority", "enabled",
            "process", "taskAffinity", "launchMode", "screenOrientation",
            "configChanges", "windowSoftInputMode", "allowBackup",
            "debuggable", "supportsRtl", "usesCleartextTraffic",
            "minSdkVersion", "targetSdkVersion", "versionCode", "versionName",
            "required", "glEsVersion", "hardwareAccelerated", "largeHeap",
            "networkSecurityConfig", "dataExtractionRules", "fullBackupContent",
        )
    }
}

/**
 * Dimension values need a unit (dp/sp) or @dimen reference.
 */
public class XmlDimensionNoUnitRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-dimension-no-unit",
        code = "XML_DIMENSION_NO_UNIT",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Dimension without unit",
        description = "Dimension values need a unit (dp/sp) or @dimen reference.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "android:layout_width=\"100\"",
        goodExample = "android:layout_width=\"100dp\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            for (attribute in tag.attributes) {
                val local = attribute.name.substringAfterLast(':')
                val info = LayoutAttrCatalog.find(local) ?: continue
                if (!info.isDimension) continue
                if (attribute.value.matches(Regex("""\d+(\.\d+)?"""))) {
                    context.report(
                        descriptor,
                        file.span(attribute.valueStart, attribute.valueEnd),
                        "Dimension $local=${attribute.value} has no unit",
                    )
                }
            }
        }
    }
}

/**
 * XML boolean values must be lowercase true/false.
 */
public class XmlBooleanCapitalizedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-boolean-capitalized",
        code = "XML_BOOLEAN_CAPITALIZED",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Boolean not lowercase",
        description = "XML boolean values must be lowercase true/false.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "android:clickable=\"True\"",
        goodExample = "android:clickable=\"true\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Boolean value must be lowercase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"(True|False|TRUE|FALSE)\\\"")
    }
}

/**
 * Color must be #RGB, #ARGB, #RRGGBB or #AARRGGBB.
 */
public class XmlColorBadFormatRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-color-bad-format",
        code = "XML_COLOR_BAD_FORMAT",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Malformed color",
        description = "Color must be #RGB, #ARGB, #RRGGBB or #AARRGGBB.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "#FF00",
        goodExample = "#FF0000",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""#([0-9A-Fa-f]+)"""")
        for (match in pattern.findAll(file.text)) {
            context.checkCancelled()
            val digits = match.groupValues[1].length
            if (digits !in setOf(3, 4, 6, 8)) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Malformed color #${match.groupValues[1]}",
                )
            }
        }
    }
}

/**
 * Resource ids may contain only lowercase letters, digits and underscores.
 */
public class XmlIdBadCharsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-id-bad-chars",
        code = "XML_ID_BAD_CHARS",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Id with invalid characters",
        description = "Resource ids may contain only lowercase letters, digits and underscores.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "@+id/my-title",
        goodExample = "@+id/my_title",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Id " + match.group(1) + " contains a hyphen")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@\\+id/([A-Za-z0-9_-]*-[A-Za-z0-9_-]*)")
    }
}

/**
 * Style parent referencing itself creates a cycle.
 */
public class XmlStyleParentCycleHintRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-style-parent-cycle-hint",
        code = "XML_STYLE_PARENT_CYCLE_HINT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "Style parent is itself",
        description = "Style parent referencing itself creates a cycle.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "<style name=\"A\" parent=\"A\">",
        goodExample = "parent to a base style",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tagsNamed(file.text, "style")) {
            context.checkCancelled()
            val name = tag.attrValue("name") ?: continue
            val parent = tag.attrValue("parent") ?: continue
            if (name == parent) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Style $name is its own parent",
                )
            }
        }
    }
}

/**
 * <item> in a style must declare android:name.
 */
public class XmlItemNoNameRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-item-no-name",
        code = "XML_ITEM_NO_NAME",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.XML,
        title = "Style item without name",
        description = "<item> in a style must declare android:name.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "<item>16dp</item>",
        goodExample = "<item name=\"android:padding\">16dp</item>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "item") continue
            if (tag.hasAttr("name")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add name",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " name=\"android:padding\"",
                    ),
                ),
            )
            context.report(descriptor, span, "Style <item> is missing name", fix)
        }
    }
}

/**
 * Vector drawable needs viewportWidth/Height to scale.
 */
public class XmlDrawableVectorNoViewportRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-drawable-vector-no-viewport",
        code = "XML_DRAWABLE_VECTOR_NO_VIEWPORT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.XML,
        title = "Vector without viewport",
        description = "Vector drawable needs viewportWidth/Height to scale.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "<vector android:width=\"24dp\">",
        goodExample = "add viewportWidth/Height",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tagsNamed(file.text, "vector")) {
            context.checkCancelled()
            if (!tag.hasAttr("viewportWidth") || !tag.hasAttr("viewportHeight")) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Vector drawable missing viewportWidth/viewportHeight",
                )
            }
        }
    }
}

/**
 * State selector without a default item may render nothing.
 */
public class XmlSelectorNoDefaultRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-selector-no-default",
        code = "XML_SELECTOR_NO_DEFAULT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "Selector without default state",
        description = "State selector without a default item may render nothing.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "selector with only pressed state",
        goodExample = "add default item last",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<selector" !in file.text) return
        val items = XmlScanner.tagsNamed(file.text, "item")
        val hasDefault = items.any { tag ->
            tag.attributes.none { it.name.startsWith("android:state_") }
        }
        if (items.isNotEmpty() && !hasDefault) {
            context.reportFile(descriptor, "Selector has no default state item")
        }
    }
}

/**
 * Animation duration over 2s feels sluggish.
 */
public class XmlAnimationDurationLongRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "xml-animation-duration-long",
        code = "XML_ANIMATION_DURATION_LONG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.XML,
        title = "Very long animation duration",
        description = "Animation duration over 2s feels sluggish.",
        rationale = "XML defects confuse the resource compiler, preview renderers or other tools.",
        badExample = "android:duration=\"5000\"",
        goodExample = "300ms or less for UI",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val duration = tag.attrValue("duration")?.toLongOrNull() ?: continue
            if (duration > 2000) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Animation duration ${duration}ms is very long",
                )
            }
        }
    }
}

/**
 * All XML structure rules in this file.
 */
public fun xmlStructureRules(): List<ExpansionRule> = listOf(
    XmlNoDeclarationRule(),
    XmlEncodingNotUtf8Rule(),
    XmlNamespaceMissingRule(),
    XmlNamespaceUnusedRule(),
    XmlToolsNamespaceProductionRule(),
    XmlDuplicateAttributeRule(),
    XmlUnclosedTagRule(),
    XmlAttributeNoQuotesRule(),
    XmlSingleQuoteAttrRule(),
    XmlCommentTodoRule(),
    XmlCdataUsageRule(),
    XmlEntityUsageRule(),
    XmlRootMultipleRule(),
    XmlAttrOrderIdFirstRule(),
    XmlUnknownAndroidAttrRule(),
    XmlDimensionNoUnitRule(),
    XmlBooleanCapitalizedRule(),
    XmlColorBadFormatRule(),
    XmlIdBadCharsRule(),
    XmlStyleParentCycleHintRule(),
    XmlItemNoNameRule(),
    XmlDrawableVectorNoViewportRule(),
    XmlSelectorNoDefaultRule(),
    XmlAnimationDurationLongRule(),
)

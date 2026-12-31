package dev.rotalexdev.anything.preview.xml.expansion

import dev.rotalexdev.anything.preview.xml.countNodes
import dev.rotalexdev.anything.preview.xml.dump

public object XmlCatalog {
    public fun widget(tag: String): XmlWidgetSpec? = XmlWidgets.all.firstOrNull { it.tag == tag }
        ?: XmlWidgets.all.firstOrNull { it.fqcn == tag }
        ?: XmlWidgets.all.firstOrNull { it.simpleName == tag }

    public fun attribute(qualifiedName: String): XmlAttrSpec? =
        XmlAttributes.all.firstOrNull { it.qualifiedName == qualifiedName || it.name == qualifiedName }

    public fun style(name: String): XmlStyleSpec? = XmlStyles.all.firstOrNull { it.name == name }

    public fun color(name: String): XmlColorSpec? = XmlColors.all.firstOrNull { it.name == name }

    public fun dimen(name: String): XmlDimenSpec? = XmlDimens.all.firstOrNull { it.name == name }

    public fun resource(reference: String): XmlResourceSpec? =
        XmlResources.all.firstOrNull { it.reference == reference || it.name == reference }

    public fun qualifier(code: String): XmlQualifierSpec? = XmlQualifiers.all.firstOrNull { it.qualifier == code }

    public fun preset(name: String): XmlPresetSpec? = XmlPresets.all.firstOrNull { it.name == name }

    public fun rule(id: String): XmlRuleSpec? = XmlRules.all.firstOrNull { it.id == id }

    public fun searchWidgets(query: String): List<XmlWidgetSpec> {
        val needle = query.lowercase()
        return XmlWidgets.all.filter {
            needle in it.tag.lowercase() ||
                needle in it.summary.lowercase() ||
                needle in it.category.name.lowercase()
        }
    }

    public fun searchAttributes(query: String): List<XmlAttrSpec> {
        val needle = query.lowercase()
        return XmlAttributes.all.filter {
            needle in it.name.lowercase() ||
                needle in it.summary.lowercase() ||
                needle in it.appliesTo.lowercase()
        }
    }

    public fun widgetsByCategory(category: XmlWidgetCategory): List<XmlWidgetSpec> =
        XmlWidgets.all.filter { it.category == category }

    public fun attributesFor(tag: String): List<XmlAttrSpec> {
        val widget = widget(tag)
        return XmlAttributes.all.filter { attr ->
            attr.appliesTo == "View" ||
                attr.appliesTo == tag ||
                (widget != null && attr.appliesTo == widget.parentTag) ||
                (widget != null && attr.qualifiedName in widget.keyAttributes)
        }
    }

    public fun colorsByFamily(family: String): List<XmlColorSpec> =
        XmlColors.all.filter { it.family == family }.sortedBy { it.tone }

    public fun dimensByRole(role: String): List<XmlDimenSpec> = XmlDimens.all.filter { it.role == role }

    public fun themeAttributes(): List<XmlStyleSpec> = XmlStyles.all.filter { it.kind == XmlResourceKind.THEME_ATTR }

    public fun counts(): Map<String, Int> = linkedMapOf(
        "widgets" to XmlWidgets.all.size,
        "attributes" to XmlAttributes.all.size,
        "styles" to XmlStyles.all.size,
        "colors" to XmlColors.all.size,
        "dimens" to XmlDimens.all.size,
        "resources" to XmlResources.all.size,
        "qualifiers" to XmlQualifiers.all.size,
        "presets" to XmlPresets.all.size,
        "rules" to XmlRules.all.size,
    )

    public fun totalEntries(): Int = counts().values.sum()
}

public object XmlSnippet {
    public fun widget(
        tag: String,
        attributes: Map<String, String> = emptyMap(),
        childrenXml: String = "",
        indent: String = "",
    ): String {
        val spec = XmlCatalog.widget(tag)
        val attrs = LinkedHashMap<String, String>()
        attrs["android:layout_width"] = when (spec?.defaultWidth) {
            XmlSizeRule.MATCH_PARENT -> "match_parent"
            else -> "wrap_content"
        }
        attrs["android:layout_height"] = when (spec?.defaultHeight) {
            XmlSizeRule.MATCH_PARENT -> "match_parent"
            else -> "wrap_content"
        }
        attrs.putAll(attributes)
        val rendered = attrs.entries.joinToString("") { (name, value) ->
            "\n$indent    $name=\"${XmlValueParser.escapeXmlAttribute(value)}\""
        }
        val elementName = spec?.fqcn?.takeIf { it.startsWith("androidx.") || it.startsWith("com.google.") }
            ?: tag
        return if (childrenXml.isEmpty()) {
            "$indent<$elementName$rendered />"
        } else {
            "$indent<$elementName$rendered>\n$childrenXml\n$indent</$elementName>"
        }
    }

    public fun withNamespaces(body: String): String {
        val header = "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
            "    xmlns:app=\"http://schemas.android.com/apk/res-auto\"\n" +
            "    xmlns:tools=\"http://schemas.android.com/tools\"\n" +
            "    android:layout_width=\"match_parent\"\n" +
            "    android:layout_height=\"match_parent\">"
        return header + "\n" + body + "\n</LinearLayout>"
    }

    public fun styleResource(style: XmlStyleSpec): String {
        val items = style.items.joinToString("\n") { item ->
            val attrName = if (item.startsWith("?attr/") || item.contains(":")) {
                item.removePrefix("?attr/")
            } else {
                item
            }
            "        <item name=\"$attrName\">@null</item>"
        }
        return "<style name=\"${style.name}\" parent=\"${style.parent}\">\n$items\n    </style>"
    }

    public fun colorResource(color: XmlColorSpec): String = "<color name=\"${color.name}\">${color.hex}</color>"

    public fun dimenResource(dimen: XmlDimenSpec): String {
        val unit = if (dimen.role == "typography") "sp" else "dp"
        val value = if (dimen.dp == dimen.dp.toInt().toDouble()) {
            dimen.dp.toInt().toString()
        } else {
            dimen.dp.toString()
        }
        return "<dimen name=\"${dimen.name}\">$value$unit</dimen>"
    }
}

public object XmlValidator {
    public fun validateElement(
        tag: String,
        attributes: Map<String, String>,
        parentTag: String? = null,
        minSdk: Int = 21,
    ): List<XmlValidationIssue> {
        val issues = ArrayList<XmlValidationIssue>()
        val widget = XmlCatalog.widget(tag)
        if (widget == null) {
            issues.add(
                XmlValidationIssue(
                    "unknown-tag",
                    XmlIssueSeverity.ERROR,
                    tag,
                    null,
                    "Unknown widget tag $tag",
                    "Use a catalog widget or a fully qualified custom view",
                ),
            )
        } else if (widget.minApi > minSdk) {
            issues.add(
                XmlValidationIssue(
                    "min-api",
                    XmlIssueSeverity.WARNING,
                    tag,
                    null,
                    "$tag requires API ${widget.minApi}, minSdk is $minSdk",
                    "Raise minSdk or guard with a version-qualified layout",
                ),
            )
        }
        if ("android:layout_width" !in attributes) {
            issues.add(
                XmlValidationIssue(
                    "missing-layout-width",
                    XmlIssueSeverity.ERROR,
                    tag,
                    "android:layout_width",
                    "Every view must declare android:layout_width",
                    "Add wrap_content, match_parent or 0dp",
                ),
            )
        }
        if ("android:layout_height" !in attributes) {
            issues.add(
                XmlValidationIssue(
                    "missing-layout-height",
                    XmlIssueSeverity.ERROR,
                    tag,
                    "android:layout_height",
                    "Every view must declare android:layout_height",
                    "Add wrap_content, match_parent or 0dp",
                ),
            )
        }
        for ((name, value) in attributes) {
            validateAttribute(tag, name, value, minSdk)?.let { issues.add(it) }
        }
        issues.addAll(semanticChecks(tag, attributes, parentTag))
        return issues
    }

    public fun validateAttribute(tag: String, name: String, value: String, minSdk: Int = 21): XmlValidationIssue? {
        val spec = XmlCatalog.attribute(name)
            ?: return XmlValidationIssue(
                "unknown-attribute",
                XmlIssueSeverity.ERROR,
                tag,
                name,
                "Unknown attribute $name on $tag",
                "Check the spelling against the attribute catalog",
            )
        if (spec.minApi > minSdk) {
            return XmlValidationIssue(
                "min-api",
                XmlIssueSeverity.WARNING,
                tag,
                name,
                "$name requires API ${spec.minApi}, minSdk is $minSdk",
                "Move it to a values-v${spec.minApi} resource or raise minSdk",
            )
        }
        if (!XmlValueParser.validateValue(spec.kind, value, spec.allowedValues)) {
            return XmlValidationIssue(
                "invalid-value",
                XmlIssueSeverity.ERROR,
                tag,
                name,
                "Value '$value' is not a valid ${spec.kind.name.lowercase()} for $name",
                "Expected ${spec.defaultValue} style values: ${spec.summary}",
            )
        }
        return null
    }

    private fun semanticChecks(
        tag: String,
        attributes: Map<String, String>,
        parentTag: String?,
    ): List<XmlValidationIssue> {
        val issues = ArrayList<XmlValidationIssue>()
        fun add(id: String, severity: XmlIssueSeverity, message: String, fix: String) {
            issues.add(XmlValidationIssue(id, severity, tag, null, message, fix))
        }
        val isImage = tag.contains("ImageView") || tag.contains("ImageButton")
        if (isImage && "android:contentDescription" !in attributes) {
            add(
                "missing-content-description",
                XmlIssueSeverity.WARNING,
                "Image without contentDescription",
                "Add android:contentDescription or @null if decorative",
            )
        }
        val text = attributes["android:text"]
        if (text != null && !text.startsWith("@") && !text.startsWith("?")) {
            add(
                "hardcoded-text",
                XmlIssueSeverity.WARNING,
                "Hardcoded text '$text' cannot be localized",
                "Move it to strings.xml",
            )
        }
        val textSize = attributes["android:textSize"]
        if (textSize != null && textSize.endsWith("dp")) {
            add(
                "text-size-dp",
                XmlIssueSeverity.WARNING,
                "Text size in dp ignores font scale",
                "Use sp for android:textSize",
            )
        }
        if (parentTag != null &&
            parentTag.contains("ScrollView") &&
            attributes["android:layout_height"] == "match_parent"
        ) {
            add(
                "match-parent-in-scroll",
                XmlIssueSeverity.ERROR,
                "match_parent height inside a ScrollView collapses",
                "Use wrap_content for the scrolling child",
            )
        }
        if (parentTag != null && parentTag.contains("ConstraintLayout")) {
            val hasHorizontal = attributes.keys.any { "constraintStart" in it || "constraintEnd" in it }
            val hasVertical = attributes.keys.any { "constraintTop" in it || "constraintBottom" in it }
            if (!hasHorizontal || !hasVertical) {
                add(
                    "unconstrained-child",
                    XmlIssueSeverity.WARNING,
                    "Child is not constrained on both axes",
                    "Constrain start/end and top/bottom",
                )
            }
            if (attributes["android:layout_width"] == "0dp" && !hasHorizontal) {
                add(
                    "zero-dp-without-constraints",
                    XmlIssueSeverity.ERROR,
                    "0dp width needs opposing horizontal constraints",
                    "Add start and end constraints",
                )
            }
        }
        if (tag.contains("EditText") && "android:inputType" !in attributes) {
            add(
                "input-type-missing",
                XmlIssueSeverity.INFO,
                "EditText without inputType",
                "Declare android:inputType for the right keyboard",
            )
        }
        if (attributes.keys.any { it.endsWith("marginLeft") || it.endsWith("marginRight") }) {
            add(
                "rtl-hardcoded-left-right",
                XmlIssueSeverity.WARNING,
                "Left/right margins break RTL locales",
                "Prefer marginStart and marginEnd",
            )
        }
        return issues
    }

    public fun validatePreset(preset: XmlPresetSpec): List<XmlValidationIssue> {
        val issues = ArrayList<XmlValidationIssue>()
        if (!preset.xml.contains("android:layout_width")) {
            issues.add(
                XmlValidationIssue(
                    "missing-layout-width",
                    XmlIssueSeverity.ERROR,
                    preset.rootTag,
                    null,
                    "Preset ${preset.name} has no layout_width",
                    "Add layout dimensions to the root",
                ),
            )
        }
        if (preset.nodeCount <= 0) {
            issues.add(
                XmlValidationIssue(
                    "empty-preset",
                    XmlIssueSeverity.ERROR,
                    preset.rootTag,
                    null,
                    "Preset ${preset.name} declares no nodes",
                    "Add child elements to the preset XML",
                ),
            )
        }
        return issues
    }

    public fun hasErrors(issues: List<XmlValidationIssue>): Boolean =
        issues.any { it.severity == XmlIssueSeverity.ERROR }
}

public object XmlThemeResolver {
    public fun resolveStyleChain(name: String): List<XmlStyleSpec> {
        val chain = ArrayList<XmlStyleSpec>()
        var current = XmlCatalog.style(name)
        val seen = HashSet<String>()
        while (current != null && seen.add(current.name)) {
            chain.add(current)
            current = XmlCatalog.style(current.parent)
        }
        return chain
    }

    public fun flattenedItems(name: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (style in resolveStyleChain(name).asReversed()) {
            for (item in style.items) {
                result[item] = style.name
            }
        }
        return result
    }

    public fun isDarkStyle(name: String): Boolean =
        name.contains(".Dark") || name.endsWith("Dark") || name.contains("DayNight")

    public fun bestQualifierFolder(
        base: String,
        available: List<String>,
        language: String? = null,
        night: Boolean = false,
        smallestWidthDp: Int = 360,
        orientation: String = "port",
    ): String? {
        fun score(folder: String): Int {
            var value = 0
            if (language != null && folder.contains("-$language")) value += 100
            if (night && folder.contains("-night")) value += 40
            if (!night && folder.contains("-notnight")) value += 10
            val sw = Regex("""sw(\d+)dp""").find(folder)?.groupValues?.get(1)?.toIntOrNull()
            if (sw != null) {
                if (sw > smallestWidthDp) return -1
                value += sw / 10
            }
            if (folder.contains("-$orientation")) value += 20
            return value
        }
        return available.filter { it.startsWith(base) }
            .map { it to score(it) }
            .filter { it.second >= 0 }
            .maxByOrNull { it.second }?.first
    }
}

@DslMarker
public annotation class XmlExpansionDsl

@XmlExpansionDsl
public class XmlElementBuilder(public val tag: String) {
    private val attributes = LinkedHashMap<String, String>()
    private val children = ArrayList<String>()

    public fun attr(name: String, value: String): XmlElementBuilder {
        attributes[name] = value
        return this
    }

    public fun id(value: String): XmlElementBuilder = attr("android:id", "@+id/$value")

    public fun width(value: String): XmlElementBuilder = attr("android:layout_width", value)

    public fun height(value: String): XmlElementBuilder = attr("android:layout_height", value)

    public fun text(value: String): XmlElementBuilder = attr("android:text", value)

    public fun child(tag: String, block: XmlElementBuilder.() -> Unit = {}) {
        children.add(XmlElementBuilder(tag).apply(block).build())
    }

    public fun raw(xml: String) {
        children.add(xml)
    }

    public fun validate(parentTag: String? = null): List<XmlValidationIssue> =
        XmlValidator.validateElement(tag, attributes, parentTag)

    public fun build(): String = XmlSnippet.widget(tag, attributes, children.joinToString("\n"))
}

public fun xmlElement(tag: String, block: XmlElementBuilder.() -> Unit = {}): String =
    XmlElementBuilder(tag).apply(block).build()

@XmlExpansionDsl
public class XmlCatalogQueryBuilder {
    public var category: XmlWidgetCategory? = null
    public var text: String = ""
    public var containersOnly: Boolean = false
    public var maxMinApi: Int = Int.MAX_VALUE

    public fun build(): List<XmlWidgetSpec> = XmlWidgets.all.filter { widget ->
        (category == null || widget.category == category) &&
            (!containersOnly || widget.container) &&
            widget.minApi <= maxMinApi &&
            (
                text.isEmpty() ||
                    text.lowercase() in widget.tag.lowercase() ||
                    text.lowercase() in widget.summary.lowercase()
                )
    }
}

public fun xmlWidgetQuery(block: XmlCatalogQueryBuilder.() -> Unit): List<XmlWidgetSpec> =
    XmlCatalogQueryBuilder().apply(block).build()

public object XmlPreviewBridge {
    public fun interpretSnippet(xml: String): String {
        val interpreter = dev.rotalexdev.anything.preview.xml.XmlLayoutInterpreter()
        return when (val result = interpreter.interpret(xml)) {
            is dev.rotalexdev.anything.preview.xml.PreviewResult.Success -> result.value.dump()
            is dev.rotalexdev.anything.preview.xml.PreviewResult.Failure ->
                "ERROR " + result.diagnostics.joinToString("; ") { it.message }
        }
    }

    public fun interpretPreset(name: String): String {
        val preset = XmlCatalog.preset(name) ?: return "ERROR unknown preset $name"
        return interpretSnippet(preset.xml)
    }

    public fun nodeCountOf(xml: String): Int {
        val interpreter = dev.rotalexdev.anything.preview.xml.XmlLayoutInterpreter()
        return when (val result = interpreter.interpret(xml)) {
            is dev.rotalexdev.anything.preview.xml.PreviewResult.Success -> result.value.countNodes()
            is dev.rotalexdev.anything.preview.xml.PreviewResult.Failure -> -1
        }
    }
}

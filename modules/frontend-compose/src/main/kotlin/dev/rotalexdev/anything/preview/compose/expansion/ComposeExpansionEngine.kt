package dev.rotalexdev.anything.preview.compose.expansion

import dev.rotalexdev.anything.preview.compose.composeSource

public object ComposeCatalog {
    public fun component(name: String): ComposeComponentSpec? =
        ComposeComponents.all.firstOrNull { it.name == name || it.fqcn == name }

    public fun modifier(name: String): List<ComposeModifierSpec> = ComposeModifiers.all.filter { it.name == name }

    public fun icon(name: String, style: ComposeIconStyle = ComposeIconStyle.FILLED): ComposeIconSpec? =
        ComposeIcons.all.firstOrNull { it.name == name && it.style == style }

    public fun token(name: String): ComposeTokenSpec? = ComposeTokens.all.firstOrNull { it.name == name }

    public fun animation(name: String): ComposeAnimationSpec? = ComposeAnimations.all.firstOrNull { it.name == name }

    public fun layout(name: String): ComposeLayoutSpec? = ComposeLayouts.all.firstOrNull { it.name == name }

    public fun preset(name: String): ComposePresetSpec? = ComposePresets.all.firstOrNull { it.name == name }

    public fun rule(id: String): ComposeRuleSpec? = ComposeRules.all.firstOrNull { it.id == id }

    public fun defaults(name: String): ComposeTokenSpec? =
        ComposeDefaults.all.firstOrNull { it.name == "defaults." + name || it.name == name }

    public fun searchComponents(query: String): List<ComposeComponentSpec> {
        val needle = query.lowercase()
        return ComposeComponents.all.filter {
            needle in it.name.lowercase() ||
                needle in it.summary.lowercase() ||
                needle in it.category.name.lowercase()
        }
    }

    public fun searchModifiers(query: String): List<ComposeModifierSpec> {
        val needle = query.lowercase()
        return ComposeModifiers.all.filter {
            needle in it.name.lowercase() || needle in it.summary.lowercase()
        }
    }

    public fun searchIcons(query: String): List<ComposeIconSpec> {
        val needle = query.lowercase()
        return ComposeIcons.all.filter {
            needle in it.name.lowercase() || needle in it.category.lowercase()
        }
    }

    public fun componentsByCategory(category: ComposeComponentCategory): List<ComposeComponentSpec> =
        ComposeComponents.all.filter { it.category == category }

    public fun modifiersByCategory(category: ComposeModifierCategory): List<ComposeModifierSpec> =
        ComposeModifiers.all.filter { it.category == category }

    public fun iconsByCategory(category: String): List<ComposeIconSpec> =
        ComposeIcons.all.filter { it.category == category }

    public fun tokensByKind(kind: ComposeTokenKind): List<ComposeTokenSpec> =
        ComposeTokens.all.filter { it.kind == kind }

    public fun counts(): Map<String, Int> = linkedMapOf(
        "components" to ComposeComponents.all.size,
        "modifiers" to ComposeModifiers.all.size,
        "icons" to ComposeIcons.all.size,
        "tokens" to ComposeTokens.all.size,
        "animations" to ComposeAnimations.all.size,
        "layouts" to ComposeLayouts.all.size,
        "presets" to ComposePresets.all.size,
        "rules" to ComposeRules.all.size,
        "defaults" to ComposeDefaults.all.size,
    )

    public fun totalEntries(): Int = counts().values.sum()
}

public object ComposeSnippet {
    public fun call(
        component: String,
        arguments: Map<String, String> = emptyMap(),
        content: String = "",
        indent: String = "",
    ): String {
        val spec = ComposeCatalog.component(component)
        val args = arguments.entries.joinToString(", ") { (name, value) -> "$name = $value" }
        val head = if (args.isEmpty()) "$indent$component" else "$indent$component($args)"
        return when {
            content.isNotEmpty() -> "$head {\n$content\n$indent}"
            spec != null && spec.container -> "$head {\n$indent    // content\n$indent}"
            args.isEmpty() -> "$head()"
            else -> head
        }
    }

    public fun modifierChain(calls: List<String>): String =
        if (calls.isEmpty()) "Modifier" else "Modifier." + calls.joinToString(".")

    public fun importsFor(components: List<String>): List<String> =
        components.mapNotNull { ComposeCatalog.component(it)?.importLine }.distinct().sorted()

    public fun previewFunction(name: String, body: String, dark: Boolean = false): String {
        val uiMode = if (dark) ", uiMode = Configuration.UI_MODE_NIGHT_YES" else ""
        return "@Preview(showBackground = true$uiMode)\n@Composable\nfun ${name}Preview() {\n" +
            "    MaterialTheme {\n$body\n    }\n}"
    }
}

public object ComposeValidator {
    public fun validateCall(
        component: String,
        arguments: Map<String, String>,
        hasContent: Boolean = false,
    ): List<ComposeValidationIssue> {
        val issues = ArrayList<ComposeValidationIssue>()
        val spec = ComposeCatalog.component(component)
        if (spec == null) {
            issues.add(
                ComposeValidationIssue(
                    "unknown-component",
                    ComposeIssueSeverity.ERROR,
                    component,
                    "Unknown composable $component",
                    "Use a catalog component or check the import",
                ),
            )
            return issues
        }
        for (name in arguments.keys) {
            if (name !in spec.parameters && name !in spec.slotParameters) {
                issues.add(
                    ComposeValidationIssue(
                        "unknown-parameter",
                        ComposeIssueSeverity.ERROR,
                        component,
                        "$component has no parameter $name",
                        "Known parameters: ${spec.parameters.joinToString(", ")}",
                    ),
                )
            }
        }
        if (component in setOf("Icon", "Image") && "contentDescription" !in arguments) {
            issues.add(
                ComposeValidationIssue(
                    "missing-content-description",
                    ComposeIssueSeverity.WARNING,
                    component,
                    "$component without contentDescription",
                    "Pass a description or null for decorative content",
                ),
            )
        }
        if (spec.container && !hasContent && spec.slotParameters.contains("content")) {
            issues.add(
                ComposeValidationIssue(
                    "empty-container",
                    ComposeIssueSeverity.INFO,
                    component,
                    "$component container has no content",
                    "Add child composables in the content lambda",
                ),
            )
        }
        val text = arguments["text"]
        if (text != null && text.startsWith("\"") && component == "Text") {
            issues.add(
                ComposeValidationIssue(
                    "hardcoded-text",
                    ComposeIssueSeverity.INFO,
                    component,
                    "Hardcoded text cannot be localized",
                    "Use stringResource(R.string. ...)",
                ),
            )
        }
        return issues
    }

    public fun validateModifierChain(calls: List<String>): List<ComposeValidationIssue> {
        val issues = ArrayList<ComposeValidationIssue>()
        val names = calls.map { it.substringBefore('(').trim() }
        fun indexOf(name: String): Int = names.indexOf(name)
        val padding = indexOf("padding")
        val background = indexOf("background")
        if (padding >= 0 && background > padding) {
            issues.add(
                ComposeValidationIssue(
                    "modifier-order-padding-background",
                    ComposeIssueSeverity.WARNING,
                    "Modifier",
                    "Padding before background shrinks the colored area",
                    "Move background before padding to cover the padded area",
                ),
            )
        }
        val clickable = indexOf("clickable")
        val clip = indexOf("clip")
        if (clickable >= 0 && clip > clickable) {
            issues.add(
                ComposeValidationIssue(
                    "modifier-order-clip-clickable",
                    ComposeIssueSeverity.WARNING,
                    "Modifier",
                    "Clickable before clip ripples outside the shape",
                    "Clip before clickable so the indication is clipped",
                ),
            )
        }
        val duplicates = names.groupBy { it }.filterValues { it.size > 1 }.keys
        for (name in duplicates) {
            if (name !in setOf("padding", "offset")) {
                issues.add(
                    ComposeValidationIssue(
                        "duplicate-modifier",
                        ComposeIssueSeverity.INFO,
                        "Modifier",
                        "Modifier $name appears ${names.count { it == name }} times in one chain",
                        "Combine or remove the repeated $name",
                    ),
                )
            }
        }
        for (name in names) {
            if (ComposeCatalog.modifier(name).isEmpty() &&
                !name.startsWith("padding") &&
                !name.startsWith("size") &&
                !name.startsWith("clip") &&
                !name.startsWith("background")
            ) {
                issues.add(
                    ComposeValidationIssue(
                        "unknown-modifier",
                        ComposeIssueSeverity.ERROR,
                        "Modifier",
                        "Unknown modifier $name",
                        "Check the modifier catalog for the right name",
                    ),
                )
            }
        }
        return issues
    }

    public fun validatePreset(preset: ComposePresetSpec): List<ComposeValidationIssue> {
        val issues = ArrayList<ComposeValidationIssue>()
        if (!preset.source.contains("@Composable")) {
            issues.add(
                ComposeValidationIssue(
                    "missing-composable",
                    ComposeIssueSeverity.ERROR,
                    preset.rootComponent,
                    "Preset ${preset.name} is not a composable function",
                    "Annotate the preset function with @Composable",
                ),
            )
        }
        if (preset.usesState && !preset.source.contains("remember")) {
            issues.add(
                ComposeValidationIssue(
                    "remember-missing",
                    ComposeIssueSeverity.ERROR,
                    preset.rootComponent,
                    "Preset ${preset.name} declares state without remember",
                    "Wrap state creation in remember",
                ),
            )
        }
        return issues
    }

    public fun hasErrors(issues: List<ComposeValidationIssue>): Boolean =
        issues.any { it.severity == ComposeIssueSeverity.ERROR }
}

@DslMarker
public annotation class ComposeExpansionDsl

@ComposeExpansionDsl
public class ComposeCallBuilder(public val component: String) {
    private val arguments = LinkedHashMap<String, String>()
    private val modifiers = ArrayList<String>()
    private val children = ArrayList<String>()

    public fun arg(name: String, value: String): ComposeCallBuilder {
        arguments[name] = value
        return this
    }

    public fun text(value: String): ComposeCallBuilder = arg("text", "\"$value\"")

    public fun modifier(call: String): ComposeCallBuilder {
        modifiers.add(call)
        return this
    }

    public fun padding(dp: Int): ComposeCallBuilder = modifier("padding($dp.dp)")

    public fun fillMaxWidth(): ComposeCallBuilder = modifier("fillMaxWidth()")

    public fun child(component: String, block: ComposeCallBuilder.() -> Unit = {}) {
        children.add(ComposeCallBuilder(component).apply(block).build())
    }

    public fun raw(source: String) {
        children.add(source)
    }

    public fun validate(): List<ComposeValidationIssue> =
        ComposeValidator.validateCall(component, arguments, children.isNotEmpty()) +
            ComposeValidator.validateModifierChain(modifiers)

    public fun build(): String {
        val args = LinkedHashMap(arguments)
        if (modifiers.isNotEmpty()) {
            args["modifier"] = ComposeSnippet.modifierChain(modifiers)
        }
        return ComposeSnippet.call(component, args, children.joinToString("\n"))
    }
}

public fun composeCall(component: String, block: ComposeCallBuilder.() -> Unit = {}): String =
    ComposeCallBuilder(component).apply(block).build()

@ComposeExpansionDsl
public class ComposeCatalogQueryBuilder {
    public var category: ComposeComponentCategory? = null
    public var text: String = ""
    public var containersOnly: Boolean = false
    public var material3Only: Boolean = false

    public fun build(): List<ComposeComponentSpec> = ComposeComponents.all.filter { component ->
        (category == null || component.category == category) &&
            (!containersOnly || component.container) &&
            (!material3Only || component.isMaterial3) &&
            (
                text.isEmpty() ||
                    text.lowercase() in component.name.lowercase() ||
                    text.lowercase() in component.summary.lowercase()
                )
    }
}

public fun composeComponentQuery(block: ComposeCatalogQueryBuilder.() -> Unit): List<ComposeComponentSpec> =
    ComposeCatalogQueryBuilder().apply(block).build()

public object ComposePreviewBridge {
    public fun evaluateSnippet(source: String): String {
        val result = dev.rotalexdev.anything.preview.compose.composeSource(source)
        return result.dump()
    }

    public fun evaluatePreset(name: String): String {
        val preset = ComposeCatalog.preset(name) ?: return "ERROR unknown preset $name"
        return evaluateSnippet(preset.source)
    }

    public fun nodeCountOf(source: String): Int {
        val result = dev.rotalexdev.anything.preview.compose.composeSource(source)
        return result.rootOrNull?.count() ?: -1
    }

    public fun isSuccess(source: String): Boolean =
        composeSource(source).isSuccess
}

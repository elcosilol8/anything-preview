package dev.rotalexdev.anything.preview.compose.preview

import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KAnnotationUse
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KBinary
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KCall
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KClassDecl
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KClassKind
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KExpr
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KFunDecl
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KLit
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KMember
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KName
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KTemplate
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KTemplatePart
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KUnary
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KValDecl
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KValue
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KotlinParser
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.display

/**
 * Discovers `@Preview` functions in Compose source, Fast Compose /
 * Android Studio style:
 *  - multiple `@Preview` on one function → one variant each;
 *  - fully-qualified `@androidx.compose.ui.tooling.preview.Preview` works;
 *  - multi-preview meta-annotations (`@MyPreviews` annotated with several
 *    `@Preview`) expand, recursively, with cycle protection;
 *  - `@PreviewParameter(Provider::class)` expands provider values
 *    (`sequenceOf`/`listOf` in the provider class) into variants;
 *  - problems (required parameter without provider/default, unknown
 *    provider, duplicate id) are diagnostics, not failures.
 *
 * Discovery is pure source analysis: it never executes the file.
 */
public object PreviewDiscovery {

    public fun discover(source: String): PreviewDiscoveryResult {
        val program = KotlinParser().parse(source)
        val diagnostics = ArrayList<PreviewDiagnostic>()
        val previews = ArrayList<PreviewDescriptor>()

        val metaAnnotations = program.classes
            .filter { it.kind == KClassKind.AnnotationClass }
            .associateBy { it.name }
        val providerClasses = program.classes.associateBy { it.name }

        for (function in program.functions) {
            val annotations = expandAnnotations(
                function.annotations,
                metaAnnotations,
                visited = emptySet(),
            )
            if (annotations.isEmpty()) continue
            if ("private" in function.modifiers) {
                diagnostics.add(
                    PreviewDiagnostic(
                        function.name,
                        "@Preview function is private; previews must be visible to the tooling",
                        function.pos.line,
                    ),
                )
            }
            val parameterVariants = parameterVariants(
                function,
                providerClasses,
                diagnostics,
            )
            for (annotation in annotations) {
                for (values in parameterVariants) {
                    previews.add(
                        PreviewDescriptor(
                            id = stableId(program.packageName, function, annotation, values),
                            functionName = function.name,
                            packageName = program.packageName,
                            annotation = annotation,
                            parameterValues = values,
                            isComposable = function.hasAnnotation("Composable"),
                            sourceLine = function.pos.line,
                        ),
                    )
                }
            }
        }

        val duplicateIds = previews.groupBy { it.id }.filterValues { it.size > 1 }.keys
        for (id in duplicateIds) {
            diagnostics.add(
                PreviewDiagnostic(
                    id.substringAfterLast('.').substringBefore('#'),
                    "duplicate preview id '$id' (same name/group/parameters); " +
                        "give variants distinct @Preview(name = …)",
                ),
            )
        }
        return PreviewDiscoveryResult(previews, diagnostics)
    }

    /** Expands direct `@Preview` uses plus meta-annotations, in source order. */
    private fun expandAnnotations(
        uses: List<KAnnotationUse>,
        metaAnnotations: Map<String, KClassDecl>,
        visited: Set<String>,
    ): List<PreviewAnnotation> {
        val out = ArrayList<PreviewAnnotation>()
        for (use in uses) {
            when {
                use.name == "Preview" -> out.add(parsePreviewAnnotation(use))
                use.name in metaAnnotations && use.name !in visited -> {
                    val decl = metaAnnotations.getValue(use.name)
                    out.addAll(
                        expandAnnotations(decl.annotations, metaAnnotations, visited + use.name),
                    )
                }
            }
        }
        return out
    }

    /** Parses one `@Preview(...)` argument list into the resolved model. */
    public fun parsePreviewAnnotation(use: KAnnotationUse): PreviewAnnotation {
        var result = PreviewAnnotation.DEFAULT
        // Positional order follows the AndroidX constructor.
        val positionalNames = listOf(
            "name", "group", "apiLevel", "widthDp", "heightDp", "locale",
            "fontScale", "showSystemUi", "showBackground", "backgroundColor",
            "uiMode", "device", "wallpaper", "showDecoration",
        )
        var positionalIndex = 0
        for (arg in use.args) {
            val field = arg.name ?: positionalNames.getOrNull(positionalIndex++)
                ?: continue
            result = when (field) {
                "name" -> result.copy(name = stringValue(arg.expr) ?: result.name)
                "group" -> result.copy(group = stringValue(arg.expr) ?: result.group)
                "apiLevel" -> result.copy(apiLevel = intValue(arg.expr) ?: result.apiLevel)
                "widthDp" -> result.copy(widthDp = intValue(arg.expr) ?: result.widthDp)
                "heightDp" -> result.copy(heightDp = intValue(arg.expr) ?: result.heightDp)
                "locale" -> result.copy(locale = stringValue(arg.expr) ?: result.locale)
                "fontScale" -> result.copy(
                    fontScale = floatValue(arg.expr) ?: result.fontScale,
                )
                "showSystemUi" -> result.copy(
                    showSystemUi = boolValue(arg.expr) ?: result.showSystemUi,
                )
                "showBackground" -> result.copy(
                    showBackground = boolValue(arg.expr) ?: result.showBackground,
                )
                "backgroundColor" -> result.copy(
                    backgroundColor = longValue(arg.expr) ?: result.backgroundColor,
                )
                "uiMode" -> result.copy(uiMode = uiModeValue(arg.expr) ?: result.uiMode)
                "device" -> result.copy(device = deviceValue(arg.expr) ?: result.device)
                "wallpaper" -> result.copy(wallpaper = intValue(arg.expr) ?: result.wallpaper)
                "showDecoration" -> result.copy(
                    showDecoration = boolValue(arg.expr) ?: result.showDecoration,
                )
                else -> result
            }
        }
        return result
    }

    private fun parameterVariants(
        function: KFunDecl,
        providerClasses: Map<String, KClassDecl>,
        diagnostics: MutableList<PreviewDiagnostic>,
    ): List<Map<String, Any?>> {
        var variants: List<Map<String, Any?>> = listOf(emptyMap())
        for (param in function.params) {
            val providerUse = param.annotations.firstOrNull { it.name == "PreviewParameter" }
            if (providerUse == null) {
                if (param.defaultValue == null) {
                    diagnostics.add(
                        PreviewDiagnostic(
                            function.name,
                            "parameter '${param.name}' has no default and no " +
                                "@PreviewParameter provider; preview cannot be instantiated as-is",
                            param.pos.line,
                        ),
                    )
                }
                continue
            }
            val provider = parsePreviewParameter(providerUse)
            val values = providerValues(provider, providerClasses)
            if (values == null) {
                diagnostics.add(
                    PreviewDiagnostic(
                        function.name,
                        "@PreviewParameter provider '${provider.providerClass}' not found " +
                            "in source or has no literal `values`",
                        param.pos.line,
                    ),
                )
                continue
            }
            val limited = values.take(provider.limit)
            variants = variants.flatMap { base ->
                limited.map { value -> base + (param.name to value) }
            }
        }
        return variants
    }

    public fun parsePreviewParameter(use: KAnnotationUse): PreviewParameterAnnotation {
        var providerClass = ""
        var limit = Int.MAX_VALUE
        var positionalIndex = 0
        for (arg in use.args) {
            val field = arg.name ?: listOf("provider", "limit").getOrNull(positionalIndex++)
            when (field) {
                "provider" -> providerClass = classLiteralName(arg.expr) ?: ""
                "limit" -> limit = intValue(arg.expr) ?: limit
            }
        }
        return PreviewParameterAnnotation(providerClass, limit)
    }

    /** Literal `values` of a provider class: `sequenceOf(…)` / `listOf(…)`. */
    private fun providerValues(
        provider: PreviewParameterAnnotation,
        providerClasses: Map<String, KClassDecl>,
    ): List<Any?>? {
        val decl = providerClasses[provider.providerClass.substringAfterLast('.')]
            ?: return null
        val valuesDecl = decl.members.filterIsInstance<KValDecl>()
            .firstOrNull { it.name == "values" } ?: return null
        val initializer = valuesDecl.initializer ?: valuesDecl.getter ?: return null
        return literalList(initializer)
    }

    private fun literalList(expr: KExpr): List<Any?>? = when (expr) {
        is KCall -> {
            val calleeName = (expr.callee as? KName)?.name
            if (calleeName in setOf("sequenceOf", "listOf", "setOf", "arrayOf")) {
                expr.allArgs().map { literalValue(it.expr) }
            } else {
                null
            }
        }
        else -> null
    }

    /** Literal value of an annotation/provider expression, or a display string. */
    public fun literalValue(expr: KExpr): Any? = when (expr) {
        is KLit -> when (val value = expr.value) {
            KValue.KNull -> null
            is KValue.KBool -> value.value
            is KValue.KInt -> if (value.isLong) value.value else value.value.toInt()
            is KValue.KDouble -> if (value.isFloat) value.value.toFloat() else value.value
            is KValue.KStr -> value.value
            is KValue.KChar -> value.value
            else -> value.display()
        }
        is KUnary -> {
            val inner = literalValue(expr.expr)
            when {
                expr.op == "-" && inner is Int -> -inner
                expr.op == "-" && inner is Long -> -inner
                expr.op == "-" && inner is Double -> -inner
                expr.op == "-" && inner is Float -> -inner
                expr.op == "!" && inner is Boolean -> !inner
                else -> null
            }
        }
        is KTemplate -> expr.parts.joinToString("") { part ->
            when (part) {
                is KTemplatePart.Text -> part.text
                is KTemplatePart.Embedded -> literalValue(part.expr)?.toString() ?: ""
            }
        }
        is KName -> expr.name
        is KMember -> constantPath(expr)
        is KCall -> {
            // Constructor call in provider values: keep its literal fields.
            val calleeName = (expr.callee as? KName)?.name ?: "value"
            val fields = LinkedHashMap<String, Any?>()
            for ((index, arg) in expr.allArgs().withIndex()) {
                fields[arg.name ?: "arg$index"] = literalValue(arg.expr)
            }
            mapOf("__type" to calleeName) + fields
        }
        else -> null
    }

    private fun constantPath(expr: KExpr): String = when (expr) {
        is KName -> expr.name
        is KMember -> constantPath(expr.receiver) + "." + expr.name
        else -> literalValue(expr)?.toString() ?: ""
    }

    private fun classLiteralName(expr: KExpr): String? = when (expr) {
        is KMember -> if (expr.name == "::class") constantPath(expr.receiver) else constantPath(expr)
        is KName -> expr.name
        else -> null
    }

    private fun stringValue(expr: KExpr): String? =
        (literalValue(expr) as? String) ?: constantPath(expr).takeIf { it.isNotEmpty() }

    private fun intValue(expr: KExpr): Int? = when (val value = literalValue(expr)) {
        is Int -> value
        is Long -> value.toInt()
        else -> null
    }

    private fun longValue(expr: KExpr): Long? = when (val value = literalValue(expr)) {
        is Int -> value.toLong()
        is Long -> value
        else -> null
    }

    private fun floatValue(expr: KExpr): Float? = when (val value = literalValue(expr)) {
        is Float -> value
        is Double -> value.toFloat()
        is Int -> value.toFloat()
        else -> null
    }

    private fun boolValue(expr: KExpr): Boolean? = literalValue(expr) as? Boolean

    private fun uiModeValue(expr: KExpr): Int? = when (expr) {
        is KBinary -> {
            // `Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_CAR`
            val left = uiModeValue(expr.left)
            val right = uiModeValue(expr.right)
            if (left != null && right != null) left or right else left ?: right
        }
        else -> intValue(expr) ?: UiMode.resolve(constantPath(expr))
    }

    private fun deviceValue(expr: KExpr): String? {
        val literal = literalValue(expr)
        if (literal is String && literal.contains(':')) return literal
        val path = constantPath(expr)
        // Devices.PIXEL_7 → keep the constant; DeviceSpec.resolve handles it.
        return path.ifEmpty { literal as? String }
    }

    private fun stableId(
        packageName: String?,
        function: KFunDecl,
        annotation: PreviewAnnotation,
        values: Map<String, Any?>,
    ): String {
        val base = listOfNotNull(packageName, function.name).joinToString(".")
        val variant = buildString {
            append('#')
            append(annotation.name.ifEmpty { "default" })
            if (annotation.group.isNotEmpty()) append('[').append(annotation.group).append(']')
            if (annotation.isNight) append("[night]")
            if (annotation.device.isNotEmpty()) append('[').append(annotation.device).append(']')
            if (values.isNotEmpty()) {
                append('(')
                append(values.entries.joinToString(",") { "${it.key}=${it.value}" })
                append(')')
            }
        }
        return base + variant
    }
}

package dev.rotalexdev.anything.preview.engine.harvest

/**
 * Typed model of a public-API dump: binary-compatibility-validator `.api`
 * files (JVM descriptor signatures inside class blocks) and Kotlin-signature
 * dumps in the Metalava / `apiDump` text style
 * (`public fun Button(modifier: Modifier = ..., onClick: () -> Unit)`).
 *
 * Both dialects are harvested because AndroidX publishes `.api` files while
 * some libraries publish signature text; the denominator must not depend on
 * which dump a library chose.
 */
public enum class ApiDialect { BINARY_COMPATIBILITY, KOTLIN_SIGNATURE }

public data class ApiParameter(
    /** Parameter name when the dialect carries it; BCV descriptors do not. */
    public val name: String?,
    public val typeName: String,
    public val hasDefault: Boolean = false,
    public val isVararg: Boolean = false,
    /** Position in the parameter list; identity fallback when unnamed. */
    public val index: Int,
) {
    /** Stable identity fragment: name when known, else `arg<index>:Type`. */
    public val identity: String get() = name ?: "arg$index:${typeName.substringAfterLast('.')}"
}

public data class ApiFunction(
    public val ownerClass: String,
    public val name: String,
    public val parameters: List<ApiParameter>,
    public val returnType: String,
    public val modifiers: Set<String> = emptySet(),
    public val annotations: List<String> = emptyList(),
    public val isConstructor: Boolean = false,
) {
    public val isComposable: Boolean
        get() = annotations.any { it.substringAfterLast('.') == "Composable" }

    /**
     * Heuristic the harvester is explicit about: a function returning Unit
     * whose first parameter is a Composer (or that is annotated
     * `@Composable` in signature dumps) is a composable. In BCV dumps the
     * synthetic `Composer`/`$changed` parameters are the tell.
     */
    public val looksComposable: Boolean
        get() = isComposable ||
            parameters.any {
                it.typeName.endsWith("runtime.Composer") || it.typeName == "Composer"
            }

    /** Synthetic parameters added by the Compose compiler, not user surface. */
    public fun userParameters(): List<ApiParameter> = parameters.filterNot { param ->
        param.typeName.endsWith("runtime.Composer") ||
            (param.name?.startsWith("$") == true) ||
            (
                param.identity.startsWith("arg") &&
                    param.typeName == "Int" &&
                    parameters.any { it.typeName.endsWith("runtime.Composer") } &&
                    param.index >= parameters.size - SYNTHETIC_TAIL
                )
    }

    public fun signature(): String = "$ownerClass#$name(${parameters.joinToString(", ") { it.typeName }}): $returnType"

    private companion object {
        const val SYNTHETIC_TAIL: Int = 2
    }
}

public data class ApiProperty(
    public val ownerClass: String,
    public val name: String,
    public val typeName: String,
    public val modifiers: Set<String> = emptySet(),
)

public data class ApiClass(
    public val name: String,
    public val modifiers: Set<String> = emptySet(),
    public val superTypes: List<String> = emptyList(),
    public val functions: List<ApiFunction> = emptyList(),
    public val properties: List<ApiProperty> = emptyList(),
) {
    public val simpleName: String get() = name.substringAfterLast('.').substringAfterLast('/')
    public val packageName: String
        get() = name.replace('/', '.').substringBeforeLast('.', "")
}

public data class ApiDocument(
    public val classes: List<ApiClass>,
    public val dialect: ApiDialect,
    public val diagnostics: List<HarvestDiagnostic> = emptyList(),
) {
    public val functions: List<ApiFunction> get() = classes.flatMap { it.functions }
    public val properties: List<ApiProperty> get() = classes.flatMap { it.properties }

    public fun composables(): List<ApiFunction> = functions.filter { it.looksComposable }
}

package dev.rotalexdev.anything.preview.xml

/**
 * Entry point DSL.
 *
 * ```kotlin
 * val result = preview {
 *     viewport(360, 640)
 *     theme(Themes.Dark)
 *     resources {
 *         string("title", "Hola")
 *         color("brand", "#FF3F51B5")
 *         dimen("pad", "16dp")
 *     }
 *     xml("""
 *         <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
 *             android:layout_width="match_parent"
 *             android:layout_height="match_parent"
 *             android:orientation="vertical">
 *             <TextView android:layout_width="wrap_content"
 *                 android:layout_height="wrap_content"
 *                 android:text="@string/title" />
 *         </LinearLayout>
 *     """)
 * }
 * val placed = result.valueOrThrow().placed
 * ```
 */

public data class Preview(
    public val root: UiNode,
    public val placed: PlacedNode,
    public val viewport: Viewport,
    public val theme: Theme,
    public val diagnostics: List<Diagnostic> = emptyList(),
) {
    public val warnings: List<Diagnostic>
        get() = diagnostics.filter { it.severity == Severity.WARNING }

    public fun dump(): String = placed.dump()

    public fun toJson(): String = placed.toJson()
}

@PreviewDslMarker
public class PreviewBuilder {
    private var xmlSource: String? = null
    private var viewport: Viewport = Viewport.PHONE
    private var theme: Theme = Themes.Light
    private var density: Density = Density.MDPI
    private val resourcesBuilder = ResourceTableBuilder()
    private var reportUnknownAttributes: Boolean = true
    private var strictUnknownTags: Boolean = false
    private var layoutProvider: (String) -> String? = { null }

    /** The layout document to preview. Required. */
    public fun xml(source: String) {
        xmlSource = source
    }

    /** Previews a layout previously registered via `resources { layout(...) }`. */
    public fun xmlLayout(name: String) {
        pendingLayoutName = name
    }

    private var pendingLayoutName: String? = null

    public fun viewport(widthDp: Int, heightDp: Int) {
        viewport = Viewport(widthDp.toFloat(), heightDp.toFloat())
    }

    public fun viewport(viewport: Viewport) {
        this.viewport = viewport
    }

    public fun theme(theme: Theme) {
        this.theme = theme
    }

    /** Layers attribute overrides over the current theme. */
    public fun themeOverlay(vararg attributes: Pair<String, String>) {
        theme = theme.overlay(attributes.toMap())
    }

    public fun density(density: Density) {
        this.density = density
    }

    public fun density(value: Float, fontScale: Float = 1f) {
        density = Density(value, fontScale)
    }

    public fun resources(block: ResourceTableBuilder.() -> Unit) {
        resourcesBuilder.block()
    }

    /** Merges a values document (`res/values XML files` content). */
    public fun valuesXml(source: String): PreviewResult<Unit> =
        when (val parsed = ResourceTable.fromValuesXml(source)) {
            is PreviewResult.Success -> {
                resourcesBuilder.include(parsed.value)
                PreviewResult.Success(Unit, parsed.diagnostics)
            }
            is PreviewResult.Failure -> parsed
        }

    public fun reportUnknownAttributes(enabled: Boolean) {
        reportUnknownAttributes = enabled
    }

    public fun strictUnknownTags(enabled: Boolean) {
        strictUnknownTags = enabled
    }

    /** Supplies `<include>` sources not present in the resource table. */
    public fun layoutProvider(provider: (String) -> String?) {
        layoutProvider = provider
    }

    public fun build(): PreviewResult<Preview> {
        val table = resourcesBuilder.build()
        val source = xmlSource ?: pendingLayoutName?.let { name ->
            table.layouts[name] ?: layoutProvider(name)
        } ?: return PreviewResult.Failure(
            listOf(
                Diagnostic(
                    Severity.ERROR,
                    DiagnosticCode.EMPTY_DOCUMENT,
                    "preview { } needs xml(...) or xmlLayout(...) with a registered layout",
                ),
            ),
        )
        val interpreter = XmlLayoutInterpreter(
            resources = table,
            theme = theme,
            options = InterpreterOptions(
                density = density,
                reportUnknownAttributes = reportUnknownAttributes,
                strictUnknownTags = strictUnknownTags,
                layoutProvider = layoutProvider,
            ),
        )
        return interpreter.interpret(source).map { root ->
            Preview(
                root = root,
                placed = LayoutEngine(density).layout(root, viewport),
                viewport = viewport,
                theme = theme,
            )
        }.let { result ->
            when (result) {
                is PreviewResult.Success ->
                    PreviewResult.Success(
                        result.value.copy(diagnostics = result.diagnostics),
                        result.diagnostics,
                    )
                is PreviewResult.Failure -> result
            }
        }
    }
}

/** Builds and runs a preview; see [PreviewBuilder] for the available knobs. */
public fun preview(block: PreviewBuilder.() -> Unit): PreviewResult<Preview> = PreviewBuilder().apply(block).build()

/** One-shot convenience for the common case: just XML, default theme. */
public fun previewXml(
    xml: String,
    resources: ResourceTable = ResourceTable.EMPTY,
    theme: Theme = Themes.Light,
    viewport: Viewport = Viewport.PHONE,
    density: Density = Density.MDPI,
): PreviewResult<Preview> {
    val interpreter = XmlLayoutInterpreter(
        resources = resources,
        theme = theme,
        options = InterpreterOptions(density = density),
    )
    return interpreter.interpret(xml).let { result ->
        when (result) {
            is PreviewResult.Success -> PreviewResult.Success(
                Preview(
                    root = result.value,
                    placed = LayoutEngine(density).layout(result.value, viewport),
                    viewport = viewport,
                    theme = theme,
                    diagnostics = result.diagnostics,
                ),
                result.diagnostics,
            )
            is PreviewResult.Failure -> result
        }
    }
}

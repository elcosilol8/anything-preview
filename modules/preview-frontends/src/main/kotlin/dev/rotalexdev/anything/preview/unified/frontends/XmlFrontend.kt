package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.render.withPromotedBounds
import dev.rotalexdev.anything.preview.unified.spi.CoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.PreviewFrontend
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.unified.spi.PreviewSession
import dev.rotalexdev.anything.preview.xml.Density
import dev.rotalexdev.anything.preview.xml.PreviewResult as XmlResult
import dev.rotalexdev.anything.preview.xml.ResourceTable
import dev.rotalexdev.anything.preview.xml.Theme
import dev.rotalexdev.anything.preview.xml.Themes
import dev.rotalexdev.anything.preview.xml.Viewport
import dev.rotalexdev.anything.preview.xml.XmlCoverage
import dev.rotalexdev.anything.preview.xml.preview

/** Stable id of the Android XML frontend in the unified registry. */
public val XmlFrontendId: FrontendId = FrontendId.Xml

/**
 * Android layout XML as a unified [PreviewFrontend]: sessions wrap the
 * existing `preview { }` interpreter and convert its tree — with the
 * layout engine's bounds — to the unified IR (see XmlConversion.kt).
 * The placed geometry is promoted into the typed `UiNode.bounds` field
 * (the structured `bounds` prop stays for compatibility); nodes the XML
 * layout engine never placed, such as children of a GONE container,
 * keep null bounds instead of invented ones.
 *
 * Per-request knobs: [PreviewRequest.viewport] sizes the layout (its
 * density/fontScale feed the layout math), [PreviewRequest.themeName]
 * selects a built-in theme (`Preview.Light` / `Preview.Dark`, also
 * `light` / `dark`), [PreviewRequest.sourceName] is stamped into spans,
 * and [PreviewRequest.inputs] may carry `resourcesXml` (a `res/values`
 * document as a string, merged over [resources]), `strings` (a map of
 * string resources) and `density` (a number overriding the viewport's).
 * The interpreter has no step budget, so `PreviewMeta.steps` is 0 and
 * [PreviewRequest.maxSteps] is not charged; XML previews are static, so
 * dispatch fails with `spi.unknown-action` instead of pretending a
 * click handler ran.
 */
public class XmlFrontend(
    private val resources: ResourceTable = ResourceTable.EMPTY,
    private val theme: Theme = Themes.Light,
    private val density: Density = Density.MDPI,
    private val layoutProvider: (String) -> String? = { null },
    private val reportUnknownAttributes: Boolean = true,
    private val strictUnknownTags: Boolean = false,
) : PreviewFrontend {
    override val id: FrontendId = XmlFrontendId
    override val displayName: String = "Android XML"
    override val fileExtensions: Set<String> = setOf("xml")

    override fun createSession(): PreviewSession = XmlSession()

    override fun coverage(): CoverageDescriptor = unifiedCoverage(
        frontendId = id,
        notes = "Android XML tags: ${XmlCoverage.supported.size} supported, " +
            "${XmlCoverage.degraded.size} degraded, ${XmlCoverage.unsupported.size} unsupported " +
            "of ${XmlCoverage.total} catalogued; L0 until oracle evidence is recorded",
    )

    private inner class XmlSession : PreviewSession {
        override val frontendId: FrontendId = id
        private var closed = false

        override fun evaluate(request: PreviewRequest): PreviewResult {
            check(!closed) { "this XML preview session is closed" }
            val diagnostics = mutableListOf<Diagnostic>()
            val resolvedTheme = resolveTheme(request.themeName, diagnostics)
            val densityInput = (request.inputs["density"] as? PropValue.Num)
                ?.value?.toFloat()?.takeIf { it.isFinite() && it > 0f }
            val result = preview {
                viewport(
                    Viewport(
                        request.viewport.widthDp.toFloat(),
                        request.viewport.heightDp.toFloat(),
                    ),
                )
                theme(resolvedTheme)
                density(
                    densityInput?.let { Density(it, request.viewport.fontScale) }
                        ?: Density(request.viewport.density, request.viewport.fontScale)
                            .takeIf { request.viewport.density != 1f || request.viewport.fontScale != 1f }
                        ?: this@XmlFrontend.density,
                )
                reportUnknownAttributes(reportUnknownAttributes)
                strictUnknownTags(strictUnknownTags)
                layoutProvider(layoutProvider)
                resources {
                    include(resources)
                    val strings = (
                        request.inputs["strings"]
                            as? PropValue.MapVal
                        )?.entries
                    strings?.forEach { (name, value) ->
                        val text = (value as? PropValue.Str)?.value
                        if (text != null) string(name, text)
                    }
                }
                val resourcesXml = (
                    request.inputs["resourcesXml"]
                        as? PropValue.Str
                    )?.value
                if (resourcesXml != null) {
                    when (val merged = valuesXml(resourcesXml)) {
                        is XmlResult.Success ->
                            diagnostics += merged.diagnostics.map { it.toUnified(id) }
                        is XmlResult.Failure ->
                            diagnostics += merged.diagnostics.map { it.toUnified(id) }
                    }
                }
                xml(request.source)
            }
            return when (result) {
                is XmlResult.Success -> unifiedSuccess(
                    root = result.value.toUnifiedNode(request.sourceName).withPromotedBounds(),
                    diagnostics = diagnostics + result.diagnostics.map { it.toUnified(id) },
                    frontendId = id,
                    steps = 0,
                    actionIds = emptyList(),
                )
                is XmlResult.Failure -> unifiedFailure(
                    diagnostics + result.diagnostics.map { it.toUnified(id) },
                )
            }
        }

        override fun dispatch(actionId: String): PreviewResult {
            check(!closed) { "this XML preview session is closed" }
            return unifiedFailure(
                listOf(
                    unifiedDiagnostic(
                        Severity.ERROR,
                        "spi.unknown-action",
                        "Android XML previews are static: no handler is registered for '$actionId'",
                        span = null,
                        frontendId = id,
                    ),
                ),
            )
        }

        override fun close() {
            closed = true
        }

        private fun resolveTheme(themeName: String?, diagnostics: MutableList<Diagnostic>): Theme {
            if (themeName == null) return theme
            Themes.byStyleName(themeName)?.let { return it }
            return when (themeName.lowercase()) {
                "light" -> Themes.Light
                "dark" -> Themes.Dark
                theme.name.lowercase() -> theme
                else -> {
                    diagnostics += unifiedDiagnostic(
                        Severity.WARNING,
                        "xml.unknown-theme",
                        "unknown theme '$themeName', using '${theme.name}'",
                        span = null,
                        frontendId = id,
                    )
                    theme
                }
            }
        }
    }
}

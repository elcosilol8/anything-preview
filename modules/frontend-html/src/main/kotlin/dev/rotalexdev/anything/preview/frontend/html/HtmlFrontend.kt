package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PreviewMeta
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.render.withLayoutBounds
import dev.rotalexdev.anything.preview.unified.spi.CoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.PreviewFrontend
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.unified.spi.PreviewSession
import dev.rotalexdev.anything.preview.unified.spi.SimpleCoverageDescriptor

/**
 * HTML/CSS as a unified [PreviewFrontend], written directly against the
 * IR/SPI with its own bounded parsers: no external parser, no script
 * execution, no fetching, deterministic step budget from
 * [PreviewRequest.maxSteps].
 *
 * What it does:
 * - Documents and fragments: structure/layout/text/form/media elements map
 *   to shared IR kinds (`input` by `type`); unknown and custom elements
 *   become `html.<tag>` nodes with a warning, children kept. Malformed
 *   markup recovers with warnings like a browser; only the hard bounds
 *   (source size, nesting depth, step budget) fail the evaluation.
 * - CSS from `<style>` elements and inline `style`: type/class/id/attribute
 *   selectors, descendant/child combinators, specificity + `!important`
 *   cascade, custom properties with `var()`, inherited text properties.
 *   `display:flex|grid`, `overflow`, box model, background, border, size
 *   and text declarations land in `Style`/typed props; uninterpreted
 *   declarations stay raw in the node's `css` prop. `::before`/`::after`
 *   generated content and CSS counters evaluate in document order into
 *   generated text nodes. At-rules, pseudo-classes, other pseudo-elements
 *   and sibling combinators are declared with warnings, not half-applied.
 * - `{{path}}` interpolation and `data-bind="path"` resolve from
 *   [PreviewRequest.inputs] (dotted paths walk nested maps) and are
 *   declared in the node's `bindings` prop; unresolved stays literal.
 * - `on*` handler attributes become dispatchable actions
 *   (`click:save@saveButton`) with the raw code declared in
 *   `eventHandlers`; controls without a handler get the implicit browser
 *   action (`click@key`, form `submit@key`). Dispatching never executes
 *   code: it marks session state — per-handler counts, `clicked`/
 *   `lastEvent`, toggle/radio-group checked state, `details` open state,
 *   form `submitted` — then re-evaluates.
 *
 * Layout: the converted tree runs through the shared bounds pass for
 * the request viewport, so nodes carry laid-out geometry (block flow
 * stacks, flex rows/columns and grid place by the same strategies the
 * other frontends use; a container holding inline-level content gets
 * the shared `inline-flow` strategy, so spans/links/text runs pack
 * into line boxes with their own bounds, wrap at the container width,
 * and block children in mixed content take their own row). Plain
 * formatting-only inline children still flatten into one text prop.
 *
 * Honest limits: no JavaScript, no external stylesheet/image/embedded-
 * content loading, no SVG drawing, `calc()` and animations/transforms
 * stay raw, and coverage is UNPROVEN: the element denominator is the
 * WHATWG element vocabulary in [HtmlDenominator], the CSS denominator
 * is the grouped property surface in [CssDenominator] (supported /
 * partial / unsupported, probe-verified in tests), and no oracle
 * evidence exists yet.
 */
public class HtmlFrontend : PreviewFrontend {
    override val id: FrontendId = FrontendId(HTML_FRONTEND_ID)
    override val displayName: String = "HTML/CSS"
    override val fileExtensions: Set<String> = setOf("html", "htm")

    override fun createSession(): PreviewSession = HtmlSession()

    override fun coverage(): CoverageDescriptor = SimpleCoverageDescriptor(
        frontendId = id,
        level = CoverageLevel.UNPROVEN,
        notes = "bounded HTML/CSS subset (elements/forms to shared kinds, <style>+inline " +
            "cascade with specificity/!important/var(), bindings declared, events " +
            "dispatchable as state marks, laid-out bounds for the viewport); no script " +
            "execution, no fetching, no SVG/calc/animation; element denominator " +
            "${HtmlDenominator.mappedCount}/${HtmlDenominator.elements.size} WHATWG elements " +
            "mapped to shared kinds (rest degrade declared), CSS denominator " +
            "${CssDenominator.supportedCount} supported / ${CssDenominator.partialCount} partial / " +
            "${CssDenominator.unsupportedCount} unsupported of ${CssDenominator.properties.size} " +
            "properties (probe-verified), UNPROVEN until oracle evidence",
    )

    private inner class HtmlSession : PreviewSession {
        override val frontendId: FrontendId = id
        private var closed: Boolean = false
        private val state: HtmlSessionState = HtmlSessionState()
        private var lastRequest: PreviewRequest? = null
        private var lastConversion: HtmlConversion? = null

        override fun evaluate(request: PreviewRequest): PreviewResult {
            check(!closed) { "this HTML preview session is closed" }
            val budget = StepBudget(request.maxSteps)
            val sink = DiagnosticSink()
            return try {
                val roots = HtmlParser(request.source, request.sourceName, budget, sink).parseDocument()
                val converter = HtmlConverter(request.inputs, state, budget, sink, request.viewport)
                val conversion = converter.convert(roots)
                lastRequest = request
                lastConversion = conversion
                PreviewResult.Success(
                    root = conversion.root.withLayoutBounds(request.viewport),
                    diagnostics = sink.diagnostics.toList(),
                    meta = PreviewMeta(
                        frontendId = id.value,
                        steps = budget.steps,
                        actionIds = conversion.root.actionIds(),
                    ),
                )
            } catch (failure: HtmlSourceException) {
                PreviewResult.Failure(listOf(failure.diagnostic) + sink.diagnostics)
            }
        }

        override fun dispatch(actionId: String): PreviewResult {
            check(!closed) { "this HTML preview session is closed" }
            val request = lastRequest
            val conversion = lastConversion
            val action = conversion?.actions?.firstOrNull { it.actionId == actionId }
            if (request == null || conversion == null || action == null) {
                return PreviewResult.Failure(
                    listOf(
                        Diagnostic.error(
                            code = "spi.unknown-action",
                            message = "no dispatchable HTML action '$actionId' " +
                                "in the last evaluated tree",
                            frontendId = id.value,
                        ),
                    ),
                )
            }
            state.eventCounts[action.countKey] = (state.eventCounts[action.countKey] ?: 0) + 1
            state.lastEvent = action.event
            state.lastHandler = action.countKey
            applyToggle(action, conversion)
            action.toggleOpenKey?.let { key ->
                state.openOverrides[key] = !(state.openOverrides[key] ?: action.toggleOpenInitial)
            }
            if (action.formSubmit) state.submittedForms += action.nodeKey
            return evaluate(request)
        }

        /** Dispatching a toggle flips it; a radio selects and clears its group. */
        private fun applyToggle(action: HtmlActionInfo, conversion: HtmlConversion) {
            if (action.event != "click") return
            when (action.kind) {
                NodeKinds.Radio -> {
                    val group = action.radioGroup ?: action.nodeKey
                    for (member in conversion.radioGroups[group].orEmpty()) {
                        state.checkedOverrides[member] = member == action.nodeKey
                    }
                    state.checkedOverrides[action.nodeKey] = true
                }
                NodeKinds.Checkbox, NodeKinds.Switch -> flipChecked(action)
                else -> if (action.toggleChecked) flipChecked(action)
            }
        }

        private fun flipChecked(action: HtmlActionInfo) {
            val current = state.checkedOverrides[action.nodeKey] ?: action.checked ?: false
            state.checkedOverrides[action.nodeKey] = !current
        }

        override fun close() {
            closed = true
            lastRequest = null
            lastConversion = null
        }
    }
}

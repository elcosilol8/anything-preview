package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.PreviewMeta
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.spi.CoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.PreviewFrontend
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.unified.spi.PreviewSession
import dev.rotalexdev.anything.preview.unified.spi.SimpleCoverageDescriptor

/**
 * XAML (WPF/UWP/MAUI dialect) as a unified [PreviewFrontend], written
 * directly against the IR/SPI with its own bounded XML parser: no external
 * parser, no DTD, deterministic step budget from
 * [PreviewRequest.maxSteps].
 *
 * What it does:
 * - Layout and controls (`StackPanel`, `Grid`, `Border`, `Button`,
 *   `TextBlock`, `TextBox`, `CheckBox`, `RadioButton`, `Slider`, `Image`,
 *   `ScrollViewer`, `ListView`, …) map to shared IR kinds; unknown elements
 *   become `xaml.<name>` nodes with a warning, children kept.
 * - `Width`/`Height`/`Margin`/`Padding`/`Background`/`Opacity`/
 *   `CornerRadius`/`BorderBrush`+`BorderThickness` land in `Style`;
 *   `Text`/`Content`, `Foreground`, `FontSize`, alignments, `Orientation`,
 *   grid/canvas attached properties and every other attribute land in typed
 *   props. Unreadable values warn (`xaml.invalid-value`) and stay raw.
 * - `{Binding Path, Mode=…}` is declared in the node's `bindings` prop and
 *   resolved from [PreviewRequest.inputs] when the path is present there
 *   (dotted paths walk nested maps); unresolved text shows the expression.
 *   `{StaticResource Key}` becomes a `xaml-resource` ref prop.
 * - Event attributes (`Click`, `Checked`, `TextChanged`, …) and `Command`
 *   become dispatchable actions (`click:OnSave@SaveButton`). There is no
 *   code-behind to run: dispatching marks session state — per-handler
 *   counts, `clicked`/`lastEvent` on the node, `eventCounts` on the root,
 *   and the checked state of toggles flips — then re-evaluates.
 *
 * Honest limits: no layout pass (bounds stay null, the renderer lays out),
 * no resource/style/template resolution (declared, not expanded), no
 * code-behind execution, gradients and transforms stay raw props, and
 * coverage is UNPROVEN until oracle evidence exists.
 */
public class XamlFrontend : PreviewFrontend {
    override val id: FrontendId = FrontendId(XAML_FRONTEND_ID)
    override val displayName: String = "XAML"
    override val fileExtensions: Set<String> = setOf("xaml")

    override fun createSession(): PreviewSession = XamlSession()

    override fun coverage(): CoverageDescriptor = SimpleCoverageDescriptor(
        frontendId = id,
        level = CoverageLevel.UNPROVEN,
        notes = "bounded XAML subset (layout/controls/attributes/bindings declared, " +
            "events dispatchable as state marks); no layout bounds, no resource, " +
            "style or template resolution, no code-behind; UNPROVEN until oracle evidence",
    )

    private inner class XamlSession : PreviewSession {
        override val frontendId: FrontendId = id
        private var closed: Boolean = false
        private val state: XamlSessionState = XamlSessionState()
        private var lastRequest: PreviewRequest? = null
        private var lastActions: List<XamlActionInfo> = emptyList()

        override fun evaluate(request: PreviewRequest): PreviewResult {
            check(!closed) { "this XAML preview session is closed" }
            val budget = StepBudget(request.maxSteps)
            return try {
                val element = XamlXmlParser(request.source, request.sourceName, budget)
                    .parseDocument()
                val converter = XamlConverter(request.inputs, state, budget)
                val conversion = converter.convert(element)
                lastRequest = request
                lastActions = conversion.actions
                PreviewResult.Success(
                    root = conversion.root,
                    diagnostics = converter.diagnostics.toList(),
                    meta = PreviewMeta(
                        frontendId = id.value,
                        steps = budget.steps,
                        actionIds = conversion.root.actionIds(),
                    ),
                )
            } catch (failure: XamlSourceException) {
                PreviewResult.Failure(listOf(failure.diagnostic))
            }
        }

        override fun dispatch(actionId: String): PreviewResult {
            check(!closed) { "this XAML preview session is closed" }
            val request = lastRequest
            val action = lastActions.firstOrNull { it.actionId == actionId }
            if (request == null || action == null) {
                return PreviewResult.Failure(
                    listOf(
                        Diagnostic.error(
                            code = "spi.unknown-action",
                            message = "no dispatchable XAML action '$actionId' " +
                                "in the last evaluated tree",
                            frontendId = id.value,
                        ),
                    ),
                )
            }
            state.eventCounts[action.handler] = (state.eventCounts[action.handler] ?: 0) + 1
            state.lastEvent = action.event
            state.lastHandler = action.handler
            applyToggle(action)
            return evaluate(request)
        }

        /** Dispatching a toggle flips its checked state in the session. */
        private fun applyToggle(action: XamlActionInfo) {
            if (action.kind !in TOGGLE_KINDS) return
            if (action.event !in setOf("Click", "Checked", "Unchecked", "Toggled")) return
            val current = state.checkedOverrides[action.nodeKey] ?: action.checked ?: false
            // A radio button selects; it does not toggle back off.
            val next = if (action.kind.id == "radio") true else !current
            state.checkedOverrides[action.nodeKey] = next
        }

        override fun close() {
            closed = true
            lastRequest = null
            lastActions = emptyList()
        }
    }
}

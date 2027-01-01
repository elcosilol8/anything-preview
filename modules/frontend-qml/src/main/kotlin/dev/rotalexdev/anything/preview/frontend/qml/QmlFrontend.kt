package dev.rotalexdev.anything.preview.frontend.qml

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
 * QML (Qt Quick) as a unified [PreviewFrontend], written directly against
 * the IR/SPI with its own bounded parser: no external parser, no JavaScript
 * engine, deterministic step budget from [PreviewRequest.maxSteps].
 *
 * What it does:
 * - The bounded subset (`Item`, `Rectangle`, `Text`, `Button`, `Row`,
 *   `Column`, `RowLayout`, `ColumnLayout`, `GridLayout`) maps to shared
 *   IR kinds; unknown types become `qml.<name>` nodes with a warning,
 *   children and handlers kept. Unknown properties degrade the same way.
 * - `width`/`height`/`x`/`y`, `color`, `text`, `visible`, `opacity`,
 *   `radius`, padding, `font.*` and `border.*` land in `Style`/typed
 *   props. Layout speaks the renderer's shared vocabulary: spacing
 *   becomes `gap` (`columnGap`/`rowGap`), GridLayout `columns`/`rows`
 *   stay numeric, `Layout.alignment` (including `Qt.Align* | Qt.Align*`
 *   combinations) becomes `alignSelf`, `Layout.minimumWidth` and
 *   friends become `minWidth`/`maxWidth`/`minHeight`/`maxHeight`, and
 *   anchors normalize into one `anchors` MapVal (fill/centerIn targets,
 *   `<target>.<line>` edges/centers, effective per-edge margins) for the
 *   renderer to resolve. Unreadable values warn (`qml.invalid-value`)
 *   and stay raw.
 * - Literal values and `qsTr("...")` are typed; a plain identifier resolves
 *   from [PreviewRequest.inputs] when present there. Every other binding
 *   is declared raw (`qml.binding-not-evaluated`), never evaluated.
 * - Signal handlers (`onClicked`, …) become dispatchable actions
 *   (`clicked:onClicked@saveButton`). The handler body is never executed:
 *   dispatching marks session state — per-action counts, `clickCount` on
 *   the node, `eventCounts` on the root, and a checkable/checked node's
 *   checked state flips — then re-evaluates.
 *
 * Honest limits: scripts/JS are never executed (declared in the tree as
 * `scriptsExecuted: false`), bindings are not evaluated beyond literals
 * and host inputs, there is no anchor solving or layout pass (bounds stay
 * null, the renderer lays out), no component/state/transition/model
 * resolution, and coverage is UNPROVEN — no denominator is claimed until
 * oracle evidence exists.
 */
public class QmlFrontend : PreviewFrontend {
    override val id: FrontendId = FrontendId(QML_FRONTEND_ID)
    override val displayName: String = "QML"
    override val fileExtensions: Set<String> = setOf("qml")

    override fun createSession(): PreviewSession = QmlSession()

    override fun coverage(): CoverageDescriptor = SimpleCoverageDescriptor(
        frontendId = id,
        level = CoverageLevel.UNPROVEN,
        notes = "bounded QML subset (Item/Rectangle/Text/Button/Row/Column/" +
            "RowLayout/ColumnLayout/GridLayout, anchors normalized, handlers dispatchable " +
            "as state marks); scripts/JS never executed, bindings not " +
            "evaluated beyond literals and host inputs, no anchor solving " +
            "or layout bounds; UNPROVEN, no denominator claimed until " +
            "oracle evidence exists",
    )

    private inner class QmlSession : PreviewSession {
        override val frontendId: FrontendId = id
        private var closed: Boolean = false
        private val state: QmlSessionState = QmlSessionState()
        private var lastRequest: PreviewRequest? = null
        private var lastActions: List<QmlActionInfo> = emptyList()

        override fun evaluate(request: PreviewRequest): PreviewResult {
            check(!closed) { "this QML preview session is closed" }
            val budget = StepBudget(request.maxSteps)
            return try {
                val document = QmlParser(request.source, request.sourceName, budget)
                    .parseDocument()
                val converter = QmlConverter(request.inputs, state, budget)
                val conversion = converter.convert(document)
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
            } catch (failure: QmlSourceException) {
                PreviewResult.Failure(listOf(failure.diagnostic))
            }
        }

        override fun dispatch(actionId: String): PreviewResult {
            check(!closed) { "this QML preview session is closed" }
            val request = lastRequest
            val action = lastActions.firstOrNull { it.actionId == actionId }
            if (request == null || action == null) {
                return PreviewResult.Failure(
                    listOf(
                        Diagnostic.error(
                            code = "spi.unknown-action",
                            message = "no dispatchable QML action '$actionId' " +
                                "in the last evaluated tree",
                            frontendId = id.value,
                        ),
                    ),
                )
            }
            state.eventCounts[action.actionId] = (state.eventCounts[action.actionId] ?: 0) + 1
            state.lastEvent = action.signal
            state.lastAction = action.actionId
            applyToggle(action)
            return evaluate(request)
        }

        /** Dispatching a click on a checkable/checked node flips its checked state. */
        private fun applyToggle(action: QmlActionInfo) {
            if (action.signal != "clicked" || !action.toggleable) return
            val current = state.checkedOverrides[action.nodeKey] ?: action.checked ?: false
            state.checkedOverrides[action.nodeKey] = !current
        }

        override fun close() {
            closed = true
            lastRequest = null
            lastActions = emptyList()
        }
    }
}

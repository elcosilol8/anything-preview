package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.compose.ComposeCoverage
import dev.rotalexdev.anything.preview.compose.ComposePreviewSession
import dev.rotalexdev.anything.preview.compose.PreviewConfig
import dev.rotalexdev.anything.preview.compose.PreviewHooks
import dev.rotalexdev.anything.preview.compose.PreviewResult as ComposeResult
import dev.rotalexdev.anything.preview.compose.SourceSpan as ComposeSpan
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.render.BoundsLayout
import dev.rotalexdev.anything.preview.unified.spi.CoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.PreviewFrontend
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.unified.spi.PreviewSession

/** Stable id of the Jetpack Compose frontend in the unified registry. */
public val ComposeFrontendId: FrontendId = FrontendId.Compose

/**
 * Jetpack Compose source as a unified [PreviewFrontend]: sessions wrap
 * the existing stateful [ComposePreviewSession], so `remember` state and
 * click handlers survive across [PreviewSession.dispatch] exactly as
 * they do in the Compose interpreter (a miniature recomposition), and
 * every tree is converted to the unified IR (see ComposeConversion.kt).
 *
 * Per-request knobs: the step budget is the smaller of the frontend
 * [config] budget and [PreviewRequest.maxSteps], and
 * [PreviewRequest.inputs] are passed through as entry-function
 * parameter values. The Compose interpreter itself is viewport-free, so
 * [PreviewRequest.viewport] is applied afterwards by the deterministic
 * bounds pass ([BoundsLayout]): every returned tree carries
 * `UiNode.bounds` laid out for that viewport from the style/props the
 * conversion promoted (padding, size, fillMax*, weight, arrangement,
 * alignment, gap). Dispatch reuses the last evaluated viewport, so a
 * state change does not silently resize the preview. Theme name has no
 * meaning for the Compose interpreter yet and is ignored rather than
 * faked. Evaluation is deterministic: same source, config, inputs and
 * viewport, same tree, bounds, steps and action ids.
 */
public class ComposeFrontend(
    private val config: PreviewConfig = PreviewConfig(),
    private val hooks: PreviewHooks = PreviewHooks.NONE,
    private val boundsLayout: BoundsLayout = BoundsLayout(),
) : PreviewFrontend {
    override val id: FrontendId = ComposeFrontendId
    override val displayName: String = "Jetpack Compose"
    override val fileExtensions: Set<String> = setOf("kt", "kts")

    override fun createSession(): PreviewSession = ComposeSession()

    override fun coverage(): CoverageDescriptor = unifiedCoverage(
        frontendId = id,
        notes = "Compose catalogue: ${ComposeCoverage.components.size} components, " +
            "${ComposeCoverage.modifiers.size} modifiers, " +
            "${ComposeCoverage.language.size} language entries; " +
            "L0 until oracle evidence is recorded",
    )

    private inner class ComposeSession : PreviewSession {
        override val frontendId: FrontendId = id
        private var delegate: ComposePreviewSession? = null
        private var delegateConfig: PreviewConfig? = null
        private var lastViewport: Viewport = Viewport.DEFAULT
        private var closed = false

        override fun evaluate(request: PreviewRequest): PreviewResult {
            check(!closed) { "this Compose preview session is closed" }
            // Config (budget, inputs) is immutable in the Compose session,
            // so the delegate is recreated only when the request shape
            // changes; re-evaluating with the same shape keeps `remember`
            // state, which is what a hot-reload surface expects.
            val effective = config.copy(
                maxSteps = minOf(config.maxSteps, request.maxSteps),
                inputs = if (request.inputs.isEmpty()) {
                    config.inputs
                } else {
                    request.inputs.mapValues { it.value.toKotlinValue() }
                },
            )
            val session = delegate?.takeIf { delegateConfig == effective }
                ?: ComposePreviewSession(config = effective, hooks = hooks).also {
                    delegate = it
                    delegateConfig = effective
                }
            lastViewport = request.viewport
            return session.evaluate(request.source).toUnified(session, request.viewport)
        }

        override fun dispatch(actionId: String): PreviewResult {
            check(!closed) { "this Compose preview session is closed" }
            val session = delegate ?: return unifiedFailure(
                listOf(
                    unifiedDiagnostic(
                        Severity.ERROR,
                        "spi.unknown-action",
                        "dispatch('$actionId') before any evaluate() in this session",
                        span = null,
                        frontendId = id,
                    ),
                ),
            )
            return session.dispatchClick(actionId).toUnified(session, lastViewport)
        }

        override fun close() {
            closed = true
            delegate?.reset()
            delegate = null
            delegateConfig = null
        }

        private fun ComposeResult.toUnified(session: ComposePreviewSession, viewport: Viewport): PreviewResult =
            when (this) {
                is ComposeResult.Success -> unifiedSuccess(
                    root = boundsLayout.annotate(root.toUnifiedNode(), viewport),
                    diagnostics = diagnostics.map { message ->
                        unifiedDiagnostic(
                            Severity.WARNING,
                            "compose.diagnostic",
                            message,
                            span = null,
                            frontendId = id,
                        )
                    },
                    frontendId = id,
                    steps = stepsUsed,
                    // Tree action ids first (stable order), then any extra
                    // handler the session registered (selectable/toggleable
                    // chains the tree walk already covers, kept as a union
                    // so nothing dispatchable is hidden from the caller).
                    actionIds = (actionIds + session.actionIds()).distinct(),
                )
                is ComposeResult.Failure -> unifiedFailure(
                    listOf(
                        unifiedDiagnostic(
                            Severity.ERROR,
                            if (error.message.startsWith("no click handler")) {
                                "spi.unknown-action"
                            } else {
                                "compose." + error.kind.name.toCodeSegment()
                            },
                            error.message,
                            span = error.span.takeIf { it != ComposeSpan.NONE }?.let {
                                unifiedSpan(it.line, it.column, it.offset, it.offset)
                            },
                            frontendId = id,
                        ),
                    ) + diagnostics.map { message ->
                        unifiedDiagnostic(
                            Severity.WARNING,
                            "compose.diagnostic",
                            message,
                            span = null,
                            frontendId = id,
                        )
                    },
                )
            }
    }
}

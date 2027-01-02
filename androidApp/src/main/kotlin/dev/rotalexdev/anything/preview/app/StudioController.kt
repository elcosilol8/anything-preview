package dev.rotalexdev.anything.preview.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * State holder for the studio. Every available frontend keeps its
 * source, last run and outcome alive across tab switches; every run,
 * sample load and click lands in [logs]. The composables only render
 * this state, which keeps the adaptive layouts free of business logic.
 *
 * Two preview modes share that state: [PreviewMode.Legacy] renders the
 * Compose/XML legacy trees directly (principal mode, interactive),
 * [PreviewMode.Ir] evaluates the active frontend through the unified
 * registry and paints its DisplayList. Each mode tracks its own
 * last-run source, so switching modes re-evaluates only when the
 * source changed since that mode last ran. XAML has no legacy
 * renderer, so its effective mode is always IR.
 */
public class StudioController(private val studio: PreviewStudio = PreviewStudio()) {
    private var frontendState: StudioFrontend by mutableStateOf(StudioFrontend.Compose)

    public var frontend: StudioFrontend
        get() = frontendState
        set(value) {
            if (value == frontendState) return
            frontendState = value
            ensureIrOutcome()
        }

    private var previewModeState: PreviewMode by mutableStateOf(PreviewMode.Legacy)

    /** Requested mode; [effectivePreviewMode] is what actually renders. */
    public var previewMode: PreviewMode
        get() = previewModeState
        set(value) {
            if (value == previewModeState) return
            previewModeState = value
            ensureIrOutcome()
        }

    /** IR whenever the frontend has no legacy renderer (XAML), else [previewMode]. */
    public val effectivePreviewMode: PreviewMode
        get() = if (frontend.hasLegacyRenderer) previewModeState else PreviewMode.Ir

    public var section: StudioSection by mutableStateOf(StudioSection.Preview)
    public var logView: LogView by mutableStateOf(LogView.Entries)
    public var levelFilter: LogLevel? by mutableStateOf(null)
    public var logsOpen: Boolean by mutableStateOf(true)
    public val logs: MutableList<LogEntry> = mutableStateListOf()

    /**
     * App theme darkness, fed by the shell from settings. Changing it
     * re-renders the IR outcome (render theme) without touching the
     * legacy outcomes, which read the Compose theme directly.
     */
    public var darkTheme: Boolean = false
        set(value) {
            if (value == field) return
            field = value
            if (effectivePreviewMode == PreviewMode.Ir) runIr(logResult = false)
        }

    private var composeSource by mutableStateOf(Samples.compose.first().source)
    private var composeRunSource by mutableStateOf(composeSource)
    public var composeOutcome: ComposeOutcome by mutableStateOf(studio.evaluateCompose(composeSource))
        private set
    private var xmlSource by mutableStateOf(Samples.xml.first().source)
    private var xmlRunSource by mutableStateOf(xmlSource)
    public var xmlOutcome: XmlOutcome by mutableStateOf(studio.evaluateXml(xmlSource))
        private set
    private var xamlSource by mutableStateOf(Samples.xaml.first().source)
    private var htmlSource by mutableStateOf(Samples.html.first().source)
    private var qmlSource by mutableStateOf(Samples.qml.first().source)

    /** Last IR outcome per frontend; absent until that frontend runs in IR mode. */
    private val irOutcomes: MutableMap<StudioFrontend, IrOutcome> = mutableStateMapOf()
    private val irRunSources: MutableMap<StudioFrontend, String> = mutableStateMapOf()

    /** IR outcome of the active frontend, or null before its first IR run. */
    public val irOutcome: IrOutcome? get() = irOutcomes[frontend]

    public val samples: List<Sample>
        get() = when (frontend) {
            StudioFrontend.Compose -> Samples.compose
            StudioFrontend.Xml -> Samples.xml
            StudioFrontend.Xaml -> Samples.xaml
            StudioFrontend.Html -> Samples.html
            StudioFrontend.Qml -> Samples.qml
            else -> emptyList()
        }

    public val source: String
        get() = when (frontend) {
            StudioFrontend.Xml -> xmlSource
            StudioFrontend.Xaml -> xamlSource
            StudioFrontend.Html -> htmlSource
            StudioFrontend.Qml -> qmlSource
            else -> composeSource
        }

    /** True when the source changed since the effective mode last ran it. */
    public val dirty: Boolean
        get() = if (effectivePreviewMode == PreviewMode.Ir) {
            irRunSources[frontend] != source
        } else {
            when (frontend) {
                StudioFrontend.Compose -> composeSource != composeRunSource
                StudioFrontend.Xml -> xmlSource != xmlRunSource
                else -> false
            }
        }

    public val diagnostics: List<String>
        get() = if (effectivePreviewMode == PreviewMode.Ir) {
            irOutcome?.diagnostics ?: emptyList()
        } else {
            when (frontend) {
                StudioFrontend.Compose -> composeOutcome.diagnostics
                StudioFrontend.Xml -> xmlOutcome.diagnostics
                else -> emptyList()
            }
        }

    public val dump: String
        get() = if (effectivePreviewMode == PreviewMode.Ir) {
            irOutcome?.dump ?: ""
        } else {
            when (frontend) {
                StudioFrontend.Compose -> composeOutcome.dump
                StudioFrontend.Xml -> xmlOutcome.dump
                else -> ""
            }
        }

    public fun onSourceChange(value: String) {
        when (frontend) {
            StudioFrontend.Xml -> xmlSource = value
            StudioFrontend.Xaml -> xamlSource = value
            StudioFrontend.Html -> htmlSource = value
            StudioFrontend.Qml -> qmlSource = value
            else -> composeSource = value
        }
    }

    public fun onSample(sample: Sample) {
        log(LogLevel.Info, frontend, "Ejemplo «${sample.title}» cargado")
        when (frontend) {
            StudioFrontend.Xml -> xmlSource = sample.source
            StudioFrontend.Xaml -> xamlSource = sample.source
            StudioFrontend.Html -> htmlSource = sample.source
            StudioFrontend.Qml -> qmlSource = sample.source
            else -> composeSource = sample.source
        }
        runCurrent(reset = true)
    }

    public fun runCurrent(reset: Boolean) {
        if (effectivePreviewMode == PreviewMode.Ir) {
            runIr(logResult = true)
            return
        }
        when (frontend) {
            StudioFrontend.Compose -> runCompose(reset)
            StudioFrontend.Xml -> runXml()
            else -> Unit
        }
    }

    public fun dispatchClick(actionId: String) {
        composeOutcome = studio.dispatchClick(actionId)
        composeRunSource = composeSource
        // The IR snapshot is one-shot and cannot see this click's
        // remember state; drop it so the next IR switch re-evaluates
        // instead of painting a stale tree as current.
        irOutcomes.remove(StudioFrontend.Compose)
        irRunSources.remove(StudioFrontend.Compose)
        log(LogLevel.Info, StudioFrontend.Compose, "Click despachado: $actionId")
    }

    /**
     * Tap on the IR canvas: the topmost hittable region reports here
     * (`pointer-events: none` regions never do). No handler runs —
     * the IR snapshot has no dispatch — the hit lands in the log so
     * the consumption is observable.
     */
    public fun onIrNodeHit(region: InteractionRegion) {
        val id = region.nodeId?.let { "#$it" } ?: ""
        log(LogLevel.Info, frontend, "Hit IR: ${region.kindId}$id (cursor=${region.cursor})")
    }

    /** One animation frame of [outcome] at [timeMs]; see RenderAnimationClock.kt. */
    public fun renderIrAt(outcome: IrOutcome.Success, timeMs: Double): IrOutcome.Success =
        studio.renderIrAt(outcome, timeMs, darkTheme)

    /** Drag/`user-select: all` selection on the IR canvas, already copied. */
    public fun onIrTextSelected(text: String) {
        log(LogLevel.Info, frontend, "Texto seleccionado y copiado: «${text.take(60)}»")
    }

    /** Resize-handle drag released: re-render the IR with the node's new fixed size. */
    public fun resizeIrNode(region: InteractionRegion, widthDp: Double, heightDp: Double) {
        val outcome = irOutcome as? IrOutcome.Success ?: return
        irOutcomes[frontend] = studio.resizeIrNode(outcome, region, widthDp, heightDp, darkTheme)
        val id = region.nodeId?.let { "#$it" } ?: ""
        log(
            LogLevel.Info,
            frontend,
            "Resize IR: ${region.kindId}$id → ${widthDp.toInt()}x${heightDp.toInt()}dp",
        )
    }

    /** Evaluates the IR outcome when IR is effective and missing or stale. */
    private fun ensureIrOutcome() {
        if (effectivePreviewMode == PreviewMode.Ir && irRunSources[frontend] != source) {
            runIr(logResult = true)
        }
    }

    private fun runIr(logResult: Boolean) {
        val outcome = studio.evaluateIr(frontend, source, darkTheme)
        irOutcomes[frontend] = outcome
        irRunSources[frontend] = source
        if (!logResult) return
        when (outcome) {
            is IrOutcome.Success -> log(
                LogLevel.Success,
                frontend,
                "IR ${outcome.frontendId}: ${outcome.nodeCount} nodos, " +
                    "${outcome.commandCount} comandos DisplayList",
            )

            is IrOutcome.Failure -> log(
                LogLevel.Error,
                frontend,
                "IR ${outcome.frontendId}: sin árbol, revisá los diagnósticos",
            )
        }
        logDiagnostics(frontend, outcome.diagnostics)
    }

    private fun runCompose(reset: Boolean) {
        composeOutcome = if (reset) {
            studio.resetCompose(composeSource)
        } else {
            studio.evaluateCompose(composeSource)
        }
        composeRunSource = composeSource
        when (val outcome = composeOutcome) {
            is ComposeOutcome.Success ->
                log(LogLevel.Success, StudioFrontend.Compose, "${outcome.nodeCount} nodos, ${outcome.stepsUsed} pasos")

            is ComposeOutcome.Failure ->
                log(LogLevel.Error, StudioFrontend.Compose, outcome.message)
        }
        logDiagnostics(StudioFrontend.Compose, composeOutcome.diagnostics)
    }

    private fun runXml() {
        xmlOutcome = studio.evaluateXml(xmlSource)
        xmlRunSource = xmlSource
        when (val outcome = xmlOutcome) {
            is XmlOutcome.Success ->
                log(LogLevel.Success, StudioFrontend.Xml, "${outcome.nodeCount} nodos, viewport 360x640")

            is XmlOutcome.Failure ->
                log(LogLevel.Error, StudioFrontend.Xml, "El layout no se pudo interpretar")
        }
        logDiagnostics(StudioFrontend.Xml, xmlOutcome.diagnostics)
    }

    private fun logDiagnostics(target: StudioFrontend, diagnostics: List<String>) {
        diagnostics.take(5).forEach { log(LogLevel.Warning, target, it) }
    }

    private fun log(level: LogLevel, target: StudioFrontend, message: String) {
        logs.add(LogEntry(sequence = logs.size + 1, level = level, frontend = target, message = message))
    }
}

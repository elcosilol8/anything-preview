package dev.rotalexdev.anything.preview.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * State holder for the studio. Both frontends keep their source, last
 * run and outcome alive across tab switches; every run, sample load and
 * click lands in [logs]. The composables only render this state, which
 * keeps the adaptive layouts free of business logic.
 */
public class StudioController(private val studio: PreviewStudio = PreviewStudio()) {
    public var frontend: StudioFrontend by mutableStateOf(StudioFrontend.Compose)
    public var section: StudioSection by mutableStateOf(StudioSection.Preview)
    public var logView: LogView by mutableStateOf(LogView.Entries)
    public var levelFilter: LogLevel? by mutableStateOf(null)
    public var logsOpen: Boolean by mutableStateOf(true)
    public val logs: MutableList<LogEntry> = mutableStateListOf()

    private var composeSource by mutableStateOf(Samples.compose.first().source)
    private var composeRunSource by mutableStateOf(composeSource)
    public var composeOutcome: ComposeOutcome by mutableStateOf(studio.evaluateCompose(composeSource))
        private set
    private var xmlSource by mutableStateOf(Samples.xml.first().source)
    private var xmlRunSource by mutableStateOf(xmlSource)
    public var xmlOutcome: XmlOutcome by mutableStateOf(studio.evaluateXml(xmlSource))
        private set

    public val samples: List<Sample>
        get() = if (frontend == StudioFrontend.Xml) Samples.xml else Samples.compose

    public val source: String
        get() = if (frontend == StudioFrontend.Xml) xmlSource else composeSource

    public val dirty: Boolean
        get() = when (frontend) {
            StudioFrontend.Compose -> composeSource != composeRunSource
            StudioFrontend.Xml -> xmlSource != xmlRunSource
            else -> false
        }

    public val ok: Boolean
        get() = when (frontend) {
            StudioFrontend.Compose -> composeOutcome is ComposeOutcome.Success
            StudioFrontend.Xml -> xmlOutcome is XmlOutcome.Success
            else -> false
        }

    public val diagnostics: List<String>
        get() = when (frontend) {
            StudioFrontend.Compose -> composeOutcome.diagnostics
            StudioFrontend.Xml -> xmlOutcome.diagnostics
            else -> emptyList()
        }

    public val dump: String
        get() = when (frontend) {
            StudioFrontend.Compose -> composeOutcome.dump
            StudioFrontend.Xml -> xmlOutcome.dump
            else -> ""
        }

    public val stats: String
        get() = when (frontend) {
            StudioFrontend.Compose -> composeStats()
            StudioFrontend.Xml -> xmlStats()
            else -> ""
        }

    public fun onSourceChange(value: String) {
        if (frontend == StudioFrontend.Xml) xmlSource = value else composeSource = value
    }

    public fun onSample(sample: Sample) {
        log(LogLevel.Info, frontend, "Ejemplo «${sample.title}» cargado")
        if (frontend == StudioFrontend.Xml) {
            xmlSource = sample.source
            runXml()
        } else {
            composeSource = sample.source
            runCompose(reset = true)
        }
    }

    public fun runCurrent(reset: Boolean) {
        when (frontend) {
            StudioFrontend.Compose -> runCompose(reset)
            StudioFrontend.Xml -> runXml()
            else -> Unit
        }
    }

    public fun dispatchClick(actionId: String) {
        composeOutcome = studio.dispatchClick(actionId)
        composeRunSource = composeSource
        log(LogLevel.Info, StudioFrontend.Compose, "Click despachado: $actionId")
    }

    private fun composeStats(): String = when (val outcome = composeOutcome) {
        is ComposeOutcome.Success ->
            "${outcome.nodeCount} nodos · ${outcome.stepsUsed} pasos · acciones ${outcome.actionIds}"

        is ComposeOutcome.Failure -> "Error: ${outcome.message}"
    }

    private fun xmlStats(): String = when (val outcome = xmlOutcome) {
        is XmlOutcome.Success -> "${outcome.nodeCount} nodos · viewport 360x640"
        is XmlOutcome.Failure -> "Sin árbol: revisá los diagnósticos"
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

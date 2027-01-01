package dev.rotalexdev.anything.preview.app

/**
 * Frontends the studio can preview. Future frontends register here first.
 *
 * [frontendId] is the unified-IR registry id (`FrontendId` value) the IR
 * preview mode evaluates through; null while the frontend has no IR
 * adapter yet. [hasLegacyRenderer] marks the frontends with a direct
 * Compose renderer of their legacy tree: Compose and XML keep it as the
 * principal preview, XAML only exists as IR, so its preview is always
 * the DisplayList mode.
 */
public enum class StudioFrontend(
    public val title: String,
    public val fileName: String,
    public val available: Boolean,
    public val note: String,
    public val frontendId: String?,
    public val hasLegacyRenderer: Boolean,
) {
    Compose("Compose", "Main.kt", true, "Kotlin · Material 3", "compose", true),
    Xml("XML", "layout.xml", true, "Android layout", "xml", true),
    Xaml("XAML", "MainWindow.xaml", true, "XAML · IR único", "xaml", false),
    SwiftUi("SwiftUI", "ContentView.swift", false, "Pronto", null, false),
    Html("HTML/CSS", "index.html", true, "HTML/CSS · IR único", "html", false),
    Qml("QML", "main.qml", true, "QML · IR único", "qml", false),
    Flutter("Flutter", "main.dart", false, "Pronto", null, false),
}

/**
 * How the Preview pane renders the active frontend. [Legacy] is the
 * principal mode (the direct Compose renderers, interactive for
 * Compose); [Ir] evaluates the same source through the unified
 * `FrontendRegistry` and paints the resulting `DisplayList` on a
 * Canvas, which is also the only mode for frontends without a legacy
 * renderer (XAML).
 */
public enum class PreviewMode(public val title: String) {
    Legacy("Legacy"),
    Ir("IR"),
}

/** The three work sections Jessica asked to keep in one screen. */
public enum class StudioSection(public val title: String) {
    Preview("Preview"),
    Code("Código"),
    Logs("Logs"),
}

/** Adaptive layout buckets shared by Android and desktop. */
public enum class StudioLayoutMode {
    Compact,
    Medium,
    Expanded,
    ;

    public companion object {
        /** Breakpoints in dp: phone, tablet/foldable, desktop window. */
        public fun forWidthDp(widthDp: Int): StudioLayoutMode = when {
            widthDp < 600 -> Compact
            widthDp < 1024 -> Medium
            else -> Expanded
        }
    }
}

public enum class LogLevel(public val title: String) {
    Info("Info"),
    Success("OK"),
    Warning("Aviso"),
    Error("Error"),
}

/** One line in the studio log. Sequence keeps ordering deterministic. */
public data class LogEntry(
    public val sequence: Int,
    public val level: LogLevel,
    public val frontend: StudioFrontend,
    public val message: String,
)

/** What the logs pane is showing. */
public enum class LogView(public val title: String) {
    Entries("Registro"),
    Diagnostics("Diagnósticos"),
    Dump("Dump"),
}

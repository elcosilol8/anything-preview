package dev.rotalexdev.anything.preview.app

/** Frontends the studio can preview. Future frontends register here first. */
public enum class StudioFrontend(
    public val title: String,
    public val fileName: String,
    public val available: Boolean,
    public val note: String,
) {
    Compose("Compose", "Main.kt", true, "Kotlin · Material 3"),
    Xml("XML", "layout.xml", true, "Android layout"),
    SwiftUi("SwiftUI", "ContentView.swift", false, "Pronto"),
    Html("HTML/CSS", "index.html", false, "Pronto"),
    Flutter("Flutter", "main.dart", false, "Pronto"),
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

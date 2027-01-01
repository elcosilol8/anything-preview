package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.spi.FrontendId

/*
 * Versioned corpus: the cases that exercise the denominator.
 *
 * Format `anything-corpus 1` is line-oriented text so cases diff cleanly in
 * review and a case can be pasted into a bug report as-is:
 *
 * ```
 * anything-corpus 1
 * corpus: builtin version=1
 *
 * case: xml-login-form
 * frontend: xml
 * entries: tag:LinearLayout, tag:TextView, attr:visibility
 * weight: 2.0
 * width: 360
 * height: 640
 * source: |
 *   <LinearLayout ...>
 * end
 * ```
 *
 * Loader rules — degrade, never break: unknown fields, unknown frontends,
 * malformed numbers and unterminated cases become [CorpusDiagnostic]s and
 * the affected case is skipped or repaired with defaults; every other case
 * still loads. A corpus that fails to load entirely would stop the
 * measurement, which is worse than a corpus with one bad case reported.
 * Entry ids are not validated against a catalog here: unknown entries are
 * a scoring diagnostic (see WeightedScoring), so a corpus written against
 * a newer catalog still loads against an older one.
 */

/** One corpus case: source plus the denominator entries it exercises. */
public data class CorpusCase(
    public val id: String,
    public val frontendId: FrontendId,
    public val source: String,
    /** Denominator entry ids this case exercises, e.g. `tag:LinearLayout`. */
    public val entryIds: List<String>,
    /** Relative importance of the case (frequency/importance prior). */
    public val weight: Double = 1.0,
    public val widthDp: Int = 360,
    public val heightDp: Int = 640,
    public val density: Double = 1.0,
    public val themeName: String = "light",
    public val note: String = "",
) {
    init {
        require(id.isNotBlank()) { "corpus case id must not be blank" }
        require(weight.isFinite() && weight > 0.0) { "corpus case weight must be finite and > 0" }
        require(widthDp > 0 && heightDp > 0) { "corpus case size must be positive" }
    }

    /** This case as an oracle render request (dp converted at [density]). */
    public fun toOracleRequest(): OracleRenderRequest = OracleRenderRequest(
        caseId = id,
        frontendId = frontendId,
        source = source,
        widthPx = (widthDp * density).toInt().coerceAtLeast(1),
        heightPx = (heightDp * density).toInt().coerceAtLeast(1),
        density = density,
        themeName = themeName,
        entryIds = entryIds,
    )
}

/** A versioned set of cases. [version] is part of every score it produces. */
public data class Corpus(public val name: String, public val version: String, public val cases: List<CorpusCase>) {
    init {
        require(name.isNotBlank()) { "corpus name must not be blank" }
        require(version.isNotBlank()) { "corpus version must not be blank" }
    }

    /** Cases with duplicate ids removed (first wins); see loader diagnostics. */
    public val uniqueCases: List<CorpusCase> = cases.distinctBy { it.id }

    public fun casesFor(frontendId: FrontendId): List<CorpusCase> = uniqueCases.filter { it.frontendId == frontendId }

    /** Entry id -> total case weight exercising it (frequency prior). */
    public fun entryFrequencies(frontendId: FrontendId? = null): Map<String, Double> {
        val frequencies = mutableMapOf<String, Double>()
        for (case in uniqueCases) {
            if (frontendId != null && case.frontendId != frontendId) continue
            for (entryId in case.entryIds.distinct()) {
                frequencies[entryId] = (frequencies[entryId] ?: 0.0) + case.weight
            }
        }
        return frequencies
    }
}

/** Non-fatal corpus problem. The load continues past it. */
public data class CorpusDiagnostic(public val line: Int, public val code: String, public val message: String)

/** Loader outcome: the corpus that survived plus everything that degraded. */
public data class CorpusLoadResult(public val corpus: Corpus?, public val diagnostics: List<CorpusDiagnostic>) {
    public val isUsable: Boolean get() = corpus != null
}

public object CorpusFormat {
    public const val HEADER: String = "anything-corpus 1"

    /**
     * Parse [text]. Never throws on malformed input: worst case the corpus
     * is null and [CorpusLoadResult.diagnostics] says why, line by line.
     */
    public fun parse(text: String): CorpusLoadResult {
        val diagnostics = mutableListOf<CorpusDiagnostic>()
        val lines = text.lines()
        var corpusName = "unnamed"
        var corpusVersion = "0"
        var sawHeader = false
        val cases = mutableListOf<CorpusCase>()
        var index = 0
        while (index < lines.size) {
            val line = lines[index].trim()
            val lineNumber = index + 1
            when {
                line.isEmpty() || line.startsWith("#") -> index++
                line == HEADER -> {
                    sawHeader = true
                    index++
                }
                line.startsWith("anything-corpus") -> {
                    diagnostics += CorpusDiagnostic(
                        lineNumber,
                        "corpus.unknown-version",
                        "unsupported corpus header '$line'; parsing as version 1 best-effort",
                    )
                    sawHeader = true
                    index++
                }
                line.startsWith("corpus:") -> {
                    val rest = line.removePrefix("corpus:").trim()
                    corpusName = rest.substringBefore(' ').ifBlank { "unnamed" }
                    corpusVersion = rest.substringAfter("version=", "0")
                        .substringBefore(' ').ifBlank { "0" }
                    index++
                }
                line.startsWith("case:") -> {
                    val parsed = parseCase(lines, index, diagnostics)
                    parsed.case?.let { cases += it }
                    index = parsed.nextIndex
                }
                else -> {
                    diagnostics += CorpusDiagnostic(
                        lineNumber,
                        "corpus.unknown-line",
                        "ignored unrecognized line: '${line.take(60)}'",
                    )
                    index++
                }
            }
        }
        if (!sawHeader) {
            diagnostics += CorpusDiagnostic(
                1,
                "corpus.missing-header",
                "missing '$HEADER' header; parsed best-effort",
            )
        }
        val duplicates = cases.groupBy { it.id }.filterValues { it.size > 1 }.keys
        for (duplicate in duplicates.sorted()) {
            diagnostics += CorpusDiagnostic(
                0,
                "corpus.duplicate-case",
                "duplicate case id '$duplicate'; first definition wins",
            )
        }
        if (cases.isEmpty()) {
            diagnostics += CorpusDiagnostic(0, "corpus.empty", "no usable cases: corpus not built")
            return CorpusLoadResult(corpus = null, diagnostics = diagnostics)
        }
        return CorpusLoadResult(
            corpus = Corpus(name = corpusName, version = corpusVersion, cases = cases),
            diagnostics = diagnostics,
        )
    }

    private class ParsedCase(val case: CorpusCase?, val nextIndex: Int)

    private fun parseCase(lines: List<String>, start: Int, diagnostics: MutableList<CorpusDiagnostic>): ParsedCase {
        val startLine = start + 1
        val id = lines[start].trim().removePrefix("case:").trim()
        var frontend: FrontendId? = null
        var entries: List<String> = emptyList()
        var weight = 1.0
        var width = 360
        var height = 640
        var density = 1.0
        var theme = "light"
        var note = ""
        var source: String? = null
        var index = start + 1
        var terminated = false
        while (index < lines.size) {
            val raw = lines[index]
            val line = raw.trim()
            val lineNumber = index + 1
            when {
                line == "end" -> {
                    terminated = true
                    index++
                    break
                }
                line.startsWith("case:") -> break // unterminated; outer loop re-reads
                line.startsWith("frontend:") -> {
                    val value = line.removePrefix("frontend:").trim()
                    frontend = if (FrontendId.isValid(value)) {
                        FrontendId(value)
                    } else {
                        diagnostics += CorpusDiagnostic(
                            lineNumber,
                            "corpus.bad-frontend",
                            "case '$id': invalid frontend id '$value'",
                        )
                        null
                    }
                    index++
                }
                line.startsWith("entries:") -> {
                    entries = line.removePrefix("entries:")
                        .split(',')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    index++
                }
                line.startsWith("weight:") -> {
                    weight = parsePositiveDouble(
                        line.removePrefix("weight:"),
                        lineNumber,
                        id,
                        "weight",
                        diagnostics,
                    ) ?: weight
                    index++
                }
                line.startsWith("width:") -> {
                    width = parsePositiveInt(
                        line.removePrefix("width:"),
                        lineNumber,
                        id,
                        "width",
                        diagnostics,
                    ) ?: width
                    index++
                }
                line.startsWith("height:") -> {
                    height = parsePositiveInt(
                        line.removePrefix("height:"),
                        lineNumber,
                        id,
                        "height",
                        diagnostics,
                    ) ?: height
                    index++
                }
                line.startsWith("density:") -> {
                    density = parsePositiveDouble(
                        line.removePrefix("density:"),
                        lineNumber,
                        id,
                        "density",
                        diagnostics,
                    ) ?: density
                    index++
                }
                line.startsWith("theme:") -> {
                    theme = line.removePrefix("theme:").trim().ifBlank { "light" }
                    index++
                }
                line.startsWith("note:") -> {
                    note = line.removePrefix("note:").trim()
                    index++
                }
                line == "source: |" || line == "source:|" -> {
                    val body = mutableListOf<String>()
                    index++
                    while (index < lines.size && lines[index].trim() != "end") {
                        body += lines[index].removePrefix("  ")
                        index++
                    }
                    source = body.joinToString("\n").trim()
                    // `end` itself is consumed by the outer when.
                }
                line.startsWith("source:") -> {
                    source = line.removePrefix("source:").trim()
                    index++
                }
                line.isEmpty() || line.startsWith("#") -> index++
                else -> {
                    diagnostics += CorpusDiagnostic(
                        lineNumber,
                        "corpus.unknown-field",
                        "case '$id': ignored unknown field '${line.substringBefore(':')}'",
                    )
                    index++
                }
            }
        }
        if (!terminated) {
            diagnostics += CorpusDiagnostic(
                startLine,
                "corpus.unterminated-case",
                "case '$id' has no 'end'; kept if otherwise usable",
            )
        }
        val problems = mutableListOf<String>()
        if (id.isBlank()) problems += "blank id"
        if (frontend == null) problems += "missing/invalid frontend"
        if (source.isNullOrBlank()) problems += "missing source"
        if (problems.isNotEmpty()) {
            diagnostics += CorpusDiagnostic(
                startLine,
                "corpus.skipped-case",
                "skipped case '${id.ifBlank { "<blank>" }}': ${problems.joinToString()}",
            )
            return ParsedCase(case = null, nextIndex = index)
        }
        if (entries.isEmpty()) {
            diagnostics += CorpusDiagnostic(
                startLine,
                "corpus.no-entries",
                "case '$id' declares no entries: it exercises nothing measurable",
            )
        }
        return ParsedCase(
            case = CorpusCase(
                id = id,
                frontendId = frontend!!,
                source = source!!,
                entryIds = entries,
                weight = weight,
                widthDp = width,
                heightDp = height,
                density = density,
                themeName = theme,
                note = note,
            ),
            nextIndex = index,
        )
    }

    private fun parsePositiveDouble(
        raw: String,
        line: Int,
        caseId: String,
        field: String,
        diagnostics: MutableList<CorpusDiagnostic>,
    ): Double? {
        val value = raw.trim().toDoubleOrNull()
        if (value == null || !value.isFinite() || value <= 0.0) {
            diagnostics += CorpusDiagnostic(
                line,
                "corpus.bad-number",
                "case '$caseId': $field '${raw.trim()}' is not a positive number; default kept",
            )
            return null
        }
        return value
    }

    private fun parsePositiveInt(
        raw: String,
        line: Int,
        caseId: String,
        field: String,
        diagnostics: MutableList<CorpusDiagnostic>,
    ): Int? {
        val value = raw.trim().toIntOrNull()
        if (value == null || value <= 0) {
            diagnostics += CorpusDiagnostic(
                line,
                "corpus.bad-number",
                "case '$caseId': $field '${raw.trim()}' is not a positive integer; default kept",
            )
            return null
        }
        return value
    }

    /** Serialize back to the text format; `parse(serialize(c))` round-trips. */
    public fun serialize(corpus: Corpus): String = buildString {
        appendLine(HEADER)
        appendLine("corpus: ${corpus.name} version=${corpus.version}")
        for (case in corpus.uniqueCases) {
            appendLine()
            appendLine("case: ${case.id}")
            appendLine("frontend: ${case.frontendId}")
            appendLine("entries: ${case.entryIds.joinToString(", ")}")
            appendLine("weight: ${case.weight}")
            appendLine("width: ${case.widthDp}")
            appendLine("height: ${case.heightDp}")
            appendLine("density: ${case.density}")
            appendLine("theme: ${case.themeName}")
            if (case.note.isNotBlank()) appendLine("note: ${case.note}")
            appendLine("source: |")
            for (sourceLine in case.source.lines()) appendLine("  $sourceLine")
            appendLine("end")
        }
    }
}

/**
 * Small built-in corpus so the pipeline runs end-to-end before a real,
 * licensed app-layout corpus lands. Cases are patterns written for this
 * repo (login, list item, settings, card), declared as such: replacing or
 * extending them changes the weights, which is why the corpus is versioned.
 */
public object BuiltinCorpus {
    public const val VERSION: String = "builtin-1"

    public fun corpus(): Corpus {
        val parsed = CorpusFormat.parse(TEXT)
        return checkNotNull(parsed.corpus) {
            "builtin corpus must parse: ${parsed.diagnostics}"
        }
    }

    private val TEXT: String =
        (
            """
            anything-corpus 1
            corpus: builtin version=$VERSION

            case: xml-login-form
            frontend: xml
            entries: tag:LinearLayout, tag:TextView, tag:EditText, tag:Button, attr:visibility, """ +
                """value:visibility=gone, attr:LinearLayout/orientation, attr:TextView/textSize
            weight: 2.0
            source: |
              <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                  android:orientation="vertical" android:layout_width="match_parent"
                  android:layout_height="match_parent">
                <TextView android:text="Welcome" android:textSize="24sp"
                    android:layout_width="wrap_content" android:layout_height="wrap_content" />
                <EditText android:hint="Email" android:inputType="textEmailAddress"
                    android:layout_width="match_parent" android:layout_height="wrap_content" />
                <Button android:text="Sign in" android:visibility="visible"
                    android:layout_width="match_parent" android:layout_height="wrap_content" />
              </LinearLayout>
            end

            case: xml-list-item
            frontend: xml
            entries: tag:ConstraintLayout, tag:ImageView, tag:TextView, attr:ImageView/scaleType, """ +
                """value:scaleType=centerCrop, attr:layout_constraintStart_toStartOf
            weight: 2.0
            source: |
              <androidx.constraintlayout.widget.ConstraintLayout
                  xmlns:android="http://schemas.android.com/apk/res/android"
                  xmlns:app="http://schemas.android.com/apk/res-auto"
                  android:layout_width="match_parent" android:layout_height="wrap_content">
                <ImageView android:id="@+id/avatar" android:scaleType="centerCrop"
                    android:layout_width="48dp" android:layout_height="48dp"
                    app:layout_constraintStart_toStartOf="parent"
                    app:layout_constraintTop_toTopOf="parent" />
                <TextView android:text="Title" android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    app:layout_constraintStart_toEndOf="@id/avatar"
                    app:layout_constraintTop_toTopOf="parent" />
              </androidx.constraintlayout.widget.ConstraintLayout>
            end

            case: xml-material-card
            frontend: xml
            entries: tag:MaterialCardView, tag:MaterialButton, tag:Chip, """ +
                """attr:MaterialCardView/cardCornerRadius, attr:Chip/checkable
            weight: 1.0
            source: |
              <com.google.android.material.card.MaterialCardView
                  xmlns:android="http://schemas.android.com/apk/res/android"
                  xmlns:app="http://schemas.android.com/apk/res-auto"
                  android:layout_width="match_parent" android:layout_height="wrap_content"
                  app:cardCornerRadius="12dp">
                <com.google.android.material.button.MaterialButton
                    android:text="Open" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" />
              </com.google.android.material.card.MaterialCardView>
            end

            case: compose-login-form
            frontend: compose
            entries: composable:Column, composable:Text, composable:TextField, composable:Button, """ +
                """modifier:padding, modifier:fillMaxWidth, param:Button/enabled, param:TextField/value
            weight: 2.0
            source: |
              Column(Modifier.padding(16.dp)) {
                  Text("Welcome")
                  TextField(value = email, onValueChange = { email = it })
                  Button(onClick = {}, enabled = true, modifier = Modifier.fillMaxWidth()) {
                      Text("Sign in")
                  }
              }
            end

            case: compose-list-item
            frontend: compose
            entries: composable:Row, composable:Icon, composable:Text, composable:ListItem, """ +
                """modifier:size, modifier:clip, param:ListItem/headlineContent
            weight: 2.0
            source: |
              ListItem(
                  headlineContent = { Text("Title") },
                  leadingContent = { Icon(Icons.Default.Person, contentDescription = null,
                      modifier = Modifier.size(48.dp).clip(CircleShape)) },
              )
            end

            case: compose-scaffold
            frontend: compose
            entries: composable:Scaffold, composable:TopAppBar, composable:FloatingActionButton, """ +
                """param:Scaffold/topBar, param:Scaffold/floatingActionButton
            weight: 1.0
            source: |
              Scaffold(
                  topBar = { TopAppBar(title = { Text("Home") }) },
                  floatingActionButton = { FloatingActionButton(onClick = {}) { } },
              ) { padding -> Column(Modifier.padding(padding)) { Text("Body") } }
            end
            """
            ).trimIndent()
}

package dev.rotalexdev.anything.preview.xml.ide

import dev.rotalexdev.anything.preview.analysis.ide.IdeDiagnostic
import dev.rotalexdev.anything.preview.analysis.ide.IdeSeverity
import dev.rotalexdev.anything.preview.analysis.ide.IdeSpan
import dev.rotalexdev.anything.preview.analysis.ide.IdeTextEdit
import dev.rotalexdev.anything.preview.analysis.ide.QuickFixAction
import dev.rotalexdev.anything.preview.analysis.ide.WorkspaceEdit
import dev.rotalexdev.anything.preview.xml.resources.DeviceConfig
import dev.rotalexdev.anything.preview.xml.resources.LinkedResources
import dev.rotalexdev.anything.preview.xml.resources.ResCodes
import dev.rotalexdev.anything.preview.xml.resources.ResDiagnostic
import dev.rotalexdev.anything.preview.xml.resources.ResRef
import dev.rotalexdev.anything.preview.xml.resources.ResSeverity
import dev.rotalexdev.anything.preview.xml.resources.ResSpan
import dev.rotalexdev.anything.preview.xml.resources.ResTheme
import dev.rotalexdev.anything.preview.xml.resources.ResType
import dev.rotalexdev.anything.preview.xml.resources.ResourceKey
import dev.rotalexdev.anything.preview.xml.resources.ResourceResolver2
import dev.rotalexdev.anything.preview.xml.resources.SpanXml
import dev.rotalexdev.anything.preview.xml.resources.StyleFlattener
import dev.rotalexdev.anything.preview.xml.resources.XmlAttr
import dev.rotalexdev.anything.preview.xml.resources.XmlElement

/**
 * IDE checks over one layout file, producing [IdeDiagnostic]s with real,
 * applicable quick fixes (10A). Every check degrades: unknown tags and
 * unresolved references are warnings/errors WITH a placeholder preview,
 * never a failed render. Fixes are multi-file [WorkspaceEdit]s computed
 * from exact spans — create-the-missing-resource edits the values file and
 * is version-guarded, extract-string rewrites the layout and adds the entry
 * atomically.
 *
 * Wiring: this file is the one place frontend-xml needs the generic
 * IDE diagnostic model, so frontend-xml declares
 * `api(project(":modules:analysis"))` (acyclic: analysis does not depend
 * on frontend-xml).
 */
public class XmlIdeChecks(
    private val table: LinkedResources,
    private val device: DeviceConfig = DeviceConfig.PHONE,
    private val theme: ResTheme? = null,
    /** Values file that create/extract fixes write into, with its current text. */
    private val valuesFile: String = "res/values/strings.xml",
    private val valuesSource: String = "<resources>\n</resources>\n",
    private val documentVersions: Map<String, Long> = emptyMap(),
) {
    private val resolver = ResourceResolver2(table, device, theme)

    public fun check(file: String, source: String): List<IdeDiagnostic> {
        val doc = SpanXml.parse(file, source)
        val out = mutableListOf<IdeDiagnostic>()
        out += doc.diagnostics.map { it.toIde(file) }
        val root = doc.root ?: return out
        if (root.localName == "merge") {
            // <merge> as document root is legal; nested merge is not.
        }
        val declaredIds = mutableMapOf<String, XmlAttr>()
        for (element in root.walk()) {
            checkTag(file, source, element, out)
            for (attr in element.attrs) {
                checkAttr(file, source, element, attr, declaredIds, out)
            }
            checkAccessibility(file, element, out)
            if (element.localName == "merge" && element !== root) {
                out += IdeDiagnostic(
                    code = "xml.merge-not-root",
                    severity = IdeSeverity.ERROR,
                    message = "<merge> is only allowed as the root element",
                    span = element.span.toIde(),
                    source = SOURCE,
                    documentVersion = documentVersions[file] ?: 0,
                )
            }
            if (element.localName == "include") {
                val layout = element.attrValue("layout")
                val ref = layout?.let { ResRef.parse(it) }
                if (ref != null && table.lookup(ref.key, device) == null) {
                    out += unresolvedDiagnostic(file, element.attr("layout")!!, ref)
                }
            }
        }
        return out
    }

    private fun checkTag(file: String, source: String, element: XmlElement, out: MutableList<IdeDiagnostic>) {
        val degraded = Degrader.degrade(element) ?: return
        val (placeholder, _) = degraded
        val fixes = mutableListOf<QuickFixAction>()
        placeholder.suggestion?.let { suggestion ->
            val edits = mutableListOf(IdeTextEdit(element.nameSpan.toIde(), suggestion))
            element.closeNameSpan?.let { edits += IdeTextEdit(it.toIde(), suggestion) }
            fixes += QuickFixAction.ApplyEdit(
                title = "Change to <$suggestion>",
                edit = WorkspaceEdit(edits, expectedVersions = versionsFor(file)),
                isPreferred = true,
            )
        }
        fixes += QuickFixAction.Command(
            title = "Register a renderer for <${placeholder.originalTag}>",
            id = "anything.registerRenderer",
            args = mapOf("tag" to placeholder.originalTag),
        )
        out += IdeDiagnostic(
            code = ResCodes.UNKNOWN_TAG,
            severity = IdeSeverity.WARNING,
            message = "${placeholder.reason}; placeholder shown, preview continues",
            span = element.nameSpan.toIde(),
            source = SOURCE,
            quickFixes = fixes,
            documentVersion = documentVersions[file] ?: 0,
        )
    }

    private fun checkAttr(
        file: String,
        source: String,
        element: XmlElement,
        attr: XmlAttr,
        declaredIds: MutableMap<String, XmlAttr>,
        out: MutableList<IdeDiagnostic>,
    ) {
        val raw = attr.value.trim()
        val ref = ResRef.parse(raw)
        if (ref != null) {
            checkReference(file, attr, ref, declaredIds, out)
            return
        }
        when (attr.localName) {
            "text", "hint", "contentDescription", "title" -> {
                if (raw.isNotEmpty() && !raw.startsWith("@") && raw.any { it.isLetter() }) {
                    out += hardcodedTextDiagnostic(file, attr, raw)
                }
            }
            "layout_width", "layout_height", "textSize", "padding", "layout_margin" -> {
                if (raw.matches(Regex("""-?\d+(\.\d+)?"""))) {
                    val unit = if (attr.localName == "textSize") "sp" else "dp"
                    out += IdeDiagnostic(
                        code = ResCodes.INVALID_VALUE,
                        severity = IdeSeverity.ERROR,
                        message = "'$raw' has no unit; Android dimensions need dp/sp/px",
                        span = attr.valueSpan.toIde(),
                        source = SOURCE,
                        quickFixes = listOf(
                            QuickFixAction.ApplyEdit(
                                title = "Change to '$raw$unit'",
                                edit = WorkspaceEdit(
                                    listOf(IdeTextEdit(attr.valueSpan.toIde(), "$raw$unit")),
                                    expectedVersions = versionsFor(file),
                                ),
                                isPreferred = true,
                            ),
                        ),
                        documentVersion = documentVersions[file] ?: 0,
                    )
                }
            }
        }
        if (attr.localName == "style") {
            val styleName = raw.removePrefix("@style/")
            val diags = mutableListOf<ResDiagnostic>()
            StyleFlattener.flatten(styleName, table, device, diags, attr.valueSpan)
            out += diags.map { it.toIde(file) }
        }
    }

    private fun checkReference(
        file: String,
        attr: XmlAttr,
        ref: ResRef,
        declaredIds: MutableMap<String, XmlAttr>,
        out: MutableList<IdeDiagnostic>,
    ) {
        if (ref.themeAttr) {
            if (theme?.lookup(ref.name) == null) {
                out += IdeDiagnostic(
                    code = ResCodes.UNRESOLVED_THEME_ATTR,
                    severity = IdeSeverity.WARNING,
                    message = "theme attribute '?attr/${ref.name}' is not defined " +
                        "by theme '${theme?.name ?: "<none>"}'; placeholder shown",
                    span = attr.valueSpan.toIde(),
                    source = SOURCE,
                    quickFixes = listOf(
                        QuickFixAction.Command(
                            title = "Add '${ref.name}' to the theme",
                            id = "anything.addThemeAttr",
                            args = mapOf("attr" to ref.name, "theme" to (theme?.name ?: "")),
                        ),
                    ),
                    documentVersion = documentVersions[file] ?: 0,
                )
            }
            return
        }
        if (ref.platform) return
        if (ref.type == ResType.ID) {
            if (ref.create) {
                val previous = declaredIds.putIfAbsent(ref.name, attr)
                if (previous != null) {
                    var candidate = "${ref.name}_2"
                    var n = 2
                    while (declaredIds.containsKey(candidate)) {
                        n++
                        candidate = "${ref.name}_$n"
                    }
                    out += IdeDiagnostic(
                        code = ResCodes.DUPLICATE_ID,
                        severity = IdeSeverity.WARNING,
                        message = "duplicate id '@+id/${ref.name}' in this layout",
                        span = attr.valueSpan.toIde(),
                        source = SOURCE,
                        related = listOf(
                            dev.rotalexdev.anything.preview.analysis.ide.RelatedLocation(
                                previous.valueSpan.toIde(),
                                "first declaration of '@+id/${ref.name}'",
                            ),
                        ),
                        quickFixes = listOf(
                            QuickFixAction.ApplyEdit(
                                title = "Rename this id to '@+id/$candidate'",
                                edit = WorkspaceEdit(
                                    listOf(IdeTextEdit(attr.valueSpan.toIde(), "@+id/$candidate")),
                                    expectedVersions = versionsFor(file),
                                ),
                                isPreferred = true,
                            ),
                        ),
                        documentVersion = documentVersions[file] ?: 0,
                    )
                }
            } else if (table.idOf(ref.name) == null && !declaredIds.containsKey(ref.name)) {
                out += IdeDiagnostic(
                    code = ResCodes.UNRESOLVED_RESOURCE,
                    severity = IdeSeverity.WARNING,
                    message = "id '@id/${ref.name}' was never declared with @+id/${ref.name}",
                    span = attr.valueSpan.toIde(),
                    source = SOURCE,
                    quickFixes = listOf(
                        QuickFixAction.ApplyEdit(
                            title = "Declare it here as '@+id/${ref.name}'",
                            edit = WorkspaceEdit(
                                listOf(IdeTextEdit(attr.valueSpan.toIde(), "@+id/${ref.name}")),
                                expectedVersions = versionsFor(file),
                            ),
                            isPreferred = true,
                        ),
                    ),
                    documentVersion = documentVersions[file] ?: 0,
                )
            }
            return
        }
        if (table.lookup(ref.key, device) == null) {
            out += unresolvedDiagnostic(file, attr, ref)
        }
    }

    private fun unresolvedDiagnostic(file: String, attr: XmlAttr, ref: ResRef): IdeDiagnostic {
        val fixes = mutableListOf<QuickFixAction>()
        // Did-you-mean among existing names of the same type.
        val similar = table.namesOf(ref.type)
            .minByOrNull { KnownTags.levenshtein(ref.name.lowercase(), it.lowercase()) }
            ?.takeIf { KnownTags.levenshtein(ref.name.lowercase(), it.lowercase()) <= maxOf(2, ref.name.length / 3) }
        if (similar != null) {
            fixes += QuickFixAction.ApplyEdit(
                title = "Change to '@${ref.type.dirName}/$similar'",
                edit = WorkspaceEdit(
                    listOf(IdeTextEdit(attr.valueSpan.toIde(), "@${ref.type.dirName}/$similar")),
                    expectedVersions = versionsFor(file),
                ),
                isPreferred = true,
            )
        }
        createEntryFix(ref)?.let { fixes += it }
        val existsButContradicts = table.contains(ref.key)
        return IdeDiagnostic(
            code = ResCodes.UNRESOLVED_RESOURCE,
            severity = IdeSeverity.ERROR,
            message = if (existsButContradicts) {
                "'${ref.raw}' exists but no variant matches this device; placeholder shown"
            } else {
                "unresolved resource '${ref.raw}'; placeholder shown"
            },
            span = attr.valueSpan.toIde(),
            source = SOURCE,
            quickFixes = fixes,
            documentVersion = documentVersions[file] ?: 0,
        )
    }

    /** Fix that appends a stub entry to the values file (or creates a drawable/layout file). */
    private fun createEntryFix(ref: ResRef): QuickFixAction? = when (ref.type) {
        ResType.STRING, ResType.COLOR, ResType.DIMEN, ResType.BOOL, ResType.INTEGER -> {
            val stub = when (ref.type) {
                ResType.STRING -> "    <string name=\"${ref.name}\">${ref.name.replace('_', ' ')}</string>\n"
                ResType.COLOR -> "    <color name=\"${ref.name}\">#FF000000</color>\n"
                ResType.DIMEN -> "    <dimen name=\"${ref.name}\">16dp</dimen>\n"
                ResType.BOOL -> "    <bool name=\"${ref.name}\">false</bool>\n"
                else -> "    <integer name=\"${ref.name}\">0</integer>\n"
            }
            val insertAt = valuesSource.lastIndexOf("</resources>")
            if (insertAt < 0) {
                QuickFixAction.ApplyEdit(
                    title = "Create $valuesFile with '${ref.name}'",
                    edit = WorkspaceEdit(
                        edits = emptyList(),
                        creates = listOf(
                            WorkspaceEdit.CreateFile(valuesFile, "<resources>\n$stub</resources>\n"),
                        ),
                    ),
                )
            } else {
                val span = IdeSpan.of(valuesFile, valuesSource, insertAt, insertAt)
                QuickFixAction.ApplyEdit(
                    title = "Create ${ref.type.dirName} '${ref.name}' in $valuesFile",
                    edit = WorkspaceEdit(
                        edits = listOf(IdeTextEdit(span, stub)),
                        expectedVersions = versionsFor(valuesFile),
                    ),
                )
            }
        }
        ResType.DRAWABLE, ResType.MIPMAP -> QuickFixAction.ApplyEdit(
            title = "Create res/drawable/${ref.name}.xml",
            edit = WorkspaceEdit(
                edits = emptyList(),
                creates = listOf(
                    WorkspaceEdit.CreateFile(
                        "res/drawable/${ref.name}.xml",
                        "<shape xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                            "android:shape=\"rectangle\">\n" +
                            "    <solid android:color=\"#FFCCCCCC\" />\n</shape>\n",
                    ),
                ),
            ),
        )
        ResType.LAYOUT -> QuickFixAction.ApplyEdit(
            title = "Create res/layout/${ref.name}.xml",
            edit = WorkspaceEdit(
                edits = emptyList(),
                creates = listOf(
                    WorkspaceEdit.CreateFile(
                        "res/layout/${ref.name}.xml",
                        "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                            "    android:layout_width=\"match_parent\"\n" +
                            "    android:layout_height=\"match_parent\" />\n",
                    ),
                ),
            ),
        )
        else -> null
    }

    private fun hardcodedTextDiagnostic(file: String, attr: XmlAttr, raw: String): IdeDiagnostic {
        val baseName = raw.lowercase()
            .replace(Regex("""[^a-z0-9]+"""), "_").trim('_').take(40).ifEmpty { "text" }
        var name = baseName
        var n = 2
        while (table.contains(ResourceKey(ResType.STRING, name))) {
            name = "${baseName}_$n"
            n++
        }
        val escaped = raw.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'")
        val insertAt = valuesSource.lastIndexOf("</resources>")
        val edits = mutableListOf(IdeTextEdit(attr.valueSpan.toIde(), "@string/$name"))
        val creates = mutableListOf<WorkspaceEdit.CreateFile>()
        if (insertAt >= 0) {
            edits += IdeTextEdit(
                IdeSpan.of(valuesFile, valuesSource, insertAt, insertAt),
                "    <string name=\"$name\">$escaped</string>\n",
            )
        } else {
            creates += WorkspaceEdit.CreateFile(
                valuesFile,
                "<resources>\n    <string name=\"$name\">$escaped</string>\n</resources>\n",
            )
        }
        return IdeDiagnostic(
            code = "xml.hardcoded-text",
            severity = IdeSeverity.INFO,
            message = "hardcoded text \"$raw\"; extract to @string/$name for localization",
            span = attr.valueSpan.toIde(),
            source = SOURCE,
            quickFixes = listOf(
                QuickFixAction.ApplyEdit(
                    title = "Extract to @string/$name",
                    edit = WorkspaceEdit(edits, creates, versionsFor(file, valuesFile)),
                    isPreferred = true,
                ),
            ),
            documentVersion = documentVersions[file] ?: 0,
        )
    }

    private fun checkAccessibility(file: String, element: XmlElement, out: MutableList<IdeDiagnostic>) {
        if (element.localName !in setOf("ImageView", "ImageButton")) return
        if (element.attrValue("contentDescription") != null) return
        if (element.attrValue("importantForAccessibility") == "no") return
        // Insert before the closing '>' (or '/>') of the start tag.
        val insertOffset = if (element.selfClosing) element.span.end - 2 else element.span.end - 1
        val span = IdeSpan(
            file,
            insertOffset,
            insertOffset,
            element.span.line,
            element.span.column,
            element.span.line,
            element.span.column,
        )
        out += IdeDiagnostic(
            code = "xml.missing-content-description",
            severity = IdeSeverity.WARNING,
            message = "<${element.localName}> has no android:contentDescription",
            span = element.nameSpan.toIde(),
            source = SOURCE,
            quickFixes = listOf(
                QuickFixAction.ApplyEdit(
                    title = "Add android:contentDescription=\"@null\" (decorative)",
                    edit = WorkspaceEdit(
                        listOf(IdeTextEdit(span, " android:contentDescription=\"@null\"")),
                        expectedVersions = versionsFor(file),
                    ),
                ),
                QuickFixAction.Command(
                    title = "Add a content description…",
                    id = "anything.addContentDescription",
                    args = mapOf("tag" to element.localName),
                ),
            ),
            documentVersion = documentVersions[file] ?: 0,
        )
    }

    private fun versionsFor(vararg files: String): Map<String, Long> =
        files.mapNotNull { f -> documentVersions[f]?.let { f to it } }.toMap()

    public companion object {
        public const val SOURCE: String = "anything-xml"
    }
}

public fun ResSpan.toIde(): IdeSpan = IdeSpan(file, start, end, line, column, line, column + length)

public fun ResDiagnostic.toIde(fallbackFile: String): IdeDiagnostic = IdeDiagnostic(
    code = code,
    severity = when (severity) {
        ResSeverity.ERROR -> IdeSeverity.ERROR
        ResSeverity.WARNING -> IdeSeverity.WARNING
        ResSeverity.INFO -> IdeSeverity.INFO
    },
    message = message,
    span = span?.toIde() ?: IdeSpan.file(fallbackFile),
    source = XmlIdeChecks.SOURCE,
)

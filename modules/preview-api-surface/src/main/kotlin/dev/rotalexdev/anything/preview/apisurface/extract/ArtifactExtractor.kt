package dev.rotalexdev.anything.preview.apisurface.extract

import dev.rotalexdev.anything.preview.apisurface.ApiSurface
import dev.rotalexdev.anything.preview.apisurface.ArtifactRef
import dev.rotalexdev.anything.preview.apisurface.ExtractionIssue
import dev.rotalexdev.anything.preview.apisurface.OriginKind
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Reads an artifact — a `-sources.jar`, a binary `.jar`, an `.aar`-shaped
 * zip, or a loose set of source files — and extracts its [ApiSurface] by
 * dispatching each entry to the extractor for its kind:
 *
 * | entry | extractor |
 * |---|---|
 * | `*.kt` | [KotlinSourceExtractor] |
 * | `*.java` | [JavaSourceExtractor] |
 * | `*.class` | [ClassFileExtractor] |
 * | `res/values*\/attrs.xml`, any `*attrs*.xml` | [AttrsXmlExtractor] |
 * | `*.css` / `*.html` | [CssHtmlExtractor] |
 *
 * Zip handling is `java.util.zip` from the JDK (stdlib): no dependency
 * earns its place for reading zip entries. The artifact is hashed
 * (SHA-256) so callers can cache by content — see `SurfaceCache`.
 *
 * Safety/limits: entry count and per-entry size are capped (a hostile or
 * corrupt artifact degrades to [ExtractionIssue]s, never OOM/hang), zip
 * entry paths are only ever used as provenance strings, never written to
 * disk, so zip-slip does not apply.
 */
public object ArtifactExtractor {

    public data class Limits(
        public val maxEntries: Int = 20_000,
        public val maxEntryBytes: Int = 8 * 1024 * 1024,
        public val maxTotalBytes: Long = 256L * 1024 * 1024,
    )

    /** SHA-256 hex of [bytes]: the cache key for an artifact's surface. */
    public fun hashOf(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }

    /** Extracts from jar/zip [bytes]. [name]/[version] label the artifact. */
    public fun extractArchive(
        bytes: ByteArray,
        name: String,
        version: String = "",
        limits: Limits = Limits(),
    ): ApiSurface {
        var surface = ApiSurface(ArtifactRef(name, version, hashOf(bytes)))
        var binarySurface = ApiSurface(surface.artifact)
        val issues = ArrayList<ExtractionIssue>()
        var entries = 0
        var total = 0L
        var sawSource = false
        var sawClass = false
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    entries++
                    if (entries > limits.maxEntries) {
                        issues += ExtractionIssue(
                            "api-surface.too-many-entries",
                            "stopped after ${limits.maxEntries} entries",
                            entry.name,
                        )
                        break
                    }
                    val data = readEntry(zip, limits.maxEntryBytes)
                    if (data == null) {
                        issues += ExtractionIssue(
                            "api-surface.entry-too-large",
                            "entry exceeds ${limits.maxEntryBytes} bytes, skipped",
                            entry.name,
                        )
                        continue
                    }
                    total += data.size
                    if (total > limits.maxTotalBytes) {
                        issues += ExtractionIssue(
                            "api-surface.artifact-too-large",
                            "artifact exceeds ${limits.maxTotalBytes} uncompressed bytes, stopped",
                            entry.name,
                        )
                        break
                    }
                    when (entryKind(entry.name)) {
                        EntryKind.KOTLIN_SOURCE -> {
                            sawSource = true
                            surface = surface.merge(
                                ApiSurface(
                                    surface.artifact,
                                    declarations = KotlinSourceExtractor.extract(
                                        data.toString(Charsets.UTF_8),
                                        entry.name,
                                        OriginKind.SOURCES_JAR,
                                    ),
                                ),
                            )
                        }
                        EntryKind.JAVA_SOURCE -> {
                            sawSource = true
                            surface = surface.merge(
                                ApiSurface(
                                    surface.artifact,
                                    declarations = JavaSourceExtractor.extract(
                                        data.toString(Charsets.UTF_8),
                                        entry.name,
                                        OriginKind.SOURCES_JAR,
                                    ),
                                ),
                            )
                        }
                        EntryKind.CLASS_FILE -> {
                            sawClass = true
                            val result = ClassFileExtractor.extract(data, entry.name, OriginKind.BINARY_JAR)
                            result.error?.let {
                                issues += ExtractionIssue("api-surface.bad-class-file", it, entry.name)
                            }
                            binarySurface = binarySurface.merge(
                                ApiSurface(
                                    surface.artifact,
                                    declarations = result.declarations,
                                ),
                            )
                        }
                        EntryKind.ATTRS_XML -> {
                            val result = AttrsXmlExtractor.extract(
                                data.toString(Charsets.UTF_8),
                                entry.name,
                            )
                            surface = surface.merge(
                                ApiSurface(
                                    surface.artifact,
                                    declarations = result.styleables,
                                    attributes = result.attributes,
                                ),
                            )
                        }
                        EntryKind.CSS -> {
                            val (decls, attrs) = CssHtmlExtractor.extractCss(
                                data.toString(Charsets.UTF_8),
                                entry.name,
                            )
                            surface = surface.merge(ApiSurface(surface.artifact, decls, attrs))
                        }
                        EntryKind.HTML -> {
                            val (decls, attrs) = CssHtmlExtractor.extractHtml(
                                data.toString(Charsets.UTF_8),
                                entry.name,
                            )
                            surface = surface.merge(ApiSurface(surface.artifact, decls, attrs))
                        }
                        EntryKind.IGNORED -> Unit
                    }
                }
            }
        } catch (e: Exception) {
            issues += ExtractionIssue(
                "api-surface.bad-archive",
                e.message ?: e.javaClass.simpleName,
                name,
            )
        }
        if (entries == 0) {
            issues += ExtractionIssue("api-surface.empty-archive", "no entries read", name)
        }
        // Provenance note: binary-only surfaces lack param names/defaults.
        if (sawClass && !sawSource) {
            issues += ExtractionIssue(
                "api-surface.binary-only",
                "no sources in artifact: parameter names/defaults unavailable; " +
                    "merge the -sources.jar surface to restore them",
                name,
            )
        }
        // Sources merge OVER binary: same id, richer declaration wins.
        val merged = binarySurface.merge(surface)
        return merged.copy(artifact = surface.artifact, issues = merged.issues + issues)
    }

    /** Extracts from loose files: path -> content (source tree, values dir). */
    public fun extractFiles(files: Map<String, ByteArray>, name: String, version: String = ""): ApiSurface {
        var surface = ApiSurface(ArtifactRef(name, version))
        for ((path, data) in files) {
            surface = when (entryKind(path)) {
                EntryKind.KOTLIN_SOURCE -> surface.merge(
                    ApiSurface(
                        surface.artifact,
                        declarations = KotlinSourceExtractor.extract(
                            data.toString(Charsets.UTF_8),
                            path,
                            OriginKind.SOURCE_FILE,
                        ),
                    ),
                )
                EntryKind.JAVA_SOURCE -> surface.merge(
                    ApiSurface(
                        surface.artifact,
                        declarations = JavaSourceExtractor.extract(
                            data.toString(Charsets.UTF_8),
                            path,
                            OriginKind.SOURCE_FILE,
                        ),
                    ),
                )
                EntryKind.CLASS_FILE -> surface.merge(
                    ApiSurface(
                        surface.artifact,
                        declarations = ClassFileExtractor.extract(data, path).declarations,
                    ),
                )
                EntryKind.ATTRS_XML -> {
                    val r = AttrsXmlExtractor.extract(data.toString(Charsets.UTF_8), path)
                    surface.merge(ApiSurface(surface.artifact, r.styleables, r.attributes))
                }
                EntryKind.CSS -> {
                    val (d, a) = CssHtmlExtractor.extractCss(data.toString(Charsets.UTF_8), path)
                    surface.merge(ApiSurface(surface.artifact, d, a))
                }
                EntryKind.HTML -> {
                    val (d, a) = CssHtmlExtractor.extractHtml(data.toString(Charsets.UTF_8), path)
                    surface.merge(ApiSurface(surface.artifact, d, a))
                }
                EntryKind.IGNORED -> surface
            }
        }
        return surface
    }

    public enum class EntryKind { KOTLIN_SOURCE, JAVA_SOURCE, CLASS_FILE, ATTRS_XML, CSS, HTML, IGNORED }

    public fun entryKind(path: String): EntryKind {
        val lower = path.lowercase()
        val file = lower.substringAfterLast('/')
        return when {
            lower.endsWith(".kt") || lower.endsWith(".kts") -> EntryKind.KOTLIN_SOURCE
            lower.endsWith(".java") -> EntryKind.JAVA_SOURCE
            lower.endsWith(".class") -> EntryKind.CLASS_FILE
            file == "attrs.xml" ||
                (file.contains("attrs") && lower.endsWith(".xml")) ||
                (lower.contains("res/values") && lower.endsWith(".xml")) -> EntryKind.ATTRS_XML
            lower.endsWith(".css") -> EntryKind.CSS
            lower.endsWith(".html") || lower.endsWith(".htm") -> EntryKind.HTML
            else -> EntryKind.IGNORED
        }
    }

    private fun readEntry(zip: ZipInputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArray(64 * 1024)
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            if (out.size() + read > maxBytes) {
                // Drain the rest so the next entry stays readable.
                while (zip.read(buffer) >= 0) { /* discard */ }
                return null
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}

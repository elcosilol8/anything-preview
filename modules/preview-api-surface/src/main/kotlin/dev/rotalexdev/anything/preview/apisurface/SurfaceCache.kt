package dev.rotalexdev.anything.preview.apisurface

import dev.rotalexdev.anything.preview.apisurface.extract.ArtifactExtractor
import java.io.File

/**
 * Caching of extracted surfaces by artifact content hash.
 *
 * Extraction is mechanical but not free (a Material3 sources jar is
 * thousands of files), and the same artifact version is extracted on every
 * preview session unless cached. The cache key is the SHA-256 of the
 * artifact bytes plus [ApiSurface.EXTRACTOR_VERSION]: same bytes + same
 * extractor = same surface, by construction. A version bump of the library
 * changes the hash and re-extracts; an extractor improvement bumps the
 * version and invalidates. There is no TTL and no staleness window.
 *
 * Two tiers: an in-memory map for the session, and an optional directory
 * for across sessions. Serialization is a small line format owned by this
 * module ([SurfaceCodec]) — no serialization library dependency for what
 * is a cache, and a corrupt cache file degrades to a re-extract.
 */
public class SurfaceCache(private val directory: File? = null, private val maxMemoryEntries: Int = 16) {
    private val memory = LinkedHashMap<String, ApiSurface>(16, 0.75f, true)

    private fun key(hash: String): String = "$hash-v${ApiSurface.EXTRACTOR_VERSION}"

    /** Cached surface for [artifactBytes], or null. */
    public fun get(artifactBytes: ByteArray): ApiSurface? {
        val hash = ArtifactExtractor.hashOf(artifactBytes)
        memory[key(hash)]?.let { return it }
        val dir = directory ?: return null
        val file = File(dir, key(hash) + ".surface")
        if (!file.isFile) return null
        val decoded = try {
            SurfaceCodec.decode(file.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            null
        }
        if (decoded == null ||
            decoded.artifact.hash != hash ||
            decoded.extractorVersion != ApiSurface.EXTRACTOR_VERSION
        ) {
            file.delete()
            return null
        }
        putMemory(hash, decoded)
        return decoded
    }

    public fun put(surface: ApiSurface) {
        val hash = surface.artifact.hash
        if (hash.isEmpty()) return // loose source sets have no content key
        putMemory(hash, surface)
        val dir = directory ?: return
        try {
            dir.mkdirs()
            val tmp = File(dir, key(hash) + ".tmp")
            tmp.writeText(SurfaceCodec.encode(surface), Charsets.UTF_8)
            val target = File(dir, key(hash) + ".surface")
            if (!tmp.renameTo(target)) {
                target.writeText(SurfaceCodec.encode(surface), Charsets.UTF_8)
                tmp.delete()
            }
        } catch (e: Exception) {
            // Cache write failure must never fail extraction.
        }
    }

    /** Extract-or-load: the one call hosts need. */
    public fun extractArchiveCached(bytes: ByteArray, name: String, version: String = ""): ApiSurface {
        get(bytes)?.let { cached ->
            // Same content: keep the caller's label if it knows more.
            return if (cached.artifact.name == name && cached.artifact.version == version) {
                cached
            } else {
                cached.copy(artifact = cached.artifact.copy(name = name, version = version))
            }
        }
        val extracted = ArtifactExtractor.extractArchive(bytes, name, version)
        put(extracted)
        return extracted
    }

    private fun putMemory(hash: String, surface: ApiSurface) {
        memory[key(hash)] = surface
        while (memory.size > maxMemoryEntries) {
            memory.remove(memory.keys.first())
        }
    }
}

/**
 * Line-based codec for [ApiSurface]. Fields are tab-separated with
 * backslash escaping; lists are length-prefixed by count fields so no
 * separator can collide with content. Format version is the first line.
 */
public object SurfaceCodec {
    private const val FORMAT = "anything-preview-surface/1"

    public fun encode(surface: ApiSurface): String {
        val sb = StringBuilder()
        sb.append(FORMAT).append('\n')
        sb.append("artifact\t").append(esc(surface.artifact.name)).append('\t')
            .append(esc(surface.artifact.version)).append('\t')
            .append(esc(surface.artifact.hash)).append('\t')
            .append(surface.extractorVersion).append('\n')
        for (decl in surface.declarations) {
            sb.append("decl\t").append(decl.kind.name).append('\t')
                .append(esc(decl.name)).append('\t')
                .append(esc(decl.namespace)).append('\t')
                .append(esc(decl.owner)).append('\t')
                .append(esc(decl.receiver)).append('\t')
                .append(esc(decl.returnType.raw)).append('\t')
                .append(decl.visibility.name).append('\t')
                .append(esc(decl.modifiers.joinToString(","))).append('\t')
                .append(esc(decl.typeParameters.joinToString(","))).append('\t')
                .append(esc(decl.supertypes.joinToString("\u0001") { it.raw })).append('\t')
                .append(decl.origin.kind.name).append('\t')
                .append(esc(decl.origin.path)).append('\t')
                .append(decl.origin.line).append('\t')
                .append(esc(decl.doc)).append('\t')
                .append(esc(decl.deprecation?.message ?: "")).append('\t')
                .append(esc(decl.deprecation?.replaceWith ?: "")).append('\t')
                .append(esc(decl.deprecation?.level ?: "")).append('\t')
                .append(if (decl.deprecation == null) "0" else "1").append('\n')
            for (param in decl.params) {
                sb.append("param\t").append(esc(param.name)).append('\t')
                    .append(esc(param.type.raw)).append('\t')
                    .append(if (param.defaultValue == null) "0" else "1").append('\t')
                    .append(esc(param.defaultValue ?: "")).append('\t')
                    .append(if (param.isVararg) "1" else "0").append('\t')
                    .append(if (param.isProperty) "1" else "0").append('\n')
                for (ann in param.annotations) appendAnnotation(sb, ann, "pann")
            }
            for (ann in decl.annotations) appendAnnotation(sb, ann)
        }
        for (attr in surface.attributes) {
            sb.append("attr\t").append(esc(attr.name)).append('\t')
                .append(esc(attr.namespace)).append('\t')
                .append(attr.formats.joinToString(",") { it.name }).append('\t')
                .append(esc(attr.enumValues.joinToString("\u0001"))).append('\t')
                .append(esc(attr.owners.joinToString("\u0001"))).append('\t')
                .append(if (attr.defaultValue == null) "0" else "1").append('\t')
                .append(esc(attr.defaultValue ?: "")).append('\t')
                .append(attr.origin.kind.name).append('\t')
                .append(esc(attr.origin.path)).append('\t')
                .append(attr.origin.line).append('\n')
        }
        for (issue in surface.issues) {
            sb.append("issue\t").append(esc(issue.code)).append('\t')
                .append(esc(issue.message)).append('\t')
                .append(esc(issue.path)).append('\n')
        }
        return sb.toString()
    }

    private fun appendAnnotation(sb: StringBuilder, ann: ApiAnnotation, tag: String = "ann") {
        sb.append(tag).append('\t').append(esc(ann.name)).append('\t')
            .append(esc(ann.arguments)).append('\n')
    }

    public fun decode(text: String): ApiSurface? {
        val lines = text.split('\n')
        if (lines.firstOrNull() != FORMAT) return null
        var artifact = ArtifactRef("")
        var extractorVersion = ApiSurface.EXTRACTOR_VERSION
        val declarations = ArrayList<ApiDeclaration>()
        val attributes = ArrayList<ApiAttribute>()
        val issues = ArrayList<ExtractionIssue>()
        var current: ApiDeclaration? = null
        var currentParams = ArrayList<ApiParam>()
        var currentAnnotations = ArrayList<ApiAnnotation>()
        var lastParamAnnotationsTarget = false

        fun flush() {
            current?.let {
                declarations += it.copy(
                    params = currentParams.toList(),
                    annotations = currentAnnotations.toList(),
                )
            }
            current = null
            currentParams = ArrayList()
            currentAnnotations = ArrayList()
            lastParamAnnotationsTarget = false
        }

        for (line in lines.drop(1)) {
            if (line.isEmpty()) continue
            val f = line.split('\t').map { unesc(it) }
            when (f[0]) {
                "artifact" -> {
                    artifact = ArtifactRef(f.getOrElse(1) { "" }, f.getOrElse(2) { "" }, f.getOrElse(3) { "" })
                    extractorVersion = f.getOrElse(4) { "1" }.toIntOrNull() ?: 1
                }
                "decl" -> {
                    flush()
                    current = ApiDeclaration(
                        kind = enumOr(f[1], DeclKind.UNKNOWN),
                        name = f[2], namespace = f[3], owner = f[4], receiver = f[5],
                        returnType = ApiType(f[6]),
                        visibility = enumOr(f[7], Visibility.UNKNOWN),
                        modifiers = f[8].split(',').filter { it.isNotEmpty() }.toSet(),
                        typeParameters = f[9].split(',').filter { it.isNotEmpty() },
                        supertypes = f[10].split('\u0001').filter { it.isNotEmpty() }.map { ApiType(it) },
                        origin = Origin(enumOr(f[11], OriginKind.SYNTHETIC), f[12], f[13].toIntOrNull() ?: 0),
                        doc = f[14],
                        deprecation = if (f[18] == "1") Deprecation(f[15], f[16], f[17]) else null,
                    )
                }
                "param" -> {
                    currentParams += ApiParam(
                        name = f[1],
                        type = ApiType(f[2]),
                        defaultValue = if (f[3] == "1") f[4] else null,
                        isVararg = f[5] == "1",
                        isProperty = f[6] == "1",
                    )
                    lastParamAnnotationsTarget = true
                }
                "pann" -> {
                    if (currentParams.isNotEmpty()) {
                        val last = currentParams.removeAt(currentParams.lastIndex)
                        currentParams += last.copy(
                            annotations = last.annotations + ApiAnnotation(f[1], f.getOrElse(2) { "" }),
                        )
                    }
                }
                "ann" -> currentAnnotations += ApiAnnotation(f[1], f.getOrElse(2) { "" })
                "attr" -> {
                    flush()
                    attributes += ApiAttribute(
                        name = f[1],
                        namespace = f[2],
                        formats = f[3].split(',').filter { it.isNotEmpty() }
                            .map { enumOr(it, AttrFormat.UNKNOWN) }.toSet(),
                        enumValues = f[4].split('\u0001').filter { it.isNotEmpty() },
                        owners = f[5].split('\u0001').filter { it.isNotEmpty() }.toSet(),
                        defaultValue = if (f[6] == "1") f[7] else null,
                        origin = Origin(enumOr(f[8], OriginKind.SYNTHETIC), f[9], f[10].toIntOrNull() ?: 0),
                    )
                }
                "issue" -> issues += ExtractionIssue(f[1], f[2], f.getOrElse(3) { "" })
            }
        }
        flush()
        return ApiSurface(artifact, declarations, attributes, issues, extractorVersion)
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private fun esc(value: String): String = value
        .replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

    private fun unesc(value: String): String {
        if ('\\' !in value) return value
        val sb = StringBuilder()
        var i = 0
        while (i < value.length) {
            if (value[i] == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    '\\' -> sb.append('\\')
                    else -> {
                        sb.append(value[i])
                        sb.append(value[i + 1])
                    }
                }
                i += 2
            } else {
                sb.append(value[i])
                i++
            }
        }
        return sb.toString()
    }
}

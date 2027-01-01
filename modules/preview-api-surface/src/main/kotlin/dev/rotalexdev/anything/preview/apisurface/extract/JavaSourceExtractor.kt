package dev.rotalexdev.anything.preview.apisurface.extract

import dev.rotalexdev.anything.preview.apisurface.ApiAnnotation
import dev.rotalexdev.anything.preview.apisurface.ApiDeclaration
import dev.rotalexdev.anything.preview.apisurface.ApiParam
import dev.rotalexdev.anything.preview.apisurface.ApiType
import dev.rotalexdev.anything.preview.apisurface.DeclKind
import dev.rotalexdev.anything.preview.apisurface.Deprecation
import dev.rotalexdev.anything.preview.apisurface.Origin
import dev.rotalexdev.anything.preview.apisurface.OriginKind
import dev.rotalexdev.anything.preview.apisurface.Visibility
import dev.rotalexdev.anything.preview.apisurface.splitTopLevel

/**
 * Extracts the API surface from Java source (`.java` entries of a
 * `-sources.jar`, e.g. Android framework widgets): types with supertypes,
 * public/protected constructors and methods with parameter names/types,
 * public fields, enum constants, `@Deprecated`.
 *
 * Same scanner approach as [KotlinSourceExtractor] — no javac, no classpath.
 * Member recognition is deliberately conservative: a member is a
 * declaration only when its header parses as `modifiers type name(...)` /
 * `modifiers Type name;|=`, so statements inside bodies (skipped wholesale)
 * can never leak into the surface.
 */
public object JavaSourceExtractor {

    private val MODIFIERS = setOf(
        "public", "private", "protected", "static", "final", "abstract",
        "synchronized", "native", "default", "transient", "volatile", "strictfp",
    )
    private val TYPE_KEYWORDS = mapOf(
        "class" to DeclKind.CLASS,
        "interface" to DeclKind.INTERFACE,
        "enum" to DeclKind.ENUM,
        "record" to DeclKind.CLASS,
    )

    public fun extract(
        source: String,
        path: String,
        originKind: OriginKind = OriginKind.SOURCE_FILE,
    ): List<ApiDeclaration> {
        val masked = maskSource(source)
        val pkg = Regex("""(?m)^\s*package\s+([\w.]+)\s*;""").find(masked)?.groupValues?.get(1) ?: ""
        val out = ArrayList<ApiDeclaration>()
        scanRange(source, masked, 0, masked.length, pkg, "", path, originKind, out)
        return out
    }

    /** Scans declarations in [from, to); [owner] is the enclosing type FQN. */
    private fun scanRange(
        source: String,
        masked: String,
        from: Int,
        to: Int,
        pkg: String,
        owner: String,
        path: String,
        originKind: OriginKind,
        out: MutableList<ApiDeclaration>,
    ) {
        var i = from
        var annotations = ArrayList<ApiAnnotation>()
        var modifiers = LinkedHashSet<String>()
        fun origin(offset: Int) = Origin(originKind, path, lineOf(source, offset))
        fun visibility() = when {
            "private" in modifiers -> Visibility.PRIVATE
            "protected" in modifiers -> Visibility.PROTECTED
            "public" in modifiers -> Visibility.PUBLIC
            else -> Visibility.INTERNAL // package-private
        }
        fun deprecation(): Deprecation? = if (annotations.any { it.simpleName == "Deprecated" }) Deprecation() else null

        while (i < to) {
            val c = masked[i]
            when {
                c == '@' -> {
                    val ann = readAnnotation(source, masked, i)
                    if (ann != null) {
                        // `@interface Foo` is an annotation type declaration.
                        if (ann.first.name == "interface") {
                            i = parseType(
                                source,
                                masked,
                                i,
                                DeclKind.ANNOTATION_CLASS,
                                pkg,
                                owner,
                                annotations,
                                modifiers,
                                visibility(),
                                deprecation(),
                                path,
                                originKind,
                                out,
                                ann.second,
                            )
                            annotations = ArrayList()
                            modifiers = LinkedHashSet()
                        } else {
                            annotations += ann.first
                            i = ann.second
                        }
                    } else {
                        i++
                    }
                }
                c.isLetter() || c == '_' || c == '$' -> {
                    val wordEnd = readIdent(masked, i)
                    val word = masked.substring(i, wordEnd)
                    when {
                        word in MODIFIERS -> {
                            modifiers += word
                            i = wordEnd
                        }
                        word in TYPE_KEYWORDS -> {
                            i = parseType(
                                source,
                                masked,
                                i,
                                TYPE_KEYWORDS.getValue(word),
                                pkg,
                                owner,
                                annotations,
                                modifiers,
                                visibility(),
                                deprecation(),
                                path,
                                originKind,
                                out,
                                wordEnd,
                            )
                            annotations = ArrayList()
                            modifiers = LinkedHashSet()
                        }
                        owner.isNotEmpty() -> {
                            val member = parseMember(
                                source,
                                masked,
                                i,
                                to,
                                owner,
                                annotations,
                                modifiers,
                                visibility(),
                                deprecation(),
                                ::origin,
                            )
                            if (member != null) {
                                out += member.first
                                i = member.second
                            } else {
                                i = skipStatement(masked, i, to)
                            }
                            annotations = ArrayList()
                            modifiers = LinkedHashSet()
                        }
                        else -> {
                            i = skipStatement(masked, i, to)
                            annotations = ArrayList()
                            modifiers = LinkedHashSet()
                        }
                    }
                }
                c == '{' -> { // initializer block etc.: skip whole
                    val close = matchingBracket(masked, i)
                    i = if (close in i until to) close + 1 else to
                    annotations = ArrayList()
                    modifiers = LinkedHashSet()
                }
                else -> i++
            }
        }
    }

    private fun parseType(
        source: String,
        masked: String,
        at: Int,
        kind: DeclKind,
        pkg: String,
        owner: String,
        annotations: List<ApiAnnotation>,
        modifiers: Set<String>,
        visibility: Visibility,
        deprecation: Deprecation?,
        path: String,
        originKind: OriginKind,
        out: MutableList<ApiDeclaration>,
        afterKeyword: Int,
    ): Int {
        var i = skipWs(masked, afterKeyword)
        val nameEnd = readIdent(masked, i)
        val name = masked.substring(i, nameEnd)
        if (name.isEmpty()) return afterKeyword
        i = nameEnd
        var typeParams: List<String> = emptyList()
        val tp = readTypeParams(masked, i)
        if (tp != null) {
            typeParams = tp.first
            i = tp.second
        }
        // Record components are constructor params.
        var ctorParams: List<ApiParam> = emptyList()
        var probe = skipWs(masked, i)
        if (probe < masked.length && masked[probe] == '(') {
            val params = readParams(source, masked, probe)
            if (params != null) {
                ctorParams = params.first
                i = params.second
            }
        }
        // Header until body brace: extends / implements / permits lists.
        val brace = findBodyBrace(masked, i)
        val headerEnd = if (brace >= 0) brace else masked.length
        val header = masked.substring(i, headerEnd)
        val supertypes = ArrayList<ApiType>()
        for (kw in listOf("extends", "implements")) {
            val idx = Regex("""\b$kw\b""").find(header)?.range?.last?.plus(1) ?: continue
            val rest = header.substring(idx)
            val cut = listOf(" implements ", " permits ", " extends ")
                .map { rest.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: rest.length
            supertypes += splitTopLevel(rest.substring(0, cut)).map { ApiType(it.trim()) }
        }
        val decl = ApiDeclaration(
            kind = kind, name = name, namespace = if (owner.isEmpty()) pkg else "",
            owner = owner, params = ctorParams, supertypes = supertypes,
            typeParameters = typeParams, annotations = annotations,
            visibility = visibility, modifiers = modifiers,
            deprecation = deprecation, origin = Origin(originKind, path, lineOf(source, at)),
        )
        out += decl
        if (brace < 0) return headerEnd
        val close = matchingBracket(masked, brace)
        val bodyEnd = if (close > brace) close else masked.length
        var membersFrom = brace + 1
        if (kind == DeclKind.ENUM) {
            membersFrom = parseEnumConstants(source, masked, membersFrom, bodyEnd, decl, path, originKind, out)
        }
        scanRange(source, masked, membersFrom, bodyEnd, pkg, decl.qualifiedName, path, originKind, out)
        return if (close > brace) close + 1 else masked.length
    }

    private fun parseEnumConstants(
        source: String,
        masked: String,
        from: Int,
        to: Int,
        enumDecl: ApiDeclaration,
        path: String,
        originKind: OriginKind,
        out: MutableList<ApiDeclaration>,
    ): Int {
        var i = from
        while (i < to) {
            i = skipWs(masked, i)
            if (i >= to || masked[i] == ';') return minOf(i + 1, to)
            if (masked[i] == '@') {
                val ann = readAnnotation(source, masked, i)
                i = ann?.second ?: i + 1
                continue
            }
            val nameEnd = readIdent(masked, i)
            val name = masked.substring(i, nameEnd)
            if (name.isEmpty() || name in MODIFIERS || name in TYPE_KEYWORDS) return i
            out += ApiDeclaration(
                kind = DeclKind.ENUM_ENTRY,
                name = name,
                owner = enumDecl.qualifiedName,
                origin = Origin(originKind, path, lineOf(source, i)),
            )
            i = skipWs(masked, nameEnd)
            if (i < to && masked[i] == '(') {
                val close = matchingBracket(masked, i)
                if (close > i) i = close + 1
            }
            i = skipWs(masked, i)
            if (i < to && masked[i] == '{') {
                val close = matchingBracket(masked, i)
                if (close > i) i = close + 1
            }
            i = skipWs(masked, i)
            if (i < to && masked[i] == ',') {
                i++
                continue
            }
            if (i < to && masked[i] == ';') return i + 1
            return i
        }
        return i
    }

    /**
     * Parses one member starting at its type/name. Returns declaration +
     * index after the member (body skipped), or null when the header does
     * not parse as a member (caller skips the statement).
     */
    private fun parseMember(
        source: String,
        masked: String,
        at: Int,
        to: Int,
        owner: String,
        annotations: List<ApiAnnotation>,
        modifiers: Set<String>,
        visibility: Visibility,
        deprecation: Deprecation?,
        origin: (Int) -> Origin,
    ): Pair<ApiDeclaration, Int>? {
        // Generic method type parameters <T> before the return type.
        var i = at
        var typeParams: List<String> = emptyList()
        if (masked[i] == '<') {
            val tp = readTypeParams(masked, i) ?: return null
            typeParams = tp.first
            i = skipWs(masked, tp.second)
        }
        // Header tokens until '(' (callable), ';'/'=' (field) or '{'.
        var depth = 0
        var j = i
        var terminator = ' '
        while (j < to) {
            when (masked[j]) {
                '<', '[' -> depth++
                '>', ']' -> if (depth > 0) depth--
                '(', ';', '=', '{' -> if (depth == 0) {
                    terminator = masked[j]
                    break
                }
                '}' -> return null
            }
            j++
        }
        if (terminator == ' ') return null
        val header = masked.substring(i, j).trim()
        // Split header into type + name: name is the last identifier.
        val nameMatch = Regex("""([A-Za-z_$][\w$]*)\s*(\[\s*\])?\s*$""").find(header) ?: return null
        val name = nameMatch.groupValues[1]
        val typeText = header.substring(0, nameMatch.range.first).trim()
        val ownerSimple = owner.substringAfterLast('.')
        return when (terminator) {
            '(' -> {
                val params = readParams(source, masked, j) ?: return null
                val isCtor = typeText.isEmpty() && name == ownerSimple
                if (typeText.isEmpty() && !isCtor) return null
                val decl = ApiDeclaration(
                    kind = if (isCtor) DeclKind.CONSTRUCTOR else DeclKind.FUNCTION,
                    name = name, owner = owner, params = params.first,
                    returnType = if (isCtor) ApiType(ownerSimple) else ApiType(typeText),
                    typeParameters = typeParams, annotations = annotations,
                    visibility = visibility, modifiers = modifiers,
                    deprecation = deprecation, origin = origin(at),
                )
                decl to skipAfterHeader(masked, params.second, to)
            }
            ';', '=' -> {
                if (typeText.isEmpty()) return null
                val decl = ApiDeclaration(
                    kind = DeclKind.FIELD, name = name, owner = owner,
                    returnType = ApiType(typeText + nameMatch.groupValues[2].replace(" ", "")),
                    annotations = annotations, visibility = visibility,
                    modifiers = modifiers, deprecation = deprecation, origin = origin(at),
                )
                decl to skipStatement(masked, j, to)
            }
            else -> null
        }
    }

    /** After a callable header: skip `throws ...`, body block, or `;`. */
    private fun skipAfterHeader(masked: String, from: Int, to: Int): Int {
        var i = from
        while (i < to) {
            when (masked[i]) {
                '{' -> {
                    val close = matchingBracket(masked, i)
                    return if (close in i until to) close + 1 else to
                }
                ';' -> return i + 1
                '}' -> return i
                else -> i++
            }
        }
        return i
    }

    private fun skipStatement(masked: String, from: Int, to: Int): Int {
        var i = from
        var depth = 0
        while (i < to) {
            when (masked[i]) {
                '(', '[', '<' -> depth++
                ')', ']', '>' -> if (depth > 0) depth--
                '{' -> if (depth == 0) {
                    val close = matchingBracket(masked, i)
                    return if (close in i until to) close + 1 else to
                }
                ';' -> if (depth == 0) return i + 1
                '}' -> if (depth == 0) return i
            }
            i++
        }
        return i
    }

    private fun findBodyBrace(masked: String, from: Int): Int {
        var depth = 0
        var i = from
        while (i < masked.length) {
            when (masked[i]) {
                '<', '(', '[' -> depth++
                '>', ')', ']' -> if (depth > 0) depth--
                '{' -> if (depth == 0) return i
                ';', '}' -> if (depth == 0) return -1
            }
            i++
        }
        return -1
    }

    private fun readIdent(text: String, from: Int): Int {
        var i = from
        while (i < text.length && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '$')) i++
        return i
    }

    private fun skipWs(text: String, from: Int): Int {
        var i = from
        while (i < text.length && text[i].isWhitespace()) i++
        return i
    }

    private fun readAnnotation(source: String, masked: String, at: Int): Pair<ApiAnnotation, Int>? {
        var i = skipWs(masked, at + 1)
        val nameStart = i
        i = readIdent(masked, i)
        while (i < masked.length && masked[i] == '.') {
            val next = readIdent(masked, i + 1)
            if (next == i + 1) break
            i = next
        }
        if (i == nameStart) return null
        val name = masked.substring(nameStart, i)
        var args = ""
        val paren = skipWs(masked, i)
        if (paren < masked.length && masked[paren] == '(') {
            val close = matchingBracket(masked, paren)
            if (close > paren) {
                args = source.substring(paren + 1, close).trim()
                i = close + 1
            }
        }
        return ApiAnnotation(name, args) to i
    }

    private fun readTypeParams(masked: String, from: Int): Pair<List<String>, Int>? {
        val i = skipWs(masked, from)
        if (i >= masked.length || masked[i] != '<') return null
        val close = matchingBracket(masked, i)
        if (close < 0) return null
        val names = splitTopLevel(masked.substring(i + 1, close))
            .map { it.substringBefore(" extends ").trim() }.filter { it.isNotEmpty() }
        return names to close + 1
    }

    private fun readParams(source: String, masked: String, from: Int): Pair<List<ApiParam>, Int>? {
        val i = skipWs(masked, from)
        if (i >= masked.length || masked[i] != '(') return null
        val close = matchingBracket(masked, i)
        if (close < 0) return null
        val inner = masked.substring(i + 1, close)
        val params = splitTopLevel(inner).mapNotNull { part ->
            var raw = part.trim()
            val annotations = ArrayList<ApiAnnotation>()
            while (raw.startsWith("@")) {
                val ann = readAnnotation(raw, maskSource(raw), 0) ?: break
                annotations += ann.first
                raw = raw.substring(ann.second).trim()
            }
            raw = raw.removePrefix("final ").trim()
            if (raw.isEmpty()) return@mapNotNull null
            val nameMatch = Regex("""([A-Za-z_$][\w$]*)\s*(\[\s*\])?\s*$""").find(raw)
            if (nameMatch == null || nameMatch.range.first == 0) {
                ApiParam("", ApiType(raw), annotations = annotations)
            } else {
                val type = raw.substring(0, nameMatch.range.first).trim()
                ApiParam(
                    name = nameMatch.groupValues[1],
                    type = ApiType(type + nameMatch.groupValues[2].replace(" ", "")),
                    annotations = annotations,
                    isVararg = type.endsWith("..."),
                )
            }
        }
        return params to close + 1
    }
}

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
 * Extracts the public API surface from Kotlin source text: types (class /
 * interface / object / enum / annotation / data / sealed / value), functions
 * (including extension functions such as `Modifier.padding` and
 * `@Composable` components), properties, constructors, enum entries and
 * typealiases, with parameters, defaults, receivers, supertypes,
 * annotations, visibility and deprecations.
 *
 * Why not the Kotlin compiler PSI / kotlinpoet / a parser library?
 * Libraries-first was checked: PSI (`kotlin-compiler-embeddable`) is tens of
 * MB, version-locked to a compiler release, and would make every preview
 * host ship a compiler to read a `-sources.jar`; kotlinpoet *writes* code,
 * it does not parse declarations. Declaration-level extraction needs only
 * the signature grammar, not type resolution, so a purpose-built scanner
 * over masked source (see [maskSource]) is the lightweight, portable
 * option — and it degrades on syntax it does not know instead of failing
 * the whole artifact. Bodies are skipped: local declarations are not API.
 *
 * Known limits (declared, not hidden): expression bodies are skipped by
 * line/continuation heuristics; `expect`/`actual` are recorded as modifiers;
 * typealias targets and delegated properties keep their written type text.
 */
public object KotlinSourceExtractor {

    private val MODIFIERS = setOf(
        "public", "private", "protected", "internal", "open", "final", "abstract",
        "override", "suspend", "inline", "noinline", "crossinline", "reified",
        "data", "sealed", "value", "inner", "lateinit", "const", "operator",
        "infix", "external", "expect", "actual", "tailrec", "vararg", "companion", "annotation",
    )

    private data class Scope(val qualifiedName: String, val kind: DeclKind, val bodyDepth: Int)

    public fun extract(
        source: String,
        path: String,
        originKind: OriginKind = OriginKind.SOURCE_FILE,
    ): List<ApiDeclaration> {
        val masked = maskSource(source)
        val pkg = Regex("""(?m)^\s*package\s+([\w.]+)""").find(masked)?.groupValues?.get(1) ?: ""
        val out = ArrayList<ApiDeclaration>()
        val scopes = ArrayDeque<Scope>()
        var depth = 0
        var i = 0
        val n = masked.length
        var pendingAnnotations = ArrayList<ApiAnnotation>()
        var pendingModifiers = LinkedHashSet<String>()
        var pendingDoc = ""

        fun owner(): String = scopes.lastOrNull()?.qualifiedName ?: ""
        fun origin(offset: Int) = Origin(originKind, path, lineOf(source, offset))
        fun visibility(): Visibility = when {
            "private" in pendingModifiers -> Visibility.PRIVATE
            "internal" in pendingModifiers -> Visibility.INTERNAL
            "protected" in pendingModifiers -> Visibility.PROTECTED
            else -> Visibility.PUBLIC
        }
        fun deprecation(): Deprecation? {
            val ann = pendingAnnotations.firstOrNull { it.simpleName == "Deprecated" } ?: return null
            val args = ann.arguments
            val level = Regex("""level\s*=\s*(?:DeprecationLevel\.)?(\w+)""").find(args)?.groupValues?.get(1) ?: ""
            val replace = Regex("""ReplaceWith\s*\(""").find(args)?.let {
                firstStringLiteral(args.substring(it.range.last + 1))
            } ?: ""
            return Deprecation(firstStringLiteral(args), replace, level)
        }
        fun clearPending() {
            pendingAnnotations = ArrayList()
            pendingModifiers = LinkedHashSet()
            pendingDoc = ""
        }

        while (i < n) {
            val c = masked[i]
            when {
                c == '{' -> {
                    depth++
                    i++
                }
                c == '}' -> {
                    depth--
                    while (scopes.isNotEmpty() && scopes.last().bodyDepth > depth) scopes.removeLast()
                    clearPending()
                    i++
                }
                c == '@' -> {
                    if (pendingDoc.isEmpty()) pendingDoc = docBefore(source, i)
                    val ann = readAnnotation(source, masked, i)
                    if (ann != null) {
                        pendingAnnotations += ann.first
                        i = ann.second
                    } else {
                        i++
                    }
                }
                c.isLetter() || c == '_' || c == '`' -> {
                    val wordEnd = readIdent(masked, i)
                    val word = masked.substring(i, wordEnd).trim('`')
                    if (pendingDoc.isEmpty() &&
                        (
                            word in MODIFIERS ||
                                word in setOf("class", "interface", "object", "enum", "fun", "val", "var", "typealias")
                            )
                    ) {
                        pendingDoc = docBefore(source, i)
                    }
                    when {
                        word in MODIFIERS -> {
                            pendingModifiers += word
                            i = wordEnd
                        }
                        word == "class" ||
                            word == "interface" ||
                            word == "object" ||
                            (word == "enum") -> {
                            val parsed = parseType(
                                source, masked, i, word, pkg, owner(),
                                pendingAnnotations, pendingModifiers, visibility(),
                                deprecation(), pendingDoc, ::origin,
                            )
                            if (parsed == null) {
                                i = wordEnd
                                clearPending()
                            } else {
                                out += parsed.decl
                                i = parsed.next
                                clearPending()
                                // Enter the type body so members get their owner;
                                // a bodyless type (interface member list absent) pushes nothing.
                                val brace = skipToBodyBrace(masked, i)
                                if (brace >= 0) {
                                    depth++
                                    scopes.addLast(Scope(parsed.decl.qualifiedName, parsed.decl.kind, depth))
                                    i = brace + 1
                                    if (parsed.decl.kind == DeclKind.ENUM) {
                                        i = parseEnumEntries(source, masked, i, parsed.decl, ::origin, out)
                                    }
                                }
                            }
                        }
                        word == "fun" -> {
                            val parsed = parseFunction(
                                source, masked, i, pkg, owner(),
                                pendingAnnotations, pendingModifiers, visibility(),
                                deprecation(), pendingDoc, ::origin,
                            )
                            if (parsed == null) {
                                i = wordEnd
                            } else {
                                out += parsed.decl
                                i = parsed.next
                            }
                            clearPending()
                        }
                        word == "val" || word == "var" -> {
                            val parsed = parseProperty(
                                source, masked, i, pkg, owner(),
                                pendingAnnotations, pendingModifiers, visibility(),
                                deprecation(), pendingDoc, ::origin,
                            )
                            if (parsed == null) {
                                i = wordEnd
                            } else {
                                out += parsed.decl
                                i = parsed.next
                            }
                            clearPending()
                        }
                        word == "typealias" -> {
                            val parsed = parseTypealias(
                                source, masked, i, pkg, owner(),
                                pendingAnnotations, visibility(), deprecation(), ::origin,
                            )
                            if (parsed == null) {
                                i = wordEnd
                            } else {
                                out += parsed.decl
                                i = parsed.next
                            }
                            clearPending()
                        }
                        word == "constructor" && scopes.isNotEmpty() -> {
                            val parsed = parseSecondaryConstructor(
                                source,
                                masked,
                                i,
                                owner(),
                                pendingAnnotations,
                                visibility(),
                                deprecation(),
                                ::origin,
                            )
                            if (parsed == null) {
                                i = wordEnd
                            } else {
                                out += parsed.decl
                                i = parsed.next
                            }
                            clearPending()
                        }
                        word == "init" || word == "get" || word == "set" -> {
                            // Accessor/init bodies are not API surface.
                            i = skipBodyOrLine(masked, wordEnd)
                            clearPending()
                        }
                        else -> {
                            // Any other identifier at declaration level ends a
                            // pending annotation/modifier run only if it is not
                            // part of a supertype list etc.; those are consumed
                            // inside parseType, so here it is stray: drop pending.
                            if (pendingAnnotations.isNotEmpty() || pendingModifiers.isNotEmpty()) {
                                // Keep `companion object`: companion is a modifier, object handled above.
                                if (word != "object") clearPending()
                            }
                            i = wordEnd
                        }
                    }
                }
                else -> i++
            }
        }
        return out
    }

    private class Parsed(val decl: ApiDeclaration, val next: Int)

    private fun readIdent(text: String, from: Int): Int {
        var i = from
        if (i < text.length && text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            return if (end < 0) text.length else end + 1
        }
        while (i < text.length && (text[i].isLetterOrDigit() || text[i] == '_')) i++
        return i
    }

    private fun skipWs(text: String, from: Int): Int {
        var i = from
        while (i < text.length && text[i].isWhitespace()) i++
        return i
    }

    /** Reads `@Name(args)` / `@use.site:Name(args)`; returns annotation + next index. */
    private fun readAnnotation(source: String, masked: String, at: Int): Pair<ApiAnnotation, Int>? {
        var i = skipWs(masked, at + 1)
        // use-site target: @get:JvmName, @file:JvmName
        val firstEnd = readIdent(masked, i)
        if (firstEnd < masked.length &&
            masked[firstEnd] == ':' &&
            masked.substring(i, firstEnd) in
            setOf("get", "set", "field", "file", "param", "property", "receiver", "delegate", "setparam")
        ) {
            i = skipWs(masked, firstEnd + 1)
        }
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

    private fun docBefore(source: String, offset: Int): String {
        val windowStart = maxOf(0, offset - 4000)
        val window = source.substring(windowStart, minOf(offset, source.length))
        val start = window.lastIndexOf("/**")
        if (start < 0) return ""
        val end = window.indexOf("*/", start)
        if (end < 0) return ""
        // Only attach if nothing but annotations/modifiers sits between.
        val between = window.substring(end + 2)
        if (between.contains('{') || between.contains('}') || between.contains(';')) return ""
        return window.substring(start + 3, end).lines()
            .map { it.trim().removePrefix("*").trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("@") } ?: ""
    }

    /** Type parameters `<T : Bound, U>` starting at/after [from]; null if none. */
    private fun readTypeParams(masked: String, from: Int): Pair<List<String>, Int>? {
        val i = skipWs(masked, from)
        if (i >= masked.length || masked[i] != '<') return null
        val close = matchingBracket(masked, i)
        if (close < 0) return null
        val inner = masked.substring(i + 1, close)
        // `->` inside bounds would confuse bracket counting minimally; names only.
        val names = splitTopLevel(inner).map { it.substringBefore(':').trim().trimStart('*').trim() }
            .filter { it.isNotEmpty() }
        return names to close + 1
    }

    /** Parameter list `(...)`; returns params + index after `)`. */
    private fun readParams(source: String, masked: String, from: Int): Pair<List<ApiParam>, Int>? {
        val i = skipWs(masked, from)
        if (i >= masked.length || masked[i] != '(') return null
        val close = matchingBracket(masked, i)
        if (close < 0) return null
        val innerMasked = masked.substring(i + 1, close)
        val params = ArrayList<ApiParam>()
        var offset = i + 1
        for (part in splitTopLevel(innerMasked)) {
            val partStart = masked.indexOf(part, offset)
            val raw = if (partStart >= 0) source.substring(partStart, partStart + part.length) else part
            offset = (if (partStart >= 0) partStart else offset) + part.length
            parseParam(raw)?.let { params += it }
        }
        return params to close + 1
    }

    private fun parseParam(rawInput: String): ApiParam? {
        var raw = rawInput.trim()
        if (raw.isEmpty()) return null
        val annotations = ArrayList<ApiAnnotation>()
        while (raw.startsWith("@")) {
            val maskedRaw = maskSource(raw)
            val ann = readAnnotation(raw, maskedRaw, 0) ?: break
            annotations += ann.first
            raw = raw.substring(ann.second).trim()
        }
        var isProperty = false
        for (kw in listOf("val ", "var ")) {
            if (raw.startsWith(kw)) {
                isProperty = true
                raw = raw.removePrefix(kw).trim()
            }
        }
        var isVararg = false
        if (raw.startsWith("vararg ")) {
            isVararg = true
            raw = raw.removePrefix("vararg ").trim()
        }
        for (kw in listOf("noinline ", "crossinline ")) raw = raw.removePrefix(kw).trim()
        val colon = topLevelIndex(raw, ':')
        if (colon < 0) {
            // Unnamed / destructured: keep as a positional slot.
            return ApiParam("", ApiType(raw), null, annotations, isVararg, isProperty)
        }
        val name = raw.substring(0, colon).trim().trim('`')
        val rest = raw.substring(colon + 1).trim()
        val eq = topLevelIndex(rest, '=')
        val type = if (eq >= 0) rest.substring(0, eq).trim() else rest
        val default = if (eq >= 0) rest.substring(eq + 1).trim() else null
        return ApiParam(name, ApiType(type), default, annotations, isVararg, isProperty)
    }

    /** Index of [ch] not nested in brackets and not part of `==`/`->`/`>=`. */
    private fun topLevelIndex(text: String, ch: Char): Int {
        val masked = maskSource(text)
        var depth = 0
        for (i in masked.indices) {
            when (masked[i]) {
                '<', '(', '[', '{' -> depth++
                '>', ')', ']', '}' -> if (depth > 0) depth--
                ch -> if (depth == 0) {
                    if (ch == '=' && i + 1 < masked.length && masked[i + 1] in "=<>") continue
                    if (ch == '=' && i > 0 && masked[i - 1] in "=<>!") continue
                    return i
                }
            }
        }
        return -1
    }

    private fun parseType(
        source: String,
        masked: String,
        at: Int,
        keyword: String,
        pkg: String,
        owner: String,
        annotations: List<ApiAnnotation>,
        modifiers: Set<String>,
        visibility: Visibility,
        deprecation: Deprecation?,
        doc: String,
        origin: (Int) -> Origin,
    ): Parsed? {
        var i = at
        var kind = when (keyword) {
            "interface" -> DeclKind.INTERFACE
            "object" -> DeclKind.OBJECT
            "enum" -> DeclKind.ENUM
            else -> DeclKind.CLASS
        }
        if (keyword == "enum") {
            i = skipWs(masked, readIdent(masked, i))
            if (!masked.startsWith("class", i)) return null
        }
        if ("annotation" in modifiers || annotations.any { it.simpleName == "Annotation" }) {
            // `annotation class` arrives with annotation as stray ident; handled by caller order.
        }
        i = skipWs(masked, readIdent(masked, i))
        // `fun interface` and `annotation class`: keyword already consumed is class/interface.
        val nameEnd = readIdent(masked, i)
        var name = masked.substring(i, nameEnd).trim('`')
        if (name.isEmpty()) {
            if (kind == DeclKind.OBJECT && "companion" in modifiers) name = "Companion" else return null
        }
        i = nameEnd
        val typeParams = readTypeParams(masked, i)
        val typeParamNames = typeParams?.first ?: emptyList()
        if (typeParams != null) i = typeParams.second
        // Primary constructor (possibly with its own modifiers/annotations).
        var ctorParams: List<ApiParam> = emptyList()
        var probe = skipWs(masked, i)
        // skip `constructor` keyword / visibility before parens
        while (true) {
            val wEnd = readIdent(masked, probe)
            val w = masked.substring(probe, wEnd)
            if (w in setOf("constructor", "public", "private", "protected", "internal")) {
                probe = skipWs(masked, wEnd)
            } else {
                break
            }
        }
        if (probe < masked.length && masked[probe] == '(') {
            val params = readParams(source, masked, probe)
            if (params != null) {
                ctorParams = params.first
                i = params.second
            }
        }
        // Supertypes after ':' up to body brace / newline-continuation end.
        var supertypes: List<ApiType> = emptyList()
        probe = skipWs(masked, i)
        if (probe < masked.length && masked[probe] == ':') {
            val end = supertypeListEnd(masked, probe + 1)
            val listText = masked.substring(probe + 1, end)
            supertypes = splitTopLevel(listText).map { entry ->
                val noCall = entry.substringBefore('(').trim()
                val noDelegate = noCall.substringBefore(" by ").trim()
                ApiType(noDelegate)
            }.filter { it.raw.isNotEmpty() }
            i = end
        }
        if ("annotation" in modifiers) kind = DeclKind.ANNOTATION_CLASS
        val decl = ApiDeclaration(
            kind = kind, name = name, namespace = if (owner.isEmpty()) pkg else "",
            owner = owner, params = ctorParams, supertypes = supertypes,
            typeParameters = typeParamNames, annotations = annotations,
            visibility = visibility, modifiers = modifiers,
            deprecation = deprecation, origin = origin(at), doc = doc,
        )
        return Parsed(decl, i)
    }

    private fun supertypeListEnd(masked: String, from: Int): Int {
        var depth = 0
        var i = from
        while (i < masked.length) {
            when (masked[i]) {
                '<', '(', '[' -> depth++
                '>', ')', ']' -> if (depth > 0) depth--
                '{' -> if (depth == 0) return i
                '\n' -> if (depth == 0) {
                    val next = skipWs(masked, i + 1)
                    // Continuation lines start with a type or ',' — a new
                    // declaration keyword ends the list.
                    val wEnd = readIdent(masked, next)
                    val w = masked.substring(next, wEnd)
                    if (w in
                        setOf(
                            "fun", "val", "var", "class", "interface",
                            "object", "typealias", "constructor", "init",
                        ) ||
                        (next < masked.length && masked[next] in "@}")
                    ) {
                        return i
                    }
                }
            }
            i++
        }
        return i
    }

    /** Finds the body `{` of a type, or -1 for a bodyless declaration. */
    private fun skipToBodyBrace(masked: String, from: Int): Int {
        var i = from
        var depth = 0
        while (i < masked.length) {
            when (masked[i]) {
                '<', '(', '[' -> depth++
                '>', ')', ']' -> if (depth > 0) depth--
                '{' -> if (depth == 0) return i
                '}' -> if (depth == 0) return -1
                '\n' -> if (depth == 0) {
                    val next = skipWs(masked, i + 1)
                    if (next >= masked.length) return -1
                    val wEnd = readIdent(masked, next)
                    val w = masked.substring(next, wEnd)
                    if (w in setOf("fun", "val", "var", "class", "interface", "object", "typealias", "enum") ||
                        w in MODIFIERS ||
                        masked[next] == '@' ||
                        masked[next] == '}'
                    ) {
                        return -1
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun parseEnumEntries(
        source: String,
        masked: String,
        from: Int,
        enumDecl: ApiDeclaration,
        origin: (Int) -> Origin,
        out: MutableList<ApiDeclaration>,
    ): Int {
        var i = from
        // Entries are identifiers (optionally with args / anonymous body)
        // separated by commas, terminated by ';' or the closing brace.
        while (i < masked.length) {
            i = skipWs(masked, i)
            if (i >= masked.length || masked[i] == '}' || masked[i] == ';') {
                return if (i < masked.length && masked[i] == ';') i + 1 else i
            }
            if (masked[i] == '@') {
                val ann = readAnnotation(source, masked, i)
                i = ann?.second ?: i + 1
                continue
            }
            val nameEnd = readIdent(masked, i)
            val name = masked.substring(i, nameEnd).trim('`')
            if (name.isEmpty() ||
                name in MODIFIERS ||
                name in setOf("fun", "val", "var", "class", "object", "constructor", "init", "companion")
            ) {
                return i
            }
            out += ApiDeclaration(
                kind = DeclKind.ENUM_ENTRY,
                name = name,
                owner = enumDecl.qualifiedName,
                origin = origin(i),
            )
            i = skipWs(masked, nameEnd)
            if (i < masked.length && masked[i] == '(') {
                val close = matchingBracket(masked, i)
                if (close > i) i = close + 1
            }
            i = skipWs(masked, i)
            if (i < masked.length && masked[i] == '{') {
                val close = matchingBracket(masked, i)
                if (close > i) i = close + 1
            }
            i = skipWs(masked, i)
            if (i < masked.length && masked[i] == ',') {
                i++
                continue
            }
            if (i < masked.length && masked[i] == ';') return i + 1
            return i
        }
        return i
    }

    private fun parseFunction(
        source: String,
        masked: String,
        at: Int,
        pkg: String,
        owner: String,
        annotations: List<ApiAnnotation>,
        modifiers: Set<String>,
        visibility: Visibility,
        deprecation: Deprecation?,
        doc: String,
        origin: (Int) -> Origin,
    ): Parsed? {
        var i = skipWs(masked, readIdent(masked, at)) // past `fun`
        // `fun interface Foo` is a type, not a function.
        if (masked.startsWith("interface", i) && !masked.getOrNull(i + 9).let { it?.isLetterOrDigit() == true }) {
            return parseType(
                source,
                masked,
                i,
                "interface",
                pkg,
                owner,
                annotations,
                modifiers,
                visibility,
                deprecation,
                doc,
                origin,
            )
        }
        val typeParams = readTypeParams(masked, i)
        val typeParamNames = typeParams?.first ?: emptyList()
        if (typeParams != null) i = skipWs(masked, typeParams.second)
        // Receiver + name: everything up to the parameter '(' at depth 0,
        // e.g. `Modifier.padding`, `List<T>.first`, plain `Button`.
        val paren = findParamsParen(masked, i) ?: return null
        val head = masked.substring(i, paren).trim()
        if (head.isEmpty()) return null // anonymous fun: not API
        val (receiver, name) = splitReceiver(head)
        if (name.isEmpty()) return null
        val params = readParams(source, masked, paren) ?: return null
        i = params.second
        var returnType = ApiType.UNIT
        var probe = skipWs(masked, i)
        if (probe < masked.length && masked[probe] == ':') {
            val end = returnTypeEnd(masked, probe + 1)
            returnType = ApiType(masked.substring(probe + 1, end).trim())
            i = end
        }
        val decl = ApiDeclaration(
            kind = DeclKind.FUNCTION, name = name,
            namespace = if (owner.isEmpty()) pkg else "", owner = owner,
            receiver = receiver, params = params.first, returnType = returnType,
            typeParameters = typeParamNames, annotations = annotations,
            visibility = visibility, modifiers = modifiers,
            deprecation = deprecation, origin = origin(at), doc = doc,
        )
        return Parsed(decl, skipBodyOrLine(masked, i))
    }

    private fun findParamsParen(masked: String, from: Int): Int? {
        var depth = 0
        var i = from
        while (i < masked.length) {
            when (masked[i]) {
                '<', '[' -> depth++
                '>', ']' -> if (depth > 0) depth--
                '(' -> if (depth == 0) return i
                '{', '}', '\n', '=' -> if (depth == 0) return null
            }
            i++
        }
        return null
    }

    private fun splitReceiver(head: String): Pair<String, String> {
        var depth = 0
        var lastDot = -1
        for (i in head.indices) {
            when (head[i]) {
                '<', '(', '[' -> depth++
                '>', ')', ']' -> if (depth > 0) depth--
                '.' -> if (depth == 0) lastDot = i
            }
        }
        return if (lastDot < 0) {
            "" to head.trim().trim('`')
        } else {
            head.substring(0, lastDot).trim() to head.substring(lastDot + 1).trim().trim('`')
        }
    }

    private fun returnTypeEnd(masked: String, from: Int): Int {
        var depth = 0
        var i = from
        while (i < masked.length) {
            when (masked[i]) {
                '<', '(', '[' -> depth++
                '>', ')', ']' -> if (depth > 0) depth--
                '{', '=', '\n' -> if (depth == 0) return i
                '}' -> if (depth == 0) return i
            }
            i++
        }
        return i
    }

    private fun parseProperty(
        source: String,
        masked: String,
        at: Int,
        pkg: String,
        owner: String,
        annotations: List<ApiAnnotation>,
        modifiers: Set<String>,
        visibility: Visibility,
        deprecation: Deprecation?,
        doc: String,
        origin: (Int) -> Origin,
    ): Parsed? {
        var i = skipWs(masked, readIdent(masked, at))
        val typeParams = readTypeParams(masked, i)
        if (typeParams != null) i = skipWs(masked, typeParams.second)
        // Head up to ':' (typed) or '=' / 'by' / newline (inferred).
        var depth = 0
        var j = i
        var colon = -1
        while (j < masked.length) {
            when (masked[j]) {
                '<', '(', '[' -> depth++
                '>', ')', ']' -> if (depth > 0) depth--
                ':' -> if (depth == 0) {
                    colon = j
                    break
                }
                '=', '\n', '{', '}' -> if (depth == 0) break
            }
            j++
        }
        val headEnd = if (colon >= 0) colon else j
        val head = masked.substring(i, headEnd).trim()
        if (head.isEmpty() || head.startsWith("(")) return null // destructuring: not API
        val (receiver, name) = splitReceiver(head)
        if (name.isEmpty()) return null
        var type = ApiType.UNKNOWN
        var next = headEnd
        if (colon >= 0) {
            val end = returnTypeEnd(masked, colon + 1)
            type = ApiType(masked.substring(colon + 1, end).trim())
            next = end
        }
        val decl = ApiDeclaration(
            kind = DeclKind.PROPERTY, name = name,
            namespace = if (owner.isEmpty()) pkg else "", owner = owner,
            receiver = receiver, returnType = type,
            typeParameters = typeParams?.first ?: emptyList(),
            annotations = annotations, visibility = visibility,
            modifiers = modifiers, deprecation = deprecation,
            origin = origin(at), doc = doc,
        )
        return Parsed(decl, skipBodyOrLine(masked, next))
    }

    private fun parseTypealias(
        source: String,
        masked: String,
        at: Int,
        pkg: String,
        owner: String,
        annotations: List<ApiAnnotation>,
        visibility: Visibility,
        deprecation: Deprecation?,
        origin: (Int) -> Origin,
    ): Parsed? {
        var i = skipWs(masked, readIdent(masked, at))
        val nameEnd = readIdent(masked, i)
        val name = masked.substring(i, nameEnd).trim('`')
        if (name.isEmpty()) return null
        i = nameEnd
        val typeParams = readTypeParams(masked, i)
        if (typeParams != null) i = typeParams.second
        var target = ApiType.UNKNOWN
        val probe = skipWs(masked, i)
        if (probe < masked.length && masked[probe] == '=') {
            val end = returnTypeEnd(masked, probe + 1)
            target = ApiType(masked.substring(probe + 1, end).trim())
            i = end
        }
        val decl = ApiDeclaration(
            kind = DeclKind.TYPEALIAS, name = name,
            namespace = if (owner.isEmpty()) pkg else "", owner = owner,
            returnType = target, typeParameters = typeParams?.first ?: emptyList(),
            annotations = annotations, visibility = visibility,
            deprecation = deprecation, origin = origin(at),
        )
        return Parsed(decl, skipBodyOrLine(masked, i))
    }

    private fun parseSecondaryConstructor(
        source: String,
        masked: String,
        at: Int,
        owner: String,
        annotations: List<ApiAnnotation>,
        visibility: Visibility,
        deprecation: Deprecation?,
        origin: (Int) -> Origin,
    ): Parsed? {
        val i = skipWs(masked, readIdent(masked, at))
        val params = readParams(source, masked, i) ?: return null
        val decl = ApiDeclaration(
            kind = DeclKind.CONSTRUCTOR,
            name = owner.substringAfterLast('.'),
            owner = owner,
            params = params.first,
            annotations = annotations,
            visibility = visibility,
            deprecation = deprecation,
            origin = origin(at),
        )
        return Parsed(decl, skipBodyOrLine(masked, params.second))
    }

    /**
     * Skips a declaration body: a `{...}` block, an `= expression` (to end of
     * line plus `.`-/operator-continuation lines), a `by delegate`, or
     * accessor blocks. Returns where scanning resumes.
     */
    private fun skipBodyOrLine(masked: String, from: Int): Int {
        var i = from
        while (i < masked.length) {
            val c = masked[i]
            when {
                c == '{' -> {
                    val close = matchingBracket(masked, i)
                    return if (close > i) close + 1 else masked.length
                }
                c == '=' || masked.startsWith("by ", i) -> {
                    // Expression/delegate body: consume lines while the next
                    // line continues the expression (starts with '.' or an
                    // operator) or brackets are unbalanced.
                    var j = i
                    var depth = 0
                    while (j < masked.length) {
                        when (masked[j]) {
                            '(', '[', '{', '<' -> depth++
                            '}' -> if (depth == 0) return j else depth--
                            ')', ']', '>' -> if (depth > 0) depth--
                            '\n' -> if (depth == 0) {
                                val next = skipWs(masked, j + 1)
                                val cont = next < masked.length &&
                                    (masked[next] == '.' || masked[next] in "+-*/%&|?:")
                                if (!cont) return j + 1
                            }
                        }
                        j++
                    }
                    return j
                }
                c == '\n' -> {
                    val next = skipWs(masked, i + 1)
                    if (next < masked.length && masked[next] == '{') {
                        i = next
                        continue
                    }
                    // Accessors on following lines belong to the property.
                    val wEnd = readIdent(masked, next)
                    val w = masked.substring(next, wEnd)
                    if (w == "get" || w == "set") {
                        i = skipBodyOrLine(masked, wEnd)
                        continue
                    }
                    return i + 1
                }
                c == '}' -> return i
                else -> i++
            }
        }
        return i
    }
}

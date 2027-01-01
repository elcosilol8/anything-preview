package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic

/** A source failure that becomes a [Diagnostic]; never escapes the session. */
internal class QmlSourceException(val diagnostic: Diagnostic) : Exception(diagnostic.message)

/**
 * Deterministic work budget: every charge is a pure function of the source,
 * so the same source always costs the same steps on any machine. Exceeding
 * the budget aborts with `qml.budget-exceeded` instead of hanging the host.
 */
internal class StepBudget(private val maxSteps: Long) {
    var steps: Long = 0L
        private set

    fun charge(amount: Long) {
        steps += amount
        if (steps > maxSteps) {
            throw QmlSourceException(
                Diagnostic.error(
                    code = "qml.budget-exceeded",
                    message = "QML evaluation exceeded its budget of $maxSteps steps",
                    frontendId = QML_FRONTEND_ID,
                ),
            )
        }
    }
}

internal const val QML_FRONTEND_ID: String = "qml"

/** Hard nesting cap, independent of the step budget, so recursion stays bounded. */
internal const val MAX_DEPTH: Int = 100

private const val CHARS_PER_STEP: Long = 16L
private const val OBJECT_COST: Long = 2L

/** Grouped properties flattened to dotted assignments (`anchors { fill: parent }`). */
private val GROUPED_PROPERTIES: Set<String> = setOf("anchors", "font", "border")

private val DECLARATION_STARTERS: Set<String> =
    setOf("property", "signal", "function", "enum", "readonly", "default", "required")

/**
 * Bounded QML parser written for this frontend (no external code, no
 * JavaScript engine): imports/pragmas, one root object, nested objects,
 * literal/identifier/array/object-literal values, grouped and attached
 * properties, declarations and signal handlers. Bindings, calls, operators
 * and script blocks are captured as raw text — declared, never executed
 * or evaluated. Malformed input fails with one `qml.parse-error`
 * diagnostic carrying the source span.
 */
internal class QmlParser(source: String, sourceName: String?, private val budget: StepBudget) {
    private val scanner: QmlScanner = QmlScanner(source, sourceName)

    fun parseDocument(): QmlDocument {
        // Scanning cost is charged up front, proportional to input size, so a
        // huge document cannot burn unbounded time before the budget trips.
        budget.charge(scanner.source.length / CHARS_PER_STEP + 1L)
        if (scanner.peek() == '\uFEFF') scanner.advance()
        val imports = mutableListOf<String>()
        while (true) {
            scanner.skipSeparators()
            val chain = scanner.lookaheadChain().first
            if (chain.size != 1 || chain.single() !in setOf("import", "pragma")) break
            val start = scanner.mark()
            while (scanner.peek() != null && scanner.peek() != '\n') scanner.advance()
            imports += scanner.source.substring(start.pos, scanner.pos).trim()
        }
        scanner.skipSeparators()
        if (scanner.peek() == null) scanner.fail("empty QML document: expected a root object")
        val root = parseObject(depth = 0)
        scanner.skipSeparators()
        if (scanner.peek() != null) scanner.fail("trailing content after the root QML object")
        return QmlDocument(imports, root)
    }

    private fun parseObject(depth: Int): QmlObject {
        if (depth > MAX_DEPTH) scanner.fail("QML objects nested deeper than $MAX_DEPTH levels")
        budget.charge(OBJECT_COST)
        val start = scanner.mark()
        val chain = scanner.readChain()
        if (chain.isEmpty()) scanner.fail("expected a QML type name")
        scanner.skipSpace(includeNewlines = true)
        scanner.expect('{', "expected '{' after type ${chain.joinToString(".")}")
        val members = parseMembers(depth, prefix = null)
        scanner.expect('}', "unterminated QML object ${chain.last()}")
        return QmlObject(chain.last(), chain.joinToString("."), members, scanner.spanFrom(start))
    }

    private fun parseMembers(depth: Int, prefix: String?): List<QmlMember> {
        val members = mutableListOf<QmlMember>()
        while (true) {
            scanner.skipSeparators()
            val next = scanner.peek()
            if (next == null) scanner.fail("unterminated QML object body")
            if (next == '}') break
            budget.charge(1L)
            for (member in parseMember(depth)) {
                members += if (prefix != null && member is QmlMember.Assignment) {
                    member.copy(name = "$prefix.${member.name}")
                } else {
                    member
                }
            }
        }
        return members
    }

    private fun parseMember(depth: Int): List<QmlMember> {
        val start = scanner.mark()
        val (chain, next) = scanner.lookaheadChain()
        if (chain.isEmpty()) scanner.fail("expected a property, handler or child object")
        return when {
            chain.first() in DECLARATION_STARTERS && next != ':' && next != '{' ->
                listOf(parseDeclaration(start))

            next == '{' && chain.size == 1 && chain.single() in GROUPED_PROPERTIES -> {
                scanner.readChain()
                scanner.skipSpace(includeNewlines = true)
                scanner.expect('{', "expected '{' after grouped property ${chain.single()}")
                val inner = parseMembers(depth + 1, prefix = chain.single())
                scanner.expect('}', "unterminated grouped property ${chain.single()}")
                inner
            }

            next == '{' -> {
                val child = parseObject(depth + 1)
                listOf(QmlMember.Child(child, child.span))
            }

            next == ':' -> {
                scanner.readChain()
                scanner.skipSpace(includeNewlines = false)
                scanner.expect(':', "expected ':' after ${chain.joinToString(".")}")
                scanner.skipSpace(includeNewlines = true)
                val name = chain.joinToString(".")
                val valueChain = scanner.lookaheadChain()
                val objectValue = valueChain.second == '{' &&
                    valueChain.first.firstOrNull()?.firstOrNull()?.isUpperCase() == true
                if (objectValue && !isHandler(chain)) {
                    val child = parseObject(depth + 1)
                    listOf(QmlMember.Child(child, scanner.spanFrom(start), propertyName = name))
                } else if (isHandler(chain)) {
                    val body = if (scanner.peek() == '{') scanner.captureBalanced() else scanner.captureRawRest().trim()
                    if (body.isEmpty()) scanner.fail("expected a handler body after $name:", start)
                    listOf(QmlMember.Handler(name, body, scanner.spanFrom(start)))
                } else {
                    listOf(QmlMember.Assignment(name, parseValue(depth), scanner.spanFrom(start)))
                }
            }

            else -> scanner.fail("expected ':' or '{' after ${chain.joinToString(".")}", start)
        }
    }

    private fun isHandler(chain: List<String>): Boolean {
        val last = chain.last()
        return last.length > 2 && last.startsWith("on") && last[2].isUpperCase()
    }

    private fun parseDeclaration(start: QmlMark): QmlMember.Declaration {
        while (scanner.lookaheadChain().first.singleOrNull() in setOf("readonly", "default", "required")) {
            scanner.readChain()
            scanner.skipSpace(includeNewlines = false)
        }
        val kind = scanner.readIdent()
        return when (kind) {
            "function", "signal" -> {
                scanner.skipSpace(includeNewlines = false)
                val name = scanner.readIdent()
                scanner.skipSpace(includeNewlines = false)
                val params = if (scanner.peek() == '(') scanner.captureBalanced() else ""
                scanner.skipSpace(includeNewlines = true)
                val body = if (kind == "function" && scanner.peek() == '{') scanner.captureBalanced() else ""
                QmlMember.Declaration(kind, name, null, params + body, scanner.spanFrom(start))
            }

            "enum" -> {
                scanner.skipSpace(includeNewlines = false)
                val name = scanner.readIdent()
                scanner.skipSpace(includeNewlines = true)
                val body = if (scanner.peek() == '{') scanner.captureBalanced() else ""
                QmlMember.Declaration(kind, name, null, body, scanner.spanFrom(start))
            }

            else -> parsePropertyDeclaration(start)
        }
    }

    private fun parsePropertyDeclaration(start: QmlMark): QmlMember.Declaration {
        scanner.skipSpace(includeNewlines = false)
        val first = scanner.readIdent()
        scanner.skipSpace(includeNewlines = false)
        var type = ""
        var name = first
        if (scanner.peek() == '<') {
            scanner.captureBalanced()
            scanner.skipSpace(includeNewlines = false)
            type = first
            name = scanner.readIdent()
        } else if (scanner.peek()?.let { isIdentStart(it) } == true) {
            type = first
            name = scanner.readIdent()
        }
        scanner.skipSpace(includeNewlines = false)
        val value = if (scanner.peek() == ':') {
            scanner.advance()
            scanner.skipSpace(includeNewlines = true)
            parseValue(depth = 0)
        } else {
            null
        }
        return QmlMember.Declaration("property", name, value, type, scanner.spanFrom(start))
    }

    private fun parseValue(depth: Int): QmlValue {
        if (depth > MAX_DEPTH) scanner.fail("QML values nested deeper than $MAX_DEPTH levels")
        budget.charge(1L)
        val start = scanner.mark()
        val first = scanner.peek() ?: scanner.fail("expected a value", start)
        val word = scanner.lookaheadChain().first.singleOrNull()
        val scriptLed = first in setOf('!', '~', '/') ||
            (first in setOf('-', '+') && scanner.peek(1)?.isDigit() != true) ||
            word in setOf("typeof", "new", "function", "return")
        if (scriptLed) return QmlValue.Expression(scanner.captureRawRest().trim(), scanner.spanFrom(start))
        val primary = parsePrimary(depth, start)
        scanner.skipSpace(includeNewlines = false)
        val operator = scanner.peek()
        val hasOperator = operator != null && operator in OPERATOR_STARTS
        return if (hasOperator) {
            val raw = scanner.source.substring(start.pos, scanner.pos) + scanner.captureRawRest()
            QmlValue.Expression(raw.trim(), scanner.spanFrom(start))
        } else {
            primary
        }
    }

    private fun parsePrimary(depth: Int, start: QmlMark): QmlValue {
        val first = scanner.peek() ?: scanner.fail("expected a value", start)
        return when {
            first == '"' || first == '\'' || first == '`' ->
                QmlValue.Str(scanner.readString(), scanner.spanFrom(start))

            first.isDigit() ||
                (first == '.' && scanner.peek(1)?.isDigit() == true) ||
                (first == '-' && scanner.peek(1)?.isDigit() == true) -> readNumber(start)

            first == '(' -> QmlValue.Expression(scanner.captureBalanced(), scanner.spanFrom(start))
            first == '[' -> parseArray(depth, start)
            first == '{' -> parseBracedValue(depth, start)
            isIdentStart(first) -> parseIdentifierValue(start)
            else -> scanner.fail("unexpected character '$first' in QML value", start)
        }
    }

    private fun parseIdentifierValue(start: QmlMark): QmlValue {
        val chain = scanner.readChain()
        scanner.skipSpace(includeNewlines = false)
        return when {
            scanner.peek() == '(' && chain.last() in setOf("qsTr", "qsTranslate") ->
                parseTranslatedString(start)

            scanner.peek() == '(' -> {
                scanner.captureBalanced()
                QmlValue.Expression(scanner.source.substring(start.pos, scanner.pos).trim(), scanner.spanFrom(start))
            }

            chain == listOf("true") -> QmlValue.Bool(true, scanner.spanFrom(start))
            chain == listOf("false") -> QmlValue.Bool(false, scanner.spanFrom(start))
            chain == listOf("null") || chain == listOf("undefined") -> QmlValue.Null(scanner.spanFrom(start))
            else -> QmlValue.Ident(chain, scanner.spanFrom(start))
        }
    }

    /** `qsTr("text")` / `qsTranslate("context", "text")`: the literal, untranslated. */
    private fun parseTranslatedString(start: QmlMark): QmlValue {
        scanner.expect('(', "expected '(' after qsTr")
        val strings = mutableListOf<String>()
        var literal = true
        while (true) {
            scanner.skipSpace(includeNewlines = true)
            val next = scanner.peek()
            if (next == ')') {
                scanner.advance()
                break
            }
            if (next == null) scanner.fail("unterminated qsTr call", start)
            if (next == '"' || next == '\'') strings += scanner.readString() else literal = false
            if (!literal) break
            scanner.skipSpace(includeNewlines = true)
            if (scanner.peek() == ',') scanner.advance()
        }
        if (!literal || strings.isEmpty()) {
            // Non-literal argument: re-capture the rest of the call as raw.
            scanner.captureRawRest()
            return QmlValue.Expression(scanner.source.substring(start.pos, scanner.pos).trim(), scanner.spanFrom(start))
        }
        return QmlValue.Str(strings.last(), scanner.spanFrom(start))
    }

    private fun parseArray(depth: Int, start: QmlMark): QmlValue {
        scanner.expect('[', "expected '['")
        val items = mutableListOf<QmlValue>()
        while (true) {
            scanner.skipArraySeparators()
            val next = scanner.peek() ?: scanner.fail("unterminated QML array", start)
            if (next == ']') {
                scanner.advance()
                break
            }
            val (chain, after) = scanner.lookaheadChain()
            val childObject = after == '{' && chain.firstOrNull()?.firstOrNull()?.isUpperCase() == true
            items += if (childObject) {
                val node = parseObject(depth + 1)
                QmlValue.ChildObject(node, node.span)
            } else {
                parseValue(depth + 1)
            }
        }
        return QmlValue.ArrayVal(items, scanner.spanFrom(start))
    }

    private fun parseBracedValue(depth: Int, start: QmlMark): QmlValue {
        if (!looksLikeObjectLiteral()) return QmlValue.Script(scanner.captureBalanced(), scanner.spanFrom(start))
        scanner.expect('{', "expected '{'")
        val entries = LinkedHashMap<String, QmlValue>()
        while (true) {
            scanner.skipArraySeparators()
            val next = scanner.peek() ?: scanner.fail("unterminated QML object literal", start)
            if (next == '}') {
                scanner.advance()
                break
            }
            val key = if (next == '"' || next == '\'') scanner.readString() else scanner.readIdent()
            scanner.skipSpace(includeNewlines = false)
            scanner.expect(':', "expected ':' after object literal key $key")
            scanner.skipSpace(includeNewlines = true)
            entries[key] = parseValue(depth + 1)
        }
        return QmlValue.ObjectVal(entries, scanner.spanFrom(start))
    }

    /** `{ key: ... }` / `{}` is an object literal; anything else is a script block. */
    private fun looksLikeObjectLiteral(): Boolean {
        val saved = scanner.mark()
        scanner.advance()
        scanner.skipSpace(includeNewlines = true)
        val next = scanner.peek()
        val result = when {
            next == '}' -> true
            next == '"' || next == '\'' -> {
                scanner.readString()
                scanner.skipSpace(includeNewlines = false)
                scanner.peek() == ':'
            }

            next != null && isIdentStart(next) -> {
                scanner.readIdent()
                scanner.skipSpace(includeNewlines = false)
                scanner.peek() == ':'
            }

            else -> false
        }
        scanner.restore(saved)
        return result
    }

    private fun readNumber(start: QmlMark): QmlValue {
        if (scanner.peek() == '0' && (scanner.peek(1) == 'x' || scanner.peek(1) == 'X')) {
            scanner.advance()
            scanner.advance()
            val hexStart = scanner.pos
            while (scanner.peek()?.digitToIntOrNull(16) != null) scanner.advance()
            val value = scanner.source.substring(hexStart, scanner.pos).toLongOrNull(16)?.toDouble()
            if (value == null) scanner.fail("invalid hexadecimal number", start)
            return QmlValue.Num(value, scanner.spanFrom(start))
        }
        while (true) {
            val char = scanner.peek() ?: break
            val previous = scanner.source.getOrNull(scanner.pos - 1)
            val exponentSign = (char == '+' || char == '-') && (previous == 'e' || previous == 'E')
            val numberChar = char.isDigit() ||
                char in ".eE" ||
                exponentSign ||
                (char == '-' && scanner.pos == start.pos)
            if (numberChar) scanner.advance() else break
        }
        val text = scanner.source.substring(start.pos, scanner.pos)
        val value = text.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (value == null) scanner.fail("invalid number '$text'", start)
        return QmlValue.Num(value, scanner.spanFrom(start))
    }

    private companion object {
        val OPERATOR_STARTS: Set<Char> =
            setOf('+', '-', '*', '/', '%', '<', '>', '=', '!', '&', '|', '?', '^', '~', '.', '[')
    }
}

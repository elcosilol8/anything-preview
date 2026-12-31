package dev.rotalexdev.anything.preview.engine.lang

/** Source position carried by every token and AST node of the engine language. */
public data class LangSpan(
    public val file: String,
    public val line: Int,
    public val column: Int,
    public val offset: Int,
) {
    override fun toString(): String = "$file:$line:$column"

    public companion object {
        public val NONE: LangSpan = LangSpan("<none>", 0, 0, 0)
    }
}

public enum class TokenKind {
    IDENT,
    INT,
    LONG,
    DOUBLE,
    FLOAT,
    CHAR,
    STRING,
    KEYWORD,
    SYMBOL,
    NEWLINE,
    EOF,
}

/**
 * One lexical token. String tokens keep their template segments raw in
 * [parts]; the parser sub-parses embedded expressions so the lexer never
 * needs a mode stack for `${ ... }` nesting.
 */
public data class Token(
    public val kind: TokenKind,
    public val text: String,
    public val span: LangSpan,
    public val parts: List<StringPart> = emptyList(),
) {
    public fun isSymbol(symbol: String): Boolean = kind == TokenKind.SYMBOL && text == symbol

    public fun isKeyword(word: String): Boolean = kind == TokenKind.KEYWORD && text == word
}

public sealed interface StringPart {
    public data class Text(public val value: String) : StringPart

    /** `$name` — a plain identifier reference. */
    public data class Ref(public val name: String) : StringPart

    /** `${ expr }` — raw source, parsed by the parser with its own lexer. */
    public data class Embedded(public val source: String) : StringPart
}

public class LangParseException(message: String, public val span: LangSpan) : RuntimeException("$span: $message")

public class LangRuntimeException(message: String, public val span: LangSpan = LangSpan.NONE) :
    RuntimeException(if (span == LangSpan.NONE) message else "$span: $message")

/** Thrown by interpreted `throw`; carries the interpreted exception value. */
public class LangThrow(public val value: Value, span: LangSpan) : RuntimeException("uncaught throw at $span")

internal val HARD_KEYWORDS: Set<String> = setOf(
    "as", "break", "class", "continue", "do", "else", "false", "for", "fun",
    "if", "in", "interface", "is", "null", "object", "package", "return",
    "super", "this", "throw", "true", "try", "typealias", "typeof", "val",
    "var", "when", "while",
)

internal val SOFT_KEYWORDS: Set<String> = setOf(
    "abstract", "actual", "annotation", "by", "catch", "companion", "const",
    "constructor", "crossinline", "data", "delegate", "dynamic", "enum",
    "expect", "external", "field", "file", "final", "finally", "get",
    "import", "infix", "init", "inline", "inner", "internal", "it", "lateinit",
    "noinline", "open", "operator", "out", "override", "private", "protected",
    "public", "reified", "sealed", "set", "suspend", "tailrec", "value",
    "vararg", "where",
)

package dev.rotalexdev.anything.preview.platform.expansion.completion.context

/*
 * Completion context classification from raw document text.
 *
 * The classifier scans backwards from the caret to decide whether the user
 * is inside a string, comment, tag, attribute value, import, annotation
 * or plain code, so contributors can offer the right catalog.
 */

import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CompletionRequest

/** Where the caret sits, syntactically. */
public enum class ContextKind {
    CODE,
    STRING,
    CHAR_LITERAL,
    LINE_COMMENT,
    BLOCK_COMMENT,
    IMPORT,
    PACKAGE_DECLARATION,
    ANNOTATION,
    TAG_NAME,
    ATTRIBUTE_NAME,
    ATTRIBUTE_VALUE,
    GENERIC_ARGUMENT,
    MEMBER_ACCESS,
    ANNOTATION_ARGUMENT,
    RESOURCE_REFERENCE,
    FILE_PATH,
    NUMBER,
    KEYWORD_POSITION,
}

/** Classification result with the evidence used. */
public data class ClassifiedContext(
    public val kind: ContextKind,
    public val prefix: String,
    public val qualifier: String,
    public val evidence: String,
) {
    public fun isCodeLike(): Boolean = kind == ContextKind.CODE ||
        kind == ContextKind.MEMBER_ACCESS ||
        kind == ContextKind.GENERIC_ARGUMENT ||
        kind == ContextKind.KEYWORD_POSITION

    public fun summary(): String =
        kind.name + " prefix='" + prefix + "' qualifier='" + qualifier + "' (" + evidence + ")"
}

/** Backwards-scanning context classifier. Pure and deterministic. */
public object ContextClassifier {
    public fun classify(request: CompletionRequest): ClassifiedContext {
        val text = request.text
        val offset = request.offset
        val prefix = request.prefix()
        val before = text.substring(0, offset - prefix.length)
        val line = request.linePrefix()
        return when {
            inLineComment(line) ->
                ClassifiedContext(ContextKind.LINE_COMMENT, prefix, "", "line comment")
            inBlockComment(before) ->
                ClassifiedContext(ContextKind.BLOCK_COMMENT, prefix, "", "block comment")
            inString(before) ->
                ClassifiedContext(ContextKind.STRING, prefix, "", "string literal")
            inCharLiteral(before) ->
                ClassifiedContext(ContextKind.CHAR_LITERAL, prefix, "", "char literal")
            line.trimStart().startsWith("import ") ->
                ClassifiedContext(ContextKind.IMPORT, prefix, qualifierOf(before), "import line")
            line.trimStart().startsWith("package ") ->
                ClassifiedContext(ContextKind.PACKAGE_DECLARATION, prefix, "", "package line")
            isResourceReference(before) ->
                ClassifiedContext(ContextKind.RESOURCE_REFERENCE, prefix, "", "@type/name")
            isAttributeValue(before) ->
                ClassifiedContext(ContextKind.ATTRIBUTE_VALUE, prefix, attributeName(before), "attr value")
            isAttributeName(before) ->
                ClassifiedContext(ContextKind.ATTRIBUTE_NAME, prefix, tagName(before), "attr name")
            isTagName(before) ->
                ClassifiedContext(ContextKind.TAG_NAME, prefix, "", "tag name")
            before.trimEnd().endsWith("@") ->
                ClassifiedContext(ContextKind.ANNOTATION, prefix, "", "after @")
            before.trimEnd().endsWith(".") ->
                ClassifiedContext(ContextKind.MEMBER_ACCESS, prefix, qualifierOf(before), "after dot")
            before.trimEnd().endsWith("<") ->
                ClassifiedContext(ContextKind.GENERIC_ARGUMENT, prefix, "", "after <")
            prefix.isNotEmpty() && prefix.all { it.isDigit() } ->
                ClassifiedContext(ContextKind.NUMBER, prefix, "", "numeric prefix")
            else -> ClassifiedContext(ContextKind.CODE, prefix, "", "plain code")
        }
    }

    private fun inLineComment(line: String): Boolean {
        var inString = false
        var i = 0
        while (i < line.length - 1) {
            val ch = line[i]
            if (ch == '"' && (i == 0 || line[i - 1] != '\\')) inString = !inString
            if (!inString && ch == '/' && line[i + 1] == '/') return true
            i++
        }
        return false
    }

    private fun inBlockComment(before: String): Boolean {
        val open = before.lastIndexOf("/*")
        val close = before.lastIndexOf("*/")
        return open > close
    }

    private fun inString(before: String): Boolean {
        var count = 0
        var i = 0
        while (i < before.length) {
            val ch = before[i]
            if (ch == '\n') count = 0
            if (ch == '"' && (i == 0 || before[i - 1] != '\\')) count++
            i++
        }
        return count % 2 == 1
    }

    private fun inCharLiteral(before: String): Boolean {
        val line = before.substringAfterLast('\n')
        val quotes = line.count { it == '\'' }
        return quotes % 2 == 1 && line.contains('=')
    }

    private fun isResourceReference(before: String): Boolean {
        val tail = before.takeLast(40)
        return tail.contains("@") &&
            tail.substringAfterLast('@')
                .all { it.isLetterOrDigit() || it == '_' || it == '/' || it == '+' }
    }

    private fun isAttributeValue(before: String): Boolean {
        val openTag = before.lastIndexOf('<')
        val closeTag = before.lastIndexOf('>')
        if (openTag <= closeTag) return false
        val inside = before.substring(openTag)
        val equals = inside.lastIndexOf('=')
        if (equals < 0) return false
        val afterEquals = inside.substring(equals + 1).trimStart()
        return afterEquals.startsWith("\"") &&
            afterEquals.count { it == '"' } % 2 == 1
    }

    private fun isAttributeName(before: String): Boolean {
        val openTag = before.lastIndexOf('<')
        val closeTag = before.lastIndexOf('>')
        if (openTag <= closeTag) return false
        val inside = before.substring(openTag)
        return inside.contains(' ') && !inside.contains('=')
    }

    private fun isTagName(before: String): Boolean {
        val trimmed = before.trimEnd()
        if (trimmed.endsWith("<") || trimmed.endsWith("</")) return true
        val openTag = before.lastIndexOf('<')
        val closeTag = before.lastIndexOf('>')
        if (openTag <= closeTag) return false
        val inside = before.substring(openTag + 1)
        return inside.isNotEmpty() && inside.none { it == ' ' || it == '=' }
    }

    private fun tagName(before: String): String {
        val openTag = before.lastIndexOf('<')
        if (openTag < 0) return ""
        return before.substring(openTag + 1)
            .trimStart('/')
            .takeWhile { it.isLetterOrDigit() || it == '.' || it == '_' }
    }

    private fun attributeName(before: String): String {
        val equals = before.lastIndexOf('=')
        if (equals < 0) return ""
        return before.substring(0, equals).trimEnd()
            .takeLastWhile { it.isLetterOrDigit() || it == ':' || it == '_' || it == '-' }
    }

    private fun qualifierOf(before: String): String {
        val trimmed = before.trimEnd().removeSuffix(".")
        return trimmed.takeLastWhile {
            it.isLetterOrDigit() || it == '_' || it == '.' || it == '$'
        }
    }
}

/**
 * Context rule StringContext: inside a string literal offer snippets and resources only.
 * Matches classified contexts of kind STRING.
 */
public object StringContextRule {
    public val kind: ContextKind = ContextKind.STRING

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": inside a string literal offer snippets and resources only"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule CommentContext: inside comments offer words and tags.
 * Matches classified contexts of kind LINE_COMMENT.
 */
public object CommentContextRule {
    public val kind: ContextKind = ContextKind.LINE_COMMENT

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": inside comments offer words and tags"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule ImportContext: imports offer packages and classes.
 * Matches classified contexts of kind IMPORT.
 */
public object ImportContextRule {
    public val kind: ContextKind = ContextKind.IMPORT

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": imports offer packages and classes"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule AnnotationContext: after @ offer annotations.
 * Matches classified contexts of kind ANNOTATION.
 */
public object AnnotationContextRule {
    public val kind: ContextKind = ContextKind.ANNOTATION

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": after @ offer annotations"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule TagContext: tag names offer elements.
 * Matches classified contexts of kind TAG_NAME.
 */
public object TagContextRule {
    public val kind: ContextKind = ContextKind.TAG_NAME

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": tag names offer elements"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule AttributeNameContext: attribute names offer attributes.
 * Matches classified contexts of kind ATTRIBUTE_NAME.
 */
public object AttributeNameContextRule {
    public val kind: ContextKind = ContextKind.ATTRIBUTE_NAME

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": attribute names offer attributes"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule AttributeValueContext: attribute values offer values and resources.
 * Matches classified contexts of kind ATTRIBUTE_VALUE.
 */
public object AttributeValueContextRule {
    public val kind: ContextKind = ContextKind.ATTRIBUTE_VALUE

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": attribute values offer values and resources"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule MemberContext: after a dot offer members of the qualifier.
 * Matches classified contexts of kind MEMBER_ACCESS.
 */
public object MemberContextRule {
    public val kind: ContextKind = ContextKind.MEMBER_ACCESS

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": after a dot offer members of the qualifier"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule GenericContext: generic arguments offer types.
 * Matches classified contexts of kind GENERIC_ARGUMENT.
 */
public object GenericContextRule {
    public val kind: ContextKind = ContextKind.GENERIC_ARGUMENT

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": generic arguments offer types"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

/**
 * Context rule ResourceContext: resource references offer resource names.
 * Matches classified contexts of kind RESOURCE_REFERENCE.
 */
public object ResourceContextRule {
    public val kind: ContextKind = ContextKind.RESOURCE_REFERENCE

    public fun matches(context: ClassifiedContext): Boolean = context.kind == kind

    public fun filter(contexts: List<ClassifiedContext>): List<ClassifiedContext> = contexts.filter { matches(it) }

    public fun describe(): String = kind.name + ": resource references offer resource names"

    public fun classify(request: CompletionRequest): Boolean = matches(ContextClassifier.classify(request))
}

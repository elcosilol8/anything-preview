package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan

internal const val HTML_FRONTEND_ID: String = "html"

/** Hard nesting cap, independent of the step budget, so tree walks stay bounded. */
internal const val MAX_DEPTH: Int = 100

/** Hard source-size cap in UTF-16 code units; larger input fails before scanning. */
internal const val MAX_SOURCE_CHARS: Int = 4_000_000

/** Attributes kept per element; extras are dropped with a warning, never silently. */
internal const val MAX_ATTRIBUTES: Int = 256

/** Diagnostics kept per evaluation; beyond this one truncation warning replaces the rest. */
internal const val MAX_DIAGNOSTICS: Int = 200

/** One attribute of a parsed element; [name] is lowercase, boolean attributes have value "". */
internal data class HtmlAttribute(val name: String, val value: String, val span: SourceSpan)

/** A parsed HTML node: an element or a run of character data (entities already decoded). */
internal sealed interface HtmlNode {
    val span: SourceSpan
}

/**
 * One parsed element. [tag] is lowercase. Children keep document order, text
 * runs included, so mixed content (`<p>Hola <b>mundo</b></p>`) survives parsing
 * and the converter decides how to flatten it.
 */
internal data class HtmlElement(
    val tag: String,
    val attributes: List<HtmlAttribute>,
    val children: List<HtmlNode>,
    override val span: SourceSpan,
) : HtmlNode {
    fun attribute(name: String): HtmlAttribute? = attributes.firstOrNull { it.name == name }

    fun attrValue(name: String): String? = attribute(name)?.value

    fun hasAttribute(name: String): Boolean = attribute(name) != null

    val elementChildren: List<HtmlElement> get() = children.filterIsInstance<HtmlElement>()

    /** Descendant character data, in document order, uncollapsed. */
    fun textContent(): String {
        val result = StringBuilder()
        fun walk(node: HtmlNode) {
            when (node) {
                is HtmlText -> result.append(node.text)
                is HtmlElement -> node.children.forEach(::walk)
            }
        }
        children.forEach(::walk)
        return result.toString()
    }
}

/** Character data directly inside an element, entities decoded, whitespace uncollapsed. */
internal data class HtmlText(val text: String, override val span: SourceSpan) : HtmlNode

/** A source failure that becomes a [Diagnostic]; never escapes the session. */
internal class HtmlSourceException(val diagnostic: Diagnostic) : Exception(diagnostic.message)

/**
 * Diagnostic collector with a hard cap: a hostile or broken document can
 * produce one warning per node, so past [MAX_DIAGNOSTICS] the sink keeps a
 * single `html.diagnostics-truncated` warning instead of an unbounded list.
 */
internal class DiagnosticSink {
    val diagnostics: MutableList<Diagnostic> = mutableListOf()
    private var truncated: Boolean = false

    fun add(diagnostic: Diagnostic) {
        if (diagnostics.size < MAX_DIAGNOSTICS) {
            diagnostics += diagnostic
        } else if (!truncated) {
            truncated = true
            diagnostics += Diagnostic.warning(
                code = "html.diagnostics-truncated",
                message = "more than $MAX_DIAGNOSTICS diagnostics; the rest were dropped",
                frontendId = HTML_FRONTEND_ID,
            )
        }
    }

    fun warning(code: String, message: String, span: SourceSpan? = null) {
        add(Diagnostic.warning(code = code, message = message, span = span, frontendId = HTML_FRONTEND_ID))
    }
}

/**
 * Deterministic work budget: every charge is a pure function of the source,
 * so the same source always costs the same steps on any machine. Exceeding
 * the budget aborts with `html.budget-exceeded` instead of hanging the host.
 */
internal class StepBudget(private val maxSteps: Long) {
    var steps: Long = 0L
        private set

    fun charge(amount: Long) {
        steps += amount
        if (steps > maxSteps) {
            throw HtmlSourceException(
                Diagnostic.error(
                    code = "html.budget-exceeded",
                    message = "HTML evaluation exceeded its budget of $maxSteps steps",
                    frontendId = HTML_FRONTEND_ID,
                ),
            )
        }
    }
}

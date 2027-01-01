package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan

/**
 * Typed value resolution for [QmlConverter]: literals and host inputs become
 * [PropValue]s; bindings and scripts are declared raw with a warning and
 * never evaluated or executed. Wrong-shaped literals warn
 * (`qml.invalid-value`) and stay raw, so one bad property never loses the
 * whole preview.
 */
internal class QmlValueResolver(
    private val inputs: Map<String, PropValue>,
    private val diagnostics: MutableList<Diagnostic>,
) {
    /** Typed value for a literal/input/enum/array/object; null for bindings/scripts. */
    fun resolve(value: QmlValue): PropValue? = when (value) {
        is QmlValue.Str -> PropValue.Str(value.value)
        is QmlValue.Num -> PropValue.Num(value.value)
        is QmlValue.Bool -> PropValue.Bool(value.value)
        is QmlValue.Null -> PropValue.Null
        is QmlValue.Ident -> resolveIdent(value)
        is QmlValue.ArrayVal -> PropValue.ListVal(
            value.items.map { resolve(it) ?: PropValue.Str(truncated(rawOf(it))) },
        )

        is QmlValue.ObjectVal -> PropValue.MapVal(
            value.entries.mapValues { resolve(it.value) ?: PropValue.Str(truncated(rawOf(it.value))) },
        )

        is QmlValue.ChildObject -> PropValue.Str(value.node.qualifiedName)
        is QmlValue.Expression, is QmlValue.Script -> null
    }

    fun resolveIdent(value: QmlValue.Ident): PropValue? {
        var current: PropValue? = inputs[value.path.first()]
        if (current != null) {
            for (segment in value.path.drop(1)) {
                current = (current as? PropValue.MapVal)?.entries?.get(segment)
                if (current == null) break
            }
            if (current != null) return current
        }
        val enumLike = value.path.size >= 2 && value.path.first().firstOrNull()?.isUpperCase() == true
        return if (enumLike) PropValue.EnumVal(value.path.first(), value.path.last()) else null
    }

    fun preserve(draft: NodeDraft, key: String, value: QmlValue, span: SourceSpan, warnBinding: Boolean = true) {
        val resolved = resolve(value)
        if (resolved != null) {
            draft.props[key] = resolved
        } else {
            draft.props[key + "Expression"] = PropValue.Str(truncated(rawOf(value)))
            if (warnBinding) warnBinding(value, span)
        }
    }

    fun numeric(draft: NodeDraft, assignment: QmlMember.Assignment, propKey: String = assignment.name): Double? {
        val resolved = resolve(assignment.value)
        if (resolved is PropValue.Num) return resolved.value
        preserveUntyped(draft, propKey, assignment, "a number")
        return null
    }

    fun boolValue(draft: NodeDraft, assignment: QmlMember.Assignment, propKey: String = assignment.name): Boolean? {
        val resolved = resolve(assignment.value)
        if (resolved is PropValue.Bool) return resolved.value
        preserveUntyped(draft, propKey, assignment, "true or false")
        return null
    }

    fun stringValue(draft: NodeDraft, assignment: QmlMember.Assignment, propKey: String = assignment.name): String? {
        val resolved = resolve(assignment.value)
        if (resolved is PropValue.Str) return resolved.value
        preserveUntyped(draft, propKey, assignment, "a string")
        return null
    }

    /** A value of the wrong shape: binding/script declared, literal kept raw with a warning. */
    fun preserveUntyped(draft: NodeDraft, propKey: String, assignment: QmlMember.Assignment, expected: String) {
        val value = assignment.value
        val resolved = resolve(value)
        if (resolved == null) {
            draft.props[propKey + "Expression"] = PropValue.Str(truncated(rawOf(value)))
            warnBinding(value, assignment.span)
        } else {
            draft.props[propKey] = resolved
            warn(
                "qml.invalid-value",
                "property '${assignment.name}' expects $expected, got ${rawOf(value)}",
                assignment.span,
            )
        }
    }

    fun invalid(draft: NodeDraft, assignment: QmlMember.Assignment, expected: String) {
        draft.props[assignment.name] = resolve(assignment.value)
            ?: PropValue.Str(truncated(rawOf(assignment.value)))
        warn(
            "qml.invalid-value",
            "property '${assignment.name}' expects $expected, got ${rawOf(assignment.value)}",
            assignment.span,
        )
    }

    fun warnBinding(value: QmlValue, span: SourceSpan) {
        if (value is QmlValue.Script) {
            warn(
                "qml.script-not-executed",
                "script block is declared but never executed: ${truncated(rawOf(value))}",
                span,
            )
        } else {
            warn(
                "qml.binding-not-evaluated",
                "binding is declared but not evaluated: ${truncated(rawOf(value))}",
                span,
            )
        }
    }

    private fun warn(code: String, message: String, span: SourceSpan?) {
        diagnostics += Diagnostic.warning(
            code = code,
            message = message,
            span = span,
            frontendId = QML_FRONTEND_ID,
        )
    }
}

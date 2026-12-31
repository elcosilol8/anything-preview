package dev.rota.preview.unified.frontends

import dev.rota.preview.unified.ir.Border
import dev.rota.preview.unified.ir.Diagnostic
import dev.rota.preview.unified.ir.DimUnit
import dev.rota.preview.unified.ir.Insets
import dev.rota.preview.unified.ir.NodeAction
import dev.rota.preview.unified.ir.NodeKind
import dev.rota.preview.unified.ir.PreviewMeta
import dev.rota.preview.unified.ir.PreviewResult
import dev.rota.preview.unified.ir.PropValue
import dev.rota.preview.unified.ir.Props
import dev.rota.preview.unified.ir.RefKind
import dev.rota.preview.unified.ir.Role
import dev.rota.preview.unified.ir.Semantics
import dev.rota.preview.unified.ir.Severity
import dev.rota.preview.unified.ir.SizeSpec
import dev.rota.preview.unified.ir.SourceSpan
import dev.rota.preview.unified.ir.Style
import dev.rota.preview.unified.ir.UiNode
import dev.rota.preview.unified.spi.CoverageDescriptor
import dev.rota.preview.unified.spi.CoverageLevel
import dev.rota.preview.unified.spi.FrontendId
import dev.rota.preview.unified.spi.SimpleCoverageDescriptor

/*
 * Lane B (frontends) — shared conversion plumbing for both adapters.
 *
 * The adapters proper (XmlConversion/ComposeConversion) decide *what* a
 * node means; this file owns the mechanics both share: building unified
 * nodes/results/diagnostics, the ordered property bag, kind naming and
 * PropValue conversion. Keeping construction in one place is what makes
 * the two frontends emit the same IR dialect (same prop keys, same
 * diagnostic code shape) instead of two similar ones.
 *
 * Declared friction with the contract as landed:
 *  - ir.UiNode has no bounds field ("bounds live beside nodes"), but
 *    PreviewResult carries no bounds map either, so the XML adapter
 *    records laid-out geometry as a structured `bounds` prop
 *    (x/y/width/height in dp) rather than dropping it. A bounds side
 *    table on PreviewResult.Success would be the cleaner home.
 *  - Style.background is Color-only, so drawable/theme backgrounds stay
 *    a `background` Ref prop; only literal colors are promoted.
 */

/** Builds one unified node; the only [UiNode] constructor call in the lane. */
internal fun unifiedNode(
    kind: NodeKind,
    id: String?,
    props: Props,
    style: Style,
    semantics: Semantics,
    children: List<UiNode>,
    span: SourceSpan?,
    actions: List<NodeAction>,
): UiNode = UiNode(
    kind = kind,
    id = id,
    props = props,
    style = style,
    semantics = semantics,
    children = children,
    span = span,
    actions = actions,
)

/** Style summary promoted from a frontend's own styling; null = not declared. */
internal fun unifiedStyle(
    padding: Insets? = null,
    margin: Insets? = null,
    background: PropValue.Color? = null,
    cornerRadiusDp: Double? = null,
    alpha: Float? = null,
    elevationDp: Double? = null,
    border: Border? = null,
    width: SizeSpec? = null,
    height: SizeSpec? = null,
    weight: Float? = null,
): Style = Style(
    padding = padding,
    margin = margin,
    background = background,
    cornerRadius = cornerRadiusDp,
    alpha = alpha,
    elevation = elevationDp,
    border = border,
    width = width,
    height = height,
    weight = weight,
)

internal fun unifiedInsets(left: Double, top: Double, right: Double, bottom: Double): Insets? =
    Insets(left, top, right, bottom).takeUnless { it.isZero }

internal fun unifiedSemantics(
    role: Role?,
    label: String?,
    testTag: String?,
    stateDescription: String? = null,
    disabled: Boolean = false,
    actions: List<NodeAction> = emptyList(),
): Semantics = Semantics(
    role = role,
    label = label,
    testTag = testTag,
    stateDescription = stateDescription,
    disabled = disabled,
    actions = actions,
)

/** Caret span at a 1-based position, with offsets when the frontend knows them. */
internal fun unifiedSpan(
    line: Int,
    column: Int,
    startOffset: Int? = null,
    endOffset: Int? = null,
    file: String? = null,
): SourceSpan = SourceSpan(
    startLine = line.coerceAtLeast(1),
    startColumn = column.coerceAtLeast(1),
    endLine = line.coerceAtLeast(1),
    endColumn = column.coerceAtLeast(1),
    file = file,
    startOffset = startOffset,
    endOffset = endOffset,
)

internal fun unifiedDiagnostic(
    severity: Severity,
    code: String,
    message: String,
    span: SourceSpan?,
    frontendId: FrontendId,
): Diagnostic = Diagnostic(
    severity = severity,
    code = code,
    message = message,
    span = span,
    frontendId = frontendId.value,
)

internal fun unifiedSuccess(
    root: UiNode,
    diagnostics: List<Diagnostic>,
    frontendId: FrontendId,
    steps: Long,
    actionIds: List<String>,
): PreviewResult = PreviewResult.Success(
    root = root,
    diagnostics = diagnostics,
    meta = PreviewMeta(frontendId = frontendId.value, steps = steps, actionIds = actionIds),
)

internal fun unifiedFailure(diagnostics: List<Diagnostic>): PreviewResult =
    PreviewResult.Failure(diagnostics = diagnostics)

/**
 * Coverage declaration at L0: this lane proves parse/evaluate-and-convert
 * with its own tests, but claims nothing above L0 without oracle evidence
 * (the coverage module's rule). Catalogue counts go in the notes.
 */
internal fun unifiedCoverage(frontendId: FrontendId, notes: String): CoverageDescriptor =
    SimpleCoverageDescriptor(frontendId = frontendId, level = CoverageLevel.L0, notes = notes)

/** `LinearLayout` -> `linear-layout`, `ViewPager2` -> `view-pager2`. */
internal fun String.toKebabCase(): String = buildString {
    for ((index, char) in this@toKebabCase.withIndex()) {
        when {
            char.isUpperCase() -> {
                if (index > 0 && last() != '-') append('-')
                append(char.lowercaseChar())
            }
            char.isLetterOrDigit() -> append(char.lowercaseChar())
            else -> if (isNotEmpty() && last() != '-') append('-')
        }
    }
}.trim('-')

/**
 * Namespaced kind for a component with no shared [dev.rota.preview.unified.ir.NodeKinds]
 * equivalent, e.g. `xml.constraint-layout`. Falls back to `<prefix>.unknown`
 * when the source name cannot form a valid kind id.
 */
internal fun namespacedKind(prefix: String, sourceName: String): NodeKind {
    val candidate = "$prefix.${sourceName.substringAfterLast('.').toKebabCase()}"
    return if (NodeKind.isValidId(candidate)) NodeKind(candidate) else NodeKind("$prefix.unknown")
}

/** `UNKNOWN_ATTRIBUTE` -> `unknown-attribute`, for diagnostic codes. */
internal fun String.toCodeSegment(): String = lowercase().replace('_', '-')

/**
 * Ordered property bag with a small DSL, so both adapters record props the
 * same way: only declared values are written (a `null`, a blank name or a
 * default the source never wrote stays absent), insertion order is
 * preserved, and a later write to the same key replaces the earlier one —
 * which is how a promoted typed field wins over a generic prop.
 */
internal class PropBag {
    private val values = LinkedHashMap<String, PropValue>()

    fun put(key: String, value: PropValue) {
        values[key] = value
    }

    fun str(key: String, value: String?) {
        if (value != null) values[key] = PropValue.Str(value)
    }

    fun num(key: String, value: Number?) {
        if (value != null && value.toDouble().isFinite()) {
            values[key] = PropValue.Num(value.toDouble())
        }
    }

    /** Writes [value] only when it differs from the source-format default. */
    fun numIfNot(key: String, value: Double, default: Double) {
        if (value != default && value.isFinite()) values[key] = PropValue.Num(value)
    }

    fun bool(key: String, value: Boolean?) {
        if (value != null) values[key] = PropValue.Bool(value)
    }

    fun boolIfNot(key: String, value: Boolean, default: Boolean) {
        if (value != default) values[key] = PropValue.Bool(value)
    }

    fun color(key: String, argb: Long?) {
        if (argb != null) values[key] = PropValue.Color(argb and 0xFFFF_FFFFL)
    }

    fun dim(key: String, value: Double, unit: DimUnit) {
        if (value.isFinite()) values[key] = PropValue.Dim(value, unit)
    }

    /** Enum constant; [type] defaults to the prop key, the usual spelling. */
    fun enum(key: String, name: String?, type: String = key) {
        if (!name.isNullOrBlank()) values[key] = PropValue.EnumVal(type, name)
    }

    fun ref(key: String, kind: String, name: String?) {
        if (!name.isNullOrBlank()) values[key] = PropValue.Ref(RefKind(kind), name)
    }

    fun list(key: String, items: List<PropValue>) {
        if (items.isNotEmpty()) values[key] = PropValue.ListVal(items)
    }

    fun map(key: String, entries: Map<String, PropValue>) {
        if (entries.isNotEmpty()) values[key] = PropValue.MapVal(entries)
    }

    /** Raw entries, for nesting this bag as a [PropValue.MapVal]. */
    fun entries(): Map<String, PropValue> = values.toMap()

    fun build(): Props = Props.of(values)
}

/** Runs [block] on a fresh [PropBag] and returns the immutable [Props]. */
internal fun propsOf(block: PropBag.() -> Unit): Props = PropBag().apply(block).build()

/** Converts an IR input value to the plain Kotlin value a host function expects. */
internal fun PropValue.toKotlinValue(): Any? = when (this) {
    is PropValue.Str -> value
    is PropValue.Num ->
        if (isIntegral && value in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()) {
            value.toInt()
        } else {
            value
        }
    is PropValue.Bool -> value
    is PropValue.Color -> argb
    is PropValue.Dim -> value
    is PropValue.EnumVal -> name
    is PropValue.ListVal -> items.map { it.toKotlinValue() }
    is PropValue.MapVal -> entries.mapValues { it.value.toKotlinValue() }
    is PropValue.Ref -> "@${kind.id}/$name"
    PropValue.Null -> null
}

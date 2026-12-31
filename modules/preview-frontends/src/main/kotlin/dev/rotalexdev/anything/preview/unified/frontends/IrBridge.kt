package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeAction
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.PreviewMeta
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Semantics
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.CoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.SimpleCoverageDescriptor

/*
 * Lane B (frontends) — shared conversion plumbing for both adapters.
 *
 * The adapters proper (XmlConversion/ComposeConversion) decide *what* a
 * node means; the bridge files own the mechanics both share: building unified
 * nodes/results/diagnostics here, and the ordered property bag, kind
 * naming and PropValue conversion in IrBridgeProps. Keeping construction in one place is what makes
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

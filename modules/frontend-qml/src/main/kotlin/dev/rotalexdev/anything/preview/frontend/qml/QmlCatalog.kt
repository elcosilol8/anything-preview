package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.Role

/**
 * Type vocabulary of this frontend: the bounded Qt Quick subset mapped to
 * shared IR kinds. Types outside the table are not dropped: they become
 * `qml.<kebab-name>` nodes with a `qml.unknown-type` warning, children and
 * handlers included.
 */
internal val ELEMENT_KINDS: Map<String, NodeKind> = mapOf(
    "Item" to NodeKinds.Box,
    "Rectangle" to NodeKinds.Surface,
    "Text" to NodeKinds.Text,
    "Button" to NodeKinds.Button,
    "Row" to NodeKinds.Row,
    "Column" to NodeKinds.Column,
    "RowLayout" to NodeKinds.Row,
    "ColumnLayout" to NodeKinds.Column,
    "GridLayout" to NodeKinds.Grid,
)

/** Accessibility role per shared kind; kinds absent here get no role. */
internal val KIND_ROLES: Map<NodeKind, Role> = mapOf(
    NodeKinds.Button to Role.BUTTON,
    NodeKinds.Row to Role.CONTAINER,
    NodeKinds.Column to Role.CONTAINER,
    NodeKinds.Grid to Role.CONTAINER,
    NodeKinds.Box to Role.CONTAINER,
    NodeKinds.Surface to Role.CONTAINER,
)

/**
 * Properties this frontend recognizes but only preserves (typed when
 * literal) instead of interpreting. Anything neither handled nor listed
 * here — nor under a known prefix — degrades with a
 * `qml.unknown-property` warning and is still preserved.
 */
internal val KNOWN_PRESERVED_PROPERTIES: Set<String> = setOf(
    "objectName",
    "state",
    "clip",
    "smooth",
    "antialiasing",
    "focus",
    "activeFocusOnTab",
    "scale",
    "rotation",
    "transformOrigin",
    "baselineOffset",
    "wrapMode",
    "elide",
    "maximumLineCount",
    "lineHeight",
    "textFormat",
    "flat",
    "highlighted",
    "display",
    "autoRepeat",
    "hoverEnabled",
    "acceptedButtons",
    "source",
    "fillMode",
    "asynchronous",
    "cache",
    "uniformCellWidths",
    "uniformCellHeights",
)

/** Dotted property prefixes recognized as a family (handled or preserved). */
internal val KNOWN_PROPERTY_PREFIXES: List<String> = listOf(
    "anchors.",
    "font.",
    "border.",
    "Layout.",
    "Accessible.",
    "layer.",
    "icon.",
)

/**
 * Anchor assignments normalize into the `anchors` MapVal (see
 * [QmlConverter] for the exact contract the renderer resolves):
 * `fill`/`centerIn` carry a target id, the edge/center/baseline lines
 * carry `<target>.<line>` strings, margins are effective per-edge
 * numbers. No anchor solving runs in this frontend.
 *
 * Anchor lines on the horizontal axis; only these may anchor a
 * horizontal line.
 */
internal val ANCHOR_HORIZONTAL_LINES: Set<String> = setOf("left", "right", "horizontalCenter")

/** Anchor lines on the vertical axis; only these may anchor a vertical line. */
internal val ANCHOR_VERTICAL_LINES: Set<String> =
    setOf("top", "bottom", "verticalCenter", "baseline")

/** `anchors.<name>` assignments that anchor a horizontal line of this item. */
internal val ANCHOR_HORIZONTAL: Set<String> =
    setOf("anchors.left", "anchors.right", "anchors.horizontalCenter")

/** `anchors.<name>` assignments that anchor a vertical line of this item. */
internal val ANCHOR_VERTICAL: Set<String> =
    setOf("anchors.top", "anchors.bottom", "anchors.verticalCenter", "anchors.baseline")

/** Per-edge anchor margins; `anchors.margins` is the all-edges shorthand. */
internal val ANCHOR_MARGINS: Set<String> = setOf(
    "anchors.leftMargin",
    "anchors.topMargin",
    "anchors.rightMargin",
    "anchors.bottomMargin",
)

/** Center/baseline anchor offsets, declared as numbers in the anchors map. */
internal val ANCHOR_OFFSETS: Set<String> = setOf(
    "anchors.horizontalCenterOffset",
    "anchors.verticalCenterOffset",
    "anchors.baselineOffset",
)

/** Properties whose object/array values are declared, never rendered. */
internal val DECLARED_ONLY_PROPERTIES: Set<String> = setOf("states", "transitions", "data")

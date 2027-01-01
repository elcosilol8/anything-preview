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
)

/** Accessibility role per shared kind; kinds absent here get no role. */
internal val KIND_ROLES: Map<NodeKind, Role> = mapOf(
    NodeKinds.Button to Role.BUTTON,
    NodeKinds.Row to Role.CONTAINER,
    NodeKinds.Column to Role.CONTAINER,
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

/** Anchor targets declared as props; no anchor solving is performed. */
internal val ANCHOR_TARGETS: Set<String> = setOf(
    "anchors.fill",
    "anchors.centerIn",
    "anchors.left",
    "anchors.right",
    "anchors.top",
    "anchors.bottom",
    "anchors.horizontalCenter",
    "anchors.verticalCenter",
    "anchors.baseline",
)

/** Properties whose object/array values are declared, never rendered. */
internal val DECLARED_ONLY_PROPERTIES: Set<String> = setOf("states", "transitions", "data")

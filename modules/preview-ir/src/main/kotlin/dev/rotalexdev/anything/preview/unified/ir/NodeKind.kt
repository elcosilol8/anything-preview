package dev.rotalexdev.anything.preview.unified.ir

/**
 * Identity of a [UiNode] in the unified IR.
 *
 * The IR is deliberately open: a node kind is a validated string, not a
 * sealed class per framework. Frontends map their own components/widgets to
 * kinds; shared kinds live in [NodeKinds], and a frontend (or a third party)
 * may introduce its own namespaced kinds such as `acme.chart` without
 * touching this module. Renderers and layout strategies key off kinds, so a
 * kind id is a stable, public contract once shipped.
 *
 * Ids are lowercase kebab-case, optionally dot-namespaced:
 * `column`, `text-field`, `acme.chart`.
 */
@JvmInline
public value class NodeKind(public val id: String) {
    init {
        require(ID_PATTERN.matches(id)) {
            "NodeKind id must be lowercase kebab-case, optionally dot-namespaced, was '$id'"
        }
    }

    override fun toString(): String = id

    public companion object {
        private val ID_PATTERN: Regex = Regex("[a-z][a-z0-9]*(?:-[a-z0-9]+)*(?:\\.[a-z][a-z0-9]*(?:-[a-z0-9]+)*)*")

        /** True when [id] is a valid [NodeKind] id. */
        public fun isValidId(id: String): Boolean = ID_PATTERN.matches(id)
    }
}

/**
 * The shared node kinds every frontend is expected to emit for the common
 * UI vocabulary, so renderers, coverage and tests can rely on one spelling.
 *
 * This is a vocabulary, not a closed set: [UiNode.kind] accepts any
 * [NodeKind]. A frontend that cannot map a component to a shared kind emits
 * its own namespaced kind instead of abusing [Unknown] silently; [Unknown]
 * is reserved for nodes the frontend itself could not classify, and such
 * nodes should carry a diagnostic.
 */
public object NodeKinds {
    // Layout containers.
    public val Column: NodeKind = NodeKind("column")
    public val Row: NodeKind = NodeKind("row")
    public val Box: NodeKind = NodeKind("box")
    public val Stack: NodeKind = NodeKind("stack")
    public val Grid: NodeKind = NodeKind("grid")
    public val Scroll: NodeKind = NodeKind("scroll")
    public val List: NodeKind = NodeKind("list")
    public val Spacer: NodeKind = NodeKind("spacer")
    public val Divider: NodeKind = NodeKind("divider")
    public val Surface: NodeKind = NodeKind("surface")
    public val Card: NodeKind = NodeKind("card")

    // Content.
    public val Text: NodeKind = NodeKind("text")
    public val Image: NodeKind = NodeKind("image")
    public val Icon: NodeKind = NodeKind("icon")
    public val Progress: NodeKind = NodeKind("progress")

    // Interactive controls.
    public val Button: NodeKind = NodeKind("button")
    public val TextField: NodeKind = NodeKind("text-field")
    public val Checkbox: NodeKind = NodeKind("checkbox")
    public val Switch: NodeKind = NodeKind("switch")
    public val Radio: NodeKind = NodeKind("radio")
    public val Slider: NodeKind = NodeKind("slider")
    public val Chip: NodeKind = NodeKind("chip")
    public val Tab: NodeKind = NodeKind("tab")

    // App structure.
    public val Scaffold: NodeKind = NodeKind("scaffold")
    public val TopBar: NodeKind = NodeKind("top-bar")
    public val BottomBar: NodeKind = NodeKind("bottom-bar")
    public val Dialog: NodeKind = NodeKind("dialog")

    /** A node the frontend could not classify. Should come with a diagnostic. */
    public val Unknown: NodeKind = NodeKind("unknown")

    /** Every shared kind above, for registries and coverage denominators. */
    public val all: Set<NodeKind> = setOf(
        Column, Row, Box, Stack, Grid, Scroll, List, Spacer, Divider, Surface, Card,
        Text, Image, Icon, Progress,
        Button, TextField, Checkbox, Switch, Radio, Slider, Chip, Tab,
        Scaffold, TopBar, BottomBar, Dialog,
        Unknown,
    )

    /** True when [kind] is one of the shared kinds in [all]. */
    public fun isShared(kind: NodeKind): Boolean = kind in all
}

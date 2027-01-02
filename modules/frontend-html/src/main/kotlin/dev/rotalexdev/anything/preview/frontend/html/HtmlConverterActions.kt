package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.NodeAction
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/**
 * Node finishing for [HtmlConverter]: inline-flow layout, action
 * registration (explicit handlers plus implicit click/submit) and the
 * session event marks read back onto the node.
 */

/** Shared kinds mapped to stack that are block containers in HTML. */
private val STACK_BLOCK_KINDS: Set<NodeKind> = setOf(
    NodeKinds.Box,
    NodeKinds.Surface,
    NodeKinds.Card,
    NodeKinds.Dialog,
)

internal fun HtmlConverter.finishNode(draft: NodeDraft, children: List<UiNode>): UiNode {
    applyInlineFlow(draft, children)
    registerActions(draft)
    if (draft.bindings.isNotEmpty()) draft.props["bindings"] = PropValue.MapVal(draft.bindings)
    if (draft.dataProps.isNotEmpty()) draft.props["data"] = PropValue.MapVal(draft.dataProps)
    if (draft.ariaProps.isNotEmpty()) draft.props["aria"] = PropValue.MapVal(draft.ariaProps)
    if (draft.cssRaw.isNotEmpty()) {
        draft.props["css"] = PropValue.MapVal(draft.cssRaw.mapValues { PropValue.Str(it.value) })
    }
    return UiNode(
        kind = draft.kind,
        id = draft.id,
        props = Props.of(draft.props),
        style = draft.style(),
        semantics = draft.semantics(),
        children = children,
        span = draft.element.span,
        actions = draft.actions,
    )
}

/**
 * A block container holding inline-level content is an inline
 * formatting context: line boxes pack the inline children and any
 * block child takes its own row (mixed content). Flex/grid
 * containers keep their own formatting context, and a button keeps
 * its centered label row; everything else with only block children
 * stays on the column strategy (block flow stacking + stretch).
 * Kinds the shared registry maps to stack (table cell, blockquote,
 * fieldset, dialog) are block containers in HTML, so they take the
 * flow too instead of overlapping their children.
 */
private fun HtmlConverter.applyInlineFlow(draft: NodeDraft, children: List<UiNode>) {
    if ("layout" in draft.props || draft.kind == NodeKinds.Button || draft.kind == NodeKinds.Grid) return
    if ((draft.props["display"] as? PropValue.Str)?.value in FLEX_GRID_DISPLAYS) return
    val hasInline = children.any { it.props.bool("inline") == true }
    if (!hasInline && draft.kind !in STACK_BLOCK_KINDS) return
    if (children.isEmpty()) return
    draft.props["layout"] = PropValue.Str("inline-flow")
    // The column stretch seeded for block flow does not apply inside
    // line boxes; block rows stretch in the strategy itself.
    if ((draft.props["alignment"] as? PropValue.Str)?.value == "stretch") {
        draft.props.remove("alignment")
    }
}

/**
 * Explicit `on*` handlers become actions named by their handler; controls
 * without one still get the implicit action a browser would perform
 * (click/toggle/submit), so dispatching state marks work either way.
 * Handler code is declared in `eventHandlers`, never executed.
 */
private fun HtmlConverter.registerActions(draft: NodeDraft) {
    val pending = pendingEvents(draft)
    if (pending.isEmpty()) return
    val handlers = pending.mapNotNull { pendingEvent ->
        pendingEvent.raw?.let { pendingEvent.event to PropValue.Str(it) }
    }
    if (handlers.isNotEmpty()) draft.props["eventHandlers"] = PropValue.MapVal(handlers.toMap())
    var total = 0
    for (pendingEvent in pending) {
        total += state.eventCounts[recordAction(draft, pendingEvent)] ?: 0
    }
    applyEventCounts(draft, pending, total)
}

/** Explicit handlers plus the implicit click/submit a browser would perform. */
private fun HtmlConverter.pendingEvents(draft: NodeDraft): List<PendingEvent> {
    val pending = draft.pendingEvents.toMutableList()
    if (pending.none { it.event == "click" } && draft.implicitClick) {
        pending += PendingEvent("click", null, null)
    }
    if (pending.none { it.event == "submit" } && draft.element.tag == "form") {
        pending += PendingEvent("submit", null, null)
    }
    return pending
}

/** Registers one action on the draft; returns its session count key. */
private fun HtmlConverter.recordAction(draft: NodeDraft, pendingEvent: PendingEvent): String {
    val baseId = pendingEvent.event +
        (pendingEvent.handler?.let { ":$it" } ?: "") + "@" + draft.nodeKey
    var actionId = baseId
    var suffix = 2
    while (!usedActionIds.add(actionId)) {
        actionId = "$baseId#${suffix++}"
    }
    draft.actions += NodeAction(
        actionId,
        label = pendingEvent.handler?.let { "${pendingEvent.event}: $it" } ?: pendingEvent.event,
    )
    val info = HtmlActionInfo(
        actionId = actionId,
        event = pendingEvent.event,
        handler = pendingEvent.handler,
        nodeKey = draft.nodeKey,
        kind = draft.kind,
        checked = draft.checked,
        radioGroup = if (draft.kind == NodeKinds.Radio) {
            (draft.props["name"] as? PropValue.Str)?.value ?: draft.nodeKey
        } else {
            null
        },
        toggleOpenKey = draft.toggleOpenKey,
        toggleOpenInitial = draft.toggleOpenInitial,
        toggleChecked = draft.kind in TOGGLE_KINDS || draft.roleOverride == Role.SWITCH,
        formSubmit = draft.element.tag == "form" && pendingEvent.event == "submit",
    )
    actions += info
    return info.countKey
}

/** Session marks from earlier dispatches: count, clicked, last event. */
private fun HtmlConverter.applyEventCounts(draft: NodeDraft, pending: List<PendingEvent>, total: Int) {
    if (total <= 0) return
    draft.props["eventCount"] = PropValue.Num(total.toDouble())
    val clicked = pending.any {
        it.event == "click" && (state.eventCounts[it.handler ?: draft.nodeKey] ?: 0) > 0
    }
    if (clicked) draft.props["clicked"] = PropValue.Bool(true)
    if (pending.any { (it.handler ?: draft.nodeKey) == state.lastHandler }) {
        draft.props["lastEvent"] = PropValue.Str(state.lastEvent ?: "")
    }
}

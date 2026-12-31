package dev.rotalexdev.anything.preview.engine.modifier

import dev.rotalexdev.anything.preview.engine.runtime.Rect

/**
 * Semantics phase: properties, actions, merge/clear-and-set, and the
 * merged accessibility tree built from a layout tree. This is the L5
 * surface: what TalkBack would read, in traversal order.
 */

public enum class Role { Button, Checkbox, RadioButton, Switch, Tab, Image, DropdownList, ValuePicker }

public enum class ToggleableState { On, Off, Indeterminate }

public sealed interface SemanticsAction {
    public data class OnClick(public val label: String?, public val action: () -> Boolean) : SemanticsAction
    public data class OnLongClick(public val label: String?, public val action: () -> Boolean) : SemanticsAction
    public data class ScrollBy(public val action: (x: Float, y: Float) -> Boolean) : SemanticsAction
    public data class SetText(public val action: (String) -> Boolean) : SemanticsAction
    public data class SetProgress(public val action: (Float) -> Boolean) : SemanticsAction
    public data class Custom(public val label: String, public val action: () -> Boolean) : SemanticsAction
}

public class SemanticsPropertyReceiver internal constructor() {
    internal val properties: MutableMap<String, Any?> = mutableMapOf()
    internal val actions: MutableList<SemanticsAction> = mutableListOf()

    public var contentDescription: String?
        get() = properties["contentDescription"] as? String
        set(value) {
            properties["contentDescription"] = value
        }

    public var text: String?
        get() = properties["text"] as? String
        set(value) {
            properties["text"] = value
        }

    public var stateDescription: String?
        get() = properties["stateDescription"] as? String
        set(value) {
            properties["stateDescription"] = value
        }

    public var role: Role?
        get() = properties["role"] as? Role
        set(value) {
            properties["role"] = value
        }

    public var testTag: String?
        get() = properties["testTag"] as? String
        set(value) {
            properties["testTag"] = value
        }

    public var selected: Boolean
        get() = properties["selected"] as? Boolean ?: false
        set(value) {
            properties["selected"] = value
        }

    public var toggleableState: ToggleableState?
        get() = properties["toggleableState"] as? ToggleableState
        set(value) {
            properties["toggleableState"] = value
        }

    public var disabled: Boolean
        get() = properties["disabled"] as? Boolean ?: false
        set(value) {
            properties["disabled"] = value
        }

    public var heading: Boolean
        get() = properties["heading"] as? Boolean ?: false
        set(value) {
            properties["heading"] = value
        }

    public var focused: Boolean
        get() = properties["focused"] as? Boolean ?: false
        set(value) {
            properties["focused"] = value
        }

    public var password: Boolean
        get() = properties["password"] as? Boolean ?: false
        set(value) {
            properties["password"] = value
        }

    public var error: String?
        get() = properties["error"] as? String
        set(value) {
            properties["error"] = value
        }

    public var traversalIndex: Float
        get() = properties["traversalIndex"] as? Float ?: 0f
        set(value) {
            properties["traversalIndex"] = value
        }

    public fun onClick(label: String? = null, action: () -> Boolean): Boolean {
        actions += SemanticsAction.OnClick(label, action)
        return true
    }

    public fun onLongClick(label: String? = null, action: () -> Boolean): Boolean {
        actions += SemanticsAction.OnLongClick(label, action)
        return true
    }

    public fun scrollBy(action: (x: Float, y: Float) -> Boolean): Boolean {
        actions += SemanticsAction.ScrollBy(action)
        return true
    }

    public fun setText(action: (String) -> Boolean): Boolean {
        actions += SemanticsAction.SetText(action)
        return true
    }

    public fun setProgress(action: (Float) -> Boolean): Boolean {
        actions += SemanticsAction.SetProgress(action)
        return true
    }

    public fun customAction(label: String, action: () -> Boolean): Boolean {
        actions += SemanticsAction.Custom(label, action)
        return true
    }

    public fun invisibleToUser() {
        properties["invisible"] = true
    }
}

public fun Modifier.semantics(
    mergeDescendants: Boolean = false,
    properties: SemanticsPropertyReceiver.() -> Unit,
): Modifier = this then SemanticsLambdaModifier(mergeDescendants, clearAndSet = false, properties)

public fun Modifier.clearAndSetSemantics(properties: SemanticsPropertyReceiver.() -> Unit): Modifier =
    this then SemanticsLambdaModifier(
        mergeDescendants = true,
        clearAndSet = true,
        properties = properties,
    )

internal class SemanticsLambdaModifier(
    override val mergeDescendants: Boolean,
    override val clearAndSet: Boolean,
    private val properties: SemanticsPropertyReceiver.() -> Unit,
) : SemanticsModifier {
    override fun SemanticsPropertyReceiver.applySemantics() {
        properties()
    }
}

public fun Modifier.contentDescription(description: String): Modifier = semantics { contentDescription = description }

public fun Modifier.testTag(tag: String): Modifier = semantics { testTag = tag }

/** One node of the merged semantics tree. */
public class SemanticsNode(
    public val id: String,
    public val properties: Map<String, Any?>,
    public val actions: List<SemanticsAction>,
    public val bounds: Rect,
    public val children: List<SemanticsNode>,
) {
    public val contentDescription: String? get() = properties["contentDescription"] as? String
    public val text: String? get() = properties["text"] as? String
    public val role: Role? get() = properties["role"] as? Role
    public val testTag: String? get() = properties["testTag"] as? String

    public fun findByTestTag(tag: String): SemanticsNode? {
        if (testTag == tag) return this
        for (child in children) child.findByTestTag(tag)?.let { return it }
        return null
    }

    public fun findByContentDescription(description: String): SemanticsNode? {
        if (contentDescription == description) return this
        for (child in children) child.findByContentDescription(description)?.let { return it }
        return null
    }

    /** TalkBack traversal order: traversalIndex, then tree order. */
    public fun traversalOrder(): List<SemanticsNode> {
        val out = mutableListOf<SemanticsNode>()
        fun visit(node: SemanticsNode) {
            out += node
            val sorted = node.children.sortedBy {
                it.properties["traversalIndex"] as? Float ?: 0f
            }
            for (child in sorted) visit(child)
        }
        visit(this)
        return out
    }

    public fun performClick(): Boolean {
        val action = actions.filterIsInstance<SemanticsAction.OnClick>().firstOrNull()
            ?: return false
        return action.action()
    }

    override fun toString(): String {
        val label = contentDescription ?: text ?: testTag ?: id
        return "SemanticsNode($label, role=$role, bounds=$bounds, children=${children.size})"
    }
}

/**
 * Builds the semantics tree from a layout tree, applying merge and
 * clear-and-set rules: a merging node absorbs descendant properties
 * (its own win), a clear-and-set node drops descendants entirely.
 */
public fun LayoutNode.semanticsTree(): SemanticsNode? = buildSemantics(this)

private fun buildSemantics(node: LayoutNode): SemanticsNode? {
    val semanticsModifiers = node.modifier.findElements<SemanticsModifier>()
    val receiver = SemanticsPropertyReceiver()
    for (modifier in semanticsModifiers) {
        with(modifier) { receiver.applySemantics() }
    }
    val merge = semanticsModifiers.any { it.mergeDescendants }
    val clearAndSet = semanticsModifiers.any { it.clearAndSet }
    val childNodes = node.children.mapNotNull { buildSemantics(it) }
    val bounds = node.coordinates?.boundsInRoot ?: Rect.Zero
    if (clearAndSet) {
        return SemanticsNode(node.id, receiver.properties, receiver.actions, bounds, emptyList())
    }
    if (merge) {
        val mergedProperties = LinkedHashMap<String, Any?>()
        val mergedActions = mutableListOf<SemanticsAction>()
        for (child in childNodes) {
            for ((key, value) in child.properties) {
                if (key !in mergedProperties) mergedProperties[key] = value
            }
            mergedActions += child.actions
        }
        mergedProperties.putAll(receiver.properties)
        mergedActions += receiver.actions
        return SemanticsNode(node.id, mergedProperties, mergedActions, bounds, emptyList())
    }
    if (semanticsModifiers.isEmpty() && childNodes.size == 1) {
        return childNodes.single()
    }
    if (semanticsModifiers.isEmpty() && childNodes.isEmpty()) return null
    return SemanticsNode(node.id, receiver.properties, receiver.actions, bounds, childNodes)
}

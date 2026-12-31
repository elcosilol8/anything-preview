package dev.rotalexdev.anything.preview.engine.modifier

import dev.rotalexdev.anything.preview.engine.runtime.DragDetector
import dev.rotalexdev.anything.preview.engine.runtime.DragOrientation
import dev.rotalexdev.anything.preview.engine.runtime.FocusNode
import dev.rotalexdev.anything.preview.engine.runtime.MutableState
import dev.rotalexdev.anything.preview.engine.runtime.Offset
import dev.rotalexdev.anything.preview.engine.runtime.PointerEvent
import dev.rotalexdev.anything.preview.engine.runtime.PointerEventType
import dev.rotalexdev.anything.preview.engine.runtime.ScrollState
import dev.rotalexdev.anything.preview.engine.runtime.TapDetector
import dev.rotalexdev.anything.preview.engine.runtime.VirtualClock
import dev.rotalexdev.anything.preview.engine.runtime.mutableStateOf

/**
 * Interaction phase: clickable/toggleable/selectable (pointer +
 * semantics + pressed state), scrollable with nested-scroll dispatch,
 * focusable, and raw pointer input.
 */

public class InteractionState {
    public val pressed: MutableState<Boolean> = mutableStateOf(false)
    public val hovered: MutableState<Boolean> = mutableStateOf(false)
    public val focused: MutableState<Boolean> = mutableStateOf(false)
    public val dragged: MutableState<Boolean> = mutableStateOf(false)
}

public fun Modifier.clickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = Role.Button,
    interactionState: InteractionState? = null,
    onClick: () -> Unit,
): Modifier = this then ClickableModifier(enabled, onClickLabel, role, interactionState, onClick)

internal class ClickableModifier(
    private val enabled: Boolean,
    private val onClickLabel: String?,
    private val role: Role?,
    private val interactionState: InteractionState?,
    private val onClick: () -> Unit,
) : SemanticsModifier,
    PointerInputModifier {
    override val key: Any = "clickable"

    private val detector = TapDetector(
        onTap = { if (enabled) onClick() },
        onPress = { interactionState?.pressed?.value = true },
    )

    override fun SemanticsPropertyReceiver.applySemantics() {
        this.role = this@ClickableModifier.role
        disabled = !enabled
        onClick(onClickLabel) {
            if (enabled) onClick()
            enabled
        }
    }

    override fun onPointerEvent(event: PointerEvent): Boolean {
        if (!enabled) return false
        detector.onEvent(event)
        if (event.type == PointerEventType.RELEASE || event.type == PointerEventType.CANCEL) {
            interactionState?.pressed?.value = false
        }
        return true
    }
}

public fun Modifier.toggleable(
    value: Boolean,
    enabled: Boolean = true,
    role: Role = Role.Checkbox,
    onValueChange: (Boolean) -> Unit,
): Modifier = this then ToggleableModifier(value, enabled, role, onValueChange)

internal class ToggleableModifier(
    private val value: Boolean,
    private val enabled: Boolean,
    private val role: Role,
    private val onValueChange: (Boolean) -> Unit,
) : SemanticsModifier,
    PointerInputModifier {
    override val key: Any = "toggleable"
    private val detector = TapDetector(onTap = { if (enabled) onValueChange(!value) })

    override fun SemanticsPropertyReceiver.applySemantics() {
        this.role = this@ToggleableModifier.role
        toggleableState = if (value) ToggleableState.On else ToggleableState.Off
        disabled = !enabled
        onClick {
            if (enabled) onValueChange(!value)
            enabled
        }
    }

    override fun onPointerEvent(event: PointerEvent): Boolean {
        if (!enabled) return false
        detector.onEvent(event)
        return true
    }
}

public fun Modifier.selectable(
    selected: Boolean,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    onClick: () -> Unit,
): Modifier = this then SelectableModifier(selected, enabled, role, onClick)

internal class SelectableModifier(
    private val selected: Boolean,
    private val enabled: Boolean,
    private val role: Role,
    private val onClick: () -> Unit,
) : SemanticsModifier,
    PointerInputModifier {
    override val key: Any = "selectable"
    private val detector = TapDetector(onTap = { if (enabled) onClick() })

    override fun SemanticsPropertyReceiver.applySemantics() {
        this.role = this@SelectableModifier.role
        this.selected = this@SelectableModifier.selected
        disabled = !enabled
        onClick {
            if (enabled) onClick()
            enabled
        }
    }

    override fun onPointerEvent(event: PointerEvent): Boolean {
        if (!enabled) return false
        detector.onEvent(event)
        return true
    }
}

/** Nested scroll dispatch: pre-scroll, child, post-scroll, fling phases. */
public interface NestedScrollConnection {
    public fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = Offset.Zero
    public fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = Offset.Zero

    public fun onPreFling(available: Offset): Offset = Offset.Zero
    public fun onPostFling(consumed: Offset, available: Offset): Offset = Offset.Zero
}

public enum class NestedScrollSource { Drag, Fling, Wheel }

public class NestedScrollDispatcher(private val connections: List<NestedScrollConnection>) {
    public fun dispatchPreScroll(available: Offset, source: NestedScrollSource): Offset {
        var remaining = available
        var consumed = Offset.Zero
        for (connection in connections) {
            val used = connection.onPreScroll(remaining, source)
            consumed += used
            remaining -= used
        }
        return consumed
    }

    public fun dispatchPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        var remaining = available
        var totalConsumed = Offset.Zero
        for (connection in connections) {
            val used = connection.onPostScroll(consumed + totalConsumed, remaining, source)
            totalConsumed += used
            remaining -= used
        }
        return totalConsumed
    }

    public fun dispatchPreFling(available: Offset): Offset {
        var remaining = available
        var consumed = Offset.Zero
        for (connection in connections) {
            val used = connection.onPreFling(remaining)
            consumed += used
            remaining -= used
        }
        return consumed
    }

    public fun dispatchPostFling(consumed: Offset, available: Offset): Offset {
        var remaining = available
        var totalConsumed = Offset.Zero
        for (connection in connections) {
            val used = connection.onPostFling(consumed + totalConsumed, remaining)
            totalConsumed += used
            remaining -= used
        }
        return totalConsumed
    }
}

public fun Modifier.nestedScroll(connection: NestedScrollConnection): Modifier =
    this then NestedScrollModifier(connection)

internal class NestedScrollModifier(public val connection: NestedScrollConnection) : Modifier.Element

/** Collects nested-scroll connections from a chain, outer to inner. */
public fun Modifier.nestedScrollDispatcher(): NestedScrollDispatcher =
    NestedScrollDispatcher(findElements<NestedScrollModifier>().map { it.connection })

public enum class Orientation { Vertical, Horizontal }

public fun Modifier.scrollable(
    state: ScrollState,
    orientation: Orientation,
    enabled: Boolean = true,
    clock: VirtualClock? = null,
    nestedScroll: NestedScrollDispatcher? = null,
): Modifier = this then ScrollableModifier(state, orientation, enabled, clock, nestedScroll)

public fun Modifier.verticalScroll(
    state: ScrollState,
    enabled: Boolean = true,
    clock: VirtualClock? = null,
): Modifier = scrollable(state, Orientation.Vertical, enabled, clock)

public fun Modifier.horizontalScroll(
    state: ScrollState,
    enabled: Boolean = true,
    clock: VirtualClock? = null,
): Modifier = scrollable(state, Orientation.Horizontal, enabled, clock)

internal class ScrollableModifier(
    private val state: ScrollState,
    private val orientation: Orientation,
    private val enabled: Boolean,
    private val clock: VirtualClock?,
    private val nestedScroll: NestedScrollDispatcher?,
) : SemanticsModifier,
    PointerInputModifier {
    override val key: Any = "scrollable"

    private val detector = DragDetector(
        orientation = if (orientation == Orientation.Vertical) {
            DragOrientation.VERTICAL
        } else {
            DragOrientation.HORIZONTAL
        },
        onDrag = { change, _ -> consumeDrag(change) },
        onDragEnd = { velocity -> fling(velocity) },
    )

    private fun deltaOf(offset: Offset): Float = if (orientation == Orientation.Vertical) offset.y else offset.x

    private fun consumeDrag(change: Offset) {
        if (!enabled) return
        val available = -change
        val preConsumed = nestedScroll?.dispatchPreScroll(available, NestedScrollSource.Drag)
            ?: Offset.Zero
        val remaining = available - preConsumed
        val consumedByState = state.scrollBy(deltaOf(remaining))
        val consumed = if (orientation == Orientation.Vertical) {
            Offset(0f, consumedByState)
        } else {
            Offset(consumedByState, 0f)
        }
        nestedScroll?.dispatchPostScroll(
            preConsumed + consumed,
            remaining - consumed,
            NestedScrollSource.Drag,
        )
    }

    private fun fling(velocity: Offset) {
        if (!enabled || clock == null) return
        val flingVelocity = -deltaOf(velocity)
        val available = if (orientation == Orientation.Vertical) {
            Offset(0f, flingVelocity)
        } else {
            Offset(flingVelocity, 0f)
        }
        val preConsumed = nestedScroll?.dispatchPreFling(available) ?: Offset.Zero
        val remaining = available - preConsumed
        state.fling(deltaOf(remaining), clock)
    }

    override fun SemanticsPropertyReceiver.applySemantics() {
        scrollBy { x, y ->
            val delta = if (orientation == Orientation.Vertical) y else x
            state.scrollBy(delta) != 0f
        }
    }

    override fun onPointerEvent(event: PointerEvent): Boolean {
        if (!enabled) return false
        if (event.type == PointerEventType.SCROLL) {
            consumeDrag(-event.primary.scrollDelta)
            return true
        }
        detector.onEvent(event)
        return true
    }
}

public fun Modifier.pointerInput(key: Any? = null, handler: (PointerEvent) -> Boolean): Modifier =
    this then PointerInputLambdaModifier(key, handler)

internal class PointerInputLambdaModifier(override val key: Any?, private val handler: (PointerEvent) -> Boolean) :
    PointerInputModifier {
    override fun onPointerEvent(event: PointerEvent): Boolean = handler(event)
}

/** Dispatches an event through pointer-input elements, inner first. */
public fun Modifier.dispatchPointerEvent(event: PointerEvent): Boolean {
    val handlers = findElements<PointerInputModifier>().reversed()
    for (handler in handlers) {
        if (handler.onPointerEvent(event)) return true
    }
    return false
}

public class FocusRequester {
    internal var node: FocusNode? = null
    internal var manager: dev.rotalexdev.anything.preview.engine.runtime.FocusManager? = null

    public fun requestFocus(): Boolean {
        val target = node ?: return false
        val focusManager = manager ?: return false
        return focusManager.requestFocus(target)
    }

    public fun freeFocus() {
        node = null
    }
}

public fun Modifier.focusRequester(requester: FocusRequester): Modifier = this then FocusRequesterModifier(requester)

internal class FocusRequesterModifier(public val requester: FocusRequester) : Modifier.Element

public fun Modifier.focusable(enabled: Boolean = true, interactionState: InteractionState? = null): Modifier =
    this then FocusableModifier(enabled, interactionState)

internal class FocusableModifier(public val enabled: Boolean, public val interactionState: InteractionState?) :
    SemanticsModifier {
    override fun SemanticsPropertyReceiver.applySemantics() {
        focused = interactionState?.focused?.value ?: false
        disabled = !enabled
    }
}

public fun Modifier.focusProperties(
    canFocus: Boolean = true,
    next: FocusRequester? = null,
    previous: FocusRequester? = null,
): Modifier = this then FocusPropertiesModifier(canFocus, next, previous)

internal class FocusPropertiesModifier(
    public val canFocus: Boolean,
    public val next: FocusRequester?,
    public val previous: FocusRequester?,
) : Modifier.Element

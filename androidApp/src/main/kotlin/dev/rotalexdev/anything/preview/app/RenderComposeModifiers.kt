package dev.rotalexdev.anything.preview.app

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.rotalexdev.anything.preview.compose.DrawSize
import dev.rotalexdev.anything.preview.compose.ModifierSpec

@Composable
internal fun List<ModifierSpec>.toModifier(onAction: (String) -> Unit): Modifier {
    // Declared draw space for replaying recorded draw commands: the
    // size spec of the chain when written, else the core default.
    val declared = firstNotNullOfOrNull { spec ->
        when (spec) {
            is ModifierSpec.Size -> DrawSize(spec.width.value, spec.height.value)
            is ModifierSpec.RequiredSize -> DrawSize(spec.width.value, spec.height.value)
            else -> null
        }
    } ?: DrawSize.DEFAULT
    var result: Modifier = Modifier
    for (spec in this) {
        result = result.applySpec(spec, onAction, declared)
    }
    return result
}

@Composable
private fun Modifier.applySpec(spec: ModifierSpec, onAction: (String) -> Unit, declared: DrawSize): Modifier =
    applyLayoutSpec(spec) ?: applyAppearanceSpec(spec) ?: applyInteractionSpec(spec, onAction, declared) ?: this

@Composable
private fun Modifier.applyLayoutSpec(spec: ModifierSpec): Modifier? =
    applySizeSpec(spec) ?: applyConstraintSpec(spec) ?: applyLayoutMiscSpec(spec)

private fun Modifier.applySizeSpec(spec: ModifierSpec): Modifier? = when (spec) {
    is ModifierSpec.FillMaxSize -> fillMaxSize(spec.fraction.toFloat())
    is ModifierSpec.FillMaxWidth -> fillMaxWidth(spec.fraction.toFloat())
    is ModifierSpec.FillMaxHeight -> fillMaxHeight(spec.fraction.toFloat())
    is ModifierSpec.Width -> width(spec.width.value.dp)
    is ModifierSpec.Height -> height(spec.height.value.dp)
    is ModifierSpec.Size -> size(spec.width.value.dp, spec.height.value.dp)
    is ModifierSpec.RequiredWidth -> requiredWidth(spec.width.value.dp)
    is ModifierSpec.RequiredHeight -> requiredHeight(spec.height.value.dp)
    is ModifierSpec.RequiredSize -> requiredSize(spec.width.value.dp, spec.height.value.dp)

    else -> null
}

private fun Modifier.applyConstraintSpec(spec: ModifierSpec): Modifier? = when (spec) {
    is ModifierSpec.WidthIn -> widthIn(
        min = spec.min?.value?.dp ?: Dp.Unspecified,
        max = spec.max?.value?.dp ?: Dp.Unspecified,
    )

    is ModifierSpec.HeightIn -> heightIn(
        min = spec.min?.value?.dp ?: Dp.Unspecified,
        max = spec.max?.value?.dp ?: Dp.Unspecified,
    )

    is ModifierSpec.SizeIn -> sizeIn(
        minWidth = spec.minWidth?.value?.dp ?: Dp.Unspecified,
        minHeight = spec.minHeight?.value?.dp ?: Dp.Unspecified,
        maxWidth = spec.maxWidth?.value?.dp ?: Dp.Unspecified,
        maxHeight = spec.maxHeight?.value?.dp ?: Dp.Unspecified,
    )

    is ModifierSpec.DefaultMinSize -> defaultMinSize(
        minWidth = spec.minWidth?.value?.dp ?: Dp.Unspecified,
        minHeight = spec.minHeight?.value?.dp ?: Dp.Unspecified,
    )

    else -> null
}

@Composable
private fun Modifier.applyLayoutMiscSpec(spec: ModifierSpec): Modifier? = when (spec) {
    is ModifierSpec.Padding -> padding(
        start = spec.start.value.dp,
        top = spec.top.value.dp,
        end = spec.end.value.dp,
        bottom = spec.bottom.value.dp,
    )

    is ModifierSpec.Offset -> offset(spec.x.value.dp, spec.y.value.dp)
    is ModifierSpec.AspectRatio -> aspectRatio(spec.ratio.toFloat())
    ModifierSpec.WrapContentSize -> wrapContentSize()
    ModifierSpec.WrapContentWidth -> wrapContentWidth()
    ModifierSpec.WrapContentHeight -> wrapContentHeight()
    is ModifierSpec.Scroll -> if (spec.vertical) {
        verticalScroll(rememberScrollState(), reverseScrolling = spec.reverseScrolling)
    } else {
        horizontalScroll(rememberScrollState(), reverseScrolling = spec.reverseScrolling)
    }

    ModifierSpec.AnimateContentSize -> animateContentSize()
    else -> null
}

private fun Modifier.applyAppearanceSpec(spec: ModifierSpec): Modifier? = when (spec) {
    is ModifierSpec.Background -> background(Color(spec.color.argb))
    is ModifierSpec.Border -> border(spec.width.value.dp, Color(spec.color.argb))
    is ModifierSpec.Clip -> clip(RoundedCornerShape(8.dp))
    is ModifierSpec.Alpha -> alpha(spec.alpha.toFloat())
    is ModifierSpec.Shadow -> shadow(spec.elevation.value.dp, RoundedCornerShape(8.dp))
    is ModifierSpec.Rotate -> rotate(spec.degrees.toFloat())
    is ModifierSpec.Scale -> scale(spec.scaleX.toFloat(), spec.scaleY.toFloat())
    is ModifierSpec.GraphicsLayer -> graphicsLayer {
        spec.properties["alpha"]?.let { alpha = it.toFloat() }
        spec.properties["rotationX"]?.let { rotationX = it.toFloat() }
        spec.properties["rotationY"]?.let { rotationY = it.toFloat() }
        spec.properties["rotationZ"]?.let { rotationZ = it.toFloat() }
        spec.properties["scaleX"]?.let { scaleX = it.toFloat() }
        spec.properties["scaleY"]?.let { scaleY = it.toFloat() }
    }

    is ModifierSpec.ZIndex -> zIndex(spec.zIndex.toFloat())

    else -> null
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.applyInteractionSpec(
    spec: ModifierSpec,
    onAction: (String) -> Unit,
    declared: DrawSize,
): Modifier? = when (spec) {
    is ModifierSpec.TestTag -> testTag(spec.tag)
    ModifierSpec.SelectableGroup -> selectableGroup()
    is ModifierSpec.Blur -> blur(spec.radius.value.dp)
    ModifierSpec.Focusable -> focusable()
    is ModifierSpec.Clickable -> clickable { onAction(spec.actionId) }
    is ModifierSpec.CombinedClickable -> combinedClickable(
        onClick = { onAction(spec.actionId) },
        onLongClick = { onAction(spec.actionId) },
    )

    is ModifierSpec.Selectable -> selectable(selected = spec.selected) { onAction(spec.actionId) }
    is ModifierSpec.Toggleable -> toggleable(value = spec.value) { onAction(spec.actionId) }
    is ModifierSpec.TriStateToggleable -> triStateToggleable(
        state = when (spec.state.substringAfterLast('.')) {
            "On" -> ToggleableState.On
            "Indeterminate" -> ToggleableState.Indeterminate
            else -> ToggleableState.Off
        },
    ) { onAction(spec.actionId) }

    else -> applyPlatformSpec(spec, declared)
}

/** Focus/hover/insets/draw specs, split from the interaction specs. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.applyPlatformSpec(spec: ModifierSpec, declared: DrawSize): Modifier? = when (spec) {
    is ModifierSpec.Semantics -> spec.contentDescription?.let { description ->
        semantics { contentDescription = description }
    } ?: this

    is ModifierSpec.ClearAndSetSemantics -> clearAndSetSemantics {
        spec.contentDescription?.let { contentDescription = it }
    }

    is ModifierSpec.ProgressSemantics -> spec.value?.let { progressSemantics(it.toFloat()) } ?: this
    ModifierSpec.NestedScroll -> nestedScroll(remember { object : NestedScrollConnection {} })
    ModifierSpec.Hoverable -> hoverable(remember { MutableInteractionSource() })
    ModifierSpec.BringIntoViewRequester -> bringIntoViewRequester(remember { BringIntoViewRequester() })
    is ModifierSpec.FocusProperties -> focusProperties {
        spec.properties["canFocus"]?.let { canFocus = it == "true" }
    }

    ModifierSpec.FocusRequester -> focusRequester(remember { FocusRequester() })
    ModifierSpec.OnFocusChanged -> onFocusChanged { }
    ModifierSpec.OnPreviewKeyEvent -> onPreviewKeyEvent { false }
    ModifierSpec.OnGloballyPositioned -> onGloballyPositioned { }
    else -> applyDrawSpec(spec, declared)
}

/** Insets and recorded-draw specs, split from the platform specs. */
@Composable
private fun Modifier.applyDrawSpec(spec: ModifierSpec, declared: DrawSize): Modifier? = when (spec) {
    is ModifierSpec.WindowInsetsPadding -> when (spec.name) {
        "statusBarsPadding" -> statusBarsPadding()
        "navigationBarsPadding" -> navigationBarsPadding()
        "imePadding" -> imePadding()
        "safeDrawingPadding" -> safeDrawingPadding()
        else -> windowInsetsPadding(
            when (spec.insets?.substringAfterLast('.')) {
                "navigationBars" -> WindowInsets.navigationBars
                "ime" -> WindowInsets.ime
                "safeDrawing" -> WindowInsets.safeDrawing
                else -> WindowInsets.statusBars
            },
        )
    }

    // Recorded draw commands replay scaled from the declared space;
    // drawContent() markers paint the wrapped content in place.
    is ModifierSpec.DrawBehind -> drawBehind { replayDrawCommands(spec.commands, declared) }
    is ModifierSpec.DrawWithContent -> drawWithContent {
        val scope = this
        replayDrawCommands(spec.commands, declared) { scope.drawContent() }
    }

    is ModifierSpec.DrawWithCache -> drawWithCache {
        onDrawBehind { replayDrawCommands(spec.commands, declared) }
    }

    // Scope-bound (weight/align) or degraded specs are no-ops on this
    // surface; see RenderComposeNode KDoc.
    else -> null
}

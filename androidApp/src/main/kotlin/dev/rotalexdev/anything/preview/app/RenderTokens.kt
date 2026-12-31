package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.rotalexdev.anything.preview.compose.AlignmentToken
import dev.rotalexdev.anything.preview.compose.ArrangementToken
import dev.rotalexdev.anything.preview.compose.FontWeightToken
import dev.rotalexdev.anything.preview.compose.TextAlignToken

/** Token mappings from core preview values to real Compose values. */

internal fun ArrangementToken?.toVerticalArrangement(): Arrangement.Vertical = when (this) {
    is ArrangementToken.SpacedBy -> Arrangement.spacedBy(space.value.dp)
    ArrangementToken.SpaceBetween -> Arrangement.SpaceBetween
    ArrangementToken.SpaceAround -> Arrangement.SpaceAround
    ArrangementToken.SpaceEvenly -> Arrangement.SpaceEvenly
    ArrangementToken.Center -> Arrangement.Center
    ArrangementToken.Bottom -> Arrangement.Bottom
    else -> Arrangement.Top
}

internal fun ArrangementToken?.toHorizontalArrangement(): Arrangement.Horizontal = when (this) {
    is ArrangementToken.SpacedBy -> Arrangement.spacedBy(space.value.dp)
    ArrangementToken.SpaceBetween -> Arrangement.SpaceBetween
    ArrangementToken.SpaceAround -> Arrangement.SpaceAround
    ArrangementToken.SpaceEvenly -> Arrangement.SpaceEvenly
    ArrangementToken.Center -> Arrangement.Center
    ArrangementToken.End -> Arrangement.End
    else -> Arrangement.Start
}

internal fun AlignmentToken?.toHorizontalAlignment(): Alignment.Horizontal = when (this) {
    AlignmentToken.CenterHorizontally, AlignmentToken.Center -> Alignment.CenterHorizontally
    AlignmentToken.End -> Alignment.End
    else -> Alignment.Start
}

internal fun AlignmentToken?.toVerticalAlignment(): Alignment.Vertical = when (this) {
    AlignmentToken.CenterVertically, AlignmentToken.Center -> Alignment.CenterVertically
    AlignmentToken.Bottom -> Alignment.Bottom
    else -> Alignment.Top
}

internal fun AlignmentToken?.toBoxAlignment(): Alignment = when (this) {
    AlignmentToken.TopCenter -> Alignment.TopCenter
    AlignmentToken.TopEnd -> Alignment.TopEnd
    AlignmentToken.CenterStart -> Alignment.CenterStart
    AlignmentToken.Center -> Alignment.Center
    AlignmentToken.CenterEnd -> Alignment.CenterEnd
    AlignmentToken.BottomStart -> Alignment.BottomStart
    AlignmentToken.BottomCenter -> Alignment.BottomCenter
    AlignmentToken.BottomEnd -> Alignment.BottomEnd
    else -> Alignment.TopStart
}

internal fun FontWeightToken?.toFontWeight(): FontWeight? = when (this) {
    FontWeightToken.Thin -> FontWeight.Thin
    FontWeightToken.ExtraLight -> FontWeight.ExtraLight
    FontWeightToken.Light -> FontWeight.Light
    FontWeightToken.Normal -> FontWeight.Normal
    FontWeightToken.Medium -> FontWeight.Medium
    FontWeightToken.SemiBold -> FontWeight.SemiBold
    FontWeightToken.Bold -> FontWeight.Bold
    FontWeightToken.ExtraBold -> FontWeight.ExtraBold
    FontWeightToken.Black -> FontWeight.Black
    null -> null
}

internal fun TextAlignToken?.toTextAlign(): TextAlign? = when (this) {
    TextAlignToken.Start, TextAlignToken.Left -> TextAlign.Start
    TextAlignToken.Center -> TextAlign.Center
    TextAlignToken.End, TextAlignToken.Right -> TextAlign.End
    TextAlignToken.Justify -> TextAlign.Justify
    null -> null
}

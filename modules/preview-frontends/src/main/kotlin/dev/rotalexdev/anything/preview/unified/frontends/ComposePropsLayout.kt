package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.compose.ArrangementToken
import dev.rotalexdev.anything.preview.compose.ModifierSpec
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/*
 * Arrangement/alignment promotion into the render vocabulary, split from
 * ComposeProps so each file stays under the detekt function budget.
 */

/** Records [arrangement] under its Compose [key] and in the render vocabulary. */
internal fun PropBag.arrangementProps(key: String, arrangement: ArrangementToken?) {
    if (arrangement == null) return
    put(key, arrangement.toPropValue())
    arrangement.promoteInto(this)
}

/** Promotes the first `Modifier.align(...)` in the chain to `alignSelf`. */
internal fun PropBag.alignSelfFrom(modifiers: List<ModifierSpec>) {
    val align = modifiers.filterIsInstance<ModifierSpec.Align>().firstOrNull() ?: return
    enum("alignSelf", align.alignment.name)
}

/**
 * This arrangement in the render vocabulary: `spacedBy` is a flex `gap`
 * with start arrangement, every other token is the `arrangement` itself.
 */
internal fun ArrangementToken.promoteInto(bag: PropBag) {
    when (this) {
        is ArrangementToken.SpacedBy -> bag.dim("gap", space.value, DimUnit.DP)
        is ArrangementToken.Named -> bag.enum("arrangement", name, type = "Arrangement")
        else -> bag.enum("arrangement", this::class.simpleName, type = "Arrangement")
    }
}

internal fun ArrangementToken.toPropValue(): PropValue = when (this) {
    is ArrangementToken.SpacedBy -> PropValue.MapVal(
        mapOf("spacedBy" to PropValue.Dim(space.value, DimUnit.DP)),
    )
    is ArrangementToken.Named -> PropValue.EnumVal("Arrangement", name)
    else -> PropValue.EnumVal("Arrangement", this::class.simpleName ?: toString())
}


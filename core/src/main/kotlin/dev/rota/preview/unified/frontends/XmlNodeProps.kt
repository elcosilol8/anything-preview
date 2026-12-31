package dev.rota.preview.unified.frontends

import dev.rota.preview.unified.ir.DimUnit
import dev.rota.preview.unified.ir.PropValue
import dev.rota.preview.unified.ir.RefKind
import dev.rota.preview.xml.AppBarLayoutNode
import dev.rota.preview.xml.BottomNavigationNode
import dev.rota.preview.xml.ButtonNode
import dev.rota.preview.xml.CalendarViewNode
import dev.rota.preview.xml.CardNode
import dev.rota.preview.xml.ChipGroupNode
import dev.rota.preview.xml.ChipNode
import dev.rota.preview.xml.CollapsingToolbarNode
import dev.rota.preview.xml.CompoundNode
import dev.rota.preview.xml.ConstraintHelperNode
import dev.rota.preview.xml.ConstraintNode
import dev.rota.preview.xml.CoordinatorNode
import dev.rota.preview.xml.DatePickerNode
import dev.rota.preview.xml.DividerNode
import dev.rota.preview.xml.DrawerNode
import dev.rota.preview.xml.EditTextNode
import dev.rota.preview.xml.FabNode
import dev.rota.preview.xml.FrameNode
import dev.rota.preview.xml.GridLayoutNode
import dev.rota.preview.xml.ImageNode
import dev.rota.preview.xml.LinearNode
import dev.rota.preview.xml.NavigationViewNode
import dev.rota.preview.xml.NumberPickerNode
import dev.rota.preview.xml.ProgressNode
import dev.rota.preview.xml.RadioGroupNode
import dev.rota.preview.xml.RatingBarNode
import dev.rota.preview.xml.RecyclerNode
import dev.rota.preview.xml.RelativeNode
import dev.rota.preview.xml.ScrollNode
import dev.rota.preview.xml.SearchViewNode
import dev.rota.preview.xml.SeekBarNode
import dev.rota.preview.xml.SpinnerNode
import dev.rota.preview.xml.SwipeRefreshNode
import dev.rota.preview.xml.TabLayoutNode
import dev.rota.preview.xml.TableLayoutNode
import dev.rota.preview.xml.TableRowNode
import dev.rota.preview.xml.TextInputLayoutNode
import dev.rota.preview.xml.TextNode
import dev.rota.preview.xml.TimePickerNode
import dev.rota.preview.xml.ToolbarNode
import dev.rota.preview.xml.UiNode as XmlNode
import dev.rota.preview.xml.UnknownNode
import dev.rota.preview.xml.VideoViewNode
import dev.rota.preview.xml.ViewNode
import dev.rota.preview.xml.ViewPagerNode
import dev.rota.preview.xml.ViewStubNode
import dev.rota.preview.xml.WebViewNode

/*
 * XML node-specific props, grouped by widget family; the entry point and
 * kind/role mapping live in XmlConversion, common props in XmlCommonProps.
 */

/*
 * Node-specific props, grouped so each `when` stays small enough for the
 * detekt complexity gate that covers this package. The groups partition
 * the sealed hierarchy; a new XML node type that no group claims fails
 * loudly here instead of silently losing its props.
 */
internal fun XmlNode.nodePropsInto(bag: PropBag) {
    val handled = containerPropsInto(bag) ||
        structurePropsInto(bag) ||
        textPropsInto(bag) ||
        mediaPropsInto(bag) ||
        listPropsInto(bag) ||
        pickerPropsInto(bag)
    if (!handled) {
        error("no unified conversion for XML node $debugName (${this::class.simpleName})")
    }
}

private fun XmlNode.containerPropsInto(bag: PropBag): Boolean {
    when (this) {
        is LinearNode -> {
            bag.enum("orientation", orientation.name.lowercase())
            bag.enum("gravity", gravity.render())
            bag.numIfNot("weightSum", weightSum.toDouble(), 0.0)
            bag.boolIfNot("baselineAligned", baselineAligned, true)
        }
        is FrameNode -> bag.enum("gravity", gravity.render())
        is ConstraintNode, is RelativeNode, is SwipeRefreshNode, is TableRowNode -> Unit
        is ScrollNode -> {
            bag.bool("horizontal", horizontal)
            bag.boolIfNot("fillViewport", fillViewport, false)
        }
        is UnknownNode -> {
            bag.str("tagName", tagName)
            bag.map("rawAttributes", rawAttributes.mapValues { PropValue.Str(it.value) })
        }
        is CardNode -> {
            bag.bool("material", material)
            bag.numIfNot("strokeWidth", card.strokeWidthDp.toDouble(), 0.0)
            bag.color("strokeColor", card.strokeColor?.let { it.argb.toLong() and 0xFFFF_FFFFL })
            bag.boolIfNot("checkable", card.checkable, false)
            bag.boolIfNot("checked", card.checked, false)
        }
        is ChipGroupNode -> {
            bag.boolIfNot("singleSelection", singleSelection, false)
            bag.boolIfNot("selectionRequired", selectionRequired, false)
            bag.ref("checkedChipId", "id", checkedChipId)
        }
        is ToolbarNode -> {
            bag.bool("material", material)
            bag.str("title", title)
            bag.str("subtitle", subtitle)
            bag.ref("navigationIcon", "drawable", navigationIcon)
            bag.ref("menu", "menu", menu)
        }
        else -> return false
    }
    return true
}

private fun XmlNode.structurePropsInto(bag: PropBag): Boolean {
    when (this) {
        is TabLayoutNode -> {
            bag.str("tabMode", tabMode)
            bag.str("tabGravity", tabGravity)
            bag.numIfNot("selectedTabIndex", selectedTabIndex.toDouble(), 0.0)
        }
        is RadioGroupNode -> {
            bag.enum("orientation", orientation.name.lowercase())
            bag.ref("checkedButtonId", "id", checkedButtonId)
        }
        is TextInputLayoutNode -> {
            bag.str("hint", hint)
            bag.str("helperText", helperText)
            bag.str("errorText", errorText)
            bag.str("boxBackgroundMode", boxBackgroundMode)
            bag.str("endIconMode", endIconMode)
        }
        is AppBarLayoutNode -> bag.boolIfNot("expanded", expanded, true)
        is GridLayoutNode -> {
            bag.num("columnCount", columnCount)
            bag.numIfNot("rowCount", rowCount.toDouble(), 0.0)
            bag.enum("orientation", orientation.name.lowercase())
        }
        is TableLayoutNode -> {
            bag.list("stretchColumns", stretchColumns.map { PropValue.Num(it.toDouble()) })
            bag.list("shrinkColumns", shrinkColumns.map { PropValue.Num(it.toDouble()) })
        }
        is ViewStubNode -> {
            bag.ref("inflatedLayout", "layout", inflatedLayout)
            bag.ref("inflatedId", "id", inflatedId)
        }
        is DrawerNode -> {
            bag.str("openDrawer", openDrawer)
            bag.color("scrimColor", scrimColor?.let { it.argb.toLong() and 0xFFFF_FFFFL })
        }
        is CoordinatorNode ->
            bag.color("statusBarBackground", statusBarBackground?.let { it.argb.toLong() and 0xFFFF_FFFFL })
        is CollapsingToolbarNode -> {
            bag.str("title", title)
            bag.color("contentScrim", contentScrim?.let { it.argb.toLong() and 0xFFFF_FFFFL })
            bag.color("statusBarScrim", statusBarScrim?.let { it.argb.toLong() and 0xFFFF_FFFFL })
            bag.numIfNot("scrimAnimationDurationMs", scrimAnimationDurationMs.toDouble(), 600.0)
            bag.enum("expandedTitleGravity", expandedTitleGravity?.render())
        }
        else -> return false
    }
    return true
}

private fun XmlNode.textPropsInto(bag: PropBag): Boolean {
    when (this) {
        is TextNode -> {
            bag.str("text", text)
            bag.str("hint", hint)
            style.into(bag)
        }
        is ButtonNode -> {
            bag.str("text", text)
            bag.ref("icon", "drawable", icon)
            style.into(bag)
        }
        is EditTextNode -> {
            bag.str("text", text)
            bag.str("hint", hint)
            bag.str("inputType", inputType)
            style.into(bag)
        }
        is CompoundNode -> {
            bag.enum("compoundKind", kind.name.lowercase())
            bag.str("text", text)
            bag.bool("checked", checked)
            style.into(bag)
        }
        is ChipNode -> {
            bag.str("text", text)
            bag.bool("checked", checked)
            bag.boolIfNot("checkable", checkable, false)
            bag.ref("icon", "drawable", icon)
            bag.boolIfNot("closeIconVisible", closeIconVisible, false)
            style.into(bag)
        }
        is SearchViewNode -> {
            bag.str("queryHint", queryHint)
            bag.str("query", query)
            bag.boolIfNot("iconifiedByDefault", iconifiedByDefault, true)
            bag.boolIfNot("submitButtonEnabled", submitButtonEnabled, false)
            bag.numIfNot("maxWidth", maxWidthDp.toDouble(), 0.0)
            style.into(bag)
        }
        is FabNode -> {
            bag.ref("icon", "drawable", icon)
            bag.str("text", text)
            bag.bool("extended", extended)
            bag.str("size", size)
        }
        else -> return false
    }
    return true
}

private fun XmlNode.mediaPropsInto(bag: PropBag): Boolean {
    when (this) {
        is ImageNode -> {
            bag.ref("source", "drawable", source)
            bag.enum("scaleType", scaleType.name.lowercase())
            bag.color("tint", tint?.let { it.argb.toLong() and 0xFFFF_FFFFL })
            bag.boolIfNot("adjustViewBounds", adjustViewBounds, false)
        }
        is ProgressNode -> {
            bag.bool("indeterminate", indeterminate)
            bag.num("progress", progress)
            bag.num("max", max)
            bag.bool("horizontal", horizontal)
        }
        is ViewNode -> bag.boolIfNot("isSpace", isSpace, false)
        else -> return false
    }
    return true
}

private fun XmlNode.listPropsInto(bag: PropBag): Boolean {
    when (this) {
        is RecyclerNode -> {
            bag.enum("recyclerKind", kind.name.lowercase())
            bag.str("layoutManager", layoutManager)
            bag.enum("orientation", orientation.name.lowercase())
            bag.num("spanCount", spanCount)
            bag.boolIfNot("reverseLayout", reverseLayout, false)
            bag.ref("itemLayout", "layout", itemLayout)
            bag.numIfNot("dividerHeight", dividerHeightDp.toDouble(), 0.0)
            bag.num("numColumns", numColumns)
            bag.str("choiceMode", choiceMode)
            bag.numIfNot("horizontalSpacing", horizontalSpacingDp.toDouble(), 0.0)
            bag.numIfNot("verticalSpacing", verticalSpacingDp.toDouble(), 0.0)
            bag.numIfNot("columnWidth", columnWidthDp.toDouble(), 0.0)
        }
        is BottomNavigationNode -> {
            bag.enum("navigationKind", kind.name.lowercase())
            bag.ref("menu", "menu", menu)
            bag.str("labelVisibilityMode", labelVisibilityMode)
            bag.ref("selectedItemId", "id", selectedItemId)
        }
        is NavigationViewNode -> {
            bag.ref("menu", "menu", menu)
            bag.ref("headerLayout", "layout", headerLayout)
        }
        is ViewPagerNode -> {
            bag.enum("orientation", orientation.name.lowercase())
            bag.num("offscreenPageLimit", offscreenPageLimit)
        }
        is SeekBarNode -> {
            bag.num("progress", progress)
            bag.num("min", min)
            bag.num("max", max)
        }
        is RatingBarNode -> {
            bag.num("rating", rating)
            bag.num("numStars", numStars)
            bag.num("stepSize", stepSize)
            bag.boolIfNot("isIndicator", isIndicator, false)
        }
        is SpinnerNode -> {
            bag.list("entries", entries.map { PropValue.Str(it) })
            bag.str("prompt", prompt)
            bag.str("mode", mode)
        }
        is DividerNode -> {
            bag.bool("vertical", vertical)
            bag.dim("thickness", thicknessDp.toDouble(), DimUnit.DP)
            bag.numIfNot("insetStart", insetStartDp.toDouble(), 0.0)
            bag.numIfNot("insetEnd", insetEndDp.toDouble(), 0.0)
            bag.color("color", color?.let { it.argb.toLong() and 0xFFFF_FFFFL })
        }
        is ConstraintHelperNode -> {
            bag.enum("helperKind", kind.name.lowercase())
            bag.enum("orientation", orientation.name.lowercase())
            bag.map(
                "guide",
                propsOf {
                    num("begin", guide.beginDp)
                    num("end", guide.endDp)
                    num("percent", guide.percent)
                }.asMap(),
            )
            bag.enum("barrierDirection", barrierDirection.name.lowercase())
            bag.list("referencedIds", referencedIds.map { PropValue.Ref(RefKind("id"), it) })
        }
        is WebViewNode -> {
            bag.str("url", url)
            bag.numIfNot("initialScale", initialScale.toDouble(), 0.0)
        }
        is VideoViewNode -> bag.str("source", source)
        else -> return false
    }
    return true
}

private fun XmlNode.pickerPropsInto(bag: PropBag): Boolean {
    when (this) {
        is DatePickerNode -> {
            bag.str("date", date?.toIsoString())
            bag.enum("mode", mode.name.lowercase())
            bag.str("minDate", minDate?.toIsoString())
            bag.str("maxDate", maxDate?.toIsoString())
            bag.num("startYear", startYear)
            bag.num("endYear", endYear)
            bag.boolIfNot("calendarViewShown", calendarViewShown, true)
            bag.boolIfNot("spinnersShown", spinnersShown, true)
        }
        is TimePickerNode -> {
            bag.num("hour", hour)
            bag.num("minute", minute)
            bag.bool("is24HourView", is24HourView)
            bag.enum("mode", mode.name.lowercase())
        }
        is CalendarViewNode -> {
            bag.str("date", date?.toIsoString())
            bag.num("firstDayOfWeek", firstDayOfWeek)
            bag.str("minDate", minDate?.toIsoString())
            bag.str("maxDate", maxDate?.toIsoString())
            bag.boolIfNot("showWeekNumber", showWeekNumber, false)
        }
        is NumberPickerNode -> {
            bag.num("minValue", minValue)
            bag.num("maxValue", maxValue)
            bag.num("value", value)
            bag.boolIfNot("wrapSelectorWheel", wrapSelectorWheel, true)
        }
        else -> return false
    }
    return true
}

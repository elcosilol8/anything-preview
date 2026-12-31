package dev.rotalexdev.anything.preview.xml

/**
 * Honest coverage accounting for the XML layout interpreter.
 *
 * The denominator is a curated reference set of tags that actually appear in
 * hand-written Android layout files: framework widgets/layouts
 * (`android.widget`, `android.view`), AndroidX (AppCompat, ConstraintLayout,
 * RecyclerView, SwipeRefreshLayout, ViewPager2, Fragment), Material
 * Components (`com.google.android.material.*`) and the structural elements
 * (`<merge>`, `<include>`, DataBinding `<layout>`, `<view>`, `<fragment>`).
 * It is deliberately **not** "every class in `android.widget`" and it does
 * not count the name catalogs under `xml/expansion/` — a catalog entry is a
 * string, not support. Tags are keyed by simple name because the interpreter
 * matches fully-qualified class names by simple name, so
 * `com.google.android.material.card.MaterialCardView` and `MaterialCardView`
 * are the same entry.
 *
 * Levels:
 * - [SupportLevel.SUPPORTED]: interpreted into a typed [UiNode] (adapter- or
 *   menu-driven widgets become typed placeholders carrying their declared
 *   properties; their runtime items are not inflated), laid out by
 *   [LayoutEngine] and rendered by the Android preview. Never an
 *   [UnknownNode], never an `UNKNOWN_TAG` diagnostic.
 * - [SupportLevel.DEGRADED]: previewed with a declared loss of semantics
 *   (stacked as a frame, mapped to a simpler widget, or an [UnknownNode] for
 *   `<view>`/`<fragment>`); always announced with an info/warning diagnostic.
 * - [SupportLevel.UNSUPPORTED]: becomes an [UnknownNode] with a warning.
 *
 * This object is the single source of truth: the interpreter consults it for
 * its diagnostics, percentages are computed from [reference] (never written
 * by hand), and the conformance test interprets every reference tag and
 * checks the observed behavior against the declared level.
 */

public enum class SupportLevel { SUPPORTED, DEGRADED, UNSUPPORTED }

public enum class TagCategory(val label: String) {
    STRUCTURE("Structure"),
    LAYOUTS("Layouts"),
    TEXT_AND_INPUT("Text & input"),
    SELECTION("Selection"),
    NAVIGATION("Navigation & paging"),
    MEDIA_AND_MISC("Media & misc"),
    UNSUPPORTED("Not modeled"),
}

public data class TagCoverage(
    /** Simple tag name as written in a layout, e.g. `MaterialCardView`. */
    public val tag: String,
    public val category: TagCategory,
    public val level: SupportLevel,
    /** What the preview does with the tag, including declared limits. */
    public val note: String,
)

public object XmlCoverage {
    /** The curated reference set; see the file KDoc for scope and source. */
    public val reference: List<TagCoverage> = coverageReference {
        structure {
            supported("merge", "Root merge; nested merge inlines children")
            supported("include", "Resolved from the resource table/provider, id/size overridable")
            supported("layout", "DataBinding root; <data> ignored, binding expressions dropped")
            degraded("view", "Custom class previewed as an unknown container")
            degraded("fragment", "Fragment class previewed as an unknown container")
            degraded("FragmentContainerView", "Fragment host previewed as an unknown container")
        }
        layouts {
            supported("LinearLayout", "Orientation, weights, gravity")
            supported("FrameLayout", "Gravity stacking")
            supported("RelativeLayout", "Sibling/parent rules resolved by dependency; cycles diagnosed")
            supported("ConstraintLayout", "Anchors, bias, ratio, chains, helpers")
            supported(
                "CoordinatorLayout",
                "Typed node, anchor positioning; behavior names recorded, scroll not simulated",
            )
            supported("DrawerLayout", "Main content plus drawer overlay at declared width (tools:openDrawer)")
            supported("ScrollView", "Vertical scroll host, fillViewport")
            supported("NestedScrollView", "Vertical scroll host, fillViewport")
            supported("HorizontalScrollView", "Horizontal scroll host, fillViewport")
            supported("GridLayout", "Column/row flow, spans and weights")
            supported("TableLayout", "Rows stack; stretch/shrink columns recorded")
            supported("TableRow", "Cells share row width; fixed-dp cells keep size")
            supported("RadioGroup", "Orientation and checkedButton recorded")
            supported("ChipGroup", "Chips flow and wrap; selection props recorded")
            supported("AppBarLayout", "Vertical stack of app-bar children")
            supported(
                "CollapsingToolbarLayout",
                "Typed node in expanded state; title/scrims/collapseMode recorded, collapse not simulated",
            )
            supported("SwipeRefreshLayout", "Frame-like host for the scrollable child")
            supported("CardView", "Rounded elevated surface with children")
            supported("MaterialCardView", "Corner radius, stroke, checkable state")
        }
        textAndInput {
            supported("TextView", "Text, hint, style, wrapping")
            supported("AppCompatTextView", "As TextView")
            supported("MaterialTextView", "As TextView")
            supported("EditText", "Text, hint, inputType")
            supported("AppCompatEditText", "As EditText")
            supported("TextInputEditText", "As EditText")
            supported("TextInputLayout", "Hint/helper/error chrome around the edit text")
            supported("AutoCompleteTextView", "As EditText")
            supported("MultiAutoCompleteTextView", "As EditText")
            supported("Button", "Text, icon, themed background")
            supported("MaterialButton", "Text, icon, themed background")
            supported("AppCompatButton", "As Button")
            supported("ImageButton", "As Button (icon-only in practice)")
            supported("Chip", "Text, checked/checkable, icon, close icon")
            supported("Spinner", "Entries from @array when known, prompt, mode")
            supported("SearchView", "Query hint/query, iconified state, submit button")
            supported("CheckedTextView", "Checkable text row")
        }
        selection {
            supported("CheckBox", "Checked state and label")
            supported("AppCompatCheckBox", "As CheckBox")
            supported("MaterialCheckBox", "As CheckBox")
            supported("RadioButton", "Checked state and label")
            supported("AppCompatRadioButton", "As RadioButton")
            supported("MaterialRadioButton", "As RadioButton")
            supported("Switch", "Checked state and label")
            supported("SwitchCompat", "As Switch")
            supported("SwitchMaterial", "As Switch")
            supported("ToggleButton", "Checked state and label")
        }
        navigation {
            supported("Toolbar", "Title, subtitle, navigation icon, menu, custom views")
            supported("MaterialToolbar", "Title, subtitle, navigation icon, menu, custom views")
            supported("BottomNavigationView", "Placeholder: menu name and selection, items not inflated")
            supported("NavigationRailView", "Placeholder: menu name and selection, items not inflated")
            supported("NavigationView", "Placeholder: menu and header layout names")
            supported("TabLayout", "TabItem children, mode/gravity/selection recorded")
            supported("TabItem", "Tab label (and icon name) inside TabLayout")
            supported("ViewPager2", "Placeholder: orientation and offscreen limit, pages not inflated")
            supported("RecyclerView", "Placeholder: layout manager/span/item layout, items not inflated")
            supported("ListView", "Placeholder: divider height/choice mode/item layout, items not inflated")
            supported("GridView", "Placeholder: numColumns/spacing/choice mode, items not inflated")
            supported("ViewStub", "Placeholder; stubbed layout inlined when its source is known")
        }
        mediaAndMisc {
            supported("ImageView", "Source name, scaleType, tint")
            supported("AppCompatImageView", "As ImageView")
            supported("ShapeableImageView", "As ImageView")
            supported("ProgressBar", "Indeterminate/progress/max")
            supported("CircularProgressIndicator", "Indeterminate/progress/max")
            supported("LinearProgressIndicator", "Horizontal progress")
            supported("SeekBar", "Progress/min/max slider")
            supported("AppCompatSeekBar", "As SeekBar")
            supported("RatingBar", "Rating, numStars, stepSize, indicator")
            supported("FloatingActionButton", "Icon and size")
            supported("ExtendedFloatingActionButton", "Icon and label")
            supported("MaterialDivider", "Thickness, insets, color, orientation")
            supported("View", "Plain rectangle")
            supported("Space", "Empty space")
            supported("Guideline", "Anchor line at begin/end/percent")
            supported("Barrier", "Anchor at the extreme edge of referenced views")
            supported("Group", "Visibility propagated to referenced views")
            supported("WebView", "Placeholder: declared URL in browser chrome, page not loaded")
            supported("VideoView", "Placeholder: declared source on a video surface, not played")
            supported("DatePicker", "Declared date/mode/min/max; calendar grid or spinner wheels")
            supported("TimePicker", "Declared time/mode/24h; clock face or spinner wheels")
            supported("CalendarView", "Month grid for the declared date and firstDayOfWeek")
            supported("NumberPicker", "Wheel over declared min/max/value with wrap")
        }
    }

    private val byTag: Map<String, TagCoverage> = reference.associateBy { it.tag }

    public val total: Int get() = reference.size

    public fun tags(level: SupportLevel): List<TagCoverage> = reference.filter { it.level == level }

    public val supported: List<TagCoverage> get() = tags(SupportLevel.SUPPORTED)
    public val degraded: List<TagCoverage> get() = tags(SupportLevel.DEGRADED)
    public val unsupported: List<TagCoverage> get() = tags(SupportLevel.UNSUPPORTED)

    /** Declared level for a simple tag name, or `null` outside the reference set. */
    public fun levelOf(tag: String): SupportLevel? = byTag[tag.substringAfterLast('.')]?.level

    /** Declared coverage entry for a simple tag name, or `null` if unlisted. */
    public fun entryOf(tag: String): TagCoverage? = byTag[tag.substringAfterLast('.')]

    /** Percentage of the reference set at [level], computed from [reference]. */
    public fun percent(level: SupportLevel): Double = if (total == 0) 0.0 else tags(level).size * 100.0 / total

    /** Supported + degraded: tags that preview with at most declared losses. */
    public fun previewablePercent(): Double = percent(SupportLevel.SUPPORTED) + percent(SupportLevel.DEGRADED)

    /** One-line summary, e.g. for a README badge or a test assertion message. */
    public fun summary(): String =
        "XML coverage: ${supported.size}/$total supported (${percent(SupportLevel.SUPPORTED).oneDecimal()}%), " +
            "${degraded.size} degraded, ${unsupported.size} unsupported " +
            "of the curated reference set"

    /** Markdown table of the whole reference set, grouped by category. */
    public fun markdownTable(): String = buildString {
        appendLine("| Tag | Category | Level | Preview behavior |")
        appendLine("|---|---|---|---|")
        for (entry in reference) {
            appendLine(
                "| `${entry.tag}` | ${entry.category.label} | " +
                    "${entry.level.name.lowercase()} | ${entry.note} |",
            )
        }
    }.trimEnd()

    private fun Double.oneDecimal(): String = "%.1f".format(java.util.Locale.ROOT, this)
}

@DslMarker
public annotation class CoverageDsl

/** Builder for the reference set; one block per [TagCategory]. */
@CoverageDsl
public class CoverageBuilder internal constructor() {
    private val entries = mutableListOf<TagCoverage>()

    public fun structure(block: CategoryBuilder.() -> Unit) = category(TagCategory.STRUCTURE, block)
    public fun layouts(block: CategoryBuilder.() -> Unit) = category(TagCategory.LAYOUTS, block)
    public fun textAndInput(block: CategoryBuilder.() -> Unit) = category(TagCategory.TEXT_AND_INPUT, block)
    public fun selection(block: CategoryBuilder.() -> Unit) = category(TagCategory.SELECTION, block)
    public fun navigation(block: CategoryBuilder.() -> Unit) = category(TagCategory.NAVIGATION, block)
    public fun mediaAndMisc(block: CategoryBuilder.() -> Unit) = category(TagCategory.MEDIA_AND_MISC, block)
    public fun unsupported(block: CategoryBuilder.() -> Unit) = category(TagCategory.UNSUPPORTED, block)

    private fun category(category: TagCategory, block: CategoryBuilder.() -> Unit) {
        CategoryBuilder(category, entries).apply(block)
    }

    internal fun build(): List<TagCoverage> {
        val duplicates = entries.groupBy { it.tag }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate coverage tags: $duplicates" }
        return entries.toList()
    }
}

@CoverageDsl
public class CategoryBuilder internal constructor(
    private val category: TagCategory,
    private val entries: MutableList<TagCoverage>,
) {
    public fun supported(tag: String, note: String) = add(tag, SupportLevel.SUPPORTED, note)
    public fun degraded(tag: String, note: String) = add(tag, SupportLevel.DEGRADED, note)
    public fun unsupported(tag: String, note: String) = add(tag, SupportLevel.UNSUPPORTED, note)

    private fun add(tag: String, level: SupportLevel, note: String) {
        entries += TagCoverage(tag, category, level, note)
    }
}

public fun coverageReference(block: CoverageBuilder.() -> Unit): List<TagCoverage> =
    CoverageBuilder().apply(block).build()

package dev.rotalexdev.anything.preview.xml.ide

import dev.rotalexdev.anything.preview.xml.resources.ResCodes
import dev.rotalexdev.anything.preview.xml.resources.ResDiagnostic
import dev.rotalexdev.anything.preview.xml.resources.ResSeverity
import dev.rotalexdev.anything.preview.xml.resources.XmlAttr
import dev.rotalexdev.anything.preview.xml.resources.XmlElement

/**
 * Degradation placeholders (10A): an unknown component NEVER breaks the
 * preview. It becomes a visible, sized, clickable placeholder that keeps
 * its original tag, attributes and children (children still render), plus
 * a warning diagnostic with a did-you-mean suggestion when a known tag is
 * close. The same applies to `<view class="...">`, `<fragment>` and custom
 * fully-qualified class names the preview has no renderer for.
 */
public data class PlaceholderNode(
    /** Original tag as written, e.g. `com.example.ChartView` or `TextVeiw`. */
    public val originalTag: String,
    public val label: String,
    public val reason: String,
    public val attributes: List<XmlAttr>,
    public val children: List<XmlElement>,
    public val span: dev.rotalexdev.anything.preview.xml.resources.ResSpan,
    /** Closest known tag, when one is plausibly what the author meant. */
    public val suggestion: String?,
    /** Minimum size so the placeholder is visible/clickable even with wrap_content. */
    public val minWidthDp: Int = 48,
    public val minHeightDp: Int = 48,
) {
    public val idName: String?
        get() = attributes.firstOrNull { it.localName == "id" }?.value
            ?.substringAfterLast('/')
}

public object KnownTags {
    /** Tags the XML frontend renders natively (common Android + Material + ConstraintLayout). */
    public val ALL: Set<String> = setOf(
        "LinearLayout", "FrameLayout", "RelativeLayout", "ConstraintLayout", "CoordinatorLayout",
        "DrawerLayout", "ScrollView", "HorizontalScrollView", "NestedScrollView", "GridLayout",
        "TableLayout", "TableRow", "ViewFlipper", "ViewSwitcher", "ViewStub", "include", "merge",
        "TextView", "Button", "EditText", "ImageView", "ImageButton", "CheckBox", "RadioButton",
        "RadioGroup", "Switch", "ToggleButton", "CheckedTextView", "ProgressBar", "SeekBar",
        "RatingBar", "Spinner", "WebView", "VideoView", "CalendarView", "DatePicker", "TimePicker",
        "NumberPicker", "SearchView", "Toolbar", "View", "Space", "SurfaceView", "TextureView",
        "RecyclerView", "ListView", "GridView", "ViewPager", "ViewPager2",
        "MaterialButton", "MaterialCardView", "CardView", "Chip", "ChipGroup",
        "TextInputLayout", "TextInputEditText", "FloatingActionButton", "ExtendedFloatingActionButton",
        "BottomNavigationView", "NavigationView", "NavigationRailView", "TabLayout",
        "AppBarLayout", "CollapsingToolbarLayout", "SwipeRefreshLayout", "MaterialToolbar",
        "Guideline", "Barrier", "Group", "Layer", "Placeholder", "MotionLayout",
        "FragmentContainerView", "fragment", "view",
    )

    public fun isKnown(tag: String): Boolean {
        val local = tag.substringAfterLast('.')
        // Fully-qualified names of known widgets are known; custom classes are not.
        return local in ALL &&
            (
                tag == local ||
                    tag.startsWith("android.") ||
                    tag.startsWith("androidx.") ||
                    tag.startsWith("com.google.android.material.")
                )
    }

    /** Closest known tag by edit distance, or null when nothing is close. */
    public fun suggest(tag: String): String? {
        val local = tag.substringAfterLast('.')
        val best = ALL.minByOrNull { levenshtein(local.lowercase(), it.lowercase()) } ?: return null
        val distance = levenshtein(local.lowercase(), best.lowercase())
        val threshold = maxOf(2, local.length / 3)
        return if (distance <= threshold) best else null
    }

    public fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }
}

public object Degrader {
    /**
     * Turns an element into a placeholder when its tag is unknown; returns
     * null for known tags (caller renders normally). `<view class="X">` and
     * `<fragment android:name="X">` degrade with the class as the label.
     */
    public fun degrade(element: XmlElement): Pair<PlaceholderNode, ResDiagnostic>? {
        val tag = element.name
        val customClass = when (element.localName) {
            "view" -> element.attrValue("class")
            "fragment", "FragmentContainerView" -> element.attrValue("name")
            else -> null
        }
        if (customClass == null && KnownTags.isKnown(tag)) return null
        val label = customClass?.substringAfterLast('.') ?: tag.substringAfterLast('.')
        val suggestion = if (customClass == null) KnownTags.suggest(tag) else null
        val reason = when {
            customClass != null -> "custom class '$customClass' has no preview renderer"
            suggestion != null -> "unknown tag <$tag>; did you mean <$suggestion>?"
            else -> "unknown tag <$tag>"
        }
        val node = PlaceholderNode(
            originalTag = tag,
            label = label,
            reason = reason,
            attributes = element.attrs,
            children = element.children,
            span = element.span,
            suggestion = suggestion,
        )
        val diagnostic =
            ResDiagnostic(ResSeverity.WARNING, ResCodes.UNKNOWN_TAG, "$reason; placeholder shown", element.span)
        return node to diagnostic
    }

    /** Walks a tree collecting every degraded node; known subtrees still descend. */
    public fun collectDegraded(root: XmlElement): List<Pair<PlaceholderNode, ResDiagnostic>> =
        root.walk().mapNotNull { degrade(it) }.toList()
}

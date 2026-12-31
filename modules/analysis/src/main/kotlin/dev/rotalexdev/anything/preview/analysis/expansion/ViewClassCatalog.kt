package dev.rotalexdev.anything.preview.analysis.expansion

/** Known Android view classes for layout validation and completion. */
public data class ViewClassInfo(public val fqcn: String, public val kind: String, public val description: String) {
    public val simpleName: String get() = fqcn.substringAfterLast('.')
    public val packageName: String get() = fqcn.substringBeforeLast('.')
}

internal object ViewClassChunk1 {
    public val entries: List<ViewClassInfo> = listOf(
        ViewClassInfo(
            "android.view.View",
            "base",
            "Root of the view hierarchy.",
        ),
        ViewClassInfo(
            "android.view.ViewGroup",
            "layout",
            "Container for child views.",
        ),
        ViewClassInfo(
            "android.widget.FrameLayout",
            "layout",
            "Stacks children in a frame.",
        ),
        ViewClassInfo(
            "android.widget.LinearLayout",
            "layout",
            "Row or column arrangement.",
        ),
        ViewClassInfo(
            "android.widget.RelativeLayout",
            "layout",
            "Relative positioning (legacy).",
        ),
        ViewClassInfo(
            "android.widget.GridLayout",
            "layout",
            "Grid arrangement.",
        ),
        ViewClassInfo(
            "androidx.constraintlayout.widget.ConstraintLayout",
            "layout",
            "Constraint-based layout.",
        ),
        ViewClassInfo(
            "androidx.constraintlayout.widget.Guideline",
            "layout",
            "Invisible constraint guideline.",
        ),
        ViewClassInfo(
            "androidx.constraintlayout.widget.Barrier",
            "layout",
            "Barrier over referenced views.",
        ),
        ViewClassInfo(
            "androidx.constraintlayout.widget.Group",
            "layout",
            "Visibility group of views.",
        ),
        ViewClassInfo(
            "androidx.coordinatorlayout.widget.CoordinatorLayout",
            "layout",
            "Behavior-coordinating layout.",
        ),
        ViewClassInfo(
            "com.google.android.material.appbar.AppBarLayout",
            "layout",
            "App bar container.",
        ),
        ViewClassInfo(
            "com.google.android.material.appbar.CollapsingToolbarLayout",
            "layout",
            "Collapsing toolbar.",
        ),
        ViewClassInfo(
            "android.widget.ScrollView",
            "scroll",
            "Vertical scrolling container.",
        ),
        ViewClassInfo(
            "android.widget.HorizontalScrollView",
            "scroll",
            "Horizontal scrolling container.",
        ),
    )
}

internal object ViewClassChunk2 {
    public val entries: List<ViewClassInfo> = listOf(
        ViewClassInfo(
            "androidx.core.widget.NestedScrollView",
            "scroll",
            "Nested-scrolling scroll view.",
        ),
        ViewClassInfo(
            "androidx.recyclerview.widget.RecyclerView",
            "list",
            "Recycling list/grid.",
        ),
        ViewClassInfo(
            "android.widget.ListView",
            "list",
            "Legacy list.",
        ),
        ViewClassInfo(
            "android.widget.GridView",
            "list",
            "Legacy grid.",
        ),
        ViewClassInfo(
            "androidx.viewpager2.widget.ViewPager2",
            "pager",
            "Paged horizontal/vertical swiping.",
        ),
        ViewClassInfo(
            "androidx.viewpager.widget.ViewPager",
            "pager",
            "Legacy pager.",
        ),
        ViewClassInfo(
            "android.widget.TextView",
            "text",
            "Displays text.",
        ),
        ViewClassInfo(
            "android.widget.EditText",
            "input",
            "Editable text.",
        ),
        ViewClassInfo(
            "com.google.android.material.textfield.TextInputLayout",
            "input",
            "Material text field container.",
        ),
        ViewClassInfo(
            "com.google.android.material.textfield.TextInputEditText",
            "input",
            "Material editable text.",
        ),
        ViewClassInfo(
            "android.widget.Button",
            "input",
            "Push button.",
        ),
        ViewClassInfo(
            "com.google.android.material.button.MaterialButton",
            "input",
            "Material button.",
        ),
        ViewClassInfo(
            "android.widget.ImageButton",
            "input",
            "Button with image.",
        ),
        ViewClassInfo(
            "com.google.android.material.floatingactionbutton.FloatingActionButton",
            "input",
            "Floating action button.",
        ),
        ViewClassInfo(
            "com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton",
            "input",
            "Extended FAB with label.",
        ),
    )
}

internal object ViewClassChunk3 {
    public val entries: List<ViewClassInfo> = listOf(
        ViewClassInfo(
            "android.widget.CheckBox",
            "input",
            "Checkbox.",
        ),
        ViewClassInfo(
            "android.widget.RadioButton",
            "input",
            "Radio button.",
        ),
        ViewClassInfo(
            "android.widget.RadioGroup",
            "input",
            "Radio group container.",
        ),
        ViewClassInfo(
            "android.widget.Switch",
            "input",
            "Switch toggle.",
        ),
        ViewClassInfo(
            "com.google.android.material.materialswitch.MaterialSwitch",
            "input",
            "Material switch.",
        ),
        ViewClassInfo(
            "com.google.android.material.checkbox.MaterialCheckBox",
            "input",
            "Material checkbox.",
        ),
        ViewClassInfo(
            "com.google.android.material.radiobutton.MaterialRadioButton",
            "input",
            "Material radio.",
        ),
        ViewClassInfo(
            "android.widget.ToggleButton",
            "input",
            "Toggle button.",
        ),
        ViewClassInfo(
            "android.widget.SeekBar",
            "input",
            "Seek slider.",
        ),
        ViewClassInfo(
            "com.google.android.material.slider.Slider",
            "input",
            "Material slider.",
        ),
        ViewClassInfo(
            "com.google.android.material.slider.RangeSlider",
            "input",
            "Material range slider.",
        ),
        ViewClassInfo(
            "android.widget.RatingBar",
            "input",
            "Star rating.",
        ),
        ViewClassInfo(
            "android.widget.Spinner",
            "input",
            "Dropdown selector.",
        ),
        ViewClassInfo(
            "android.widget.AutoCompleteTextView",
            "input",
            "Autocomplete text.",
        ),
        ViewClassInfo(
            "android.widget.ImageView",
            "media",
            "Displays an image.",
        ),
    )
}

internal object ViewClassChunk4 {
    public val entries: List<ViewClassInfo> = listOf(
        ViewClassInfo(
            "android.widget.VideoView",
            "media",
            "Video playback view.",
        ),
        ViewClassInfo(
            "android.view.SurfaceView",
            "media",
            "Dedicated drawing surface.",
        ),
        ViewClassInfo(
            "android.view.TextureView",
            "media",
            "Texture-backed view.",
        ),
        ViewClassInfo(
            "android.webkit.WebView",
            "web",
            "Embedded web browser.",
        ),
        ViewClassInfo(
            "android.widget.ProgressBar",
            "feedback",
            "Progress indicator.",
        ),
        ViewClassInfo(
            "com.google.android.material.progressindicator.LinearProgressIndicator",
            "feedback",
            "Material linear progress.",
        ),
        ViewClassInfo(
            "com.google.android.material.progressindicator.CircularProgressIndicator",
            "feedback",
            "Material circular progress.",
        ),
        ViewClassInfo(
            "com.google.android.material.snackbar.Snackbar",
            "feedback",
            "Transient bottom message (not a view in layout).",
        ),
        ViewClassInfo(
            "android.widget.Toolbar",
            "bar",
            "App toolbar.",
        ),
        ViewClassInfo(
            "com.google.android.material.appbar.MaterialToolbar",
            "bar",
            "Material toolbar.",
        ),
        ViewClassInfo(
            "com.google.android.material.bottomnavigation.BottomNavigationView",
            "navigation",
            "Bottom navigation bar.",
        ),
        ViewClassInfo(
            "com.google.android.material.navigation.NavigationView",
            "navigation",
            "Drawer navigation menu.",
        ),
        ViewClassInfo(
            "com.google.android.material.navigationrail.NavigationRailView",
            "navigation",
            "Navigation rail.",
        ),
        ViewClassInfo(
            "com.google.android.material.tabs.TabLayout",
            "navigation",
            "Tab strip.",
        ),
        ViewClassInfo(
            "androidx.drawerlayout.widget.DrawerLayout",
            "navigation",
            "Drawer container.",
        ),
    )
}

internal object ViewClassChunk5 {
    public val entries: List<ViewClassInfo> = listOf(
        ViewClassInfo(
            "com.google.android.material.bottomsheet.BottomSheetBehavior",
            "behavior",
            "Bottom sheet behavior.",
        ),
        ViewClassInfo(
            "com.google.android.material.card.MaterialCardView",
            "container",
            "Material card.",
        ),
        ViewClassInfo(
            "androidx.cardview.widget.CardView",
            "container",
            "Card container.",
        ),
        ViewClassInfo(
            "com.google.android.material.chip.Chip",
            "input",
            "Chip element.",
        ),
        ViewClassInfo(
            "com.google.android.material.chip.ChipGroup",
            "input",
            "Chip group.",
        ),
        ViewClassInfo(
            "android.widget.DatePicker",
            "picker",
            "Date picker.",
        ),
        ViewClassInfo(
            "android.widget.TimePicker",
            "picker",
            "Time picker.",
        ),
        ViewClassInfo(
            "android.widget.NumberPicker",
            "picker",
            "Number picker.",
        ),
        ViewClassInfo(
            "android.widget.CalendarView",
            "picker",
            "Calendar view.",
        ),
        ViewClassInfo(
            "android.widget.SearchView",
            "input",
            "Search input.",
        ),
        ViewClassInfo(
            "androidx.appcompat.widget.SearchView",
            "input",
            "AppCompat search view.",
        ),
        ViewClassInfo(
            "android.widget.ZoomControls",
            "input",
            "Zoom controls (legacy).",
        ),
        ViewClassInfo(
            "android.widget.DigitalClock",
            "text",
            "Digital clock (legacy).",
        ),
        ViewClassInfo(
            "android.widget.AnalogClock",
            "text",
            "Analog clock (legacy).",
        ),
        ViewClassInfo(
            "android.widget.Chronometer",
            "text",
            "Stopwatch text.",
        ),
    )
}

internal object ViewClassChunk6 {
    public val entries: List<ViewClassInfo> = listOf(
        ViewClassInfo(
            "android.widget.TextSwitcher",
            "text",
            "Animated text switcher.",
        ),
        ViewClassInfo(
            "android.widget.ImageSwitcher",
            "media",
            "Animated image switcher.",
        ),
        ViewClassInfo(
            "android.widget.ViewSwitcher",
            "container",
            "Two-view switcher.",
        ),
        ViewClassInfo(
            "android.widget.ViewFlipper",
            "container",
            "Flipping children.",
        ),
        ViewClassInfo(
            "android.widget.StackView",
            "list",
            "Stacked cards (legacy).",
        ),
        ViewClassInfo(
            "android.widget.AdapterViewFlipper",
            "container",
            "Adapter-backed flipper.",
        ),
        ViewClassInfo(
            "androidx.fragment.app.FragmentContainerView",
            "container",
            "Fragment host container.",
        ),
        ViewClassInfo(
            "androidx.fragment.app.Fragment",
            "fragment",
            "Fragment tag in layouts (legacy style).",
        ),
        ViewClassInfo(
            "android.app.Fragment",
            "fragment",
            "Platform fragment (deprecated).",
        ),
        ViewClassInfo(
            "androidx.swiperefreshlayout.widget.SwipeRefreshLayout",
            "scroll",
            "Pull-to-refresh container.",
        ),
        ViewClassInfo(
            "com.google.android.material.badge.BadgeDrawable",
            "feedback",
            "Badge overlay drawable.",
        ),
        ViewClassInfo(
            "androidx.emoji2.widget.EmojiTextView",
            "text",
            "Emoji-capable text.",
        ),
        ViewClassInfo(
            "androidx.appcompat.widget.AppCompatTextView",
            "text",
            "AppCompat text view.",
        ),
        ViewClassInfo(
            "androidx.appcompat.widget.AppCompatButton",
            "input",
            "AppCompat button.",
        ),
        ViewClassInfo(
            "androidx.appcompat.widget.AppCompatImageView",
            "media",
            "AppCompat image view.",
        ),
    )
}

internal object ViewClassChunk7 {
    public val entries: List<ViewClassInfo> = listOf(
        ViewClassInfo(
            "androidx.appcompat.widget.AppCompatEditText",
            "input",
            "AppCompat edit text.",
        ),
        ViewClassInfo(
            "androidx.appcompat.widget.AppCompatCheckBox",
            "input",
            "AppCompat checkbox.",
        ),
        ViewClassInfo(
            "androidx.appcompat.widget.Toolbar",
            "bar",
            "AppCompat toolbar.",
        ),
        ViewClassInfo(
            "android.inputmethodservice.KeyboardView",
            "input",
            "Keyboard view (deprecated).",
        ),
        ViewClassInfo(
            "android.gesture.GestureOverlayView",
            "input",
            "Gesture overlay.",
        ),
        ViewClassInfo(
            "android.opengl.GLSurfaceView",
            "media",
            "OpenGL surface.",
        ),
        ViewClassInfo(
            "androidx.media3.ui.PlayerView",
            "media",
            "Media3 player view.",
        ),
        ViewClassInfo(
            "androidx.compose.ui.platform.ComposeView",
            "compose",
            "Compose host in view hierarchy.",
        ),
        ViewClassInfo(
            "androidx.compose.ui.platform.AbstractComposeView",
            "compose",
            "Abstract Compose host.",
        ),
    )
}
public object ViewClassCatalog {
    public val entries: List<ViewClassInfo> =
        ViewClassChunk1.entries + ViewClassChunk2.entries + ViewClassChunk3.entries + ViewClassChunk4.entries +
            ViewClassChunk5.entries +
            ViewClassChunk6.entries +
            ViewClassChunk7.entries

    public fun find(name: String): ViewClassInfo? = entries.firstOrNull { it.fqcn == name || it.simpleName == name }

    public fun isKnown(name: String): Boolean = find(name) != null

    public fun byKind(kind: String): List<ViewClassInfo> = entries.filter { it.kind == kind }

    public fun kinds(): Set<String> = entries.map { it.kind }.toSet()

    public fun completions(prefix: String): List<ViewClassInfo> = entries.filter {
        it.simpleName.startsWith(prefix, ignoreCase = true) ||
            it.fqcn.startsWith(prefix, ignoreCase = true)
    }
}

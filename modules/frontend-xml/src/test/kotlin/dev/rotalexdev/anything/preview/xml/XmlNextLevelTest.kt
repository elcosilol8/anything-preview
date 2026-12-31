package dev.rotalexdev.anything.preview.xml

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Next-level XML coverage: RelativeLayout rules resolved for real,
 * DrawerLayout/CoordinatorLayout/CollapsingToolbarLayout as typed
 * containers, SearchView/ListView/GridView promoted, and the six former
 * unsupported tags (WebView, VideoView, DatePicker, TimePicker,
 * CalendarView, NumberPicker) as typed placeholders with declared props.
 * Bounds are exact dp in the default 360x640 viewport.
 */
class XmlNextLevelTest {
    private fun previewOf(xml: String, viewport: Viewport = Viewport(360f, 640f)): Preview =
        previewXml(xml, viewport = viewport).valueOrThrow()

    private fun assertRect(preview: Preview, id: String, x: Float, y: Float, w: Float, h: Float) {
        val rect = preview.placed.findById(id)?.rect
            ?: error("no placed node for id $id in ${preview.dump()}")
        assertTrue(abs(rect.left - x) < 0.01f, "$id left: expected $x, was ${rect.left}")
        assertTrue(abs(rect.top - y) < 0.01f, "$id top: expected $y, was ${rect.top}")
        assertTrue(abs(rect.width - w) < 0.01f, "$id width: expected $w, was ${rect.width}")
        assertTrue(abs(rect.height - h) < 0.01f, "$id height: expected $h, was ${rect.height}")
    }

    @Test
    fun `relative rules place children at exact bounds`() {
        val preview = previewOf(
            """
            <RelativeLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent">
                <View android:id="@+id/header" android:layout_width="match_parent"
                    android:layout_height="56dp" android:layout_alignParentTop="true" />
                <View android:id="@+id/avatar" android:layout_width="48dp"
                    android:layout_height="48dp" android:layout_below="@id/header"
                    android:layout_margin="16dp" />
                <View android:id="@+id/title" android:layout_width="100dp"
                    android:layout_height="20dp" android:layout_toEndOf="@id/avatar"
                    android:layout_alignTop="@id/avatar" android:layout_marginStart="12dp" />
                <View android:id="@+id/badge" android:layout_width="24dp"
                    android:layout_height="24dp" android:layout_alignParentEnd="true"
                    android:layout_alignParentTop="true" android:layout_margin="8dp" />
                <View android:id="@+id/stretch" android:layout_width="wrap_content"
                    android:layout_height="10dp" android:layout_below="@id/title"
                    android:layout_alignParentStart="true" android:layout_alignParentEnd="true"
                    android:layout_marginStart="16dp" android:layout_marginEnd="16dp"
                    android:layout_marginTop="8dp" />
                <View android:id="@+id/center" android:layout_width="60dp"
                    android:layout_height="60dp" android:layout_centerInParent="true" />
                <View android:id="@+id/footer" android:layout_width="120dp"
                    android:layout_height="40dp" android:layout_alignParentBottom="true"
                    android:layout_centerHorizontal="true" android:layout_marginBottom="16dp" />
            </RelativeLayout>
            """.trimIndent(),
        )
        assertTrue(preview.root is RelativeNode)
        assertRect(preview, "header", 0f, 0f, 360f, 56f)
        assertRect(preview, "avatar", 16f, 72f, 48f, 48f)
        assertRect(preview, "title", 76f, 72f, 100f, 20f)
        assertRect(preview, "badge", 328f, 8f, 24f, 24f)
        // Both edges constrained + wrap width: stretches between margins.
        assertRect(preview, "stretch", 16f, 100f, 328f, 10f)
        assertRect(preview, "center", 150f, 290f, 60f, 60f)
        assertRect(preview, "footer", 120f, 584f, 120f, 40f)
        assertFalse(preview.diagnostics.any { it.code == DiagnosticCode.UNKNOWN_TAG })
        assertFalse(preview.diagnostics.any { it.code == DiagnosticCode.UNKNOWN_ATTRIBUTE })
    }

    @Test
    fun `relative dependencies resolve regardless of declaration order`() {
        val preview = previewOf(
            """
            <RelativeLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent">
                <View android:id="@+id/third" android:layout_width="50dp"
                    android:layout_height="10dp" android:layout_below="@id/second" />
                <View android:id="@+id/second" android:layout_width="50dp"
                    android:layout_height="10dp" android:layout_below="@id/first" />
                <View android:id="@+id/first" android:layout_width="50dp"
                    android:layout_height="10dp" android:layout_alignParentTop="true" />
                <View android:id="@+id/left" android:layout_width="40dp"
                    android:layout_height="10dp" android:layout_toLeftOf="@id/first"
                    android:layout_above="@id/third" />
            </RelativeLayout>
            """.trimIndent(),
        )
        assertRect(preview, "first", 0f, 0f, 50f, 10f)
        assertRect(preview, "second", 0f, 10f, 50f, 10f)
        assertRect(preview, "third", 0f, 20f, 50f, 10f)
        // toLeftOf first (x = 0 - 40), above third (y = 20 - 10).
        assertRect(preview, "left", -40f, 10f, 40f, 10f)
    }

    @Test
    fun `relative baseline alignment uses the declared approximation`() {
        val preview = previewOf(
            """
            <RelativeLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent">
                <View android:id="@+id/big" android:layout_width="100dp"
                    android:layout_height="40dp" android:layout_alignParentTop="true" />
                <View android:id="@+id/small" android:layout_width="50dp"
                    android:layout_height="20dp" android:layout_toEndOf="@id/big"
                    android:layout_alignBaseline="@id/big" />
            </RelativeLayout>
            """.trimIndent(),
        )
        // Baseline at 80% of height: 40*0.8 - 20*0.8 = 16.
        assertRect(preview, "small", 100f, 16f, 50f, 20f)
    }

    @Test
    fun `relative cycle is diagnosed and does not hang`() {
        val preview = previewOf(
            """
            <RelativeLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent">
                <View android:id="@+id/a" android:layout_width="50dp"
                    android:layout_height="10dp" android:layout_below="@id/b" />
                <View android:id="@+id/b" android:layout_width="50dp"
                    android:layout_height="10dp" android:layout_below="@id/a" />
            </RelativeLayout>
            """.trimIndent(),
        )
        assertTrue(
            preview.diagnostics.any { it.code == DiagnosticCode.RELATIVE_LAYOUT_CYCLE },
            "cycle announced: ${preview.diagnostics}",
        )
        assertTrue(preview.placed.findById("a")!!.rect.top.isFinite())
        assertTrue(preview.placed.findById("b")!!.rect.top.isFinite())
    }

    @Test
    fun `relative unresolved target warns and alignWithParentIfMissing falls back`() {
        val preview = previewOf(
            """
            <RelativeLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent">
                <View android:id="@+id/orphan" android:layout_width="50dp"
                    android:layout_height="10dp" android:layout_below="@id/ghost" />
                <View android:id="@+id/fallback" android:layout_width="50dp"
                    android:layout_height="10dp" android:layout_toEndOf="@id/ghost"
                    android:layout_alignWithParentIfMissing="true"
                    android:layout_marginStart="8dp" />
            </RelativeLayout>
            """.trimIndent(),
        )
        assertEquals(
            2,
            preview.diagnostics.count { it.code == DiagnosticCode.UNRESOLVED_RELATIVE_TARGET },
        )
        assertRect(preview, "orphan", 0f, 0f, 50f, 10f)
        assertRect(preview, "fallback", 8f, 0f, 50f, 10f)
    }

    @Test
    fun `relative self rule is an error`() {
        val result = previewXml(
            """
            <RelativeLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent">
                <View android:id="@+id/a" android:layout_width="50dp"
                    android:layout_height="10dp" android:layout_below="@id/a" />
            </RelativeLayout>
            """.trimIndent(),
        )
        assertTrue(result is PreviewResult.Failure)
        assertTrue(result.diagnostics.any { it.code == DiagnosticCode.SELF_CONSTRAINT })
    }

    @Test
    fun `drawer overlays main content at declared width`() {
        val preview = previewOf(
            """
            <androidx.drawerlayout.widget.DrawerLayout $NS
                android:layout_width="match_parent" android:layout_height="match_parent">
                <FrameLayout android:id="@+id/main" android:layout_width="match_parent"
                    android:layout_height="match_parent" />
                <LinearLayout android:id="@+id/drawer" android:layout_width="280dp"
                    android:layout_height="match_parent" android:layout_gravity="start"
                    android:orientation="vertical" />
            </androidx.drawerlayout.widget.DrawerLayout>
            """.trimIndent(),
        )
        val root = preview.root as DrawerNode
        assertEquals(listOf("main"), root.mainChildren.map { it.id })
        assertEquals(listOf("drawer"), root.drawerChildren.map { it.id })
        assertRect(preview, "main", 0f, 0f, 360f, 640f)
        assertRect(preview, "drawer", 0f, 0f, 280f, 640f)
    }

    @Test
    fun `tools openDrawer parks the other side off canvas and width is capped`() {
        val preview = previewOf(
            """
            <androidx.drawerlayout.widget.DrawerLayout $NS
                android:layout_width="match_parent" android:layout_height="match_parent"
                tools:openDrawer="end">
                <FrameLayout android:id="@+id/main" android:layout_width="match_parent"
                    android:layout_height="match_parent" />
                <LinearLayout android:id="@+id/startDrawer" android:layout_width="340dp"
                    android:layout_height="match_parent" android:layout_gravity="start"
                    android:orientation="vertical" />
                <LinearLayout android:id="@+id/endDrawer" android:layout_width="240dp"
                    android:layout_height="match_parent" android:layout_gravity="end"
                    android:orientation="vertical" />
            </androidx.drawerlayout.widget.DrawerLayout>
            """.trimIndent(),
        )
        assertEquals("end", (preview.root as DrawerNode).openDrawer)
        // Capped at 360 - 64 = 296 and parked fully off-canvas.
        assertRect(preview, "startDrawer", -296f, 0f, 296f, 640f)
        assertRect(preview, "endDrawer", 120f, 0f, 240f, 640f)
    }

    @Test
    fun `coordinator anchor positions the fab and records the behavior`() {
        val preview = previewOf(
            """
            <androidx.coordinatorlayout.widget.CoordinatorLayout $NS
                android:layout_width="match_parent" android:layout_height="match_parent">
                <com.google.android.material.appbar.AppBarLayout
                    android:id="@+id/appbar" android:layout_width="match_parent"
                    android:layout_height="56dp" />
                <com.google.android.material.floatingactionbutton.FloatingActionButton
                    android:id="@+id/fab" android:layout_width="56dp"
                    android:layout_height="56dp" app:layout_anchor="@id/appbar"
                    app:layout_anchorGravity="bottom|end"
                    android:layout_marginEnd="16dp"
                    app:layout_behavior="com.example.FabBehavior" />
            </androidx.coordinatorlayout.widget.CoordinatorLayout>
            """.trimIndent(),
        )
        assertTrue(preview.root is CoordinatorNode)
        val fab = preview.root.findById("fab")!!
        assertEquals("appbar", fab.layoutParams.coordinator?.anchorId)
        assertEquals("com.example.FabBehavior", fab.layoutParams.coordinator?.behavior)
        assertRect(preview, "fab", 288f, 0f, 56f, 56f)
        assertFalse(preview.diagnostics.any { it.code == DiagnosticCode.UNKNOWN_TAG })
    }

    @Test
    fun `collapsing toolbar carries title scrims and collapse modes`() {
        val preview = previewOf(
            """
            <com.google.android.material.appbar.AppBarLayout $NS
                android:layout_width="match_parent" android:layout_height="wrap_content">
                <com.google.android.material.appbar.CollapsingToolbarLayout
                    android:id="@+id/collapsing" android:layout_width="match_parent"
                    android:layout_height="200dp" app:title="Detalle"
                    app:contentScrim="#FF112233" app:expandedTitleGravity="bottom|start"
                    app:layout_scrollFlags="scroll|exitUntilCollapsed">
                    <ImageView android:id="@+id/backdrop" android:layout_width="match_parent"
                        android:layout_height="match_parent"
                        app:layout_collapseMode="parallax" />
                    <com.google.android.material.appbar.MaterialToolbar
                        android:id="@+id/toolbar" android:layout_width="match_parent"
                        android:layout_height="56dp" app:layout_collapseMode="pin" />
                </com.google.android.material.appbar.CollapsingToolbarLayout>
            </com.google.android.material.appbar.AppBarLayout>
            """.trimIndent(),
        )
        val collapsing = preview.root.findById("collapsing") as CollapsingToolbarNode
        assertEquals("Detalle", collapsing.title)
        assertEquals("#FF112233", collapsing.contentScrim!!.toHexString())
        assertEquals(
            "scroll|exitUntilCollapsed",
            collapsing.layoutParams.coordinator?.scrollFlags,
        )
        assertEquals(
            "parallax",
            collapsing.children[0].layoutParams.coordinator?.collapseMode,
        )
        assertEquals("pin", collapsing.children[1].layoutParams.coordinator?.collapseMode)
        // Expanded state: backdrop fills, pinned toolbar stacks on top.
        assertRect(preview, "backdrop", 0f, 0f, 360f, 200f)
        assertRect(preview, "toolbar", 0f, 0f, 360f, 56f)
    }

    @Test
    fun `search view is typed with query and iconified state`() {
        val preview = previewOf(
            """
            <LinearLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent" android:orientation="vertical">
                <SearchView android:id="@+id/search" android:layout_width="match_parent"
                    android:layout_height="wrap_content" android:queryHint="Buscar"
                    android:iconifiedByDefault="false" tools:query="kotlin"
                    app:submitButtonEnabled="true" />
                <SearchView android:id="@+id/collapsed" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" android:queryHint="Buscar" />
            </LinearLayout>
            """.trimIndent(),
        )
        val search = preview.root.findById("search") as SearchViewNode
        assertEquals("Buscar", search.queryHint)
        assertEquals("kotlin", search.query)
        assertFalse(search.iconifiedByDefault)
        assertTrue(search.submitButtonEnabled)
        assertFalse(search.isIconified)
        val collapsed = preview.root.findById("collapsed") as SearchViewNode
        assertTrue(collapsed.isIconified)
        assertRect(preview, "collapsed", 0f, 48f, 48f, 48f)
    }

    @Test
    fun `list and grid placeholders carry their own props`() {
        val preview = previewOf(
            """
            <LinearLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent" android:orientation="vertical">
                <ListView android:id="@+id/list" android:layout_width="match_parent"
                    android:layout_height="200dp" android:dividerHeight="1dp"
                    android:choiceMode="singleChoice" tools:listitem="@layout/row" />
                <GridView android:id="@+id/grid" android:layout_width="match_parent"
                    android:layout_height="200dp" android:numColumns="3"
                    android:horizontalSpacing="8dp" android:verticalSpacing="8dp"
                    android:choiceMode="multipleChoice" tools:listitem="@layout/cell" />
                <GridView android:id="@+id/auto" android:layout_width="match_parent"
                    android:layout_height="100dp" android:numColumns="auto_fit"
                    android:columnWidth="90dp" />
            </LinearLayout>
            """.trimIndent(),
        )
        val list = preview.root.findById("list") as RecyclerNode
        assertEquals(RecyclerKind.LIST, list.kind)
        assertEquals(1f, list.dividerHeightDp)
        assertEquals("singleChoice", list.choiceMode)
        assertEquals("row", list.itemLayout)
        val grid = preview.root.findById("grid") as RecyclerNode
        assertEquals(RecyclerKind.GRID, grid.kind)
        assertEquals(3, grid.numColumns)
        assertEquals(3, grid.spanCount)
        assertEquals(8f, grid.horizontalSpacingDp)
        assertEquals("multipleChoice", grid.choiceMode)
        val auto = preview.root.findById("auto") as RecyclerNode
        assertEquals(-1, auto.numColumns)
        assertEquals(90f, auto.columnWidthDp)
        assertFalse(preview.diagnostics.any { it.code == DiagnosticCode.UNKNOWN_TAG })
    }

    @Test
    fun `web and video placeholders carry declared url and source`() {
        val preview = previewOf(
            """
            <LinearLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent" android:orientation="vertical">
                <WebView android:id="@+id/web" android:layout_width="match_parent"
                    android:layout_height="280dp" tools:url="https://example.com/docs" />
                <VideoView android:id="@+id/video" android:layout_width="match_parent"
                    android:layout_height="200dp" tools:src="@raw/intro" />
            </LinearLayout>
            """.trimIndent(),
        )
        val web = preview.root.findById("web") as WebViewNode
        assertEquals("https://example.com/docs", web.url)
        assertEquals("example.com", web.host)
        val video = preview.root.findById("video") as VideoViewNode
        assertEquals("@raw/intro", video.source)
        assertEquals("intro", video.sourceLabel)
        assertFalse(preview.root.walk().any { it is UnknownNode })
        assertTrue(preview.root.dump().contains("WebView"))
    }

    @Test
    fun `date picker calendar view and preview date math`() {
        val preview = previewOf(
            """
            <LinearLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent" android:orientation="vertical">
                <DatePicker android:id="@+id/date" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" tools:date="2024-02-29"
                    android:datePickerMode="calendar" android:minDate="01/01/2024"
                    android:maxDate="12/31/2024" />
                <CalendarView android:id="@+id/calendar" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" android:date="02/29/2024"
                    android:firstDayOfWeek="2" />
            </LinearLayout>
            """.trimIndent(),
        )
        val picker = preview.root.findById("date") as DatePickerNode
        assertEquals(PreviewDate(2024, 2, 29), picker.date)
        assertEquals(DatePickerMode.CALENDAR, picker.mode)
        assertEquals(PreviewDate(2024, 1, 1), picker.minDate)
        assertEquals(PreviewDate(2024, 12, 31), picker.maxDate)
        val calendar = preview.root.findById("calendar") as CalendarViewNode
        assertEquals(PreviewDate(2024, 2, 29), calendar.date)
        assertEquals(2, calendar.firstDayOfWeek)

        // 2024 is a leap year; 2024-02-29 was a Thursday (5, Sunday = 1).
        assertEquals(29, PreviewDate.daysInMonth(2024, 2))
        assertEquals(28, PreviewDate.daysInMonth(2026, 2))
        assertEquals(5, PreviewDate(2024, 2, 29).dayOfWeek)
        // Feb 2024 starts on a Thursday: 4 leading blanks in a Sunday grid.
        val weeks = PreviewDate(2024, 2, 29).weeks(firstDayOfWeek = 1)
        assertEquals(listOf(null, null, null, null, 1, 2, 3), weeks.first())
        assertEquals(29, weeks.flatten().filterNotNull().max())
        assertNull(PreviewDate.parseOrNull("2026-02-30"))
        assertNull(PreviewDate.parseOrNull("not-a-date"))
    }

    @Test
    fun `time and number pickers carry declared values`() {
        val preview = previewOf(
            """
            <LinearLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent" android:orientation="vertical">
                <TimePicker android:id="@+id/time" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" tools:time="14:05"
                    android:is24HourView="false" android:timePickerMode="clock" />
                <NumberPicker android:id="@+id/minutes" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" android:minValue="0"
                    android:maxValue="59" tools:value="58" />
                <NumberPicker android:id="@+id/clamped" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" android:minValue="0"
                    android:maxValue="10" tools:value="0"
                    android:wrapSelectorWheel="false" />
            </LinearLayout>
            """.trimIndent(),
        )
        val time = preview.root.findById("time") as TimePickerNode
        assertEquals(14, time.hour)
        assertEquals(5, time.minute)
        assertEquals(2, time.hour12)
        assertEquals(true, time.isPm)
        assertEquals("2:05 PM", time.timeLabel())
        assertEquals(TimePickerMode.CLOCK, time.mode)

        val minutes = preview.root.findById("minutes") as NumberPickerNode
        assertEquals(58, minutes.value)
        assertEquals(listOf(56, 57, 58, 59, 0), minutes.visibleValues())
        val clamped = preview.root.findById("clamped") as NumberPickerNode
        assertFalse(clamped.wrapSelectorWheel)
        assertEquals(listOf(null, null, 0, 1, 2), clamped.visibleValues())
    }

    @Test
    fun `invalid declared date and time are diagnosed not invented`() {
        val preview = previewOf(
            """
            <LinearLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent" android:orientation="vertical">
                <DatePicker android:id="@+id/date" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" tools:date="2026-02-30" />
                <TimePicker android:id="@+id/time" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" tools:time="25:99" />
            </LinearLayout>
            """.trimIndent(),
        )
        assertNull((preview.root.findById("date") as DatePickerNode).date)
        assertNull((preview.root.findById("time") as TimePickerNode).hour)
        assertEquals(
            2,
            preview.diagnostics.count { it.code == DiagnosticCode.INVALID_ATTRIBUTE_VALUE },
        )
    }

    @Test
    fun `coverage counts the promoted tags as supported`() {
        assertEquals(87, XmlCoverage.total)
        assertEquals(84, XmlCoverage.supported.size)
        assertEquals(3, XmlCoverage.degraded.size)
        assertEquals(0, XmlCoverage.unsupported.size)
        val promoted = listOf(
            "RelativeLayout", "DrawerLayout", "CoordinatorLayout",
            "CollapsingToolbarLayout", "SearchView", "ListView", "GridView",
            "WebView", "VideoView", "DatePicker", "TimePicker",
            "CalendarView", "NumberPicker",
        )
        for (tag in promoted) {
            assertEquals(SupportLevel.SUPPORTED, XmlCoverage.levelOf(tag), tag)
        }
        assertEquals(
            listOf("view", "fragment", "FragmentContainerView"),
            XmlCoverage.degraded.map { it.tag },
        )
    }

    companion object {
        private const val NS =
            """xmlns:android="http://schemas.android.com/apk/res/android" """ +
                """xmlns:app="http://schemas.android.com/apk/res-auto" """ +
                """xmlns:tools="http://schemas.android.com/tools""""
    }
}

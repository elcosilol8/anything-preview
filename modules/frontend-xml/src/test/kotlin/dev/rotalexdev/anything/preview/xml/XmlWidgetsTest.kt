package dev.rotalexdev.anything.preview.xml

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Behavior of the expanded widget set: typed props, layout, diagnostics. */
class XmlWidgetsTest {
    private fun previewOf(xml: String, viewport: Viewport = Viewport(360f, 640f)): Preview =
        previewXml(xml, viewport = viewport).valueOrThrow()

    private fun assertNear(expected: Float, actual: Float, message: String) {
        assertTrue(abs(expected - actual) < 0.6f, "$message: expected $expected, was $actual")
    }

    @Test
    fun `material card carries surface props and children`() {
        val preview = previewOf(
            """
            <com.google.android.material.card.MaterialCardView $NS
                android:id="@+id/card"
                android:layout_width="match_parent" android:layout_height="wrap_content"
                app:cardCornerRadius="16dp" app:cardElevation="6dp"
                app:strokeWidth="1dp" app:strokeColor="#FF112233"
                android:checkable="true" android:checked="true">
                <TextView android:id="@+id/title" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" android:text="Hola" />
            </com.google.android.material.card.MaterialCardView>
            """.trimIndent(),
        )
        val card = preview.root as CardNode
        assertTrue(card.material)
        assertNear(16f, card.card.cornerRadiusDp, "corner radius")
        assertNear(6f, card.common.elevationDp, "card elevation")
        assertNear(1f, card.card.strokeWidthDp, "stroke width")
        assertEquals("#FF112233", card.card.strokeColor!!.toHexString())
        assertTrue(card.card.checkable && card.card.checked)
        assertEquals("Hola", (card.children.single() as TextNode).text)
        assertFalse(preview.diagnostics.any { it.code == DiagnosticCode.UNKNOWN_ATTRIBUTE })
    }

    @Test
    fun `recycler placeholder carries manager span and item layout`() {
        val preview = previewOf(
            """
            <androidx.recyclerview.widget.RecyclerView $NS
                android:id="@+id/list"
                android:layout_width="match_parent" android:layout_height="match_parent"
                app:layoutManager="androidx.recyclerview.widget.GridLayoutManager"
                app:spanCount="3" app:reverseLayout="true"
                tools:listitem="@layout/row_item" />
            """.trimIndent(),
        )
        val recycler = preview.root as RecyclerNode
        assertEquals("GridLayoutManager", recycler.layoutManager)
        assertEquals(3, recycler.spanCount)
        assertTrue(recycler.reverseLayout)
        assertTrue(recycler.isGrid)
        assertEquals("row_item", recycler.itemLayout)
        assertTrue(preview.dump().contains("RecyclerView"))
    }

    @Test
    fun `chip group wraps chips and applies checked chip`() {
        val chips = (1..6).joinToString("\n") { index ->
            """<com.google.android.material.chip.Chip android:id="@+id/chip$index"
                android:layout_width="wrap_content" android:layout_height="wrap_content"
                android:text="Chip numero $index" app:checkable="true" />"""
        }
        val preview = previewOf(
            """
            <com.google.android.material.chip.ChipGroup $NS
                android:layout_width="match_parent" android:layout_height="wrap_content"
                app:singleSelection="true" app:checkedChip="@id/chip2">
                $chips
            </com.google.android.material.chip.ChipGroup>
            """.trimIndent(),
            viewport = Viewport(200f, 640f),
        )
        val group = preview.root as ChipGroupNode
        assertTrue(group.singleSelection)
        assertEquals("chip2", group.checkedChipId)
        assertTrue((group.children[1] as ChipNode).checked)
        assertFalse((group.children[0] as ChipNode).checked)
        val tops = preview.placed.children.map { it.rect.top }.toSet()
        assertTrue(tops.size > 1, "chips wrap to multiple rows at 200dp: $tops")
    }

    @Test
    fun `toolbar bottom navigation tabs and pager keep declared props`() {
        val preview = previewOf(
            """
            <LinearLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent" android:orientation="vertical">
                <com.google.android.material.appbar.MaterialToolbar
                    android:id="@+id/bar"
                    android:layout_width="match_parent" android:layout_height="wrap_content"
                    app:title="Inicio" app:subtitle="Hoy"
                    app:navigationIcon="@drawable/ic_menu" app:menu="@menu/top" />
                <com.google.android.material.tabs.TabLayout
                    android:id="@+id/tabs"
                    android:layout_width="match_parent" android:layout_height="wrap_content"
                    app:tabMode="scrollable">
                    <com.google.android.material.tabs.TabItem
                        android:layout_width="wrap_content" android:layout_height="wrap_content"
                        android:text="Uno" />
                    <com.google.android.material.tabs.TabItem
                        android:layout_width="wrap_content" android:layout_height="wrap_content"
                        android:text="Dos" />
                </com.google.android.material.tabs.TabLayout>
                <androidx.viewpager2.widget.ViewPager2
                    android:id="@+id/pager"
                    android:layout_width="match_parent" android:layout_height="0dp"
                    android:layout_weight="1" android:orientation="vertical"
                    app:offscreenPageLimit="2" />
                <com.google.android.material.bottomnavigation.BottomNavigationView
                    android:id="@+id/nav"
                    android:layout_width="match_parent" android:layout_height="wrap_content"
                    app:menu="@menu/bottom" app:labelVisibilityMode="labeled"
                    app:selectedItemId="@id/nav_home" />
            </LinearLayout>
            """.trimIndent(),
        )
        val toolbar = preview.root.findById("bar") as ToolbarNode
        assertEquals("Inicio", toolbar.title)
        assertEquals("Hoy", toolbar.subtitle)
        assertEquals("ic_menu", toolbar.navigationIcon)
        assertEquals("top", toolbar.menu)
        assertNear(56f, preview.placed.findById("bar")!!.rect.height, "toolbar height")
        val tabs = preview.root.findById("tabs") as TabLayoutNode
        assertEquals("scrollable", tabs.tabMode)
        assertEquals(listOf("Uno", "Dos"), tabs.children.map { (it as TextNode).text })
        val pager = preview.root.findById("pager") as ViewPagerNode
        assertEquals(Orientation.VERTICAL, pager.orientation)
        assertEquals(2, pager.offscreenPageLimit)
        val nav = preview.root.findById("nav") as BottomNavigationNode
        assertEquals("bottom", nav.menu)
        assertEquals("labeled", nav.labelVisibilityMode)
        assertEquals("nav_home", nav.selectedItemId)
        assertNear(80f, preview.placed.findById("nav")!!.rect.height, "bottom nav height")
    }

    @Test
    fun `radio group checked button seek rating spinner and fab`() {
        val preview = preview {
            resources {
                stringArray("sizes", listOf("Chico", "Mediano", "Grande"))
            }
            xml(
                """
                <LinearLayout $NS android:layout_width="match_parent"
                    android:layout_height="match_parent" android:orientation="vertical">
                    <RadioGroup android:id="@+id/group"
                        android:layout_width="wrap_content" android:layout_height="wrap_content"
                        android:checkedButton="@id/opt_b">
                        <RadioButton android:id="@+id/opt_a"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content" android:text="A" />
                        <RadioButton android:id="@+id/opt_b"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content" android:text="B" />
                    </RadioGroup>
                    <SeekBar android:id="@+id/seek"
                        android:layout_width="match_parent" android:layout_height="wrap_content"
                        android:min="10" android:progress="40" android:max="90" />
                    <RatingBar android:id="@+id/rating"
                        android:layout_width="wrap_content" android:layout_height="wrap_content"
                        android:rating="3.5" android:numStars="5" android:stepSize="0.5" />
                    <Spinner android:id="@+id/spinner"
                        android:layout_width="wrap_content" android:layout_height="wrap_content"
                        android:entries="@array/sizes" android:prompt="Tamano" />
                    <com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
                        android:id="@+id/fab"
                        android:layout_width="wrap_content" android:layout_height="wrap_content"
                        android:text="Crear" app:srcCompat="@drawable/ic_add" />
                </LinearLayout>
                """.trimIndent(),
            )
        }.valueOrThrow()
        val group = preview.root.findById("group") as RadioGroupNode
        assertEquals(Orientation.VERTICAL, group.orientation)
        assertFalse((group.children[0] as CompoundNode).checked)
        assertTrue((group.children[1] as CompoundNode).checked)
        val seek = preview.root.findById("seek") as SeekBarNode
        assertEquals(10, seek.min)
        assertEquals(40, seek.progress)
        assertEquals(90, seek.max)
        val rating = preview.root.findById("rating") as RatingBarNode
        assertNear(3.5f, rating.rating, "rating")
        assertEquals(5, rating.numStars)
        val spinner = preview.root.findById("spinner") as SpinnerNode
        assertEquals(listOf("Chico", "Mediano", "Grande"), spinner.entries)
        assertEquals("Chico", spinner.selectedEntry)
        val fab = preview.root.findById("fab") as FabNode
        assertTrue(fab.extended)
        assertEquals("Crear", fab.text)
        assertEquals("ic_add", fab.icon)
    }

    @Test
    fun `text input layout app bar swipe refresh and divider`() {
        val preview = previewOf(
            """
            <androidx.swiperefreshlayout.widget.SwipeRefreshLayout $NS
                android:layout_width="match_parent" android:layout_height="match_parent">
                <LinearLayout android:layout_width="match_parent"
                    android:layout_height="match_parent" android:orientation="vertical">
                    <com.google.android.material.appbar.AppBarLayout
                        android:id="@+id/appbar"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content">
                        <com.google.android.material.appbar.MaterialToolbar
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content" app:title="Perfil" />
                    </com.google.android.material.appbar.AppBarLayout>
                    <com.google.android.material.textfield.TextInputLayout
                        android:id="@+id/input"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:hint="Correo" app:helperText="Usa tu correo laboral"
                        app:error="Correo invalido" app:boxBackgroundMode="outline"
                        app:endIconMode="clear_text">
                        <com.google.android.material.textfield.TextInputEditText
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content" />
                    </com.google.android.material.textfield.TextInputLayout>
                    <com.google.android.material.divider.MaterialDivider
                        android:id="@+id/divider"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        app:dividerThickness="2dp" app:dividerInsetStart="16dp" />
                </LinearLayout>
            </androidx.swiperefreshlayout.widget.SwipeRefreshLayout>
            """.trimIndent(),
        )
        assertTrue(preview.root is SwipeRefreshNode)
        assertTrue(preview.root.findById("appbar") is AppBarLayoutNode)
        val input = preview.root.findById("input") as TextInputLayoutNode
        assertEquals("Correo", input.hint)
        assertEquals("Usa tu correo laboral", input.helperText)
        assertEquals("Correo invalido", input.errorText)
        assertEquals("outline", input.boxBackgroundMode)
        assertEquals("clear_text", input.endIconMode)
        assertTrue(input.children.single() is EditTextNode)
        val divider = preview.root.findById("divider") as DividerNode
        assertNear(2f, divider.thicknessDp, "divider thickness")
        assertNear(16f, divider.insetStartDp, "divider inset")
        assertNear(2f, preview.placed.findById("divider")!!.rect.height, "divider height")
    }

    @Test
    fun `grid layout flows spans and weights`() {
        val preview = previewOf(
            """
            <androidx.gridlayout.widget.GridLayout $NS
                android:layout_width="match_parent" android:layout_height="wrap_content"
                app:columnCount="2">
                <TextView android:id="@+id/a" android:layout_width="wrap_content"
                    android:layout_height="40dp" android:text="A"
                    app:layout_columnWeight="1" />
                <TextView android:id="@+id/b" android:layout_width="wrap_content"
                    android:layout_height="40dp" android:text="B"
                    app:layout_columnWeight="1" />
                <TextView android:id="@+id/c" android:layout_width="wrap_content"
                    android:layout_height="40dp" android:text="C"
                    app:layout_columnSpan="2" />
            </androidx.gridlayout.widget.GridLayout>
            """.trimIndent(),
            viewport = Viewport(360f, 640f),
        )
        val grid = preview.root as GridLayoutNode
        assertEquals(2, grid.columnCount)
        val a = preview.placed.findById("a")!!.rect
        val b = preview.placed.findById("b")!!.rect
        val c = preview.placed.findById("c")!!.rect
        assertNear(180f, a.width, "weighted column half width")
        assertNear(180f, b.left, "second column x")
        assertNear(40f, c.top, "span row below")
        assertNear(360f, c.width, "span covers both columns")
    }

    @Test
    fun `table rows share width and fixed cells keep size`() {
        val preview = previewOf(
            """
            <TableLayout $NS android:layout_width="match_parent"
                android:layout_height="wrap_content" android:stretchColumns="1">
                <TableRow android:layout_width="match_parent"
                    android:layout_height="wrap_content">
                    <TextView android:id="@+id/label" android:layout_width="100dp"
                        android:layout_height="wrap_content" android:text="Nombre" />
                    <TextView android:id="@+id/value" android:layout_width="wrap_content"
                        android:layout_height="wrap_content" android:text="Ada" />
                    <TextView android:id="@+id/extra" android:layout_width="wrap_content"
                        android:layout_height="wrap_content" android:text="Extra" />
                </TableRow>
            </TableLayout>
            """.trimIndent(),
            viewport = Viewport(360f, 640f),
        )
        val table = preview.root as TableLayoutNode
        assertEquals(listOf(1), table.stretchColumns)
        assertNear(100f, preview.placed.findById("label")!!.rect.width, "fixed cell")
        assertNear(130f, preview.placed.findById("value")!!.rect.width, "flexible cell share")
        assertNear(230f, preview.placed.findById("extra")!!.rect.left, "third cell x")
    }

    @Test
    fun `guideline barrier and group drive constraint layout`() {
        val preview = previewOf(
            """
            <androidx.constraintlayout.widget.ConstraintLayout $NS
                android:layout_width="match_parent" android:layout_height="match_parent">
                <androidx.constraintlayout.widget.Guideline
                    android:id="@+id/guide"
                    android:layout_width="wrap_content" android:layout_height="wrap_content"
                    android:orientation="vertical"
                    app:layout_constraintGuide_percent="0.25" />
                <TextView android:id="@+id/anchored"
                    android:layout_width="wrap_content" android:layout_height="wrap_content"
                    android:text="Desde la guia"
                    app:layout_constraintStart_toStartOf="@id/guide"
                    app:layout_constraintTop_toTopOf="parent" />
                <TextView android:id="@+id/hidden_a"
                    android:layout_width="wrap_content" android:layout_height="wrap_content"
                    android:text="A"
                    app:layout_constraintStart_toStartOf="parent"
                    app:layout_constraintTop_toBottomOf="@id/anchored" />
                <androidx.constraintlayout.widget.Group
                    android:id="@+id/group"
                    android:layout_width="wrap_content" android:layout_height="wrap_content"
                    android:visibility="gone"
                    app:constraint_referenced_ids="hidden_a" />
                <androidx.constraintlayout.widget.Barrier
                    android:id="@+id/barrier"
                    android:layout_width="wrap_content" android:layout_height="wrap_content"
                    app:barrierDirection="bottom"
                    app:constraint_referenced_ids="anchored" />
                <TextView android:id="@+id/below_barrier"
                    android:layout_width="wrap_content" android:layout_height="wrap_content"
                    android:text="Bajo la barrera"
                    app:layout_constraintStart_toStartOf="parent"
                    app:layout_constraintTop_toBottomOf="@id/barrier" />
            </androidx.constraintlayout.widget.ConstraintLayout>
            """.trimIndent(),
            viewport = Viewport(360f, 640f),
        )
        assertNear(90f, preview.placed.findById("anchored")!!.rect.left, "guideline at 25%")
        val hidden = preview.root.findById("hidden_a")!!
        assertEquals(Visibility.GONE, hidden.common.visibility, "group visibility propagates")
        val anchored = preview.placed.findById("anchored")!!.rect
        assertNear(
            anchored.bottom,
            preview.placed.findById("below_barrier")!!.rect.top,
            "barrier sits at referenced bottom edge",
        )
        assertFalse(
            preview.diagnostics.any { it.code == DiagnosticCode.UNRESOLVED_CONSTRAINT_TARGET },
            "helpers are valid constraint targets: ${preview.diagnostics}",
        )
    }

    @Test
    fun `view stub inlines known layout and placeholders unknown`() {
        val preview = preview {
            resources {
                layout(
                    "empty_state",
                    """<TextView $NS android:layout_width="wrap_content"
                        android:layout_height="wrap_content" android:text="Vacio" />""",
                )
            }
            xml(
                """
                <LinearLayout $NS android:layout_width="match_parent"
                    android:layout_height="match_parent" android:orientation="vertical">
                    <ViewStub android:id="@+id/stub_known"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout="@layout/empty_state"
                        android:inflatedId="@+id/empty" />
                    <ViewStub android:id="@+id/stub_unknown"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout="@layout/not_provided" />
                </LinearLayout>
                """.trimIndent(),
            )
        }.valueOrThrow()
        val known = preview.root.findById("stub_known") as ViewStubNode
        assertEquals("empty_state", known.inflatedLayout)
        assertEquals("empty", known.inflatedId)
        assertEquals("Vacio", (known.children.single() as TextNode).text)
        assertEquals("empty", known.children.single().id)
        val unknown = preview.root.findById("stub_unknown") as ViewStubNode
        assertEquals("not_provided", unknown.inflatedLayout)
        assertTrue(unknown.children.isEmpty())
    }

    @Test
    fun `databinding layout root ignores data and expressions`() {
        val preview = previewOf(
            """
            <layout $NS>
                <data>
                    <variable name="user" type="com.example.User" />
                </data>
                <LinearLayout android:layout_width="match_parent"
                    android:layout_height="match_parent" android:orientation="vertical">
                    <TextView android:id="@+id/name"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="@{user.name}" tools:text="Ada" />
                    <TextView android:id="@+id/bound_only"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="@{user.email}" />
                </LinearLayout>
            </layout>
            """.trimIndent(),
        )
        assertTrue(preview.root is LinearNode)
        assertEquals("Ada", (preview.root.findById("name") as TextNode).text)
        assertEquals("", (preview.root.findById("bound_only") as TextNode).text)
        assertTrue(
            preview.diagnostics.any { it.code == DiagnosticCode.BINDING_EXPRESSION_IGNORED },
            "binding loss is declared: ${preview.diagnostics}",
        )
        assertFalse(preview.root.walk().any { it is UnknownNode })
    }

    @Test
    fun `degraded and unsupported tags announce themselves`() {
        val preview = previewOf(
            """
            <RelativeLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent">
                <WebView android:id="@+id/web" android:layout_width="match_parent"
                    android:layout_height="200dp" />
                <SearchView android:id="@+id/search" android:layout_width="match_parent"
                    android:layout_height="wrap_content" android:queryHint="Buscar" />
                <ListView android:id="@+id/legacy" android:layout_width="match_parent"
                    android:layout_height="200dp" />
                <fragment android:id="@+id/home" android:name="com.example.HomeFragment"
                    android:layout_width="match_parent" android:layout_height="100dp" />
            </RelativeLayout>
            """.trimIndent(),
        )
        // RelativeLayout, WebView, SearchView and ListView are typed nodes
        // now; only the fragment class stays a declared degradation.
        assertTrue(preview.root is RelativeNode, "RelativeLayout is a typed node")
        assertTrue(preview.root.findById("web") is WebViewNode)
        assertEquals("Buscar", (preview.root.findById("search") as SearchViewNode).queryHint)
        val legacy = preview.root.findById("legacy") as RecyclerNode
        assertEquals(RecyclerKind.LIST, legacy.kind)
        assertTrue(preview.root.findById("home") is UnknownNode)
        val unknownTags = preview.diagnostics.filter { it.code == DiagnosticCode.UNKNOWN_TAG }
        assertEquals(1, unknownTags.size, "only the fragment degradation announced: $unknownTags")
    }

    companion object {
        private const val NS =
            """xmlns:android="http://schemas.android.com/apk/res/android" """ +
                """xmlns:app="http://schemas.android.com/apk/res-auto" """ +
                """xmlns:tools="http://schemas.android.com/tools""""
    }
}

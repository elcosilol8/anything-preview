package dev.rotalexdev.anything.preview.xml

import java.util.stream.Stream
import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

/**
 * Conformance between [XmlCoverage] (the declared reference set) and the
 * interpreter: every supported tag must interpret into a typed node with no
 * `UNKNOWN_TAG` diagnostic, every degraded tag must announce its loss, and
 * every unsupported tag must become an [UnknownNode] with a warning. If a
 * tag is added to the interpreter without declaring it (or declared without
 * implementing it), this suite fails.
 */
class XmlCoverageTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("referenceTags")
    fun `declared level matches interpreted behavior`(entry: TagCoverage) {
        val result = interpretSample(entry.tag)
        assertTrue(result is PreviewResult.Success, "${entry.tag}: ${result.diagnostics}")
        val success = result as PreviewResult.Success
        val nodes = success.value.walk().toList()
        val unknownTags = success.diagnostics.filter { it.code == DiagnosticCode.UNKNOWN_TAG }
        when (entry.level) {
            SupportLevel.SUPPORTED -> {
                assertFalse(
                    nodes.any { it is UnknownNode },
                    "${entry.tag} declared supported but produced UnknownNode: ${success.value.dump()}",
                )
                assertTrue(
                    unknownTags.isEmpty(),
                    "${entry.tag} declared supported but warned UNKNOWN_TAG: $unknownTags",
                )
            }
            SupportLevel.DEGRADED -> assertTrue(
                nodes.any { it is UnknownNode } || unknownTags.isNotEmpty(),
                "${entry.tag} declared degraded but its loss was not announced",
            )
            SupportLevel.UNSUPPORTED -> {
                assertTrue(
                    nodes.any { it is UnknownNode },
                    "${entry.tag} declared unsupported but was modeled: ${success.value.dump()}",
                )
                assertTrue(
                    unknownTags.any { it.severity == Severity.WARNING },
                    "${entry.tag} declared unsupported but did not warn: ${success.diagnostics}",
                )
            }
        }
    }

    @Test
    fun `coverage percentages are computed from the reference set`() {
        assertEquals(XmlCoverage.reference.size, XmlCoverage.total)
        assertTrue(XmlCoverage.total in 70..90, "reference set size ${XmlCoverage.total}")
        assertEquals(
            XmlCoverage.supported.size + XmlCoverage.degraded.size + XmlCoverage.unsupported.size,
            XmlCoverage.total,
        )
        val expected = XmlCoverage.supported.size * 100.0 / XmlCoverage.total
        assertTrue(abs(XmlCoverage.percent(SupportLevel.SUPPORTED) - expected) < 1e-9)
        val sum = SupportLevel.entries.sumOf { XmlCoverage.percent(it) }
        assertTrue(abs(sum - 100.0) < 1e-9, "levels sum to $sum")
        assertTrue(XmlCoverage.summary().contains("${XmlCoverage.supported.size}/${XmlCoverage.total}"))
        assertEquals(XmlCoverage.reference.size, XmlCoverage.reference.map { it.tag }.toSet().size)
    }

    @Test
    fun `fully qualified names resolve to the same coverage entry`() {
        assertEquals(
            SupportLevel.SUPPORTED,
            XmlCoverage.levelOf("com.google.android.material.card.MaterialCardView"),
        )
        assertEquals(SupportLevel.SUPPORTED, XmlCoverage.levelOf("android.webkit.WebView"))
        assertEquals(null, XmlCoverage.levelOf("com.example.FancyWidget"))
    }

    private fun interpretSample(tag: String): PreviewResult<UiNode> {
        val interpreter = XmlLayoutInterpreter(
            resources = resourceTable {
                layout(
                    "row",
                    """<TextView $NS android:layout_width="wrap_content"
                        android:layout_height="wrap_content" android:text="row" />""",
                )
                stringArray("planets", listOf("Mercury", "Venus"))
            },
        )
        return interpreter.interpret(sampleXml(tag))
    }

    private fun sampleXml(tag: String): String {
        val size = """android:layout_width="wrap_content" android:layout_height="wrap_content""""
        return when (tag) {
            "merge" -> """<merge $NS><TextView $size android:text="x" /></merge>"""
            "include" -> """<include $NS layout="@layout/row" $size />"""
            "layout" -> """
                <layout $NS>
                    <data><variable name="user" type="com.example.User" /></data>
                    <TextView $size android:text="@{user.name}" tools:text="Ada" />
                </layout>
            """.trimIndent()
            "view" -> """<view $NS class="com.example.FancyWidget" $size />"""
            "fragment" -> """<fragment $NS android:name="com.example.HomeFragment" $size />"""
            "ViewStub" -> """<ViewStub $NS android:layout="@layout/row" $size />"""
            "TabItem" -> """<com.google.android.material.tabs.TabItem $NS $size android:text="Home" />"""
            "Guideline" -> """
                <androidx.constraintlayout.widget.Guideline $NS
                    android:id="@+id/guide" $size android:orientation="vertical"
                    app:layout_constraintGuide_percent="0.5" />
            """.trimIndent()
            "Barrier", "Group" -> """
                <androidx.constraintlayout.widget.$tag $NS
                    android:id="@+id/helper" $size
                    app:constraint_referenced_ids="a,b" />
            """.trimIndent()
            "Spinner" -> """<Spinner $NS $size android:entries="@array/planets" />"""
            else -> {
                val qualified = QUALIFIED[tag] ?: tag
                """<$qualified $NS $size />"""
            }
        }
    }

    companion object {
        private const val NS =
            """xmlns:android="http://schemas.android.com/apk/res/android" """ +
                """xmlns:app="http://schemas.android.com/apk/res-auto" """ +
                """xmlns:tools="http://schemas.android.com/tools""""

        /** Material/AndroidX tags as they are really written in layouts. */
        private val QUALIFIED = mapOf(
            "ConstraintLayout" to "androidx.constraintlayout.widget.ConstraintLayout",
            "CoordinatorLayout" to "androidx.coordinatorlayout.widget.CoordinatorLayout",
            "DrawerLayout" to "androidx.drawerlayout.widget.DrawerLayout",
            "NestedScrollView" to "androidx.core.widget.NestedScrollView",
            "CardView" to "androidx.cardview.widget.CardView",
            "MaterialCardView" to "com.google.android.material.card.MaterialCardView",
            "GridLayout" to "androidx.gridlayout.widget.GridLayout",
            "RadioGroup" to "android.widget.RadioGroup",
            "ChipGroup" to "com.google.android.material.chip.ChipGroup",
            "AppBarLayout" to "com.google.android.material.appbar.AppBarLayout",
            "CollapsingToolbarLayout" to "com.google.android.material.appbar.CollapsingToolbarLayout",
            "SwipeRefreshLayout" to "androidx.swiperefreshlayout.widget.SwipeRefreshLayout",
            "TextInputLayout" to "com.google.android.material.textfield.TextInputLayout",
            "TextInputEditText" to "com.google.android.material.textfield.TextInputEditText",
            "MaterialTextView" to "com.google.android.material.textview.MaterialTextView",
            "MaterialButton" to "com.google.android.material.button.MaterialButton",
            "Chip" to "com.google.android.material.chip.Chip",
            "MaterialCheckBox" to "com.google.android.material.checkbox.MaterialCheckBox",
            "MaterialRadioButton" to "com.google.android.material.radiobutton.MaterialRadioButton",
            "SwitchMaterial" to "com.google.android.material.materialswitch.MaterialSwitch",
            "Toolbar" to "androidx.appcompat.widget.Toolbar",
            "MaterialToolbar" to "com.google.android.material.appbar.MaterialToolbar",
            "BottomNavigationView" to "com.google.android.material.bottomnavigation.BottomNavigationView",
            "NavigationRailView" to "com.google.android.material.navigationrail.NavigationRailView",
            "NavigationView" to "com.google.android.material.navigation.NavigationView",
            "TabLayout" to "com.google.android.material.tabs.TabLayout",
            "ViewPager2" to "androidx.viewpager2.widget.ViewPager2",
            "RecyclerView" to "androidx.recyclerview.widget.RecyclerView",
            "FragmentContainerView" to "androidx.fragment.app.FragmentContainerView",
            "ShapeableImageView" to "com.google.android.material.imageview.ShapeableImageView",
            "CircularProgressIndicator" to "com.google.android.material.progressindicator.CircularProgressIndicator",
            "LinearProgressIndicator" to "com.google.android.material.progressindicator.LinearProgressIndicator",
            "AppCompatSeekBar" to "androidx.appcompat.widget.AppCompatSeekBar",
            "FloatingActionButton" to "com.google.android.material.floatingactionbutton.FloatingActionButton",
            "ExtendedFloatingActionButton" to
                "com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton",
            "MaterialDivider" to "com.google.android.material.divider.MaterialDivider",
            "WebView" to "android.webkit.WebView",
        )

        @JvmStatic
        fun referenceTags(): Stream<TagCoverage> = XmlCoverage.reference.stream()
    }
}

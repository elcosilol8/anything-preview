package dev.rotalexdev.anything.preview.xml.resources

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Wave: structured resources (menu/navigation/animator/transition/font/adaptive-icon). */
class StructuredXmlTest {
    private fun doc(source: String) = SpanXml.parse("res/test.xml", source)

    @Test
    fun `menu parses items groups submenu and order`() {
        val result = StructuredXml.parseMenu(
            doc(
                """
                <menu xmlns:android="http://schemas.android.com/apk/res/android"
                      xmlns:app="http://schemas.android.com/apk/res-auto">
                    <item android:id="@+id/second" android:title="Second"
                          android:orderInCategory="20" app:showAsAction="never"/>
                    <item android:id="@+id/first" android:title="@string/first"
                          android:icon="@drawable/ic_first" android:orderInCategory="10"
                          app:showAsAction="ifRoom">
                        <menu>
                            <item android:id="@+id/sub" android:title="Sub"/>
                        </menu>
                    </item>
                    <group android:id="@+id/g" android:checkableBehavior="single">
                        <item android:id="@+id/a" android:title="A" android:checkable="true" android:checked="true"/>
                        <item android:id="@+id/b" android:title="B" android:visible="false"/>
                    </group>
                    <bogus/>
                </menu>
                """.trimIndent(),
            ),
        )
        val menu = result.value
        assertNotNull(menu)
        assertEquals(listOf("first", "second"), menu!!.items.map { it.id })
        assertEquals(listOf("sub"), menu.items[0].children.map { it.id })
        assertEquals("single", menu.groups.single().checkableBehavior)
        assertTrue(menu.groups.single().items[0].checked)
        assertEquals(false, menu.groups.single().items[1].visible)
        assertEquals(5, menu.flatten().size)
        assertTrue(result.diagnostics.any { it.code == "xml.menu-unknown" })
    }

    @Test
    fun `navigation parses destinations arguments actions deep links`() {
        val result = StructuredXml.parseNavigation(
            doc(
                """
                <navigation xmlns:android="http://schemas.android.com/apk/res/android"
                            xmlns:app="http://schemas.android.com/apk/res-auto"
                            android:id="@+id/graph" app:startDestination="@id/home">
                    <fragment android:id="@+id/home" android:name="com.example.Home"
                              android:label="Home" tools:layout="@layout/home"
                              xmlns:tools="http://schemas.android.com/tools">
                        <action android:id="@+id/to_detail" app:destination="@id/detail"
                                app:popUpTo="@id/home" app:popUpToInclusive="true"
                                app:launchSingleTop="true"/>
                        <deepLink app:uri="example.com/home"/>
                    </fragment>
                    <fragment android:id="@+id/detail" android:name="com.example.Detail">
                        <argument android:name="itemId" app:argType="long"/>
                        <argument android:name="note" app:argType="string"
                                  app:nullable="true" app:defaultValue="hi"/>
                    </fragment>
                    <dialog android:id="@+id/confirm" android:name="com.example.Confirm"/>
                </navigation>
                """.trimIndent(),
            ),
        )
        val graph = result.value!!
        assertEquals("home", graph.startDestination)
        assertEquals(listOf("home", "detail", "confirm"), graph.children.map { it.id })
        val home = graph.children[0]
        assertEquals("detail", home.actions.single().destination)
        assertTrue(home.actions.single().popUpToInclusive)
        assertEquals(listOf("example.com/home"), home.deepLinks)
        val detail = graph.children[1]
        assertEquals(listOf("itemId", "note"), detail.arguments.map { it.name })
        assertTrue(detail.arguments[1].nullable)
        assertEquals("dialog", graph.children[2].kind)
    }

    @Test
    fun `animator set duration and keyframes`() {
        val result = StructuredXml.parseAnimator(
            doc(
                """
                <set xmlns:android="http://schemas.android.com/apk/res/android"
                     android:ordering="sequentially">
                    <objectAnimator android:propertyName="alpha" android:duration="200"
                                    android:valueFrom="0" android:valueTo="1"
                                    android:valueType="floatType"/>
                    <objectAnimator android:propertyName="translationY" android:duration="300"
                                    android:startOffset="50" android:repeatCount="1"
                                    android:repeatMode="reverse">
                        <propertyValuesHolder android:propertyName="translationY">
                            <keyframe android:fraction="0" android:value="0"/>
                            <keyframe android:fraction="1" android:value="100"/>
                        </propertyValuesHolder>
                    </objectAnimator>
                </set>
                """.trimIndent(),
            ),
        )
        val set = result.value!!
        assertEquals("sequentially", set.ordering)
        assertEquals(2, set.children.size)
        assertEquals(2, set.children[1].keyframes.size)
        // 200 + (300*2 + 50) = 850
        assertEquals(850L, set.totalDurationMs())
    }

    @Test
    fun `transition targets and font family best match and adaptive icon`() {
        val transition = StructuredXml.parseTransition(
            doc(
                """
                <transitionSet xmlns:android="http://schemas.android.com/apk/res/android"
                               android:transitionOrdering="together">
                    <fade android:duration="150">
                        <targets>
                            <target android:targetId="@id/title"/>
                            <excludeTarget android:targetId="@id/status"/>
                        </targets>
                    </fade>
                    <changeBounds android:duration="300"/>
                </transitionSet>
                """.trimIndent(),
            ),
        ).value!!
        assertEquals(listOf("fade", "changeBounds"), transition.children.map { it.kind })
        assertEquals(listOf("title"), transition.children[0].targets)
        assertEquals(listOf("status"), transition.children[0].excludeTargets)

        val font = StructuredXml.parseFontFamily(
            doc(
                """
                <font-family xmlns:android="http://schemas.android.com/apk/res/android">
                    <font android:fontStyle="normal" android:fontWeight="400"
                          android:font="@font/inter_regular"/>
                    <font android:fontStyle="normal" android:fontWeight="700"
                          android:font="@font/inter_bold"/>
                    <font android:fontStyle="italic" android:fontWeight="400"
                          android:font="@font/inter_italic"/>
                </font-family>
                """.trimIndent(),
            ),
        ).value!!
        assertEquals("@font/inter_bold", font.bestMatch(650, italic = false)?.font)
        assertEquals("@font/inter_italic", font.bestMatch(400, italic = true)?.font)

        val icon = StructuredXml.parseAdaptiveIcon(
            doc(
                """
                <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
                    <background android:drawable="@color/ic_launcher_background"/>
                    <foreground>
                        <inset android:drawable="@drawable/ic_launcher_foreground"
                               android:inset="16%"/>
                    </foreground>
                    <monochrome android:drawable="@drawable/ic_launcher_mono"/>
                </adaptive-icon>
                """.trimIndent(),
            ),
        ).value!!
        assertEquals("@color/ic_launcher_background", icon.background)
        assertEquals("@drawable/ic_launcher_foreground", icon.foreground)
        assertEquals(16f, icon.foregroundInsetPercent)
        assertEquals("@drawable/ic_launcher_mono", icon.monochrome)
    }

    @Test
    fun `unknown roots degrade never break`() {
        val menu = StructuredXml.parseMenu(doc("<notmenu/>"))
        assertNotNull(menu.value)
        assertTrue(menu.diagnostics.any { it.code == "xml.menu-root" })
        val dispatched = StructuredXml.parseForType(ResType.MENU, doc("<menu/>"))
        assertTrue(dispatched.value is MenuSpec)
    }
}

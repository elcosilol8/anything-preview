package dev.rotalexdev.anything.preview.engine.resources

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ResourcesEngineTest {
    private fun table(): ResourceTable = ResTreeLoader.load(
        mapOf(
            "values/strings.xml" to """
                <resources>
                    <string name="app_name">Preview</string>
                    <string name="hello">Hello %1${'$'}s</string>
                    <string name="brand_ref">@color/brand</string>
                    <plurals name="files">
                        <item quantity="one">%d file</item>
                        <item quantity="other">%d files</item>
                    </plurals>
                    <string-array name="tabs">
                        <item>Home</item>
                        <item>Search</item>
                    </string-array>
                </resources>
            """.trimIndent(),
            "values-es/strings.xml" to """
                <resources>
                    <string name="app_name">Vista previa</string>
                    <plurals name="files">
                        <item quantity="one">%d archivo</item>
                        <item quantity="other">%d archivos</item>
                    </plurals>
                </resources>
            """.trimIndent(),
            "values-es-rAR/strings.xml" to """
                <resources><string name="app_name">Vista previa AR</string></resources>
            """.trimIndent(),
            "values/colors.xml" to """
                <resources>
                    <color name="brand">#FF6200EE</color>
                    <color name="surface">#FFFFFF</color>
                </resources>
            """.trimIndent(),
            "values-night/colors.xml" to """
                <resources><color name="surface">#FF121212</color></resources>
            """.trimIndent(),
            "values/dimens.xml" to """
                <resources>
                    <dimen name="padding">16dp</dimen>
                    <dimen name="text_size">14sp</dimen>
                </resources>
            """.trimIndent(),
            "values-sw600dp/dimens.xml" to """
                <resources><dimen name="padding">24dp</dimen></resources>
            """.trimIndent(),
            "values/themes.xml" to """
                <resources>
                    <style name="Theme.App" parent="Theme.Base">
                        <item name="colorPrimary">@color/brand</item>
                        <item name="android:windowBackground">?attr/colorSurface</item>
                    </style>
                    <style name="Theme.Base">
                        <item name="colorSurface">@color/surface</item>
                        <item name="colorOnSurface">#FF000000</item>
                    </style>
                    <style name="Widget.App.Button">
                        <item name="android:textSize">@dimen/text_size</item>
                    </style>
                    <style name="Widget.App">
                        <item name="android:minHeight">48dp</item>
                    </style>
                </resources>
            """.trimIndent(),
            "drawable/ic_add.xml" to """
                <vector xmlns:android="http://schemas.android.com/apk/res/android"
                    android:width="24dp" android:height="24dp"
                    android:viewportWidth="24" android:viewportHeight="24">
                    <path android:name="plus"
                        android:pathData="M11,5 h2 v6 h6 v2 h-6 v6 h-2 v-6 H5 v-2 h6 z"
                        android:fillColor="#FF000000"/>
                </vector>
            """.trimIndent(),
            "drawable/button_bg.xml" to """
                <selector xmlns:android="http://schemas.android.com/apk/res/android">
                    <item android:state_pressed="true">
                        <shape android:shape="rectangle">
                            <corners android:radius="8dp"/>
                            <solid android:color="#FF3700B3"/>
                        </shape>
                    </item>
                    <item android:state_enabled="false">
                        <shape android:shape="rectangle">
                            <solid android:color="#FFBDBDBD"/>
                        </shape>
                    </item>
                    <item>
                        <shape android:shape="rectangle">
                            <corners android:radius="8dp"/>
                            <gradient android:startColor="#FF6200EE"
                                android:endColor="#FF03DAC5" android:angle="45"/>
                            <stroke android:width="1dp" android:color="#FF000000"/>
                            <padding android:left="8dp" android:top="4dp"
                                android:right="8dp" android:bottom="4dp"/>
                        </shape>
                    </item>
                </selector>
            """.trimIndent(),
            "layout/main.xml" to """
                <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                    android:id="@+id/root" android:orientation="vertical">
                    <include layout="@layout/header" android:id="@+id/app_header"
                        android:layout_height="56dp"/>
                    <TextView android:id="@+id/title" android:text="@string/app_name"/>
                    <view class="com.example.Chart" android:id="@+id/chart"/>
                </LinearLayout>
            """.trimIndent(),
            "layout/header.xml" to """
                <merge xmlns:android="http://schemas.android.com/apk/res/android">
                    <TextView android:id="@+id/header_title"/>
                    <ImageView android:id="@+id/header_icon"/>
                </merge>
            """.trimIndent(),
        ),
    )

    @Test
    fun `locale best match prefers region then language then default`() {
        val table = table()
        val ar = DeviceConfig(locale = ResLocale("es", "AR"))
        val es = DeviceConfig(locale = ResLocale("es", "MX"))
        val en = DeviceConfig(locale = ResLocale("en", "US"))
        assertEquals("Vista previa AR", table.linker(ar).string("app_name"))
        assertEquals("Vista previa", table.linker(es).string("app_name"))
        assertEquals("Preview", table.linker(en).string("app_name"))
    }

    @Test
    fun `night and smallest width qualifiers select variants`() {
        val table = table()
        val day = DeviceConfig(night = false)
        val night = DeviceConfig(night = true)
        assertEquals(0xFFFFFFFF.toInt(), table.linker(day).color("surface"))
        assertEquals(0xFF121212.toInt(), table.linker(night).color("surface"))
        val phone = DeviceConfig(widthDp = 411, heightDp = 891)
        val tablet = DeviceConfig(widthDp = 800, heightDp = 1280)
        val phonePx = table.linker(phone).dimenPx("padding")!!
        val tabletPx = table.linker(tablet).dimenPx("padding")!!
        assertEquals(16f * phone.density, phonePx, 0.01f)
        assertEquals(24f * tablet.density, tabletPx, 0.01f)
    }

    @Test
    fun `density best match prefers at or above device density`() {
        val entries = listOf(
            ResourceEntry(
                ResType.DRAWABLE,
                "icon",
                QualifierSet(density = DensityBucket.MDPI),
                ResValue.Str("mdpi"),
            ),
            ResourceEntry(
                ResType.DRAWABLE,
                "icon",
                QualifierSet(density = DensityBucket.XHDPI),
                ResValue.Str("xhdpi"),
            ),
            ResourceEntry(
                ResType.DRAWABLE,
                "icon",
                QualifierSet(density = DensityBucket.XXXHDPI),
                ResValue.Str("xxxhdpi"),
            ),
        )
        val table = ResourceTable.of(entries)
        val config = DeviceConfig(densityDpi = 420)
        val selected = table.select(ResType.DRAWABLE, "icon", config)
        assertEquals(ResValue.Str("xxxhdpi"), selected?.value)
        val low = table.select(ResType.DRAWABLE, "icon", DeviceConfig(densityDpi = 160))
        assertEquals(ResValue.Str("mdpi"), low?.value)
    }

    @Test
    fun `qualifier precedence locale beats night`() {
        // Android's documented example shape: locale outranks night mode.
        val entries = listOf(
            ResourceEntry(
                ResType.STRING,
                "label",
                QualifierSet(night = true),
                ResValue.Str("night"),
            ),
            ResourceEntry(
                ResType.STRING,
                "label",
                QualifierSet(locale = ResLocale("es")),
                ResValue.Str("es"),
            ),
        )
        val table = ResourceTable.of(entries)
        val config = DeviceConfig(locale = ResLocale("es"), night = true)
        assertEquals("es", table.linker(config).string("label"))
    }

    @Test
    fun `theme attr chains resolve through styles`() {
        val table = table()
        val config = DeviceConfig()
        val theme = table.theme("Theme.App", config)
        val linker = table.linker(config)
        val primary = linker.resolve(ResRef.parse("?attr/colorPrimary")!!, theme)
        assertTrue(primary is LinkResult.Ok)
        assertEquals(
            ResValue.Color(0xFF6200EE.toInt()),
            (primary as LinkResult.Ok).value,
        )
        val background = linker.resolve(ResRef.parse("?attr/windowBackground")!!, theme)
        assertEquals(
            ResValue.Color(0xFFFFFFFF.toInt()),
            (background as LinkResult.Ok).value,
        )
    }

    @Test
    fun `style inheritance explicit and implied by dot notation`() {
        val table = table()
        val resolver = table.styleResolver(DeviceConfig())
        val button = resolver.resolve("Widget.App.Button")
        assertEquals(listOf("Widget.App.Button", "Widget.App"), button.chain)
        assertNotNull(button.attributes["minHeight"])
        assertNotNull(button.attributes["textSize"])
        val theme = resolver.resolve("Theme.App")
        assertEquals(listOf("Theme.App", "Theme.Base"), theme.chain)
        assertNotNull(theme.attributes["colorOnSurface"])
    }

    @Test
    fun `theme overlay wins per attribute`() {
        val table = resourceTable {
            style(
                "Base",
                items = mapOf(
                    "colorPrimary" to ResValue.Color(0xFF0000FF.toInt()),
                    "colorSurface" to ResValue.Color(0xFFFFFFFF.toInt()),
                ),
            )
            style(
                "Overlay",
                items = mapOf("colorPrimary" to ResValue.Color(0xFFFF0000.toInt())),
            )
        }
        val config = DeviceConfig()
        val theme = table.theme("Base", config, overlays = listOf("Overlay"))
        assertEquals(ResValue.Color(0xFFFF0000.toInt()), theme.rawAttribute("colorPrimary"))
        assertEquals(ResValue.Color(0xFFFFFFFF.toInt()), theme.rawAttribute("colorSurface"))
    }

    @Test
    fun `reference cycles are diagnostics not crashes`() {
        val table = resourceTable {
            values(
                "values",
                """
                <resources>
                    <color name="a">@color/b</color>
                    <color name="b">@color/a</color>
                </resources>
                """.trimIndent(),
            )
        }
        val result = table.linker(DeviceConfig()).resolve(ResRef(ResType.COLOR, "a"))
        assertTrue(result is LinkResult.Failed)
        assertEquals(
            LinkCode.RESOURCE_CYCLE,
            (result as LinkResult.Failed).diagnostic.code,
        )
    }

    @Test
    fun `plurals arrays and formatting`() {
        val table = table()
        val en = table.linker(DeviceConfig(locale = ResLocale("en")))
        val es = table.linker(DeviceConfig(locale = ResLocale("es")))
        assertEquals("1 file", en.plurals("files", 1))
        assertEquals("3 files", en.plurals("files", 3))
        assertEquals("1 archivo", es.plurals("files", 1))
        assertEquals("5 archivos", es.plurals("files", 5))
        assertEquals(listOf("Home", "Search"), en.stringArray("tabs"))
        assertEquals("Hello Ana", en.formattedString("hello", listOf("Ana")))
    }

    @Test
    fun `plural rules for slavic and arabic`() {
        assertEquals(PluralCategory.ONE, PluralRules.category("ru", 1))
        assertEquals(PluralCategory.FEW, PluralRules.category("ru", 3))
        assertEquals(PluralCategory.MANY, PluralRules.category("ru", 5))
        assertEquals(PluralCategory.MANY, PluralRules.category("ru", 11))
        assertEquals(PluralCategory.ONE, PluralRules.category("ru", 21))
        assertEquals(PluralCategory.ZERO, PluralRules.category("ar", 0))
        assertEquals(PluralCategory.TWO, PluralRules.category("ar", 2))
        assertEquals(PluralCategory.FEW, PluralRules.category("ar", 7))
        assertEquals(PluralCategory.MANY, PluralRules.category("ar", 23))
        assertEquals(PluralCategory.OTHER, PluralRules.category("ja", 1))
        assertEquals(PluralCategory.ONE, PluralRules.category("fr", 0))
    }

    @Test
    fun `vector drawable parses paths and bounds`() {
        val table = table()
        val node = table.linker(DeviceConfig()).drawable("ic_add")
        assertTrue(node is VectorDrawable)
        val vector = node as VectorDrawable
        assertEquals(24f, vector.widthDp)
        val path = vector.allPaths().single()
        assertEquals("plus", path.name)
        val bounds = PathGeometry.bounds(path.commands)!!
        assertEquals(5f, bounds.left, 0.01f)
        assertEquals(5f, bounds.top, 0.01f)
        assertEquals(19f, bounds.right, 0.01f)
        assertEquals(19f, bounds.bottom, 0.01f)
    }

    @Test
    fun `selector state matching follows android order`() {
        val table = table()
        val linker = table.linker(DeviceConfig())
        val pressed = linker.drawableOf(
            ResValue.Ref(ResRef(ResType.DRAWABLE, "button_bg")),
            states = setOf(ViewState.PRESSED, ViewState.ENABLED),
        )
        assertTrue(pressed is ShapeDrawable)
        assertEquals(0xFF3700B3.toInt(), (pressed as ShapeDrawable).solidColor)
        val disabled = linker.drawableOf(
            ResValue.Ref(ResRef(ResType.DRAWABLE, "button_bg")),
            states = setOf(ViewState.PRESSED),
        )
        // Pressed item matches first even when disabled: document order wins.
        assertEquals(0xFF3700B3.toInt(), (disabled as ShapeDrawable).solidColor)
        val normal = linker.drawableOf(
            ResValue.Ref(ResRef(ResType.DRAWABLE, "button_bg")),
            states = setOf(ViewState.ENABLED),
        ) as ShapeDrawable
        assertNotNull(normal.gradient)
        assertEquals(8f, normal.corners.topLeft)
        assertEquals(8f, normal.padding().left)
        val gradient = normal.gradient!!
        assertEquals(0xFF6200EE.toInt(), gradient.colorAt(0f))
        assertEquals(0xFF03DAC5.toInt(), gradient.colorAt(1f))
    }

    @Test
    fun `layer list ripple inset clip scale parse and measure`() {
        val parser = DrawableXmlParser()
        val layer = parser.parse(
            """
            <layer-list xmlns:android="http://schemas.android.com/apk/res/android">
                <item android:left="4dp" android:top="4dp">
                    <shape android:shape="oval"><solid android:color="#FF0000FF"/></shape>
                </item>
                <item android:id="@+id/badge" android:width="12dp" android:height="12dp"
                    android:gravity="top|right">
                    <shape android:shape="oval"><solid android:color="#FFFF0000"/></shape>
                </item>
            </layer-list>
            """.trimIndent(),
        ) as LayerListDrawable
        val bounds = DrawableResolver.layerBounds(layer, 48f, 48f)
        assertEquals(4f, bounds[0].second.left)
        assertEquals(36f, bounds[1].second.left)
        assertEquals(12f, bounds[1].second.width)

        val ripple = parser.parse(
            """
            <ripple xmlns:android="http://schemas.android.com/apk/res/android"
                android:color="#33000000">
                <item><shape><solid android:color="#FFFFFFFF"/></shape></item>
                <item android:id="@android:id/mask">
                    <shape><solid android:color="#FF000000"/></shape>
                </item>
            </ripple>
            """.trimIndent(),
        ) as RippleDrawable
        assertNotNull(ripple.content)
        assertNotNull(ripple.mask)

        val inset = parser.parse(
            """
            <inset xmlns:android="http://schemas.android.com/apk/res/android"
                android:insetLeft="8dp" android:insetTop="4dp">
                <shape><size android:width="40dp" android:height="20dp"/></shape>
            </inset>
            """.trimIndent(),
        ) as InsetDrawable
        assertEquals(48f, inset.intrinsicSize().width)
        assertEquals(24f, inset.intrinsicSize().height)

        val clip = parser.parse(
            """
            <clip xmlns:android="http://schemas.android.com/apk/res/android"
                android:clipOrientation="horizontal" android:gravity="left">
                <shape><solid android:color="#FF00FF00"/></shape>
            </clip>
            """.trimIndent(),
        ) as ClipDrawable
        assertEquals(0.5f, clip.visibleFraction(5000))

        val scale = parser.parse(
            """
            <scale xmlns:android="http://schemas.android.com/apk/res/android"
                android:scaleWidth="50%" android:scaleHeight="100%">
                <shape><solid android:color="#FF00FF00"/></shape>
            </scale>
            """.trimIndent(),
        ) as ScaleDrawable
        val (scaleX, scaleY) = scale.scaleFactors(5000)
        assertEquals(0.75f, scaleX, 0.001f)
        assertEquals(0.5f, scaleY, 0.001f)
    }

    @Test
    fun `animated vector seeks property values`() {
        val parser = DrawableXmlParser()
        val animated = parser.parse(
            """
            <animated-vector xmlns:android="http://schemas.android.com/apk/res/android">
                <vector android:width="24dp" android:height="24dp"
                    android:viewportWidth="24" android:viewportHeight="24">
                    <group android:name="spinner" android:pivotX="12" android:pivotY="12">
                        <path android:pathData="M12,2 L22,22 L2,22 z"
                            android:fillColor="#FF000000"/>
                    </group>
                </vector>
                <target android:name="spinner">
                    <objectAnimator android:propertyName="rotation"
                        android:duration="1000" android:valueFrom="0"
                        android:valueTo="360" android:interpolator="@android:anim/linear_interpolator"/>
                </target>
            </animated-vector>
            """.trimIndent(),
        ) as AnimatedVectorDrawable
        val values = DrawableResolver.animatedValues(animated, 250)
        assertEquals(90f, values["spinner"]?.get("rotation") ?: -1f, 0.01f)
        val atHalf = DrawableResolver.animatedVectorAt(animated, 500)
        assertEquals(180f, atHalf.findGroup("spinner")?.rotation ?: -1f, 0.01f)
    }

    @Test
    fun `path data arcs curves and flattening`() {
        val commands = PathDataParser.parse("M10,10 A5,5 0 1,1 20,20 C25,25 30,20 35,25 Z")
        assertEquals(4, commands.size)
        assertTrue(commands[1] is PathCommand.Arc)
        val bounds = PathGeometry.bounds(commands)!!
        assertTrue(bounds.width > 20f)
        val length = PathGeometry.length(commands)
        assertTrue(length > 40f)
        val smooth = PathDataParser.parse("M0,0 C10,0 10,10 20,10 S30,20 40,10")
        val second = smooth[2] as PathCommand.CubicTo
        // Reflected control point of (10,10) around (20,10) is (30,10).
        assertEquals(30f, second.control1X, 0.01f)
        assertEquals(10f, second.control1Y, 0.01f)
    }

    @Test
    fun `nine patch decode and draw cells`() {
        val width = 12
        val height = 12
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }
        fun set(x: Int, y: Int) {
            pixels[y * width + x] = 0xFF000000.toInt()
        }
        for (x in 4..7) set(x, 0)
        for (y in 4..7) set(0, y)
        for (x in 3..8) set(x, height - 1)
        for (y in 3..8) set(width - 1, y)
        val patch = NinePatch.decode(pixels, width, height)!!
        assertEquals(10, patch.width)
        assertEquals(listOf(StretchRegion(3, 7)), patch.stretchX)
        assertEquals(2f, patch.padding.left)
        assertEquals(2f, patch.padding.right)
        val cells = patch.drawCells(30, 30)
        assertEquals(9, cells.size)
        val stretchCell = cells.first { it.stretchy && it.source.left == 3 && it.source.top == 3 }
        assertEquals(24, stretchCell.dest.width)
        assertEquals(30, cells.maxOf { it.dest.right })
    }

    @Test
    fun `include merge and view inflation`() {
        val table = table()
        val config = DeviceConfig()
        val inflater = ResTreeLoader.inflater(table, config)
        val result = inflater.inflateLayout("main")
        val root = result.root!!
        assertEquals("LinearLayout", root.tag)
        assertEquals(
            listOf("header_title", "header_icon", "title", "chart"),
            root.children.map { it.id },
        )
        assertEquals("com.example.Chart", root.findById("chart")?.tag)
        assertEquals("header", root.findById("header_title")?.includedFrom)
    }

    @Test
    fun `include overrides and cycle diagnostics`() {
        val inflater = LayoutInflaterEngine { name ->
            when (name) {
                "row" -> """
                    <TextView xmlns:android="http://schemas.android.com/apk/res/android"
                        android:id="@+id/label" android:layout_width="wrap_content"
                        android:layout_height="wrap_content"/>
                """.trimIndent()
                "loop" -> """
                    <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android">
                        <include layout="@layout/loop"/>
                    </LinearLayout>
                """.trimIndent()
                else -> null
            }
        }
        val result = inflater.inflate(
            """
            <FrameLayout xmlns:android="http://schemas.android.com/apk/res/android">
                <include layout="@layout/row" android:id="@+id/custom"
                    android:layout_width="match_parent" android:visibility="gone"/>
            </FrameLayout>
            """.trimIndent(),
        )
        val child = result.root!!.children.single()
        assertEquals("custom", child.id)
        assertEquals("match_parent", child.attributes["layout_width"])
        assertEquals("gone", child.attributes["visibility"])
        val loop = inflater.inflateLayout("loop")
        assertTrue(loop.diagnostics.any { it.code == LinkCode.RESOURCE_CYCLE })
    }

    @Test
    fun `color state list and dimen conversion`() {
        val list = ValuesXmlParser.parseColorStateList(
            """
            <selector xmlns:android="http://schemas.android.com/apk/res/android">
                <item android:state_pressed="true" android:color="#FFFF0000"/>
                <item android:color="#FF0000FF"/>
            </selector>
            """.trimIndent(),
        )!!
        assertEquals(0xFFFF0000.toInt(), list.colorFor(setOf(ViewState.PRESSED)))
        assertEquals(0xFF0000FF.toInt(), list.colorFor(emptySet()))
        val config = DeviceConfig(densityDpi = 320, fontScale = 1.3f)
        assertEquals(32f, Dimens.toPx(ResValue.Dimen(16f, DimenUnit.DP), config), 0.01f)
        assertEquals(
            14f * 2f * 1.3f,
            Dimens.toPx(ResValue.Dimen(14f, DimenUnit.SP), config),
            0.01f,
        )
        assertEquals(1, Dimens.toPxSize(ResValue.Dimen(0.1f, DimenUnit.DP), DeviceConfig(densityDpi = 160)))
        assertNull(Colors.parse("#12"))
        assertEquals(0xFFFF0000.toInt(), Colors.parse("#F00"))
        assertEquals(0x88FF0000.toInt(), Colors.parse("#8F00"))
    }

    @Test
    fun `overlay priority shadows library resources`() {
        val table = resourceTable {
            string("title", "Library")
            color("brand", 0xFF0000FF.toInt())
            overlay {
                string("title", "App")
            }
        }
        val linker = table.linker(DeviceConfig())
        assertEquals("App", linker.string("title"))
        assertEquals(0xFF0000FF.toInt(), linker.color("brand"))
    }

    @Test
    fun `qualifier folder parsing round trip`() {
        val parsed = QualifierSet.parse("values-es-rAR-night-sw600dp-land-xhdpi-v31")
        assertTrue(parsed.unknown.isEmpty())
        val q = parsed.qualifiers
        assertEquals(ResLocale("es", "AR"), q.locale)
        assertEquals(true, q.night)
        assertEquals(600, q.smallestWidthDp)
        assertEquals(Orientation.LANDSCAPE, q.orientation)
        assertEquals(DensityBucket.XHDPI, q.density)
        assertEquals(31, q.version)
        assertEquals("es-rAR-sw600dp-land-night-xhdpi-v31", q.folderSuffix())
        val unknown = QualifierSet.parse("values-foo")
        assertEquals(listOf("foo"), unknown.unknown)
    }
}

package dev.rotalexdev.anything.preview.engine.harvest

import dev.rotalexdev.anything.preview.engine.coverage.LibraryRef
import dev.rotalexdev.anything.preview.engine.coverage.SurfaceKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HarvestTest {
    private val attrsXml = """
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <attr name="orientation">
                <enum name="horizontal" value="0" />
                <enum name="vertical" value="1" />
            </attr>
            <attr name="gravity">
                <flag name="top" value="0x30" />
                <flag name="bottom" value="0x50" />
                <flag name="center" value="0x11" />
            </attr>
            <attr name="text" format="string" />
            <attr name="textSize" format="dimension" />
            <attr name="background" format="reference|color" />
            <attr name="themeOnly" format="color" />
            <declare-styleable name="LinearLayout">
                <attr name="orientation" />
                <attr name="gravity" />
                <attr name="weightSum" format="float" />
            </declare-styleable>
            <declare-styleable name="TextView">
                <attr name="text" />
                <attr name="textSize" />
                <attr name="background" />
            </declare-styleable>
            <eat-comment />
        </resources>
    """.trimIndent()

    @Test
    fun `attrs parser reads formats enums and flags`() {
        val document = AttrsXmlParser.parse(attrsXml)
        assertTrue(document.diagnostics.isEmpty(), document.diagnostics.toString())
        val orientation = document.attributes.getValue("orientation")
        assertEquals(listOf("horizontal", "vertical"), orientation.enumValues.map { it.name })
        assertEquals(1L, orientation.enumValues[1].value)
        val gravity = document.attributes.getValue("gravity")
        assertEquals(0x30L, gravity.flagValues[0].value)
        assertEquals(
            setOf(AttrFormat.REFERENCE, AttrFormat.COLOR),
            document.attributes.getValue("background").formats,
        )
        assertEquals(2, document.styleables.size)
    }

    @Test
    fun `styleable references resolve against declarations`() {
        val document = AttrsXmlParser.parse(attrsXml)
        val linear = document.styleable("LinearLayout")!!
        val resolved = document.resolvedAttributes(linear)
        val orientation = resolved.first { it.name == "orientation" }
        assertEquals(2, orientation.enumValues.size)
        val weightSum = resolved.first { it.name == "weightSum" }
        assertEquals(setOf(AttrFormat.FLOAT), weightSum.formats)
    }

    @Test
    fun `malformed attrs xml is a diagnostic not a throw`() {
        val document = AttrsXmlParser.parse("<resources><attr name=\"x\">")
        assertTrue(document.attributes.isEmpty())
        assertTrue(document.diagnostics.isNotEmpty())
    }

    @Test
    fun `unknown format is diagnosed`() {
        val document = AttrsXmlParser.parse(
            """<resources><attr name="weird" format="banana" /></resources>""",
        )
        assertTrue(document.diagnostics.any { it.message.contains("banana") })
    }

    @Test
    fun `harvest denominator counts tags attrs and values`() {
        val document = AttrsXmlParser.parse(attrsXml)
        val denominator = SurfaceHarvest.fromAttrs(document, LibraryRef.ANDROID_FRAMEWORK)
        assertEquals(2, denominator.byKind(SurfaceKind.XML_TAG).size)
        // LinearLayout: orientation, gravity, weightSum. TextView: text,
        // textSize, background. Plus themeOnly under <theme>.
        assertEquals(7, denominator.byKind(SurfaceKind.XML_ATTRIBUTE).size)
        assertEquals(2, denominator.byKind(SurfaceKind.XML_ENUM_VALUE).size)
        assertEquals(3, denominator.byKind(SurfaceKind.XML_FLAG_VALUE).size)
        assertNotNull(denominator["xml-attribute:<theme>/themeOnly"])
        assertNotNull(denominator["xml-enum-value:LinearLayout/orientation/vertical"])
    }

    private val bcvApi = """
        public final class androidx/compose/material3/ButtonKt {
        	public static final fun Button (Landroidx/compose/ui/Modifier;""" +
        "Lkotlin/jvm/functions/Function0;Landroidx/compose/runtime/Composer;II)V\n" +
        """	public static final fun Text (Ljava/lang/String;Landroidx/compose/runtime/Composer;I)V
        }

        public final class androidx/compose/ui/ModifierKt {
        	public static final fun padding (Landroidx/compose/ui/Modifier;I)Landroidx/compose/ui/Modifier;
        }

        public final class androidx/compose/material3/Tokens {
        	public static final field ${'$'}stable I
        	public final fun getPrimary ()J
        }
        """.trimIndent()

    @Test
    fun `bcv parser reads classes functions and fields`() {
        val document = ApiFileParser.parse(bcvApi)
        assertEquals(ApiDialect.BINARY_COMPATIBILITY, document.dialect)
        assertEquals(3, document.classes.size)
        val button = document.functions.first { it.name == "Button" }
        assertEquals("androidx.compose.material3.ButtonKt", button.ownerClass)
        assertEquals(5, button.parameters.size)
        assertEquals("androidx.compose.ui.Modifier", button.parameters[0].typeName)
        assertEquals("Unit", button.returnType)
        assertTrue(button.looksComposable)
        // Synthetic Composer + $changed/$default tail are not user surface.
        assertEquals(2, button.userParameters().size)
        assertEquals(1, document.properties.size)
    }

    @Test
    fun `bcv malformed member is diagnosed with line`() {
        val document = BcvApiParser.parse(
            """
            public final class com/example/Foo {
                public fun broken (NotADescriptor
            }
            """.trimIndent(),
        )
        assertTrue(document.diagnostics.isNotEmpty())
        assertEquals(2, document.diagnostics[0].line)
    }

    private val signatureApi = """
        package androidx.compose.material3

        @Composable
        public fun Button(
            onClick: () -> Unit,
            modifier: Modifier = Modifier,
            enabled: Boolean = true,
            content: @Composable () -> Unit,
        )

        @Composable
        public fun Text(
            text: String,
            modifier: Modifier = Modifier,
            fontSize: TextUnit = TextUnit.Unspecified,
            maxLines: Int = Int.MAX_VALUE,
        )

        public fun Modifier.padding(all: Dp): Modifier

        public val LocalContentColor: ProvidableCompositionLocal<Color>
    """.trimIndent()

    @Test
    fun `signature parser reads parameters defaults and annotations`() {
        val document = ApiFileParser.parse(signatureApi)
        assertEquals(ApiDialect.KOTLIN_SIGNATURE, document.dialect)
        val button = document.functions.first { it.name == "Button" }
        assertTrue(button.isComposable)
        assertEquals(
            listOf("onClick", "modifier", "enabled", "content"),
            button.parameters.map { it.name },
        )
        assertFalse(button.parameters[0].hasDefault)
        assertTrue(button.parameters[1].hasDefault)
        assertEquals("() -> Unit", button.parameters[0].typeName)
        val text = document.functions.first { it.name == "Text" }
        assertEquals(4, text.parameters.size)
        assertEquals(1, document.properties.size)
        assertEquals("LocalContentColor", document.properties[0].name)
    }

    @Test
    fun `modifier extension is classified as modifier surface`() {
        val document = ApiFileParser.parse(signatureApi)
        val denominator = SurfaceHarvest.fromApi(document, LibraryRef("material3", "1.3.1"))
        val modifiers = denominator.byKind(SurfaceKind.COMPOSE_MODIFIER)
        assertEquals(1, modifiers.size)
        assertEquals("padding", modifiers[0].name)
        val parameters = denominator.byKind(SurfaceKind.COMPOSE_PARAMETER)
        // Button 4 + Text 4 + padding 1.
        assertEquals(9, parameters.size)
        assertNotNull(
            denominator[
                "compose-parameter:androidx.compose.material3.<top-level>#Button/modifier",
            ],
        )
    }

    @Test
    fun `jvm descriptor parser handles arrays and primitives`() {
        val descriptor = JvmDescriptorParser.parseMethod("([Ljava/lang/String;I)[I")
        assertNotNull(descriptor)
        assertEquals("Array<java.lang.String>", descriptor!!.parameters[0].displayName)
        assertEquals("Int", descriptor.parameters[1].displayName)
        assertEquals("Array<Int>", descriptor.returnType.displayName)
        assertNull(JvmDescriptorParser.parseMethod("(Q)V"))
        assertNull(JvmDescriptorParser.parseMethod("not a descriptor"))
    }

    @Test
    fun `denominator diff sees version bump additions`() {
        val before = SurfaceHarvest.fromAttrs(
            AttrsXmlParser.parse(attrsXml),
            LibraryRef.ANDROID_FRAMEWORK,
        )
        val after = SurfaceHarvest.fromAttrs(
            AttrsXmlParser.parse(
                attrsXml.replace(
                    "</resources>",
                    "<declare-styleable name=\"NewWidget\"><attr name=\"text\" /></declare-styleable></resources>",
                ),
            ),
            LibraryRef.ANDROID_FRAMEWORK,
        )
        val diff = before.diff(after)
        assertTrue(diff.added.any { it.id == "xml-tag:NewWidget" })
        assertTrue(diff.removed.isEmpty())
        assertEquals(before.size, diff.kept)
    }
}

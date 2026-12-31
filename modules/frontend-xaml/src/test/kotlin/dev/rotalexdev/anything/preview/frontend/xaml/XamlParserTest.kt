package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class XamlParserTest {
    private fun evaluate(source: String, maxSteps: Long = PreviewRequest.DEFAULT_MAX_STEPS) =
        XamlFrontend().createSession().use {
            it.evaluate(PreviewRequest(source, maxSteps = maxSteps, sourceName = "Main.xaml"))
        }

    private fun failureCode(source: String, maxSteps: Long = PreviewRequest.DEFAULT_MAX_STEPS): String {
        val result = evaluate(source, maxSteps)
        assertTrue(result is PreviewResult.Failure, result.diagnostics.toString())
        val diagnostic = result.diagnostics.single()
        assertEquals(Severity.ERROR, diagnostic.severity)
        assertEquals("xaml", diagnostic.frontendId)
        return diagnostic.code
    }

    @Test
    fun `malformed documents fail with parse error and span`() {
        assertEquals("xaml.parse-error", failureCode(""))
        assertEquals("xaml.parse-error", failureCode("<StackPanel>"))
        assertEquals("xaml.parse-error", failureCode("<StackPanel></Grid>"))
        assertEquals("xaml.parse-error", failureCode("<Grid /><Grid />"))
        assertEquals("xaml.parse-error", failureCode("<Button Content=OK />"))
        assertEquals("xaml.parse-error", failureCode("<Button Content=\"a\" Content=\"b\" />"))
        assertEquals("xaml.parse-error", failureCode("<TextBlock Text=\"a & b\" />"))
        assertEquals("xaml.parse-error", failureCode("<TextBlock>&nbsp;</TextBlock>"))
        val result = evaluate("<StackPanel>\n  <Button>\n</StackPanel>")
        val span = result.diagnostics.single().span
        assertNotNull(span)
        assertEquals("Main.xaml", span?.file)
        assertEquals(3, span?.startLine)
    }

    @Test
    fun `doctype is rejected so there is no entity expansion surface`() {
        val source = """
            <!DOCTYPE Window [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <Window><TextBlock Text="&xxe;" /></Window>
        """.trimIndent()
        assertEquals("xaml.parse-error", failureCode(source))
    }

    @Test
    fun `comments processing instructions cdata and entities parse`() {
        val source = """
            <?xml version="1.0" encoding="utf-8"?>
            <!-- comentario -->
            <StackPanel>
                <TextBlock><![CDATA[a < b & c]]></TextBlock>
                <TextBlock Text="&#72;&#x6F;la &quot;che&quot;" />
            </StackPanel>
        """.trimIndent()
        val result = evaluate(source)
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        val root = (result as PreviewResult.Success).root
        assertEquals("a < b & c", root.children[0].props.string("text"))
        assertEquals("Hola \"che\"", root.children[1].props.string("text"))
    }

    @Test
    fun `budget is deterministic and exceeded budget fails`() {
        val source = "<StackPanel>" + "<TextBlock Text=\"x\" />".repeat(50) + "</StackPanel>"
        val first = evaluate(source)
        val second = evaluate(source)
        assertTrue(first is PreviewResult.Success)
        assertTrue(second is PreviewResult.Success)
        assertEquals(
            (first as PreviewResult.Success).meta.steps,
            (second as PreviewResult.Success).meta.steps,
        )
        assertEquals("xaml.budget-exceeded", failureCode(source, maxSteps = 10L))
    }

    @Test
    fun `deep nesting fails instead of overflowing`() {
        val depth = 105 // past the parser's nesting cap of 100
        val source = "<Border>".repeat(depth) + "</Border>".repeat(depth)
        assertEquals("xaml.parse-error", failureCode(source))
    }

    @Test
    fun `unknown element warns and keeps children`() {
        val result = evaluate(
            "<StackPanel><controls:Gauge Value=\"3\"><TextBlock Text=\"in\" /></controls:Gauge></StackPanel>",
        )
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        val success = result as PreviewResult.Success
        val gauge = success.root.children.single()
        assertEquals("xaml.gauge", gauge.kind.id)
        assertEquals("Gauge", gauge.props.string("sourceKind"))
        assertEquals(3, gauge.props.int("value"))
        assertEquals("in", gauge.children.single().props.string("text"))
        val warning = success.diagnostics.single()
        assertEquals("xaml.unknown-element", warning.code)
        assertEquals(Severity.WARNING, warning.severity)
    }

    @Test
    fun `invalid attribute values warn and keep the raw string`() {
        val result = evaluate(
            "<TextBlock Text=\"x\" Width=\"ancho\" Margin=\"1,2,3\" " +
                "Background=\"NoEsColor\" HorizontalAlignment=\"Diagonal\" FontSize=\"-4\" />",
        )
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        val success = result as PreviewResult.Success
        assertEquals(5, success.diagnostics.count { it.code == "xaml.invalid-value" })
        assertTrue(success.diagnostics.all { it.severity == Severity.WARNING })
        assertEquals("ancho", success.root.props.string("width"))
        assertEquals("1,2,3", success.root.props.string("margin"))
        assertEquals("NoEsColor", success.root.props.string("background"))
        assertEquals("Diagonal", success.root.props.string("horizontalAlignment"))
        assertEquals("x", success.root.props.string("text"))
    }

    @Test
    fun `unsupported property element is declared not rendered`() {
        val result = evaluate(
            """
            <Window>
                <Window.Resources>
                    <SolidColorBrush x:Key="Accent" Color="Red"
                        xmlns:x="http://schemas.microsoft.com/winfx/2006/xaml" />
                </Window.Resources>
                <TextBlock Text="hola" />
            </Window>
            """.trimIndent(),
        )
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        val success = result as PreviewResult.Success
        assertEquals(true, success.root.props.bool("hasResources"))
        assertEquals(1, success.root.children.size)
        assertEquals(
            "xaml.unsupported-property-element",
            success.diagnostics.single().code,
        )
    }

    @Test
    fun `escaped literal and visibility and disabled state`() {
        val result = evaluate(
            "<StackPanel><TextBlock Text=\"{}{Binding}\" Visibility=\"Collapsed\" />" +
                "<Button Content=\"OK\" IsEnabled=\"False\" /></StackPanel>",
        )
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        val root = (result as PreviewResult.Success).root
        assertEquals("{Binding}", root.children[0].props.string("text"))
        assertEquals(false, root.children[0].props.bool("visible"))
        assertEquals("Collapsed", root.children[0].props.enumName("visibility"))
        assertEquals(true, root.children[1].semantics.disabled)
        assertEquals(false, root.children[1].props.bool("isEnabled"))
    }
}

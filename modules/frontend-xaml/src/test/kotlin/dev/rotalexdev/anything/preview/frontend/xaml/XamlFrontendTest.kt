package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.unified.spi.PreviewSession
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class XamlFrontendTest {
    private fun evaluate(source: String, request: PreviewRequest = PreviewRequest(source)): PreviewResult =
        XamlFrontend().createSession().use { it.evaluate(request) }

    private fun success(result: PreviewResult): PreviewResult.Success {
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String, request: PreviewRequest = PreviewRequest(source)): UiNode =
        success(evaluate(source, request)).root

    @Test
    fun `frontend identity and registry routing`() {
        val frontend = XamlFrontend()
        assertEquals(FrontendId("xaml"), frontend.id)
        assertEquals("XAML", frontend.displayName)
        assertEquals(setOf("xaml"), frontend.fileExtensions)
        assertEquals(FrontendId("xaml"), frontend.coverage().frontendId)
        val registry = FrontendRegistry(listOf(frontend))
        assertEquals(frontend, registry.byExtension(".XAML"))
        assertEquals(frontend, registry.require(FrontendId("xaml")))
    }

    @Test
    fun `stack panel tree maps kinds style props and semantics`() {
        val source = """
            <Window xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation"
                    xmlns:x="http://schemas.microsoft.com/winfx/2006/xaml"
                    Title="Hola" Width="800" Height="450">
                <StackPanel Orientation="Vertical" Margin="16" Background="#FF112233">
                    <TextBlock x:Name="Title" Text="Bienvenido" FontSize="20"
                               Foreground="White" HorizontalAlignment="Center" />
                    <Button x:Name="SaveButton" Content="Guardar" Width="120"
                            Margin="0,8,0,0" Padding="12,6" Click="OnSave" />
                </StackPanel>
            </Window>
        """.trimIndent()
        val result = success(evaluate(source))
        assertEquals("xaml", result.meta.frontendId)
        assertTrue(result.meta.steps > 0)
        assertEquals(listOf("click:OnSave@SaveButton"), result.meta.actionIds)
        val root = result.root
        assertEquals("scaffold", root.kind.id)
        assertEquals("Window", root.props.string("sourceKind"))
        assertEquals("Hola", root.props.string("title"))
        assertEquals(SizeSpec.Fixed(800.0), root.style.width)
        val panel = root.children.single()
        assertEquals("column", panel.kind.id)
        assertEquals("Vertical", panel.props.enumName("orientation"))
        assertEquals(16.0, panel.style.margin?.left)
        assertEquals(PropValue.Color(0xFF112233L), panel.style.background)
        val title = panel.children[0]
        assertEquals("text", title.kind.id)
        assertEquals("Title", title.id)
        assertEquals("Bienvenido", title.props.string("text"))
        assertEquals(PropValue.Dim(20.0, DimUnit.SP), title.props["fontSize"])
        assertEquals(PropValue.Color(0xFFFFFFFFL), title.props.color("foreground"))
        assertEquals("Center", title.props.enumName("horizontalAlignment"))
        assertEquals("Bienvenido", title.semantics.label)
        assertNotNull(title.span)
        val button = panel.children[1]
        assertEquals("button", button.kind.id)
        assertEquals("Guardar", button.props.string("text"))
        assertEquals(8.0, button.style.margin?.top)
        assertEquals(12.0, button.style.padding?.left)
        assertEquals(6.0, button.style.padding?.top)
        assertEquals(Role.BUTTON, button.semantics.role)
        assertEquals("click:OnSave@SaveButton", button.actions.single().id)
        assertEquals(
            PropValue.Str("OnSave"),
            button.props.map("eventHandlers")?.get("Click"),
        )
    }

    @Test
    fun `horizontal stack panel is a row and grid keeps definitions and positions`() {
        val root = rootOf(
            """
            <Grid>
                <Grid.RowDefinitions>
                    <RowDefinition Height="Auto" />
                    <RowDefinition Height="*" />
                </Grid.RowDefinitions>
                <Grid.ColumnDefinitions>
                    <ColumnDefinition Width="200" />
                    <ColumnDefinition Width="2*" />
                </Grid.ColumnDefinitions>
                <StackPanel Grid.Row="1" Grid.Column="1" Orientation="Horizontal">
                    <TextBlock Text="A" />
                    <TextBlock Text="B" />
                </StackPanel>
            </Grid>
            """.trimIndent(),
        )
        assertEquals("grid", root.kind.id)
        assertEquals(
            listOf(PropValue.Str("Auto"), PropValue.Str("*")),
            root.props.list("rowDefinitions"),
        )
        assertEquals(
            listOf(PropValue.Str("200"), PropValue.Str("2*")),
            root.props.list("columnDefinitions"),
        )
        val row = root.children.single()
        assertEquals("row", row.kind.id)
        assertEquals(1, row.props.int("gridRow"))
        assertEquals(1, row.props.int("gridColumn"))
        assertEquals(2, row.children.size)
    }

    @Test
    fun `controls map to shared kinds with typed props`() {
        val root = rootOf(
            """
            <StackPanel>
                <Border BorderBrush="SteelBlue" BorderThickness="2" CornerRadius="8" Padding="4">
                    <Image Source="logo.png" Width="64" Height="64" />
                </Border>
                <TextBox Text="hola" PlaceholderText="Nombre" />
                <PasswordBox />
                <CheckBox Content="Acepto" IsChecked="True" />
                <RadioButton Content="Uno" GroupName="g" IsChecked="False" />
                <Slider Minimum="0" Maximum="10" Value="4" />
                <ScrollViewer><TextBlock Text="scroll" /></ScrollViewer>
                <ListView><TextBlock Text="item" /></ListView>
            </StackPanel>
            """.trimIndent(),
        )
        val kinds = root.children.map { it.kind.id }
        assertEquals(
            listOf("surface", "text-field", "text-field", "checkbox", "radio", "slider", "scroll", "list"),
            kinds,
        )
        val border = root.children[0]
        assertEquals(2.0, border.style.border?.width)
        assertEquals(PropValue.Color(0xFF4682B4L), border.style.border?.color)
        assertEquals(8.0, border.style.cornerRadius)
        assertEquals("logo.png", border.children.single().props.string("source"))
        assertEquals("Nombre", root.children[1].props.string("placeholderText"))
        assertEquals(true, root.children[2].props.bool("password"))
        assertEquals(true, root.children[3].props.bool("checked"))
        assertEquals("checked", root.children[3].semantics.stateDescription)
        assertEquals(Role.CHECKBOX, root.children[3].semantics.role)
        assertEquals("g", root.children[4].props.string("groupName"))
        assertEquals(4.0, root.children[5].props.double("value"))
        assertEquals(10.0, root.children[5].props.double("maximum"))
    }

    @Test
    fun `bindings are declared and resolved from inputs when present`() {
        val source = """
            <StackPanel>
                <TextBlock Text="{Binding User.Name, Mode=OneWay}" />
                <TextBlock Text="{Binding Missing}" />
                <Button Content="Guardar" Command="{Binding SaveCommand}" />
                <ListView ItemsSource="{Binding Items}" />
            </StackPanel>
        """.trimIndent()
        val inputs = mapOf(
            "User" to PropValue.MapVal(mapOf("Name" to PropValue.Str("Jessica"))),
        )
        val result = success(evaluate(source, PreviewRequest(source, inputs = inputs)))
        val resolved = result.root.children[0]
        assertEquals("Jessica", resolved.props.string("text"))
        val declaration = resolved.props.map("bindings")?.get("Text") as? PropValue.MapVal
        assertEquals(PropValue.Str("User.Name"), declaration?.entries?.get("path"))
        assertEquals(PropValue.Str("OneWay"), declaration?.entries?.get("mode"))
        val unresolved = result.root.children[1]
        assertEquals("{Binding Missing}", unresolved.props.string("text"))
        assertNotNull(unresolved.props.map("bindings")?.get("Text"))
        assertEquals(listOf("click:SaveCommand@0.2"), result.meta.actionIds)
        val list = result.root.children[3]
        assertNotNull(list.props.map("bindings")?.get("ItemsSource"))
    }

    @Test
    fun `static resource becomes a ref and unknown attributes are preserved`() {
        val root = rootOf(
            """
            <Button Content="OK" Style="{StaticResource PrimaryButton}"
                    CustomFlag="yes" CustomCount="3" />
            """.trimIndent(),
        )
        val ref = root.props.ref("style")
        assertEquals("xaml-resource", ref?.kind?.id)
        assertEquals("PrimaryButton", ref?.name)
        assertEquals(
            PropValue.Str("{StaticResource PrimaryButton}"),
            root.props.map("markupExtensions")?.get("Style"),
        )
        assertEquals("yes", root.props.string("customFlag"))
        assertEquals(3, root.props.int("customCount"))
    }

    @Test
    fun `dispatch click marks state and re-evaluates`() {
        val source = """
            <StackPanel>
                <Button x:Name="Save" Content="Guardar" Click="OnSave" />
            </StackPanel>
        """.trimIndent()
        XamlFrontend().createSession().use { session ->
            val first = success(session.evaluate(PreviewRequest(source)))
            assertNull(first.root.props["eventCounts"])
            val second = success(session.dispatch("click:OnSave@Save"))
            assertEquals(
                PropValue.Num(1.0),
                second.root.props.map("eventCounts")?.get("OnSave"),
            )
            assertEquals("OnSave", second.root.props.string("lastEventHandler"))
            assertEquals("Click", second.root.props.string("lastEvent"))
            val button = second.root.children.single()
            assertEquals(true, button.props.bool("clicked"))
            assertEquals(1, button.props.int("eventCount"))
            val third = success(session.dispatch("click:OnSave@Save"))
            assertEquals(
                PropValue.Num(2.0),
                third.root.props.map("eventCounts")?.get("OnSave"),
            )
        }
    }

    @Test
    fun `dispatch toggles checkbox and selects radio`() {
        val source = """
            <StackPanel>
                <CheckBox x:Name="Accept" Content="Acepto" IsChecked="False" Click="OnAccept" />
                <RadioButton x:Name="One" Content="Uno" IsChecked="False" Checked="OnOne" />
            </StackPanel>
        """.trimIndent()
        XamlFrontend().createSession().use { session ->
            success(session.evaluate(PreviewRequest(source)))
            val afterCheck = success(session.dispatch("click:OnAccept@Accept"))
            assertEquals(true, afterCheck.root.children[0].props.bool("checked"))
            val afterUncheck = success(session.dispatch("click:OnAccept@Accept"))
            assertEquals(false, afterUncheck.root.children[0].props.bool("checked"))
            val afterRadio = success(session.dispatch("checked:OnOne@One"))
            assertEquals(true, afterRadio.root.children[1].props.bool("checked"))
        }
    }

    @Test
    fun `unknown action and dispatch before evaluate fail with spi code`() {
        XamlFrontend().createSession().use { session ->
            val before = session.dispatch("click:OnSave@Save")
            assertTrue(before is PreviewResult.Failure)
            assertEquals("spi.unknown-action", before.diagnostics.single().code)
            success(session.evaluate(PreviewRequest("<Button Content=\"OK\" />")))
            val unknown = session.dispatch("click:Nope@Save")
            assertTrue(unknown is PreviewResult.Failure)
            assertEquals("spi.unknown-action", unknown.diagnostics.single().code)
            assertEquals(Severity.ERROR, unknown.diagnostics.single().severity)
        }
    }

    @Test
    fun `closed session throws and close is idempotent`() {
        val session: PreviewSession = XamlFrontend().createSession()
        session.close()
        session.close()
        assertThrows(IllegalStateException::class.java) {
            session.evaluate(PreviewRequest("<Grid />"))
        }
        assertThrows(IllegalStateException::class.java) { session.dispatch("click:X@0") }
    }

    @Test
    fun `inner text becomes text prop and mixed content a text child`() {
        val root = rootOf(
            """
            <StackPanel>
                <TextBlock>Hola &amp; chau</TextBlock>
                <Border>antes<TextBlock Text="medio" /></Border>
            </StackPanel>
            """.trimIndent(),
        )
        assertEquals("Hola & chau", root.children[0].props.string("text"))
        val border = root.children[1]
        assertEquals("text", border.children[0].kind.id)
        assertEquals("antes", border.children[0].props.string("text"))
        assertEquals("medio", border.children[1].props.string("text"))
    }
}

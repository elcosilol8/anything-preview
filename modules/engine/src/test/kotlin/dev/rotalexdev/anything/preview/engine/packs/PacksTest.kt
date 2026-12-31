package dev.rotalexdev.anything.preview.engine.packs

import dev.rotalexdev.anything.preview.engine.a11y.Role
import dev.rotalexdev.anything.preview.engine.a11y.SemanticsAction
import dev.rotalexdev.anything.preview.engine.paint.DisplayListBuilder
import dev.rotalexdev.anything.preview.engine.paint.DrawOp
import dev.rotalexdev.anything.preview.engine.paint.Rect
import dev.rotalexdev.anything.preview.engine.paint.Size
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PacksTest {
    @Test
    fun `semver parse compare and prerelease`() {
        assertEquals(SemVer(1, 2, 3), SemVer.parse("1.2.3"))
        assertEquals(SemVer(1, 2, 0), SemVer.parse("v1.2"))
        assertNull(SemVer.parse("banana"))
        assertTrue(SemVer(1, 2, 3) < SemVer(1, 3, 0))
        assertTrue(SemVer(1, 0, 0, "alpha") < SemVer(1, 0, 0))
        assertTrue(SemVer(1, 0, 0, "alpha.1") < SemVer(1, 0, 0, "alpha.beta"))
    }

    @Test
    fun `version ranges caret tilde interval`() {
        val caret = VersionRange.parse("^1.2.3")!!
        assertTrue(caret.contains(SemVer(1, 9, 0)))
        assertFalse(caret.contains(SemVer(2, 0, 0)))
        assertFalse(caret.contains(SemVer(1, 2, 2)))
        val caretZero = VersionRange.parse("^0.2.3")!!
        assertTrue(caretZero.contains(SemVer(0, 2, 9)))
        assertFalse(caretZero.contains(SemVer(0, 3, 0)))
        val tilde = VersionRange.parse("~1.2.3")!!
        assertTrue(tilde.contains(SemVer(1, 2, 9)))
        assertFalse(tilde.contains(SemVer(1, 3, 0)))
        val interval = VersionRange.parse("[1.0,2.0)")!!
        assertTrue(interval.contains(SemVer(1, 0, 0)))
        assertFalse(interval.contains(SemVer(2, 0, 0)))
        assertTrue(VersionRange.parse("*")!!.contains(SemVer(9, 9, 9)))
        assertTrue(VersionRange.parse(">=1.2")!!.contains(SemVer(3, 0, 0)))
    }

    @Test
    fun `material3 button measures paints and describes`() {
        val pack = BuiltinPacks.material3()
        val button = pack.component("Button")!!
        val props = mapOf("text" to PropValue.Text("Guardar"))
        val size = button.measure(props, Constraints(maxWidth = 360f))
        assertEquals(40f, size.height)
        assertTrue(size.width > 80f)
        val ops = button.paint(props, Rect(0f, 0f, size.width, size.height))
        assertTrue(ops.any { it is DrawOp.RoundRect })
        assertTrue(ops.any { it is DrawOp.Text && it.text == "Guardar" })
        val semantics = button.semantics(props, Rect(0f, 0f, size.width, size.height), "btn")
        assertEquals(Role.BUTTON, semantics.role)
        assertEquals("Guardar", semantics.accessibleName)
        assertTrue(SemanticsAction.CLICK in semantics.actions)
        assertTrue(button.coverage.covers(FidelityLevel.L3_INTERACTION))
    }

    @Test
    fun `prop validation catches type and required errors`() {
        val pack = BuiltinPacks.material3()
        val switch = pack.component("Switch")!!
        assertTrue(switch.validate(emptyMap()).any { it.contains("checked") })
        assertTrue(
            switch.validate(mapOf("checked" to PropValue.Text("yes")))
                .any { it.contains("BOOLEAN") },
        )
        assertTrue(
            switch.validate(mapOf("nope" to PropValue.BoolValue(true)))
                .any { it.contains("not a prop") },
        )
        assertTrue(switch.validate(mapOf("checked" to PropValue.BoolValue(true))).isEmpty())
    }

    @Test
    fun `all builtin packs have behavior and coverage`() {
        for (pack in BuiltinPacks.all()) {
            assertTrue(pack.components.isNotEmpty(), pack.id)
            for (component in pack.components) {
                val values = component.props
                    .filter { it.required }
                    .associate { spec ->
                        spec.name to when (spec.type) {
                            PropType.BOOLEAN -> PropValue.BoolValue(true)
                            PropType.STRING -> PropValue.Text("x")
                            PropType.FLOAT, PropType.DP -> PropValue.FloatValue(1f)
                            PropType.INT -> PropValue.IntValue(1)
                            else -> PropValue.Text("x")
                        }
                    }
                val size = component.measure(values, Constraints(maxWidth = 360f, maxHeight = 640f))
                assertTrue(size.width >= 0f && size.height >= 0f, "${pack.id}/${component.name}")
                val ops = component.paint(values, Rect(0f, 0f, maxOf(size.width, 10f), maxOf(size.height, 10f)))
                assertTrue(ops.isNotEmpty(), "${pack.id}/${component.name} paints nothing")
            }
            assertTrue(pack.coverageAt(FidelityLevel.L0_PARSE) > 0.9f, pack.id)
            assertTrue(pack.coverageReport().contains(pack.id))
        }
    }

    @Test
    fun `registry resolves versions and reports ambiguity`() {
        val registry = PackRegistry()
        registry.register(BuiltinPacks.material3(SemVer(1, 2, 0)))
        registry.register(BuiltinPacks.material3(SemVer(1, 3, 0)))
        registry.register(BuiltinPacks.tv())
        val resolved = registry.resolve("material3", "Button", VersionRange.parse("^1.2.0")!!)
        assertTrue(resolved is PackRegistry.Resolution.Found)
        assertEquals(SemVer(1, 3, 0), (resolved as PackRegistry.Resolution.Found).pack.version)
        assertTrue(registry.resolve("material3", "Nope") is PackRegistry.Resolution.NotFound)
        // Text exists in material3 only among these two; TvText is distinct.
        assertTrue(registry.resolveGlobal("Button") is PackRegistry.Resolution.Found)
        val withGlance = PackRegistry.withBuiltins()
        assertTrue(withGlance.coverageReport().contains("aggregate"))
        assertTrue(withGlance.coverageAt(FidelityLevel.L2_PAINT) > 0.5f)
    }

    private class StarBadge : CustomComponent {
        override val name: String = "StarBadge"
        override val props: List<PropSpec> = listOf(
            PropSpec("count", PropType.INT, default = PropValue.IntValue(3)),
        )

        override fun measure(props: Props, constraints: Constraints): Size = Size(props.int("count", 3) * 24f, 24f)

        override fun paint(props: Props, bounds: Rect, canvas: DisplayListBuilder) {
            for (i in 0 until props.int("count", 3)) {
                canvas.circle(
                    dev.rotalexdev.anything.preview.engine.paint.Point(bounds.left + 12f + i * 24f, bounds.center.y),
                    10f,
                    dev.rotalexdev.anything.preview.engine.paint.Paint.solid(
                        dev.rotalexdev.anything.preview.engine.paint.ArgbColor.rgb(255, 193, 7),
                    ),
                )
            }
        }
    }

    private class Exploding : CustomComponent {
        override val name: String = "Exploding"
        override fun measure(props: Props, constraints: Constraints): Size = throw IllegalStateException("boom")

        override fun paint(props: Props, bounds: Rect, canvas: DisplayListBuilder): Unit =
            throw IllegalStateException("boom")
    }

    @Test
    fun `extension sdk sandboxes failures and quarantines`() {
        var now = 0L
        val sdk = ExtensionSdk(clock = MillisClock { now })
        sdk.register(StarBadge())
        sdk.register(Exploding(), SandboxBudget(maxConsecutiveFailures = 2, quarantineMillis = 1000))
        val measured = sdk.measure("StarBadge", emptyMap(), Constraints())
        assertTrue(measured is SandboxedResult.Ok)
        assertEquals(72f, (measured as SandboxedResult.Ok).value.width)
        val painted = sdk.paint("StarBadge", emptyMap(), Rect(0f, 0f, 72f, 24f))
        assertEquals(3, (painted as SandboxedResult.Ok).value.size)

        assertTrue(sdk.measure("Exploding", emptyMap(), Constraints()) is SandboxedResult.Failed)
        assertTrue(sdk.measure("Exploding", emptyMap(), Constraints()) is SandboxedResult.Failed)
        assertTrue(sdk.measure("Exploding", emptyMap(), Constraints()) is SandboxedResult.Quarantined)
        assertEquals(ExtensionHealth.QUARANTINED, sdk.metrics("Exploding")?.health)
        now += 2000
        assertTrue(sdk.measure("Exploding", emptyMap(), Constraints()) is SandboxedResult.Failed)

        val spec = sdk.asComponentSpec("Exploding")!!
        val fallbackSize = spec.measure(emptyMap(), Constraints())
        assertEquals(100f, fallbackSize.width)
        val fallbackOps = spec.paint(emptyMap(), Rect(0f, 0f, 100f, 48f))
        assertTrue(fallbackOps.isNotEmpty())
    }

    @Test
    fun `extension sdk enforces op budget`() {
        val noisy = object : CustomComponent {
            override val name: String = "Noisy"
            override fun measure(props: Props, constraints: Constraints): Size = Size(10f, 10f)
            override fun paint(props: Props, bounds: Rect, canvas: DisplayListBuilder) {
                repeat(100) {
                    canvas.rect(bounds, dev.rotalexdev.anything.preview.engine.paint.ArgbColor.RED)
                }
            }
        }
        val sdk = ExtensionSdk()
        sdk.register(noisy, SandboxBudget(maxOps = 10))
        val result = sdk.paint("Noisy", emptyMap(), Rect(0f, 0f, 10f, 10f))
        assertTrue(result is SandboxedResult.Failed)
        assertTrue((sdk.metrics("Noisy")?.budgetViolations ?: 0) >= 1)
    }

    @Test
    fun `custom components become a pack`() {
        val sdk = ExtensionSdk()
        sdk.register(StarBadge())
        val pack = sdk.asPack("custom", SemVer(0, 1, 0))
        assertEquals(listOf("StarBadge"), pack.componentNames())
        val registry = PackRegistry().register(pack)
        assertTrue(registry.resolveGlobal("StarBadge") is PackRegistry.Resolution.Found)
    }
}

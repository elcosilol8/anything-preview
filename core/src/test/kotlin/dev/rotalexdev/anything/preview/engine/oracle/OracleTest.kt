package dev.rotalexdev.anything.preview.engine.oracle

import dev.rotalexdev.anything.preview.engine.coverage.FidelityLevel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OracleTest {
    private val xmlSource = """
        <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:orientation="vertical"
            android:padding="16dp">
            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="Hello" />
            <Button
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="OK" />
        </LinearLayout>
    """.trimIndent()

    private val composeSource = """
        Column(Modifier.padding(16.dp)) {
            Text("Hello")
            Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                Text("OK")
            }
        }
    """.trimIndent()

    @Test
    fun `xml subject renders bounds pixels and semantics`() {
        val frame = XmlSubjectRenderer().render(
            RenderRequest(SourceKind.XML, xmlSource, "xml-test"),
        )
        assertTrue(frame.succeeded, frame.diagnostics.toString())
        val bounds = frame.bounds!!
        assertEquals("LinearLayout", bounds.kind)
        assertEquals(2, bounds.children.size)
        assertEquals("TextView", bounds.children[0].kind)
        assertNotNull(frame.pixels)
        assertEquals(720, frame.pixels!!.width)
        val semantics = frame.semantics!!
        assertEquals("text", semantics.children[0].role)
        assertEquals("Hello", semantics.children[0].label)
        assertEquals("button", semantics.children[1].role)
        assertTrue("click" in semantics.children[1].actions)
    }

    @Test
    fun `xml subject is deterministic`() {
        val request = RenderRequest(SourceKind.XML, xmlSource, "xml-det")
        val first = XmlSubjectRenderer().render(request)
        val second = XmlSubjectRenderer().render(request)
        assertEquals(first.bounds, second.bounds)
        assertEquals(first.pixels!!.contentHash(), second.pixels!!.contentHash())
    }

    @Test
    fun `compose subject renders tree with layout`() {
        val frame = ComposeSubjectRenderer().render(
            RenderRequest(SourceKind.COMPOSE, composeSource, "compose-test"),
        )
        assertTrue(frame.succeeded, frame.diagnostics.toString())
        val bounds = frame.bounds!!
        assertEquals("Column", bounds.kind)
        assertEquals(2, bounds.children.size)
        val text = bounds.children[0]
        val button = bounds.children[1]
        assertTrue(button.rect.top >= text.rect.bottom, "$text vs $button")
        assertEquals("button", frame.semantics!!.children[1].role)
    }

    @Test
    fun `differential self comparison passes all levels`() {
        val runner = DifferentialRunner()
        val xmlResult = runner.run(
            RenderRequest(SourceKind.XML, xmlSource, "xml-self"),
            XmlSubjectRenderer(),
            XmlSubjectRenderer(),
        )
        assertTrue(xmlResult.passed(FidelityLevel.L0_PARSE), xmlResult.summary())
        assertTrue(xmlResult.passed(FidelityLevel.L1_LAYOUT), xmlResult.summary())
        assertTrue(xmlResult.passed(FidelityLevel.L2_PAINT), xmlResult.summary())
        assertTrue(xmlResult.passed(FidelityLevel.L5_SEMANTICS), xmlResult.summary())
        assertEquals(1.0, xmlResult.pixelDiff!!.ssim, 1e-9)

        val composeResult = runner.run(
            RenderRequest(SourceKind.COMPOSE, composeSource, "compose-self"),
            ComposeSubjectRenderer(),
            ComposeSubjectRenderer(),
        )
        assertTrue(composeResult.passed(FidelityLevel.L1_LAYOUT), composeResult.summary())
        assertTrue(composeResult.passed(FidelityLevel.L2_PAINT), composeResult.summary())
    }

    @Test
    fun `differential detects layout change`() {
        val runner = DifferentialRunner()
        val oracle = object : OracleRenderer {
            override val rendererId: String = "shifted-oracle"
            override val supportedLevels: Set<FidelityLevel> = setOf(FidelityLevel.L1_LAYOUT)
            override fun render(request: RenderRequest): RenderedFrame {
                val frame = XmlSubjectRenderer().render(request)
                fun shift(node: NodeBounds): NodeBounds = node.copy(
                    rect = IntRect(
                        node.rect.left + 10,
                        node.rect.top,
                        node.rect.right + 10,
                        node.rect.bottom,
                    ),
                    children = node.children.map(::shift),
                )
                return frame.copy(bounds = frame.bounds?.let(::shift))
            }
        }
        val result = runner.run(
            RenderRequest(SourceKind.XML, xmlSource, "xml-shifted"),
            XmlSubjectRenderer(),
            oracle,
        )
        assertFalse(result.passed(FidelityLevel.L1_LAYOUT))
        assertEquals(10, result.boundsDiff!!.maxEdgeDelta)
        assertTrue(result.boundsDiff.mismatches.isNotEmpty())
    }

    @Test
    fun `pixel compare identical and different buffers`() {
        val white = ArgbBuffer.solid(64, 64, 0xFFFFFFFF.toInt())
        val same = PixelCompare.compare(white, white.copy())
        assertEquals(1.0, same.ssim, 1e-9)
        assertEquals(0.0, same.differingRatio, 1e-9)
        assertEquals(null, same.diffBounds)

        val black = ArgbBuffer.solid(64, 64, 0xFF000000.toInt())
        val different = PixelCompare.compare(white, black)
        assertTrue(different.ssim < 0.1, "ssim=${different.ssim}")
        assertEquals(1.0, different.differingRatio, 1e-9)
        assertEquals(255, different.maxChannelDelta)
        assertEquals(IntRect(0, 0, 64, 64), different.diffBounds)
    }

    @Test
    fun `pixel compare small change stays near one ssim`() {
        val base = ArgbBuffer.solid(128, 128, 0xFFFFFFFF.toInt())
        val changed = base.copy()
        changed.fillRect(IntRect(10, 10, 20, 20), 0xFF000000.toInt())
        val diff = PixelCompare.compare(base, changed)
        assertTrue(diff.ssim > 0.9, "ssim=${diff.ssim}")
        assertTrue(diff.differingRatio < 0.01, "ratio=${diff.differingRatio}")
        assertEquals(IntRect(10, 10, 20, 20), diff.diffBounds)
    }

    @Test
    fun `bounds compare tolerance is one pixel by default`() {
        val expected = NodeBounds("0", "Root", null, IntRect(0, 0, 100, 100))
        val within = NodeBounds("0", "Root", null, IntRect(1, 0, 101, 100))
        val beyond = NodeBounds("0", "Root", null, IntRect(2, 0, 102, 100))
        assertTrue(BoundsCompare.compare(expected, within).passes)
        assertFalse(BoundsCompare.compare(expected, beyond).passes)
    }

    @Test
    fun `semantics compare catches label change`() {
        val expected = SemanticNode("button", label = "OK", actions = setOf("click"))
        val actual = SemanticNode("button", label = "Cancel", actions = setOf("click"))
        val diff = SemanticsCompare.compare(expected, actual)
        assertFalse(diff.passes)
        assertTrue(diff.mismatches[0].reason.contains("Cancel"))
    }

    @Test
    fun `evidence minted from verdicts carries oracle id`() {
        val result = DifferentialRunner().run(
            RenderRequest(SourceKind.XML, xmlSource, "xml-evidence"),
            XmlSubjectRenderer(),
            XmlSubjectRenderer(),
        )
        val evidence = result.toEvidence(listOf("xml-tag:LinearLayout"), runId = "ci-1")
        assertTrue(evidence.isNotEmpty())
        assertTrue(evidence.all { it.oracleId == XmlSubjectRenderer.ID })
        assertTrue(evidence.all { it.testId == "corpus:xml-evidence" })
        assertTrue(evidence.any { it.level == FidelityLevel.L1_LAYOUT && it.passed })
    }

    @Test
    fun `paparazzi and roborazzi adapters are honestly unavailable`() {
        val request = RenderRequest(SourceKind.XML, xmlSource, "adapter")
        val paparazzi = PaparazziOracleAdapter()
        assertFalse(paparazzi.isAvailable)
        assertThrows(OracleUnavailableException::class.java) { paparazzi.render(request) }
        val roborazzi = RoborazziOracleAdapter()
        assertFalse(roborazzi.isAvailable)
        assertThrows(OracleUnavailableException::class.java) { roborazzi.render(request) }
    }

    @Test
    fun `broken xml is an L0 failure not a throw`() {
        val frame = XmlSubjectRenderer().render(
            RenderRequest(SourceKind.XML, "<LinearLayout><TextView></LinearLayout>", "broken"),
        )
        assertFalse(frame.succeeded)
        assertTrue(frame.diagnostics.isNotEmpty())
    }

    @Test
    fun `argb compositing blends alpha`() {
        val halfRed = ArgbBuffer.argb(128, 255, 0, 0)
        val white = ArgbBuffer.argb(255, 255, 255, 255)
        val blended = ArgbBuffer.compositeOver(halfRed, white)
        assertEquals(255, ArgbBuffer.redOf(blended))
        assertTrue(ArgbBuffer.greenOf(blended) in 120..135)
    }
}

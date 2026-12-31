package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.dsl.column
import dev.rotalexdev.anything.preview.unified.dsl.text
import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PreviewMeta
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.spi.CoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import dev.rotalexdev.anything.preview.unified.spi.PreviewFrontend
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.unified.spi.PreviewSession
import dev.rotalexdev.anything.preview.unified.spi.SimpleCoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.evaluateOnce
import dev.rotalexdev.anything.preview.unified.spi.frontends
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * Stateful fake frontend shared by the SPI and DSL tests: evaluates to a
 * column showing the source and a counter; the `inc` action bumps the
 * counter, proving session state survives dispatch.
 */
internal class FakeFrontend(
    override val id: FrontendId = FrontendId("fake"),
    override val fileExtensions: Set<String> = setOf("fake"),
) : PreviewFrontend {
    override val displayName: String = "Fake"
    var sessionsCreated: Int = 0
        private set
    var sessionsClosed: Int = 0
        private set

    override fun createSession(): PreviewSession {
        sessionsCreated++
        return object : PreviewSession {
            override val frontendId: FrontendId = id
            private var counter: Int = 0
            private var lastRequest: PreviewRequest? = null
            private var closed: Boolean = false

            override fun evaluate(request: PreviewRequest): PreviewResult {
                check(!closed) { "session is closed" }
                lastRequest = request
                return result(request)
            }

            override fun dispatch(actionId: String): PreviewResult {
                check(!closed) { "session is closed" }
                val request = lastRequest ?: return failure("spi.no-evaluation", "dispatch before evaluate")
                if (actionId != "inc") return failure("spi.unknown-action", "unknown action '$actionId'")
                counter++
                return result(request)
            }

            override fun close() {
                if (!closed) {
                    closed = true
                    sessionsClosed++
                }
            }

            private fun result(request: PreviewRequest): PreviewResult {
                val root = column {
                    child(text(request.source))
                    child(text("count=$counter"))
                    child(NodeKinds.Button) { action("inc", label = "Increment") }
                }
                return PreviewResult.Success(
                    root = root,
                    meta = PreviewMeta(id.value, steps = 3, actionIds = root.actionIds()),
                )
            }

            private fun failure(code: String, message: String): PreviewResult =
                PreviewResult.Failure(listOf(Diagnostic.error(code, message, frontendId = id.value)))
        }
    }

    override fun coverage(): CoverageDescriptor =
        SimpleCoverageDescriptor(id, CoverageLevel.L1, notes = "fake frontend for tests")
}

/** SPI contract: ids, registry routing, session lifecycle. */
class IrSpiDslSpiTest {
    @Test
    fun `frontend ids are validated and well-known ids exist`() {
        assertEquals("xml", FrontendId.Xml.value)
        assertEquals("compose", FrontendId.Compose.value)
        assertEquals("acme-html", FrontendId("acme-html").value)
        assertThrows<IllegalArgumentException> { FrontendId("XML") }
        assertThrows<IllegalArgumentException> { FrontendId("") }
        assertTrue(FrontendId.isValid("xml"))
    }

    @Test
    fun `request defaults and validation`() {
        val request = PreviewRequest(source = "<LinearLayout/>")
        assertEquals(360.0, request.viewport.widthDp)
        assertEquals(PreviewRequest.DEFAULT_MAX_STEPS, request.maxSteps)
        assertNull(request.themeName)
        assertTrue(request.inputs.isEmpty())
        assertThrows<IllegalArgumentException> { PreviewRequest(source = "x", maxSteps = 0) }
        assertThrows<IllegalArgumentException> { PreviewRequest(source = "x", themeName = " ") }
    }

    @Test
    fun `registry routes by id extension and file name`() {
        val xml = FakeFrontend(FrontendId.Xml, setOf("xml"))
        val compose = FakeFrontend(FrontendId.Compose, setOf("kt", "kts"))
        val registry = frontends {
            register(xml)
            register(compose)
        }
        assertEquals(2, registry.size)
        assertEquals(listOf(FrontendId.Xml, FrontendId.Compose), registry.ids)
        assertEquals(xml, registry[FrontendId.Xml])
        assertEquals(compose, registry.require(FrontendId.Compose))
        assertNull(registry[FrontendId("missing")])
        assertThrows<NoSuchElementException> { registry.require(FrontendId("missing")) }
        assertEquals(xml, registry.byExtension("xml"))
        assertEquals(xml, registry.byExtension(".XML"))
        assertEquals(compose, registry.byFileName("MainActivity.kt"))
        assertNull(registry.byFileName("README"))
        assertNull(registry.byFileName(".gitignore"))
        assertNull(registry.byExtension("rs"))
        assertTrue(FrontendId.Xml in registry)
    }

    @Test
    fun `registry rejects duplicate ids and keeps extension priority`() {
        val first = FakeFrontend(FrontendId("one"), setOf("xml"))
        val second = FakeFrontend(FrontendId("two"), setOf("xml"))
        val registry = FrontendRegistry.of(first, second)
        assertEquals(first, registry.byExtension("xml"))
        assertEquals(listOf(first, second), registry.allByExtension("xml"))
        assertThrows<IllegalArgumentException> {
            FrontendRegistry.of(first, FakeFrontend(FrontendId("one")))
        }
        assertTrue(FrontendRegistry.EMPTY.isEmpty)
    }

    @Test
    fun `registry evaluate fails gracefully for unknown frontend`() {
        val registry = FrontendRegistry.of(FakeFrontend())
        val ok = registry.evaluate(FrontendId("fake"), PreviewRequest(source = "hello"))
        assertTrue(ok.isSuccess)
        val missing = registry.evaluate(FrontendId("nope"), PreviewRequest(source = "hello"))
        val failure = missing as PreviewResult.Failure
        assertEquals("spi.unknown-frontend", failure.diagnostics.single().code)
        assertEquals("nope", failure.diagnostics.single().frontendId)
    }

    @Test
    fun `session state survives dispatch and unknown actions fail`() {
        val frontend = FakeFrontend()
        frontend.createSession().use { session ->
            val first = session.evaluate(PreviewRequest(source = "hi")) as PreviewResult.Success
            assertEquals(listOf("inc"), first.meta.actionIds)
            assertEquals("count=0", first.root.findAll(NodeKinds.Text)[1].props.string("text"))

            val second = session.dispatch("inc") as PreviewResult.Success
            assertEquals("count=1", second.root.findAll(NodeKinds.Text)[1].props.string("text"))

            val unknown = session.dispatch("explode") as PreviewResult.Failure
            assertEquals("spi.unknown-action", unknown.diagnostics.single().code)
        }
        assertEquals(1, frontend.sessionsCreated)
        assertEquals(1, frontend.sessionsClosed)
    }

    @Test
    fun `evaluateOnce creates and closes exactly one session`() {
        val frontend = FakeFrontend()
        val result = frontend.evaluateOnce(
            PreviewRequest(source = "hi", inputs = mapOf("name" to PropValue.Str("Ada"))),
        )
        assertTrue(result.isSuccess)
        assertEquals(1, frontend.sessionsCreated)
        assertEquals(1, frontend.sessionsClosed)
        assertEquals(CoverageLevel.L1, frontend.coverage().level)
        assertEquals(frontend.id, frontend.coverage().frontendId)
    }
}

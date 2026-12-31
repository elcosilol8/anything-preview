package dev.rotalexdev.anything.preview.unified.dsl

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import dev.rotalexdev.anything.preview.unified.spi.PreviewFrontend
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.unified.spi.PreviewSession
import dev.rotalexdev.anything.preview.unified.spi.evaluateOnce

/**
 * Builder for a [PreviewRequest]. Only [source] is required; everything
 * else defaults exactly as [PreviewRequest] does.
 */
@PreviewDsl
public class PreviewRequestBuilder {
    private var source: String? = null
    private var sourceName: String? = null
    private var viewport: Viewport = Viewport.DEFAULT
    private var themeName: String? = null
    private val inputs: LinkedHashMap<String, PropValue> = LinkedHashMap()
    private var maxSteps: Long = PreviewRequest.DEFAULT_MAX_STEPS

    public fun source(source: String): PreviewRequestBuilder = apply { this.source = source }

    public fun sourceName(name: String): PreviewRequestBuilder = apply { sourceName = name }

    public fun viewport(viewport: Viewport): PreviewRequestBuilder = apply { this.viewport = viewport }

    public fun viewport(
        widthDp: Double,
        heightDp: Double,
        density: Float = 1f,
        fontScale: Float = 1f,
    ): PreviewRequestBuilder = viewport(Viewport(widthDp, heightDp, density, fontScale))

    public fun theme(name: String): PreviewRequestBuilder = apply { themeName = name }

    public fun input(name: String, value: PropValue): PreviewRequestBuilder = apply {
        require(name.isNotBlank()) { "input name must not be blank" }
        inputs[name] = value
    }

    public fun input(name: String, value: String): PreviewRequestBuilder = input(name, PropValue.Str(value))

    public fun input(name: String, value: Int): PreviewRequestBuilder = input(name, PropValue.Num(value.toDouble()))

    public fun input(name: String, value: Double): PreviewRequestBuilder = input(name, PropValue.Num(value))

    public fun input(name: String, value: Boolean): PreviewRequestBuilder = input(name, PropValue.Bool(value))

    public fun inputs(values: Map<String, PropValue>): PreviewRequestBuilder = apply {
        for ((name, value) in values) input(name, value)
    }

    public fun maxSteps(maxSteps: Long): PreviewRequestBuilder = apply { this.maxSteps = maxSteps }

    public fun build(): PreviewRequest = PreviewRequest(
        source = checkNotNull(source) { "preview request requires source(...)" },
        viewport = viewport,
        themeName = themeName,
        inputs = LinkedHashMap(inputs),
        maxSteps = maxSteps,
        sourceName = sourceName,
    )
}

/** Builds a [PreviewRequest] without evaluating it. */
public fun previewRequest(block: PreviewRequestBuilder.() -> Unit): PreviewRequest =
    PreviewRequestBuilder().apply(block).build()

/**
 * The unified one-shot preview entry point, replacing the per-frontend
 * `preview {}` functions:
 *
 * ```
 * val result = preview(xmlFrontend) {
 *     source(layoutXml)
 *     viewport(360.0, 640.0, density = 2f)
 *     theme("Material3.Light")
 *     input("userName", "Ada")
 * }
 * ```
 *
 * Opens a session, evaluates once and closes it. When the host needs to
 * dispatch actions afterwards, use [session] instead.
 */
public fun preview(frontend: PreviewFrontend, block: PreviewRequestBuilder.() -> Unit): PreviewResult =
    frontend.evaluateOnce(previewRequest(block))

/**
 * One-shot preview routed through a [FrontendRegistry] by [frontendId].
 * An unregistered id yields a [PreviewResult.Failure], not an exception.
 */
public fun preview(
    registry: FrontendRegistry,
    frontendId: FrontendId,
    block: PreviewRequestBuilder.() -> Unit,
): PreviewResult = registry.evaluate(frontendId, previewRequest(block))

/**
 * Runs [block] with a fresh session from this frontend and closes the
 * session afterwards, even on exception: the interactive counterpart of
 * [preview] for evaluate → dispatch → re-evaluate flows.
 */
public fun <T> PreviewFrontend.session(block: (PreviewSession) -> T): T = createSession().use(block)

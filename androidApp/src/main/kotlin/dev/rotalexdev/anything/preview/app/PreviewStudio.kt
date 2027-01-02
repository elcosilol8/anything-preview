package dev.rotalexdev.anything.preview.app

import dev.rotalexdev.anything.preview.compose.ComposePreviewSession
import dev.rotalexdev.anything.preview.compose.PreviewResult as ComposeResult
import dev.rotalexdev.anything.preview.compose.UiNode as ComposeNode
import dev.rotalexdev.anything.preview.frontend.html.HtmlFrontend
import dev.rotalexdev.anything.preview.frontend.qml.QmlFrontend
import dev.rotalexdev.anything.preview.frontend.xaml.XamlFrontend
import dev.rotalexdev.anything.preview.unified.frontends.defaultFrontends
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult as IrResult
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode as IrNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.dump
import dev.rotalexdev.anything.preview.unified.render.ClipShape
import dev.rotalexdev.anything.preview.unified.render.DisplayList
import dev.rotalexdev.anything.preview.unified.render.PaintCommand
import dev.rotalexdev.anything.preview.unified.render.RenderTheme
import dev.rotalexdev.anything.preview.unified.render.Renderer
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.xml.PreviewResult as XmlResult
import dev.rotalexdev.anything.preview.xml.UiNode as XmlNode
import dev.rotalexdev.anything.preview.xml.countNodes
import dev.rotalexdev.anything.preview.xml.preview

/** Outcome of one Compose evaluation, ready to render. */
public sealed interface ComposeOutcome {
    public val dump: String
    public val diagnostics: List<String>
    public val stepsUsed: Long

    public data class Success(
        public val root: ComposeNode,
        public val nodeCount: Int,
        public val actionIds: List<String>,
        override val dump: String,
        override val diagnostics: List<String>,
        override val stepsUsed: Long,
    ) : ComposeOutcome

    public data class Failure(
        public val message: String,
        override val dump: String,
        override val diagnostics: List<String>,
        override val stepsUsed: Long,
    ) : ComposeOutcome
}

/** Outcome of one XML layout interpretation, ready to render. */
public sealed interface XmlOutcome {
    public val dump: String
    public val diagnostics: List<String>

    public data class Success(
        public val root: XmlNode,
        public val nodeCount: Int,
        override val dump: String,
        override val diagnostics: List<String>,
    ) : XmlOutcome

    public data class Failure(override val dump: String, override val diagnostics: List<String>) : XmlOutcome
}

/**
 * Outcome of one unified-IR evaluation, ready to paint as a
 * [DisplayList]. [dump] is the IR tree dump (`PreviewResult.dump()`)
 * plus the flattened display-list commands, which is what the Logs /
 * Dump tab shows in IR mode. The IR preview is a static snapshot:
 * evaluation is one-shot through the registry, so Compose `remember`
 * state and click dispatch stay with the legacy renderer.
 */
public sealed interface IrOutcome {
    public val frontendId: String
    public val dump: String
    public val diagnostics: List<String>
    public val stepsUsed: Long

    public data class Success(
        override val frontendId: String,
        public val displayList: DisplayList,
        /** The evaluated IR tree, kept so a resize drag can re-render it. */
        public val root: IrNode,
        /** Hit/selection/cursor/resize regions over [displayList]; see RenderInteraction. */
        public val interaction: List<InteractionRegion>,
        public val nodeCount: Int,
        public val actionIds: List<String>,
        override val dump: String,
        override val diagnostics: List<String>,
        override val stepsUsed: Long,
    ) : IrOutcome {
        public val commandCount: Int get() = displayList.commandCount
    }

    public data class Failure(
        override val frontendId: String,
        override val dump: String,
        override val diagnostics: List<String>,
        override val stepsUsed: Long = 0L,
    ) : IrOutcome
}

/**
 * Stateful facade over the core preview APIs. The Compose session is kept
 * alive so click dispatch preserves `remember` state, exactly like a real
 * preview surface; XML previews are one-shot through the `preview { }` DSL.
 *
 * The IR mode goes through one [FrontendRegistry]: the built-in
 * frontends from [defaultFrontends] (Compose + XML adapters) plus the
 * XAML, HTML and QML frontends (`...frontend.xaml`/`html`/`qml`, ids
 * `xaml`/`html`/`qml`, modules `:modules:frontend-xaml`/`-html`/`-qml`).
 * Adding a frontend to the studio is one registration line here plus
 * its [StudioFrontend]
 * entry; the Canvas painter only ever sees the unified [DisplayList].
 * Not thread-safe: drive it from the UI thread.
 */
public class PreviewStudio {
    private var session = ComposePreviewSession()

    private val registry: FrontendRegistry =
        FrontendRegistry(defaultFrontends().all + XamlFrontend() + HtmlFrontend() + QmlFrontend())

    /** Registry ids the IR mode can evaluate, in registration order. */
    public val irFrontendIds: List<String> get() = registry.ids.map { it.value }

    public fun evaluateCompose(source: String): ComposeOutcome = session.evaluate(source).toOutcome()

    /** Dispatches a click action id from the last successful tree. */
    public fun dispatchClick(actionId: String): ComposeOutcome = session.dispatchClick(actionId).toOutcome()

    /** Drops `remember` state and re-evaluates [source] from scratch. */
    public fun resetCompose(source: String): ComposeOutcome {
        session = ComposePreviewSession()
        return evaluateCompose(source)
    }

    public fun evaluateXml(source: String): XmlOutcome {
        val result = preview {
            viewport(360, 640)
            xml(source)
        }
        return when (result) {
            is XmlResult.Success -> XmlOutcome.Success(
                root = result.value.root,
                nodeCount = result.value.root.countNodes(),
                dump = result.value.dump(),
                diagnostics = result.diagnostics.map { it.toString() },
            )

            is XmlResult.Failure -> XmlOutcome.Failure(
                dump = result.diagnostics.joinToString("\n") { it.toString() },
                diagnostics = result.diagnostics.map { it.toString() },
            )
        }
    }

    /**
     * Evaluates [source] for [frontend] through the unified registry
     * and renders the IR tree to a [DisplayList] at the studio
     * viewport (360x640dp, the same the legacy XML preview uses).
     * [darkTheme] picks the render theme so default paint colours
     * follow the app theme. Frontends report source failures as
     * diagnostics; a renderer/host exception is also folded into
     * [IrOutcome.Failure] so the IR mode can never break the legacy
     * preview beside it.
     */
    public fun evaluateIr(frontend: StudioFrontend, source: String, darkTheme: Boolean = false): IrOutcome {
        val frontendId = frontend.frontendId ?: return IrOutcome.Failure(
            frontendId = frontend.title.lowercase(),
            dump = "failure\nerror studio.no-ir-frontend: ${frontend.title} has no IR frontend yet",
            diagnostics = listOf("error studio.no-ir-frontend: ${frontend.title} has no IR frontend yet"),
        )
        return runCatching {
            val result = registry.evaluate(
                FrontendId(frontendId),
                PreviewRequest(
                    source = source,
                    viewport = IR_VIEWPORT,
                    // Only the XML adapter documents light/dark theme
                    // names; other frontends keep their own default
                    // instead of collecting unknown-theme warnings.
                    themeName = if (frontend == StudioFrontend.Xml) {
                        if (darkTheme) "dark" else "light"
                    } else {
                        null
                    },
                    sourceName = frontend.fileName,
                ),
            )
            result.toIrOutcome(frontendId, darkTheme)
        }.getOrElse { error ->
            val message = "error studio.ir-evaluation: ${error.message ?: error::class.simpleName}"
            IrOutcome.Failure(frontendId = frontendId, dump = "failure\n$message", diagnostics = listOf(message))
        }
    }

    /**
     * Re-renders [outcome] with the node at [path] (child indexes from
     * the root, as [InteractionRegion.path] carries) sized to
     * [widthDp]×[heightDp] on the axes the region's `resize` keyword
     * allows. This is the CSS resize drag landing in layout: the
     * node's style width/height become fixed, everything else —
     * source, diagnostics, action ids — is the evaluated outcome's.
     * A stale path returns [outcome] unchanged.
     */
    public fun resizeIrNode(
        outcome: IrOutcome.Success,
        region: InteractionRegion,
        widthDp: Double,
        heightDp: Double,
        darkTheme: Boolean = false,
    ): IrOutcome.Success {
        val resized = outcome.root.withResizedNode(region, widthDp, heightDp) ?: return outcome
        val theme = if (darkTheme) RenderTheme.DARK else RenderTheme.LIGHT
        val rendered = Renderer(theme = theme).render(resized, IR_VIEWPORT)
        return outcome.copy(
            displayList = rendered.displayList,
            root = resized,
            interaction = interactionRegions(rendered.placedRoot),
            dump = resized.dump() + "\n" + rendered.displayList.dumpCommands(),
        )
    }

    /**
     * Re-renders [outcome]'s tree with CSS animations sampled at
     * [timeMs] on the renderer's deterministic clock; the animation
     * frame loop in RenderAnimationClock.kt drives this. Source,
     * diagnostics and dump stay the evaluated outcome's — only the
     * display list and interaction regions move with time.
     */
    public fun renderIrAt(outcome: IrOutcome.Success, timeMs: Double, darkTheme: Boolean = false): IrOutcome.Success {
        val theme = if (darkTheme) RenderTheme.DARK else RenderTheme.LIGHT
        val rendered = Renderer(theme = theme).render(outcome.root, IR_VIEWPORT, timeMs)
        return outcome.copy(
            displayList = rendered.displayList,
            interaction = interactionRegions(rendered.placedRoot),
        )
    }

    private fun IrResult.toIrOutcome(frontendId: String, darkTheme: Boolean): IrOutcome = when (this) {
        is IrResult.Success -> {
            val theme = if (darkTheme) RenderTheme.DARK else RenderTheme.LIGHT
            val rendered = Renderer(theme = theme).render(root, IR_VIEWPORT)
            IrOutcome.Success(
                frontendId = meta.frontendId,
                displayList = rendered.displayList,
                root = root,
                interaction = interactionRegions(rendered.placedRoot),
                nodeCount = root.nodeCount,
                actionIds = meta.actionIds,
                dump = dump() + "\n" + rendered.displayList.dumpCommands(),
                diagnostics = diagnostics.map { it.toString() },
                stepsUsed = meta.steps,
            )
        }

        is IrResult.Failure -> IrOutcome.Failure(
            frontendId = frontendId,
            dump = dump(),
            diagnostics = diagnostics.map { it.toString() },
        )
    }

    private fun ComposeResult.toOutcome(): ComposeOutcome = when (this) {
        is ComposeResult.Success -> ComposeOutcome.Success(
            root = root,
            nodeCount = root.count(),
            actionIds = actionIds,
            dump = dump(),
            diagnostics = diagnostics,
            stepsUsed = stepsUsed,
        )

        is ComposeResult.Failure -> ComposeOutcome.Failure(
            message = error.message,
            dump = dump(),
            diagnostics = diagnostics,
            stepsUsed = stepsUsed,
        )
    }

    private companion object {
        /** Studio IR viewport: 360x640dp, matching the legacy XML preview. */
        val IR_VIEWPORT: Viewport = Viewport(widthDp = 360.0, heightDp = 640.0, density = 2f)
    }
}

/**
 * Copy of this tree with the node at [InteractionRegion.path] given
 * fixed style sizes on the region's resize axes (floored at zero, as
 * CSS floors a resized box); null when the path no longer resolves.
 */
private fun IrNode.withResizedNode(region: InteractionRegion, widthDp: Double, heightDp: Double): IrNode? {
    if (region.path.isEmpty()) {
        return copy(
            style = style.copy(
                width = if (region.resizeHorizontal) SizeSpec.Fixed(widthDp.coerceAtLeast(0.0)) else style.width,
                height = if (region.resizeVertical) SizeSpec.Fixed(heightDp.coerceAtLeast(0.0)) else style.height,
            ),
        )
    }
    val index = region.path.first()
    val child = children.getOrNull(index) ?: return null
    val resizedChild = child.withResizedNode(
        region.copy(path = region.path.drop(1)),
        widthDp,
        heightDp,
    ) ?: return null
    return copy(children = children.toMutableList().apply { set(index, resizedChild) })
}

/** Flattened command list for the Dump tab, capped so huge trees stay readable. */
private fun DisplayList.dumpCommands(): String {
    val lines = mutableListOf(
        "displayList viewport=${viewport.width}x${viewport.height} commands=$commandCount",
    )
    fun visit(command: PaintCommand, depth: Int) {
        if (lines.size > MAX_DUMP_COMMAND_LINES) return
        lines += "  ".repeat(depth + 1) + command.describe()
        when (command) {
            is PaintCommand.Clip -> command.commands.forEach { visit(it, depth + 1) }
            is PaintCommand.Transform -> command.commands.forEach { visit(it, depth + 1) }
            is PaintCommand.Group -> command.commands.forEach { visit(it, depth + 1) }
            is PaintCommand.Mask -> {
                command.commands.forEach { visit(it, depth + 1) }
                command.mask.forEach { visit(it, depth + 1) }
            }
            else -> Unit
        }
    }
    commands.forEach { visit(it, depth = 0) }
    if (commandCount + 1 > lines.size) {
        lines += "  … ${commandCount + 1 - lines.size} comandos más (dump truncado)"
    }
    return lines.joinToString("\n")
}

private const val MAX_DUMP_COMMAND_LINES: Int = 400

private fun PaintCommand.describe(): String {
    val node = nodeId?.let { " #$it" } ?: ""
    return when (this) {
        is PaintCommand.Rect -> "rect ${bounds.describe()} fill=${fill?.toHexString()} " +
            "stroke=${stroke?.color?.toHexString()}$node"
        is PaintCommand.RoundRect -> "roundRect ${bounds.describe()} radius=$cornerRadius " +
            "fill=${fill?.toHexString()} stroke=${stroke?.color?.toHexString()}$node"
        is PaintCommand.Circle ->
            "circle center=(${center.x},${center.y}) radius=$radius " +
                "fill=${fill?.toHexString()} stroke=${stroke?.color?.toHexString()}$node"
        is PaintCommand.Line ->
            "line (${from.x},${from.y})->(${to.x},${to.y}) " +
                "stroke=${stroke.color.toHexString()} width=${stroke.width}$node"
        is PaintCommand.Text -> "text ${bounds.describe()} size=${paint.fontSize} " +
            "color=${paint.color.toHexString()} \"${text.take(60)}\"$node"
        is PaintCommand.Image -> "image ${bounds.describe()} source=$source scale=$contentScale$node"
        is PaintCommand.Gradient ->
            "gradient ${bounds.describe()} kind=${gradient::class.simpleName} " +
                "stops=${gradient.stops.size} blend=$blendMode$node"
        is PaintCommand.Mask -> "mask commands=${commands.size} mask=${mask.size}$node"
        is PaintCommand.Clip -> "clip ${shape.describe()}$node"
        is PaintCommand.Transform ->
            "transform a=${affine.a} b=${affine.b} c=${affine.c} " +
                "d=${affine.d} tx=${affine.tx} ty=${affine.ty}$node"
        is PaintCommand.Group -> "group alpha=$alpha blend=$blendMode isolation=$isolation$node"
    }
}

private fun ClipShape.describe(): String = when (this) {
    is ClipShape.RoundedRect -> "roundedRect ${bounds.describe()} radius=$uniformCornerRadius"
    is ClipShape.Inset -> "inset ${bounds.describe()} radius=$uniformCornerRadius"
    is ClipShape.Rect -> "rect ${bounds.describe()} radius=$uniformCornerRadius"
    is ClipShape.Xywh -> "xywh ${bounds.describe()} radius=$uniformCornerRadius"
    is ClipShape.Circle -> "circle center=(${center.x},${center.y}) radius=$radius"
    is ClipShape.Ellipse -> "ellipse center=(${center.x},${center.y}) radiusX=$radiusX radiusY=$radiusY"
    is ClipShape.Polygon -> "polygon points=${points.size} evenOdd=$evenOdd ${bounds.describe()}"
}

private fun Bounds.describe(): String = "($x,$y ${width}x$height)"

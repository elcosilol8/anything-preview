package dev.rotalexdev.anything.preview.engine.oracle

import dev.rotalexdev.anything.preview.engine.coverage.FidelityLevel
import dev.rotalexdev.anything.preview.unified.ir.GlyphAdvances
import dev.rotalexdev.anything.preview.xml.Background
import dev.rotalexdev.anything.preview.xml.LayoutEngine
import dev.rotalexdev.anything.preview.xml.PlacedNode
import dev.rotalexdev.anything.preview.xml.PreviewResult
import dev.rotalexdev.anything.preview.xml.UiNode
import dev.rotalexdev.anything.preview.xml.Viewport
import dev.rotalexdev.anything.preview.xml.Visibility
import dev.rotalexdev.anything.preview.xml.XmlLayoutInterpreter
import kotlin.math.roundToInt

/**
 * Subject renderer over the repo's XML interpreter + layout engine.
 *
 * Bounds come from the real [LayoutEngine] (dp scaled by request density).
 * Pixels come from a deliberately simple deterministic rasterizer —
 * backgrounds as filled rects, text as proportional bars, images as framed
 * placeholders — whose purpose is regression detection (same input, same
 * pixels; a layout change moves pixels), **not** fidelity against Android
 * paint. That limit is why evidence from this renderer carries oracleId
 * `self-reference-xml`: it can prove L0/L1-self/L2-self determinism, and the
 * day Paparazzi lands, the same frames get compared against LayoutLib
 * instead with no framework change.
 */
public class XmlSubjectRenderer(private val interpreter: XmlLayoutInterpreter = XmlLayoutInterpreter()) :
    OracleRenderer {
    override val rendererId: String = ID

    override val supportedLevels: Set<FidelityLevel> = setOf(
        FidelityLevel.L0_PARSE,
        FidelityLevel.L1_LAYOUT,
        FidelityLevel.L2_PAINT,
        FidelityLevel.L5_SEMANTICS,
    )

    override fun render(request: RenderRequest): RenderedFrame {
        require(request.kind == SourceKind.XML) { "XmlSubjectRenderer renders XML, got ${request.kind}" }
        val interpreted = interpreter.interpret(request.source)
        val root = when (interpreted) {
            is PreviewResult.Success -> interpreted.value
            is PreviewResult.Failure -> return RenderedFrame.failure(
                rendererId,
                interpreted.diagnostics.map { it.toString() },
            )
        }
        val viewport = Viewport(request.widthDp.toFloat(), request.heightDp.toFloat())
        val placed = LayoutEngine().layout(root, viewport)
        val bounds = toBounds(placed, "0", request.density)
        val pixels = ArgbBuffer.solid(
            request.viewportWidthPx,
            request.viewportHeightPx,
            if (request.darkTheme) DARK_BACKGROUND else LIGHT_BACKGROUND,
        )
        rasterize(placed, pixels, request.density)
        return RenderedFrame(
            rendererId = rendererId,
            bounds = bounds,
            pixels = pixels,
            semantics = toSemantics(placed, request.density),
            diagnostics = interpreted.diagnostics.map { it.toString() },
            succeeded = true,
        )
    }

    private fun toBounds(placed: PlacedNode, path: String, density: Double): NodeBounds = NodeBounds(
        path = path,
        kind = placed.node.debugName,
        id = placed.node.id,
        rect = placed.rect.toIntRect(density),
        children = placed.children.mapIndexed { index, child ->
            toBounds(child, "$path/$index", density)
        },
    )

    private fun toSemantics(placed: PlacedNode, density: Double): SemanticNode {
        val node = placed.node
        return SemanticNode(
            role = roleOf(node),
            label = labelOf(node),
            state = stateOf(node),
            actions = actionsOf(node),
            bounds = placed.rect.toIntRect(density),
            children = placed.children
                .filter { it.node.common.visibility != Visibility.GONE }
                .map { toSemantics(it, density) },
        )
    }

    private fun roleOf(node: UiNode): String = when (node.debugName) {
        "TextView" -> "text"
        "Button" -> "button"
        "EditText" -> "textField"
        "CheckBox", "RadioButton", "Switch", "ToggleButton" -> "toggle"
        "ImageView" -> "image"
        "SeekBar", "RatingBar" -> "slider"
        "Spinner" -> "dropdown"
        else -> if (node.children.isEmpty()) "leaf" else "container"
    }

    private fun labelOf(node: UiNode): String? {
        node.common.contentDescription?.let { return it }
        return when (node) {
            is dev.rotalexdev.anything.preview.xml.TextNode -> node.text.ifEmpty { node.hint }
            is dev.rotalexdev.anything.preview.xml.ButtonNode -> node.text.ifEmpty { null }
            is dev.rotalexdev.anything.preview.xml.EditTextNode -> node.text.ifEmpty { node.hint }
            is dev.rotalexdev.anything.preview.xml.CompoundNode -> node.text.ifEmpty { null }
            else -> null
        }
    }

    private fun stateOf(node: UiNode): Map<String, String> {
        val state = mutableMapOf<String, String>()
        if (!node.common.enabled) state["enabled"] = "false"
        if (node is dev.rotalexdev.anything.preview.xml.CompoundNode) state["checked"] = node.checked.toString()
        if (node.common.visibility == Visibility.INVISIBLE) state["visible"] = "false"
        return state
    }

    private fun actionsOf(node: UiNode): Set<String> {
        val actions = mutableSetOf<String>()
        if (node.common.clickable || node.debugName == "Button") actions += "click"
        if (node.debugName == "EditText") actions += "setText"
        if (node.debugName == "ScrollView" || node.debugName == "HorizontalScrollView") {
            actions += "scroll"
        }
        return actions
    }

    private fun rasterize(placed: PlacedNode, pixels: ArgbBuffer, density: Double) {
        val node = placed.node
        if (node.common.visibility != Visibility.VISIBLE) return
        val rect = placed.rect.toIntRect(density)
        backgroundColor(node)?.let { pixels.fillRect(rect, it) }
        when (node) {
            is dev.rotalexdev.anything.preview.xml.TextNode ->
                drawTextBars(pixels, rect, node.text, node.style.textSizeSp, density)
            is dev.rotalexdev.anything.preview.xml.ButtonNode -> {
                pixels.strokeRect(rect, BUTTON_BORDER, maxOf(1, density.roundToInt()))
                drawTextBars(pixels, rect, node.text, node.style.textSizeSp, density)
            }
            is dev.rotalexdev.anything.preview.xml.EditTextNode -> {
                pixels.strokeRect(rect, FIELD_BORDER, maxOf(1, density.roundToInt()))
                drawTextBars(
                    pixels,
                    rect,
                    node.text.ifEmpty { node.hint ?: "" },
                    node.style.textSizeSp,
                    density,
                )
            }
            is dev.rotalexdev.anything.preview.xml.ImageNode -> {
                pixels.fillRect(rect, IMAGE_PLACEHOLDER)
                pixels.strokeRect(rect, IMAGE_BORDER, maxOf(1, density.roundToInt()))
            }
            is dev.rotalexdev.anything.preview.xml.CompoundNode -> {
                val box = IntRect(rect.left, rect.top, rect.left + rect.height, rect.bottom)
                pixels.strokeRect(box, FIELD_BORDER, maxOf(1, density.roundToInt()))
                if (node.checked) pixels.fillRect(box.insetBy(density), CHECK_FILL)
                drawTextBars(pixels, rect, node.text, node.style.textSizeSp, density)
            }
            else -> Unit
        }
        for (child in placed.children) rasterize(child, pixels, density)
    }

    /**
     * Text as deterministic bars: one bar per line, width proportional to
     * character count. Moves when layout moves, identical when it does not —
     * exactly what a regression rasterizer needs, nothing more.
     */
    private fun drawTextBars(pixels: ArgbBuffer, rect: IntRect, text: String, textSizeSp: Float, density: Double) {
        if (text.isEmpty() || rect.isEmpty) return
        val lineHeight = maxOf(2, (textSizeSp * density * LINE_HEIGHT_FACTOR).roundToInt())
        val barHeight = maxOf(1, lineHeight / 2)
        text.split('\n').forEachIndexed { index, line ->
            val top = rect.top + index * lineHeight + barHeight / 2
            if (top + barHeight > rect.bottom) return@forEachIndexed
            val natural = GlyphAdvances.textWidthEm(line) * textSizeSp * density
            val width = minOf(rect.width, natural.roundToInt())
            if (width > 0) {
                pixels.fillRect(IntRect(rect.left, top, rect.left + width, top + barHeight), TEXT_BAR)
            }
        }
    }

    private fun backgroundColor(node: UiNode): Int? = when (val background = node.common.background) {
        is Background.Color -> background.color.argb
        is Background.Drawable -> DRAWABLE_PLACEHOLDER
        is Background.Themed -> THEMED_PLACEHOLDER
        null -> null
    }

    public companion object {
        public const val ID: String = "self-reference-xml"
        private const val LIGHT_BACKGROUND: Int = 0xFFFFFFFF.toInt()
        private const val DARK_BACKGROUND: Int = 0xFF121212.toInt()
        private const val TEXT_BAR: Int = 0xFF333333.toInt()
        private const val BUTTON_BORDER: Int = 0xFF6200EE.toInt()
        private const val FIELD_BORDER: Int = 0xFF757575.toInt()
        private const val IMAGE_PLACEHOLDER: Int = 0xFFE0E0E0.toInt()
        private const val IMAGE_BORDER: Int = 0xFF9E9E9E.toInt()
        private const val DRAWABLE_PLACEHOLDER: Int = 0xFFCFD8DC.toInt()
        private const val THEMED_PLACEHOLDER: Int = 0x1F000000
        private const val CHECK_FILL: Int = 0xFF6200EE.toInt()
        private const val LINE_HEIGHT_FACTOR: Double = 1.25
    }
}

internal fun dev.rotalexdev.anything.preview.xml.RectF.toIntRect(density: Double): IntRect = IntRect(
    left = (left * density).roundToInt(),
    top = (top * density).roundToInt(),
    right = (right * density).roundToInt(),
    bottom = (bottom * density).roundToInt(),
)

internal fun IntRect.insetBy(density: Double): IntRect {
    val inset = maxOf(1, (density * 2).roundToInt())
    return IntRect(left + inset, top + inset, right - inset, bottom - inset)
}

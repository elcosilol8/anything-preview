package dev.rotalexdev.anything.preview.unified.ir

import kotlin.math.max
import kotlin.math.min

/**
 * Axis-aligned rectangle in dp, in the coordinate space of the preview
 * viewport (origin top-left). Produced by layout, consumed by rendering
 * and inspectors; the IR itself is layout-agnostic, so bounds live beside
 * nodes rather than inside [UiNode].
 */
public data class Bounds(
    public val x: Double,
    public val y: Double,
    public val width: Double,
    public val height: Double,
) {
    init {
        require(x.isFinite() && y.isFinite()) { "Bounds origin must be finite, was ($x, $y)" }
        require(width.isFinite() && width >= 0.0) { "Bounds width must be finite and >= 0, was $width" }
        require(height.isFinite() && height >= 0.0) { "Bounds height must be finite and >= 0, was $height" }
    }

    public val right: Double get() = x + width
    public val bottom: Double get() = y + height
    public val centerX: Double get() = x + width / 2.0
    public val centerY: Double get() = y + height / 2.0
    public val isEmpty: Boolean get() = width == 0.0 || height == 0.0

    /** True when the point is inside, edges included. */
    public fun contains(pointX: Double, pointY: Double): Boolean = pointX in x..right && pointY in y..bottom

    /** True when the interiors overlap; touching edges do not intersect. */
    public fun intersects(other: Bounds): Boolean =
        x < other.right && other.x < right && y < other.bottom && other.y < bottom

    /** Smallest bounds containing both rectangles. */
    public fun union(other: Bounds): Bounds {
        val newX = min(x, other.x)
        val newY = min(y, other.y)
        return Bounds(newX, newY, max(right, other.right) - newX, max(bottom, other.bottom) - newY)
    }

    /** This rectangle shrunk by [insets] (e.g. padding), clamped at zero size. */
    public fun insetBy(insets: Insets): Bounds = Bounds(
        x = x + insets.left,
        y = y + insets.top,
        width = max(0.0, width - insets.horizontal),
        height = max(0.0, height - insets.vertical),
    )

    public companion object {
        public val EMPTY: Bounds = Bounds(0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * The surface a preview is evaluated for: size in dp plus the density and
 * font scale needed to resolve [DimUnit.PX] and [DimUnit.SP] values.
 */
public data class Viewport(
    public val widthDp: Double,
    public val heightDp: Double,
    public val density: Float = 1f,
    public val fontScale: Float = 1f,
) {
    init {
        require(widthDp.isFinite() && widthDp > 0.0) { "Viewport widthDp must be finite and > 0, was $widthDp" }
        require(heightDp.isFinite() && heightDp > 0.0) { "Viewport heightDp must be finite and > 0, was $heightDp" }
        require(density.isFinite() && density > 0f) { "Viewport density must be finite and > 0, was $density" }
        require(fontScale.isFinite() && fontScale > 0f) {
            "Viewport fontScale must be finite and > 0, was $fontScale"
        }
    }

    public val bounds: Bounds get() = Bounds(0.0, 0.0, widthDp, heightDp)

    public companion object {
        /** A typical phone viewport: 360×640 dp at density 2. */
        public val DEFAULT: Viewport = Viewport(widthDp = 360.0, heightDp = 640.0, density = 2f)
    }
}

/**
 * Where a node or diagnostic came from in the source. Lines and columns are
 * 1-based (editor convention); offsets are 0-based UTF-16 code-unit indices
 * matching Kotlin [String] indexing. [file] is a display name (path or
 * logical source name), never opened by the IR.
 *
 * End positions are exclusive. A span with `start == end` is a caret.
 */
public data class SourceSpan(
    public val startLine: Int,
    public val startColumn: Int,
    public val endLine: Int,
    public val endColumn: Int,
    public val file: String? = null,
    public val startOffset: Int? = null,
    public val endOffset: Int? = null,
) {
    init {
        require(startLine >= 1) { "SourceSpan startLine is 1-based, was $startLine" }
        require(startColumn >= 1) { "SourceSpan startColumn is 1-based, was $startColumn" }
        require(endLine >= startLine) { "SourceSpan endLine ($endLine) must be >= startLine ($startLine)" }
        require(endLine != startLine || endColumn >= startColumn) {
            "SourceSpan end ($endLine:$endColumn) must not precede start ($startLine:$startColumn)"
        }
        require(startOffset == null || startOffset >= 0) { "SourceSpan startOffset must be >= 0, was $startOffset" }
        require(endOffset == null || startOffset == null || endOffset >= startOffset) {
            "SourceSpan endOffset ($endOffset) must be >= startOffset ($startOffset)"
        }
    }

    public val isCaret: Boolean get() = startLine == endLine && startColumn == endColumn

    /** `file:line:column`, or `line:column` when no file is known. */
    override fun toString(): String = if (file != null) "$file:$startLine:$startColumn" else "$startLine:$startColumn"

    public companion object {
        /** A caret span at one position. */
        public fun point(line: Int, column: Int, file: String? = null, offset: Int? = null): SourceSpan =
            SourceSpan(line, column, line, column, file, offset, offset)
    }
}

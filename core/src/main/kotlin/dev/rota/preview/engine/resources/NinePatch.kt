package dev.rota.preview.engine.resources

/**
 * 9-patch metadata: stretch regions and content padding decoded from the
 * 1px border of a `.9.png`, plus the draw-region computation a renderer
 * needs to tile/scale a bitmap into arbitrary bounds.
 *
 * The border convention: black pixels on the top/left edges mark stretchy
 * spans, black pixels on the right/bottom edges mark the content box.
 * Decoding takes raw ARGB pixels so no image library is required; the
 * caller supplies pixels from whatever decoder the surface has.
 */
public data class StretchRegion(public val start: Int, public val end: Int) {
    public val length: Int get() = end - start
}

public data class NinePatch(
    /** Bitmap size without the 1px border. */
    public val width: Int,
    public val height: Int,
    public val stretchX: List<StretchRegion>,
    public val stretchY: List<StretchRegion>,
    /** Content padding inside the bitmap, in pixels. */
    public val padding: Insets,
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize =
        DrawableSize(width.toFloat(), height.toFloat())

    override fun padding(): Insets = padding

    /**
     * Splits [targetWidth]x[targetHeight] into draw cells: fixed spans keep
     * their size, stretchy spans share the extra space proportionally to
     * their source length (Android's NinePatch distribution).
     */
    public fun drawCells(targetWidth: Int, targetHeight: Int): List<NinePatchCell> {
        val columns = distribute(width, stretchX, targetWidth)
        val rows = distribute(height, stretchY, targetHeight)
        val cells = mutableListOf<NinePatchCell>()
        for (row in rows) {
            for (column in columns) {
                cells += NinePatchCell(
                    source = IntRect(column.sourceStart, row.sourceStart, column.sourceEnd, row.sourceEnd),
                    dest = IntRect(column.destStart, row.destStart, column.destEnd, row.destEnd),
                    stretchy = column.stretchy || row.stretchy,
                )
            }
        }
        return cells
    }

    private data class Span(
        val sourceStart: Int,
        val sourceEnd: Int,
        val destStart: Int,
        val destEnd: Int,
        val stretchy: Boolean,
    )

    private fun distribute(
        sourceSize: Int,
        stretch: List<StretchRegion>,
        targetSize: Int,
    ): List<Span> {
        val fixedTotal = sourceSize - stretch.sumOf { it.length }
        val stretchSource = stretch.sumOf { it.length }
        val stretchTarget = maxOf(0, targetSize - fixedTotal)
        val spans = mutableListOf<Span>()
        var sourcePos = 0
        var destPos = 0
        var stretchIndex = 0
        var allocatedStretch = 0
        while (sourcePos < sourceSize) {
            val region = stretch.getOrNull(stretchIndex)
            if (region != null && sourcePos == region.start) {
                val isLast = stretchIndex == stretch.size - 1
                val destLength = if (isLast || stretchSource == 0) {
                    stretchTarget - allocatedStretch
                } else {
                    (stretchTarget.toFloat() * region.length / stretchSource).toInt()
                }
                allocatedStretch += destLength
                spans += Span(sourcePos, region.end, destPos, destPos + destLength, stretchy = true)
                destPos += destLength
                sourcePos = region.end
                stretchIndex++
            } else {
                val nextStretch = region?.start ?: sourceSize
                val length = nextStretch - sourcePos
                val destLength = if (targetSize < fixedTotal && fixedTotal > 0) {
                    (length.toFloat() * targetSize / fixedTotal).toInt()
                } else {
                    length
                }
                spans += Span(sourcePos, nextStretch, destPos, destPos + destLength, stretchy = false)
                destPos += destLength
                sourcePos = nextStretch
            }
        }
        if (spans.isEmpty()) {
            spans += Span(0, sourceSize, 0, targetSize, stretchy = true)
        }
        return spans
    }

    public companion object {
        /**
         * Decodes border metadata from ARGB [pixels] of a bordered bitmap
         * ([borderedWidth] x [borderedHeight], row-major). Returns null
         * when the border carries no stretch marks at all.
         */
        public fun decode(pixels: IntArray, borderedWidth: Int, borderedHeight: Int): NinePatch? {
            if (borderedWidth < 3 || borderedHeight < 3) return null
            if (pixels.size < borderedWidth * borderedHeight) return null
            fun pixel(x: Int, y: Int): Int = pixels[y * borderedWidth + x]
            fun isMark(argb: Int): Boolean = Colors.alpha(argb) > 0 && (argb and 0x00FFFFFF) == 0
            val stretchX = regions(borderedWidth - 2) { x -> isMark(pixel(x + 1, 0)) }
            val stretchY = regions(borderedHeight - 2) { y -> isMark(pixel(0, y + 1)) }
            if (stretchX.isEmpty() && stretchY.isEmpty()) return null
            val contentX = regions(borderedWidth - 2) { x -> isMark(pixel(x + 1, borderedHeight - 1)) }
            val contentY = regions(borderedHeight - 2) { y -> isMark(pixel(borderedWidth - 1, y + 1)) }
            val width = borderedWidth - 2
            val height = borderedHeight - 2
            val padding = Insets(
                left = contentX.firstOrNull()?.start?.toFloat() ?: 0f,
                top = contentY.firstOrNull()?.start?.toFloat() ?: 0f,
                right = contentX.lastOrNull()?.let { (width - it.end).toFloat() } ?: 0f,
                bottom = contentY.lastOrNull()?.let { (height - it.end).toFloat() } ?: 0f,
            )
            return NinePatch(
                width = width,
                height = height,
                stretchX = stretchX.ifEmpty { listOf(StretchRegion(0, width)) },
                stretchY = stretchY.ifEmpty { listOf(StretchRegion(0, height)) },
                padding = padding,
            )
        }

        private fun regions(size: Int, marked: (Int) -> Boolean): List<StretchRegion> {
            val result = mutableListOf<StretchRegion>()
            var start: Int? = null
            for (i in 0 until size) {
                if (marked(i) && start == null) start = i
                if (!marked(i) && start != null) {
                    result += StretchRegion(start, i)
                    start = null
                }
            }
            if (start != null) result += StretchRegion(start, size)
            return result
        }

        /** Builds metadata directly, for DSL/test construction. */
        public fun of(
            width: Int,
            height: Int,
            stretchX: List<StretchRegion>,
            stretchY: List<StretchRegion>,
            padding: Insets = Insets.ZERO,
        ): NinePatch = NinePatch(width, height, stretchX, stretchY, padding)
    }
}

public data class IntRect(
    public val left: Int,
    public val top: Int,
    public val right: Int,
    public val bottom: Int,
) {
    public val width: Int get() = right - left
    public val height: Int get() = bottom - top
}

public data class NinePatchCell(
    public val source: IntRect,
    public val dest: IntRect,
    public val stretchy: Boolean,
)

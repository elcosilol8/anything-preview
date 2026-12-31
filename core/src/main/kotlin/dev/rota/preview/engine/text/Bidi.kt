package dev.rota.preview.engine.text

/**
 * Simplified Unicode bidirectional algorithm (UAX #9 subset, proposal 8).
 *
 * Implemented: character classification for the strong/weak/neutral types
 * previews meet (L, R, AL, EN, AN, ES, CS, ET, ON, WS, B, S), weak type
 * resolution (W1-W7 core), neutral resolution (N1/N2), implicit levels
 * (I1/I2) and visual reordering (L2). Not implemented: explicit embedding
 * controls (RLE/LRE/PDF), isolates (RLI/LRI/FSI/PDI) and bracket pairing
 * (N0) — declared limits; text using them is treated as neutral.
 */
public enum class BidiClass { L, R, AL, EN, AN, ES, CS, ET, ON, WS, B, S, NSM }

public data class BidiRun(
    public val start: Int,
    public val end: Int,
    public val level: Int,
) {
    public val isRtl: Boolean get() = level % 2 == 1
}

public object Bidi {
    public fun classify(codePoint: Int): BidiClass = when {
        codePoint == '\n'.code || codePoint == '\r'.code -> BidiClass.B
        codePoint == '\t'.code -> BidiClass.S
        codePoint == ' '.code -> BidiClass.WS
        codePoint in '0'.code..'9'.code -> BidiClass.EN
        codePoint in 0x0660..0x0669 -> BidiClass.AN
        codePoint in 0x06F0..0x06F9 -> BidiClass.EN
        codePoint == '+'.code || codePoint == '-'.code -> BidiClass.ES
        codePoint in setOf(','.code, '.'.code, '/'.code, ':'.code) -> BidiClass.CS
        codePoint in setOf('#'.code, '$'.code, '%'.code, 0x20AC) -> BidiClass.ET
        codePoint in 0x0590..0x05FF -> hebrewClass(codePoint)
        codePoint in 0x0600..0x06FF || codePoint in 0x0750..0x077F ||
            codePoint in 0x08A0..0x08FF || codePoint in 0xFB50..0xFDFF ||
            codePoint in 0xFE70..0xFEFF -> arabicClass(codePoint)
        ProportionalMetrics.isCombining(codePoint) -> BidiClass.NSM
        Character.isLetter(codePoint) -> BidiClass.L
        else -> BidiClass.ON
    }

    private fun hebrewClass(codePoint: Int): BidiClass = when {
        codePoint in 0x05B0..0x05BD || codePoint in 0x05C1..0x05C7 -> BidiClass.NSM
        Character.isLetter(codePoint) -> BidiClass.R
        else -> BidiClass.ON
    }

    private fun arabicClass(codePoint: Int): BidiClass = when {
        codePoint in 0x064B..0x065F || codePoint == 0x0670 -> BidiClass.NSM
        Character.isLetter(codePoint) -> BidiClass.AL
        else -> BidiClass.ON
    }

    /** First strong direction of the text, or null when there is none. */
    public fun firstStrongDirection(text: CharSequence): TextDirection? {
        var index = 0
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            when (classify(codePoint)) {
                BidiClass.L -> return TextDirection.LTR
                BidiClass.R, BidiClass.AL -> return TextDirection.RTL
                else -> Unit
            }
            index += Character.charCount(codePoint)
        }
        return null
    }

    public fun isRtlParagraph(text: CharSequence, direction: TextDirection): Boolean =
        when (direction) {
            TextDirection.LTR -> false
            TextDirection.RTL -> true
            TextDirection.CONTENT -> firstStrongDirection(text) == TextDirection.RTL
            TextDirection.CONTENT_OR_LTR -> firstStrongDirection(text) == TextDirection.RTL
            TextDirection.CONTENT_OR_RTL -> firstStrongDirection(text) != TextDirection.LTR
        }

    /**
     * Resolved embedding level per UTF-16 index. [paragraphLevel] is 0 for
     * LTR paragraphs, 1 for RTL.
     */
    public fun levels(text: CharSequence, paragraphLevel: Int): IntArray {
        val classes = classesOf(text)
        val resolved = resolveWeakAndNeutral(classes, paragraphLevel)
        val levels = IntArray(text.length)
        var index = 0
        var charIndex = 0
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            val level = implicitLevel(resolved[charIndex], paragraphLevel)
            repeat(Character.charCount(codePoint)) { offset ->
                levels[index + offset] = level
            }
            index += Character.charCount(codePoint)
            charIndex++
        }
        return levels
    }

    /** Visual-order runs (L2 reordering) over logical [text]. */
    public fun visualRuns(text: CharSequence, paragraphLevel: Int): List<BidiRun> {
        if (text.isEmpty()) return emptyList()
        val levels = levels(text, paragraphLevel)
        val order = visualOrder(levels)
        val runs = mutableListOf<BidiRun>()
        var runStart = order[0]
        var previous = order[0]
        var runLevel = levels[order[0]]
        for (position in 1 until order.size) {
            val index = order[position]
            val contiguous = index == previous + 1 || index == previous - 1
            if (!contiguous || levels[index] != runLevel) {
                runs += BidiRun(
                    minOf(runStart, previous),
                    maxOf(runStart, previous) + 1,
                    runLevel,
                )
                runStart = index
                runLevel = levels[index]
            }
            previous = index
        }
        runs += BidiRun(minOf(runStart, previous), maxOf(runStart, previous) + 1, runLevel)
        return runs
    }

    /** Logical index at each visual position (L2). */
    public fun visualOrder(levels: IntArray): IntArray {
        val order = IntArray(levels.size) { it }
        if (levels.isEmpty()) return order
        val maxLevel = levels.max()
        val minOdd = levels.filter { it % 2 == 1 }.minOrNull() ?: return order
        for (level in maxLevel downTo minOdd) {
            var i = 0
            while (i < order.size) {
                if (levels[order[i]] >= level) {
                    var j = i
                    while (j < order.size && levels[order[j]] >= level) j++
                    order.reverse(i, j)
                    i = j
                } else {
                    i++
                }
            }
        }
        return order
    }

    private fun IntArray.reverse(from: Int, until: Int) {
        var left = from
        var right = until - 1
        while (left < right) {
            val tmp = this[left]
            this[left] = this[right]
            this[right] = tmp
            left++
            right--
        }
    }

    private fun classesOf(text: CharSequence): MutableList<BidiClass> {
        val classes = mutableListOf<BidiClass>()
        var index = 0
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            classes += classify(codePoint)
            index += Character.charCount(codePoint)
        }
        return classes
    }

    private fun resolveWeakAndNeutral(
        input: MutableList<BidiClass>,
        paragraphLevel: Int,
    ): List<BidiClass> {
        val classes = input.toMutableList()
        // W1: NSM takes the previous type.
        for (i in classes.indices) {
            if (classes[i] == BidiClass.NSM) {
                classes[i] = if (i == 0) {
                    if (paragraphLevel == 0) BidiClass.L else BidiClass.R
                } else {
                    classes[i - 1]
                }
            }
        }
        // W2: EN after AL becomes AN.
        var lastStrong: BidiClass? = null
        for (i in classes.indices) {
            when (classes[i]) {
                BidiClass.L, BidiClass.R, BidiClass.AL -> lastStrong = classes[i]
                BidiClass.EN -> if (lastStrong == BidiClass.AL) classes[i] = BidiClass.AN
                else -> Unit
            }
        }
        // W3: AL becomes R.
        for (i in classes.indices) {
            if (classes[i] == BidiClass.AL) classes[i] = BidiClass.R
        }
        // W4: single ES/CS between numbers joins them.
        for (i in 1 until classes.size - 1) {
            val isSeparator = classes[i] == BidiClass.ES || classes[i] == BidiClass.CS
            if (isSeparator && classes[i - 1] == classes[i + 1] &&
                (classes[i - 1] == BidiClass.EN || classes[i - 1] == BidiClass.AN)
            ) {
                classes[i] = classes[i - 1]
            }
        }
        // W5: ET adjacent to EN becomes EN.
        for (i in classes.indices) {
            if (classes[i] == BidiClass.ET) {
                val before = classes.getOrNull(i - 1) == BidiClass.EN
                val after = classes.getOrNull(i + 1) == BidiClass.EN
                if (before || after) classes[i] = BidiClass.EN
            }
        }
        // W6: remaining separators/terminators become ON.
        for (i in classes.indices) {
            if (classes[i] in setOf(BidiClass.ES, BidiClass.CS, BidiClass.ET)) {
                classes[i] = BidiClass.ON
            }
        }
        // W7: EN after L becomes L.
        lastStrong = null
        for (i in classes.indices) {
            when (classes[i]) {
                BidiClass.L, BidiClass.R -> lastStrong = classes[i]
                BidiClass.EN -> if (lastStrong == BidiClass.L) classes[i] = BidiClass.L
                else -> Unit
            }
        }
        resolveNeutrals(classes, paragraphLevel)
        return classes
    }

    private fun resolveNeutrals(classes: MutableList<BidiClass>, paragraphLevel: Int) {
        val embedding = if (paragraphLevel == 0) BidiClass.L else BidiClass.R
        var i = 0
        while (i < classes.size) {
            if (!isNeutral(classes[i])) {
                i++
                continue
            }
            var j = i
            while (j < classes.size && isNeutral(classes[j])) j++
            val before = strongBefore(classes, i, embedding)
            val after = strongAfter(classes, j, embedding)
            val resolved = if (before == after) before else embedding
            for (k in i until j) classes[k] = resolved
            i = j
        }
    }

    private fun isNeutral(bidiClass: BidiClass): Boolean =
        bidiClass in setOf(BidiClass.ON, BidiClass.WS, BidiClass.B, BidiClass.S)

    private fun strongDirection(bidiClass: BidiClass): BidiClass = when (bidiClass) {
        BidiClass.EN, BidiClass.AN -> BidiClass.R
        else -> bidiClass
    }

    private fun strongBefore(
        classes: List<BidiClass>,
        index: Int,
        embedding: BidiClass,
    ): BidiClass {
        for (i in index - 1 downTo 0) {
            if (!isNeutral(classes[i])) return strongDirection(classes[i])
        }
        return embedding
    }

    private fun strongAfter(
        classes: List<BidiClass>,
        index: Int,
        embedding: BidiClass,
    ): BidiClass {
        for (i in index until classes.size) {
            if (!isNeutral(classes[i])) return strongDirection(classes[i])
        }
        return embedding
    }

    private fun implicitLevel(bidiClass: BidiClass, paragraphLevel: Int): Int =
        if (paragraphLevel % 2 == 0) {
            when (bidiClass) {
                BidiClass.L -> paragraphLevel
                BidiClass.R -> paragraphLevel + 1
                BidiClass.EN, BidiClass.AN -> paragraphLevel + 2
                else -> paragraphLevel
            }
        } else {
            when (bidiClass) {
                BidiClass.R -> paragraphLevel
                BidiClass.L, BidiClass.EN, BidiClass.AN -> paragraphLevel + 1
                else -> paragraphLevel
            }
        }
}

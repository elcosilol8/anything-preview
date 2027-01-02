package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * `@container` and `@media` size queries evaluated in the cascade:
 * named/unnamed containers, `min-`/`max-`/range features, `and`/`or`/
 * `not`, nested conditional blocks, no-container and unknown-feature
 * degradation, and cascade order against ordinary rules. Container
 * sizes are the converter-computed content box (declared, percentage,
 * block stretch, size-containment collapse), not laid-out measures.
 */
class HtmlContainerQueryTest {
    private fun success(source: String, viewport: Viewport = Viewport.DEFAULT): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use {
            it.evaluate(PreviewRequest(source, viewport = viewport))
        }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    /** Foreground ARGB of the first `<p>` in document order. */
    private fun paragraphColor(result: PreviewResult.Success): Long? {
        fun find(node: UiNode): UiNode? {
            if (node.props.string("sourceKind") == "p") return node
            return node.children.firstNotNullOfOrNull { find(it) }
        }
        return find(result.root)?.props?.color("foreground")?.argb
    }

    /** One container div of [containerStyle] around a paragraph, plus [css]. */
    private fun inContainer(containerStyle: String, css: String): PreviewResult.Success = success(
        """
        <style>$css</style>
        <div style="$containerStyle"><p>Texto</p></div>
        """.trimIndent(),
    )

    @Test
    fun `unnamed container min and max width select by container size`() {
        val css = """
            p { color: blue; }
            @container (min-width: 400px) { p { color: red; } }
            @container (max-width: 400px) { p { color: green; } }
        """.trimIndent()
        val wide = inContainer("container-type: inline-size; width: 500px", css)
        assertEquals(RED, paragraphColor(wide))
        val narrow = inContainer("container-type: inline-size; width: 300px", css)
        assertEquals(GREEN, paragraphColor(narrow))
        // The shorthand establishes the container the same way.
        val shorthand = inContainer("container: card / inline-size; width: 500px", css)
        assertEquals(RED, paragraphColor(shorthand))
    }

    @Test
    fun `named query skips nearer containers with other names`() {
        val result = success(
            """
            <style>
              p { color: blue; }
              @container outer (min-width: 500px) { p { color: red; } }
              @container inner (min-width: 500px) { p { color: green; } }
              @container (max-width: 400px) { p { color: purple; } }
            </style>
            <div style="container: outer / inline-size; width: 600px">
              <div style="container: inner / inline-size; width: 300px"><p>Texto</p></div>
            </div>
            """.trimIndent(),
        )
        // outer matches (600), inner does not (300), and the unnamed
        // query reads the nearest container (inner, 300) last.
        assertEquals(PURPLE, paragraphColor(result))

        val namedOnly = success(
            """
            <style>
              p { color: blue; }
              @container outer (min-width: 500px) { p { color: red; } }
              @container missing (min-width: 1px) { p { color: green; } }
            </style>
            <div style="container: outer / inline-size; width: 600px">
              <div style="container: inner / inline-size; width: 300px"><p>Texto</p></div>
            </div>
            """.trimIndent(),
        )
        assertEquals(RED, paragraphColor(namedOnly))
    }

    @Test
    fun `and or not and range syntax combine features`() {
        fun colorFor(condition: String, width: Int = 500): Long? = paragraphColor(
            inContainer(
                "container-type: inline-size; width: ${width}px",
                "p { color: blue; } @container $condition { p { color: red; } }",
            ),
        )
        assertEquals(RED, colorFor("(min-width: 400px) and (max-width: 600px)"))
        assertEquals(BLUE, colorFor("(min-width: 400px) and (max-width: 600px)", width = 700))
        assertEquals(RED, colorFor("(max-width: 200px) or (min-width: 400px)"))
        assertEquals(BLUE, colorFor("(max-width: 200px) or (min-width: 400px)", width = 300))
        assertEquals(BLUE, colorFor("not (min-width: 400px)"))
        assertEquals(RED, colorFor("not (min-width: 400px)", width = 300))
        assertEquals(RED, colorFor("(400px <= width <= 600px)"))
        assertEquals(BLUE, colorFor("(400px <= width <= 600px)", width = 300))
        assertEquals(RED, colorFor("(width > 400px)"))
        assertEquals(RED, colorFor("(min-inline-size: 25em)"))
        assertEquals(RED, colorFor("(min-width: 90cqw)"))
        assertEquals(RED, colorFor("((min-width: 400px))"))
    }

    @Test
    fun `nested conditional blocks all must match`() {
        val css = """
            p { color: blue; }
            @container (min-width: 400px) {
              @container (max-width: 600px) { p { color: red; } }
            }
            @media (max-width: 600px) {
              @container (min-width: 400px) { p { font-weight: bold; } }
            }
        """.trimIndent()
        val inside = inContainer("container-type: inline-size; width: 500px", css)
        assertEquals(RED, paragraphColor(inside))
        val outside = inContainer("container-type: inline-size; width: 700px", css)
        assertEquals(BLUE, paragraphColor(outside))
    }

    @Test
    fun `no container ancestor means no match and container does not query itself`() {
        val noContainer = success(
            """
            <style>
              p { color: blue; }
              @container (min-width: 1px) { p { color: red; } }
            </style>
            <div style="width: 500px"><p>Texto</p></div>
            """.trimIndent(),
        )
        assertEquals(BLUE, paragraphColor(noContainer))

        val normalType = inContainer(
            "container: card / normal; width: 500px",
            "p { color: blue; } @container card (min-width: 1px) { p { color: red; } }",
        )
        assertEquals(BLUE, paragraphColor(normalType))

        val self = success(
            """
            <style>
              .box { opacity: 0.5; }
              @container (min-width: 400px) { .box { opacity: 0.9; } p { color: green; } }
            </style>
            <div class="box" style="container-type: inline-size; width: 500px"><p>Texto</p></div>
            """.trimIndent(),
        )
        assertEquals(0.5f, self.root.style.alpha)
        assertEquals(GREEN, paragraphColor(self))
    }

    @Test
    fun `matching rules keep document order and specificity in the cascade`() {
        val containerLast = inContainer(
            "container-type: inline-size; width: 500px",
            "p { color: blue; } @container (min-width: 400px) { p { color: red; } }",
        )
        assertEquals(RED, paragraphColor(containerLast))

        val normalLast = inContainer(
            "container-type: inline-size; width: 500px",
            "@container (min-width: 400px) { p { color: red; } } p { color: blue; }",
        )
        assertEquals(BLUE, paragraphColor(normalLast))

        // Higher specificity outside the block beats a later matching rule.
        val specific = success(
            """
            <style>
              .card p { color: blue; }
              @container (min-width: 400px) { p { color: red; } }
            </style>
            <div class="card" style="container-type: inline-size; width: 500px"><p>Texto</p></div>
            """.trimIndent(),
        )
        assertEquals(BLUE, paragraphColor(specific))
    }

    @Test
    fun `height aspect ratio and orientation need a size container`() {
        val css = """
            p { color: blue; }
            @container (min-height: 200px) and (orientation: landscape) { p { color: red; } }
            @container (aspect-ratio >= 3/2) { p { font-weight: bold; } }
        """.trimIndent()
        val size = inContainer("container-type: size; width: 600px; height: 300px", css)
        assertEquals(RED, paragraphColor(size))

        // An inline-size container is skipped for block-axis features;
        // with no size container outside it, nothing matches.
        val inlineOnly = inContainer("container-type: inline-size; width: 600px; height: 300px", css)
        assertEquals(BLUE, paragraphColor(inlineOnly))

        // …but the search continues outward to an eligible size container.
        val nested = success(
            """
            <style>$css</style>
            <div style="container-type: size; width: 600px; height: 300px">
              <div style="container-type: inline-size; width: 200px"><p>Texto</p></div>
            </div>
            """.trimIndent(),
        )
        assertEquals(RED, paragraphColor(nested))
    }

    @Test
    fun `unknown features warn and never apply even under not`() {
        val result = inContainer(
            "container-type: inline-size; width: 500px",
            """
            p { color: blue; }
            @container (hover: hover) { p { color: red; } }
            @container not (hover: hover) { p { color: green; } }
            @container style(--accent: red) { p { color: purple; } }
            @supports (display: grid) { p { color: red; } }
            """.trimIndent(),
        )
        assertEquals(BLUE, paragraphColor(result))
        val codes = result.diagnostics.map { it.code }
        assertEquals(3, codes.count { it == "html.css-query-unsupported" }, codes.toString())
        assertEquals(1, codes.count { it == "html.css-at-rule-unsupported" }, codes.toString())
    }

    @Test
    fun `container size is the computed content box`() {
        val css = """
            p { color: blue; }
            @container (min-width: 400px) { p { color: red; } }
            @container (max-width: 399px) { p { color: green; } }
        """.trimIndent()
        // Percentage of the viewport-wide containing block: 50% of 800.
        val percent = success(
            """
            <style>$css</style>
            <div style="container-type: inline-size; width: 50%"><p>Texto</p></div>
            """.trimIndent(),
            viewport = Viewport(800.0, 600.0),
        )
        assertEquals(RED, paragraphColor(percent))

        // Block stretch: no declared width fills the 360dp viewport.
        val stretched = inContainer("container-type: inline-size", css)
        assertEquals(GREEN, paragraphColor(stretched))

        // Border-box declared width minus padding is the content box.
        val padded = inContainer(
            "container-type: inline-size; box-sizing: border-box; width: 420px; padding: 20px",
            css,
        )
        assertEquals(GREEN, paragraphColor(padded))
    }

    @Test
    fun `size containment collapses a content sized axis to zero`() {
        val heightCss = """
            p { color: blue; }
            @container (max-height: 1px) { p { color: red; } }
        """.trimIndent()
        val collapsed = inContainer("container-type: size; width: 500px", heightCss)
        assertEquals(RED, paragraphColor(collapsed))

        // A percentage against a containing block the converter cannot
        // size (shrink-to-fit inline-block) is undetermined: the
        // feature does not match, and `not` does not flip it either.
        val undetermined = success(
            """
            <style>
              p { color: blue; }
              @container (min-height: 1px) { p { color: red; } }
              @container not (min-height: 1px) { p { color: green; } }
            </style>
            <div style="display: inline-block">
              <div style="container-type: size; width: 50%; height: 50%"><p>Texto</p></div>
            </div>
            """.trimIndent(),
        )
        assertEquals(BLUE, paragraphColor(undetermined))
    }

    @Test
    fun `media queries evaluate against the viewport`() {
        val css = """
            p { color: blue; }
            @media (max-width: 600px) { p { color: red; } }
            @media screen and (min-width: 700px) { p { color: green; } }
            @media print { p { color: purple; } }
            @media (orientation: portrait) { p { font-weight: bold; } }
        """.trimIndent()
        val phone = success("<style>$css</style><div><p>Texto</p></div>")
        assertEquals(RED, paragraphColor(phone))

        val wide = success(
            "<style>$css</style><div><p>Texto</p></div>",
            viewport = Viewport(900.0, 600.0),
        )
        assertEquals(GREEN, paragraphColor(wide))

        val list = success(
            """
            <style>
              p { color: blue; }
              @media print, (min-width: 300px) { p { color: red; } }
              @media not screen and (min-width: 300px) { p { color: green; } }
            </style>
            <div><p>Texto</p></div>
            """.trimIndent(),
        )
        assertEquals(RED, paragraphColor(list))
    }

    @Test
    fun `generated boxes query their originating container`() {
        val result = inContainer(
            "container-type: inline-size; width: 500px",
            """
            @container (min-width: 400px) { p::before { content: "Grande "; color: red; } }
            @container (max-width: 400px) { p::before { content: "Chico "; color: blue; } }
            """.trimIndent(),
        )
        val texts = mutableListOf<String?>()
        fun collect(node: UiNode) {
            texts += node.props.string("text")
            node.children.forEach(::collect)
        }
        collect(result.root)
        assertTrue(texts.any { it?.contains("Grande") == true }, texts.toString())
        assertTrue(texts.none { it?.contains("Chico") == true }, texts.toString())
    }

    private companion object {
        const val RED: Long = 0xFFFF0000L
        const val BLUE: Long = 0xFF0000FFL
        const val GREEN: Long = 0xFF008000L
        const val PURPLE: Long = 0xFF800080L
    }
}

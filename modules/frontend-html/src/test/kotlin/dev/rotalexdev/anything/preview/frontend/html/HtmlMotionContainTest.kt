package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Motion/containment/border-image properties as typed props: the
 * `transition` and `animation` shorthands expand to their longhands
 * (millisecond times, validated easing maps, iteration counts), the
 * `border-image` shorthand expands to source/slice/width/outset/
 * repeat, `contain` expands `strict`/`content`, the container family
 * cascades in declaration order, and `all` resets earlier author
 * declarations. Malformed forms degrade raw with
 * `html.invalid-value`; the probe suite verifies the denominator
 * classification of each of these entries.
 */
class HtmlMotionContainTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(style: String): UiNode = success("""<div style="$style">Texto</div>""").root

    /** The declaration stays raw with the invalid-value warning only. */
    private fun assertInvalid(declaration: String) {
        val property = declaration.substringBefore(':')
        val result = success("""<div style="$declaration">Texto</div>""")
        assertEquals(
            declaration.substringAfter(": "),
            (result.root.props.map("css")?.get(property) as? PropValue.Str)?.value,
            declaration,
        )
        assertTrue(
            result.diagnostics.any { it.code == "html.invalid-value" },
            "$declaration -> ${result.diagnostics}",
        )
        assertTrue(
            result.diagnostics.none { it.code == "html.css-property-unsupported" },
            "$declaration -> ${result.diagnostics}",
        )
    }

    private fun easingKind(root: UiNode, key: String, index: Int = 0): String? = (
        (root.props.list(key)?.get(index) as? PropValue.MapVal)?.entries?.get("kind")
            as? PropValue.EnumVal
        )?.name

    @Test
    fun `all resets earlier declarations and keeps later ones`() {
        val reset = success(
            """<p style="color: #112233; opacity: 0.5; all: initial; font-weight: 700">Texto</p>""",
        ).root
        assertEquals(PropValue.EnumVal("All", "Initial"), reset.props.enumVal("all"))
        assertNull(reset.props.map("css"))
        assertTrue(reset.props.asMap().values.none { it == PropValue.Color(0xFF112233L) }, reset.props.toString())
        assertEquals(700.0, reset.props.double("fontWeight"))

        val kept = success("""<p style="all: unset; color: #112233">Texto</p>""").root
        assertTrue(kept.props.asMap().values.any { it == PropValue.Color(0xFF112233L) }, kept.props.toString())

        // direction and custom properties survive the reset.
        val spared = success(
            """<p style="--brand: #112233; direction: rtl; all: initial; color: var(--brand)">Texto</p>""",
        ).root
        assertEquals("RTL", spared.props.enumName("direction"))
        assertTrue(spared.props.asMap().values.any { it == PropValue.Color(0xFF112233L) }, spared.props.toString())

        assertInvalid("all: bogus")
    }

    @Test
    fun `contain expands strict and content and validates combinations`() {
        fun containOf(style: String): List<String>? =
            rootOf(style).props.list("contain")?.map { (it as PropValue.EnumVal).name }
        assertEquals(listOf("Size", "Layout"), containOf("contain: size layout"))
        assertEquals(listOf("Layout", "Paint"), containOf("contain: paint layout"))
        assertEquals(listOf("Size", "Layout", "Style", "Paint"), containOf("contain: strict"))
        assertEquals(listOf("Layout", "Style", "Paint"), containOf("contain: content"))
        assertEquals(listOf("None"), containOf("contain: none"))
        assertEquals(listOf("InlineSize", "Layout"), containOf("contain: inline-size layout"))

        assertInvalid("contain: size inline-size")
        assertInvalid("contain: none layout")
        assertInvalid("contain: layout layout")
        assertInvalid("contain: bogus")
    }

    @Test
    fun `content visibility container text and 3d properties land typed`() {
        val root = rootOf(
            "content-visibility: auto; container-type: inline-size; text-justify: inter-word; " +
                "text-size-adjust: 100%; transform-style: preserve-3d; perspective: 600px; " +
                "backface-visibility: hidden",
        )
        assertEquals("Auto", root.props.enumName("contentVisibility"))
        assertEquals("InlineSize", root.props.enumName("containerType"))
        assertEquals("InterWord", root.props.enumName("textJustify"))
        assertEquals(100.0, root.props.double("textSizeAdjust"))
        assertEquals("Preserve3d", root.props.enumName("transformStyle"))
        assertEquals(PropValue.Dim(600.0, DimUnit.DP), root.props.dim("perspective"))
        assertEquals("Hidden", root.props.enumName("backfaceVisibility"))
        assertNull(root.props.map("css"))

        assertEquals("None", rootOf("perspective: none").props.enumName("perspective"))
        assertEquals("Auto", rootOf("text-size-adjust: auto").props.enumName("textSizeAdjust"))
        assertInvalid("content-visibility: bogus")
        assertInvalid("container-type: bogus")
        assertInvalid("text-justify: distribute")
        assertInvalid("text-size-adjust: -10%")
        assertInvalid("transform-style: bogus")
        assertInvalid("perspective: -600px")
        assertInvalid("perspective: 50%")
        assertInvalid("backface-visibility: bogus")
    }

    @Test
    fun `container name and shorthand cascade in declaration order`() {
        val named = rootOf("container: sidebar / inline-size")
        assertEquals(listOf(PropValue.Str("sidebar")), named.props.list("containerName"))
        assertEquals("InlineSize", named.props.enumName("containerType"))
        assertNull(named.props.map("css"))

        val overridden = rootOf("container: sidebar / size; container-type: normal")
        assertEquals("Normal", overridden.props.enumName("containerType"))
        val reset = rootOf("container-type: size; container: main")
        assertEquals("Normal", reset.props.enumName("containerType"))
        assertEquals(listOf(PropValue.Str("main")), reset.props.list("containerName"))

        assertEquals("None", rootOf("container-name: none").props.enumName("containerName"))
        assertEquals(
            listOf(PropValue.Str("a"), PropValue.Str("B")),
            rootOf("container-name: a B").props.list("containerName"),
        )
        assertInvalid("container-name: none sidebar")
        assertInvalid("container-name: default")
        assertInvalid("container: sidebar / bogus")
        assertInvalid("container: sidebar / size / layout")
    }

    @Test
    fun `transition shorthand expands to longhands with defaults`() {
        val root = rootOf("transition: opacity 200ms ease-in 50ms, transform 1s steps(4, jump-none)")
        assertEquals(
            listOf(PropValue.Str("opacity"), PropValue.Str("transform")),
            root.props.list("transitionProperty"),
        )
        assertEquals(
            listOf(PropValue.Num(200.0), PropValue.Num(1000.0)),
            root.props.list("transitionDurationMs"),
        )
        assertEquals(listOf(PropValue.Num(50.0), PropValue.Num(0.0)), root.props.list("transitionDelayMs"))
        assertEquals("EaseIn", easingKind(root, "transitionTimingFunction"))
        assertEquals("Steps", easingKind(root, "transitionTimingFunction", 1))
        assertNull(root.props.map("css"))

        val bare = rootOf("transition: 300ms")
        assertEquals(listOf(PropValue.Str("all")), bare.props.list("transitionProperty"))
        assertEquals("Ease", easingKind(bare, "transitionTimingFunction"))

        val none = rootOf("transition: none")
        assertEquals(listOf(PropValue.Str("none")), none.props.list("transitionProperty"))
        assertEquals(listOf(PropValue.Num(0.0)), none.props.list("transitionDurationMs"))

        // A later longhand wins its component; a later shorthand resets all.
        val longhand = rootOf("transition: opacity 200ms; transition-duration: 2s")
        assertEquals(listOf(PropValue.Num(2000.0)), longhand.props.list("transitionDurationMs"))
        val shorthand = rootOf("transition-duration: 2s; transition: opacity 200ms")
        assertEquals(listOf(PropValue.Num(200.0)), shorthand.props.list("transitionDurationMs"))
    }

    @Test
    fun `transition longhands validate times properties and easings`() {
        val root = rootOf(
            "transition-property: opacity, --brand; transition-duration: 0.2s, 300ms; " +
                "transition-delay: -50ms; transition-timing-function: cubic-bezier(0.1, 0.7, 1, 0.1)",
        )
        assertEquals(
            listOf(PropValue.Str("opacity"), PropValue.Str("--brand")),
            root.props.list("transitionProperty"),
        )
        assertEquals(
            listOf(PropValue.Num(200.0), PropValue.Num(300.0)),
            root.props.list("transitionDurationMs"),
        )
        assertEquals(listOf(PropValue.Num(-50.0)), root.props.list("transitionDelayMs"))
        assertEquals("CubicBezier", easingKind(root, "transitionTimingFunction"))
        assertNull(root.props.map("css"))

        assertInvalid("transition-duration: -200ms")
        assertInvalid("transition-duration: 200")
        assertInvalid("transition-delay: soon")
        assertInvalid("transition-property: none, opacity")
        assertInvalid("transition-timing-function: cubic-bezier(2, 0, 0, 1)")
        assertInvalid("transition-timing-function: cubic-bezier(0, 0, 1)")
        assertInvalid("transition-timing-function: steps(0)")
        assertInvalid("transition-timing-function: steps(1, jump-none)")
        assertInvalid("transition-timing-function: steps(3, sideways)")
        assertInvalid("transition: opacity opacity 1s")
        assertInvalid("transition: ease ease 1s")
        assertInvalid("transition: opacity -1s")
    }

    @Test
    fun `animation shorthand expands to longhands with defaults`() {
        val root = rootOf("animation: fade 1s ease-in-out 50ms infinite alternate both paused")
        assertEquals(listOf(PropValue.Str("fade")), root.props.list("animationName"))
        assertEquals(listOf(PropValue.Num(1000.0)), root.props.list("animationDurationMs"))
        assertEquals(listOf(PropValue.Num(50.0)), root.props.list("animationDelayMs"))
        assertEquals("EaseInOut", easingKind(root, "animationTimingFunction"))
        assertEquals(
            listOf(PropValue.EnumVal("AnimationIterationCount", "Infinite")),
            root.props.list("animationIterationCount"),
        )
        assertEquals("Alternate", (root.props.list("animationDirection")?.single() as PropValue.EnumVal).name)
        assertEquals("Both", (root.props.list("animationFillMode")?.single() as PropValue.EnumVal).name)
        assertEquals("Paused", (root.props.list("animationPlayState")?.single() as PropValue.EnumVal).name)
        assertNull(root.props.map("css"))

        val bare = rootOf("animation: spin 2s linear")
        assertEquals(listOf(PropValue.Num(1.0)), bare.props.list("animationIterationCount"))
        assertEquals("Normal", (bare.props.list("animationDirection")?.single() as PropValue.EnumVal).name)
        assertEquals("None", (bare.props.list("animationFillMode")?.single() as PropValue.EnumVal).name)
        assertEquals("Running", (bare.props.list("animationPlayState")?.single() as PropValue.EnumVal).name)

        val none = rootOf("animation: none")
        assertEquals(listOf(PropValue.Str("none")), none.props.list("animationName"))

        val quoted = rootOf("animation: 'my anim' 1s")
        assertEquals(listOf(PropValue.Str("my anim")), quoted.props.list("animationName"))

        val longhand = rootOf("animation: fade 1s; animation-iteration-count: 3")
        assertEquals(listOf(PropValue.Num(3.0)), longhand.props.list("animationIterationCount"))
    }

    @Test
    fun `animation longhands validate names counts and keywords`() {
        val root = rootOf(
            "animation-name: fade, none; animation-duration: 1s, 2s; " +
                "animation-iteration-count: 2.5, infinite; animation-direction: alternate-reverse; " +
                "animation-fill-mode: forwards; animation-play-state: paused; " +
                "animation-delay: -1s; animation-timing-function: step-end",
        )
        assertEquals(
            listOf(PropValue.Str("fade"), PropValue.Str("none")),
            root.props.list("animationName"),
        )
        assertEquals(
            listOf(PropValue.Num(2.5), PropValue.EnumVal("AnimationIterationCount", "Infinite")),
            root.props.list("animationIterationCount"),
        )
        assertEquals("Steps", easingKind(root, "animationTimingFunction"))
        assertNull(root.props.map("css"))

        assertInvalid("animation-duration: -1s")
        assertInvalid("animation-duration: auto")
        assertInvalid("animation-iteration-count: -1")
        assertInvalid("animation-direction: sideways")
        assertInvalid("animation-fill-mode: sideways")
        assertInvalid("animation-play-state: stopped")
        assertInvalid("animation-name: 123")
        assertInvalid("animation: fade fade 1s")
        assertInvalid("animation: fade 1s 2s 3s")
        assertInvalid("animation: fade reverse alternate 1s")
    }

    @Test
    fun `border image shorthand expands with defaults`() {
        val root = rootOf("border-image: url(border.png) 30")
        val source = root.props.map("borderImageSource")
        assertEquals("border.png", (source?.get("url") as? PropValue.Str)?.value)
        assertEquals(List(4) { PropValue.Num(30.0) }, root.props.list("borderImageSlice"))
        assertEquals(false, root.props.bool("borderImageSliceFill"))
        assertEquals(List(4) { PropValue.Num(1.0) }, root.props.list("borderImageWidth"))
        assertEquals(List(4) { PropValue.Num(0.0) }, root.props.list("borderImageOutset"))
        assertEquals(
            List(2) { PropValue.EnumVal("BorderImageRepeat", "Stretch") },
            root.props.list("borderImageRepeat"),
        )
        assertNull(root.props.map("css"))

        val full = rootOf("border-image: linear-gradient(red, blue) 30% fill / 2px 4px / 1 round space")
        assertEquals(List(4) { PropValue.Dim(0.3, DimUnit.FRACTION) }, full.props.list("borderImageSlice"))
        assertEquals(true, full.props.bool("borderImageSliceFill"))
        assertEquals(
            listOf(
                PropValue.Dim(2.0, DimUnit.DP),
                PropValue.Dim(4.0, DimUnit.DP),
                PropValue.Dim(2.0, DimUnit.DP),
                PropValue.Dim(4.0, DimUnit.DP),
            ),
            full.props.list("borderImageWidth"),
        )
        assertEquals(List(4) { PropValue.Num(1.0) }, full.props.list("borderImageOutset"))
        assertEquals(
            listOf(
                PropValue.EnumVal("BorderImageRepeat", "Round"),
                PropValue.EnumVal("BorderImageRepeat", "Space"),
            ),
            full.props.list("borderImageRepeat"),
        )

        val attached = rootOf("border-image: url(b.png) 10/2px/4px repeat")
        assertEquals(List(4) { PropValue.Dim(2.0, DimUnit.DP) }, attached.props.list("borderImageWidth"))
        assertEquals(List(4) { PropValue.Dim(4.0, DimUnit.DP) }, attached.props.list("borderImageOutset"))

        val longhand = rootOf("border-image: url(b.png) 30; border-image-repeat: round")
        assertEquals(
            List(2) { PropValue.EnumVal("BorderImageRepeat", "Round") },
            longhand.props.list("borderImageRepeat"),
        )
    }

    @Test
    fun `border image longhands validate each component`() {
        val root = rootOf(
            "border-image-source: url(border.png); border-image-slice: 10 20% fill; " +
                "border-image-width: auto 2; border-image-outset: 4px; border-image-repeat: round",
        )
        assertEquals(
            listOf(
                PropValue.Num(10.0),
                PropValue.Dim(0.2, DimUnit.FRACTION),
                PropValue.Num(10.0),
                PropValue.Dim(0.2, DimUnit.FRACTION),
            ),
            root.props.list("borderImageSlice"),
        )
        assertEquals(true, root.props.bool("borderImageSliceFill"))
        assertEquals(
            listOf(
                PropValue.EnumVal("BorderImageWidth", "Auto"),
                PropValue.Num(2.0),
                PropValue.EnumVal("BorderImageWidth", "Auto"),
                PropValue.Num(2.0),
            ),
            root.props.list("borderImageWidth"),
        )
        assertEquals(List(4) { PropValue.Dim(4.0, DimUnit.DP) }, root.props.list("borderImageOutset"))
        assertNull(root.props.map("css"))

        assertEquals("None", rootOf("border-image-source: none").props.enumName("borderImageSource"))
        assertInvalid("border-image-source: bogus")
        assertInvalid("border-image-slice: -30")
        assertInvalid("border-image-slice: 1 2 3 4 5")
        assertInvalid("border-image-slice: fill fill 30")
        assertInvalid("border-image-width: -2px")
        assertInvalid("border-image-outset: 10%")
        assertInvalid("border-image-outset: auto")
        assertInvalid("border-image-repeat: round space stretch")
        assertInvalid("border-image: url(b.png) 30 / 2px / 4px / 6px")
        assertInvalid("border-image: url(a.png) url(b.png) 30")
    }
}

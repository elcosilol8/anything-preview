package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Pinned sizes against stretch, own min/max size props, QML anchors in
 * the stack strategy and QML `Layout.alignment` as align-self.
 */
class LayoutSizingAnchorsTest {
    private fun node(
        kind: NodeKind,
        id: String? = null,
        props: Map<String, PropValue> = emptyMap(),
        style: Style = Style.EMPTY,
        children: List<UiNode> = emptyList(),
    ): UiNode = UiNode(kind = kind, id = id, props = Props.of(props), style = style, children = children)

    private fun fixed(id: String, width: Double, height: Double, props: Map<String, PropValue> = emptyMap()): UiNode =
        node(
            NodeKinds.Box,
            id = id,
            props = props,
            style = Style(width = SizeSpec.Fixed(width), height = SizeSpec.Fixed(height)),
        )

    private fun anchors(vararg entries: Pair<String, PropValue>): Map<String, PropValue> =
        mapOf("anchors" to PropValue.MapVal(mapOf(*entries)))

    private fun layout(root: UiNode, width: Double = 360.0, height: Double = 640.0): PlacedNode =
        LayoutEngine().layout(root, Viewport(width, height))

    private fun assertBounds(placed: PlacedNode, id: String, x: Double, y: Double, width: Double, height: Double) {
        val bounds: Bounds = placed.findById(id)?.bounds ?: error("no placed node '$id'")
        assertEquals(x, bounds.x, 0.001, "$id.x in $bounds")
        assertEquals(y, bounds.y, 0.001, "$id.y in $bounds")
        assertEquals(width, bounds.width, 0.001, "$id.width in $bounds")
        assertEquals(height, bounds.height, 0.001, "$id.height in $bounds")
    }

    // -- Fixed/Fraction against a stretch minimum -------------------------

    @Test
    fun `fixed width is not inflated by column stretch but wrap sibling stretches`() {
        val root = node(
            NodeKinds.Column,
            props = mapOf("alignment" to PropValue.Str("stretch")),
            children = listOf(
                fixed("fixed", 80.0, 20.0),
                fixed("wide", 200.0, 20.0),
                node(
                    NodeKinds.Box,
                    id = "wrap",
                    props = mapOf("height" to PropValue.Num(10.0)),
                    style = Style(height = SizeSpec.Fixed(10.0)),
                ),
            ),
        )
        val placed = layout(root)
        assertEquals(200.0, placed.bounds.width, 0.001)
        assertBounds(placed, "fixed", 0.0, 0.0, 80.0, 20.0)
        assertBounds(placed, "wrap", 0.0, 40.0, 200.0, 10.0)
    }

    @Test
    fun `fixed height is not inflated by row stretch`() {
        val root = node(
            NodeKinds.Row,
            props = mapOf("alignment" to PropValue.Str("stretch")),
            children = listOf(fixed("fixed", 40.0, 30.0), fixed("tall", 40.0, 90.0)),
        )
        val placed = layout(root)
        assertEquals(90.0, placed.bounds.height, 0.001)
        assertBounds(placed, "fixed", 0.0, 0.0, 40.0, 30.0)
    }

    @Test
    fun `fixed and fraction ignore the incoming minimum and respect the maximum`() {
        val engine = LayoutEngine()
        val fixedNode = fixed("fixed", 80.0, 20.0)
        val stretched = engine.measure(fixedNode, Constraints(minWidth = 200.0, maxWidth = 200.0))
        assertEquals(80.0, stretched.size.width, 0.001)
        val capped = engine.measure(fixedNode, Constraints(maxWidth = 50.0, maxHeight = 12.0))
        assertEquals(50.0, capped.size.width, 0.001)
        assertEquals(12.0, capped.size.height, 0.001)

        val fractionNode = node(
            NodeKinds.Box,
            style = Style(width = SizeSpec.Fraction(0.5), height = SizeSpec.Fraction(0.25)),
        )
        val fraction = engine.measure(
            fractionNode,
            Constraints(minWidth = 150.0, maxWidth = 200.0, minHeight = 90.0, maxHeight = 100.0),
        )
        assertEquals(100.0, fraction.size.width, 0.001)
        assertEquals(25.0, fraction.size.height, 0.001)
    }

    @Test
    fun `stack stretch fills the unpinned axis and keeps the fixed one`() {
        val root = node(
            NodeKinds.Box,
            style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
            children = listOf(
                node(
                    NodeKinds.Box,
                    id = "child",
                    props = mapOf("alignSelf" to PropValue.Str("stretch")),
                    style = Style(width = SizeSpec.Fixed(80.0)),
                ),
            ),
        )
        assertBounds(layout(root), "child", 0.0, 0.0, 80.0, 100.0)
    }

    // -- Own min/max size props -------------------------------------------

    @Test
    fun `min and max width height props bound a wrap leaf`() {
        val root = node(
            NodeKinds.Column,
            children = listOf(
                node(
                    NodeKinds.Box,
                    id = "minned",
                    props = mapOf(
                        "width" to PropValue.Num(10.0),
                        "height" to PropValue.Num(10.0),
                        "minWidth" to PropValue.Num(60.0),
                        "minHeight" to PropValue.Dim(44.0, DimUnit.DP),
                    ),
                ),
                node(
                    NodeKinds.Box,
                    id = "maxed",
                    props = mapOf(
                        "width" to PropValue.Num(100.0),
                        "height" to PropValue.Num(100.0),
                        "maxWidth" to PropValue.Dim(40.0, DimUnit.DP),
                        "maxHeight" to PropValue.Num(30.0),
                    ),
                ),
            ),
        )
        val placed = layout(root)
        assertBounds(placed, "minned", 0.0, 0.0, 60.0, 44.0)
        assertBounds(placed, "maxed", 0.0, 44.0, 40.0, 30.0)
    }

    @Test
    fun `qml layout minimum and maximum props apply`() {
        val root = node(
            NodeKinds.Column,
            children = listOf(
                node(
                    NodeKinds.Box,
                    id = "qml",
                    props = mapOf(
                        "width" to PropValue.Num(10.0),
                        "height" to PropValue.Num(100.0),
                        "layoutMinimumWidth" to PropValue.Dim(72.0, DimUnit.DP),
                        "layoutMaximumHeight" to PropValue.Dim(48.0, DimUnit.DP),
                        "layoutMinimumHeight" to PropValue.Dim(20.0, DimUnit.DP),
                        "layoutMaximumWidth" to PropValue.Dim(90.0, DimUnit.DP),
                    ),
                ),
            ),
        )
        assertBounds(layout(root), "qml", 0.0, 0.0, 72.0, 48.0)
    }

    @Test
    fun `own min raises and own max caps a fixed size and fill`() {
        val engine = LayoutEngine()
        val raised = engine.measure(
            fixed("a", 50.0, 20.0, mapOf("minWidth" to PropValue.Num(80.0))),
            Constraints(maxWidth = 200.0),
        )
        assertEquals(80.0, raised.size.width, 0.001)
        val capped = engine.measure(
            fixed("b", 100.0, 20.0, mapOf("maxWidth" to PropValue.Num(60.0))),
            Constraints(maxWidth = 200.0),
        )
        assertEquals(60.0, capped.size.width, 0.001)
        val fillCapped = engine.measure(
            node(
                NodeKinds.Box,
                props = mapOf("maxWidth" to PropValue.Num(70.0)),
                style = Style(width = SizeSpec.Fill),
            ),
            Constraints(maxWidth = 200.0),
        )
        assertEquals(70.0, fillCapped.size.width, 0.001)
        // Own minimum wins over own maximum; the parent maximum caps both.
        val conflict = engine.measure(
            node(
                NodeKinds.Box,
                props = mapOf(
                    "minWidth" to PropValue.Num(80.0),
                    "maxWidth" to PropValue.Num(60.0),
                ),
            ),
            Constraints(maxWidth = 200.0),
        )
        assertEquals(80.0, conflict.size.width, 0.001)
        val parentCapped = engine.measure(
            node(
                NodeKinds.Box,
                props = mapOf("minWidth" to PropValue.Num(80.0)),
            ),
            Constraints(maxWidth = 50.0),
        )
        assertEquals(50.0, parentCapped.size.width, 0.001)
    }

    @Test
    fun `max width caps stretch and dim props resolve through density`() {
        val root = node(
            NodeKinds.Column,
            props = mapOf("alignment" to PropValue.Str("stretch")),
            children = listOf(
                fixed("wide", 200.0, 20.0),
                node(
                    NodeKinds.Box,
                    id = "capped",
                    props = mapOf(
                        "height" to PropValue.Num(10.0),
                        "maxWidth" to PropValue.Num(60.0),
                    ),
                    style = Style(height = SizeSpec.Fixed(10.0)),
                ),
            ),
        )
        assertBounds(layout(root), "capped", 0.0, 20.0, 60.0, 10.0)

        val dense = LayoutEngine(density = 2f).measure(
            node(
                NodeKinds.Box,
                props = mapOf("minWidth" to PropValue.Dim(120.0, DimUnit.PX)),
            ),
            Constraints(maxWidth = 200.0),
        )
        assertEquals(60.0, dense.size.width, 0.001)
    }

    // -- QML anchors in the stack strategy --------------------------------

    private fun stackParent(child: UiNode): UiNode = node(
        NodeKinds.Box,
        style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
        children = listOf(child),
    )

    @Test
    fun `anchors fill parent with margins counted once`() {
        // The QML frontend records the margins in the anchors map and
        // folds them into style margin; the child must inset by 16, not 32.
        val child = node(
            NodeKinds.Surface,
            id = "child",
            props = anchors(
                "fill" to PropValue.Str("parent"),
                "margins" to PropValue.Num(16.0),
            ),
            style = Style(margin = Insets.all(16.0)),
        )
        assertBounds(layout(stackParent(child)), "child", 16.0, 16.0, 168.0, 68.0)
    }

    @Test
    fun `anchors fill without style margin and per side margins`() {
        val child = node(
            NodeKinds.Surface,
            id = "child",
            props = anchors(
                "fill" to PropValue.Str("parent"),
                "leftMargin" to PropValue.Num(8.0),
                "rightMargin" to PropValue.Num(24.0),
                "topMargin" to PropValue.Num(10.0),
                "bottomMargin" to PropValue.Num(30.0),
            ),
        )
        assertBounds(layout(stackParent(child)), "child", 8.0, 10.0, 168.0, 60.0)
    }

    @Test
    fun `anchors centerIn centers the intrinsic size`() {
        val child = fixed(
            "child",
            40.0,
            20.0,
            anchors(
                "centerIn" to PropValue.Str("parent"),
                "margins" to PropValue.Num(16.0),
            ),
        )
        // Margins do not shift a centered axis in QML.
        assertBounds(layout(stackParent(child)), "child", 80.0, 40.0, 40.0, 20.0)
    }

    @Test
    fun `opposite edge anchors determine the extent single edges position`() {
        val stretched = node(
            NodeKinds.Surface,
            id = "child",
            props = anchors(
                "left" to PropValue.Str("parent.left"),
                "right" to PropValue.Str("parent.right"),
                "top" to PropValue.Str("parent.top"),
                "leftMargin" to PropValue.Num(8.0),
                "rightMargin" to PropValue.Num(24.0),
                "topMargin" to PropValue.Num(10.0),
            ),
            style = Style(height = SizeSpec.Fixed(20.0)),
        )
        assertBounds(layout(stackParent(stretched)), "child", 8.0, 10.0, 168.0, 20.0)

        val cornered = fixed(
            "child",
            40.0,
            20.0,
            anchors(
                "right" to PropValue.Str("parent.right"),
                "bottom" to PropValue.Str("parent.bottom"),
                "rightMargin" to PropValue.Num(10.0),
                "bottomMargin" to PropValue.Num(6.0),
            ),
        )
        assertBounds(layout(stackParent(cornered)), "child", 150.0, 74.0, 40.0, 20.0)

        val bareParent = fixed(
            "child",
            40.0,
            20.0,
            anchors(
                "left" to PropValue.Str("parent"),
                "bottom" to PropValue.Str("parent"),
                "leftMargin" to PropValue.Num(4.0),
            ),
        )
        assertBounds(layout(stackParent(bareParent)), "child", 4.0, 80.0, 40.0, 20.0)
    }

    @Test
    fun `horizontal and vertical center anchors position one axis`() {
        val hCentered = fixed(
            "child",
            40.0,
            20.0,
            anchors(
                "horizontalCenter" to PropValue.Str("parent.horizontalCenter"),
                "top" to PropValue.Str("parent.top"),
                "topMargin" to PropValue.Num(12.0),
            ),
        )
        assertBounds(layout(stackParent(hCentered)), "child", 80.0, 12.0, 40.0, 20.0)

        val vCentered = fixed(
            "child",
            40.0,
            20.0,
            anchors(
                "verticalCenter" to PropValue.Str("parent"),
                "left" to PropValue.Str("parent.left"),
                "leftMargin" to PropValue.Num(6.0),
            ),
        )
        assertBounds(layout(stackParent(vCentered)), "child", 6.0, 40.0, 40.0, 20.0)
    }

    @Test
    fun `sibling anchor targets fall back to alignment`() {
        val child = fixed(
            "child",
            40.0,
            20.0,
            anchors("left" to PropValue.Str("header.right")),
        )
        assertBounds(layout(stackParent(child)), "child", 0.0, 0.0, 40.0, 20.0)
    }

    @Test
    fun `anchored extent does not inflate a fixed size`() {
        // Declared size wins over the anchored extent, as it does over a
        // stretch minimum; the child sits at the start edge plus margin.
        val child = fixed(
            "child",
            80.0,
            20.0,
            anchors(
                "fill" to PropValue.Str("parent"),
                "margins" to PropValue.Num(16.0),
            ),
        )
        assertBounds(layout(stackParent(child)), "child", 16.0, 16.0, 80.0, 20.0)
    }

    // -- QML Layout.alignment as align-self --------------------------------

    @Test
    fun `layout alignment centers in a stack and alignSelf wins over it`() {
        val centered = fixed(
            "child",
            40.0,
            20.0,
            mapOf("layoutAlignment" to PropValue.EnumVal("Qt", "AlignCenter")),
        )
        assertBounds(layout(stackParent(centered)), "child", 80.0, 40.0, 40.0, 20.0)

        val combined = fixed(
            "child",
            40.0,
            20.0,
            mapOf(
                "layoutAlignmentExpression" to
                    PropValue.Str("Qt.AlignRight | Qt.AlignBottom"),
            ),
        )
        assertBounds(layout(stackParent(combined)), "child", 160.0, 80.0, 40.0, 20.0)

        val overridden = fixed(
            "child",
            40.0,
            20.0,
            mapOf(
                "alignSelf" to PropValue.Str("top-start"),
                "layoutAlignment" to PropValue.EnumVal("Qt", "AlignCenter"),
            ),
        )
        assertBounds(layout(stackParent(overridden)), "child", 0.0, 0.0, 40.0, 20.0)
    }

    @Test
    fun `layout alignment aligns the cross axis in row and column`() {
        val row = node(
            NodeKinds.Row,
            style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
            children = listOf(
                fixed(
                    "centered",
                    40.0,
                    20.0,
                    mapOf("layoutAlignment" to PropValue.EnumVal("Qt", "AlignVCenter")),
                ),
                fixed(
                    "bottom",
                    40.0,
                    20.0,
                    mapOf("layoutAlignment" to PropValue.EnumVal("Qt", "AlignBottom")),
                ),
            ),
        )
        val placedRow = layout(row)
        assertBounds(placedRow, "centered", 0.0, 40.0, 40.0, 20.0)
        assertBounds(placedRow, "bottom", 40.0, 80.0, 40.0, 20.0)

        val column = node(
            NodeKinds.Column,
            style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
            children = listOf(
                fixed(
                    "centered",
                    40.0,
                    20.0,
                    mapOf("layoutAlignment" to PropValue.EnumVal("Qt", "AlignHCenter")),
                ),
            ),
        )
        assertBounds(layout(column), "centered", 80.0, 0.0, 40.0, 20.0)
    }

    @Test
    fun `layout alignment opts a grid item out of cell stretch`() {
        val grid = node(
            NodeKinds.Grid,
            props = mapOf("columns" to PropValue.Num(2.0)),
            style = Style(width = SizeSpec.Fixed(200.0)),
            children = listOf(
                fixed(
                    "centered",
                    40.0,
                    20.0,
                    mapOf("layoutAlignment" to PropValue.EnumVal("Qt", "AlignHCenter")),
                ),
                node(NodeKinds.Box, id = "stretched"),
            ),
        )
        val placed = layout(grid)
        assertBounds(placed, "centered", 30.0, 0.0, 40.0, 20.0)
        assertBounds(placed, "stretched", 100.0, 0.0, 100.0, 0.0)
    }
}

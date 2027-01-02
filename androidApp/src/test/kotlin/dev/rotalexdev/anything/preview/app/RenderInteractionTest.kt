package dev.rotalexdev.anything.preview.app

import androidx.compose.ui.input.pointer.PointerIcon
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.render.Affine
import dev.rotalexdev.anything.preview.unified.render.Point
import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RenderInteractionTest {
    private fun evaluate(source: String = SOURCE): IrOutcome.Success {
        val outcome = PreviewStudio().evaluateIr(StudioFrontend.Html, source)
        assertTrue(outcome is IrOutcome.Success, outcome.dump)
        return outcome as IrOutcome.Success
    }

    private fun IrOutcome.Success.region(id: String): InteractionRegion = interaction.single { it.nodeId == id }

    @Test
    fun `pointer-events none falls through and a child re-enables hit testing`() {
        val outcome = evaluate()
        val ghost = outcome.region("ghost")
        assertEquals("None", ghost.pointerEvents)
        assertFalse(ghost.hittable)

        // Center of the none region, below its re-enabled child: the
        // hit is whatever paints underneath, never the ghost itself.
        val belowChildY = ghost.bounds.bottom - 5.0
        val hit = hitRegion(outcome.interaction, ghost.bounds.centerX, belowChildY)
        assertNotEquals("ghost", hit?.nodeId)

        val child = outcome.region("ghostchild")
        assertEquals("Auto", child.pointerEvents)
        assertEquals(
            "ghostchild",
            hitRegion(outcome.interaction, child.bounds.centerX, child.bounds.centerY)?.nodeId,
        )
    }

    @Test
    fun `cursor inherits and maps to the nearest common pointer icon`() {
        val outcome = evaluate()
        val under = outcome.region("under")
        assertEquals("Pointer", under.cursor)
        assertEquals(PointerIcon.Hand, cursorPointerIcon(under.cursor))
        assertEquals(PointerIcon.Text, cursorPointerIcon("Text"))
        assertEquals(PointerIcon.Crosshair, cursorPointerIcon("Crosshair"))
        // No common Compose equivalent: declared fallback, not a claim.
        assertEquals(PointerIcon.Default, cursorPointerIcon("NotAllowed"))
        assertEquals(PointerIcon.Default, cursorPointerIcon("Auto"))
    }

    @Test
    fun `user-select none text never joins a selection`() {
        val outcome = evaluate()
        assertEquals("None", outcome.region("nosel").userSelect)
        val text = selectedText(outcome.interaction, Bounds(0.0, 0.0, 360.0, 640.0))
        assertTrue(text.contains("seleccionable"), text)
        assertFalse(text.contains("no seleccionable"), text)
    }

    @Test
    fun `resize needs non-visible overflow and re-renders at the dragged size`() {
        val studio = PreviewStudio()
        val outcome = studio.evaluateIr(StudioFrontend.Html, SOURCE) as IrOutcome.Success
        val box = outcome.region("box")
        assertTrue(box.resizable, box.toString())
        assertTrue(box.resizeHorizontal && box.resizeVertical)
        assertEquals(
            "box",
            resizeHandleRegion(outcome.interaction, box.bounds.right - 2.0, box.bounds.bottom - 2.0)?.nodeId,
        )
        // Same keyword without the overflow gate: no handle, as in a browser.
        assertFalse(outcome.region("nogate").resizable)

        val resized = studio.resizeIrNode(outcome, box, widthDp = 180.0, heightDp = 110.0)
        val newBox = resized.region("box")
        assertTrue(abs(newBox.bounds.width - 180.0) < 1.0, newBox.bounds.toString())
        assertTrue(abs(newBox.bounds.height - 110.0) < 1.0, newBox.bounds.toString())
    }

    @Test
    fun `translated region hits where it paints, not where it laid out`() {
        val outcome = evaluate(TRANSFORM_SOURCE)
        val moved = outcome.region("moved")
        assertEquals(150.0, moved.transform.tx, 1e-9)
        assertEquals(20.0, moved.transform.ty, 1e-9)
        val paintedCenter = moved.transform.apply(Point(moved.bounds.centerX, moved.bounds.centerY))
        assertEquals("moved", hitRegion(outcome.interaction, paintedCenter.x, paintedCenter.y)?.nodeId)
        assertNotEquals(
            "moved",
            hitRegion(outcome.interaction, moved.bounds.centerX, moved.bounds.centerY)?.nodeId,
        )
    }

    @Test
    fun `rotated region hits its painted quad, not its layout corners`() {
        val outcome = evaluate(TRANSFORM_SOURCE)
        val spun = outcome.region("spun")
        // A point near the layout top-left corner paints above the
        // layout box after rotate(90deg) around the center; it must
        // hit there, and the layout corner itself must not.
        val painted = spun.transform.apply(Point(spun.bounds.x + 2.0, spun.bounds.y + 2.0))
        assertTrue(painted.y < spun.bounds.y, painted.toString())
        // The text child paints (and hits) above the spun box itself.
        val hit = hitRegion(outcome.interaction, painted.x, painted.y)
        assertTrue(hit != null && hit.path.take(spun.path.size) == spun.path, hit.toString())
        assertNotEquals(
            "spun",
            hitRegion(outcome.interaction, spun.bounds.x + 2.0, spun.bounds.y + 2.0)?.nodeId,
        )
    }

    @Test
    fun `child inherits the accumulated ancestor transform`() {
        val outcome = evaluate(TRANSFORM_SOURCE)
        val parent = outcome.region("parent")
        val kid = outcome.region("kid")
        // The kid declares no transform; its region transform is the
        // parent's, composed down the tree.
        assertEquals(parent.transform, kid.transform)
        val paintedCenter = kid.transform.apply(Point(kid.bounds.centerX, kid.bounds.centerY))
        assertEquals("kid", hitRegion(outcome.interaction, paintedCenter.x, paintedCenter.y)?.nodeId)
        assertNotEquals(
            "kid",
            hitRegion(outcome.interaction, kid.bounds.centerX, kid.bounds.centerY)?.nodeId,
        )
    }

    @Test
    fun `singular transform is not hittable and its text never selects`() {
        val outcome = evaluate(TRANSFORM_SOURCE)
        val flat = outcome.region("flat")
        assertNull(flat.inverseTransform)
        assertFalse(flat.hittable)
        assertNotEquals(
            "flat",
            hitRegion(outcome.interaction, flat.bounds.centerX, flat.bounds.centerY)?.nodeId,
        )
        // The whole subtree collapses with it.
        assertFalse(outcome.region("flattext").hittable)
        val text = selectedText(outcome.interaction, Bounds(0.0, 0.0, 360.0, 640.0))
        assertFalse(text.contains("invisible"), text)
        assertTrue(text.contains("texto movido"), text)
    }

    @Test
    fun `selection tests the painted position of transformed text`() {
        val outcome = evaluate(TRANSFORM_SOURCE)
        val movedText = outcome.interaction.single { it.text == "texto movido" }
        val painted = movedText.paintedBounds
        val paintedSelection = Bounds(painted.x + 1.0, painted.y + 1.0, 20.0, painted.height - 2.0)
        assertTrue(
            selectedRegions(outcome.interaction, paintedSelection).contains(movedText),
        )
        // A rect over the untransformed layout position selects
        // nothing of it: the glyphs paint 200dp to the right.
        val layoutSelection = Bounds(
            movedText.bounds.x + 1.0,
            movedText.bounds.y + 1.0,
            20.0,
            movedText.bounds.height - 2.0,
        )
        assertFalse(
            selectedRegions(outcome.interaction, layoutSelection).contains(movedText),
        )
    }

    @Test
    fun `selection over only the hull of a rotated region does not select it`() {
        // rotate(45deg) around the center: the painted quad is a
        // diamond-ish parallelogram inside its axis-aligned hull, so
        // a selection in a hull corner touches the hull, not the quad.
        val rotated = InteractionRegion(
            path = listOf(0),
            nodeId = "rotated",
            kindId = "text",
            bounds = Bounds(0.0, 0.0, 100.0, 40.0),
            pointerEvents = "Auto",
            userSelect = "Auto",
            cursor = "Auto",
            resize = "None",
            text = "girado",
            transform = Affine.rotate(45.0, Point(50.0, 20.0)),
        )
        val hull = rotated.paintedBounds
        val hullCorner = Bounds(hull.x + 1.0, hull.y + 1.0, 6.0, 6.0)
        assertTrue(selectedRegions(listOf(rotated), hullCorner).isEmpty())
        assertEquals(1, selectedRegions(listOf(rotated), Bounds(45.0, 15.0, 10.0, 10.0)).size)
    }

    @Test
    fun `resize handle follows the painted corner`() {
        val outcome = evaluate(TRANSFORM_SOURCE)
        val grip = outcome.region("grip")
        assertTrue(grip.resizable, grip.toString())
        val paintedCorner = grip.transform.apply(Point(grip.bounds.right - 2.0, grip.bounds.bottom - 2.0))
        assertEquals(
            "grip",
            resizeHandleRegion(outcome.interaction, paintedCorner.x, paintedCorner.y)?.nodeId,
        )
        assertNotEquals(
            "grip",
            resizeHandleRegion(
                outcome.interaction,
                grip.bounds.right - 2.0,
                grip.bounds.bottom - 2.0,
            )?.nodeId,
        )
    }

    private companion object {
        val TRANSFORM_SOURCE = """
            <div id="root" style="width:320px">
              <div id="moved" style="width:100px;height:60px;transform:translate(150px,20px)">movido</div>
              <div id="spun" style="width:100px;height:40px;transform:rotate(90deg)">girado</div>
              <div id="parent" style="width:200px;height:100px;transform:translate(0px,300px)">
                <div id="kid" style="width:50px;height:50px">hijo</div>
              </div>
              <div id="flat" style="width:100px;height:60px;transform:scale(0)">
                <p id="flattext">invisible</p>
              </div>
              <p id="selmoved" style="transform:translate(200px,0px)">texto movido</p>
              <div id="grip"
                   style="width:100px;height:60px;resize:both;overflow:hidden;transform:translate(180px,0px)">grip</div>
            </div>
        """.trimIndent()

        val SOURCE = """
            <div id="root" style="width:320px">
              <div id="under" style="height:80px;cursor:pointer">debajo</div>
              <div id="ghost" style="height:80px;pointer-events:none;cursor:text">
                <div id="ghostchild" style="height:40px;pointer-events:auto">hijo</div>
              </div>
              <p id="sel" style="user-select:text">seleccionable</p>
              <p id="nosel" style="user-select:none">no seleccionable</p>
              <div id="box" style="width:100px;height:60px;resize:both;overflow:hidden">caja</div>
              <div id="nogate" style="width:100px;height:40px;resize:both">sin gate</div>
            </div>
        """.trimIndent()
    }
}

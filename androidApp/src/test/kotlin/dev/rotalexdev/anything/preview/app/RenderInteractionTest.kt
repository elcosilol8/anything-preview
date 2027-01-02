package dev.rotalexdev.anything.preview.app

import androidx.compose.ui.input.pointer.PointerIcon
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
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

    private companion object {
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

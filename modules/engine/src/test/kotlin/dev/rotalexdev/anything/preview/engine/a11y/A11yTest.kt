package dev.rotalexdev.anything.preview.engine.a11y

import dev.rotalexdev.anything.preview.engine.paint.ArgbColor
import dev.rotalexdev.anything.preview.engine.paint.Rect
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class A11yTest {
    private fun screen(): SemanticsNode = semantics("root") {
        role = Role.CONTAINER
        bounds = Rect(0f, 0f, 360f, 640f)
        child("title") {
            role = Role.HEADING
            label = "Settings"
            heading = true
            bounds = Rect(16f, 16f, 200f, 48f)
        }
        child("wifi") {
            role = Role.SWITCH
            label = "Wi-Fi"
            bounds = Rect(16f, 64f, 344f, 112f)
            toggleable(checked = true)
        }
        child("name") {
            label = "Name"
            bounds = Rect(16f, 128f, 344f, 184f)
            editable("Jessica")
        }
        child("save") {
            label = "Save"
            bounds = Rect(16f, 200f, 344f, 248f)
            clickable()
        }
        child("cancel") {
            label = "Cancel"
            bounds = Rect(16f, 264f, 344f, 312f)
            clickable()
        }
    }

    @Test
    fun `talkback order follows reading order and announces`() {
        val order = TalkBackOrder(screen())
        assertEquals(listOf("title", "wifi", "name", "save", "cancel"), order.stops.map { it.id })
        val wifi = order.stops[1]
        assertEquals("Wi-Fi, switch, on, double tap to activate", order.announcement(wifi))
        assertEquals(listOf("title"), order.headings().map { it.id })
        assertEquals("save", order.next("name")?.id)
        assertEquals("title", order.next("cancel", wrap = true)?.id)
        assertNull(order.next("cancel"))
    }

    @Test
    fun `traversal index wins and rtl mirrors rows`() {
        val row = semantics("root") {
            child("left") {
                label = "Left"
                bounds = Rect(0f, 0f, 100f, 48f)
                clickable()
            }
            child("right") {
                label = "Right"
                bounds = Rect(200f, 0f, 300f, 48f)
                clickable()
            }
            child("first") {
                label = "First"
                bounds = Rect(0f, 100f, 100f, 148f)
                traversalIndex = -1f
                clickable()
            }
        }
        assertEquals(
            listOf("first", "left", "right"),
            TalkBackOrder(row).stops.map { it.id },
        )
        assertEquals(
            listOf("first", "right", "left"),
            TalkBackOrder(row, rtl = true).stops.map { it.id },
        )
    }

    @Test
    fun `merged descendants collapse into one stop`() {
        val card = semantics("root") {
            child("card") {
                mergeDescendants = true
                bounds = Rect(0f, 0f, 360f, 120f)
                child("cardTitle") {
                    label = "Profile"
                    bounds = Rect(16f, 16f, 200f, 40f)
                }
                child("cardSub") {
                    label = "Jessica"
                    bounds = Rect(16f, 48f, 200f, 72f)
                }
                clickable()
            }
        }
        val order = TalkBackOrder(card)
        assertEquals(1, order.stops.size)
        assertEquals("Profile, Jessica", order.stops[0].accessibleName)
    }

    @Test
    fun `simulator click toggles switch and logs events`() {
        val sim = InteractionSimulator(screen())
        assertTrue(sim.click("wifi").isOk)
        assertEquals(false, sim.node("wifi")?.state?.checked)
        assertTrue(sim.events.any { it is SimEvent.Toggled && !it.checked })
        assertTrue(sim.click("wifi").isOk)
        assertEquals(true, sim.node("wifi")?.state?.checked)
        assertEquals("wifi", sim.focusedId)
    }

    @Test
    fun `simulator rejects invalid actions with reasons`() {
        val sim = InteractionSimulator(screen())
        val result = sim.click("title")
        assertFalse(result.isOk)
        assertTrue((result as SimResult.Rejected).reason.contains("CLICK"))
        assertFalse(sim.click("missing").isOk)
        assertFalse(sim.setText("save", "x").isOk)
        assertTrue(sim.events.any { it is SimEvent.Rejected })
    }

    @Test
    fun `simulator keyboard tab enter and typing`() {
        val sim = InteractionSimulator(screen())
        assertTrue(sim.key(Key.TAB).isOk)
        assertEquals("wifi", sim.focusedId)
        assertTrue(sim.key(Key.TAB).isOk)
        assertEquals("name", sim.focusedId)
        assertTrue(sim.typeText(" R.").isOk)
        assertEquals("Jessica R.", sim.node("name")?.text)
        assertTrue(sim.key(Key.BACKSPACE).isOk)
        assertEquals("Jessica R", sim.node("name")?.text)
        assertTrue(sim.key(Key.TAB).isOk)
        assertEquals("save", sim.focusedId)
        assertTrue(sim.key(Key.ENTER).isOk)
        assertTrue(sim.events.any { it is SimEvent.Clicked && it.nodeId == "save" })
        assertTrue(sim.key(Key.ESCAPE).isOk)
        assertNull(sim.focusedId)
    }

    @Test
    fun `simulator scroll clamps to content`() {
        val tree = semantics("root") {
            child("list") {
                bounds = Rect(0f, 0f, 360f, 400f)
                scrollable()
            }
        }.updateNode("list") { it.copy(contentHeight = 1000f) }
        val sim = InteractionSimulator(tree)
        assertTrue(sim.scrollForward("list").isOk)
        assertEquals(400f, sim.node("list")?.state?.scrollOffsetY)
        assertTrue(sim.scrollForward("list").isOk)
        assertEquals(600f, sim.node("list")?.state?.scrollOffsetY)
        assertTrue(sim.scrollBy("list", 0f, 500f).isOk)
        assertEquals(600f, sim.node("list")?.state?.scrollOffsetY)
        assertTrue(sim.scrollBackward("list").isOk)
        assertEquals(200f, sim.node("list")?.state?.scrollOffsetY)
    }

    @Test
    fun `simulator radio selection is exclusive`() {
        val tree = semantics("root") {
            child("a") {
                role = Role.RADIO_BUTTON
                label = "A"
                bounds = Rect(0f, 0f, 100f, 48f)
                clickable()
                state = NodeState(selected = true)
            }
            child("b") {
                role = Role.RADIO_BUTTON
                label = "B"
                bounds = Rect(0f, 48f, 100f, 96f)
                clickable()
            }
        }
        val sim = InteractionSimulator(tree)
        assertTrue(sim.click("b").isOk)
        assertEquals(false, sim.node("a")?.state?.selected)
        assertEquals(true, sim.node("b")?.state?.selected)
    }

    @Test
    fun `slider arrows adjust progress`() {
        val tree = semantics("root") {
            child("volume") {
                role = Role.SLIDER
                label = "Volume"
                bounds = Rect(0f, 0f, 300f, 48f)
                focusable = true
                action(SemanticsAction.SET_PROGRESS)
                state = NodeState(progress = 0.5f)
            }
        }
        val sim = InteractionSimulator(tree)
        assertTrue(sim.focus("volume").isOk)
        assertTrue(sim.key(Key.ARROW_RIGHT).isOk)
        assertEquals(0.6f, sim.node("volume")?.state?.progress ?: 0f, 0.001f)
        assertTrue(sim.key(Key.ARROW_LEFT).isOk)
        assertEquals(0.5f, sim.node("volume")?.state?.progress ?: 0f, 0.001f)
    }

    @Test
    fun `audit catches missing label small target and contrast`() {
        val tree = semantics("root") {
            child("iconBtn") {
                bounds = Rect(0f, 0f, 24f, 24f)
                clickable()
            }
            child("faint") {
                role = Role.TEXT
                label = "Faint"
                bounds = Rect(0f, 40f, 200f, 64f)
            }
        }.updateNode("faint") {
            it.copy(foreground = ArgbColor.rgb(200, 200, 200), background = ArgbColor.WHITE)
        }
        val report = auditSemantics(tree, density = 1f)
        assertFalse(report.passed)
        assertTrue(report.errors.any { it.rule == "missing-label" })
        assertTrue(report.warnings.any { it.rule == "touch-target" })
        assertTrue(report.warnings.any { it.rule == "contrast" })
        val clean = auditSemantics(screen(), density = 1f)
        assertTrue(clean.passed, clean.render())
    }

    @Test
    fun `export dump json and diff`() {
        val tree = screen()
        assertTrue(tree.dump().contains("SWITCH id=wifi"))
        val json = tree.toJson()
        assertTrue(json.contains("\"role\":\"SWITCH\""))
        assertTrue(json.contains("\"checked\":true"))
        val changed = tree.updateNode("wifi") {
            it.copy(state = it.state.copy(checked = false))
        }
        val diffs = diffSemantics(tree, changed)
        assertEquals(1, diffs.size)
        val change = diffs[0] as SemanticsDiff.Changed
        assertEquals("checked", change.field)
        assertEquals("true", change.before)
        assertEquals("false", change.after)
    }

    @Test
    fun `validation catches duplicate ids`() {
        val tree = semantics("root") {
            child("dup") { label = "One" }
            child("dup") { label = "Two" }
        }
        assertTrue(validateSemantics(tree).any { it.message.contains("duplicate") })
    }
}

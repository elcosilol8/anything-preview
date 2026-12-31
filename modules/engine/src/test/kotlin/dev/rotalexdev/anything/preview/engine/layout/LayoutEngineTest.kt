package dev.rotalexdev.anything.preview.engine.layout

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LayoutEngineTest {
    private fun assertBounds(
        solution: LayoutSolution,
        id: String,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
    ) {
        val bounds = solution[id]
        assertNotNull(bounds, "missing $id")
        assertEquals(left, bounds!!.left, 0.5f, "$id left")
        assertEquals(top, bounds.top, 0.5f, "$id top")
        assertEquals(width, bounds.width, 0.5f, "$id width")
        assertEquals(height, bounds.height, 0.5f, "$id height")
    }

    @Test
    fun `centered with bias`() {
        val set = constraintSet {
            widget("box") {
                width = Dimension.Fixed(100f)
                height = Dimension.Fixed(50f)
                horizontalBias = 0.25f
                startToStartOf(ConstraintSet.PARENT)
                endToEndOf(ConstraintSet.PARENT)
                topToTopOf(ConstraintSet.PARENT)
            }
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        assertBounds(solution, "box", 75f, 0f, 100f, 50f)
        assertTrue(solution.unsatisfied.isEmpty(), solution.unsatisfied.toString())
    }

    @Test
    fun `match constraint fills between connections with margins`() {
        val set = constraintSet {
            widget("a") {
                width = Dimension.Fixed(50f)
                height = Dimension.Fixed(50f)
                startToStartOf(ConstraintSet.PARENT, marginDp = 16f)
                topToTopOf(ConstraintSet.PARENT, marginDp = 16f)
            }
            widget("b") {
                width = Dimension.MatchConstraint
                height = Dimension.Fixed(50f)
                startToEndOf("a", marginDp = 8f)
                endToEndOf(ConstraintSet.PARENT, marginDp = 16f)
                topToTopOf("a")
            }
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        assertBounds(solution, "a", 16f, 16f, 50f, 50f)
        assertBounds(solution, "b", 74f, 16f, 310f, 50f)
    }

    @Test
    fun `percent and ratio dimensions`() {
        val set = constraintSet {
            widget("hero") {
                width = Dimension.Percent(0.5f)
                height = Dimension.MatchConstraint
                dimensionRatio = WidgetSpec.parseRatio("16:9")
                startToStartOf(ConstraintSet.PARENT)
                topToTopOf(ConstraintSet.PARENT)
            }
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        assertBounds(solution, "hero", 0f, 0f, 200f, 112.5f)
    }

    @Test
    fun `guideline percent and barrier over widgets`() {
        val set = constraintSet {
            guideline("guide", GuidelineOrientation.VERTICAL, percent = 0.25f)
            widget("label") {
                width = Dimension.Wrap
                intrinsicWidthDp = 80f
                height = Dimension.Fixed(20f)
                startToStartOf(ConstraintSet.PARENT)
                topToTopOf(ConstraintSet.PARENT)
            }
            widget("value") {
                width = Dimension.Wrap
                intrinsicWidthDp = 120f
                height = Dimension.Fixed(20f)
                startToStartOf(ConstraintSet.PARENT)
                topToBottomOf("label")
            }
            barrier("endBarrier", BarrierDirection.END, listOf("label", "value"))
            widget("button") {
                width = Dimension.Fixed(60f)
                height = Dimension.Fixed(20f)
                startToEndOf("endBarrier", marginDp = 8f)
                topToTopOf(ConstraintSet.PARENT)
            }
            widget("side") {
                width = Dimension.Fixed(40f)
                height = Dimension.Fixed(20f)
                startToStartOf("guide")
                topToBottomOf("value")
            }
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        assertEquals(100f, solution.guidelinePositions["guide"] ?: -1f, 0.5f)
        assertEquals(120f, solution.barrierPositions["endBarrier"] ?: -1f, 0.5f)
        assertBounds(solution, "button", 128f, 0f, 60f, 20f)
        assertBounds(solution, "side", 100f, 40f, 40f, 20f)
    }

    @Test
    fun `gone widget collapses and gone margin applies`() {
        val set = constraintSet {
            widget("icon") {
                width = Dimension.Fixed(24f)
                height = Dimension.Fixed(24f)
                visibility = Visibility.GONE
                startToStartOf(ConstraintSet.PARENT, marginDp = 16f)
                topToTopOf(ConstraintSet.PARENT)
            }
            widget("text") {
                width = Dimension.Fixed(100f)
                height = Dimension.Fixed(24f)
                startToEndOf("icon", marginDp = 8f, goneMarginDp = 16f)
                topToTopOf(ConstraintSet.PARENT)
            }
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        assertEquals(0f, solution["icon"]!!.width, 0.5f)
        assertBounds(solution, "text", 32f, 0f, 100f, 24f)
    }

    @Test
    fun `spread chain distributes gaps`() {
        val set = constraintSet {
            for (id in listOf("a", "b", "c")) {
                widget(id) {
                    width = Dimension.Fixed(50f)
                    height = Dimension.Fixed(50f)
                    topToTopOf(ConstraintSet.PARENT)
                }
            }
            chain(listOf("a", "b", "c"), horizontal = true, style = ChainStyle.SPREAD)
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        // Free space 250 over 4 gaps = 62.5 each.
        assertBounds(solution, "a", 62.5f, 0f, 50f, 50f)
        assertBounds(solution, "b", 175f, 0f, 50f, 50f)
        assertBounds(solution, "c", 287.5f, 0f, 50f, 50f)
    }

    @Test
    fun `packed chain with bias and spread inside`() {
        val packed = constraintSet {
            for (id in listOf("a", "b")) {
                widget(id) {
                    width = Dimension.Fixed(50f)
                    height = Dimension.Fixed(50f)
                    topToTopOf(ConstraintSet.PARENT)
                }
            }
            chain(listOf("a", "b"), horizontal = true, style = ChainStyle.PACKED, bias = 0f)
        }
        val packedSolution = ConstraintEngine().solve(packed, 400f, 800f)
        assertBounds(packedSolution, "a", 0f, 0f, 50f, 50f)
        assertBounds(packedSolution, "b", 50f, 0f, 50f, 50f)

        val inside = constraintSet {
            for (id in listOf("a", "b", "c")) {
                widget(id) {
                    width = Dimension.Fixed(50f)
                    height = Dimension.Fixed(50f)
                    topToTopOf(ConstraintSet.PARENT)
                }
            }
            chain(listOf("a", "b", "c"), horizontal = true, style = ChainStyle.SPREAD_INSIDE)
        }
        val insideSolution = ConstraintEngine().solve(inside, 400f, 800f)
        assertBounds(insideSolution, "a", 0f, 0f, 50f, 50f)
        assertBounds(insideSolution, "b", 175f, 0f, 50f, 50f)
        assertBounds(insideSolution, "c", 350f, 0f, 50f, 50f)
    }

    @Test
    fun `weighted chain shares remaining space`() {
        val set = constraintSet {
            widget("a") {
                width = Dimension.MatchConstraint
                height = Dimension.Fixed(50f)
                horizontalWeight = 1f
                topToTopOf(ConstraintSet.PARENT)
            }
            widget("b") {
                width = Dimension.MatchConstraint
                height = Dimension.Fixed(50f)
                horizontalWeight = 3f
                topToTopOf(ConstraintSet.PARENT)
            }
            chain(listOf("a", "b"), horizontal = true, style = ChainStyle.SPREAD)
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        assertEquals(100f, solution["a"]!!.width, 1f)
        assertEquals(300f, solution["b"]!!.width, 1f)
        assertEquals(100f, solution["b"]!!.left, 1f)
    }

    @Test
    fun `auto detected chain from mutual connections`() {
        val set = constraintSet {
            widget("a") {
                width = Dimension.Fixed(50f)
                height = Dimension.Fixed(50f)
                startToStartOf(ConstraintSet.PARENT)
                endToStartOf("b")
                topToTopOf(ConstraintSet.PARENT)
            }
            widget("b") {
                width = Dimension.Fixed(50f)
                height = Dimension.Fixed(50f)
                startToEndOf("a")
                endToEndOf(ConstraintSet.PARENT)
                topToTopOf(ConstraintSet.PARENT)
            }
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        // Spread chain of two: gaps of 100.
        assertBounds(solution, "a", 100f, 0f, 50f, 50f)
        assertBounds(solution, "b", 250f, 0f, 50f, 50f)
    }

    @Test
    fun `rtl start and end flip`() {
        val set = constraintSet {
            widget("box") {
                width = Dimension.Fixed(100f)
                height = Dimension.Fixed(50f)
                startToStartOf(ConstraintSet.PARENT, marginDp = 16f)
                topToTopOf(ConstraintSet.PARENT)
            }
        }
        val ltr = ConstraintEngine(rtl = false).solve(set, 400f, 800f)
        val rtl = ConstraintEngine(rtl = true).solve(set, 400f, 800f)
        assertEquals(16f, ltr["box"]!!.left, 0.5f)
        assertEquals(284f, rtl["box"]!!.left, 0.5f)
    }

    @Test
    fun `baseline alignment and min max match constraint`() {
        val set = constraintSet {
            widget("big") {
                width = Dimension.Fixed(80f)
                height = Dimension.Fixed(40f)
                baselineOffsetDp = 30f
                startToStartOf(ConstraintSet.PARENT)
                topToTopOf(ConstraintSet.PARENT)
            }
            widget("small") {
                width = Dimension.Fixed(60f)
                height = Dimension.Fixed(20f)
                baselineOffsetDp = 15f
                startToEndOf("big")
                baselineToBaselineOf("big")
            }
            widget("capped") {
                width = Dimension.MatchConstraint
                maxWidthDp = 120f
                height = Dimension.Fixed(10f)
                startToStartOf(ConstraintSet.PARENT)
                endToEndOf(ConstraintSet.PARENT)
                topToBottomOf("big")
            }
        }
        val solution = ConstraintEngine().solve(set, 400f, 800f)
        assertEquals(15f, solution["small"]!!.top, 0.5f)
        assertEquals(120f, solution["capped"]!!.width, 0.5f)
    }

    @Test
    fun `weighted solver respects strength order`() {
        val solver = WeightedSolver(1)
        val x = LinExpr.variable(0)
        solver.addEq(x - 10.0, Strength.WEAK, "weak")
        solver.addEq(x - 20.0, Strength.STRONG, "strong")
        solver.addGe(x - 15.0, Strength.REQUIRED, "required")
        val result = solver.solve()
        assertEquals(20.0, result.value(0), 0.01)
        assertTrue(result.unsatisfiedRequired.isEmpty())
    }

    @Test
    fun `relative layout rules and cycles`() {
        val children = listOf(
            RelativeChild(
                id = "title",
                widthDp = 200f,
                heightDp = 24f,
                rules = mapOf(
                    RelativeRule.ALIGN_PARENT_TOP to null,
                    RelativeRule.CENTER_HORIZONTAL to null,
                ),
                marginTopDp = 16f,
            ),
            RelativeChild(
                id = "icon",
                widthDp = 24f,
                heightDp = 24f,
                rules = mapOf(
                    RelativeRule.BELOW to "title",
                    RelativeRule.ALIGN_LEFT to "title",
                ),
                marginTopDp = 8f,
            ),
            RelativeChild(
                id = "label",
                widthDp = 100f,
                heightDp = 24f,
                rules = mapOf(
                    RelativeRule.RIGHT_OF to "icon",
                    RelativeRule.ALIGN_TOP to "icon",
                ),
                marginLeftDp = 8f,
            ),
        )
        val solution = RelativeLayoutEngine().solve(children, 400f, 800f)
        assertEquals(100f, solution.bounds["title"]!!.left, 0.5f)
        assertEquals(16f, solution.bounds["title"]!!.top, 0.5f)
        assertEquals(100f, solution.bounds["icon"]!!.left, 0.5f)
        assertEquals(48f, solution.bounds["icon"]!!.top, 0.5f)
        assertEquals(132f, solution.bounds["label"]!!.left, 0.5f)
        assertTrue(solution.cycles.isEmpty())

        val cyclic = listOf(
            RelativeChild("a", 10f, 10f, rules = mapOf(RelativeRule.RIGHT_OF to "b")),
            RelativeChild("b", 10f, 10f, rules = mapOf(RelativeRule.RIGHT_OF to "a")),
        )
        val cyclicSolution = RelativeLayoutEngine().solve(cyclic, 400f, 800f)
        assertEquals(1, cyclicSolution.cycles.size)
        assertEquals(setOf("a", "b"), cyclicSolution.cycles[0].toSet())
    }

    @Test
    fun `app bar collapse snap and scroll consumption`() {
        val behavior = AppBarBehavior(
            listOf(
                AppBarChild(
                    "toolbar",
                    heightDp = 56f,
                    minHeightDp = 56f,
                    scrollFlags = setOf(
                        ScrollFlag.SCROLL,
                        ScrollFlag.ENTER_ALWAYS,
                        ScrollFlag.SNAP,
                    ),
                ),
                AppBarChild(
                    "tabs",
                    heightDp = 48f,
                    scrollFlags = emptySet(),
                ),
            ),
        )
        assertEquals(56f, behavior.totalScrollRangeDp, 0.01f)
        assertEquals(-28f, behavior.offsetFor(28f).offsetDp, 0.01f)
        assertEquals(0.5f, behavior.offsetFor(28f).collapsedFraction, 0.01f)
        assertEquals(-56f, behavior.offsetFor(500f).offsetDp, 0.01f)
        assertEquals(0f, behavior.snapTarget(-20f), 0.01f)
        assertEquals(-56f, behavior.snapTarget(-40f), 0.01f)
        val (offset, unconsumed) = behavior.onScroll(0f, dyDp = 80f, contentScrolledDp = 0f)
        assertEquals(-56f, offset, 0.01f)
        assertEquals(24f, unconsumed, 0.01f)
    }

    @Test
    fun `bottom sheet states drag and settle`() {
        val sheet = BottomSheetBehavior(
            parentHeightDp = 800f,
            sheetHeightDp = 600f,
            peekHeightDp = 200f,
            hideable = true,
            fitToContents = false,
        )
        assertEquals(600f, sheet.offsetFor(BottomSheetState.COLLAPSED), 0.01f)
        assertEquals(400f, sheet.offsetFor(BottomSheetState.HALF_EXPANDED), 0.01f)
        assertEquals(0f, sheet.slideOffset(600f), 0.01f)
        assertEquals(1f, sheet.slideOffset(0f), 0.01f)
        assertEquals(-1f, sheet.slideOffset(800f), 0.01f)
        assertEquals(
            BottomSheetState.HIDDEN,
            sheet.settleTarget(currentOffsetDp = 720f, velocityYDpPerSec = 0f),
        )
        assertEquals(
            BottomSheetState.COLLAPSED,
            sheet.settleTarget(currentOffsetDp = 640f, velocityYDpPerSec = 0f),
        )
        assertEquals(
            BottomSheetState.HALF_EXPANDED,
            sheet.settleTarget(currentOffsetDp = 500f, velocityYDpPerSec = -900f),
        )
        assertEquals(800f, sheet.clampDrag(900f), 0.01f)
    }

    @Test
    fun `fab dodge and hide`() {
        val fab = WidgetBounds("fab", 320f, 700f, 56f, 56f, Visibility.VISIBLE)
        val snackbar = WidgetBounds("snack", 0f, 744f, 400f, 56f, Visibility.VISIBLE)
        val dodged = AnchorBehavior.dodgeSnackbar(fab, snackbar)
        assertEquals(688f, dodged.top, 0.01f)
        assertEquals(fab, AnchorBehavior.dodgeSnackbar(fab, null))
        val behavior = FabHideBehavior(hideThresholdDp = 24f)
        assertTrue(behavior.onScroll(10f).visible)
        assertTrue(!behavior.onScroll(20f).visible)
        assertTrue(behavior.onScroll(-40f).visible)
    }

    @Test
    fun `motion layout interpolates bounds and keyframes`() {
        val start = constraintSet {
            widget("box") {
                width = Dimension.Fixed(50f)
                height = Dimension.Fixed(50f)
                startToStartOf(ConstraintSet.PARENT)
                topToTopOf(ConstraintSet.PARENT)
            }
        }
        val end = constraintSet {
            widget("box") {
                width = Dimension.Fixed(100f)
                height = Dimension.Fixed(100f)
                endToEndOf(ConstraintSet.PARENT)
                bottomToBottomOf(ConstraintSet.PARENT)
            }
        }
        val engine = MotionLayoutEngine(
            start,
            end,
            MotionTransition(
                durationMs = 1000,
                interpolator = dev.rotalexdev.anything.preview.engine.resources.Interpolator.LINEAR,
                attributeKeyframes = listOf(
                    AttributeKeyframe(
                        "box",
                        framePosition = 50,
                        attributes = MotionAttributes(alpha = 0.5f, rotationDegrees = 90f),
                    ),
                ),
                endAttributes = mapOf("box" to MotionAttributes(alpha = 1f, rotationDegrees = 180f)),
            ),
        )
        val atStart = engine.seek(0f, 400f, 400f)
        assertEquals(0f, atStart.bounds["box"]!!.left, 0.5f)
        val atMiddle = engine.seek(0.5f, 400f, 400f)
        assertEquals(150f, atMiddle.bounds["box"]!!.left, 0.5f)
        assertEquals(75f, atMiddle.bounds["box"]!!.width, 0.5f)
        assertEquals(0.5f, atMiddle.attributes["box"]!!.alpha, 0.01f)
        assertEquals(90f, atMiddle.attributes["box"]!!.rotationDegrees, 0.01f)
        val atEnd = engine.seekTime(1000, 400f, 400f)
        assertEquals(300f, atEnd.bounds["box"]!!.left, 0.5f)
        assertEquals(180f, atEnd.attributes["box"]!!.rotationDegrees, 0.01f)
        // Seeking backwards is exact.
        assertEquals(atMiddle.bounds, engine.seek(0.5f, 400f, 400f).bounds)
    }

    @Test
    fun `motion position keyframe bends the path`() {
        val start = constraintSet {
            widget("dot") {
                width = Dimension.Fixed(20f)
                height = Dimension.Fixed(20f)
                startToStartOf(ConstraintSet.PARENT)
                topToTopOf(ConstraintSet.PARENT)
            }
        }
        val end = constraintSet {
            widget("dot") {
                width = Dimension.Fixed(20f)
                height = Dimension.Fixed(20f)
                endToEndOf(ConstraintSet.PARENT)
                topToTopOf(ConstraintSet.PARENT)
            }
        }
        val engine = MotionLayoutEngine(
            start,
            end,
            MotionTransition(
                interpolator = dev.rotalexdev.anything.preview.engine.resources.Interpolator.LINEAR,
                positionKeyframes = listOf(
                    PositionKeyframe("dot", framePosition = 50, percentY = 0.5f),
                ),
            ),
        )
        val middle = engine.seek(0.5f, 400f, 400f)
        // Center Y pulled to 200 at the keyframe: top = 190.
        assertEquals(190f, middle.bounds["dot"]!!.top, 1f)
        val quarter = engine.seek(0.25f, 400f, 400f)
        assertTrue(quarter.bounds["dot"]!!.top > 0f)
        assertTrue(quarter.bounds["dot"]!!.top < 190f)
    }
}

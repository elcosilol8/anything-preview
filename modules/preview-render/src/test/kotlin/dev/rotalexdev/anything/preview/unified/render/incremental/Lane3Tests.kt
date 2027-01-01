package dev.rotalexdev.anything.preview.unified.render.incremental

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeAction
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Semantics
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.diff.DiffOp
import dev.rotalexdev.anything.preview.unified.ir.diff.DirtyKind
import dev.rotalexdev.anything.preview.unified.ir.diff.HashConfig
import dev.rotalexdev.anything.preview.unified.ir.diff.IrDiffer
import dev.rotalexdev.anything.preview.unified.ir.diff.NodePath
import dev.rotalexdev.anything.preview.unified.ir.diff.assignIdentities
import dev.rotalexdev.anything.preview.unified.ir.diff.canonicalSubtree
import dev.rotalexdev.anything.preview.unified.ir.diff.diffIr
import dev.rotalexdev.anything.preview.unified.ir.diff.subtreeHash
import dev.rotalexdev.anything.preview.unified.ir.propsOf
import dev.rotalexdev.anything.preview.unified.render.LayoutEngine
import dev.rotalexdev.anything.preview.unified.render.PaintCommand
import dev.rotalexdev.anything.preview.unified.render.Renderer
import java.io.File
import kotlin.random.Random

/** Standalone test main (no JUnit on the kotlinc classpath): exits non-zero on failure. */
private var checks = 0
private var failures = 0

private fun check(condition: Boolean, message: String) {
    checks++
    if (!condition) {
        failures++
        println("FAIL: $message")
    }
}

private fun <T> checkEq(expected: T, actual: T, message: String) {
    checks++
    if (expected != actual) {
        failures++
        println("FAIL: $message\n  expected: $expected\n  actual:   $actual")
    }
}

private fun text(id: String?, value: String, fontSize: Double = 14.0): UiNode = UiNode(
    kind = NodeKinds.Text,
    id = id,
    props = propsOf("text" to PropValue.Str(value), "fontSize" to PropValue.Num(fontSize)),
)

private fun column(id: String?, children: List<UiNode>): UiNode =
    UiNode(kind = NodeKinds.Column, id = id, children = children)

private fun row(id: String?, children: List<UiNode>): UiNode =
    UiNode(kind = NodeKinds.Row, id = id, children = children)

/** Structural equality modulo span/bounds: the diff contract. */
private fun sameModuloSpan(a: UiNode, b: UiNode): Boolean =
    canonicalSubtree(a, HashConfig.RENDER) == canonicalSubtree(b, HashConfig.RENDER)

private fun hashTests() {
    val a = column("root", listOf(text("t1", "Hola"), text("t2", "Mundo")))
    val b = column("root", listOf(text("t1", "Hola"), text("t2", "Mundo")))
    checkEq(a.subtreeHash(), b.subtreeHash(), "equal trees hash equal")
    val spanShifted = b.copy(
        children = b.children.map { it.copy(span = SourceSpan.point(9, 3)) },
        span = SourceSpan.point(1, 1),
        bounds = Bounds(0.0, 0.0, 10.0, 10.0),
    )
    checkEq(a.subtreeHash(), spanShifted.subtreeHash(), "span/bounds excluded from render hash")
    check(
        a.subtreeHash(HashConfig.EXACT) != spanShifted.subtreeHash(HashConfig.EXACT),
        "exact hash sees spans",
    )
    val edited = column("root", listOf(text("t1", "Hola!"), text("t2", "Mundo")))
    check(a.subtreeHash() != edited.subtreeHash(), "leaf edit changes root hash")
    checkEq(
        a.children[1].subtreeHash(),
        edited.children[1].subtreeHash(),
        "untouched sibling hash stable",
    )
    // Prop order must not matter.
    val p1 = UiNode(NodeKinds.Text, props = propsOf("text" to PropValue.Str("x"), "fontSize" to PropValue.Num(14.0)))
    val p2 = UiNode(NodeKinds.Text, props = propsOf("fontSize" to PropValue.Num(14.0), "text" to PropValue.Str("x")))
    checkEq(p1.subtreeHash(), p2.subtreeHash(), "prop order normalized")
    // Concatenation ambiguity: ("ab","c") vs ("a","bc") must differ.
    val amb1 = UiNode(NodeKinds.Text, id = "ab", props = propsOf("text" to PropValue.Str("c")))
    val amb2 = UiNode(NodeKinds.Text, id = "a", props = propsOf("text" to PropValue.Str("bc")))
    check(amb1.subtreeHash() != amb2.subtreeHash(), "length-prefixing prevents ambiguity collisions")
    // Nested prop values.
    val nested = UiNode(
        NodeKinds.Box,
        props = propsOf(
            "items" to PropValue.ListVal(listOf(PropValue.Num(1.0), PropValue.Str("x"))),
            "meta" to PropValue.MapVal(mapOf("k" to PropValue.Bool(true))),
            "ref" to PropValue.Ref(dev.rotalexdev.anything.preview.unified.ir.RefKinds.Color, "primary"),
        ),
    )
    checkEq(nested.subtreeHash(), nested.copy().subtreeHash(), "nested props hash stable")
}

private fun identityTests() {
    val children = listOf(
        text("dup", "a"),
        text("dup", "b"),
        UiNode(NodeKinds.Text, semantics = Semantics(testTag = "tagged")),
        text(null, "c"),
        text(null, "d"),
        UiNode(NodeKinds.Button, id = "ok"),
    )
    val assignment = assignIdentities(children)
    checkEq(children.size, assignment.identities.map { it.key }.distinct().size, "identity keys unique")
    checkEq(listOf("id:dup"), assignment.duplicates, "duplicate id reported")
    check(assignment.identities[2].isDeclared, "testTag is declared identity")
    check(!assignment.identities[3].isDeclared, "positional identity not declared")
    check(assignment.identities[3].key != assignment.identities[4].key, "positional occurrence disambiguates")
}

private fun diffTests() {
    val base = column(
        "root",
        listOf(
            row("r1", listOf(text("a", "A"), text("b", "B"))),
            row("r2", listOf(text("c", "C"))),
        ),
    )
    // Identical.
    val identical = diffIr(base, base.copy())
    check(identical.isEmpty, "identical trees: empty diff")
    checkEq(1.0, identical.unchangedFraction, "identical: unchangedFraction 1")
    check(identical.dirty.isEmpty, "identical: no dirty")

    // One leaf text edit: layout dirty on path, sibling row clean.
    val edited = SampleTrees.withLeafText(base, "a", "A2")
    val editDiff = diffIr(base, edited)
    checkEq(1, editDiff.updatedCount, "leaf edit: one update")
    checkEq(0, editDiff.insertedCount + editDiff.removedCount, "leaf edit: no insert/remove")
    check(NodePath.of(0, 0) in editDiff.dirty.layout, "leaf edit: leaf layout-dirty")
    check(NodePath.ROOT in editDiff.dirty.layout, "leaf edit: root layout-dirty (ancestor)")
    check(NodePath.of(1) !in editDiff.dirty.layout, "leaf edit: sibling subtree clean")
    check(sameModuloSpan(editDiff.patch.applyTo(base), edited), "leaf edit: patch reconstructs")

    // Paint-only edit: background color.
    val recolored = base.copy(
        children = listOf(
            base.children[0].copy(
                style = Style(background = PropValue.Color.parseOrNull("#FF0000")),
            ),
            base.children[1],
        ),
    )
    val colorDiff = diffIr(base, recolored)
    checkEq(DirtyKind.PAINT, colorDiff.dirty.kindAt(NodePath.of(0)), "background edit is paint-dirty")
    check(NodePath.ROOT !in colorDiff.dirty.layout, "paint edit does not layout-dirty root")
    check(sameModuloSpan(colorDiff.patch.applyTo(base), recolored), "recolor: patch reconstructs")

    // Semantics-only edit.
    val relabeled = SampleTrees.withLeafText(base, "a", "A").copy(
        children = listOf(
            base.children[0].copy(
                children = listOf(
                    base.children[0].children[0].copy(semantics = Semantics(label = "alpha")),
                    base.children[0].children[1],
                ),
            ),
            base.children[1],
        ),
    )
    val semDiff = diffIr(base, relabeled)
    checkEq(DirtyKind.SEMANTICS, semDiff.dirty.kindAt(NodePath.of(0, 0)), "label edit is semantics-dirty")
    check(semDiff.dirty.layout.isEmpty() && semDiff.dirty.paint.isEmpty(), "semantics edit: no render dirty")

    // Insert at head, id-less: LCS matches the shifted tail.
    val idless = column(null, listOf(text(null, "1"), text(null, "2"), text(null, "3")))
    val insertedHead = column(null, listOf(text(null, "0"), text(null, "1"), text(null, "2"), text(null, "3")))
    val insertDiff = diffIr(idless, insertedHead)
    checkEq(1, insertDiff.insertedCount, "head insert: one insertion")
    checkEq(0, insertDiff.updatedCount, "head insert: tail matched, not rewritten")
    check(sameModuloSpan(insertDiff.patch.applyTo(idless), insertedHead), "head insert: patch reconstructs")

    // Remove middle.
    val removedMiddle = column(null, listOf(text(null, "1"), text(null, "3")))
    val removeDiff = diffIr(idless, removedMiddle)
    checkEq(1, removeDiff.removedCount, "middle remove: one removal")
    check(sameModuloSpan(removeDiff.patch.applyTo(idless), removedMiddle), "remove: patch reconstructs")

    // Keyed reorder: moves, no updates.
    val keyed = column("root", listOf(text("a", "A"), text("b", "B"), text("c", "C"), text("d", "D")))
    val reordered = column("root", listOf(text("c", "C"), text("a", "A"), text("d", "D"), text("b", "B")))
    val moveDiff = diffIr(keyed, reordered)
    check(moveDiff.movedCount >= 1, "keyed reorder: moves detected (${moveDiff.summary()})")
    checkEq(0, moveDiff.updatedCount, "keyed reorder: no content updates")
    checkEq(0, moveDiff.insertedCount + moveDiff.removedCount, "keyed reorder: no insert/remove")
    check(sameModuloSpan(moveDiff.patch.applyTo(keyed), reordered), "reorder: patch reconstructs")
    check(moveDiff.ops.any { it is DiffOp.Moved }, "reorder: Moved op emitted")

    // Kind change replaces.
    val kindChanged =
        column("root", listOf(UiNode(NodeKinds.Button, id = "a", props = propsOf("text" to PropValue.Str("A")))))
    val kindDiff = diffIr(column("root", listOf(text("a", "A"))), kindChanged)
    checkEq(1, kindDiff.replacedCount, "kind change: replace")
    check(
        sameModuloSpan(kindDiff.patch.applyTo(column("root", listOf(text("a", "A")))), kindChanged),
        "replace: patch reconstructs",
    )

    // Root kind change.
    val rootDiff = diffIr(base, row("root", base.children))
    checkEq(1, rootDiff.replacedCount, "root kind change: replace root")
    check(sameModuloSpan(rootDiff.patch.applyTo(base), row("root", base.children)), "root replace reconstructs")

    // Actions change is semantics-dirty.
    val withAction = base.copy(actions = listOf(NodeAction("tap", "Tap")))
    val actionDiff = diffIr(base, withAction)
    checkEq(DirtyKind.SEMANTICS, actionDiff.dirty.kindAt(NodePath.ROOT), "action add is semantics-dirty")

    // Duplicate ids still diff and reconstruct.
    val dupOld = column("root", listOf(text("x", "1"), text("x", "2")))
    val dupNew = column("root", listOf(text("x", "1"), text("x", "2!")))
    val dupDiff = diffIr(dupOld, dupNew)
    check(dupDiff.duplicateIdentities.isNotEmpty(), "duplicate ids surfaced in diff")
    check(sameModuloSpan(dupDiff.patch.applyTo(dupOld), dupNew), "duplicate ids: patch reconstructs")
}

private fun randomTree(random: Random, depth: Int, idCounter: IntArray): UiNode {
    val kinds = listOf(NodeKinds.Column, NodeKinds.Row, NodeKinds.Box, NodeKinds.Card)
    if (depth == 0 || random.nextInt(3) == 0) {
        val id = if (random.nextBoolean()) "n${idCounter[0]++}" else null
        return text(id, "t${random.nextInt(100)}", fontSize = listOf(12.0, 14.0, 18.0).random(random))
    }
    val childCount = random.nextInt(0, 5)
    return UiNode(
        kind = kinds.random(random),
        id = if (random.nextBoolean()) "c${idCounter[0]++}" else null,
        style = if (random.nextBoolean()) {
            Style(padding = Insets.all(random.nextInt(0, 16).toDouble()))
        } else {
            Style.EMPTY
        },
        children = List(childCount) { randomTree(random, depth - 1, idCounter) },
    )
}

private fun mutate(node: UiNode, random: Random): UiNode {
    var result = node
    if (random.nextInt(4) == 0 && result.kind == NodeKinds.Text) {
        result = result.copy(props = result.props + ("text" to PropValue.Str("m${random.nextInt(1000)}")))
    }
    if (result.children.isNotEmpty()) {
        var children = result.children.map { if (random.nextInt(3) == 0) mutate(it, random) else it }
        when (random.nextInt(6)) {
            0 -> children = children + text("new${random.nextInt(10000)}", "inserted")
            1 -> if (children.size > 1) children = children.drop(1)
            2 -> children = children.reversed()
            3 -> children = listOf(text(null, "head")) + children
        }
        result = result.copy(children = children)
    }
    return result
}

private fun diffPropertyTests() {
    val random = Random(20261231)
    repeat(300) { iteration ->
        val counter = intArrayOf(0)
        val old = randomTree(random, depth = 4, idCounter = counter)
        val new = mutate(old, random)
        val diff = IrDiffer().diff(old, new)
        check(
            sameModuloSpan(diff.patch.applyTo(old), new),
            "property[$iteration]: patch reconstructs (old=${old.nodeCount} new=${new.nodeCount})",
        )
        check(diff.unchangedNodeCount <= new.nodeCount, "property[$iteration]: unchanged bounded")
        if (sameModuloSpan(old, new)) {
            check(diff.isEmpty, "property[$iteration]: equal trees diff empty")
        }
    }
}

private fun casTests() {
    val cache = CasCache<String>(maxEntries = 3, maxWeight = 100L, weigher = { it.length.toLong() })
    val a = ContentAddress.of("a")
    val b = ContentAddress.of("b")
    val c = ContentAddress.of("c")
    val d = ContentAddress.of("d")
    cache.put(a, "A")
    cache.put(b, "B")
    cache.put(c, "C")
    checkEq("A", cache.get(a), "cas get hit")
    cache.put(d, "D")
    checkEq(null, cache.peek(b), "cas LRU evicts least recently used (b)")
    checkEq("A", cache.peek(a), "cas recently used survives")
    checkEq(null, cache.get(ContentAddress.of("missing")), "cas miss returns null")
    val stats = cache.stats()
    checkEq(1L, stats.hits, "cas stats hits")
    checkEq(1L, stats.misses, "cas stats misses")
    check(stats.evictions >= 1, "cas stats evictions")

    // Oversized value is refused, cache intact.
    val small = CasCache<String>(maxEntries = 10, maxWeight = 5L, weigher = { it.length.toLong() })
    small.put(a, "12345")
    small.put(b, "123456")
    checkEq("12345", small.peek(a), "oversized put does not flush cache")
    checkEq(null, small.peek(b), "oversized value not stored")

    // RenderConfigKey: every field matters, mode included.
    val viewport = Viewport.DEFAULT
    val key = RenderConfigKey("compose", "Text(\"Hola\")", viewport, RenderMode.FAITHFUL)
    checkEq(key.address(), key.copy().address(), "same config same address")
    check(key.address() != key.withMode(RenderMode.FAST).address(), "mode changes address")
    check(key.address() != key.copy(source = "Text(\"Chau\")").address(), "source changes address")
    check(
        key.address() != key.copy(viewport = viewport.copy(widthDp = 400.0)).address(),
        "viewport changes address",
    )
    check(
        key.address() != key.copy(inputs = mapOf("name" to PropValue.Str("Luz"))).address(),
        "inputs change address",
    )
    check(key.address() != key.copy(rendererVersion = 2).address(), "renderer version changes address")
    check(!key.canonical().contains("Hola"), "canonical key does not embed source in clear")

    // BlobCas round-trip, foreign-address refusal, corruption = miss.
    val dir = File(System.getProperty("java.io.tmpdir"), "lane3-cas-test-${System.nanoTime()}")
    try {
        val blobs = BlobCas(dir)
        val bytes = "display-list-bytes".toByteArray()
        val address = blobs.put(bytes)
        checkEq(ContentAddress.of(bytes), address, "blob address is content hash")
        check(blobs.get(address)?.contentEquals(bytes) == true, "blob round-trip")
        checkEq(1, blobs.size(), "blob count")
        var refused = false
        try {
            blobs.put(ContentAddress.of("other"), bytes)
        } catch (expected: IllegalArgumentException) {
            refused = true
        }
        check(refused, "blob foreign address refused")
        val stored = File(File(dir, address.hex.take(2)), address.hex)
        stored.writeBytes("tampered".toByteArray())
        checkEq(null, blobs.get(address), "corrupted blob is a miss, not wrong bytes")
        check(!stored.exists(), "corrupted blob deleted on read")
    } finally {
        dir.deleteRecursively()
    }
}

private fun modePolicyTests() {
    val policy = ModePolicy(ModePolicyConfig(idleBeforeFaithfulMs = 180, alwaysFaithfulMaxNodes = 10))
    val big = 500
    var decision = policy.onSignal(TypingSignal.KEYSTROKE, nowMs = 0, nodeCount = big)
    checkEq(RenderMode.FAST, decision.renderNow, "typing big tree: fast")
    checkEq(180L, decision.faithfulDueAtMs, "faithful due after idle window")
    decision = policy.onSignal(TypingSignal.KEYSTROKE, nowMs = 100, nodeCount = big)
    checkEq(280L, decision.faithfulDueAtMs, "keystroke debounces deadline")
    decision = policy.onSignal(TypingSignal.IDLE_TICK, nowMs = 200, nodeCount = big)
    checkEq(null, decision.renderNow, "idle tick before deadline: nothing")
    decision = policy.onSignal(TypingSignal.IDLE_TICK, nowMs = 280, nodeCount = big)
    checkEq(RenderMode.FAITHFUL, decision.renderNow, "idle deadline: faithful")
    decision = policy.onSignal(TypingSignal.IDLE_TICK, nowMs = 500, nodeCount = big)
    checkEq(null, decision.renderNow, "no pending faithful: tick does nothing")

    val releasePolicy = ModePolicy()
    releasePolicy.onSignal(TypingSignal.KEYSTROKE, nowMs = 0, nodeCount = big)
    decision = releasePolicy.onSignal(TypingSignal.RELEASE, nowMs = 50, nodeCount = big)
    checkEq(RenderMode.FAITHFUL, decision.renderNow, "release: faithful now")
    checkEq(null, decision.faithfulDueAtMs, "release: nothing pending")

    val smallPolicy = ModePolicy()
    decision = smallPolicy.onSignal(TypingSignal.KEYSTROKE, nowMs = 0, nodeCount = 5)
    checkEq(RenderMode.FAITHFUL, decision.renderNow, "small tree always faithful")

    val burstPolicy = ModePolicy(
        ModePolicyConfig(idleBeforeFaithfulMs = 180, alwaysFaithfulMaxNodes = 0, maxFastBurstMs = 1000),
    )
    burstPolicy.onSignal(TypingSignal.KEYSTROKE, nowMs = 0, nodeCount = big)
    decision = burstPolicy.onSignal(TypingSignal.KEYSTROKE, nowMs = 900, nodeCount = big)
    checkEq(RenderMode.FAST, decision.renderNow, "burst under cap: still fast")
    decision = burstPolicy.onSignal(TypingSignal.KEYSTROKE, nowMs = 1000, nodeCount = big)
    checkEq(RenderMode.FAITHFUL, decision.renderNow, "burst over cap: faithful checkpoint")

    // Fast measurer approximates but stays sane.
    val paint = dev.rotalexdev.anything.preview.unified.render.TextPaint(fontSize = 14.0)
    val fast = FastTextMeasurer()
    val size = fast.measure("Hola mundo esto es una prueba larga", paint, maxWidth = 100.0)
    check(size.width <= 100.0 && size.height > paint.effectiveLineHeight, "fast measurer wraps arithmetically")
    checkEq(0.0, fast.measure("", paint, 100.0).width, "fast measurer empty text")
}

private fun incrementalEquivalenceTests() {
    val viewport = Viewport.DEFAULT
    val trees = listOf(
        SampleTrees.cardGrid(3),
        column(
            "root",
            listOf(
                UiNode(
                    NodeKinds.Card,
                    id = "card",
                    style = Style(padding = Insets.all(12.0), elevation = 4.0),
                    children = listOf(text("t", "Tarjeta con sombra y texto que envuelve en varias líneas seguro")),
                ),
                UiNode(
                    NodeKinds.Button,
                    id = "btn",
                    props = propsOf("text" to PropValue.Str("Guardar")),
                    style = Style(alpha = 0.5f),
                ),
                UiNode(NodeKinds.Image, id = "img", props = propsOf("src" to PropValue.Str("hero"))),
                UiNode(NodeKinds.Unknown, id = "mystery"),
                UiNode(NodeKinds.Checkbox, id = "chk", props = propsOf("checked" to PropValue.Bool(true))),
                UiNode(NodeKinds.Slider, id = "sld", props = propsOf("progress" to PropValue.Num(0.4))),
            ),
        ),
    )
    for ((index, tree) in trees.withIndex()) {
        val stock = Renderer().render(tree, viewport)
        val incremental = IncrementalRenderer().render(tree, viewport, RenderMode.FAITHFUL)
        checkEq(
            stock.displayList.commands,
            incremental.displayList.commands,
            "faithful incremental == stock Renderer commands [tree $index]",
        )
        checkEq(
            stock.boundsByNodeId,
            incremental.boundsByNodeId,
            "faithful incremental == stock bounds [tree $index]",
        )
        val stockLayout = LayoutEngine().layout(tree, viewport)
        val incrementalLayout = IncrementalLayoutEngine(
            textMeasurer = ModeRenderOptions.faithful().textMeasurer,
        ).layout(tree, viewport)
        checkEq(
            stockLayout.walk().map { it.bounds }.toList(),
            incrementalLayout.walk().map { it.bounds }.toList(),
            "incremental layout bounds == LayoutEngine [tree $index]",
        )
    }

    // Fast mode: no shadows, images placeholdered, structure preserved.
    val tree = trees[1]
    val fast = IncrementalRenderer().render(tree, viewport, RenderMode.FAST)
    val fastCommands = fast.displayList.walk().toList()
    check(fastCommands.none { it is PaintCommand.Image }, "fast mode: no image commands")
    check(
        fastCommands.any { it is PaintCommand.Text && it.text == "image" },
        "fast mode: image placeholder label",
    )
    val faithful = IncrementalRenderer().render(tree, viewport, RenderMode.FAITHFUL)
    check(
        faithful.displayList.walk().any { it is PaintCommand.Image },
        "faithful mode: image command present",
    )
    check(
        fast.displayList.commandCount < faithful.displayList.commandCount,
        "fast mode emits fewer commands (shadows/labels skipped)",
    )
}

private fun incrementalReuseTests() {
    val viewport = Viewport.DEFAULT
    val root = SampleTrees.cardGrid(10)
    val edited = SampleTrees.withLeafText(root, "card-5-row-2-text-1", "Editado")
    val renderer = IncrementalRenderer()
    renderer.render(root, viewport, RenderMode.FAITHFUL)
    val layout = renderer.layoutEngine(RenderMode.FAITHFUL)
    val measuredFirst = layout.measuredNodes
    val paintedFirst = renderer.paintedNodes
    checkEq(root.nodeCount.toLong(), measuredFirst, "first render measures every node")
    checkEq(root.nodeCount.toLong(), paintedFirst, "first render paints every node")

    renderer.render(edited, viewport, RenderMode.FAITHFUL)
    val measuredDelta = layout.measuredNodes - measuredFirst
    val paintedDelta = renderer.paintedNodes - paintedFirst
    check(
        measuredDelta in 1..12,
        "one-leaf edit re-measures only dirty path (delta=$measuredDelta of ${root.nodeCount})",
    )
    check(paintedDelta in 1..12, "one-leaf edit repaints only dirty path (delta=$paintedDelta)")
    check(layout.reusedNodes > 0 && renderer.reusedPaintNodes > 0, "reuse counters advance")

    // Rendering the edited tree incrementally equals rendering it fresh.
    val fresh = Renderer().render(edited, viewport)
    val incremental = renderer.render(edited, viewport, RenderMode.FAITHFUL)
    checkEq(fresh.displayList.commands, incremental.displayList.commands, "incremental edit result == fresh render")

    // Undo: back to the original tree, still correct, mostly cache.
    val undone = renderer.render(root, viewport, RenderMode.FAITHFUL)
    checkEq(
        Renderer().render(root, viewport).displayList.commands,
        undone.displayList.commands,
        "undo render == fresh render",
    )

    // Viewport change: constraints differ, no stale reuse, still correct.
    val narrow = Viewport(widthDp = 200.0, heightDp = 400.0, density = 2f)
    val narrowResult = renderer.render(root, narrow, RenderMode.FAITHFUL)
    checkEq(
        Renderer().render(root, narrow).displayList.commands,
        narrowResult.displayList.commands,
        "viewport change render == fresh render",
    )
}

private fun sessionTests() {
    val viewport = Viewport.DEFAULT
    val big = SampleTrees.cardGrid(10)
    val edited = SampleTrees.withLeafText(big, "card-0-row-0-text-0", "Tipeando")
    val session = HotReloadSession(frontendId = "compose")

    var result = session.submit("v1", big, viewport, TypingSignal.RELEASE, nowMs = 0)
    checkEq(RenderMode.FAITHFUL, result.mode, "first release render faithful")
    checkEq(null, result.diff, "first render has no diff")
    check(!result.fromCas, "first render not from CAS")

    result = session.submit("v2", edited, viewport, TypingSignal.KEYSTROKE, nowMs = 100)
    checkEq(RenderMode.FAST, result.mode, "typing renders fast")
    check(result.diff != null && result.diff!!.updatedCount == 1, "typing diff sees one update")
    check(result.faithfulDueAtMs != null, "faithful refinement scheduled")

    checkEq(null, session.pump(nowMs = 150), "pump before idle deadline: nothing")
    val refined = session.pump(nowMs = 100 + 180)
    check(refined != null && refined.mode == RenderMode.FAITHFUL, "idle pump renders faithful refinement")
    check(refined!!.diff!!.isEmpty, "refinement diff empty (same tree)")

    // Exact repeat of an earlier source+mode: CAS hit, zero renders.
    val rendersBefore = session.renders
    result = session.submit("v1", big, viewport, TypingSignal.RELEASE, nowMs = 1000)
    check(result.fromCas, "repeat source served from CAS")
    checkEq(rendersBefore, session.renders, "CAS hit does not render")

    // Coalescing: three enqueues, one pump, two coalesced.
    val coalescing = HotReloadSession(frontendId = "xml")
    coalescing.enqueue("a", big, viewport, TypingSignal.KEYSTROKE, nowMs = 0)
    coalescing.enqueue("b", edited, viewport, TypingSignal.KEYSTROKE, nowMs = 10)
    val gen = coalescing.enqueue("c", big, viewport, TypingSignal.KEYSTROKE, nowMs = 20)
    val pumped = coalescing.pump(nowMs = 20)
    check(pumped != null && pumped.generation == gen, "coalesced pump renders newest only")
    checkEq(2L, coalescing.coalescedEdits, "coalesced edits counted")
    check(coalescing.isCurrent(gen), "newest generation is current")
    check(!coalescing.isCurrent(gen - 1), "stale generation rejected by guard")

    // Small tree session: faithful even while typing.
    val small = HotReloadSession(frontendId = "compose")
    val smallResult = small.submit(
        "s1",
        column("root", listOf(text("a", "A"))),
        viewport,
        TypingSignal.KEYSTROKE,
        nowMs = 0,
    )
    checkEq(RenderMode.FAITHFUL, smallResult.mode, "small tree session always faithful")
}

private fun benchmarkTests() {
    val percentiles = Percentiles.of((1L..100L).toList())
    checkEq(50L, percentiles.p50Ns, "p50 nearest-rank")
    checkEq(95L, percentiles.p95Ns, "p95 nearest-rank")
    checkEq(99L, percentiles.p99Ns, "p99 nearest-rank")
    checkEq(100L, percentiles.maxNs, "max sample")

    val report = IncrementalBenchmarks(warmupIterations = 2, measuredIterations = 5)
        .run(cardCounts = listOf(2))
    checkEq(5, report.cases.size, "benchmark produces all scenarios")
    check(report.cases.all { it.percentiles.samples == 5 }, "benchmark sample counts")
    check(report.toMarkdown().contains("p95"), "benchmark markdown has p95 column")
    println(report.toMarkdown())
}

public fun main() {
    hashTests()
    identityTests()
    diffTests()
    diffPropertyTests()
    casTests()
    modePolicyTests()
    incrementalEquivalenceTests()
    incrementalReuseTests()
    sessionTests()
    benchmarkTests()
    println("lane3 checks=$checks failures=$failures")
    if (failures > 0) kotlin.system.exitProcess(1)
    println("LANE3 TESTS OK")
}

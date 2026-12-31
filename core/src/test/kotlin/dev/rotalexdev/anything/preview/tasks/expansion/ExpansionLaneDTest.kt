package dev.rotalexdev.anything.preview.tasks.expansion

import dev.rotalexdev.anything.preview.platform.expansion.index.AndroidAttributes
import dev.rotalexdev.anything.preview.platform.expansion.index.AndroidLintChecks
import dev.rotalexdev.anything.preview.platform.expansion.index.AndroidPermissions
import dev.rotalexdev.anything.preview.platform.expansion.index.ColorResourceRecord
import dev.rotalexdev.anything.preview.platform.expansion.index.ComposeAnimations
import dev.rotalexdev.anything.preview.platform.expansion.index.ComposeComponents
import dev.rotalexdev.anything.preview.platform.expansion.index.ComposeModifiers
import dev.rotalexdev.anything.preview.platform.expansion.index.DeviceConfig
import dev.rotalexdev.anything.preview.platform.expansion.index.DocumentExtractor
import dev.rotalexdev.anything.preview.platform.expansion.index.EntryQueries
import dev.rotalexdev.anything.preview.platform.expansion.index.EntryQuery
import dev.rotalexdev.anything.preview.platform.expansion.index.EntryQueryExecutor
import dev.rotalexdev.anything.preview.platform.expansion.index.EntryQueryOptimizer
import dev.rotalexdev.anything.preview.platform.expansion.index.EntryQueryText
import dev.rotalexdev.anything.preview.platform.expansion.index.FullTextIndex
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexCompaction
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexDiffMerge
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexDocumentId
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexDomain
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexEntryRecord
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexEventBus
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexEventKind
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexHash
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexId
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexPageRequest
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexSnapshotCodec
import dev.rotalexdev.anything.preview.platform.expansion.index.IndexValidator
import dev.rotalexdev.anything.preview.platform.expansion.index.InvalidationQueue
import dev.rotalexdev.anything.preview.platform.expansion.index.InvalidationReason
import dev.rotalexdev.anything.preview.platform.expansion.index.KotlinExtractor
import dev.rotalexdev.anything.preview.platform.expansion.index.KotlinStdlib
import dev.rotalexdev.anything.preview.platform.expansion.index.MaterialIcons
import dev.rotalexdev.anything.preview.platform.expansion.index.MaterialTokens
import dev.rotalexdev.anything.preview.platform.expansion.index.MaterialTypeScale
import dev.rotalexdev.anything.preview.platform.expansion.index.PreviewVariant
import dev.rotalexdev.anything.preview.platform.expansion.index.ReferenceGraph
import dev.rotalexdev.anything.preview.platform.expansion.index.ResourceIndex
import dev.rotalexdev.anything.preview.platform.expansion.index.ResourceQualifiers
import dev.rotalexdev.anything.preview.platform.expansion.index.ResourceRecord
import dev.rotalexdev.anything.preview.platform.expansion.index.ResourceType
import dev.rotalexdev.anything.preview.platform.expansion.index.SegmentedSnapshot
import dev.rotalexdev.anything.preview.platform.expansion.index.ShardRing
import dev.rotalexdev.anything.preview.platform.expansion.index.StringResourceRecord
import dev.rotalexdev.anything.preview.platform.expansion.index.StringSimilarity
import dev.rotalexdev.anything.preview.platform.expansion.index.SymbolIndex
import dev.rotalexdev.anything.preview.platform.expansion.index.SymbolKind
import dev.rotalexdev.anything.preview.platform.expansion.index.SymbolSearch
import dev.rotalexdev.anything.preview.platform.expansion.index.SymbolSignature
import dev.rotalexdev.anything.preview.platform.expansion.index.TextExtractor
import dev.rotalexdev.anything.preview.platform.expansion.index.TrigramIndex
import dev.rotalexdev.anything.preview.platform.expansion.index.TypedIndexStore
import dev.rotalexdev.anything.preview.platform.expansion.index.UiIndex
import dev.rotalexdev.anything.preview.platform.expansion.index.UiNodeRecord
import dev.rotalexdev.anything.preview.platform.expansion.index.UiRole
import dev.rotalexdev.anything.preview.platform.expansion.index.VersionVector
import dev.rotalexdev.anything.preview.platform.expansion.index.XmlResourceExtractor
import dev.rotalexdev.anything.preview.platform.expansion.index.and
import dev.rotalexdev.anything.preview.platform.expansion.index.encodeSnapshot
import dev.rotalexdev.anything.preview.platform.expansion.index.entryQuery
import dev.rotalexdev.anything.preview.platform.expansion.index.indexStore
import dev.rotalexdev.anything.preview.platform.expansion.index.not
import dev.rotalexdev.anything.preview.platform.expansion.index.or
import dev.rotalexdev.anything.preview.platform.expansion.index.previewMatrix
import kotlin.system.exitProcess

private var passed = 0
private var failed = 0
private val failures = ArrayList<String>()

private fun test(name: String, block: () -> Unit) {
    try {
        block()
        passed++
        println("PASS $name")
    } catch (failure: Throwable) {
        failed++
        failures.add("$name: ${failure.message}")
        println("FAIL $name: ${failure.message}")
    }
}

private fun assertEquals(expected: Any?, actual: Any?, what: String = "") {
    if (expected != actual) {
        throw AssertionError("$what expected=<$expected> actual=<$actual>")
    }
}

private fun assertTrue(condition: Boolean, what: String) {
    if (!condition) throw AssertionError("expected true: $what")
}

private fun assertFalse(condition: Boolean, what: String) {
    if (condition) throw AssertionError("expected false: $what")
}

private fun entry(
    key: String,
    name: String = key.substringAfterLast('.'),
    domain: IndexDomain = IndexDomain.SYMBOL,
    kind: String = "class",
    document: String = "src/A.kt",
    version: Long = 1,
    tags: Set<String> = emptySet(),
): IndexEntryRecord = IndexEntryRecord(
    id = dev.rotalexdev.anything.preview.platform.expansion.index.IndexEntryId.of(
        domain,
        IndexDocumentId(document),
        key,
        0,
    ),
    domain = domain,
    key = key,
    name = name,
    documentId = IndexDocumentId(document),
    kind = kind,
    tags = tags,
    version = version,
)

private fun indexCoreTests() {
    test("hash fnv and crc are stable") {
        assertEquals(IndexHash.fnv1a64("hola"), IndexHash.fnv1a64("hola"))
        assertTrue(IndexHash.fnv1a64("hola") != IndexHash.fnv1a64("chau"), "different hashes")
        assertEquals("cbf43926", IndexHash.crc32Hex("123456789".encodeToByteArray()))
        assertTrue(IndexHash.bucket("key", 16) in 0 until 16, "bucket in range")
    }
    test("typed store replace is atomic per bucket") {
        val store = TypedIndexStore(IndexId("symbols"))
        val doc = IndexDocumentId("src/A.kt")
        store.replace(IndexDomain.SYMBOL, doc, 1, "kotlin", 1, listOf(entry("com.example.A")))
        assertEquals(1, store.size)
        assertEquals(1, store.byKey("com.example.A").size)
        store.replace(IndexDomain.SYMBOL, doc, 2, "kotlin", 1, listOf(entry("com.example.B")))
        assertEquals(0, store.byKey("com.example.A").size, "stale entry gone")
        assertEquals(1, store.byKey("com.example.B").size)
        assertFalse(store.isStale(IndexDomain.SYMBOL, doc, 2, 1), "fresh stamp")
        assertTrue(store.isStale(IndexDomain.SYMBOL, doc, 3, 1), "stale version")
        assertTrue(store.checksum().isNotEmpty(), "checksum")
        assertEquals(1, store.stats().total)
    }
    test("store rejects foreign bucket entries") {
        val store = TypedIndexStore(IndexId("x"))
        var threw = false
        try {
            store.replace(
                IndexDomain.SYMBOL,
                IndexDocumentId("src/A.kt"),
                1,
                "k",
                1,
                listOf(entry("com.example.B", document = "src/B.kt")),
            )
        } catch (failure: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw, "foreign entry rejected")
    }
    test("index dsl builds store and query") {
        val store = indexStore("dsl") {
            kotlinDocument(
                IndexDocumentId("src/Card.kt"),
                "package com.example\n\nclass Card {\n    fun title(): String = \"x\"\n}\n",
            )
        }
        assertTrue(store.byKey("com.example.Card").isNotEmpty(), "class indexed via dsl")
        val query = entryQuery {
            symbols()
            kind("class")
            not { tag("deprecated") }
        }
        val results = EntryQueryExecutor(store).execute(query)
        assertEquals(1, results.size)
    }
}

private fun symbolTests() {
    test("kotlin extractor finds declarations and previews") {
        val source = """
            package com.example.ui

            import androidx.compose.runtime.Composable
            import androidx.compose.ui.tooling.preview.Preview

            class CardState(val title: String)

            @Composable
            fun PreviewCard(title: String, count: Int = 0) {
                Text(title)
            }

            @Preview
            @Composable
            fun PreviewCardPreview() {
                PreviewCard("Hola")
            }
        """.trimIndent()
        val result = KotlinExtractor.extract(IndexDocumentId("src/Card.kt"), source, version = 3)
        val names = result.symbols.map { symbol -> symbol.simpleName }
        assertTrue("CardState" in names, "class found: $names")
        assertTrue("PreviewCard" in names, "composable found")
        val composable = result.symbols.first { symbol -> symbol.simpleName == "PreviewCard" }
        assertEquals(SymbolKind.COMPOSABLE, composable.kind)
        assertTrue(composable.isComposable, "isComposable")
        assertEquals(1, composable.signature?.requiredArity)
        assertEquals(2, result.imports.size)
        assertEquals(1, result.previews.size)
        assertTrue(result.calls.any { call -> call.calleeSimpleName == "Text" }, "call found")
    }
    test("symbol index containers and subtypes") {
        val source = """
            package com.example

            open class Base
            class Child : Base()
            class Outer {
                fun inner() {}
                val value: Int = 1
            }
        """.trimIndent()
        val result = KotlinExtractor.extract(IndexDocumentId("src/A.kt"), source)
        val index = SymbolIndex()
        index.replaceDocument(IndexDocumentId("src/A.kt"), result.symbols)
        assertTrue(index.find("com.example.Outer") != null, "outer")
        assertEquals(2, index.membersOf("com.example.Outer").size)
        assertTrue(index.breadcrumbs("com.example.Outer.inner").isNotEmpty(), "breadcrumbs")
        assertTrue(index.ofKind(SymbolKind.CLASS).size >= 3, "classes")
    }
    test("signature parser handles generics and defaults") {
        val signature = SymbolSignature.parse(
            "(items: List<Map<String, Int>>, count: Int = 0, vararg tags: String): Boolean",
        )
        assertEquals(3, signature.parameters.size)
        assertEquals("List<Map<String, Int>>", signature.parameters[0].type)
        assertEquals(1, signature.requiredArity)
        assertEquals(null, signature.maxArity)
        assertTrue(signature.acceptsArity(5), "vararg arity")
        assertEquals("Boolean", signature.returnType)
    }
}

private fun resourceTests() {
    test("qualifier parsing and rendering") {
        val parsed = ResourceQualifiers.parseFolder("values-es-rAR-night-xhdpi-v31")
        assertEquals("values", parsed.first)
        assertEquals("es-rar", parsed.second.locale)
        assertTrue(parsed.second.nightMode != null, "night parsed")
        assertEquals(31, parsed.second.sdkVersion)
        assertTrue(parsed.second.specificity >= 4, "specificity")
        val folder = ResourceQualifiers.parseFolder("layout-land-sw600dp")
        assertEquals(600, folder.second.smallestWidthDp)
    }
    test("resource best-match resolution") {
        val index = ResourceIndex()
        val doc = IndexDocumentId("res/values/strings.xml")
        index.add(ResourceRecord(ResourceType.STRING, "app_name", "App", doc))
        index.add(
            ResourceRecord(
                ResourceType.STRING,
                "app_name",
                "Aplicación",
                IndexDocumentId("res/values-es/strings.xml"),
                ResourceQualifiers(locale = "es"),
            ),
        )
        index.add(
            ResourceRecord(
                ResourceType.STRING,
                "app_name",
                "App noche",
                IndexDocumentId("res/values-es-night/strings.xml"),
                ResourceQualifiers(
                    locale = "es",
                    nightMode = dev.rotalexdev.anything.preview.platform.expansion.index.NightMode.NIGHT,
                ),
            ),
        )
        val day = index.resolve(ResourceType.STRING, "app_name", DeviceConfig(locale = "es"))
        assertEquals("Aplicación", day.winner?.value)
        val night = index.resolve(
            ResourceType.STRING,
            "app_name",
            DeviceConfig(locale = "es", nightMode = true),
        )
        assertEquals("App noche", night.winner?.value)
        val english = index.resolve(ResourceType.STRING, "app_name", DeviceConfig(locale = "en"))
        assertEquals("App", english.winner?.value)
        assertTrue(day.explain().contains("winner"), "explain")
        assertEquals(listOf("es"), index.locales(ResourceType.STRING, "app_name"))
    }
    test("xml values extractor and typed records") {
        val xml = """
            <resources>
                <string name="app_name">Hola %1${'$'}s</string>
                <color name="primary">#FF6200EE</color>
                <dimen name="padding">16dp</dimen>
                <bool name="enabled">true</bool>
            </resources>
        """.trimIndent()
        val result = XmlResourceExtractor.extractValues(IndexDocumentId("res/values/values.xml"), xml)
        assertEquals(4, result.resources.size)
        val string = StringResourceRecord.from(result.resources.first { it.type == ResourceType.STRING })
        assertTrue(string.hasFormatArguments, "format args")
        val color = ColorResourceRecord.from(result.resources.first { it.type == ResourceType.COLOR })
        assertTrue(color.isOpaque, "opaque color")
        assertEquals(0x62, color.color.red)
    }
    test("layout extractor builds ui tree") {
        val xml = """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent" android:layout_height="wrap_content">
                <TextView android:id="@+id/title" android:text="Hola"
                    android:layout_width="wrap_content" android:layout_height="wrap_content" />
                <Button android:id="@+id/ok" android:text="OK"
                    android:layout_width="wrap_content" android:layout_height="wrap_content" />
            </LinearLayout>
        """.trimIndent()
        val result = XmlResourceExtractor.extractLayout(IndexDocumentId("res/layout/main.xml"), xml)
        assertEquals(1, result.uiRoots.size)
        assertEquals(3, result.uiRoots.first().subtreeSize)
        assertTrue(result.uiRoots.first().findByTestTag("title") != null, "find by id")
    }
}

private fun uiAndQueryTests() {
    test("ui index queries and accessibility gaps") {
        val root = UiNodeRecord(
            id = "root",
            component = "Column",
            documentId = IndexDocumentId("src/Card.kt"),
            children = listOf(
                UiNodeRecord(
                    id = "btn",
                    component = "Button",
                    documentId = IndexDocumentId("src/Card.kt"),
                    role = UiRole.BUTTON,
                    testTag = "ok",
                ),
                UiNodeRecord(
                    id = "txt",
                    component = "Text",
                    documentId = IndexDocumentId("src/Card.kt"),
                    text = "Hola",
                ),
            ),
        )
        val index = UiIndex()
        index.replaceDocument(IndexDocumentId("src/Card.kt"), listOf(root))
        assertEquals(3, index.nodeCount)
        assertEquals(1, index.byComponent("Button").size)
        assertTrue(index.findByTestTag("ok") != null, "test tag")
        assertEquals(1, index.accessibilityGaps().size)
        assertTrue(index.duplicateTestTags().isEmpty(), "no duplicate tags")
    }
    test("preview variant and matrix") {
        val variant = PreviewVariant(name = "phone", widthDp = 360, heightDp = 640, locale = "es")
        assertFalse(variant.isLandscape, "portrait")
        assertTrue(variant.toAnnotation().contains("locale"), "annotation locale")
        assertTrue(variant.cacheKey().isNotEmpty(), "cache key")
        val matrix = previewMatrix {
            device("Pixel 8")
            darkToo()
            locale("es")
            fontScale(1.3)
        }
        assertEquals(8, matrix.size)
    }
    test("query algebra optimizer and executor") {
        val store = TypedIndexStore(IndexId("q"))
        val doc = IndexDocumentId("src/A.kt")
        store.replace(
            IndexDomain.SYMBOL,
            doc,
            1,
            "k",
            1,
            listOf(
                entry("com.example.Card", kind = "composable", tags = setOf("composable")),
                entry("com.example.CardState", kind = "class"),
                entry("com.example.Other", kind = "class"),
            ),
        )
        val executor = EntryQueryExecutor(store)
        assertEquals(1, executor.execute(EntryQueries.composables()).size)
        assertEquals(2, executor.execute(EntryQueries.kind("class")).size)
        val combined = EntryQueries.domain(IndexDomain.SYMBOL) and
            (EntryQueries.kind("class") or EntryQueries.kind("composable"))
        assertEquals(3, executor.count(combined))
        assertEquals(2, executor.count(!EntryQueries.kind("composable")))
        val optimized = EntryQueryOptimizer.optimize(
            EntryQuery.Not(EntryQuery.And(listOf(EntryQueries.kind("class"), EntryQueries.kind("composable")))),
        )
        assertTrue(optimized is EntryQuery.Or, "de morgan: $optimized")
        val page = executor.executePaged(EntryQueries.all(), IndexPageRequest(offset = 0, limit = 2))
        assertEquals(3, page.total)
        assertTrue(page.hasNext, "has next")
        assertTrue(executor.plan(EntryQueries.symbol("com.example.Card")).description.contains("Exact"), "plan")
    }
    test("query text parsing") {
        val query = EntryQueryText.parse("domain=symbol AND kind=class AND NOT tag:deprecated")
        val candidate = entry("com.example.Card")
        assertTrue(query.matches(candidate), "text query matches")
        val other = entry("com.example.Card", kind = "composable")
        assertFalse(query.matches(other), "kind mismatch")
    }
}

private fun searchTests() {
    test("symbol search ranking and suggestions") {
        val entries = listOf(
            entry("com.example.PreviewCard", name = "PreviewCard"),
            entry("com.example.PreviewList", name = "PreviewList"),
            entry("com.example.CardState", name = "CardState"),
        )
        val search = SymbolSearch()
        val hits = search.search(entries, "PreviewCard")
        assertEquals("PreviewCard", hits.first().entry.name)
        val abbreviation = search.search(entries, "PC")
        assertTrue(abbreviation.isNotEmpty(), "abbreviation hits")
        assertTrue(search.suggest(entries, "PreviewCrd").contains("PreviewCard"), "suggestion")
        assertTrue(StringSimilarity.editDistance("kitten", "sitting") == 3, "edit distance")
    }
    test("full text bm25 and trigram") {
        val doc = IndexDocumentId("src/A.kt")
        val fullText = FullTextIndex()
        fullText.replaceDocument(
            doc,
            listOf(
                entry("com.example.PreviewCard", name = "PreviewCard"),
                entry("com.example.SettingsScreen", name = "SettingsScreen"),
            ),
        )
        val hits = fullText.search("preview card")
        assertTrue(hits.isNotEmpty(), "bm25 hits")
        assertEquals("PreviewCard", hits.first().entry.name)
        val trigram = TrigramIndex()
        trigram.putAll(listOf(entry("com.example.PreviewCard", name = "PreviewCard")))
        assertTrue(trigram.search("PreviewCrd").isNotEmpty(), "trigram fuzzy")
    }
    test("text extractor strings and todos") {
        val entries = TextExtractor.extractEntries(
            IndexDocumentId("src/A.kt"),
            "val s = \"hola mundo\"\n// TODO: revisar esto\n",
        )
        assertTrue(entries.any { it.kind == "string-literal" }, "string literal")
        assertTrue(entries.any { it.kind == "todo" }, "todo")
    }
}

private fun invalidationPersistenceTests() {
    test("version vector and invalidation queue coalescing") {
        val vector = VersionVector()
        val doc = IndexDocumentId("src/A.kt")
        assertTrue(vector.observe(doc, 1), "observe 1")
        assertFalse(vector.observe(doc, 1), "stale observe")
        assertTrue(vector.observe(doc, 2), "observe 2")
        val queue = InvalidationQueue()
        queue.request(IndexDomain.SYMBOL, doc, InvalidationReason.MANUAL, 2)
        queue.request(IndexDomain.SYMBOL, doc, InvalidationReason.DOCUMENT_CHANGED, 3)
        assertEquals(1, queue.size)
        assertEquals(3L, queue.pendingRequests().first().documentVersion)
        queue.advance(10)
        assertEquals(1, queue.drain(debounceTicks = 5).size)
        assertEquals(0, queue.size)
    }
    test("snapshot codec roundtrip and corruption detection") {
        val store = TypedIndexStore(IndexId("snap"))
        val doc = IndexDocumentId("src/A.kt")
        store.replace(
            IndexDomain.SYMBOL,
            doc,
            7,
            "kotlin",
            2,
            listOf(entry("com.example.Card", tags = setOf("composable"), version = 7)),
        )
        val encoded = store.encodeSnapshot()
        val decoded = IndexSnapshotCodec.decode(encoded)
        assertEquals(1, decoded.entries.size)
        assertEquals("com.example.Card", decoded.entries.first().key)
        assertEquals(7L, decoded.stamps.first().documentVersion)
        var threw = false
        try {
            IndexSnapshotCodec.decode(encoded.replace("Card", "Xard"))
        } catch (failure: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw, "crc catches corruption")
        val restored = TypedIndexStore(IndexId("restored"))
        decoded.restoreInto(restored)
        assertEquals(1, restored.size)
    }
    test("compaction and segmented snapshot") {
        val entries = listOf(
            entry("com.example.A", version = 1),
            entry("com.example.A", version = 2),
            entry("com.example.B", document = "src/B.kt"),
        )
        val result = IndexCompaction.compact(entries, liveDocuments = setOf(IndexDocumentId("src/A.kt")))
        assertEquals(1, result.kept.size)
        assertEquals(2L, result.kept.first().version)
        val segmented = SegmentedSnapshot(segmentSize = 1)
        val segments = segmented.segment(entries)
        assertEquals(3, segments.size)
        assertEquals(3, segmented.assemble(segments).size)
        assertTrue(segments.all { it.verify() }, "segments verify")
    }
    test("diff merge and validation") {
        val before = listOf(entry("com.example.A"), entry("com.example.B"))
        val after = listOf(entry("com.example.A", version = 2), entry("com.example.C"))
        val diff = IndexDiffMerge.diff(before, after)
        assertEquals(1, diff.added().size)
        assertEquals(1, diff.removed().size)
        val applied = IndexDiffMerge.apply(before, diff)
        assertEquals(after.map { it.key }.sorted(), applied.map { it.key }.sorted())
        val merged = IndexDiffMerge.merge(before, after, before)
        assertTrue(merged.isClean, "clean merge")
        val report = IndexValidator.validate(before + before.first())
        assertFalse(report.isValid, "duplicate ids invalid")
    }
    test("reference graph scc topo impact") {
        val graph = ReferenceGraph()
        graph.addEdge("a", "b")
        graph.addEdge("b", "c")
        graph.addEdge("c", "b")
        graph.addEdge("d", "a")
        assertTrue(graph.hasCycle(), "cycle detected")
        assertTrue(graph.cycles().any { it.containsAll(listOf("b", "c")) }, "scc cycle")
        assertTrue(graph.impactOf("c").containsAll(listOf("a", "b", "d")), "impact")
        assertEquals(listOf("d", "a", "b", "c"), graph.shortestPath("d", "c"))
        val acyclic = ReferenceGraph()
        acyclic.addEdge("a", "b")
        acyclic.addEdge("b", "c")
        assertEquals(listOf("a", "b", "c"), acyclic.topologicalOrder())
    }
    test("events and sharding") {
        val bus = IndexEventBus(journalCapacity = 10)
        val received = ArrayList<String>()
        bus.subscribe(dev.rotalexdev.anything.preview.platform.expansion.index.IndexEventFilter.SYMBOLS) { event ->
            received.add(event.kind.wireName)
        }
        bus.publish(IndexEventKind.BUCKET_REPLACED, IndexDomain.SYMBOL, IndexDocumentId("src/A.kt"), 3)
        bus.publish(IndexEventKind.BUCKET_REPLACED, IndexDomain.RESOURCE, IndexDocumentId("res/x.xml"), 1)
        assertEquals(1, received.size)
        assertEquals(2, bus.eventsSince(0).size)
        val ring = ShardRing(listOf("shard-a", "shard-b", "shard-c"))
        val distribution = ring.distribution((1..300).map { "key-$it" })
        assertEquals(300, distribution.values.sum())
        assertTrue(distribution.values.all { it > 30 }, "balanced: $distribution")
        assertEquals(2, ring.replicasFor("key-1", 2).distinct().size)
    }
    test("document extractor dispatch") {
        val kotlin = DocumentExtractor.extract(IndexDocumentId("src/A.kt"), "package a\nclass A\n")
        assertTrue(kotlin.symbols.isNotEmpty(), "kotlin dispatch")
        val values = DocumentExtractor.extract(
            IndexDocumentId("res/values-es/strings.xml"),
            "<resources><string name=\"hi\">Hola</string></resources>",
        )
        assertEquals(1, values.resources.size)
        assertEquals("es", values.resources.first().qualifiers.locale)
    }
}

private fun catalogTests() {
    test("index catalogs are populated and searchable") {
        assertTrue(ComposeModifiers.isKnown("padding"), "modifier")
        assertTrue(ComposeModifiers.ofCategory("layout-size").isNotEmpty(), "modifier category")
        assertTrue(ComposeComponents.isKnown("Button"), "component")
        assertTrue(ComposeComponents.containers().isNotEmpty(), "containers")
        assertTrue(AndroidAttributes.isKnown("layout_width"), "attribute")
        assertTrue(AndroidPermissions.byName("CAMERA")?.runtimeRequest == true, "permission")
        assertTrue(AndroidLintChecks.isKnown("HardcodedText"), "lint check")
        assertTrue(MaterialIcons.isKnown("Search"), "icon")
        assertTrue(MaterialIcons.search("arrow").isNotEmpty(), "icon search")
        assertTrue(MaterialTokens.colorRoles().size >= 40, "color roles")
        assertEquals(57, MaterialTypeScale.byName("displayLarge")?.fontSizeSp)
        assertTrue(KotlinStdlib.isKnown("map"), "stdlib")
        assertTrue(ComposeAnimations.isKnown("tween"), "animation")
        assertTrue(ComposeAnimations.easings().isNotEmpty(), "easings")
    }
}

private fun taskGraphTests() {
    test("pipeline graph levels critical path cycle") {
        val pipeline = pipeline("demo") {
            task("a") { estimatedMs = 100 }
            task("b") {
                dependsOn("a")
                estimatedMs = 200
            }
            task("c") {
                dependsOn("a")
                estimatedMs = 50
            }
            task("d") {
                dependsOn("b", "c")
                estimatedMs = 10
            }
        }
        val graph = PipelineGraph(pipeline)
        assertTrue(graph.isValid, "valid graph")
        assertEquals(3, graph.levels().size)
        assertEquals(310L, graph.criticalPathMs())
        assertEquals(
            setOf(PipelineTaskId("b"), PipelineTaskId("c"), PipelineTaskId("d")),
            graph.transitiveDependents(PipelineTaskId("a")),
        )
        val cyclic = Pipeline(
            PipelineId("cyclic"),
            "cyclic",
            listOf(
                PipelineTask(
                    PipelineTaskId("x"),
                    "x",
                    TaskDomain.BUILD,
                    dependencies = setOf(PipelineTaskId("y")),
                ),
                PipelineTask(
                    PipelineTaskId("y"),
                    "y",
                    TaskDomain.BUILD,
                    dependencies = setOf(PipelineTaskId("x")),
                ),
            ),
        )
        val cyclicGraph = PipelineGraph(cyclic)
        assertFalse(cyclicGraph.isValid, "cycle invalid")
        assertTrue(cyclicGraph.findCycle().isNotEmpty(), "cycle path")
    }
    test("scheduler respects dependencies and workers") {
        val pipeline = BuildPipelineTemplate.androidApp("app")
        val schedule = ListScheduler(workers = 4).schedule(pipeline)
        assertTrue(schedule.makespanMs > 0, "makespan")
        assertTrue(schedule.makespanMs <= pipeline.estimatedSequentialMs, "parallel speedup")
        val compile = schedule.assignments.first { it.task.id.value == "compileKotlin" }
        val resources = schedule.assignments.first { it.task.id.value == "processResources" }
        assertTrue(compile.startMs >= resources.endMs, "dependency order")
        assertTrue(SchedulePlanner.recommendedWorkers(pipeline, maxWorkers = 8) in 1..8, "workers")
    }
    test("templates produce valid pipelines") {
        val pipelines = listOf(
            BuildPipelineTemplate.androidApp("app"),
            BuildPipelineTemplate.androidLibrary("lib"),
            BuildPipelineTemplate.kotlinJvm("core"),
            PreviewPipelineTemplate.previews("app", listOf("com.example.Card", "com.example.List")),
            PreviewPipelineTemplate.screenshotTests("app"),
            RenderPipelineTemplate.segmentedRender("reel", RenderSpec(durationMs = 30000)),
            AnalysisPipelineTemplate.fullAnalysis("app"),
        )
        for (pipeline in pipelines) {
            val graph = PipelineGraph(pipeline)
            assertTrue(graph.isValid, "${pipeline.id} valid: ${graph.problems()}")
            assertTrue(pipeline.tasks.isNotEmpty(), "${pipeline.id} has tasks")
        }
        val render = RenderPipelineTemplate.segmentedRender("reel", RenderSpec(durationMs = 30000))
        assertEquals(6, render.tasks.count { it.id.value.startsWith("renderSegment") })
    }
}

private fun executorTests() {
    test("incremental executor caches and early cutoff") {
        var runsA = 0
        var runsB = 0
        val actions = TaskActionRegistry()
            .register("a") {
                runsA++
                TaskArtifacts.ofText("out" to "same")
            }
            .register("b") { context ->
                runsB++
                TaskArtifacts.ofText("out" to (context.dependencyText(PipelineTaskId("a"), "out") ?: ""))
            }
        val executor = IncrementalPipelineExecutor(actions)
        fun buildPipeline(versionA: Int): Pipeline = pipeline("inc") {
            task("a") {
                version = versionA
                outputText("out")
            }
            task("b") {
                dependsOn("a")
                outputText("out")
            }
        }
        val first = executor.run(buildPipeline(1))
        assertTrue(first.succeeded, "first run: ${first.summary()}")
        assertEquals(1, runsA)
        assertEquals(1, runsB)
        val second = executor.run(buildPipeline(1))
        assertEquals(2, second.withStatus(TaskRunStatus.CACHED).size)
        assertEquals(1, runsA, "cached a")
        // Version bump re-runs a, but identical output must not re-run b.
        val third = executor.run(buildPipeline(2))
        assertEquals(2, runsA, "a re-ran")
        assertEquals(1, runsB, "early cutoff keeps b cached")
        assertEquals(1, third.withStatus(TaskRunStatus.CACHED).size)
    }
    test("executor retries and isolates failures") {
        var attempts = 0
        val actions = TaskActionRegistry()
            .register("flaky") {
                attempts++
                if (attempts < 3) throw IllegalStateException("transient")
                TaskArtifacts.ofText("out" to "ok")
            }
            .register("broken") { throw IllegalStateException("boom") }
            .register("dependent") { TaskArtifacts.ofText("out" to "never") }
            .register("independent") { TaskArtifacts.ofText("out" to "fine") }
        val pipeline = pipeline("failures") {
            task("flaky") {
                retry = RetryPolicy(maxAttempts = 3, initialBackoffMs = 10)
                outputText("out")
            }
            task("broken") { outputText("out") }
            task("dependent") {
                dependsOn("broken")
                outputText("out")
            }
            task("independent") { outputText("out") }
        }
        val result = IncrementalPipelineExecutor(actions).run(pipeline)
        assertFalse(result.succeeded, "overall failure")
        assertEquals(3, attempts)
        assertEquals(
            TaskRunStatus.SUCCEEDED,
            result.records.getValue(PipelineTaskId("flaky")).status,
        )
        assertEquals(
            TaskRunStatus.SKIPPED_DEPENDENCY_FAILED,
            result.records.getValue(PipelineTaskId("dependent")).status,
        )
        assertEquals(
            TaskRunStatus.SUCCEEDED,
            result.records.getValue(PipelineTaskId("independent")).status,
        )
        val metrics = RunMetrics.of(result)
        assertEquals(1, metrics.failed)
        assertEquals(1, metrics.skipped)
    }
    test("cache eviction policies and ttl") {
        val cache = ExpansionTaskCache(maxEntries = 2, policy = CacheEvictionPolicy.LRU)
        fun store(id: String, tick: Long) {
            cache.store(PipelineTaskId(id), "fp-$id", TaskArtifacts.ofText("out" to id), tick)
        }
        store("a", 1)
        store("b", 2)
        assertTrue(cache.load(PipelineTaskId("a"), "fp-a", 3) != null, "hit a")
        store("c", 4)
        assertEquals(null, cache.peek(PipelineTaskId("b")), "lru evicted b")
        assertTrue(cache.peek(PipelineTaskId("a")) != null, "a kept")
        assertEquals(null, cache.load(PipelineTaskId("a"), "other-fp", 5), "fingerprint mismatch")
        val ttlCache = ExpansionTaskCache(ttlTicks = 10)
        ttlCache.store(PipelineTaskId("x"), "fp", TaskArtifacts.EMPTY, tick = 0)
        assertTrue(ttlCache.load(PipelineTaskId("x"), "fp", tick = 5) != null, "ttl hit")
        assertEquals(null, ttlCache.load(PipelineTaskId("x"), "fp", tick = 20), "ttl expired")
        assertTrue(cache.stats().evictions >= 1, "evictions counted")
    }
    test("fingerprint changes with inputs and dependency outputs") {
        val task = PipelineTask(
            id = PipelineTaskId("compile"),
            name = "compile",
            domain = TaskDomain.BUILD,
            inputs = listOf(TypedInput.text("flags", "-opt-in=X")),
            dependencies = setOf(PipelineTaskId("gen")),
        )
        val first = TaskFingerprint.of(task, mapOf(PipelineTaskId("gen") to "hash1"))
        val same = TaskFingerprint.of(task, mapOf(PipelineTaskId("gen") to "hash1"))
        val changedDep = TaskFingerprint.of(task, mapOf(PipelineTaskId("gen") to "hash2"))
        assertEquals(first, same)
        assertTrue(first != changedDep, "dependency output matters")
    }
}

private fun taskSupportTests() {
    test("pipeline validation catches collisions and cache mistakes") {
        val pipeline = Pipeline(
            PipelineId("bad"),
            "bad",
            listOf(
                PipelineTask(
                    PipelineTaskId("a"),
                    "a",
                    TaskDomain.BUILD,
                    outputs = listOf(TypedOutput.file("out", "build/out.txt")),
                    deterministic = false,
                ),
                PipelineTask(
                    PipelineTaskId("b"),
                    "b",
                    TaskDomain.BUILD,
                    outputs = listOf(TypedOutput.file("out", "build/out.txt")),
                ),
            ),
        )
        val report = PipelineValidator.validate(pipeline)
        assertFalse(report.isValid, "invalid pipeline")
        assertTrue(report.findings.any { it.code == "output-collision" }, "collision")
        assertTrue(report.findings.any { it.code == "nondeterministic-cached" }, "cache mistake")
    }
    test("estimation regression and percentiles") {
        val estimator = DurationEstimator()
        val taskId = PipelineTaskId("compile")
        for (index in 1..10) {
            estimator.record(
                DurationObservation(
                    taskId,
                    durationMs = index * 100L,
                    inputBytes = index * 1000L,
                    tick = index.toLong(),
                ),
            )
        }
        val stats = estimator.stats(taskId)
        assertEquals(10, stats?.samples)
        assertTrue((stats?.p90Ms ?: 0.0) >= 900.0, "p90")
        val regression = estimator.regression(taskId)
        assertTrue(regression != null && regression.second > 0, "positive slope")
        assertEquals(5L, Percentiles.median(listOf(1, 3, 5, 7, 9)))
    }
    test("failure classification and circuit breaker") {
        assertEquals(
            FailureKind.NETWORK,
            FailureClassifier.classify(java.net.UnknownHostException("host")),
        )
        assertTrue(FailureClassifier.isRetryable(java.io.IOException("broken pipe")), "io retryable")
        assertFalse(
            FailureClassifier.isRetryable(IllegalStateException("unresolved reference: Foo")),
            "compile not retryable",
        )
        val breaker = CircuitBreaker(failureThreshold = 2, cooldownTicks = 10)
        breaker.recordFailure("deploy", tick = 0)
        assertTrue(breaker.allowCall("deploy", tick = 0), "still closed")
        breaker.recordFailure("deploy", tick = 1)
        assertFalse(breaker.allowCall("deploy", tick = 2), "open")
        assertTrue(breaker.allowCall("deploy", tick = 20), "half open after cooldown")
        breaker.recordSuccess("deploy")
        assertEquals(0, breaker.consecutiveFailures("deploy"))
    }
    test("lineage watch and remote cache") {
        val lineage = ArtifactLineage()
        val task = PipelineTask(
            PipelineTaskId("compile"),
            "compile",
            TaskDomain.BUILD,
            inputs = listOf(TypedInput.text("flags", "-x")),
        )
        lineage.recordRun(task, "fp1", TaskArtifacts.ofText("classes" to "bytes"), emptyMap(), tick = 1)
        assertEquals(1, lineage.artifactsOf(PipelineTaskId("compile")).size)
        assertTrue(lineage.sourceInputs("compile/classes").containsKey("flags"), "source inputs")

        val coalescer = WatchCoalescer(debounceTicks = 5)
        coalescer.record(WatchChange("src/A.kt", WatchChangeKind.CREATED, tick = 0))
        coalescer.record(WatchChange("src/A.kt", WatchChangeKind.MODIFIED, tick = 1))
        assertFalse(coalescer.isReady(tick = 3), "debouncing")
        val changes = coalescer.drain(tick = 10)
        assertEquals(1, changes.size)
        assertEquals(WatchChangeKind.CREATED, changes.first().kind)

        val remote = RemoteCacheModel()
        val artifacts = TaskArtifacts.ofText("out" to "hello")
        remote.store("fp", artifacts, tick = 1)
        remote.store("fp2", artifacts, tick = 2)
        assertTrue(remote.totalDeduplicatedBytes > 0, "dedup")
        assertTrue(remote.load("fp") != null, "remote hit")
        assertEquals(0, remote.missingBlobs(artifacts).size)
    }
    test("plan explain and diff") {
        val before = pipeline("p") {
            task("a") { inputText("config", "1") }
            task("b") { dependsOn("a") }
        }
        val after = pipeline("p") {
            task("a") { inputText("config", "2") }
            task("b") { dependsOn("a") }
            task("c") { dependsOn("b") }
        }
        val diff = PlanExplainer.diff(before, after)
        assertEquals(listOf(PipelineTaskId("c")), diff.addedTasks)
        assertEquals(listOf(PipelineTaskId("a")), diff.changedTasks)
        val planned = PlanExplainer.explain(after, emptyMap())
        assertEquals(3, planned.count { it.decision == PlanDecision.RUN })
        assertTrue(PlanExplainer.renderPlan(planned).contains("plan:"), "render plan")
    }
    test("task catalogs and factories") {
        assertTrue(BuildTaskTypes.isKnown("compileKotlin"), "build task")
        assertTrue(BuildTaskTypes.ofDomain(TaskDomain.PREVIEW).isNotEmpty(), "preview tasks")
        assertTrue(ToolchainEntries.isKnown("kotlinc", "-jvm-target"), "kotlinc flag")
        assertTrue(RenderCodecs.isKnown("libx264"), "codec")
        assertTrue(RenderCodecs.hardwareEncoders().isNotEmpty(), "hw encoders")
        assertTrue(RenderFilters.isKnown("loudnorm"), "filter")
        assertEquals(listOf("nope"), RenderFilters.unknownInChain(listOf("scale=1080:1920", "nope=1")))
        assertTrue(DetektRules.isKnown("MagicNumber"), "detekt rule")
        assertTrue(KtlintRules.isKnown("indent"), "ktlint rule")
        assertTrue(DependencyCoordinates.isKnown("androidx.compose.ui:ui"), "dependency")
        assertTrue(MachineProfiles.byName("github-ubuntu-4core") != null, "machine")
        assertTrue(SocialPlatforms.byName("instagram-reel")?.isVertical == true, "platform")
        assertTrue(PipelinePresets.byName("reel-render") != null, "preset")
        assertTrue(AnalysisTools.isKnown("detekt"), "tool")
        assertEquals(34, AndroidSdks.byApiLevel(34)?.apiLevel)
        assertTrue(GradleProperties.isKnown("org.gradle.caching"), "gradle property")
        assertTrue(BuildSystems.isKnown("gradle"), "build system")
        assertTrue(RenderFonts.byName("Roboto") != null, "font")
        assertTrue(CiEntries.isKnown("runner", "ubuntu-latest"), "ci runner")
        assertTrue(PublishEntries.isKnown("store-track", "production"), "track")
        assertTrue(TestEntries.isKnown("framework", "kotest"), "test framework")
        assertTrue(ArtifactFormats.resolution("vertical-1080x1920")?.isVertical == true, "resolution")
        val factories = BuildTaskFactories.all() + PreviewRenderTaskFactories.all() +
            AnalysisTestTaskFactories.all()
        assertEquals(120, factories.size)
        assertEquals(120, factories.map { it.id }.distinct().size)
    }
    test("retry policy backoff grows and caps") {
        val policy = RetryPolicy(maxAttempts = 5, initialBackoffMs = 100, multiplier = 2.0, maxBackoffMs = 1000)
        assertTrue(policy.backoffMs(2) > policy.backoffMs(1), "grows")
        assertTrue(policy.backoffMs(10) <= 1100, "caps with jitter")
        assertTrue(policy.canRetry(4), "can retry")
        assertFalse(policy.canRetry(5), "exhausted")
    }
}

public fun main() {
    indexCoreTests()
    symbolTests()
    resourceTests()
    uiAndQueryTests()
    searchTests()
    invalidationPersistenceTests()
    catalogTests()
    taskGraphTests()
    executorTests()
    taskSupportTests()
    println("ExpansionLaneDTest: $passed passed, $failed failed")
    if (failed > 0) {
        failures.forEach { failure -> println("  FAILED: $failure") }
        exitProcess(1)
    }
}

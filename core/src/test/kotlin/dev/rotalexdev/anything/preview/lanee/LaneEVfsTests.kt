package dev.rotalexdev.anything.preview.lanee

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem
import dev.rotalexdev.anything.preview.vfs.expansion.AndroidProjectLayout
import dev.rotalexdev.anything.preview.vfs.expansion.AppendOnlyVfs
import dev.rotalexdev.anything.preview.vfs.expansion.BackupManager
import dev.rotalexdev.anything.preview.vfs.expansion.Base64Vfs
import dev.rotalexdev.anything.preview.vfs.expansion.BatchConflictPolicy
import dev.rotalexdev.anything.preview.vfs.expansion.BatchOperations
import dev.rotalexdev.anything.preview.vfs.expansion.ChecksumVfs
import dev.rotalexdev.anything.preview.vfs.expansion.ChunkedVfs
import dev.rotalexdev.anything.preview.vfs.expansion.ConflictStrategy
import dev.rotalexdev.anything.preview.vfs.expansion.ContentAddressedVfs
import dev.rotalexdev.anything.preview.vfs.expansion.DeflateVfs
import dev.rotalexdev.anything.preview.vfs.expansion.DeltaSync
import dev.rotalexdev.anything.preview.vfs.expansion.DeltaTreeSync
import dev.rotalexdev.anything.preview.vfs.expansion.EncryptedVfs
import dev.rotalexdev.anything.preview.vfs.expansion.EncryptionConfig
import dev.rotalexdev.anything.preview.vfs.expansion.EventJournal
import dev.rotalexdev.anything.preview.vfs.expansion.ExtendedGlob
import dev.rotalexdev.anything.preview.vfs.expansion.GzipVfs
import dev.rotalexdev.anything.preview.vfs.expansion.Hashes
import dev.rotalexdev.anything.preview.vfs.expansion.HexDiff
import dev.rotalexdev.anything.preview.vfs.expansion.IgnoreRules
import dev.rotalexdev.anything.preview.vfs.expansion.IntegrityScrubber
import dev.rotalexdev.anything.preview.vfs.expansion.JsonFormat
import dev.rotalexdev.anything.preview.vfs.expansion.LockManager
import dev.rotalexdev.anything.preview.vfs.expansion.LockMode
import dev.rotalexdev.anything.preview.vfs.expansion.LogicalClock
import dev.rotalexdev.anything.preview.vfs.expansion.MerkleTree
import dev.rotalexdev.anything.preview.vfs.expansion.MetadataVfs
import dev.rotalexdev.anything.preview.vfs.expansion.MimeCatalog
import dev.rotalexdev.anything.preview.vfs.expansion.PathAlgebra
import dev.rotalexdev.anything.preview.vfs.expansion.PathTrie
import dev.rotalexdev.anything.preview.vfs.expansion.PollingWatcher
import dev.rotalexdev.anything.preview.vfs.expansion.Principal
import dev.rotalexdev.anything.preview.vfs.expansion.PrincipalKind
import dev.rotalexdev.anything.preview.vfs.expansion.PropertiesFormat
import dev.rotalexdev.anything.preview.vfs.expansion.QuotaRule
import dev.rotalexdev.anything.preview.vfs.expansion.QuotaVfs
import dev.rotalexdev.anything.preview.vfs.expansion.ReadOnlyVfs
import dev.rotalexdev.anything.preview.vfs.expansion.SymlinkVfs
import dev.rotalexdev.anything.preview.vfs.expansion.SyncEngine
import dev.rotalexdev.anything.preview.vfs.expansion.SyncOptions
import dev.rotalexdev.anything.preview.vfs.expansion.TemplateCatalog
import dev.rotalexdev.anything.preview.vfs.expansion.TextDiff
import dev.rotalexdev.anything.preview.vfs.expansion.ThreeWayMerge
import dev.rotalexdev.anything.preview.vfs.expansion.TransactionalVfs
import dev.rotalexdev.anything.preview.vfs.expansion.TrashVfs
import dev.rotalexdev.anything.preview.vfs.expansion.TreeFingerprint
import dev.rotalexdev.anything.preview.vfs.expansion.UnionVfs
import dev.rotalexdev.anything.preview.vfs.expansion.VersionedVfs
import dev.rotalexdev.anything.preview.vfs.expansion.VfsArchive
import dev.rotalexdev.anything.preview.vfs.expansion.VfsSearch
import dev.rotalexdev.anything.preview.vfs.expansion.seededVfs
import dev.rotalexdev.anything.preview.vfs.expansion.vfsQuery
import dev.rotalexdev.anything.preview.vfs.expansion.vfsTree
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

private fun check(condition: Boolean, message: String) {
    if (!condition) throw AssertionError(message)
}

private fun <T> checkEquals(expected: T, actual: T, message: String) {
    if (expected != actual) {
        throw AssertionError("$message: expected <$expected> got <$actual>")
    }
}

private fun checkThrows(message: String, block: () -> Unit) {
    try {
        block()
    } catch (expected: Throwable) {
        return
    }
    throw AssertionError("$message: expected exception")
}

private fun text(vfs: VirtualFileSystem, path: String): String? = vfs.readText(VPath.of(path))

public fun main() {
    test("path algebra basics") {
        val path = VPath.of("/src/main/App.kt")
        checkEquals("App.kt", path.name, "name")
        checkEquals(
            "main/App.kt",
            PathAlgebra.relativize(VPath.of("/src"), path),
            "relativize",
        )
        check(
            PathAlgebra.isSelfOrAncestor(VPath.of("/src"), path),
            "ancestor",
        )
    }

    test("glob braces and classes") {
        val glob = ExtendedGlob("**/*.{kt,kts}")
        check(glob.matches(VPath.of("/a/B.kt")), "kt matches")
        check(glob.matches(VPath.of("/a/B.kts")), "kts matches")
        check(!glob.matches(VPath.of("/a/B.java")), "java no")
        val negated = ExtendedGlob("**/[!a-z]*.kt")
        check(negated.matches(VPath.of("/A.kt")), "negated class")
    }

    test("ignore rules android defaults") {
        val rules = IgnoreRules.androidDefaults()
        check(rules.isIgnored(VPath.of("/app/build/x.class")), "build ignored")
        check(!rules.isIgnored(VPath.of("/app/src/Main.kt")), "src kept")
    }

    test("mime catalog") {
        checkEquals(
            "text/x-kotlin",
            MimeCatalog.mimeTypeOf(VPath.of("/A.kt")),
            "kotlin mime",
        )
        check(MimeCatalog.size > 150, "catalog size ${MimeCatalog.size}")
    }

    test("hashes known vectors") {
        checkEquals(
            "e3b0c44298fc1c149afbf4c8996fb924" +
                "27ae41e4649b934ca495991b7852b855",
            Hashes.sha256Hex(ByteArray(0)),
            "sha256 empty",
        )
        check(Hashes.crc32("123456789".encodeToByteArray()) != 0, "crc32 nonzero")
    }

    test("merkle proof") {
        val files = mapOf(
            VPath.of("/a.txt") to "alpha".encodeToByteArray(),
            VPath.of("/b.txt") to "beta".encodeToByteArray(),
            VPath.of("/c.txt") to "gamma".encodeToByteArray(),
        )
        val tree = MerkleTree.ofFiles(files)
        val proof = tree.proofFor(VPath.of("/b.txt"))
        check(proof != null && proof.verify(), "proof verifies")
        check(tree.contains(VPath.of("/b.txt"), Hashes.sha256Hex(files.getValue(VPath.of("/b.txt")))), "contains")
    }

    test("codec roundtrips") {
        val codecs: List<(VirtualFileSystem) -> VirtualFileSystem> = listOf(
            { GzipVfs(it) },
            { DeflateVfs(it) },
            { Base64Vfs(it) },
            { ChecksumVfs(it) },
        )
        for (wrap in codecs) {
            val vfs = wrap(InMemoryVfs())
            vfs.writeText(VPath.of("/x.txt"), "hello hello hello")
            checkEquals("hello hello hello", text(vfs, "/x.txt"), "roundtrip")
        }
    }

    test("encrypted roundtrip and wrong password") {
        val store = InMemoryVfs()
        val config = EncryptionConfig(iterations = 1_000)
        val vfs = EncryptedVfs(store, "secret".toCharArray(), config)
        vfs.writeText(VPath.of("/s.txt"), "classified")
        checkEquals("classified", text(vfs, "/s.txt"), "decrypt")
        val raw = store.read(VPath.of("/s.txt"))!!.decodeToString()
        check("classified" !in raw, "ciphertext hides plaintext")
        val wrong = EncryptedVfs(store, "wrong".toCharArray(), config)
        checkThrows("wrong password") { wrong.read(VPath.of("/s.txt")) }
    }

    test("quota enforcement") {
        val vfs = QuotaVfs(
            InMemoryVfs(),
            listOf(QuotaRule(VPath.ROOT, maxBytes = 10)),
        )
        vfs.writeText(VPath.of("/a.txt"), "12345")
        checkThrows("quota exceeded") {
            vfs.writeText(VPath.of("/b.txt"), "123456")
        }
    }

    test("read only veto") {
        val base = seededVfs(mapOf("/a.txt" to "a"))
        val vfs = ReadOnlyVfs(base)
        checkEquals("a", text(vfs, "/a.txt"), "read ok")
        checkThrows("write vetoed") { vfs.writeText(VPath.of("/b.txt"), "b") }
    }

    test("union whiteout hides lower file") {
        val lower = seededVfs(mapOf("/a.txt" to "lower", "/b.txt" to "b"))
        val union = UnionVfs(listOf(lower))
        checkEquals("lower", text(union, "/a.txt"), "lower visible")
        union.delete(VPath.of("/a.txt"))
        check(!union.exists(VPath.of("/a.txt")), "whiteout exists")
        checkEquals(null, text(union, "/a.txt"), "whiteout read")
        check(union.walk().none { it.path == VPath.of("/a.txt") }, "whiteout walk")
        checkEquals("b", text(union, "/b.txt"), "sibling kept")
    }

    test("transaction commit and rollback") {
        val base = seededVfs(mapOf("/a.txt" to "a"))
        val tx = TransactionalVfs(base)
        tx.begin()
        tx.writeText(VPath.of("/a.txt"), "changed")
        tx.rollback()
        checkEquals("a", text(base, "/a.txt"), "rollback restores")
        tx.begin()
        tx.writeText(VPath.of("/b.txt"), "b")
        tx.savepoint("sp")
        tx.writeText(VPath.of("/c.txt"), "c")
        check(tx.rollbackToSavepoint("sp"), "savepoint rollback")
        tx.commit()
        checkEquals("b", text(base, "/b.txt"), "commit b")
        checkEquals(null, text(base, "/c.txt"), "c rolled back")
    }

    test("versioned restore") {
        val vfs = VersionedVfs(InMemoryVfs())
        vfs.writeText(VPath.of("/a.txt"), "one")
        vfs.writeText(VPath.of("/a.txt"), "two")
        check(vfs.versionCount(VPath.of("/a.txt")) >= 1, "versions kept")
        val first = vfs.versions(VPath.of("/a.txt")).first()
        check(vfs.restore(VPath.of("/a.txt"), first.version), "restore")
        checkEquals("one", text(vfs, "/a.txt"), "restored content")
    }

    test("trash restore") {
        val vfs = TrashVfs(seededVfs(mapOf("/a.txt" to "a")))
        vfs.delete(VPath.of("/a.txt"))
        checkEquals(null, text(vfs, "/a.txt"), "deleted")
        checkEquals(1, vfs.entries().size, "one trash entry")
        val restored = vfs.restorePath(VPath.of("/a.txt"))
        check(restored != null, "restored path")
        checkEquals("a", text(vfs, "/a.txt"), "content back")
    }

    test("content addressed dedupe") {
        val vfs = ContentAddressedVfs()
        vfs.writeText(VPath.of("/a.txt"), "same content")
        vfs.writeText(VPath.of("/b.txt"), "same content")
        checkEquals("same content", text(vfs, "/b.txt"), "read b")
        vfs.delete(VPath.of("/a.txt"))
        checkEquals("same content", text(vfs, "/b.txt"), "b survives gc")
    }

    test("symlink resolution and loop") {
        val vfs = SymlinkVfs(seededVfs(mapOf("/real.txt" to "real")))
        vfs.createLink(VPath.of("/link.txt"), "/real.txt")
        checkEquals("real", text(vfs, "/link.txt"), "link reads target")
        vfs.createLink(VPath.of("/loop1"), "/loop2")
        vfs.createLink(VPath.of("/loop2"), "/loop1")
        checkThrows("loop detected") { vfs.read(VPath.of("/loop1")) }
    }

    test("polling watcher rename detection") {
        val vfs = seededVfs(mapOf("/a.txt" to "content"))
        val watcher = PollingWatcher(vfs)
        watcher.prime()
        vfs.move(VPath.of("/a.txt"), VPath.of("/b.txt"))
        val changes = watcher.poll()
        check(changes.isNotEmpty(), "changes detected: $changes")
    }

    test("sync keep both conflict") {
        val left = seededVfs(mapOf("/a.txt" to "left version"))
        val right = seededVfs(mapOf("/a.txt" to "right version!"))
        val engine = SyncEngine(
            left,
            right,
            SyncOptions(strategy = ConflictStrategy.KEEP_BOTH),
        )
        val report = engine.execute(engine.plan())
        check(report.totalChanges > 0 || report.conflictCopies.isNotEmpty(), "sync ran")
        val all = (left.walk() + right.walk()).map { it.path.value }
        check(all.any { "conflict" in it }, "conflict copy exists: $all")
    }

    test("text diff unified roundtrip") {
        val old = "one\ntwo\nthree\n"
        val new = "one\nTWO\nthree\nfour\n"
        val patch = TextDiff.unified(old, new)
        checkEquals(new, TextDiff.applyUnified(old, patch), "patch applies")
        check(TextDiff.similarity(old, new) in 0.0..1.0, "similarity range")
    }

    test("three way merge clean and conflict") {
        val clean = ThreeWayMerge.merge(
            "a\nb\nc\n",
            "A\nb\nc\n",
            "a\nb\nC\n",
        )
        check(clean.isClean, "clean merge: ${clean.text}")
        val conflict = ThreeWayMerge.merge(
            "a\n",
            "ours\n",
            "theirs\n",
        )
        check(!conflict.isClean, "conflict detected")
        check(ThreeWayMerge.hasConflictMarkers(conflict.text), "markers")
    }

    test("archive roundtrip and corruption") {
        val source = seededVfs(
            mapOf("/a.txt" to "alpha", "/dir/b.txt" to "beta"),
        )
        val archive = VfsArchive.export(source)
        val target = InMemoryVfs()
        val imported = VfsArchive.import(archive, target)
        checkEquals(2, imported, "imported count")
        checkEquals("beta", text(target, "/dir/b.txt"), "content")
        val corrupt = archive.copyOf()
        corrupt[corrupt.size - 1] =
            (corrupt[corrupt.size - 1].toInt() xor 0xFF).toByte()
        checkThrows("corrupt archive rejected") {
            VfsArchive.import(corrupt, InMemoryVfs())
        }
    }

    test("zip roundtrip") {
        val source = seededVfs(mapOf("/a.txt" to "alpha"))
        val zip = VfsArchive.exportZip(source)
        val target = InMemoryVfs()
        VfsArchive.importZip(zip, target)
        checkEquals("alpha", text(target, "/a.txt"), "zip content")
    }

    test("backup restore with deletion") {
        val source = seededVfs(mapOf("/a.txt" to "a", "/b.txt" to "b"))
        val manager = BackupManager(source)
        manager.createBackup()
        source.delete(VPath.of("/b.txt"))
        source.writeText(VPath.of("/a.txt"), "changed")
        manager.createBackup()
        val target = InMemoryVfs()
        manager.restoreLatest(target)
        checkEquals("changed", text(target, "/a.txt"), "latest a")
        checkEquals(null, text(target, "/b.txt"), "b deleted in latest")
    }

    test("search and replace") {
        val vfs = seededVfs(
            mapOf(
                "/a.kt" to "val x = compute()\nval y = compute()",
                "/b.kt" to "nothing here",
            ),
        )
        val search = VfsSearch(vfs)
        val hits = search.grepLiteral("compute()")
        checkEquals(2, hits.size, "grep hits")
    }

    test("lock manager expiry") {
        val clock = LogicalClock()
        val locks = LockManager(clock)
        val lease = locks.acquire(
            VPath.of("/a.txt"),
            "owner1",
            LockMode.EXCLUSIVE,
            ttlTicks = 5,
        )
        check(lease != null, "acquired")
        val blocked = locks.acquire(
            VPath.of("/a.txt"),
            "owner2",
            LockMode.EXCLUSIVE,
        )
        checkEquals(null, blocked, "second exclusive blocked")
        clock.tick(10)
        val after = locks.acquire(
            VPath.of("/a.txt"),
            "owner2",
            LockMode.EXCLUSIVE,
        )
        check(after != null, "expired lease frees lock")
    }

    test("delta sync apply") {
        val old = "hello world, this is a test file with content"
            .encodeToByteArray()
        val new = "hello world, this is a changed file with content!"
            .encodeToByteArray()
        val delta = DeltaSync.compute(old, new)
        val rebuilt = DeltaSync.apply(old, delta)
        check(rebuilt.contentEquals(new), "delta rebuild")
        val decoded = dev.rotalexdev.anything.preview.vfs.expansion.FileDelta
            .decode(delta.encode())
        check(
            DeltaSync.apply(old, decoded).contentEquals(new),
            "encoded delta rebuild",
        )
    }

    test("data formats roundtrip") {
        val props = PropertiesFormat.parse("a=1\n# comment\nb=two\n")
        checkEquals("1", props.get("a"), "props a")
        val json = JsonFormat.parse("""{"a":[1,2,{"b":"c"}],"d":true}""")
        val rendered = json.render()
        check(""""b":"c"""" in rendered.replace(" ", ""), "json render")
    }

    test("template scaffold") {
        val vfs = InMemoryVfs()
        val report = TemplateCatalog.scaffold(
            "kotlin-library",
            vfs,
            variables = mapOf(
                "name" to "demo",
                "appName" to "Demo",
                "packageName" to "com.example.demo",
            ),
        )
        check(report.writtenPaths.isNotEmpty(), "scaffold wrote files")
        checkThrows("overwrite rejected") {
            TemplateCatalog.scaffold(
                "kotlin-library",
                vfs,
                variables = mapOf(
                    "name" to "demo",
                    "appName" to "Demo",
                    "packageName" to "com.example.demo",
                ),
            )
        }
    }

    test("vfs dsl tree") {
        val vfs = vfsTree {
            directory("src") {
                file("Main.kt", "fun main() {}")
            }
            file("README.md", "# hi")
        }
        checkEquals("# hi", text(vfs, "/README.md"), "dsl file")
        check(vfs.exists(VPath.of("/src/Main.kt")), "dsl nested")
    }

    test("batch operations policies") {
        val source = seededVfs(
            mapOf("/a.txt" to "a", "/dir/b.txt" to "bb"),
        )
        val destination = seededVfs(mapOf("/out/a.txt" to "existing"))
        val batch = BatchOperations(source, destination)
        val plan = batch.planCopy(
            listOf(VPath.of("/a.txt"), VPath.of("/dir")),
            VPath.of("/out"),
            BatchConflictPolicy.RENAME_WITH_SUFFIX,
        )
        val result = batch.execute(plan)
        check(result.allSucceeded, "batch ok: ${result.describe()}")
        checkEquals("existing", text(destination, "/out/a.txt"), "kept")
        checkEquals("bb", text(destination, "/out/dir/b.txt"), "nested copy")
        val cancelled = batch.execute(plan, isCancelled = { true })
        check(cancelled.cancelled, "cancellation honored")
    }

    test("chunked backend dedupe") {
        val store = InMemoryVfs()
        val vfs = ChunkedVfs(store, chunkSize = 4)
        vfs.writeText(VPath.of("/a.txt"), "aaaabbbbcccc")
        vfs.writeText(VPath.of("/b.txt"), "aaaabbbbdddd")
        checkEquals("aaaabbbbcccc", text(vfs, "/a.txt"), "chunked read")
        val (stored, logical) = vfs.storageStats()
        check(stored < logical, "dedupe saves: $stored < $logical")
        vfs.move(VPath.of("/a.txt"), VPath.of("/moved.txt"))
        checkEquals("aaaabbbbcccc", text(vfs, "/moved.txt"), "moved")
        vfs.delete(VPath.of("/b.txt"))
        checkEquals("aaaabbbbcccc", text(vfs, "/moved.txt"), "survives delete")
    }

    test("append only replay and compact") {
        val store = InMemoryVfs()
        val vfs = AppendOnlyVfs(store)
        vfs.writeText(VPath.of("/a.txt"), "one")
        vfs.writeText(VPath.of("/a.txt"), "two")
        vfs.writeText(VPath.of("/b.txt"), "bee")
        vfs.delete(VPath.of("/b.txt"))
        val reopened = AppendOnlyVfs(store)
        checkEquals("two", text(reopened, "/a.txt"), "replayed latest")
        checkEquals(null, text(reopened, "/b.txt"), "tombstone replayed")
        val saved = reopened.compact()
        check(saved > 0, "compact saves bytes: $saved")
        val again = AppendOnlyVfs(store)
        checkEquals("two", text(again, "/a.txt"), "after compact")
    }

    test("android project layout validation") {
        val vfs = seededVfs(
            mapOf(
                "/app/src/main/AndroidManifest.xml" to "<manifest/>",
                "/settings.gradle.kts" to "",
                "/local.properties" to "sdk.dir=/x",
                "/app/src/main/res/layout/Main.kt" to "class Main",
            ),
        )
        val issues = AndroidProjectLayout.validate(vfs)
        check(issues.any { "secret" in it.message }, "secret flagged")
        check(issues.any { "res/" in it.message }, "kt in res flagged")
        val modules = AndroidProjectLayout.moduleRoots(
            seededVfs(mapOf("/app/build.gradle.kts" to "")),
        )
        checkEquals(listOf(VPath.of("/app")), modules, "module roots")
    }

    test("path trie completion") {
        val trie = PathTrie()
        trie.insertAll(
            listOf(
                VPath.of("/src/main/App.kt"),
                VPath.of("/src/main/Util.kt"),
                VPath.of("/src/test/AppTest.kt"),
            ),
        )
        checkEquals(
            listOf("App.kt"),
            trie.complete(VPath.of("/src/main"), "app"),
            "completion",
        )
        checkEquals(2, trie.under(VPath.of("/src/main")).size, "under")
        checkEquals(
            listOf(VPath.of("/src/main/App.kt"), VPath.of("/src/test/AppTest.kt")),
            trie.byNamePrefix("app"),
            "by name",
        )
        check(trie.remove(VPath.of("/src/main/App.kt")), "remove")
        checkEquals(2, trie.size, "size after remove")
    }

    test("integrity scrub and repair") {
        val vfs = seededVfs(mapOf("/a.txt" to "alpha", "/b.txt" to "beta"))
        val scrubber = IntegrityScrubber(vfs)
        val hashes = scrubber.recordHashes()
        check(scrubber.scrub(hashes).healthy, "healthy initially")
        val replica = seededVfs(mapOf("/a.txt" to "alpha", "/b.txt" to "beta"))
        vfs.writeText(VPath.of("/a.txt"), "corrupted")
        vfs.delete(VPath.of("/b.txt"))
        val report = scrubber.scrub(hashes)
        checkEquals(2, report.issues.size, "two issues")
        val repaired = scrubber.repair(hashes, replica)
        checkEquals(2, repaired, "repaired count")
        check(scrubber.scrub(hashes).healthy, "healthy after repair")
    }

    test("metadata vfs permissions") {
        val base = InMemoryVfs()
        val alice = MetadataVfs(base, Principal("alice"))
        alice.writeText(VPath.of("/a.txt"), "alice data")
        alice.chmod(VPath.of("/a.txt"), "600")
        checkEquals("alice data", text(alice, "/a.txt"), "owner reads")
        val bob = MetadataVfs(base, Principal("bob"))
        bob.store.put(alice.metadata(VPath.of("/a.txt")))
        checkThrows("bob denied") { bob.read(VPath.of("/a.txt")) }
        val system = MetadataVfs(
            base,
            Principal("root", PrincipalKind.SYSTEM),
        )
        system.store.put(alice.metadata(VPath.of("/a.txt")))
        checkEquals("alice data", text(system, "/a.txt"), "system bypass")
        alice.setXattr(VPath.of("/a.txt"), "user.tag", "important")
        checkEquals("important", alice.getXattr(VPath.of("/a.txt"), "user.tag"), "xattr")
    }

    test("hex diff ranges") {
        val dump = HexDiff.dump("hello".encodeToByteArray())
        check("68 65 6c 6c 6f" in dump, "hex dump bytes")
        val ranges = HexDiff.diffRanges(
            "abcdef".encodeToByteArray(),
            "abcXef".encodeToByteArray(),
        )
        checkEquals(1, ranges.size, "one range")
        checkEquals(3, ranges.first().start, "range start")
        checkEquals(
            -1,
            HexDiff.firstDifference(
                "same".encodeToByteArray(),
                "same".encodeToByteArray(),
            ),
            "identical",
        )
    }

    test("event journal chain and replay") {
        val store = InMemoryVfs()
        val journal = EventJournal(store)
        val vfs = InMemoryVfs()
        journal.attachTo(vfs)
        vfs.writeText(VPath.of("/a.txt"), "a")
        vfs.mkdirs(VPath.of("/dir"))
        vfs.writeText(VPath.of("/dir/b.txt"), "b")
        vfs.delete(VPath.of("/a.txt"))
        checkEquals(-1, journal.verifyChain(), "chain valid")
        val target = InMemoryVfs()
        journal.replayStructure(target)
        check(target.exists(VPath.of("/dir/b.txt")), "structure replayed")
        check(!target.exists(VPath.of("/a.txt")), "delete replayed")
        check(journal.historyOf(VPath.of("/dir")).isNotEmpty(), "history")
    }

    test("delta tree sync") {
        val source = seededVfs(
            mapOf(
                "/a.txt" to "hello world content here",
                "/b.txt" to "new file",
            ),
        )
        val destination = seededVfs(
            mapOf(
                "/a.txt" to "hello world content HERE",
                "/old.txt" to "stale",
            ),
        )
        val stats = DeltaTreeSync.sync(
            source,
            destination,
            deleteExtras = true,
        )
        checkEquals(1, stats.deltaApplied, "one delta")
        checkEquals(1, stats.copiedWhole, "one whole")
        checkEquals(1, stats.deleted, "one deleted")
        checkEquals(
            "hello world content here",
            text(destination, "/a.txt"),
            "synced content",
        )
        val again = DeltaTreeSync.sync(source, destination)
        checkEquals(2, again.unchanged, "idempotent")
    }

    test("vfs query dsl") {
        val vfs = seededVfs(
            mapOf(
                "/src/App.kt" to "class App",
                "/src/Util.kt" to "object Util { val x = 123456789 }",
                "/res/layout.xml" to "<LinearLayout/>",
            ),
        )
        val kotlin = vfsQuery(vfs).extension("kt").paths()
        checkEquals(2, kotlin.size, "kotlin files")
        val largest = vfsQuery(vfs).largest(1)
        checkEquals("/src/Util.kt", largest.first().path.value, "largest")
        val containing = vfsQuery(vfs).contentContains("class").paths()
        checkEquals(listOf(VPath.of("/src/App.kt")), containing, "content")
    }

    test("tree fingerprint and copy verification") {
        val source = seededVfs(
            mapOf("/a.txt" to "alpha", "/dir/b.txt" to "beta"),
        )
        val copy = seededVfs(
            mapOf("/a.txt" to "alpha", "/dir/b.txt" to "beta"),
        )
        check(TreeFingerprint.sameTree(source, copy), "same tree")
        check(TreeFingerprint.verifyCopy(source, copy).ok, "copy ok")
        copy.writeText(VPath.of("/a.txt"), "changed")
        val verification = TreeFingerprint.verifyCopy(source, copy)
        check(!verification.ok, "difference detected")
        checkEquals(
            listOf(VPath.of("/a.txt")),
            verification.different,
            "different path",
        )
        val rollup = TreeFingerprint.directoryRollup(source)
        check(rollup.isNotEmpty(), "rollup present")
    }

    println("LaneE VFS tests: $passed passed, $failed failed")
    if (failed > 0) {
        failures.forEach { println("FAILED: $it") }
        exitProcess(1)
    }
}

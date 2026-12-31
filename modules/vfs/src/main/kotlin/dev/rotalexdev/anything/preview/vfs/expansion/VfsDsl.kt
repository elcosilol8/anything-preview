package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.OverlayVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * DSLs for building and asserting VFS trees.
 *
 * [vfsTree] declares a file tree declaratively (seed data, templates,
 * tests). [backendStack] composes wrappers in order. [VfsAssertions]
 * provides fluent checks that throw [AssertionError] with the tree state,
 * for use in any test runner.
 */

@DslMarker
public annotation class VfsDsl

/** Builder for [vfsTree]. */
@VfsDsl
public class VfsTreeBuilder(private val root: VPath = VPath.ROOT) {
    internal val files = LinkedHashMap<VPath, ByteArray>()
    internal val directories = LinkedHashSet<VPath>()

    public fun file(path: String, text: String) {
        files[root.resolve(path)] = text.encodeToByteArray()
    }

    public fun file(path: String, bytes: ByteArray) {
        files[root.resolve(path)] = bytes
    }

    public fun emptyFile(path: String) {
        files[root.resolve(path)] = ByteArray(0)
    }

    public fun directory(path: String, block: VfsTreeBuilder.() -> Unit = {}) {
        val dir = root.resolve(path)
        directories.add(dir)
        val child = VfsTreeBuilder(dir)
        child.block()
        files.putAll(child.files)
        directories.addAll(child.directories)
    }

    /** Declares the same [text] at several [paths] (fixtures, duplicates). */
    public fun files(paths: List<String>, text: String) {
        paths.forEach { file(it, text) }
    }

    /** Declares numbered files `prefix-001.ext` .. with generated content. */
    public fun numbered(directory: String, prefix: String, extension: String, count: Int, content: (Int) -> String) {
        require(count >= 0) { "count must be >= 0" }
        for (index in 1..count) {
            val name = "$prefix-${index.toString().padStart(3, '0')}.$extension"
            file("$directory/$name", content(index))
        }
    }

    internal fun buildInto(target: VirtualFileSystem) {
        for (directory in directories.sortedBy { it.segments.size }) {
            target.mkdirs(directory)
        }
        for ((path, bytes) in files) {
            target.write(path, bytes)
        }
    }
}

/** Builds an in-memory VFS from a declarative tree. */
public fun vfsTree(block: VfsTreeBuilder.() -> Unit): InMemoryVfs {
    val builder = VfsTreeBuilder()
    builder.block()
    val vfs = InMemoryVfs()
    builder.buildInto(vfs)
    return vfs
}

/** Seeds [target] from a declarative tree; returns files written. */
public fun VirtualFileSystem.seedTree(block: VfsTreeBuilder.() -> Unit): Int {
    val builder = VfsTreeBuilder()
    builder.block()
    builder.buildInto(this)
    return builder.files.size
}

/** Builder for composing backend wrappers around a base. */
@VfsDsl
public class BackendStackBuilder(private val base: VirtualFileSystem) {
    private var current: VirtualFileSystem = base
    private val layerNames = ArrayList<String>()

    public fun wrap(name: String, wrapper: (VirtualFileSystem) -> VirtualFileSystem) {
        current = wrapper(current)
        layerNames.add(name)
    }

    public fun readOnly() {
        wrap("readOnly") { ReadOnlyVfs(it) }
    }

    public fun overlay() {
        wrap("overlay") { OverlayVfs(it) }
    }

    public fun filtered(config: FilterConfig = FilterConfig()) {
        wrap("filtered") { FilteredVfs(it, config) }
    }

    public fun quota(rules: List<QuotaRule>) {
        wrap("quota") { QuotaVfs(it, rules) }
    }

    public fun audited(clock: LogicalClock = LogicalClock()) {
        wrap("audited") { AuditedVfs(it, clock) }
    }

    public fun metrics() {
        wrap("metrics") { MetricsVfs(it) }
    }

    public fun caching(config: CacheConfig = CacheConfig()) {
        wrap("caching") { CachingVfs(it, config) }
    }

    public fun versioned(clock: LogicalClock = LogicalClock()) {
        wrap("versioned") { VersionedVfs(it, clock) }
    }

    public fun trash(clock: LogicalClock = LogicalClock()) {
        wrap("trash") { TrashVfs(it, clock) }
    }

    public fun gzip() {
        wrap("gzip") { GzipVfs(it) }
    }

    public fun checksum() {
        wrap("checksum") { ChecksumVfs(it) }
    }

    public fun textNormalizing(options: TextNormalization = TextNormalization()) {
        wrap("textNormalizing") { TextNormalizingVfs(it, options) }
    }

    public fun chroot(root: String) {
        wrap("chroot") { ChrootVfs(it, VPath.of(root)) }
    }

    public fun layers(): List<String> = layerNames.toList()

    internal fun build(): VirtualFileSystem = current
}

/** Composes wrappers around [base]; first declared is innermost. */
public fun backendStack(base: VirtualFileSystem, block: BackendStackBuilder.() -> Unit): VirtualFileSystem {
    val builder = BackendStackBuilder(base)
    builder.block()
    return builder.build()
}

/** Fluent assertions over a VFS tree for tests. */
public class VfsAssertions(private val vfs: VirtualFileSystem) {
    public fun assertExists(path: String): VfsAssertions {
        if (!vfs.exists(VPath.of(path))) fail("expected $path to exist")
        return this
    }

    public fun assertMissing(path: String): VfsAssertions {
        if (vfs.exists(VPath.of(path))) fail("expected $path to be missing")
        return this
    }

    public fun assertFileText(path: String, expected: String): VfsAssertions {
        val actual = vfs.readText(VPath.of(path))
        if (actual != expected) {
            fail("expected $path text <$expected> but was <$actual>")
        }
        return this
    }

    public fun assertFileContains(path: String, fragment: String): VfsAssertions {
        val actual = vfs.readText(VPath.of(path)) ?: fail("expected $path to exist")
        if (fragment !in actual) {
            fail("expected $path to contain <$fragment> but was <$actual>")
        }
        return this
    }

    public fun assertFileSize(path: String, expectedBytes: Long): VfsAssertions {
        val actual = vfs.stat(VPath.of(path))?.sizeBytes
        if (actual != expectedBytes) {
            fail("expected $path size $expectedBytes but was $actual")
        }
        return this
    }

    public fun assertFileCount(expected: Int, root: String = "/"): VfsAssertions {
        val actual = vfs.walk(VPath.of(root)).size
        if (actual != expected) {
            fail("expected $expected files under $root but found $actual")
        }
        return this
    }

    public fun assertDirectory(path: String): VfsAssertions {
        if (!vfs.isDirectory(VPath.of(path))) fail("expected $path to be a directory")
        return this
    }

    public fun assertChildren(path: String, expectedNames: List<String>): VfsAssertions {
        val actual = vfs.list(VPath.of(path)).map { it.path.name }
        if (actual != expectedNames.sorted()) {
            fail("expected children of $path $expectedNames but were $actual")
        }
        return this
    }

    public fun assertNoIssues(
        validator: TreeValidator = TreeValidator(BuiltinValidations.errorsOnly()),
    ): VfsAssertions {
        val issues = validator.validate(vfs)
        if (issues.isNotEmpty()) {
            fail(
                "expected no validation errors but found: " +
                    issues.joinToString("; ") { it.format() },
            )
        }
        return this
    }

    private fun fail(message: String): Nothing =
        throw AssertionError(message + "\nTree:\n" + VfsQueries.renderTree(vfs))
}

/** Entry point for [VfsAssertions]. */
public fun VirtualFileSystem.assertions(): VfsAssertions = VfsAssertions(this)

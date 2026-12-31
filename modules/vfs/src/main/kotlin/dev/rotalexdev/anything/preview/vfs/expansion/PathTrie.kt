package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Prefix trie over VFS paths for fast completion: complete a partial
 * segment, list everything under a prefix, and find paths by file name
 * prefix across the whole tree.
 */
public class PathTrie {
    private class Node {
        val children = LinkedHashMap<String, Node>()
        var isFile: Boolean = false
        var path: VPath? = null
    }

    private val root = Node()
    private var fileCount: Int = 0

    public fun insert(path: VPath) {
        var node = root
        for (segment in path.segments) {
            node = node.children.getOrPut(segment) { Node() }
        }
        if (!node.isFile) fileCount++
        node.isFile = true
        node.path = path
    }

    public fun insertAll(paths: Iterable<VPath>) {
        for (path in paths) insert(path)
    }

    public fun remove(path: VPath): Boolean {
        val stack = ArrayList<Pair<Node, String>>()
        var node = root
        for (segment in path.segments) {
            val next = node.children[segment] ?: return false
            stack += node to segment
            node = next
        }
        if (!node.isFile) return false
        node.isFile = false
        node.path = null
        fileCount--
        for ((parent, segment) in stack.asReversed()) {
            val child = parent.children[segment] ?: break
            if (child.children.isEmpty() && !child.isFile) {
                parent.children.remove(segment)
            } else {
                break
            }
        }
        return true
    }

    public fun contains(path: VPath): Boolean {
        var node = root
        for (segment in path.segments) {
            node = node.children[segment] ?: return false
        }
        return node.isFile
    }

    public val size: Int get() = fileCount

    private fun nodeAt(prefix: VPath): Node? {
        var node = root
        for (segment in prefix.segments) {
            node = node.children[segment] ?: return null
        }
        return node
    }

    /** Immediate child segment names under [prefix], sorted. */
    public fun childNames(prefix: VPath): List<String> = nodeAt(prefix)?.children?.keys?.sorted() ?: emptyList()

    /** Completions for a partial last segment under [parent]. */
    public fun complete(parent: VPath, partial: String): List<String> = childNames(parent).filter {
        it.startsWith(partial, ignoreCase = true)
    }

    /** All file paths at or under [prefix]. */
    public fun under(prefix: VPath): List<VPath> {
        val start = nodeAt(prefix) ?: return emptyList()
        val out = ArrayList<VPath>()
        collect(start, out)
        return out.sortedBy { it.value }
    }

    private fun collect(node: Node, out: MutableList<VPath>) {
        if (node.isFile) node.path?.let { out += it }
        for (child in node.children.values) {
            collect(child, out)
        }
    }

    /** Files whose name starts with [namePrefix], anywhere in the tree. */
    public fun byNamePrefix(namePrefix: String): List<VPath> {
        val out = ArrayList<VPath>()
        collectByName(root, namePrefix.lowercase(), out)
        return out.sortedBy { it.value }
    }

    private fun collectByName(node: Node, prefix: String, out: MutableList<VPath>) {
        for ((segment, child) in node.children) {
            if (child.isFile &&
                segment.lowercase().startsWith(prefix)
            ) {
                child.path?.let { out += it }
            }
            collectByName(child, prefix, out)
        }
    }

    /** Longest common prefix path of everything inserted. */
    public fun commonPrefix(): VPath {
        var node = root
        val segments = ArrayList<String>()
        while (node.children.size == 1 && !node.isFile) {
            val (segment, child) = node.children.entries.first()
            segments += segment
            node = child
        }
        return if (segments.isEmpty()) {
            VPath.ROOT
        } else {
            VPath.of("/" + segments.joinToString("/"))
        }
    }

    public companion object {
        public fun of(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): PathTrie {
            val trie = PathTrie()
            for (stat in vfs.walk(root)) {
                trie.insert(stat.path)
            }
            return trie
        }
    }
}

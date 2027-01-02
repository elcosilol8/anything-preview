package dev.rotalexdev.anything.preview.unified.ir.diff

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.Semantics
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import java.security.MessageDigest
import java.util.IdentityHashMap

/**
 * Canonical structural hashing of IR subtrees (decision 9A: hot reload
 * incremental with IR diff from day zero).
 *
 * Two subtrees with the same [SubtreeHash] are interchangeable for layout
 * and paint. The encoding is length-prefixed everywhere, so no pair of
 * distinct trees can collide by concatenation ambiguity; the digest is
 * SHA-256 over that encoding.
 *
 * Deliberately excluded by default:
 * - [UiNode.span]: typing shifts spans of unchanged nodes; including it
 *   would dirty the whole tree on every keystroke.
 * - [UiNode.bounds]: layout output, not input. Hashing it would make a
 *   laid-out tree never match its freshly evaluated twin.
 *
 * Prop order is normalized (sorted by key): frontends do not promise a
 * stable insertion order across evaluations, and order carries no layout
 * or paint meaning in the render vocabulary.
 */
public data class HashConfig(
    public val includeSpan: Boolean = false,
    public val includeSemantics: Boolean = true,
    public val includeActions: Boolean = true,
) {
    public companion object {
        /** Layout+paint identity: span/bounds ignored. The hot-reload default. */
        public val RENDER: HashConfig = HashConfig()

        /** Everything except bounds, for exact round-trip checks. */
        public val EXACT: HashConfig = HashConfig(includeSpan = true)
    }
}

/** SHA-256 of a canonical subtree encoding, lowercase hex (64 chars). */
@JvmInline
public value class SubtreeHash(public val hex: String) {
    init {
        require(hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) {
            "SubtreeHash must be 64 lowercase hex chars"
        }
    }

    override fun toString(): String = hex.take(12)

    public companion object {
        public fun sha256(bytes: ByteArray): SubtreeHash =
            SubtreeHash(MessageDigest.getInstance("SHA-256").digest(bytes).toHex())

        public fun sha256(text: String): SubtreeHash = sha256(text.toByteArray(Charsets.UTF_8))
    }
}

internal fun ByteArray.toHex(): String {
    val digits = "0123456789abcdef"
    val out = StringBuilder(size * 2)
    for (byte in this) {
        out.append(digits[(byte.toInt() ushr 4) and 0xF])
        out.append(digits[byte.toInt() and 0xF])
    }
    return out.toString()
}

/**
 * Length-prefixed canonical writer: `tag<len>:<value>;` per field.
 * Public because render-side cache keys (preview-render) must encode
 * with exactly the same discipline as subtree hashes.
 */
public class CanonicalWriter {
    private val out = StringBuilder()

    fun field(tag: String, value: String?): CanonicalWriter = apply {
        out.append(tag)
        if (value == null) {
            out.append("-1:;")
        } else {
            out.append(value.length).append(':').append(value).append(';')
        }
    }

    fun field(tag: String, value: Boolean): CanonicalWriter = field(tag, if (value) "1" else "0")

    fun field(tag: String, value: Int): CanonicalWriter = field(tag, value.toString())

    fun field(tag: String, value: Long): CanonicalWriter = field(tag, value.toString())

    /** Raw IEEE-754 bits: -0.0 and 0.0 differ, NaN cannot occur in IR values. */
    fun field(tag: String, value: Double): CanonicalWriter =
        field(tag, java.lang.Double.doubleToRawLongBits(value).toString(16))

    fun field(tag: String, value: Float): CanonicalWriter =
        field(tag, java.lang.Float.floatToRawIntBits(value).toString(16))

    fun open(tag: String): CanonicalWriter = apply { out.append(tag).append('{') }
    fun close(): CanonicalWriter = apply { out.append('}') }

    fun build(): String = out.toString()
}

public fun CanonicalWriter.propValue(value: PropValue): CanonicalWriter {
    when (value) {
        is PropValue.Str -> field("s", value.value)
        is PropValue.Num -> field("n", value.value)
        is PropValue.Bool -> field("b", value.value)
        is PropValue.Color -> field("c", value.argb)
        is PropValue.Dim -> {
            field("d", value.value)
            field("u", value.unit.name)
        }
        is PropValue.EnumVal -> {
            field("e", value.type)
            field("v", value.name)
        }
        is PropValue.ListVal -> {
            open("l")
            field("size", value.items.size)
            for (item in value.items) propValue(item)
            close()
        }
        is PropValue.MapVal -> {
            open("m")
            for ((key, entry) in value.entries.toSortedMap()) {
                field("k", key)
                propValue(entry)
            }
            close()
        }
        is PropValue.Ref -> {
            field("r", value.kind.id)
            field("v", value.name)
        }
        PropValue.Null -> field("z", null as String?)
    }
    return this
}

internal fun CanonicalWriter.props(props: Props): CanonicalWriter {
    open("props")
    for ((key, value) in props.asMap().toSortedMap()) {
        field("k", key)
        propValue(value)
    }
    return close()
}

internal fun CanonicalWriter.insets(tag: String, insets: Insets?): CanonicalWriter {
    if (insets == null) return field(tag, null as String?)
    open(tag)
    field("l", insets.left)
    field("t", insets.top)
    field("r", insets.right)
    field("b", insets.bottom)
    return close()
}

internal fun CanonicalWriter.sizeSpec(tag: String, spec: SizeSpec?): CanonicalWriter {
    when (spec) {
        null -> field(tag, null as String?)
        is SizeSpec.Fixed -> field(tag, "fixed").field("dp", spec.dp)
        SizeSpec.Fill -> field(tag, "fill")
        SizeSpec.Wrap -> field(tag, "wrap")
        is SizeSpec.Fraction -> field(tag, "fraction").field("f", spec.fraction)
        is SizeSpec.Calc -> field(tag, "calc").field("f", spec.fraction).field("dp", spec.dp)
    }
    return this
}

internal fun CanonicalWriter.border(border: Border?): CanonicalWriter {
    if (border == null) return field("border", null as String?)
    open("border")
    field("w", border.width)
    field("c", border.color.argb)
    if (border.cornerRadiusDp == null) field("r", null as String?) else field("r", border.cornerRadiusDp)
    return close()
}

internal fun CanonicalWriter.style(style: Style): CanonicalWriter {
    open("style")
    insets("padding", style.padding)
    insets("margin", style.margin)
    if (style.background == null) field("bg", null as String?) else field("bg", style.background.argb)
    if (style.cornerRadius == null) field("corner", null as String?) else field("corner", style.cornerRadius)
    if (style.alpha == null) field("alpha", null as String?) else field("alpha", style.alpha)
    if (style.elevation == null) field("elev", null as String?) else field("elev", style.elevation)
    border(style.border)
    sizeSpec("width", style.width)
    sizeSpec("height", style.height)
    if (style.weight == null) field("weight", null as String?) else field("weight", style.weight)
    return close()
}

internal fun CanonicalWriter.semantics(semantics: Semantics): CanonicalWriter {
    open("sem")
    field("role", semantics.role?.name)
    field("label", semantics.label)
    field("tag", semantics.testTag)
    field("state", semantics.stateDescription)
    field("heading", semantics.heading)
    field("disabled", semantics.disabled)
    field("actions", semantics.actions.size)
    for (action in semantics.actions) {
        field("id", action.id)
        field("label", action.label)
    }
    return close()
}

/** Canonical encoding of one node's own fields (not its children). */
public fun canonicalNodeHeader(node: UiNode, config: HashConfig = HashConfig.RENDER): String {
    val writer = CanonicalWriter()
    writer.open("node")
    writer.field("kind", node.kind.id)
    writer.field("id", node.id)
    writer.props(node.props)
    writer.style(node.style)
    if (config.includeSemantics) writer.semantics(node.semantics)
    if (config.includeActions) {
        writer.field("actions", node.actions.size)
        for (action in node.actions) {
            writer.field("id", action.id)
            writer.field("label", action.label)
        }
    }
    if (config.includeSpan) {
        val span = node.span
        if (span == null) {
            writer.field("span", null as String?)
        } else {
            writer.open("span")
            writer.field("sl", span.startLine)
            writer.field("sc", span.startColumn)
            writer.field("el", span.endLine)
            writer.field("ec", span.endColumn)
            writer.field("file", span.file)
            writer.field("so", span.startOffset?.toString())
            writer.field("eo", span.endOffset?.toString())
            writer.close()
        }
    }
    writer.close()
    return writer.build()
}

/** Canonical encoding of a whole subtree. Prefer [SubtreeHasher] for trees. */
public fun canonicalSubtree(node: UiNode, config: HashConfig = HashConfig.RENDER): String {
    val writer = CanonicalWriter()
    writeSubtree(writer, node, config)
    return writer.build()
}

private fun writeSubtree(writer: CanonicalWriter, node: UiNode, config: HashConfig) {
    writer.field("header", canonicalNodeHeader(node, config))
    writer.open("children")
    writer.field("size", node.children.size)
    for (child in node.children) writeSubtree(writer, child, config)
    writer.close()
}

/**
 * Memoizing subtree hasher. Identity-keyed: the same [UiNode] instance
 * (shared subtree between evaluations, or revisited by diff + layout +
 * paint in one hot-reload pass) is hashed once. Not thread-safe; one
 * hasher per render pass / session thread.
 */
public class SubtreeHasher(public val config: HashConfig = HashConfig.RENDER) {
    private val memo: IdentityHashMap<UiNode, SubtreeHash> = IdentityHashMap()

    public var computed: Int = 0
        private set
    public var memoHits: Int = 0
        private set

    public fun hash(node: UiNode): SubtreeHash {
        memo[node]?.let {
            memoHits++
            return it
        }
        val writer = CanonicalWriter()
        writer.field("header", canonicalNodeHeader(node, config))
        writer.open("children")
        writer.field("size", node.children.size)
        for (child in node.children) writer.field("child", hash(child).hex)
        writer.close()
        val result = SubtreeHash.sha256(writer.build())
        memo[node] = result
        computed++
        return result
    }

    /** Hash of the node's own fields only; equal headers + equal child hashes = equal subtree. */
    public fun headerHash(node: UiNode): SubtreeHash = SubtreeHash.sha256(canonicalNodeHeader(node, config))

    public fun clear() {
        memo.clear()
        computed = 0
        memoHits = 0
    }
}

/** One-shot subtree hash without memoization. */
public fun UiNode.subtreeHash(config: HashConfig = HashConfig.RENDER): SubtreeHash = SubtreeHasher(config).hash(this)

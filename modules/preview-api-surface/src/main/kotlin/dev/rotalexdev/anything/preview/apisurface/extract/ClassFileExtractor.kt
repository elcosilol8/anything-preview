package dev.rotalexdev.anything.preview.apisurface.extract

import dev.rotalexdev.anything.preview.apisurface.ApiAnnotation
import dev.rotalexdev.anything.preview.apisurface.ApiDeclaration
import dev.rotalexdev.anything.preview.apisurface.ApiParam
import dev.rotalexdev.anything.preview.apisurface.ApiType
import dev.rotalexdev.anything.preview.apisurface.DeclKind
import dev.rotalexdev.anything.preview.apisurface.Deprecation
import dev.rotalexdev.anything.preview.apisurface.Origin
import dev.rotalexdev.anything.preview.apisurface.OriginKind
import dev.rotalexdev.anything.preview.apisurface.Visibility

/**
 * Extracts the API surface from a JVM `.class` file — pure Kotlin over the
 * class-file format (JVMS §4): constant pool, access flags, this/super/
 * interfaces, fields and methods with descriptors, `Deprecated`,
 * `RuntimeVisibleAnnotations` (this is how `@Composable` is detected in a
 * binary jar) and `Signature` (generic type text kept raw).
 *
 * Why hand-rolled instead of ASM / BCEL / ClassGraph (libraries-first)?
 * Those are excellent bytecode *manipulation/scanning* libraries, but they
 * are dependencies every preview host would ship forever to read names and
 * descriptors — and ClassGraph additionally wants to scan classpaths.
 * Declaration extraction needs a bounded, stable subset of a frozen format;
 * ~300 lines with no dependency beats a permanent dependency here. If a
 * future need (bytecode rewriting, stack maps) appears, that is when ASM
 * earns its place, behind this same interface.
 *
 * Limits, declared: parameter *names* and *defaults* do not exist in class
 * files (Kotlin defaults compile to `$default` synthetics, skipped), so
 * binary extraction yields names/types/annotations only — a sources jar of
 * the same artifact merges over it and restores names/defaults/docs.
 * Malformed/truncated input returns what was read plus no exception.
 */
public object ClassFileExtractor {

    public data class Result(
        public val declarations: List<ApiDeclaration>,
        /** True when `kotlin.Metadata` is present: a Kotlin-compiled class. */
        public val isKotlinClass: Boolean,
        public val error: String? = null,
    )

    public fun extract(bytes: ByteArray, path: String, originKind: OriginKind = OriginKind.CLASS_FILE): Result = try {
        Reader(bytes).read(path, originKind)
    } catch (e: Exception) {
        Result(emptyList(), false, "class file $path: ${e.message ?: e.javaClass.simpleName}")
    }

    private class Reader(private val bytes: ByteArray) {
        private var pos = 0
        private val utf8 = HashMap<Int, String>()
        private val classNameIndex = HashMap<Int, Int>() // cp index -> utf8 index

        private fun u1(): Int = bytes[pos++].toInt() and 0xFF
        private fun u2(): Int = (u1() shl 8) or u1()
        private fun u4(): Long =
            (u1().toLong() shl 24) or (u1().toLong() shl 16) or (u1().toLong() shl 8) or u1().toLong()
        private fun skip(count: Int) {
            pos += count
        }

        fun read(path: String, originKind: OriginKind): Result {
            require(u4() == 0xCAFEBABEL) { "bad magic" }
            u2()
            u2() // minor, major
            readConstantPool()
            val access = u2()
            val thisClass = className(u2())
            val superClass = u2().let { if (it == 0) "" else className(it) }
            val interfaces = List(u2()) { className(u2()) }
            val origin = Origin(originKind, path)
            val namespace = thisClass.substringBeforeLast('.', "")
            val simpleName = thisClass.substringAfterLast('.').substringAfterLast('$')
            val isInner = '$' in thisClass.substringAfterLast('.')
            val owner = if (isInner) {
                thisClass.substringBeforeLast('$').replace('$', '.')
            } else {
                ""
            }
            val kind = when {
                access and ACC_ANNOTATION != 0 -> DeclKind.ANNOTATION_CLASS
                access and ACC_ENUM != 0 -> DeclKind.ENUM
                access and ACC_INTERFACE != 0 -> DeclKind.INTERFACE
                else -> DeclKind.CLASS
            }
            val fields = readMembers(isMethod = false, owner = thisClass, origin = origin)
            val methods = readMembers(isMethod = true, owner = thisClass, origin = origin)
            val classAttrs = readAttributes()
            val annotations = classAttrs.annotations
            val isKotlin = annotations.any { it.simpleName == "Metadata" }
            // File facades (FooKt) hold top-level functions: their members are
            // top-level API, so owner is dropped for them by the caller merge;
            // here they stay owned by the facade, which is the binary truth.
            val typeDecl = ApiDeclaration(
                kind = kind, name = simpleName,
                namespace = if (owner.isEmpty()) namespace else "",
                owner = owner,
                supertypes = (listOf(superClass) + interfaces)
                    .filter { it.isNotEmpty() && it != "java.lang.Object" }
                    .map { ApiType(it) },
                annotations = annotations,
                visibility = visibilityOf(access),
                modifiers = modifiersOf(access),
                deprecation = if (classAttrs.deprecated) Deprecation() else null,
                origin = origin,
            )
            val members = (fields + methods).filterNot { decl ->
                // Synthetics are compiler plumbing, not API: $default, access$,
                // lambda bodies, bridges' targets keep the real declaration.
                decl.name.contains('$') ||
                    "synthetic" in decl.modifiers ||
                    "bridge" in decl.modifiers
            }
            return Result(listOf(typeDecl) + members, isKotlin)
        }

        private fun readConstantPool() {
            val count = u2()
            var i = 1
            while (i < count) {
                when (val tag = u1()) {
                    1 -> { // Utf8
                        val len = u2()
                        utf8[i] = String(bytes, pos, len, Charsets.UTF_8)
                        skip(len)
                    }
                    7 -> classNameIndex[i] = u2() // Class
                    8, 16, 19, 20 -> u2() // String, MethodType, Module, Package
                    15 -> {
                        u1()
                        u2()
                    } // MethodHandle
                    3, 4 -> skip(4) // Integer, Float
                    5, 6 -> {
                        skip(8)
                        i++
                    } // Long, Double: two slots
                    9, 10, 11, 12, 17, 18 -> {
                        u2()
                        u2()
                    } // refs, NameAndType, Dynamic, InvokeDynamic
                    else -> throw IllegalArgumentException("unknown constant pool tag $tag at $i")
                }
                i++
            }
        }

        private fun className(cpIndex: Int): String {
            val nameIndex = classNameIndex[cpIndex] ?: return ""
            return (utf8[nameIndex] ?: "").replace('/', '.')
        }

        private class Attrs(
            val annotations: List<ApiAnnotation> = emptyList(),
            val deprecated: Boolean = false,
            val signature: String = "",
        )

        private fun readMembers(isMethod: Boolean, owner: String, origin: Origin): List<ApiDeclaration> {
            val count = u2()
            val out = ArrayList<ApiDeclaration>(count)
            repeat(count) {
                val access = u2()
                val name = utf8[u2()] ?: ""
                val descriptor = utf8[u2()] ?: ""
                val attrs = readAttributes()
                val visibility = visibilityOf(access)
                val modifiers = modifiersOf(access)
                val deprecation = if (attrs.deprecated) Deprecation() else null
                if (isMethod) {
                    val (params, returnType) = parseMethodDescriptor(descriptor)
                    val isCtor = name == "<init>"
                    if (name != "<clinit>") {
                        out += ApiDeclaration(
                            kind = if (isCtor) DeclKind.CONSTRUCTOR else DeclKind.FUNCTION,
                            name = if (isCtor) owner.substringAfterLast('.').substringAfterLast('$') else name,
                            owner = owner.replace('$', '.'),
                            params = params.mapIndexed { idx, type ->
                                ApiParam("arg$idx", type, isVararg = "varargs" in modifiers && idx == params.lastIndex)
                            },
                            returnType = returnType,
                            annotations = attrs.annotations,
                            visibility = visibility, modifiers = modifiers,
                            deprecation = deprecation, origin = origin,
                        )
                    }
                } else {
                    val isEnumEntry = access and ACC_ENUM != 0
                    out += ApiDeclaration(
                        kind = if (isEnumEntry) DeclKind.ENUM_ENTRY else DeclKind.FIELD,
                        name = name, owner = owner.replace('$', '.'),
                        returnType = parseFieldDescriptor(descriptor).first,
                        annotations = attrs.annotations,
                        visibility = visibility, modifiers = modifiers,
                        deprecation = deprecation, origin = origin,
                    )
                }
            }
            return out
        }

        private fun readAttributes(): Attrs {
            val count = u2()
            var annotations: List<ApiAnnotation> = emptyList()
            var deprecated = false
            var signature = ""
            repeat(count) {
                val name = utf8[u2()] ?: ""
                val length = u4().toInt()
                val start = pos
                when (name) {
                    "Deprecated" -> deprecated = true
                    "RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations" ->
                        annotations = annotations + readAnnotations()
                    "Signature" -> signature = utf8[u2()] ?: ""
                }
                pos = start + length
            }
            return Attrs(annotations, deprecated, signature)
        }

        private fun readAnnotations(): List<ApiAnnotation> {
            val count = u2()
            val out = ArrayList<ApiAnnotation>(count)
            repeat(count) { out += readAnnotation() }
            return out
        }

        private fun readAnnotation(): ApiAnnotation {
            val typeDescriptor = utf8[u2()] ?: ""
            val name = parseFieldDescriptor(typeDescriptor).first.raw
            val pairs = u2()
            val args = ArrayList<String>()
            repeat(pairs) {
                val elementName = utf8[u2()] ?: ""
                args += "$elementName=${readElementValue()}"
            }
            return ApiAnnotation(name, args.joinToString(", "))
        }

        private fun readElementValue(): String = when (val tag = u1().toChar()) {
            'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z', 's' -> utf8[u2()] ?: ""
            'e' -> {
                val type = utf8[u2()] ?: ""
                val const = utf8[u2()] ?: ""
                "$type.$const"
            }
            'c' -> utf8[u2()] ?: ""
            '@' -> readAnnotation().let { "@${it.name}(${it.arguments})" }
            '[' -> List(u2()) { readElementValue() }.joinToString(", ", "[", "]")
            else -> throw IllegalArgumentException("unknown element value tag $tag")
        }
    }

    private fun visibilityOf(access: Int): Visibility = when {
        access and ACC_PUBLIC != 0 -> Visibility.PUBLIC
        access and ACC_PROTECTED != 0 -> Visibility.PROTECTED
        access and ACC_PRIVATE != 0 -> Visibility.PRIVATE
        else -> Visibility.INTERNAL
    }

    private fun modifiersOf(access: Int): Set<String> {
        val out = LinkedHashSet<String>()
        if (access and ACC_STATIC != 0) out += "static"
        if (access and ACC_FINAL != 0) out += "final"
        if (access and ACC_ABSTRACT != 0) out += "abstract"
        if (access and ACC_SYNTHETIC != 0) out += "synthetic"
        if (access and ACC_BRIDGE != 0) out += "bridge"
        if (access and ACC_VARARGS != 0) out += "varargs"
        if (access and ACC_NATIVE != 0) out += "native"
        return out
    }

    /**
     * Parses a field descriptor at [from]: `Ljava/lang/String;`, `I`, `[[B`.
     * Returns the type and the index just past it. Unknown codes degrade to
     * the raw remainder instead of throwing.
     */
    public fun parseFieldDescriptor(descriptor: String, from: Int = 0): Pair<ApiType, Int> {
        var i = from
        var arrayDims = 0
        while (i < descriptor.length && descriptor[i] == '[') {
            arrayDims++
            i++
        }
        if (i >= descriptor.length) return ApiType.UNKNOWN to i
        val base = when (descriptor[i]) {
            'B' -> "Byte"
            'C' -> "Char"
            'D' -> "Double"
            'F' -> "Float"
            'I' -> "Int"
            'J' -> "Long"
            'S' -> "Short"
            'Z' -> "Boolean"
            'V' -> "Unit"
            'L' -> {
                val end = descriptor.indexOf(';', i)
                if (end < 0) return ApiType(descriptor.substring(i)) to descriptor.length
                val name = descriptor.substring(i + 1, end).replace('/', '.').replace('$', '.')
                i = end
                name
            }
            else -> return ApiType(descriptor.substring(i)) to descriptor.length
        }
        i++
        val raw = base + "[]".repeat(arrayDims)
        return ApiType(raw) to i
    }

    /** `(Landroidx/compose/ui/Modifier;I)Ljava/lang/String;` -> params + return. */
    public fun parseMethodDescriptor(descriptor: String): Pair<List<ApiType>, ApiType> {
        if (!descriptor.startsWith("(")) return emptyList<ApiType>() to ApiType.UNKNOWN
        val params = ArrayList<ApiType>()
        var i = 1
        while (i < descriptor.length && descriptor[i] != ')') {
            val (type, next) = parseFieldDescriptor(descriptor, i)
            params += type
            i = if (next > i) next else i + 1
        }
        val returnType = if (i + 1 < descriptor.length) {
            parseFieldDescriptor(descriptor, i + 1).first
        } else {
            ApiType.UNIT
        }
        return params to returnType
    }

    private const val ACC_PUBLIC = 0x0001
    private const val ACC_PRIVATE = 0x0002
    private const val ACC_PROTECTED = 0x0004
    private const val ACC_STATIC = 0x0008
    private const val ACC_FINAL = 0x0010
    private const val ACC_BRIDGE = 0x0040
    private const val ACC_VARARGS = 0x0080
    private const val ACC_NATIVE = 0x0100
    private const val ACC_INTERFACE = 0x0200
    private const val ACC_ABSTRACT = 0x0400
    private const val ACC_SYNTHETIC = 0x1000
    private const val ACC_ANNOTATION = 0x2000
    private const val ACC_ENUM = 0x4000
}

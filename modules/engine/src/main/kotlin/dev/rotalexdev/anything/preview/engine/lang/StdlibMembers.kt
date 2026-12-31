package dev.rotalexdev.anything.preview.engine.lang

/**
 * Stdlib member surface for scalar values (String, numbers, Char,
 * Boolean, ranges, StringBuilder) plus the `Any` scope functions.
 * Collection members live in StdlibCollections.kt. Unknown members
 * return null so user extensions still get their chance.
 */

internal fun Interpreter.stdlibMemberValue(receiver: Value, name: String): Value? = when (name) {
    "size" -> collectionSize(receiver)?.let { VInt(it) }
    "length" -> when (receiver) {
        is VString -> VInt(receiver.value.length)
        is VHost -> (receiver.host as? StringBuilder)?.let { VInt(it.length) }
        else -> null
    }
    "indices" -> collectionSize(receiver)?.let { VRange(0, (it - 1).toLong()) }
    "lastIndex" -> collectionSize(receiver)?.let { VInt(it - 1) }
    "keys" -> (receiver as? VMap)?.let { VSet(it.entries.keys.toMutableSet(), mutable = false) }
    "values" -> (receiver as? VMap)?.let { VList(it.entries.values.toMutableList(), mutable = false) }
    "entries" -> (receiver as? VMap)?.let { map ->
        VSet(
            map.entries.entries.map { (k, v) -> makePair(listOf(k, v), LangSpan.NONE) }
                .toMutableSet(),
            mutable = false,
        )
    }
    "first" -> (receiver as? VRange)?.let { rangeBound(it, first = true) }
    "last" -> (receiver as? VRange)?.let { rangeBound(it, first = false) }
    "step" -> (receiver as? VRange)?.let { VInt(it.step.toInt()) }
    "code" -> (receiver as? VChar)?.let { VInt(it.value.code) }
    "isInitialized" -> null
    else -> null
}

private fun rangeBound(range: VRange, first: Boolean): Value {
    val raw = if (first) range.start else range.endInclusive
    return if (range.charRange) VChar(raw.toInt().toChar()) else VInt(raw.toInt())
}

internal fun collectionSize(receiver: Value): Int? = when (receiver) {
    is VList -> receiver.items.size
    is VSet -> receiver.items.size
    is VArray -> receiver.items.size
    is VMap -> receiver.entries.size
    is VString -> receiver.value.length
    else -> null
}

internal fun Interpreter.stdlibMemberFunction(receiver: Value, name: String): Value? {
    if (name !in KNOWN_MEMBER_FUNCTIONS) return null
    return VNative(name, 0..8, receiver = receiver) { interp, args, named, span ->
        val evaluated = args.map { EvaluatedArg(null, it, false) } +
            named.map { EvaluatedArg(it.key, it.value, false) }
        interp.stdlibMemberCall(receiver, name, evaluated, interp.globalEnv(null), span)
            ?: throw LangRuntimeException("unresolved member '$name'", span)
    }
}

internal fun Interpreter.stdlibMemberCall(
    receiver: Value,
    name: String,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
    probe: Boolean = false,
): Value? {
    scopeFunction(receiver, name, args, span)?.let { return it }
    anyMember(receiver, name, args, span)?.let { return it }
    when (receiver) {
        is VString -> stringMember(receiver, name, args, span)?.let { return it }
        is VChar -> charMember(receiver, name, args, span)?.let { return it }
        is VBool -> boolMember(receiver, name, args, span)?.let { return it }
        is VRange -> rangeMember(receiver, name, args, span)?.let { return it }
        is VHost -> hostMember(receiver, name, args, span)?.let { return it }
        else -> Unit
    }
    if (receiver.isNumber()) numberMember(receiver, name, args, span)?.let { return it }
    return collectionMember(receiver, name, args, env, span, probe)
}

private fun Interpreter.scopeFunction(
    receiver: Value,
    name: String,
    args: List<EvaluatedArg>,
    span: LangSpan,
): Value? {
    val lambda = args.firstOrNull()?.value ?: return null
    return when (name) {
        "let" -> callLambda(lambda, listOf(receiver), span)
        "run" -> callLambda(lambda, emptyList(), span, receiver = receiver)
        "apply" -> {
            callLambda(lambda, emptyList(), span, receiver = receiver)
            receiver
        }
        "also" -> {
            callLambda(lambda, listOf(receiver), span)
            receiver
        }
        "takeIf" -> if (callLambda(lambda, listOf(receiver), span).truthy(span)) receiver else VNull
        "takeUnless" -> if (callLambda(lambda, listOf(receiver), span).truthy(span)) VNull else receiver
        else -> null
    }
}

private fun Interpreter.anyMember(receiver: Value, name: String, args: List<EvaluatedArg>, span: LangSpan): Value? =
    when (name) {
        "toString" -> VString(renderValue(receiver))
        "hashCode" -> VInt(valueHash(receiver))
        "equals" -> VBool(valuesEqual(receiver, args.firstOrNull()?.value ?: VNull))
        "to" -> makePair(listOf(receiver, args.firstOrNull()?.value ?: VNull), span)
        else -> null
    }

private fun argString(args: List<EvaluatedArg>, index: Int): String =
    (args.getOrNull(index)?.value as? VString)?.value ?: ""

private fun argInt(args: List<EvaluatedArg>, index: Int, default: Int = 0): Int =
    args.getOrNull(index)?.value?.asLong()?.toInt() ?: default

private fun argBool(args: List<EvaluatedArg>, index: Int): Boolean =
    (args.getOrNull(index)?.value as? VBool)?.value ?: false

internal fun Interpreter.stringMember(
    receiver: VString,
    name: String,
    args: List<EvaluatedArg>,
    span: LangSpan,
): Value? {
    val s = receiver.value
    return when (name) {
        "uppercase" -> VString(s.uppercase())
        "lowercase" -> VString(s.lowercase())
        "trim" -> VString(s.trim())
        "trimStart" -> VString(s.trimStart())
        "trimEnd" -> VString(s.trimEnd())
        "trimIndent" -> VString(s.trimIndent())
        "isEmpty" -> VBool(s.isEmpty())
        "isNotEmpty" -> VBool(s.isNotEmpty())
        "isBlank" -> VBool(s.isBlank())
        "isNotBlank" -> VBool(s.isNotBlank())
        "contains" -> VBool(stringContains(s, args))
        "startsWith" -> VBool(s.startsWith(argString(args, 0), argBool(args, 1)))
        "endsWith" -> VBool(s.endsWith(argString(args, 0), argBool(args, 1)))
        "indexOf" -> VInt(s.indexOf(argString(args, 0), argInt(args, 1)))
        "lastIndexOf" -> VInt(s.lastIndexOf(argString(args, 0)))
        "substring" -> stringSubstring(s, args)
        "take" -> VString(s.take(argInt(args, 0)))
        "drop" -> VString(s.drop(argInt(args, 0)))
        "takeLast" -> VString(s.takeLast(argInt(args, 0)))
        "dropLast" -> VString(s.dropLast(argInt(args, 0)))
        "padStart" -> VString(s.padStart(argInt(args, 0), padChar(args)))
        "padEnd" -> VString(s.padEnd(argInt(args, 0), padChar(args)))
        "repeat" -> VString(s.repeat(argInt(args, 0)))
        "replace" -> VString(s.replace(argString(args, 0), argString(args, 1), argBool(args, 2)))
        "replaceFirst" -> VString(s.replaceFirst(argString(args, 0), argString(args, 1)))
        "removePrefix" -> VString(s.removePrefix(argString(args, 0)))
        "removeSuffix" -> VString(s.removeSuffix(argString(args, 0)))
        "removeSurrounding" -> VString(s.removeSurrounding(argString(args, 0)))
        "split" -> VList(
            s.split(argString(args, 0)).map { VString(it) }.toMutableList(),
            mutable = false,
        )
        "lines" -> VList(s.lines().map { VString(it) }.toMutableList(), mutable = false)
        "reversed" -> VString(s.reversed())
        "first" -> s.firstOrNull()?.let { VChar(it) } ?: throw noSuchElement(span)
        "last" -> s.lastOrNull()?.let { VChar(it) } ?: throw noSuchElement(span)
        "firstOrNull" -> s.firstOrNull()?.let { VChar(it) } ?: VNull
        "lastOrNull" -> s.lastOrNull()?.let { VChar(it) } ?: VNull
        "getOrNull" -> s.getOrNull(argInt(args, 0))?.let { VChar(it) } ?: VNull
        "toInt" -> parseNumber(s, span) { VInt(it.toInt()) }
        "toIntOrNull" -> s.toIntOrNull()?.let { VInt(it) } ?: VNull
        "toLong" -> parseNumber(s, span) { VLong(it.toLong()) }
        "toLongOrNull" -> s.toLongOrNull()?.let { VLong(it) } ?: VNull
        "toDouble" -> parseNumber(s, span) { VDouble(it.toDouble()) }
        "toDoubleOrNull" -> s.toDoubleOrNull()?.let { VDouble(it) } ?: VNull
        "toFloat" -> parseNumber(s, span) { VFloat(it.toFloat()) }
        "toBoolean" -> VBool(s.toBoolean())
        "toBooleanStrictOrNull" -> s.toBooleanStrictOrNull()?.let { VBool(it) } ?: VNull
        "compareTo" -> VInt(s.compareTo(argString(args, 0), argBool(args, 1)))
        "equals" -> VBool(s.equals(argString(args, 0), argBool(args, 1)))
        "toList" -> VList(s.map { VChar(it) }.toMutableList(), mutable = false)
        "filter" -> stringFilter(s, args, span)
        "map" -> stringMap(s, args, span)
        "forEach" -> {
            val lambda = args.first().value
            s.forEach { callLambda(lambda, listOf(VChar(it)), span) }
            VUnit
        }
        "any" -> stringAnyAll(s, args, span, any = true)
        "all" -> stringAnyAll(s, args, span, any = false)
        "count" -> stringCount(s, args, span)
        "format" -> VString(formatString(s, args))
        else -> null
    }
}

private fun stringContains(s: String, args: List<EvaluatedArg>): Boolean {
    val needle = args.firstOrNull()?.value
    return when (needle) {
        is VString -> s.contains(needle.value, argBool(args, 1))
        is VChar -> s.contains(needle.value, argBool(args, 1))
        else -> false
    }
}

private fun stringSubstring(s: String, args: List<EvaluatedArg>): Value {
    val range = args.firstOrNull()?.value as? VRange
    return if (range != null) {
        VString(s.substring(range.start.toInt(), range.endInclusive.toInt() + 1))
    } else if (args.size >= 2) {
        VString(s.substring(argInt(args, 0), argInt(args, 1)))
    } else {
        VString(s.substring(argInt(args, 0)))
    }
}

private fun padChar(args: List<EvaluatedArg>): Char = (args.getOrNull(1)?.value as? VChar)?.value ?: ' '

private fun parseNumber(s: String, span: LangSpan, convert: (String) -> Value): Value = try {
    convert(s.trim())
} catch (error: NumberFormatException) {
    throw LangThrow(
        exceptionValue("NumberFormatException", listOf(VString(error.message ?: s))),
        span,
    )
}

private fun Interpreter.stringFilter(s: String, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = args.first().value
    return VString(s.filter { callLambda(lambda, listOf(VChar(it)), span).truthy(span) })
}

private fun Interpreter.stringMap(s: String, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = args.first().value
    val mapped = s.map { callLambda(lambda, listOf(VChar(it)), span) }
    return VList(mapped.toMutableList(), mutable = false)
}

private fun Interpreter.stringAnyAll(s: String, args: List<EvaluatedArg>, span: LangSpan, any: Boolean): Value {
    if (args.isEmpty()) return VBool(if (any) s.isNotEmpty() else true)
    val lambda = args.first().value
    val result = if (any) {
        s.any { callLambda(lambda, listOf(VChar(it)), span).truthy(span) }
    } else {
        s.all { callLambda(lambda, listOf(VChar(it)), span).truthy(span) }
    }
    return VBool(result)
}

private fun Interpreter.stringCount(s: String, args: List<EvaluatedArg>, span: LangSpan): Value {
    if (args.isEmpty()) return VInt(s.length)
    val lambda = args.first().value
    return VInt(s.count { callLambda(lambda, listOf(VChar(it)), span).truthy(span) })
}

private fun formatString(format: String, args: List<EvaluatedArg>): String {
    val values = args.map { arg ->
        when (val value = arg.value) {
            is VInt -> value.value
            is VLong -> value.value
            is VDouble -> value.value
            is VFloat -> value.value
            is VBool -> value.value
            is VChar -> value.value
            is VString -> value.value
            else -> renderValue(value)
        }
    }.toTypedArray<Any?>()
    return try {
        String.format(format, *values)
    } catch (error: RuntimeException) {
        format
    }
}

internal fun noSuchElement(span: LangSpan): LangThrow = LangThrow(
    exceptionValue("NoSuchElementException", listOf(VString("collection is empty"))),
    span,
)

private fun Interpreter.charMember(receiver: VChar, name: String, args: List<EvaluatedArg>, span: LangSpan): Value? {
    val c = receiver.value
    return when (name) {
        "isDigit" -> VBool(c.isDigit())
        "isLetter" -> VBool(c.isLetter())
        "isLetterOrDigit" -> VBool(c.isLetterOrDigit())
        "isWhitespace" -> VBool(c.isWhitespace())
        "isUpperCase" -> VBool(c.isUpperCase())
        "isLowerCase" -> VBool(c.isLowerCase())
        "uppercaseChar" -> VChar(c.uppercaseChar())
        "lowercaseChar" -> VChar(c.lowercaseChar())
        "digitToInt" -> VInt(c.digitToInt())
        "digitToIntOrNull" -> c.digitToIntOrNull()?.let { VInt(it) } ?: VNull
        "plus" -> VChar((c.code + (args.firstOrNull()?.value?.asLong() ?: 0)).toInt().toChar())
        "minus" -> charMinus(c, args)
        "compareTo" -> VInt(c.compareTo((args.first().value as VChar).value))
        "toString" -> VString(c.toString())
        else -> null
    }
}

private fun charMinus(c: Char, args: List<EvaluatedArg>): Value {
    val other = args.firstOrNull()?.value
    return if (other is VChar) {
        VInt(c.code - other.value.code)
    } else {
        VChar((c.code - (other?.asLong() ?: 0)).toInt().toChar())
    }
}

private fun boolMember(receiver: VBool, name: String, args: List<EvaluatedArg>, span: LangSpan): Value? {
    val other = (args.firstOrNull()?.value as? VBool)?.value ?: false
    return when (name) {
        "not" -> VBool(!receiver.value)
        "and" -> VBool(receiver.value && other)
        "or" -> VBool(receiver.value || other)
        "xor" -> VBool(receiver.value xor other)
        "compareTo" -> VInt(receiver.value.compareTo(other))
        else -> null
    }
}

private fun Interpreter.numberMember(receiver: Value, name: String, args: List<EvaluatedArg>, span: LangSpan): Value? =
    when (name) {
        "toInt" -> VInt(receiver.asDouble().toInt())
        "toLong" -> VLong(receiver.asDouble().toLong())
        "toDouble" -> VDouble(receiver.asDouble())
        "toFloat" -> VFloat(receiver.asDouble().toFloat())
        "toChar" -> VChar(receiver.asLong().toInt().toChar())
        "toString" -> VString(renderValue(receiver))
        "unaryMinus" -> negateNumber(receiver)
        "unaryPlus" -> receiver
        "inc" -> shiftNumber(receiver, 1)
        "dec" -> shiftNumber(receiver, -1)
        "compareTo" -> VInt(receiver.asDouble().compareTo(args.first().value.asDouble()))
        "coerceAtLeast" -> coerce(receiver, args.first().value, atLeast = true)
        "coerceAtMost" -> coerce(receiver, args.first().value, atLeast = false)
        "coerceIn" -> coerceIn(receiver, args)
        "until" -> VRange(receiver.asLong(), args.first().value.asLong() - 1)
        "downTo" -> VRange(receiver.asLong(), args.first().value.asLong(), step = -1)
        "rangeTo" -> VRange(receiver.asLong(), args.first().value.asLong())
        "rangeUntil" -> VRange(receiver.asLong(), args.first().value.asLong() - 1)
        "shl" -> VInt(receiver.asLong().toInt() shl args.first().value.asLong().toInt())
        "shr" -> VInt(receiver.asLong().toInt() shr args.first().value.asLong().toInt())
        "ushr" -> VInt(receiver.asLong().toInt() ushr args.first().value.asLong().toInt())
        "and" -> VInt(receiver.asLong().toInt() and args.first().value.asLong().toInt())
        "or" -> VInt(receiver.asLong().toInt() or args.first().value.asLong().toInt())
        "xor" -> VInt(receiver.asLong().toInt() xor args.first().value.asLong().toInt())
        "inv" -> VInt(receiver.asLong().toInt().inv())
        else -> null
    }

private fun negateNumber(value: Value): Value = when (value) {
    is VInt -> VInt(-value.value)
    is VLong -> VLong(-value.value)
    is VDouble -> VDouble(-value.value)
    is VFloat -> VFloat(-value.value)
    else -> value
}

private fun shiftNumber(value: Value, delta: Int): Value = when (value) {
    is VInt -> VInt(value.value + delta)
    is VLong -> VLong(value.value + delta)
    is VDouble -> VDouble(value.value + delta)
    is VFloat -> VFloat(value.value + delta)
    else -> value
}

private fun coerce(value: Value, bound: Value, atLeast: Boolean): Value {
    val comparison = value.asDouble().compareTo(bound.asDouble())
    return if ((atLeast && comparison < 0) || (!atLeast && comparison > 0)) bound else value
}

private fun coerceIn(value: Value, args: List<EvaluatedArg>): Value {
    val range = args.firstOrNull()?.value as? VRange
    if (range != null) {
        return when {
            value.asLong() < range.start -> VInt(range.start.toInt())
            value.asLong() > range.endInclusive -> VInt(range.endInclusive.toInt())
            else -> value
        }
    }
    val min = args.getOrNull(0)?.value ?: return value
    val max = args.getOrNull(1)?.value ?: return value
    return coerce(coerce(value, min, atLeast = true), max, atLeast = false)
}

private fun Interpreter.rangeMember(receiver: VRange, name: String, args: List<EvaluatedArg>, span: LangSpan): Value? =
    when (name) {
        "step" -> {
            val step = args.first().value.asLong()
            if (step <= 0) {
                throw LangThrow(
                    exceptionValue("IllegalArgumentException", listOf(VString("step must be positive"))),
                    span,
                )
            }
            receiver.copy(step = if (receiver.step < 0) -step else step)
        }
        "contains" -> VBool(receiver.contains(args.first().value.asLong()))
        "isEmpty" -> VBool(receiver.toList().isEmpty())
        "count" -> VInt(receiver.toList().size)
        "reversed" -> receiver.copy(
            start = receiver.endInclusive,
            endInclusive = receiver.start,
            step = -receiver.step,
        )
        "first" -> rangeBound(receiver, first = true)
        "last" -> rangeBound(receiver, first = false)
        else -> null
    }

private fun Interpreter.hostMember(receiver: VHost, name: String, args: List<EvaluatedArg>, span: LangSpan): Value? {
    val builder = receiver.host as? StringBuilder ?: return null
    return when (name) {
        "append" -> {
            builder.append(renderValue(args.firstOrNull()?.value ?: VNull))
            receiver
        }
        "appendLine" -> {
            builder.append(renderValue(args.firstOrNull()?.value ?: VNull)).append('\n')
            receiver
        }
        "insert" -> {
            builder.insert(argInt(args, 0), renderValue(args.getOrNull(1)?.value ?: VNull))
            receiver
        }
        "deleteAt" -> {
            builder.deleteCharAt(argInt(args, 0))
            receiver
        }
        "clear" -> {
            builder.setLength(0)
            receiver
        }
        "reverse" -> {
            builder.reverse()
            receiver
        }
        "toString" -> VString(builder.toString())
        "isEmpty" -> VBool(builder.isEmpty())
        "isNotEmpty" -> VBool(builder.isNotEmpty())
        else -> null
    }
}

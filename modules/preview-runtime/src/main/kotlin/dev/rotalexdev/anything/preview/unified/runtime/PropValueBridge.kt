package dev.rotalexdev.anything.preview.unified.runtime

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.RefKind

/**
 * Bridge between IR [PropValue]s and runtime [Value]s — the only place the
 * runtime touches the IR, so expressions can compute over node props and
 * results can flow back into props.
 *
 * Mapping (lossless where the two type systems overlap):
 * - Str/Num/Bool/Null/ListVal/MapVal map to their [Value] counterparts.
 * - [PropValue.Color] becomes a `Color` host object with `argb`, `alpha`,
 *   `red`, `green`, `blue` members (channels 0–255), so expressions write
 *   `theme.primary.alpha` instead of bit-twiddling a raw number.
 * - [PropValue.Dim] becomes a `Dim` host object with `value`, `unit` and a
 *   `dp` member (resolved with the given density/fontScale; null for
 *   fractions, which only layout can resolve).
 * - [PropValue.EnumVal] becomes its constant name as [Value.Str] — that is
 *   what expressions compare against (`alignment == "Center"`).
 * - [PropValue.Ref] becomes a `Ref` host object with `kind` and `name`.
 *
 * The reverse direction is strict: [Value.Func] and arbitrary
 * [Value.HostObject]s have no prop representation and throw, except the
 * `Color`/`Dim`/`Ref` host objects this bridge creates, which round-trip.
 */
public fun PropValue.toValue(density: Float = 1f, fontScale: Float = 1f): Value = when (this) {
    is PropValue.Str -> Value.Str(value)
    is PropValue.Num -> Value.Num(value)
    is PropValue.Bool -> Value.Bool(value)
    is PropValue.Color -> colorHostObject(this)
    is PropValue.Dim -> dimHostObject(this, density, fontScale)
    is PropValue.EnumVal -> Value.Str(name)
    is PropValue.ListVal -> Value.ListVal(items.map { it.toValue(density, fontScale) })
    is PropValue.MapVal -> Value.MapVal(entries.mapValues { it.value.toValue(density, fontScale) })
    is PropValue.Ref -> refHostObject(this)
    PropValue.Null -> Value.Null
}

/** Converts a runtime [Value] back to a [PropValue]; see the mapping above. */
public fun Value.toPropValue(): PropValue = when (this) {
    Value.Null -> PropValue.Null
    is Value.Bool -> PropValue.Bool(value)
    is Value.Num -> {
        if (!value.isFinite()) {
            throw EvalException("Cannot store non-finite number ${display()} as a prop value")
        }
        PropValue.Num(value)
    }
    is Value.Str -> PropValue.Str(value)
    is Value.ListVal -> PropValue.ListVal(items.map { it.toPropValue() })
    is Value.MapVal -> PropValue.MapVal(entries.mapValues { it.value.toPropValue() })
    is Value.Func -> throw EvalException("Func '$name' has no prop-value representation")
    is Value.HostObject -> when (val original = payload) {
        is PropValue.Color -> original
        is PropValue.Dim -> original
        is PropValue.Ref -> original
        else -> throw EvalException("Host object <$hostType> has no prop-value representation")
    }
}

private fun colorHostObject(color: PropValue.Color): Value.HostObject = Value.HostObject(
    hostType = "Color",
    payload = color,
    members = mapOf(
        "argb" to Value.Num(color.argb.toDouble()),
        "alpha" to Value.Num(color.alpha.toDouble()),
        "red" to Value.Num(color.red.toDouble()),
        "green" to Value.Num(color.green.toDouble()),
        "blue" to Value.Num(color.blue.toDouble()),
        "hex" to Value.Str(color.toHexString()),
    ),
)

private fun dimHostObject(dim: PropValue.Dim, density: Float, fontScale: Float): Value.HostObject = Value.HostObject(
    hostType = "Dim",
    payload = dim,
    members = mapOf(
        "value" to Value.Num(dim.value),
        "unit" to Value.Str(dim.unit.suffix),
        "dp" to (dim.toDp(density, fontScale)?.let { Value.Num(it) } ?: Value.Null),
    ),
)

private fun refHostObject(ref: PropValue.Ref): Value.HostObject = Value.HostObject(
    hostType = "Ref",
    payload = ref,
    members = mapOf(
        "kind" to Value.Str(ref.kind.id),
        "name" to Value.Str(ref.name),
    ),
)

/**
 * Host bindings that construct IR values from expressions, so a frontend can
 * let preview code write `color(255, 98, 0, 238)`, `dp(16)` or
 * `ref("color", "primary")` and get values that round-trip to props.
 * Compose with [stdlibBindings] and the frontend's own vocabulary.
 */
public fun irBindings(): HostBindings = bindings {
    fn("color", arity = 4) { _, args ->
        val channels = args.mapIndexed { index, arg ->
            val channel = arg.expectNum("color", index)
            if (channel != Math.rint(channel) || channel !in 0.0..255.0) {
                throw EvalException("color: channel ${index + 1} must be an integer in 0..255, got $channel")
            }
            channel.toInt()
        }
        colorHostObject(PropValue.Color.ofArgb(channels[0], channels[1], channels[2], channels[3]))
    }
    fn1("colorHex") { _, arg ->
        val text = arg.expectStr("colorHex", 0)
        val parsed = PropValue.Color.parseOrNull(text)
            ?: throw EvalException("colorHex: cannot parse \"$text\" (expected #RGB, #RRGGBB or #AARRGGBB)")
        colorHostObject(parsed)
    }
    fn1("dp") { _, arg -> dimHostObject(PropValue.Dim(arg.expectNum("dp", 0), DimUnit.DP), 1f, 1f) }
    fn2("ref") { _, kind, name ->
        refHostObject(PropValue.Ref(RefKind(kind.expectStr("ref", 0)), name.expectStr("ref", 1)))
    }
    namespace("dim") {
        fn1("dp") { _, arg -> dimHostObject(PropValue.Dim(arg.expectNum("dim.dp", 0), DimUnit.DP), 1f, 1f) }
        fn1("sp") { _, arg -> dimHostObject(PropValue.Dim(arg.expectNum("dim.sp", 0), DimUnit.SP), 1f, 1f) }
        fn1("px") { _, arg -> dimHostObject(PropValue.Dim(arg.expectNum("dim.px", 0), DimUnit.PX), 1f, 1f) }
        fn1("fraction") { _, arg ->
            dimHostObject(PropValue.Dim(arg.expectNum("dim.fraction", 0), DimUnit.FRACTION), 1f, 1f)
        }
    }
}

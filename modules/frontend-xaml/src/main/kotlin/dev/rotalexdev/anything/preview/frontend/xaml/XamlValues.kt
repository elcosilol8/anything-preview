package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.PropValue

// Parsers for XAML attribute value syntax. Every parser returns null on a
// value it cannot read, so the converter can warn (`xaml.invalid-value`) and
// keep the raw string instead of failing the whole evaluation.

/** A finite number (`12`, `-3.5`, `1e2`); XAML `NaN`/`Infinity` are rejected. */
internal fun parseXamlNumber(value: String): Double? = value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }

/** `True`/`False` in any case, the only booleans XAML accepts. */
internal fun parseXamlBoolean(value: String): Boolean? = when (value.trim().lowercase()) {
    "true" -> true
    "false" -> false
    else -> null
}

/**
 * A Thickness: `10` (all sides), `10,20` (horizontal, vertical) or
 * `10,20,30,40` (left, top, right, bottom). Separators may be commas and/or
 * whitespace, as XAML allows both.
 */
internal fun parseThickness(value: String): Insets? {
    val parts = value.split(',', ' ', '\t').filter { it.isNotBlank() }
        .map { parseXamlNumber(it) ?: return null }
    return when (parts.size) {
        1 -> Insets.all(parts[0])
        2 -> Insets.symmetric(horizontal = parts[0], vertical = parts[1])
        4 -> Insets(left = parts[0], top = parts[1], right = parts[2], bottom = parts[3])
        else -> null
    }
}

/**
 * A brush color: `#RGB`, `#ARGB`, `#RRGGBB`, `#AARRGGBB`, or one of the
 * named colors in [NAMED_COLORS]. Brushes that are not solid colors
 * (gradients, `SystemColors.*`) return null and stay as raw strings.
 */
internal fun parseXamlColor(value: String): PropValue.Color? {
    val text = value.trim()
    if (text.startsWith("#")) {
        val hex = text.drop(1)
        if (hex.length == 4 && hex.all { it.digitToIntOrNull(16) != null }) {
            // #ARGB: each nibble doubles, e.g. #8F00 -> alpha 0x88, red 0xFF.
            return PropValue.Color.ofArgb(
                alpha = hex[0].digitToInt(16) * 17,
                red = hex[1].digitToInt(16) * 17,
                green = hex[2].digitToInt(16) * 17,
                blue = hex[3].digitToInt(16) * 17,
            )
        }
        return PropValue.Color.parseOrNull(text)
    }
    return NAMED_COLORS[text.lowercase()]?.let { PropValue.Color(it) }
}

/** `StackPanel` -> `stack-panel`, for namespaced kinds of unknown elements. */
internal fun kebabCase(name: String): String {
    val result = StringBuilder()
    for ((index, char) in name.withIndex()) {
        when {
            char.isUpperCase() && index > 0 && name[index - 1].isLowerCase() -> {
                result.append('-').append(char.lowercaseChar())
            }
            char.isLetterOrDigit() -> result.append(char.lowercaseChar())
            else -> result.append('-')
        }
    }
    return result.toString().trim('-').ifEmpty { "element" }
}

/** `HorizontalAlignment` -> `horizontalAlignment`, the IR prop spelling. */
internal fun camelCase(name: String): String = name.replaceFirstChar { it.lowercaseChar() }

/**
 * Typed value for an attribute this frontend does not interpret: booleans
 * and numbers become typed, everything else stays a string. The raw text is
 * never lost, only classified.
 */
internal fun inferPropValue(value: String): PropValue {
    parseXamlBoolean(value)?.let { return PropValue.Bool(it) }
    parseXamlNumber(value)?.let { return PropValue.Num(it) }
    return PropValue.Str(value)
}

/** The common XAML named colors (WPF `Colors`), packed ARGB. */
internal val NAMED_COLORS: Map<String, Long> = mapOf(
    "transparent" to 0x00000000L,
    "black" to 0xFF000000L,
    "white" to 0xFFFFFFFFL,
    "red" to 0xFFFF0000L,
    "green" to 0xFF008000L,
    "blue" to 0xFF0000FFL,
    "yellow" to 0xFFFFFF00L,
    "orange" to 0xFFFFA500L,
    "purple" to 0xFF800080L,
    "pink" to 0xFFFFC0CBL,
    "brown" to 0xFFA52A2AL,
    "gray" to 0xFF808080L,
    "grey" to 0xFF808080L,
    "lightgray" to 0xFFD3D3D3L,
    "lightgrey" to 0xFFD3D3D3L,
    "darkgray" to 0xFFA9A9A9L,
    "darkgrey" to 0xFFA9A9A9L,
    "silver" to 0xFFC0C0C0L,
    "gold" to 0xFFFFD700L,
    "cyan" to 0xFF00FFFFL,
    "magenta" to 0xFFFF00FFL,
    "lime" to 0xFF00FF00L,
    "navy" to 0xFF000080L,
    "teal" to 0xFF008080L,
    "maroon" to 0xFF800000L,
    "olive" to 0xFF808000L,
    "aqua" to 0xFF00FFFFL,
    "fuchsia" to 0xFFFF00FFL,
    "coral" to 0xFFFF7F50L,
    "crimson" to 0xFFDC143CL,
    "indigo" to 0xFF4B0082L,
    "ivory" to 0xFFFFFFF0L,
    "khaki" to 0xFFF0E68CL,
    "lavender" to 0xFFE6E6FAL,
    "salmon" to 0xFFFA8072L,
    "skyblue" to 0xFF87CEEBL,
    "slategray" to 0xFF708090L,
    "steelblue" to 0xFF4682B4L,
    "tomato" to 0xFFFF6347L,
    "turquoise" to 0xFF40E0D0L,
    "violet" to 0xFFEE82EEL,
)

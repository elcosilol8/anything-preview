package dev.rotalexdev.anything.preview.xml.expansion

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

public enum class XmlWidgetCategory {
    LAYOUT,
    TEXT,
    INPUT,
    BUTTON,
    IMAGE,
    LIST,
    NAVIGATION,
    CONTAINER,
    PICKER,
    PROGRESS,
    MEDIA,
    WEB,
    OVERLAY,
    DECORATION,
    CUSTOM,
    FRAMEWORK,
}

public enum class XmlAttrNamespace { ANDROID, APP, TOOLS, MATERIAL, CONSTRAINT, NONE }

public enum class XmlValueKind {
    DIMENSION,
    COLOR,
    BOOLEAN,
    INTEGER,
    FLOAT,
    STRING,
    REFERENCE,
    ENUM,
    FLAGS,
    FRACTION,
    ID,
    DRAWABLE,
    STYLE,
    THEME_ATTR,
    URI,
    TEXT_STYLE,
}

public enum class XmlSizeRule { WRAP_CONTENT, MATCH_PARENT, FIXED, WEIGHTED, CONSTRAINED, UNSPECIFIED }

public enum class XmlResourceKind {
    COLOR,
    DIMEN,
    STRING,
    STYLE,
    THEME_ATTR,
    DRAWABLE,
    ID,
    ANIM,
    INTERPOLATOR,
    LAYOUT,
    MENU,
    ARRAY,
    BOOL,
    INTEGER,
    FONT,
    MIPMAP,
    RAW,
    XML,
    PLURALS,
    ATTR,
}

public enum class XmlIssueSeverity { ERROR, WARNING, INFO }

public data class XmlWidgetSpec(
    public val tag: String,
    public val fqcn: String,
    public val category: XmlWidgetCategory,
    public val parentTag: String,
    public val container: Boolean,
    public val minApi: Int,
    public val defaultWidth: XmlSizeRule,
    public val defaultHeight: XmlSizeRule,
    public val summary: String,
    public val keyAttributes: List<String>,
) {
    public val simpleName: String get() = fqcn.substringAfterLast('.')
    public val library: String get() = fqcn.substringBeforeLast('.', "")
    public val isAndroidX: Boolean get() = fqcn.startsWith("androidx.")
    public val isMaterial: Boolean get() = fqcn.startsWith("com.google.android.material.")
    public val isFramework: Boolean get() = fqcn.startsWith("android.")
}

public data class XmlAttrSpec(
    public val name: String,
    public val namespace: XmlAttrNamespace,
    public val kind: XmlValueKind,
    public val appliesTo: String,
    public val defaultValue: String,
    public val minApi: Int,
    public val summary: String,
    public val allowedValues: List<String>,
) {
    public val qualifiedName: String
        get() = when (namespace) {
            XmlAttrNamespace.ANDROID -> "android:$name"
            XmlAttrNamespace.APP -> "app:$name"
            XmlAttrNamespace.TOOLS -> "tools:$name"
            XmlAttrNamespace.MATERIAL -> "app:$name"
            XmlAttrNamespace.CONSTRAINT -> "app:$name"
            XmlAttrNamespace.NONE -> name
        }
}

public data class XmlStyleSpec(
    public val name: String,
    public val parent: String,
    public val kind: XmlResourceKind,
    public val minApi: Int,
    public val darkVariant: Boolean,
    public val summary: String,
    public val items: List<String>,
)

public data class XmlColorSpec(
    public val name: String,
    public val hex: String,
    public val family: String,
    public val tone: Int,
    public val onColorHex: String,
    public val contrastOnWhite: Double,
    public val contrastOnBlack: Double,
    public val summary: String,
) {
    public val argb: Long get() = hex.removePrefix("#").toLong(16)
    public val red: Int get() = ((argb shr 16) and 0xFF).toInt()
    public val green: Int get() = ((argb shr 8) and 0xFF).toInt()
    public val blue: Int get() = (argb and 0xFF).toInt()
    public val alpha: Int get() = ((argb shr 24) and 0xFF).toInt()
}

public data class XmlDimenSpec(
    public val name: String,
    public val dp: Double,
    public val role: String,
    public val pxMdpi: Double,
    public val pxHdpi: Double,
    public val pxXhdpi: Double,
    public val pxXxhdpi: Double,
    public val pxXxxhdpi: Double,
    public val summary: String,
)

public data class XmlResourceSpec(
    public val name: String,
    public val kind: XmlResourceKind,
    public val reference: String,
    public val minApi: Int,
    public val summary: String,
    public val previewHint: String,
)

public data class XmlQualifierSpec(
    public val qualifier: String,
    public val folder: String,
    public val axis: String,
    public val value: String,
    public val priority: Int,
    public val summary: String,
    public val exampleFolder: String,
)

public data class XmlPresetSpec(
    public val name: String,
    public val rootTag: String,
    public val category: String,
    public val summary: String,
    public val xml: String,
    public val nodeCount: Int,
    public val usesResources: List<String>,
)

public data class XmlRuleSpec(
    public val id: String,
    public val severity: XmlIssueSeverity,
    public val target: String,
    public val summary: String,
    public val fix: String,
    public val exampleBad: String,
    public val exampleGood: String,
)

public data class XmlValidationIssue(
    public val ruleId: String,
    public val severity: XmlIssueSeverity,
    public val tag: String,
    public val attribute: String?,
    public val message: String,
    public val fix: String?,
)

public data class XmlParsedDimension(public val value: Double, public val unit: String, public val dpAtDensity: Double)

public object XmlValueParser {
    private val dimensionRegex: Regex = Regex("""^(-?\d+(?:\.\d+)?)(dp|dip|sp|px|pt|in|mm)$""")
    private val fractionRegex: Regex = Regex("""^(\d+(?:\.\d+)?)%(p)?$""")
    private val colorRegex: Regex = Regex("""^#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$""")
    private val referenceRegex: Regex = Regex("""^@(\+)?([a-z]+)/([A-Za-z0-9_.]+)$""")
    private val themeAttrRegex: Regex = Regex("""^\?([a-z]+:)?attr/([A-Za-z0-9_.]+)$""")
    private val idRegex: Regex = Regex("""^@\+?id/([A-Za-z][A-Za-z0-9_]*)$""")

    public fun parseDimension(raw: String, density: Double = 1.0, fontScale: Double = 1.0): XmlParsedDimension? {
        val match = dimensionRegex.matchEntire(raw.trim()) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2]
        val dp = when (unit) {
            "dp", "dip" -> value
            "sp" -> value * fontScale
            "px" -> if (density == 0.0) value else value / density
            "pt" -> value * 160.0 / 72.0
            "in" -> value * 160.0
            "mm" -> value * 160.0 / 25.4
            else -> value
        }
        return XmlParsedDimension(value, unit, dp)
    }

    public fun isDimension(raw: String): Boolean =
        raw in setOf("wrap_content", "match_parent", "fill_parent", "0dp") || dimensionRegex.matches(raw.trim())

    public fun parseFraction(raw: String): Double? {
        val match = fractionRegex.matchEntire(raw.trim()) ?: return null
        return match.groupValues[1].toDoubleOrNull()?.div(100.0)
    }

    public fun isColor(raw: String): Boolean = colorRegex.matches(raw.trim())

    public fun normalizeColor(raw: String): String? {
        val trimmed = raw.trim()
        if (!isColor(trimmed)) return null
        val digits = trimmed.removePrefix("#").uppercase()
        return when (digits.length) {
            3 -> "#FF" + digits.map { "$it$it" }.joinToString("")
            4 -> "#" + digits.map { "$it$it" }.joinToString("")
            6 -> "#FF$digits"
            8 -> "#$digits"
            else -> null
        }
    }

    public fun referenceType(raw: String): String? = referenceRegex.matchEntire(raw.trim())?.groupValues?.get(2)

    public fun referenceName(raw: String): String? = referenceRegex.matchEntire(raw.trim())?.groupValues?.get(3)

    public fun isReference(raw: String): Boolean = referenceRegex.matches(raw.trim())

    public fun isThemeAttr(raw: String): Boolean = themeAttrRegex.matches(raw.trim())

    public fun themeAttrName(raw: String): String? = themeAttrRegex.matchEntire(raw.trim())?.groupValues?.get(2)

    public fun isIdReference(raw: String): Boolean = idRegex.matches(raw.trim()) || raw == "@android:id/empty"

    public fun idName(raw: String): String? = idRegex.matchEntire(raw.trim())?.groupValues?.get(1)

    public fun parseBoolean(raw: String): Boolean? = when (raw.trim().lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }

    public fun parseGravity(raw: String): List<String> = raw.split('|').map { it.trim() }.filter { it.isNotEmpty() }

    public fun isValidGravity(raw: String): Boolean {
        val known = setOf(
            "top", "bottom", "left", "right", "center_vertical", "fill_vertical",
            "center_horizontal", "fill_horizontal", "center", "fill", "clip_vertical",
            "clip_horizontal", "start", "end",
        )
        val parts = parseGravity(raw)
        return parts.isNotEmpty() && parts.all { it in known }
    }

    public fun gravityHorizontal(raw: String): String {
        val parts = parseGravity(raw)
        return when {
            "center_horizontal" in parts || "center" in parts -> "center"
            "right" in parts || "end" in parts -> "end"
            "fill_horizontal" in parts || "fill" in parts -> "fill"
            else -> "start"
        }
    }

    public fun gravityVertical(raw: String): String {
        val parts = parseGravity(raw)
        return when {
            "center_vertical" in parts || "center" in parts -> "center"
            "bottom" in parts -> "bottom"
            "fill_vertical" in parts || "fill" in parts -> "fill"
            else -> "top"
        }
    }

    public fun inputTypeClass(raw: String): String {
        val head = raw.substringBefore('|').trim()
        return when {
            head.startsWith("text") -> "text"
            head.startsWith("number") -> "number"
            head == "phone" -> "phone"
            head == "datetime" || head == "date" || head == "time" -> "datetime"
            head == "none" -> "none"
            else -> "unknown"
        }
    }

    public fun isValidInputType(raw: String): Boolean {
        val known = setOf(
            "none", "text", "textCapCharacters", "textCapWords", "textCapSentences",
            "textAutoCorrect", "textAutoComplete", "textMultiLine", "textImeMultiLine",
            "textNoSuggestions", "textUri", "textEmailAddress", "textEmailSubject",
            "textShortMessage", "textLongMessage", "textPersonName", "textPostalAddress",
            "textPassword", "textVisiblePassword", "textWebEditText", "textFilter",
            "textPhonetic", "textWebEmailAddress", "textWebPassword", "number",
            "numberSigned", "numberDecimal", "numberPassword", "phone", "datetime",
            "date", "time",
        )
        val parts = raw.split('|').map { it.trim() }
        return parts.isNotEmpty() && parts.all { it in known }
    }

    public fun escapeXmlText(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    public fun escapeXmlAttribute(raw: String): String = escapeXmlText(raw)
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    public fun unescapeXml(raw: String): String = raw
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    public fun validateValue(kind: XmlValueKind, raw: String, allowed: List<String>): Boolean {
        val value = raw.trim()
        if (value.isEmpty()) return false
        if (isReference(value) || isThemeAttr(value)) return true
        return when (kind) {
            XmlValueKind.DIMENSION -> isDimension(value)
            XmlValueKind.COLOR -> isColor(value)
            XmlValueKind.BOOLEAN -> parseBoolean(value) != null
            XmlValueKind.INTEGER -> value.toIntOrNull() != null
            XmlValueKind.FLOAT -> value.toFloatOrNull() != null
            XmlValueKind.STRING -> true
            XmlValueKind.REFERENCE -> isReference(value)
            XmlValueKind.ENUM -> allowed.isEmpty() || value in allowed
            XmlValueKind.FLAGS -> allowed.isEmpty() ||
                value.split('|').all { it.trim() in allowed }
            XmlValueKind.FRACTION -> parseFraction(value) != null
            XmlValueKind.ID -> isIdReference(value)
            XmlValueKind.DRAWABLE -> isReference(value) || isColor(value)
            XmlValueKind.STYLE -> value.startsWith("@style/") || value.startsWith("@android:style/")
            XmlValueKind.THEME_ATTR -> isThemeAttr(value)
            XmlValueKind.URI -> value.contains("://") || value.startsWith("content:")
            XmlValueKind.TEXT_STYLE -> value.split('|').all {
                it.trim() in setOf("normal", "bold", "italic")
            }
        }
    }
}

public object XmlColorMath {
    public fun channels(hex: String): Triple<Int, Int, Int> {
        val normalized = XmlValueParser.normalizeColor(hex) ?: return Triple(0, 0, 0)
        val argb = normalized.removePrefix("#").toLong(16)
        return Triple(
            ((argb shr 16) and 0xFF).toInt(),
            ((argb shr 8) and 0xFF).toInt(),
            (argb and 0xFF).toInt(),
        )
    }

    public fun alpha(hex: String): Int {
        val normalized = XmlValueParser.normalizeColor(hex) ?: return 255
        return (normalized.removePrefix("#").toLong(16) shr 24).toInt() and 0xFF
    }

    public fun toHex(red: Int, green: Int, blue: Int, alpha: Int = 255): String = "#%02X%02X%02X%02X".format(
        alpha.coerceIn(0, 255),
        red.coerceIn(0, 255),
        green.coerceIn(0, 255),
        blue.coerceIn(0, 255),
    )

    private fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    public fun relativeLuminance(hex: String): Double {
        val (r, g, b) = channels(hex)
        return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
    }

    public fun contrastRatio(first: String, second: String): Double {
        val a = relativeLuminance(first)
        val b = relativeLuminance(second)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    public fun bestOnColor(hex: String): String =
        if (contrastRatio(hex, "#FFFFFFFF") >= contrastRatio(hex, "#FF000000")) {
            "#FFFFFFFF"
        } else {
            "#FF000000"
        }

    public fun blend(foreground: String, background: String, fraction: Double): String {
        val f = fraction.coerceIn(0.0, 1.0)
        val (fr, fg, fb) = channels(foreground)
        val (br, bg, bb) = channels(background)
        return toHex(
            (fr * f + br * (1 - f)).roundToInt(),
            (fg * f + bg * (1 - f)).roundToInt(),
            (fb * f + bb * (1 - f)).roundToInt(),
        )
    }

    public fun withAlpha(hex: String, alphaFraction: Double): String {
        val (r, g, b) = channels(hex)
        return toHex(r, g, b, (alphaFraction.coerceIn(0.0, 1.0) * 255).roundToInt())
    }

    public fun isDark(hex: String): Boolean = relativeLuminance(hex) < 0.179

    public fun meetsWcagAa(foreground: String, background: String, largeText: Boolean = false): Boolean =
        contrastRatio(foreground, background) >= if (largeText) 3.0 else 4.5
}

public object XmlDensityMath {
    public val buckets: List<Pair<String, Double>> = listOf(
        "ldpi" to 0.75,
        "mdpi" to 1.0,
        "tvdpi" to 1.33,
        "hdpi" to 1.5,
        "xhdpi" to 2.0,
        "xxhdpi" to 3.0,
        "xxxhdpi" to 4.0,
    )

    public fun dpToPx(dp: Double, density: Double): Int = (dp * density).roundToInt()

    public fun pxToDp(px: Double, density: Double): Double = if (density == 0.0) px else px / density

    public fun spToPx(sp: Double, density: Double, fontScale: Double): Int = (sp * density * fontScale).roundToInt()

    public fun bucketForDpi(dpi: Int): String = when {
        dpi <= 120 -> "ldpi"
        dpi <= 160 -> "mdpi"
        dpi <= 213 -> "tvdpi"
        dpi <= 240 -> "hdpi"
        dpi <= 320 -> "xhdpi"
        dpi <= 480 -> "xxhdpi"
        else -> "xxxhdpi"
    }

    public fun densityForBucket(bucket: String): Double = buckets.firstOrNull { it.first == bucket }?.second ?: 1.0

    public fun smallestWidthDp(widthPx: Int, heightPx: Int, density: Double): Int =
        (min(widthPx, heightPx) / density).toInt()

    public fun windowClass(widthDp: Int): String = when {
        widthDp < 600 -> "compact"
        widthDp < 840 -> "medium"
        widthDp < 1200 -> "expanded"
        widthDp < 1600 -> "large"
        else -> "extra-large"
    }
}

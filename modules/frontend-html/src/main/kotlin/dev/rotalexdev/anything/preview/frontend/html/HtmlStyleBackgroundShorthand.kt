package dev.rotalexdev.anything.preview.frontend.html

/*
 * The `background` shorthand: comma-separated layers, each an image
 * (gradient/url/none), position with optional `/ size`, repeat,
 * attachment and origin/clip boxes, plus a color allowed only in the
 * final layer. Parsed into the same typed props the longhands write
 * (by feeding synthesized longhand values through their appliers),
 * so the renderer paints shorthand gradients exactly like
 * `background-image` ones. Longhands declared anywhere still win
 * over the shorthand — they apply later in applyCss regardless of
 * source order, the same declared limit as the border family.
 */

private val BACKGROUND_REPEAT_KEYWORDS: Set<String> =
    setOf("repeat", "no-repeat", "repeat-x", "repeat-y", "space", "round")

private val BACKGROUND_ATTACHMENT_KEYWORDS: Set<String> = setOf("scroll", "fixed", "local")

private val BACKGROUND_BOX_KEYWORD_SET: Set<String> =
    setOf("border-box", "padding-box", "content-box", "text")

private val BACKGROUND_POSITION_KEYWORDS: Set<String> =
    setOf("left", "right", "top", "bottom", "center")

/** One shorthand layer's components, as synthesized longhand values. */
private class BackgroundLayerParts {
    var image: String? = null
    var color: String? = null
    val position: MutableList<String> = mutableListOf()
    val size: MutableList<String> = mutableListOf()
    var repeat: String? = null
    var attachment: String? = null
    val boxes: MutableList<String> = mutableListOf()
    var valid: Boolean = true
}

/**
 * Applies the `background` shorthand [value]; false when a layer is
 * unreadable (the caller keeps it raw with a warning, as before).
 */
internal fun HtmlConverter.applyBackgroundShorthand(
    draft: NodeDraft,
    value: String,
    invalid: (String, String, String) -> Unit,
): Boolean {
    val layerTexts = splitTopLevelCommas(value).map { it.trim() }.filter { it.isNotEmpty() }
    if (layerTexts.isEmpty()) return false
    val layers = layerTexts.map { parseBackgroundLayer(it) }
    if (layers.any { !it.valid }) return false
    // A color is only allowed in the final layer.
    if (layers.dropLast(1).any { it.color != null }) return false

    val synthesized = linkedMapOf<String, String>()
    layers.mapNotNull { it.image }.takeIf { it.isNotEmpty() }?.let {
        synthesized["background-image"] = it.joinToString(", ")
    }
    layers.map { it.position.joinToString(" ").ifEmpty { "0% 0%" } }
        .takeIf { layers.any { layer -> layer.position.isNotEmpty() } }?.let {
            synthesized["background-position"] = it.joinToString(", ")
        }
    layers.map { it.size.joinToString(" ").ifEmpty { "auto" } }
        .takeIf { layers.any { layer -> layer.size.isNotEmpty() } }?.let {
            synthesized["background-size"] = it.joinToString(", ")
        }
    layers.map { it.repeat ?: "repeat" }
        .takeIf { layers.any { layer -> layer.repeat != null } }?.let {
            synthesized["background-repeat"] = it.joinToString(", ")
        }
    layers.map { it.attachment ?: "scroll" }
        .takeIf { layers.any { layer -> layer.attachment != null } }?.let {
            synthesized["background-attachment"] = it.joinToString(", ")
        }
    // One box value sets both origin and clip; two set origin then clip.
    layers.map { it.boxes.getOrNull(0) ?: "padding-box" }
        .takeIf { layers.any { layer -> layer.boxes.isNotEmpty() } }?.let {
            synthesized["background-origin"] = it.joinToString(", ")
        }
    layers.map { it.boxes.getOrNull(1) ?: it.boxes.getOrNull(0) ?: "border-box" }
        .takeIf { layers.any { layer -> layer.boxes.isNotEmpty() } }?.let {
            synthesized["background-clip"] = it.joinToString(", ")
        }
    layers.last().color?.let { color ->
        parseCssColor(color)?.let { draft.background = it }
    }
    if (synthesized.isEmpty() && layers.last().color == null) return false
    applyBackgroundLayers(draft, { synthesized[it] }, invalid)
    return true
}

/** Parses one shorthand layer's tokens into [BackgroundLayerParts]. */
private fun parseBackgroundLayer(text: String): BackgroundLayerParts {
    val parts = BackgroundLayerParts()
    val tokens = splitValueTokens(text)
    var index = 0
    var inSize = false
    while (index < tokens.size) {
        val token = tokens[index]
        val lower = token.lowercase()
        when {
            lower == "none" || '(' in token -> {
                if (parts.image != null) parts.valid = false else parts.image = token
            }
            lower in BACKGROUND_REPEAT_KEYWORDS -> {
                if (applyRepeatToken(parts, lower, tokens.getOrNull(index + 1)?.lowercase())) index++
            }
            lower in BACKGROUND_ATTACHMENT_KEYWORDS -> {
                if (parts.attachment != null) parts.valid = false else parts.attachment = lower
            }
            lower in BACKGROUND_BOX_KEYWORD_SET -> {
                if (parts.boxes.size >= 2) parts.valid = false else parts.boxes += lower
            }
            else -> inSize = applyPositionSizeToken(parts, token, lower, inSize)
        }
        index++
    }
    return parts
}

/**
 * One repeat keyword; a following second keyword is the same value
 * (`repeat space`). Returns true when that next token was consumed.
 */
private fun applyRepeatToken(parts: BackgroundLayerParts, lower: String, next: String?): Boolean {
    if (next != null && next in BACKGROUND_REPEAT_KEYWORDS && parts.repeat == null) {
        parts.repeat = "$lower $next"
        return true
    }
    if (parts.repeat != null) parts.valid = false else parts.repeat = lower
    return false
}

/**
 * Position/size/color tokens of one layer, including the `/` size
 * separator. Returns the new in-size state.
 */
private fun applyPositionSizeToken(
    parts: BackgroundLayerParts,
    token: String,
    lower: String,
    inSize: Boolean,
): Boolean {
    when {
        lower == "/" -> {
            if (parts.position.isEmpty() || inSize) {
                parts.valid = false
                return inSize
            }
            return true
        }
        '/' in token && '(' !in token -> {
            val split = token.split("/", limit = 2)
            if (split[0].isNotEmpty()) parts.position += split[0]
            if (split[1].isNotEmpty()) parts.size += split[1]
            return true
        }
        inSize && (lower in setOf("cover", "contain", "auto") || isBackgroundLength(token)) -> {
            if (parts.size.size >= 2) parts.valid = false else parts.size += token
        }
        lower in BACKGROUND_POSITION_KEYWORDS || isBackgroundLength(token) -> {
            if (parts.position.size >= 4) parts.valid = false else parts.position += token
        }
        parseCssColor(token) != null -> {
            if (parts.color != null) parts.valid = false else parts.color = token
        }
        else -> parts.valid = false
    }
    return inSize
}

/** A length/percentage token usable as background position/size. */
private fun isBackgroundLength(token: String): Boolean {
    val text = token.trim().lowercase()
    if (text == "0") return true
    val number = text.takeWhile { it.isDigit() || it == '.' || it == '-' || it == '+' }
    if (number.isEmpty() || parseCssNumber(number) == null) return false
    return text.drop(number.length) in setOf("%", "px", "dp", "em", "rem", "vw", "vh", "vmin", "vmax", "ch", "ex")
}

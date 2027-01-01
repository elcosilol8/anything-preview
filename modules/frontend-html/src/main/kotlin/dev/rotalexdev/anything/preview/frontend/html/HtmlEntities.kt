package dev.rotalexdev.anything.preview.frontend.html

/**
 * Decodes the common named references plus decimal/hex numeric ones.
 * Unknown references stay literal (browser behavior) with one warning
 * each; there is no DTD, so no entity-expansion surface exists.
 */
internal fun decodeHtmlEntities(raw: String, sink: DiagnosticSink): String {
    if ('&' !in raw) return raw
    val result = StringBuilder(raw.length)
    var index = 0
    while (index < raw.length) {
        val char = raw[index]
        if (char != '&') {
            result.append(char)
            index++
            continue
        }
        val semicolon = raw.indexOf(';', index)
        val body = if (semicolon > index && semicolon - index <= MAX_ENTITY_LENGTH) {
            raw.substring(index + 1, semicolon)
        } else {
            null
        }
        val decoded = body?.let(::decodeHtmlEntity)
        if (decoded == null) {
            val looksLikeReference = body != null &&
                body.isNotEmpty() &&
                body.all { it.isLetterOrDigit() || it == '#' }
            if (looksLikeReference) {
                sink.warning(
                    code = "html.unknown-entity",
                    message = "unknown character reference '&$body;' kept literal",
                )
            }
            result.append(char)
            index++
        } else {
            result.append(decoded)
            index = semicolon + 1
        }
    }
    return result.toString()
}

private fun decodeHtmlEntity(body: String): String? {
    NAMED_ENTITIES[body]?.let { return it }
    val codePoint = when {
        body.startsWith("#x") || body.startsWith("#X") -> body.drop(2).toIntOrNull(16)
        body.startsWith("#") -> body.drop(1).toIntOrNull()
        else -> null
    } ?: return null
    if (codePoint !in 1..MAX_CODE_POINT || codePoint in SURROGATE_RANGE) return null
    return String(Character.toChars(codePoint))
}

/** The named references real markup uses daily; the full HTML table is not hand-copied. */
private val NAMED_ENTITIES: Map<String, String> = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
    "nbsp" to "\u00A0", "copy" to "©", "reg" to "®", "trade" to "™",
    "hellip" to "…", "mdash" to "—", "ndash" to "–", "laquo" to "«",
    "raquo" to "»", "iexcl" to "¡", "iquest" to "¿", "aacute" to "á",
    "eacute" to "é", "iacute" to "í", "oacute" to "ó", "uacute" to "ú",
    "Aacute" to "Á", "Eacute" to "É", "Iacute" to "Í", "Oacute" to "Ó",
    "Uacute" to "Ú", "ntilde" to "ñ", "Ntilde" to "Ñ", "uuml" to "ü",
    "ccedil" to "ç", "deg" to "°", "middot" to "·", "bull" to "•",
    "larr" to "←", "rarr" to "→", "uarr" to "↑", "darr" to "↓",
    "check" to "✓", "cross" to "✗", "star" to "★", "heart" to "♥",
    "euro" to "€", "pound" to "£", "yen" to "¥", "cent" to "¢",
    "times" to "×", "divide" to "÷", "plusmn" to "±", "le" to "≤",
    "ge" to "≥", "ne" to "≠", "asymp" to "≈", "infin" to "∞",
)

private const val MAX_ENTITY_LENGTH: Int = 12
private const val MAX_CODE_POINT: Int = 0x10FFFF
private val SURROGATE_RANGE: IntRange = 0xD800..0xDFFF

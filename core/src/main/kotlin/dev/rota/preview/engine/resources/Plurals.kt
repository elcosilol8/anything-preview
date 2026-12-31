package dev.rota.preview.engine.resources

/**
 * CLDR plural categories and quantity selection for `<plurals>` resources.
 *
 * Rules are the CLDR cardinal rules for the languages previews commonly
 * ship, expressed over the CLDR operands (n, i, v). Languages not listed
 * fall back to the English one/other rule, which is also what Android does
 * for locales without plural data; the fallback is declared, not silent:
 * [PluralRules.hasRuleFor] reports whether a real rule exists.
 */
public enum class PluralCategory { ZERO, ONE, TWO, FEW, MANY, OTHER }

public object PluralRules {
    private val ONE_OTHER = setOf(
        "en", "de", "nl", "sv", "da", "nb", "nn", "no", "fi", "et", "el", "bg",
        "hu", "tr", "az", "ka", "eu", "gl", "ca", "af", "sw", "ur", "hi", "bn",
        "ta", "te", "ml", "kn", "mr", "pa", "gu", "or", "as", "ne", "si", "my",
    )
    private val NO_PLURAL = setOf(
        "ja", "ko", "zh", "vi", "th", "id", "ms", "lo", "km", "fa", "yue",
    )
    private val ROMANCE = setOf("es", "it", "pt")
    private val EAST_SLAVIC = setOf("ru", "uk", "be", "hr", "sr", "bs")
    private val WEST_SLAVIC = setOf("cs", "sk")
    private val BALTIC = setOf("lt", "lv")

    public fun hasRuleFor(language: String): Boolean =
        language in ONE_OTHER || language in NO_PLURAL || language in ROMANCE ||
            language in EAST_SLAVIC || language in WEST_SLAVIC || language in BALTIC ||
            language in setOf("fr", "pl", "ar", "ro", "sl", "ga", "cy", "he", "iw", "mk")

    public fun category(language: String, quantity: Int): PluralCategory =
        category(language, quantity.toDouble())

    public fun category(language: String, quantity: Double): PluralCategory {
        val n = kotlin.math.abs(quantity)
        val i = n.toInt()
        val isInteger = n == i.toDouble()
        return when (language.lowercase()) {
            in NO_PLURAL -> PluralCategory.OTHER
            in ROMANCE -> romance(n, i, isInteger)
            "fr" -> if (i == 0 || i == 1) PluralCategory.ONE else PluralCategory.OTHER
            in EAST_SLAVIC -> eastSlavic(i, isInteger)
            in WEST_SLAVIC -> westSlavic(i, isInteger)
            "pl" -> polish(i, isInteger)
            "ar" -> arabic(n, i)
            "ro" -> romanian(i, isInteger)
            "sl" -> slovenian(i, isInteger)
            "ga" -> irish(i)
            "cy" -> welsh(i)
            "he", "iw" -> hebrew(i, isInteger)
            "mk" -> if (isInteger && i % 10 == 1 && i != 11) PluralCategory.ONE else PluralCategory.OTHER
            "lt" -> lithuanian(i, isInteger)
            "lv" -> latvian(i, isInteger)
            else -> if (n == 1.0) PluralCategory.ONE else PluralCategory.OTHER
        }
    }

    private fun romance(n: Double, i: Int, isInteger: Boolean): PluralCategory = when {
        n == 1.0 -> PluralCategory.ONE
        isInteger && i != 0 && i % 1_000_000 == 0 -> PluralCategory.MANY
        else -> PluralCategory.OTHER
    }

    private fun eastSlavic(i: Int, isInteger: Boolean): PluralCategory {
        if (!isInteger) return PluralCategory.OTHER
        val mod10 = i % 10
        val mod100 = i % 100
        return when {
            mod10 == 1 && mod100 != 11 -> PluralCategory.ONE
            mod10 in 2..4 && mod100 !in 12..14 -> PluralCategory.FEW
            mod10 == 0 || mod10 in 5..9 || mod100 in 11..14 -> PluralCategory.MANY
            else -> PluralCategory.OTHER
        }
    }

    private fun westSlavic(i: Int, isInteger: Boolean): PluralCategory = when {
        !isInteger -> PluralCategory.MANY
        i == 1 -> PluralCategory.ONE
        i in 2..4 -> PluralCategory.FEW
        else -> PluralCategory.OTHER
    }

    private fun polish(i: Int, isInteger: Boolean): PluralCategory {
        if (!isInteger) return PluralCategory.OTHER
        val mod10 = i % 10
        val mod100 = i % 100
        return when {
            i == 1 -> PluralCategory.ONE
            mod10 in 2..4 && mod100 !in 12..14 -> PluralCategory.FEW
            i != 1 && (mod10 in 0..1 || mod10 in 5..9 || mod100 in 12..14) -> PluralCategory.MANY
            else -> PluralCategory.OTHER
        }
    }

    private fun arabic(n: Double, i: Int): PluralCategory {
        val mod100 = i % 100
        return when {
            n == 0.0 -> PluralCategory.ZERO
            n == 1.0 -> PluralCategory.ONE
            n == 2.0 -> PluralCategory.TWO
            mod100 in 3..10 -> PluralCategory.FEW
            mod100 in 11..99 -> PluralCategory.MANY
            else -> PluralCategory.OTHER
        }
    }

    private fun romanian(i: Int, isInteger: Boolean): PluralCategory = when {
        i == 1 && isInteger -> PluralCategory.ONE
        !isInteger || i == 0 || i % 100 in 1..19 -> PluralCategory.FEW
        else -> PluralCategory.OTHER
    }

    private fun slovenian(i: Int, isInteger: Boolean): PluralCategory {
        if (!isInteger) return PluralCategory.OTHER
        return when (i % 100) {
            1 -> PluralCategory.ONE
            2 -> PluralCategory.TWO
            3, 4 -> PluralCategory.FEW
            else -> PluralCategory.OTHER
        }
    }

    private fun irish(i: Int): PluralCategory = when (i) {
        1 -> PluralCategory.ONE
        2 -> PluralCategory.TWO
        in 3..6 -> PluralCategory.FEW
        in 7..10 -> PluralCategory.MANY
        else -> PluralCategory.OTHER
    }

    private fun welsh(i: Int): PluralCategory = when (i) {
        0 -> PluralCategory.ZERO
        1 -> PluralCategory.ONE
        2 -> PluralCategory.TWO
        3 -> PluralCategory.FEW
        6 -> PluralCategory.MANY
        else -> PluralCategory.OTHER
    }

    private fun hebrew(i: Int, isInteger: Boolean): PluralCategory = when {
        i == 1 && isInteger -> PluralCategory.ONE
        i == 2 && isInteger -> PluralCategory.TWO
        isInteger && i > 10 && i % 10 == 0 -> PluralCategory.MANY
        else -> PluralCategory.OTHER
    }

    private fun lithuanian(i: Int, isInteger: Boolean): PluralCategory {
        if (!isInteger) return PluralCategory.MANY
        val mod10 = i % 10
        val mod100 = i % 100
        return when {
            mod10 == 1 && mod100 !in 11..19 -> PluralCategory.ONE
            mod10 in 2..9 && mod100 !in 11..19 -> PluralCategory.FEW
            else -> PluralCategory.OTHER
        }
    }

    private fun latvian(i: Int, isInteger: Boolean): PluralCategory {
        val mod10 = i % 10
        val mod100 = i % 100
        return when {
            mod10 == 0 || mod100 in 11..19 || (!isInteger && mod100 in 11..19) -> PluralCategory.ZERO
            mod10 == 1 && mod100 != 11 -> PluralCategory.ONE
            else -> PluralCategory.OTHER
        }
    }

    /** Picks the item for [quantity], falling back to OTHER as Android does. */
    public fun select(
        plurals: ResValue.Plurals,
        language: String,
        quantity: Int,
    ): String? {
        val category = category(language, quantity)
        return plurals.items[category] ?: plurals.items[PluralCategory.OTHER]
    }

    public fun format(
        plurals: ResValue.Plurals,
        language: String,
        quantity: Int,
        args: List<Any?> = listOf(quantity),
    ): String? = select(plurals, language, quantity)?.let { ValueParser.formatString(it, args) }
}

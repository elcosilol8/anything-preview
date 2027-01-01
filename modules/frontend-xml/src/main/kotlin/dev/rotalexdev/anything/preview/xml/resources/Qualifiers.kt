package dev.rotalexdev.anything.preview.xml.resources

/**
 * Android resource qualifiers and AAPT2-style best-match selection.
 *
 * A resource directory name is `<type>[-<qualifier>...]` (`values-night-v21`,
 * `drawable-xxhdpi`, `layout-sw600dp-land`, `values-b+es+419`). [QualifierSet]
 * parses the suffix; [DeviceConfig] describes the preview device;
 * [BestMatch] implements the documented Android elimination algorithm:
 *
 *  1. Eliminate candidates that contradict the device (wrong orientation,
 *     API level above the device, smallest-width larger than the device, …).
 *     Density is the documented exception: it never eliminates.
 *  2. Walk qualifier kinds in precedence order; at each kind, if any
 *     surviving candidate specifies it, eliminate those that do not, keeping
 *     the best value (largest fitting size, highest fitting API, closest
 *     density preferring the larger bucket so it scales down).
 *
 * This is the piece the existing single-table `ResourceTable` cannot express:
 * the same `@string/title` must resolve differently for `values/` vs
 * `values-es/` vs `values-night/`, and the choice must be explainable —
 * [BestMatch.explain] returns the elimination trace for the IDE.
 */

public enum class Orientation { PORT, LAND }
public enum class NightMode { NIGHT, NOTNIGHT }
public enum class LayoutDirection { LTR, RTL }
public enum class ScreenSize { SMALL, NORMAL, LARGE, XLARGE }
public enum class UiMode { NORMAL, CAR, DESK, TELEVISION, APPLIANCE, WATCH, VRHEADSET }
public enum class Touchscreen { NOTOUCH, FINGER, STYLUS }
public enum class Keyboard { NOKEYS, QWERTY, TWELVEKEY }
public enum class NavMethod { NONAV, DPAD, TRACKBALL, WHEEL }

/** Density buckets in dpi; `nodpi`/`anydpi` are flags, not buckets. */
public object Densities {
    public const val LDPI: Int = 120
    public const val MDPI: Int = 160
    public const val TVDPI: Int = 213
    public const val HDPI: Int = 240
    public const val XHDPI: Int = 320
    public const val XXHDPI: Int = 480
    public const val XXXHDPI: Int = 640
    public val BUCKETS: Map<String, Int> = mapOf(
        "ldpi" to LDPI,
        "mdpi" to MDPI,
        "tvdpi" to TVDPI,
        "hdpi" to HDPI,
        "xhdpi" to XHDPI,
        "xxhdpi" to XXHDPI,
        "xxxhdpi" to XXXHDPI,
    )
    public fun nameOf(dpi: Int): String = BUCKETS.entries.firstOrNull { it.value == dpi }?.key ?: "${dpi}dpi"
}

/** The preview device a resource set is resolved against. */
public data class DeviceConfig(
    public val locale: String = "en", // BCP-47-ish: "es", "es-419", "en-US"
    public val layoutDirection: LayoutDirection = LayoutDirection.LTR,
    public val smallestWidthDp: Int = 360,
    public val widthDp: Int = 360,
    public val heightDp: Int = 640,
    public val screenSize: ScreenSize = ScreenSize.NORMAL,
    public val longScreen: Boolean = true,
    public val roundScreen: Boolean = false,
    public val wideColorGamut: Boolean = false,
    public val highDynamicRange: Boolean = false,
    public val orientation: Orientation = Orientation.PORT,
    public val uiMode: UiMode = UiMode.NORMAL,
    public val nightMode: NightMode = NightMode.NOTNIGHT,
    public val densityDpi: Int = Densities.XXHDPI,
    public val touchscreen: Touchscreen = Touchscreen.FINGER,
    public val keyboard: Keyboard = Keyboard.NOKEYS,
    public val navMethod: NavMethod = NavMethod.NONAV,
    public val apiLevel: Int = 35,
    public val mcc: Int? = null,
    public val mnc: Int? = null,
) {
    public val density: Float get() = densityDpi / 160f

    public companion object {
        public val PHONE: DeviceConfig = DeviceConfig()
        public val PHONE_DARK: DeviceConfig = DeviceConfig(nightMode = NightMode.NIGHT)
        public val TABLET: DeviceConfig = DeviceConfig(
            smallestWidthDp = 800,
            widthDp = 800,
            heightDp = 1280,
            screenSize = ScreenSize.XLARGE,
            densityDpi = Densities.XHDPI,
        )
        public val PHONE_LAND: DeviceConfig = DeviceConfig(
            orientation = Orientation.LAND,
            widthDp = 640,
            heightDp = 360,
        )
    }
}

/** Parsed qualifier suffix of one resource directory; null = unspecified. */
public data class QualifierSet(
    public val mcc: Int? = null,
    public val mnc: Int? = null,
    public val locale: String? = null, // normalized "es", "es-419"
    public val layoutDirection: LayoutDirection? = null,
    public val smallestWidthDp: Int? = null,
    public val widthDp: Int? = null,
    public val heightDp: Int? = null,
    public val screenSize: ScreenSize? = null,
    public val longScreen: Boolean? = null,
    public val roundScreen: Boolean? = null,
    public val wideColorGamut: Boolean? = null,
    public val highDynamicRange: Boolean? = null,
    public val orientation: Orientation? = null,
    public val uiMode: UiMode? = null,
    public val nightMode: NightMode? = null,
    public val densityDpi: Int? = null,
    public val noDensity: Boolean = false, // nodpi / anydpi
    public val touchscreen: Touchscreen? = null,
    public val keyboard: Keyboard? = null,
    public val navMethod: NavMethod? = null,
    public val apiLevel: Int? = null,
    /** Qualifier tokens we could not parse; kept so nothing is silently lost. */
    public val unknown: List<String> = emptyList(),
) {
    public val isDefault: Boolean get() = this == DEFAULT

    /** Canonical directory suffix, e.g. `night-v21`, `sw600dp-land`; "" for default. */
    public fun suffix(): String {
        val parts = mutableListOf<String>()
        mcc?.let { parts += "mcc$it" }
        mnc?.let { parts += "mnc$it" }
        locale?.let { parts += if ('-' in it) "b+" + it.replace('-', '+') else it }
        layoutDirection?.let { parts += it.name.lowercase() }
        smallestWidthDp?.let { parts += "sw${it}dp" }
        widthDp?.let { parts += "w${it}dp" }
        heightDp?.let { parts += "h${it}dp" }
        screenSize?.let { parts += it.name.lowercase() }
        longScreen?.let { parts += if (it) "long" else "notlong" }
        roundScreen?.let { parts += if (it) "round" else "notround" }
        wideColorGamut?.let { parts += if (it) "widecg" else "nowidecg" }
        highDynamicRange?.let { parts += if (it) "highdr" else "lowdr" }
        orientation?.let { parts += it.name.lowercase() }
        uiMode?.takeIf { it != UiMode.NORMAL }?.let { parts += it.name.lowercase() }
        nightMode?.let { parts += it.name.lowercase() }
        if (noDensity) parts += "nodpi" else densityDpi?.let { parts += Densities.nameOf(it) }
        touchscreen?.let { parts += it.name.lowercase() }
        keyboard?.let { parts += it.name.lowercase() }
        navMethod?.let { parts += it.name.lowercase() }
        apiLevel?.let { parts += "v$it" }
        parts += unknown
        return parts.joinToString("-")
    }

    public companion object {
        public val DEFAULT: QualifierSet = QualifierSet()

        /**
         * Parses a full directory name (`values-es-night`) or a bare suffix
         * (`es-night`). Returns the base type and the qualifiers; unparseable
         * tokens land in [QualifierSet.unknown] and produce diagnostics via
         * [parseChecked] instead of throwing.
         */
        public fun parseDirectory(dirName: String): Pair<String, QualifierSet> {
            val tokens = dirName.split('-')
            if (tokens.isEmpty()) return dirName to DEFAULT
            return tokens.first() to parseTokens(tokens.drop(1))
        }

        public fun parseSuffix(suffix: String): QualifierSet =
            if (suffix.isBlank()) DEFAULT else parseTokens(suffix.split('-'))

        public fun parseChecked(dirName: String, span: ResSpan? = null): Pair<QualifierSet, List<ResDiagnostic>> {
            val (_, set) = parseDirectory(dirName)
            val diags = set.unknown.map {
                ResDiagnostic(
                    ResSeverity.WARNING,
                    ResCodes.INVALID_QUALIFIER,
                    "unknown qualifier '$it' in directory '$dirName'; variant kept but never preferred",
                    span,
                )
            }
            return set to diags
        }

        private fun parseTokens(tokens: List<String>): QualifierSet {
            var q = QualifierSet()
            val unknown = mutableListOf<String>()
            var i = 0
            while (i < tokens.size) {
                val t = tokens[i]
                val sw = Regex("""sw(\d+)dp""").matchEntire(t)
                val w = Regex("""w(\d+)dp""").matchEntire(t)
                val h = Regex("""h(\d+)dp""").matchEntire(t)
                val v = Regex("""v(\d+)""").matchEntire(t)
                val dpi = Regex("""(\d+)dpi""").matchEntire(t)
                q = when {
                    t.startsWith("mcc") -> q.copy(
                        mcc = t.drop(3).toIntOrNull() ?: run {
                            unknown += t
                            null
                        },
                    )
                    t.startsWith("mnc") -> q.copy(
                        mnc = t.drop(3).toIntOrNull() ?: run {
                            unknown += t
                            null
                        },
                    )
                    t.startsWith("b+") -> q.copy(locale = t.drop(2).replace('+', '-').lowercase())
                    // Legacy locale: 2-3 letter language, optionally followed by rXX region token.
                    t.matches(Regex("""[a-z]{2,3}""")) && q.locale == null -> {
                        val next = tokens.getOrNull(i + 1)
                        if (next != null && next.matches(Regex("""r([A-Z]{2}|[0-9]{3})|\d{3}"""))) {
                            i++
                            q.copy(locale = "$t-${next.removePrefix("r")}".lowercase())
                        } else {
                            q.copy(locale = t)
                        }
                    }
                    t == "ldrtl" -> q.copy(layoutDirection = LayoutDirection.RTL)
                    t == "ldltr" -> q.copy(layoutDirection = LayoutDirection.LTR)
                    sw != null -> q.copy(smallestWidthDp = sw.groupValues[1].toInt())
                    w != null -> q.copy(widthDp = w.groupValues[1].toInt())
                    h != null -> q.copy(heightDp = h.groupValues[1].toInt())
                    t == "small" -> q.copy(screenSize = ScreenSize.SMALL)
                    t == "normal" -> q.copy(screenSize = ScreenSize.NORMAL)
                    t == "large" -> q.copy(screenSize = ScreenSize.LARGE)
                    t == "xlarge" -> q.copy(screenSize = ScreenSize.XLARGE)
                    t == "long" -> q.copy(longScreen = true)
                    t == "notlong" -> q.copy(longScreen = false)
                    t == "round" -> q.copy(roundScreen = true)
                    t == "notround" -> q.copy(roundScreen = false)
                    t == "widecg" -> q.copy(wideColorGamut = true)
                    t == "nowidecg" -> q.copy(wideColorGamut = false)
                    t == "highdr" -> q.copy(highDynamicRange = true)
                    t == "lowdr" -> q.copy(highDynamicRange = false)
                    t == "port" -> q.copy(orientation = Orientation.PORT)
                    t == "land" -> q.copy(orientation = Orientation.LAND)
                    t == "car" -> q.copy(uiMode = UiMode.CAR)
                    t == "desk" -> q.copy(uiMode = UiMode.DESK)
                    t == "television" -> q.copy(uiMode = UiMode.TELEVISION)
                    t == "appliance" -> q.copy(uiMode = UiMode.APPLIANCE)
                    t == "watch" -> q.copy(uiMode = UiMode.WATCH)
                    t == "vrheadset" -> q.copy(uiMode = UiMode.VRHEADSET)
                    t == "night" -> q.copy(nightMode = NightMode.NIGHT)
                    t == "notnight" -> q.copy(nightMode = NightMode.NOTNIGHT)
                    t == "nodpi" || t == "anydpi" -> q.copy(noDensity = true)
                    Densities.BUCKETS.containsKey(t) -> q.copy(densityDpi = Densities.BUCKETS[t])
                    dpi != null -> q.copy(densityDpi = dpi.groupValues[1].toInt())
                    t == "notouch" -> q.copy(touchscreen = Touchscreen.NOTOUCH)
                    t == "finger" -> q.copy(touchscreen = Touchscreen.FINGER)
                    t == "stylus" -> q.copy(touchscreen = Touchscreen.STYLUS)
                    t == "nokeys" -> q.copy(keyboard = Keyboard.NOKEYS)
                    t == "qwerty" -> q.copy(keyboard = Keyboard.QWERTY)
                    t == "12key" -> q.copy(keyboard = Keyboard.TWELVEKEY)
                    t == "nonav" -> q.copy(navMethod = NavMethod.NONAV)
                    t == "dpad" -> q.copy(navMethod = NavMethod.DPAD)
                    t == "trackball" -> q.copy(navMethod = NavMethod.TRACKBALL)
                    t == "wheel" -> q.copy(navMethod = NavMethod.WHEEL)
                    v != null -> q.copy(apiLevel = v.groupValues[1].toInt())
                    else -> {
                        unknown += t
                        q
                    }
                }
                i++
            }
            return q.copy(unknown = unknown)
        }
    }
}

/** One step of the best-match elimination, for IDE explanation. */
public data class MatchStep(public val rule: String, public val eliminated: List<String>, public val remaining: Int)

public object BestMatch {

    /** True when [q] can serve [device] at all (step 1: contradiction check). */
    public fun contradicts(q: QualifierSet, device: DeviceConfig): Boolean {
        if (q.mcc != null && device.mcc != null && q.mcc != device.mcc) return true
        if (q.mnc != null && device.mnc != null && q.mnc != device.mnc) return true
        if (q.locale != null && !localeMatches(q.locale, device.locale)) return true
        if (q.layoutDirection != null && q.layoutDirection != device.layoutDirection) return true
        if (q.smallestWidthDp != null && q.smallestWidthDp > device.smallestWidthDp) return true
        if (q.widthDp != null && q.widthDp > device.widthDp) return true
        if (q.heightDp != null && q.heightDp > device.heightDp) return true
        if (q.screenSize != null && q.screenSize.ordinal > device.screenSize.ordinal) return true
        if (q.longScreen != null && q.longScreen != device.longScreen) return true
        if (q.roundScreen != null && q.roundScreen != device.roundScreen) return true
        if (q.wideColorGamut != null && q.wideColorGamut != device.wideColorGamut) return true
        if (q.highDynamicRange != null && q.highDynamicRange != device.highDynamicRange) return true
        if (q.orientation != null && q.orientation != device.orientation) return true
        if (q.uiMode != null && q.uiMode != device.uiMode) return true
        if (q.nightMode != null && q.nightMode != device.nightMode) return true
        // Density never contradicts (documented Android exception).
        if (q.touchscreen != null && q.touchscreen != device.touchscreen) return true
        if (q.keyboard != null && q.keyboard != device.keyboard) return true
        if (q.navMethod != null && q.navMethod != device.navMethod) return true
        if (q.apiLevel != null && q.apiLevel > device.apiLevel) return true
        return false
    }

    /** `es` matches device `es-419`; `es-419` does not match device `es-ES`. */
    public fun localeMatches(qualifier: String, device: String): Boolean {
        val q = qualifier.lowercase().split('-')
        val d = device.lowercase().split('-')
        if (q.firstOrNull() != d.firstOrNull()) return false
        // Region/script subtag in the qualifier must be present in the device locale.
        return q.drop(1).all { it in d.drop(1) }
    }

    /**
     * Picks the best candidate for [device], or null when every candidate
     * contradicts it (caller then degrades with a placeholder + diagnostic).
     * Ties (identical qualifiers from different source sets) keep the first,
     * so callers order candidates by overlay priority, highest first.
     */
    public fun <T> pick(candidates: List<T>, device: DeviceConfig, qualifiers: (T) -> QualifierSet): T? =
        eliminate(candidates, device, qualifiers).firstOrNull()

    public fun <T> explain(
        candidates: List<T>,
        device: DeviceConfig,
        qualifiers: (T) -> QualifierSet,
        label: (T) -> String,
    ): List<MatchStep> {
        val steps = mutableListOf<MatchStep>()
        var alive = candidates.filter { !contradicts(qualifiers(it), device) }
        steps += MatchStep(
            "contradiction",
            candidates.filter { it !in alive }.map(label),
            alive.size,
        )
        for ((rule, narrow) in precedenceRules<T>(device)) {
            if (alive.size <= 1) break
            val narrowed = narrow(alive, qualifiers)
            if (narrowed.size < alive.size) {
                steps += MatchStep(rule, alive.filter { it !in narrowed }.map(label), narrowed.size)
                alive = narrowed
            }
        }
        return steps
    }

    private fun <T> eliminate(candidates: List<T>, device: DeviceConfig, q: (T) -> QualifierSet): List<T> {
        var alive = candidates.filter { !contradicts(q(it), device) }
        for ((_, narrow) in precedenceRules<T>(device)) {
            if (alive.size <= 1) break
            alive = narrow(alive, q)
        }
        return alive
    }

    /**
     * Precedence-ordered narrowing rules. Each rule: if any survivor specifies
     * the kind, drop survivors that do not, then keep the best specified value.
     */
    private fun <T> precedenceRules(
        device: DeviceConfig,
    ): List<Pair<String, (List<T>, (T) -> QualifierSet) -> List<T>>> {
        fun <V : Comparable<V>> best(
            get: (QualifierSet) -> V?,
            pickBest: (List<V>) -> V,
        ): (List<T>, (T) -> QualifierSet) -> List<T> = { alive, q ->
            val specified = alive.filter { get(q(it)) != null }
            if (specified.isEmpty()) {
                alive
            } else {
                val bestValue = pickBest(specified.mapNotNull { get(q(it)) })
                specified.filter { get(q(it)) == bestValue }
            }
        }
        fun present(get: (QualifierSet) -> Any?): (List<T>, (T) -> QualifierSet) -> List<T> = { alive, q ->
            val specified = alive.filter { get(q(it)) != null }
            if (specified.isEmpty()) alive else specified
        }
        return listOf(
            "mcc" to present { it.mcc },
            "mnc" to present { it.mnc },
            // Locale: exact region beats language-only.
            "locale" to best({ it.locale?.count { c -> c == '-' } }) { it.max() },
            "layoutDirection" to present { it.layoutDirection },
            "smallestWidth" to best({ it.smallestWidthDp }) { it.max() },
            "width" to best({ it.widthDp }) { it.max() },
            "height" to best({ it.heightDp }) { it.max() },
            "screenSize" to best({ it.screenSize?.ordinal }) { it.max() },
            "longScreen" to present { it.longScreen },
            "roundScreen" to present { it.roundScreen },
            "wideColorGamut" to present { it.wideColorGamut },
            "highDynamicRange" to present { it.highDynamicRange },
            "orientation" to present { it.orientation },
            "uiMode" to present { it.uiMode },
            "nightMode" to present { it.nightMode },
            // Density: closest bucket; on a tie prefer the larger (scale down
            // looks better than scale up). nodpi counts as exact.
            "density" to { alive: List<T>, q: (T) -> QualifierSet ->
                val specified = alive.filter { q(it).densityDpi != null || q(it).noDensity }
                if (specified.isEmpty()) {
                    alive
                } else {
                    fun distance(t: T): Pair<Int, Int> {
                        val qs = q(t)
                        if (qs.noDensity) return 0 to 0
                        val dpi = qs.densityDpi!!
                        return kotlin.math.abs(dpi - device.densityDpi) to -dpi
                    }
                    val bestDist = specified.minOf { distance(it).first }
                    val closest = specified.filter { distance(it).first == bestDist }
                    val bestTie = closest.minOf { distance(it).second }
                    closest.filter { distance(it).second == bestTie }
                }
            },
            "touchscreen" to present { it.touchscreen },
            "keyboard" to present { it.keyboard },
            "navMethod" to present { it.navMethod },
            "apiLevel" to best({ it.apiLevel }) { it.max() },
        )
    }
}

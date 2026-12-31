package dev.rota.preview.engine.matrix

/*
 * Multi-configuration matrix (proposal 14): the same preview rendered
 * across devices, locales (incl. RTL), font scales, dark mode and
 * densities. A config is a value; the matrix is their cartesian product
 * with deterministic naming so cells can be diffed and baselined.
 */

public data class DeviceProfile(
    public val name: String,
    public val widthDp: Int,
    public val heightDp: Int,
    public val density: Float = 2f,
    public val isRound: Boolean = false,
    public val isFoldable: Boolean = false,
) {
    init {
        require(widthDp > 0 && heightDp > 0) { "device size must be positive" }
        require(density > 0f) { "density must be > 0" }
    }

    public val widthPx: Int get() = (widthDp * density).toInt()
    public val heightPx: Int get() = (heightDp * density).toInt()
    public val isLandscape: Boolean get() = widthDp > heightDp

    public fun rotated(): DeviceProfile = copy(
        name = "$name-land",
        widthDp = heightDp,
        heightDp = widthDp,
    )

    public companion object {
        public val PHONE_SMALL: DeviceProfile = DeviceProfile("phone-small", 320, 640, 2f)
        public val PHONE: DeviceProfile = DeviceProfile("phone", 360, 800, 2.625f)
        public val PHONE_LARGE: DeviceProfile = DeviceProfile("phone-large", 412, 915, 2.625f)
        public val TABLET: DeviceProfile = DeviceProfile("tablet", 800, 1280, 2f)
        public val FOLDABLE_OPEN: DeviceProfile =
            DeviceProfile("foldable-open", 673, 841, 2.625f, isFoldable = true)
        public val FOLDABLE_CLOSED: DeviceProfile =
            DeviceProfile("foldable-closed", 344, 882, 2.625f, isFoldable = true)
        public val WEAR_ROUND: DeviceProfile = DeviceProfile("wear-round", 192, 192, 2f, isRound = true)
        public val TV: DeviceProfile = DeviceProfile("tv-1080p", 960, 540, 2f)

        public fun defaults(): List<DeviceProfile> =
            listOf(PHONE_SMALL, PHONE, PHONE_LARGE, TABLET, FOLDABLE_OPEN, WEAR_ROUND, TV)
    }
}

public data class LocaleSpec(
    public val language: String,
    public val region: String? = null,
) {
    public val tag: String get() = if (region == null) language else "$language-$region"

    /** Layout direction from the language (Android's RTL language set). */
    public val isRtl: Boolean get() = language.lowercase() in RTL_LANGUAGES

    /** Pseudo-locale for length/expansion testing (en-XA style). */
    public val isPseudo: Boolean get() = region == "XA" || region == "XB"

    /** Text expansion factor pseudo-locales apply (~30% for en-XA). */
    public val textExpansion: Float get() = if (isPseudo) 1.3f else 1f

    override fun toString(): String = tag

    public companion object {
        private val RTL_LANGUAGES = setOf("ar", "fa", "he", "iw", "ur", "ps", "sd", "ug", "yi")

        public val EN_US: LocaleSpec = LocaleSpec("en", "US")
        public val ES_AR: LocaleSpec = LocaleSpec("es", "AR")
        public val AR_EG: LocaleSpec = LocaleSpec("ar", "EG")
        public val HE_IL: LocaleSpec = LocaleSpec("he", "IL")
        public val DE_DE: LocaleSpec = LocaleSpec("de", "DE")
        public val JA_JP: LocaleSpec = LocaleSpec("ja", "JP")
        public val PSEUDO: LocaleSpec = LocaleSpec("en", "XA")

        public fun parse(tag: String): LocaleSpec {
            val parts = tag.replace('_', '-').split("-")
            return LocaleSpec(parts[0], parts.getOrNull(1))
        }
    }
}

/** One cell of the matrix: everything that can change a render. */
public data class PreviewConfig(
    public val device: DeviceProfile = DeviceProfile.PHONE,
    public val locale: LocaleSpec = LocaleSpec.EN_US,
    public val fontScale: Float = 1f,
    public val darkMode: Boolean = false,
    public val densityOverride: Float? = null,
) {
    init {
        require(fontScale > 0f) { "fontScale must be > 0" }
    }

    public val density: Float get() = densityOverride ?: device.density
    public val isRtl: Boolean get() = locale.isRtl
    public val widthPx: Int get() = (device.widthDp * density).toInt()
    public val heightPx: Int get() = (device.heightDp * density).toInt()

    /** Stable cell name, safe for file names and baseline keys. */
    public fun cellName(): String {
        val parts = mutableListOf(device.name, locale.tag)
        if (fontScale != 1f) parts += "font${fontScale}x"
        if (darkMode) parts += "dark"
        if (densityOverride != null) parts += "d${densityOverride}"
        return parts.joinToString("_")
    }

    /** Qualifier string in Android resource style, e.g. `es-rAR-night`. */
    public fun qualifiers(): String {
        val parts = mutableListOf<String>()
        parts += locale.language
        locale.region?.let { parts += "r$it" }
        if (device.widthDp >= 600) parts += "sw600dp"
        if (darkMode) parts += "night"
        if (device.isLandscape) parts += "land"
        return parts.joinToString("-")
    }

    /** Hash of everything render-relevant; part of cache keys (proposal 15). */
    public fun configHash(): Long {
        var hash = 1469598103934665603L
        fun mix(value: Long) {
            hash = (hash xor value) * 1099511628211L
        }
        mix(device.widthDp.toLong())
        mix(device.heightDp.toLong())
        mix(density.toBits().toLong())
        mix(locale.tag.hashCode().toLong())
        mix(fontScale.toBits().toLong())
        mix(if (darkMode) 1L else 0L)
        return hash
    }
}

/** Builder for the cartesian product; every axis defaults to one value. */
public class MatrixBuilder {
    private var devices: List<DeviceProfile> = listOf(DeviceProfile.PHONE)
    private var locales: List<LocaleSpec> = listOf(LocaleSpec.EN_US)
    private var fontScales: List<Float> = listOf(1f)
    private var darkModes: List<Boolean> = listOf(false)
    private var densities: List<Float?> = listOf(null)

    public fun devices(vararg values: DeviceProfile): MatrixBuilder = apply { devices = values.toList() }
    public fun devices(values: List<DeviceProfile>): MatrixBuilder = apply { devices = values }
    public fun locales(vararg values: LocaleSpec): MatrixBuilder = apply { locales = values.toList() }
    public fun locales(values: List<LocaleSpec>): MatrixBuilder = apply { locales = values }
    public fun fontScales(vararg values: Float): MatrixBuilder = apply { fontScales = values.toList() }
    public fun darkModes(vararg values: Boolean): MatrixBuilder = apply { darkModes = values.toList() }
    public fun densities(vararg values: Float?): MatrixBuilder = apply { densities = values.toList() }

    public fun build(): List<PreviewConfig> {
        val configs = mutableListOf<PreviewConfig>()
        for (device in devices) {
            for (locale in locales) {
                for (fontScale in fontScales) {
                    for (dark in darkModes) {
                        for (density in densities) {
                            configs += PreviewConfig(device, locale, fontScale, dark, density)
                        }
                    }
                }
            }
        }
        return configs
    }
}

public fun previewMatrix(block: MatrixBuilder.() -> Unit): List<PreviewConfig> =
    MatrixBuilder().apply(block).build()

/** The standard confidence matrix: 3 devices x 3 locales x light/dark. */
public fun standardMatrix(): List<PreviewConfig> = previewMatrix {
    devices(DeviceProfile.PHONE_SMALL, DeviceProfile.PHONE, DeviceProfile.TABLET)
    locales(LocaleSpec.EN_US, LocaleSpec.ES_AR, LocaleSpec.AR_EG)
    darkModes(false, true)
}

/** Accessibility-focused matrix: font scales + RTL + pseudo-locale. */
public fun accessibilityMatrix(): List<PreviewConfig> = previewMatrix {
    devices(DeviceProfile.PHONE)
    locales(LocaleSpec.EN_US, LocaleSpec.AR_EG, LocaleSpec.PSEUDO)
    fontScales(1f, 1.3f, 2f)
}

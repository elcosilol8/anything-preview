package dev.rotalexdev.anything.preview.compose.preview

/**
 * `@Preview` model with the full AndroidX / Fast Compose notation
 * (decision 5B clarification: "support @Preview notation like Fast
 * Compose").
 *
 * Every parameter of `androidx.compose.ui.tooling.preview.Preview` is
 * modelled with its real default, so a preview written for Android
 * Studio / Fast Compose means the same thing here: viewport size,
 * background, device spec, uiMode night mask, font scale, locale,
 * api level, wallpaper, system UI / decoration visibility, group/name
 * organisation and `showBackground`. Multi-preview meta-annotations and
 * `@PreviewParameter` providers expand into concrete variants in
 * [PreviewDiscovery].
 * Experimental until v1.0 (8B).
 */

/** Well-known `Devices` specs (width/height in dp, as AndroidX defines them). */
public data class DeviceSpec(
    public val id: String,
    public val widthDp: Int,
    public val heightDp: Int,
    public val dpi: Int = 420,
    public val isRound: Boolean = false,
) {
    public companion object {
        public val PIXEL_7: DeviceSpec = DeviceSpec("id:pixel_7", 412, 915, 420)
        public val PIXEL_7_PRO: DeviceSpec = DeviceSpec("id:pixel_7_pro", 412, 892, 512)
        public val PIXEL_6: DeviceSpec = DeviceSpec("id:pixel_6", 412, 915, 420)
        public val PIXEL_4: DeviceSpec = DeviceSpec("id:pixel_4", 393, 830, 440)
        public val PIXEL_3: DeviceSpec = DeviceSpec("id:pixel_3", 393, 786, 440)
        public val NEXUS_5: DeviceSpec = DeviceSpec("id:Nexus 5", 360, 640, 480)
        public val NEXUS_7: DeviceSpec = DeviceSpec("id:Nexus 7", 600, 960, 320)
        public val NEXUS_10: DeviceSpec = DeviceSpec("id:Nexus 10", 800, 1280, 320)
        public val TABLET: DeviceSpec = DeviceSpec("spec:width=1280dp,height=800dp,dpi=240", 1280, 800, 240)
        public val FOLDABLE: DeviceSpec = DeviceSpec("spec:width=673dp,height=841dp", 673, 841, 420)
        public val DESKTOP: DeviceSpec = DeviceSpec("spec:width=1920dp,height=1080dp,dpi=160", 1920, 1080, 160)
        public val WEAR_OS_SMALL_ROUND: DeviceSpec =
            DeviceSpec("id:wearos_small_round", 192, 192, 320, isRound = true)
        public val WEAR_OS_LARGE_ROUND: DeviceSpec =
            DeviceSpec("id:wearos_large_round", 227, 227, 320, isRound = true)
        public val WEAR_OS_RECT: DeviceSpec = DeviceSpec("id:wearos_rect", 201, 238, 320)
        public val AUTOMOTIVE_1024p: DeviceSpec =
            DeviceSpec("id:automotive_1024p_landscape", 1024, 768, 160)
        public val TV_1080p: DeviceSpec = DeviceSpec("id:tv_1080p", 960, 540, 320)

        private val BY_ID: Map<String, DeviceSpec> = listOf(
            PIXEL_7, PIXEL_7_PRO, PIXEL_6, PIXEL_4, PIXEL_3, NEXUS_5, NEXUS_7,
            NEXUS_10, TABLET, FOLDABLE, DESKTOP, WEAR_OS_SMALL_ROUND,
            WEAR_OS_LARGE_ROUND, WEAR_OS_RECT, AUTOMOTIVE_1024p, TV_1080p,
        ).associateBy { it.id }

        private val BY_CONSTANT: Map<String, DeviceSpec> = mapOf(
            "PIXEL_7" to PIXEL_7, "PIXEL_7_PRO" to PIXEL_7_PRO, "PIXEL_6" to PIXEL_6,
            "PIXEL_4" to PIXEL_4, "PIXEL_3" to PIXEL_3, "NEXUS_5" to NEXUS_5,
            "NEXUS_7" to NEXUS_7, "NEXUS_10" to NEXUS_10, "TABLET" to TABLET,
            "FOLDABLE" to FOLDABLE, "DESKTOP" to DESKTOP,
            "WEAR_OS_SMALL_ROUND" to WEAR_OS_SMALL_ROUND,
            "WEAR_OS_LARGE_ROUND" to WEAR_OS_LARGE_ROUND,
            "WEAR_OS_RECT" to WEAR_OS_RECT,
            "AUTOMOTIVE_1024p" to AUTOMOTIVE_1024p, "TV_1080p" to TV_1080p,
        )

        /** Resolves `Devices.PIXEL_7`, its id string, or a `spec:` string. */
        public fun resolve(device: String): DeviceSpec? {
            BY_CONSTANT[device.substringAfterLast('.')]?.let { return it }
            BY_ID[device]?.let { return it }
            if (device.startsWith("spec:")) return parseSpec(device)
            return null
        }

        /** Parses `spec:width=411dp,height=891dp,dpi=420,isRound=true`. */
        public fun parseSpec(spec: String): DeviceSpec? {
            val body = spec.removePrefix("spec:")
            var width: Int? = null
            var height: Int? = null
            var dpi = 420
            var round = false
            for (part in body.split(',')) {
                val pieces = part.split('=', limit = 2)
                if (pieces.size != 2) continue
                val key = pieces[0].trim()
                val value = pieces[1].trim()
                when (key) {
                    "width" -> width = value.removeSuffix("dp").removeSuffix("px").toIntOrNull()
                    "height" -> height = value.removeSuffix("dp").removeSuffix("px").toIntOrNull()
                    "dpi" -> dpi = value.toIntOrNull() ?: dpi
                    "isRound" -> round = value.toBoolean()
                    "orientation" -> Unit // width/height already encode it
                    "chinSize" -> Unit
                }
            }
            val w = width ?: return null
            val h = height ?: return null
            return DeviceSpec(spec, w, h, dpi, round)
        }
    }
}

/** `Configuration.UI_MODE_*` night mask values, as Android defines them. */
public object UiMode {
    public const val UI_MODE_NIGHT_UNDEFINED: Int = 0x00
    public const val UI_MODE_NIGHT_NO: Int = 0x10
    public const val UI_MODE_NIGHT_YES: Int = 0x20
    public const val UI_MODE_NIGHT_MASK: Int = 0x30
    public const val UI_MODE_TYPE_NORMAL: Int = 0x01
    public const val UI_MODE_TYPE_DESK: Int = 0x02
    public const val UI_MODE_TYPE_CAR: Int = 0x03
    public const val UI_MODE_TYPE_TELEVISION: Int = 0x04
    public const val UI_MODE_TYPE_WATCH: Int = 0x06

    public fun isNight(uiMode: Int): Boolean =
        uiMode and UI_MODE_NIGHT_MASK == UI_MODE_NIGHT_YES

    /** Resolves a constant expression like `Configuration.UI_MODE_NIGHT_YES`. */
    public fun resolve(expression: String): Int? = when (expression.substringAfterLast('.')) {
        "UI_MODE_NIGHT_UNDEFINED" -> UI_MODE_NIGHT_UNDEFINED
        "UI_MODE_NIGHT_NO" -> UI_MODE_NIGHT_NO
        "UI_MODE_NIGHT_YES" -> UI_MODE_NIGHT_YES
        "UI_MODE_TYPE_NORMAL" -> UI_MODE_TYPE_NORMAL
        "UI_MODE_TYPE_DESK" -> UI_MODE_TYPE_DESK
        "UI_MODE_TYPE_CAR" -> UI_MODE_TYPE_CAR
        "UI_MODE_TYPE_TELEVISION" -> UI_MODE_TYPE_TELEVISION
        "UI_MODE_TYPE_WATCH" -> UI_MODE_TYPE_WATCH
        else -> null
    }
}

/**
 * One `@Preview` use, fully resolved. Defaults match AndroidX exactly;
 * [widthDp]/[heightDp] of -1 mean "wrap content / device size".
 */
public data class PreviewAnnotation(
    public val name: String = "",
    public val group: String = "",
    public val apiLevel: Int = -1,
    public val widthDp: Int = -1,
    public val heightDp: Int = -1,
    public val locale: String = "",
    public val fontScale: Float = 1f,
    public val showSystemUi: Boolean = false,
    public val showBackground: Boolean = false,
    /** ARGB; 0 = unset (theme background). */
    public val backgroundColor: Long = 0L,
    public val uiMode: Int = UiMode.UI_MODE_NIGHT_UNDEFINED,
    public val device: String = "",
    public val wallpaper: Int = -1,
    public val showDecoration: Boolean = true,
) {
    public val isNight: Boolean get() = UiMode.isNight(uiMode)

    /** Device spec when [device] names one, else null. */
    public val deviceSpec: DeviceSpec?
        get() = if (device.isEmpty()) null else DeviceSpec.resolve(device)

    /**
     * Effective viewport: explicit width/height win, then device spec,
     * then the default phone viewport previews use when unconstrained.
     */
    public fun effectiveViewport(
        defaultWidthDp: Int = DEFAULT_WIDTH_DP,
        defaultHeightDp: Int = DEFAULT_HEIGHT_DP,
    ): Pair<Int, Int> {
        val spec = deviceSpec
        val width = when {
            widthDp > 0 -> widthDp
            spec != null -> spec.widthDp
            else -> defaultWidthDp
        }
        val height = when {
            heightDp > 0 -> heightDp
            spec != null -> spec.heightDp
            else -> defaultHeightDp
        }
        return width to height
    }

    public companion object {
        public const val DEFAULT_WIDTH_DP: Int = 412
        public const val DEFAULT_HEIGHT_DP: Int = 915
        public val DEFAULT: PreviewAnnotation = PreviewAnnotation()
    }
}

/** `@PreviewParameter(provider = …, limit = …)` on a preview parameter. */
public data class PreviewParameterAnnotation(
    public val providerClass: String,
    public val limit: Int = Int.MAX_VALUE,
)

/** One concrete preview variant: a function + one resolved annotation + inputs. */
public data class PreviewDescriptor(
    /** Stable id: `package.Function#name[group](param=value)`. */
    public val id: String,
    public val functionName: String,
    public val packageName: String?,
    public val annotation: PreviewAnnotation,
    /** Parameter values from a `@PreviewParameter` provider, by parameter name. */
    public val parameterValues: Map<String, Any?> = emptyMap(),
    public val isComposable: Boolean = true,
    public val sourceLine: Int = 0,
) {
    public val displayName: String
        get() = annotation.name.ifEmpty { functionName }
    public val group: String get() = annotation.group
    public val viewportDp: Pair<Int, Int> get() = annotation.effectiveViewport()
}

/** A discovery problem that does not stop other previews from listing. */
public data class PreviewDiagnostic(
    public val functionName: String,
    public val message: String,
    public val sourceLine: Int = 0,
)

public data class PreviewDiscoveryResult(
    public val previews: List<PreviewDescriptor>,
    public val diagnostics: List<PreviewDiagnostic>,
) {
    public fun byGroup(group: String): List<PreviewDescriptor> =
        previews.filter { it.group == group }

    public fun byName(name: String): List<PreviewDescriptor> =
        previews.filter { it.displayName == name || it.functionName == name }

    public val groups: List<String>
        get() = previews.map { it.group }.distinct()

    public fun summary(): String =
        "${previews.size} preview(s) in ${groups.size} group(s), ${diagnostics.size} diagnostic(s)"
}

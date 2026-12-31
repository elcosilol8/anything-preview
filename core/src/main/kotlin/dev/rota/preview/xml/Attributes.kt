package dev.rota.preview.xml

/**
 * Typed access to one element's attributes.
 *
 * Resolution order for a value, mirroring Android preview semantics:
 * `tools:` override (preview-only) → explicit attribute → style item →
 * caller default. Every accessor records which attributes were consumed so
 * [reportUnknown] can flag typos (`android:layot_width`) as warnings.
 */
internal class AttributeReader(
    private val element: XmlElement,
    private val resolver: ResourceResolver,
    private val bag: DiagnosticBag,
    private val path: String,
    /** Flattened `style="@style/..."` items, lowest precedence. */
    private val styleItems: Map<String, String> = emptyMap(),
) {
    private val consumed = mutableSetOf<String>()

    private fun raw(name: String): Pair<String, SourceSpan?>? {
        // tools: attributes exist precisely to override values at design time.
        element.attributes.firstOrNull { it.prefix == "tools" && it.localName == name }
            ?.let {
                consumed += it.qualifiedName
                return it.value to it.span
            }
        element.attributes.firstOrNull { it.localName == name && it.prefix != "tools" }
            ?.let {
                consumed += it.qualifiedName
                return it.value to it.span
            }
        styleItems[name]?.let { return it to element.span }
        return null
    }

    fun has(name: String): Boolean = raw(name) != null

    fun string(name: String): String? = raw(name)?.let { (value, span) -> resolver.resolveString(value, span, path) }

    fun rawString(name: String): String? = raw(name)?.first

    fun color(name: String): ColorValue? = raw(name)?.let { (value, span) -> resolver.resolveColor(value, span, path) }

    fun dimension(name: String): Dimension? =
        raw(name)?.let { (value, span) -> resolver.resolveDimension(value, span, path) }

    /** Dimension already converted to dp (percent/match/wrap yield [fallback]). */
    fun dimensionDp(name: String, density: Density, fallback: Float = 0f): Float =
        dimension(name)?.toDpOrNull(density) ?: fallback

    fun bool(name: String, default: Boolean = false): Boolean =
        raw(name)?.let { (value, span) -> resolver.resolveBool(value, span, path) } ?: default

    fun int(name: String, default: Int = 0): Int =
        raw(name)?.let { (value, span) -> resolver.resolveInt(value, span, path) } ?: default

    fun float(name: String, default: Float = 0f): Float =
        raw(name)?.let { (value, span) -> resolver.resolveFloat(value, span, path) } ?: default

    fun gravity(name: String): Gravity? {
        val (value, span) = raw(name) ?: return null
        return Gravity.parse(value) ?: run {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "gravity '$value' has an unknown flag",
                span,
                path,
            )
            null
        }
    }

    fun visibility(): Visibility = when (val value = rawString("visibility")?.trim()) {
        null, "visible" -> Visibility.VISIBLE

        "invisible" -> Visibility.INVISIBLE

        "gone" -> Visibility.GONE

        else -> {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "visibility '$value' is not visible/invisible/gone",
                element.span,
                path,
            )
            Visibility.VISIBLE
        }
    }

    fun orientation(): Orientation = when (val value = rawString("orientation")?.trim()) {
        null, "horizontal" -> Orientation.HORIZONTAL

        "vertical" -> Orientation.VERTICAL

        else -> {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "orientation '$value' is not horizontal/vertical",
                element.span,
                path,
            )
            Orientation.HORIZONTAL
        }
    }

    /** The id declared by `android:id="@+id/name"`, if any. */
    fun id(): String? {
        val (value, span) = raw("id") ?: return null
        return ResourceRef.idName(value) ?: run {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "id '$value' is not of the form @+id/name",
                span,
                path,
            )
            null
        }
    }

    fun background(): Background? {
        val (value, span) = raw("background") ?: raw("backgroundTint")?.let { return null }
            ?: return null
        return backgroundFrom(value, span)
    }

    fun backgroundFrom(value: String, span: SourceSpan?): Background? {
        val trimmed = value.trim()
        val ref = ResourceRef.parse(trimmed)
        return when {
            ref != null && ref.themeAttribute -> {
                // Selectable backgrounds have no color; keep them symbolic.
                if (ref.name.contains("selectable", ignoreCase = true)) {
                    Background.Themed(ref.name)
                } else {
                    resolver.resolveColor(trimmed, span, path)?.let { Background.Color(it) }
                        ?: Background.Themed(ref.name)
                }
            }

            ref != null && ref.type == ResourceType.DRAWABLE ->
                resolver.resolveDrawableName(trimmed, span, path)?.let { Background.Drawable(it) }

            else -> resolver.resolveColor(trimmed, span, path)?.let { Background.Color(it) }
        }
    }

    fun drawable(name: String): String? =
        raw(name)?.let { (value, span) -> resolver.resolveDrawableName(value, span, path) }

    /** Padding: `padding` sets all sides, per-side attrs override it. */
    fun padding(density: Density): Insets = insets("padding", density)

    fun margin(density: Density): Insets = insets("layout_margin", density)

    private fun insets(prefix: String, density: Density): Insets {
        val all = dimensionDp(prefix, density, Float.NaN)
        val horizontal = dimensionDp("${prefix}Horizontal", density, Float.NaN)
        val vertical = dimensionDp("${prefix}Vertical", density, Float.NaN)

        // Start/end are mapped to left/right: previews assume LTR.
        fun side(specific: String, startEnd: String?, axis: Float): Float {
            val own = dimensionDp(specific, density, Float.NaN)
            if (!own.isNaN()) return own
            if (startEnd != null) {
                val se = dimensionDp(startEnd, density, Float.NaN)
                if (!se.isNaN()) return se
            }
            if (!axis.isNaN()) return axis
            return if (all.isNaN()) 0f else all
        }
        return Insets(
            left = side("${prefix}Left", "${prefix}Start", horizontal),
            top = side("${prefix}Top", null, vertical),
            right = side("${prefix}Right", "${prefix}End", horizontal),
            bottom = side("${prefix}Bottom", null, vertical),
        )
    }

    fun common(density: Density): CommonProps = CommonProps(
        padding = padding(density),
        background = background(),
        visibility = visibility(),
        alpha = float("alpha", 1f).coerceIn(0f, 1f),
        minWidthDp = dimensionDp("minWidth", density),
        minHeightDp = dimensionDp("minHeight", density),
        clickable = bool("clickable"),
        enabled = bool("enabled", default = true),
        contentDescription = string("contentDescription"),
        tag = rawString("tag"),
        elevationDp = dimensionDp("elevation", density),
    )

    fun layoutParams(density: Density, parentIsConstraint: Boolean): LayoutParams {
        val width = dimension("layout_width") ?: run {
            bag.warning(
                DiagnosticCode.MISSING_ATTRIBUTE,
                "missing android:layout_width; assuming wrap_content",
                element.span,
                path,
            )
            Dimension.WrapContent
        }
        val height = dimension("layout_height") ?: run {
            bag.warning(
                DiagnosticCode.MISSING_ATTRIBUTE,
                "missing android:layout_height; assuming wrap_content",
                element.span,
                path,
            )
            Dimension.WrapContent
        }
        return LayoutParams(
            width = width,
            height = height,
            margin = margin(density),
            weight = float("layout_weight"),
            gravity = gravity("layout_gravity"),
            constraint = if (parentIsConstraint) constraintParams(density) else null,
        )
    }

    private fun constraintTarget(name: String): String? {
        val value = rawString(name)?.trim() ?: return null
        if (value == "parent") return "parent"
        return ResourceRef.idName(value) ?: run {
            bag.warning(
                DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                "constraint target '$value' is not @id/name or parent",
                element.span,
                path,
            )
            null
        }
    }

    private fun constraintParams(density: Density): ConstraintParams {
        fun goneMargin(name: String): Float? = if (has(name)) dimensionDp(name, density) else null
        return ConstraintParams(
            startToStartOf = constraintTarget("layout_constraintStart_toStartOf")
                ?: constraintTarget("layout_constraintLeft_toLeftOf"),
            startToEndOf = constraintTarget("layout_constraintStart_toEndOf")
                ?: constraintTarget("layout_constraintLeft_toRightOf"),
            endToStartOf = constraintTarget("layout_constraintEnd_toStartOf")
                ?: constraintTarget("layout_constraintRight_toLeftOf"),
            endToEndOf = constraintTarget("layout_constraintEnd_toEndOf")
                ?: constraintTarget("layout_constraintRight_toRightOf"),
            topToTopOf = constraintTarget("layout_constraintTop_toTopOf"),
            topToBottomOf = constraintTarget("layout_constraintTop_toBottomOf"),
            bottomToTopOf = constraintTarget("layout_constraintBottom_toTopOf"),
            bottomToBottomOf = constraintTarget("layout_constraintBottom_toBottomOf"),
            baselineToBaselineOf = constraintTarget("layout_constraintBaseline_toBaselineOf"),
            horizontalBias = float("layout_constraintHorizontal_bias", 0.5f).coerceIn(0f, 1f),
            verticalBias = float("layout_constraintVertical_bias", 0.5f).coerceIn(0f, 1f),
            dimensionRatio = rawString("layout_constraintDimensionRatio"),
            horizontalChainStyle = chainStyle("layout_constraintHorizontal_chainStyle"),
            verticalChainStyle = chainStyle("layout_constraintVertical_chainStyle"),
            horizontalWeight = float("layout_constraintHorizontal_weight"),
            verticalWeight = float("layout_constraintVertical_weight"),
            goneMarginStartDp = goneMargin("layout_goneMarginStart")
                ?: goneMargin("layout_goneMarginLeft"),
            goneMarginEndDp = goneMargin("layout_goneMarginEnd")
                ?: goneMargin("layout_goneMarginRight"),
            goneMarginTopDp = goneMargin("layout_goneMarginTop"),
            goneMarginBottomDp = goneMargin("layout_goneMarginBottom"),
        )
    }

    private fun chainStyle(name: String): ChainStyle = when (rawString(name)?.trim()) {
        "spread_inside" -> ChainStyle.SPREAD_INSIDE
        "packed" -> ChainStyle.PACKED
        else -> ChainStyle.SPREAD
    }

    fun textStyle(density: Density): TextStyleProps {
        val textStyle = rawString("textStyle") ?: ""
        val maxLines = when {
            has("maxLines") -> int("maxLines", Int.MAX_VALUE)
            bool("singleLine") -> 1
            else -> Int.MAX_VALUE
        }
        return TextStyleProps(
            textSizeSp = dimension("textSize")?.let { dim ->
                when (dim) {
                    is Dimension.Sp -> dim.value
                    is Dimension.Dp -> dim.value
                    is Dimension.Px -> density.pxToDp(dim.value)
                    else -> null
                }
            } ?: 14f,
            textColor = color("textColor"),
            hintColor = color("textColorHint"),
            bold = "bold" in textStyle,
            italic = "italic" in textStyle,
            gravity = gravity("gravity") ?: Gravity.TOP_START,
            maxLines = maxLines,
            minLines = int("minLines"),
            ellipsize = when (rawString("ellipsize")?.trim()) {
                "start" -> Ellipsize.START
                "middle" -> Ellipsize.MIDDLE
                "end" -> Ellipsize.END
                "marquee" -> Ellipsize.MARQUEE
                else -> Ellipsize.NONE
            },
            singleLine = bool("singleLine"),
            letterSpacing = float("letterSpacing"),
            lineSpacingMultiplier = float("lineSpacingMultiplier", 1f),
            allCaps = bool("textAllCaps"),
        )
    }

    /**
     * Warns about attributes nobody consumed and that are not in the known
     * set. `tools:` attributes are always allowed (design-time metadata).
     */
    fun reportUnknown() {
        for (attribute in element.attributes) {
            if (attribute.prefix == "tools") continue
            if (attribute.qualifiedName in consumed) continue
            if (attribute.localName in KNOWN_ATTRIBUTES) continue
            bag.warning(
                DiagnosticCode.UNKNOWN_ATTRIBUTE,
                "unknown attribute '${attribute.qualifiedName}' on <${element.localName}>",
                attribute.span,
                path,
            )
        }
    }

    fun markConsumed(vararg names: String) {
        for (attribute in element.attributes) {
            if (attribute.localName in names) consumed += attribute.qualifiedName
        }
    }

    private companion object {
        /** Attributes understood somewhere in the interpreter or harmless. */
        val KNOWN_ATTRIBUTES: Set<String> = setOf(
            // identity / structure
            "id", "tag", "name", "class", "layout", "style", "theme",
            // size / position
            "layout_width", "layout_height", "layout_weight", "layout_gravity",
            "layout_margin", "layout_marginLeft", "layout_marginRight",
            "layout_marginTop", "layout_marginBottom", "layout_marginStart",
            "layout_marginEnd", "layout_marginHorizontal", "layout_marginVertical",
            "minWidth", "minHeight", "maxWidth", "maxHeight",
            // padding
            "padding", "paddingLeft", "paddingRight", "paddingTop", "paddingBottom",
            "paddingStart", "paddingEnd", "paddingHorizontal", "paddingVertical",
            // appearance
            "background", "backgroundTint", "foreground", "alpha", "visibility",
            "elevation", "translationZ", "clickable", "enabled", "focusable",
            "contentDescription", "importantForAccessibility", "stateListAnimator",
            // containers
            "orientation", "gravity", "weightSum", "baselineAligned",
            "fillViewport", "scrollbars", "divider", "showDividers",
            "measureWithLargestChild", "clipToPadding", "clipChildren",
            "layout_constraintStart_toStartOf", "layout_constraintStart_toEndOf",
            "layout_constraintEnd_toStartOf", "layout_constraintEnd_toEndOf",
            "layout_constraintLeft_toLeftOf", "layout_constraintLeft_toRightOf",
            "layout_constraintRight_toLeftOf", "layout_constraintRight_toRightOf",
            "layout_constraintTop_toTopOf", "layout_constraintTop_toBottomOf",
            "layout_constraintBottom_toTopOf", "layout_constraintBottom_toBottomOf",
            "layout_constraintBaseline_toBaselineOf",
            "layout_constraintHorizontal_bias", "layout_constraintVertical_bias",
            "layout_constraintDimensionRatio",
            "layout_constraintHorizontal_chainStyle", "layout_constraintVertical_chainStyle",
            "layout_constraintHorizontal_weight", "layout_constraintVertical_weight",
            "layout_constraintWidth_percent", "layout_constraintHeight_percent",
            "layout_goneMarginStart", "layout_goneMarginEnd",
            "layout_goneMarginLeft", "layout_goneMarginRight",
            "layout_goneMarginTop", "layout_goneMarginBottom",
            // text
            "text", "hint", "textSize", "textColor", "textColorHint", "textStyle",
            "textAllCaps", "maxLines", "minLines", "lines", "ellipsize",
            "singleLine", "letterSpacing", "lineSpacingMultiplier",
            "lineSpacingExtra", "fontFamily", "typeface", "inputType",
            "autoLink", "linksClickable", "textAlignment", "includeFontPadding",
            // image / compound / progress
            "src", "srcCompat", "scaleType", "tint", "adjustViewBounds",
            "checked", "buttonTint", "icon", "iconGravity", "iconPadding",
            "indeterminate", "progress", "max", "progressTint",
            "cornerRadius", "strokeWidth", "strokeColor", "cardElevation",
            "cardBackgroundColor", "rippleColor", "insetLeft", "insetTop",
            "insetRight", "insetBottom", "onClick", "saveEnabled",
            "duplicateParentState", "fitsSystemWindows", "keepScreenOn",
            "nextFocusDown", "nextFocusUp", "labelFor", "accessibilityHeading",
        )
    }
}

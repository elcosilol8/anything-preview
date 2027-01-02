package dev.rotalexdev.anything.preview.unified.ir

/** Four-sided spacing in dp, used for padding and margin. */
public data class Insets(
    public val left: Double,
    public val top: Double,
    public val right: Double,
    public val bottom: Double,
) {
    init {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite()) {
            "Insets values must be finite"
        }
    }

    public val horizontal: Double get() = left + right
    public val vertical: Double get() = top + bottom
    public val isZero: Boolean get() = left == 0.0 && top == 0.0 && right == 0.0 && bottom == 0.0

    public operator fun plus(other: Insets): Insets =
        Insets(left + other.left, top + other.top, right + other.right, bottom + other.bottom)

    public companion object {
        public val ZERO: Insets = Insets(0.0, 0.0, 0.0, 0.0)

        public fun all(value: Double): Insets = Insets(value, value, value, value)

        public fun symmetric(horizontal: Double = 0.0, vertical: Double = 0.0): Insets =
            Insets(horizontal, vertical, horizontal, vertical)
    }
}

/** How a node's width or height is determined. */
public sealed interface SizeSpec {
    /** Exactly [dp] density-independent pixels. */
    public data class Fixed(public val dp: Double) : SizeSpec {
        init {
            require(dp.isFinite() && dp >= 0.0) { "SizeSpec.Fixed dp must be finite and >= 0, was $dp" }
        }
    }

    /** Fill the space the parent offers on this axis. */
    public data object Fill : SizeSpec

    /** Size to content. */
    public data object Wrap : SizeSpec

    /** A [fraction] (0.0–1.0) of the space the parent offers on this axis. */
    public data class Fraction(public val fraction: Double) : SizeSpec {
        init {
            require(fraction.isFinite() && fraction in 0.0..1.0) {
                "SizeSpec.Fraction must be in 0.0..1.0, was $fraction"
            }
        }
    }

    /**
     * A CSS `calc()` size: [fraction] of the space the parent offers
     * plus a fixed [dp] offset (`calc(100% - 16px)` is fraction 1.0,
     * dp -16). Either component may be negative or exceed the offered
     * space; layout floors the resolved size at zero, as CSS does.
     */
    public data class Calc(public val fraction: Double, public val dp: Double) : SizeSpec {
        init {
            require(fraction.isFinite() && dp.isFinite()) {
                "SizeSpec.Calc must be finite, was fraction=$fraction dp=$dp"
            }
        }

        /** Resolved dp against [offered] parent space, floored at zero. */
        public fun resolve(offered: Double): Double = (fraction * offered + dp).coerceAtLeast(0.0)
    }
}

/** A stroke around a node; [width] and [cornerRadiusDp] are in dp.
 * [cornerRadiusDp] null means "follow the node corner". */
public data class Border(
    public val width: Double,
    public val color: PropValue.Color,
    public val cornerRadiusDp: Double? = null,
) {
    init {
        require(width.isFinite() && width >= 0.0) { "Border width must be finite and >= 0, was $width" }
        require(cornerRadiusDp == null || (cornerRadiusDp.isFinite() && cornerRadiusDp >= 0.0)) {
            "Border cornerRadiusDp must be finite and >= 0, was $cornerRadiusDp"
        }
    }
}

/**
 * Visual/layout styling shared by every node kind, factored out of [Props]
 * because both frontends express the same concepts (padding, background,
 * corner, alpha…) with different syntax. Everything is nullable: null means
 * "not specified", which is what makes [mergedWith] a correct cascade —
 * a theme style merged under a node style keeps theme values the node did
 * not set. Kind-specific attributes stay in [Props].
 *
 * All sizes are dp ([cornerRadius] and [elevation] included). [weight]
 * is the flex weight inside a row/column parent.
 */
public data class Style(
    public val padding: Insets? = null,
    public val margin: Insets? = null,
    public val background: PropValue.Color? = null,
    public val cornerRadius: Double? = null,
    public val alpha: Float? = null,
    public val elevation: Double? = null,
    public val border: Border? = null,
    public val width: SizeSpec? = null,
    public val height: SizeSpec? = null,
    public val weight: Float? = null,
) {
    init {
        require(cornerRadius == null || (cornerRadius.isFinite() && cornerRadius >= 0.0)) {
            "Style cornerRadius must be finite and >= 0, was $cornerRadius"
        }
        require(alpha == null || alpha in 0f..1f) { "Style alpha must be in 0f..1f, was $alpha" }
        require(elevation == null || elevation.isFinite()) {
            "Style elevation must be finite, was $elevation"
        }
        require(weight == null || (weight.isFinite() && weight >= 0f)) {
            "Style weight must be finite and >= 0, was $weight"
        }
    }

    public val isEmpty: Boolean get() = this == EMPTY

    /** Cascade: fields set in [other] win, unset fields keep this style's. */
    public fun mergedWith(other: Style): Style = Style(
        padding = other.padding ?: padding,
        margin = other.margin ?: margin,
        background = other.background ?: background,
        cornerRadius = other.cornerRadius ?: cornerRadius,
        alpha = other.alpha ?: alpha,
        elevation = other.elevation ?: elevation,
        border = other.border ?: border,
        width = other.width ?: width,
        height = other.height ?: height,
        weight = other.weight ?: weight,
    )

    public companion object {
        public val EMPTY: Style = Style()
    }
}

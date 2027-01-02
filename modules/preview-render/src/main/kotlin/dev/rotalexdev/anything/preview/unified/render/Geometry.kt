package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import kotlin.math.cos
import kotlin.math.sin

/*
 * Render-side geometry in dp (Double), matching the IR's coordinate space:
 * layout and paint never convert units, density only matters when a surface
 * rasterizes the [DisplayList]. [Bounds] and `Insets` come from the IR;
 * this file adds the point/size/transform/color vocabulary paint needs.
 */

/** A 2D point in dp, origin at the viewport's top-left. */
public data class Point(public val x: Double, public val y: Double) {
    public operator fun plus(other: Point): Point = Point(x + other.x, y + other.y)

    public operator fun minus(other: Point): Point = Point(x - other.x, y - other.y)

    public companion object {
        public val ZERO: Point = Point(0.0, 0.0)
    }
}

/** A 2D size in dp; components are finite and non-negative. */
public data class Size(public val width: Double, public val height: Double) {
    init {
        require(width.isFinite() && width >= 0.0) { "Size width must be finite and >= 0, was $width" }
        require(height.isFinite() && height >= 0.0) { "Size height must be finite and >= 0, was $height" }
    }

    public val isEmpty: Boolean get() = width == 0.0 || height == 0.0

    public operator fun plus(other: Size): Size = Size(width + other.width, height + other.height)

    public companion object {
        public val ZERO: Size = Size(0.0, 0.0)
    }
}

/** Top-left corner of these bounds as a [Point]. */
public val Bounds.topLeft: Point get() = Point(x, y)

/** Size of these bounds. */
public val Bounds.size: Size get() = Size(width, height)

/** These bounds moved by ([dx], [dy]); size unchanged. */
public fun Bounds.translated(dx: Double, dy: Double): Bounds = Bounds(x + dx, y + dy, width, height)

/** These bounds moved so their top-left sits at [point]; size unchanged. */
public fun Bounds.at(point: Point): Bounds = Bounds(point.x, point.y, width, height)

/**
 * 2D affine transform: `[a c tx; b d ty]`, applied as
 * `x' = a*x + c*y + tx`, `y' = b*x + d*y + ty`.
 * Composition `outer * inner` applies [inner] first, then [outer] — the
 * order a nested [PaintCommand.Transform] tree reads in.
 */
public data class Affine(
    public val a: Double,
    public val b: Double,
    public val c: Double,
    public val d: Double,
    public val tx: Double,
    public val ty: Double,
) {
    public fun apply(point: Point): Point = Point(a * point.x + c * point.y + tx, b * point.x + d * point.y + ty)

    /** Axis-aligned bounds of [bounds] after this transform (corner hull). */
    public fun apply(bounds: Bounds): Bounds {
        val corners = listOf(
            apply(Point(bounds.x, bounds.y)),
            apply(Point(bounds.right, bounds.y)),
            apply(Point(bounds.x, bounds.bottom)),
            apply(Point(bounds.right, bounds.bottom)),
        )
        val minX = corners.minOf { it.x }
        val maxX = corners.maxOf { it.x }
        val minY = corners.minOf { it.y }
        val maxY = corners.maxOf { it.y }
        return Bounds(minX, minY, maxX - minX, maxY - minY)
    }

    public operator fun times(other: Affine): Affine = Affine(
        a = a * other.a + c * other.b,
        b = b * other.a + d * other.b,
        c = a * other.c + c * other.d,
        d = b * other.c + d * other.d,
        tx = a * other.tx + c * other.ty + tx,
        ty = b * other.tx + d * other.ty + ty,
    )

    /** Signed area scale factor `a*d - b*c`; zero exactly when singular. */
    public val determinant: Double get() = a * d - b * c

    /**
     * Inverse transform, or null when this transform is singular
     * (determinant zero, e.g. `scale(0)`) or the inverse would not
     * be finite (near-singular overflow, non-finite components).
     * A singular transform collapses its subtree onto a line or a
     * point, so it has no local space to map a viewport point back
     * into; callers doing hit testing treat null as not hittable.
     */
    public fun inverseOrNull(): Affine? {
        val det = determinant
        if (det == 0.0 || !det.isFinite()) return null
        // `+ 0.0` normalizes -0.0 (e.g. inverting identity) to 0.0,
        // so the inverse compares equal to the transform it undoes.
        val inverse = Affine(
            a = d / det + 0.0,
            b = -b / det + 0.0,
            c = -c / det + 0.0,
            d = a / det + 0.0,
            tx = (c * ty - d * tx) / det + 0.0,
            ty = (b * tx - a * ty) / det + 0.0,
        )
        val finite = listOf(inverse.a, inverse.b, inverse.c, inverse.d, inverse.tx, inverse.ty)
            .all { it.isFinite() }
        return if (finite) inverse else null
    }

    public val isIdentity: Boolean get() = this == IDENTITY

    public val isTranslationOnly: Boolean get() = a == 1.0 && b == 0.0 && c == 0.0 && d == 1.0

    public companion object {
        public val IDENTITY: Affine = Affine(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)

        public fun translate(dx: Double, dy: Double): Affine = Affine(1.0, 0.0, 0.0, 1.0, dx, dy)

        public fun scale(sx: Double, sy: Double = sx): Affine = Affine(sx, 0.0, 0.0, sy, 0.0, 0.0)

        /** Clockwise rotation (screen coordinates, y down) around the origin. */
        public fun rotate(degrees: Double): Affine {
            val radians = Math.toRadians(degrees)
            val cos = cos(radians)
            val sin = sin(radians)
            return Affine(cos, sin, -sin, cos, 0.0, 0.0)
        }

        /** CSS `skew(xDeg, yDeg)`: x shears by tan(x), y by tan(y). */
        public fun skew(xDegrees: Double, yDegrees: Double = 0.0): Affine = Affine(
            1.0,
            kotlin.math.tan(Math.toRadians(yDegrees)),
            kotlin.math.tan(Math.toRadians(xDegrees)),
            1.0,
            0.0,
            0.0,
        )

        /** Rotation around [pivot] instead of the origin. */
        public fun rotate(degrees: Double, pivot: Point): Affine =
            translate(pivot.x, pivot.y) * rotate(degrees) * translate(-pivot.x, -pivot.y)
    }
}

/**
 * Packed ARGB color for paint commands. A value class over the same 32-bit
 * packing as [PropValue.Color], so converting IR colors is free and a
 * display list stays independent of prop types.
 */
@JvmInline
public value class Argb(public val packed: Long) {
    init {
        require(packed in 0..0xFFFF_FFFFL) { "Argb must fit in 32 bits, was $packed" }
    }

    public val alpha: Int get() = (packed ushr 24).toInt() and 0xFF
    public val red: Int get() = (packed ushr 16).toInt() and 0xFF
    public val green: Int get() = (packed ushr 8).toInt() and 0xFF
    public val blue: Int get() = packed.toInt() and 0xFF

    /** This color with its alpha replaced by [alpha] (0.0–1.0, clamped). */
    public fun withAlpha(alpha: Double): Argb {
        val channel = (alpha.coerceIn(0.0, 1.0) * 255.0).toInt()
        return Argb((channel.toLong() shl 24) or (packed and 0x00FF_FFFFL))
    }

    /** This color with its alpha multiplied by [factor] (0.0–1.0). */
    public fun multipliedAlpha(factor: Double): Argb = withAlpha(alpha / 255.0 * factor)

    public fun toHexString(): String = "#%08X".format(packed)

    public companion object {
        public val TRANSPARENT: Argb = Argb(0x0000_0000)
        public val BLACK: Argb = Argb(0xFF00_0000)
        public val WHITE: Argb = Argb(0xFFFF_FFFF)

        public fun of(alpha: Int, red: Int, green: Int, blue: Int): Argb {
            for (channel in intArrayOf(alpha, red, green, blue)) {
                require(channel in 0..255) { "color channel must be in 0..255, was $channel" }
            }
            return Argb(
                (alpha.toLong() shl 24) or (red.toLong() shl 16) or
                    (green.toLong() shl 8) or blue.toLong(),
            )
        }

        /** Opaque color from 0–255 RGB channels. */
        public fun rgb(red: Int, green: Int, blue: Int): Argb = of(255, red, green, blue)

        public fun parseOrNull(text: String): Argb? = PropValue.Color.parseOrNull(text)?.let { Argb(it.argb) }
    }
}

/** This IR color as a paint [Argb]. */
public fun PropValue.Color.toArgb(): Argb = Argb(argb)

/** This paint color as an IR [PropValue.Color]. */
public fun Argb.toPropColor(): PropValue.Color = PropValue.Color(packed)

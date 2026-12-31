package dev.rotalexdev.anything.preview.engine.paint

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Geometry primitives for the paint engine (proposal 9).
 *
 * Everything is Float-based and in "preview pixels": the interpreter lays
 * out in dp and multiplies by density before emitting a display list, so
 * this layer never needs to know about dp. Types are immutable value
 * objects; transforms produce new values instead of mutating.
 */

/** A 2D point in preview pixels. */
public data class Point(public val x: Float, public val y: Float) {
    public operator fun plus(other: Point): Point = Point(x + other.x, y + other.y)

    public operator fun minus(other: Point): Point = Point(x - other.x, y - other.y)

    public operator fun times(scale: Float): Point = Point(x * scale, y * scale)

    public fun distanceTo(other: Point): Float {
        val dx = x - other.x
        val dy = y - other.y
        return sqrt(dx * dx + dy * dy)
    }

    /** Linear interpolation; [t] is not clamped so callers can extrapolate. */
    public fun lerp(other: Point, t: Float): Point = Point(x + (other.x - x) * t, y + (other.y - y) * t)

    public fun isFinite(): Boolean = x.isFinite() && y.isFinite()

    public companion object {
        public val ZERO: Point = Point(0f, 0f)
    }
}

/** A 2D size in preview pixels; negative components are rejected. */
public data class Size(public val width: Float, public val height: Float) {
    init {
        require(width >= 0f && height >= 0f) { "Size must be non-negative: $width x $height" }
    }

    public val area: Float get() = width * height
    public val isEmpty: Boolean get() = width <= 0f || height <= 0f
    public val aspectRatio: Float get() = if (height == 0f) Float.POSITIVE_INFINITY else width / height

    public operator fun times(scale: Float): Size = Size(width * scale, height * scale)

    /** Scales so this size fits inside [bounds] keeping aspect; never upscales unless asked. */
    public fun fitInside(bounds: Size, allowUpscale: Boolean = false): Size {
        if (isEmpty || bounds.isEmpty) return Size(0f, 0f)
        var scale = min(bounds.width / width, bounds.height / height)
        if (!allowUpscale) scale = min(scale, 1f)
        return Size(width * scale, height * scale)
    }

    public companion object {
        public val ZERO: Size = Size(0f, 0f)
    }
}

/** An axis-aligned rectangle; [right]/[bottom] are exclusive edges. */
public data class Rect(
    public val left: Float,
    public val top: Float,
    public val right: Float,
    public val bottom: Float,
) {
    init {
        require(right >= left && bottom >= top) { "Rect edges inverted: ($left,$top)-($right,$bottom)" }
    }

    public val width: Float get() = right - left
    public val height: Float get() = bottom - top
    public val size: Size get() = Size(width, height)
    public val center: Point get() = Point((left + right) / 2f, (top + bottom) / 2f)
    public val topLeft: Point get() = Point(left, top)
    public val bottomRight: Point get() = Point(right, bottom)
    public val isEmpty: Boolean get() = width <= 0f || height <= 0f
    public val area: Float get() = width * height

    public fun contains(point: Point): Boolean =
        point.x >= left && point.x < right && point.y >= top && point.y < bottom

    public fun contains(other: Rect): Boolean =
        other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom

    public fun intersects(other: Rect): Boolean =
        other.left < right && other.right > left && other.top < bottom && other.bottom > top

    /** Intersection, or null when the rectangles do not overlap. */
    public fun intersect(other: Rect): Rect? {
        val l = max(left, other.left)
        val t = max(top, other.top)
        val r = min(right, other.right)
        val b = min(bottom, other.bottom)
        return if (r > l && b > t) Rect(l, t, r, b) else null
    }

    /** Smallest rectangle containing both. */
    public fun union(other: Rect): Rect = Rect(
        min(left, other.left),
        min(top, other.top),
        max(right, other.right),
        max(bottom, other.bottom),
    )

    public fun translate(dx: Float, dy: Float): Rect = Rect(left + dx, top + dy, right + dx, bottom + dy)

    public fun translate(offset: Point): Rect = translate(offset.x, offset.y)

    /** Grows (or shrinks, with negative values) every edge by [amount]. */
    public fun inflate(amount: Float): Rect = Rect(left - amount, top - amount, right + amount, bottom + amount)
        .takeIf { it.right >= it.left && it.bottom >= it.top }
        ?: Rect(center.x, center.y, center.x, center.y)

    public fun inset(insets: Insets): Rect {
        val l = left + insets.left
        val t = top + insets.top
        val r = max(l, right - insets.right)
        val b = max(t, bottom - insets.bottom)
        return Rect(l, t, r, b)
    }

    /** Clamps [point] into this rectangle (edges inclusive). */
    public fun clamp(point: Point): Point = Point(point.x.coerceIn(left, right), point.y.coerceIn(top, bottom))

    /** Fraction of this rect covered by [other], in `0..1`; 0 when empty. */
    public fun overlapFraction(other: Rect): Float {
        if (isEmpty) return 0f
        val hit = intersect(other) ?: return 0f
        return hit.area / area
    }

    public companion object {
        public val EMPTY: Rect = Rect(0f, 0f, 0f, 0f)

        public fun fromOffsetSize(offset: Point, size: Size): Rect =
            Rect(offset.x, offset.y, offset.x + size.width, offset.y + size.height)

        public fun fromCenter(center: Point, size: Size): Rect = Rect(
            center.x - size.width / 2f,
            center.y - size.height / 2f,
            center.x + size.width / 2f,
            center.y + size.height / 2f,
        )

        /** Bounding box of [points], or [EMPTY] for an empty list. */
        public fun bounding(points: List<Point>): Rect {
            if (points.isEmpty()) return EMPTY
            var l = points[0].x
            var t = points[0].y
            var r = points[0].x
            var b = points[0].y
            for (p in points) {
                l = min(l, p.x)
                t = min(t, p.y)
                r = max(r, p.x)
                b = max(b, p.y)
            }
            return Rect(l, t, r, b)
        }
    }
}

/** Per-edge insets (padding/margin style). */
public data class Insets(
    public val left: Float = 0f,
    public val top: Float = 0f,
    public val right: Float = 0f,
    public val bottom: Float = 0f,
) {
    public val horizontal: Float get() = left + right
    public val vertical: Float get() = top + bottom

    public operator fun plus(other: Insets): Insets =
        Insets(left + other.left, top + other.top, right + other.right, bottom + other.bottom)

    public companion object {
        public val ZERO: Insets = Insets()

        public fun all(value: Float): Insets = Insets(value, value, value, value)

        public fun symmetric(horizontal: Float, vertical: Float): Insets =
            Insets(horizontal, vertical, horizontal, vertical)
    }
}

/** Corner radii of a rounded rectangle, clockwise from top-start. */
public data class CornerRadii(
    public val topStart: Float = 0f,
    public val topEnd: Float = 0f,
    public val bottomEnd: Float = 0f,
    public val bottomStart: Float = 0f,
) {
    init {
        require(topStart >= 0f && topEnd >= 0f && bottomEnd >= 0f && bottomStart >= 0f) {
            "Corner radii must be non-negative"
        }
    }

    public val isSquare: Boolean
        get() = topStart == 0f && topEnd == 0f && bottomEnd == 0f && bottomStart == 0f

    /** Radii clamped so adjacent corners never overlap inside [size]. */
    public fun clampedTo(size: Size): CornerRadii {
        fun clampPair(a: Float, b: Float, limit: Float): Pair<Float, Float> {
            val sum = a + b
            if (sum <= limit || sum == 0f) return a to b
            val scale = limit / sum
            return (a * scale) to (b * scale)
        }
        var ts = topStart
        var te = topEnd
        var be = bottomEnd
        var bs = bottomStart
        clampPair(ts, te, size.width).let {
            ts = it.first
            te = it.second
        }
        clampPair(bs, be, size.width).let {
            bs = it.first
            be = it.second
        }
        clampPair(ts, bs, size.height).let {
            ts = it.first
            bs = it.second
        }
        clampPair(te, be, size.height).let {
            te = it.first
            be = it.second
        }
        return CornerRadii(ts, te, be, bs)
    }

    /** Mirrors start/end for RTL layouts. */
    public fun mirrored(): CornerRadii = CornerRadii(topEnd, topStart, bottomStart, bottomEnd)

    public companion object {
        public val SQUARE: CornerRadii = CornerRadii()

        public fun all(radius: Float): CornerRadii = CornerRadii(radius, radius, radius, radius)

        public fun top(radius: Float): CornerRadii = CornerRadii(topStart = radius, topEnd = radius)

        public fun bottom(radius: Float): CornerRadii = CornerRadii(bottomEnd = radius, bottomStart = radius)
    }
}

/**
 * 2D affine transform stored as the six meaningful coefficients:
 * `x' = a*x + c*y + e`, `y' = b*x + d*y + f`. Composition follows the
 * usual canvas convention: `(outer * inner).map(p) == outer.map(inner.map(p))`.
 */
public data class Affine(
    public val a: Float = 1f,
    public val b: Float = 0f,
    public val c: Float = 0f,
    public val d: Float = 1f,
    public val e: Float = 0f,
    public val f: Float = 0f,
) {
    public val determinant: Float get() = a * d - b * c
    public val isIdentity: Boolean get() = this == IDENTITY
    public val isTranslationOnly: Boolean get() = a == 1f && b == 0f && c == 0f && d == 1f

    public fun map(point: Point): Point = Point(a * point.x + c * point.y + e, b * point.x + d * point.y + f)

    /** Maps a vector (no translation component). */
    public fun mapVector(point: Point): Point = Point(a * point.x + c * point.y, b * point.x + d * point.y)

    public operator fun times(other: Affine): Affine = Affine(
        a = a * other.a + c * other.b,
        b = b * other.a + d * other.b,
        c = a * other.c + c * other.d,
        d = b * other.c + d * other.d,
        e = a * other.e + c * other.f + e,
        f = b * other.e + d * other.f + f,
    )

    /** Inverse, or null when the transform collapses space (det ~ 0). */
    public fun inverse(): Affine? {
        val det = determinant
        if (abs(det) < 1e-9f) return null
        val inv = 1f / det
        return Affine(
            a = d * inv,
            b = -b * inv,
            c = -c * inv,
            d = a * inv,
            e = (c * f - d * e) * inv,
            f = (b * e - a * f) * inv,
        )
    }

    /** Axis-aligned bounds of [rect] after mapping its four corners. */
    public fun mapRect(rect: Rect): Rect = Rect.bounding(
        listOf(
            map(Point(rect.left, rect.top)),
            map(Point(rect.right, rect.top)),
            map(Point(rect.right, rect.bottom)),
            map(Point(rect.left, rect.bottom)),
        ),
    )

    /** Uniform scale factor approximation (length of the mapped X axis). */
    public fun scaleFactor(): Float = sqrt(a * a + b * b)

    public companion object {
        public val IDENTITY: Affine = Affine()

        public fun translate(dx: Float, dy: Float): Affine = Affine(e = dx, f = dy)

        public fun scale(sx: Float, sy: Float = sx): Affine = Affine(a = sx, d = sy)

        public fun rotate(degrees: Float): Affine {
            val rad = Math.toRadians(degrees.toDouble())
            val cos = cos(rad).toFloat()
            val sin = sin(rad).toFloat()
            return Affine(a = cos, b = sin, c = -sin, d = cos)
        }

        public fun rotateAround(degrees: Float, pivot: Point): Affine =
            translate(pivot.x, pivot.y) * rotate(degrees) * translate(-pivot.x, -pivot.y)

        public fun scaleAround(sx: Float, sy: Float, pivot: Point): Affine =
            translate(pivot.x, pivot.y) * scale(sx, sy) * translate(-pivot.x, -pivot.y)
    }
}

package dev.rota.preview.engine.paint

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Vector paths for the display list: move/line/quadratic/cubic/arc/close
 * segments, flattening to polylines with adaptive subdivision, fill-rule
 * containment, stroke outlining, and an SVG path-data parser (the format
 * Android vector drawables use, so `<vector>` support can feed this IR).
 */

public enum class FillRule { NON_ZERO, EVEN_ODD }

public enum class StrokeCap { BUTT, ROUND, SQUARE }

public enum class StrokeJoin { MITER, ROUND, BEVEL }

public sealed interface PathSegment {
    public data class MoveTo(public val point: Point) : PathSegment
    public data class LineTo(public val point: Point) : PathSegment
    public data class QuadTo(public val control: Point, public val end: Point) : PathSegment
    public data class CubicTo(
        public val control1: Point,
        public val control2: Point,
        public val end: Point,
    ) : PathSegment

    /** Elliptical arc from the current point to [end]; SVG semantics. */
    public data class ArcTo(
        public val radiusX: Float,
        public val radiusY: Float,
        public val rotationDegrees: Float,
        public val largeArc: Boolean,
        public val sweep: Boolean,
        public val end: Point,
    ) : PathSegment

    public data object Close : PathSegment
}

/** An immutable vector path: an ordered list of segments. */
public data class Path(public val segments: List<PathSegment> = emptyList()) {
    public val isEmpty: Boolean get() = segments.isEmpty()

    public fun transform(matrix: Affine): Path {
        if (matrix.isIdentity) return this
        return Path(
            segments.flatMap { segment ->
                when (segment) {
                    is PathSegment.MoveTo -> listOf(PathSegment.MoveTo(matrix.map(segment.point)))
                    is PathSegment.LineTo -> listOf(PathSegment.LineTo(matrix.map(segment.point)))
                    is PathSegment.QuadTo -> listOf(
                        PathSegment.QuadTo(matrix.map(segment.control), matrix.map(segment.end)),
                    )
                    is PathSegment.CubicTo -> listOf(
                        PathSegment.CubicTo(
                            matrix.map(segment.control1),
                            matrix.map(segment.control2),
                            matrix.map(segment.end),
                        ),
                    )
                    is PathSegment.ArcTo -> {
                        // Elliptical arcs do not survive general affine
                        // transforms as arcs; flatten in local space and
                        // emit transformed line segments (exact at the
                        // flattening tolerance, like real engines' cubics).
                        val flat = Path(listOf(PathSegment.MoveTo(lastPointBefore(segment)), segment))
                        val points = flat.flatten(tolerance = 0.1f).firstOrNull().orEmpty().drop(1)
                        if (points.isEmpty()) {
                            listOf(PathSegment.LineTo(matrix.map(segment.end)))
                        } else {
                            points.map { PathSegment.LineTo(matrix.map(it)) }
                        }
                    }
                    PathSegment.Close -> listOf(PathSegment.Close)
                }
            },
        )
    }

    private fun lastPointBefore(target: PathSegment): Point {
        var current = Point.ZERO
        for (segment in segments) {
            if (segment === target) return current
            current = when (segment) {
                is PathSegment.MoveTo -> segment.point
                is PathSegment.LineTo -> segment.point
                is PathSegment.QuadTo -> segment.end
                is PathSegment.CubicTo -> segment.end
                is PathSegment.ArcTo -> segment.end
                PathSegment.Close -> current
            }
        }
        return current
    }

    /**
     * Flattens to one polyline per subpath. Curves subdivide until the
     * control polygon is within [tolerance] px of the chord (capped depth
     * so degenerate curves terminate).
     */
    public fun flatten(tolerance: Float = 0.25f): List<List<Point>> {
        val subpaths = mutableListOf<List<Point>>()
        var current = mutableListOf<Point>()
        var cursor = Point.ZERO
        var subpathStart = Point.ZERO
        fun flush() {
            if (current.size >= 2) subpaths += current.toList()
            current = mutableListOf()
        }
        for (segment in segments) {
            when (segment) {
                is PathSegment.MoveTo -> {
                    flush()
                    cursor = segment.point
                    subpathStart = cursor
                    current += cursor
                }
                is PathSegment.LineTo -> {
                    if (current.isEmpty()) current += cursor
                    cursor = segment.point
                    current += cursor
                }
                is PathSegment.QuadTo -> {
                    if (current.isEmpty()) current += cursor
                    flattenQuad(cursor, segment.control, segment.end, tolerance, 0, current)
                    cursor = segment.end
                }
                is PathSegment.CubicTo -> {
                    if (current.isEmpty()) current += cursor
                    flattenCubic(cursor, segment.control1, segment.control2, segment.end, tolerance, 0, current)
                    cursor = segment.end
                }
                is PathSegment.ArcTo -> {
                    if (current.isEmpty()) current += cursor
                    flattenArc(cursor, segment, current)
                    cursor = segment.end
                }
                PathSegment.Close -> {
                    if (current.isNotEmpty() && current.last() != subpathStart) current += subpathStart
                    cursor = subpathStart
                    flush()
                }
            }
        }
        flush()
        return subpaths
    }

    public fun bounds(tolerance: Float = 0.5f): Rect {
        val points = flatten(tolerance).flatten()
        return if (points.isEmpty()) Rect.EMPTY else Rect.bounding(points)
    }

    /** Fill-rule containment test against the flattened outline. */
    public fun contains(point: Point, rule: FillRule = FillRule.NON_ZERO): Boolean {
        var winding = 0
        var crossings = 0
        for (subpath in flatten()) {
            for (i in subpath.indices) {
                val a = subpath[i]
                val b = subpath[(i + 1) % subpath.size]
                if (a.y <= point.y) {
                    if (b.y > point.y && isLeft(a, b, point) > 0f) winding++
                } else {
                    if (b.y <= point.y && isLeft(a, b, point) < 0f) winding--
                }
                if ((a.y > point.y) != (b.y > point.y)) {
                    val xAtY = a.x + (point.y - a.y) / (b.y - a.y) * (b.x - a.x)
                    if (xAtY > point.x) crossings++
                }
            }
        }
        return when (rule) {
            FillRule.NON_ZERO -> winding != 0
            FillRule.EVEN_ODD -> crossings % 2 == 1
        }
    }

    /** Approximate outline length in px (flattened). */
    public fun length(): Float {
        var total = 0f
        for (subpath in flatten()) {
            for (i in 1 until subpath.size) total += subpath[i - 1].distanceTo(subpath[i])
        }
        return total
    }

    /**
     * Stroke outline as a filled path: offsets each polyline vertex along
     * averaged normals, with round joins/caps approximated by fan segments.
     * Miter joins fall back to bevel past [miterLimit] like Skia.
     */
    public fun strokeOutline(
        width: Float,
        cap: StrokeCap = StrokeCap.BUTT,
        join: StrokeJoin = StrokeJoin.MITER,
        miterLimit: Float = 4f,
    ): Path {
        require(width > 0f) { "stroke width must be > 0" }
        val half = width / 2f
        val out = mutableListOf<PathSegment>()
        for (subpath in flatten()) {
            val closed = subpath.size > 2 && subpath.first() == subpath.last()
            val points = if (closed) subpath.dropLast(1) else subpath
            if (points.size < 2) continue
            val left = offsetSide(points, half, closed, join, miterLimit, side = 1f)
            val right = offsetSide(points, half, closed, join, miterLimit, side = -1f).reversed()
            val outline = left + right
            out += PathSegment.MoveTo(outline.first())
            outline.drop(1).forEach { out += PathSegment.LineTo(it) }
            if (!closed && cap != StrokeCap.BUTT) {
                // Round/square caps are approximated by extending the
                // outline with a fan around each endpoint.
                addCap(out, points.last(), points[points.size - 2], half, cap)
            }
            out += PathSegment.Close
            if (!closed && cap != StrokeCap.BUTT) {
                val startCap = mutableListOf<PathSegment>()
                addCap(startCap, points.first(), points[1], half, cap)
                out += startCap
                out += PathSegment.Close
            }
        }
        return Path(out)
    }

    private fun addCap(
        out: MutableList<PathSegment>,
        center: Point,
        towards: Point,
        half: Float,
        cap: StrokeCap,
    ) {
        val direction = center - towards
        val len = sqrt(direction.x * direction.x + direction.y * direction.y)
        if (len == 0f) return
        val ux = direction.x / len
        val uy = direction.y / len
        when (cap) {
            StrokeCap.SQUARE -> {
                val tip = Point(center.x + ux * half, center.y + uy * half)
                out += PathSegment.LineTo(Point(tip.x - uy * half, tip.y + ux * half))
                out += PathSegment.LineTo(Point(tip.x + uy * half, tip.y - ux * half))
            }
            StrokeCap.ROUND -> {
                val baseAngle = atan2(uy.toDouble(), ux.toDouble())
                out += PathSegment.MoveTo(Point(center.x - uy * half, center.y + ux * half))
                for (step in 1..6) {
                    val angle = baseAngle - Math.PI / 2 + Math.PI * step / 6
                    out += PathSegment.LineTo(
                        Point(
                            center.x + (cos(angle) * half).toFloat(),
                            center.y + (sin(angle) * half).toFloat(),
                        ),
                    )
                }
            }
            StrokeCap.BUTT -> Unit
        }
    }

    private fun offsetSide(
        points: List<Point>,
        half: Float,
        closed: Boolean,
        join: StrokeJoin,
        miterLimit: Float,
        side: Float,
    ): List<Point> {
        val result = mutableListOf<Point>()
        val count = points.size
        for (i in points.indices) {
            val prev = points[(i - 1 + count) % count]
            val next = points[(i + 1) % count]
            val point = points[i]
            if (!closed && (i == 0 || i == count - 1)) {
                val other = if (i == 0) next else prev
                val normal = normalOf(point, other, flip = i != 0)
                result += Point(point.x + normal.x * half * side, point.y + normal.y * half * side)
                continue
            }
            val n1 = normalOf(prev, point)
            val n2 = normalOf(point, next)
            var mx = (n1.x + n2.x) * side
            var my = (n1.y + n2.y) * side
            val mLen = sqrt(mx * mx + my * my)
            if (mLen < 1e-6f) {
                result += Point(point.x + n1.x * half * side, point.y + n1.y * half * side)
                continue
            }
            mx /= mLen
            my /= mLen
            val dot = mx * n1.x * side + my * n1.y * side
            val miterScale = if (dot > 0.001f) 1f / dot else Float.MAX_VALUE
            when {
                join == StrokeJoin.MITER && miterScale <= miterLimit ->
                    result += Point(point.x + mx * half * miterScale, point.y + my * half * miterScale)
                join == StrokeJoin.ROUND -> {
                    result += Point(point.x + n1.x * half * side, point.y + n1.y * half * side)
                    result += Point(point.x + mx * half, point.y + my * half)
                    result += Point(point.x + n2.x * half * side, point.y + n2.y * half * side)
                }
                else -> {
                    result += Point(point.x + n1.x * half * side, point.y + n1.y * half * side)
                    result += Point(point.x + n2.x * half * side, point.y + n2.y * half * side)
                }
            }
        }
        return result
    }

    private fun normalOf(from: Point, to: Point, flip: Boolean = false): Point {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val len = sqrt(dx * dx + dy * dy)
        if (len == 0f) return Point(0f, -1f)
        val sign = if (flip) -1f else 1f
        return Point(-dy / len * sign, dx / len * sign)
    }

    public operator fun plus(other: Path): Path = Path(segments + other.segments)

    public companion object {
        public val EMPTY: Path = Path()

        public fun rect(rect: Rect): Path = Path(
            listOf(
                PathSegment.MoveTo(Point(rect.left, rect.top)),
                PathSegment.LineTo(Point(rect.right, rect.top)),
                PathSegment.LineTo(Point(rect.right, rect.bottom)),
                PathSegment.LineTo(Point(rect.left, rect.bottom)),
                PathSegment.Close,
            ),
        )

        public fun roundRect(rect: Rect, radii: CornerRadii): Path {
            val r = radii.clampedTo(rect.size)
            if (r.isSquare) return rect(rect)
            val b = PathBuilder()
            b.moveTo(rect.left + r.topStart, rect.top)
            b.lineTo(rect.right - r.topEnd, rect.top)
            b.arcTo(r.topEnd, r.topEnd, 0f, largeArc = false, sweep = true, rect.right, rect.top + r.topEnd)
            b.lineTo(rect.right, rect.bottom - r.bottomEnd)
            b.arcTo(
                r.bottomEnd,
                r.bottomEnd,
                0f,
                largeArc = false,
                sweep = true,
                rect.right - r.bottomEnd,
                rect.bottom,
            )
            b.lineTo(rect.left + r.bottomStart, rect.bottom)
            b.arcTo(
                r.bottomStart,
                r.bottomStart,
                0f,
                largeArc = false,
                sweep = true,
                rect.left,
                rect.bottom - r.bottomStart,
            )
            b.lineTo(rect.left, rect.top + r.topStart)
            b.arcTo(r.topStart, r.topStart, 0f, largeArc = false, sweep = true, rect.left + r.topStart, rect.top)
            b.close()
            return b.build()
        }

        public fun oval(rect: Rect): Path {
            val cx = rect.center.x
            val cy = rect.center.y
            val rx = rect.width / 2f
            val ry = rect.height / 2f
            val b = PathBuilder()
            b.moveTo(cx + rx, cy)
            b.arcTo(rx, ry, 0f, largeArc = false, sweep = true, cx, cy + ry)
            b.arcTo(rx, ry, 0f, largeArc = false, sweep = true, cx - rx, cy)
            b.arcTo(rx, ry, 0f, largeArc = false, sweep = true, cx, cy - ry)
            b.arcTo(rx, ry, 0f, largeArc = false, sweep = true, cx + rx, cy)
            b.close()
            return b.build()
        }

        public fun circle(center: Point, radius: Float): Path =
            oval(Rect.fromCenter(center, Size(radius * 2, radius * 2)))

        public fun polygon(points: List<Point>): Path {
            if (points.isEmpty()) return EMPTY
            val segments = mutableListOf<PathSegment>(PathSegment.MoveTo(points.first()))
            points.drop(1).forEach { segments += PathSegment.LineTo(it) }
            segments += PathSegment.Close
            return Path(segments)
        }

        /** Regular polygon / star helper used by icon-ish previews. */
        public fun regularPolygon(center: Point, radius: Float, sides: Int, rotationDegrees: Float = -90f): Path {
            require(sides >= 3) { "polygon needs at least 3 sides" }
            val points = (0 until sides).map { i ->
                val angle = Math.toRadians((rotationDegrees + 360f * i / sides).toDouble())
                Point(
                    center.x + (cos(angle) * radius).toFloat(),
                    center.y + (sin(angle) * radius).toFloat(),
                )
            }
            return polygon(points)
        }
    }
}

private fun isLeft(a: Point, b: Point, p: Point): Float =
    (b.x - a.x) * (p.y - a.y) - (p.x - a.x) * (b.y - a.y)

private fun flattenQuad(p0: Point, p1: Point, p2: Point, tolerance: Float, depth: Int, out: MutableList<Point>) {
    val flatness = pointLineDistance(p1, p0, p2)
    if (flatness <= tolerance || depth >= 16) {
        out += p2
        return
    }
    val q0 = p0.lerp(p1, 0.5f)
    val q1 = p1.lerp(p2, 0.5f)
    val mid = q0.lerp(q1, 0.5f)
    flattenQuad(p0, q0, mid, tolerance, depth + 1, out)
    flattenQuad(mid, q1, p2, tolerance, depth + 1, out)
}

private fun flattenCubic(
    p0: Point,
    p1: Point,
    p2: Point,
    p3: Point,
    tolerance: Float,
    depth: Int,
    out: MutableList<Point>,
) {
    val flatness = max(pointLineDistance(p1, p0, p3), pointLineDistance(p2, p0, p3))
    if (flatness <= tolerance || depth >= 16) {
        out += p3
        return
    }
    val a = p0.lerp(p1, 0.5f)
    val b = p1.lerp(p2, 0.5f)
    val c = p2.lerp(p3, 0.5f)
    val d = a.lerp(b, 0.5f)
    val e = b.lerp(c, 0.5f)
    val mid = d.lerp(e, 0.5f)
    flattenCubic(p0, a, d, mid, tolerance, depth + 1, out)
    flattenCubic(mid, e, c, p3, tolerance, depth + 1, out)
}

private fun pointLineDistance(point: Point, a: Point, b: Point): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = sqrt(dx * dx + dy * dy)
    if (len == 0f) return point.distanceTo(a)
    return abs(dy * point.x - dx * point.y + b.x * a.y - b.y * a.x) / len
}

/** SVG endpoint-to-center arc conversion, sampled into line segments. */
private fun flattenArc(from: Point, arc: PathSegment.ArcTo, out: MutableList<Point>) {
    var rx = abs(arc.radiusX)
    var ry = abs(arc.radiusY)
    if (rx == 0f || ry == 0f || from == arc.end) {
        out += arc.end
        return
    }
    val phi = Math.toRadians(arc.rotationDegrees.toDouble())
    val cosPhi = cos(phi)
    val sinPhi = sin(phi)
    val dx = (from.x - arc.end.x) / 2.0
    val dy = (from.y - arc.end.y) / 2.0
    val x1 = cosPhi * dx + sinPhi * dy
    val y1 = -sinPhi * dx + cosPhi * dy
    val lambda = x1 * x1 / (rx * rx) + y1 * y1 / (ry * ry)
    if (lambda > 1.0) {
        val scale = sqrt(lambda)
        rx = (rx * scale).toFloat()
        ry = (ry * scale).toFloat()
    }
    val rx2 = rx.toDouble() * rx
    val ry2 = ry.toDouble() * ry
    val numerator = max(0.0, rx2 * ry2 - rx2 * y1 * y1 - ry2 * x1 * x1)
    val denominator = rx2 * y1 * y1 + ry2 * x1 * x1
    var factor = if (denominator == 0.0) 0.0 else sqrt(numerator / denominator)
    if (arc.largeArc == arc.sweep) factor = -factor
    val cx1 = factor * rx * y1 / ry
    val cy1 = factor * -ry * x1 / rx
    val cx = cosPhi * cx1 - sinPhi * cy1 + (from.x + arc.end.x) / 2.0
    val cy = sinPhi * cx1 + cosPhi * cy1 + (from.y + arc.end.y) / 2.0
    fun angleOf(ux: Double, uy: Double, vx: Double, vy: Double): Double {
        val dot = ux * vx + uy * vy
        val len = sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy))
        var angle = kotlin.math.acos((dot / len).coerceIn(-1.0, 1.0))
        if (ux * vy - uy * vx < 0) angle = -angle
        return angle
    }
    val startAngle = angleOf(1.0, 0.0, (x1 - cx1) / rx, (y1 - cy1) / ry)
    var sweepAngle = angleOf((x1 - cx1) / rx, (y1 - cy1) / ry, (-x1 - cx1) / rx, (-y1 - cy1) / ry)
    if (!arc.sweep && sweepAngle > 0) sweepAngle -= 2 * Math.PI
    if (arc.sweep && sweepAngle < 0) sweepAngle += 2 * Math.PI
    val steps = max(2, ceil(abs(sweepAngle) / (Math.PI / 24)).toInt())
    for (step in 1..steps) {
        val angle = startAngle + sweepAngle * step / steps
        val ex = rx * cos(angle)
        val ey = ry * sin(angle)
        out += Point(
            (cx + cosPhi * ex - sinPhi * ey).toFloat(),
            (cy + sinPhi * ex + cosPhi * ey).toFloat(),
        )
    }
    out[out.size - 1] = arc.end
}

/** Mutable builder; [build] snapshots an immutable [Path]. */
public class PathBuilder {
    private val segments = mutableListOf<PathSegment>()
    private var cursor: Point = Point.ZERO
    private var subpathStart: Point = Point.ZERO

    public fun moveTo(x: Float, y: Float): PathBuilder = apply {
        cursor = Point(x, y)
        subpathStart = cursor
        segments += PathSegment.MoveTo(cursor)
    }

    public fun lineTo(x: Float, y: Float): PathBuilder = apply {
        cursor = Point(x, y)
        segments += PathSegment.LineTo(cursor)
    }

    public fun quadTo(cx: Float, cy: Float, x: Float, y: Float): PathBuilder = apply {
        cursor = Point(x, y)
        segments += PathSegment.QuadTo(Point(cx, cy), cursor)
    }

    public fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float): PathBuilder = apply {
        cursor = Point(x, y)
        segments += PathSegment.CubicTo(Point(c1x, c1y), Point(c2x, c2y), cursor)
    }

    public fun arcTo(
        radiusX: Float,
        radiusY: Float,
        rotationDegrees: Float,
        largeArc: Boolean,
        sweep: Boolean,
        x: Float,
        y: Float,
    ): PathBuilder = apply {
        cursor = Point(x, y)
        segments += PathSegment.ArcTo(radiusX, radiusY, rotationDegrees, largeArc, sweep, cursor)
    }

    /** Relative line from the current point. */
    public fun lineBy(dx: Float, dy: Float): PathBuilder = lineTo(cursor.x + dx, cursor.y + dy)

    public fun close(): PathBuilder = apply {
        segments += PathSegment.Close
        cursor = subpathStart
    }

    public fun addPath(path: Path): PathBuilder = apply { segments += path.segments }

    public fun build(): Path = Path(segments.toList())
}

/** DSL entry point: `path { moveTo(..); lineTo(..); close() }`. */
public fun path(block: PathBuilder.() -> Unit): Path = PathBuilder().apply(block).build()

/**
 * Parses SVG/Android-vector path data (`M`, `L`, `H`, `V`, `C`, `S`, `Q`,
 * `T`, `A`, `Z`, absolute and relative, implicit repeats). Returns null on
 * malformed input so callers can emit a diagnostic instead of crashing.
 */
public fun parseSvgPath(data: String): Path? {
    val tokens = SvgPathTokenizer(data).tokenize() ?: return null
    return SvgPathParser(tokens).parse()
}

private sealed interface SvgToken {
    data class Command(val letter: Char) : SvgToken
    data class Number(val value: Float) : SvgToken
}

private class SvgPathTokenizer(private val data: String) {
    fun tokenize(): List<SvgToken>? {
        val tokens = mutableListOf<SvgToken>()
        var i = 0
        while (i < data.length) {
            val ch = data[i]
            when {
                ch.isWhitespace() || ch == ',' -> i++
                ch.isLetter() -> {
                    tokens += SvgToken.Command(ch)
                    i++
                }
                ch.isDigit() || ch == '-' || ch == '+' || ch == '.' -> {
                    val start = i
                    if (ch == '-' || ch == '+') i++
                    var seenDot = false
                    while (i < data.length && (data[i].isDigit() || (data[i] == '.' && !seenDot))) {
                        if (data[i] == '.') seenDot = true
                        i++
                    }
                    if (i < data.length && (data[i] == 'e' || data[i] == 'E')) {
                        i++
                        if (i < data.length && (data[i] == '-' || data[i] == '+')) i++
                        while (i < data.length && data[i].isDigit()) i++
                    }
                    val value = data.substring(start, i).toFloatOrNull() ?: return null
                    tokens += SvgToken.Number(value)
                }
                else -> return null
            }
        }
        return tokens
    }
}

private class SvgPathParser(private val tokens: List<SvgToken>) {
    private var index = 0
    private val builder = PathBuilder()
    private var cursor = Point.ZERO
    private var subpathStart = Point.ZERO
    private var lastControl: Point? = null
    private var lastCommand: Char = ' '

    fun parse(): Path? {
        var command: Char? = null
        while (index < tokens.size) {
            val token = tokens[index]
            if (token is SvgToken.Command) {
                command = token.letter
                index++
                if (command == 'Z' || command == 'z') {
                    builder.close()
                    cursor = subpathStart
                    lastControl = null
                    command = null
                    continue
                }
            }
            val active = command ?: return null
            if (!execute(active)) return null
            // Implicit repeat: extra coordinate pairs after M/m become L/l.
            if (active == 'M') command = 'L'
            if (active == 'm') command = 'l'
        }
        return builder.build()
    }

    private fun nextNumber(): Float? {
        val token = tokens.getOrNull(index) as? SvgToken.Number ?: return null
        index++
        return token.value
    }

    private fun nextPoint(relative: Boolean): Point? {
        val x = nextNumber() ?: return null
        val y = nextNumber() ?: return null
        return if (relative) Point(cursor.x + x, cursor.y + y) else Point(x, y)
    }

    private fun execute(command: Char): Boolean {
        val relative = command.isLowerCase()
        val ok = when (command.uppercaseChar()) {
            'M' -> {
                val point = nextPoint(relative) ?: return false
                builder.moveTo(point.x, point.y)
                cursor = point
                subpathStart = point
                true
            }
            'L' -> {
                val point = nextPoint(relative) ?: return false
                builder.lineTo(point.x, point.y)
                cursor = point
                true
            }
            'H' -> {
                val x = nextNumber() ?: return false
                cursor = Point(if (relative) cursor.x + x else x, cursor.y)
                builder.lineTo(cursor.x, cursor.y)
                true
            }
            'V' -> {
                val y = nextNumber() ?: return false
                cursor = Point(cursor.x, if (relative) cursor.y + y else y)
                builder.lineTo(cursor.x, cursor.y)
                true
            }
            'C' -> cubic(relative, smooth = false)
            'S' -> cubic(relative, smooth = true)
            'Q' -> quad(relative, smooth = false)
            'T' -> quad(relative, smooth = true)
            'A' -> arc(relative)
            else -> false
        }
        if (ok) lastCommand = command
        return ok
    }

    private fun cubic(relative: Boolean, smooth: Boolean): Boolean {
        val control1 = if (smooth) {
            val reflected = reflect(lastControl)
            if (lastCommand.uppercaseChar() !in "CS") cursor else reflected
        } else {
            nextPoint(relative) ?: return false
        }
        val control2 = nextPoint(relative) ?: return false
        val end = nextPoint(relative) ?: return false
        builder.cubicTo(control1.x, control1.y, control2.x, control2.y, end.x, end.y)
        lastControl = control2
        cursor = end
        return true
    }

    private fun quad(relative: Boolean, smooth: Boolean): Boolean {
        val control = if (smooth) {
            if (lastCommand.uppercaseChar() !in "QT") cursor else reflect(lastControl)
        } else {
            nextPoint(relative) ?: return false
        }
        val end = nextPoint(relative) ?: return false
        builder.quadTo(control.x, control.y, end.x, end.y)
        lastControl = control
        cursor = end
        return true
    }

    private fun arc(relative: Boolean): Boolean {
        val rx = nextNumber() ?: return false
        val ry = nextNumber() ?: return false
        val rotation = nextNumber() ?: return false
        val largeArc = (nextNumber() ?: return false) != 0f
        val sweep = (nextNumber() ?: return false) != 0f
        val end = nextPoint(relative) ?: return false
        builder.arcTo(rx, ry, rotation, largeArc, sweep, end.x, end.y)
        lastControl = null
        cursor = end
        return true
    }

    private fun reflect(control: Point?): Point =
        if (control == null) cursor else Point(2 * cursor.x - control.x, 2 * cursor.y - control.y)
}

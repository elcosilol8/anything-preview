package dev.rota.preview.engine.resources

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * SVG/Android vector `pathData` parsing into absolute commands, plus the
 * geometry a renderer or trim-path animation needs: bounds, arc-to-cubic
 * conversion and polyline flattening with a declared tolerance.
 *
 * All commands are normalized to absolute coordinates; relative commands,
 * implicit lineto after moveto, smooth curve reflection (S/T) and repeated
 * parameter groups are resolved during parsing, as Android's PathParser
 * does. Arcs stay as [PathCommand.Arc] so no precision is lost; callers
 * that need cubics use [PathGeometry.arcToCubics].
 */
public sealed interface PathCommand {
    public data class MoveTo(public val x: Float, public val y: Float) : PathCommand
    public data class LineTo(public val x: Float, public val y: Float) : PathCommand
    public data class QuadTo(
        public val controlX: Float,
        public val controlY: Float,
        public val x: Float,
        public val y: Float,
    ) : PathCommand

    public data class CubicTo(
        public val control1X: Float,
        public val control1Y: Float,
        public val control2X: Float,
        public val control2Y: Float,
        public val x: Float,
        public val y: Float,
    ) : PathCommand

    public data class Arc(
        public val radiusX: Float,
        public val radiusY: Float,
        public val rotationDegrees: Float,
        public val largeArc: Boolean,
        public val sweep: Boolean,
        public val x: Float,
        public val y: Float,
    ) : PathCommand

    public data object Close : PathCommand
}

public data class PathBounds(
    public val left: Float,
    public val top: Float,
    public val right: Float,
    public val bottom: Float,
) {
    public val width: Float get() = right - left
    public val height: Float get() = bottom - top
}

public data class PathPoint(public val x: Float, public val y: Float)

public object PathDataParser {
    /** Parses [pathData]; malformed input yields the commands read so far. */
    public fun parse(pathData: String): List<PathCommand> {
        val cursor = Cursor(pathData)
        val commands = mutableListOf<PathCommand>()
        var current = PathPoint(0f, 0f)
        var subpathStart = PathPoint(0f, 0f)
        var lastCubicControl: PathPoint? = null
        var lastQuadControl: PathPoint? = null
        var command: Char? = null
        while (true) {
            cursor.skipSeparators()
            if (cursor.eof) break
            val letter = cursor.peekLetter()
            if (letter != null) {
                command = letter
                cursor.advance()
                if (letter == 'Z' || letter == 'z') {
                    commands += PathCommand.Close
                    current = subpathStart
                    lastCubicControl = null
                    lastQuadControl = null
                    command = null
                    continue
                }
            }
            val active = command ?: break
            val relative = active.isLowerCase()
            val state = ParseState(current, subpathStart, lastCubicControl, lastQuadControl)
            val parsed = parseGroup(cursor, active.uppercaseChar(), relative, state) ?: break
            commands += parsed.commands
            current = parsed.current
            subpathStart = parsed.subpathStart
            lastCubicControl = parsed.lastCubicControl
            lastQuadControl = parsed.lastQuadControl
            // Implicit lineto: coordinate pairs after M/m are L/l.
            if (active == 'M') command = 'L'
            if (active == 'm') command = 'l'
        }
        return commands
    }

    private data class ParseState(
        val current: PathPoint,
        val subpathStart: PathPoint,
        val lastCubicControl: PathPoint?,
        val lastQuadControl: PathPoint?,
    )

    private data class GroupResult(
        val commands: List<PathCommand>,
        val current: PathPoint,
        val subpathStart: PathPoint,
        val lastCubicControl: PathPoint?,
        val lastQuadControl: PathPoint?,
    )

    private fun parseGroup(
        cursor: Cursor,
        letter: Char,
        relative: Boolean,
        state: ParseState,
    ): GroupResult? {
        val origin = if (relative) state.current else PathPoint(0f, 0f)
        fun point(): PathPoint? {
            val x = cursor.nextNumber() ?: return null
            val y = cursor.nextNumber() ?: return null
            return PathPoint(origin.x + x, origin.y + y)
        }
        return when (letter) {
            'M' -> {
                val p = point() ?: return null
                GroupResult(listOf(PathCommand.MoveTo(p.x, p.y)), p, p, null, null)
            }
            'L' -> {
                val p = point() ?: return null
                GroupResult(listOf(PathCommand.LineTo(p.x, p.y)), p, state.subpathStart, null, null)
            }
            'H' -> {
                val x = cursor.nextNumber() ?: return null
                val p = PathPoint(origin.x + x, state.current.y)
                GroupResult(listOf(PathCommand.LineTo(p.x, p.y)), p, state.subpathStart, null, null)
            }
            'V' -> {
                val y = cursor.nextNumber() ?: return null
                val p = PathPoint(state.current.x, origin.y + y)
                GroupResult(listOf(PathCommand.LineTo(p.x, p.y)), p, state.subpathStart, null, null)
            }
            'Q' -> {
                val control = point() ?: return null
                val p = point() ?: return null
                val command = PathCommand.QuadTo(control.x, control.y, p.x, p.y)
                GroupResult(listOf(command), p, state.subpathStart, null, control)
            }
            'T' -> {
                val p = point() ?: return null
                val control = reflect(state.lastQuadControl, state.current)
                val command = PathCommand.QuadTo(control.x, control.y, p.x, p.y)
                GroupResult(listOf(command), p, state.subpathStart, null, control)
            }
            'C' -> {
                val c1 = point() ?: return null
                val c2 = point() ?: return null
                val p = point() ?: return null
                val command = PathCommand.CubicTo(c1.x, c1.y, c2.x, c2.y, p.x, p.y)
                GroupResult(listOf(command), p, state.subpathStart, c2, null)
            }
            'S' -> {
                val c1 = reflect(state.lastCubicControl, state.current)
                val c2 = point() ?: return null
                val p = point() ?: return null
                val command = PathCommand.CubicTo(c1.x, c1.y, c2.x, c2.y, p.x, p.y)
                GroupResult(listOf(command), p, state.subpathStart, c2, null)
            }
            'A' -> parseArc(cursor, origin, state)
            else -> null
        }
    }

    private fun parseArc(cursor: Cursor, origin: PathPoint, state: ParseState): GroupResult? {
        val radiusX = cursor.nextNumber() ?: return null
        val radiusY = cursor.nextNumber() ?: return null
        val rotation = cursor.nextNumber() ?: return null
        val largeArc = cursor.nextFlag() ?: return null
        val sweep = cursor.nextFlag() ?: return null
        val x = cursor.nextNumber() ?: return null
        val y = cursor.nextNumber() ?: return null
        val end = PathPoint(origin.x + x, origin.y + y)
        val command = PathCommand.Arc(radiusX, radiusY, rotation, largeArc, sweep, end.x, end.y)
        return GroupResult(listOf(command), end, state.subpathStart, null, null)
    }

    private fun reflect(control: PathPoint?, current: PathPoint): PathPoint =
        if (control == null) {
            current
        } else {
            PathPoint(2f * current.x - control.x, 2f * current.y - control.y)
        }

    private class Cursor(private val source: String) {
        private var pos: Int = 0
        val eof: Boolean get() = pos >= source.length

        fun advance() {
            pos++
        }

        fun skipSeparators() {
            while (pos < source.length && (source[pos].isWhitespace() || source[pos] == ',')) pos++
        }

        fun peekLetter(): Char? {
            if (eof) return null
            val c = source[pos]
            return if (c in "MLHVQTCSAZmlhvqtsaz") c else null
        }

        fun nextNumber(): Float? {
            skipSeparators()
            if (eof) return null
            val start = pos
            if (source[pos] == '+' || source[pos] == '-') pos++
            var sawDigit = false
            var sawDot = false
            while (pos < source.length) {
                val c = source[pos]
                when {
                    c.isDigit() -> {
                        sawDigit = true
                        pos++
                    }
                    c == '.' && !sawDot -> {
                        sawDot = true
                        pos++
                    }
                    else -> break
                }
            }
            if (!sawDigit) {
                pos = start
                return null
            }
            if (pos < source.length && (source[pos] == 'e' || source[pos] == 'E')) {
                var look = pos + 1
                if (look < source.length && (source[look] == '+' || source[look] == '-')) look++
                if (look < source.length && source[look].isDigit()) {
                    pos = look
                    while (pos < source.length && source[pos].isDigit()) pos++
                }
            }
            return source.substring(start, pos).toFloatOrNull()
        }

        /** Arc flags are single digits and may be packed without separators. */
        fun nextFlag(): Boolean? {
            skipSeparators()
            if (eof) return null
            return when (source[pos]) {
                '0' -> {
                    pos++
                    false
                }
                '1' -> {
                    pos++
                    true
                }
                else -> null
            }
        }
    }
}

public object PathGeometry {
    /** Tight-ish bounds: curve extrema are solved, arcs are flattened. */
    public fun bounds(commands: List<PathCommand>): PathBounds? {
        val points = mutableListOf<PathPoint>()
        var current = PathPoint(0f, 0f)
        var start = PathPoint(0f, 0f)
        for (command in commands) {
            current = collect(command, current, start, points)
            if (command is PathCommand.MoveTo) start = current
            if (command is PathCommand.Close) current = start
        }
        if (points.isEmpty()) return null
        return PathBounds(
            left = points.minOf { it.x },
            top = points.minOf { it.y },
            right = points.maxOf { it.x },
            bottom = points.maxOf { it.y },
        )
    }

    private fun collect(
        command: PathCommand,
        current: PathPoint,
        start: PathPoint,
        points: MutableList<PathPoint>,
    ): PathPoint = when (command) {
        is PathCommand.MoveTo -> PathPoint(command.x, command.y).also { points += it }
        is PathCommand.LineTo -> PathPoint(command.x, command.y).also { points += it }
        is PathCommand.QuadTo -> {
            points += quadExtrema(current, command)
            PathPoint(command.x, command.y).also { points += it }
        }
        is PathCommand.CubicTo -> {
            points += cubicExtrema(current, command)
            PathPoint(command.x, command.y).also { points += it }
        }
        is PathCommand.Arc -> {
            val cubics = arcToCubics(current, command)
            var from = current
            for (cubic in cubics) {
                points += cubicExtrema(from, cubic)
                from = PathPoint(cubic.x, cubic.y)
                points += from
            }
            PathPoint(command.x, command.y)
        }
        PathCommand.Close -> start
    }

    private fun quadExtrema(from: PathPoint, quad: PathCommand.QuadTo): List<PathPoint> {
        val result = mutableListOf<PathPoint>()
        for (axis in 0..1) {
            val p0 = if (axis == 0) from.x else from.y
            val p1 = if (axis == 0) quad.controlX else quad.controlY
            val p2 = if (axis == 0) quad.x else quad.y
            val denominator = p0 - 2f * p1 + p2
            if (abs(denominator) < 1e-6f) continue
            val t = (p0 - p1) / denominator
            if (t in 0f..1f) result += quadAt(from, quad, t)
        }
        return result
    }

    private fun quadAt(from: PathPoint, quad: PathCommand.QuadTo, t: Float): PathPoint {
        val u = 1f - t
        return PathPoint(
            u * u * from.x + 2f * u * t * quad.controlX + t * t * quad.x,
            u * u * from.y + 2f * u * t * quad.controlY + t * t * quad.y,
        )
    }

    private fun cubicExtrema(from: PathPoint, cubic: PathCommand.CubicTo): List<PathPoint> {
        val result = mutableListOf<PathPoint>()
        for (axis in 0..1) {
            val p0 = if (axis == 0) from.x else from.y
            val p1 = if (axis == 0) cubic.control1X else cubic.control1Y
            val p2 = if (axis == 0) cubic.control2X else cubic.control2Y
            val p3 = if (axis == 0) cubic.x else cubic.y
            val a = -p0 + 3f * p1 - 3f * p2 + p3
            val b = 2f * (p0 - 2f * p1 + p2)
            val c = -p0 + p1
            for (t in solveQuadratic(a, b, c)) {
                if (t in 0f..1f) result += cubicAt(from, cubic, t)
            }
        }
        return result
    }

    private fun solveQuadratic(a: Float, b: Float, c: Float): List<Float> {
        if (abs(a) < 1e-6f) {
            return if (abs(b) < 1e-6f) emptyList() else listOf(-c / b)
        }
        val discriminant = b * b - 4f * a * c
        if (discriminant < 0f) return emptyList()
        val root = sqrt(discriminant)
        return listOf((-b + root) / (2f * a), (-b - root) / (2f * a))
    }

    public fun cubicAt(from: PathPoint, cubic: PathCommand.CubicTo, t: Float): PathPoint {
        val u = 1f - t
        val w0 = u * u * u
        val w1 = 3f * u * u * t
        val w2 = 3f * u * t * t
        val w3 = t * t * t
        return PathPoint(
            w0 * from.x + w1 * cubic.control1X + w2 * cubic.control2X + w3 * cubic.x,
            w0 * from.y + w1 * cubic.control1Y + w2 * cubic.control2Y + w3 * cubic.y,
        )
    }

    /**
     * Endpoint-to-center arc conversion (SVG 1.1 F.6.5), split into cubic
     * segments of at most 90 degrees each.
     */
    public fun arcToCubics(from: PathPoint, arc: PathCommand.Arc): List<PathCommand.CubicTo> {
        var rx = abs(arc.radiusX)
        var ry = abs(arc.radiusY)
        if (rx < 1e-6f || ry < 1e-6f || (from.x == arc.x && from.y == arc.y)) {
            return listOf(PathCommand.CubicTo(from.x, from.y, arc.x, arc.y, arc.x, arc.y))
        }
        val phi = Math.toRadians(arc.rotationDegrees.toDouble())
        val cosPhi = cos(phi)
        val sinPhi = sin(phi)
        val dx = (from.x - arc.x) / 2.0
        val dy = (from.y - arc.y) / 2.0
        val x1p = cosPhi * dx + sinPhi * dy
        val y1p = -sinPhi * dx + cosPhi * dy
        val lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
        if (lambda > 1.0) {
            val scale = sqrt(lambda).toFloat()
            rx *= scale
            ry *= scale
        }
        val center = arcCenter(rx, ry, x1p, y1p, arc)
        val cx = cosPhi * center.first - sinPhi * center.second + (from.x + arc.x) / 2.0
        val cy = sinPhi * center.first + cosPhi * center.second + (from.y + arc.y) / 2.0
        val startAngle = angleBetween(1.0, 0.0, (x1p - center.first) / rx, (y1p - center.second) / ry)
        var sweepAngle = angleBetween(
            (x1p - center.first) / rx,
            (y1p - center.second) / ry,
            (-x1p - center.first) / rx,
            (-y1p - center.second) / ry,
        )
        if (!arc.sweep && sweepAngle > 0) sweepAngle -= 2 * Math.PI
        if (arc.sweep && sweepAngle < 0) sweepAngle += 2 * Math.PI
        return arcSegments(cx, cy, rx.toDouble(), ry.toDouble(), phi, startAngle, sweepAngle)
    }

    private fun arcCenter(
        rx: Float,
        ry: Float,
        x1p: Double,
        y1p: Double,
        arc: PathCommand.Arc,
    ): Pair<Double, Double> {
        val rx2 = rx.toDouble() * rx
        val ry2 = ry.toDouble() * ry
        val numerator = rx2 * ry2 - rx2 * y1p * y1p - ry2 * x1p * x1p
        val denominator = rx2 * y1p * y1p + ry2 * x1p * x1p
        var factor = if (denominator == 0.0) 0.0 else sqrt(maxOf(0.0, numerator / denominator))
        if (arc.largeArc == arc.sweep) factor = -factor
        return (factor * rx * y1p / ry) to (-factor * ry * x1p / rx)
    }

    private fun angleBetween(ux: Double, uy: Double, vx: Double, vy: Double): Double {
        val dot = ux * vx + uy * vy
        val length = sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy))
        var angle = kotlin.math.acos((dot / length).coerceIn(-1.0, 1.0))
        if (ux * vy - uy * vx < 0) angle = -angle
        return angle
    }

    private fun arcSegments(
        cx: Double,
        cy: Double,
        rx: Double,
        ry: Double,
        phi: Double,
        startAngle: Double,
        sweepAngle: Double,
    ): List<PathCommand.CubicTo> {
        val segments = maxOf(1, kotlin.math.ceil(abs(sweepAngle) / (Math.PI / 2)).toInt())
        val delta = sweepAngle / segments
        val kappa = 4.0 / 3.0 * kotlin.math.tan(delta / 4.0)
        val result = mutableListOf<PathCommand.CubicTo>()
        var angle = startAngle
        repeat(segments) {
            val next = angle + delta
            val p0 = ellipsePoint(cx, cy, rx, ry, phi, angle)
            val p3 = ellipsePoint(cx, cy, rx, ry, phi, next)
            val d0 = ellipseDerivative(rx, ry, phi, angle)
            val d3 = ellipseDerivative(rx, ry, phi, next)
            result += PathCommand.CubicTo(
                (p0.x + kappa * d0.x).toFloat(),
                (p0.y + kappa * d0.y).toFloat(),
                (p3.x - kappa * d3.x).toFloat(),
                (p3.y - kappa * d3.y).toFloat(),
                p3.x.toFloat(),
                p3.y.toFloat(),
            )
            angle = next
        }
        return result
    }

    private fun ellipsePoint(
        cx: Double,
        cy: Double,
        rx: Double,
        ry: Double,
        phi: Double,
        angle: Double,
    ): PathPoint {
        val x = rx * cos(angle)
        val y = ry * sin(angle)
        return PathPoint(
            (cx + x * cos(phi) - y * sin(phi)).toFloat(),
            (cy + x * sin(phi) + y * cos(phi)).toFloat(),
        )
    }

    private fun ellipseDerivative(rx: Double, ry: Double, phi: Double, angle: Double): PathPoint {
        val x = -rx * sin(angle)
        val y = ry * cos(angle)
        return PathPoint(
            (x * cos(phi) - y * sin(phi)).toFloat(),
            (x * sin(phi) + y * cos(phi)).toFloat(),
        )
    }

    /** Flattens to polylines (one per subpath) within [tolerance]. */
    public fun flatten(commands: List<PathCommand>, tolerance: Float = 0.25f): List<List<PathPoint>> {
        val subpaths = mutableListOf<MutableList<PathPoint>>()
        var current = PathPoint(0f, 0f)
        var start = PathPoint(0f, 0f)
        var line: MutableList<PathPoint>? = null
        fun ensureLine(): MutableList<PathPoint> {
            val existing = line
            if (existing != null) return existing
            val created = mutableListOf(current)
            subpaths += created
            line = created
            return created
        }
        for (command in commands) {
            when (command) {
                is PathCommand.MoveTo -> {
                    current = PathPoint(command.x, command.y)
                    start = current
                    line = mutableListOf(current)
                    subpaths += line!!
                }
                is PathCommand.LineTo -> {
                    current = PathPoint(command.x, command.y)
                    ensureLine() += current
                }
                is PathCommand.QuadTo -> {
                    val cubic = PathCommand.CubicTo(
                        current.x + 2f / 3f * (command.controlX - current.x),
                        current.y + 2f / 3f * (command.controlY - current.y),
                        command.x + 2f / 3f * (command.controlX - command.x),
                        command.y + 2f / 3f * (command.controlY - command.y),
                        command.x,
                        command.y,
                    )
                    flattenCubic(current, cubic, tolerance, ensureLine())
                    current = PathPoint(command.x, command.y)
                }
                is PathCommand.CubicTo -> {
                    flattenCubic(current, command, tolerance, ensureLine())
                    current = PathPoint(command.x, command.y)
                }
                is PathCommand.Arc -> {
                    var from = current
                    for (cubic in arcToCubics(current, command)) {
                        flattenCubic(from, cubic, tolerance, ensureLine())
                        from = PathPoint(cubic.x, cubic.y)
                    }
                    current = PathPoint(command.x, command.y)
                }
                PathCommand.Close -> {
                    ensureLine() += start
                    current = start
                }
            }
        }
        return subpaths
    }

    private fun flattenCubic(
        from: PathPoint,
        cubic: PathCommand.CubicTo,
        tolerance: Float,
        out: MutableList<PathPoint>,
        depth: Int = 0,
    ) {
        val flatness = maxOf(
            distanceToLine(PathPoint(cubic.control1X, cubic.control1Y), from, PathPoint(cubic.x, cubic.y)),
            distanceToLine(PathPoint(cubic.control2X, cubic.control2Y), from, PathPoint(cubic.x, cubic.y)),
        )
        if (flatness <= tolerance || depth >= 16) {
            out += PathPoint(cubic.x, cubic.y)
            return
        }
        val (left, right) = splitCubic(from, cubic)
        flattenCubic(from, left, tolerance, out, depth + 1)
        flattenCubic(PathPoint(left.x, left.y), right, tolerance, out, depth + 1)
    }

    private fun splitCubic(
        from: PathPoint,
        cubic: PathCommand.CubicTo,
    ): Pair<PathCommand.CubicTo, PathCommand.CubicTo> {
        fun mid(a: Float, b: Float): Float = (a + b) / 2f
        val c1 = PathPoint(cubic.control1X, cubic.control1Y)
        val c2 = PathPoint(cubic.control2X, cubic.control2Y)
        val end = PathPoint(cubic.x, cubic.y)
        val p01 = PathPoint(mid(from.x, c1.x), mid(from.y, c1.y))
        val p12 = PathPoint(mid(c1.x, c2.x), mid(c1.y, c2.y))
        val p23 = PathPoint(mid(c2.x, end.x), mid(c2.y, end.y))
        val p012 = PathPoint(mid(p01.x, p12.x), mid(p01.y, p12.y))
        val p123 = PathPoint(mid(p12.x, p23.x), mid(p12.y, p23.y))
        val center = PathPoint(mid(p012.x, p123.x), mid(p012.y, p123.y))
        return PathCommand.CubicTo(p01.x, p01.y, p012.x, p012.y, center.x, center.y) to
            PathCommand.CubicTo(p123.x, p123.y, p23.x, p23.y, end.x, end.y)
    }

    private fun distanceToLine(point: PathPoint, a: PathPoint, b: PathPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val length = sqrt(dx * dx + dy * dy)
        if (length < 1e-6f) return sqrt((point.x - a.x) * (point.x - a.x) + (point.y - a.y) * (point.y - a.y))
        return abs(dy * point.x - dx * point.y + b.x * a.y - b.y * a.x) / length
    }

    /** Total polyline length after flattening; used by trim-path math. */
    public fun length(commands: List<PathCommand>, tolerance: Float = 0.1f): Float {
        var total = 0f
        for (line in flatten(commands, tolerance)) {
            for (i in 1 until line.size) {
                val dx = line[i].x - line[i - 1].x
                val dy = line[i].y - line[i - 1].y
                total += sqrt(dx * dx + dy * dy)
            }
        }
        return total
    }
}

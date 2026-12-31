package dev.rotalexdev.anything.preview.engine.modifier

import dev.rotalexdev.anything.preview.engine.runtime.Offset
import dev.rotalexdev.anything.preview.engine.runtime.Rect
import dev.rotalexdev.anything.preview.engine.runtime.Size
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * `graphicsLayer`: 2D/3D transforms as a 4x4 matrix with perspective
 * from camera distance, transform origin, alpha, shadow elevation and
 * clip. The matrix is real math, so hit-testing and bounds under
 * rotation are computed, not approximated by name.
 */

public data class GraphicsLayerTransform(
    public val scaleX: Float = 1f,
    public val scaleY: Float = 1f,
    public val alpha: Float = 1f,
    public val translationX: Float = 0f,
    public val translationY: Float = 0f,
    public val shadowElevation: Float = 0f,
    public val rotationX: Float = 0f,
    public val rotationY: Float = 0f,
    public val rotationZ: Float = 0f,
    public val cameraDistance: Float = DEFAULT_CAMERA_DISTANCE,
    public val transformOrigin: TransformOrigin = TransformOrigin.Center,
    public val clip: Boolean = false,
    public val shape: Shape = RectangleShape,
) {
    public val isIdentity: Boolean
        get() = scaleX == 1f &&
            scaleY == 1f &&
            alpha == 1f &&
            translationX == 0f &&
            translationY == 0f &&
            rotationX == 0f &&
            rotationY == 0f &&
            rotationZ == 0f &&
            !clip

    /** Column-major 4x4 matrix for a layer of [size]. */
    public fun matrix(size: Size): FloatArray {
        val originX = transformOrigin.pivotFractionX * size.width
        val originY = transformOrigin.pivotFractionY * size.height
        var matrix = identityMatrix()
        matrix = multiply(matrix, translationMatrix(originX + translationX, originY + translationY, 0f))
        if (rotationX != 0f || rotationY != 0f) {
            matrix = multiply(matrix, perspectiveMatrix(cameraDistance))
        }
        if (rotationX != 0f) matrix = multiply(matrix, rotationXMatrix(rotationX))
        if (rotationY != 0f) matrix = multiply(matrix, rotationYMatrix(rotationY))
        if (rotationZ != 0f) matrix = multiply(matrix, rotationZMatrix(rotationZ))
        matrix = multiply(matrix, scaleMatrix(scaleX, scaleY, 1f))
        matrix = multiply(matrix, translationMatrix(-originX, -originY, 0f))
        return matrix
    }

    public fun transformPoint(point: Offset, size: Size): Offset {
        val m = matrix(size)
        val x = m[0] * point.x + m[4] * point.y + m[12]
        val y = m[1] * point.x + m[5] * point.y + m[13]
        val w = m[3] * point.x + m[7] * point.y + m[15]
        return if (w != 0f && w != 1f) Offset(x / w, y / w) else Offset(x, y)
    }

    public fun transformRect(rect: Rect, size: Size): Rect {
        val corners = listOf(
            transformPoint(rect.topLeft, size),
            transformPoint(Offset(rect.right, rect.top), size),
            transformPoint(Offset(rect.left, rect.bottom), size),
            transformPoint(Offset(rect.right, rect.bottom), size),
        )
        return Rect(
            corners.minOf { it.x },
            corners.minOf { it.y },
            corners.maxOf { it.x },
            corners.maxOf { it.y },
        )
    }

    public companion object {
        public const val DEFAULT_CAMERA_DISTANCE: Float = 8f
    }
}

public data class TransformOrigin(public val pivotFractionX: Float, public val pivotFractionY: Float) {
    public companion object {
        public val Center: TransformOrigin = TransformOrigin(0.5f, 0.5f)
        public val TopLeft: TransformOrigin = TransformOrigin(0f, 0f)
    }
}

public class GraphicsLayerScope internal constructor() {
    public var scaleX: Float = 1f
    public var scaleY: Float = 1f
    public var alpha: Float = 1f
    public var translationX: Float = 0f
    public var translationY: Float = 0f
    public var shadowElevation: Float = 0f
    public var rotationX: Float = 0f
    public var rotationY: Float = 0f
    public var rotationZ: Float = 0f
    public var cameraDistance: Float = GraphicsLayerTransform.DEFAULT_CAMERA_DISTANCE
    public var transformOrigin: TransformOrigin = TransformOrigin.Center
    public var clip: Boolean = false
    public var shape: Shape = RectangleShape

    internal fun toTransform(): GraphicsLayerTransform = GraphicsLayerTransform(
        scaleX, scaleY, alpha, translationX, translationY, shadowElevation,
        rotationX, rotationY, rotationZ, cameraDistance, transformOrigin, clip, shape,
    )
}

public fun Modifier.graphicsLayer(block: GraphicsLayerScope.() -> Unit): Modifier {
    val scope = GraphicsLayerScope()
    scope.block()
    return this then GraphicsLayerModifier { scope.toTransform() }
}

public fun Modifier.graphicsLayer(
    scaleX: Float = 1f,
    scaleY: Float = 1f,
    alpha: Float = 1f,
    translationX: Float = 0f,
    translationY: Float = 0f,
    shadowElevation: Float = 0f,
    rotationX: Float = 0f,
    rotationY: Float = 0f,
    rotationZ: Float = 0f,
    cameraDistance: Float = GraphicsLayerTransform.DEFAULT_CAMERA_DISTANCE,
    transformOrigin: TransformOrigin = TransformOrigin.Center,
    clip: Boolean = false,
    shape: Shape = RectangleShape,
): Modifier = this then GraphicsLayerModifier {
    GraphicsLayerTransform(
        scaleX, scaleY, alpha, translationX, translationY, shadowElevation,
        rotationX, rotationY, rotationZ, cameraDistance, transformOrigin, clip, shape,
    )
}

/** Lambda form: transform read at draw time, so animation needs no relayout. */
public fun Modifier.graphicsLayerFrom(transform: () -> GraphicsLayerTransform): Modifier =
    this then GraphicsLayerModifier(transform)

internal class GraphicsLayerModifier(private val transform: () -> GraphicsLayerTransform) : DrawModifier {
    override fun ContentDrawScope.draw() {
        val layer = transform()
        if (layer.shadowElevation > 0f) {
            recordOp(
                DisplayOp.ShadowOp(
                    layer.shape,
                    Rect(Offset.Zero, size),
                    layer.shadowElevation,
                    dev.rotalexdev.anything.preview.engine.runtime.Color.Black,
                ),
            )
        }
        withLayer(layer.alpha, layer) {
            if (layer.clip) clipShape(layer.shape) { drawContent() } else drawContent()
        }
    }
}

internal fun identityMatrix(): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f,
    0f, 0f, 1f, 0f,
    0f, 0f, 0f, 1f,
)

internal fun multiply(a: FloatArray, b: FloatArray): FloatArray {
    val out = FloatArray(16)
    for (column in 0 until 4) {
        for (row in 0 until 4) {
            var sum = 0f
            for (k in 0 until 4) {
                sum += a[k * 4 + row] * b[column * 4 + k]
            }
            out[column * 4 + row] = sum
        }
    }
    return out
}

private fun translationMatrix(x: Float, y: Float, z: Float): FloatArray {
    val matrix = identityMatrix()
    matrix[12] = x
    matrix[13] = y
    matrix[14] = z
    return matrix
}

private fun scaleMatrix(x: Float, y: Float, z: Float): FloatArray {
    val matrix = identityMatrix()
    matrix[0] = x
    matrix[5] = y
    matrix[10] = z
    return matrix
}

private fun perspectiveMatrix(cameraDistance: Float): FloatArray {
    val matrix = identityMatrix()
    if (cameraDistance > 0f) matrix[11] = -1f / (cameraDistance * DENSITY_SCALE)
    return matrix
}

private const val DENSITY_SCALE: Float = 72f

private fun rotationXMatrix(degrees: Float): FloatArray {
    val radians = degrees * PI.toFloat() / 180f
    val matrix = identityMatrix()
    matrix[5] = cos(radians)
    matrix[6] = sin(radians)
    matrix[9] = -sin(radians)
    matrix[10] = cos(radians)
    return matrix
}

private fun rotationYMatrix(degrees: Float): FloatArray {
    val radians = degrees * PI.toFloat() / 180f
    val matrix = identityMatrix()
    matrix[0] = cos(radians)
    matrix[2] = -sin(radians)
    matrix[8] = sin(radians)
    matrix[10] = cos(radians)
    return matrix
}

private fun rotationZMatrix(degrees: Float): FloatArray {
    val radians = degrees * PI.toFloat() / 180f
    val matrix = identityMatrix()
    matrix[0] = cos(radians)
    matrix[1] = sin(radians)
    matrix[4] = -sin(radians)
    matrix[5] = cos(radians)
    return matrix
}

/** Field-of-view helper for hosts configuring camera distance. */
public fun cameraDistanceForFov(fovDegrees: Float, heightPx: Float): Float {
    val halfFov = fovDegrees * PI.toFloat() / 360f
    return heightPx / (2f * tan(halfFov)) / DENSITY_SCALE
}

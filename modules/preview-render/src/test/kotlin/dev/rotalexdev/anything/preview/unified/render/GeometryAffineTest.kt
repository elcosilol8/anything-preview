package dev.rotalexdev.anything.preview.unified.render

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * [Affine.inverseOrNull] / [Affine.determinant]: the inverse hit
 * testing maps viewport points back into a transformed node's local
 * space with, and the singular case (`scale(0)`) that has no inverse.
 */
class GeometryAffineTest {
    private fun assertPointNear(expected: Point, actual: Point) {
        assertTrue(abs(expected.x - actual.x) < 1e-9, "x: $expected vs $actual")
        assertTrue(abs(expected.y - actual.y) < 1e-9, "y: $expected vs $actual")
    }

    @Test
    fun `inverse undoes translate scale rotate and skew composition`() {
        val transform = Affine.translate(30.0, -12.0) * Affine.rotate(37.0) *
            Affine.scale(2.0, 0.5) * Affine.skew(10.0, -5.0)
        val inverse = transform.inverseOrNull()
        assertNotNull(inverse)
        val point = Point(123.0, 45.0)
        assertPointNear(point, inverse!!.apply(transform.apply(point)))
        // Composition with the inverse is the identity both ways.
        val product = transform * inverse
        assertPointNear(point, product.apply(point))
        assertTrue(abs(product.determinant - 1.0) < 1e-9, product.toString())
    }

    @Test
    fun `identity and translation invert exactly`() {
        assertEquals(Affine.IDENTITY, Affine.IDENTITY.inverseOrNull())
        assertEquals(Affine.translate(-8.0, 3.0), Affine.translate(8.0, -3.0).inverseOrNull())
        assertEquals(1.0, Affine.rotate(90.0).determinant, 1e-9)
        assertEquals(6.0, Affine.scale(2.0, 3.0).determinant, 1e-9)
        assertEquals(-1.0, Affine.scale(-1.0, 1.0).determinant, 1e-9)
    }

    @Test
    fun `singular transforms have no inverse`() {
        assertNull(Affine.scale(0.0).inverseOrNull())
        assertNull(Affine.scale(1.0, 0.0).inverseOrNull())
        // Singular anywhere in the composition stays singular.
        assertNull((Affine.rotate(45.0) * Affine.scale(0.0, 2.0)).inverseOrNull())
        assertNull((Affine.scale(0.0) * Affine.translate(10.0, 10.0)).inverseOrNull())
        assertEquals(0.0, Affine.scale(0.0, 5.0).determinant, 0.0)
    }

    @Test
    fun `non-finite and overflowing inverses are null, not garbage`() {
        assertNull(Affine(Double.NaN, 0.0, 0.0, 1.0, 0.0, 0.0).inverseOrNull())
        assertNull(Affine(Double.POSITIVE_INFINITY, 0.0, 0.0, 1.0, 0.0, 0.0).inverseOrNull())
        // Determinant underflows toward zero; the inverse components
        // overflow to infinity and must not leak into hit testing.
        assertNull(Affine.scale(1e-200).inverseOrNull())
    }

    @Test
    fun `mirrored transform inverts and round-trips`() {
        val mirror = Affine.translate(100.0, 0.0) * Affine.scale(-1.0, 1.0)
        val inverse = mirror.inverseOrNull()
        assertNotNull(inverse)
        val point = Point(20.0, 7.0)
        assertPointNear(point, inverse!!.apply(mirror.apply(point)))
    }
}

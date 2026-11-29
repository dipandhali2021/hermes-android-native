package com.dipandhali.hermesnative.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The shapes a leading-icon badge can take.
 *
 * Material's shape scale is all rounded rectangles, and a column of those reads
 * as a list of list items. The design puts the badge on one of three rounded
 * forms instead — a plain disc, a soft flower, a finer rosette — so the leading
 * circle is a small piece of identity rather than another rounded box.
 *
 * Declared here, not inline in the component, for the same reason [HermesMotion]
 * holds every spring: shape is a theme token, and a component that invents its
 * own cannot be restyled.
 */
object HermesCustomShapes {

    /** The outline forms a leading-icon badge can take. */
    enum class BadgeShape { Circle, Flower, Rosette }

    /** A plain disc: the neutral form, for rows that should not stand out. */
    val CircleBadge: Shape = CircleShape

    /**
     * A soft eight-petal flower: the form in the reference's second row.
     *
     * `0.86 / 0.14` puts the petals at 14% of the radius, which is deep enough to
     * read as a flower at 40dp and shallow enough that the petals do not pinch.
     */
    val FlowerBadge: Shape = petal(lobes = 8, baseRadius = 0.86f, amplitude = 0.14f)

    /**
     * A finer scalloped rosette: the reference's third row.
     *
     * Twice the petals at half the depth. Many shallow bumps read as a soft
     * crimped edge rather than a jagged one.
     */
    val RosetteBadge: Shape = petal(lobes = 16, baseRadius = 0.93f, amplitude = 0.07f)

    /**
     * A petal outline: [lobes] bumps around a circle of [baseRadius], each
     * reaching [amplitude] of the radius beyond it.
     *
     * The petals are **rounded**, not pointed, which is the whole trick. A plain
     * `cos(lobes * angle)` ripple has a cusp at every peak — the sinusoid's
     * maximum is a corner once the radius is remapped onto the circle, so the
     * flower comes out like a star. Raising the magnitude of the cosine to a power
     * below 1 flattens the region near every peak before it is scaled, which
     * leaves each petal with a broad rounded top (and rounds the valleys to
     * match). Measured by minimum radius of curvature around the outline, where
     * larger is rounder, the exponent nearly doubles the sharpest point on the
     * flower, 0.077 to 0.144 — the difference between a star and a flower.
     * `PetalShapeTest` pins it.
     *
     * Drawn as one closed path rather than composed from circles, so the petals
     * meet exactly at any size. [segmentsPerLobe] samples each petal far past the
     * point where a finer resolution is visible at badge size: at 24 the deepest
     * petal (the flower's, which spans the widest arc) advances under 0.08 of the
     * radius per sample, about 1.6px on a 40dp badge.
     */
    fun petal(
        lobes: Int,
        baseRadius: Float,
        amplitude: Float,
        segmentsPerLobe: Int = 24,
    ): Shape = object : Shape {
        override fun createOutline(
            size: Size,
            layoutDirection: LayoutDirection,
            density: Density,
        ): Outline {
            val centreX = size.width / 2f
            val centreY = size.height / 2f
            // Use the smaller axis so the shape stays inside its bounds when the
            // badge is not square; a badge that overflows its slot clips the icon.
            val radius = minOf(size.width, size.height) / 2f

            val path = Path()
            petalPoints(lobes, baseRadius, amplitude, segmentsPerLobe)
                .forEachIndexed { i, (nx, ny) ->
                    val x = centreX + nx * radius
                    val y = centreY + ny * radius
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
            path.close()
            return Outline.Generic(path)
        }
    }

    /**
     * The petal outline as unit-circle offsets, in draw order.
     *
     * Split out from [petal] because `Path` is an Android-backed stub in a JVM
     * unit test — it cannot be built off-device, so geometry asserted through the
     * path is unverifiable in CI. As plain floats the same curve *is* testable.
     *
     * Each point is `(x, y)` for a badge radius of 1, to be scaled by the caller.
     * `+y` is down, matching Canvas.
     */
    fun petalPoints(
        lobes: Int,
        baseRadius: Float,
        amplitude: Float,
        segmentsPerLobe: Int = 24,
    ): List<Pair<Float, Float>> {
        val total = lobes * segmentsPerLobe
        return (0..total).map { i ->
            val t = i.toFloat() / total
            val angle = 2.0 * PI * t
            val ripple = roundedRipple(cos(lobes * angle))
            val r = (baseRadius + amplitude * ripple).toFloat()
            (r * sin(angle)).toFloat() to -(r * cos(angle)).toFloat()
        }
    }

    /**
     * A cosine remapped so its crests and troughs are broad and rounded.
     *
     * `|s|^0.5` preserves the sign and the endpoints but lifts the middle of the
     * curve, so the ripple spends more of each period near its extremes. That is
     * what removes the cusp at a petal tip: the outline arrives at the top of the
     * petal already flat, instead of turning a corner there.
     */
    private fun roundedRipple(s: Double): Double =
        if (s < 0) -(-s).pow(0.5) else s.pow(0.5)
}

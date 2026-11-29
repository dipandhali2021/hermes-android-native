package com.dipandhali.hermesnative.ui.theme

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The circular shapes a leading icon can sit inside.
 *
 * Material's shape scale is all rounded rectangles, and a row of those reads as a
 * list of list items. The design calls for two looser forms beside the plain
 * circle — a scalloped "flower" edge — so the badge is a small piece of identity
 * rather than another rounded box. They are declared here, not inline in the
 * component, for the same reason [HermesMotion] holds every spring: shape is a
 * theme token, and a component that invents its own cannot be restyled.
 */
object HermesCustomShapes {

    /** The outline forms a leading-icon badge can take. */
    enum class BadgeShape { Circle, Scallop }

    /**
     * A flower/scalloped disc: [lobes] rounded petals around a circle of
     * [baseRadius], each petal reaching [amplitude] of the radius beyond it.
     *
     * Drawn as a single closed path rather than composed from circles, so the
     * scallops are exact at any size and the shape stays cheap to render. The
     * vertices are sampled at [segmentsPerLobe] points per lobe, which at the
     * badge's ~40dp is well past the point where a finer sampling is visible.
     */
    fun scallop(
        lobes: Int = 12,
        baseRadius: Float = 0.9f,
        amplitude: Float = 0.1f,
        segmentsPerLobe: Int = 14,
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
            val points = scallopPoints(lobes, baseRadius, amplitude, segmentsPerLobe)
            points.forEachIndexed { i, (nx, ny) ->
                val x = centreX + nx * radius
                val y = centreY + ny * radius
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            return Outline.Generic(path)
        }
    }

    /**
     * The scallop outline as unit-circle offsets, in draw order.
     *
     * Split out from [scallop] because `Path` is an Android-backed stub in a JVM
     * unit test — it cannot be built off-device, so geometry asserted through the
     * path is unverifiable in CI. As plain floats the same curve *is* testable,
     * which is the only way to catch the silent failure where the flower is
     * generated at half its intended radius and simply renders small.
     *
     * Each point is `(x, y)` in the range roughly -1..1, to be scaled by the
     * badge radius. `+y` is down, matching Canvas.
     */
    fun scallopPoints(
        lobes: Int = 12,
        baseRadius: Float = 0.9f,
        amplitude: Float = 0.1f,
        segmentsPerLobe: Int = 14,
    ): List<Pair<Float, Float>> {
        val total = lobes * segmentsPerLobe
        return (0..total).map { i ->
            val t = i.toFloat() / total
            val angle = 2.0 * PI * t
            // Petal radius: a cosine ripple added to the base circle, so the
            // outline oscillates smoothly between a valley and a peak rather than
            // snapping between two radii.
            val r = (baseRadius + amplitude * cos(lobes * angle)).toFloat()
            (r * sin(angle)).toFloat() to -(r * cos(angle)).toFloat()
        }
    }

    /** The scalloped badge, exposed as a single instance so it is built once. */
    val ScallopBadge: Shape = scallop()
}

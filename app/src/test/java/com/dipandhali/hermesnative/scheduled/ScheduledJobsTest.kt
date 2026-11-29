package com.dipandhali.hermesnative.scheduled

import androidx.compose.ui.graphics.Color
import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.ui.panels.scheduled.CronStatus
import com.dipandhali.hermesnative.ui.panels.scheduled.RowTone
import com.dipandhali.hermesnative.ui.panels.scheduled.ScheduleKind
import com.dipandhali.hermesnative.ui.panels.scheduled.SchedulePreset
import com.dipandhali.hermesnative.ui.panels.scheduled.SchedulePresets
import com.dipandhali.hermesnative.ui.panels.scheduled.ScheduleValues
import com.dipandhali.hermesnative.ui.panels.scheduled.SEGMENT_GAP
import com.dipandhali.hermesnative.ui.panels.scheduled.SegmentCorner
import com.dipandhali.hermesnative.ui.panels.scheduled.badgeShape
import com.dipandhali.hermesnative.ui.panels.scheduled.canResume
import com.dipandhali.hermesnative.ui.panels.scheduled.cardSurfaceFor
import com.dipandhali.hermesnative.ui.panels.scheduled.cronStatusOf
import com.dipandhali.hermesnative.ui.panels.scheduled.expression
import com.dipandhali.hermesnative.ui.panels.scheduled.formatCost
import com.dipandhali.hermesnative.ui.panels.scheduled.formatTokenCount
import com.dipandhali.hermesnative.ui.panels.scheduled.hasAlert
import com.dipandhali.hermesnative.ui.panels.scheduled.isLive
import com.dipandhali.hermesnative.ui.panels.scheduled.isResumable
import com.dipandhali.hermesnative.ui.panels.scheduled.label
import com.dipandhali.hermesnative.ui.panels.scheduled.pairIn
import com.dipandhali.hermesnative.ui.panels.scheduled.scheduleKindOf
import com.dipandhali.hermesnative.ui.panels.scheduled.segmentCornerFor
import com.dipandhali.hermesnative.ui.panels.scheduled.skillsEditable
import com.dipandhali.hermesnative.ui.panels.scheduled.skillsFieldVisible
import com.dipandhali.hermesnative.ui.theme.HermesCustomShapes
import com.dipandhali.hermesnative.ui.theme.hermesFallbackScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleKindTest {

    @Test
    fun `every-prefixed strings are intervals`() {
        assertEquals(ScheduleKind.INTERVAL, scheduleKindOf("every 30m"))
        assertEquals(ScheduleKind.INTERVAL, scheduleKindOf("every 2h"))
        assertEquals(ScheduleKind.INTERVAL, scheduleKindOf("Every 1d"))
    }

    @Test
    fun `at-prefixed and five-field strings are cron`() {
        assertEquals(ScheduleKind.CRON, scheduleKindOf("@daily"))
        assertEquals(ScheduleKind.CRON, scheduleKindOf("@hourly"))
        assertEquals(ScheduleKind.CRON, scheduleKindOf("0 9 * * *"))
        assertEquals(ScheduleKind.CRON, scheduleKindOf("*/5 * * * *"))
        assertEquals(ScheduleKind.CRON, scheduleKindOf("0 9 * * 1-5"))
    }

    @Test
    fun `natural-language weekday phrases are cron`() {
        // The server parses "every monday 9am" and "weekdays at 9am" as cron.
        assertEquals(ScheduleKind.CRON, scheduleKindOf("every monday 9am"))
        assertEquals(ScheduleKind.CRON, scheduleKindOf("weekdays at 9am"))
    }

    @Test
    fun `iso timestamps are once`() {
        assertEquals(ScheduleKind.ONCE, scheduleKindOf("2026-12-01T09:00:00"))
        assertEquals(ScheduleKind.ONCE, scheduleKindOf("2026-12-01"))
    }

    @Test
    fun `bare durations are recurring intervals, matching the server`() {
        // The server's parse_schedule is explicit: "30m" and "every 30m" are
        // BOTH recurring. Only "in 30m" is one-shot.
        assertEquals(ScheduleKind.INTERVAL, scheduleKindOf("30m"))
        assertEquals(ScheduleKind.INTERVAL, scheduleKindOf("2 hours"))
        assertEquals(ScheduleKind.INTERVAL, scheduleKindOf("1 day"))
    }

    @Test
    fun `in-duration is the one-shot form`() {
        assertEquals(ScheduleKind.ONCE, scheduleKindOf("in 30m"))
        assertEquals(ScheduleKind.ONCE, scheduleKindOf("in 2 hours"))
    }

    @Test
    fun `blank and junk are unknown`() {
        assertEquals(ScheduleKind.UNKNOWN, scheduleKindOf(null))
        assertEquals(ScheduleKind.UNKNOWN, scheduleKindOf(""))
        assertEquals(ScheduleKind.UNKNOWN, scheduleKindOf("whenever"))
    }

    @Test
    fun `four fields is not cron`() {
        assertEquals(ScheduleKind.UNKNOWN, scheduleKindOf("0 9 * *"))
    }
}

class ScheduleForEditTest {

    @Test
    fun `a once-at display is not submitted, run_at is`() {
        val job = CronJobDto(
            schedule = com.dipandhali.hermesnative.core.model.CronScheduleDto(
                kind = "once",
                runAt = "2026-12-01T09:00:00",
                display = "once at 2026-12-01 09:00",
            ),
            scheduleDisplay = "once at 2026-12-01 09:00",
        )
        assertEquals("2026-12-01T09:00:00", com.dipandhali.hermesnative.ui.panels.scheduled.scheduleForEdit(job))
    }

    @Test
    fun `a parseable natural-language display is preferred over expr`() {
        // Submitting expr back would make the server rebuild the display and
        // silently rewrite the user's "every monday 9am" into raw cron.
        val job = CronJobDto(
            schedule = com.dipandhali.hermesnative.core.model.CronScheduleDto(
                kind = "cron",
                expr = "0 9 * * 1",
                display = "every monday 9am",
            ),
            scheduleDisplay = "every monday 9am",
        )
        assertEquals("every monday 9am", com.dipandhali.hermesnative.ui.panels.scheduled.scheduleForEdit(job))
    }

    @Test
    fun `with no display the expr is used`() {
        val job = CronJobDto(
            schedule = com.dipandhali.hermesnative.core.model.CronScheduleDto(
                kind = "cron",
                expr = "0 9 * * 1",
            ),
        )
        assertEquals("0 9 * * 1", com.dipandhali.hermesnative.ui.panels.scheduled.scheduleForEdit(job))
    }

    @Test
    fun `a null job yields an empty schedule`() {
        assertEquals("", com.dipandhali.hermesnative.ui.panels.scheduled.scheduleForEdit(null))
    }
}

class DuplicateNameTest {

    @Test
    fun `the first copy is just (copy)`() {
        assertEquals(
            "Digest (copy)",
            com.dipandhali.hermesnative.ui.panels.scheduled.dedupeCopyName("Digest", emptyList()),
        )
    }

    @Test
    fun `a taken (copy) name rolls to the next free number`() {
        assertEquals(
            "Digest (copy 2)",
            com.dipandhali.hermesnative.ui.panels.scheduled
                .dedupeCopyName("Digest", listOf("Digest", "Digest (copy)")),
        )
        assertEquals(
            "Digest (copy 3)",
            com.dipandhali.hermesnative.ui.panels.scheduled
                .dedupeCopyName("Digest", listOf("Digest (copy)", "Digest (copy 2)")),
        )
    }
}

class CronStatusTest {

    @Test
    fun `paused beats off`() {
        val job = CronJobDto(state = "paused", enabled = false)
        assertEquals(CronStatus.PAUSED, cronStatusOf(job))
    }

    @Test
    fun `disabled beats a stale error`() {
        val job = CronJobDto(enabled = false, lastStatus = "error")
        assertEquals(CronStatus.OFF, cronStatusOf(job))
    }

    @Test
    fun `needs attention and schedule error outrank paused`() {
        val job = CronJobDto(state = "paused", enabled = false)
        assertEquals(CronStatus.NEEDS_ATTENTION, cronStatusOf(job, needsAttention = true))
        assertEquals(CronStatus.SCHEDULE_ERROR, cronStatusOf(job, scheduleError = true))
    }

    @Test
    fun `a last error marks the job errored`() {
        assertEquals(CronStatus.ERROR, cronStatusOf(CronJobDto(lastStatus = "error")))
    }

    @Test
    fun `a healthy job is active`() {
        assertEquals(CronStatus.ACTIVE, cronStatusOf(CronJobDto()))
    }

    @Test
    fun `only paused and attention states are resumable`() {
        assertTrue(CronStatus.PAUSED.isResumable())
        assertTrue(CronStatus.NEEDS_ATTENTION.isResumable())
        assertTrue(CronStatus.SCHEDULE_ERROR.isResumable())
        assertFalse(CronStatus.ACTIVE.isResumable())
        assertFalse(CronStatus.ERROR.isResumable())
        assertFalse(CronStatus.OFF.isResumable())
    }

    @Test
    fun `labels match the webui strings`() {
        assertEquals("Active", CronStatus.ACTIVE.label())
        assertEquals("Paused", CronStatus.PAUSED.label())
        assertEquals("Needs attention", CronStatus.NEEDS_ATTENTION.label())
        assertEquals("Needs attention", CronStatus.SCHEDULE_ERROR.label())
        assertEquals("Off", CronStatus.OFF.label())
        assertEquals("Error", CronStatus.ERROR.label())
    }

    @Test
    fun `canResume is true for paused, disabled and attention states`() {
        assertTrue(CronJobDto(state = "paused").canResume())
        assertTrue(CronJobDto(enabled = false).canResume())
        assertFalse(CronJobDto().canResume())
        assertFalse(CronJobDto(lastStatus = "error").canResume())
    }

    @Test
    fun `only paused and off read as not live`() {
        // The row's switch is on for anything that will actually run. Error and
        // attention states are still live — a job that is failing is still
        // scheduled — which is exactly why they needed their own badge rather
        // than being folded into the switch position.
        assertTrue(CronJobDto().isLive())
        assertTrue(CronJobDto(lastStatus = "error").isLive())
        assertTrue(CronJobDto().isLive(needsAttention = true))
        assertFalse(CronJobDto(state = "paused").isLive())
        assertFalse(CronJobDto(enabled = false).isLive())
    }

    @Test
    fun `a paused job is not an alert, and an errored one is`() {
        // Pausing is a choice, not a fault; only error and the two attention
        // states earn the danger badge beside the switch.
        assertTrue(CronJobDto(lastStatus = "error").hasAlert())
        assertTrue(CronJobDto().hasAlert(needsAttention = true))
        assertTrue(CronJobDto().hasAlert(scheduleError = true))
        assertFalse(CronJobDto().hasAlert())
        assertFalse(CronJobDto(state = "paused").hasAlert())
        assertFalse(CronJobDto(enabled = false).hasAlert())
    }

    @Test
    fun `attention states are both live and alerted`() {
        // The case the split exists for: the switch is on *and* the badge shows,
        // which a single status dot could not express.
        val job = CronJobDto()
        assertTrue(job.isLive(needsAttention = true))
        assertTrue(job.hasAlert(needsAttention = true))
    }
}

/**
 * The live switch and the alert badge are the row's two pieces of state, and both
 * are drawn entirely from theme roles. The pairs are pinned here because a switch
 * whose thumb disappears into its track — or a badge icon that vanishes into its
 * container — looks like a rendering bug and is invisible to every other test.
 */
class LiveSwitchToneTest {

    private fun luminance(color: Color): Double {
        fun channel(v: Float): Double {
            val c = v.toDouble()
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun `the switch icon is legible on its thumb in both states and schemes`() {
        listOf(false to "light", true to "dark").forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            // Live: icon is the track colour on an onPrimary thumb.
            // Paused: icon is the track colour on an onSurfaceVariant thumb.
            listOf(
                "live icon" to (scheme.primary to scheme.onPrimary),
                "paused icon" to (scheme.surfaceContainerHighest to scheme.onSurfaceVariant),
            ).forEach { (label, pair) ->
                val ratio = contrast(pair.first, pair.second)
                // 3:1 is the non-text floor; an icon is a glyph, not body copy.
                assertTrue(
                    "$mode $label was ${"%.2f".format(ratio)}:1, needs >= 3:1",
                    ratio >= 3.0,
                )
            }
        }
    }

    @Test
    fun `the live and paused tracks are different enough to tell apart`() {
        // If the two track colours converged, the switch would only differ by
        // thumb position — and the whole point of colouring it is that it reads
        // at a glance without studying the thumb.
        listOf(false to "light", true to "dark").forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            val ratio = contrast(scheme.primary, scheme.surfaceContainerHighest)
            assertTrue(
                "$mode live and paused tracks were ${"%.2f".format(ratio)}:1 apart",
                ratio > 1.3,
            )
        }
    }

    @Test
    fun `the alert badge icon is legible on its container in both schemes`() {
        listOf(false to "light", true to "dark").forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            listOf(
                "error" to (scheme.onErrorContainer to scheme.errorContainer),
                "attention" to (scheme.onTertiaryContainer to scheme.tertiaryContainer),
            ).forEach { (label, pair) ->
                val ratio = contrast(pair.first, pair.second)
                assertTrue(
                    "$mode $label badge was ${"%.2f".format(ratio)}:1, needs >= 3:1",
                    ratio >= 3.0,
                )
            }
        }
    }
}

class SchedulePresetTest {

    @Test
    fun `each preset builds the standard expression`() {
        val v = ScheduleValues(hour = 9, minute = 30, weekday = 1, monthDay = 15)
        assertEquals("30 * * * *", SchedulePreset.HOURLY.expression(v))
        assertEquals("30 9 * * *", SchedulePreset.DAILY.expression(v))
        assertEquals("30 9 * * 1-5", SchedulePreset.WEEKDAYS.expression(v))
        assertEquals("30 9 * * 1", SchedulePreset.WEEKLY.expression(v))
        assertEquals("30 9 15 * *", SchedulePreset.MONTHLY.expression(v))
        assertEquals("", SchedulePreset.CUSTOM.expression(v))
    }

    @Test
    fun `an expression round-trips back to its preset and values`() {
        val (preset, values) = SchedulePresets.detect("30 9 * * 1")
        assertEquals(SchedulePreset.WEEKLY, preset)
        assertEquals(9, values?.hour)
        assertEquals(30, values?.minute)
        assertEquals(1, values?.weekday)

        assertEquals(SchedulePreset.DAILY, SchedulePresets.detect("0 9 * * *").first)
        assertEquals(SchedulePreset.WEEKDAYS, SchedulePresets.detect("0 9 * * 1-5").first)
        assertEquals(SchedulePreset.MONTHLY, SchedulePresets.detect("0 9 15 * *").first)
        assertEquals(SchedulePreset.HOURLY, SchedulePresets.detect("0 * * * *").first)
    }

    @Test
    fun `a list of weekdays stays custom`() {
        // Rewriting 0 9 * * 1,3 into 0 9 * * 1 on save would silently drop days.
        assertEquals(SchedulePreset.CUSTOM, SchedulePresets.detect("0 9 * * 1,3").first)
    }

    @Test
    fun `at-shorthand and intervals stay custom`() {
        assertEquals(SchedulePreset.CUSTOM, SchedulePresets.detect("@daily").first)
        assertEquals(SchedulePreset.CUSTOM, SchedulePresets.detect("every 30m").first)
    }

    @Test
    fun `every 1h is the hourly preset`() {
        assertEquals(SchedulePreset.HOURLY, SchedulePresets.detect("every 1h").first)
    }

    @Test
    fun `blank detects custom with no values`() {
        val (preset, values) = SchedulePresets.detect("")
        assertEquals(SchedulePreset.CUSTOM, preset)
        assertNull(values)
    }

    @Test
    fun `sunday written as 7 normalizes to 0`() {
        val (_, values) = SchedulePresets.detect("0 9 * * 7")
        assertEquals(0, values?.weekday)
    }

    @Test
    fun `the new-job default detects as the Daily preset`() {
        // The form opens on this, so it must round-trip to a preset and not
        // dump the user into Custom.
        assertEquals(SchedulePreset.DAILY, SchedulePresets.detect("0 9 * * *").first)
    }
}

class CronUsageFormatTest {

    @Test
    fun `tokens use k and M tiers`() {
        assertEquals("950", formatTokenCount(950))
        assertEquals("1.2k", formatTokenCount(1_234))
        assertEquals("12k", formatTokenCount(12_345))
        assertEquals("1.5M", formatTokenCount(1_500_000))
        assertEquals("12M", formatTokenCount(12_000_000))
    }

    @Test
    fun `zero and null tokens are blank`() {
        assertNull(formatTokenCount(0))
        assertNull(formatTokenCount(-5))
        assertNull(formatTokenCount(null))
    }

    @Test
    fun `cost formats to four decimals under a cent`() {
        assertEquals("$0.0042", formatCost(0.0042))
        assertEquals("$0.142", formatCost(0.142))
        assertNull(formatCost(0.0))
        assertNull(formatCost(null))
    }
}

class SkillsFieldTest {

    @Test
    fun `the skills field shows for an agent job`() {
        // The bug this guards: hiding the whole field when /api/skills came back
        // empty. The field is part of the job, not a function of the listing.
        assertTrue(skillsFieldVisible(isScriptJob = false))
    }

    @Test
    fun `the skills field is hidden only for a script job`() {
        assertFalse(skillsFieldVisible(isScriptJob = true))
    }

    @Test
    fun `the skill list is editable on create and locked on edit`() {
        assertTrue(skillsEditable(isEditing = false))
        assertFalse(skillsEditable(isEditing = true))
    }
}

/**
 * The petal shapes are hand-drawn curves, so their failure modes are silent in
 * the UI: a flower generated at the wrong radius still renders, it just looks
 * small or blown out, and a ripple with too few samples still looks like a flower
 * with visible facets.
 *
 * These are asserted on [HermesCustomShapes.petalPoints] rather than on the
 * `Path` the shape builds, because `Path` is an Android-backed stub off-device —
 * a JVM test that tried to touch it would throw rather than assert. That split
 * exists for exactly this reason; it is what lets a geometry bug be caught in CI.
 */
class PetalShapeTest {

    private fun radii(points: List<Pair<Float, Float>>) =
        points.map { (x, y) -> kotlin.math.hypot(x.toDouble(), y.toDouble()) }

    private fun petalCount(points: List<Pair<Float, Float>>): Int {
        val ring = radii(points).dropLast(1)
        return ring.indices.count { i ->
            val prev = ring[(i - 1 + ring.size) % ring.size]
            val next = ring[(i + 1) % ring.size]
            ring[i] > prev && ring[i] >= next
        }
    }

    @Test
    fun `both petals fill their radius`() {
        // The bug this guards: a baseRadius + amplitude below 1.0 leaves the shape
        // inset in its box, so the badge renders smaller than a circle beside it.
        val flower = radii(HermesCustomShapes.petalPoints(lobes = 8, baseRadius = 0.86f, amplitude = 0.14f))
        val rosette = radii(HermesCustomShapes.petalPoints(lobes = 16, baseRadius = 0.93f, amplitude = 0.07f))
        assertEquals("flower must reach its full radius", 1.0, flower.max(), 0.001)
        assertEquals("rosette must reach its full radius", 1.0, rosette.max(), 0.001)
    }

    @Test
    fun `the flower has eight petals and the rosette sixteen`() {
        val flower = HermesCustomShapes.petalPoints(lobes = 8, baseRadius = 0.86f, amplitude = 0.14f)
        val rosette = HermesCustomShapes.petalPoints(lobes = 16, baseRadius = 0.93f, amplitude = 0.07f)
        assertEquals("expected an 8-petal flower", 8, petalCount(flower))
        assertEquals("expected a 16-petal rosette", 16, petalCount(rosette))
    }

    @Test
    fun `petals are rounded, not pointed`() {
        // The bug this guards: a plain cos() ripple has a cusp at every peak, so
        // the flower comes out like a star. Rounding the ripple flattens the tips,
        // which shows up as a larger minimum radius of curvature around the
        // outline. 0.09 sits between the rounded build (~0.102) and the cusped one
        // (~0.063), so this fails if the shaping is removed.
        val points = HermesCustomShapes.petalPoints(lobes = 8, baseRadius = 0.86f, amplitude = 0.14f)
        val ring = points.dropLast(1)
        val n = ring.size
        val minCurvatureRadius = (0 until n).drop(1).minOf { i ->
            val (ax, ay) = ring[(i - 10 + n) % n]
            val (bx, by) = ring[i]
            val (cx, cy) = ring[(i + 10) % n]
            val area = kotlin.math.abs((bx - ax) * (cy - ay) - (cx - ax) * (by - ay))
            val a = kotlin.math.hypot((bx - ax).toDouble(), (by - ay).toDouble())
            val b = kotlin.math.hypot((cx - bx).toDouble(), (cy - by).toDouble())
            val c = kotlin.math.hypot((cx - ax).toDouble(), (cy - ay).toDouble())
            if (area < 1e-12) Double.MAX_VALUE else (a * b * c) / (2 * area)
        }
        assertTrue(
            "petals are pointed (min radius of curvature $minCurvatureRadius); the " +
                "ripple shaping that rounds them has been lost",
            minCurvatureRadius > 0.09,
        )
    }

    @Test
    fun `the petals are sampled finely enough to look smooth`() {
        // Adjacent samples must stay close, or the curve is a polygon with visible
        // corners rather than a rounded edge.
        val points = HermesCustomShapes.petalPoints(lobes = 8, baseRadius = 0.86f, amplitude = 0.14f)
        val maxStep = points.zipWithNext().maxOf { (a, b) ->
            kotlin.math.hypot((a.first - b.first).toDouble(), (a.second - b.second).toDouble())
        }
        assertTrue("petals step too coarsely ($maxStep) and will look faceted", maxStep < 0.09)
    }

    @Test
    fun `the three badge forms are distinct`() {
        // Circle, flower and rosette must not collapse onto one another, or the
        // shape stops distinguishing a row.
        assertTrue(
            "flower and rosette resolved to the same shape",
            HermesCustomShapes.FlowerBadge != HermesCustomShapes.RosetteBadge,
        )
        assertTrue(
            "circle and flower resolved to the same shape",
            HermesCustomShapes.CircleBadge != HermesCustomShapes.FlowerBadge,
        )
    }
}

/**
 * A group of fact rows is drawn as one segmented container: the first row is
 * rounded on top, the last on the bottom, and the rows between are nearly square
 * so the group reads as a single object with seams. Getting an edge case wrong
 * (a one-row group, or the second row of two being treated as a middle) shows up
 * as a gap or a stray corner in the UI, which is easy to miss by eye and trivial
 * to assert here.
 */
class SegmentCornerTest {

    @Test
    fun `a lone row is rounded all round`() {
        // With nothing to join there is no seam to keep square, so a single-row
        // group must not come out with square corners.
        assertEquals(SegmentCorner.Single, segmentCornerFor(index = 0, count = 1))
    }

    @Test
    fun `the first and last rows are the outer edges`() {
        assertEquals(SegmentCorner.Top, segmentCornerFor(index = 0, count = 3))
        assertEquals(SegmentCorner.Bottom, segmentCornerFor(index = 2, count = 3))
    }

    @Test
    fun `a row between others is a middle`() {
        assertEquals(SegmentCorner.Middle, segmentCornerFor(index = 1, count = 3))
    }

    @Test
    fun `a two-row group is a top and a bottom, never a middle`() {
        assertEquals(SegmentCorner.Top, segmentCornerFor(index = 0, count = 2))
        assertEquals(SegmentCorner.Bottom, segmentCornerFor(index = 1, count = 2))
    }

    @Test
    fun `the group gap is a seam, not a gutter`() {
        // Flush rows fused into one slab with no visible seams (the bug the user
        // hit); a big gap splits the group back into separate cards, which is what
        // the segmentation exists to avoid. It has to stay small and non-zero.
        assertTrue("the group gap must not be zero", SEGMENT_GAP.value > 0f)
        assertTrue(
            "a ${SEGMENT_GAP.value}dp gap is large enough to break the group apart",
            SEGMENT_GAP.value <= 4f,
        )
    }

    @Test
    fun `every position in a group is covered exactly once`() {
        // Guards the ordering of the branches: if `index == 0` were checked after
        // the middle case, the last row of a long group could fall through.
        (2..5).forEach { count ->
            val corners = (0 until count).map { segmentCornerFor(it, count) }
            assertEquals("count=$count should have one top edge", 1, corners.count { it == SegmentCorner.Top })
            assertEquals("count=$count should have one bottom edge", 1, corners.count { it == SegmentCorner.Bottom })
            assertEquals("count=$count should have no Singles", 0, corners.count { it == SegmentCorner.Single })
        }
        // A group of one is the exception: it is its own top and bottom at once.
        assertEquals(SegmentCorner.Single, segmentCornerFor(index = 0, count = 1))
    }
}

/**
 * The detail sheet puts each fact's colour on a circular badge and keeps the row
 * itself neutral. Three things there can quietly break, so all three are pinned:
 * the badge's icon on its container, the row's text on the card surface, and the
 * shape rhythm that makes the colour column scanable.
 *
 * The badge pair is what a tone actually paints, and it is checked against the
 * same roles `ColorContrastTest` blesses — so a tone cannot drift onto a role
 * that has no verified partner.
 */
class DetailBadgeToneTest {

    private fun luminance(color: Color): Double {
        fun channel(v: Float): Double {
            val c = v.toDouble()
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private val schemes = listOf(false to "light", true to "dark")

    @Test
    fun `every badge icon is readable on its container in both schemes`() {
        schemes.forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            RowTone.entries.forEach { tone ->
                val (container, content) = tone.pairIn(scheme)
                val ratio = contrast(content, container)
                assertTrue(
                    "$mode $tone badge contrast was ${"%.2f".format(ratio)}:1, needs >= 4.5:1",
                    ratio >= 4.5,
                )
            }
        }
    }

    @Test
    fun `the neutral row text is readable on the row surface in both schemes`() {
        // The row is surfaceContainerLow/onSurface and surfaceContainerLow/
        // onSurfaceVariant; both are asserted here because both carry text.
        schemes.forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            listOf(
                "headline" to (scheme.onSurface to scheme.surfaceContainerLow),
                "supporting" to (scheme.onSurfaceVariant to scheme.surfaceContainerLow),
            ).forEach { (label, colors) ->
                val ratio = contrast(colors.first, colors.second)
                assertTrue(
                    "$mode $label contrast was ${"%.2f".format(ratio)}:1, needs >= 4.5:1",
                    ratio >= 4.5,
                )
            }
        }
    }

    @Test
    fun `badge shapes vary through the tone cycle`() {
        // Not every adjacent pair differs — four tones share three forms, so the
        // fourth deliberately repeats. What must hold is that the cycle uses all
        // three forms and never repeats the *same* form for long, or the colour
        // column stops reading as a rhythm.
        val shapes = RowTone.entries.map { it.badgeShape() }
        assertEquals("the tone cycle should use all three badge forms", 3, shapes.toSet().size)
        assertEquals("the first and last tone should match so the cycle closes", shapes.first(), shapes.last())
    }

    @Test
    fun `the row card is legible on the sheet behind it in both schemes`() {
        // The rows are cards on a tinted sheet; if the two surfaces drift together
        // the cards vanish and the list reads as bare text. 1.0 would mean the
        // same colour, which is the bug this pins.
        schemes.forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            val card = cardSurfaceFor(scheme, scheme.surfaceContainerHigh)
            val ratio = contrast(card, scheme.surfaceContainerHigh)
            assertTrue(
                "$mode row card vs sheet surface was ${"%.2f".format(ratio)}:1, " +
                    "the cards would be invisible",
                ratio > 1.05,
            )
        }
    }

    @Test
    fun `the row card is brighter than the sheet in both schemes`() {
        // The specific regression: picking one fixed role. surfaceContainerLowest
        // is lighter than the sheet in light mode but *darker* in dark, where it is
        // a near-black #08080F that the user reported as too dark. The card must be
        // the brighter role in both.
        schemes.forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            val sheet = scheme.surfaceContainerHigh
            val card = cardSurfaceFor(scheme, sheet)
            assertTrue(
                "$mode card must be brighter than the sheet, got card=$card sheet=$sheet",
                luminance(card) > luminance(sheet),
            )
        }
    }

    @Test
    fun `decorative tones never reuse the error role`() {
        // Error belongs to failure state; a red badge would imply a fault that is
        // not there. Guard against a future tone being added on errorContainer.
        listOf(false, true).forEach { dark ->
            val scheme = hermesFallbackScheme(dark = dark)
            RowTone.entries.forEach { tone ->
                val (container, _) = tone.pairIn(scheme)
                assertTrue(
                    "tone $tone resolved to an error container",
                    container != scheme.errorContainer,
                )
            }
        }
    }
}

/**
 * The prompt block is a body of instructions, not another fact row, so it is
 * filled with a container role. The bug it fixes was that it used a *surface*
 * role, which sits within a rounding error of the sheet and its cards: the prompt
 * read as more of the same grey. Pinned here because a future tidy-up could easily
 * "simplify" it back to a surface step without noticing the block disappears.
 */
class PromptBlockToneTest {

    private fun luminance(color: Color): Double {
        fun channel(v: Float): Double {
            val c = v.toDouble()
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun `the prompt text is readable on its own container in both schemes`() {
        listOf(false to "light", true to "dark").forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            val ratio = contrast(scheme.onSecondaryContainer, scheme.secondaryContainer)
            assertTrue(
                "$mode prompt contrast was ${"%.2f".format(ratio)}:1, needs >= 4.5:1",
                ratio >= 4.5,
            )
        }
    }

    @Test
    fun `the prompt container is distinct from the sheet and the fact cards`() {
        // Two different reasons it separates. In dark mode it does so by
        // luminance (1.62:1 vs the sheet). In light mode this palette's surfaces
        // are all flat within ~1.1 of each other, so luminance *cannot* be the
        // story there — what separates the block is its hue, and that is what is
        // asserted instead. A surface role has no hue to give.
        listOf(false to "light", true to "dark").forEach { (dark, mode) ->
            val scheme = hermesFallbackScheme(dark = dark)
            val fill = scheme.secondaryContainer
            val card = cardSurfaceFor(scheme, scheme.surfaceContainerHigh)
            val minLum = if (dark) 1.15 else 1.05
            listOf(
                "sheet" to scheme.surfaceContainerHigh,
                "card" to card,
            ).forEach { (label, neighbour) ->
                val ratio = contrast(fill, neighbour)
                assertTrue(
                    "$mode prompt vs $label was ${"%.2f".format(ratio)}:1",
                    ratio > minLum,
                )
            }
            // The hue shift, measured on the channel that carries it. The light
            // block is deliberately blue-shifted below a near-white sheet; if the
            // fill ever drifts back onto a neutral surface this collapses.
            val channelSpread = maxOf(
                Math.abs((fill.red - scheme.surfaceContainerHigh.red).toDouble()),
                Math.abs((fill.green - scheme.surfaceContainerHigh.green).toDouble()),
                Math.abs((fill.blue - scheme.surfaceContainerHigh.blue).toDouble()),
            )
            assertTrue(
                "$mode prompt has no hue separation from a neutral surface " +
                    "(max channel delta ${"%.3f".format(channelSpread)})",
                channelSpread > 0.05,
            )
        }
    }

    @Test
    fun `the prompt does not reuse the sheet's own surface roles`() {
        // The specific regression: swapping back to surfaceContainerHighest, which
        // is the role that made the block invisible in the first place.
        listOf(false, true).forEach { dark ->
            val scheme = hermesFallbackScheme(dark = dark)
            assertTrue(
                "the prompt block must not be filled with a surface role",
                scheme.secondaryContainer != scheme.surfaceContainerHighest &&
                    scheme.secondaryContainer != scheme.surfaceContainerHigh,
            )
        }
    }
}

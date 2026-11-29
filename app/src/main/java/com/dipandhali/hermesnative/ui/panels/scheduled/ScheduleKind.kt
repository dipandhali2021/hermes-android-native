package com.dipandhali.hermesnative.ui.panels.scheduled

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.ui.theme.HermesCustomShapes.BadgeShape

/**
 * Which kind of schedule a string describes.
 *
 * This matches the server's own `parse_schedule` (`cron/jobs.py`), which is the
 * authority the app actually submits to — not the WebUI's client-side heuristic,
 * which is stale on the one case that matters: the server's docstring is explicit
 * that `30m` and `every 30m` are **both recurring intervals**, and the one-shot
 * by duration form is `in 30m`. Warning a user that `30m` runs once when the
 * server will happily repeat it would train them away from a valid input.
 */
enum class ScheduleKind {
    /**
     * A recurring interval: `30m`, `every 30m`, `every 2h`. The bare-duration
     * form and the `every`-prefixed form both repeat.
     */
    INTERVAL,

    /** `@daily`, `@hourly`, or five `[A-Za-z0-9*-,/]` fields. */
    CRON,

    /** An ISO timestamp, or `in <duration>` — fires once then is removed. */
    ONCE,

    /** Empty or not yet recognizable. */
    UNKNOWN,
}

/**
 * Classifies a schedule using the server's rules (see [ScheduleKind]).
 */
fun scheduleKindOf(value: String?): ScheduleKind {
    val schedule = value?.trim().orEmpty()
    if (schedule.isEmpty()) return ScheduleKind.UNKNOWN
    val lower = schedule.lowercase()
    // "every monday 9am" is cron on the server; "every 30m"/"30m" are intervals.
    // The discriminator is whether the rest describes a weekday/time phrase.
    if (lower.startsWith("every ")) {
        return if (weekdayPhrase(schedule.substring(6).trim())) {
            ScheduleKind.CRON
        } else {
            ScheduleKind.INTERVAL
        }
    }
    // The explicit one-shot-by-duration form.
    if (lower.startsWith("in ")) return ScheduleKind.ONCE
    if (lower.startsWith("@")) return ScheduleKind.CRON
    val parts = schedule.split(Regex("\\s+"))
    if (parts.size >= 5 &&
        parts.take(5).all { p -> p.all { it.isLetterOrDigit() || it in "*-,/" } }
    ) {
        return ScheduleKind.CRON
    }
    if (schedule.contains('T') || Regex("^\\d{4}-\\d{2}-\\d{2}").containsMatchIn(schedule)) {
        return ScheduleKind.ONCE
    }
    // A bare duration (`30m`, `2 hours`) is a recurring interval, exactly as the
    // server parses it.
    if (DURATION.matches(schedule)) return ScheduleKind.INTERVAL
    // "weekdays at 9am" -> cron on the server.
    if (lower.startsWith("weekdays at ") || weekdayPhrase(schedule)) return ScheduleKind.CRON
    return ScheduleKind.UNKNOWN
}

private val DURATION = Regex(
    "^\\d+\\s*(m|min|mins|minute|minutes|h|hr|hrs|hour|hours|d|day|days)$",
    RegexOption.IGNORE_CASE,
)

private val WEEKDAY_NAMES = listOf(
    "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
)

/** True for a bare "monday at 9am"-style phrase the server reads as weekly cron. */
private fun weekdayPhrase(schedule: String): Boolean {
    val lower = schedule.lowercase()
    return WEEKDAY_NAMES.any { lower.startsWith(it) }
}

/**
 * The six states a job can be in, in the WebUI's precedence order.
 *
 * Order matters: a paused job with a stale error must read "paused", not
 * "error", or the user would go hunting for a failure that is not the reason it
 * is not running.
 */
enum class CronStatus { NEEDS_ATTENTION, SCHEDULE_ERROR, PAUSED, OFF, ERROR, ACTIVE }

/**
 * Resolves a job's status.
 *
 * `needsAttention` and `scheduleError` come from server-side diagnostics the
 * WebUI computes; a client that cannot see them simply never sets them, and the
 * remaining precedence still holds.
 */
fun cronStatusOf(
    job: CronJobDto,
    needsAttention: Boolean = false,
    scheduleError: Boolean = false,
): CronStatus = when {
    needsAttention -> CronStatus.NEEDS_ATTENTION
    scheduleError -> CronStatus.SCHEDULE_ERROR
    job.isPaused -> CronStatus.PAUSED
    !job.enabled -> CronStatus.OFF
    job.lastStatus == "error" -> CronStatus.ERROR
    else -> CronStatus.ACTIVE
}

/** Human label for a status, matching the WebUI's strings. */
fun CronStatus.label(): String = when (this) {
    CronStatus.NEEDS_ATTENTION -> "Needs attention"
    CronStatus.SCHEDULE_ERROR -> "Needs attention"
    CronStatus.PAUSED -> "Paused"
    CronStatus.OFF -> "Off"
    CronStatus.ERROR -> "Error"
    CronStatus.ACTIVE -> "Active"
}

/** True when the job can be resumed (a paused or attention-needing job). */
fun CronStatus.isResumable(): Boolean =
    this == CronStatus.PAUSED ||
        this == CronStatus.NEEDS_ATTENTION ||
        this == CronStatus.SCHEDULE_ERROR

/**
 * The one Pause/Resume rule: a paused, disabled, or attention-needing job shows
 * "Resume"; anything else shows "Pause". Pure so the row, the detail and the
 * menu cannot drift apart.
 */
fun CronJobDto.canResume(): Boolean =
    isPaused || !enabled || cronStatusOf(this).isResumable()

/**
 * Splits a job list into the running set and the paused set, mirroring the
 * WebUI's partition. Paused jobs are shown in a collapsed section at the bottom
 * so a large archive of paused jobs cannot drown the live ones.
 */
fun partitionPaused(jobs: List<CronJobDto>): Pair<List<CronJobDto>, List<CronJobDto>> {
    val (paused, active) = jobs.partition { cronStatusOf(it) == CronStatus.PAUSED }
    return active to paused
}

/**
 * The name for a duplicated task, deduplicated against [taken], mirroring the
 * WebUI's `duplicateCurrentCron`: `Name (copy)`, then `Name (copy 2)`, …
 */
fun dedupeCopyName(name: String?, taken: Collection<String>): String {
    val base = name.orEmpty()
    val existing = taken.toSet()
    var candidate = "$base (copy)"
    if (candidate in existing) {
        var n = 2
        while ("$base (copy $n)" in existing) n++
        candidate = "$base (copy $n)"
    }
    return candidate
}

/**
 * The schedule string that should populate the edit form, mirroring the WebUI's
 * `_cronScheduleForEdit`.
 *
 * Two rules, both learned from real bugs on the WebUI side:
 *
 * - A `once at …` label is *presentation only* and the parser rejects it, so a
 *   one-shot job round-trips through `run_at` instead. Submitting the label
 *   would 500.
 * - A natural-language display that the parser *does* accept (`every monday 9am`,
 *   `every 30m`) is preferred over the canonical `expr`, because the server
 *   rebuilds the display from whatever is submitted — so echoing `expr` back
 *   would silently rewrite the user's phrasing and make the rewrite stick.
 */
fun scheduleForEdit(job: CronJobDto?): String {
    if (job == null) return ""
    val schedule = job.schedule
    val display = job.scheduleDisplay
    val displayIsParseable = !display.isNullOrBlank() &&
        !Regex("^\\s*once at\\s+", RegexOption.IGNORE_CASE).containsMatchIn(display)

    if (schedule != null) {
        if (schedule.kind == "once" && !schedule.runAt.isNullOrBlank()) return schedule.runAt!!
        if (displayIsParseable) return display!!
        schedule.expressionText?.takeIf { it.isNotBlank() }?.let { return it }
        schedule.runAt?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return if (displayIsParseable) display!! else ""
}

/**
 * Formats a token count the way the WebUI's usage strip does: `1.2k`, `3M`,
 * integers below a thousand.
 */
fun formatTokenCount(value: Long?): String? {
    val n = value ?: return null
    if (n <= 0) return null
    return when {
        n >= 1_000_000 -> {
            val m = n / 1_000_000.0
            (if (m >= 10) "%.0f".format(m) else "%.1f".format(m)).removeSuffix(".0") + "M"
        }
        n >= 1_000 -> {
            val k = n / 1_000.0
            (if (k >= 10) "%.0f".format(k) else "%.1f".format(k)).removeSuffix(".0") + "k"
        }
        else -> n.toString()
    }
}

/** Formats an estimated cost the way the WebUI does (`$0.0142` under a cent). */
fun formatCost(usd: Double?): String? {
    val cost = usd ?: return null
    if (cost <= 0) return null
    return if (cost < 0.01) "$%.4f".format(cost) else "$%.3f".format(cost)
}

/**
 * Whether the create/edit form shows the Skills field.
 *
 * The WebUI renders it for every agent job and omits it only for a script
 * (`no_agent`) job, which runs a fixed script with no agent to invoke skills.
 * Critically it does **not** depend on whether `/api/skills` returned anything:
 * an empty or failed skills listing must leave the field in place with an
 * explanation, never remove it, or a form field that is genuinely part of the
 * job looks like a missing feature.
 */
fun skillsFieldVisible(isScriptJob: Boolean): Boolean = !isScriptJob

/**
 * Whether the skill list can be edited on this form.
 *
 * Only on create. The server's update handler drops null values, so a skill list
 * cannot be cleared through it; letting a user remove a skill on edit would offer
 * a save the server silently refuses. The WebUI disables the control for the same
 * reason and says "Skill list is not editable after creation."
 */
fun skillsEditable(isEditing: Boolean): Boolean = !isEditing

/**
 * A colour slot for a tinted list row in the task detail sheet.
 *
 * Material's container roles are the sanctioned way to give adjacent rows
 * distinct fills: each is generated from the same seed as the rest of the scheme
 * and each ships with an `on-` partner guaranteed to be legible on it. Using raw
 * or hand-picked colours here would break under dynamic colour, where the whole
 * palette is derived from the user's wallpaper and a fixed hex has no idea what
 * it is sitting next to.
 *
 * There is no `Error` member on purpose. Error is a state, not decoration, and a
 * red row among the facts would read as a failure that is not there.
 */
enum class RowTone { PRIMARY, SECONDARY, TERTIARY, NEUTRAL }

/**
 * The badge outline for a tone.
 *
 * Three forms are in play, matched to the reference's rows: a plain disc, a soft
 * eight-petal flower, and a finer rosette. Alternating them is what makes the
 * colour column scanable — the eye reads "disc, flower, rosette" as a rhythm down
 * the list, so the badge identifies its row at a glance the way a legend's
 * markers do. One shape for every row would restate the colour instead of
 * reinforcing it.
 *
 * Four tones share three forms, so the fourth is deliberately a repeat rather
 * than a fourth invented outline: three is what the design calls for, and adding
 * a shape to keep a one-to-one mapping would trade a real design for a tidy enum.
 *
 * Kept a pure function of the tone, beside the colour, so the two cannot get out
 * of step — a tone's badge is always the same shape in every section.
 */
fun RowTone.badgeShape(): BadgeShape = when (this) {
    RowTone.PRIMARY -> BadgeShape.Circle
    RowTone.SECONDARY -> BadgeShape.Flower
    RowTone.TERTIARY -> BadgeShape.Rosette
    RowTone.NEUTRAL -> BadgeShape.Circle
}

/**
 * The container/content pair a tone resolves to.
 *
 * A pure function of the scheme rather than a composable read, so the mapping
 * the UI uses is the same one the contrast test exercises — a tone can then
 * never drift into a role the test is not checking.
 */
fun RowTone.pairIn(scheme: ColorScheme): Pair<Color, Color> =
    when (this) {
        RowTone.PRIMARY -> scheme.primaryContainer to scheme.onPrimaryContainer
        RowTone.SECONDARY -> scheme.secondaryContainer to scheme.onSecondaryContainer
        RowTone.TERTIARY -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        RowTone.NEUTRAL -> scheme.surfaceContainerHighest to scheme.onSurface
    }

/**
 * The surface a fact card is painted on, given the sheet behind it.
 *
 * The card has to be **brighter** than the sheet in both schemes, or it does not
 * read as a card at all — which is exactly what went wrong twice. A single role
 * cannot do this, because the surface family does not run in the same direction
 * in both modes: `surfaceContainerHighest` is *lighter* than the sheet in dark
 * but *darker* in light, and the reverse holds for `surfaceContainerLowest`.
 * Hard-coding one would fix one theme and break the other.
 *
 * So the choice is made from the scheme itself: take whichever of the two
 * extreme container roles is actually brighter than the sheet. Under dynamic
 * colour the palette is generated from the user's wallpaper and a fixed hex
 * would have no idea what it was sitting next to; this reads a role instead.
 *
 * `sheetSurface` is what the sheet itself is painted with
 * (`surfaceContainerHigh`), passed in rather than re-derived so the two cannot
 * disagree.
 */
fun cardSurfaceFor(scheme: ColorScheme, sheetSurface: Color): Color {
    fun luminance(c: Color): Double {
        fun channel(v: Float): Double {
            val x = v.toDouble()
            return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }
    val candidates = listOf(scheme.surfaceContainerLowest, scheme.surfaceBright)
    return candidates.maxByOrNull { luminance(it) - luminance(sheetSurface) }
        ?: scheme.surfaceContainerLowest
}

/** The shape a row takes at [index] of a group of [count] rows. */
enum class SegmentCorner { Top, Middle, Single, Bottom }

/**
 * The gap between two rows of the same group.
 *
 * Deliberately below the sheet's other spacing steps: a full 8dp or 12dp would
 * separate the rows into individual cards again, which is what the segmentation
 * exists to avoid. At 2dp the tint still reads as one container while each row
 * keeps a visible edge — flush rows fuse into a single slab with nothing to show
 * where one fact ended, which is what this gap was added to fix.
 */
val SEGMENT_GAP = 2.dp

/**
 * Where a row sits in its group, which decides how its corners are rounded.
 *
 * The reference groups related rows into one continuous container rather than a
 * stack of separate cards: the first row is rounded on top, the last on the
 * bottom, and the rows between are nearly square so the group reads as a single
 * object with seams rather than as unrelated tiles. A lone row is rounded all
 * round, because with nothing to join there is no seam to keep square.
 */
fun segmentCornerFor(index: Int, count: Int): SegmentCorner = when {
    count <= 1 -> SegmentCorner.Single
    index == 0 -> SegmentCorner.Top
    index == count - 1 -> SegmentCorner.Bottom
    else -> SegmentCorner.Middle
}

/**
 * Whether a job is currently running, which is what the row's toggle controls.
 *
 * Takes the same diagnostic flags as [cronStatusOf] so the switch and the screen
 * can never resolve the job's state differently — the row passes the flags it has,
 * and the two answers come from one lookup.
 */
fun CronJobDto.isLive(needsAttention: Boolean = false, scheduleError: Boolean = false): Boolean =
    cronStatusOf(this, needsAttention, scheduleError) !in setOf(CronStatus.PAUSED, CronStatus.OFF)

/**
 * Whether a job's state warrants an alert badge beside its toggle.
 *
 * The toggle answers one question — running or not — and a job can be running
 * *and* broken, which the old status dot conflated by painting a single colour.
 * Splitting them means `ERROR` and the two attention states keep an explicit
 * marker instead of hiding inside a switch position that looks fine.
 */
fun CronJobDto.hasAlert(needsAttention: Boolean = false, scheduleError: Boolean = false): Boolean =
    when (cronStatusOf(this, needsAttention, scheduleError)) {
        CronStatus.ERROR, CronStatus.NEEDS_ATTENTION, CronStatus.SCHEDULE_ERROR -> true
        else -> false
    }

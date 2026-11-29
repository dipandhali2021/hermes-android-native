package com.dipandhali.hermesnative.ui.panels.scheduled

import com.dipandhali.hermesnative.core.model.CronJobDto

/**
 * Which kind of schedule a string describes, mirroring the WebUI's
 * `_cronScheduleKindForInput`.
 *
 * The classification matters before the server parses anything: `30m` and
 * `every 30m` look alike but the first runs *once* and is removed after it
 * fires, so the form must be able to warn about the one-shot case while the
 * user is still typing.
 */
enum class ScheduleKind {
    /** `every 30m`, `every 2h`, `every 1d` — repeats. */
    INTERVAL,

    /** `@daily`, `@hourly`, or five `[0-9*-,/]` fields. */
    CRON,

    /** An ISO timestamp, or a bare duration that fires once then is removed. */
    ONCE,

    /** Empty or not yet recognizable. */
    UNKNOWN,
}

/**
 * Classifies a schedule using the same rules the WebUI applies before submit.
 */
fun scheduleKindOf(value: String?): ScheduleKind {
    val schedule = value?.trim().orEmpty()
    if (schedule.isEmpty()) return ScheduleKind.UNKNOWN
    val lower = schedule.lowercase()
    if (lower.startsWith("every ")) return ScheduleKind.INTERVAL
    if (lower.startsWith("@")) return ScheduleKind.CRON
    val parts = schedule.split(Regex("\\s+"))
    if (parts.size >= 5 && parts.take(5).all { p -> p.all { it.isDigit() || it in "*-,/" } }) {
        return ScheduleKind.CRON
    }
    if (schedule.contains('T') || Regex("^\\d{4}-\\d{2}-\\d{2}").containsMatchIn(schedule)) {
        return ScheduleKind.ONCE
    }
    if (Regex("^\\d+\\s*(m|min|mins|minute|minutes|h|hr|hrs|hour|hours|d|day|days)$", RegexOption.IGNORE_CASE)
            .matches(schedule)
    ) {
        return ScheduleKind.ONCE
    }
    return ScheduleKind.UNKNOWN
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

package com.dipandhali.hermesnative.ui.panels.scheduled

/**
 * The schedule editor's model, mirroring the WebUI's `CRON_SCHEDULE_PRESETS`.
 *
 * The value the server stores is always a raw schedule string (`0 9 * * 1`), but
 * a user should rarely have to write one. A preset turns "Weekly on Monday at
 * 09:00" into that string, and [SchedulePreset.detect] turns a stored string back
 * into the preset that produced it, so editing a job reopens the friendly form
 * rather than the raw expression.
 */
enum class SchedulePreset(val label: String) {
    HOURLY("Hourly"),
    DAILY("Daily"),
    WEEKDAYS("Weekdays (Mon–Fri)"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    CUSTOM("Custom");

    /** Only the controls this preset actually uses are shown. */
    val fields: Set<ScheduleField>
        get() = when (this) {
            HOURLY -> setOf(ScheduleField.MINUTE)
            DAILY, WEEKDAYS -> setOf(ScheduleField.TIME)
            WEEKLY -> setOf(ScheduleField.WEEKDAY, ScheduleField.TIME)
            MONTHLY -> setOf(ScheduleField.MONTH_DAY, ScheduleField.TIME)
            CUSTOM -> emptySet()
        }
}

/** The controls a preset can reveal. */
enum class ScheduleField { TIME, MINUTE, WEEKDAY, MONTH_DAY }

/** The user's current field values, kept separately so a preset switch preserves them. */
data class ScheduleValues(
    val hour: Int = 9,
    val minute: Int = 0,
    val weekday: Int = 1,
    val monthDay: Int = 1,
)

/**
 * Builds the cron expression a preset describes.
 *
 * The field order is the standard `minute hour day-of-month month day-of-week`,
 * matching `_cronSchedulePresetValueForSelection`.
 */
fun SchedulePreset.expression(values: ScheduleValues): String = when (this) {
    SchedulePreset.HOURLY -> "${values.minute} * * * *"
    SchedulePreset.DAILY -> "${values.minute} ${values.hour} * * *"
    SchedulePreset.WEEKDAYS -> "${values.minute} ${values.hour} * * 1-5"
    SchedulePreset.WEEKLY -> "${values.minute} ${values.hour} * * ${values.weekday}"
    SchedulePreset.MONTHLY -> "${values.minute} ${values.hour} ${values.monthDay} * *"
    SchedulePreset.CUSTOM -> ""
}

/** Clamps a field to its legal range, as the WebUI does before applying. */
fun clampField(field: ScheduleField, value: Int): Int = when (field) {
    ScheduleField.TIME -> value.coerceIn(0, 23)
    ScheduleField.MINUTE -> value.coerceIn(0, 59)
    ScheduleField.WEEKDAY -> value.coerceIn(0, 6)
    ScheduleField.MONTH_DAY -> value.coerceIn(1, 31)
}

object SchedulePresets {

    /**
     * Recovers the preset and its field values from a stored expression.
     *
     * A string that only *looks* like a preset is still reported as [SchedulePreset.CUSTOM]
     * — guessing would silently rewrite `0 9 * * 1,3` into `0 9 * * 1` on save,
     * which the WebUI's comments explicitly guard against.
     */
    fun detect(value: String?): Pair<SchedulePreset, ScheduleValues?> {
        val schedule = value?.trim().orEmpty()
        if (schedule.isEmpty()) return SchedulePreset.CUSTOM to null

        if (Regex("^every\\s+1h$", RegexOption.IGNORE_CASE).matches(schedule)) {
            return SchedulePreset.HOURLY to ScheduleValues(minute = 0)
        }
        if (schedule.startsWith("@")) return SchedulePreset.CUSTOM to null

        val parts = schedule.split(Regex("\\s+"))
        if (parts.size != 5) return SchedulePreset.CUSTOM to null
        val (minute, hour, dayOfMonth, month, dayOfWeek) = parts

        if (!inBounds(ScheduleField.MINUTE, minute)) return SchedulePreset.CUSTOM to null

        if (month == "*" && dayOfMonth == "*" && inBounds(ScheduleField.TIME, hour) && dayOfWeek == "*") {
            return SchedulePreset.DAILY to ScheduleValues(hour = hour.toInt(), minute = minute.toInt())
        }
        if (month == "*" && dayOfMonth == "*" && inBounds(ScheduleField.TIME, hour) && dayOfWeek == "1-5") {
            return SchedulePreset.WEEKDAYS to ScheduleValues(hour = hour.toInt(), minute = minute.toInt())
        }
        if (hour == "*" && dayOfMonth == "*" && month == "*" && dayOfWeek == "*") {
            return SchedulePreset.HOURLY to ScheduleValues(minute = minute.toInt())
        }
        val weekdayOk = inBounds(ScheduleField.WEEKDAY, dayOfWeek) || dayOfWeek == "7"
        if (month == "*" && dayOfMonth == "*" && inBounds(ScheduleField.TIME, hour) && weekdayOk) {
            return SchedulePreset.WEEKLY to ScheduleValues(
                hour = hour.toInt(),
                minute = minute.toInt(),
                weekday = if (dayOfWeek == "7") 0 else dayOfWeek.toInt(),
            )
        }
        if (month == "*" && dayOfWeek == "*" && inBounds(ScheduleField.TIME, hour) && inBounds(ScheduleField.MONTH_DAY, dayOfMonth)) {
            return SchedulePreset.MONTHLY to ScheduleValues(
                hour = hour.toInt(),
                minute = minute.toInt(),
                monthDay = dayOfMonth.toInt(),
            )
        }
        return SchedulePreset.CUSTOM to null
    }

    /** The preset a stored expression round-trips to. */
    fun presetIdFor(value: String?): SchedulePreset = detect(value).first

    private fun inBounds(field: ScheduleField, raw: String): Boolean {
        if (!Regex("^\\d+$").matches(raw)) return false
        val n = raw.toIntOrNull() ?: return false
        return n == clampField(field, n)
    }
}

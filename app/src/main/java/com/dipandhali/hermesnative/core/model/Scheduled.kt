package com.dipandhali.hermesnative.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Wire models for scheduled jobs (the Tasks panel).
 *
 * Every field is optional with a default. The server may be older or newer than
 * this app, and a job created by a different client may carry fields this client
 * does not know — an unknown key must never fail the decode, and an absent one
 * must never fail the UI. The job shape here mirrors `cron/jobs.py::create_job`
 * plus the `_cron_job_for_api` normalization (`profile` defaults to null;
 * `toast_notifications`/`badge_notifications` default to true).
 */

@Serializable
data class CronScheduleDto(
    /** `once` | `interval` | `cron`. */
    val kind: String? = null,
    val expr: String? = null,
    @SerialName("run_at") val runAt: String? = null,
    val display: String? = null,
    /** Legacy payloads expose `expression` instead of `expr`. */
    val expression: String? = null,
) {
    val isRecurring: Boolean get() = kind == "cron" || kind == "interval"

    /** Prefer the canonical `expr`; accept the legacy `expression`. */
    val expressionText: String? get() = expr ?: expression
}

@Serializable
data class CronRepeatDto(
    /** `null` means "forever". */
    val times: Int? = null,
    val completed: Int = 0,
)

@Serializable
data class CronJobDto(
    val id: String? = null,
    val name: String? = null,
    val prompt: String? = null,
    val skills: List<String> = emptyList(),
    val skill: String? = null,
    val model: String? = null,
    val provider: String? = null,
    val script: String? = null,
    @SerialName("no_agent") val noAgent: Boolean = false,
    val workdir: String? = null,
    val schedule: CronScheduleDto? = null,
    @SerialName("schedule_display") val scheduleDisplay: String? = null,
    val repeat: CronRepeatDto? = null,
    val enabled: Boolean = true,
    val state: String? = null,
    @SerialName("paused_at") val pausedAt: String? = null,
    @SerialName("paused_reason") val pausedReason: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("next_run_at") val nextRunAt: String? = null,
    @SerialName("last_run_at") val lastRunAt: String? = null,
    @SerialName("last_status") val lastStatus: String? = null,
    @SerialName("last_error") val lastError: String? = null,
    @SerialName("last_delivery_error") val lastDeliveryError: String? = null,
    @SerialName("failure_streak") val failureStreak: Int = 0,
    val deliver: String? = null,
    val profile: String? = null,
    @SerialName("toast_notifications") val toastNotifications: Boolean = true,
    @SerialName("badge_notifications") val badgeNotifications: Boolean = true,
    /** The server exposes but will not mutate these (e.g. a foreign profile's job). */
    @SerialName("read_only") val readOnly: Boolean = false,
    /**
     * The profile a cross-profile row actually belongs to. The server sends
     * `owner_profile` on rows it aggregates from other profiles (and marks them
     * `read_only`); the WebUI reads `owner_profile ?? profile`.
     */
    @SerialName("owner_profile") val owningProfile: String? = null,
) {
    val label: String get() = name?.takeIf { it.isNotBlank() } ?: id ?: "Unnamed job"

    val isScriptJob: Boolean get() = noAgent

    /** The profile that owns this job, preferring the cross-profile marker. */
    val ownerProfile: String? get() = owningProfile ?: profile

    val isPaused: Boolean get() = state == "paused" || pausedAt != null

    /** Every skill the job runs, tolerating the single-`skill` legacy field. */
    val allSkills: List<String>
        get() = skills.ifEmpty { listOfNotNull(skill?.takeIf { it.isNotBlank() }) }

    /** The schedule as the user typed it, falling back to the parsed form. */
    val scheduleText: String
        get() = scheduleDisplay?.takeIf { it.isNotBlank() }
            ?: schedule?.display?.takeIf { it.isNotBlank() }
            ?: schedule?.expressionText?.takeIf { it.isNotBlank() }
            ?: schedule?.runAt?.takeIf { it.isNotBlank() }
            ?: "—"
}

@Serializable
data class CronsResponse(
    val jobs: List<CronJobDto> = emptyList(),
    @SerialName("cron_unavailable") val cronUnavailable: Boolean = false,
    @SerialName("all_profiles") val allProfiles: Boolean = false,
    @SerialName("active_profile") val activeProfile: String? = null,
    @SerialName("other_profile_count") val otherProfileCount: Int = 0,
)

// ---------- Delivery / models / skills for the form ----------

@Serializable
data class DeliveryOptionDto(
    val value: String? = null,
    val label: String? = null,
) {
    val displayLabel: String get() = label?.takeIf { it.isNotBlank() } ?: value ?: "—"
}

@Serializable
data class DeliveryOptionsResponse(
    val platforms: List<DeliveryOptionDto> = emptyList(),
)

// ---------- Run history / output ----------

@Serializable
data class CronRunUsageDto(
    val model: String? = null,
    val provider: String? = null,
    @SerialName("input_tokens") val inputTokens: Long? = null,
    @SerialName("output_tokens") val outputTokens: Long? = null,
    @SerialName("total_tokens") val totalTokens: Long? = null,
    @SerialName("estimated_cost_usd") val estimatedCostUsd: Double? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
) {
    val isEmpty: Boolean
        get() = model == null && inputTokens == null && outputTokens == null &&
            totalTokens == null && estimatedCostUsd == null && durationSeconds == null
}

@Serializable
data class CronRunDto(
    val filename: String? = null,
    val size: Long? = null,
    /** Unix seconds (server sends `st_mtime`). */
    val modified: Double? = null,
    val usage: CronRunUsageDto? = null,
)

@Serializable
data class CronHistoryResponse(
    val jobId: String? = null,
    val runs: List<CronRunDto> = emptyList(),
    val total: Int = 0,
    val offset: Int = 0,
)

@Serializable
data class CronRunDetailResponse(
    val jobId: String? = null,
    val filename: String? = null,
    val content: String? = null,
    val snippet: String? = null,
    val usage: CronRunUsageDto? = null,
)

@Serializable
data class CronOutputEntryDto(
    val filename: String? = null,
    val content: String? = null,
)

@Serializable
data class CronOutputResponse(
    val jobId: String? = null,
    val outputs: List<CronOutputEntryDto> = emptyList(),
)

@Serializable
data class CronStatusResponse(
    val jobId: String? = null,
    val running: Boolean = false,
    val elapsed: Double = 0.0,
)

/** `{ok, job}` envelope for create/update/pause/resume. */
@Serializable
data class CronJobEnvelope(
    val ok: Boolean = false,
    val job: CronJobDto? = null,
    /** Present when a run was rejected because one is already in flight. */
    val status: String? = null,
    val elapsed: Double? = null,
    val error: String? = null,
)

// ---------- Request bodies ----------

/**
 * The create payload.
 *
 * Every optional field is nullable and **omitted when null** — an absent key
 * keeps the server's default rather than clearing it.
 *
 * There is deliberately no `enabled` field: the server's create handler never
 * reads it, so a "create disabled" would be a lie. Disabling a duplicate is a
 * separate `CronUpdateRequest` (see [ScheduledJobsRepository]).
 */
@Serializable
data class CronJobRequest(
    val name: String? = null,
    val schedule: String,
    val prompt: String,
    val deliver: String? = null,
    val profile: String? = null,
    val skills: List<String>? = null,
    val model: String? = null,
    val provider: String? = null,
    @SerialName("toast_notifications") val toastNotifications: Boolean? = null,
    @SerialName("badge_notifications") val badgeNotifications: Boolean? = null,
)

@Serializable
data class CronUpdateRequest(
    @SerialName("job_id") val jobId: String,
    val name: String? = null,
    val schedule: String? = null,
    val prompt: String? = null,
    val deliver: String? = null,
    val profile: String? = null,
    val skills: List<String>? = null,
    val model: String? = null,
    val provider: String? = null,
    @SerialName("toast_notifications") val toastNotifications: Boolean? = null,
    @SerialName("badge_notifications") val badgeNotifications: Boolean? = null,
    val enabled: Boolean? = null,
)

@Serializable
data class CronJobIdRequest(
    @SerialName("job_id") val jobId: String,
)

/** A job-completion row from `/api/crons/recent`. */
@Serializable
data class CronCompletionDto(
    @SerialName("job_id") val jobId: String? = null,
    val name: String? = null,
    val status: String? = null,
    @SerialName("completed_at") val completedAt: Double? = null,
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("message_count") val messageCount: Int? = null,
)

@Serializable
data class CronRecentResponse(
    val completions: List<CronCompletionDto> = emptyList(),
    val since: Double = 0.0,
)

/**
 * The diagnostics blob the WebUI copies to the clipboard, kept verbatim so a
 * bug report from the app carries the same fields a WebUI report would.
 */
@Serializable
data class CronDiagnosticsDto(
    val id: String? = null,
    val name: String? = null,
    val schedule: CronScheduleDto? = null,
    @SerialName("schedule_display") val scheduleDisplay: String? = null,
    val enabled: Boolean = true,
    val state: String? = null,
    @SerialName("next_run_at") val nextRunAt: String? = null,
    @SerialName("last_run_at") val lastRunAt: String? = null,
    @SerialName("last_status") val lastStatus: String? = null,
    @SerialName("last_error") val lastError: String? = null,
    @SerialName("last_delivery_error") val lastDeliveryError: String? = null,
    val repeat: CronRepeatDto? = null,
    val deliver: String? = null,
) {
    companion object {
        fun of(job: CronJobDto): CronDiagnosticsDto = CronDiagnosticsDto(
            id = job.id,
            name = job.name,
            schedule = job.schedule,
            scheduleDisplay = job.scheduleDisplay,
            enabled = job.enabled,
            state = job.state,
            nextRunAt = job.nextRunAt,
            lastRunAt = job.lastRunAt,
            lastStatus = job.lastStatus,
            lastError = job.lastError,
            lastDeliveryError = job.lastDeliveryError,
            repeat = job.repeat,
            deliver = job.deliver,
        )
    }
}

/** Loose object that only ever wraps a raw JSON element (diagnostics passthrough). */
@Serializable
data class JsonBlob(val value: JsonElement? = null)

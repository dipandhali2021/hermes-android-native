package com.dipandhali.hermesnative.data.panels

import com.dipandhali.hermesnative.core.error.DataError
import com.dipandhali.hermesnative.core.model.CronHistoryResponse
import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.core.model.CronJobEnvelope
import com.dipandhali.hermesnative.core.model.CronJobRequest
import com.dipandhali.hermesnative.core.model.CronRunDetailResponse
import com.dipandhali.hermesnative.core.model.CronStatusResponse
import com.dipandhali.hermesnative.core.model.CronUpdateRequest
import com.dipandhali.hermesnative.core.model.CronsResponse
import com.dipandhali.hermesnative.core.model.DeliveryOptionDto
import com.dipandhali.hermesnative.core.net.ApiException
import com.dipandhali.hermesnative.core.net.HermesApi
import com.dipandhali.hermesnative.data.settings.ServerState
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads and writes for the Tasks panel.
 *
 * Separate from [PanelsRepository] because this is a management surface with a
 * write path, while the other seven panels are read-only projections. The list
 * read still routes through [PanelResult] so "the server has no cron package"
 * stays an informational state rather than an error — that distinction is what
 * keeps a healthy server from rendering as broken.
 */
@Singleton
class ScheduledJobsRepository @Inject constructor(
    private val api: HermesApi,
    private val serverState: ServerState,
) {

    private fun baseUrl(): String = serverState.currentBaseUrl
        ?: throw ApiException(DataError.NotHermes)

    /** True when the server has the cron package; the panel shows a note otherwise. */
    suspend fun jobs(allProfiles: Boolean = false): Result<PanelResult<CronJobsPage>> =
        runCatching { baseUrl() }
            .mapCatching { api.crons(it, allProfiles = allProfiles) }
            .mapCatching { response ->
                val body = response.getOrThrow()
                if (body.cronUnavailable) {
                    PanelResult.Unavailable(
                        "Tasks need the Hermes agent's cron package, which this server doesn't have.",
                    )
                } else {
                    PanelResult.Content(
                        CronJobsPage(
                            jobs = sortJobs(body.jobs),
                            otherProfileCount = body.otherProfileCount,
                            allProfiles = body.allProfiles,
                        ),
                    )
                }
            }

    /** Delivery targets for the form; an old server without the endpoint falls back to local/origin. */
    suspend fun deliveryOptions(): List<DeliveryOptionDto> {
        val base = runCatching { baseUrl() }.getOrNull() ?: return DEFAULT_DELIVERY
        return api.cronDeliveryOptions(base)
            .map { it.platforms }
            .getOrElse { DEFAULT_DELIVERY }
    }

    suspend fun create(body: CronJobRequest): Result<CronJobDto> =
        runCatching { baseUrl() }
            .mapCatching { api.createCron(it, body) }
            .mapCatching { it.getOrThrow().requireJob() }

    suspend fun update(body: CronUpdateRequest): Result<CronJobDto> =
        runCatching { baseUrl() }
            .mapCatching { api.updateCron(it, body) }
            .mapCatching { it.getOrThrow().requireJob() }

    suspend fun delete(jobId: String): Result<Unit> =
        runCatching { baseUrl() }
            .mapCatching { api.deleteCron(it, jobId) }
            .mapCatching { response -> response.getOrThrow() }
            .map { }

    suspend fun run(jobId: String): Result<CronJobEnvelope> =
        runCatching { baseUrl() }
            .mapCatching { api.runCron(it, jobId) }
            .mapCatching { it.getOrThrow() }

    suspend fun pause(jobId: String): Result<CronJobDto> =
        runCatching { baseUrl() }
            .mapCatching { api.pauseCron(it, jobId) }
            .mapCatching { it.getOrThrow().requireJob() }

    suspend fun resume(jobId: String): Result<CronJobDto> =
        runCatching { baseUrl() }
            .mapCatching { api.resumeCron(it, jobId) }
            .mapCatching { it.getOrThrow().requireJob() }

    suspend fun history(jobId: String, offset: Int, limit: Int = PAGE_SIZE): Result<CronHistoryResponse> =
        runCatching { baseUrl() }
            .mapCatching { api.cronHistory(it, jobId, offset, limit) }
            .mapCatching { it.getOrThrow() }

    suspend fun runDetail(jobId: String, filename: String): Result<CronRunDetailResponse> =
        runCatching { baseUrl() }
            .mapCatching { api.cronRunDetail(it, jobId, filename) }
            .mapCatching { it.getOrThrow() }

    suspend fun status(jobId: String): Result<CronStatusResponse> =
        runCatching { baseUrl() }
            .mapCatching { api.cronStatus(it, jobId) }
            .mapCatching { it.getOrThrow() }

    companion object {
        const val PAGE_SIZE = 50

        /**
         * Jobs the UI can sort on: jobs with a next run first (soonest first),
         * then jobs with only a last run, then jobs with neither. A paused or
         * completed job must not sort above a live one, so a missing timestamp
         * sorts last.
         */
        fun sortJobs(jobs: List<CronJobDto>): List<CronJobDto> = jobs.sortedWith(
            compareBy<CronJobDto> { it.scheduleRank() }
                .thenBy { it.nextRunAt ?: it.lastRunAt ?: "" }
                .thenBy { it.label.lowercase() },
        )

        /**
         * 0 = has a next run, 1 = only a last run, 2 = neither. A paused or
         * completed job must not sort above a live one, so "no upcoming run"
         * is a lower rank regardless of alphabetical accident.
         */
        private fun CronJobDto.scheduleRank(): Int = when {
            !nextRunAt.isNullOrBlank() -> 0
            !lastRunAt.isNullOrBlank() -> 1
            else -> 2
        }

        private val DEFAULT_DELIVERY = listOf(
            DeliveryOptionDto("local", "Local (save output only)"),
            DeliveryOptionDto("origin", "Origin (reply to creator)"),
        )
    }
}

/** The envelope's job, or a decode failure the UI can surface. */
private fun CronJobEnvelope.requireJob(): CronJobDto =
    job ?: throw ApiException(DataError.Malformed(error ?: "the server returned no job"))

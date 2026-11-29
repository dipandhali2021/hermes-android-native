package com.dipandhali.hermesnative.ui.panels.scheduled

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dipandhali.hermesnative.core.error.userMessage
import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.core.model.CronJobRequest
import com.dipandhali.hermesnative.core.model.CronRunDto
import com.dipandhali.hermesnative.core.model.CronUpdateRequest
import com.dipandhali.hermesnative.core.model.DeliveryOptionDto
import com.dipandhali.hermesnative.core.model.ModelGroupDto
import com.dipandhali.hermesnative.core.model.ModelDto
import com.dipandhali.hermesnative.core.model.ProfileDto
import com.dipandhali.hermesnative.core.model.SkillDto
import com.dipandhali.hermesnative.core.net.ApiException
import com.dipandhali.hermesnative.data.panels.ScheduledJobsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The Tasks panel: list, detail, run history and the create/edit form.
 *
 * One view model because these are one workflow — the list opens a detail, the
 * detail opens a form, all over the same job. Splitting them would mean passing
 * the selected job through three owners and syncing three loading flags.
 */
@HiltViewModel
class ScheduledJobsViewModel @Inject constructor(
    private val repository: ScheduledJobsRepository,
    private val skillsRepository: com.dipandhali.hermesnative.data.panels.PanelsRepository,
    private val sessionsRepository: com.dipandhali.hermesnative.data.sessions.SessionRepository,
    private val api: com.dipandhali.hermesnative.core.net.HermesApi,
    private val serverState: com.dipandhali.hermesnative.data.settings.ServerState,
) : ViewModel() {

    private val _state = MutableStateFlow(ScheduledJobsUiState())
    val state: StateFlow<ScheduledJobsUiState> = _state.asStateFlow()

    private var watchJob: Job? = null
    private var loadJob: Job? = null
    private var historyJob: Job? = null
    private var selectedId: String? = null

    /**
     * Refetches the list.
     *
     * A forced reload cancels the one in flight: `delete`, `saveForm`, duplicate
     * and the pull-to-refresh gesture all force, and letting two in-flight loads
     * apply in completion order would let a stale list win.
     */
    fun load(force: Boolean = false) {
        if (_state.value.isLoading && !force) return
        loadJob?.cancel()
        val allProfiles = _state.value.allProfiles
        _state.update { it.copy(isLoading = true, error = null, unavailable = null) }
        loadJob = viewModelScope.launch {
            repository.jobs(allProfiles).fold(
                onSuccess = { result ->
                    when (result) {
                        is com.dipandhali.hermesnative.data.panels.PanelResult.Content -> {
                            val page = result.value
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    jobs = page.jobs,
                                    otherProfileCount = page.otherProfileCount,
                                    // The server's echo is authoritative; a
                                    // client-side guess would collapse the
                                    // toggle whenever this profile has no
                                    // foreign rows on the current page.
                                    allProfiles = page.allProfiles,
                                    unavailable = null,
                                )
                            }
                            // Keep an open detail in sync with a refreshed list.
                            selectedId?.let { id -> _state.value.jobs.firstOrNull { it.id == id } }
                                ?.let { job -> _state.update { s -> s.copy(detail = job) } }
                        }
                        is com.dipandhali.hermesnative.data.panels.PanelResult.Unavailable -> {
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    jobs = emptyList(),
                                    unavailable = result.reason,
                                )
                            }
                        }
                    }
                },
                onFailure = ::fail,
            )
        }
    }

    /** Flips the "include jobs from other profiles" view and refetches. */
    fun toggleAllProfiles() {
        _state.update { it.copy(allProfiles = !it.allProfiles) }
        load(force = true)
    }

    fun selected(job: CronJobDto) {
        // The run watcher is per-job; leaving it running while another job's
        // detail is open would paint this job's state onto that one.
        stopWatching()
        selectedId = job.id
        _state.update {
            it.copy(
                detail = job,
                history = emptyList(),
                historyTotal = 0,
                runDetail = null,
                running = false,
                runningElapsed = 0.0,
            )
        }
        job.id?.let { loadHistory(it, reset = true) }
        job.id?.let { checkRunning(it) }
    }

    fun closeDetail() {
        stopWatching()
        historyJob?.cancel()
        selectedId = null
        _state.update {
            it.copy(
                detail = null,
                history = emptyList(),
                historyTotal = 0,
                isHistoryLoading = false,
                runDetail = null,
                isRunLoading = false,
                running = false,
                runningElapsed = 0.0,
            )
        }
    }

    fun loadHistory(jobId: String, reset: Boolean) {
        if (reset) historyJob?.cancel()
        val offset = if (reset) 0 else _state.value.history.size
        _state.update { it.copy(isHistoryLoading = true) }
        historyJob = viewModelScope.launch {
            repository.history(jobId, offset).fold(
                onSuccess = { page ->
                    // A late page for a job that is no longer open must not
                    // replace the open job's history.
                    if (_state.value.detail?.id != jobId) return@fold
                    _state.update {
                        val merged = if (reset) page.runs else it.history + page.runs
                        it.copy(
                            isHistoryLoading = false,
                            history = merged,
                            historyTotal = page.total,
                        )
                    }
                },
                onFailure = { _state.update { it.copy(isHistoryLoading = false) } },
            )
        }
    }

    fun loadMoreHistory() {
        val job = _state.value.detail ?: return
        val id = job.id ?: return
        if (_state.value.isHistoryLoading) return
        if (_state.value.history.size >= _state.value.historyTotal) return
        loadHistory(id, reset = false)
    }

    fun openRun(run: CronRunDto) {
        val jobId = _state.value.detail?.id ?: return
        val filename = run.filename ?: return
        _state.update { it.copy(isRunLoading = true, runDetail = null) }
        viewModelScope.launch {
            repository.runDetail(jobId, filename).fold(
                onSuccess = { detail ->
                    // The detail may have been closed, or another job opened,
                    // while the content was in flight.
                    if (_state.value.detail?.id != jobId) return@fold
                    _state.update { it.copy(isRunLoading = false, runDetail = detail) }
                },
                onFailure = { e ->
                    if (_state.value.detail?.id != jobId) return@fold
                    _state.update { it.copy(isRunLoading = false) }
                    toast(e)
                },
            )
        }
    }

    fun closeRun() = _state.update { it.copy(runDetail = null) }

    fun run(job: CronJobDto) {
        val id = job.id ?: return
        viewModelScope.launch {
            repository.run(id).fold(
                onSuccess = { envelope ->
                    if (envelope.status == "already_running") {
                        toastMessage("That task is already running.")
                    } else {
                        toastMessage("Task triggered.")
                    }
                    startWatching(id)
                },
                onFailure = ::toast,
            )
        }
    }

    fun pause(job: CronJobDto) {
        val id = job.id ?: return
        viewModelScope.launch {
            repository.pause(id).fold(
                onSuccess = { updated -> applyUpdated(updated); toastMessage("Task paused.") },
                onFailure = ::toast,
            )
        }
    }

    fun resume(job: CronJobDto) {
        val id = job.id ?: return
        viewModelScope.launch {
            repository.resume(id).fold(
                onSuccess = { updated -> applyUpdated(updated); toastMessage("Task resumed.") },
                onFailure = ::toast,
            )
        }
    }

    /**
     * One Pause/Resume action, whichever the job's current state calls for. The
     * rule lives here rather than in each call site so the row button and the
     * detail button can never disagree about which direction they toggle.
     */
    fun toggleRunning(job: CronJobDto) {
        if (job.canResume()) {
            resume(job)
        } else {
            pause(job)
        }
    }

    fun delete(job: CronJobDto) {
        val id = job.id ?: return
        viewModelScope.launch {
            repository.delete(id).fold(
                onSuccess = {
                    toastMessage("Task deleted.")
                    if (selectedId == id) closeDetail()
                    load(force = true)
                },
                onFailure = ::toast,
            )
        }
    }

    /**
     * Opens a pre-filled create form for a copy of [job], matching the WebUI's
     * `duplicateCurrentCron`.
     *
     * The WebUI does *not* create the copy server-side: it opens the create form
     * with the job's values and a deduplicated name (`(copy)`, `(copy 2)`, …),
     * so the user reviews and saves. Creating immediately would also fail for a
     * script job, whose empty prompt the server's `require` rejects.
     */
    fun duplicate(job: CronJobDto) {
        _state.update { it.copy(duplicateOf = job, duplicateName = dedupedCopyName(job.name)) }
        openForm(job = null)
    }

    /** `Name` → `Name (copy)`, then `Name (copy 2)` … against names already shown. */
    private fun dedupedCopyName(name: String?): String =
        dedupeCopyName(name, _state.value.jobs.mapNotNull { it.name })

    // ---------- Form ----------

    /**
     * Opens the form for a new job or an edit of [job].
     *
     * A pending duplicate (see [duplicate]) is consumed here: the new-job form
     * seeds from the duplicated job with the deduped name, then the marker is
     * cleared so a later plain "New task" starts empty.
     */
    fun openForm(job: CronJobDto? = null) {
        val duplicateOf = if (job == null) _state.value.duplicateOf else null
        val draft = when {
            job != null -> CronJobDraft.from(job)
            duplicateOf != null -> CronJobDraft.from(duplicateOf).copy(
                name = _state.value.duplicateName,
                // A copy is a new job, never an edit of the original.
                isScriptJob = duplicateOf.isScriptJob,
            )
            else -> CronJobDraft()
        }
        _state.update {
            it.copy(
                formJob = job,
                formDraft = draft,
                duplicateOf = null,
                duplicateName = "",
                formOpen = true,
                formSession = it.formSession + 1,
                formError = null,
                formLoading = true,
                deliverOptions = emptyList(),
                profiles = emptyList(),
                modelGroups = emptyList(),
                skills = emptyList(),
            )
        }
        viewModelScope.launch {
            val base = serverState.currentBaseUrl
            val options = repository.deliveryOptions()
            val profiles = skillsRepository.profiles().getOrNull().orEmpty()
            val models = base?.let { api.models(it).getOrNull()?.groups }.orEmpty()
            val skills = skillsRepository.skills().getOrNull().orEmpty()
            _state.update {
                it.copy(
                    formLoading = false,
                    deliverOptions = options,
                    profiles = profiles,
                    modelGroups = models,
                    skills = skills,
                )
            }
        }
    }

    fun closeForm() {
        _state.update {
            it.copy(
                formJob = null,
                formDraft = null,
                duplicateOf = null,
                duplicateName = "",
                formOpen = false,
                formError = null,
                formSaving = false,
            )
        }
    }

    fun saveForm(draft: CronJobDraft) {
        val error = draft.validate()
        if (error != null) {
            _state.update { it.copy(formError = error) }
            return
        }
        _state.update { it.copy(formSaving = true, formError = null) }
        val editing = _state.value.formJob
        viewModelScope.launch {
            val result = if (editing?.id != null) {
                repository.update(
                    CronUpdateRequest(
                        jobId = editing.id,
                        name = draft.name.ifBlank { null },
                        schedule = draft.schedule,
                        // A script job may have no prompt at all; sending an empty
                        // string would blank a field that could still carry the
                        // stdout-as-context the job was created with.
                        prompt = if (draft.isScriptJob && draft.prompt.isBlank()) {
                            null
                        } else {
                            draft.prompt
                        },
                        deliver = draft.deliver,
                        profile = draft.profile,
                        // The update handler drops nulls, so an empty list is sent
                        // as omitted — clearing all skills is not expressible
                        // through this API. Documented rather than faked.
                        skills = draft.skills.takeIf { it.isNotEmpty() },
                        model = draft.model,
                        provider = draft.provider,
                        toastNotifications = draft.toastNotifications,
                        badgeNotifications = draft.badgeNotifications,
                    ),
                )
            } else {
                repository.create(
                    CronJobRequest(
                        name = draft.name.ifBlank { null },
                        schedule = draft.schedule,
                        prompt = draft.prompt,
                        deliver = draft.deliver,
                        profile = draft.profile,
                        skills = draft.skills.takeIf { it.isNotEmpty() },
                        model = draft.model,
                        provider = draft.provider,
                        toastNotifications = draft.toastNotifications,
                        badgeNotifications = draft.badgeNotifications,
                    ),
                )
            }
            result.fold(
                onSuccess = { saved ->
                    _state.update { it.copy(formSaving = false, formJob = null, formOpen = false) }
                    toastMessage(if (editing != null) "Task updated." else "Task created.")
                    load(force = true)
                    selected(saved)
                },
                onFailure = { e ->
                    // The server's parser message is the useful one for a bad
                    // schedule; keep it in the form rather than dropping it.
                    _state.update {
                        it.copy(formSaving = false, formError = messageOf(e))
                    }
                },
            )
        }
    }

    // ---------- Live run watch ----------

    /**
     * Polls a job's run status every 3 s until it finishes.
     *
     * Bounded: an hour of polling is far past any sane cron timeout, and a
     * server that keeps reporting `running` (a hung run, a stale status) must
     * not leave a coroutine polling the network forever behind a closed sheet.
     */
    private fun startWatching(jobId: String) {
        stopWatching()
        watchJob = viewModelScope.launch {
            val deadline = System.currentTimeMillis() + WATCH_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                delay(3_000)
                val status = repository.status(jobId).getOrNull() ?: continue
                _state.update { it.copy(running = status.running, runningElapsed = status.elapsed) }
                if (!status.running) {
                    loadHistory(jobId, reset = true)
                    load(force = true)
                    _state.update { it.copy(running = false) }
                    return@launch
                }
            }
            // Gave up watching; stop claiming a run we can no longer confirm.
            _state.update { it.copy(running = false) }
        }
    }

    private fun checkRunning(jobId: String) {
        viewModelScope.launch {
            val status = repository.status(jobId).getOrNull() ?: return@launch
            _state.update { it.copy(running = status.running, runningElapsed = status.elapsed) }
            if (status.running) startWatching(jobId)
        }
    }

    private fun stopWatching() {
        watchJob?.cancel()
        watchJob = null
    }

    fun consumeToast() = _state.update { it.copy(toast = null) }

    private fun applyUpdated(job: CronJobDto) {
        _state.update { s ->
            s.copy(
                jobs = s.jobs.map { if (it.id == job.id) job else it },
                detail = if (s.detail?.id == job.id) job else s.detail,
            )
        }
    }

    private fun fail(throwable: Throwable) {
        _state.update { it.copy(isLoading = false, error = messageOf(throwable)) }
    }

    private fun toast(throwable: Throwable) {
        toastMessage(messageOf(throwable))
    }

    private fun toastMessage(message: String) {
        _state.update { it.copy(toast = message) }
    }

    private fun messageOf(throwable: Throwable): String =
        (throwable as? ApiException)?.error?.userMessage()
            ?: throwable.message
            ?: "Something went wrong."

    override fun onCleared() {
        stopWatching()
        super.onCleared()
    }

    private companion object {
        /** One hour: far past any cron run's real duration. */
        const val WATCH_TIMEOUT_MS = 60L * 60 * 1000
    }
}

/** The create/edit form's working values. */
data class CronJobDraft(
    val name: String = "",
    val schedule: String = "",
    val prompt: String = "",
    val deliver: String = "local",
    val profile: String? = null,
    val skills: List<String> = emptyList(),
    val model: String? = null,
    val provider: String? = null,
    val toastNotifications: Boolean = true,
    val badgeNotifications: Boolean = true,
    /**
     * Script jobs (`no_agent`) run a fixed script, not an agent. They have no
     * prompt and their script/workdir are not editable here, so the form hides
     * the prompt and the validator must not require one.
     */
    val isScriptJob: Boolean = false,
) {
    /**
     * The required fields. The server enforces `schedule` and `prompt`, so
     * validating here saves the round trip and gives the message inline.
     */
    fun validate(): String? = when {
        schedule.isBlank() -> "A schedule is required — try 0 9 * * * or every 1h."
        !isScriptJob && prompt.isBlank() -> "A prompt is required for an agent task."
        else -> null
    }

    companion object {
        /**
         * The WebUI's default for a brand-new job: Daily at 09:00. Starting on an
         * empty Custom field would make a plain user write a cron expression from
         * scratch, which is the one thing the preset-first form exists to avoid.
         */
        private val NEW_JOB_DEFAULT = SchedulePreset.DAILY.expression(ScheduleValues())

        fun from(job: CronJobDto?): CronJobDraft {
            if (job == null) return CronJobDraft(schedule = NEW_JOB_DEFAULT)
            return CronJobDraft(
                name = job.name.orEmpty(),
                schedule = scheduleForEdit(job),
                prompt = job.prompt.orEmpty(),
                deliver = job.deliver ?: "local",
                profile = job.profile,
                skills = job.allSkills,
                model = job.model,
                provider = job.provider,
                toastNotifications = job.toastNotifications,
                badgeNotifications = job.badgeNotifications,
                isScriptJob = job.isScriptJob,
            )
        }
    }
}

data class ScheduledJobsUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val unavailable: String? = null,
    val jobs: List<CronJobDto> = emptyList(),
    /**
     * How many jobs the server is hiding because they belong to another profile.
     * Zero hides the "show from other profiles" affordance entirely.
     */
    val otherProfileCount: Int = 0,
    val allProfiles: Boolean = false,

    val detail: CronJobDto? = null,
    val history: List<CronRunDto> = emptyList(),
    val historyTotal: Int = 0,
    val isHistoryLoading: Boolean = false,
    val runDetail: com.dipandhali.hermesnative.core.model.CronRunDetailResponse? = null,
    val isRunLoading: Boolean = false,

    val running: Boolean = false,
    val runningElapsed: Double = 0.0,

    // Form
    val formOpen: Boolean = false,
    /** Bumped on each open so the form resets rather than resuming stale edits. */
    val formSession: Int = 0,
    val formJob: CronJobDto? = null,
    /** The values the open form is seeded from. */
    val formDraft: CronJobDraft? = null,
    /** Set by [ScheduledJobsViewModel.duplicate]; consumed by the next openForm. */
    val duplicateOf: CronJobDto? = null,
    val duplicateName: String = "",
    val formLoading: Boolean = false,
    val formSaving: Boolean = false,
    val formError: String? = null,
    val deliverOptions: List<DeliveryOptionDto> = emptyList(),
    val profiles: List<ProfileDto> = emptyList(),
    val modelGroups: List<ModelGroupDto> = emptyList(),
    val skills: List<SkillDto> = emptyList(),

    val toast: String? = null,
) {
    val isEmpty: Boolean get() = !isLoading && error == null && jobs.isEmpty()
}

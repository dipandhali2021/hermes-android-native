package com.dipandhali.hermesnative.ui.sessions

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dipandhali.hermesnative.core.error.userMessage
import com.dipandhali.hermesnative.core.model.AttachmentDto
import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.core.model.ProjectDto
import com.dipandhali.hermesnative.core.net.ApiException
import com.dipandhali.hermesnative.data.media.MediaRepository
import com.dipandhali.hermesnative.data.media.TranscriptionRepository
import com.dipandhali.hermesnative.data.profiles.ProfileRepository
import com.dipandhali.hermesnative.data.prompts.PromptsRepository
import com.dipandhali.hermesnative.data.workspace.WorkspaceRepository
import com.dipandhali.hermesnative.data.sessions.SessionRepository
import com.dipandhali.hermesnative.data.projects.ProjectsRepository
import com.dipandhali.hermesnative.data.share.ShareRepository
import com.dipandhali.hermesnative.data.export.SessionExportStore
import com.dipandhali.hermesnative.data.settings.ServerState
import com.dipandhali.hermesnative.data.settings.SettingsStore
import com.dipandhali.hermesnative.data.voice.VoiceRecorder
import com.dipandhali.hermesnative.domain.modelpicker.ModelPickerUiState
import com.dipandhali.hermesnative.domain.modelpicker.ModelSelection
import com.dipandhali.hermesnative.core.model.ProfileCreateRequest
import com.dipandhali.hermesnative.domain.modelpicker.PickerCatalogBuilder
import com.dipandhali.hermesnative.domain.composer.ComposerToolsState
import com.dipandhali.hermesnative.domain.composer.rowHiddenByMissingApi
import com.dipandhali.hermesnative.domain.composer.WORKSPACE_SUGGEST_DEBOUNCE_MS
import com.dipandhali.hermesnative.domain.composer.homeSendWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.dipandhali.hermesnative.domain.modelpicker.displaySelection
import com.dipandhali.hermesnative.domain.voice.VoiceInputMode
import com.dipandhali.hermesnative.domain.voice.VoicePhase
import com.dipandhali.hermesnative.domain.voice.assembleDictation
import com.dipandhali.hermesnative.ui.chat.components.MAX_ATTACHMENTS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Archived rows are pulled a page at a time; the live list is not paged. */
private const val ARCHIVED_PAGE_SIZE = 30

/** The list order: pinned rows float, then most recent activity first. */
private val pinnedFirst: Comparator<SessionRow> =
    compareByDescending<SessionRow> { it.pinned }.thenByDescending { it.sortTime }

@HiltViewModel
class SessionsViewModel @Inject constructor(    private val repository: SessionRepository,
    private val media: MediaRepository,
    private val promptsRepository: PromptsRepository,
    private val profileRepository: ProfileRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val settings: SettingsStore,
    private val serverState: ServerState,
    private val voiceRecorder: VoiceRecorder,
    private val transcription: TranscriptionRepository,
    private val projectsRepository: ProjectsRepository,
    private val shareRepository: ShareRepository,
    private val exportStore: SessionExportStore,
) : ViewModel() {

    private val _state = MutableStateFlow(SessionsUiState())
    val state: StateFlow<SessionsUiState> = _state.asStateFlow()

    private val _effects = Channel<SessionsEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init {
        refresh()
        viewModelScope.launch {
            settings.model.collect { (model, provider) ->
                _state.update { it.copy(model = model, modelProvider = provider) }
            }
        }
        // A collector, not a first(): the attach sheet's toggle writes the
        // setting and the state follows from that single source of truth.
        viewModelScope.launch {
            settings.voiceInputMode.collect { mode ->
                _state.update { it.copy(voiceMode = mode) }
            }
        }
        // Boot identity: who is live on the server. New chats on this screen
        // inherit that profile's default workspace.
        loadProfileIdentity()
    }

    /** How the file explorer should open — read by the screen, set in Settings. */
    val explorerPresentation: StateFlow<com.dipandhali.hermesnative.ui.files.ExplorerPresentation> =
        settings.explorerPresentation
            .stateIn(
                viewModelScope,
                kotlinx.coroutines.flow.SharingStarted.Eagerly,
                com.dipandhali.hermesnative.ui.files.ExplorerPresentation.PAGE,
            )

    /**
     * The workspace the Spaces panel marks active: the open session's workspace,
     * else the profile's last-used workspace.
     *
     * The WebUI derives this from its live session (`S.session.workspace`) because
     * it always has one open. The app keys off [ServerState.activeSessionId] — the
     * session a chat actually has open — rather than merely the newest list row, so
     * that "use as current" moves the marker to the space it just set, not to
     * whichever conversation happens to sort first. With no session open it falls
     * back to `last`, the profile's last-used workspace as `/api/workspaces`
     * reports it, which is the closest honest equivalent when nothing is in view.
     */
    val activeWorkspacePath: StateFlow<String?> =
        combine(
            serverState.activeSessionId,
            _state.map { s -> s.sessions },
            _state.map { s -> s.tools.workspaces.last },
        ) { activeSessionId, sessions, lastUsed ->
            val openWorkspace = activeSessionId?.let { id ->
                sessions.firstOrNull { it.sessionId == id }?.workspace
            }
            com.dipandhali.hermesnative.ui.panels.spaces.activeWorkspacePath(
                pending = openWorkspace,
                last = lastUsed,
            )
        }.stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

    fun refresh() {
        // Blocking only when there is nothing to show yet; with rows present
        // this is a refresh, and the list stays put under the indicator.
        val blocking = _state.value.sessions.isEmpty()
        _state.update {
            it.copy(isLoading = blocking, isRefreshing = !blocking, error = null)
        }
        loadProjects()
        viewModelScope.launch {
            repository.listPage()
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            sessions = page.rows,
                            // The count is what lets the toggle appear at all;
                            // it arrives on every list response, archived or not.
                            archivedTotal = page.archivedCount,
                            isLoading = false,
                            isRefreshing = false,
                        )
                    }
                    // Rebuild the already-open archived window from the top; a
                    // collapsed list is loaded on demand by toggleArchived().
                    if (_state.value.showArchived) reloadArchived()
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = error.toMessage(),
                        )
                    }
                }
        }
    }

    /** Loads the project catalog; a failure leaves the previous list in place. */
    private fun loadProjects() {
        viewModelScope.launch {
            projectsRepository.list().onSuccess { projects ->
                _state.update { it.copy(projects = projects) }
            }
        }
    }

    fun onSearchChange(query: String) = _state.update { current ->
        // Search always spans both buckets. When a non-blank query matches only
        // one of them, switch to it so the matches are on screen instead of
        // hidden behind the tab the user happened to be on.
        val next = current.copy(query = query)
        if (query.isBlank()) return@update next
        val chats = next.sessions.matchesBucket(query, SessionListFilter.CHATS)
        val cli = next.sessions.matchesBucket(query, SessionListFilter.CLI)
        val filter = when {
            cli && !chats -> SessionListFilter.CLI
            chats && !cli -> SessionListFilter.CHATS
            else -> current.sessionFilter
        }
        next.copy(sessionFilter = filter)
    }

    fun setSessionFilter(filter: SessionListFilter) = _state.update {
        it.copy(sessionFilter = filter)
    }

    // ---------- Projects ----------

    fun openProjectSheet() = _state.update { it.copy(projectSheetOpen = true, moveTargetSessionId = null) }

    /** Opens the sheet in "move this session" mode. */
    fun openMoveSheet(sessionId: String) =
        _state.update { it.copy(projectSheetOpen = true, moveTargetSessionId = sessionId) }

    fun closeProjectSheet() =
        _state.update { it.copy(projectSheetOpen = false, moveTargetSessionId = null) }

    /** Selects a project filter; the sentinel "" means Unassigned. */
    fun selectProjectFilter(selected: String?) =
        _state.update { it.copy(activeProjectId = selected, projectSheetOpen = false) }

    /**
     * Creates a project. [color] is only a caller override; left null the colour
     * is rotated through the WebUI palette by how many projects already exist,
     * so consecutive creates get distinct colours instead of one default.
     */
    fun createProject(name: String, color: String? = null) = projectMutation {
        projectsRepository.create(name, color ?: nextProjectColor(_state.value.projects.size))
            .onSuccess { created ->
                _state.update {
                    it.copy(projects = it.projects + created, activeProjectId = created.projectId)
                }
                emit(SessionsEffect.Message("Project created"))
                loadProjects()
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    fun renameProject(projectId: String, name: String) = projectMutation {
        projectsRepository.rename(projectId, name)
            .onSuccess {
                _state.update { s ->
                    s.copy(
                        projects = s.projects.map { if (it.projectId == projectId) it.copy(name = name) else it },
                    )
                }
                emit(SessionsEffect.Message("Project renamed"))
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    fun deleteProject(projectId: String) = projectMutation {
        projectsRepository.delete(projectId)
            .onSuccess {
                _state.update { s ->
                    s.copy(
                        projects = s.projects.filterNot { it.projectId == projectId },
                        // Deselect if the deleted project was the active filter.
                        activeProjectId = if (s.activeProjectId == projectId) null else s.activeProjectId,
                    )
                }
                emit(SessionsEffect.Message("Project deleted"))
                // Rows keep their stale projectId until the next refresh; drop
                // the filter so nothing looks empty in the meantime.
                refresh()
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    /**
     * Assigns a session to a project (null clears it). Used both from the row
     * menu and from the sheet's "move" mode.
     */
    fun moveSession(sessionId: String, projectId: String?) = projectMutation {
        repository.moveToProject(sessionId, projectId)
            .onSuccess {
                _state.update { s ->
                    s.copy(
                        sessions = s.sessions.map {
                            if (it.sessionId == sessionId) it.copy(projectId = projectId) else it
                        },
                        archivedRows = s.archivedRows.map {
                            if (it.sessionId == sessionId) it.copy(projectId = projectId) else it
                        },
                        projectSheetOpen = false,
                        moveTargetSessionId = null,
                    )
                }
                emit(SessionsEffect.Message(if (projectId == null) "Moved out of project" else "Moved"))
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    /** Shared busy flag + error surfacing for a project mutation. */
    private fun projectMutation(block: suspend () -> Unit) {
        _state.update { it.copy(projectBusy = true) }
        viewModelScope.launch {
            try {
                block()
            } catch (t: Throwable) {
                emit(SessionsEffect.Message(t.message ?: "Action failed"))
            } finally {
                _state.update { it.copy(projectBusy = false) }
            }
        }
    }

    // ---------- Row actions ----------

    fun setPinned(row: SessionRow, pinned: Boolean) = rowAction(row) {
        repository.setPinned(row.sessionId, pinned)
            .onSuccess {
                _state.update { s ->
                    // Reflect the pin locally so the sort floats it immediately;
                    // a refresh reconciles with the server. Archived rows are
                    // updated in their own list so the action is not a no-op.
                    s.copy(
                        sessions = s.sessions
                            .map { if (it.sessionId == row.sessionId) it.copy(pinned = pinned) else it }
                            .sortedWith(pinnedFirst),
                        archivedRows = s.archivedRows
                            .map { if (it.sessionId == row.sessionId) it.copy(pinned = pinned) else it },
                    )
                }
                emit(SessionsEffect.Message(if (pinned) "Pinned" else "Unpinned"))
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    fun duplicate(row: SessionRow) = rowAction(row) {
        repository.duplicate(row.sessionId)
            .onSuccess {
                emit(SessionsEffect.Message("Duplicated"))
                refresh()
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    fun regenerateTitle(row: SessionRow) = rowAction(row) {
        repository.regenerateTitle(row.sessionId)
            .onSuccess {
                emit(SessionsEffect.Message("Regenerating title…"))
                // The new title arrives with the next list fetch.
                refresh()
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    fun share(row: SessionRow) = rowAction(row) {
        shareRepository.create(row.sessionId)
            .onSuccess { share -> emit(SessionsEffect.ShareText(share.url)) }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    fun revokeShare(row: SessionRow) = rowAction(row) {
        shareRepository.revoke(row.sessionId)
            .onSuccess {
                _state.update { s ->
                    s.copy(
                        sessions = s.sessions.map {
                            if (it.sessionId == row.sessionId) it.copy(shareToken = null) else it
                        },
                        archivedRows = s.archivedRows.map {
                            if (it.sessionId == row.sessionId) it.copy(shareToken = null) else it
                        },
                    )
                }
                emit(SessionsEffect.Message("Share link revoked"))
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    /**
     * Copies a public share link, creating one on demand (the WebUI's "Copy
     * conversation link" is exactly this).
     */
    fun copyLink(row: SessionRow) = rowAction(row) {
        shareRepository.create(row.sessionId)
            .onSuccess { share -> emit(SessionsEffect.CopyText(share.url)) }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    fun exportHtml(row: SessionRow) = rowAction(row) {
        repository.exportHtml(row.sessionId)
            .onSuccess { bytes ->
                // File I/O runs in the launched coroutine; an IOException is
                // caught by rowAction and surfaced, not swallowed.
                val uri = withContext(Dispatchers.IO) { exportStore.writeHtml(row.label, bytes) }
                emit(SessionsEffect.ShareFile(uri.toString(), row.label))
            }
            .onFailure { emit(SessionsEffect.Message(it.toMessage())) }
    }

    /** Shared busy flag + error surfacing for a per-row network action. */
    private fun rowAction(row: SessionRow, block: suspend () -> Unit) {
        _state.update { it.copy(busySessionId = row.sessionId) }
        viewModelScope.launch {
            try {
                block()
            } catch (t: Throwable) {
                // A throw here is I/O (a failed file write) or cancellation; the
                // flag must clear regardless or the row is stuck spinning.
                emit(SessionsEffect.Message(t.message ?: "Action failed"))
            } finally {
                _state.update { it.copy(busySessionId = null) }
            }
        }
    }

    // ---------- Archived ----------

    fun toggleArchived() {
        val next = !_state.value.showArchived
        _state.update {
            it.copy(
                showArchived = next,
                archivedRows = if (next) it.archivedRows else emptyList(),
                archivedFetched = if (next) it.archivedFetched else 0,
            )
        }
        if (next) reloadArchived()
    }

    /** Reloads the archived bucket from the top. */
    private fun reloadArchived() {
        _state.update { it.copy(archivedLoading = true) }
        viewModelScope.launch {
            repository.listPage(includeArchived = true, archivedLimit = ARCHIVED_PAGE_SIZE, archivedOffset = 0)
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            archivedRows = page.archived,
                            archivedTotal = page.archivedCount,
                            archivedFetched = page.archived.size,
                            archivedLoading = false,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(archivedLoading = false) }
                    emit(SessionsEffect.Message(error.toMessage()))
                }
        }
    }

    /**
     * Appends the next archived page, deduping by id.
     *
     * The offset advances by how many rows the *server* has handed out
     * ([archivedFetched]), never by the merged list size: dedupe makes the
     * merged size lag, and an offset derived from it would re-request a window
     * we have already seen and let the section stall with rows unreachable.
     */
    fun loadMoreArchived() {
        val current = _state.value
        if (current.archivedLoading || current.archivedFetched >= current.archivedTotal) return
        _state.update { it.copy(archivedLoading = true) }
        viewModelScope.launch {
            repository.listPage(
                includeArchived = true,
                archivedLimit = ARCHIVED_PAGE_SIZE,
                archivedOffset = current.archivedFetched,
            ).onSuccess { page ->
                _state.update { s ->
                    val seen = s.archivedRows.mapTo(mutableSetOf()) { it.sessionId }
                    val fresh = page.archived.filter { it.sessionId !in seen }
                    s.copy(
                        archivedRows = s.archivedRows + fresh,
                        // A short page means the server is out of rows; stop
                        // asking without trusting the count to be exact.
                        archivedFetched = s.archivedFetched + page.archived.size,
                        archivedTotal = if (page.archived.size < ARCHIVED_PAGE_SIZE) {
                            s.archivedFetched + page.archived.size
                        } else {
                            page.archivedCount
                        },
                        archivedLoading = false,
                    )
                }
            }.onFailure { error ->
                _state.update { s -> s.copy(archivedLoading = false) }
                emit(SessionsEffect.Message(error.toMessage()))
            }
        }
    }

    // ---------- Select mode ----------

    fun enterSelection() = _state.update { it.copy(selectionMode = true, selected = emptySet()) }

    fun exitSelection() = _state.update { it.copy(selectionMode = false, selected = emptySet()) }

    fun toggleSelected(sessionId: String) = _state.update { s ->
        s.copy(selected = if (sessionId in s.selected) s.selected - sessionId else s.selected + sessionId)
    }

    fun selectAllVisible() = _state.update { s -> s.copy(selected = s.selectableIds.toSet()) }

    /** Archives every selected row (the server has no batch endpoint). */
    fun archiveSelected() = batch { sid -> repository.setArchived(sid, true) }

    fun deleteSelected() = batch { sid -> repository.delete(sid) }

    private fun batch(op: suspend (String) -> Result<Unit>) {
        val ids = _state.value.selected.toList()
        if (ids.isEmpty()) return
        _state.update { it.copy(batchBusy = true, batchProgress = 0 to ids.size) }
        viewModelScope.launch {
            var ok = 0
            var failed = 0
            try {
                for (id in ids) {
                    // Each row is its own request and can fail on its own; count
                    // it and keep going rather than claiming a clean sweep.
                    if (op(id).isSuccess) ok++ else failed++
                    _state.update { it.copy(batchProgress = (ok + failed) to ids.size) }
                }
            } finally {
                // The bar and the selection must clear even if the loop threw,
                // or the contextual toolbar is stuck on screen.
                _state.update {
                    it.copy(batchBusy = false, batchProgress = null, selectionMode = false, selected = emptySet())
                }
            }
            emit(
                SessionsEffect.Message(
                    if (failed == 0) "$ok updated" else "$ok updated, $failed failed",
                ),
            )
            refresh()
        }
    }

    private suspend fun emit(effect: SessionsEffect) {
        _effects.send(effect)
    }

    // ---------- Saved prompts (composer chat tools) ----------
    //
    // Same sheet contract as chat: first open probes availability (404 → row
    // hidden), every open refreshes. Tapping a row is handled by the sheet's
    // host — the home composer owns its draft locally — so only store-side
    // actions live here.

    fun openPrompts() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    prompts = s.tools.prompts.copy(sheetOpen = true, error = null),
                ),
            )
        }
        loadPrompts()
    }

    fun closePrompts() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    prompts = s.tools.prompts.copy(sheetOpen = false, recentlyDeleted = null),
                ),
            )
        }
    }

    fun retryPrompts() = loadPrompts()

    private fun loadPrompts() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    prompts = s.tools.prompts.copy(loading = true, error = null),
                ),
            )
        }
        viewModelScope.launch {
            promptsRepository.list()
                .onSuccess { rows ->
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                prompts = s.tools.prompts.copy(
                                    loading = false,
                                    error = null,
                                    prompts = rows,
                                    available = true,
                                ),
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    val hidden = rowHiddenByMissingApi(err as? ApiException)
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                prompts = s.tools.prompts.copy(
                                    loading = false,
                                    available = if (hidden) false else (s.tools.prompts.available ?: true),
                                    error = if (hidden) null else err.toMessage(),
                                ),
                            ),
                        )
                    }
                }
        }
    }

    fun savePrompt(text: String, label: String? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            promptsRepository.save(trimmed, label)
                .onSuccess {
                    _effects.trySend(SessionsEffect.Message("Prompt saved"))
                    loadPrompts()
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    fun deletePrompt(id: String) {
        val victim = _state.value.tools.prompts.prompts.firstOrNull { it.id == id } ?: return
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    prompts = s.tools.prompts.copy(
                        prompts = s.tools.prompts.prompts.filterNot { p -> p.id == id },
                        recentlyDeleted = victim,
                    ),
                ),
            )
        }
        viewModelScope.launch {
            promptsRepository.delete(id)
                .onFailure { err ->
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                prompts = s.tools.prompts.copy(
                                    recentlyDeleted = null,
                                    prompts = if (s.tools.prompts.prompts.any { p -> p.id == id }) {
                                        s.tools.prompts.prompts
                                    } else {
                                        (s.tools.prompts.prompts + victim)
                                            .sortedBy { it.createdAt ?: 0.0 }
                                    },
                                ),
                            ),
                        )
                    }
                    _effects.trySend(SessionsEffect.Message(err.toMessage()))
                }
        }
    }

    fun undoPromptDelete() {
        val victim = _state.value.tools.prompts.recentlyDeleted ?: return
        viewModelScope.launch {
            promptsRepository.save(victim.textValue, victim.label)
                .onSuccess {
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                prompts = s.tools.prompts.copy(recentlyDeleted = null),
                            ),
                        )
                    }
                    loadPrompts()
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    /**
     * Makes [path] the workspace of the current session — the WebUI's "Activate".
     *
     * The WebUI's Spaces panel marks a space active by switching the live session's
     * workspace to it (`switchToWorkspace`): with a session it POSTs
     * `/api/session/update` to mutate that session in place and stays on the same
     * screen, and on a blank page it first creates a session bound to the
     * workspace. It is deliberately not a persisted "default workspace" — the
     * active badge is whatever the current session points at.
     *
     * "Current session" means the one [serverState] has open, not the newest row in
     * the list: the list's first entry is whatever was used last, which is a
     * different conversation and must not be retargeted behind the user's back.
     *
     * With an open session this stays put — the marker moves, the screen does not —
     * which is why it reports [SessionsEffect.WorkspaceActivated] rather than
     * navigating. With none, the new session is the one to show, so it reports
     * [SessionsEffect.OpenSession].
     *
     * A blank [path] falls back to the profile's default workspace, exactly as the
     * WebUI does; if that is absent too there is nothing to activate.
     */
    fun activateWorkspace(path: String) {
        val target = path.takeIf { it.isNotBlank() }
            ?: _state.value.tools.profiles.defaultWorkspace?.takeIf { it.isNotBlank() }
            ?: return

        val current = serverState.currentSessionId
        if (current != null) {
            viewModelScope.launch {
                repository.updateContext(
                    sessionId = current,
                    workspace = target,
                    model = _state.value.model,
                    provider = _state.value.modelProvider,
                )
                    .onSuccess {
                        // The session row's workspace changed, so the list the Spaces
                        // screen reads its active marker from has to be re-fetched.
                        refresh()
                        _effects.trySend(SessionsEffect.WorkspaceActivated)
                    }
                    .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
            }
            return
        }
        viewModelScope.launch {
            val pick = selection()
            repository.create(
                model = pick?.model,
                provider = pick?.provider,
                // The WebUI's blank-page switch is not deliberate New Chat intent,
                // so it pins worktree:false rather than letting the profile decide.
                worktree = false,
                workspace = target,
            )
                .onSuccess { sessionId ->
                    refresh()
                    _effects.trySend(SessionsEffect.OpenSession(sessionId))
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    /**
     * Opens the workspace file explorer.
     *
     * The server's file listing is session-scoped (`/api/list` always takes a
     * session id, and the WebUI's own explorer returns nothing without one), so
     * browsing files means a session must exist.
     *
     * With no [targetWorkspace], the most recent session is reused when there is
     * one — the explorer is a view of a workspace, not a new conversation — and a
     * session is created in the active workspace otherwise. With a
     * [targetWorkspace], a session is always created there: the workspace a
     * session browses is fixed at creation, so reusing an unrelated session would
     * silently show the wrong folder.
     */
    fun openFilesExplorer(targetWorkspace: String? = null) {
        if (targetWorkspace == null) {
            val existing = _state.value.sessions.firstOrNull()?.sessionId
            if (existing != null) {
                _effects.trySend(SessionsEffect.OpenFiles(existing))
                return
            }
        }
        viewModelScope.launch {
            val pick = selection()
            repository.create(
                model = pick?.model,
                provider = pick?.provider,
                workspace = targetWorkspace ?: homeSendWorkspace(
                    pendingWorkspace = _state.value.tools.workspaces.pendingPath,
                    identityDefault = _state.value.tools.profiles.defaultWorkspace,
                ),
            )
                .onSuccess { sessionId ->
                    refresh()
                    _effects.trySend(SessionsEffect.OpenFiles(sessionId))
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    /** Creates an empty session and opens it. */
    fun createSession() {
        viewModelScope.launch {
            val pick = selection()
            repository.create(
                model = pick?.model,
                provider = pick?.provider,
                // Home sends omit `worktree` on purpose (three-value contract):
                // the profile's config decides isolation, same as a CLI send.
                workspace = homeSendWorkspace(
                    pendingWorkspace = _state.value.tools.workspaces.pendingPath,
                    identityDefault = _state.value.tools.profiles.defaultWorkspace,
                ),
            )
                .onSuccess { sessionId ->
                    // The new session must appear in the list before navigation, or
                    // the tap looks like it did nothing.
                    refresh()
                    _effects.trySend(SessionsEffect.OpenSession(sessionId))
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    /**
     * Starts a conversation from the home composer in one step.
     *
     * A conversation must exist before a message can be sent to it, so this is
     * create-then-open, and the first message travels with the navigation rather
     * than being sent from the home screen. Sending it here would leave the user
     * on a screen showing a run they cannot see.
     *
     * Uploaded attachments follow the same rule: uploads are session-scoped on
     * the server, so the files upload here — after creation, before navigation —
     * and a failure lands on this screen while the composer still holds the
     * picks.
     *
     * [SessionsUiState.isStartingChat] drives the composer's spinner, so both
     * outcomes end it — a failure that leaves the button spinning is
     * indistinguishable from a frozen app.
     */
    fun startChatWith(message: String, attachmentUris: List<String> = emptyList()) {
        if (_state.value.isStartingChat) return
        _state.update { it.copy(isStartingChat = true) }
        createAndSend(message, attachmentUris)
    }

    /**
     * The shared create → upload → navigate flow.
     *
     * Every failure exit clears both the spinner and any voice phase: a
     * voice-started conversation holds the composer in `Sending…` until this
     * resolves, and a failure must hand the composer back — text, picks and
     * all — rather than strand the strip.
     */
    private fun createAndSend(message: String, attachmentUris: List<String>) {
        viewModelScope.launch {
            val pick = selection()
            val sessionId = repository.create(
                model = pick?.model,
                provider = pick?.provider,
                // As with createSession: pending pick, else profile default,
                // no explicit worktree key.
                workspace = homeSendWorkspace(
                    pendingWorkspace = _state.value.tools.workspaces.pendingPath,
                    identityDefault = _state.value.tools.profiles.defaultWorkspace,
                ),
            )
                .getOrElse { error ->
                    _state.update {
                        it.copy(isStartingChat = false, voicePhase = VoicePhase.Idle)
                    }
                    _effects.trySend(SessionsEffect.Message(error.toMessage()))
                    return@launch
                }
            val attachments = mutableListOf<AttachmentDto>()
            for (raw in attachmentUris) {
                val attachment = media.upload(Uri.parse(raw), sessionId).getOrElse { error ->
                    _state.update {
                        it.copy(isStartingChat = false, voicePhase = VoicePhase.Idle)
                    }
                    _effects.trySend(SessionsEffect.Message(error.toMessage()))
                    return@launch
                }
                attachments += attachment
            }
            // The chat screen owns the turn from here, so neither the spinner
            // nor a voice strip may survive on a screen the user can return to.
            _state.update { it.copy(isStartingChat = false, voicePhase = VoicePhase.Idle) }
            refresh()
            _effects.trySend(SessionsEffect.OpenSessionAndSend(sessionId, message, attachments))
        }
    }

    // ---------- Profile identity & home-side switch ----------

    /**
     * Boot identity resolution. A 404 from either endpoint means a server
     * older than profiles — the panel row hides quietly; other failures keep
     * the row and surface on open.
     */
    fun loadProfileIdentity() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(profiles = s.tools.profiles.copy(loading = true, error = null)))
        }
        viewModelScope.launch {
            val active = profileRepository.active()
            val rowsBundle = profileRepository.list()

            val hidden = rowHiddenByMissingApi(active.exceptionOrNull() as? ApiException) ||
                rowHiddenByMissingApi(rowsBundle.exceptionOrNull() as? ApiException)
            val activeResult = active.getOrNull()
            val rows = rowsBundle.getOrNull()
            _state.update { s ->
                s.copy(
                    tools = s.tools.copy(
                        profiles = s.tools.profiles.copy(
                            loading = false,
                            available = !hidden,
                            activeName = activeResult?.name ?: s.tools.profiles.activeName,
                            activeIsDefault = activeResult?.isDefault,
                            defaultWorkspace = activeResult?.defaultWorkspace
                                ?: s.tools.profiles.defaultWorkspace,
                            singleMode = rows?.singleProfileMode ?: s.tools.profiles.singleMode,
                            rows = rows?.profiles?.filter { it.visible != false }
                                ?: s.tools.profiles.rows,
                            error = if (hidden) null else {
                                active.exceptionOrNull()?.toMessage()
                                    ?: rowsBundle.exceptionOrNull()?.toMessage() ?: s.tools.profiles.error
                            },
                        ),
                    ),
                )
            }
        }
    }

    /**
     * Home-side switch: the active profile drives which sessions list follows
     * and what a NEW chat points at; the composer retargets to that profile's
     * default workspace. There is no conversation to re-tag here — nothing
     * exists yet.
     */
    fun switchProfile(name: String) {
        viewModelScope.launch {
            _state.update { s ->
                s.copy(
                    tools = s.tools.copy(
                        profiles = s.tools.profiles.copy(busySwitching = true, error = null),
                    ),
                )
            }
            profileRepository.switch(name)
                .onSuccess { switched ->
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                profiles = s.tools.profiles.copy(
                                    busySwitching = false,
                                    activeName = switched.active ?: name,
                                    activeIsDefault = switched.isDefault,
                                    defaultWorkspace = switched.defaultWorkspace
                                        ?: s.tools.profiles.defaultWorkspace,
                                    pickerOpen = false,
                                ),
                            ),
                        )
                    }
                    _effects.trySend(SessionsEffect.Message("Switched to ${switched.active ?: name}"))
                    refresh()
                }
                .onFailure { err ->
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                profiles = s.tools.profiles.copy(busySwitching = false),
                            ),
                        )
                    }
                    _effects.trySend(SessionsEffect.Message(err.toMessage()))
                }
        }
    }

    fun openProfilePicker() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(profiles = s.tools.profiles.copy(pickerOpen = true, error = null)))
        }
        loadProfileIdentity()
    }

    fun closeProfilePicker() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(profiles = s.tools.profiles.copy(pickerOpen = false)))
        }
    }

    // ---------- Workspace (home: registry + next-chat target) ----------

    fun openWorkspacePicker() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    workspaces = s.tools.workspaces.copy(pickerOpen = true, error = null),
                ),
            )
        }
        loadWorkspaces()
    }

    fun closeWorkspacePicker() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(workspaces = s.tools.workspaces.copy(pickerOpen = false)))
        }
    }

    fun retryWorkspaces() = loadWorkspaces()

    private fun loadWorkspaces() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    workspaces = s.tools.workspaces.copy(loading = true, error = null),
                ),
            )
        }
        viewModelScope.launch {
            workspaceRepository.list()
                .onSuccess { bundle ->
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                workspaces = s.tools.workspaces.copy(
                                    loading = false,
                                    error = null,
                                    available = true,
                                    workspaces = bundle.workspaces,
                                    last = bundle.last,
                                ),
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    val hidden = rowHiddenByMissingApi(err as? ApiException)
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                workspaces = s.tools.workspaces.copy(
                                    loading = false,
                                    available = if (hidden) false else (s.tools.workspaces.available ?: true),
                                    error = if (hidden) null else err.toMessage(),
                                ),
                            ),
                        )
                    }
                }
        }
    }

    /** The + panel's pick only retargets the NEXT chat; nothing exists yet. */
    fun pickWorkspace(path: String) {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    workspaces = s.tools.workspaces.copy(
                        pendingPath = path,
                        pickerOpen = false,
                    ),
                ),
            )
        }
    }

    /** Undoes the pending target: next chats follow the profile default again. */
    fun clearPendingWorkspace() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(workspaces = s.tools.workspaces.copy(pendingPath = null)))
        }
    }

    /**
     * A NEW conversation isolated in a worktree of the pending target (else
     * the profile default). Pushed like any fresh chat; the composer resets.
     */
    fun startWorktreeChat() {
        viewModelScope.launch {
            val pick = selection()
            repository.create(
                model = pick?.model,
                provider = pick?.provider,
                workspace = homeSendWorkspace(
                    pendingWorkspace = _state.value.tools.workspaces.pendingPath,
                    identityDefault = _state.value.tools.profiles.defaultWorkspace,
                ),
                worktree = true,
            )
                .onSuccess { sessionId ->
                    refresh()
                    _effects.trySend(SessionsEffect.OpenSession(sessionId))
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    // ---------- Workspace management (picker helper sheets) ----------

    private var workspaceSuggestJob: Job? = null

    fun openWorkspaceManage() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    workspaces = s.tools.workspaces.copy(listEditorOpen = true),
                ),
            )
        }
        loadWorkspaces()
    }

    fun closeWorkspaceManage() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    workspaces = s.tools.workspaces.copy(listEditorOpen = false),
                ),
            )
        }
        closeWorkspacePathDialog()
    }

    fun openWorkspacePathDialog() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    workspaces = s.tools.workspaces.copy(pathDialogOpen = true, suggestions = emptyList()),
                ),
            )
        }
    }

    fun closeWorkspacePathDialog() {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    workspaces = s.tools.workspaces.copy(
                        pathDialogOpen = false,
                        suggestions = emptyList(),
                        busy = false,
                    ),
                ),
            )
        }
    }

    /** Typeahead against the trusted-roots suggest endpoint, debounced. */
    fun workspacePathQuery(prefix: String) {
        workspaceSuggestJob?.cancel()
        if (prefix.isBlank()) return
        workspaceSuggestJob = viewModelScope.launch {
            delay(WORKSPACE_SUGGEST_DEBOUNCE_MS)
            workspaceRepository.suggest(prefix)
                .onSuccess { rows ->
                    _state.update { s ->
                        s.copy(tools = s.tools.copy(workspaces = s.tools.workspaces.copy(suggestions = rows)))
                    }
                }
                .onFailure {
                    _state.update { s ->
                        s.copy(tools = s.tools.copy(workspaces = s.tools.workspaces.copy(suggestions = emptyList())))
                    }
                }
        }
    }

    /**
     * Registers a typed path and retargets the next chat to it. Server
     * wording for a bad or already-saved path surfaces verbatim.
     */
    fun submitWorkspacePath(path: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        _state.update { s ->
            s.copy(tools = s.tools.copy(workspaces = s.tools.workspaces.copy(busy = true)))
        }
        viewModelScope.launch {
            workspaceRepository.add(trimmed)
                .onSuccess { bundle ->
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                workspaces = s.tools.workspaces.copy(
                                    busy = false,
                                    pathDialogOpen = false,
                                    suggestions = emptyList(),
                                    available = true,
                                    workspaces = bundle.workspaces,
                                    pendingPath = trimmed,
                                ),
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    _state.update { s ->
                        s.copy(tools = s.tools.copy(workspaces = s.tools.workspaces.copy(busy = false)))
                    }
                    _effects.trySend(SessionsEffect.Message(err.toMessage()))
                }
        }
    }

    fun renameWorkspace(path: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            workspaceRepository.rename(path, trimmed)
                .onSuccess { bundle ->
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                workspaces = s.tools.workspaces.copy(
                                    available = true,
                                    workspaces = bundle.workspaces,
                                ),
                            ),
                        )
                    }
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    /** Optimistic remove: the row leaves the list at once; the server's list wins back. */
    fun removeWorkspace(path: String) {
        _state.update { s ->
            s.copy(
                tools = s.tools.copy(
                    workspaces = s.tools.workspaces.copy(
                        workspaces = s.tools.workspaces.workspaces.filterNot { it.path == path },
                    ),
                ),
            )
        }
        viewModelScope.launch {
            workspaceRepository.remove(path)
                .onSuccess { bundle ->
                    _state.update { s ->
                        s.copy(
                            tools = s.tools.copy(
                                workspaces = s.tools.workspaces.copy(
                                    available = true,
                                    workspaces = bundle.workspaces,
                                ),
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    _effects.trySend(SessionsEffect.Message(err.toMessage()))
                    loadWorkspaces()
                }
        }
    }

    fun openProfileManager() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(profiles = s.tools.profiles.copy(managerOpen = true)))
        }
        loadProfileIdentity()
    }

    fun closeProfileManager() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(profiles = s.tools.profiles.copy(managerOpen = false)))
        }
    }

    fun openProfileCreate() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(profiles = s.tools.profiles.copy(createOpen = true)))
        }
        // The form's optional model dropdown rides the picker catalog.
        if (_state.value.picker.catalog == null) loadModels()
    }

    fun closeProfileCreate() {
        _state.update { s ->
            s.copy(tools = s.tools.copy(profiles = s.tools.profiles.copy(createOpen = false)))
        }
    }

    /** Creation runs while the form stays open; failure keeps its fields. */
    fun createProfile(request: ProfileCreateRequest) {
        viewModelScope.launch {
            profileRepository.create(request)
                .onSuccess {
                    _effects.trySend(SessionsEffect.Message("Profile \"${request.name}\" created"))
                    closeProfileCreate()
                    loadProfileIdentity()
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    fun deleteProfile(name: String) {
        viewModelScope.launch {
            profileRepository.delete(name)
                .onSuccess {
                    _effects.trySend(SessionsEffect.Message("Profile \"$name\" deleted"))
                    loadProfileIdentity()
                }
                .onFailure { _effects.trySend(SessionsEffect.Message(it.toMessage())) }
        }
    }

    // ---- voice input ----

    /** Persists the mic's mode; the attach sheet's toggle never dismisses. */
    fun setVoiceMode(mode: VoiceInputMode) {
        _state.update { it.copy(voiceMode = mode) }
        viewModelScope.launch { settings.setVoiceInputMode(mode) }
    }

    /** Starts a capture; a session creation already in flight owns the composer. */
    fun startVoiceRecording() {
        if (_state.value.voicePhase != VoicePhase.Idle) return
        voiceRecorder.start()
            .onSuccess {
                _state.update { current -> current.copy(voicePhase = VoicePhase.Recording) }
            }
            .onFailure { error ->
                _effects.trySend(SessionsEffect.Message(error.toMessage()))
            }
    }

    /**
     * Stops the capture and starts the conversation — the composer's text and
     * picks arrive with the call because on this screen that state lives in
     * the composable, not here.
     *
     * Transcribe sends the assembled dictation as the first message; voice
     * note sends the clip as an attachment and lets the message be empty.
     */
    fun stopVoiceRecording(dictationText: String, stagedUriStrings: List<String>) {
        if (_state.value.voicePhase != VoicePhase.Recording) return
        val uri = voiceRecorder.stop().getOrElse { error ->
            _state.update { it.copy(voicePhase = VoicePhase.Idle) }
            _effects.trySend(SessionsEffect.Message(error.toMessage()))
            return
        }
        when (_state.value.voiceMode) {
            VoiceInputMode.TRANSCRIBE -> {
                _state.update { it.copy(voicePhase = VoicePhase.Finishing("Transcribing…")) }
                viewModelScope.launch {
                    transcription.transcribe(uri)
                        .onSuccess { transcript ->
                            _state.update { it.copy(voicePhase = VoicePhase.Finishing("Sending…")) }
                            startChatWith(
                                assembleDictation(dictationText, transcript),
                                stagedUriStrings,
                            )
                        }
                        .onFailure { error ->
                            // Discarded by design: nothing partial is sent
                            // when the server cannot hear the clip.
                            _state.update { it.copy(voicePhase = VoicePhase.Idle) }
                            _effects.trySend(SessionsEffect.Message(error.toMessage()))
                        }
                }
            }

            VoiceInputMode.VOICE_NOTE -> {
                if (stagedUriStrings.size >= MAX_ATTACHMENTS) {
                    _state.update { it.copy(voicePhase = VoicePhase.Idle) }
                    _effects.trySend(
                        SessionsEffect.Message("Attachment limit reached — remove one and try again."),
                    )
                } else {
                    _state.update { it.copy(voicePhase = VoicePhase.Finishing("Sending…")) }
                    startChatWith(dictationText, stagedUriStrings + uri.toString())
                }
            }
        }
    }

    /** Discards the capture. Meaningful while recording; total in any state. */
    fun cancelVoiceRecording() {
        if (_state.value.voicePhase != VoicePhase.Recording) return
        voiceRecorder.cancel()
        _state.update { it.copy(voicePhase = VoicePhase.Idle) }
    }

    /**
     * The strip's pollers — plain functions on purpose. Elapsed time and
     * amplitude tick at 10 Hz, and routing them through [SessionsUiState]
     * would recompose the session list ten times a second for a waveform.
     */
    fun voiceElapsedMs(): Long = voiceRecorder.elapsedMs()

    fun voiceAmplitude(): Int = voiceRecorder.amplitude()

    override fun onCleared() {
        voiceRecorder.release()
        super.onCleared()
    }

    fun rename(row: SessionRow, title: String) {
        // Optimistic with rollback: a rename is trivially reversible, and waiting
        // for a round trip makes the drawer feel broken on a slow LAN.
        val previous = _state.value.sessions
        val previousArchived = _state.value.archivedRows
        _state.update { state ->
            state.copy(
                sessions = state.sessions.map {
                    if (it.sessionId == row.sessionId) it.copy(title = title, displayTitle = title) else it
                },
                // Archived rows are renamed too, or the action looks like a no-op
                // on a row that is on screen.
                archivedRows = state.archivedRows.map {
                    if (it.sessionId == row.sessionId) it.copy(title = title, displayTitle = title) else it
                },
            )
        }
        viewModelScope.launch {
            repository.rename(row.sessionId, title).onFailure {
                _state.update { it.copy(sessions = previous, archivedRows = previousArchived) }
                _effects.trySend(SessionsEffect.Message(it.toMessage()))
            }
        }
    }

    fun setArchived(row: SessionRow, archived: Boolean) {
        val previous = _state.value.sessions
        val previousArchived = _state.value.archivedRows
        _state.update { state ->
            if (archived) {
                // Archiving removes the row from the live list; it reappears in
                // the archived section on the next reload, so drop it here and
                // let that section own it.
                state.copy(sessions = state.sessions.filterNot { it.sessionId == row.sessionId })
            } else {
                // Restoring re-inserts the row optimistically so it does not
                // vanish from both lists for a round trip; refresh reconciles
                // the exact position.
                state.copy(
                    sessions = (state.sessions + row.copy(archived = false))
                        .distinctBy { it.sessionId }
                        .sortedWith(pinnedFirst),
                    archivedRows = state.archivedRows.filterNot { it.sessionId == row.sessionId },
                )
            }
        }
        viewModelScope.launch {
            repository.setArchived(row.sessionId, archived).onSuccess {
                // Reconcile both lists with the server rather than guessing
                // where the row landed.
                refresh()
            }.onFailure {
                _state.update { it.copy(sessions = previous, archivedRows = previousArchived) }
                _effects.trySend(SessionsEffect.Message(it.toMessage()))
            }
        }
    }

    fun delete(row: SessionRow) {
        val previous = _state.value.sessions
        val previousArchived = _state.value.archivedRows
        _state.update { state ->
            state.copy(
                sessions = state.sessions.filterNot { it.sessionId == row.sessionId },
                archivedRows = state.archivedRows.filterNot { it.sessionId == row.sessionId },
            )
        }
        viewModelScope.launch {
            repository.delete(row.sessionId).onSuccess {
                // The archived count moved; reflect it without a manual refresh.
                if (_state.value.showArchived) refresh()
            }.onFailure {
                _state.update { it.copy(sessions = previous, archivedRows = previousArchived) }
                _effects.trySend(SessionsEffect.Message(it.toMessage()))
            }
        }
    }

    fun open(row: SessionRow) {
        serverState.setActiveSession(row.sessionId)
        viewModelScope.launch {
            settings.setLastSessionId(row.sessionId)
            _effects.trySend(SessionsEffect.OpenSession(row.sessionId))
        }
    }

    /**
     * The pick a new session should ride on: the remembered default, else the
     * catalog's own default — exactly what the home chip displays.
     */
    private fun selection(): ModelSelection? = displaySelection(
        _state.value.model?.let { ModelSelection(it, _state.value.modelProvider) },
        _state.value.picker.catalog,
    )

    /** Fetches and builds the picker catalog. Failures are retried from [openPicker]. */
    fun loadModels() {
        val picker = _state.value.picker
        if (picker.isLoading || picker.catalog != null) return
        _state.update { it.copy(picker = it.picker.copy(isLoading = true, error = null)) }
        viewModelScope.launch {
            repository.models()
                .onSuccess { response ->
                    _state.update { state ->
                        state.copy(
                            picker = state.picker.copy(
                                catalog = PickerCatalogBuilder.build(response),
                                isLoading = false,
                            ),
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { state ->
                        state.copy(
                            picker = state.picker.copy(isLoading = false, error = error.toMessage()),
                        )
                    }
                }
        }
    }

    fun openPicker() {
        _state.update { it.copy(picker = it.picker.copy(open = true)) }
        loadModels()
    }

    fun closePicker() {
        _state.update { it.copy(picker = it.picker.copy(open = false)) }
    }

    /**
     * A home-composer pick is the default for new chats, not a session change:
     * there is no conversation yet, and the next created session carries it.
     */
    fun pickModel(model: String, provider: String?) {
        _state.update {
            it.copy(model = model, modelProvider = provider, picker = it.picker.copy(open = false))
        }
        viewModelScope.launch { settings.setModel(model, provider) }
    }

    private fun Throwable.toMessage(): String =
        (this as? ApiException)?.error?.userMessage() ?: (message ?: "Something went wrong.")
}

sealed interface SessionsEffect {
    data class OpenSession(val sessionId: String) : SessionsEffect

    /**
     * Open the workspace file explorer for [sessionId]. Separate from
     * [OpenSession] because the explorer is its own destination; the caller
     * routes to Files rather than to the chat.
     */
    data class OpenFiles(val sessionId: String) : SessionsEffect

    /**
     * The current session's workspace changed in place (the WebUI's Activate on an
     * open session). Nothing to navigate to — the screen the user is on is already
     * the right one, and the session it belongs to did not change — so this is a
     * signal to re-read state, not to move.
     */
    data object WorkspaceActivated : SessionsEffect

    /**
     * Open a session and immediately send [message] into it, with
     * [attachments] already uploaded and ready to ride the message.
     */
    data class OpenSessionAndSend(
        val sessionId: String,
        val message: String,
        val attachments: List<AttachmentDto> = emptyList(),
    ) : SessionsEffect

    data class Message(val text: String) : SessionsEffect

    /** Hand an exported file to the system share sheet (text/html). */
    data class ShareFile(val uri: String, val title: String) : SessionsEffect

    /** Hand a plain-text payload (a public link) to the system share sheet. */
    data class ShareText(val text: String) : SessionsEffect

    /** Put [text] on the clipboard. */
    data class CopyText(val text: String) : SessionsEffect
}

data class SessionsUiState(
    val sessions: List<SessionRow> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = false,
    /**
     * A user-initiated reload, distinct from the first paint. The rows stay on
     * screen under the pull indicator, so the list never flashes blank.
     */
    val isRefreshing: Boolean = false,
    /** Which bucket the All Sessions screen shows; Home uses its own switch. */
    val sessionFilter: SessionListFilter = SessionListFilter.ALL,
    /** True while the home composer is creating a session before navigating. */
    val isStartingChat: Boolean = false,

    // ---- projects ----
    val projects: List<ProjectDto> = emptyList(),
    /** The stored selection: null = All, "" = Unassigned, else a project id. */
    val activeProjectId: String? = null,
    val projectSheetOpen: Boolean = false,
    /** Non-null while the sheet is picking a project to move one session into. */
    val moveTargetSessionId: String? = null,
    val projectBusy: Boolean = false,

    // ---- row actions ----
    /** The session a network action is running for, so its row can show it. */
    val busySessionId: String? = null,

    // ---- archived ----
    val showArchived: Boolean = false,
    val archivedRows: List<SessionRow> = emptyList(),
    val archivedTotal: Int = 0,
    /**
     * How many archived rows the server has handed out, tracked separately from
     * [archivedRows] because dedupe makes the merged size smaller; the paging
     * offset must follow the server's count or it regresses and stalls.
     */
    val archivedFetched: Int = 0,
    val archivedLoading: Boolean = false,

    // ---- select mode ----
    val selectionMode: Boolean = false,
    val selected: Set<String> = emptySet(),
    val batchBusy: Boolean = false,
    val batchProgress: Pair<Int, Int>? = null,

    val error: String? = null,
    /** The remembered pick the home chip shows and new sessions ride on. */
    val model: String? = null,
    val modelProvider: String? = null,
    val picker: ModelPickerUiState = ModelPickerUiState(),
    /** Composer power tools: saved prompts, later profile and workspace state. */
    val tools: ComposerToolsState = ComposerToolsState(),
    /** Mic mode, mirrored from settings; the attach sheet's toggle writes it. */
    val voiceMode: VoiceInputMode = VoiceInputMode.TRANSCRIBE,
    val voicePhase: VoicePhase = VoicePhase.Idle,
) {
    /**
     * Bucket + query, shared by the All Sessions list and Home's recents.
     * Deliberately does NOT apply the project filter: that is a Sessions-screen
     * choice, and Home must not inherit it (a user who filtered to one project
     * would otherwise find Home's recents silently narrowed too).
     */
    val visible: List<SessionRow>
        get() = sessions.filterByQuery(query, sessionFilter)

    /** The All Sessions rows: [visible] narrowed to the active project filter. */
    val sessionsVisible: List<SessionRow>
        get() = visible.filter { projectFilter.matches(it) }

    /** The active project grouping, derived from the stored selection. */
    val projectFilter: ProjectFilter get() = projectFilterFor(activeProjectId)

    /** How many rows have no project, for deciding whether to offer Unassigned. */
    val unassignedCount: Int get() = sessions.count { it.projectId.isNullOrBlank() }

    /** The ids a select-all over the on-screen list would take. */
    val selectableIds: List<String> get() = sessionsVisible.map { it.sessionId }

    /** True when a non-blank query has matches in a bucket other than the shown one. */
    val searchSpansBoth: Boolean
        get() = query.isNotBlank() && when (sessionFilter) {
            SessionListFilter.ALL -> false
            SessionListFilter.CHATS -> sessions.matchesBucket(query, SessionListFilter.CLI)
            SessionListFilter.CLI -> sessions.matchesBucket(query, SessionListFilter.CHATS)
        }
}

/** Which bucket the All Sessions screen is showing. */
enum class SessionListFilter { ALL, CHATS, CLI }

/**
 * Rows matching [query], newest semantics unchanged. A blank query respects
 * [filter]; a non-blank query always spans every bucket so search never hides a
 * match behind the selected tab. Archived rows never surface.
 */
fun List<SessionRow>.filterByQuery(
    query: String,
    filter: SessionListFilter,
): List<SessionRow> {
    val live = filterNot { it.archived }
    val q = query.trim()
    if (q.isEmpty()) {
        return when (filter) {
            SessionListFilter.ALL -> live
            SessionListFilter.CHATS -> live.filter { it.source() == SessionSource.CHAT }
            SessionListFilter.CLI -> live.filter { it.source() == SessionSource.CLI }
        }
    }
    return live.filter { it.matchesText(q) }
}

/**
 * Whether a bucket holds a [query]-match. This is the bucket-restricted probe
 * the auto-switch and the "more results in" hint need: [filterByQuery] spans
 * every bucket for a non-blank query on purpose, so it cannot answer
 * "does THIS bucket match?".
 */
fun List<SessionRow>.matchesBucket(query: String, filter: SessionListFilter): Boolean {
    val q = query.trim()
    return filterNot { it.archived }.any {
        when (filter) {
            SessionListFilter.ALL -> if (q.isEmpty()) true else it.matchesText(q)
            SessionListFilter.CHATS ->
                it.source() == SessionSource.CHAT && (q.isEmpty() || it.matchesText(q))
            SessionListFilter.CLI ->
                it.source() == SessionSource.CLI && (q.isEmpty() || it.matchesText(q))
        }
    }
}

private fun SessionRow.matchesText(query: String): Boolean =
    label.contains(query, ignoreCase = true) ||
        workspace?.contains(query, ignoreCase = true) == true

package com.dipandhali.hermesnative.ui.panels.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dipandhali.hermesnative.core.error.userMessage
import com.dipandhali.hermesnative.core.model.CheckpointDto
import com.dipandhali.hermesnative.core.model.RollbackDiffResponse
import com.dipandhali.hermesnative.core.model.WorkspaceDto
import com.dipandhali.hermesnative.core.net.ApiException
import com.dipandhali.hermesnative.data.settings.ViewMode
import com.dipandhali.hermesnative.data.settings.ViewModeStore
import com.dipandhali.hermesnative.data.workspace.CheckpointRepository
import com.dipandhali.hermesnative.data.workspace.WorkspaceRepository
import com.dipandhali.hermesnative.domain.composer.WORKSPACE_SUGGEST_DEBOUNCE_MS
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
 * The Spaces panel: the workspace registry, a space's detail, and its checkpoints.
 *
 * One view model because these are one workflow over the same object — the list
 * opens a detail, the detail loads checkpoints, a checkpoint opens a diff. Split
 * across three owners, "which space is selected" would have to be kept in sync in
 * three places.
 */
@HiltViewModel
class SpacesViewModel @Inject constructor(
    private val workspaces: WorkspaceRepository,
    private val checkpoints: CheckpointRepository,
    private val viewModeStore: ViewModeStore,
) : ViewModel() {

    private val _state = MutableStateFlow(SpacesUiState())
    val state: StateFlow<SpacesUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var detailJob: Job? = null
    private var diffJob: Job? = null
    private var suggestJob: Job? = null

    init {
        // The remembered list/grid choice is a preference, not screen state, so it
        // is collected rather than toggled locally and written back on change.
        viewModelScope.launch {
            viewModeStore.spacesViewMode.collect { mode ->
                _state.update { it.copy(viewMode = mode) }
            }
        }
    }

    /** Flips the list/grid choice and remembers it. */
    fun toggleViewMode() {
        val next = if (_state.value.viewMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID
        _state.update { it.copy(viewMode = next) }
        viewModelScope.launch { viewModeStore.setSpacesViewMode(next) }
    }

    /** Refetches the registry. A forced load cancels one in flight so a stale list cannot win. */
    fun load(force: Boolean = false) {
        if (_state.value.isLoading && !force) return
        loadJob?.cancel()
        _state.update { it.copy(isLoading = true, error = null, unavailable = null) }
        loadJob = viewModelScope.launch {
            workspaces.list().fold(
                onSuccess = { body ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            spaces = body.workspaces,
                            last = body.last,
                            unavailable = if (body.workspaces.isEmpty()) {
                                "No spaces are configured on this server."
                            } else {
                                null
                            },
                        )
                    }
                    // Keep an open detail in sync with a refreshed list.
                    _state.value.selectedPath?.let { path ->
                        _state.value.spaces.firstOrNull { it.path == path }
                            ?.let { space -> _state.update { s -> s.copy(detail = space) } }
                    }
                },
                onFailure = ::fail,
            )
        }
    }

    fun openDetail(space: WorkspaceDto) {
        val path = space.path ?: return
        _state.update {
            it.copy(
                detail = space,
                selectedPath = path,
                checkpoints = emptyList(),
                checkpointsError = null,
                isCheckpointsLoading = true,
                diff = null,
                diffError = null,
                restoreConfirmFor = null,
            )
        }
        loadCheckpoints(path)
    }

    fun closeDetail() {
        detailJob?.cancel()
        _state.update {
            it.copy(
                detail = null,
                selectedPath = null,
                checkpoints = emptyList(),
                checkpointsError = null,
                isCheckpointsLoading = false,
                diff = null,
                diffError = null,
                restoreConfirmFor = null,
                // Renaming started from the sheet lives in the sheet's header.
                // Dismissing it without confirming must cancel the edit, not
                // leave the list row behind it stuck as a text field.
                renameFor = null,
                renameError = null,
            )
        }
    }

    fun loadCheckpoints(workspace: String? = _state.value.selectedPath) {
        val target = workspace ?: return
        detailJob?.cancel()
        _state.update { it.copy(isCheckpointsLoading = true, checkpointsError = null) }
        detailJob = viewModelScope.launch {
            checkpoints.list(target).fold(
                onSuccess = { body ->
                    // A detail closed mid-flight must not repopulate the list.
                    if (_state.value.selectedPath == target) {
                        _state.update {
                            it.copy(isCheckpointsLoading = false, checkpoints = body.checkpoints)
                        }
                    }
                },
                onFailure = { throwable ->
                    if (_state.value.selectedPath == target) {
                        _state.update {
                            it.copy(
                                isCheckpointsLoading = false,
                                checkpointsError = messageFor(throwable),
                            )
                        }
                    }
                },
            )
        }
    }

    fun viewDiff(checkpoint: CheckpointDto) {
        val workspace = _state.value.selectedPath ?: return
        val handle = checkpoint.handle.takeIf { it.isNotBlank() } ?: return
        diffJob?.cancel()
        _state.update {
            it.copy(
                diff = null,
                diffError = null,
                isDiffLoading = true,
                diffCheckpoint = checkpoint,
            )
        }
        diffJob = viewModelScope.launch {
            checkpoints.diff(workspace, handle).fold(
                onSuccess = { body ->
                    _state.update { it.copy(isDiffLoading = false, diff = body) }
                },
                onFailure = { throwable ->
                    _state.update {
                        it.copy(isDiffLoading = false, diffError = messageFor(throwable))
                    }
                },
            )
        }
    }

    fun closeDiff() {
        diffJob?.cancel()
        _state.update {
            it.copy(diff = null, diffError = null, isDiffLoading = false, diffCheckpoint = null)
        }
    }

    /** Asks to restore; the confirmation is a separate step because it overwrites files. */
    fun askRestore(checkpoint: CheckpointDto) {
        _state.update { it.copy(restoreConfirmFor = checkpoint) }
    }

    fun cancelRestore() {
        _state.update { it.copy(restoreConfirmFor = null) }
    }

    fun confirmRestore() {
        val checkpoint = _state.value.restoreConfirmFor ?: return
        val workspace = _state.value.selectedPath ?: return
        val handle = checkpoint.handle.takeIf { it.isNotBlank() } ?: return
        _state.update { it.copy(restoreConfirmFor = null, isRestoring = true) }
        viewModelScope.launch {
            checkpoints.restore(workspace, handle).fold(
                onSuccess = { body ->
                    _state.update {
                        it.copy(
                            isRestoring = false,
                            toast = restoreSummary(body.ok, body.filesRestoredCount, body.errors.size),
                        )
                    }
                    // The working tree changed under us; the checkpoint list and
                    // any open diff are now stale.
                    loadCheckpoints(workspace)
                },
                onFailure = { throwable ->
                    _state.update {
                        it.copy(isRestoring = false, toast = messageFor(throwable))
                    }
                },
            )
        }
    }

    /**
     * Commits a drag: moves the row and persists the new order.
     *
     * The list is reordered in state immediately so the drag settles where it was
     * dropped, then the server's echo — which is authoritative and may append rows
     * it was not told about — replaces it.
     */
    fun move(from: Int, to: Int) {
        val current = _state.value.spaces
        if (from !in current.indices || to !in current.indices || from == to) return
        val reordered = reorderPaths(orderedPaths(current), from, to)
        // Apply locally against the full row list so rows without a path keep their
        // place rather than being silently dropped from the visible list.
        val movedRows = moveRow(current, from, to)
        _state.update { it.copy(spaces = movedRows, isReordering = true) }
        viewModelScope.launch {
            workspaces.reorder(reordered).fold(
                onSuccess = { body ->
                    _state.update { it.copy(isReordering = false, spaces = body.workspaces) }
                },
                onFailure = { throwable ->
                    // Revert to the server's truth rather than leaving a lie on screen.
                    _state.update { it.copy(isReordering = false, toast = messageFor(throwable)) }
                    load(force = true)
                },
            )
        }
    }

    fun openAdd() {
        _state.update { it.copy(addOpen = true, addError = null, suggestions = emptyList()) }
    }

    fun closeAdd() {
        suggestJob?.cancel()
        _state.update { it.copy(addOpen = false, addError = null, suggestions = emptyList()) }
    }

    /**
     * Typeahead for the path field, straight from the server's trusted-roots
     * suggest endpoint and debounced so a fast typist makes one request, not one
     * per keystroke. The same endpoint the picker's path sheet uses, so both
     * fields offer the same paths.
     *
     * A blank prefix clears the list without a round trip; a failed lookup clears
     * it too, since a stale suggestion under new text would be worse than none.
     */
    fun suggestPaths(prefix: String) {
        suggestJob?.cancel()
        val trimmed = prefix.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestJob = viewModelScope.launch {
            delay(WORKSPACE_SUGGEST_DEBOUNCE_MS)
            workspaces.suggest(trimmed).fold(
                onSuccess = { rows ->
                    // Ignore a response whose prefix no longer matches what was
                    // asked: the job was cancelled on a newer keystroke, but a
                    // request already in flight can still land.
                    _state.update { it.copy(suggestions = rows) }
                },
                onFailure = { _state.update { it.copy(suggestions = emptyList()) } },
            )
        }
    }

    fun add(path: String, name: String, create: Boolean) {
        val trimmedPath = path.trim()
        if (trimmedPath.isEmpty()) {
            _state.update { it.copy(addError = "A path is required.") }
            return
        }
        _state.update { it.copy(isSaving = true, addError = null) }
        viewModelScope.launch {
            workspaces.add(
                path = trimmedPath,
                name = name.trim().takeIf { it.isNotEmpty() },
                create = create,
            ).fold(
                onSuccess = { body ->
                    _state.update {
                        it.copy(
                            isSaving = false,
                            addOpen = false,
                            spaces = body.workspaces,
                            suggestions = emptyList(),
                        )
                    }
                },
                onFailure = { throwable ->
                    _state.update { it.copy(isSaving = false, addError = messageFor(throwable)) }
                },
            )
        }
    }

    fun rename(path: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(renameError = "A name is required.") }
            return
        }
        _state.update { it.copy(isSaving = true, renameError = null) }
        viewModelScope.launch {
            workspaces.rename(path, trimmed).fold(
                onSuccess = { body ->
                    _state.update { s ->
                        s.copy(
                            isSaving = false,
                            // Clearing `renameFor` is what closes the inline field:
                            // the row keys its edit mode off it, so leaving it set
                            // would keep the field open over the new name.
                            renameFor = null,
                            renameError = null,
                            spaces = body.workspaces,
                            detail = body.workspaces.firstOrNull { it.path == path } ?: s.detail,
                        )
                    }
                },
                onFailure = { throwable ->
                    _state.update { it.copy(isSaving = false, renameError = messageFor(throwable)) }
                },
            )
        }
    }

    fun openRename(space: WorkspaceDto) {
        _state.update {
            it.copy(renameFor = space, renameError = null)
        }
    }

    fun closeRename() {
        _state.update { it.copy(renameFor = null, renameError = null) }
    }

    fun remove(space: WorkspaceDto) {
        val path = space.path ?: return
        _state.update { it.copy(isSaving = true, removeConfirmFor = null) }
        viewModelScope.launch {
            workspaces.remove(path).fold(
                onSuccess = { body ->
                    _state.update { s ->
                        s.copy(
                            isSaving = false,
                            spaces = body.workspaces,
                            detail = if (s.selectedPath == path) null else s.detail,
                            selectedPath = if (s.selectedPath == path) null else s.selectedPath,
                        )
                    }
                },
                onFailure = { throwable ->
                    _state.update { it.copy(isSaving = false, toast = messageFor(throwable)) }
                },
            )
        }
    }

    fun askRemove(space: WorkspaceDto) {
        _state.update { it.copy(removeConfirmFor = space) }
    }

    fun cancelRemove() {
        _state.update { it.copy(removeConfirmFor = null) }
    }

    fun consumeToast() {
        _state.update { it.copy(toast = null) }
    }

    private fun fail(throwable: Throwable) {
        _state.update {
            it.copy(isLoading = false, error = messageFor(throwable))
        }
    }

    private fun messageFor(throwable: Throwable): String =
        (throwable as? ApiException)?.error?.userMessage()
            ?: throwable.message
            ?: "Something went wrong."
}

/** The list-level move that keeps row identity (path-less rows included). */
internal fun moveRow(rows: List<WorkspaceDto>, from: Int, to: Int): List<WorkspaceDto> {
    if (from !in rows.indices || to !in rows.indices || from == to) return rows
    val mutable = rows.toMutableList()
    val moved = mutable.removeAt(from)
    mutable.add(to, moved)
    return mutable
}

data class SpacesUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val unavailable: String? = null,
    val spaces: List<WorkspaceDto> = emptyList(),
    /** The profile's last-used workspace — the default the screen marks active. */
    val last: String? = null,
    val isReordering: Boolean = false,
    /** Rows or a grid of cards; remembered per screen in [ViewModeStore]. */
    val viewMode: ViewMode = ViewMode.LIST,

    // Detail
    val detail: WorkspaceDto? = null,
    val selectedPath: String? = null,
    val checkpoints: List<CheckpointDto> = emptyList(),
    val isCheckpointsLoading: Boolean = false,
    val checkpointsError: String? = null,

    // Diff
    val diffCheckpoint: CheckpointDto? = null,
    val diff: RollbackDiffResponse? = null,
    val isDiffLoading: Boolean = false,
    val diffError: String? = null,

    // Restore
    val restoreConfirmFor: CheckpointDto? = null,
    val isRestoring: Boolean = false,

    // Add / rename / remove
    val addOpen: Boolean = false,
    val addError: String? = null,
    /** Trusted-roots path suggestions for the add sheet's path field. */
    val suggestions: List<String> = emptyList(),
    /** The space being renamed inline in its row, or null when none is. */
    val renameFor: WorkspaceDto? = null,
    val renameError: String? = null,
    val removeConfirmFor: WorkspaceDto? = null,
    val isSaving: Boolean = false,

    val toast: String? = null,
) {
    val isEmpty: Boolean get() = !isLoading && error == null && spaces.isEmpty()
}

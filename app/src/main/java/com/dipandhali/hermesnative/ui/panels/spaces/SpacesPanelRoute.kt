package com.dipandhali.hermesnative.ui.panels.spaces

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dipandhali.hermesnative.ui.chat.components.WorkspacePicker
import com.dipandhali.hermesnative.ui.sessions.SessionsViewModel

/**
 * The Spaces route: the Spaces screen plus the workspace picker it opens from its
 * top bar.
 *
 * The picker belongs to the route rather than to [SpacesScreen] because it needs
 * the sessions view model's workspace registry — the same one home and chat use —
 * and the Spaces screen has no business owning the next-chat workspace target. On
 * this route the pick is "the space the next conversation uses", which is exactly
 * what the sessions view model already tracks in `pendingPath`.
 */
@Composable
fun SpacesPanelRoute(
    onBack: () -> Unit,
    spacesViewModel: SpacesViewModel = hiltViewModel(),
    sessionsViewModel: SessionsViewModel = hiltViewModel(),
) {
    SpacesScreen(
        onBack = onBack,
        onOpenPicker = sessionsViewModel::openWorkspacePicker,
        viewModel = spacesViewModel,
    )

    val sessionsState by sessionsViewModel.state.collectAsStateWithLifecycle()
    val workspaces = sessionsState.tools.workspaces
    if (workspaces.pickerOpen) {
        val presentation by sessionsViewModel.pickerPresentation.collectAsStateWithLifecycle()
        WorkspacePicker(
            presentation = presentation,
            title = "Default workspace",
            state = workspaces,
            highlightPath = workspaces.pendingPath,
            onPick = sessionsViewModel::pickWorkspace,
            onWorktree = sessionsViewModel::startWorktreeChat,
            onPathAdd = sessionsViewModel::openWorkspacePathDialog,
            onManage = sessionsViewModel::openWorkspaceManage,
            onBrowseFiles = null,
            onRetry = sessionsViewModel::retryWorkspaces,
            onDismiss = sessionsViewModel::closeWorkspacePicker,
        )
    }
}

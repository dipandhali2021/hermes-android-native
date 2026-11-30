package com.dipandhali.hermesnative.ui.panels.spaces

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dipandhali.hermesnative.ui.sessions.SessionsEffect
import com.dipandhali.hermesnative.ui.sessions.SessionsViewModel

/**
 * The Spaces route: the Spaces screen and the two actions that leave it.
 *
 * It owns the sessions view model because both actions are session operations —
 * "use as current" switches the current session's workspace (creating one when
 * there is none), and "browse files" opens the explorer on a session in that
 * space. The Spaces screen itself owns no chat state.
 *
 * The active marker is the current session's workspace, else the profile's
 * last-used one, resolved by the view model — the same thing the WebUI derives
 * from its live session.
 */
@Composable
fun SpacesPanelRoute(
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenFiles: (String) -> Unit,
    spacesViewModel: SpacesViewModel = hiltViewModel(),
    sessionsViewModel: SessionsViewModel = hiltViewModel(),
) {
    val activePath by sessionsViewModel.activeWorkspacePath.collectAsStateWithLifecycle()

    // Both actions end in a navigation the screen cannot perform itself: use-as-
    // current lands on the chat, browse-files on the explorer. The view model
    // emits the resolved session id and this route turns it into a route.
    LaunchedEffect(Unit) {
        sessionsViewModel.effects.collect { effect ->
            when (effect) {
                is SessionsEffect.OpenFiles -> onOpenFiles(effect.sessionId)
                is SessionsEffect.OpenSession -> onOpenSession(effect.sessionId)
                else -> Unit
            }
        }
    }

    SpacesScreen(
        onBack = onBack,
        onOpenFiles = { path -> sessionsViewModel.openFilesExplorer(targetWorkspace = path) },
        onUseAsCurrent = sessionsViewModel::activateWorkspace,
        activePath = activePath,
        viewModel = spacesViewModel,
    )
}

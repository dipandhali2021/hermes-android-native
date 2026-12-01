package com.dipandhali.hermesnative.ui.nav

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dipandhali.hermesnative.core.model.AttachmentDto
import com.dipandhali.hermesnative.ui.chat.ChatScreen
import com.dipandhali.hermesnative.ui.connect.ConnectScreen
import com.dipandhali.hermesnative.ui.files.ExplorerOverlay
import com.dipandhali.hermesnative.ui.files.FilePreviewScreen
import com.dipandhali.hermesnative.ui.files.FilesScreen
import com.dipandhali.hermesnative.ui.files.FilesViewModel
import com.dipandhali.hermesnative.ui.files.isOverlay
import com.dipandhali.hermesnative.ui.panels.PanelKind
import com.dipandhali.hermesnative.ui.panels.PanelScreen
import com.dipandhali.hermesnative.ui.panels.scheduled.ScheduledJobsScreen
import com.dipandhali.hermesnative.ui.panels.spaces.SpacesPanelRoute
import com.dipandhali.hermesnative.ui.home.HomeScreen
import com.dipandhali.hermesnative.ui.kanban.KanbanBoardScreen
import com.dipandhali.hermesnative.ui.kanban.KanbanBoardsScreen
import com.dipandhali.hermesnative.ui.kanban.KanbanDetailScreen
import com.dipandhali.hermesnative.ui.kanban.KanbanEditorScreen
import com.dipandhali.hermesnative.ui.kanban.KanbanLogScreen
import com.dipandhali.hermesnative.ui.sessions.SessionsListScreen
import com.dipandhali.hermesnative.ui.settings.SettingsScreen
import com.dipandhali.hermesnative.ui.theme.HermesMotion
import com.dipandhali.hermesnative.ui.theme.HermesNativeTheme
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Encodes the attachment list a seeded chat route carries. */
private val routeJson = Json { explicitNulls = false }

object Routes {
    const val CONNECT = "connect"

    /** The default screen: composer plus the five most recent conversations. */
    const val HOME = "home"

    /** The full session list, pushed from home. */
    const val SESSIONS = "sessions"
    const val SETTINGS = "settings"

    /** Panel routes double as the FAB-menu destination, one per panel kind. */
    const val PANEL = "panel"
    fun panel(kind: PanelKind): String = "$PANEL/${kind.name}"

    /** The full-screen board. The ViewModel owns the remembered board slug. */
    const val KANBAN = "kanban"

    /** One task, with the board and event cursor it was opened against. */
    const val KANBAN_TASK = "kanban/task"
    fun kanbanTask(taskId: String, board: String, cursor: Long): String =
        "$KANBAN_TASK/${Uri.encode(taskId)}?board=${Uri.encode(board)}&cursor=$cursor"

    /** The task-level worker log, pinned to the same board as the detail. */
    fun kanbanLog(taskId: String, board: String): String =
        "$KANBAN_TASK/${Uri.encode(taskId)}/log?board=${Uri.encode(board)}"

    /** Create a task; the board and starting column ride in the query. */
    const val KANBAN_NEW = "kanban/new"
    fun kanbanNew(board: String, status: String): String =
        "$KANBAN_NEW?board=${Uri.encode(board)}&status=${Uri.encode(status)}"

    /** Edit a task without making status editable. */
    fun kanbanEdit(taskId: String, board: String): String =
        "$KANBAN_TASK/${Uri.encode(taskId)}/edit?board=${Uri.encode(board)}"

    /** Board management lives outside the board-scoped task routes. */
    const val KANBAN_BOARD_NEW = "kanban/board/new"
    fun kanbanBoardSettings(slug: String): String =
        "kanban/board/${Uri.encode(slug)}/settings"

    const val CHAT = "chat"

    /**
     * A chat route carrying an optional first message and its attachments.
     *
     * The message rides in the route because the home composer has to create the
     * session before it can hand the text over, and sending it from home would
     * leave the user watching a run they cannot see. The message is URL-encoded
     * because it is arbitrary user text and can contain `/`, which would
     * otherwise split the path. Attachments ride as a JSON array — they were
     * uploaded during creation and are small value objects.
     */
    fun chat(
        sessionId: String,
        initialMessage: String? = null,
        attachments: List<AttachmentDto> = emptyList(),
    ): String {
        val base = "$CHAT/${java.net.URLEncoder.encode(sessionId, "UTF-8")}"
        val params = mutableListOf<String>()
        if (!initialMessage.isNullOrBlank()) {
            params += "message=${java.net.URLEncoder.encode(initialMessage, "UTF-8")}"
        }
        if (attachments.isNotEmpty()) {
            val encoded = routeJson.encodeToString(ListSerializer(AttachmentDto.serializer()), attachments)
            params += "attachments=${java.net.URLEncoder.encode(encoded, "UTF-8")}"
        }
        return if (params.isEmpty()) base else "$base?${params.joinToString("&")}"
    }

    /**
     * A chat opened as the REPLACEMENT for a mid-chat profile switch: same
     * chat route with a one-shot banner that shows in the new conversation,
     * plus a distinct arg so the destination is the composable decision.
     */
    fun chatSwitched(sessionId: String, profileName: String): String {
        val base = "$CHAT/${java.net.URLEncoder.encode(sessionId, "UTF-8")}"
        return "$base?switched=${java.net.URLEncoder.encode(
            "Switched to $profileName — new conversation",
            "UTF-8",
        )}"
    }

    /** The workspace Files panel for one session. */
    const val FILES = "files"
    fun files(sessionId: String): String = "$FILES/${Uri.encode(sessionId)}"

    const val FILE_PREVIEW = "file_preview"

    /**
     * `Uri.encode`, not `URLEncoder`: the route string is parsed as a URI and
     * Navigation decodes the arguments itself (`NavUriUtils` for path
     * segments, `Uri.getQueryParameters` for query values), so form
     * encoding's `+` for a space would arrive as a literal plus.
     */
    fun filePreview(sessionId: String, path: String): String =
        "$FILE_PREVIEW/${Uri.encode(sessionId)}?path=${Uri.encode(path)}"
}

/**
 * App shell: theme, navigation, and the sessions home screen as the default.
 *
 * There is no drawer and no rail — the sessions list owns the default screen, and
 * the nine side panels are reached from a FAB menu. The desktop rail exists
 * because a wide window has room for a permanent column of icons; a phone does
 * not, and a 300dp drawer showing the same list the user is about to open costs a
 * tap and buys nothing.
 *
 * Every panel is a real navigation destination rather than an overlay, so the
 * system back gesture does the expected thing on all nine without any custom
 * handling.
 */
@Composable
fun HermesRoot(viewModel: RootViewModel = hiltViewModel()) {
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val startRoute by viewModel.startRoute.collectAsStateWithLifecycle()

    HermesNativeTheme(
        themeMode = theme.mode,
        dynamicColor = theme.dynamicColor,
    ) {
        when (val route = startRoute) {
            null -> StartUpPlaceholder()
            else -> HermesNavHost(startDestination = route)
        }
    }
}

private fun kanbanSharedAxisEnter(rise: Int): EnterTransition =
    fadeIn(animationSpec = HermesMotion.effects()) +
        scaleIn(
            animationSpec = HermesMotion.spatial(),
            initialScale = 0.98f,
        ) +
        slideInVertically(animationSpec = HermesMotion.spatial()) { rise }

private fun kanbanFade(): ExitTransition =
    fadeOut(animationSpec = HermesMotion.effects())

private fun kanbanFromStartEnter(): EnterTransition =
    slideInHorizontally(animationSpec = HermesMotion.spatial()) { it } +
        fadeIn(animationSpec = HermesMotion.effects())

private fun kanbanToStartExit(): ExitTransition =
    slideOutHorizontally(animationSpec = HermesMotion.spatial()) { it } +
        fadeOut(animationSpec = HermesMotion.effects())

private fun kanbanFromBottomEnter(): EnterTransition =
    slideInVertically(animationSpec = HermesMotion.spatial()) { it } +
        fadeIn(animationSpec = HermesMotion.effects())

private fun kanbanToBottomExit(): ExitTransition =
    slideOutVertically(animationSpec = HermesMotion.spatial()) { it } +
        fadeOut(animationSpec = HermesMotion.effects())

@Composable
private fun HermesNavHost(startDestination: String) {
    val navController = rememberNavController()
    val rise = with(LocalDensity.current) { 8.dp.roundToPx() }

    // The explorer's presentation decides whether opening it pushes a route (a
    // page, which replaces the screen) or draws an overlay over the screen the
    // user is on (a sheet or a side sheet). The overlay lives here, wrapped
    // around the whole graph, so its scrim covers the current screen and the
    // panel slides over that screen rather than over an empty destination.
    val explorerViewModel: FilesViewModel = hiltViewModel()
    val explorerPresentation by explorerViewModel.explorerPresentation.collectAsStateWithLifecycle()
    var overlaySessionId by remember { mutableStateOf<String?>(null) }

    fun openFiles(sessionId: String) {
        if (explorerPresentation.isOverlay()) {
            overlaySessionId = sessionId
        } else {
            navController.navigate(Routes.files(sessionId))
        }
    }

    Box(Modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.fillMaxSize(),
    ) {
        composable(Routes.CONNECT) {
            ConnectScreen(
                onConnected = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.CONNECT) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onOpenSession = { sessionId -> navController.navigate(Routes.chat(sessionId)) },
                onOpenSessionAndSend = { sessionId, message, attachments ->
                    navController.navigate(Routes.chat(sessionId, message, attachments))
                },
                onOpenFiles = ::openFiles,
                onSeeAllSessions = { navController.navigate(Routes.SESSIONS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenPanel = { kind -> navController.navigate(Routes.panel(kind)) },
            )
        }

        composable(
            route = Routes.KANBAN,
            enterTransition = { fadeIn(animationSpec = HermesMotion.effects()) },
            exitTransition = { kanbanFade() },
            popEnterTransition = { fadeIn(animationSpec = HermesMotion.effects()) },
            popExitTransition = { kanbanFade() },
        ) {
            KanbanBoardScreen(
                onBack = { navController.popBackStack() },
                onOpenTask = { taskId, board, cursor ->
                    navController.navigate(Routes.kanbanTask(taskId, board, cursor))
                },
                onOpenConnect = {
                    navController.navigate(Routes.CONNECT) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onCreateTask = { board, status ->
                    navController.navigate(Routes.kanbanNew(board, status))
                },
                onOpenNewBoard = {
                    navController.navigate(Routes.KANBAN_BOARD_NEW)
                },
                onOpenBoardSettings = { board ->
                    navController.navigate(Routes.kanbanBoardSettings(board.slug))
                },
            )
        }

        composable(Routes.KANBAN_BOARD_NEW) {
            KanbanBoardsScreen(
                onClose = { navController.popBackStack() },
                onDone = {
                    if (!navController.popBackStack(Routes.KANBAN, inclusive = false)) {
                        navController.popBackStack()
                    }
                },
                onOpenConnect = {
                    navController.navigate(Routes.CONNECT) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = "kanban/board/{slug}/settings",
            arguments = listOf(
                navArgument("slug") { type = NavType.StringType },
            ),
        ) {
            KanbanBoardsScreen(
                onClose = { navController.popBackStack() },
                onDone = {
                    if (!navController.popBackStack(Routes.KANBAN, inclusive = false)) {
                        navController.popBackStack()
                    }
                },
                onOpenConnect = {
                    navController.navigate(Routes.CONNECT) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = "${Routes.KANBAN_TASK}/{taskId}?board={board}&cursor={cursor}",
            arguments = listOf(
                navArgument("taskId") { type = NavType.StringType },
                navArgument("board") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("cursor") {
                    type = NavType.LongType
                    defaultValue = 0L
                },
            ),
            enterTransition = { kanbanSharedAxisEnter(rise) },
            exitTransition = { kanbanFade() },
            popEnterTransition = { kanbanSharedAxisEnter(rise) },
            popExitTransition = { kanbanFade() },
        ) { entry ->
            KanbanDetailScreen(
                boardSlug = entry.arguments?.getString("board").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenTask = { taskId, board, cursor ->
                    navController.navigate(Routes.kanbanTask(taskId, board, cursor))
                },
                onOpenConnect = {
                    navController.navigate(Routes.CONNECT) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onOpenLog = { taskId, board ->
                    navController.navigate(Routes.kanbanLog(taskId, board))
                },
                onEdit = { taskId, board ->
                    navController.navigate(Routes.kanbanEdit(taskId, board))
                },
            )
        }

        composable(
            route = "${Routes.KANBAN_NEW}?board={board}&status={status}",
            arguments = listOf(
                navArgument("board") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("status") {
                    type = NavType.StringType
                    defaultValue = "ready"
                },
            ),
            enterTransition = { kanbanFromBottomEnter() },
            exitTransition = { kanbanToBottomExit() },
            popEnterTransition = { kanbanFromBottomEnter() },
            popExitTransition = { kanbanToBottomExit() },
        ) {
            KanbanEditorScreen(
                onClose = { navController.popBackStack() },
                onCreated = { taskId, actualStatus, requestedStatus, followUpError ->
                    val board = navController.previousBackStackEntry
                    if (board?.destination?.route == Routes.KANBAN) {
                        board.savedStateHandle["created_task_id"] = taskId
                        board.savedStateHandle["created_task_status"] = actualStatus
                        board.savedStateHandle["created_requested_status"] = requestedStatus
                        board.savedStateHandle["created_unreadable"] = taskId == null
                        board.savedStateHandle["created_follow_up_error"] = followUpError
                    }
                    if (!navController.popBackStack(Routes.KANBAN, inclusive = false)) {
                        navController.popBackStack()
                    }
                },
                onSaved = { navController.popBackStack() },
                onOpenConnect = {
                    navController.navigate(Routes.CONNECT) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = "${Routes.KANBAN_TASK}/{taskId}/edit?board={board}",
            arguments = listOf(
                navArgument("taskId") { type = NavType.StringType },
                navArgument("board") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
            enterTransition = { kanbanFromStartEnter() },
            exitTransition = { kanbanToStartExit() },
            popEnterTransition = { kanbanFromStartEnter() },
            popExitTransition = { kanbanToStartExit() },
        ) {
            KanbanEditorScreen(
                onClose = { navController.popBackStack() },
                onCreated = { _, _, _, _ -> navController.popBackStack() },
                onSaved = { navController.popBackStack() },
                onOpenConnect = {
                    navController.navigate(Routes.CONNECT) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = "${Routes.KANBAN_TASK}/{taskId}/log?board={board}",
            arguments = listOf(
                navArgument("taskId") { type = NavType.StringType },
                navArgument("board") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
            enterTransition = { kanbanFromStartEnter() },
            exitTransition = { kanbanToStartExit() },
            popEnterTransition = { kanbanFromStartEnter() },
            popExitTransition = { kanbanToStartExit() },
        ) {
            KanbanLogScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.SESSIONS) {
            SessionsListScreen(
                onOpenSession = { sessionId -> navController.navigate(Routes.chat(sessionId)) },
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(
            route = "${Routes.CHAT}/{sessionId}?message={message}&attachments={attachments}&switched={switched}",
            arguments = listOf(
                navArgument("sessionId") { type = NavType.StringType },
                navArgument("message") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("attachments") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("switched") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val sessionId = entry.arguments?.getString("sessionId")
            val message = entry.arguments?.getString("message")
            // Decoding is best-effort: the seed's attachments are a convenience,
            // and a route that cannot parse them still opens the conversation.
            val attachments = remember(entry) {
                entry.arguments?.getString("attachments")
                    ?.let { raw ->
                        runCatching {
                            routeJson.decodeFromString(
                                ListSerializer(AttachmentDto.serializer()),
                                raw,
                            )
                        }.getOrNull()
                    }
                    .orEmpty()
            }
            ChatScreen(
                sessionId = sessionId,
                initialMessage = message,
                initialAttachments = attachments,
                switchedNotice = entry.arguments?.getString("switched"),
                // The hamburger is gone: this is a home button, and it goes back to
                // the default screen rather than opening a drawer.
                onGoHome = {
                    navController.navigate(Routes.HOME) {
                        // One home in the stack, not a growing pile of them.
                        popUpTo(Routes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onSwitchSession = { newId, profileName ->
                    // REPLACE this chat on the stack: back must not reopen a
                    // conversation the new profile cannot read.
                    val currentId = navController.currentBackStackEntry?.destination?.id
                    navController.navigate(Routes.chatSwitched(newId, profileName)) {
                        if (currentId != null) {
                            popUpTo(currentId) { inclusive = true }
                        }
                    }
                },
                onOpenNewSession = { newId ->
                    // A worktree chat is a NEW conversation: pushed, so back
                    // returns to the chat it was started from.
                    navController.navigate(Routes.chat(newId))
                },
                onOpenFiles = { openFiles(sessionId.orEmpty()) },
                onOpenAttachment = { name ->
                    // Only a real conversation can resolve attachment bytes:
                    // its id is what the raw file route demands.
                    sessionId?.let { navController.navigate(Routes.filePreview(it, name)) }
                },
            )
        }

        composable(
            route = "${Routes.PANEL}/{kind}",
            arguments = listOf(navArgument("kind") { type = NavType.StringType }),
        ) { entry ->
            val kind = entry.arguments?.getString("kind")
                ?.let { runCatching { PanelKind.valueOf(it) }.getOrNull() }
                ?: PanelKind.SKILLS
            if (kind == PanelKind.KANBAN) {
                KanbanBoardScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTask = { taskId, board, cursor ->
                        navController.navigate(Routes.kanbanTask(taskId, board, cursor))
                    },
                    onOpenConnect = {
                        navController.navigate(Routes.CONNECT) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onCreateTask = { board, status ->
                        navController.navigate(Routes.kanbanNew(board, status))
                    },
                    onOpenNewBoard = {
                        navController.navigate(Routes.KANBAN_BOARD_NEW)
                    },
                    onOpenBoardSettings = { board ->
                        navController.navigate(Routes.kanbanBoardSettings(board.slug))
                    },
                )
            } else if (kind == PanelKind.TASKS) {
                ScheduledJobsScreen(onBack = { navController.popBackStack() })
            } else if (kind == PanelKind.SPACES) {
                SpacesPanelRoute(
                    onBack = { navController.popBackStack() },
                    onOpenSession = { sessionId -> navController.navigate(Routes.chat(sessionId)) },
                    onOpenFiles = ::openFiles,
                )
            } else {
                PanelScreen(kind = kind, onBack = { navController.popBackStack() })
            }
        }

        composable(
            route = "${Routes.FILES}/{sessionId}",
            arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
        ) { entry ->
            // Reached only for the full-page presentation; the sheet and drawer
            // render as an overlay in this host instead of pushing this route.
            val sessionId = entry.arguments?.getString("sessionId").orEmpty()
            FilesScreen(
                sessionId = sessionId,
                onBack = { navController.popBackStack() },
                onOpenPreview = { id, path -> navController.navigate(Routes.filePreview(id, path)) },
            )
        }

        composable(
            route = "${Routes.FILE_PREVIEW}/{sessionId}?path={path}",
            arguments = listOf(
                navArgument("sessionId") { type = NavType.StringType },
                navArgument("path") { type = NavType.StringType },
            ),
        ) { entry ->
            // Navigation has already decoded both arguments; decoding again
            // here would turn a stored `+` into a space and crash on a stray
            // `%` (URLDecoder is strict, the platform decoder is not).
            val sessionId = entry.arguments?.getString("sessionId").orEmpty()
            val path = entry.arguments?.getString("path").orEmpty()
            FilePreviewScreen(
                sessionId = sessionId,
                path = path,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onSignedOut = {
                    navController.navigate(Routes.CONNECT) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }
    }

        // The floating explorer: mounted only for an overlay presentation, drawn
        // over the current route so the screen underneath shows through the scrim.
        // The session here is the one the entry point chose, and a null id (nothing
        // opened) keeps the host invisible.
        ExplorerOverlay(
            presentation = explorerPresentation,
            visible = overlaySessionId != null,
            onDismiss = { overlaySessionId = null },
        ) { applyWindowInsets ->
            FilesScreen(
                sessionId = overlaySessionId.orEmpty(),
                onBack = { overlaySessionId = null },
                onOpenPreview = { id, path -> navController.navigate(Routes.filePreview(id, path)) },
                applyWindowInsets = applyWindowInsets,
                viewModel = explorerViewModel,
            )
        }
    }
}

/** Shown for the one frame before persisted state resolves. */
@Composable
private fun StartUpPlaceholder() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {}
}

package com.dipandhali.hermesnative.ui.sessions

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import com.dipandhali.hermesnative.ui.panels.scheduled.SEGMENT_GAP
import com.dipandhali.hermesnative.ui.panels.scheduled.SegmentCorner
import com.dipandhali.hermesnative.ui.panels.scheduled.segmentCornerFor
import com.dipandhali.hermesnative.ui.panels.scheduled.segmentShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.ui.components.AutoSizeText

/**
 * The default screen: every session.
 *
 * This replaced a navigation drawer. On a phone the sessions list is not
 * navigation *into* the product, it **is** the product's home — you come back to it
 * between conversations far more often than you switch to any side panel. Giving
 * it the whole screen and putting the panels behind a menu costs one tap and buys
 * a readable list, which a 300dp drawer can never be.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsListScreen(
    onOpenSession: (String) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var renameTarget by remember { mutableStateOf<SessionRow?>(null) }
    var deleteTarget by remember { mutableStateOf<SessionRow?>(null) }
    var exportTarget by remember { mutableStateOf<SessionRow?>(null) }
    var pendingBatch by remember { mutableStateOf<BatchAction?>(null) }

    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SessionsEffect.OpenSession -> onOpenSession(effect.sessionId)
                is SessionsEffect.OpenSessionAndSend -> onOpenSession(effect.sessionId)
                // The list has no explorer entry point; navigating to Files from
                // here would leave the list's own back stack ambiguous, so the
                // effect is inert — the explorer is opened from Home and Spaces.
                is SessionsEffect.OpenFiles -> Unit
                // In place, and this screen already re-reads on its own refresh;
                // nothing to navigate to.
                is SessionsEffect.WorkspaceActivated -> viewModel.refresh()
                is SessionsEffect.Message -> {
                    // The list has no transcript to render into; a snackbar is
                    // the only place an action's result can land.
                    snackbar.showSnackbar(effect.text)
                }
                is SessionsEffect.CopyText -> {
                    clipboard.setText(AnnotatedString(effect.text))
                    snackbar.showSnackbar("Link copied")
                }
                is SessionsEffect.ShareText -> shareText(context, effect.text)
                is SessionsEffect.ShareFile ->
                    shareFile(context, Uri.parse(effect.uri), effect.title)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (state.selectionMode) {
                SelectionTopBar(
                    count = state.selected.size,
                    busy = state.batchBusy,
                    batchProgress = state.batchProgress,
                    onCancel = viewModel::exitSelection,
                    onSelectAll = viewModel::selectAllVisible,
                    onArchive = { pendingBatch = BatchAction.ARCHIVE },
                    onDelete = { pendingBatch = BatchAction.DELETE },
                )
            } else {
                TopAppBar(
                    title = { Text("Sessions", style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to home",
                            )
                        }
                    },
                    actions = {
                        TextButton(onClick = viewModel::enterSelection) {
                            Icon(
                                Icons.Rounded.SelectAll,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text("Select", modifier = Modifier.padding(start = 6.dp))
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                        }
                    },
                )
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            Column(Modifier.fillMaxSize()) {
                // Search and the project picker are both filters over the same
                // list and they combine, so they share a row.
                //
                // Collapsed, search is a plain button holding only the magnifier:
                // a full-width empty text field spent half the row showing nothing
                // but its placeholder. Expanded, it is the ordinary field again —
                // same height, same placeholder on one line — and the picker gives
                // up width to it rather than being squeezed into two-line labels.
                var searchExpanded by rememberSaveable { mutableStateOf(false) }
                val searchActive = searchExpanded || state.query.isNotBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (searchActive) {
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = viewModel::onSearchChange,
                            placeholder = {
                                // One line, always: a wrapped placeholder doubled
                                // the field's height for no added information.
                                Text(
                                    text = "Search sessions",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.extraLarge,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        viewModel.onSearchChange("")
                                        searchExpanded = false
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Close search",
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                            modifier = Modifier
                                // The larger share: while typing, search is the
                                // control in use, so the picker gives up some
                                // width — but not so much that the picker's own
                                // label has to wrap onto a second line.
                                .weight(1.35f)
                                .heightIn(min = 56.dp),
                        )
                        ProjectFilterButton(
                            label = state.projectFilterLabel(),
                            dotColor = state.activeProjectColor(),
                            modifier = Modifier.weight(1f),
                            onClick = viewModel::openProjectSheet,
                        )
                    } else {
                        // The collapsed affordance, as a wide target containing
                        // only the icon. A 48dp square left the picker owning
                        // almost the whole row, which read as the icon being a
                        // stray afterthought rather than a control.
                        //
                        // A fixed 56dp height — the same as the expanded field —
                        // so the row does not change height when search opens.
                        // It is a fixed height rather than a fill because the
                        // filter row's height is its tallest child, and a fill
                        // would stretch the button to whatever the picker grew to.
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = MaterialTheme.shapes.extraLarge,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(56.dp)
                                .clip(MaterialTheme.shapes.extraLarge)
                                .clickable { searchExpanded = true },
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search sessions",
                                    // The scheme's primary, so the icon reads as
                                    // the blue accent it was before the row was
                                    // reworked rather than as flat body text.
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        ProjectFilterButton(
                            label = state.projectFilterLabel(),
                            dotColor = state.activeProjectColor(),
                            modifier = Modifier.weight(1.3f),
                            onClick = viewModel::openProjectSheet,
                        )
                    }
                }

                // All / Chats / CLI. Search ignores this and spans both buckets;
                // this only decides which bucket a blank query shows.
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    SessionListFilter.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = state.sessionFilter == option,
                            onClick = { viewModel.setSessionFilter(option) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = SessionListFilter.entries.size,
                            ),
                            icon = {
                                SegmentedButtonDefaults.Icon(active = state.sessionFilter == option)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = when (option) {
                                    SessionListFilter.ALL -> "All"
                                    SessionListFilter.CHATS -> "Chats"
                                    SessionListFilter.CLI -> "CLI"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // The query matched the bucket the user is not looking at.
                if (state.searchSpansBoth) {
                    Text(
                        text = "More results in " +
                            if (state.sessionFilter == SessionListFilter.CLI) "Chats" else "CLI",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }

                // Pull-to-refresh wraps the content so the gesture works from
                // the list and from the empty state alike; the indicator rides
                // above whatever is on screen.
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val listState = rememberLazyListState()
                    val atArchivedEnd by remember {
                        derivedStateOf {
                            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()
                                ?: return@derivedStateOf false
                            last.index >= listState.layoutInfo.totalItemsCount - 2
                        }
                    }
                    LaunchedEffect(atArchivedEnd, state.showArchived) {
                        if (atArchivedEnd && state.showArchived) viewModel.loadMoreArchived()
                    }

                    when {
                        state.isLoading && state.sessions.isEmpty() -> Box(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }

                        state.sessionsVisible.isEmpty() && !state.showArchived -> Box(
                            // A scrollable container: PullToRefreshBox is a nested
                            // scroll connection, so a non-scrolling empty pane
                            // would swallow the pull gesture entirely.
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = when {
                                        state.query.isNotBlank() -> "Nothing matches \"${state.query}\""
                                        state.projectFilter != ProjectFilter.All ->
                                            "No sessions in this project"
                                        else -> "No conversations yet"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                if (state.query.isBlank() && state.projectFilter == ProjectFilter.All) {
                                    Text(
                                        text = "Start one with the + button.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                // Everything may have been archived: still offer
                                // the toggle, or the rows are unreachable.
                                if (state.query.isBlank() && state.archivedTotal > 0) {
                                    ArchivedToggle(
                                        total = state.archivedTotal,
                                        showing = false,
                                        onToggle = viewModel::toggleArchived,
                                    )
                                }
                            }
                        }

                        else -> LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 8.dp,
                                bottom = 24.dp,
                            ),
                            // Seams a hairline apart inside a group; the blank spacer
                            // items below separate the groups themselves.
                            verticalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
                        ) {
                            itemsIndexed(
                                state.sessionsVisible,
                                key = { _, row -> row.sessionId },
                            ) { index, row ->
                                SessionCard(
                                    row = row,
                                    corner = segmentCornerFor(index, state.sessionsVisible.size),
                                    busy = state.busySessionId == row.sessionId,
                                    selectionMode = state.selectionMode,
                                    selected = row.sessionId in state.selected,
                                    onClick = {
                                        if (state.selectionMode) {
                                            viewModel.toggleSelected(row.sessionId)
                                        } else {
                                            viewModel.open(row)
                                        }
                                    },
                                    onRename = { renameTarget = row },
                                    onArchive = { viewModel.setArchived(row, true) },
                                    onRestore = { viewModel.setArchived(row, false) },
                                    onDelete = { deleteTarget = row },
                                    onPin = { viewModel.setPinned(row, !row.pinned) },
                                    onMove = { viewModel.openMoveSheet(row.sessionId) },
                                    onDuplicate = { viewModel.duplicate(row) },
                                    onRegenerate = { viewModel.regenerateTitle(row) },
                                    onCopyLink = { viewModel.copyLink(row) },
                                    onShare = { viewModel.share(row) },
                                    onRevokeShare = { viewModel.revokeShare(row) },
                                    onExport = { exportTarget = row },
                                )
                            }

                            // The archived toggle carries its own top padding and is
                            // centred, so it needs no group spacer of its own — it is
                            // not a row and must not share the group's seams.
                            item(key = "archived-toggle") {
                                ArchivedToggle(
                                    total = state.archivedTotal,
                                    showing = state.showArchived,
                                    onToggle = viewModel::toggleArchived,
                                )
                            }

                            if (state.showArchived && state.archivedRows.isNotEmpty()) {
                                item(key = "archived-label") {
                                    Text(
                                        text = "Archived",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    )
                                }
                                itemsIndexed(
                                    state.archivedRows,
                                    key = { _, row -> "arch-${row.sessionId}" },
                                ) { index, row ->
                                    SessionCard(
                                        row = row,
                                        corner = segmentCornerFor(index, state.archivedRows.size),
                                        busy = state.busySessionId == row.sessionId,
                                        selectionMode = false,
                                        selected = false,
                                        archived = true,
                                        onClick = { viewModel.open(row) },
                                        onRename = { renameTarget = row },
                                        onArchive = { viewModel.setArchived(row, true) },
                                        onRestore = { viewModel.setArchived(row, false) },
                                        onDelete = { deleteTarget = row },
                                        onPin = { viewModel.setPinned(row, !row.pinned) },
                                        onMove = { viewModel.openMoveSheet(row.sessionId) },
                                        onDuplicate = { viewModel.duplicate(row) },
                                        onRegenerate = { viewModel.regenerateTitle(row) },
                                        onCopyLink = { viewModel.copyLink(row) },
                                        onShare = { viewModel.share(row) },
                                        onRevokeShare = { viewModel.revokeShare(row) },
                                        onExport = { exportTarget = row },
                                    )
                                }
                                if (state.archivedLoading) {
                                    item(key = "archived-loading") {
                                        Box(
                                            Modifier.fillMaxWidth().padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.projectSheetOpen) {
        ProjectsSheet(
            projects = state.projects,
            activeProjectId = state.activeProjectId,
            unassignedCount = state.unassignedCount,
            moveMode = state.moveTargetSessionId != null,
            busy = state.projectBusy,
            onSelect = { selection ->
                val moving = state.moveTargetSessionId
                if (moving != null) {
                    // "" is the Unassigned sentinel: moving there clears the id.
                    viewModel.moveSession(moving, selection?.takeIf { it.isNotEmpty() })
                } else {
                    viewModel.selectProjectFilter(selection)
                }
            },
            onCreate = { name -> viewModel.createProject(name) },
            onRename = viewModel::renameProject,
            onDelete = viewModel::deleteProject,
            onDismiss = viewModel::closeProjectSheet,
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            initial = target.label,
            onDismiss = { renameTarget = null },
            onConfirm = { title ->
                viewModel.rename(target, title)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete session?") },
            text = { Text("\"${target.label}\" will be removed from the server.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(target)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }

    exportTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { exportTarget = null },
            title = { Text("Export as HTML?") },
            text = { Text("\"${target.label}\" will be saved and offered to the share sheet.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.exportHtml(target)
                    exportTarget = null
                }) { Text("Export") }
            },
            dismissButton = {
                TextButton(onClick = { exportTarget = null }) { Text("Cancel") }
            },
        )
    }

    // A batch is irreversible and one tap away; confirm before it runs, exactly
    // as the single-row Delete does.
    pendingBatch?.let { action ->
        val verb = if (action == BatchAction.DELETE) "Delete" else "Archive"
        AlertDialog(
            onDismissRequest = { pendingBatch = null },
            title = { Text("$verb ${state.selected.size} sessions?") },
            text = {
                Text(
                    if (action == BatchAction.DELETE) {
                        "They will be removed from the server."
                    } else {
                        "They will be moved to the archived section."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (action == BatchAction.DELETE) viewModel.deleteSelected() else viewModel.archiveSelected()
                    pendingBatch = null
                }) { Text(verb) }
            },
            dismissButton = {
                TextButton(onClick = { pendingBatch = null }) { Text("Cancel") }
            },
        )
    }
}

/** Which batch action the contextual bar was asked to run. */
private enum class BatchAction { ARCHIVE, DELETE }

/** The contextual bar shown while rows are selected for a batch action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    count: Int,
    busy: Boolean,
    batchProgress: Pair<Int, Int>?,
    onCancel: () -> Unit,
    onSelectAll: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    Column {
        TopAppBar(
            title = { Text(if (count == 0) "Select sessions" else "$count selected") },
            navigationIcon = {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel selection")
                }
            },
            actions = {
                IconButton(onClick = onSelectAll, enabled = !busy) {
                    Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                }
                // A batch is a run of requests; the buttons are dead until it
                // finishes or it can be started twice over the same rows.
                IconButton(onClick = onArchive, enabled = count > 0 && !busy) {
                    Icon(Icons.Rounded.Archive, contentDescription = "Archive selected")
                }
                IconButton(onClick = onDelete, enabled = count > 0 && !busy) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete selected")
                }
            },
        )
        // A batch is N sequential requests; the bar shows how far it has got.
        batchProgress?.let { (done, total) ->
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else done.toFloat() / total },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * The project filter, as a compact button for the search row.
 *
 * It shows only the active project's short label, tints when a specific project
 * is filtered, and carries that project's colour dot so the narrowing is visible
 * without opening the sheet.
 *
 * A label must never truncate: "Unassigned" cut to "Unassi…" is unreadable, and
 * the picker is the screen's primary control, so it is allowed to be as wide as
 * it needs. Long project names wrap onto a second or third line and the font
 * shrinks to fit those lines before the button grows, so a name stays complete
 * rather than being clipped.
 *
 * Its height is fixed at the expanded field's 56dp so the filter row keeps the
 * same height whether or not search is open — expanding must not nudge the list.
 */
@Composable
private fun ProjectFilterButton(
    label: String,
    dotColor: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val active = dotColor != null
    Surface(
        color = if (active) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (active) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier
            .height(56.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (active) {
                // The project's own colour, so the filter reads as "this project"
                // rather than as another generic control.
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(parseHexColor(dotColor) ?: MaterialTheme.colorScheme.primary),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            AutoSizeText(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                minTextSize = 10.sp,
                // Two lines is the most it is allowed before the font gives way;
                // the button shares its row, so a taller label would grow the row.
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = "Choose project",
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** `Show N archived` / `Hide archived`, matching the WebUI's toggle. */
@Composable
private fun ArchivedToggle(total: Int, showing: Boolean, onToggle: () -> Unit) {
    if (total <= 0 && !showing) return
    Box(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        TextButton(onClick = onToggle) {
            Icon(
                imageVector = if (showing) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (showing) "Hide archived" else "Show $total archived",
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

/** A session as a full-width card, which is what a full-screen list affords. */
@Composable
private fun SessionCard(
    row: SessionRow,
    corner: SegmentCorner,
    busy: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onPin: () -> Unit,
    onMove: () -> Unit,
    onDuplicate: () -> Unit,
    onRegenerate: () -> Unit,
    onCopyLink: () -> Unit,
    onShare: () -> Unit,
    onRevokeShare: () -> Unit,
    onExport: () -> Unit,
    archived: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = if (archived) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        shape = segmentShape(corner),
        modifier = Modifier
            .fillMaxWidth()
            .clip(segmentShape(corner))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectionMode) {
                // Non-interactive: the row's own click is what toggles, so the
                // checkbox must not also fire or the two cancel out.
                Checkbox(checked = selected, onCheckedChange = null)
            }
            Column(
                modifier = Modifier.weight(1f).widthIn(min = 0.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (row.pinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // A CLI session is worth flagging against a chat-heavy list.
                    if (row.source() == SessionSource.CLI) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = "CLI session",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // The only signal that a reply is arriving somewhere the user is
                    // not currently looking.
                    if (row.isStreaming) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            modifier = Modifier.size(7.dp),
                        ) {}
                    }
                    Text(
                        text = buildString {
                            if (archived) append("Archived · ")
                            if (row.isStreaming) append("Replying · ")
                            append(relativeTime(row.sortTime))
                            row.model?.let { append(" · $it") }
                            if (row.messageCount > 0) append(" · ${row.messageCount} msgs")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else if (!selectionMode && !row.isReadOnly) {
                // A read-only session (subagent / imported agent) opens but cannot
                // be modified; the menu is withheld rather than shown with dead
                // items.
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Session actions",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    SessionActionsMenu(
                        row = row,
                        archived = archived,
                        expanded = menuOpen,
                        onDismiss = { menuOpen = false },
                        onRename = onRename,
                        onArchive = onArchive,
                        onRestore = onRestore,
                        onDelete = onDelete,
                        onPin = onPin,
                        onMove = onMove,
                        onDuplicate = onDuplicate,
                        onRegenerate = onRegenerate,
                        onCopyLink = onCopyLink,
                        onShare = onShare,
                        onRevokeShare = onRevokeShare,
                        onExport = onExport,
                    )
                }
            }
        }
    }
}

/**
 * The ten row actions the WebUI offers. Grouped with dividers: session actions
 * first, then the two that reach outside the app (share, export).
 */
@Composable
private fun SessionActionsMenu(
    row: SessionRow,
    archived: Boolean,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onPin: () -> Unit,
    onMove: () -> Unit,
    onDuplicate: () -> Unit,
    onRegenerate: () -> Unit,
    onCopyLink: () -> Unit,
    onShare: () -> Unit,
    onRevokeShare: () -> Unit,
    onExport: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        ActionItem("Rename", Icons.Rounded.Edit, onDismiss, onRename)
        if (archived) {
            ActionItem("Restore", Icons.Rounded.Unarchive, onDismiss, onRestore)
        } else {
            ActionItem("Archive", Icons.Rounded.Archive, onDismiss, onArchive)
        }
        ActionItem(
            if (row.pinned) "Unpin" else "Pin",
            Icons.Rounded.PushPin,
            onDismiss,
            onPin,
        )
        ActionItem("Move to project", Icons.Rounded.DriveFileMove, onDismiss, onMove)
        ActionItem("Duplicate", Icons.Rounded.ContentCopy, onDismiss, onDuplicate)
        ActionItem("Regenerate title", Icons.Rounded.Refresh, onDismiss, onRegenerate)
        HorizontalDivider()
        ActionItem("Copy link", Icons.Rounded.Link, onDismiss, onCopyLink)
        ActionItem("Share", Icons.Rounded.Share, onDismiss, onShare)
        if (row.shareToken != null) {
            ActionItem("Revoke share", Icons.Rounded.Close, onDismiss, onRevokeShare)
        }
        ActionItem("Export as HTML", Icons.Rounded.FileDownload, onDismiss, onExport)
        HorizontalDivider()
        ActionItem("Delete", Icons.Rounded.Delete, onDismiss, onDelete)
    }
}

@Composable
private fun ActionItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onDismiss: () -> Unit,
    action: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        onClick = {
            onDismiss()
            action()
        },
    )
}

/**
 * The label the project filter button shows. "All projects" — not "All
 * sessions" — because this button groups sessions *by project*; "All sessions"
 * read like the Chats/CLI type switch sitting right above it.
 */
private fun SessionsUiState.projectFilterLabel(): String = when (val f = projectFilter) {
    ProjectFilter.All -> "All projects"
    ProjectFilter.Unassigned -> "Unassigned"
    is ProjectFilter.Project -> projects.firstOrNull { it.projectId == f.projectId }?.name
        ?: "Project"
}

/**
 * The active project's colour hex, or null for All/Unassigned. Only a real
 * project has a colour to show, so the button can tell "filtered to a project"
 * from "showing everything".
 */
private fun SessionsUiState.activeProjectColor(): String? =
    projectFilterColor(projectFilter, projects)

/** Hands a plain-text payload (a share link) to the system share sheet. */
private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share link"))
}

/** Hands an exported HTML file to the system share sheet as a readable URI. */
private fun shareFile(context: Context, uri: Uri, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/html"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The extra alone does not reliably carry the URI grant through
        // createChooser on every OEM build; the ClipData does.
        clipData = ClipData.newRawUri(title, uri)
    }
    context.startActivity(Intent.createChooser(intent, "Share transcript"))
}

/** Compact relative time — "just now", "4h", "3d" — matching the list's density. */
internal fun relativeTime(epochSeconds: Double): String {
    if (epochSeconds <= 0.0) return "new"
    val deltaMs = System.currentTimeMillis() - (epochSeconds * 1000).toLong()
    val minutes = deltaMs / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 60 * 24 -> "${minutes / 60}h ago"
        minutes < 60 * 24 * 7 -> "${minutes / (60 * 24)}d ago"
        else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault())
            .format(java.util.Date(epochSeconds.toLong() * 1000))
    }
}

@Composable
private fun RenameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename session") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text("Title") },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value.trim()) },
                enabled = value.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

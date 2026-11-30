package com.dipandhali.hermesnative.ui.panels.spaces

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dipandhali.hermesnative.core.model.WorkspaceDto
import com.dipandhali.hermesnative.data.settings.ViewMode
import com.dipandhali.hermesnative.ui.panels.scheduled.SEGMENT_GAP
import com.dipandhali.hermesnative.ui.panels.scheduled.SegmentCorner
import com.dipandhali.hermesnative.ui.panels.scheduled.segmentCornerFor
import com.dipandhali.hermesnative.ui.panels.scheduled.segmentShape

/**
 * The Spaces panel: the workspace registry with reorder, a space's detail with its
 * checkpoints, and an entry to change the workspace the next conversation uses.
 *
 * The list follows the app's grouping conventions — one segmented container of
 * rows with a hairline seam — so it reads like the tasks and sessions lists rather
 * than as a third style. Reordering is by the drag handle, matching the WebUI's
 * grip, because a phone list has no room for up/down buttons on every row and
 * dragging is what a reorder list already trains the hand to do.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpacesScreen(
    onBack: () -> Unit,
    /** Opens the file explorer for [path]'s space (host-provided). */
    onOpenFiles: (String) -> Unit,
    /**
     * Sets [path] as the workspace the next/current conversation uses — the same
     * target the picker writes. Host-provided so this screen owns no chat state.
     */
    onUseAsCurrent: (String) -> Unit,
    /**
     * The workspace the screen marks active: the next conversation's target, which
     * the route resolves from the sessions view model. Passed in rather than read
     * from each row because the server's per-row flag is never set.
     */
    activePath: String? = null,
    viewModel: SpacesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { viewModel.load() }

    val toast = state.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            snackbar.showSnackbar(toast)
            viewModel.consumeToast()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Spaces") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleViewMode) {
                        Icon(
                            imageVector = if (state.viewMode == ViewMode.GRID) {
                                Icons.AutoMirrored.Rounded.ViewList
                            } else {
                                Icons.Rounded.GridView
                            },
                            contentDescription = if (state.viewMode == ViewMode.GRID) {
                                "Show as list"
                            } else {
                                "Show as grid"
                            },
                        )
                    }
                    // The workspace's files, matching the explorer a chat reaches
                    // from its own folder icon.
                    IconButton(
                        onClick = { activePath?.let(onOpenFiles) },
                        enabled = activePath != null,
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Browse files")
                    }
                    IconButton(onClick = { viewModel.load(force = true) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::openAdd,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New space") },
            )
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            PullToRefreshBox(
                isRefreshing = state.isLoading && state.spaces.isNotEmpty(),
                onRefresh = { viewModel.load(force = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && state.spaces.isEmpty() -> ScrollingState { Loading() }
                    state.error != null -> ScrollingState {
                        EmptyState(
                            title = "Couldn't load spaces",
                            reason = state.error!!,
                            retry = { viewModel.load(force = true) },
                        )
                    }
                    state.unavailable != null -> ScrollingState {
                        EmptyState(
                            title = "No spaces",
                            reason = state.unavailable!!,
                            retry = null,
                        )
                    }
                    else -> {
                        when (state.viewMode) {
                            ViewMode.LIST -> SpaceList(state, activePath, viewModel, onOpenFiles, onUseAsCurrent)
                            ViewMode.GRID -> SpaceGrid(state, activePath, viewModel)
                        }
                    }
                }
            }
        }
    }

    // Detail is a sheet so the list stays one tap away, matching the app's other
    // panel sheets rather than a second full screen.
    state.detail?.let { space ->
        SpaceDetailSheet(
            space = space,
            isActive = space.isActiveSpace(activePath),
            checkpoints = state.checkpoints,
            isCheckpointsLoading = state.isCheckpointsLoading,
            checkpointsError = state.checkpointsError,
            isRestoring = state.isRestoring,
            onDismiss = viewModel::closeDetail,
            onViewDiff = viewModel::viewDiff,
            onRestore = viewModel::askRestore,
            renaming = state.renameFor?.path != null && state.renameFor?.path == space.path,
            renameError = state.renameError,
            onRenameStart = { viewModel.openRename(space) },
            onRenameConfirm = { name -> viewModel.rename(space.path.orEmpty(), name) },
            onRenameCancel = viewModel::closeRename,
            onRemove = { viewModel.askRemove(space) },
            onUseAsCurrent = { space.path?.let(onUseAsCurrent) },
            onOpenFiles = { space.path?.let(onOpenFiles) },
            onRetryCheckpoints = { viewModel.loadCheckpoints(space.path.orEmpty()) },
        )
    }

    state.diffCheckpoint?.let { checkpoint ->
        CheckpointDiffSheet(
            checkpoint = checkpoint,
            diff = state.diff,
            isLoading = state.isDiffLoading,
            error = state.diffError,
            onDismiss = viewModel::closeDiff,
        )
    }

    state.restoreConfirmFor?.let { checkpoint ->
        RestoreConfirmDialog(
            checkpoint = checkpoint,
            onConfirm = viewModel::confirmRestore,
            onDismiss = viewModel::cancelRestore,
        )
    }

    if (state.addOpen) {
        AddSpaceSheet(
            isSaving = state.isSaving,
            error = state.addError,
            suggestions = state.suggestions,
            onQuery = viewModel::suggestPaths,
            onAdd = viewModel::add,
            onDismiss = viewModel::closeAdd,
        )
    }

    state.removeConfirmFor?.let { space ->
        RemoveSpaceDialog(
            space = space,
            onConfirm = { viewModel.remove(space) },
            onDismiss = viewModel::cancelRemove,
        )
    }
}

/**
 * The spaces list, with long-press drag to reorder.
 *
 * The drag is tracked as two indices — the row being dragged and the row it is
 * currently over — and committed on release. Committing live would fire a request
 * per pixel; committing on release sends one, which is also when the user has
 * decided where the row belongs.
 */
@Composable
private fun SpaceList(
    state: SpacesUiState,
    activePath: String?,
    viewModel: SpacesViewModel,
    onOpenFiles: (String) -> Unit,
    onUseAsCurrent: (String) -> Unit,
) {
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
    ) {
        itemsIndexed(
            state.spaces,
            key = { _, space -> space.path ?: space.label },
        ) { index, space ->
            SpaceRow(
                space = space,
                isActive = space.isActiveSpace(activePath),
                corner = segmentCornerFor(index, state.spaces.size),
                dragging = draggingIndex == index,
                dragOffset = if (draggingIndex == index) dragOffset else 0f,
                menuFor = menuFor,
                renaming = state.renameFor?.path != null && state.renameFor?.path == space.path,
                renameError = state.renameError,
                onMenuFor = { menuFor = it },
                onOpen = { viewModel.openDetail(space) },
                onRename = { viewModel.openRename(space) },
                onRenameConfirm = { name -> viewModel.rename(space.path.orEmpty(), name) },
                onRenameCancel = viewModel::closeRename,
                onRemove = { viewModel.askRemove(space) },
                onUseAsCurrent = { space.path?.let(onUseAsCurrent) },
                onOpenFiles = { space.path?.let(onOpenFiles) },
                onDragStart = {
                    draggingIndex = index
                    dragOffset = 0f
                },
                onDrag = { delta -> dragOffset += delta },
                onDragEnd = {
                    // One row is ~72dp tall; convert the accumulated pixels to a
                    // row delta and clamp it to the list, so a fast fling lands on
                    // a real neighbour rather than past the end.
                    val rowHeightPx = ROW_HEIGHT_DP * density
                    val steps = if (rowHeightPx > 0) (dragOffset / rowHeightPx).toInt() else 0
                    val target = (index + steps).coerceIn(0, state.spaces.lastIndex)
                    if (target != index) viewModel.move(index, target)
                    draggingIndex = -1
                    dragOffset = 0f
                },
                onDragCancel = {
                    draggingIndex = -1
                    dragOffset = 0f
                },
            )
        }
    }
}

/** A row's height in dp, used to turn a drag distance into a row count. */
private const val ROW_HEIGHT_DP = 72f

/**
 * The spaces as a grid of cards: an icon, the name, and the path.
 *
 * A fixed two-column grid rather than an adaptive one: a space card carries a
 * name and a path, and three columns on a phone wraps the path so aggressively
 * that it stops being readable. Two columns is the most that keeps both lines
 * legible, which is the whole point of showing the path.
 */
@Composable
private fun SpaceGrid(state: SpacesUiState, activePath: String?, viewModel: SpacesViewModel) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.spaces, key = { it.path ?: it.label }) { space ->
            SpaceCard(
                space = space,
                isActive = space.isActiveSpace(activePath),
                onOpen = { viewModel.openDetail(space) },
            )
        }
    }
}

@Composable
private fun SpaceCard(space: WorkspaceDto, isActive: Boolean, onOpen: () -> Unit) {
    Surface(
        color = if (isActive) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .clickable { onOpen() },
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = if (isActive) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(28.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = space.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                space.path?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpaceRow(
    space: WorkspaceDto,
    isActive: Boolean,
    corner: SegmentCorner,
    dragging: Boolean,
    dragOffset: Float,
    menuFor: String?,
    /** True when this row is the one being renamed in place. */
    renaming: Boolean,
    renameError: String?,
    onMenuFor: (String?) -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onRenameConfirm: (String) -> Unit,
    onRenameCancel: () -> Unit,
    onRemove: () -> Unit,
    onUseAsCurrent: () -> Unit,
    onOpenFiles: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val key = space.path ?: space.label
    // The rename field's text lives at the row scope so both the field and the
    // tick can see it; it is seeded from the current name each time the row
    // enters edit mode.
    var draft by remember(space.path, renaming) { mutableStateOf(space.label) }
    Surface(
        color = if (dragging) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = segmentShape(corner),
        tonalElevation = if (dragging) 6.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT_DP.dp)
            .graphicsLayer { translationY = dragOffset }
            // A row being renamed is in edit mode: tapping it must not open the
            // detail behind the field.
            .clickable(enabled = !renaming) { onOpen() },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, end = 8.dp),
        ) {
            // The grip is the drag target, not the whole row: a whole-row drag
            // would fight the list's own scroll and make a tap ambiguous.
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "Reorder ${space.label}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(40.dp)
                    .padding(8.dp)
                    .pointerInput(key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragStart() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount.y)
                            },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragCancel() },
                        )
                    },
            )
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp),
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                if (renaming) {
                    // Inline edit: the field takes the name's place in the row, so
                    // the answer is typed where the name was, not in a dialog
                    // floating over the whole app.
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(space.path) { focus.requestFocus() }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        isError = renameError != null,
                        placeholder = { Text("Space name") },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = { onRenameConfirm(draft) },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focus),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = space.label,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isActive) {
                            Spacer(Modifier.size(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    space.path?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (renaming) {
                // Circular tick and cross, sized as one control at the row's
                // trailing edge — the confirm/dismiss pair for the field.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledIconButton(
                        onClick = { onRenameCancel() },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Cancel rename",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    FilledIconButton(
                        onClick = { onRenameConfirm(draft) },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "Save name",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Box {
                    IconButton(onClick = { onMenuFor(if (menuFor == key) null else key) }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                    }
                    DropdownMenu(
                        expanded = menuFor == key,
                        onDismissRequest = { onMenuFor(null) },
                    ) {
                        if (!isActive) {
                            DropdownMenuItem(
                                text = { Text("Use as current") },
                                leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
                                onClick = { onMenuFor(null); onUseAsCurrent() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Browse files") },
                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                            onClick = { onMenuFor(null); onOpenFiles() },
                        )
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = { onMenuFor(null); onRename() },
                        )
                        DropdownMenuItem(
                            text = { Text("Remove") },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                            enabled = !isActive,
                            onClick = { onMenuFor(null); onRemove() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrollingState(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun Loading() {
    CircularProgressIndicator()
}

@Composable
private fun EmptyState(title: String, reason: String, retry: (() -> Unit)?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(32.dp),
    ) {
        Icon(
            imageVector = if (retry != null) Icons.Rounded.ErrorOutline else Icons.Rounded.Inbox,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp),
        )
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = reason,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (retry != null) {
            androidx.compose.material3.TextButton(onClick = retry) { Text("Try again") }
        }
    }
}

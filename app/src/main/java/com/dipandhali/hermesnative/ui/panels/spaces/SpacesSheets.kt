package com.dipandhali.hermesnative.ui.panels.spaces

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.core.model.CheckpointDto
import com.dipandhali.hermesnative.core.model.RollbackDiffResponse
import com.dipandhali.hermesnative.core.model.WorkspaceDto
import com.dipandhali.hermesnative.ui.panels.scheduled.SEGMENT_GAP

/**
 * A space's detail: its identity, and its checkpoints with view-diff / restore.
 *
 * A sheet rather than a second screen — the detail is read-mostly and always
 * returns to the same list, and the list stays one gesture away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceDetailSheet(
    space: WorkspaceDto,
    /** Resolved by the caller: the server never sets a per-row active flag. */
    isActive: Boolean,
    checkpoints: List<CheckpointDto>,
    isCheckpointsLoading: Boolean,
    checkpointsError: String?,
    isRestoring: Boolean,
    onDismiss: () -> Unit,
    onViewDiff: (CheckpointDto) -> Unit,
    onRestore: (CheckpointDto) -> Unit,
    /** True while this space is the one being renamed in place. */
    renaming: Boolean,
    renameError: String?,
    onRenameStart: () -> Unit,
    onRenameConfirm: (String) -> Unit,
    onRenameCancel: () -> Unit,
    onRemove: () -> Unit,
    onUseAsCurrent: () -> Unit,
    onOpenFiles: () -> Unit,
    onRetryCheckpoints: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // The draft lives here so both the field and the tick can read it. Seeded
    // from the current name each time the header enters edit mode.
    var draft by remember(space.path, renaming) { mutableStateOf(space.label) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
        ) {
            // The identity stays put while the checkpoints scroll under it.
            stickyHeader(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (renaming) {
                            // Rename happens where the name was, inside the sheet
                            // that is already open — tap the pencil, the title
                            // becomes a field, and the same circular tick/cross
                            // pair as the list row sits at its trailing edge.
                            val focus = remember { FocusRequester() }
                            LaunchedEffect(space.path) { focus.requestFocus() }
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                singleLine = true,
                                isError = renameError != null,
                                placeholder = { Text("Space name") },
                                textStyle = MaterialTheme.typography.titleMedium,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = { onRenameConfirm(draft) },
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focus),
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = onRenameCancel,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel rename", Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = { onRenameConfirm(draft) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = "Save name", Modifier.size(18.dp))
                            }
                        } else {
                            Text(
                                text = space.label,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onRenameStart) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename")
                            }
                            if (!isActive) {
                                IconButton(onClick = onRemove) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                    if (isActive) {
                        Spacer(Modifier.height(4.dp))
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
            }

            item(key = "facts") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    FactRow(label = "Name", value = space.label)
                    FactRow(label = "Path", value = space.path ?: "—", mono = true)
                    FactRow(
                        label = "Status",
                        value = if (isActive) "Active" else "Inactive",
                    )
                }
            }

            item(key = "space-actions") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    // The point of this control: make this space the one the next
                    // (or current) conversation uses, without going through the
                    // picker. Hidden when it is already active — there is nothing
                    // to change.
                    if (!isActive) {
                        FilledTonalButton(
                            onClick = onUseAsCurrent,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Use as current", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenFiles,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Browse files", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            item(key = "checkpoints-heading") {
                Text(
                    text = "CHECKPOINTS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }

            when {
                isCheckpointsLoading && checkpoints.isEmpty() -> item(key = "ck-loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) { CircularProgressIndicator(Modifier.size(24.dp)) }
                }

                !checkpointsError.isNullOrBlank() -> item(key = "ck-error") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = checkpointsError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onRetryCheckpoints) { Text("Retry") }
                    }
                }

                checkpoints.isEmpty() -> item(key = "ck-empty") {
                    Text(
                        text = "No checkpoints yet. They appear after the agent edits files here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                else -> items(checkpoints, key = { it.handle.ifBlank { it.label } }) { checkpoint ->
                    CheckpointRow(
                        checkpoint = checkpoint,
                        enabled = !isRestoring,
                        onViewDiff = { onViewDiff(checkpoint) },
                        onRestore = { onRestore(checkpoint) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FactRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.35f),
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            modifier = Modifier.weight(0.65f),
        )
    }
}

@Composable
private fun CheckpointRow(
    checkpoint: CheckpointDto,
    enabled: Boolean,
    onViewDiff: () -> Unit,
    onRestore: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        ListItem(
            headlineContent = {
                Text(
                    text = checkpoint.label,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            supportingContent = {
                val subtitle = checkpointSubtitle(checkpoint)
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            trailingContent = {
                Row {
                    IconButton(onClick = onViewDiff, enabled = enabled) {
                        Icon(Icons.Rounded.History, contentDescription = "View diff")
                    }
                    IconButton(onClick = onRestore, enabled = enabled) {
                        Icon(Icons.Rounded.Restore, contentDescription = "Restore")
                    }
                }
            },
        )
    }
}

/** The unified diff of one checkpoint, monospace and scrollable. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckpointDiffSheet(
    checkpoint: CheckpointDto,
    diff: RollbackDiffResponse?,
    isLoading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = checkpoint.label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = checkpointSubtitle(checkpoint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )

            when {
                isLoading -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator(Modifier.size(24.dp)) }

                !error.isNullOrBlank() -> Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 16.dp),
                )

                diff != null -> {
                    val changed = diff.filesChanged
                    Text(
                        text = if (diff.totalChanges == 0) {
                            "No file changes recorded."
                        } else {
                            "${diff.totalChanges} file" + if (diff.totalChanges == 1) "" else "s" + " changed"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (changed.isNotEmpty()) {
                        Text(
                            text = changed.joinToString("\n") {
                                "${it.statusLabel()}  ${it.file ?: "?"}"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 380.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                text = diff.diff?.takeIf { it.isNotBlank() } ?: "(no textual diff)",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun RestoreConfirmDialog(
    checkpoint: CheckpointDto,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore this checkpoint?") },
        text = {
            Text(
                "This overwrites the files in this space with their state at " +
                    "\"${checkpoint.label}\". Changes made since then are lost.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun RemoveSpaceDialog(
    space: WorkspaceDto,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove this space?") },
        text = {
            Text(
                "\"${space.label}\" is removed from your saved spaces. The files on "
                    + "disk are not touched.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Remove") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * The add-space form: a path, an optional name, and create-if-missing.
 *
 * The path is the required field — the server rejects an add without one — so the
 * button stays disabled until something is typed rather than surfacing the error
 * after a round trip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSpaceSheet(
    isSaving: Boolean,
    error: String?,
    suggestions: List<String>,
    onQuery: (String) -> Unit,
    onAdd: (path: String, name: String, create: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var path by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var create by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("New space", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Point at a directory on the server. The agent will read, write "
                    + "and run inside it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = path,
                onValueChange = {
                    path = it
                    // The typed prefix drives the server's trusted-roots typeahead,
                    // the same one the picker's path sheet uses.
                    onQuery(it)
                },
                singleLine = true,
                label = { Text("Path") },
                placeholder = { Text("/home/you/projects/thing") },
                isError = error != null,
                modifier = Modifier.fillMaxWidth(),
            )

            // Suggestions sit between the field and the rest of the form, so the
            // list grows downward from the text it belongs to.
            if (suggestions.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(suggestions) { suggestion ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    path = suggestion
                                    // Picking a path is a decision, not a prefix to
                                    // extend, so the list goes away and the field
                                    // holds the whole path.
                                    onQuery("")
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Name (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = create, onCheckedChange = { create = it })
                Text(
                    text = "Create the directory if it does not exist",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }

            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.size(8.dp))
                TextButton(
                    onClick = { onAdd(path, name, create) },
                    enabled = !isSaving && path.isNotBlank(),
                ) { Text("Add") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

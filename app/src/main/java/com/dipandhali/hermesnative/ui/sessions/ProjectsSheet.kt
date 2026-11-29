package com.dipandhali.hermesnative.ui.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.core.model.ProjectDto

/**
 * The project picker. The WebUI renders this as a chip bar; a phone cannot hold
 * forty chips, so the same choice lives in a sheet: the groupings on top, the
 * catalog actions under a divider.
 *
 * In `moveMode` the same sheet reassigns one session instead of filtering.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsSheet(
    projects: List<ProjectDto>,
    activeProjectId: String?,
    unassignedCount: Int,
    moveMode: Boolean,
    busy: Boolean,
    onSelect: (String?) -> Unit,
    /** Name only: the colour is assigned by rotation, as the WebUI does. */
    onCreate: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var createOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectDto?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectDto?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = if (moveMode) "Move to project" else "Group by project",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )

        // The groupings only make sense when filtering; a move target is a
        // project (or "No project"), never "All".
        if (!moveMode) {
            ProjectRow(
                leading = {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                name = "All projects",
                selected = activeProjectId == null,
                onClick = { onSelect(null) },
            )
            if (unassignedCount > 0) {
                ProjectRow(
                    leading = {
                        Icon(
                            Icons.Rounded.RemoveCircleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    name = "Unassigned",
                    badge = unassignedCount,
                    selected = activeProjectId == "",
                    onClick = { onSelect("") },
                )
            }
        } else {
            ProjectRow(
                leading = {
                    Icon(
                        Icons.Rounded.RemoveCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                name = "No project",
                selected = false,
                onClick = { onSelect(null) },
            )
        }

        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
            items(projects, key = { it.projectId }) { project ->
                ProjectRow(
                    leading = { ProjectDot(project.color) },
                    name = project.name,
                    selected = !moveMode && activeProjectId == project.projectId,
                    onClick = { onSelect(project.projectId) },
                    trailingMenu = if (moveMode) null else {
                        {
                            ProjectActionsMenu(
                                onRename = { renameTarget = project },
                                onDelete = { deleteTarget = project },
                            )
                        }
                    },
                )
            }

            // The create row lives inside the list, at the bottom, exactly where
            // its trigger was — the WebUI swaps its "+" button for an inline
            // input rather than opening a dialog, so a new project is typed in
            // place and saved with Enter.
            item(key = "new-project") {
                NewProjectRow(
                    creating = createOpen,
                    busy = busy,
                    onStart = { createOpen = true },
                    onCancel = { createOpen = false },
                    onConfirm = { name ->
                        onCreate(name)
                        createOpen = false
                    },
                )
            }
        }
        Box(Modifier.padding(bottom = 24.dp))
    }

    renameTarget?.let { project ->
        ProjectNameDialog(
            title = "Rename project",
            initial = project.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                onRename(project.projectId, name)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { project ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete project?") },
            text = { Text("\"${project.name}\" will be removed. Its sessions stay.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(project.projectId)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ProjectRow(
    leading: @Composable () -> Unit,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    badge: Int? = null,
    trailingMenu: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Shrink before the badge, so a long name never pushes the
                    // count off the row.
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badge != null) CountBadge(badge)
            }
        },
        leadingContent = leading,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                trailingMenu?.invoke()
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/**
 * A small circled count, sat beside a row's label.
 *
 * A bare number floating at the far edge reads as a separate column; a badge
 * attached to the name reads as belonging to it, which is what "3 unassigned"
 * means. The grey container keeps it quiet next to the label.
 */
@Composable
private fun CountBadge(count: Int) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

/** A project's colour dot; unknown/invalid colours fall back to the outline. */
@Composable
private fun ProjectDot(color: String?) {
    val tint = parseHexColor(color) ?: MaterialTheme.colorScheme.outline
    Box(
        Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(tint),
    )
}

/** The per-project overflow: rename and delete. */
@Composable
private fun ProjectActionsMenu(
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Rounded.MoreVert,
                contentDescription = "Project actions",
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, Modifier.size(18.dp)) },
                onClick = {
                    open = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete") },
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, Modifier.size(18.dp)) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

/**
 * The inline new-project row.
 *
 * Collapsed, it is the "New project" affordance. Expanded, the frame becomes a
 * real text field flanked by a confirm and a dismiss button, and it takes focus
 * so the keyboard is up — one tap from wanting a project to typing its name,
 * with no dialog in between. Enter saves, Escape backs out, the way the WebUI's
 * inline input behaves.
 */
@Composable
private fun NewProjectRow(
    creating: Boolean,
    busy: Boolean,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    if (!creating) {
        ListItem(
            headlineContent = { Text("New project") },
            leadingContent = {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(enabled = !busy, onClick = onStart),
        )
        return
    }

    var value by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    // Keyed on `creating`: the field appears and disappears with it, and the
    // focus request must land the moment it exists, not on first composition of
    // the collapsed row.
    LaunchedEffect(creating) { if (creating) focus.requestFocus() }

    // Enter and the tick both route here; while a create is in flight the field
    // is disabled, so the guard on `value` is the only other condition needed.
    val submit: () -> Unit = { if (value.isNotBlank() && !busy) onConfirm(value.trim()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            placeholder = { Text("Project name") },
            singleLine = true,
            enabled = !busy,
            shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus),
        )
        FilledIconButton(
            onClick = submit,
            enabled = value.isNotBlank() && !busy,
        ) {
            Icon(Icons.Rounded.Check, contentDescription = "Create project")
        }
        IconButton(onClick = onCancel) {
            Icon(Icons.Rounded.Close, contentDescription = "Cancel")
        }
    }
}

/** `#rgb`, `#rrggbb` and `#aarrggbb` from the server; null when unparseable. */
internal fun parseHexColor(value: String?): Color? {
    val hex = value?.trim()?.removePrefix("#") ?: return null
    if (hex.length != 3 && hex.length != 6 && hex.length != 8) return null
    // The whole parse is guarded: toLong(16) throws on a non-hex digit, and a
    // malformed colour from the server must not take the sheet down.
    return runCatching {
        val expanded = if (hex.length == 3) hex.map { "$it$it" }.joinToString("") else hex
        val argb = when (expanded.length) {
            6 -> 0xFF000000L or expanded.toLong(16)
            8 -> expanded.toLong(16)
            else -> return null
        }
        Color(argb.toInt())
    }.getOrNull()
}

@Composable
private fun ProjectNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text("Name") },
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

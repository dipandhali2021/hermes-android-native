package com.dipandhali.hermesnative.ui.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    onCreate: (String, String?) -> Unit,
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
                name = "All sessions",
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
                    trailing = "$unassignedCount",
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
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            open = false
                                            renameTarget = project
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Delete, contentDescription = null, Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            open = false
                                            deleteTarget = project
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        ListItem(
            headlineContent = { Text("New project…") },
            leadingContent = { Icon(Icons.Rounded.Add, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(enabled = !busy) { createOpen = true },
        )
        Box(Modifier.padding(bottom = 24.dp))
    }

    if (createOpen) {
        ProjectNameDialog(
            title = "New project",
            initial = "",
            onDismiss = { createOpen = false },
            onConfirm = { name ->
                onCreate(name, null)
                createOpen = false
            },
        )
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
    trailing: String? = null,
    trailingMenu: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = leading,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (trailing != null) {
                    Text(
                        text = trailing,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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

package com.dipandhali.hermesnative.ui.panels.spaces

import com.dipandhali.hermesnative.core.model.CheckpointDto
import com.dipandhali.hermesnative.core.model.RollbackFileChange
import com.dipandhali.hermesnative.core.model.WorkspaceDto

/**
 * The order a space sits at after a drag, expressed as the path list the server
 * wants.
 *
 * The server takes an ordered list of paths and appends any it was not told
 * about, so the move is computed here as a pure list operation and the result is
 * sent verbatim. Doing the reorder locally first means the list can animate to its
 * new order immediately, without waiting for the round trip to authorise a change
 * the user has already seen happen.
 *
 * Returns the list unchanged when either index is out of range or they are equal,
 * so a dropped drag that landed where it started is a no-op rather than a
 * request.
 */
fun reorderPaths(paths: List<String>, from: Int, to: Int): List<String> {
    if (from !in paths.indices || to !in paths.indices || from == to) return paths
    val mutable = paths.toMutableList()
    val moved = mutable.removeAt(from)
    mutable.add(to, moved)
    return mutable
}

/** The path list a workspace list would send to `/api/workspaces/reorder`. */
fun WorkspaceDto.reorderKey(): String? = path?.takeIf { it.isNotBlank() }

/**
 * Which workspace the registry marks active.
 *
 * The server never sets a per-row active flag on workspace rows, so the client
 * resolves it: the workspace the next conversation is aimed at ([pending]) if the
 * user has chosen one this session, otherwise the profile's last-used workspace
 * ([last]) as `/api/workspaces` reports it. Both are normalised — a blank string
 * is not a target — so a row is only ever marked when a real path matches.
 *
 * The WebUI derives the same thing from its live session's workspace; with no
 * session on the Spaces screen, the last-used workspace is the closest honest
 * equivalent, and it is the same "default location" the picker writes.
 */
fun activeWorkspacePath(pending: String?, last: String?): String? =
    pending?.takeIf { it.isNotBlank() } ?: last?.takeIf { it.isNotBlank() }

/**
 * Whether [workspace] is the one [activePath] names. A path-less row is never
 * active, so a malformed row cannot accidentally match a null target.
 */
fun WorkspaceDto.isActiveSpace(activePath: String?): Boolean =
    path != null && path == activePath

/**
 * The paths of [workspaces] in their current order, skipping any without a path.
 *
 * Rows without a path cannot be reordered server-side (the endpoint keys on
 * path), so they are dropped rather than sent as an empty string that the server
 * would silently ignore.
 */
fun orderedPaths(workspaces: List<WorkspaceDto>): List<String> =
    workspaces.mapNotNull { it.reorderKey() }

/**
 * A checkpoint row's secondary line: the short hash, the date, and the file count,
 * joined the way the WebUI shows them.
 *
 * Parts the server did not send are omitted rather than left as empty separators,
 * so a checkpoint with only a message reads as a single clean line instead of
 * "· · 0 files".
 */
fun checkpointSubtitle(checkpoint: CheckpointDto): String {
    val parts = buildList {
        checkpoint.shortHash?.let { add(it) }
        checkpoint.whenText?.let { add(it) }
        checkpoint.files?.takeIf { it > 0 }?.let { add("$it file" + if (it == 1) "" else "s") }
    }
    return parts.joinToString(" · ")
}

/** One changed file in a diff: the path plus a human word for its status. */
fun RollbackFileChange.statusLabel(): String = when (status?.lowercase()) {
    "deleted" -> "deleted"
    "modified" -> "modified"
    else -> status ?: "changed"
}

/**
 * The one-line result of a restore, for the snackbar.
 *
 * A restore can partly succeed — the server returns per-file errors alongside the
 * restored list — so the message reports both, and a restore that restored
 * nothing but errored reads as a failure rather than as "0 files restored".
 */
fun restoreSummary(ok: Boolean, restored: Int, errorCount: Int): String {
    if (!ok && restored == 0) return "Restore failed."
    val restoredPart = when (restored) {
        0 -> "Nothing to restore."
        1 -> "Restored 1 file."
        else -> "Restored $restored files."
    }
    return if (errorCount > 0) "$restoredPart $errorCount failed." else restoredPart
}

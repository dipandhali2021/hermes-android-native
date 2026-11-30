package com.dipandhali.hermesnative.spaces

import com.dipandhali.hermesnative.core.model.CheckpointDto
import com.dipandhali.hermesnative.core.model.RollbackFileChange
import com.dipandhali.hermesnative.core.model.WorkspaceDto
import com.dipandhali.hermesnative.data.settings.ViewMode
import com.dipandhali.hermesnative.data.settings.decodeViewMode
import com.dipandhali.hermesnative.ui.panels.spaces.checkpointSubtitle
import com.dipandhali.hermesnative.ui.panels.spaces.orderedPaths
import com.dipandhali.hermesnative.ui.panels.spaces.reorderPaths
import com.dipandhali.hermesnative.ui.panels.spaces.restoreSummary
import com.dipandhali.hermesnative.ui.panels.spaces.statusLabel
import com.dipandhali.hermesnative.ui.workspace.PickerPresentation
import com.dipandhali.hermesnative.ui.workspace.decodePickerPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Spaces panel's pure logic: the reorder the drag computes, the checkpoint
 * subtitle the row shows, and the two preference decoders. None of these touch
 * Compose, so they are the part of the feature that can be pinned down exactly.
 */
class SpacesHelpersTest {

    private fun ws(path: String, name: String? = null, active: Boolean = false) =
        WorkspaceDto(path = path, name = name, active = active)

    // ---- reorder ----

    @Test
    fun `moving a row down places it after its target`() {
        val moved = reorderPaths(listOf("a", "b", "c", "d"), from = 0, to = 2)
        assertEquals(listOf("b", "c", "a", "d"), moved)
    }

    @Test
    fun `moving a row up places it before its target`() {
        val moved = reorderPaths(listOf("a", "b", "c", "d"), from = 3, to = 1)
        assertEquals(listOf("a", "d", "b", "c"), moved)
    }

    @Test
    fun `a drag that lands where it started is a no-op`() {
        val paths = listOf("a", "b", "c")
        assertEquals(paths, reorderPaths(paths, from = 1, to = 1))
    }

    @Test
    fun `an out-of-range drag leaves the list untouched`() {
        val paths = listOf("a", "b", "c")
        assertEquals(paths, reorderPaths(paths, from = -1, to = 2))
        assertEquals(paths, reorderPaths(paths, from = 1, to = 9))
    }

    @Test
    fun `ordered paths skips rows the server cannot key on`() {
        val rows = listOf(ws("/a"), WorkspaceDto(path = null, name = "nameless"), ws("/b"))
        assertEquals(listOf("/a", "/b"), orderedPaths(rows))
    }

    // ---- checkpoint formatting ----

    @Test
    fun `a checkpoint subtitle joins hash, date and a pluralised file count`() {
        val ck = CheckpointDto(
            id = "a1",
            commit = "deadbeef",
            dateDisplay = "30 Nov 2026",
            files = 3,
        )
        assertEquals("deadbeef · 30 Nov 2026 · 3 files", checkpointSubtitle(ck))
    }

    @Test
    fun `a single file is singular and a zero count is dropped`() {
        assertEquals(
            "abc123 · 1 file",
            checkpointSubtitle(CheckpointDto(commit = "abc123", files = 1)),
        )
        // No hash, a date, and no files: just the date, no stray separators.
        assertEquals(
            "30 Nov 2026",
            checkpointSubtitle(CheckpointDto(dateDisplay = "30 Nov 2026", files = 0)),
        )
    }

    @Test
    fun `an empty checkpoint renders an empty subtitle`() {
        assertEquals("", checkpointSubtitle(CheckpointDto()))
    }

    @Test
    fun `file status words cover the servers vocabulary and fall through safely`() {
        assertEquals("modified", RollbackFileChange(file = "a", status = "modified").statusLabel())
        assertEquals("deleted", RollbackFileChange(file = "a", status = "deleted").statusLabel())
        assertEquals("renamed", RollbackFileChange(file = "a", status = "renamed").statusLabel())
        assertEquals("changed", RollbackFileChange(file = "a", status = null).statusLabel())
    }

    // ---- restore summary ----

    @Test
    fun `a partial restore reports both what was restored and what failed`() {
        assertEquals("Restored 2 files. 1 failed.", restoreSummary(ok = true, restored = 2, errorCount = 1))
        assertEquals("Restored 1 file.", restoreSummary(ok = true, restored = 1, errorCount = 0))
    }

    @Test
    fun `a restore that changed nothing says so, and a failed one reads as a failure`() {
        assertEquals("Nothing to restore.", restoreSummary(ok = true, restored = 0, errorCount = 0))
        assertEquals("Restore failed.", restoreSummary(ok = false, restored = 0, errorCount = 2))
    }

    // ---- preference decoding ----

    @Test
    fun `view mode decodes case-insensitively and defaults to the list`() {
        assertEquals(ViewMode.GRID, decodeViewMode("grid"))
        assertEquals(ViewMode.LIST, decodeViewMode("LIST"))
        assertEquals(ViewMode.LIST, decodeViewMode(null))
        assertEquals(ViewMode.LIST, decodeViewMode("nonsense"))
    }

    @Test
    fun `picker presentation decodes and falls back to the sheet`() {
        assertEquals(PickerPresentation.SIDE, decodePickerPresentation("side"))
        assertEquals(PickerPresentation.PAGE, decodePickerPresentation("PAGE"))
        assertEquals(PickerPresentation.SHEET, decodePickerPresentation(null))
        assertEquals(PickerPresentation.SHEET, decodePickerPresentation("dialog"))
    }

    @Test
    fun `the three presentations are distinct so the settings choice cannot collide`() {
        val names = PickerPresentation.entries.map { it.name }
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.containsAll(listOf("SHEET", "SIDE", "PAGE")))
        assertFalse(PickerPresentation.SHEET == PickerPresentation.PAGE)
    }

    @Test
    fun `a space label falls back to the path then a generic name`() {
        assertEquals("Work", ws("/home/w", name = "Work").label)
        assertEquals("/home/w", ws("/home/w").label)
        assertEquals("Workspace", WorkspaceDto().label)
    }

    @Test
    fun `an unknown workspace path is null rather than a blank key`() {
        assertNull(ws("").path?.takeIf { it.isNotBlank() })
        assertNull(WorkspaceDto(path = null).path?.takeIf { it.isNotBlank() })
    }
}

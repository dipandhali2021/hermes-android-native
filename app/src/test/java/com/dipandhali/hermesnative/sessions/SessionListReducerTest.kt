package com.dipandhali.hermesnative.sessions

import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.ui.sessions.SessionsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionListReducerTest {

    private fun row(id: String, pinned: Boolean = false, projectId: String? = null) =
        SessionRow(sessionId = id, title = id, pinned = pinned, projectId = projectId)

    @Test
    fun `unassigned count ignores rows with a project`() {
        val state = SessionsUiState(
            sessions = listOf(row("a", projectId = "p1"), row("b"), row("c", projectId = "  ")),
        )
        assertEquals(2, state.unassignedCount)
    }

    @Test
    fun `selectable ids are the visible rows only`() {
        val state = SessionsUiState(
            sessions = listOf(
                row("a", projectId = "p1"),
                row("b"),
                SessionRow(sessionId = "arch", archived = true),
            ),
        )
        // All-filter, no query: the archived row never appears in `visible`.
        assertEquals(listOf("a", "b"), state.selectableIds)
    }

    @Test
    fun `selectable ids honour the active project filter`() {
        val state = SessionsUiState(
            sessions = listOf(row("a", projectId = "p1"), row("b")),
            activeProjectId = "p1",
        )
        assertEquals(listOf("a"), state.selectableIds)
    }

    @Test
    fun `visible ignores the project filter so Home is not narrowed`() {
        val state = SessionsUiState(
            sessions = listOf(row("a", projectId = "p1"), row("b")),
            activeProjectId = "p1",
        )
        // `visible` is the shared bucket+query view (Home reads it); the project
        // filter lives only in `sessionsVisible`.
        assertEquals(listOf("a", "b"), state.visible.map { it.sessionId })
        assertEquals(listOf("a"), state.sessionsVisible.map { it.sessionId })
    }

    @Test
    fun `projectFilterLabel reads the project name`() {
        val state = SessionsUiState(
            activeProjectId = "p1",
            projects = listOf(com.dipandhali.hermesnative.core.model.ProjectDto("p1", "Work")),
        )
        assertEquals("Work", state.projectLabelForTest())
    }

    @Test
    fun `selection starts empty and exits clean`() {
        val initial = SessionsUiState()
        assertFalse(initial.selectionMode)
        assertTrue(initial.selected.isEmpty())
    }

    private fun SessionsUiState.projectLabelForTest(): String = when (val f = projectFilter) {
        com.dipandhali.hermesnative.ui.sessions.ProjectFilter.All -> "All sessions"
        com.dipandhali.hermesnative.ui.sessions.ProjectFilter.Unassigned -> "Unassigned"
        is com.dipandhali.hermesnative.ui.sessions.ProjectFilter.Project ->
            projects.firstOrNull { it.projectId == f.projectId }?.name ?: "Project"
    }
}

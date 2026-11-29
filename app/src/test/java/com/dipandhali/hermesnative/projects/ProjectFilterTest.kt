package com.dipandhali.hermesnative.projects

import com.dipandhali.hermesnative.core.model.ProjectDto
import com.dipandhali.hermesnative.core.model.ProjectsResponse
import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.ui.sessions.ProjectFilter
import com.dipandhali.hermesnative.ui.sessions.projectFilterColor
import com.dipandhali.hermesnative.ui.sessions.projectFilterFor
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectFilterTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun row(id: String, projectId: String? = null, archived: Boolean = false) =
        SessionRow(sessionId = id, title = id, projectId = projectId, archived = archived)

    @Test
    fun `projects response decodes`() {
        val res = json.decodeFromString(
            ProjectsResponse.serializer(),
            """{"projects":[{"project_id":"p1","name":"Work","color":"#ff0000"},
                {"project_id":"p2","name":"Home"}],"active_profile":"default"}""",
        )
        assertEquals(2, res.projects.size)
        assertEquals("p1", res.projects[0].projectId)
        assertEquals("#ff0000", res.projects[0].color)
        assertEquals("default", res.activeProfile)
    }

    @Test
    fun `session row decodes project_id`() {
        val row = json.decodeFromString(
            SessionRow.serializer(),
            """{"session_id":"s1","project_id":"p9"}""",
        )
        assertEquals("p9", row.projectId)
    }

    @Test
    fun `all filter keeps every row`() {
        val rows = listOf(row("a", "p1"), row("b"), row("c", "p2"))
        assertEquals(3, rows.filter { ProjectFilter.All.matches(it) }.size)
    }

    @Test
    fun `unassigned keeps only rows without a project`() {
        val rows = listOf(row("a", "p1"), row("b"), row("c", "p2"))
        val kept = rows.filter { ProjectFilter.Unassigned.matches(it) }
        assertEquals(listOf("b"), kept.map { it.sessionId })
    }

    @Test
    fun `a project id keeps only its rows`() {
        val rows = listOf(row("a", "p1"), row("b"), row("c", "p2"))
        val kept = rows.filter { ProjectFilter.Project("p1").matches(it) }
        assertEquals(listOf("a"), kept.map { it.sessionId })
    }

    @Test
    fun `blank project id is treated as unassigned`() {
        assertTrue(ProjectFilter.Unassigned.matches(row("a", "  ")))
        assertFalse(ProjectFilter.Unassigned.matches(row("a", "p1")))
    }

    @Test
    fun `projectFilterFor maps null and sentinel to the right filter`() {
        assertEquals(ProjectFilter.All, projectFilterFor(null))
        assertEquals(ProjectFilter.Unassigned, projectFilterFor(""))
        assertEquals(ProjectFilter.Project("p1"), projectFilterFor("p1"))
    }

    @Test
    fun `only a real project gives the filter button a colour`() {
        val projects = listOf(ProjectDto("p1", "Work", color = "#7cb9ff"))
        // All and Unassigned have no colour of their own; only a specific
        // project tints the control.
        assertEquals(null, projectFilterColor(ProjectFilter.All, projects))
        assertEquals(null, projectFilterColor(ProjectFilter.Unassigned, projects))
        assertEquals("#7cb9ff", projectFilterColor(ProjectFilter.Project("p1"), projects))
    }

    @Test
    fun `a project with no colour, or one not in the catalog, gives null`() {
        val projects = listOf(ProjectDto("p1", "Work"))
        assertEquals(null, projectFilterColor(ProjectFilter.Project("p1"), projects))
        assertEquals(null, projectFilterColor(ProjectFilter.Project("missing"), projects))
    }
}

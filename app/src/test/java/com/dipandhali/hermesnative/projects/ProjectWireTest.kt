package com.dipandhali.hermesnative.projects

import androidx.compose.ui.graphics.Color
import com.dipandhali.hermesnative.core.model.ProjectEnvelope
import com.dipandhali.hermesnative.core.model.ProjectsResponse
import com.dipandhali.hermesnative.core.model.ShareResponse
import com.dipandhali.hermesnative.ui.sessions.parseHexColor
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProjectWireTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `projects list decodes the colors the server sends`() {
        val res = json.decodeFromString(
            ProjectsResponse.serializer(),
            """{"projects":[{"project_id":"p1","name":"Work","color":"#B8860B"},
                {"project_id":"p2","name":"Home"}],"active_profile":"default"}""",
        )
        assertEquals("#B8860B", res.projects[0].color)
        assertNull(res.projects[1].color)
    }

    @Test
    fun `create envelope decodes`() {
        val env = json.decodeFromString(
            ProjectEnvelope.serializer(),
            """{"ok":true,"project":{"project_id":"p1","name":"Work"}}""",
        )
        assertEquals(true, env.ok)
        assertEquals("p1", env.project?.projectId)
    }

    @Test
    fun `share response decodes the absolute url`() {
        val res = json.decodeFromString(
            ShareResponse.serializer(),
            """{"ok":true,"share":{"token":"abc","url":"/share/abc","title":"T",
                "message_count":4,"created_at":1.0}}""",
        )
        assertEquals("/share/abc", res.share?.url)
        assertEquals(4, res.share?.messageCount)
    }

    @Test
    fun `hex parsing accepts the shapes the server allows`() {
        assertEquals(Color(0xFFB8860B), parseHexColor("#B8860B"))
        assertEquals(Color(0xFFFF0000), parseHexColor("#f00"))
        assertEquals(Color(0x80FF0000), parseHexColor("#80ff0000"))
        assertNull(parseHexColor(null))
        assertNull(parseHexColor(""))
        assertNull(parseHexColor("not-a-color"))
        assertNull(parseHexColor("#12345"))
    }
}

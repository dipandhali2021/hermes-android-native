package com.dipandhali.hermesnative.sessions

import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.ui.sessions.SessionSource
import com.dipandhali.hermesnative.ui.sessions.source
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionSourceTest {

    private fun row(
        isCliSession: Boolean = false,
        isMessagingSession: Boolean = false,
        sessionSource: String? = null,
        sourceTag: String? = null,
        rawSource: String? = null,
        sourceLabel: String? = null,
    ) = SessionRow(
        sessionId = "s",
        isCliSession = isCliSession,
        isMessagingSession = isMessagingSession,
        sessionSource = sessionSource,
        sourceTag = sourceTag,
        rawSource = rawSource,
        sourceLabel = sourceLabel,
    )

    @Test
    fun `plain row is chat`() {
        assertEquals(SessionSource.CHAT, row().source())
    }

    @Test
    fun `is_cli_session true is cli`() {
        assertEquals(SessionSource.CLI, row(isCliSession = true).source())
    }

    @Test
    fun `source tag cli is cli even without the flag`() {
        assertEquals(SessionSource.CLI, row(sourceTag = "cli").source())
        assertEquals(SessionSource.CLI, row(sessionSource = "tui").source())
        assertEquals(SessionSource.CLI, row(rawSource = "acp").source())
    }

    @Test
    fun `webui tag wins over the cli flag`() {
        assertEquals(
            SessionSource.CHAT,
            row(isCliSession = true, sessionSource = "webui").source(),
        )
        assertEquals(
            SessionSource.CHAT,
            row(isCliSession = true, sourceTag = "webui").source(),
        )
    }

    @Test
    fun `messaging wins over the cli flag`() {
        assertEquals(
            SessionSource.CHAT,
            row(isCliSession = true, isMessagingSession = true).source(),
        )
        assertEquals(
            SessionSource.CHAT,
            row(isCliSession = true, sessionSource = "messaging").source(),
        )
    }

    @Test
    fun `cron webhook kanban subagent are chat`() {
        for (tag in listOf("cron", "webhook", "kanban", "tool", "api", "subagent")) {
            assertEquals("tag=$tag", SessionSource.CHAT, row(sourceTag = tag).source())
        }
    }

    @Test
    fun `case and spacing are ignored`() {
        assertEquals(SessionSource.CLI, row(sourceTag = "  CLI ").source())
        assertEquals(SessionSource.CHAT, row(isCliSession = true, sourceTag = " WebUI ").source())
    }
}

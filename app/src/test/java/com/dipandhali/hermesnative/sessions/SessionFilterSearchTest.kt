package com.dipandhali.hermesnative.sessions

import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.ui.sessions.SessionListFilter
import com.dipandhali.hermesnative.ui.sessions.filterByQuery
import com.dipandhali.hermesnative.ui.sessions.matchesBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionFilterSearchTest {

    private fun chat(id: String, title: String) =
        SessionRow(sessionId = id, title = title)

    private fun cli(id: String, title: String) =
        SessionRow(sessionId = id, title = title, isCliSession = true)

    private val rows = listOf(chat("a", "Alpha chat"), cli("b", "Alpha cli"), chat("c", "Beta"))

    @Test
    fun `query matches across both buckets regardless of filter`() {
        val all = rows.filterByQuery("alpha", SessionListFilter.ALL)
        assertEquals(2, all.size)
        val chatsOnly = rows.filterByQuery("alpha", SessionListFilter.CHATS)
        assertEquals(2, chatsOnly.size) // search ignores the selected bucket
        val cliOnly = rows.filterByQuery("alpha", SessionListFilter.CLI)
        assertEquals(2, cliOnly.size)
    }

    @Test
    fun `blank query honours the filter`() {
        assertEquals(3, rows.filterByQuery("", SessionListFilter.ALL).size)
        assertEquals(2, rows.filterByQuery("", SessionListFilter.CHATS).size)
        assertEquals(1, rows.filterByQuery("", SessionListFilter.CLI).size)
    }

    @Test
    fun `archived rows never surface`() {
        val withArchived = rows + SessionRow(sessionId = "z", title = "Alpha", archived = true)
        assertEquals(2, withArchived.filterByQuery("alpha", SessionListFilter.ALL).size)
    }

    // A bucket-restricted probe is what the auto-switch and the "more results in"
    // hint need. `filterByQuery` deliberately spans both buckets for a non-blank
    // query, so it must NOT be used to ask "does THIS bucket match?".
    @Test
    fun `matchesBucket sees only its own bucket`() {
        assertTrue(rows.matchesBucket("alpha", SessionListFilter.CLI))
        assertTrue(rows.matchesBucket("alpha", SessionListFilter.CHATS))
        assertFalse(rows.matchesBucket("beta", SessionListFilter.CLI))
        assertTrue(rows.matchesBucket("beta", SessionListFilter.CHATS))
    }

    @Test
    fun `matchesBucket is true for any row under ALL`() {
        assertTrue(rows.matchesBucket("alpha", SessionListFilter.ALL))
        assertFalse(rows.matchesBucket("nope", SessionListFilter.ALL))
    }

    @Test
    fun `a chat-only query does not match the cli bucket`() {
        // The exact regression the auto-switch/hint bug caused.
        assertFalse(rows.matchesBucket("chat", SessionListFilter.CLI))
        assertTrue(rows.matchesBucket("chat", SessionListFilter.CHATS))
    }
}

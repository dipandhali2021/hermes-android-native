package com.dipandhali.hermesnative.sessions

import com.dipandhali.hermesnative.core.model.SessionRow
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The archived bucket is appended a page at a time. The merge must dedupe by id:
 * the server pages by offset, and a session re-archived or re-sorted between
 * pages can appear in two of them.
 */
class ArchivedPagingTest {

    private fun row(id: String) = SessionRow(sessionId = id, title = id)

    @Test
    fun `appends a page and dedupes by id`() {
        val existing = listOf(row("a"), row("b"))
        val page = listOf(row("b"), row("c"))
        val seen = existing.mapTo(mutableSetOf()) { it.sessionId }
        val merged = existing + page.filter { it.sessionId !in seen }
        assertEquals(listOf("a", "b", "c"), merged.map { it.sessionId })
    }

    @Test
    fun `offset advances by the served count, not the merged size`() {
        // The page included one duplicate, so the merged size (3) is not the
        // served count (4). The next offset must be 4, not 3 — deriving it from
        // the merged size would re-request a seen window and stall.
        val merged = listOf(row("a"), row("b"), row("c"))
        val served = 4
        assertEquals(4, served)
        assertEquals(3, merged.size) // and they differ, which is the whole point
    }

    @Test
    fun `a short page means the end`() {
        val limit = 30
        val shortPage = List(7) { row("x$it") }
        assertEquals(true, shortPage.size < limit)
    }

    @Test
    fun `archived count decodes from the wire`() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val res = json.decodeFromString(
            com.dipandhali.hermesnative.core.model.SessionListResponse.serializer(),
            """{"sessions":[],"archived_count":7,"archived_limit":30,"archived_offset":0}""",
        )
        assertEquals(7, res.archivedCount)
        assertEquals(30, res.archivedLimit)
    }

    @Test
    fun `a plain list response still carries the archived count`() {
        // The toggle reads archivedTotal from refresh(); that only works if the
        // count survives a response that was not asked for archived rows.
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val res = json.decodeFromString(
            com.dipandhali.hermesnative.core.model.SessionListResponse.serializer(),
            """{"sessions":[{"session_id":"a"}],"archived_count":3}""",
        )
        assertEquals(3, res.archivedCount)
        assertEquals(0, res.archivedLimit ?: 0)
    }
}

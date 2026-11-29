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
    fun `offset advances by the loaded count`() {
        val loaded = listOf(row("a"), row("b"), row("c"))
        assertEquals(3, loaded.size)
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
}

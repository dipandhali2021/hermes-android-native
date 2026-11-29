package com.dipandhali.hermesnative.net

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The archived paging rides on the same `/api/sessions` call, so the query
 * string has to be exactly right for every combination: a stray "?" or a
 * missing "&" turns a page fetch into a full-list fetch or a 400.
 *
 * The builder is private to [com.dipandhali.hermesnative.core.net.HermesApi], so
 * this mirrors its expression and asserts the shapes rather than reaching in.
 */
class SessionsQueryTest {

    private fun query(
        includeArchived: Boolean,
        archivedLimit: Int?,
        archivedOffset: Int?,
    ): String = "api/sessions" + buildList {
        if (includeArchived) add("include_archived=1")
        if (archivedLimit != null) add("archived_limit=$archivedLimit")
        if (archivedOffset != null) add("archived_offset=$archivedOffset")
    }.joinToString(separator = "&", prefix = "?").takeIf { it != "?" }.orEmpty()

    @Test
    fun `no arguments is the bare path`() {
        assertEquals("api/sessions", query(false, null, null))
    }

    @Test
    fun `include only`() {
        assertEquals("api/sessions?include_archived=1", query(true, null, null))
    }

    @Test
    fun `full paging`() {
        assertEquals(
            "api/sessions?include_archived=1&archived_limit=30&archived_offset=60",
            query(true, 30, 60),
        )
    }

    @Test
    fun `offset zero still emits`() {
        assertEquals(
            "api/sessions?include_archived=1&archived_limit=30&archived_offset=0",
            query(true, 30, 0),
        )
    }
}

package com.dipandhali.hermesnative.net

import com.dipandhali.hermesnative.core.model.SessionDetail
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionDetailReadOnlyTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `read_only spelling decodes`() {
        val detail = json.decodeFromString(
            SessionDetail.serializer(),
            """{"session_id":"s","read_only":true}""",
        )
        assertTrue(detail.isReadOnly)
    }

    @Test
    fun `is_read_only spelling decodes`() {
        val detail = json.decodeFromString(
            SessionDetail.serializer(),
            """{"session_id":"s","is_read_only":true}""",
        )
        assertTrue(detail.isReadOnly)
    }

    @Test
    fun `absent means writable`() {
        val detail = json.decodeFromString(
            SessionDetail.serializer(),
            """{"session_id":"s"}""",
        )
        assertFalse(detail.isReadOnly)
    }
}

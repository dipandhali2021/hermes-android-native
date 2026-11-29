package com.dipandhali.hermesnative.net

import com.dipandhali.hermesnative.core.net.HermesApi
import com.dipandhali.hermesnative.ui.sessions.SessionSource
import com.dipandhali.hermesnative.ui.sessions.source
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionSourceWireTest {

    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer(); server.start() }
    @After fun tearDown() { server.close() }

    private val payload = """
        {
          "sessions": [
            {"session_id":"w1","title":"From browser","session_source":"webui","is_cli_session":false},
            {"session_id":"c1","title":"From terminal","source_tag":"cli","is_cli_session":true},
            {"session_id":"m1","title":"Telegram","session_source":"messaging","is_messaging_session":true,"is_cli_session":true},
            {"session_id":"x1","title":"Old server row"}
          ],
          "webui_session_count": 3,
          "cli_session_count": 1
        }
    """.trimIndent()

    @Test
    fun `server source fields decide the bucket`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(payload).build())
        val response = HermesApi(OkHttpClient())
            .sessions(server.url("/").toString())
            .getOrThrow()
        val byId = response.sessions.associateBy { it.sessionId }

        assertEquals(SessionSource.CHAT, byId.getValue("w1").source())
        assertEquals(SessionSource.CLI, byId.getValue("c1").source())
        assertEquals(SessionSource.CHAT, byId.getValue("m1").source())
        assertEquals(SessionSource.CHAT, byId.getValue("x1").source())
        assertEquals(1, response.cliSessionCount)
    }

    @Test
    fun `read_only decodes from either server spelling`() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """{"sessions":[
                    {"session_id":"r1","read_only":true},
                    {"session_id":"r2","is_read_only":true},
                    {"session_id":"r3"}
                ]}""",
            ).build(),
        )
        val byId = HermesApi(OkHttpClient())
            .sessions(server.url("/").toString())
            .getOrThrow()
            .sessions.associateBy { it.sessionId }
        assertTrue(byId.getValue("r1").isReadOnly)
        assertTrue(byId.getValue("r2").isReadOnly)
        assertFalse(byId.getValue("r3").isReadOnly)
    }
}

package com.dipandhali.hermesnative.share

import com.dipandhali.hermesnative.data.share.absoluteAgainst
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The share sheet needs a URL that opens somewhere. The server sends a
 * server-relative path (`/share/<token>`), so it must be resolved against the
 * base the app is talking to before it is handed out.
 */
class ShareUrlTest {

    @Test
    fun `rooted path joins onto the origin`() {
        assertEquals("https://hermes.example/share/abc", "/share/abc".absoluteAgainst("https://hermes.example"))
    }

    @Test
    fun `a base with a trailing slash does not double it`() {
        assertEquals("https://hermes.example/share/abc", "/share/abc".absoluteAgainst("https://hermes.example/"))
    }

    @Test
    fun `a bare relative path gets a separator`() {
        assertEquals("https://hermes.example/share/abc", "share/abc".absoluteAgainst("https://hermes.example"))
    }

    @Test
    fun `an already absolute url is untouched`() {
        assertEquals(
            "https://cdn.example/share/abc",
            "https://cdn.example/share/abc".absoluteAgainst("https://hermes.example"),
        )
    }

    @Test
    fun `a base with a path prefix is preserved`() {
        assertEquals(
            "http://10.0.0.2:8080/hermes/share/abc",
            "/share/abc".absoluteAgainst("http://10.0.0.2:8080/hermes"),
        )
    }
}

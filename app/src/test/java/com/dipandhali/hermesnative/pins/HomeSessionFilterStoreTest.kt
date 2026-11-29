package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.data.settings.decodeHomeSessionFilter
import com.dipandhali.hermesnative.ui.sessions.SessionSource
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSessionFilterStoreTest {

    @Test fun `absent defaults to chat`() =
        assertEquals(SessionSource.CHAT, decodeHomeSessionFilter(null))

    @Test fun `unknown defaults to chat`() =
        assertEquals(SessionSource.CHAT, decodeHomeSessionFilter("garbage"))

    @Test fun `cli round-trips`() =
        assertEquals(SessionSource.CLI, decodeHomeSessionFilter("CLI"))

    @Test fun `chat round-trips`() =
        assertEquals(SessionSource.CHAT, decodeHomeSessionFilter("CHAT"))
}

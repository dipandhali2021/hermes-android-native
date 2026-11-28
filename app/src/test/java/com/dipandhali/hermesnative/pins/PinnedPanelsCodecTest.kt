package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.data.settings.PinnedPanelsCodec
import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedPanelsCodecTest {

    @Test
    fun `decode trims drops blanks and dedupes preserving order`() {
        assertEquals(
            listOf("LOGS", "KANBAN", "TASKS"),
            PinnedPanelsCodec.decode(" LOGS, ,KANBAN,LOGS,TASKS "),
        )
    }

    @Test
    fun `decode null and blank are empty`() {
        assertEquals(emptyList<String>(), PinnedPanelsCodec.decode(null))
        assertEquals(emptyList<String>(), PinnedPanelsCodec.decode("  ,  "))
    }

    @Test
    fun `encode round trips order and drops blanks`() {
        assertEquals("LOGS,KANBAN", PinnedPanelsCodec.encode(listOf(" LOGS ", "", "KANBAN", "LOGS")))
        assertEquals("", PinnedPanelsCodec.encode(emptyList()))
    }
}

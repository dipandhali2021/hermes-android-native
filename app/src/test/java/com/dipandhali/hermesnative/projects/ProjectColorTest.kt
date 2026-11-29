package com.dipandhali.hermesnative.projects

import com.dipandhali.hermesnative.ui.sessions.ProjectColors
import com.dipandhali.hermesnative.ui.sessions.nextProjectColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * New projects must land on different colours, the way the WebUI rotates its
 * palette. The failure this guards is every project defaulting to one grey.
 */
class ProjectColorTest {

    @Test
    fun `the first eight creates are all different`() {
        val first8 = (0 until ProjectColors.size).map { nextProjectColor(it) }
        assertEquals(ProjectColors.size, first8.toSet().size)
    }

    @Test
    fun `the palette is the WebUI's order`() {
        assertEquals("#7cb9ff", nextProjectColor(0))
        assertEquals("#f5c542", nextProjectColor(1))
        assertEquals("#e94560", nextProjectColor(2))
    }

    @Test
    fun `it wraps after the palette is exhausted`() {
        assertEquals(nextProjectColor(0), nextProjectColor(ProjectColors.size))
        assertEquals(nextProjectColor(1), nextProjectColor(ProjectColors.size + 1))
    }

    @Test
    fun `consecutive creates never repeat`() {
        for (count in 0 until 40) {
            assertNotEquals(
                "count=$count",
                nextProjectColor(count),
                nextProjectColor(count + 1),
            )
        }
    }

    @Test
    fun `a negative or zero count still yields a real colour`() {
        assertEquals(ProjectColors.first(), nextProjectColor(0))
        assertEquals(ProjectColors.last(), nextProjectColor(-1))
    }

    @Test
    fun `every palette entry is a six-digit hex`() {
        ProjectColors.forEach { hex ->
            assert(hex.matches(Regex("#[0-9a-fA-F]{6}"))) { "bad hex: $hex" }
        }
    }
}

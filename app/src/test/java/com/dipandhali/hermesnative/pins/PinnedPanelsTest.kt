package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.ui.home.PinChange
import com.dipandhali.hermesnative.ui.home.decodePinnedKinds
import com.dipandhali.hermesnative.ui.home.restorePinned
import com.dipandhali.hermesnative.ui.home.togglePinned
import com.dipandhali.hermesnative.ui.panels.PanelKind
import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedPanelsTest {
    private val kanban = PanelKind.KANBAN
    private val logs = PanelKind.LOGS
    private val tasks = PanelKind.TASKS
    private val insights = PanelKind.INSIGHTS
    private val skills = PanelKind.SKILLS

    @Test
    fun `toggle appends to the end`() {
        assertEquals(PinChange.Pinned(listOf(kanban, logs)), togglePinned(listOf(kanban), logs))
    }

    @Test
    fun `toggle a pinned kind removes it and returns its index`() {
        assertEquals(
            PinChange.Unpinned(listOf(kanban), 1),
            togglePinned(listOf(kanban, logs), logs),
        )
    }

    @Test
    fun `a fifth pin is refused`() {
        val four = listOf(kanban, logs, tasks, insights)
        assertEquals(PinChange.LimitReached, togglePinned(four, skills))
    }

    @Test
    fun `toggling a pinned kind at the cap unpins instead of refusing`() {
        val four = listOf(kanban, logs, tasks, insights)
        assertEquals(
            PinChange.Unpinned(listOf(kanban, tasks, insights), 1),
            togglePinned(four, logs),
        )
    }

    @Test
    fun `restore inserts at the original index`() {
        assertEquals(
            PinChange.Pinned(listOf(kanban, logs, tasks)),
            restorePinned(listOf(kanban, tasks), logs, 1),
        )
    }

    @Test
    fun `restore clamps an out of range index`() {
        assertEquals(
            PinChange.Pinned(listOf(kanban, logs)),
            restorePinned(listOf(kanban), logs, 99),
        )
    }

    @Test
    fun `restore is refused when the list is full`() {
        val four = listOf(kanban, logs, tasks, insights)
        assertEquals(PinChange.LimitReached, restorePinned(four, skills, 0))
    }

    @Test
    fun `restore is a no-op when the kind is already present`() {
        assertEquals(
            PinChange.Pinned(listOf(kanban, logs)),
            restorePinned(listOf(kanban, logs), logs, 0),
        )
    }

    @Test
    fun `decode kinds drops unknown names and caps at four`() {
        assertEquals(
            listOf(kanban, logs, tasks, insights),
            decodePinnedKinds(listOf("KANBAN", "NOPE", "LOGS", "TASKS", "INSIGHTS", "SKILLS")),
        )
    }
}

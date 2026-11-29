package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.data.settings.PinnedPanelsStore
import com.dipandhali.hermesnative.ui.home.PinnedPanelsEffect
import com.dipandhali.hermesnative.ui.home.PinnedPanelsViewModel
import com.dipandhali.hermesnative.ui.panels.PanelKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PinnedPanelsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeStore(
        initial: List<String> = emptyList(),
        private val delayMillis: Long = 0,
    ) : PinnedPanelsStore {
        val state = MutableStateFlow(initial)
        override val pinnedPanels: Flow<List<String>> = state
        override suspend fun setPinnedPanels(names: List<String>) {
            if (delayMillis > 0) delay(delayMillis)
            state.value = names
        }
    }

    @Test
    fun `initial names decode to known kinds in order`() = runTest(dispatcher) {
        val vm = PinnedPanelsViewModel(FakeStore(listOf("KANBAN", "NOPE", "LOGS")))
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN, PanelKind.LOGS), vm.pinned.value)
    }

    @Test
    fun `toggle appends and persists`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN, PanelKind.LOGS), vm.pinned.value)
        assertEquals(listOf("KANBAN", "LOGS"), store.state.value)
    }

    @Test
    fun `pinning emits a confirmation effect on the pin path`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        advanceUntilIdle()
        // Only the pin path confirms; the unpin path emits Undo instead.
        assertEquals(PinnedPanelsEffect.Pinned(PanelKind.LOGS), vm.effects.first())
    }

    @Test
    fun `toggling a pinned kind unpins and emits Undo`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN), vm.pinned.value)
        assertEquals(PinnedPanelsEffect.Unpinned(PanelKind.LOGS, 1), vm.effects.first())
    }

    @Test
    fun `a fifth pin is refused and persists nothing`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS", "TASKS", "INSIGHTS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.SKILLS)
        advanceUntilIdle()
        assertEquals(PinnedPanelsEffect.LimitReached, vm.effects.first())
        assertEquals(listOf("KANBAN", "LOGS", "TASKS", "INSIGHTS"), store.state.value)
    }

    @Test
    fun `undo restores the unpinned kind at its old index`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS", "TASKS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN, PanelKind.TASKS), vm.pinned.value)
        assertEquals(PinnedPanelsEffect.Unpinned(PanelKind.LOGS, 1), vm.effects.first())
        vm.undoUnpin(PanelKind.LOGS, 1)
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN, PanelKind.LOGS, PanelKind.TASKS), vm.pinned.value)
    }

    @Test
    fun `undo is refused when another pin refilled the slot`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS", "TASKS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS) // unpin; the effect carries LOGS and its index
        advanceUntilIdle()
        assertEquals(PinnedPanelsEffect.Unpinned(PanelKind.LOGS, 1), vm.effects.first())
        vm.toggle(PanelKind.INSIGHTS)
        vm.toggle(PanelKind.SKILLS) // 4 pins
        advanceUntilIdle()
        // Drain the two pin confirmations; the refusal is the effect after them.
        assertEquals(PinnedPanelsEffect.Pinned(PanelKind.INSIGHTS), vm.effects.first())
        assertEquals(PinnedPanelsEffect.Pinned(PanelKind.SKILLS), vm.effects.first())
        vm.undoUnpin(PanelKind.LOGS, 1)
        advanceUntilIdle()
        assertEquals(PinnedPanelsEffect.LimitReached, vm.effects.first())
        assertEquals(
            listOf(PanelKind.KANBAN, PanelKind.TASKS, PanelKind.INSIGHTS, PanelKind.SKILLS),
            vm.pinned.value,
        )
    }

    @Test
    fun `undo targets the requested unpin when two are in flight`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS", "TASKS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        vm.toggle(PanelKind.KANBAN)
        advanceUntilIdle()
        vm.undoUnpin(PanelKind.LOGS, 1)
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.TASKS, PanelKind.LOGS), vm.pinned.value)
    }

    @Test
    fun `concurrent toggles are serialized`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN"), delayMillis = 50)
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        vm.toggle(PanelKind.TASKS)
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN, PanelKind.LOGS, PanelKind.TASKS), vm.pinned.value)
        assertEquals(listOf("KANBAN", "LOGS", "TASKS"), store.state.value)
    }
}

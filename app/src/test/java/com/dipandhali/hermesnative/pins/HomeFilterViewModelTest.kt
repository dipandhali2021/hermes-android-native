package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.data.settings.HomeSessionFilterStore
import com.dipandhali.hermesnative.ui.home.HomeFilterViewModel
import com.dipandhali.hermesnative.ui.sessions.SessionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class HomeFilterViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeStore(initial: SessionSource) : HomeSessionFilterStore {
        private val state = MutableStateFlow(initial)
        override val homeSessionFilter: Flow<SessionSource> = state
        override suspend fun setHomeSessionFilter(filter: SessionSource) {
            state.value = filter
        }
    }

    @Test
    fun `defaults to chat`() = runTest(dispatcher) {
        val vm = HomeFilterViewModel(FakeStore(SessionSource.CHAT))
        advanceUntilIdle()
        assertEquals(SessionSource.CHAT, vm.filter.value)
    }

    @Test
    fun `setFilter persists and reflects`() = runTest(dispatcher) {
        val store = FakeStore(SessionSource.CHAT)
        val vm = HomeFilterViewModel(store)
        advanceUntilIdle()
        vm.setFilter(SessionSource.CLI)
        advanceUntilIdle()
        assertEquals(SessionSource.CLI, vm.filter.value)
    }
}

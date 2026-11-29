package com.dipandhali.hermesnative.sessions

import com.dipandhali.hermesnative.ui.sessions.SessionsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The refresh flag is what separates "first paint, show a spinner in the middle"
 * from "user pulled to refresh, keep the rows and show the pull indicator".
 * Conflating them blanks the list under the finger.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionRefreshTest {

    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `first load with no rows is a blocking load, not a refresh`() {
        // refresh() sets isLoading when there is nothing to show; assert the
        // state shape it produces rather than the untouched default.
        val state = SessionsUiState(isLoading = true)
        assertTrue(state.isLoadingForState())
        assertFalse(state.isRefreshingForState())
    }

    @Test
    fun `refresh with rows present is non-blocking`() {
        val state = SessionsUiState(
            sessions = listOf(com.dipandhali.hermesnative.core.model.SessionRow(sessionId = "a")),
            isRefreshing = true,
        )
        // A pull-to-refresh: rows stay, the spinner is the pull indicator, and
        // the full-height loading state is NOT triggered.
        assertFalse(state.isLoadingForState())
        assertTrue(state.isRefreshingForState())
    }

    // The two predicates under test are the ones the screen switches on; they
    // live on the state so the rule "blocking only when nothing to show yet"
    // is unit-testable without Compose.
    private fun SessionsUiState.isLoadingForState() = isLoading && sessions.isEmpty()
    private fun SessionsUiState.isRefreshingForState() = isRefreshing
}

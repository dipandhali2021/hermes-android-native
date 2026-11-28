package com.dipandhali.hermesnative.data.settings

import kotlinx.coroutines.flow.Flow

/** The persisted home shortcuts, kept narrow so the home view model needs only this. */
interface PinnedPanelsStore {
    val pinnedPanels: Flow<List<String>>
    suspend fun setPinnedPanels(names: List<String>)
}

package com.dipandhali.hermesnative.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dipandhali.hermesnative.data.settings.HomeSessionFilterStore
import com.dipandhali.hermesnative.ui.sessions.SessionSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The Home Chat/CLI switch. The selection outlives the process, so it lives in the store. */
@HiltViewModel
class HomeFilterViewModel @Inject constructor(
    private val store: HomeSessionFilterStore,
) : ViewModel() {

    val filter: StateFlow<SessionSource> = store.homeSessionFilter
        .stateIn(viewModelScope, SharingStarted.Eagerly, SessionSource.CHAT)

    fun setFilter(filter: SessionSource) {
        viewModelScope.launch { store.setHomeSessionFilter(filter) }
    }
}

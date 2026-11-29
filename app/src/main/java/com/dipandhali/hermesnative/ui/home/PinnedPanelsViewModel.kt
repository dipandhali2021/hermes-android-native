package com.dipandhali.hermesnative.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dipandhali.hermesnative.data.settings.PinnedPanelsStore
import com.dipandhali.hermesnative.ui.panels.PanelKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltViewModel
class PinnedPanelsViewModel @Inject constructor(
    private val store: PinnedPanelsStore,
) : ViewModel() {

    val pinned: StateFlow<List<PanelKind>> = store.pinnedPanels
        .map(::decodePinnedKinds)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _effects = Channel<PinnedPanelsEffect>(Channel.BUFFERED)
    val effects: Flow<PinnedPanelsEffect> = _effects.receiveAsFlow()

    private val mutex = Mutex()

    fun toggle(kind: PanelKind) {
        viewModelScope.launch {
            mutex.withLock {
                val current = decodePinnedKinds(store.pinnedPanels.first())
                when (val change = togglePinned(current, kind)) {
                    is PinChange.Pinned -> {
                        store.setPinnedPanels(encodePinnedKinds(change.panels))
                        // Pinning is a long-press, which is not self-evident; a
                        // one-line confirmation is how the user learns it worked
                        // without watching the chip appear.
                        _effects.send(PinnedPanelsEffect.Pinned(kind))
                    }
                    is PinChange.Unpinned -> {
                        store.setPinnedPanels(encodePinnedKinds(change.panels))
                        _effects.send(PinnedPanelsEffect.Unpinned(kind, change.index))
                    }
                    PinChange.LimitReached ->
                        _effects.send(PinnedPanelsEffect.LimitReached)
                }
            }
        }
    }

    fun undoUnpin(kind: PanelKind, index: Int) {
        viewModelScope.launch {
            mutex.withLock {
                val current = decodePinnedKinds(store.pinnedPanels.first())
                when (val change = restorePinned(current, kind, index)) {
                    is PinChange.Pinned ->
                        store.setPinnedPanels(encodePinnedKinds(change.panels))
                    // restorePinned never unpins; kept for exhaustiveness.
                    is PinChange.Unpinned -> Unit
                    PinChange.LimitReached ->
                        _effects.send(PinnedPanelsEffect.LimitReached)
                }
            }
        }
    }
}

sealed interface PinnedPanelsEffect {
    data object LimitReached : PinnedPanelsEffect
    data class Pinned(val kind: PanelKind) : PinnedPanelsEffect
    data class Unpinned(val kind: PanelKind, val index: Int) : PinnedPanelsEffect
}

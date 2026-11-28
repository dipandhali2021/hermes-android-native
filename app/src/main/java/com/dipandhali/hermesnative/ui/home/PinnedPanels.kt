package com.dipandhali.hermesnative.ui.home

import com.dipandhali.hermesnative.ui.panels.PanelKind

const val MAX_PINNED_PANELS = 4

sealed interface PinChange {
    data class Pinned(val panels: List<PanelKind>) : PinChange
    data class Unpinned(val panels: List<PanelKind>, val index: Int) : PinChange
    data object LimitReached : PinChange
}

fun togglePinned(current: List<PanelKind>, kind: PanelKind): PinChange {
    val index = current.indexOf(kind)
    if (index >= 0) return PinChange.Unpinned(current - kind, index)
    if (current.size >= MAX_PINNED_PANELS) return PinChange.LimitReached
    return PinChange.Pinned(current + kind)
}

fun restorePinned(current: List<PanelKind>, kind: PanelKind, index: Int): PinChange {
    if (kind in current) return PinChange.Pinned(current)
    if (current.size >= MAX_PINNED_PANELS) return PinChange.LimitReached
    val panels = current.toMutableList().apply { add(index.coerceIn(0, size), kind) }
    return PinChange.Pinned(panels)
}

fun decodePinnedKinds(names: List<String>): List<PanelKind> =
    names.mapNotNull { name -> PanelKind.entries.firstOrNull { it.name == name } }
        .distinct()
        .take(MAX_PINNED_PANELS)

fun encodePinnedKinds(kinds: List<PanelKind>): List<String> = kinds.map { it.name }

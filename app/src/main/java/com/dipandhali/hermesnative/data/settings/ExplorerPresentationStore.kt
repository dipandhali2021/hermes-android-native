package com.dipandhali.hermesnative.data.settings

import com.dipandhali.hermesnative.ui.files.ExplorerPresentation
import kotlinx.coroutines.flow.Flow

/**
 * The persisted presentation choice for the workspace file explorer, kept narrow
 * so the hosts (chat, home, Spaces) need only this.
 */
interface ExplorerPresentationStore {
    val explorerPresentation: Flow<ExplorerPresentation>
    suspend fun setExplorerPresentation(presentation: ExplorerPresentation)
}

package com.dipandhali.hermesnative.data.settings

import com.dipandhali.hermesnative.ui.workspace.PickerPresentation
import kotlinx.coroutines.flow.Flow

/**
 * The persisted presentation choice for the workspace picker, kept narrow so the
 * hosts (home, chat, Spaces) need only this.
 */
interface PickerPresentationStore {
    val pickerPresentation: Flow<PickerPresentation>
    suspend fun setPickerPresentation(presentation: PickerPresentation)
}

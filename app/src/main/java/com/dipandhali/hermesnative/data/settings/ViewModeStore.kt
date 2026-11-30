package com.dipandhali.hermesnative.data.settings

import kotlinx.coroutines.flow.Flow

/**
 * Whether a list renders as rows or as a grid of cards.
 *
 * Remembered **per screen**: the Files tree and the Spaces registry are different
 * shapes of data, and a user who prefers a grid for one picture-of-folders list
 * has not thereby asked for the other to change. Two keys, one enum.
 */
enum class ViewMode(val label: String) { LIST("List"), GRID("Grid") }

/** Unknown or absent values fall back to the list, the app's existing default. */
fun decodeViewMode(name: String?): ViewMode =
    ViewMode.entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }
        ?: ViewMode.LIST

interface ViewModeStore {
    /** The Files panel's list/grid choice. */
    val filesViewMode: Flow<ViewMode>
    suspend fun setFilesViewMode(mode: ViewMode)

    /** The Spaces panel's list/grid choice, kept separate from Files'. */
    val spacesViewMode: Flow<ViewMode>
    suspend fun setSpacesViewMode(mode: ViewMode)
}

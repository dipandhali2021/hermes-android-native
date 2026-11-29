package com.dipandhali.hermesnative.data.settings

import com.dipandhali.hermesnative.ui.sessions.SessionSource
import kotlinx.coroutines.flow.Flow

/** The persisted Home bucket selection, kept narrow so the home view model needs only this. */
interface HomeSessionFilterStore {
    val homeSessionFilter: Flow<SessionSource>
    suspend fun setHomeSessionFilter(filter: SessionSource)
}

/** Unknown or absent values fall back to CHAT (the server's own safe default). */
fun decodeHomeSessionFilter(name: String?): SessionSource =
    SessionSource.entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }
        ?: SessionSource.CHAT

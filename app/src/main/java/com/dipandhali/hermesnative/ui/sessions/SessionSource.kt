package com.dipandhali.hermesnative.ui.sessions

import com.dipandhali.hermesnative.core.model.SessionRow

/** Which bucket a session belongs to in the CLI / Chat split. */
enum class SessionSource { CHAT, CLI }

private val CLI_TAGS = setOf("cli", "tui", "acp")
private val NON_CLI_TAGS = setOf(
    "messaging", "cron", "webhook", "kanban", "tool", "api", "api_server", "subagent",
)

/**
 * The bucket a server row belongs to, mirroring the server's own
 * `is_cli_session_row()` and the WebUI's `_isCliSession()`:
 *
 *  1. any `webui` tag wins -> CHAT
 *  2. any messaging/cron/webhook/... tag wins -> CHAT
 *  3. `is_cli_session`, or a `cli`/`tui`/`acp` tag -> CLI
 *  4. otherwise -> CHAT (an unknown/old server never invents a CLI bucket)
 */
fun SessionRow.source(): SessionSource {
    val tags = listOf(sessionSource, sourceTag, rawSource, sourceLabel)
        .mapNotNull { it?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
        .toSet()
    if ("webui" in tags) return SessionSource.CHAT
    if (tags.any { it in NON_CLI_TAGS }) return SessionSource.CHAT
    if (isMessagingSession) return SessionSource.CHAT
    if (isCliSession || tags.any { it in CLI_TAGS }) return SessionSource.CLI
    return SessionSource.CHAT
}

/** Non-archived rows matching [filter], or all non-archived rows when it is null. */
fun List<SessionRow>.filterSource(filter: SessionSource?): List<SessionRow> =
    filterNot { it.archived }.filter { filter == null || it.source() == filter }

package com.dipandhali.hermesnative.data.sessions

import com.dipandhali.hermesnative.core.error.DataError
import com.dipandhali.hermesnative.core.model.ModelsResponse
import com.dipandhali.hermesnative.core.model.NewSessionRequest
import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.core.net.ApiException
import com.dipandhali.hermesnative.core.net.HermesApi
import com.dipandhali.hermesnative.data.settings.ServerState
import javax.inject.Inject
import javax.inject.Singleton

/** One `/api/sessions` response, split into the live and archived buckets. */
data class SessionPage(
    val rows: List<SessionRow>,
    val archived: List<SessionRow> = emptyList(),
    val archivedCount: Int = 0,
)

/**
 * Session list and lifecycle.
 *
 * Error boundary: everything returns `Result` with a [DataError] inside, never a
 * thrown platform exception.
 */
@Singleton
class SessionRepository @Inject constructor(
    private val api: HermesApi,
    private val serverState: ServerState,
) {

    /** Most recent first; pinned sessions float to the top. */
    suspend fun list(includeArchived: Boolean = false): Result<List<SessionRow>> =
        listPage(includeArchived = includeArchived).map { it.rows }

    /**
     * The paged variant: the archived bucket is server-paged, the live rows are
     * returned whole. The count rides along so the caller can offer the archived
     * toggle without a second request (the server computes `archived_count`
     * unconditionally).
     */
    suspend fun listPage(
        includeArchived: Boolean = false,
        archivedLimit: Int? = null,
        archivedOffset: Int? = null,
    ): Result<SessionPage> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.sessions(baseUrl, includeArchived, archivedLimit, archivedOffset)
            .mapCatching { response ->
                val ordered = response.sessions.sortedWith(
                    compareByDescending<SessionRow> { it.pinned }.thenByDescending { it.sortTime },
                )
                // The server may return archived rows inline when asked; split
                // them so the screen can keep the live list and the archived
                // section separate without a second request.
                SessionPage(
                    rows = ordered.filterNot { it.archived },
                    archived = ordered.filter { it.archived },
                    archivedCount = response.archivedCount,
                )
            }
    }

    /**
     * Creates a session. A pick from the home composer rides with creation
     * (web parity: `static/sessions.js` sends `model`/`model_provider` in the
     * body), so the chat opens already on the picked model.
     */
    suspend fun create(
        model: String? = null,
        provider: String? = null,
        workspace: String? = null,
        worktree: Boolean? = null,
        profile: String? = null,
    ): Result<String> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.newSession(baseUrl, NewSessionRequest(model, provider, workspace, worktree, profile))
            .mapCatching { response ->
                // The id lives inside the nested session: {"session": {"session_id": ...}}.
                response.session?.sessionId ?: throw ApiException(DataError.Malformed("no session_id"))
            }
    }

    suspend fun rename(sessionId: String, title: String): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.renameSession(baseUrl, sessionId, title)
    }

    suspend fun setArchived(sessionId: String, archived: Boolean): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.archiveSession(baseUrl, sessionId, archived)
    }

    suspend fun delete(sessionId: String): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.deleteSession(baseUrl, sessionId)
    }

    suspend fun setPinned(sessionId: String, pinned: Boolean): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.setSessionPinned(baseUrl, sessionId, pinned)
    }

    /** Assign to a project, or clear with a null id. */
    suspend fun moveToProject(sessionId: String, projectId: String?): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.moveSession(baseUrl, sessionId, projectId)
    }

    suspend fun duplicate(sessionId: String): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.duplicateSession(baseUrl, sessionId)
    }

    suspend fun regenerateTitle(sessionId: String): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.regenerateSessionTitle(baseUrl, sessionId)
    }

    /** The exported HTML transcript. */
    suspend fun exportHtml(sessionId: String): Result<ByteArray> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.exportSessionHtml(baseUrl, sessionId)
    }

    /** Models available on the server, for the picker. */
    suspend fun models(): Result<ModelsResponse> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.models(baseUrl)
    }

    /** Applies the picker's choice to one conversation; effective from the next message. */
    suspend fun updateSession(sessionId: String, model: String, provider: String?): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.updateSession(baseUrl, sessionId, model, provider)
    }

    /**
     * Re-points one conversation at another workspace and (already-loaded)
     * model pair in one settlement. The server refuses while a run is
     * streaming, but the callsite guards that first; a mixed update is the
     * server's own transactional unit.
     */
    suspend fun updateContext(
        sessionId: String,
        workspace: String?,
        model: String?,
        provider: String?,
    ): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.updateConversationContext(baseUrl, sessionId, workspace, model, provider)
    }
}

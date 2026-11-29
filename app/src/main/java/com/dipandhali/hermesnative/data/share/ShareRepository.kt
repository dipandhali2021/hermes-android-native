package com.dipandhali.hermesnative.data.share

import com.dipandhali.hermesnative.core.error.DataError
import com.dipandhali.hermesnative.core.model.ShareDto
import com.dipandhali.hermesnative.core.net.ApiException
import com.dipandhali.hermesnative.core.net.HermesApi
import com.dipandhali.hermesnative.data.settings.ServerState
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Public share links for a conversation (`/api/share/create|revoke`).
 *
 * The server returns a token; the public URL is `<baseUrl>/share/<token>`.
 */
@Singleton
class ShareRepository @Inject constructor(
    private val api: HermesApi,
    private val serverState: ServerState,
) {

    /** Creates or refreshes the public link and returns its absolute URL. */
    suspend fun create(sessionId: String): Result<ShareDto> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.createShare(baseUrl, sessionId).mapCatching { response ->
            response.share ?: throw ApiException(DataError.Malformed("no share"))
        }
    }

    suspend fun revoke(sessionId: String): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.revokeShare(baseUrl, sessionId)
    }
}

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

    /**
     * Creates or refreshes the public link.
     *
     * The server's `url` is server-relative (`/share/<token>`); it is resolved
     * against the base we just talked to so the caller can hand it straight to
     * the system share sheet and have it open somewhere.
     */
    suspend fun create(sessionId: String): Result<ShareDto> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.createShare(baseUrl, sessionId).mapCatching { response ->
            val share = response.share ?: throw ApiException(DataError.Malformed("no share"))
            share.copy(url = share.url.absoluteAgainst(baseUrl))
        }
    }

    suspend fun revoke(sessionId: String): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.revokeShare(baseUrl, sessionId)
    }
}

/**
 * Resolves [path] against [baseUrl]. An already-absolute URL (a server that
 * learns to send one) is returned untouched; a protocol-relative or rooted
 * path is joined onto the base's origin.
 */
internal fun String.absoluteAgainst(baseUrl: String): String {
    if (startsWith("http://") || startsWith("https://")) return this
    val origin = baseUrl.trimEnd('/')
    return if (startsWith("/")) "$origin$this" else "$origin/$this"
}

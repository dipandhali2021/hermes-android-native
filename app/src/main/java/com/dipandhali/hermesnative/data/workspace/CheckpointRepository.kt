package com.dipandhali.hermesnative.data.workspace

import com.dipandhali.hermesnative.core.error.DataError
import com.dipandhali.hermesnative.core.model.RollbackDiffResponse
import com.dipandhali.hermesnative.core.model.RollbackListResponse
import com.dipandhali.hermesnative.core.model.RollbackRestoreResponse
import com.dipandhali.hermesnative.core.net.ApiException
import com.dipandhali.hermesnative.core.net.HermesApi
import com.dipandhali.hermesnative.data.settings.ServerState
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A space's filesystem checkpoints and the rollback operations over them.
 *
 * Separate from [WorkspaceRepository] because these live under a different
 * server namespace (`api/rollback/…`) and restore is destructive — keeping the
 * two apart means the Spaces list never accidentally carries a write path it
 * does not want.
 *
 * Error boundary: everything returns `Result` with a [DataError] inside.
 */
@Singleton
class CheckpointRepository @Inject constructor(
    private val api: HermesApi,
    private val serverState: ServerState,
) {

    private fun baseUrl(): String = serverState.currentBaseUrl
        ?: throw ApiException(DataError.NotHermes)

    suspend fun list(workspace: String): Result<RollbackListResponse> =
        runCatching { baseUrl() }
            .mapCatching { api.checkpoints(it, workspace) }
            .mapCatching { it.getOrThrow() }

    suspend fun diff(workspace: String, checkpoint: String): Result<RollbackDiffResponse> =
        runCatching { baseUrl() }
            .mapCatching { api.checkpointDiff(it, workspace, checkpoint) }
            .mapCatching { it.getOrThrow() }

    suspend fun restore(workspace: String, checkpoint: String): Result<RollbackRestoreResponse> =
        runCatching { baseUrl() }
            .mapCatching { api.restoreCheckpoint(it, workspace, checkpoint) }
            .mapCatching { it.getOrThrow() }
}

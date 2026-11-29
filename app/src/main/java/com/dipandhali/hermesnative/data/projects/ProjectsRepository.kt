package com.dipandhali.hermesnative.data.projects

import com.dipandhali.hermesnative.core.error.DataError
import com.dipandhali.hermesnative.core.model.ProjectDto
import com.dipandhali.hermesnative.core.net.ApiException
import com.dipandhali.hermesnative.core.net.HermesApi
import com.dipandhali.hermesnative.data.settings.ServerState
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The project catalog the sidebar groups sessions into.
 *
 * Error boundary: everything returns `Result` with a [DataError] inside, never a
 * thrown platform exception.
 */
@Singleton
class ProjectsRepository @Inject constructor(
    private val api: HermesApi,
    private val serverState: ServerState,
) {

    suspend fun list(): Result<List<ProjectDto>> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.projects(baseUrl).mapCatching { it.projects }
    }

    suspend fun create(name: String, color: String?): Result<ProjectDto> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.createProject(baseUrl, name, color).mapCatching { envelope ->
            envelope.project ?: throw ApiException(DataError.Malformed("no project"))
        }
    }

    suspend fun rename(projectId: String, name: String): Result<ProjectDto> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.renameProject(baseUrl, projectId, name).mapCatching { envelope ->
            envelope.project ?: throw ApiException(DataError.Malformed("no project"))
        }
    }

    suspend fun delete(projectId: String): Result<Unit> {
        val baseUrl = serverState.currentBaseUrl
            ?: return Result.failure(ApiException(DataError.NotHermes))
        return api.deleteProject(baseUrl, projectId)
    }
}

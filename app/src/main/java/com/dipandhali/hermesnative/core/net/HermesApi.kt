package com.dipandhali.hermesnative.core.net

import com.dipandhali.hermesnative.core.error.DataError
import com.dipandhali.hermesnative.core.model.AuthStatus
import com.dipandhali.hermesnative.core.model.ChatStartRequest
import com.dipandhali.hermesnative.core.model.ChatStartResponse
import com.dipandhali.hermesnative.core.model.CronHistoryResponse
import com.dipandhali.hermesnative.core.model.CronJobEnvelope
import com.dipandhali.hermesnative.core.model.CronJobIdRequest
import com.dipandhali.hermesnative.core.model.CronJobRequest
import com.dipandhali.hermesnative.core.model.CronRunDetailResponse
import com.dipandhali.hermesnative.core.model.CronStatusResponse
import com.dipandhali.hermesnative.core.model.CronUpdateRequest
import com.dipandhali.hermesnative.core.model.DeliveryOptionsResponse
import com.dipandhali.hermesnative.core.model.HealthResponse
import com.dipandhali.hermesnative.core.model.CronsResponse
import com.dipandhali.hermesnative.core.model.InsightsResponse
import com.dipandhali.hermesnative.core.model.KanbanAssigneesResponse
import com.dipandhali.hermesnative.core.model.KanbanBoardCreatedResponse
import com.dipandhali.hermesnative.core.model.KanbanBoardDeletedResponse
import com.dipandhali.hermesnative.core.model.KanbanBoardEnvelope
import com.dipandhali.hermesnative.core.model.KanbanBoardPatch
import com.dipandhali.hermesnative.core.model.KanbanBoardRequest
import com.dipandhali.hermesnative.core.model.KanbanBoardResponse
import com.dipandhali.hermesnative.core.model.KanbanBoardsResponse
import com.dipandhali.hermesnative.core.model.KanbanCommentResponse
import com.dipandhali.hermesnative.core.model.KanbanConfigDto
import com.dipandhali.hermesnative.core.model.KanbanCreateResponse
import com.dipandhali.hermesnative.core.model.KanbanCreateTaskBody
import com.dipandhali.hermesnative.core.model.KanbanEventsPage
import com.dipandhali.hermesnative.core.model.KanbanLinkResponse
import com.dipandhali.hermesnative.core.model.KanbanLogResponse
import com.dipandhali.hermesnative.core.model.KanbanSwitchResponse
import com.dipandhali.hermesnative.core.model.KanbanTaskDetailResponse
import com.dipandhali.hermesnative.core.model.KanbanTaskEnvelope
import com.dipandhali.hermesnative.core.model.LogsResponse
import com.dipandhali.hermesnative.core.model.MemoryResponse
import com.dipandhali.hermesnative.core.model.ModelsResponse
import com.dipandhali.hermesnative.core.model.ProfilesResponse
import com.dipandhali.hermesnative.core.model.RollbackDiffResponse
import com.dipandhali.hermesnative.core.model.RollbackListResponse
import com.dipandhali.hermesnative.core.model.RollbackRestoreRequest
import com.dipandhali.hermesnative.core.model.RollbackRestoreResponse
import com.dipandhali.hermesnative.core.model.SkillsResponse
import com.dipandhali.hermesnative.core.model.WorkspaceReorderRequest
import com.dipandhali.hermesnative.core.model.WorkspacesResponse
import com.dipandhali.hermesnative.core.model.NewSessionRequest
import com.dipandhali.hermesnative.core.model.NewSessionResponse
import com.dipandhali.hermesnative.core.model.ReasoningRequest
import com.dipandhali.hermesnative.core.model.ReasoningResponse
import com.dipandhali.hermesnative.core.model.PromptsResponse
import com.dipandhali.hermesnative.core.model.ProjectEnvelope
import com.dipandhali.hermesnative.core.model.ProjectsResponse
import com.dipandhali.hermesnative.core.model.ShareResponse
import com.dipandhali.hermesnative.core.model.ProfileActiveResponse
import com.dipandhali.hermesnative.core.model.ProfileCreateRequest
import com.dipandhali.hermesnative.core.model.ProfileCreateResponse
import com.dipandhali.hermesnative.core.model.ProfileSwitchRequest
import com.dipandhali.hermesnative.core.model.ProfileSwitchResponse
import com.dipandhali.hermesnative.core.model.SavePromptRequest
import com.dipandhali.hermesnative.core.model.SavePromptResponse
import com.dipandhali.hermesnative.core.model.FileCreateRequest
import com.dipandhali.hermesnative.core.model.FileDeleteRequest
import com.dipandhali.hermesnative.core.model.FileOpOk
import com.dipandhali.hermesnative.core.model.FileReadResponse
import com.dipandhali.hermesnative.core.model.FileRenameRequest
import com.dipandhali.hermesnative.core.model.FileRenameResponse
import com.dipandhali.hermesnative.core.model.GitInfoResponse
import com.dipandhali.hermesnative.core.model.ListDirResponse
import com.dipandhali.hermesnative.core.model.WorkspaceAddRequest
import com.dipandhali.hermesnative.core.model.WorkspaceMutationResponse
import com.dipandhali.hermesnative.core.model.WorkspaceNameRequest
import com.dipandhali.hermesnative.core.model.WorkspaceSuggestionsResponse
import com.dipandhali.hermesnative.core.model.WorkspaceUploadEntry
import com.dipandhali.hermesnative.core.model.SessionBusyResponse
import com.dipandhali.hermesnative.core.model.SessionDetailResponse
import com.dipandhali.hermesnative.core.model.SessionListResponse
import com.dipandhali.hermesnative.core.model.SessionUpdateRequest
import com.dipandhali.hermesnative.core.model.SteerRequest
import com.dipandhali.hermesnative.core.model.TranscribeResponse
import com.dipandhali.hermesnative.core.model.UploadResponse
import com.dipandhali.hermesnative.domain.kanban.KanbanFilters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URLEncoder
import javax.net.ssl.SSLException

/**
 * The one JSON configuration for the wire.
 *
 * `ignoreUnknownKeys` and `isLenient` let an older or newer server decode rather
 * than fail; `explicitNulls = false` means an unset optional is *omitted*, which
 * is how the client says "leave the server's value" instead of "clear it".
 * Tests decode and encode through this same instance so a change here cannot
 * silently stop being covered.
 */
internal val HermesJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    encodeDefaults = true
}

/**
 * The only place HTTP happens, and the only place failures become [DataError].
 *
 * Written against OkHttp directly rather than Retrofit: every call is a single
 * request with a JSON body, and the streaming path already needs hand-built
 * requests, so a converter layer would add a dependency and a second client
 * without removing code. Deserializers are passed explicitly rather than through
 * a reified type parameter, which keeps every call site's return type legible.
 */
class HermesApi(private val client: OkHttpClient) {

    private val json = HermesJson

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    // ---- endpoints ----

    suspend fun health(baseUrl: String): Result<HealthResponse> =
        get(baseUrl, "health", HealthResponse.serializer())

    suspend fun authStatus(baseUrl: String): Result<AuthStatus> =
        get(baseUrl, "api/auth/status", AuthStatus.serializer())

    suspend fun login(baseUrl: String, password: String): Result<Unit> =
        postRaw(baseUrl, "api/auth/login", """{"password":${password.jsonString()}}""")

    suspend fun logout(baseUrl: String): Result<Unit> =
        postRaw(baseUrl, "api/auth/logout", "{}")

    suspend fun sessions(
        baseUrl: String,
        includeArchived: Boolean = false,
        archivedLimit: Int? = null,
        archivedOffset: Int? = null,
    ): Result<SessionListResponse> = get(
        baseUrl,
        "api/sessions" + buildList {
            if (includeArchived) add("include_archived=1")
            if (archivedLimit != null) add("archived_limit=$archivedLimit")
            if (archivedOffset != null) add("archived_offset=$archivedOffset")
        }.joinToString(separator = "&", prefix = "?").takeIf { it != "?" }.orEmpty(),
        SessionListResponse.serializer(),
    )

    suspend fun session(
        baseUrl: String,
        sessionId: String,
        messageLimit: Int = 200,
    ): Result<SessionDetailResponse> = get(
        baseUrl,
        "api/session?session_id=${sessionId.urlEncoded()}&messages=1&msg_limit=$messageLimit",
        SessionDetailResponse.serializer(),
    )

    suspend fun newSession(
        baseUrl: String,
        request: NewSessionRequest = NewSessionRequest(),
    ): Result<NewSessionResponse> = post(
        baseUrl,
        "api/session/new",
        json.encodeToString(NewSessionRequest.serializer(), request),
        NewSessionResponse.serializer(),
    )

    suspend fun renameSession(baseUrl: String, sessionId: String, title: String): Result<Unit> =
        postRaw(
            baseUrl,
            "api/session/rename",
            """{"session_id":${sessionId.jsonString()},"title":${title.jsonString()}}""",
        )

    suspend fun archiveSession(baseUrl: String, sessionId: String, archived: Boolean): Result<Unit> =
        postRaw(
            baseUrl,
            "api/session/archive",
            """{"session_id":${sessionId.jsonString()},"archived":$archived}""",
        )

    suspend fun deleteSession(baseUrl: String, sessionId: String): Result<Unit> =
        postRaw(baseUrl, "api/session/delete", """{"session_id":${sessionId.jsonString()}}""")

    suspend fun setSessionPinned(baseUrl: String, sessionId: String, pinned: Boolean): Result<Unit> =
        postRaw(
            baseUrl,
            "api/session/pin",
            """{"session_id":${sessionId.jsonString()},"pinned":$pinned}""",
        )

    /** Assign a session to a project, or clear it when [projectId] is null. */
    suspend fun moveSession(baseUrl: String, sessionId: String, projectId: String?): Result<Unit> =
        postRaw(
            baseUrl,
            "api/session/move",
            """{"session_id":${sessionId.jsonString()},"project_id":${
                projectId?.jsonString() ?: "null"
            }}""",
        )

    suspend fun duplicateSession(baseUrl: String, sessionId: String): Result<Unit> =
        postRaw(baseUrl, "api/session/duplicate", """{"session_id":${sessionId.jsonString()}}""")

    suspend fun regenerateSessionTitle(baseUrl: String, sessionId: String): Result<Unit> =
        postRaw(
            baseUrl,
            "api/session/title/regenerate",
            """{"session_id":${sessionId.jsonString()}}""",
        )

    /** The exported transcript as HTML bytes (the server sends the whole page). */
    suspend fun exportSessionHtml(baseUrl: String, sessionId: String): Result<ByteArray> =
        executeBytes(baseUrl, "api/session/export?session_id=${sessionId.urlEncoded()}&format=html") {
            Request.Builder().url(it).get()
        }

    suspend fun projects(baseUrl: String): Result<ProjectsResponse> =
        get(baseUrl, "api/projects", ProjectsResponse.serializer())

    suspend fun createProject(baseUrl: String, name: String, color: String?): Result<ProjectEnvelope> =
        post(
            baseUrl,
            "api/projects/create",
            """{"name":${name.jsonString()}${color?.let { ",\"color\":${it.jsonString()}" }.orEmpty()}}""",
            ProjectEnvelope.serializer(),
        )

    suspend fun renameProject(
        baseUrl: String,
        projectId: String,
        name: String,
    ): Result<ProjectEnvelope> = post(
        baseUrl,
        "api/projects/rename",
        """{"project_id":${projectId.jsonString()},"name":${name.jsonString()}}""",
        ProjectEnvelope.serializer(),
    )

    suspend fun deleteProject(baseUrl: String, projectId: String): Result<Unit> =
        postRaw(baseUrl, "api/projects/delete", """{"project_id":${projectId.jsonString()}}""")

    suspend fun createShare(baseUrl: String, sessionId: String): Result<ShareResponse> =
        post(
            baseUrl,
            "api/share/create",
            """{"session_id":${sessionId.jsonString()}}""",
            ShareResponse.serializer(),
        )

    suspend fun revokeShare(baseUrl: String, sessionId: String): Result<Unit> =
        postRaw(baseUrl, "api/share/revoke", """{"session_id":${sessionId.jsonString()}}""")

    suspend fun models(baseUrl: String): Result<ModelsResponse> =
        get(baseUrl, "api/models", ModelsResponse.serializer())

    suspend fun updateSession(
        baseUrl: String,
        sessionId: String,
        model: String,
        modelProvider: String?,
    ): Result<Unit> = postRaw(
        baseUrl,
        "api/session/update",
        json.encodeToString(
            SessionUpdateRequest.serializer(),
            SessionUpdateRequest(sessionId, model, modelProvider),
        ),
    )

    /**
     * One settlement that re-points a conversation (workspace switch) and, in
     * the same request, keeps its model pair coherent with the client state.
     * Absent model keys leave the server's value untouched (wire tolerance
     * for sessions that never reported a model).
     */
    suspend fun updateConversationContext(
        baseUrl: String,
        sessionId: String,
        workspace: String?,
        model: String?,
        modelProvider: String?,
    ): Result<Unit> = postRaw(
        baseUrl,
        "api/session/update",
        json.encodeToString(
            SessionUpdateRequest.serializer(),
            SessionUpdateRequest(sessionId, model, modelProvider, workspace),
        ),
    )

    suspend fun reasoning(baseUrl: String, sessionId: String?): Result<ReasoningResponse> = get(
        baseUrl,
        "api/reasoning" + (sessionId?.let { "?session_id=${it.urlEncoded()}" } ?: ""),
        ReasoningResponse.serializer(),
    )

    suspend fun setReasoning(baseUrl: String, effort: String): Result<Unit> =
        postRaw(baseUrl, "api/reasoning", json.encodeToString(ReasoningRequest.serializer(), ReasoningRequest(effort)))

    suspend fun startChat(baseUrl: String, body: ChatStartRequest): Result<ChatStartResponse> =
        post(baseUrl, "api/chat/start", json.encodeToString(ChatStartRequest.serializer(), body), ChatStartResponse.serializer())

    suspend fun steer(baseUrl: String, sessionId: String, message: String): Result<Unit> =
        postRaw(baseUrl, "api/chat/steer", json.encodeToString(SteerRequest.serializer(), SteerRequest(sessionId, message)))

    suspend fun cancel(baseUrl: String, streamId: String): Result<Unit> =
        getUnit(baseUrl, "api/chat/cancel?stream_id=${streamId.urlEncoded()}")

    /**
     * Uploads one file into a session's attachment directory.
     *
     * Multipart with `session_id` and `file` fields — the shape the web client
     * sends (`static/ui.js`), and the only way the server associates the file
     * with the session whose messages will reference it. The response carries
     * the name/path/mime/size/is_image that `/api/chat/start` accepts as an
     * attachment entry.
     */
    suspend fun upload(
        baseUrl: String,
        sessionId: String,
        fileName: String,
        mimeType: String?,
        bytes: ByteArray,
    ): Result<UploadResponse> = execute(baseUrl, "api/upload", UploadResponse.serializer()) { url ->
        Request.Builder().url(url).post(
            MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("session_id", sessionId)
                .addFormDataPart("file", fileName, bytes.toRequestBody(mimeType?.toMediaTypeOrNull()))
                .build(),
        )
    }

    /**
     * One-shot speech-to-text for a recorded clip.
     *
     * Multipart with exactly one `file` part — the shape the web client sends
     * (`static/boot.js` `_transcribeBlob`) and the endpoint is deliberately not
     * session-scoped, so unlike [upload] there is no `session_id` field. The
     * server answers `{"ok":true,"transcript":…}`, or `{"error": …}` with
     * 400/503 when speech is unavailable; failures ride the usual [DataError]
     * mapping and the caller surfaces the server's own wording.
     */
    suspend fun transcribe(
        baseUrl: String,
        fileName: String,
        mimeType: String?,
        bytes: ByteArray,
    ): Result<TranscribeResponse> = execute(baseUrl, "api/transcribe", TranscribeResponse.serializer()) { url ->
        Request.Builder().url(url).post(
            MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", fileName, bytes.toRequestBody(mimeType?.toMediaTypeOrNull()))
                .build(),
        )
    }

    // ---- side panels ----

    suspend fun skills(baseUrl: String): Result<SkillsResponse> =
        get(baseUrl, "api/skills", SkillsResponse.serializer())

    suspend fun crons(baseUrl: String, allProfiles: Boolean = false): Result<CronsResponse> =
        get(
            baseUrl,
            "api/crons" + if (allProfiles) "?all_profiles=1" else "",
            CronsResponse.serializer(),
        )

    // ---------- Scheduled jobs (full CRUD, mirrors the WebUI Tasks tab) ----------

    suspend fun cronDeliveryOptions(baseUrl: String): Result<DeliveryOptionsResponse> =
        get(baseUrl, "api/crons/delivery-options", DeliveryOptionsResponse.serializer())

    suspend fun createCron(baseUrl: String, body: CronJobRequest): Result<CronJobEnvelope> =
        post(
            baseUrl,
            "api/crons/create",
            json.encodeToString(CronJobRequest.serializer(), body),
            CronJobEnvelope.serializer(),
        )

    suspend fun updateCron(baseUrl: String, body: CronUpdateRequest): Result<CronJobEnvelope> =
        post(
            baseUrl,
            "api/crons/update",
            json.encodeToString(CronUpdateRequest.serializer(), body),
            CronJobEnvelope.serializer(),
        )

    suspend fun deleteCron(baseUrl: String, jobId: String): Result<CronJobEnvelope> =
        post(
            baseUrl,
            "api/crons/delete",
            json.encodeToString(CronJobIdRequest.serializer(), CronJobIdRequest(jobId)),
            CronJobEnvelope.serializer(),
        )

    suspend fun runCron(baseUrl: String, jobId: String): Result<CronJobEnvelope> =
        post(
            baseUrl,
            "api/crons/run",
            json.encodeToString(CronJobIdRequest.serializer(), CronJobIdRequest(jobId)),
            CronJobEnvelope.serializer(),
        )

    suspend fun pauseCron(baseUrl: String, jobId: String): Result<CronJobEnvelope> =
        post(
            baseUrl,
            "api/crons/pause",
            json.encodeToString(CronJobIdRequest.serializer(), CronJobIdRequest(jobId)),
            CronJobEnvelope.serializer(),
        )

    suspend fun resumeCron(baseUrl: String, jobId: String): Result<CronJobEnvelope> =
        post(
            baseUrl,
            "api/crons/resume",
            json.encodeToString(CronJobIdRequest.serializer(), CronJobIdRequest(jobId)),
            CronJobEnvelope.serializer(),
        )

    suspend fun cronHistory(
        baseUrl: String,
        jobId: String,
        offset: Int = 0,
        limit: Int = 50,
    ): Result<CronHistoryResponse> = get(
        baseUrl,
        "api/crons/history?job_id=${jobId.urlEncoded()}&offset=$offset&limit=$limit",
        CronHistoryResponse.serializer(),
    )

    suspend fun cronRunDetail(
        baseUrl: String,
        jobId: String,
        filename: String,
    ): Result<CronRunDetailResponse> = get(
        baseUrl,
        "api/crons/run?job_id=${jobId.urlEncoded()}&filename=${filename.urlEncoded()}",
        CronRunDetailResponse.serializer(),
    )

    suspend fun cronStatus(baseUrl: String, jobId: String): Result<CronStatusResponse> =
        get(
            baseUrl,
            "api/crons/status?job_id=${jobId.urlEncoded()}",
            CronStatusResponse.serializer(),
        )

    suspend fun memory(baseUrl: String): Result<MemoryResponse> =
        get(baseUrl, "api/memory", MemoryResponse.serializer())

    suspend fun workspaces(baseUrl: String): Result<WorkspacesResponse> =
        get(baseUrl, "api/workspaces", WorkspacesResponse.serializer())

    /**
     * Typeahead under trusted roots only — arbitrary prefixes answer an empty
     * list, never an error, so the Add Space form can autocomplete freely.
     */
    suspend fun workspaceSuggestions(baseUrl: String, prefix: String): Result<WorkspaceSuggestionsResponse> =
        get(
            baseUrl,
            "api/workspaces/suggest?prefix=${prefix.urlEncoded()}",
            WorkspaceSuggestionsResponse.serializer(),
        )

    suspend fun addWorkspace(
        baseUrl: String,
        path: String,
        name: String? = null,
        create: Boolean = false,
    ): Result<WorkspaceMutationResponse> = post(
        baseUrl,
        "api/workspaces/add",
        json.encodeToString(
            WorkspaceAddRequest.serializer(),
            WorkspaceAddRequest(path, name, if (create) true else null),
        ),
        WorkspaceMutationResponse.serializer(),
    )

    suspend fun renameWorkspace(
        baseUrl: String,
        path: String,
        name: String,
    ): Result<WorkspaceMutationResponse> = post(
        baseUrl,
        "api/workspaces/rename",
        json.encodeToString(WorkspaceNameRequest.serializer(), WorkspaceNameRequest(path, name)),
        WorkspaceMutationResponse.serializer(),
    )

    suspend fun removeWorkspace(baseUrl: String, path: String): Result<WorkspaceMutationResponse> =
        post(
            baseUrl,
            "api/workspaces/remove",
            """{"path":${path.jsonString()}}""",
            WorkspaceMutationResponse.serializer(),
        )

    /** Reorder by sending the paths in their new order; the server appends any omitted. */
    suspend fun reorderWorkspaces(
        baseUrl: String,
        paths: List<String>,
    ): Result<WorkspaceMutationResponse> = post(
        baseUrl,
        "api/workspaces/reorder",
        json.encodeToString(WorkspaceReorderRequest.serializer(), WorkspaceReorderRequest(paths)),
        WorkspaceMutationResponse.serializer(),
    )

    // ---- checkpoints (rollback) ----

    suspend fun checkpoints(baseUrl: String, workspace: String): Result<RollbackListResponse> =
        get(
            baseUrl,
            "api/rollback/list?workspace=${workspace.urlEncoded()}",
            RollbackListResponse.serializer(),
        )

    suspend fun checkpointDiff(
        baseUrl: String,
        workspace: String,
        checkpoint: String,
    ): Result<RollbackDiffResponse> = get(
        baseUrl,
        "api/rollback/diff?workspace=${workspace.urlEncoded()}&checkpoint=${checkpoint.urlEncoded()}",
        RollbackDiffResponse.serializer(),
    )

    suspend fun restoreCheckpoint(
        baseUrl: String,
        workspace: String,
        checkpoint: String,
    ): Result<RollbackRestoreResponse> = post(
        baseUrl,
        "api/rollback/restore",
        json.encodeToString(
            RollbackRestoreRequest.serializer(),
            RollbackRestoreRequest(workspace, checkpoint),
        ),
        RollbackRestoreResponse.serializer(),
    )

    // ---- workspace files (chat-only panel) ----

    suspend fun listFiles(baseUrl: String, sessionId: String, path: String = "."): Result<ListDirResponse> =
        get(
            baseUrl,
            "api/list?session_id=${sessionId.urlEncoded()}&path=${path.urlEncoded()}",
            ListDirResponse.serializer(),
        )

    suspend fun readFile(baseUrl: String, sessionId: String, path: String): Result<FileReadResponse> =
        get(
            baseUrl,
            "api/file?session_id=${sessionId.urlEncoded()}&path=${path.urlEncoded()}",
            FileReadResponse.serializer(),
        )

    suspend fun downloadFile(baseUrl: String, sessionId: String, path: String): Result<ByteArray> =
        executeBytes(baseUrl, "api/file/raw?session_id=${sessionId.urlEncoded()}&path=${path.urlEncoded()}") {
            Request.Builder().url(it).get()
        }

    suspend fun gitInfo(baseUrl: String, sessionId: String): Result<GitInfoResponse> =
        get(baseUrl, "api/git-info?session_id=${sessionId.urlEncoded()}", GitInfoResponse.serializer())

    suspend fun createFile(baseUrl: String, sessionId: String, path: String, content: String): Result<FileOpOk> =
        post(
            baseUrl,
            "api/file/create",
            json.encodeToString(
                FileCreateRequest.serializer(),
                FileCreateRequest(sessionId, path, content),
            ),
            FileOpOk.serializer(),
        )

    suspend fun createDir(baseUrl: String, sessionId: String, path: String): Result<FileOpOk> =
        post(
            baseUrl,
            "api/file/create-dir",
            """{"session_id":${sessionId.jsonString()},"path":${path.jsonString()}}""",
            FileOpOk.serializer(),
        )

    suspend fun renameFile(baseUrl: String, sessionId: String, path: String, newName: String): Result<FileRenameResponse> =
        post(
            baseUrl,
            "api/file/rename",
            json.encodeToString(
                FileRenameRequest.serializer(),
                FileRenameRequest(sessionId, path, newName),
            ),
            FileRenameResponse.serializer(),
        )

    suspend fun deleteEntry(
        baseUrl: String,
        sessionId: String,
        path: String,
        recursive: Boolean = false,
    ): Result<FileOpOk> = post(
        baseUrl,
        "api/file/delete",
        json.encodeToString(
            FileDeleteRequest.serializer(),
            FileDeleteRequest(sessionId, path, if (recursive) true else null),
        ),
        FileOpOk.serializer(),
    )

    /**
     * Push a file into the session's workspace. Form fields `session_id` and
     * `path` (the target subdirectory, '' for the root) plus a single `file`
     * part — the shape `handle_workspace_upload` parses.
     */
    suspend fun uploadWorkspaceFile(
        baseUrl: String,
        sessionId: String,
        subPath: String,
        fileName: String,
        mimeType: String?,
        bytes: ByteArray,
    ): Result<WorkspaceUploadEntry> = execute(baseUrl, "api/workspace/upload", WorkspaceUploadEntry.serializer()) { url ->
        val builder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("session_id", sessionId)
        if (subPath.isNotEmpty()) {
            builder.addFormDataPart("path", subPath)
        }
        builder.addFormDataPart("file", fileName, bytes.toRequestBody(mimeType?.toMediaTypeOrNull()))
        Request.Builder().url(url).post(builder.build())
    }

    suspend fun profiles(baseUrl: String): Result<ProfilesResponse> =
        get(baseUrl, "api/profiles", ProfilesResponse.serializer())

    suspend fun prompts(baseUrl: String): Result<PromptsResponse> =
        get(baseUrl, "api/prompts", PromptsResponse.serializer())

    /**
     * Saves a prompt. The label key is genuinely absent when unset — the undo
     * path re-saves with the *original* label to restore the same row.
     */
    suspend fun savePrompt(baseUrl: String, text: String, label: String?): Result<SavePromptResponse> =
        post(
            baseUrl,
            "api/prompts",
            json.encodeToString(SavePromptRequest.serializer(), SavePromptRequest(text, label)),
            SavePromptResponse.serializer(),
        )

    suspend fun deletePrompt(baseUrl: String, id: String): Result<Unit> =
        deleteRaw(baseUrl, "api/prompts", """{"id":${id.jsonString()}}""")

    // ---------- Profiles ----------

    suspend fun profileActive(baseUrl: String): Result<ProfileActiveResponse> =
        get(baseUrl, "api/profile/active", ProfileActiveResponse.serializer())

    suspend fun switchProfile(baseUrl: String, name: String): Result<ProfileSwitchResponse> =
        post(
            baseUrl,
            "api/profile/switch",
            json.encodeToString(ProfileSwitchRequest.serializer(), ProfileSwitchRequest(name)),
            ProfileSwitchResponse.serializer(),
        )

    suspend fun createProfile(
        baseUrl: String,
        request: ProfileCreateRequest,
    ): Result<ProfileCreateResponse> =
        post(
            baseUrl,
            "api/profile/create",
            json.encodeToString(ProfileCreateRequest.serializer(), request),
            ProfileCreateResponse.serializer(),
        )

    suspend fun deleteProfile(baseUrl: String, name: String): Result<Unit> =
        postRaw(baseUrl, "api/profile/delete", """{"name":${name.jsonString()}}""")

    suspend fun insights(baseUrl: String): Result<InsightsResponse> =
        get(baseUrl, "api/insights", InsightsResponse.serializer())

    suspend fun logs(baseUrl: String, file: String? = null, tail: Int = 300): Result<LogsResponse> =
        get(
            baseUrl,
            "api/logs?tail=$tail" + (file?.let { "&file=${it.urlEncoded()}" } ?: ""),
            LogsResponse.serializer(),
        )

    suspend fun kanbanBoards(
        baseUrl: String,
        includeArchived: Boolean = false,
    ): Result<KanbanBoardsResponse> = get(
        baseUrl,
        "api/kanban/boards" + if (includeArchived) "?include_archived=1" else "",
        KanbanBoardsResponse.serializer(),
    )

    suspend fun kanbanBoard(
        baseUrl: String,
        slug: String,
        filters: KanbanFilters,
        since: Long? = null,
    ): Result<KanbanBoardResponse> = get(
        baseUrl,
        "api/kanban/board?${filters.toQuery(slug, since)}",
        KanbanBoardResponse.serializer(),
    )

    suspend fun kanbanConfig(baseUrl: String, slug: String): Result<KanbanConfigDto> =
        get(
            baseUrl,
            "api/kanban/config?board=${slug.urlEncoded()}",
            KanbanConfigDto.serializer(),
        )

    suspend fun kanbanAssignees(
        baseUrl: String,
        slug: String,
    ): Result<KanbanAssigneesResponse> = get(
        baseUrl,
        "api/kanban/assignees?board=${slug.urlEncoded()}",
        KanbanAssigneesResponse.serializer(),
    )

    suspend fun kanbanTask(
        baseUrl: String,
        slug: String,
        taskId: String,
    ): Result<KanbanTaskDetailResponse> = get(
        baseUrl,
        "api/kanban/tasks/${taskId.urlEncoded()}?board=${slug.urlEncoded()}",
        KanbanTaskDetailResponse.serializer(),
    )

    suspend fun kanbanTaskLog(
        baseUrl: String,
        slug: String,
        taskId: String,
        tail: Int,
    ): Result<KanbanLogResponse> = get(
        baseUrl,
        "api/kanban/tasks/${taskId.urlEncoded()}/log?board=${slug.urlEncoded()}&tail=$tail",
        KanbanLogResponse.serializer(),
    )

    suspend fun kanbanEvents(
        baseUrl: String,
        slug: String,
        since: Long,
    ): Result<KanbanEventsPage> = get(
        baseUrl,
        "api/kanban/events?board=${slug.urlEncoded()}&since=$since",
        KanbanEventsPage.serializer(),
    )

    suspend fun kanbanCreateTask(
        baseUrl: String,
        slug: String,
        body: KanbanCreateTaskBody,
    ): Result<KanbanCreateResponse> = post(
        baseUrl,
        "api/kanban/tasks?board=${slug.urlEncoded()}",
        json.encodeToString(KanbanCreateTaskBody.serializer(), body),
        KanbanCreateResponse.serializer(),
    )

    suspend fun kanbanUpdateTask(
        baseUrl: String,
        slug: String,
        taskId: String,
        patch: JsonObject,
    ): Result<KanbanTaskEnvelope> = patchJson(
        baseUrl,
        "api/kanban/tasks/${taskId.urlEncoded()}?board=${slug.urlEncoded()}",
        json.encodeToString(JsonObject.serializer(), patch),
        KanbanTaskEnvelope.serializer(),
    )

    suspend fun kanbanBlock(
        baseUrl: String,
        slug: String,
        taskId: String,
        reason: String,
    ): Result<KanbanTaskEnvelope> = post(
        baseUrl,
        "api/kanban/tasks/${taskId.urlEncoded()}/block?board=${slug.urlEncoded()}",
        """{"reason":${reason.jsonString()}}""",
        KanbanTaskEnvelope.serializer(),
    )

    suspend fun kanbanUnblock(
        baseUrl: String,
        slug: String,
        taskId: String,
    ): Result<KanbanTaskEnvelope> = post(
        baseUrl,
        "api/kanban/tasks/${taskId.urlEncoded()}/unblock?board=${slug.urlEncoded()}",
        "{}",
        KanbanTaskEnvelope.serializer(),
    )

    suspend fun kanbanComment(
        baseUrl: String,
        slug: String,
        taskId: String,
        body: String,
        author: String?,
    ): Result<KanbanCommentResponse> {
        val authorPart = author
            ?.takeIf { it.isNotBlank() }
            ?.let { ""","author":${it.jsonString()}""" }
            .orEmpty()
        return post(
            baseUrl,
            "api/kanban/tasks/${taskId.urlEncoded()}/comments?board=${slug.urlEncoded()}",
            """{"body":${body.jsonString()}$authorPart}""",
            KanbanCommentResponse.serializer(),
        )
    }

    suspend fun kanbanLink(
        baseUrl: String,
        slug: String,
        parentId: String,
        childId: String,
    ): Result<KanbanLinkResponse> = post(
        baseUrl,
        "api/kanban/links/add?board=${slug.urlEncoded()}",
        linkBody(parentId, childId),
        KanbanLinkResponse.serializer(),
    )

    suspend fun kanbanUnlink(
        baseUrl: String,
        slug: String,
        parentId: String,
        childId: String,
    ): Result<KanbanLinkResponse> = post(
        baseUrl,
        "api/kanban/links/delete?board=${slug.urlEncoded()}",
        linkBody(parentId, childId),
        KanbanLinkResponse.serializer(),
    )

    suspend fun kanbanDispatch(
        baseUrl: String,
        slug: String,
        dryRun: Boolean,
        max: Int,
    ): Result<JsonObject> = post(
        baseUrl,
        "api/kanban/dispatch?board=${slug.urlEncoded()}" +
            "&dry_run=${if (dryRun) 1 else 0}&max=$max",
        "{}",
        JsonObject.serializer(),
    )

    suspend fun kanbanCreateBoard(
        baseUrl: String,
        request: KanbanBoardRequest,
    ): Result<KanbanBoardCreatedResponse> = post(
        baseUrl,
        "api/kanban/boards",
        json.encodeToString(KanbanBoardRequest.serializer(), request),
        KanbanBoardCreatedResponse.serializer(),
    )

    suspend fun kanbanUpdateBoard(
        baseUrl: String,
        slug: String,
        patch: KanbanBoardPatch,
    ): Result<KanbanBoardEnvelope> = patchJson(
        baseUrl,
        "api/kanban/boards/${slug.urlEncoded()}",
        json.encodeToString(KanbanBoardPatch.serializer(), patch),
        KanbanBoardEnvelope.serializer(),
    )

    suspend fun kanbanArchiveBoard(
        baseUrl: String,
        slug: String,
    ): Result<KanbanBoardDeletedResponse> = deleteJson(
        baseUrl,
        "api/kanban/boards/${slug.urlEncoded()}",
        KanbanBoardDeletedResponse.serializer(),
    )

    suspend fun kanbanSwitchBoard(
        baseUrl: String,
        slug: String,
    ): Result<KanbanSwitchResponse> = post(
        baseUrl,
        "api/kanban/boards/${slug.urlEncoded()}/switch",
        "{}",
        KanbanSwitchResponse.serializer(),
    )

    private fun linkBody(parentId: String, childId: String): String =
        """{"parent_id":${parentId.jsonString()},"child_id":${childId.jsonString()}}"""

    /** Absolute SSE URL for a stream id, opened by [SseClient]. */
    fun chatStreamUrl(baseUrl: String, streamId: String): String =
        "${baseUrl.trimEnd('/')}/api/chat/stream?stream_id=${streamId.urlEncoded()}"

    // ---- plumbing ----

    private suspend fun <T> get(
        baseUrl: String,
        path: String,
        deserializer: DeserializationStrategy<T>,
    ): Result<T> = execute<T>(baseUrl, path, deserializer) {
        Request.Builder().url(it).get()
    }

    /**
     * The raw-byte sibling of [execute]: same URL/error mapping, but success
     * hands back the body bytes (image and other opaque previews ride this).
     */
    private suspend fun executeBytes(
        baseUrl: String,
        path: String,
        build: (String) -> Request.Builder,
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        val url = joinUrl(baseUrl, path)
            ?: return@withContext Result.failure(ApiException(DataError.NotHermes))

        val request = try {
            build(url).build()
        } catch (e: IllegalArgumentException) {
            return@withContext Result.failure(ApiException(DataError.NotHermes))
        }

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val text = response.body?.string().orEmpty()
                    return@use Result.failure(ApiException(mapStatus(response.code, text)))
                }
                val bytes = response.body?.bytes()
                    ?: return@use Result.failure(ApiException(DataError.Malformed("empty file body")))
                Result.success(bytes)
            }
        } catch (e: Exception) {
            Result.failure(ApiException(e.toDataError()))
        }
    }

    private suspend fun getUnit(baseUrl: String, path: String): Result<Unit> =
        executeUnit(baseUrl, path) { Request.Builder().url(it).get() }

    private suspend fun <T> post(
        baseUrl: String,
        path: String,
        body: String,
        deserializer: DeserializationStrategy<T>,
    ): Result<T> = execute(baseUrl, path, deserializer) {
        Request.Builder().url(it).post(body.toRequestBody(jsonMedia))
    }

    private suspend fun <T> patchJson(
        baseUrl: String,
        path: String,
        body: String,
        deserializer: DeserializationStrategy<T>,
    ): Result<T> = execute(baseUrl, path, deserializer) {
        Request.Builder().url(it).patch(body.toRequestBody(jsonMedia))
    }

    private suspend fun <T> deleteJson(
        baseUrl: String,
        path: String,
        deserializer: DeserializationStrategy<T>,
    ): Result<T> = execute(baseUrl, path, deserializer) {
        Request.Builder().url(it).delete()
    }

    /** For endpoints whose response body is empty or not worth decoding. */
    private suspend fun postRaw(baseUrl: String, path: String, body: String): Result<Unit> =
        executeUnit(baseUrl, path) {
            Request.Builder().url(it).post(body.toRequestBody(jsonMedia))
        }

    /**
     * HTTP DELETE with a JSON body — rare on this server but real: `DELETE
     * /api/prompts` carries `{id}`, and a POST to the same path lands in the
     * *save* handler ("text is required"), which is exactly the bug this
     * plumbing exists to prevent.
     */
    private suspend fun deleteRaw(baseUrl: String, path: String, body: String): Result<Unit> =
        executeUnit(baseUrl, path) {
            Request.Builder().url(it).delete(body.toRequestBody(jsonMedia))
        }

    private suspend fun <T> execute(
        baseUrl: String,
        path: String,
        deserializer: DeserializationStrategy<T>,
        build: (String) -> Request.Builder,
    ): Result<T> = withContext(Dispatchers.IO) {
        val url = joinUrl(baseUrl, path)
            ?: return@withContext Result.failure(ApiException(DataError.NotHermes))

        val request = try {
            build(url).build()
        } catch (e: IllegalArgumentException) {
            return@withContext Result.failure(ApiException(DataError.NotHermes))
        }

        try {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        ApiException(mapStatus(response.code, text)),
                    )
                }
                val decoded = runCatching {
                    json.decodeFromString(deserializer, text)
                }.getOrElse {
                    return@withContext Result.failure(
                        ApiException(DataError.Malformed(it.message ?: "unreadable response")),
                    )
                }
                Result.success(decoded)
            }
        } catch (e: Exception) {
            Result.failure(ApiException(e.toDataError()))
        }
    }

    private suspend fun executeUnit(
        baseUrl: String,
        path: String,
        build: (String) -> Request.Builder,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val url = joinUrl(baseUrl, path)
            ?: return@withContext Result.failure(ApiException(DataError.NotHermes))

        val request = try {
            build(url).build()
        } catch (e: IllegalArgumentException) {
            return@withContext Result.failure(ApiException(DataError.NotHermes))
        }

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val text = response.body?.string().orEmpty()
                    return@withContext Result.failure(
                        ApiException(mapStatus(response.code, text)),
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(ApiException(e.toDataError()))
        }
    }

    /**
     * Order matters: `SSLException` and `UnknownHostException` both extend
     * `IOException`, so the specific cases must be tested first or every failure
     * collapses into "unreachable" and the user gets the wrong advice.
     */
    private fun Throwable.toDataError(): DataError = when (this) {
        is SocketTimeoutException -> DataError.Timeout
        is SSLException -> DataError.TlsFailure
        is UnknownHostException -> DataError.Unreachable
        is IOException -> DataError.Unreachable
        else -> DataError.Unknown(message ?: "request failed")
    }

    private fun mapStatus(code: Int, body: String): DataError = when (code) {
        401 -> DataError.Unauthorized
        403, 404 ->
            // A structured body means the server is explaining something specific:
            // a bound profile ("Profile is bound to the current session") or an
            // oversized file read ("File too large (… max N)") — both are actionable
            // in a way the generic 403/404 copies are not. A bare status keeps the
            // long-standing mapping.
            extractMessage(body)?.let { DataError.Server(code, it) }
                ?: if (code == 404) DataError.NotFound else DataError.Unauthorized
        409 -> {
            // A busy session carries the id of the run already going, so the UI
            // can offer to attach rather than showing a dead end.
            val busy = runCatching {
                json.decodeFromString(SessionBusyResponse.serializer(), body)
            }.getOrNull()
            if (busy?.activeStreamId != null) {
                DataError.SessionBusy(busy.activeStreamId)
            } else {
                DataError.Server(409, extractMessage(body) ?: "This session is busy.")
            }
        }
        else -> DataError.Server(code, extractMessage(body))
    }

    /** Surfaces the server's own `{"error": "..."}` wording rather than inventing one. */
    private fun extractMessage(body: String): String? = runCatching {
        val element = json.parseToJsonElement(body)
        ((element as? JsonObject)?.get("error") as? JsonPrimitive)?.contentOrNull
    }.getOrNull()

    private fun joinUrl(baseUrl: String, path: String): String? {
        val normalized = normalizeBaseUrl(baseUrl) ?: return null
        return "$normalized/$path"
    }

    private fun String.urlEncoded() = URLEncoder.encode(this, "UTF-8")

    private fun String.jsonString(): String = json.encodeToString(this)
}

/** Carries a [DataError] through `Result`, which cannot hold a typed failure. */
class ApiException(val error: DataError) : Exception(error.toString())

/**
 * Accepts what a person actually types and produces a usable base URL.
 *
 * A bare `192.168.1.5:8787` is the most natural thing to enter and is a valid URL
 * only once a scheme is assumed. Defaulting to `http://` matches the documented
 * LAN and direct-tailnet setups; a user on Tailscale Serve pastes the full
 * `https://` URL, which is preserved.
 */
fun normalizeBaseUrl(input: String): String? {
    val trimmed = input.trim().trimEnd('/')
    if (trimmed.isEmpty()) return null
    val withScheme = when {
        trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
        // A scheme-less `host:port` parses as the scheme "host", so it must be
        // prefixed rather than handed to the URL parser raw.
        else -> "http://$trimmed"
    }
    return withScheme.toHttpUrlOrNull()?.toString()?.trimEnd('/')
}

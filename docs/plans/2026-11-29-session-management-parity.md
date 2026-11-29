# Plan: Session Management Parity with the Hermes WebUI

**Spec:** `docs/specs/2026-11-29-session-management-parity-design.md`
**Base:** `feat/cli-chat-session-split` (this branch)
**Shape:** five slices, one branch. Each slice compiles, tests green, one commit
(or a small commit group). TDD per behaviour; no Compose UI tests.

Ground rules (from AGENTS.md):
- CI is the source of truth. `./gradlew :app:testDebugUnitTest` and
  `./gradlew :app:assembleDebug` locally.
- No dependency changes, no version bumps. `PullToRefreshBox`,
  `ModalBottomSheet`, `Checkbox`, `AlertDialog` and `FileProvider` are already
  available (verified: `androidx.compose.material3.pulltorefresh.PullToRefreshBox`
  exists in material3 1.4.0; `FileProvider` is already declared in the manifest).
- Colours from `MaterialTheme.colorScheme`; motion from `ui/theme/Motion.kt`.

---

## Slice 1 — Pull-to-refresh + loader (All Sessions)

**Files:** `ui/sessions/SessionsListScreen.kt`.

1. Wrap the list region in `PullToRefreshBox(isRefreshing = state.isRefreshing,
   onRefresh = viewModel::refresh)`, keeping the existing `when` content inside.
2. Add `isRefreshing: Boolean` to `SessionsUiState`; `refresh()` re-fetches the
   session list without clearing the current rows (so the list stays visible
   under the indicator).
3. Keep the first-load state a centered `CircularProgressIndicator`.

**Test (`sessions/SessionRefreshTest.kt`):** a reducer test — `refresh()` keeps
`isLoading` behaviour distinct from `isRefreshing` (first load vs refresh).

**Acceptance:** pull down → indicator → list unchanged or updated; no blank
flash on refresh.

---

## Slice 2 — Projects

**Wire (`core/model/Wire.kt`):**
- `ProjectDto(@SerialName("project_id") projectId, name, color: String? = null,
  profile: String? = null, @SerialName("created_at") createdAt: Double? = null)`
- `ProjectsResponse(projects: List<ProjectDto> = emptyList(), activeProfile: String? = null)`
- `ProjectEnvelope(ok: Boolean = false, project: ProjectDto? = null)`
- Add `@SerialName("project_id") projectId: String? = null` to `SessionRow`.

**API (`core/net/HermesApi.kt`):**
- `projects(baseUrl): Result<ProjectsResponse>` → `GET api/projects`
- `createProject(baseUrl, name, color?): Result<ProjectEnvelope>` → `POST api/projects/create`
- `renameProject(baseUrl, projectId, name, color?): Result<ProjectEnvelope>` → `POST api/projects/rename`
- `deleteProject(baseUrl, projectId): Result<Unit>` → `POST api/projects/delete`

**Repository (`data/projects/ProjectsRepository.kt`):** thin wrapper resolving
`baseUrl` from `ServerState`, mirroring `SessionRepository`.

**ViewModel (`ui/sessions/SessionsViewModel.kt`):**
- state: `projects: List<ProjectDto>`, `activeProjectId: String?`,
  `projectSheetOpen: Boolean`, `projectBusy: Boolean`
- `ProjectFilter` sealed/enum: `All`, `Unassigned`, `Project(id)`
- `projectFilterFor(row)` and a derivation `visible` = existing filter then
  project filter (Archived-excluded).
- actions: `openProjectSheet/closeProjectSheet`, `selectProjectFilter`,
  `createProject(name, color)`, `renameProject(id, name)`, `deleteProject(id)`,
  `moveSession(sessionId, projectId?)`.

**UI (`ui/sessions/SessionsListScreen.kt` + `ui/sessions/ProjectsSheet.kt`):**
- A filter row (below the All/Chats/CLI switch) showing the active project name
  with a `FilterList`/`FolderOpen` leading icon and a `ExpandMore` trailing.
  Tapping opens a `ModalBottomSheet`.
- Sheet: `All sessions`, `Unassigned` (only when unassigned rows exist), a
  `HorizontalDivider`, each project (colour dot + name, selected shows a check),
  then `New project…`. Long-press (or a trailing ⋮) on a row offers rename /
  delete.
- Create/rename dialog: `AlertDialog` with an `OutlinedTextField` + a swatch
  row of preset colours (from `ui/theme/Color.kt`).
- Delete: confirm `AlertDialog`.

**Tests (`projects/ProjectFilterTest.kt`):** All/Unassigned/`Project(id)`
filtering across both buckets, archived excluded; `ProjectDto` /
`ProjectsResponse` / `ProjectEnvelope` decode.

**Rule:** client-side filter on one `/api/sessions` response (WebUI parity).

---

## Slice 3 — Row action menu expansion (all ten actions)

**Wire:** add `@SerialName("share_token") shareToken: String? = null` to
`SessionRow`; `ShareDto(token, url, title, messageCount, createdAt)`,
`ShareResponse(ok, share: ShareDto? = null, session: SessionRow? = null)`.

**API (`core/net/HermesApi.kt`):**
- `setPinned(baseUrl, sessionId, pinned): Result<Unit>` → `POST api/session/pin`
- `moveSession(baseUrl, sessionId, projectId: String?): Result<Unit>` → `POST api/session/move`
- `duplicateSession(baseUrl, sessionId): Result<Unit>` → `POST api/session/duplicate`
- `regenerateTitle(baseUrl, sessionId): Result<Unit>` → `POST api/session/title/regenerate`
- `createShare(baseUrl, sessionId): Result<ShareResponse>` → `POST api/share/create`
- `revokeShare(baseUrl, sessionId): Result<Unit>` → `POST api/share/revoke`
- `exportSessionHtml(baseUrl, sessionId): Result<ByteArray>` → `GET api/session/export?session_id=…&format=html`
  (use the existing `executeBytes` helper).

**Repository:** extend `SessionRepository` with the mutation wrappers; new
`data/share/ShareRepository.kt` for share create/revoke; `data/export/SessionExport.kt`
writes bytes to `cacheDir/exports/<slug>.html` and returns a content `Uri`
via `FileProvider.getUriForFile`.

**ViewModel:**
- `setPinned(row)`, `duplicate(row)`, `regenerateTitle(row)`,
  `moveToProject(row, projectId)`, `share(row)`, `revokeShare(row)`,
  `exportHtml(row)`, `copyLink(row)`
- `busySessionId: String?` so the row shows a small progress and the menu is
  disabled while an action is in flight.
- Effects: `SessionsEffect.Message(text)` snackbars; `SessionsEffect.ShareIntent(uri/text)`
  for the system sheet; `SessionsEffect.Copied` for the clipboard toast.

**UI (`SessionCard`):** the `DropdownMenu` grows to ten items grouped with
`HorizontalDivider`s:
`Copy link · Share · Rename · Pin/Unpin · Move to project · Duplicate ·
Regenerate title · Export as HTML · Archive/Restore · Delete`.
The `Move to project` item opens the Projects sheet in "pick a project" mode.
Read-only rows still show no menu.

**Intent handling (`SessionsListScreen.kt`):** collect `SessionsEffect`; for
share/export build `Intent.ACTION_SEND` and `context.startActivity(chooser)`.

**Pin sort:** sort pinned rows first within each bucket (WebUI parity).

**Tests (`sessions/SessionActionAvailabilityTest.kt`):** read-only row → no
actions; pin toggling updates `pinned`; share/export produce the right
intent payload from a pure builder fn (`buildShareText(url)`, `exportFileName(title)`).

---

## Slice 4 — Archived toggle + paging

**ViewModel state:** `showArchived: Boolean`, `archivedRows: List<SessionRow>`,
`archivedOffset: Int`, `archivedTotal: Int`, `archivedLoading: Boolean`.

- `loadFirstPage()` requests `include_archived=1&archived_limit=<PAGE>` and
  splits the response: non-archived rows → `sessions`, archived → `archivedRows`;
  `archivedTotal` from `archived_count`.
- `toggleArchived()` flips `showArchived`; on expand fetches the first page.
- `loadMoreArchived()` appends `archived_offset += PAGE` page, deduping by
  `sessionId`.
- `refresh()` resets the archived window.

**API:** `sessions(baseUrl, includeArchived, archivedLimit, archivedOffset)` —
extend the existing `sessions(...)` signature; add `archivedCount` to
`SessionListResponse`.

**UI:** a footer item after the parameterised list: a `TextButton` reading
`Show N archived` / `Hide archived`. When expanded, archived rows render below
a `HorizontalDivider` under a quiet `Archived` label, dimmed
(`onSurfaceVariant`), each with a `Restore` menu action; scrolling the end of
the archived section triggers `loadMoreArchived()`.

**Tests (`sessions/ArchivedPagingTest.kt`):** append + dedupe by id; offset
advances by page; refresh resets; `archivedCount` decode.

---

## Slice 5 — Select mode (batch archive / delete)

**ViewModel state:** `selectionMode: Boolean`, `selected: Set<String>`,
`batchBusy: Boolean`, `batchProgress: Pair<Int,Int>?`.

- `enterSelection()`, `exitSelection()` (clears `selected`),
  `toggleSelected(id)`, `selectAllVisible()`.
- `archiveSelected()` / `deleteSelected()`: confirm dialog → sequential calls →
  snackbar with counts → reload.

**UI:** a `Select` action (icon+label) in the top app bar enters the mode. In
selection mode the top bar becomes a contextual bar: close (X), `N selected`,
`Select all`, `Archive`, `Delete`. Rows grow a leading `Checkbox` and a tap
toggles selection instead of opening.

**Tests (`sessions/SelectionReducerTest.kt`):** toggle, select-all over the
visible list, clear on exit, archived rows excluded from select-all.

---

## Final

- Full `:app:testDebugUnitTest` + `:app:assembleDebug` green.
- One fresh-context whole-branch review against this plan and spec; fix
  Critical/Important before push.
- Push `feat/cli-chat-session-split`, watch CI.

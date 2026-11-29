# Session Management Parity with the Hermes WebUI — Design

**Date:** 2026-11-29
**Status:** planned
**Base:** `feat/cli-chat-session-split` (extends it)

## Problem

The All Sessions screen lags the WebUI sidebar. The WebUI lets a user group
sessions into **projects**, hide/show **archived** conversations, and act on a
row with a ten-item menu. The app had rename/archive/delete only, and the
session list had no way to pull-to-refresh.

This design brings the app to parity, in five slices, with no server change:
every action maps to an endpoint the server already exposes.

## Recon: what the WebUI actually does

### Sidebar filters (screenshot 1)

- **Source tabs** — `WebUI sessions (n)` / `CLI sessions (n)`. Already shipped
  on this branch as the All/Chats/CLI switch.
- **Project bar** — `All` · `Unassigned` · one chip per project (colour dot) ·
  a `+` chip. `Unassigned` renders only when unassigned sessions exist. Tap =
  filter, double-tap = rename, right-click = context menu (delete).
  (`static/sessions.js:9690-9780`, `13269`, `13313`)
- **Archived toggle** — `Show N archived` / `Hide archived`, rendering archived
  rows inline with their own paging (`_showArchived`, `static/sessions.js:9820`).
- **Select** — batch-select mode for multi-delete.

### Row ⋮ menu (screenshot 2) — all real endpoints

| Action | Endpoint | Body |
| --- | --- | --- |
| Copy conversation link | *(client)* | — |
| Rename conversation | `POST /api/session/rename` | `{session_id, title}` |
| Share / Revoke | `POST /api/share/create` / `revoke` | `{session_id}` |
| Pin / Unpin | `POST /api/session/pin` | `{session_id, pinned}` |
| Move to project | `POST /api/session/move` | `{session_id, project_id\|null}` |
| Archive / Restore | `POST /api/session/archive` | `{session_id, archived}` |
| Duplicate | `POST /api/session/duplicate` | `{session_id}` |
| Export as HTML | `GET /api/session/export?session_id=…&format=html` | — |
| Regenerate title | `POST /api/session/title/regenerate` | `{session_id}` |
| Delete conversation | `POST /api/session/delete` | `{session_id}` |

### Projects API

- `GET /api/projects` → `{projects: [{project_id, name, color, profile,
  created_at}], active_profile, other_profile_count}`
- `POST /api/projects/create` → `{name, color?}` → `{ok, project}`
- `POST /api/projects/rename` → `{project_id, name, color?}` → `{ok, project}`
- `POST /api/projects/delete` → `{project_id}` → `{ok}`
- `POST /api/session/move` is the assign call (WebUI also has `/projects/bind`;
  `/session/move` is the session-side equivalent and is what the row menu uses).

### Server facts the client relies on

- Every `/api/sessions` row already carries `project_id`, `pinned`,
  `archived`, `share_token` — the app currently drops `project_id` and
  `share_token`.
- `/api/sessions` accepts `include_archived=1`, plus `archived_limit` /
  `archived_offset` for the archived bucket; the response echoes
  `archived_count`, `archived_webui_count`, `archived_cli_count` and, when
  paging, `archived_limit` / `archived_offset`. The non-archived list is
  returned whole, so **infinite scroll applies to the archived bucket**, and
  pull-to-refresh is a plain re-fetch.
- Share returns `{ok, share: {token, url: "/share/<token>", title,
  message_count, created_at, updated_at}, session}`.
- Export returns the rendered HTML body with `Content-Type: text/html;
  charset=utf-8`.

## Decisions (from the user)

1. **All five features**, phased, one branch.
2. **Projects as a dropdown + sheet**, not an inline chip row (mobile-native;
   a 40-project chip row does not fit a phone).
3. **All ten row actions.**
4. **Export and Share go to the system share sheet** — Export downloads the
   HTML to the cache dir and `ACTION_SEND`s a `text/html` URI; Share creates a
   public link and `ACTION_SEND`s the URL.
5. **Exact WebUI archived toggle** — `Show N archived` / `Hide archived`,
   archived rows appended, paged.
6. **Select mode** included, with batch archive / delete.

## Design

### Slice 1 — Pull-to-refresh + loader (All Sessions)

- `PullToRefreshBox` (material3) wraps the list. Pull triggers the existing
  `SessionsViewModel.refresh()`.
- The indeterminate loader stays a centered `CircularProgressIndicator`; the
  full-height "loading" state uses a small centered spinner rather than a bare
  surface. No new dependency: the material3 `PullToRefresh` API is already in
  the BOM the app pins.

### Slice 2 — Projects

- `ProjectDto(projectId, name, color, profile, createdAt)` in `Wire.kt`.
- `ProjectsResponse`, `ProjectMutationResponse`, `ProjectsRepository` wrapping
  the five endpoints.
- `SessionsViewModel` gains `projects: List<ProjectDto>`, `activeProjectId:
  String?` (`null` = All, a sentinel `UNASSIGNED` = Unassigned), loaded with the
  session list.
- **UI:** a `FilledTonalButton`-style filter row above the list, showing the
  active filter ("All sessions" / project name / "Unassigned"). Tapping opens a
  **ModalBottomSheet** listing `All`, `Unassigned` (only when such rows exist),
  each project (colour dot + name), then a divider and **New project…** and,
  for the active project, rename/delete actions. This replaces the WebUI chip
  bar; the sheet is the M3-idiomatic equivalent on a phone.
- Filtering is client-side on `project_id`, mirroring the WebUI (one
  `/api/sessions` call, no refetch).
- Create/rename via a small `AlertDialog` with a text field and a colour
  swatch row; delete via a confirm dialog.

### Slice 3 — Row action menu expansion

- `SessionRepository` gains `setPinned`, `moveToProject`, `duplicate`,
  `regenerateTitle`; `ShareRepository` gains `create` / `revoke`; export is a
  raw byte fetch.
- `SessionCard`'s `DropdownMenu` grows to the ten items, grouped with dividers:
  *Copy link · Share · Rename · Pin/Unpin · Move to project · Duplicate ·
  Regenerate title · Export HTML · Archive/Restore · Delete*. Items that need
  the network show a per-row busy state; failures surface as snackbars.
- Pin contributes the pinned-first sort the WebUI already has.
- Read-only rows keep the current gate: no menu at all.
- Export writes `cacheDir/exports/<title>.html` and `ACTION_SEND`s it via a
  `FileProvider`; Share uses `ACTION_SEND` with the URL text.

### Slice 4 — Archived toggle + paging

- `SessionsViewModel` tracks `showArchived`, `archivedRows`,
  `archivedOffset`, `archivedTotal`.
- A footer row under the list: `Show N archived` / `Hide archived`. Expanding
  fetches `include_archived=1&archived_limit=…&archived_offset=…`; scrolling to
  the bottom of the archived section loads the next page.
- Archived rows render dimmed with a "Restore" action in their menu.
- Pull-to-refresh resets the archived paging window.

### Slice 5 — Select mode

- A `Select` action in the toolbar enters selection mode; rows grow
  checkboxes; the top bar becomes a contextual bar with a count, **Archive**,
  **Delete**, and **Cancel**.
- Batch archive calls `setArchived` per row (the server has no batch
  endpoint); batch delete calls `delete` per row, sequentially, with a
  progress count. Both confirm first.

## Testing

- `ProjectDto` decode + `ProjectsResponse` decode (wire test).
- Project filter derivation: All / Unassigned / single project, across both
  buckets, archived excluded.
- Archived paging reducer: append page, dedupe by id, reset on refresh.
- Row-action availability: read-only rows expose none.
- Selection reducer: toggle, select-all-in-view, clear on mode exit.
- The existing 482 tests must stay green; no test uses Compose UI.

## Version constraints

No dependency change. `PullToRefreshBox`, `ModalBottomSheet`, `Checkbox`,
`AlertDialog`, `FileProvider` (androidx.core, already present) all ship in the
current BOM/SDK set. Do not bump the BOM, material3, Kotlin, AGP or SDK.

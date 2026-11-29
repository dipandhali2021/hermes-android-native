# CLI / Chat Session Split — Design

**Date:** 2026-11-29
**Status:** implemented (`feat/cli-chat-session-split`)

## Problem

The Home screen shows one flat "Recent" list, and the All Sessions list one
flat list. The Hermes WebUI sidebar splits sessions into **WebUI (chat)** and
**CLI** buckets and lets you filter them. This app had no such split, even
though the server already distinguishes the two.

## The enabling discovery

`GET /api/sessions` already returns, on every row:

- `is_cli_session` (bool) — the flag the WebUI sidebar itself uses
- `session_source`, `source_tag`, `raw_source`, `source_label` — source tags
  (`cli`, `tui`, `acp`, `webui`, `messaging`, `cron`, `webhook`, `kanban`, …)
- `is_messaging_session`, `read_only`, `is_read_only`
- top-level `cli_session_count` alongside `webui_session_count`

The app was dropping all of them (`Json { ignoreUnknownKeys = true }` plus a
`SessionRow` that never declared the fields). The split therefore needs **no
server change and no new network call** — the app deserializes the fields and
partitions the single `/api/sessions` response in memory, exactly as the WebUI
sidebar does. The server also accepts `?sidebar_source=webui|cli`, but the
client does not need it and does not use it.

## Classification

`SessionRow.source()` mirrors the server's `is_cli_session_row()` and the
WebUI's `_isCliSession()`:

1. any `webui` tag → **Chat**
2. any `messaging`/`cron`/`webhook`/`kanban`/`tool`/`api`/`subagent` tag → **Chat**
3. `is_cli_session == true`, or a `cli`/`tui`/`acp` tag → **CLI**
4. otherwise → **Chat**

Rule 4 is the old-server contract: a server that sends none of these fields
never invents a CLI bucket, so the CLI switch simply finds nothing.

## Home

- A single-select M3 segmented button sits between the **Recent** heading and
  the **All sessions** button: **Chats** / **CLI**. The selected segment shows
  a leading check (`SegmentedButtonDefaults.Icon(active = …)`); the unselected
  segment shows the label only.
- The switch filters one list to exactly `RECENT_LIMIT` (5) rows of that
  bucket, sorted by last activity (`SessionRow.sortTime`), newest first.
- Default bucket is **Chats**; the selection persists in DataStore
  (`SettingsStore` key `home_session_filter`) and, like `pinned_panels`, is
  cleared only on sign-out — never on a server-URL change.
- A bucket with nothing in it shows the existing empty-recent state; the
  screen never goes blank.
- A CLI row carries a small trailing terminal glyph; a chat row carries none,
  so absence is the chat signal.

## All Sessions

- A three-way single-select segmented button under the search field:
  **All** / **Chats** / **CLI**, defaulting to **All**.
- Search always spans both buckets. When a non-blank query matches only one
  bucket, the switch **auto-selects** it so the matches are on screen; when it
  matches both, a quiet "More results in …" line points at the other bucket.
- CLI rows carry the same terminal glyph; read-only rows withhold the overflow
  (rename/archive/delete) menu rather than showing dead items.

## Opening a session

A CLI session opens in the normal transcript and is **continuable** — a CLI
session is not read-only (confirmed against the WebUI, where `read_only` is a
separate flag for subagent/imported-agent sessions). Only a row the server
marks `read_only` / `is_read_only` locks the composer, which is then replaced
by a quiet "Read-only session" notice.

## Version constraints

No dependency changed. The segmented controls use `SegmentedButton` /
`SingleChoiceSegmentedButtonRow` already provided by material3 through Compose
BOM 2026.06.01, the same components `SettingsScreen.kt` already uses. Do not
bump the BOM or material3 for this feature.

## Testing

- `SessionSourceTest` — the classifier: plain/flag/tag rows, webui-wins,
  messaging-wins, non-CLI tags, case/space folding.
- `SessionSourceWireTest` — the classifier against a real `/api/sessions`
  payload, plus `read_only` decoding from both spellings.
- `SessionFilterSearchTest` — blank query honours the filter; a query spans
  every bucket; archived rows never surface.
- `SessionDetailReadOnlyTest` — `SessionDetail.isReadOnly` from both spellings.
- `HomeSessionFilterStoreTest`, `HomeFilterViewModelTest` — the persisted Home
  selection and its decode default.

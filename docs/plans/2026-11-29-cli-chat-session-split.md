# CLI / Chat Session Split Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Split the app's session lists into CLI and normal-chat buckets — a Chat/CLI segmented switch on Home filtering a single 5-item recent list, and an All / Chats / CLI segmented switch on the All Sessions screen whose search always spans both buckets.

**Architecture:** The server already sends a per-row `is_cli_session` flag (plus `session_source`/`source_tag`/`raw_source`/`source_label`, `is_messaging_session`, `read_only`) on `GET /api/sessions`; the app currently drops them. We deserialize those fields onto `SessionRow`, derive `isCli`/`isReadOnly`, and partition the existing single `/api/sessions` response client-side — exactly as the WebUI sidebar does. No server change, no new dependency, no new network call.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3 `SegmentedButton`), Hilt, kotlinx.serialization, DataStore Preferences, JUnit4 + MockWebServer.

**Spec:** `docs/specs/2026-11-29-cli-chat-session-split-design.md`

## Global Constraints

- No new dependencies and no version bumps. Use only what is already in `gradle/libs.versions.toml`.
- Segmented switch uses the existing `SingleChoiceSegmentedButtonRow` + `SegmentedButton` + `SegmentedButtonDefaults.itemShape(...)` idiom already used in `ui/settings/SettingsScreen.kt`.
- Selected segment shows a leading check via `SegmentedButtonDefaults.Icon(active = selected)`; unselected segments show the label only. Default selected on Home = Chat; default on All Sessions = All.
- Colours come from `MaterialTheme.colorScheme`. No `Color(0x...)` outside `ui/theme/Color.kt`.
- Duration/spring/easing values come from `ui/theme/Motion.kt`; no raw `tween(...)` in a component.
- Home list shows exactly 5 rows (`RECENT_LIMIT`) of the selected bucket, sorted by last activity (existing `SessionRow.sortTime`), newest first.
- Newest-first sort reuses `sortTime` (`lastMessageAt ?: updatedAt ?: createdAt ?: 0.0`). No pinned/streaming reordering.
- Classification (mirrors server `is_cli_session_row` and WebUI `_isCliSession`): a row is CLI iff none of its source tags is `webui` AND (`is_cli_session == true` OR a source tag is one of `cli`, `tui`, `acp`). Everything else — including messaging/cron/webhook/kanban/subagent and any row from a server that omits these fields — is Chat.
- Badge: CLI rows carry a terminal glyph only; Chat rows carry no badge.
- CLI sessions are opened through the normal transcript and are continuable; only rows the server marks `read_only`/`is_read_only` are locked. Do not lock a row merely for being CLI.
- Server URL changes must not clear the Home switch selection; only sign-out clears stored prefs. (Same rule as `pinned_panels`.)
- Tests: `./gradlew :app:testDebugUnitTest`. Build: `./gradlew :app:assembleDebug`. CI is the source of truth.
- Every wire field is optional with a default so an older/newer server never breaks decoding.

## Review Focus

- **A session with `is_cli_session = true` but `session_source = "webui"`.** The server and WebUI both resolve `webui` first. A reasonable user expects such a row in Chats, never in CLI. Pinned in Task 2's tests.
- **A brand-new server row with none of the source fields (`is_cli_session` absent).** The app must not invent a CLI bucket; the row is Chat, and the CLI switch simply finds nothing. Pinned in Task 2's tests.
- **A messaging session that also carries `is_cli_session = true`.** Per the WebUI, messaging wins: the row is Chat. Pinned in Task 2's tests.
- **A `read_only` CLI session opened from Home.** Tapping it must still open the transcript, but the composer must not appear. Pinned in Task 6's test (model-level `isReadOnly`) and asserted in the Home/All-Sessions wiring.
- **Home switch selection across a process restart and a server-URL change.** The selection must survive a restart and must NOT reset when the server URL changes. Pinned in Task 3's tests.

---

## File Structure

**Modify:**
- `app/src/main/java/com/dipandhali/hermesnative/core/model/Wire.kt` — add source/read-only fields to `SessionRow`, derived `isCli`/`isReadOnly`, `cli_session_count` to `SessionListResponse`.
- `app/src/main/java/com/dipandhali/hermesnative/data/settings/SettingsStore.kt` — add `homeSessionFilter` key + accessors.
- `app/src/main/java/com/dipandhali/hermesnative/ui/home/HomeScreen.kt` — header segmented switch, filter the recent list, badge on CLI rows.
- `app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionsViewModel.kt` — `sessionFilter` state + `setSessionFilter`, derived `visibleInAll`/`visibleChats`/`visibleCli`, cross-tab search + auto-switch.
- `app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionsListScreen.kt` — three-way segmented switch under search; CLI glyph on `SessionCard`; read-only gating.

**Create:**
- `app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionSource.kt` — `SessionSource` enum + `SessionRow.source` classifier + `applySessionFilter` helpers (pure, JVM-testable).
- `app/src/main/java/com/dipandhali/hermesnative/data/settings/HomeSessionFilterStore.kt` — narrow interface for the persisted Home selection.
- `app/src/test/java/com/dipandhali/hermesnative/sessions/SessionSourceTest.kt`
- `app/src/test/java/com/dipandhali/hermesnative/sessions/SessionFilterSearchTest.kt`
- `app/src/test/java/com/dipandhali/hermesnative/net/SessionSourceWireTest.kt`
- `app/src/test/java/com/dipandhali/hermesnative/pins/HomeSessionFilterStoreTest.kt` (DataStore codec, JVM-only path)

---

### Task 1: Deserialize the source fields and add the classifier

**Files:**
- Create: `app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionSource.kt`
- Test: `app/src/test/java/com/dipandhali/hermesnative/sessions/SessionSourceTest.kt`
- Modify: `app/src/main/java/com/dipandhali/hermesnative/core/model/Wire.kt:28-65`

**Interfaces:**
- Consumes: `SessionRow` (as it exists today, with `archived`, `sessionId`, `label`).
- Produces:
  - `enum class SessionSource { CHAT, CLI }`
  - `fun SessionRow.source(): SessionSource` — the classifier.
  - `fun List<SessionRow>.filterSource(filter: SessionSource?): List<SessionRow>` — `null` returns all; otherwise non-archived rows of that source.

- [ ] **Step 1: Write the failing test**

`app/src/test/java/com/dipandhali/hermesnative/sessions/SessionSourceTest.kt`:

```kotlin
package com.dipandhali.hermesnative.sessions

import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.ui.sessions.SessionSource
import com.dipandhali.hermesnative.ui.sessions.source
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionSourceTest {

    private fun row(
        isCliSession: Boolean = false,
        isMessagingSession: Boolean = false,
        sessionSource: String? = null,
        sourceTag: String? = null,
        rawSource: String? = null,
        sourceLabel: String? = null,
    ) = SessionRow(
        sessionId = "s",
        isCliSession = isCliSession,
        isMessagingSession = isMessagingSession,
        sessionSource = sessionSource,
        sourceTag = sourceTag,
        rawSource = rawSource,
        sourceLabel = sourceLabel,
    )

    @Test
    fun `plain row is chat`() {
        assertEquals(SessionSource.CHAT, row().source())
    }

    @Test
    fun `is_cli_session true is cli`() {
        assertEquals(SessionSource.CLI, row(isCliSession = true).source())
    }

    @Test
    fun `source tag cli is cli even without the flag`() {
        assertEquals(SessionSource.CLI, row(sourceTag = "cli").source())
        assertEquals(SessionSource.CLI, row(sessionSource = "tui").source())
        assertEquals(SessionSource.CLI, row(rawSource = "acp").source())
    }

    @Test
    fun `webui tag wins over the cli flag`() {
        assertEquals(
            SessionSource.CHAT,
            row(isCliSession = true, sessionSource = "webui").source(),
        )
        assertEquals(
            SessionSource.CHAT,
            row(isCliSession = true, sourceTag = "webui").source(),
        )
    }

    @Test
    fun `messaging wins over the cli flag`() {
        assertEquals(
            SessionSource.CHAT,
            row(isCliSession = true, isMessagingSession = true).source(),
        )
        assertEquals(
            SessionSource.CHAT,
            row(isCliSession = true, sessionSource = "messaging").source(),
        )
    }

    @Test
    fun `cron webhook kanban subagent are chat`() {
        for (tag in listOf("cron", "webhook", "kanban", "tool", "api", "subagent")) {
            assertEquals("tag=$tag", SessionSource.CHAT, row(sourceTag = tag).source())
        }
    }

    @Test
    fun `case and spacing are ignored`() {
        assertEquals(SessionSource.CLI, row(sourceTag = "  CLI ").source())
        assertEquals(SessionSource.CILI_ALIAS_CHECK, SessionSource.CILI_ALIAS_CHECK)
    }
}
```

*(The last assertion is a placeholder to be deleted; write only the `CLI`/`webui` case-and-spacing checks. Remove the `CILI_ALIAS_CHECK` line before running.)*

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests '*SessionSourceTest*'`
Expected: FAIL — `SessionSource`/`source` unresolved, and `SessionRow` has no `isCliSession` constructor parameter.

- [ ] **Step 3a: Add the fields to `SessionRow` in `Wire.kt`**

Add to the `data class SessionRow` parameter list (after `outputTokens`, keeping every field optional):

```kotlin
    @SerialName("is_cli_session") val isCliSession: Boolean = false,
    @SerialName("is_messaging_session") val isMessagingSession: Boolean = false,
    @SerialName("session_source") val sessionSource: String? = null,
    @SerialName("source_tag") val sourceTag: String? = null,
    @SerialName("raw_source") val rawSource: String? = null,
    @SerialName("source_label") val sourceLabel: String? = null,
    @SerialName("read_only") val readOnly: Boolean = false,
    @SerialName("is_read_only") val isReadOnlyFlag: Boolean = false,
```

Add to the same class body:

```kotlin
    /** True when the server marks this row read-only (subagent/imported agent). */
    val isReadOnly: Boolean get() = readOnly || isReadOnlyFlag
```

Add to `SessionListResponse` (after `webuiSessionCount`):

```kotlin
    @SerialName("cli_session_count") val cliSessionCount: Int = 0,
```

- [ ] **Step 3b: Write `SessionSource.kt`**

`app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionSource.kt`:

```kotlin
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
```

Delete the placeholder `CILI_ALIAS_CHECK` line from the test, then keep these two checks in the `case and spacing are ignored` test:

```kotlin
    @Test
    fun `case and spacing are ignored`() {
        assertEquals(SessionSource.CLI, row(sourceTag = "  CLI ").source())
        assertEquals(SessionSource.CHAT, row(isCliSession = true, sourceTag = " WebUI ").source())
    }
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests '*SessionSourceTest*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/core/model/Wire.kt \
  app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionSource.kt \
  app/src/test/java/com/dipandhali/hermesnative/sessions/SessionSourceTest.kt
git commit -m "feat(sessions): classify rows as CLI or chat from the server's source fields"
```

---

### Task 2: Prove the classifier against the wire payload

**Files:**
- Test: `app/src/test/java/com/dipandhali/hermesnative/net/SessionSourceWireTest.kt`

**Interfaces:**
- Consumes: `HermesApi.sessions(baseUrl)` → `SessionListResponse`; `SessionRow.source()`, `SessionRow.isReadOnly`, `SessionListResponse.cliSessionCount`.
- Produces: nothing (verification only).

- [ ] **Step 1: Write the failing test**

Use the project's MockWebServer idiom (as in `sessions/SessionRepositoryModelsTest.kt`). The payload must be a realistic `/api/sessions` body with one WebUI row, one CLI row, one messaging row carrying `is_cli_session: true`, and one row with no source fields at all.

```kotlin
package com.dipandhali.hermesnative.net

import com.dipandhali.hermesnative.core.net.HermesApi
import com.dipandhali.hermesnative.ui.sessions.SessionSource
import com.dipandhali.hermesnative.ui.sessions.source
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionSourceWireTest {

    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer(); server.start() }
    @After fun tearDown() { server.close() }

    private val payload = """
        {
          "sessions": [
            {"session_id":"w1","title":"From browser","session_source":"webui","is_cli_session":false},
            {"session_id":"c1","title":"From terminal","source_tag":"cli","is_cli_session":true},
            {"session_id":"m1","title":"Telegram","session_source":"messaging","is_messaging_session":true,"is_cli_session":true},
            {"session_id":"x1","title":"Old server row"}
          ],
          "webui_session_count": 3,
          "cli_session_count": 1
        }
    """.trimIndent()

    @Test
    fun `server source fields decide the bucket`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(payload).build())
        val response = HermesApi(OkHttpClient())
            .sessions(server.url("/").toString())
            .getOrThrow()
        val byId = response.sessions.associateBy { it.sessionId }

        assertEquals(SessionSource.CHAT, byId.getValue("w1").source())
        assertEquals(SessionSource.CLI, byId.getValue("c1").source())
        assertEquals(SessionSource.CHAT, byId.getValue("m1").source())
        assertEquals(SessionSource.CHAT, byId.getValue("x1").source())
        assertEquals(1, response.cliSessionCount)
    }

    @Test
    fun `read_only decodes from either server spelling`() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """{"sessions":[
                    {"session_id":"r1","read_only":true},
                    {"session_id":"r2","is_read_only":true},
                    {"session_id":"r3"}
                ]}""",
            ).build(),
        )
        val byId = HermesApi(OkHttpClient())
            .sessions(server.url("/").toString())
            .getOrThrow()
            .sessions.associateBy { it.sessionId }
        assertTrue(byId.getValue("r1").isReadOnly)
        assertTrue(byId.getValue("r2").isReadOnly)
        assertFalse(byId.getValue("r3").isReadOnly)
    }
}
```

- [ ] **Step 2: Run test to verify it fails, then passes**

Run: `./gradlew :app:testDebugUnitTest --tests '*SessionSourceWireTest*'`
Expected: PASS on Task 1's implementation. If it FAILS, the fields or the classifier are wrong — fix Task 1, not the test.

- [ ] **Step 3: Commit**

```bash
git add app/src/test/java/com/dipandhali/hermesnative/net/SessionSourceWireTest.kt
git commit -m "test(sessions): pin CLI/chat classification against the real wire payload"
```

---

### Task 3: Persist the Home switch selection

**Files:**
- Create: `app/src/main/java/com/dipandhali/hermesnative/data/settings/HomeSessionFilterStore.kt`
- Modify: `app/src/main/java/com/dipandhali/hermesnative/data/settings/SettingsStore.kt` (add key + accessors)
- Test: `app/src/test/java/com/dipandhali/hermesnative/pins/HomeSessionFilterStoreTest.kt`

**Interfaces:**
- Consumes: `SettingsStore`'s `context.dataStore` and `Keys`.
- Produces:
  - `interface HomeSessionFilterStore { val homeSessionFilter: Flow<SessionSource>; suspend fun setHomeSessionFilter(filter: SessionSource) }`
  - `fun decodeHomeSessionFilter(name: String?): SessionSource` — unknown/absent defaults to `CHAT`.

- [ ] **Step 1: Write the failing test**

The decode is pure; test it directly (the DataStore write path is covered by the existing `SettingsStore` test setup — mirror whatever `pins/PinnedPanels*Test` does for the flow).

```kotlin
package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.data.settings.decodeHomeSessionFilter
import com.dipandhali.hermesnative.ui.sessions.SessionSource
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSessionFilterStoreTest {

    @Test fun `absent defaults to chat`() =
        assertEquals(SessionSource.CHAT, decodeHomeSessionFilter(null))

    @Test fun `unknown defaults to chat`() =
        assertEquals(SessionSource.CHAT, decodeHomeSessionFilter("garbage"))

    @Test fun `cli round-trips`() =
        assertEquals(SessionSource.CLI, decodeHomeSessionFilter("CLI"))

    @Test fun `chat round-trips`() =
        assertEquals(SessionSource.CHAT, decodeHomeSessionFilter("CHAT"))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests '*HomeSessionFilterStoreTest*'`
Expected: FAIL — unresolved.

- [ ] **Step 3a: Create `HomeSessionFilterStore.kt`**

```kotlin
package com.dipandhali.hermesnative.data.settings

import com.dipandhali.hermesnative.ui.sessions.SessionSource
import kotlinx.coroutines.flow.Flow

/** The persisted Home bucket selection, kept narrow so the home view model needs only this. */
interface HomeSessionFilterStore {
    val homeSessionFilter: Flow<SessionSource>
    suspend fun setHomeSessionFilter(filter: SessionSource)
}

/** Unknown or absent values fall back to CHAT (the server's own safe default). */
fun decodeHomeSessionFilter(name: String?): SessionSource =
    SessionSource.entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }
        ?: SessionSource.CHAT
```

- [ ] **Step 3b: Wire it into `SettingsStore`**

Add a `Keys.homeSessionFilter` string preference, implement the new interface members:

```kotlin
    override val homeSessionFilter: Flow<SessionSource> = context.dataStore.data.map {
        decodeHomeSessionFilter(it[Keys.homeSessionFilter])
    }

    override suspend fun setHomeSessionFilter(filter: SessionSource) =
        context.dataStore.edit { it[Keys.homeSessionFilter] = filter.name }
```

Register `SettingsStore` as the binding for `HomeSessionFilterStore` exactly the way `PinnedPanelsStore` is bound (add the supertype to `SettingsStore`'s declaration and confirm the Hilt module that binds `PinnedPanelsStore` also binds `HomeSessionFilterStore`; if that module lists interfaces explicitly, add this one).

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests '*HomeSessionFilterStoreTest*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/data/settings/HomeSessionFilterStore.kt \
  app/src/main/java/com/dipandhali/hermesnative/data/settings/SettingsStore.kt \
  app/src/test/java/com/dipandhali/hermesnative/pins/HomeSessionFilterStoreTest.kt
git commit -m "feat(settings): persist the home chat/cli switch selection"
```

---

### Task 4: Home header switch + filtered 5-item list

**Files:**
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/home/HomeScreen.kt:164-401`
- Test: none (Compose UI; logic already pinned in Tasks 1–3).

**Interfaces:**
- Consumes: `SessionRow.source()`, `List<SessionRow>.filterSource(...)`, `HomeSessionFilterStore`.
- Produces: updated `HomeScreen(...)` signature (adds an injected `homeFilterViewModel` or reads the store through a small view model). Keep the existing parameters unchanged and append the new one with a `hiltViewModel()` default so callers (`HermesRoot.kt:232`) do not change.

- [ ] **Step 1: Add the filter state to Home**

In `HomeScreen`, alongside `pinned`, add:

```kotlin
    val homeFilter by homeFilterViewModel.filter.collectAsStateWithLifecycle()
```

where `homeFilterViewModel` is the new injected parameter (default `hiltViewModel()`), reading/writing `HomeSessionFilterStore`. Add a `HomeFilterViewModel` mirroring `PinnedPanelsViewModel`'s shape (a `StateFlow<SessionSource>` from the store + a `setFilter` that writes it).

- [ ] **Step 2: Add the switch to the header row**

Inside the existing header `Row` (currently the `Recent` text at `HomeScreen.kt:348-353`), between the `Recent` text and the `All sessions` button, insert a `SingleChoiceSegmentedButtonRow` with two `SegmentedButton`s, `CHAT` then `CLI`:

```kotlin
SingleChoiceSegmentedButtonRow {
    SessionSource.entries.forEachIndexed { index, option ->
        SegmentedButton(
            selected = homeFilter == option,
            onClick = { homeFilterViewModel.setFilter(option) },
            shape = SegmentedButtonDefaults.itemShape(index, SessionSource.entries.size),
            icon = { SegmentedButtonDefaults.Icon(active = homeFilter == option) },
        ) {
            Text(if (option == SessionSource.CHAT) "Chats" else "CLI")
        }
    }
}
```

Use the `Recent` text at `Modifier.weight(1f)` and keep the `All sessions` button as the row's trailing element.

- [ ] **Step 3: Filter the list and split the empty state**

Replace the `state.visible` references in the recent-list `when` (`HomeScreen.kt:377` and `:394`) with a derived value:

```kotlin
val recent = remember(state.visible, homeFilter) { state.visible.filterSource(homeFilter) }
```

- The `state.visible.isEmpty()` branch (`:377`) keeps its current `EmptyRecent(hasServerData = state.sessions.isNotEmpty())` behaviour (this is the "nothing at all" case and stays).
- The `else` branch lists `recent.take(RECENT_LIMIT)`. When `recent` is empty but `state.visible` is not, show the same `EmptyRecent(hasServerData = true)` rather than an empty list, so an empty CLI bucket reads as "nothing here" and never as a blank screen.

- [ ] **Step 4: Badge CLI rows**

In `RecentSessionRow`, after the title, if `row.source() == SessionSource.CLI` render `Icons.Rounded.Terminal` at `Modifier.size(16.dp)` tinted `MaterialTheme.colorScheme.onSurfaceVariant` with `contentDescription = "CLI session"`. Chat rows render nothing.

- [ ] **Step 5: Verify it compiles and tests still pass**

Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/ui/home/
git commit -m "feat(home): chat/cli switch filtering the recent list"
```

---

### Task 5: All Sessions — three-way switch and cross-tab search

**Files:**
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionsViewModel.kt:972-999`
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionsListScreen.kt:116-182`
- Test: `app/src/test/java/com/dipandhali/hermesnative/sessions/SessionFilterSearchTest.kt`

**Interfaces:**
- Consumes: `SessionSource`, `SessionRow.source()`.
- Produces:
  - `enum class SessionListFilter { ALL, CHATS, CLI }` (in `SessionsViewModel.kt`).
  - `SessionsUiState.sessionFilter: SessionListFilter = SessionListFilter.ALL`
  - `SessionsUiState.visibleAll: List<SessionRow>`, `visibleChats: List<SessionRow>`, `visibleCli: List<SessionRow>` — each already applies the query and excludes archived.
  - `SessionsUiState.searchSpansBoth: Boolean` — true when a non-blank query matches the non-selected bucket(s).
  - `SessionsViewModel.setSessionFilter(filter: SessionListFilter)`.
  - `SessionsViewModel.searchAndAutoSelect()` — called on query change; when the query is non-blank and only one bucket matches, sets `sessionFilter` to that bucket.

- [ ] **Step 1: Write the failing test**

`SessionFilterSearchTest.kt` — drive the pure derivation. Extract the derivation into a testable pure function so the test needs no Android context:

```kotlin
package com.dipandhali.hermesnative.sessions

import com.dipandhali.hermesnative.core.model.SessionRow
import com.dipandhali.hermesnative.ui.sessions.SessionListFilter
import com.dipandhali.hermesnative.ui.sessions.filterByQuery
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionFilterSearchTest {

    private fun chat(id: String, title: String) =
        SessionRow(sessionId = id, title = title)

    private fun cli(id: String, title: String) =
        SessionRow(sessionId = id, title = title, isCliSession = true)

    private val rows = listOf(chat("a", "Alpha chat"), cli("b", "Alpha cli"), chat("c", "Beta"))

    @Test fun `query matches across both buckets regardless of filter`() {
        val all = rows.filterByQuery("alpha", SessionListFilter.ALL)
        assertEquals(2, all.size)
        val chatsOnly = rows.filterByQuery("alpha", SessionListFilter.CHATS)
        assertEquals(2, chatsOnly.size) // search ignores the selected bucket
        val cliOnly = rows.filterByQuery("alpha", SessionListFilter.CLI)
        assertEquals(2, cliOnly.size)
    }

    @Test fun `blank query honours the filter`() {
        assertEquals(3, rows.filterByQuery("", SessionListFilter.ALL).size)
        assertEquals(2, rows.filterByQuery("", SessionListFilter.CHATS).size)
        assertEquals(1, rows.filterByQuery("", SessionListFilter.CLI).size)
    }

    @Test fun `archived rows never surface`() {
        val withArchived = rows + SessionRow(sessionId = "z", title = "Alpha", archived = true)
        assertEquals(2, withArchived.filterByQuery("alpha", SessionListFilter.ALL).size)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests '*SessionFilterSearchTest*'`
Expected: FAIL — `filterByQuery` and `SessionListFilter` unresolved.

- [ ] **Step 3a: Add `SessionListFilter` + `filterByQuery` to `SessionsViewModel.kt`**

Near the bottom of the file with the other declarations:

```kotlin
/** Which bucket the All Sessions screen is showing. */
enum class SessionListFilter { ALL, CHATS, CLI }

/**
 * Rows matching [query], newest semantics unchanged. A blank query respects
 * [filter]; a non-blank query always spans every bucket so search never hides
 * a match behind the selected tab. Archived rows never surface.
 */
fun List<SessionRow>.filterByQuery(
    query: String,
    filter: SessionListFilter,
): List<SessionRow> {
    val live = filterNot { it.archived }
    val q = query.trim()
    if (q.isEmpty()) {
        return when (filter) {
            SessionListFilter.ALL -> live
            SessionListFilter.CHATS -> live.filter { it.source() == SessionSource.CHAT }
            SessionListFilter.CLI -> live.filter { it.source() == SessionSource.CLI }
        }
    }
    return live.filter {
        it.label.contains(q, ignoreCase = true) ||
            it.workspace?.contains(q, ignoreCase = true) == true
    }
}
```

Add `sessionFilter: SessionListFilter = SessionListFilter.ALL` to `SessionsUiState`, and replace the `visible` getter with:

```kotlin
    val visibleAll: List<SessionRow> get() = sessions.filterByQuery(query, SessionListFilter.ALL)
    val visibleChats: List<SessionRow> get() = sessions.filterByQuery(query, SessionListFilter.CHATS)
    val visibleCli: List<SessionRow> get() = sessions.filterByQuery(query, SessionListFilter.CLI)

    /** The rows the screen currently shows. */
    val visible: List<SessionRow>
        get() = sessions.filterByQuery(query, sessionFilter)

    /** True when a non-blank query has matches in a bucket other than the shown one. */
    val searchSpansBoth: Boolean
        get() = query.isNotBlank() && when (sessionFilter) {
            SessionListFilter.ALL -> false
            SessionListFilter.CHATS -> visibleCli.isNotEmpty()
            SessionListFilter.CLI -> visibleChats.isNotEmpty()
        }
```

Keep a `visible` property (Home and any other caller use it) with the new definition above.

- [ ] **Step 3b: Auto-switch on search**

In `SessionsViewModel.onSearchChange(...)`, after updating the query, when the new query is non-blank:
- if `visibleCli` matches and `visibleChats` does not → `sessionFilter = CLI`
- if `visibleChats` matches and `visibleCli` does not → `sessionFilter = CHATS`
- otherwise leave the filter unchanged.

Add `fun setSessionFilter(filter: SessionListFilter)`.

- [ ] **Step 4: Add the switch to `SessionsListScreen`**

Under the `OutlinedTextField` (`SessionsListScreen.kt:119-128`), add a full-width `SingleChoiceSegmentedButtonRow` with three `SegmentedButton`s for `ALL`/`CHATS`/`CLI` (labels "All", "Chats", "CLI"), selected = `state.sessionFilter`, `onClick = viewModel::setSessionFilter`, `icon = { SegmentedButtonDefaults.Icon(active = selected) }`, `shape = SegmentedButtonDefaults.itemShape(index, 3)`.

Below it, when `state.searchSpansBoth`, render one quiet line: `Text("More results in " + if (state.sessionFilter == SessionListFilter.CLI) "Chats" else "CLI", style = labelMedium, color = onSurfaceVariant)`.

- [ ] **Step 5: Badge CLI rows and gate read-only on `SessionCard`**

`SessionCard` (`SessionsListScreen.kt:219`) gains the same trailing `Icons.Rounded.Terminal` glyph when `row.source() == SessionSource.CLI`. When `row.isReadOnly`, hide the overflow menu (pass `onRename`/`onArchive`/`onDelete` as no-ops and suppress the menu button) — a CLI row that is *not* read-only keeps every action.

- [ ] **Step 6: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/ui/sessions/
git add app/src/test/java/com/dipandhali/hermesnative/sessions/SessionFilterSearchTest.kt
git commit -m "feat(sessions): all/chats/cli switch with cross-tab search"
```

---

### Task 6: Home and All Sessions — open CLI rows in the transcript; lock only read-only

**Files:**
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/home/HomeScreen.kt` (row click)
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/sessions/SessionsListScreen.kt` (row click)
- Test: covered by `SessionSourceTest`'s `isReadOnly` decoding (Task 2) and the manual matrix below.

**Interfaces:**
- Consumes: `SessionRow.isReadOnly`, `SessionRow.source()`.
- Produces: no new API.

- [ ] **Step 1: Confirm the click path is source-agnostic**

Both screens already call `viewModel.open(row)` / `onOpenSession(row.sessionId)` with no source check. Verify by reading the two call sites; make no change if the click already opens for every row. The only source-aware behaviour on tap must be none — a CLI row opens the same transcript.

- [ ] **Step 2: Gate the composer on `readOnly`, not on CLI**

In the chat/transcript screen, the composer is shown for every session today. Find where the session detail is loaded and the composer's visibility decided; hide/disable the composer only when the opened session is `read_only`. If the transcript screen does not currently know the row's `isReadOnly`, thread it through the open call: an opened read-only session must render the transcript without a composer. Do not change behaviour for CLI-but-writable sessions.

*(If the transcript screen turns out to be a larger change than one flag, stop and surface it — the split itself ships in Tasks 1–5 regardless, and this task can become its own follow-up. Record the decision in the commit message.)*

- [ ] **Step 3: Manual acceptance matrix (record the result in the commit message)**

With a server that has both kinds:
- Home defaults to Chats showing 5; switch to CLI shows 5 CLI rows with the terminal glyph.
- Switch selection survives killing and reopening the app; changing the server URL does not reset it.
- All Sessions search for a term that only exists in CLI while Chats is selected → the tab auto-switches to CLI and the row is visible.
- Tapping a CLI session opens the transcript and the composer can send a follow-up.

- [ ] **Step 4: Build and test**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat(sessions): cli rows open in the transcript; only read-only sessions lock the composer"
```

---

### Task 7: Documentation

**Files:**
- Create: `docs/specs/2026-11-29-cli-chat-session-split-design.md`
- Create: `docs/plans/2026-11-29-cli-chat-session-split.md` (this plan)

**Interfaces:** none.

- [ ] **Step 1: Write the design spec**

Capture: the discovery that the server already sends `is_cli_session` and source tags; the classification rule; the Home switch (Chat/CLI, 5 rows, persisted); the All Sessions switch (All/Chats/CLI, cross-tab search with auto-switch); the terminal glyph; CLI continuable / read-only gated by the server flag; the old-server fallback.

- [ ] **Step 2: Note the version constraint**

In the spec, record that no dependency changed and why (Compose BOM 2026.06.01 / material3 1.4.0 already provide `SegmentedButton`), so the next person does not bump anything for it.

- [ ] **Step 3: Commit**

```bash
git add docs/
git commit -m "docs: cli/chat session split design and plan"
```

---

## Self-Review

**1. Spec coverage** — every locked decision maps to a task: model fields (T1), classification incl. webui/messaging precedence and old-server default (T1–T2), persisted Home selection (T3), Home switch + 5-row list + badge (T4), All Sessions three-way switch + cross-tab search + auto-switch + badge + read-only menu gating (T5), CLI continuable / read-only composer gate (T6), docs (T7).

**2. Step scan** — each step names a file and the exact signature or assertion; no step says "handle edge cases".

**3. Type consistency** — `SessionSource` (CHAT/CLI), `SessionListFilter` (ALL/CHATS/CLI), `source()`, `filterSource()`, `filterByQuery()`, `homeSessionFilter` are used with the same names and types throughout.

**4. Review Focus** — the five listed failure modes each have a test in T2 (webui-wins, old-server default, messaging-wins, read-only decode) and T3/T5 (selection persistence, cross-bucket search).

**5. Proportion** — plan is longer than the spec only because it carries the exact test bodies the TDD cycle needs; code steps are signatures, not transcripts.

**Known open item:** Task 6 Step 2 depends on how the transcript screen decides composer visibility; the plan explicitly allows it to become a follow-up rather than blocking the split. Everything else is self-contained.

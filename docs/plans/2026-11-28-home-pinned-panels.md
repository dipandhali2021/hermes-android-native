# Home pinned panels — implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a horizontal row of up to four pinned panel shortcuts above the home composer, fed by the FAB menu and persisted locally.

**Architecture:** Pure pin-list logic plus a DataStore-backed `PinnedPanelsViewModel`; a new `HomeFabMenu` overlay renders the icon-only chips and the existing vertical `FabMenu`; `FabMenu` gains a pinned state, a pin glyph, and a header.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Hilt, DataStore Preferences, JUnit4, kotlinx-coroutines-test, Robolectric.

**Spec:** `docs/specs/2026-11-28-home-pinned-panels-design.md`

## Global Constraints

- Home screen only; the chat composer is untouched.
- Max 4 pins; icon-only 48dp chips; no scroll/overflow; no composer-tool pins.
- Pins persist in the `hermes_settings` DataStore under `pinned_panels`; cleared on sign-out; never synced.
- No server or WebUI changes.
- No new dependencies; no Kotlin/Compose/AGP/compileSdk/build-tools/Gradle bumps.
- Colours from `MaterialTheme.colorScheme`; motion from `ui/theme/Motion.kt` (`HermesMotion`). No raw `Color(0x...)` or `tween(...)` in components.
- Unit tests: `./gradlew :app:testDebugUnitTest`. CI (`.github/workflows/android.yml`) runs unit tests and `assembleDebug`; local builds need JDK 17 + Android SDK 36, and CI is the source of truth.
- Branch: `feat/home-pinned-panels` from the current `dc350de`. Do not touch `feat/kanban` or the WebUI worktrees.

## Review Focus

1. **Fast repeated toggles** — two pin/unpin actions landing before DataStore emits must not lose a pin. The VM serializes read-modify-write under a `Mutex`; `PinnedPanelsViewModelTest` covers back-to-back toggles.
2. **Persisted names from another app version** — unknown/duplicate/blank names must be dropped without crashing or losing known pins. `PinnedPanelsCodecTest` and `PinnedPanelsTest.decode kinds...` cover it.
3. **The fifth pin** — must be refused, not silently evict the oldest. `PinnedPanelsTest.a fifth pin is refused` and the VM limit test cover it.
4. **Undo after the slot is refilled** — Undo must not create a fifth pin; it shows the limit snackbar. The VM test covers it.
5. **Narrow screen / large display** — four 48dp chips + 8dp gaps must fit beside the FAB at 320dp; 200% font must not clip (icon-only). Manual acceptance in Task 8; the design's math is in §3 of the spec.

---

### Task 1: Extract `PanelKind`

**Files:**
- Create: `app/src/main/java/com/dipandhali/hermesnative/ui/panels/PanelKind.kt`
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/panels/PanelsViewModel.kt` (remove the enum at the top)

**Interfaces:**
- Produces: `enum class PanelKind(val title: String)` in `com.dipandhali.hermesnative.ui.panels`, with the same nine entries and titles: `SKILLS("Skills")`, `TASKS("Tasks")`, `KANBAN("Kanban")`, `MEMORY("Memory")`, `SPACES("Spaces")`, `PROFILES("Agent profiles")`, `TODOS("Current task list")`, `INSIGHTS("Insights")`, `LOGS("Logs")`.

- [ ] **Step 1: Move the enum**

Create `PanelKind.kt` with the enum and its existing KDoc ("Which panel is being shown. Drives both the loader and the screen's title."). Delete the enum from `PanelsViewModel.kt`; the file is in the same package, so no import changes are needed there.

- [ ] **Step 2: Verify**

Run: `./gradlew :app:compileDebugKotlin` (or `:app:testDebugUnitTest` if the SDK is available).
Expected: BUILD SUCCESSFUL; no unresolved `PanelKind` references.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/ui/panels/PanelKind.kt \
        app/src/main/java/com/dipandhali/hermesnative/ui/panels/PanelsViewModel.kt
git commit -m "refactor(panels): extract PanelKind"
```

---

### Task 2: Pin-list logic and codec (TDD)

**Files:**
- Create: `app/src/main/java/com/dipandhali/hermesnative/data/settings/PinnedPanelsCodec.kt`
- Create: `app/src/main/java/com/dipandhali/hermesnative/ui/home/PinnedPanels.kt`
- Test: `app/src/test/java/com/dipandhali/hermesnative/pins/PinnedPanelsCodecTest.kt`
- Test: `app/src/test/java/com/dipandhali/hermesnative/pins/PinnedPanelsTest.kt`

**Interfaces:**
- `object PinnedPanelsCodec { fun decode(raw: String?): List<String>; fun encode(names: List<String>): String }`
- `const val MAX_PINNED_PANELS = 4`
- `sealed interface PinChange { data class Pinned(val panels: List<PanelKind>) : PinChange; data class Unpinned(val panels: List<PanelKind>, val index: Int) : PinChange; data object LimitReached : PinChange }`
- `fun togglePinned(current: List<PanelKind>, kind: PanelKind): PinChange`
- `fun restorePinned(current: List<PanelKind>, kind: PanelKind, index: Int): PinChange`
- `fun decodePinnedKinds(names: List<String>): List<PanelKind>`
- `fun encodePinnedKinds(kinds: List<PanelKind>): List<String>`
- Logic package: `com.dipandhali.hermesnative.ui.home`; tests: `com.dipandhali.hermesnative.pins`.

- [ ] **Step 1: Write the failing codec tests**

```kotlin
package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.data.settings.PinnedPanelsCodec
import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedPanelsCodecTest {

    @Test
    fun `decode trims drops blanks and dedupes preserving order`() {
        assertEquals(
            listOf("LOGS", "KANBAN", "TASKS"),
            PinnedPanelsCodec.decode(" LOGS, ,KANBAN,LOGS,TASKS "),
        )
    }

    @Test
    fun `decode null and blank are empty`() {
        assertEquals(emptyList<String>(), PinnedPanelsCodec.decode(null))
        assertEquals(emptyList<String>(), PinnedPanelsCodec.decode("  ,  "))
    }

    @Test
    fun `encode round trips order and drops blanks`() {
        assertEquals("LOGS,KANBAN", PinnedPanelsCodec.encode(listOf(" LOGS ", "", "KANBAN", "LOGS")))
        assertEquals("", PinnedPanelsCodec.encode(emptyList()))
    }
}
```

- [ ] **Step 2: Run the codec tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests 'com.dipandhali.hermesnative.pins.PinnedPanelsCodecTest'`
Expected: FAIL — `PinnedPanelsCodec` is unresolved.

- [ ] **Step 3: Implement `PinnedPanelsCodec`**

```kotlin
object PinnedPanelsCodec {
    fun decode(raw: String?): List<String> =
        raw.orEmpty()
            .split(',')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()

    fun encode(names: List<String>): String =
        names.map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()
            .joinToString(",")
}
```

- [ ] **Step 4: Write the failing pin-logic tests**

```kotlin
package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.ui.home.MAX_PINNED_PANELS
import com.dipandhali.hermesnative.ui.home.PinChange
import com.dipandhali.hermesnative.ui.home.decodePinnedKinds
import com.dipandhali.hermesnative.ui.home.restorePinned
import com.dipandhali.hermesnative.ui.home.togglePinned
import com.dipandhali.hermesnative.ui.panels.PanelKind
import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedPanelsTest {
    private val kanban = PanelKind.KANBAN
    private val logs = PanelKind.LOGS
    private val tasks = PanelKind.TASKS
    private val insights = PanelKind.INSIGHTS
    private val skills = PanelKind.SKILLS

    @Test
    fun `toggle appends to the end`() {
        assertEquals(PinChange.Pinned(listOf(kanban, logs)), togglePinned(listOf(kanban), logs))
    }

    @Test
    fun `toggle a pinned kind removes it and returns its index`() {
        assertEquals(
            PinChange.Unpinned(listOf(kanban), 1),
            togglePinned(listOf(kanban, logs), logs),
        )
    }

    @Test
    fun `a fifth pin is refused`() {
        val four = listOf(kanban, logs, tasks, insights)
        assertEquals(PinChange.LimitReached, togglePinned(four, skills))
        assertEquals(MAX_PINNED_PANELS, four.size)
    }

    @Test
    fun `restore inserts at the original index`() {
        assertEquals(
            PinChange.Pinned(listOf(kanban, logs, tasks)),
            restorePinned(listOf(kanban, tasks), logs, 1),
        )
    }

    @Test
    fun `restore clamps an out of range index`() {
        assertEquals(
            PinChange.Pinned(listOf(kanban, logs)),
            restorePinned(listOf(kanban), logs, 99),
        )
    }

    @Test
    fun `restore is refused when the list is full`() {
        val four = listOf(kanban, logs, tasks, insights)
        assertEquals(PinChange.LimitReached, restorePinned(four, skills, 0))
    }

    @Test
    fun `restore is a no-op when the kind is already present`() {
        assertEquals(
            PinChange.Pinned(listOf(kanban, logs)),
            restorePinned(listOf(kanban, logs), logs, 0),
        )
    }

    @Test
    fun `decode kinds drops unknown names and caps at four`() {
        assertEquals(
            listOf(kanban, logs, tasks, insights),
            decodePinnedKinds(listOf("KANBAN", "NOPE", "LOGS", "TASKS", "INSIGHTS", "SKILLS")),
        )
    }
}
```

- [ ] **Step 5: Run the pin-logic tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests 'com.dipandhali.hermesnative.pins.PinnedPanelsTest'`
Expected: FAIL — unresolved `PinChange` / functions.

- [ ] **Step 6: Implement `PinnedPanels.kt`**

```kotlin
const val MAX_PINNED_PANELS = 4

sealed interface PinChange {
    data class Pinned(val panels: List<PanelKind>) : PinChange
    data class Unpinned(val panels: List<PanelKind>, val index: Int) : PinChange
    data object LimitReached : PinChange
}

fun togglePinned(current: List<PanelKind>, kind: PanelKind): PinChange {
    val index = current.indexOf(kind)
    if (index >= 0) return PinChange.Unpinned(current - kind, index)
    if (current.size >= MAX_PINNED_PANELS) return PinChange.LimitReached
    return PinChange.Pinned(current + kind)
}

fun restorePinned(current: List<PanelKind>, kind: PanelKind, index: Int): PinChange {
    if (kind in current) return PinChange.Pinned(current)
    if (current.size >= MAX_PINNED_PANELS) return PinChange.LimitReached
    val panels = current.toMutableList().apply { add(index.coerceIn(0, size), kind) }
    return PinChange.Pinned(panels)
}

fun decodePinnedKinds(names: List<String>): List<PanelKind> =
    names.mapNotNull { name -> PanelKind.entries.firstOrNull { it.name == name } }
        .distinct()
        .take(MAX_PINNED_PANELS)

fun encodePinnedKinds(kinds: List<PanelKind>): List<String> = kinds.map { it.name }
```

- [ ] **Step 7: Run both test classes to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests 'com.dipandhali.hermesnative.pins.*'`
Expected: PASS (11 tests).

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/data/settings/PinnedPanelsCodec.kt \
        app/src/main/java/com/dipandhali/hermesnative/ui/home/PinnedPanels.kt \
        app/src/test/java/com/dipandhali/hermesnative/pins/PinnedPanelsCodecTest.kt \
        app/src/test/java/com/dipandhali/hermesnative/pins/PinnedPanelsTest.kt
git commit -m "feat(pins): add pin-list logic and codec"
```

---

### Task 3: DataStore persistence + sign-out clear (TDD)

**Files:**
- Create: `app/src/main/java/com/dipandhali/hermesnative/data/settings/PinnedPanelsStore.kt`
- Modify: `app/src/main/java/com/dipandhali/hermesnative/data/settings/SettingsStore.kt`
- Modify: `app/src/main/java/com/dipandhali/hermesnative/di/AppModule.kt`
- Modify: `app/src/main/java/com/dipandhali/hermesnative/data/auth/AuthRepository.kt` (the `signOut` block)
- Test: `app/src/test/java/com/dipandhali/hermesnative/pins/SettingsStorePinnedPanelsTest.kt`

**Interfaces:**
- `interface PinnedPanelsStore { val pinnedPanels: Flow<List<String>>; suspend fun setPinnedPanels(names: List<String>) }`
- `SettingsStore : PinnedPanelsStore` with `override val pinnedPanels`, `override suspend fun setPinnedPanels`, plus `suspend fun clearPinnedPanels()` (block body, returns `Unit`).
- `AppModule` gains `@Provides @Singleton fun providePinnedPanelsStore(settings: SettingsStore): PinnedPanelsStore = settings`.
- `AuthRepository.signOut()` calls `settings.clearPinnedPanels()` after `settings.clearCookies()`.

- [ ] **Step 1: Write the failing Robolectric store test**

```kotlin
package com.dipandhali.hermesnative.pins

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.dipandhali.hermesnative.data.settings.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsStorePinnedPanelsTest {
    private val context: Context = ApplicationProvider.getApplicationContext<Context>()
    private val settings = SettingsStore(context)

    @Before
    fun clearPins() {
        runBlocking { settings.clearPinnedPanels() }
    }

    @Test
    fun `pins round trip in order`() = runBlocking {
        settings.setPinnedPanels(listOf("KANBAN", "LOGS"))
        assertEquals(listOf("KANBAN", "LOGS"), settings.pinnedPanels.first())
    }

    @Test
    fun `empty write removes the pins`() = runBlocking {
        settings.setPinnedPanels(listOf("KANBAN"))
        settings.setPinnedPanels(emptyList())
        assertEquals(emptyList<String>(), settings.pinnedPanels.first())
    }

    @Test
    fun `clear removes the pins`() = runBlocking {
        settings.setPinnedPanels(listOf("KANBAN"))
        settings.clearPinnedPanels()
        assertEquals(emptyList<String>(), settings.pinnedPanels.first())
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests 'com.dipandhali.hermesnative.pins.SettingsStorePinnedPanelsTest'`
Expected: FAIL — `pinnedPanels` / `setPinnedPanels` / `clearPinnedPanels` unresolved.

- [ ] **Step 3: Implement the store**

Add `PinnedPanelsStore.kt` with the interface. In `SettingsStore`:
- add `val pinnedPanels = stringPreferencesKey("pinned_panels")` to `Keys`;
- add `override val pinnedPanels: Flow<List<String>> = context.dataStore.data.map { PinnedPanelsCodec.decode(it[Keys.pinnedPanels]) }`;
- add `override suspend fun setPinnedPanels(names: List<String>)` with a block body that encodes and removes the key when the encoded string is empty;
- add `suspend fun clearPinnedPanels() { context.dataStore.edit { it.remove(Keys.pinnedPanels) } }`;
- make the class `: PinnedPanelsStore`.

- [ ] **Step 4: Wire Hilt and sign-out**

Add the `@Provides` to `AppModule`. In `AuthRepository.signOut()`, add `settings.clearPinnedPanels()` next to `settings.clearCookies()`.

- [ ] **Step 5: Run the store test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests 'com.dipandhali.hermesnative.pins.SettingsStorePinnedPanelsTest'`
Expected: PASS (3 tests).

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/data/settings/PinnedPanelsStore.kt \
        app/src/main/java/com/dipandhali/hermesnative/data/settings/SettingsStore.kt \
        app/src/main/java/com/dipandhali/hermesnative/di/AppModule.kt \
        app/src/main/java/com/dipandhali/hermesnative/data/auth/AuthRepository.kt \
        app/src/test/java/com/dipandhali/hermesnative/pins/SettingsStorePinnedPanelsTest.kt
git commit -m "feat(pins): persist pins in DataStore and clear on sign-out"
```

---

### Task 4: `FabMenu` pinned state and header

**Files:**
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/components/FabMenu.kt`

**Interfaces:**
- `data class FabMenuAction(val label: String, val icon: ImageVector, val onClick: () -> Unit, val pinned: Boolean = false)` — rename the unused `selected` to `pinned`.
- `fun FabMenu(actions: List<FabMenuAction>, expanded: Boolean, onExpandedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, header: String? = null)`.
- Pinned pill: `primary` / `onPrimary` plus a 16dp `Icons.Rounded.PushPin` after the label.
- Pill `clickable` label: `if (action.pinned) "Unpin ${action.label}" else "Pin ${action.label}"`.
- Collapsed FAB custom actions: the same Pin/Unpin label, calling `action.onClick()`.

- [ ] **Step 1: Rename `selected` to `pinned`**

In `FabMenuAction`, rename the property. In `FabMenuItem`, replace `action.selected` with `action.pinned`. No caller sets it today.

- [ ] **Step 2: Add the pin glyph and click label**

In the pill's content `Row`, after the `Text`, add:

```kotlin
if (action.pinned) {
    Icon(
        imageVector = Icons.Rounded.PushPin,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
    )
}
```

Give the `Text` `Modifier.weight(1f, fill = false)` so the pin glyph keeps its space when the label is long. Add `onClickLabel` to the `clickable` modifier.

- [ ] **Step 3: Add the header**

Add `header: String? = null` to `FabMenu`. At the top of the outer `Column`, before the scrollable stack:

```kotlin
if (header != null) {
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Text(
            text = header,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp, bottom = 2.dp),
        )
    }
}
```

The outer `Column` already has `horizontalAlignment = Alignment.End`.

- [ ] **Step 4: Update the collapsed FAB custom actions**

Replace the custom action label `action.label` with the Pin/Unpin label above. Keep the `onClick` behavior.

- [ ] **Step 5: Verify**

Run: `./gradlew :app:compileDebugKotlin` (or `:app:testDebugUnitTest`).
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/ui/components/FabMenu.kt
git commit -m "feat(fab): add pinned state and menu header"
```

---

### Task 5: `PinnedPanelsViewModel` (TDD)

**Files:**
- Create: `app/src/main/java/com/dipandhali/hermesnative/ui/home/PinnedPanelsViewModel.kt`
- Test: `app/src/test/java/com/dipandhali/hermesnative/pins/PinnedPanelsViewModelTest.kt`

**Interfaces:**
- `sealed interface PinnedPanelsEffect { data object LimitReached : PinnedPanelsEffect; data class Unpinned(val kind: PanelKind) : PinnedPanelsEffect }`
- `@HiltViewModel class PinnedPanelsViewModel @Inject constructor(private val store: PinnedPanelsStore) : ViewModel()`
  - `val pinned: StateFlow<List<PanelKind>>`
  - `val effects: Flow<PinnedPanelsEffect>`
  - `fun toggle(kind: PanelKind)`
  - `fun undoUnpin()`

- [ ] **Step 1: Write the failing VM tests**

```kotlin
package com.dipandhali.hermesnative.pins

import com.dipandhali.hermesnative.data.settings.PinnedPanelsStore
import com.dipandhali.hermesnative.ui.home.PinnedPanelsEffect
import com.dipandhali.hermesnative.ui.home.PinnedPanelsViewModel
import com.dipandhali.hermesnative.ui.panels.PanelKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PinnedPanelsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeStore(initial: List<String> = emptyList()) : PinnedPanelsStore {
        val state = MutableStateFlow(initial)
        override val pinnedPanels: Flow<List<String>> = state
        override suspend fun setPinnedPanels(names: List<String>) {
            state.value = names
        }
    }

    @Test
    fun `initial names decode to known kinds in order`() = runTest(dispatcher) {
        val vm = PinnedPanelsViewModel(FakeStore(listOf("KANBAN", "NOPE", "LOGS")))
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN, PanelKind.LOGS), vm.pinned.value)
    }

    @Test
    fun `toggle appends and persists`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN, PanelKind.LOGS), vm.pinned.value)
        assertEquals(listOf("KANBAN", "LOGS"), store.state.value)
    }

    @Test
    fun `toggling a pinned kind unpins and emits Undo`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN), vm.pinned.value)
        assertEquals(PinnedPanelsEffect.Unpinned(PanelKind.LOGS), vm.effects.first())
    }

    @Test
    fun `a fifth pin is refused and persists nothing`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS", "TASKS", "INSIGHTS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.SKILLS)
        advanceUntilIdle()
        assertEquals(PinnedPanelsEffect.LimitReached, vm.effects.first())
        assertEquals(listOf("KANBAN", "LOGS", "TASKS", "INSIGHTS"), store.state.value)
    }

    @Test
    fun `undo restores the unpinned kind at its old index`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS", "TASKS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS)
        advanceUntilIdle()
        vm.undoUnpin()
        advanceUntilIdle()
        assertEquals(listOf(PanelKind.KANBAN, PanelKind.LOGS, PanelKind.TASKS), vm.pinned.value)
    }

    @Test
    fun `undo is refused when another pin refilled the slot`() = runTest(dispatcher) {
        val store = FakeStore(listOf("KANBAN", "LOGS", "TASKS"))
        val vm = PinnedPanelsViewModel(store)
        advanceUntilIdle()
        vm.toggle(PanelKind.LOGS) // unpin; lastUnpinned = LOGS
        advanceUntilIdle()
        assertEquals(PinnedPanelsEffect.Unpinned(PanelKind.LOGS), vm.effects.first())
        vm.toggle(PanelKind.INSIGHTS)
        vm.toggle(PanelKind.SKILLS) // 4 pins
        advanceUntilIdle()
        vm.undoUnpin()
        advanceUntilIdle()
        assertEquals(PinnedPanelsEffect.LimitReached, vm.effects.first())
        assertEquals(
            listOf(PanelKind.KANBAN, PanelKind.TASKS, PanelKind.INSIGHTS, PanelKind.SKILLS),
            vm.pinned.value,
        )
    }
}
```

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests 'com.dipandhali.hermesnative.pins.PinnedPanelsViewModelTest'`
Expected: FAIL — VM/effect unresolved.

- [ ] **Step 3: Implement the VM**

```kotlin
@HiltViewModel
class PinnedPanelsViewModel @Inject constructor(
    private val store: PinnedPanelsStore,
) : ViewModel() {

    val pinned: StateFlow<List<PanelKind>> = store.pinnedPanels
        .map(::decodePinnedKinds)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _effects = Channel<PinnedPanelsEffect>(Channel.BUFFERED)
    val effects: Flow<PinnedPanelsEffect> = _effects.receiveAsFlow()

    private val mutex = Mutex()
    private var lastUnpinned: Pair<PanelKind, Int>? = null

    fun toggle(kind: PanelKind) {
        viewModelScope.launch {
            mutex.withLock {
                val current = decodePinnedKinds(store.pinnedPanels.first())
                when (val change = togglePinned(current, kind)) {
                    is PinChange.Pinned ->
                        store.setPinnedPanels(encodePinnedKinds(change.panels))
                    is PinChange.Unpinned -> {
                        lastUnpinned = kind to change.index
                        store.setPinnedPanels(encodePinnedKinds(change.panels))
                        _effects.send(PinnedPanelsEffect.Unpinned(kind))
                    }
                    PinChange.LimitReached ->
                        _effects.send(PinnedPanelsEffect.LimitReached)
                }
            }
        }
    }

    fun undoUnpin() {
        viewModelScope.launch {
            mutex.withLock {
                val (kind, index) = lastUnpinned ?: return@withLock
                lastUnpinned = null
                val current = decodePinnedKinds(store.pinnedPanels.first())
                when (val change = restorePinned(current, kind, index)) {
                    is PinChange.Pinned ->
                        store.setPinnedPanels(encodePinnedKinds(change.panels))
                    is PinChange.Unpinned -> Unit
                    PinChange.LimitReached ->
                        _effects.send(PinnedPanelsEffect.LimitReached)
                }
            }
        }
    }
}

sealed interface PinnedPanelsEffect {
    data object LimitReached : PinnedPanelsEffect
    data class Unpinned(val kind: PanelKind) : PinnedPanelsEffect
}
```

- [ ] **Step 4: Run to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests 'com.dipandhali.hermesnative.pins.PinnedPanelsViewModelTest'`
Expected: PASS (6 tests).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/ui/home/PinnedPanelsViewModel.kt \
        app/src/test/java/com/dipandhali/hermesnative/pins/PinnedPanelsViewModelTest.kt
git commit -m "feat(pins): add pinned panels view model"
```

---

### Task 6: `HomeFabMenu` component

**Files:**
- Create: `app/src/main/java/com/dipandhali/hermesnative/ui/home/HomeFabMenu.kt`

**Interfaces:**
- `@Composable fun HomeFabMenu(pinned: List<PanelKind>, expanded: Boolean, onExpandedChange: (Boolean) -> Unit, onTogglePin: (PanelKind) -> Unit, onOpenPanel: (PanelKind) -> Unit, modifier: Modifier = Modifier)`
- It composes a full-size `Box` with:
  - `PinnedPanelRow` aligned `BottomEnd`, `padding(end = 80.dp, bottom = 8.dp)`, height 56dp, 8dp chip gaps. The row is right-anchored and grows leftward; `pinned` order is left-to-right, so the newest pin is nearest the FAB.
  - `FabMenu` aligned `BottomEnd`, `padding(end = 16.dp, bottom = 8.dp)`, `header = "Pin a destination"`.
- Panel order/icons are the list currently in `HermesRoot.panelActions`: Tasks/CalendarMonth, Kanban/ViewKanban, Skills/Psychology, Memory/Dashboard, Spaces/Folder, Profiles/Person, Todos/Checklist, Insights/Insights, Logs/Terminal.

- [ ] **Step 1: Create the component**

Use these constants and structure:

```kotlin
private val FAB_SIZE = 56.dp
private val FAB_END_PADDING = 16.dp
private val CHIP_GAP = 8.dp
private val CHIP_SIZE = 48.dp
private val ROW_HEIGHT = 56.dp

private val PANEL_MENU_ORDER = listOf(
    PanelKind.TASKS to Icons.Rounded.CalendarMonth,
    PanelKind.KANBAN to Icons.Rounded.ViewKanban,
    PanelKind.SKILLS to Icons.Rounded.Psychology,
    PanelKind.MEMORY to Icons.Rounded.Dashboard,
    PanelKind.SPACES to Icons.Rounded.Folder,
    PanelKind.PROFILES to Icons.Rounded.Person,
    PanelKind.TODOS to Icons.Rounded.Checklist,
    PanelKind.INSIGHTS to Icons.Rounded.Insights,
    PanelKind.LOGS to Icons.Rounded.Terminal,
)

@Composable
fun HomeFabMenu(
    pinned: List<PanelKind>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onTogglePin: (PanelKind) -> Unit,
    onOpenPanel: (PanelKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        PinnedPanelRow(
            pinned = pinned,
            onOpen = onOpenPanel,
            onUnpin = onTogglePin,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = FAB_END_PADDING + FAB_SIZE + CHIP_GAP, bottom = 8.dp)
                .height(ROW_HEIGHT),
        )
        FabMenu(
            actions = PANEL_MENU_ORDER.map { (kind, icon) ->
                FabMenuAction(
                    label = kind.title,
                    icon = icon,
                    pinned = kind in pinned,
                    onClick = { onTogglePin(kind) },
                )
            },
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            header = "Pin a destination",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = FAB_END_PADDING, bottom = 8.dp),
        )
    }
}
```

`PinnedPanelRow` returns nothing when `pinned` is empty. Otherwise it is a `Row` with `verticalAlignment = CenterVertically`, `horizontalArrangement = Arrangement.spacedBy(CHIP_GAP)`, and each chip wrapped in `key(kind)`.

`PinnedPanelChip` is a 48dp circular `Box`:

```kotlin
var menuOpen by remember { mutableStateOf(false) }
var shown by remember { mutableStateOf(false) }
LaunchedEffect(Unit) { shown = true }

AnimatedVisibility(
    visible = shown,
    enter = scaleIn(
        animationSpec = HermesMotion.spatialFast(),
        transformOrigin = TransformOrigin(1f, 1f),
    ) + fadeIn(),
) {
    Box {
        Box(
            modifier = Modifier
                .size(CHIP_SIZE)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = MaterialTheme.colorScheme.onSecondaryContainer),
                    role = Role.Button,
                    onClickLabel = "Open ${kind.title}",
                    onLongClickLabel = "Unpin ${kind.title}",
                    onClick = onOpen,
                    onLongClick = { menuOpen = true },
                )
                .semantics {
                    contentDescription = kind.title
                    customActions = listOf(
                        CustomAccessibilityAction("Unpin ${kind.title}") {
                            onUnpin()
                            true
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = panelIcon(kind),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Unpin") },
                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onUnpin()
                },
            )
        }
    }
}
```

`panelIcon(kind)` is an exhaustive `when` returning the same icons as `PANEL_MENU_ORDER`.

- [ ] **Step 2: Verify**

Run: `./gradlew :app:compileDebugKotlin`.
Expected: BUILD SUCCESSFUL (the component is not wired yet).

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/ui/home/HomeFabMenu.kt
git commit -m "feat(home): add pinned panel row component"
```

---

### Task 7: Wire `HomeScreen` and `HermesRoot`

**Files:**
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/dipandhali/hermesnative/ui/nav/HermesRoot.kt`

**Interfaces:**
- `HomeScreen(..., onOpenPanel: (PanelKind) -> Unit, viewModel: SessionsViewModel = hiltViewModel(), pinnedViewModel: PinnedPanelsViewModel = hiltViewModel())` — remove `fabActions`.
- `HermesRoot` passes `onOpenPanel = { kind -> navController.navigate(Routes.panel(kind)) }`.
- Snackbar copy: `"Pin limit reached — unpin one first."`; `"${kind.title} unpinned"` with `actionLabel = "Undo"`, `duration = SnackbarDuration.Short`; `SnackbarResult.ActionPerformed` → `undoUnpin()`.

- [ ] **Step 1: Update `HomeScreen`**

- Replace the `fabActions` parameter with `onOpenPanel`.
- Add `pinnedViewModel: PinnedPanelsViewModel = hiltViewModel()`.
- Collect `pinned` with `collectAsStateWithLifecycle()`.
- Add a `LaunchedEffect(Unit)` collecting `pinnedViewModel.effects`:

```kotlin
LaunchedEffect(Unit) {
    pinnedViewModel.effects.collect { effect ->
        when (effect) {
            PinnedPanelsEffect.LimitReached ->
                snackbar.showSnackbar("Pin limit reached — unpin one first.")
            is PinnedPanelsEffect.Unpinned -> {
                val result = snackbar.showSnackbar(
                    message = "${effect.kind.title} unpinned",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    pinnedViewModel.undoUnpin()
                }
            }
        }
    }
}
```

- Replace the `FabMenu(...)` call with:

```kotlin
HomeFabMenu(
    pinned = pinned,
    expanded = menuOpen,
    onExpandedChange = { menuOpen = it },
    onTogglePin = { kind ->
        menuOpen = false
        pinnedViewModel.toggle(kind)
    },
    onOpenPanel = onOpenPanel,
    modifier = Modifier.fillMaxSize(),
)
```

- Remove the `FabMenu`/`FabMenuAction` imports; add `PanelKind`, `SnackbarDuration`, and `SnackbarResult` as needed.

- [ ] **Step 2: Update `HermesRoot`**

- Remove the `fabActions` argument and the `panelActions` helper.
- Add `onOpenPanel = { kind -> navController.navigate(Routes.panel(kind)) }`.
- Remove the panel icon imports, `FabMenuAction`, and `Icons` if they become unused. Keep `remember` (used by the attachment route decode at line 238) and `PanelKind` (used by `Routes.panel` and the route argument).

- [ ] **Step 3: Run the full unit suite**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS; the prior 434 tests plus the 20 new pin tests.

- [ ] **Step 4: Compile the app**

Run: `./gradlew :app:assembleDebug` if the local SDK is available; otherwise push and let CI run it.
Expected: BUILD SUCCESSFUL / CI green.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dipandhali/hermesnative/ui/home/HomeScreen.kt \
        app/src/main/java/com/dipandhali/hermesnative/ui/nav/HermesRoot.kt
git commit -m "feat(home): wire pinned panel shortcuts"
```

---

### Task 8: Acceptance, docs, CI

**Files:**
- Modify: `docs/specs/2026-11-28-home-pinned-panels-design.md` only if the status or an acceptance note needs a final touch.

- [ ] **Step 1: Run the acceptance checklist**

On a device/emulator (or the user's install):

1. Fresh install → no row, no reserved space.
2. Open **+**, tap Logs → stay on Home, menu closes, Logs chip appears beside the FAB. Tap the chip → Logs; back → the chip is still there.
3. Pin four → row reads left-to-right in pin order, newest nearest the FAB; a fifth is refused with the limit snackbar.
4. Long-press a chip → Unpin → snackbar Undo → chip returns to its original position.
5. Tap a pinned menu item → it unpins with the same Undo snackbar.
6. Kill and relaunch → pins persist in order.
7. Sign out → pins are empty on the next sign-in.
8. TalkBack: chip labels, Open label, Unpin custom action, and Pin/Unpin FAB actions all work.
9. 200% font, 320dp width, light/dark/dynamic colour: no clipping, theme colours only.
10. `:app:testDebugUnitTest` green; CI `assembleDebug` green and the APK artifact uploaded.

- [ ] **Step 2: Push and watch CI**

```bash
git push -u origin feat/home-pinned-panels
```

Watch the `Android build` workflow; confirm unit tests, `assembleDebug`, and the APK artifact.

- [ ] **Step 3: Commit any final doc/status touch**

If Step 1 produced a doc change, commit it; otherwise skip this step.

```bash
git add docs/specs/2026-11-28-home-pinned-panels-design.md
git commit -m "docs(pins): finalize pinned panels design"
```

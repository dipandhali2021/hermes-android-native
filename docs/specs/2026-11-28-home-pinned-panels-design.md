# Home pinned panels — design

Status: **approved** — the user's 10-question interview answers are binding; the
builder check ran clean on 2026-11-28; implementation follows `docs/plans/`.

## 1. Intent

The home FAB menu is currently the only route to the nine panels, and it costs a
tap every time. The destinations a user returns to — Logs, Kanban, Tasks — should
be one tap from the composer. This adds a horizontal row of pinned panel
shortcuts above the home composer, beside the FAB.

The interaction is **pin-only** (the user's choice B):

1. Tap **+**; the vertical menu opens with a **Pin a destination** header.
2. Tap a destination. The app **stays on Home**, the menu closes, and the
   destination appears as an icon-only chip on the FAB's baseline, to its left.
3. Tap a pinned chip to **navigate** to that panel. The pin is still there when
   the user comes back.
4. Long-press a pinned chip → **Unpin** menu → chip disappears and a snackbar
   offers **Undo**.
5. Tapping a destination that is already pinned **unpins** it (toggle); the menu
   pill shows a pin glyph and the primary container while pinned.

The menu therefore becomes a pin picker, not a launcher. A panel that is not
pinned is reached by pinning it, then tapping its chip. The header exists to make
that change legible; without it, a tap that stays on Home reads as a bug.

## 2. Binding decisions (the interview)

| # | Decision |
|---|----------|
| 1 | Tapping a menu item pins and stays on Home; it does not navigate. |
| 2 | The menu closes after each pin; reopen it to pin another. |
| 3 | Tapping a pinned chip navigates; the pin survives the round trip. |
| 4 | The row sits on the FAB's baseline above the composer. The composer does not shrink; the row floats. |
| 5 | Chips are icon-only. |
| 6 | Hard cap: **4 pins**. No horizontal scroll, no overflow chip. |
| 7 | Pins persist in local DataStore across restarts; never synced; cleared on sign-out. |
| 8 | Home only. The chat screen's composer does not get the row. |
| 9 | Pins read left-to-right by pin time, ending at the FAB. |
| 10 | Long-press a chip opens a tiny **Unpin** menu; unpin shows an Undo snackbar. |
| 11 | Nine panels only; composer tools (model, profile, workspace, prompts) are not pinnable. |
| 12 | No pins → no row and no reserved space. |

## 3. Layout

```
content (recent sessions)
...
                         [Tasks] [Kanban] [Logs]  (+)
┌────────────────────────────────────────────────────────┐
│ composer                                               │
└────────────────────────────────────────────────────────┘
```

- The row is right-anchored beside the FAB: its right edge is **80dp** from the
  screen end (16dp FAB end padding + 56dp FAB + 8dp gap). It grows leftward as
  pins are added. Within the row, pins are ordered left-to-right by pin time, so
  the newest pin sits nearest the FAB.
- The row's bottom is 8dp above the composer, the same as the FAB. Its height is
  56dp; 48dp chips are centered vertically on the FAB's centre line.
- Chips: 48dp circles, 8dp apart, icon 22dp. `secondaryContainer` /
  `onSecondaryContainer`, 2dp shadow, ripple on press. Icon-only, so 200% font
  scale cannot clip them.
- Empty state: the row is not composed. No space is reserved.
- The FAB stays 56dp at end 16dp, bottom 8dp. The menu's vertical stack is
  unchanged and still right-aligned above the FAB. The header is a quiet
  `labelMedium` line above the stack, end-aligned, visible only while the menu is
  open.
- Pinned menu pills use `primary` / `onPrimary` and a 16dp `PushPin` glyph after
  the label. Unpinned pills keep `secondaryContainer` / `onSecondaryContainer`.
- Motion: a chip scales/fades in from the FAB side
  (`TransformOrigin(1f, 1f)`, `HermesMotion.spatialFast()`). Removal is
  immediate; Undo is the recovery. The menu's existing stagger is unchanged. The
  header fades with the menu.
- The row floats over the recent-sessions list. The list's existing 72dp bottom
  content padding keeps the last row above the chips (the chips occupy the
  bottom 64dp band).

## 4. Persistence

- Key: `pinned_panels`, a comma-separated list of `PanelKind.name` in pin order.
  Enum names contain no commas, so the encoding is unambiguous.
- `PinnedPanelsCodec` trims, drops blanks, dedupes, and preserves order. It does
  not cap; the UI maps names to kinds, drops unknown names (app downgrade or a
  renamed panel), then caps at 4.
- `SettingsStore.pinnedPanels: Flow<List<String>>`; `setPinnedPanels(names)`
  removes the key when empty; `clearPinnedPanels()` removes it.
- Survives restarts and app updates. Never synced to the server or another
  device.
- `AuthRepository.signOut()` calls `clearPinnedPanels()`. A server URL change
  alone does not clear pins: the panel names are app-level and remain valid on
  any Hermes server.
- A blank, corrupt, or over-long value decodes to a safe list; no crash.

## 5. State and files

- `ui/home/PinnedPanels.kt` — pure logic:
  - `MAX_PINNED_PANELS = 4`
  - `togglePinned(current, kind): PinChange` — append, or remove with the index
  - `restorePinned(current, kind, index): PinChange` — undo, clamping the index
  - `decodePinnedKinds(names)` — map, drop unknown, distinct, cap
  - `PinChange.Pinned / Unpinned(panels, index) / LimitReached`
- `ui/home/PinnedPanelsViewModel.kt` — Hilt VM:
  - `pinned: StateFlow<List<PanelKind>>` from `SettingsStore`
  - `toggle(kind)`, `undoUnpin()`
  - `effects` channel: `LimitReached`, `Unpinned(kind)`
  - Actions read the persisted list and write under a `Mutex`, so a fast tap
    cannot clobber an existing pin; the UI flow is read-only.
- `ui/home/HomeFabMenu.kt` — panel order/icons (moved from `HermesRoot`), the
  pinned chip row, and the `FabMenu` composition.
- `ui/components/FabMenu.kt` — `FabMenuAction.selected` becomes `pinned`; pinned
  pill styling + pin glyph; `onClickLabel` "Pin/Unpin …"; custom action labels
  "Pin/Unpin …"; optional `header` parameter.
- `ui/home/HomeScreen.kt` — takes `onOpenPanel: (PanelKind) -> Unit` instead of
  `fabActions`; collects pins/effects; renders `HomeFabMenu`; hosts the pin
  snackbars.
- `ui/nav/HermesRoot.kt` — passes `onOpenPanel = { navController.navigate(Routes.panel(it)) }`;
  removes the `panelActions` helper and its icon imports.
- `ui/panels/PanelKind.kt` — the enum moves out of `PanelsViewModel.kt` (same
  package, no behavior change) so the new files import it cleanly.
- `data/settings/SettingsStore.kt` — key, flow, setter, clear.
- `data/settings/PinnedPanelsCodec.kt` — pure string codec.
- `data/auth/AuthRepository.kt` — clear pins on sign-out.

## 6. Edge cases

- **Fifth pin:** refused with `Pin limit reached — unpin one first.` No silent
  eviction. The menu closes; the user can reopen and tap a pinned item to unpin,
  or long-press a chip.
- **Undo race:** Undo restores at the original index. If another pin filled the
  last slot in the meantime, it shows the limit snackbar instead. If the kind is
  already back, it is a no-op.
- **Unknown persisted names:** dropped on read; the next write cleans them.
- **More than 4 persisted:** the first 4 known kinds win.
- **Sign out:** pins are cleared before Connect; the next sign-in starts empty.
- **No pins:** row absent, zero layout space.
- **Narrow screens:** 4×48dp + 3×8dp = 216dp; the row has 264dp at 360dp width
  and 224dp at 320dp. Fits without scrolling.
- **Landscape/tablet:** same right-anchored row; extra space extends to the left.
- **TalkBack:** each chip announces its panel name, an "Open" click label, and an
  "Unpin" custom action (no long-press needed). The collapsed FAB's custom
  actions say "Pin …" / "Unpin …". The menu header is read as a section hint.
- **Pin limit and undo snackbars** share the existing home `SnackbarHostState`;
  no new host.
- **Keyboard:** the composer lifts with the IME and the row rides above it, same
  as the FAB today.

## 7. Non-goals

- No server or WebUI change; no sync.
- No composer-tool pins (model, profile, workspace, prompts); nine panels only.
- No per-session pins; Home only.
- No drag-to-reorder, no horizontal scroll, no "+N" overflow.
- No change to the nine destinations or their vertical menu order.
- No new dependencies and no Kotlin/Compose/AGP/compileSdk/build-tools/Gradle
  bumps.

## 8. Acceptance

1. Empty store → no row, no reserved space.
2. Open **+**, tap Logs → stay on Home, menu closes, Logs chip appears beside the
   FAB. Tap the chip → Logs; back → the chip is still there.
3. Pin four in order → the row reads left-to-right in pin order, newest nearest
   the FAB; a fifth is refused with the limit snackbar.
4. Long-press a chip → Unpin → snackbar Undo → the chip returns to its original
   position.
5. Tap a pinned menu item → it unpins with the same Undo snackbar.
6. Kill and relaunch → pins persist in order.
7. Sign out → pins are empty on the next sign-in.
8. TalkBack: chip labels, Open label, Unpin custom action, and Pin/Unpin FAB
   actions all work.
9. Light/dark/dynamic colour and 200% font scale: theme colours only, no
   clipping.
10. `:app:testDebugUnitTest` green; CI `assembleDebug` and `lintDebug` green.

## 9. My calls (check these)

- The row is right-anchored beside the FAB and grows leftward; the newest pin is
  nearest the FAB. (The alternative is first pin at the far left, new pins
  extending right.)
- Tapping an already-pinned menu item unpins it (toggle), with the same Undo
  snackbar.
- A small **Pin a destination** header appears whenever the menu is open.
- At the cap, the fifth pin is refused, not evicted.
- Pins clear on sign-out only, not on a server URL change.
- No snackbar on a successful pin; the chip appearing is the feedback.
- Chip size 48dp, icon 22dp, 8dp gaps, 2dp shadow.

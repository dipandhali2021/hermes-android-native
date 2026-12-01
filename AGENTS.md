# Agent instructions for Hermes Native (Android)

## Build

CI is the source of truth. Push and let `.github/workflows/android.yml` build —
local builds are not required and this project's own dev machine is disk
constrained.

If you must build locally: JDK 17, an Android SDK with platform 36 and
build-tools 36.0.0, and `local.properties` containing `sdk.dir=...`. Then
`./gradlew :app:assembleDebug`.

## Every merged feature PR gets a release

**After merging a `feat/*` PR to `master`, publish a new release.** Do not wait to
be asked and do not batch it with the next feature — a merged feature is shipped
work, and the release is how it reaches the phone.

The sequence:

1. Confirm CI is green on the exact `master` commit that was merged (check the
   SHA, not just the branch's latest run).
2. Pick the next version from the last tag (`git tag -l 'v*' | sort -V | tail`).
   A feature bump adds **0.1 to the minor digit** and resets the patch to 0:
   `v0.4.1` → `v0.5.0`, then `v0.5.0` → `v0.6.0`, then `v0.6.0` → `v0.7.0`.
   The increment is always exactly 0.1, regardless of how many features
   shipped — never 1.0, and never a bigger jump.
3. Push the tag. `.github/workflows/release.yml` builds the signed release APK and
   publishes it with the `v*` tag plus `hermes-native-latest.apk`:

   ```bash
   git tag v0.6.0
   git push origin v0.6.0
   ```

4. Verify the release published and the asset is attached:

   ```bash
   gh release view v0.6.0 --json tagName,assets,url
   ```

Write the release notes for a user, not for git: group by feature area, describe
what is now possible, and leave out commit hashes and internal refactors. The
workflow generates the notes file itself, so pass better notes with
`gh release edit v0.6.0 --notes-file <path>` after it publishes.

A fix-only PR (a `fix/*` branch, or a bugfix committed straight to `master`) may
ship in the next release rather than its own, but a `feat/*` merge always gets one.

## Version constraints — do not bump casually

Two pins look out of date and are not:

- **Coil is absent.** Every 3.4+ release requires `kotlin-stdlib` 2.4.0, whose
  class metadata this project's Kotlin compiler (2.2.x, reads up to 2.3.0)
  refuses. Bumping Kotlin or adding Coil without changing both will fail the
  build with "Module was compiled with an incompatible version of Kotlin".
- **Compose BOM 2026.06.01** is the newest BOM that pins `ui` 1.11.4. Newer BOMs
  pin `ui` 1.12.x, which requires `compileSdk 37` and therefore AGP 9.1+.
- **material3 1.4.0** exposes `MaterialExpressiveTheme` and `MotionScheme` as
  `internal`. They become public in 1.5.0-beta01, which needs AGP 9.1 and
  compileSdk 37. Until that is in a BOM, expressive motion lives in
  `ui/theme/Motion.kt` against Compose's stable spring API.
- **build-tools 36.0.0 / platform android-36** and **Gradle 8.14.3** match what
  CI installs.

Before raising any of these, verify the artifact's own constraints rather than
trusting a changelog:

```bash
curl -s <artifact>.aar | python3 -c "import sys,zipfile,io; \
  z=zipfile.ZipFile(io.BytesIO(sys.stdin.buffer.read())); \
  print(z.read('META-INF/com/android/build/gradle/aar-metadata.properties').decode())"
```

## Protocol rules that are not negotiable

- **`done` does not close the SSE stream.** `title` and `stream_end` follow it.
  `ChatEvent.isClose` is the only place that decides, and
  `SseEventParser.isCloseName` mirrors the server's own close set. Do not add a
  second close path.
- **Never send `Origin`, `Referer` or `Sec-Fetch-*`.** The server exempts
  non-browser clients from CSRF only when those are absent, and
  `Sec-Fetch-Site: cross-site` is an outright rejection.
- **`hermes_session` is a cookie, not a token.** There is no bearer auth. The
  jar is cleared whenever the server URL changes.
- **The server may be older or newer than this app.** Every wire field is
  optional with a default; unknown event names are carried as `Unknown` rather
  than dropped, so a protocol addition is visible in logs.

## Design rules

- Colours come from `MaterialTheme.colorScheme`. No `Color(0x...)` outside
  `ui/theme/Color.kt`.
- Duration, spring and easing values come from `ui/theme/Motion.kt`. No raw
  `tween(...)` in a component.
- Assistant prose is unboxed full width; only user messages are bubbles. Long
  markdown in a tinted bubble fights code blocks and syntax colour.
- Tool traces are metadata: one quiet line until opened.
- `ColorContrastTest` asserts every on/container pair clears WCAG AA. If you edit
  the fallback palette and it fails, the palette is wrong, not the test.

## Testing

`./gradlew :app:testDebugUnitTest`. The valuable tests here drive the SSE parser
with the server's real documented vocabulary and the reducer with real event
sequences; fixtures invented from this client's assumptions would test nothing.

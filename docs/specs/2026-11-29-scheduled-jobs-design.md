# Scheduled Jobs (Tasks) — full parity with the Hermes WebUI

**Branch:** `feat/scheduled-jobs`
**Source of truth:** `hermes-webui/static/panels.js` (cron panel), `hermes-webui/api/routes.py`
(cron endpoints), `hermes-agent/cron/jobs.py` (job schema).

## What exists today

The app has a read-only **Tasks** panel (`ui/panels/PanelScreens.kt::TasksPanel`) fed by
`PanelsRepository.crons()` → `GET /api/crons`. It models a stale thin job shape
(`CronJobDto`) and can only list. The WebUI's Tasks tab is a full management surface.

## What the WebUI does (recon, file by file)

### Backend endpoints (all already exist; no server change)

| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | `/api/crons` | — | `{jobs:[…], all_profiles, active_profile, other_profile_count, cron_unavailable?}` |
| GET | `/api/crons/output` | `job_id`, `limit` (≤500, default 5) | `{job_id, outputs:[{filename,content}]}` |
| GET | `/api/crons/history` | `job_id`, `offset`, `limit` (≤500, default 50) | `{job_id, runs:[{filename,size,modified,usage}], total, offset}` |
| GET | `/api/crons/run` | `job_id`, `filename` | `{job_id, filename, content, snippet, usage}` |
| GET | `/api/crons/recent` | `since` (epoch seconds) | `{completions:[{job_id,name,status,completed_at,session_id?,message_count?}], since}` |
| GET | `/api/crons/status` | `job_id?` | one: `{job_id,running,elapsed}` · all: `{running:{id:elapsed}}` |
| GET | `/api/crons/delivery-options` | — | `{platforms:[{value,label}]}` |
| POST | `/api/crons/create` | `{prompt, schedule, name?, deliver?, skills?, profile?, model?, provider?, toast_notifications?, badge_notifications?, enabled?}` | `{ok, job}` |
| POST | `/api/crons/update` | `{job_id, …same fields…}` | `{ok, job}` (400 on unparseable schedule, 404 if gone) |
| POST | `/api/crons/delete` | `{job_id}` | `{ok, job_id}` |
| POST | `/api/crons/run` | `{job_id}` | `{ok, job_id, status}`; `status:"already_running"` + `elapsed` if a run is live |
| POST | `/api/crons/pause` | `{job_id, reason?}` | `{ok, job}` |
| POST | `/api/crons/resume` | `{job_id}` | `{ok, job}` |

Create requires `prompt` **and** `schedule` (the handler's `require`), so a jobs
form always sends both. `profile` is normalized server-side; absent `model`/`provider`
preserve the default.

### Job shape (`cron/jobs.py::create_job`, `_cron_job_for_api`)

```
id, name, prompt, skills[], skill, model, provider, base_url, script, no_agent,
monitor_script, monitor_url, context_from,
schedule{kind,expr?,run_at?,display}, schedule_display,
repeat{times:Int?|null(forever), completed}, enabled, state,
paused_at, paused_reason, created_at, next_run_at, last_run_at,
last_status, last_error, last_delivery_error, last_failure, failure_streak,
deliver, origin, workdir, toast_notifications(bool, default true),
badge_notifications(bool, default true), profile(string?|null → server default)
```

`read_only` marks jobs the server exposes but will not mutate.

### Schedule vocabulary (`_cronScheduleKindForInput`, `parse_schedule`)

- **interval** — `every <N><unit>` (`every 30m`, `every 2h`, `every 1d`)
- **cron** — `@daily`/`@hourly`/… or five `[0-9*-,/]` fields
- **once** — an ISO datetime containing `T`/leading `YYYY-MM-DD`, or a bare duration
  (`30m`, `2 hours`) that runs once then is removed. The form warns about this.
- **presets** (`CRON_SCHEDULE_PRESETS`): hourly / daily / weekdays / weekly / monthly,
  plus Custom. Each preset reveals only its relevant params (minute; hour+minute;
  hour+minute+weekday; hour+minute+month-day). A live cron-expression preview is shown.

### Status (`_cronStatusMeta`), precedence order

`needs_attention` → `schedule_error` → `paused` → `off` (`enabled=false`) →
`error` (`last_status=="error"`) → `active`.

### Row menu (`_cronJobListMenuHtml`)

Run · Pause/Resume · Edit · Duplicate · Delete · Copy diagnostics (a JSON blob of the
job's diagnostic fields) · Copy ID.

### Detail view

Status pill, schedule + next/last run, last error, delivery target, profile, model,
mode (Agent vs Script), skills, prompt (Agent) or script+workdir (Script), last output
snippet, and a **run history** list (paged, with token/cost usage per run) that opens a
single run's full content. A live "running" indicator polls `/api/crons/status` every
3 s while a run is in flight.

### Form (`_renderCronForm`, `saveCronForm`)

Name · schedule (preset selector + custom) · prompt (Agent) *or* script banner (Script)
· deliver-to · profile · model (grouped `/api/models` picker with "Default") · skills
(multi-select search) · completion-toasts toggle · Tasks-badge toggle. Duplicate
creates disabled. Edit posts the diff; a bad schedule surfaces the parser's message.

## Design for the app

**Where it lives.** The panel route already exists (`HermesRoot` → `PanelScreen`).
Rather than bolt CRUD onto the shared eight-panel `PanelsViewModel`/`PanelScreens`, the
Tasks panel gets its own screen + view model + repository, in `ui/panels/`, entered from
the existing `PanelKind.TASKS` route. The other seven panels keep the shared loader.

**Slices**

1. **Wire models + API + repository.** Replace the stale `CronJobDto` with the real
   shape (all fields optional/defaulted — the server may be older or newer). Add the
   nine endpoints to `HermesApi` and `ScheduledJobsRepository`. Pure-JVM tests for the
   schedule-kind parser, status precedence, and the create/update request builders.

2. **Task list screen.** Row = status dot + name + schedule + next/last run, with an
   overflow menu (Run / Pause·Resume / Edit / Duplicate / Delete / Copy ID /
   Copy diagnostics). `PullToRefreshBox` (already a dependency) refetches. `cron_unavailable`
   renders as an informational empty state, not an error.

3. **Detail sheet.** Full job facts, Agent/Script mode, prompt or script, skills,
   last-output snippet, and paged run history with per-run usage; opening a run shows
   its content. A live indicator polls status every 3 s while running.

4. **Create/Edit form.** Preset-first schedule editor mirroring the WebUI (preset
   dropdown → contextual fields → live expression preview), name, prompt (or the
   read-only script banner for script jobs), deliver-to, profile, model, skills
   multi-select, and the two notification toggles. Validation surfaces the server's
   parser message verbatim.

5. **FAB.** An extended FAB ("New task") over the list opens the form. The existing
   `FabMenu` is for the panel *picker* on Home; this panel owns a single primary
   action, so it uses `ExtendedFloatingActionButton` (the Kanban screen already does).

**Rules honoured:** no new dependencies; colours only from `MaterialTheme.colorScheme`;
motion only from `ui/theme/Motion.kt`; pure-JVM + no Compose UI tests; no server change;
files filed under `ui/panels/scheduled/`.

## Testing

Pure-JVM unit tests only:
- `ScheduleKindTest` — the WebUI's classification of `every …`, `@…`, 5-field cron,
  ISO once, bare duration, and blank.
- `CronStatusTest` — the six-state precedence, including read-only and paused-by-state.
- `ScheduledJobRequestTest` — create/update payloads (omit-not-null rules, duplicate
  disabled, profile/model passthrough).
- `CronUsageFormatTest` — the token/cost strip formatting (k/M tiers, cost decimals).

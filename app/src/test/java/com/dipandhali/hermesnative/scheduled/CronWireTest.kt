package com.dipandhali.hermesnative.scheduled

import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.core.model.CronJobRequest
import com.dipandhali.hermesnative.core.model.CronUpdateRequest
import com.dipandhali.hermesnative.core.model.CronsResponse
import com.dipandhali.hermesnative.core.model.ModelGroupDto
import com.dipandhali.hermesnative.core.model.ModelDto
import com.dipandhali.hermesnative.data.panels.ScheduledJobsRepository
import com.dipandhali.hermesnative.ui.panels.scheduled.CronJobDraft
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Decoding and encoding are where this feature meets a real, user-owned server:
 * the payloads below are shaped from `cron/jobs.py::create_job` and
 * `_cron_job_for_api`, and the assertions are about not losing or inventing data.
 */
class CronWireTest {

    // The same config HermesApi uses, so the test exercises the real decoder.
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    // A job as the server actually emits it, including fields this client does
    // not model, plus the legacy `expression` spelling on an interval.
    private val realJob = """
    {
      "id": "a1b2c3d4e5f6",
      "name": "Morning digest",
      "prompt": "Summarise overnight changes",
      "skills": ["research", "writing"],
      "skill": "research",
      "model": "gpt-5",
      "provider": "openai",
      "base_url": null,
      "script": null,
      "no_agent": false,
      "schedule": {"kind": "cron", "expr": "0 9 * * 1", "display": "every monday 9am"},
      "schedule_display": "every monday 9am",
      "repeat": {"times": null, "completed": 3},
      "enabled": true,
      "state": "scheduled",
      "created_at": "2026-11-01T08:00:00",
      "next_run_at": "2026-12-01T09:00:00",
      "last_run_at": "2026-11-25T09:00:00",
      "last_status": "success",
      "last_error": null,
      "last_delivery_error": null,
      "failure_streak": 0,
      "deliver": "telegram",
      "origin": {"session": "s1"},
      "workdir": null,
      "toast_notifications": true,
      "badge_notifications": false,
      "profile": null,
      "monitor_script": null,
      "unknown_future_field": {"nested": true}
    }
    """.trimIndent()

    @Test
    fun `decodes a real job without losing fields`() {
        val job = json.decodeFromString(CronJobDto.serializer(), realJob)
        assertEquals("a1b2c3d4e5f6", job.id)
        assertEquals("Morning digest", job.label)
        assertEquals("0 9 * * 1", job.schedule?.expressionText)
        assertEquals("every monday 9am", job.scheduleText)
        assertEquals(listOf("research", "writing"), job.allSkills)
        assertEquals("telegram", job.deliver)
        assertEquals(3, job.repeat?.completed)
        assertFalse(job.badgeNotifications)
        assertFalse(job.isScriptJob)
        assertFalse(job.readOnly)
    }

    @Test
    fun `an unknown field does not fail the decode`() {
        // A newer server adding a field must not blank the screen.
        val job = json.decodeFromString(CronJobDto.serializer(), realJob)
        assertEquals("a1b2c3d4e5f6", job.id)
    }

    @Test
    fun `an empty payload decodes to defaults, not an error`() {
        val job = json.decodeFromString(CronJobDto.serializer(), "{}")
        assertNull(job.id)
        assertEquals("Unnamed job", job.label)
        assertEquals("—", job.scheduleText)
        assertTrue(job.enabled)
        assertTrue(job.toastNotifications)
    }

    @Test
    fun `legacy expression spelling is accepted`() {
        val raw = """{"schedule": {"kind": "cron", "expression": "0 9 * * *"}}"""
        val job = json.decodeFromString(CronJobDto.serializer(), raw)
        assertEquals("0 9 * * *", job.schedule?.expressionText)
    }

    @Test
    fun `the single legacy skill field still yields allSkills`() {
        val raw = """{"skill": "solo"}"""
        val job = json.decodeFromString(CronJobDto.serializer(), raw)
        assertEquals(listOf("solo"), job.allSkills)
    }

    @Test
    fun `cron_unavailable is a successful response, not an error`() {
        val body = json.decodeFromString(
            CronsResponse.serializer(),
            """{"jobs": [], "cron_unavailable": true}""",
        )
        assertTrue(body.cronUnavailable)
        assertTrue(body.jobs.isEmpty())
    }

    @Test
    fun `paused state and pausedAt both mark a job paused`() {
        assertTrue(json.decodeFromString(CronJobDto.serializer(), """{"state":"paused"}""").isPaused)
        assertTrue(json.decodeFromString(CronJobDto.serializer(), """{"paused_at":"2026-01-01"}""").isPaused)
        assertFalse(json.decodeFromString(CronJobDto.serializer(), """{"state":"scheduled"}""").isPaused)
    }

    @Test
    fun `owner_profile is read on cross-profile rows`() {
        // The server marks aggregated rows read_only and names their profile in
        // owner_profile (not _profile). The WebUI reads owner_profile ?? profile.
        val raw = """{"id":"x","owner_profile":"work","read_only":true}"""
        val job = json.decodeFromString(CronJobDto.serializer(), raw)
        assertTrue(job.readOnly)
        assertEquals("work", job.ownerProfile)
    }

    @Test
    fun `ownerProfile falls back to the job's own profile`() {
        val job = json.decodeFromString(CronJobDto.serializer(), """{"profile":"personal"}""")
        assertEquals("personal", job.ownerProfile)
    }
}

class CronRequestTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Test
    fun `create omits the null optionals it does not set`() {
        val body = CronJobRequest(schedule = "0 9 * * *", prompt = "Do the thing")
        val text = json.encodeToString(CronJobRequest.serializer(), body)
        assertTrue(text.contains("\"schedule\":\"0 9 * * *\""))
        assertTrue(text.contains("\"prompt\":\"Do the thing\""))
        // An unset profile must be absent, not explicit null: on the server an
        // absent key keeps its default and an explicit null would clear a pin.
        assertFalse(text.contains("profile"))
        assertFalse(text.contains("model"))
        assertFalse(text.contains("provider"))
        assertFalse(text.contains("name"))
    }

    @Test
    fun `a duplicate-disable is a separate update, since create ignores enabled`() {
        // The create handler never reads `enabled`, so a duplicate must be
        // disabled with a follow-up update or it would silently start running.
        val body = CronUpdateRequest(jobId = "copy1", enabled = false)
        val text = json.encodeToString(CronUpdateRequest.serializer(), body)
        assertTrue(text.contains("\"job_id\":\"copy1\""))
        assertTrue(text.contains("\"enabled\":false"))
    }

    @Test
    fun `notification toggles ride only when set to false`() {
        val off = CronJobRequest(
            schedule = "0 9 * * *",
            prompt = "p",
            toastNotifications = false,
            badgeNotifications = false,
        )
        val text = json.encodeToString(CronJobRequest.serializer(), off)
        assertTrue(text.contains("\"toast_notifications\":false"))
        assertTrue(text.contains("\"badge_notifications\":false"))

        val on = CronJobRequest(schedule = "0 9 * * *", prompt = "p")
        val onText = json.encodeToString(CronJobRequest.serializer(), on)
        // Default-true means the server can restore a muted job by omitting them.
        assertFalse(onText.contains("toast_notifications"))
    }

    @Test
    fun `update carries the job id and the changed fields`() {
        val body = CronUpdateRequest(jobId = "abc", prompt = "new prompt")
        val text = json.encodeToString(CronUpdateRequest.serializer(), body)
        assertTrue(text.contains("\"job_id\":\"abc\""))
        assertTrue(text.contains("\"prompt\":\"new prompt\""))
        assertFalse(text.contains("schedule"))
    }
}

class CronDraftTest {

    @Test
    fun `schedule and prompt are both required`() {
        assertEquals(
            "A schedule is required — try 0 9 * * * or every 1h.",
            CronJobDraft(schedule = "", prompt = "p").validate(),
        )
        assertEquals(
            "A prompt is required for an agent task.",
            CronJobDraft(schedule = "0 9 * * *", prompt = "").validate(),
        )
        assertNull(CronJobDraft(schedule = "0 9 * * *", prompt = "p").validate())
    }

    @Test
    fun `a draft from a job prefers the parseable display over the canonical expression`() {
        val job = CronJobDto(
            name = "n",
            prompt = "p",
            schedule = com.dipandhali.hermesnative.core.model.CronScheduleDto(
                kind = "cron",
                expr = "0 9 * * 1",
                display = "every monday 9am",
            ),
            scheduleDisplay = "every monday 9am",
            skills = listOf("a"),
        )
        val draft = CronJobDraft.from(job)
        // Echoing expr back would make the server rebuild the display and
        // silently rewrite the user's phrasing.
        assertEquals("every monday 9am", draft.schedule)
        assertEquals(listOf("a"), draft.skills)
    }

    @Test
    fun `a draft from null is the empty form`() {
        val draft = CronJobDraft.from(null)
        assertEquals("", draft.schedule)
        assertEquals("local", draft.deliver)
        assertTrue(draft.toastNotifications)
    }

    @Test
    fun `a script job draft does not require a prompt`() {
        // no-agent jobs run a fixed script; requiring a prompt would make a
        // legitimate job unsaveable.
        val draft = CronJobDraft(
            schedule = "0 9 * * *",
            prompt = "",
            isScriptJob = true,
        )
        assertNull(draft.validate())
    }

    @Test
    fun `a schedule is required even for a script job`() {
        val draft = CronJobDraft(schedule = "", prompt = "", isScriptJob = true)
        assertEquals("A schedule is required — try 0 9 * * * or every 1h.", draft.validate())
    }
}

class CronSortTest {

    private fun job(id: String, next: String? = null, last: String? = null) =
        CronJobDto(id = id, name = id, nextRunAt = next, lastRunAt = last)

    @Test
    fun `jobs with a next run sort before jobs with none`() {
        val sorted = ScheduledJobsRepository.sortJobs(
            listOf(job("none"), job("soon", next = "2026-12-01T09:00:00")),
        )
        assertEquals(listOf("soon", "none"), sorted.map { it.id })
    }

    @Test
    fun `the soonest next run comes first`() {
        val sorted = ScheduledJobsRepository.sortJobs(
            listOf(
                job("later", next = "2026-12-02T09:00:00"),
                job("sooner", next = "2026-12-01T09:00:00"),
            ),
        )
        assertEquals(listOf("sooner", "later"), sorted.map { it.id })
    }

    @Test
    fun `a job with only a last run beats one with neither`() {
        val sorted = ScheduledJobsRepository.sortJobs(
            listOf(job("neither"), job("ran", last = "2026-11-25T09:00:00")),
        )
        assertEquals(listOf("ran", "neither"), sorted.map { it.id })
    }

    @Test
    fun `partitionPaused splits paused from the rest`() {
        val jobs = listOf(
            CronJobDto(id = "a"),
            CronJobDto(id = "b", state = "paused"),
            CronJobDto(id = "c", lastStatus = "error"),
        )
        val (active, paused) = com.dipandhali.hermesnative.ui.panels.scheduled.partitionPaused(jobs)
        assertEquals(listOf("a", "c"), active.map { it.id })
        assertEquals(listOf("b"), paused.map { it.id })
    }
}

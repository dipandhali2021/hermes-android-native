package com.dipandhali.hermesnative.workspace

import com.dipandhali.hermesnative.core.net.HermesApi
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The Spaces wire contract beyond plain CRUD: reorder sends the paths in their new
 * order, and the rollback trio decodes the server's checkpoint shape. The date
 * fallback and the handle preference are the two places a client can get this
 * wrong, so both are asserted.
 */
class CheckpointApiTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun api() = HermesApi(OkHttpClient())

    @Test
    fun `reorder posts the ordered paths and decodes the echo`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body(
                    """{"ok":true,"workspaces":[{"path":"/b","name":"B"},{"path":"/a","name":"A"}]}""",
                )
                .build(),
        )
        val result = api()
            .reorderWorkspaces(server.url("/").toString(), listOf("/b", "/a"))
            .getOrThrow()

        assertTrue(result.ok)
        assertEquals(listOf("/b", "/a"), result.workspaces.map { it.path })

        val recorded = server.takeRequest()
        assertEquals("/api/workspaces/reorder", recorded.target)
        assertEquals("""{"paths":["/b","/a"]}""", recorded.body?.utf8())
    }

    @Test
    fun `checkpoint list decodes and prefers date_display over the raw date`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body(
                    """{"workspace":"/w","checkpoint_dir":"/ck","checkpoints":[""" +
                        """{"id":"a1b2","commit":"c3d4e5f6","message":"before edit",""" +
                        """"date":"2026-11-30T10:00:00Z","date_display":"30 Nov 2026","files":3}""" +
                        """]}""",
                )
                .build(),
        )
        val result = api().checkpoints(server.url("/").toString(), "/w").getOrThrow()

        assertEquals(1, result.checkpoints.size)
        val ck = result.checkpoints[0]
        assertEquals("a1b2", ck.id)
        assertEquals("c3d4e5f6", ck.commit)
        assertEquals("before edit", ck.message)
        assertEquals("30 Nov 2026", ck.whenText)
        assertEquals(3, ck.files)
        // The id is the handle the restore call needs, not the commit hash.
        assertEquals("a1b2", ck.handle)

        assertEquals("/api/rollback/list?workspace=%2Fw", server.takeRequest().target)
    }

    @Test
    fun `a checkpoint with only a date falls back to it, and missing id uses the commit`() =
        runTest {
            server.enqueue(
                MockResponse.Builder()
                    .code(200)
                    .body(
                        """{"checkpoints":[{"commit":"deadbeef","date":"2026-01-02T03:04:05Z"}]}""",
                    )
                    .build(),
            )
            val ck = api().checkpoints(server.url("/").toString(), "/w").getOrThrow()
                .checkpoints[0]

            assertNull(ck.id)
            assertEquals("2026-01-02T03:04:05Z", ck.whenText)
            assertEquals("deadbeef", ck.handle)
            assertEquals("checkpoint", ck.label)
        }

    @Test
    fun `diff decodes the changed files and the unified diff`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body(
                    """{"checkpoint":"a1b2","workspace":"/w","diff":"@@ -1 +1 @@", """ +
                        """"files_changed":[{"file":"a.txt","status":"modified"},""" +
                        """{"file":"gone.txt","status":"deleted"}],"total_changes":2}""",
                )
                .build(),
        )
        val result = api().checkpointDiff(server.url("/").toString(), "/w", "a1b2").getOrThrow()

        assertEquals(2, result.totalChanges)
        assertEquals("modified", result.filesChanged[0].status)
        assertEquals("gone.txt", result.filesChanged[1].file)

        val recorded = server.takeRequest()
        assertEquals("/api/rollback/diff?workspace=%2Fw&checkpoint=a1b2", recorded.target)
    }

    @Test
    fun `restore posts workspace and checkpoint and decodes the file count`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body(
                    """{"ok":true,"checkpoint":"a1b2","workspace":"/w",""" +
                        """"files_restored":["a.txt"],"files_restored_count":1,"errors":[]}""",
                )
                .build(),
        )
        val result = api().restoreCheckpoint(server.url("/").toString(), "/w", "a1b2").getOrThrow()

        assertTrue(result.ok)
        assertEquals(1, result.filesRestoredCount)
        assertEquals(listOf("a.txt"), result.filesRestored)

        val recorded = server.takeRequest()
        assertEquals("/api/rollback/restore", recorded.target)
        assertEquals("""{"workspace":"/w","checkpoint":"a1b2"}""", recorded.body?.utf8())
    }

    @Test
    fun `a restore that partly failed still decodes its per-file errors`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body(
                    """{"ok":true,"files_restored_count":1,""" +
                        """"errors":[{"file":"b.txt","error":"permission denied"}]}""",
                )
                .build(),
        )
        val result = api().restoreCheckpoint(server.url("/").toString(), "/w", "a1b2").getOrThrow()

        assertEquals(1, result.errors.size)
        assertEquals("b.txt", result.errors[0].file)
        assertEquals("permission denied", result.errors[0].error)
    }
}

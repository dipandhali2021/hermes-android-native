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

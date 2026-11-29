package com.dipandhali.hermesnative.export

import com.dipandhali.hermesnative.data.export.exportFileName
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportFileNameTest {

    @Test
    fun `spaces and punctuation collapse to dashes`() {
        assertEquals("My-Chat-2026", exportFileName("My Chat — 2026"))
    }

    @Test
    fun `path separators never survive`() {
        assertEquals("a-b-c", exportFileName("a/b\\c"))
    }

    @Test
    fun `dot directories are stripped from the ends`() {
        assertEquals("name", exportFileName("..name.."))
    }

    @Test
    fun `blank becomes transcript`() {
        assertEquals("transcript", exportFileName("   "))
    }

    @Test
    fun `long titles are bounded`() {
        assertEquals(80, exportFileName("x".repeat(200)).length)
    }
}

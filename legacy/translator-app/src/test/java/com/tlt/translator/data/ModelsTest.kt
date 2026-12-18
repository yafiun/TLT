package com.tlt.translator.data

import com.tlt.translator.ui.TltUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {

    @Test
    fun wireValuesMatchHtmlDefaultsAndRoundTrip() {
        assertEquals(ComicType.MANHUA, ComicType.fromWire("manhua"))
        assertEquals(ComicType.MANGA, ComicType.fromWire("manga"))
        assertEquals(ComicType.MANHUA, ComicType.fromWire("unknown"))
        assertEquals(ScriptMode.SIDE_BY_SIDE, ScriptMode.fromWire("side_by_side"))
        assertEquals(ScriptMode.OCR_ONLY, ScriptMode.fromWire("ocr_only"))
        assertEquals(TranslationTone.NATURAL, TranslationTone.fromWire("natural"))
        assertEquals(TranslationTone.ACTION, TranslationTone.fromWire("action"))
        assertEquals(TranslationTone.ROMANCE, TranslationTone.fromWire("romance"))
        assertEquals(TranslationTone.LITERAL, TranslationTone.fromWire("literal"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("SYSTEM"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromName("LIGHT"))
        assertEquals("System", ThemeMode.SYSTEM.label)
    }

    @Test
    fun progressRoundsLikeJavaScriptAndClamps() {
        assertEquals(0, TranslationProgress(0, 0, "").percent)
        assertEquals(0f, TranslationProgress(0, 0, "").fraction, 0f)
        assertEquals(33, TranslationProgress(1, 3, "").percent)
        assertEquals(67, TranslationProgress(2, 3, "").percent)
        assertEquals(100, TranslationProgress(3, 3, "").percent)
        assertEquals(100, TranslationProgress(9, 3, "").percent)
        assertEquals(0, TranslationProgress(-1, 3, "").percent)
    }

    @Test
    fun pageSizeUsesHtmlKilobyteFormat() {
        assertEquals("1.5 KB", formatPageSize(1536))
        assertEquals("0.0 KB", formatPageSize(-5))
        assertEquals("2048.0 KB", formatPageSize(2L * 1024L * 1024L))
    }

    @Test
    fun uiStateDerivesButtonAndInputAvailability() {
        val empty = TltUiState()
        assertFalse(empty.canStart)
        assertFalse(empty.canUseOutput)
        assertTrue(empty.inputsEnabled)
        assertFalse(empty.hasApiKey)

        val withOutput = empty.copy(apiKey = "key", scriptOutput = "script")
        assertTrue(withOutput.hasApiKey)
        assertTrue(withOutput.canUseOutput)
        assertFalse(withOutput.canStart)

        val processing = withOutput.copy(isProcessing = true)
        assertFalse(processing.canStart)
        assertFalse(processing.canUseOutput)
        assertFalse(processing.inputsEnabled)

        val adding = withOutput.copy(isAddingPages = true)
        assertFalse(adding.canStart)
        assertFalse(adding.inputsEnabled)
    }

    @Test
    fun uiStateDefaultsToSystemThemeAndEnglishInitialStatus() {
        val state = TltUiState()
        assertEquals(ThemeMode.SYSTEM, state.themeMode)
        assertEquals("Add pages and generate a script.", state.statusText)
        assertFalse(state.hasApiKey)
    }
}

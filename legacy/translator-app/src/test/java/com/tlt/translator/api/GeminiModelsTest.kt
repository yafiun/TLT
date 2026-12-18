package com.tlt.translator.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelsTest {

    @Test
    fun onlyTltHtmlModelIsExposed() {
        assertEquals(
            listOf("gemini-3-flash-preview"),
            GeminiModel.entries.map { it.modelId },
        )
        assertEquals(1, GeminiModel.entries.size)
        assertEquals(GeminiModel.GEMINI_3_FLASH_PREVIEW, GeminiModel.DEFAULT)
        assertEquals("gemini-3-flash-preview", GeminiModel.DEFAULT.modelId)
        assertEquals("Gemini 3 Flash Preview", GeminiModel.DEFAULT.displayName)
    }

    @Test
    fun premiumModelsAreNotExposed() {
        val ids = GeminiModel.entries.map { it.modelId }
        assertFalse(ids.any { it == "gemini-4-neon" })
        assertFalse(ids.any { it == "gemini-4-carbon" })
        assertFalse(ids.any { it == "gemini-4-argon" })
        assertFalse(ids.any { it == "gemini-4-hydrogen" })
    }

    @Test
    fun fromIdMigratesOtherIdsToTltHtmlModel() {
        assertEquals(GeminiModel.DEFAULT, GeminiModel.fromId("gemini-4-hydrogen"))
        assertEquals(GeminiModel.DEFAULT, GeminiModel.fromId("gemini-4-neon"))
        assertEquals(GeminiModel.DEFAULT, GeminiModel.fromId("gemini-4-carbon"))
        assertEquals(GeminiModel.DEFAULT, GeminiModel.fromId(null))
        assertEquals(
            GeminiModel.GEMINI_3_FLASH_PREVIEW,
            GeminiModel.fromId("gemini-3-flash-preview"),
        )
    }

    @Test
    fun generateContentUrlMatchesHtmlQueryKeyFormat() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3-flash-preview:generateContent?key=test-key-123",
            geminiGenerateContentUrl(GeminiModel.DEFAULT, "test-key-123"),
        )
    }

    @Test
    fun modelSummaryReferencesTltHtmlSetup() {
        assertTrue(GeminiModel.DEFAULT.summary.contains("TLT.html"))
        assertTrue(GeminiModel.DEFAULT.summary.contains("free-tier"))
    }
}

package com.tlt.translator.api

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiPayloadTest {

    @Test
    fun payloadMatchesTltHtmlRequestShape() {
        val json = buildGeminiPayloadJson(
            systemInstruction = "SYSTEM RULES",
            userPrompt = "USER PROMPT",
            image = PreparedImage(mimeType = "image/png", base64Data = "QUJD"),
        )
        val root = JSONObject(json)

        val contents = root.getJSONArray("contents")
        assertEquals(1, contents.length())
        val content = contents.getJSONObject(0)
        assertEquals("user", content.getString("role"))

        val parts = content.getJSONArray("parts")
        assertEquals(2, parts.length())
        assertEquals("USER PROMPT", parts.getJSONObject(0).getString("text"))

        val inlineData = parts.getJSONObject(1).getJSONObject("inlineData")
        assertEquals("image/png", inlineData.getString("mimeType"))
        assertEquals("QUJD", inlineData.getString("data"))

        val system = root.getJSONObject("systemInstruction").getJSONArray("parts")
        assertEquals("SYSTEM RULES", system.getJSONObject(0).getString("text"))

        val generationConfig = root.getJSONObject("generationConfig")
        assertEquals(0.3, generationConfig.getDouble("temperature"), 0.0001)
        assertEquals(0.85, generationConfig.getDouble("topP"), 0.0001)
        assertEquals(40, generationConfig.getInt("topK"))
        assertFalse(generationConfig.has("thinkingConfig"))
    }

    @Test
    fun parsesFirstNonThoughtTextPartAndTrimsIt() {
        val body = """
            {
              "candidates": [{
                "content": {
                  "parts": [
                    {"text": "internal reasoning", "thought": true},
                    {"text": "  প্রথম লাইন\nদ্বিতীয় লাইন  "}
                  ]
                }
              }]
            }
        """.trimIndent()

        assertEquals("প্রথম লাইন\nদ্বিতীয় লাইন", parseGeminiResponse(body))
    }

    @Test
    fun parsesSinglePartResponse() {
        val body = """{"candidates":[{"content":{"parts":[{"text":"Hello\n\nবাংলা"}]}}]}"""
        assertEquals("Hello\n\nবাংলা", parseGeminiResponse(body))
    }

    @Test
    fun reportsBlockedPrompt() {
        val body = """{"promptFeedback":{"blockReason":"SAFETY"}}"""
        val error = assertThrows(GeminiResponseException::class.java) {
            parseGeminiResponse(body)
        }
        assertTrue(error.message!!.contains("SAFETY"))
        assertTrue(error.retryable)
    }

    @Test
    fun reportsIncompleteCandidate() {
        val body = """{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[]}}]}"""
        val error = assertThrows(GeminiResponseException::class.java) {
            parseGeminiResponse(body)
        }
        assertTrue(error.message!!.contains("MAX_TOKENS"))
    }

    @Test
    fun reportsEmptyCandidatesAndEmptyParts() {
        assertThrows(GeminiResponseException::class.java) {
            parseGeminiResponse("""{"candidates":[]}""")
        }
        assertThrows(GeminiResponseException::class.java) {
            parseGeminiResponse("""{"candidates":[{"content":{"parts":[{"text":"   "}]}}]}""")
        }
        assertThrows(GeminiResponseException::class.java) {
            parseGeminiResponse("""{"candidates":[{"content":{"parts":[]}}]}""")
        }
    }

    @Test
    fun reportsUnreadableJson() {
        val error = assertThrows(GeminiResponseException::class.java) {
            parseGeminiResponse("<html>bad gateway</html>")
        }
        assertTrue(error.message!!.contains("Could not read"))
    }
}

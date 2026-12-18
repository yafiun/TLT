package com.tlt.translator.api

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Image bytes encoded for Gemini's `inlineData` part. */
data class PreparedImage(
    val mimeType: String,
    val base64Data: String,
)

/**
 * Builds the exact request body used by TLT.html:
 * contents[0].parts = [text, inlineData], systemInstruction and
 * generationConfig = { temperature: 0.3, topP: 0.85, topK: 40 }.
 */
fun buildGeminiPayloadJson(
    systemInstruction: String,
    userPrompt: String,
    image: PreparedImage,
): String {
    val inlineData = JSONObject()
        .put("mimeType", image.mimeType)
        .put("data", image.base64Data)

    val parts = JSONArray()
        .put(JSONObject().put("text", userPrompt))
        .put(JSONObject().put("inlineData", inlineData))

    val contents = JSONArray()
        .put(JSONObject().put("role", "user").put("parts", parts))

    val systemInstructionObject = JSONObject()
        .put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))

    // Same sampling config as TLT.html's payload.
    val generationConfig = JSONObject()
        .put("temperature", 0.3)
        .put("topP", 0.85)
        .put("topK", 40)

    return JSONObject()
        .put("contents", contents)
        .put("systemInstruction", systemInstructionObject)
        .put("generationConfig", generationConfig)
        .toString()
}

/**
 * Reads `candidates[0].content.parts[*].text` and returns the first non-thought
 * text part. Thought parts (if a model ever returns them) are skipped so the
 * script never includes hidden reasoning.
 */
fun parseGeminiResponse(body: String): String {
    val root = try {
        JSONObject(body)
    } catch (error: JSONException) {
        throw GeminiResponseException("Could not read the response from Gemini.")
    }

    val candidates = root.optJSONArray("candidates")
    if (candidates == null || candidates.length() == 0) {
        val blockReason = root.optJSONObject("promptFeedback")
            ?.optString("blockReason")
            ?.takeIf { it.isNotBlank() }
        throw GeminiResponseException(
            if (blockReason != null) {
                "Gemini blocked the response ($blockReason)."
            } else {
                "Gemini returned an empty response."
            },
        )
    }

    val candidate = candidates.optJSONObject(0)
        ?: throw GeminiResponseException("Gemini returned an empty response.")

    val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
    if (parts != null) {
        for (index in 0 until parts.length()) {
            val part = parts.optJSONObject(index) ?: continue
            if (part.optBoolean("thought", false)) continue
            val text = part.optString("text")
            if (text.isNotBlank()) return text.trim()
        }
    }

    val finishReason = candidate.optString("finishReason").takeIf { it.isNotBlank() }
    throw GeminiResponseException(
        if (finishReason != null) {
            "Gemini returned an incomplete response ($finishReason)."
        } else {
            "Gemini returned an empty response."
        },
    )
}

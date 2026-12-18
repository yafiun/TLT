package com.tlt.translator.api

/**
 * Gemini setup copied from TLT.html (`canvas tool`).
 *
 * TLT.html calls `gemini-3-flash-preview` with a `?key=` query parameter and
 * the sampling config `temperature: 0.3, topP: 0.85, topK: 40`, with no
 * thinking configuration. Google's model docs list this model as a free-tier
 * preview model; paid-only models (Gemini 4 Neon / Carbon) are still not used.
 */
enum class GeminiModel(
    val modelId: String,
    val displayName: String,
    val summary: String,
) {
    GEMINI_3_FLASH_PREVIEW(
        modelId = "gemini-3-flash-preview",
        displayName = "Gemini 3 Flash Preview",
        summary = "Same free-tier model and request setup as TLT.html",
    );

    companion object {
        /** The only model the app calls; identical to TLT.html. */
        val DEFAULT: GeminiModel = GEMINI_3_FLASH_PREVIEW

        /** Resolves persisted/legacy ids to the TLT.html model. */
        fun fromId(modelId: String?): GeminiModel =
            entries.firstOrNull { it.modelId == modelId } ?: DEFAULT
    }
}

/** Builds the exact GenerateContent URL used by TLT.html (key in query string). */
fun geminiGenerateContentUrl(model: GeminiModel, apiKey: String): String =
    "https://generativelanguage.googleapis.com/v1beta/models/${model.modelId}:generateContent?key=$apiKey"

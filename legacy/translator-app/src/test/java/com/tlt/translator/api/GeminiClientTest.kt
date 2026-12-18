package com.tlt.translator.api

import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiClientTest {

    private lateinit var server: MockWebServer
    private val delays = mutableListOf<Long>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        delays.clear()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client(maxRetries: Int = GeminiClient.DEFAULT_MAX_RETRIES): GeminiClient =
        GeminiClient(
            endpointForModel = { model, apiKey ->
                server.url("/v1beta/models/${model.modelId}:generateContent?key=$apiKey").toString()
            },
            httpClient = OkHttpClient.Builder()
                .retryOnConnectionFailure(false)
                .build(),
            maxRetries = maxRetries,
            initialBackoffMs = 1_000L,
            sleeper = { millis -> delays += millis },
        )

    private fun successResponse(text: String = "অনুবাদ"): MockResponse =
        MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody(
                JSONObject()
                    .put(
                        "candidates",
                        JSONArray().put(
                            JSONObject().put(
                                "content",
                                JSONObject().put(
                                    "parts",
                                    JSONArray().put(JSONObject().put("text", text)),
                                ),
                            ),
                        ),
                    )
                    .toString(),
            )

    private fun errorResponse(code: Int, message: String = "server error"): MockResponse =
        MockResponse()
            .setResponseCode(code)
            .setHeader("Content-Type", "application/json")
            .setBody(
                JSONObject()
                    .put("error", JSONObject().put("code", code).put("message", message))
                    .toString(),
            )

    @Test
    fun sendsQueryKeyAndTltHtmlPayloadThenParsesResponse() = runBlocking {
        server.enqueue(successResponse("  স্বাগতম  "))

        val result = client().generate(
            apiKey = "test-key-123",
            systemInstruction = "SYSTEM",
            userPrompt = "PROMPT",
            image = PreparedImage(mimeType = "image/webp", base64Data = "QUJD"),
        )

        assertEquals("স্বাগতম", result)
        assertTrue(delays.isEmpty())
        assertEquals(1, server.requestCount)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals(
            "/v1beta/models/gemini-3-flash-preview:generateContent?key=test-key-123",
            request.path,
        )
        assertNull(request.getHeader("x-goog-api-key"))
        assertTrue(request.getHeader("Content-Type")!!.startsWith("application/json"))

        val payload = JSONObject(request.body.readUtf8())
        val parts = payload.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("PROMPT", parts.getJSONObject(0).getString("text"))
        val inline = parts.getJSONObject(1).getJSONObject("inlineData")
        assertEquals("image/webp", inline.getString("mimeType"))
        assertEquals("QUJD", inline.getString("data"))
        assertEquals(
            "SYSTEM",
            payload.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"),
        )
        val generationConfig = payload.getJSONObject("generationConfig")
        assertEquals(0.3, generationConfig.getDouble("temperature"), 0.0001)
        assertEquals(0.85, generationConfig.getDouble("topP"), 0.0001)
        assertEquals(40, generationConfig.getInt("topK"))
        assertFalse(generationConfig.has("thinkingConfig"))
    }

    @Test
    fun retriesTransientHttpAndEmptyResponsesWithExponentialBackoff() = runBlocking {
        server.enqueue(errorResponse(429, "rate limited"))
        server.enqueue(errorResponse(500, "internal"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"candidates":[]}"""))
        server.enqueue(successResponse("তৈরি"))

        val result = client().generate(
            apiKey = "key",
            systemInstruction = "sys",
            userPrompt = "prompt",
            image = PreparedImage("image/jpeg", "AAA"),
        )

        assertEquals("তৈরি", result)
        assertEquals(listOf(1_000L, 2_000L, 4_000L), delays)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun retriesBadRequestLikeTltHtmlThenFails() {
        repeat(5) { server.enqueue(errorResponse(400, "API key not valid. Please pass a valid API key.")) }

        val error = assertThrows(GeminiHttpException::class.java) {
            runBlocking {
                client().generate(
                    apiKey = "bad",
                    systemInstruction = "sys",
                    userPrompt = "prompt",
                    image = PreparedImage("image/jpeg", "AAA"),
                )
            }
        }

        assertEquals(400, error.statusCode)
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L), delays)
        assertEquals(5, server.requestCount)
        val friendly = friendlyGeminiError(error)
        assertTrue(friendly.contains("The request was invalid"))
        assertTrue(friendly.contains("API key not valid"))
    }

    @Test
    fun retriesUnreadableResponseThenSucceeds() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>bad gateway</html>"))
        server.enqueue(successResponse("ঠিক আছে"))

        val result = client().generate(
            apiKey = "key",
            systemInstruction = "sys",
            userPrompt = "prompt",
            image = PreparedImage("image/png", "AAA"),
        )

        assertEquals("ঠিক আছে", result)
        assertEquals(listOf(1_000L), delays)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun givesUpAfterMaxRetries() {
        repeat(3) { server.enqueue(errorResponse(503, "busy")) }

        val error = assertThrows(GeminiHttpException::class.java) {
            runBlocking {
                client(maxRetries = 2).generate(
                    apiKey = "key",
                    systemInstruction = "sys",
                    userPrompt = "prompt",
                    image = PreparedImage("image/jpeg", "AAA"),
                )
            }
        }

        assertEquals(503, error.statusCode)
        assertTrue(error.retryable)
        assertEquals("busy", error.apiMessage)
        assertEquals(listOf(1_000L, 2_000L), delays)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun retriesNetworkFailureThenSucceeds() = runBlocking {
        // OkHttp's own retry is disabled in the test client so the explicit
        // exponential backoff is what recovers here.
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        server.enqueue(successResponse("ঠিক আছে"))

        val result = client().generate(
            apiKey = "key",
            systemInstruction = "sys",
            userPrompt = "prompt",
            image = PreparedImage("image/png", "AAA"),
        )

        assertEquals("ঠিক আছে", result)
        assertEquals(listOf(1_000L), delays)
    }

    @Test
    fun networkFailureIsReportedAsFriendlyConnectionMessage() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val error = assertThrows(IOException::class.java) {
            runBlocking {
                client(maxRetries = 0).generate(
                    apiKey = "key",
                    systemInstruction = "sys",
                    userPrompt = "prompt",
                    image = PreparedImage("image/png", "AAA"),
                )
            }
        }
        assertTrue(friendlyGeminiError(error).contains("internet connection"))
    }

    @Test
    fun missingApiKeyFailsBeforeAnyRequest() {
        val error = assertThrows(MissingApiKeyException::class.java) {
            runBlocking {
                client().generate(
                    apiKey = "   ",
                    systemInstruction = "sys",
                    userPrompt = "prompt",
                    image = PreparedImage("image/png", "AAA"),
                )
            }
        }
        assertTrue(friendlyGeminiError(error).contains("API key"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun mapsHttpStatusesToHelpfulMessages() {
        assertTrue(
            friendlyGeminiError(GeminiHttpException(403, null, false))
                .contains("not authorized"),
        )
        assertTrue(
            friendlyGeminiError(GeminiHttpException(404, null, false))
                .contains("gemini-3-flash-preview"),
        )
        assertTrue(
            friendlyGeminiError(
                GeminiHttpException(404, null, false),
                modelId = "gemini-test-model",
            ).contains("gemini-test-model"),
        )
        assertTrue(
            friendlyGeminiError(GeminiHttpException(429, null, true))
                .contains("Rate limit"),
        )
        assertTrue(
            friendlyGeminiError(GeminiHttpException(502, "bad gateway", true))
                .contains("temporarily busy"),
        )
        assertTrue(
            friendlyGeminiError(GeminiResponseException("Gemini returned an empty response."))
                .contains("empty response"),
        )
    }
}

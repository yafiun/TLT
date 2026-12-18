package com.tlt.translator.api

import com.tlt.translator.data.ImagePreparationException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import kotlin.coroutines.resumeWithException

class MissingApiKeyException : Exception("Add a Gemini API key first.")

/** Base class for failures returned by the Gemini call itself. */
open class GeminiException(
    message: String,
    val retryable: Boolean,
    cause: Throwable? = null,
) : Exception(message, cause)

class GeminiHttpException(
    val statusCode: Int,
    val apiMessage: String?,
    isRetryable: Boolean,
) : GeminiException(
    message = buildString {
        append("Gemini API error (HTTP $statusCode)")
        apiMessage?.takeIf { it.isNotBlank() }?.let { append(": ").append(it.take(300)) }
    },
    retryable = isRetryable,
)

class GeminiResponseException(
    message: String,
    isRetryable: Boolean = true,
) : GeminiException(message, retryable = isRetryable)

/**
 * Talks to the Gemini `generateContent` endpoint using the same setup as
 * TLT.html: `gemini-3-flash-preview`, API key in the `?key=` query string,
 * and the HTML's exponential backoff (initial 1s, doubling, 4 retries on any
 * failure).
 */
class GeminiClient(
    private val endpointForModel: (GeminiModel, String) -> String = ::geminiGenerateContentUrl,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val maxRetries: Int = DEFAULT_MAX_RETRIES,
    private val initialBackoffMs: Long = DEFAULT_INITIAL_BACKOFF_MS,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) {

    suspend fun generate(
        apiKey: String,
        systemInstruction: String,
        userPrompt: String,
        image: PreparedImage,
    ): String {
        val key = apiKey.trim()
        if (key.isEmpty()) throw MissingApiKeyException()
        val payload = buildGeminiPayloadJson(
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            image = image,
        )
        val model = GeminiModel.DEFAULT
        return generateWithRetry(payload, endpointForModel(model, key))
    }

    internal suspend fun generateWithRetry(
        payloadJson: String,
        endpointUrl: String,
    ): String {
        var attempt = 0
        var backoffMs = initialBackoffMs

        while (true) {
            try {
                return executeOnce(payloadJson, endpointUrl)
            } catch (error: GeminiException) {
                // TLT.html retries every failure with the same backoff.
                if (attempt >= maxRetries) throw error
                sleeper(backoffMs)
                backoffMs *= 2
                attempt++
            } catch (error: IOException) {
                if (attempt >= maxRetries) throw error
                sleeper(backoffMs)
                backoffMs *= 2
                attempt++
            }
        }
    }

    private suspend fun executeOnce(
        payloadJson: String,
        endpointUrl: String,
    ): String =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder()
                .url(endpointUrl)
                .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val call = httpClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }

            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val result: Result<String> = try {
                        response.use { res ->
                            val body = res.body?.string().orEmpty()
                            if (res.isSuccessful) {
                                Result.success(parseGeminiResponse(body))
                            } else {
                                Result.failure(
                                    GeminiHttpException(
                                        statusCode = res.code,
                                        apiMessage = parseApiErrorMessage(body),
                                        isRetryable = true,
                                    ),
                                )
                            }
                        }
                    } catch (error: GeminiException) {
                        Result.failure(error)
                    } catch (error: IOException) {
                        Result.failure(error)
                    } catch (error: Exception) {
                        Result.failure(
                            GeminiResponseException("Could not read the response from Gemini."),
                        )
                    }

                    if (continuation.isActive) {
                        continuation.resumeWith(result)
                    }
                }
            })
        }

    companion object {
        const val DEFAULT_MAX_RETRIES = 4
        const val DEFAULT_INITIAL_BACKOFF_MS = 1_000L
        private const val MAX_DETAIL_LENGTH = 400

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(240, TimeUnit.SECONDS)
            .callTimeout(300, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        fun parseApiErrorMessage(body: String): String? {
            if (body.isBlank()) return null
            val fromJson = runCatching {
                JSONObject(body).optJSONObject("error")?.optString("message")
            }.getOrNull()
            val message = fromJson?.takeIf { it.isNotBlank() } ?: body.trim()
            return message.take(MAX_DETAIL_LENGTH)
        }
    }
}

/** Maps transport/API failures to concise, actionable Bengali messages for the UI. */
fun friendlyGeminiError(
    error: Throwable,
    modelId: String = GeminiModel.DEFAULT.modelId,
): String = when (error) {
    is CancellationException -> "Processing was cancelled."
    is MissingApiKeyException -> "Add a Gemini API key first."
    is ImagePreparationException -> error.message ?: "The image could not be prepared."
    is GeminiHttpException -> {
        val base = when (error.statusCode) {
            400 -> "The request was invalid. Check your API key and model."
            401, 403 -> "The API key is not authorized, or this model is unavailable."
            404 -> "Model not found: $modelId."
            408 -> "The request timed out. Try again."
            429 -> "Rate limit exceeded. Wait a moment and try again."
            in 500..599 -> "Gemini servers are temporarily busy. Try again shortly."
            else -> "Gemini API error (HTTP ${error.statusCode})."
        }
        val detail = error.apiMessage?.trim()?.takeIf { it.isNotEmpty() && it.length <= 220 }
        if (detail != null) "$base\n$detail" else base
    }

    is GeminiResponseException -> error.message ?: "Gemini returned an empty response."
    is IOException -> "No internet connection or network error."
    else -> error.message?.takeIf { it.isNotBlank() } ?: "Something went wrong."
}

package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import com.example.model.ChatTurn
import com.example.model.CustomProviderConfig
import com.example.model.ProviderProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.concurrent.TimeUnit

data class CustomStreamChunk(
    val textDelta: String = "",
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val totalTokens: Int = 0
)

/**
 * Pure protocol normalization and SSE/JSON parsing helpers for OpenAI-compatible
 * and Anthropic Messages endpoints. Safe for JVM unit tests.
 */
object CustomProviderProtocolParser {

    fun validateHttpsBaseUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Endpoint URL is required."))
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("Enter a valid HTTPS endpoint URL."))
        }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host
        if (scheme != "https" || host.isNullOrBlank()) {
            return Result.failure(
                IllegalArgumentException("Endpoint URL must start with https:// and include a valid host.")
            )
        }
        return Result.success(trimmed)
    }

    fun resolveEndpointUrl(baseUrl: String, protocol: ProviderProtocol): String {
        val clean = baseUrl.trim().trimEnd('/')
        val uri = URI(clean)
        val path = (uri.path ?: "").trimEnd('/')
        return when (protocol) {
            ProviderProtocol.OPENAI_COMPATIBLE -> when {
                path.endsWith("/chat/completions") -> clean
                path.endsWith("/v1") || path.endsWith("/openai") || path.endsWith("/api/v1") ->
                    "$clean/chat/completions"
                path.isEmpty() -> "$clean/v1/chat/completions"
                else -> "$clean/chat/completions"
            }

            ProviderProtocol.ANTHROPIC -> when {
                path.endsWith("/messages") -> clean
                path.endsWith("/v1") -> "$clean/messages"
                path.isEmpty() -> "$clean/v1/messages"
                else -> "$clean/messages"
            }
        }
    }

    fun parseOpenAiSseData(jsonPayload: String): CustomStreamChunk? {
        val trimmed = jsonPayload.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") return null
        val root = try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            return null
        }
        root.optJSONObject("error")?.let { errObj ->
            val msg = errObj.optString("message").ifBlank { errObj.toString() }
            throw IllegalStateException(msg)
        }

        val usage = root.optJSONObject("usage")
        val promptTok = usage?.optInt("prompt_tokens", 0) ?: 0
        val outTok = usage?.optInt("completion_tokens", 0) ?: 0
        val totTok = usage?.optInt("total_tokens", 0) ?: 0

        val choices = root.optJSONArray("choices")
        val firstChoice = if (choices != null && choices.length() > 0) choices.optJSONObject(0) else null
        val deltaObj = firstChoice?.optJSONObject("delta")
        val messageObj = firstChoice?.optJSONObject("message")

        val deltaText = when {
            deltaObj != null -> extractOpenAiTextContent(deltaObj.opt("content"))
            messageObj != null -> extractOpenAiTextContent(messageObj.opt("content"))
            else -> ""
        }

        if (deltaText.isEmpty() && promptTok == 0 && outTok == 0 && totTok == 0) {
            return null
        }
        return CustomStreamChunk(
            textDelta = deltaText,
            promptTokens = promptTok,
            outputTokens = outTok,
            totalTokens = totTok
        )
    }

    private fun extractOpenAiTextContent(raw: Any?): String {
        return when (raw) {
            is String -> raw
            is JSONArray -> buildString {
                for (i in 0 until raw.length()) {
                    val part = raw.optJSONObject(i) ?: continue
                    val t = part.optString("text")
                    if (t.isNotEmpty()) append(t)
                }
            }
            else -> ""
        }
    }

    fun parseOpenAiJsonResponse(jsonBody: String): CustomStreamChunk {
        val root = JSONObject(jsonBody)
        root.optJSONObject("error")?.let { errObj ->
            val msg = errObj.optString("message").ifBlank { errObj.toString() }
            throw IllegalStateException(msg)
        }
        val choices = root.optJSONArray("choices")
        val msg = if (choices != null && choices.length() > 0) {
            choices.optJSONObject(0)?.optJSONObject("message")
        } else {
            null
        }
        val text = extractOpenAiTextContent(msg?.opt("content"))
        val usage = root.optJSONObject("usage")
        return CustomStreamChunk(
            textDelta = text,
            promptTokens = usage?.optInt("prompt_tokens", 0) ?: 0,
            outputTokens = usage?.optInt("completion_tokens", 0) ?: 0,
            totalTokens = usage?.optInt("total_tokens", 0) ?: 0
        )
    }

    fun parseAnthropicSseData(eventName: String?, jsonPayload: String): CustomStreamChunk? {
        val trimmed = jsonPayload.trim()
        if (trimmed.isEmpty()) return null
        val root = try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            return null
        }
        val type = root.optString("type").ifBlank { eventName.orEmpty() }
        if (type == "error" || root.has("error")) {
            val errObj = root.optJSONObject("error")
            val msg = errObj?.optString("message")?.takeIf { it.isNotBlank() } ?: trimmed
            throw IllegalStateException(msg)
        }

        return when (type) {
            "message_start" -> {
                val usage = root.optJSONObject("message")?.optJSONObject("usage")
                val inTok = usage?.optInt("input_tokens", 0) ?: 0
                if (inTok > 0) CustomStreamChunk(promptTokens = inTok) else null
            }
            "content_block_delta" -> {
                val delta = root.optJSONObject("delta") ?: return null
                val text = if (delta.optString("type") == "text_delta" || delta.has("text")) {
                    delta.optString("text")
                } else {
                    ""
                }
                if (text.isNotEmpty()) CustomStreamChunk(textDelta = text) else null
            }
            "message_delta" -> {
                val usage = root.optJSONObject("usage")
                val outTok = usage?.optInt("output_tokens", 0) ?: 0
                if (outTok > 0) CustomStreamChunk(outputTokens = outTok) else null
            }
            else -> null
        }
    }

    fun parseAnthropicJsonResponse(jsonBody: String): CustomStreamChunk {
        val root = JSONObject(jsonBody)
        root.optJSONObject("error")?.let { errObj ->
            val msg = errObj.optString("message").ifBlank { errObj.toString() }
            throw IllegalStateException(msg)
        }
        val contentArr = root.optJSONArray("content")
        val text = buildString {
            if (contentArr != null) {
                for (i in 0 until contentArr.length()) {
                    val block = contentArr.optJSONObject(i) ?: continue
                    if (block.optString("type") == "text" || block.has("text")) {
                        append(block.optString("text"))
                    }
                }
            }
        }
        val usage = root.optJSONObject("usage")
        val inTok = usage?.optInt("input_tokens", 0) ?: 0
        val outTok = usage?.optInt("output_tokens", 0) ?: 0
        return CustomStreamChunk(
            textDelta = text,
            promptTokens = inTok,
            outputTokens = outTok,
            totalTokens = inTok + outTok
        )
    }

    fun formatHttpError(statusCode: Int, errorBody: String): String {
        val parsedMessage = try {
            val json = JSONObject(errorBody)
            json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("detail").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        val hint = when (statusCode) {
            401, 403 -> "Authentication failed ($statusCode). Check your API key."
            404 -> "Endpoint or model not found (404). Verify Base URL and Model ID."
            429 -> "Rate limit or quota exceeded (429)."
            else -> "Provider returned HTTP $statusCode."
        }
        return if (!parsedMessage.isNullOrBlank()) {
            "$hint $parsedMessage"
        } else {
            hint
        }
    }
}

class CustomProviderService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun streamPrompt(
        provider: CustomProviderConfig,
        apiKey: String,
        systemInstruction: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        jsonMode: Boolean,
        historyTurns: List<ChatTurn>,
        promptText: String,
        images: List<Bitmap>
    ): Flow<CustomStreamChunk> = callbackFlow {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException("No API key saved on this device for ${provider.name}. Edit the provider to add your key.")
        }
        val validatedBase = CustomProviderProtocolParser.validateHttpsBaseUrl(provider.baseUrl)
            .getOrElse { throw it }
        val protocol = ProviderProtocol.fromId(provider.protocol)
        val endpointUrl = CustomProviderProtocolParser.resolveEndpointUrl(validatedBase, protocol)

        val requestBodyJson = when (protocol) {
            ProviderProtocol.OPENAI_COMPATIBLE -> buildOpenAiRequestJson(
                modelId = provider.modelId,
                systemInstruction = systemInstruction,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                jsonMode = jsonMode,
                historyTurns = historyTurns,
                promptText = promptText,
                images = images,
                stream = true
            )

            ProviderProtocol.ANTHROPIC -> buildAnthropicRequestJson(
                modelId = provider.modelId,
                systemInstruction = systemInstruction,
                temperature = temperature,
                maxOutputTokens = maxOutputTokens,
                jsonMode = jsonMode,
                historyTurns = historyTurns,
                promptText = promptText,
                images = images,
                stream = true
            )
        }

        val request = buildAuthorizedRequest(
            endpointUrl = endpointUrl,
            protocol = protocol,
            apiKey = cleanKey,
            bodyJson = requestBodyJson,
            acceptSse = true
        )

        val call: Call = client.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errText = response.body?.string().orEmpty().take(1500)
                    throw IllegalStateException(
                        CustomProviderProtocolParser.formatHttpError(response.code, errText)
                    )
                }
                val body = response.body ?: throw IllegalStateException("Empty response body from provider.")
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("application/json")) {
                    val raw = body.string()
                    val chunk = when (protocol) {
                        ProviderProtocol.OPENAI_COMPATIBLE -> CustomProviderProtocolParser.parseOpenAiJsonResponse(raw)
                        ProviderProtocol.ANTHROPIC -> CustomProviderProtocolParser.parseAnthropicJsonResponse(raw)
                    }
                    trySend(chunk)
                } else {
                    readSseStream(body.source(), protocol) { chunk ->
                        trySend(chunk)
                    }
                }
                close()
            }
        } catch (t: Throwable) {
            close(t)
        }

        awaitClose {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun testConnection(
        protocol: ProviderProtocol,
        baseUrl: String,
        modelId: String,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter an API key to test."))
            }
            if (modelId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a model ID first."))
            }
            val validatedBase = CustomProviderProtocolParser.validateHttpsBaseUrl(baseUrl)
                .getOrElse { return@withContext Result.failure(it) }
            val endpointUrl = CustomProviderProtocolParser.resolveEndpointUrl(validatedBase, protocol)

            val payload = when (protocol) {
                ProviderProtocol.OPENAI_COMPATIBLE -> buildOpenAiRequestJson(
                    modelId = modelId.trim(),
                    systemInstruction = "",
                    temperature = 0.0,
                    topP = 1.0,
                    maxOutputTokens = 16,
                    jsonMode = false,
                    historyTurns = emptyList(),
                    promptText = "Reply with OK.",
                    images = emptyList(),
                    stream = false
                )

                ProviderProtocol.ANTHROPIC -> buildAnthropicRequestJson(
                    modelId = modelId.trim(),
                    systemInstruction = "",
                    temperature = 0.0,
                    maxOutputTokens = 16,
                    jsonMode = false,
                    historyTurns = emptyList(),
                    promptText = "Reply with OK.",
                    images = emptyList(),
                    stream = false
                )
            }

            val request = buildAuthorizedRequest(
                endpointUrl = endpointUrl,
                protocol = protocol,
                apiKey = cleanKey,
                bodyJson = payload,
                acceptSse = false
            )

            val started = System.currentTimeMillis()
            client.newCall(request).execute().use { response ->
                val elapsedMs = System.currentTimeMillis() - started
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            CustomProviderProtocolParser.formatHttpError(response.code, rawBody.take(1500))
                        )
                    )
                }
                val parsed = when (protocol) {
                    ProviderProtocol.OPENAI_COMPATIBLE -> CustomProviderProtocolParser.parseOpenAiJsonResponse(rawBody)
                    ProviderProtocol.ANTHROPIC -> CustomProviderProtocolParser.parseAnthropicJsonResponse(rawBody)
                }
                val snippet = parsed.textDelta.trim().take(40).ifBlank { "Connected" }
                Result.success("Connected in ${elapsedMs}ms • \"$snippet\"")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildAuthorizedRequest(
        endpointUrl: String,
        protocol: ProviderProtocol,
        apiKey: String,
        bodyJson: String,
        acceptSse: Boolean
    ): Request {
        val builder = Request.Builder()
            .url(endpointUrl)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Accept", if (acceptSse) "text/event-stream" else "application/json")

        when (protocol) {
            ProviderProtocol.OPENAI_COMPATIBLE -> {
                builder.header("Authorization", "Bearer $apiKey")
            }
            ProviderProtocol.ANTHROPIC -> {
                builder.header("x-api-key", apiKey)
                builder.header("anthropic-version", "2023-06-01")
            }
        }
        return builder.build()
    }

    private fun readSseStream(
        source: BufferedSource,
        protocol: ProviderProtocol,
        onChunk: (CustomStreamChunk) -> Unit
    ) {
        var currentEvent: String? = null
        val dataBuffer = StringBuilder()

        fun flushEvent() {
            if (dataBuffer.isEmpty()) {
                currentEvent = null
                return
            }
            val payload = dataBuffer.toString().trim()
            dataBuffer.setLength(0)
            val evt = currentEvent
            currentEvent = null
            if (payload == "[DONE]") return

            val chunk = when (protocol) {
                ProviderProtocol.OPENAI_COMPATIBLE -> CustomProviderProtocolParser.parseOpenAiSseData(payload)
                ProviderProtocol.ANTHROPIC -> CustomProviderProtocolParser.parseAnthropicSseData(evt, payload)
            }
            if (chunk != null) onChunk(chunk)
        }

        while (!source.exhausted()) {
            val line = source.readUtf8Line() ?: break
            when {
                line.isEmpty() -> flushEvent()
                line.startsWith(":") -> Unit // SSE comment / keep-alive
                line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                line.startsWith("data:") -> {
                    val dataLine = line.removePrefix("data:").trimStart()
                    if (dataLine == "[DONE]") {
                        flushEvent()
                        return
                    }
                    if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                    dataBuffer.append(dataLine)
                }
            }
        }
        flushEvent()
    }

    private fun buildOpenAiRequestJson(
        modelId: String,
        systemInstruction: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        jsonMode: Boolean,
        historyTurns: List<ChatTurn>,
        promptText: String,
        images: List<Bitmap>,
        stream: Boolean
    ): String {
        val messages = JSONArray()
        val trimmedSystem = systemInstruction.trim()
        val effectiveSystem = if (jsonMode && !trimmedSystem.contains("json", ignoreCase = true)) {
            listOf(
                trimmedSystem,
                "Respond with a valid JSON object matching { summary, keyPoints, actionItems, confidence }."
            ).filter { it.isNotBlank() }.joinToString("\n\n")
        } else {
            trimmedSystem
        }

        if (effectiveSystem.isNotBlank()) {
            messages.put(
                JSONObject()
                    .put("role", "system")
                    .put("content", effectiveSystem)
            )
        }

        for (turn in historyTurns) {
            if (turn.text.isBlank() && turn.images.isEmpty()) continue
            val role = if (turn.role == "model") "assistant" else "user"
            messages.put(
                JSONObject()
                    .put("role", role)
                    .put("content", buildOpenAiTurnContent(turn.text, turn.images))
            )
        }

        val effectivePrompt = promptText.ifBlank {
            if (images.isNotEmpty()) "Describe and analyze the attached image(s)." else ""
        }
        messages.put(
            JSONObject()
                .put("role", "user")
                .put("content", buildOpenAiTurnContent(effectivePrompt, images))
        )

        val root = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("temperature", temperature.coerceIn(0.0, 2.0))
            .put("top_p", topP.coerceIn(0.05, 1.0))
            .put("max_tokens", maxOutputTokens.coerceIn(1, 8192))
            .put("stream", stream)

        if (stream) {
            root.put("stream_options", JSONObject().put("include_usage", true))
        }
        if (jsonMode) {
            root.put("response_format", JSONObject().put("type", "json_object"))
        }
        return root.toString()
    }

    private fun buildOpenAiTurnContent(text: String, images: List<Bitmap>): Any {
        if (images.isEmpty()) return text
        val contentArr = JSONArray()
        if (text.isNotBlank()) {
            contentArr.put(
                JSONObject()
                    .put("type", "text")
                    .put("text", text)
            )
        }
        for (bmp in images) {
            val base64 = encodeBitmapJpegBase64(bmp)
            contentArr.put(
                JSONObject()
                    .put("type", "image_url")
                    .put(
                        "image_url",
                        JSONObject().put("url", "data:image/jpeg;base64,$base64")
                    )
            )
        }
        return contentArr
    }

    private fun buildAnthropicRequestJson(
        modelId: String,
        systemInstruction: String,
        temperature: Double,
        maxOutputTokens: Int,
        jsonMode: Boolean,
        historyTurns: List<ChatTurn>,
        promptText: String,
        images: List<Bitmap>,
        stream: Boolean
    ): String {
        val messages = JSONArray()
        for (turn in historyTurns) {
            if (turn.text.isBlank() && turn.images.isEmpty()) continue
            val role = if (turn.role == "model") "assistant" else "user"
            messages.put(
                JSONObject()
                    .put("role", role)
                    .put("content", buildAnthropicTurnContent(turn.text, turn.images))
            )
        }

        val effectivePrompt = promptText.ifBlank {
            if (images.isNotEmpty()) "Describe and analyze the attached image(s)." else ""
        }
        messages.put(
            JSONObject()
                .put("role", "user")
                .put("content", buildAnthropicTurnContent(effectivePrompt, images))
        )

        val root = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("max_tokens", maxOutputTokens.coerceIn(1, 8192))
            .put("temperature", temperature.coerceIn(0.0, 1.0))
            .put("stream", stream)

        val trimmedSystem = systemInstruction.trim()
        val effectiveSystem = if (jsonMode) {
            listOf(
                trimmedSystem,
                "Respond ONLY with valid JSON matching { summary, keyPoints, actionItems, confidence }."
            ).filter { it.isNotBlank() }.joinToString("\n\n")
        } else {
            trimmedSystem
        }
        if (effectiveSystem.isNotBlank()) {
            root.put("system", effectiveSystem)
        }
        return root.toString()
    }

    private fun buildAnthropicTurnContent(text: String, images: List<Bitmap>): Any {
        if (images.isEmpty()) return text
        val arr = JSONArray()
        for (bmp in images) {
            val base64 = encodeBitmapJpegBase64(bmp)
            arr.put(
                JSONObject()
                    .put("type", "image")
                    .put(
                        "source",
                        JSONObject()
                            .put("type", "base64")
                            .put("media_type", "image/jpeg")
                            .put("data", base64)
                    )
            )
        }
        if (text.isNotBlank()) {
            arr.put(
                JSONObject()
                    .put("type", "text")
                    .put("text", text)
            )
        }
        return arr
    }

    private fun encodeBitmapJpegBase64(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

package com.example.data

import android.graphics.Bitmap
import com.example.model.ChatTurn
import com.example.model.GeminiModel
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.flow.Flow

class GeminiService {

    private val structuredOutputSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "Direct answer or summary of the response"),
                "keyPoints" to Schema.array(
                    items = Schema.string(),
                    description = "Key observations, steps, or extracted items"
                ),
                "actionItems" to Schema.array(
                    items = Schema.string(),
                    description = "Recommended next actions or follow-ups"
                ),
                "confidence" to Schema.enumeration(
                    values = listOf("high", "medium", "low"),
                    description = "Confidence level of the output"
                )
            )
        )
    }

    private fun buildGenerativeModel(
        model: GeminiModel,
        systemInstruction: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        jsonMode: Boolean
    ): GenerativeModel {
        val config = generationConfig {
            this.temperature = temperature.toFloat().coerceIn(0f, 2f)
            this.topP = topP.toFloat().coerceIn(0.05f, 1f)
            this.maxOutputTokens = maxOutputTokens.coerceIn(128, 8192)
            if (jsonMode) {
                responseMimeType = "application/json"
                responseSchema = structuredOutputSchema
            }
        }

        val trimmedSystem = systemInstruction.trim()
        return if (trimmedSystem.isNotBlank()) {
            Firebase.ai.generativeModel(
                modelName = model.id,
                generationConfig = config,
                systemInstruction = content { text(trimmedSystem) }
            )
        } else {
            Firebase.ai.generativeModel(
                modelName = model.id,
                generationConfig = config
            )
        }
    }

    fun streamPrompt(
        model: GeminiModel,
        systemInstruction: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        jsonMode: Boolean,
        historyTurns: List<ChatTurn>,
        promptText: String,
        images: List<Bitmap>
    ): Flow<GenerateContentResponse> {
        val generativeModel = buildGenerativeModel(
            model = model,
            systemInstruction = systemInstruction,
            temperature = temperature,
            topP = topP,
            maxOutputTokens = maxOutputTokens,
            jsonMode = jsonMode
        )

        val userContent: Content = content("user") {
            images.forEach { bitmap ->
                image(bitmap)
            }
            if (promptText.isNotBlank()) {
                text(promptText)
            } else if (images.isNotEmpty()) {
                text("Describe and analyze the attached image(s).")
            }
        }

        val validHistory = historyTurns
            .filter { it.text.isNotBlank() || it.images.isNotEmpty() }
            .map { turn ->
                content(role = if (turn.role == "model") "model" else "user") {
                    turn.images.forEach { bmp -> image(bmp) }
                    if (turn.text.isNotBlank()) text(turn.text)
                }
            }

        return if (validHistory.isEmpty()) {
            generativeModel.generateContentStream(userContent)
        } else {
            val chat = generativeModel.startChat(history = validHistory)
            chat.sendMessageStream(userContent)
        }
    }

    suspend fun countTokens(
        model: GeminiModel,
        systemInstruction: String,
        historyTurns: List<ChatTurn>,
        promptText: String,
        images: List<Bitmap>
    ): Int {
        val trimmedSystem = systemInstruction.trim()
        val validHistory = historyTurns
            .filter { it.text.isNotBlank() || it.images.isNotEmpty() }
            .map { turn ->
                content(role = if (turn.role == "model") "model" else "user") {
                    turn.images.forEach { bmp -> image(bmp) }
                    if (turn.text.isNotBlank()) text(turn.text)
                }
            }

        val hasDraft = promptText.isNotBlank() || images.isNotEmpty()
        if (validHistory.isEmpty() && !hasDraft) {
            if (trimmedSystem.isBlank()) return 0
            val plainModel = Firebase.ai.generativeModel(modelName = model.id)
            return plainModel.countTokens(trimmedSystem).totalTokens
        }

        val contents = buildList {
            addAll(validHistory)
            if (hasDraft) {
                add(
                    content("user") {
                        images.forEach { bitmap -> image(bitmap) }
                        if (promptText.isNotBlank()) text(promptText)
                    }
                )
            }
        }

        val generativeModel = if (trimmedSystem.isNotBlank()) {
            Firebase.ai.generativeModel(
                modelName = model.id,
                systemInstruction = content { text(trimmedSystem) }
            )
        } else {
            Firebase.ai.generativeModel(modelName = model.id)
        }

        return generativeModel.countTokens(contents).totalTokens
    }
}

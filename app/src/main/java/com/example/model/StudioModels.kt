package com.example.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GeminiModel(
    val id: String,
    val displayName: String,
    val shortName: String,
    val badge: String,
    val description: String,
    val requiresBilling: Boolean,
    val contextWindowTokens: Int = 1_048_576
) {
    FLASH_3_8(
        id = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        badge = "Default",
        description = "Frontier-class speed & reasoning for multimodal prompts, code, and structured JSON.",
        requiresBilling = false,
        contextWindowTokens = 1_048_576
    ),
    FLASH_LITE_3_5(
        id = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        shortName = "3.5 Flash-Lite",
        badge = "Ultra Fast",
        description = "Ultra-low latency model optimized for rapid prompt iteration and concise tasks.",
        requiresBilling = false,
        contextWindowTokens = 1_048_576
    ),
    ARGON_4(
        id = "gemini-4-argon",
        displayName = "Gemini 4 Argon",
        shortName = "4 Argon",
        badge = "Pro • Billing",
        description = "Flagship reasoning engine for complex STEM, system architecture, and deep analysis.",
        requiresBilling = true,
        contextWindowTokens = 1_048_576
    );

    companion object {
        fun fromIdOrNull(id: String): GeminiModel? =
            entries.firstOrNull { it.id == id }

        fun fromId(id: String): GeminiModel =
            fromIdOrNull(id) ?: FLASH_3_8
    }
}

enum class ProviderProtocol(
    val id: String,
    val displayName: String,
    val endpointHint: String
) {
    OPENAI_COMPATIBLE(
        id = "OPENAI_COMPATIBLE",
        displayName = "OpenAI-Compatible",
        endpointHint = "Uses /chat/completions with Bearer auth (OpenAI, OpenRouter, Groq, DeepSeek, Mistral, Together)."
    ),
    ANTHROPIC(
        id = "ANTHROPIC",
        displayName = "Anthropic Messages",
        endpointHint = "Uses /v1/messages with x-api-key header (Claude models)."
    );

    companion object {
        fun fromId(id: String): ProviderProtocol =
            entries.firstOrNull { it.id == id } ?: OPENAI_COMPATIBLE
    }
}

data class CustomProviderPreset(
    val id: String,
    val label: String,
    val defaultName: String,
    val protocol: ProviderProtocol,
    val baseUrl: String,
    val defaultModelId: String
)

val BuiltInCustomProviderPresets = listOf(
    CustomProviderPreset(
        id = "openai",
        label = "OpenAI",
        defaultName = "OpenAI GPT-4o Mini",
        protocol = ProviderProtocol.OPENAI_COMPATIBLE,
        baseUrl = "https://api.openai.com/v1",
        defaultModelId = "gpt-4o-mini"
    ),
    CustomProviderPreset(
        id = "openrouter",
        label = "OpenRouter",
        defaultName = "OpenRouter",
        protocol = ProviderProtocol.OPENAI_COMPATIBLE,
        baseUrl = "https://openrouter.ai/api/v1",
        defaultModelId = "openai/gpt-4o-mini"
    ),
    CustomProviderPreset(
        id = "groq",
        label = "Groq",
        defaultName = "Groq Llama 3.3",
        protocol = ProviderProtocol.OPENAI_COMPATIBLE,
        baseUrl = "https://api.groq.com/openai/v1",
        defaultModelId = "llama-3.3-70b-versatile"
    ),
    CustomProviderPreset(
        id = "anthropic",
        label = "Anthropic",
        defaultName = "Claude Sonnet",
        protocol = ProviderProtocol.ANTHROPIC,
        baseUrl = "https://api.anthropic.com/v1",
        defaultModelId = "claude-3-7-sonnet-latest"
    ),
    CustomProviderPreset(
        id = "custom",
        label = "Custom",
        defaultName = "Custom Endpoint",
        protocol = ProviderProtocol.OPENAI_COMPATIBLE,
        baseUrl = "https://",
        defaultModelId = ""
    )
)

@Keep
@IgnoreExtraProperties
data class CustomProviderConfig(
    @DocumentId val id: String = "",
    val name: String = "",
    val protocol: String = ProviderProtocol.OPENAI_COMPATIBLE.id,
    val baseUrl: String = "",
    val modelId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface ModelTarget {
    val modelId: String
    val displayName: String
    val shortName: String
    val providerBadge: String
    val contextWindowTokens: Int
    val isCustom: Boolean
    val customProviderId: String?

    data class BuiltInGemini(val model: GeminiModel) : ModelTarget {
        override val modelId: String get() = model.id
        override val displayName: String get() = model.displayName
        override val shortName: String get() = model.shortName
        override val providerBadge: String get() = "Firebase AI"
        override val contextWindowTokens: Int get() = model.contextWindowTokens
        override val isCustom: Boolean get() = false
        override val customProviderId: String? get() = null
    }

    data class CustomProvider(val config: CustomProviderConfig) : ModelTarget {
        override val modelId: String get() = config.modelId
        override val displayName: String get() = config.name.ifBlank { config.modelId }
        override val shortName: String
            get() {
                val base = config.name.ifBlank { config.modelId }
                return if (base.length <= 20) base else base.take(18) + "…"
            }
        override val providerBadge: String
            get() = when (ProviderProtocol.fromId(config.protocol)) {
                ProviderProtocol.OPENAI_COMPATIBLE -> "Custom • OpenAI"
                ProviderProtocol.ANTHROPIC -> "Custom • Anthropic"
            }
        override val contextWindowTokens: Int get() = 128_000
        override val isCustom: Boolean get() = true
        override val customProviderId: String get() = config.id
    }

    companion object {
        fun resolve(
            modelId: String,
            customProviders: List<CustomProviderConfig> = emptyList(),
            preferredCustomProviderId: String? = null
        ): ModelTarget {
            if (!preferredCustomProviderId.isNullOrBlank()) {
                customProviders.firstOrNull { it.id == preferredCustomProviderId }?.let {
                    return CustomProvider(it)
                }
            }
            GeminiModel.fromIdOrNull(modelId)?.let { return BuiltInGemini(it) }
            customProviders.firstOrNull { it.modelId == modelId }?.let {
                return CustomProvider(it)
            }
            return BuiltInGemini(GeminiModel.FLASH_3_8)
        }
    }
}

fun resolveModelShortLabel(
    modelId: String,
    customProviders: List<CustomProviderConfig> = emptyList()
): String {
    GeminiModel.fromIdOrNull(modelId)?.let { return it.shortName }
    customProviders.firstOrNull { it.modelId == modelId }?.let {
        return it.name.ifBlank { it.modelId }
    }
    return modelId.substringAfterLast('/').ifBlank { GeminiModel.FLASH_3_8.shortName }
}

enum class PromptCategory(val label: String) {
    GENERAL("General"),
    CODING("Coding"),
    VISION("Vision"),
    WRITING("Writing"),
    DATA("Data");

    companion object {
        fun fromLabel(label: String): PromptCategory =
            entries.firstOrNull { it.label == label } ?: GENERAL
    }
}

enum class ProjectColorTag(val label: String, val accentHex: Long) {
    COBALT("Cobalt", 0xFF2563EB),
    CYAN("Cyan", 0xFF06B6D4),
    AMBER("Amber", 0xFFF59E0B),
    EMERALD("Emerald", 0xFF10B981),
    VIOLET("Violet", 0xFF7C3AED);

    companion object {
        fun fromLabel(label: String): ProjectColorTag =
            entries.firstOrNull { it.label == label } ?: COBALT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val defaultModel: String = GeminiModel.FLASH_3_8.id,
    val defaultTemperature: Double = 0.7,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val colorTag: String = ProjectColorTag.COBALT.label,
    val defaultModelId: String = GeminiModel.FLASH_3_8.id,
    val defaultTemperature: Double = 0.7,
    val starred: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedPrompt(
    @DocumentId val id: String = "",
    val title: String = "",
    val projectId: String = "",
    val chainOrder: Long = 0L,
    val promptText: String = "",
    val systemInstruction: String = "",
    val modelId: String = GeminiModel.FLASH_3_8.id,
    val temperature: Double = 0.7,
    val topP: Double = 0.95,
    val maxOutputTokens: Long = 2048L,
    val jsonMode: Boolean = false,
    val starred: Boolean = false,
    val category: String = PromptCategory.GENERAL.label,
    val lastResponsePreview: String = "",
    val turnCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedMessage(
    @DocumentId val id: String = "",
    val role: String = "user",
    val text: String = "",
    val modelId: String = "",
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ModelRunHistory(
    @DocumentId val id: String = "",
    val modelId: String = GeminiModel.FLASH_3_8.id,
    val sourceMode: String = "Studio",
    val promptPreview: String = "",
    val responsePreview: String = "",
    val systemInstruction: String = "",
    val temperature: Double = 0.7,
    val topP: Double = 0.95,
    val maxOutputTokens: Long = 2048L,
    val jsonMode: Boolean = false,
    val promptTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val latencyMs: Long = 0L,
    val status: String = "success",
    val projectId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class TokenCounterState(
    val draftInputTokens: Int = 0,
    val isCountingDraft: Boolean = false,
    val isDraftExact: Boolean = false,
    val sessionPromptTokens: Int = 0,
    val sessionOutputTokens: Int = 0,
    val sessionTotalTokens: Int = 0
)

data class AttachedImage(
    val id: String,
    val bitmap: Bitmap,
    val label: String
)

data class ChatTurn(
    val id: String,
    val role: String,
    val text: String,
    val modelId: String = "",
    val images: List<Bitmap> = emptyList(),
    val streaming: Boolean = false,
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val totalTokens: Int = 0
)

data class CompareSlotState(
    val target: ModelTarget,
    val outputText: String = "",
    val streaming: Boolean = false,
    val elapsedMs: Long = 0L,
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val totalTokens: Int = 0,
    val errorMessage: String? = null
)

data class CompareUiState(
    val slotA: CompareSlotState = CompareSlotState(target = ModelTarget.BuiltInGemini(GeminiModel.FLASH_3_8)),
    val slotB: CompareSlotState = CompareSlotState(target = ModelTarget.BuiltInGemini(GeminiModel.FLASH_LITE_3_5)),
    val promptInput: String = "",
    val lastSubmittedPrompt: String = "",
    val systemInstruction: String = "",
    val temperature: Double = 0.7,
    val topP: Double = 0.95,
    val maxOutputTokens: Int = 2048,
    val attachedImages: List<AttachedImage> = emptyList(),
    val sideBySideLayout: Boolean = true,
    val draftInputTokens: Int = 0,
    val isCountingDraft: Boolean = false,
    val isDraftExact: Boolean = false
)

data class PromptTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: PromptCategory,
    val model: GeminiModel,
    val temperature: Double,
    val jsonMode: Boolean,
    val systemInstruction: String,
    val starterPrompt: String
)

val BuiltInPromptTemplates = listOf(
    PromptTemplate(
        id = "compose_architect",
        title = "Jetpack Compose Reviewer",
        subtitle = "Spot state hoisting bugs, recomposition traps, and Material 3 spacing issues.",
        category = PromptCategory.CODING,
        model = GeminiModel.FLASH_3_8,
        temperature = 0.3,
        jsonMode = false,
        systemInstruction = "You are a principal Android engineer specializing in Jetpack Compose, Material 3, and Kotlin Coroutines. Give concise, actionable code feedback with improved Kotlin snippets.",
        starterPrompt = "Review how I should structure state hoisting and StateFlow collection for a screen with search filtering and an async save button."
    ),
    PromptTemplate(
        id = "json_extractor",
        title = "Structured JSON Extractor",
        subtitle = "Convert messy notes or transcripts into clean schema-enforced JSON.",
        category = PromptCategory.DATA,
        model = GeminiModel.FLASH_3_8,
        temperature = 0.1,
        jsonMode = true,
        systemInstruction = "Extract structured insights strictly adhering to the configured JSON schema.",
        starterPrompt = "Extract action items, summary, and confidence from: 'Launch beta on Friday, migrate auth keys by Wednesday, QA team needs test builds tomorrow.'"
    ),
    PromptTemplate(
        id = "vision_inspector",
        title = "UI & Diagram Vision Inspector",
        subtitle = "Attach a screenshot, sketch, or photo for detailed multimodal critique.",
        category = PromptCategory.VISION,
        model = GeminiModel.FLASH_3_8,
        temperature = 0.5,
        jsonMode = false,
        systemInstruction = "You are a sharp visual product designer and technical analyst. Inspect attached images carefully for hierarchy, clarity, accessibility, and key details.",
        starterPrompt = "Analyze the attached image and list 5 concrete improvements or key observations."
    ),
    PromptTemplate(
        id = "socratic_tutor",
        title = "Socratic Systems Tutor",
        subtitle = "Learn complex topics step by step with targeted questions.",
        category = PromptCategory.GENERAL,
        model = GeminiModel.FLASH_LITE_3_5,
        temperature = 0.8,
        jsonMode = false,
        systemInstruction = "Teach using the Socratic method. Explain concepts clearly in 2-3 sentences, then ask one focused check-for-understanding question.",
        starterPrompt = "Teach me how Kotlin structured concurrency and SupervisorJob prevent cascading failures."
    ),
    PromptTemplate(
        id = "release_notes",
        title = "Changelog & Release Polish",
        subtitle = "Turn raw commit bullets into crisp user-facing release notes.",
        category = PromptCategory.WRITING,
        model = GeminiModel.FLASH_LITE_3_5,
        temperature = 0.6,
        jsonMode = false,
        systemInstruction = "Write crisp, jargon-free release notes grouped into Highlights, Improvements, and Fixes. Keep each bullet under 15 words.",
        starterPrompt = "Turn these commits into Play Store release notes: fixed crash on rotation, added streaming responses, reduced cold start 25%, added dark mode."
    )
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface InferenceState {
    data object Idle : InferenceState
    data object Loading : InferenceState
    data class Streaming(val partialText: String) : InferenceState
    data class Error(val message: String) : InferenceState
}

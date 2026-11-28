package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CustomApiKeyVault
import com.example.data.CustomProviderService
import com.example.data.GeminiService
import com.example.data.StudioRepository
import com.example.model.AttachedImage
import com.example.model.ChatTurn
import com.example.model.CompareSlotState
import com.example.model.CompareUiState
import com.example.model.CustomProviderConfig
import com.example.model.GeminiModel
import com.example.model.InferenceState
import com.example.model.ModelRunHistory
import com.example.model.ModelTarget
import com.example.model.ProjectColorTag
import com.example.model.PromptCategory
import com.example.model.PromptTemplate
import com.example.model.ProviderProtocol
import com.example.model.SavedPrompt
import com.example.model.StudioProject
import com.example.model.TokenCounterState
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class WorkbenchUiState(
    val activePromptId: String? = null,
    val activeProjectId: String = "",
    val activeChainOrder: Long = 0L,
    val activePromptTitle: String = "Untitled Prompt",
    val activePromptStarred: Boolean = false,
    val selectedTarget: ModelTarget = ModelTarget.BuiltInGemini(GeminiModel.FLASH_3_8),
    val systemInstruction: String = "",
    val temperature: Double = 0.7,
    val topP: Double = 0.95,
    val maxOutputTokens: Int = 2048,
    val jsonMode: Boolean = false,
    val category: PromptCategory = PromptCategory.GENERAL,
    val composerInput: String = "",
    val attachedImages: List<AttachedImage> = emptyList(),
    val turns: List<ChatTurn> = emptyList(),
    val inferenceState: InferenceState = InferenceState.Idle,
    val tokenCounter: TokenCounterState = TokenCounterState(),
    val isSaving: Boolean = false,
    val isLoadingSession: Boolean = false
)

sealed interface ProviderTestState {
    data object Idle : ProviderTestState
    data object Testing : ProviderTestState
    data class Success(val message: String) : ProviderTestState
    data class Error(val message: String) : ProviderTestState
}

class StudioViewModel(
    private val repository: StudioRepository,
    private val geminiService: GeminiService,
    private val customProviderService: CustomProviderService,
    private val apiKeyVault: CustomApiKeyVault,
    private val currentUserId: String,
    initialDisplayName: String
) : ViewModel() {

    private val _workbench = MutableStateFlow(WorkbenchUiState())
    val workbench: StateFlow<WorkbenchUiState> = _workbench.asStateFlow()

    private val _compareState = MutableStateFlow(CompareUiState())
    val compareState: StateFlow<CompareUiState> = _compareState.asStateFlow()

    private val _savedKeyProviderIds = MutableStateFlow(apiKeyVault.configuredProviderIds())
    val savedKeyProviderIds: StateFlow<Set<String>> = _savedKeyProviderIds.asStateFlow()

    private val _providerTestState = MutableStateFlow<ProviderTestState>(ProviderTestState.Idle)
    val providerTestState: StateFlow<ProviderTestState> = _providerTestState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var activeInferenceJob: Job? = null
    private var compareJobA: Job? = null
    private var compareJobB: Job? = null
    private var workbenchTokenCountJob: Job? = null
    private var compareTokenCountJob: Job? = null
    private var defaultsAppliedFromProfile = false

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing user profile", firestoreError ?: error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val customProviders: StateFlow<List<CustomProviderConfig>> =
        repository.observeCustomProviders(currentUserId)
            .map { list ->
                list.sortedByDescending {
                    it.updatedAt ?: it.createdAt ?: Timestamp(0, 0)
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing custom providers", firestoreError ?: error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val projects: StateFlow<UiState<List<StudioProject>>> = repository.observeProjects(currentUserId)
        .map<List<StudioProject>, UiState<List<StudioProject>>> { list ->
            val sorted = list.sortedWith(
                compareByDescending<StudioProject> { it.starred }
                    .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            )
            UiState.Success(sorted)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing projects", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load projects"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val savedPrompts: StateFlow<UiState<List<SavedPrompt>>> = repository.observeSavedPrompts(currentUserId)
        .map<List<SavedPrompt>, UiState<List<SavedPrompt>>> { list ->
            val sorted = list.sortedByDescending {
                it.updatedAt ?: it.createdAt ?: Timestamp(0, 0)
            }
            UiState.Success(sorted)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing saved prompts", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load saved prompts"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val modelRunHistory: StateFlow<UiState<List<ModelRunHistory>>> = repository.observeModelRunHistory(currentUserId)
        .map<List<ModelRunHistory>, UiState<List<ModelRunHistory>>> { list ->
            val sorted = list.sortedByDescending {
                it.createdAt ?: Timestamp(0, 0)
            }
            UiState.Success(sorted)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing model run history", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load model history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName)
        }
        viewModelScope.launch {
            userProfile.collect { profile ->
                if (profile != null && !defaultsAppliedFromProfile && _workbench.value.turns.isEmpty() && _workbench.value.activePromptId == null) {
                    defaultsAppliedFromProfile = true
                    _workbench.update {
                        it.copy(
                            selectedTarget = ModelTarget.BuiltInGemini(GeminiModel.fromId(profile.defaultModel)),
                            temperature = profile.defaultTemperature.coerceIn(0.0, 2.0)
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            customProviders.collect { providers ->
                val byId = providers.associateBy { it.id }
                _workbench.update { state ->
                    val current = state.selectedTarget
                    if (current is ModelTarget.CustomProvider) {
                        val updated = byId[current.config.id]
                        if (updated != null && updated != current.config) {
                            state.copy(selectedTarget = ModelTarget.CustomProvider(updated))
                        } else {
                            state
                        }
                    } else {
                        state
                    }
                }
                _compareState.update { state ->
                    val slotATarget = (state.slotA.target as? ModelTarget.CustomProvider)?.let { custom ->
                        byId[custom.config.id]?.let { ModelTarget.CustomProvider(it) } ?: state.slotA.target
                    } ?: state.slotA.target
                    val slotBTarget = (state.slotB.target as? ModelTarget.CustomProvider)?.let { custom ->
                        byId[custom.config.id]?.let { ModelTarget.CustomProvider(it) } ?: state.slotB.target
                    } ?: state.slotB.target
                    state.copy(
                        slotA = state.slotA.copy(target = slotATarget),
                        slotB = state.slotB.copy(target = slotBTarget)
                    )
                }
            }
        }
    }

    // --- Custom Provider Management ---

    fun clearProviderTestState() {
        _providerTestState.value = ProviderTestState.Idle
    }

    fun testCustomProvider(
        existingProviderId: String?,
        protocol: ProviderProtocol,
        baseUrl: String,
        modelId: String,
        apiKeyInput: String
    ) {
        val resolvedKey = apiKeyInput.trim().ifBlank {
            existingProviderId?.let { apiKeyVault.getKey(it) }.orEmpty()
        }
        _providerTestState.value = ProviderTestState.Testing
        viewModelScope.launch {
            val result = customProviderService.testConnection(
                protocol = protocol,
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = resolvedKey
            )
            result.onSuccess { msg ->
                _providerTestState.value = ProviderTestState.Success(msg)
            }.onFailure { err ->
                _providerTestState.value = ProviderTestState.Error(
                    err.localizedMessage ?: "Connection test failed."
                )
            }
        }
    }

    fun saveCustomProvider(
        existingProviderId: String?,
        name: String,
        protocol: ProviderProtocol,
        baseUrl: String,
        modelId: String,
        apiKeyInput: String,
        onSaved: (CustomProviderConfig) -> Unit = {}
    ) {
        val cleanKey = apiKeyInput.trim()
        val hasExistingKey = !existingProviderId.isNullOrBlank() && apiKeyVault.hasKey(existingProviderId)
        if (cleanKey.isBlank() && !hasExistingKey) {
            _snackbarMessage.value = "Enter an API key for this custom provider."
            return
        }

        viewModelScope.launch {
            val result = repository.saveCustomProvider(
                userId = currentUserId,
                existingProviderId = existingProviderId,
                name = name,
                protocol = protocol,
                baseUrl = baseUrl,
                modelId = modelId
            )
            result.onSuccess { savedId ->
                if (cleanKey.isNotBlank()) {
                    apiKeyVault.saveKey(savedId, cleanKey)
                    _savedKeyProviderIds.value = apiKeyVault.configuredProviderIds()
                }
                val savedConfig = CustomProviderConfig(
                    id = savedId,
                    name = name.trim().ifBlank { modelId.trim() }.take(60),
                    protocol = protocol.id,
                    baseUrl = baseUrl.trim().trimEnd('/'),
                    modelId = modelId.trim().take(128)
                )
                onSaved(savedConfig)
                _snackbarMessage.value = if (existingProviderId.isNullOrBlank()) {
                    "Custom provider added (API key encrypted on device)"
                } else {
                    "Custom provider updated"
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save custom provider."
            }
        }
    }

    fun deleteCustomProvider(providerId: String) {
        viewModelScope.launch {
            val result = repository.deleteCustomProvider(currentUserId, providerId)
            result.onSuccess {
                apiKeyVault.deleteKey(providerId)
                _savedKeyProviderIds.value = apiKeyVault.configuredProviderIds()
                val fallbackTarget = ModelTarget.BuiltInGemini(GeminiModel.FLASH_3_8)
                if (_workbench.value.selectedTarget.customProviderId == providerId) {
                    _workbench.update { it.copy(selectedTarget = fallbackTarget) }
                    scheduleWorkbenchTokenCount()
                }
                _compareState.update { state ->
                    state.copy(
                        slotA = if (state.slotA.target.customProviderId == providerId) {
                            state.slotA.copy(target = fallbackTarget)
                        } else {
                            state.slotA
                        },
                        slotB = if (state.slotB.target.customProviderId == providerId) {
                            state.slotB.copy(target = ModelTarget.BuiltInGemini(GeminiModel.FLASH_LITE_3_5))
                        } else {
                            state.slotB
                        }
                    )
                }
                _snackbarMessage.value = "Custom provider removed"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to remove custom provider."
            }
        }
    }

    // --- Workbench Actions ---

    fun updateComposerInput(text: String) {
        _workbench.update { it.copy(composerInput = text) }
        scheduleWorkbenchTokenCount()
    }

    fun selectTarget(target: ModelTarget) {
        _workbench.update { it.copy(selectedTarget = target) }
        scheduleWorkbenchTokenCount()
    }

    fun updateSystemInstruction(instruction: String) {
        _workbench.update { it.copy(systemInstruction = instruction.take(4000)) }
        scheduleWorkbenchTokenCount()
    }

    fun updateParameters(
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        jsonMode: Boolean
    ) {
        _workbench.update {
            it.copy(
                temperature = temperature.coerceIn(0.0, 2.0),
                topP = topP.coerceIn(0.05, 1.0),
                maxOutputTokens = maxOutputTokens.coerceIn(128, 8192),
                jsonMode = jsonMode
            )
        }
    }

    fun resetParametersToDefaults() {
        val profile = userProfile.value
        _workbench.update {
            it.copy(
                selectedTarget = ModelTarget.BuiltInGemini(
                    profile?.let { p -> GeminiModel.fromId(p.defaultModel) } ?: GeminiModel.FLASH_3_8
                ),
                temperature = profile?.defaultTemperature?.coerceIn(0.0, 2.0) ?: 0.7,
                topP = 0.95,
                maxOutputTokens = 2048,
                jsonMode = false
            )
        }
        scheduleWorkbenchTokenCount()
    }

    fun attachImagesFromUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val loaded = decodeImageUris(context, uris)
            if (loaded.isEmpty()) {
                _snackbarMessage.value = "Could not load selected image."
                return@launch
            }
            _workbench.update { state ->
                state.copy(attachedImages = (state.attachedImages + loaded).take(3))
            }
            scheduleWorkbenchTokenCount()
        }
    }

    fun removeAttachedImage(imageId: String) {
        _workbench.update { state ->
            state.copy(attachedImages = state.attachedImages.filterNot { it.id == imageId })
        }
        scheduleWorkbenchTokenCount()
    }

    fun refreshWorkbenchTokenCount() {
        scheduleWorkbenchTokenCount(immediate = true)
    }

    private fun estimateTokens(
        systemInstruction: String,
        historyTurns: List<ChatTurn>,
        draftText: String,
        imageCount: Int
    ): Int {
        var totalChars = systemInstruction.trim().length + draftText.trim().length
        var totalImages = imageCount
        for (turn in historyTurns) {
            totalChars += turn.text.length
            totalImages += turn.images.size
        }
        val textTokens = if (totalChars == 0) 0 else ((totalChars + 3) / 4).coerceAtLeast(1)
        return textTokens + (totalImages * 258)
    }

    private fun scheduleWorkbenchTokenCount(immediate: Boolean = false) {
        val snap = _workbench.value
        val estimated = estimateTokens(
            systemInstruction = snap.systemInstruction,
            historyTurns = snap.turns,
            draftText = snap.composerInput,
            imageCount = snap.attachedImages.size
        )
        val builtInModel = (snap.selectedTarget as? ModelTarget.BuiltInGemini)?.model
        if (builtInModel == null) {
            workbenchTokenCountJob?.cancel()
            _workbench.update { state ->
                state.copy(
                    tokenCounter = state.tokenCounter.copy(
                        draftInputTokens = estimated,
                        isCountingDraft = false,
                        isDraftExact = false
                    )
                )
            }
            return
        }

        _workbench.update { state ->
            state.copy(
                tokenCounter = state.tokenCounter.copy(
                    draftInputTokens = estimated,
                    isCountingDraft = estimated > 0,
                    isDraftExact = estimated == 0
                )
            )
        }
        workbenchTokenCountJob?.cancel()
        if (estimated == 0) return

        workbenchTokenCountJob = viewModelScope.launch {
            if (!immediate) delay(450L)
            val latest = _workbench.value
            val latestGemini = (latest.selectedTarget as? ModelTarget.BuiltInGemini)?.model ?: return@launch
            try {
                val exact = withTimeout(10_000L) {
                    geminiService.countTokens(
                        model = latestGemini,
                        systemInstruction = latest.systemInstruction,
                        historyTurns = latest.turns,
                        promptText = latest.composerInput,
                        images = latest.attachedImages.map { it.bitmap }
                    )
                }
                _workbench.update { state ->
                    state.copy(
                        tokenCounter = state.tokenCounter.copy(
                            draftInputTokens = exact,
                            isCountingDraft = false,
                            isDraftExact = true
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "countTokens fallback to local estimate", e)
                _workbench.update { state ->
                    state.copy(
                        tokenCounter = state.tokenCounter.copy(
                            isCountingDraft = false,
                            isDraftExact = false
                        )
                    )
                }
            }
        }
    }

    fun sendPrompt(overridePrompt: String? = null) {
        val snapshot = _workbench.value
        if (snapshot.inferenceState is InferenceState.Loading || snapshot.inferenceState is InferenceState.Streaming) {
            return
        }

        val promptText = (overridePrompt ?: snapshot.composerInput).trim()
        val images = snapshot.attachedImages.map { it.bitmap }
        if (promptText.isBlank() && images.isEmpty()) return

        val target = snapshot.selectedTarget
        if (target is ModelTarget.CustomProvider) {
            val savedKey = apiKeyVault.getKey(target.config.id)
            if (savedKey.isNullOrBlank()) {
                _workbench.update {
                    it.copy(
                        inferenceState = InferenceState.Error(
                            "No API key saved on this device for ${target.displayName}. Open the model picker or Account to add your key."
                        )
                    )
                }
                return
            }
        }

        val effectivePrompt = promptText.ifBlank { "Analyze the attached image(s)." }
        val priorHistory = snapshot.turns
        val userTurn = ChatTurn(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = effectivePrompt,
            images = images
        )
        val modelTurnId = UUID.randomUUID().toString()
        val initialTitle = if (snapshot.activePromptId == null && snapshot.activePromptTitle == "Untitled Prompt") {
            effectivePrompt.lineSequence().firstOrNull().orEmpty().take(48).ifBlank { "Untitled Prompt" }
        } else {
            snapshot.activePromptTitle
        }

        _workbench.update {
            it.copy(
                activePromptTitle = initialTitle,
                composerInput = if (overridePrompt == null) "" else it.composerInput,
                attachedImages = emptyList(),
                turns = it.turns + userTurn,
                inferenceState = InferenceState.Loading
            )
        }

        activeInferenceJob?.cancel()
        activeInferenceJob = viewModelScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            val accumulated = StringBuilder()
            var lastPromptTokens = 0
            var lastOutputTokens = 0
            var lastTotalTokens = 0
            try {
                withTimeout(60_000L) {
                    val onChunk: (String, Int, Int, Int) -> Unit = { chunkText, pTok, cTok, tTok ->
                        if (pTok > 0) lastPromptTokens = pTok
                        if (cTok > 0) lastOutputTokens = cTok
                        if (tTok > 0) lastTotalTokens = tTok
                        if (chunkText.isNotEmpty()) {
                            accumulated.append(chunkText)
                            val partial = accumulated.toString()
                            val estOut = if (lastOutputTokens > 0) lastOutputTokens else ((partial.length + 3) / 4)
                            val estIn = if (lastPromptTokens > 0) lastPromptTokens else snapshot.tokenCounter.draftInputTokens
                            _workbench.update { state ->
                                val withoutStreaming = state.turns.filterNot { it.id == modelTurnId }
                                val streamingTurn = ChatTurn(
                                    id = modelTurnId,
                                    role = "model",
                                    text = partial,
                                    modelId = target.modelId,
                                    streaming = true,
                                    promptTokens = estIn,
                                    outputTokens = estOut,
                                    totalTokens = estIn + estOut
                                )
                                state.copy(
                                    turns = withoutStreaming + streamingTurn,
                                    inferenceState = InferenceState.Streaming(partial)
                                )
                            }
                        }
                    }

                    when (target) {
                        is ModelTarget.BuiltInGemini -> {
                            geminiService.streamPrompt(
                                model = target.model,
                                systemInstruction = snapshot.systemInstruction,
                                temperature = snapshot.temperature,
                                topP = snapshot.topP,
                                maxOutputTokens = snapshot.maxOutputTokens,
                                jsonMode = snapshot.jsonMode,
                                historyTurns = priorHistory,
                                promptText = effectivePrompt,
                                images = images
                            ).collect { chunk ->
                                val meta = chunk.usageMetadata
                                onChunk(
                                    chunk.text.orEmpty(),
                                    meta?.promptTokenCount ?: 0,
                                    meta?.candidatesTokenCount ?: 0,
                                    meta?.totalTokenCount ?: 0
                                )
                            }
                        }

                        is ModelTarget.CustomProvider -> {
                            val key = apiKeyVault.getKey(target.config.id).orEmpty()
                            customProviderService.streamPrompt(
                                provider = target.config,
                                apiKey = key,
                                systemInstruction = snapshot.systemInstruction,
                                temperature = snapshot.temperature,
                                topP = snapshot.topP,
                                maxOutputTokens = snapshot.maxOutputTokens,
                                jsonMode = snapshot.jsonMode,
                                historyTurns = priorHistory,
                                promptText = effectivePrompt,
                                images = images
                            ).collect { chunk ->
                                onChunk(
                                    chunk.textDelta,
                                    chunk.promptTokens,
                                    chunk.outputTokens,
                                    chunk.totalTokens
                                )
                            }
                        }
                    }
                }

                val latencyMs = SystemClock.elapsedRealtime() - startedAt
                val rawOutput = accumulated.toString().trim()
                val resolvedPromptTok = if (lastPromptTokens > 0) {
                    lastPromptTokens
                } else {
                    estimateTokens(snapshot.systemInstruction, priorHistory, effectivePrompt, images.size)
                }
                val resolvedOutputTok = if (lastOutputTokens > 0) {
                    lastOutputTokens
                } else if (rawOutput.isNotBlank()) {
                    ((rawOutput.length + 3) / 4).coerceAtLeast(1)
                } else {
                    0
                }
                val resolvedTotalTok = if (lastTotalTokens > 0) {
                    lastTotalTokens
                } else {
                    resolvedPromptTok + resolvedOutputTok
                }

                if (rawOutput.isBlank()) {
                    _workbench.update { state ->
                        state.copy(
                            turns = state.turns.filterNot { it.id == modelTurnId },
                            inferenceState = InferenceState.Error("Model returned an empty response.")
                        )
                    }
                    recordRunAsync(
                        modelId = target.modelId,
                        sourceMode = "Studio",
                        promptPreview = effectivePrompt,
                        responsePreview = "Model returned an empty response.",
                        systemInstruction = snapshot.systemInstruction,
                        temperature = snapshot.temperature,
                        topP = snapshot.topP,
                        maxOutputTokens = snapshot.maxOutputTokens,
                        jsonMode = snapshot.jsonMode,
                        promptTokens = resolvedPromptTok,
                        outputTokens = 0,
                        totalTokens = resolvedPromptTok,
                        latencyMs = latencyMs,
                        status = "error",
                        projectId = snapshot.activeProjectId
                    )
                } else {
                    val formattedOutput = if (snapshot.jsonMode) {
                        prettyFormatJson(rawOutput)
                    } else {
                        rawOutput
                    }
                    _workbench.update { state ->
                        val withoutStreaming = state.turns.filterNot { it.id == modelTurnId }
                        val finalTurn = ChatTurn(
                            id = modelTurnId,
                            role = "model",
                            text = formattedOutput,
                            modelId = target.modelId,
                            streaming = false,
                            promptTokens = resolvedPromptTok,
                            outputTokens = resolvedOutputTok,
                            totalTokens = resolvedTotalTok
                        )
                        val updatedCounter = state.tokenCounter.copy(
                            sessionPromptTokens = state.tokenCounter.sessionPromptTokens + resolvedPromptTok,
                            sessionOutputTokens = state.tokenCounter.sessionOutputTokens + resolvedOutputTok,
                            sessionTotalTokens = state.tokenCounter.sessionTotalTokens + resolvedTotalTok
                        )
                        state.copy(
                            turns = withoutStreaming + finalTurn,
                            inferenceState = InferenceState.Idle,
                            tokenCounter = updatedCounter
                        )
                    }
                    scheduleWorkbenchTokenCount()
                    recordRunAsync(
                        modelId = target.modelId,
                        sourceMode = "Studio",
                        promptPreview = effectivePrompt,
                        responsePreview = formattedOutput,
                        systemInstruction = snapshot.systemInstruction,
                        temperature = snapshot.temperature,
                        topP = snapshot.topP,
                        maxOutputTokens = snapshot.maxOutputTokens,
                        jsonMode = snapshot.jsonMode,
                        promptTokens = resolvedPromptTok,
                        outputTokens = resolvedOutputTok,
                        totalTokens = resolvedTotalTok,
                        latencyMs = latencyMs,
                        status = "success",
                        projectId = snapshot.activeProjectId
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Model streaming timed out", e)
                val latencyMs = SystemClock.elapsedRealtime() - startedAt
                val errMsg = "Request timed out after 60 seconds. Try a shorter prompt or faster model."
                finalizePartialOnCancelOrError(
                    modelTurnId = modelTurnId,
                    modelId = target.modelId,
                    partial = accumulated.toString(),
                    errorMessage = errMsg
                )
                recordRunAsync(
                    modelId = target.modelId,
                    sourceMode = "Studio",
                    promptPreview = effectivePrompt,
                    responsePreview = errMsg,
                    systemInstruction = snapshot.systemInstruction,
                    temperature = snapshot.temperature,
                    topP = snapshot.topP,
                    maxOutputTokens = snapshot.maxOutputTokens,
                    jsonMode = snapshot.jsonMode,
                    promptTokens = lastPromptTokens,
                    outputTokens = lastOutputTokens,
                    totalTokens = lastPromptTokens + lastOutputTokens,
                    latencyMs = latencyMs,
                    status = "error",
                    projectId = snapshot.activeProjectId
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Inference failed for ${target.modelId}", e)
                val latencyMs = SystemClock.elapsedRealtime() - startedAt
                val errMsg = e.localizedMessage ?: "Model generation failed. Please try again."
                finalizePartialOnCancelOrError(
                    modelTurnId = modelTurnId,
                    modelId = target.modelId,
                    partial = accumulated.toString(),
                    errorMessage = errMsg
                )
                recordRunAsync(
                    modelId = target.modelId,
                    sourceMode = "Studio",
                    promptPreview = effectivePrompt,
                    responsePreview = errMsg,
                    systemInstruction = snapshot.systemInstruction,
                    temperature = snapshot.temperature,
                    topP = snapshot.topP,
                    maxOutputTokens = snapshot.maxOutputTokens,
                    jsonMode = snapshot.jsonMode,
                    promptTokens = lastPromptTokens,
                    outputTokens = lastOutputTokens,
                    totalTokens = lastPromptTokens + lastOutputTokens,
                    latencyMs = latencyMs,
                    status = "error",
                    projectId = snapshot.activeProjectId
                )
            }
        }
    }

    private fun finalizePartialOnCancelOrError(
        modelTurnId: String,
        modelId: String,
        partial: String,
        errorMessage: String
    ) {
        _workbench.update { state ->
            val updatedTurns = if (partial.isNotBlank()) {
                val withoutStreaming = state.turns.filterNot { it.id == modelTurnId }
                withoutStreaming + ChatTurn(
                    id = modelTurnId,
                    role = "model",
                    text = partial,
                    modelId = modelId,
                    streaming = false
                )
            } else {
                state.turns.filterNot { it.id == modelTurnId }
            }
            state.copy(
                turns = updatedTurns,
                inferenceState = InferenceState.Error(errorMessage)
            )
        }
    }

    fun stopGeneration() {
        activeInferenceJob?.cancel()
        activeInferenceJob = null
        _workbench.update { state ->
            val finalizedTurns = state.turns.map { turn ->
                if (turn.streaming) turn.copy(streaming = false) else turn
            }
            state.copy(
                turns = finalizedTurns,
                inferenceState = InferenceState.Idle
            )
        }
    }

    fun clearError() {
        _workbench.update { state ->
            if (state.inferenceState is InferenceState.Error) {
                state.copy(inferenceState = InferenceState.Idle)
            } else {
                state
            }
        }
    }

    fun startNewSession() {
        activeInferenceJob?.cancel()
        val profile = userProfile.value
        _workbench.value = WorkbenchUiState(
            selectedTarget = ModelTarget.BuiltInGemini(
                profile?.let { GeminiModel.fromId(it.defaultModel) } ?: GeminiModel.FLASH_3_8
            ),
            temperature = profile?.defaultTemperature?.coerceIn(0.0, 2.0) ?: 0.7
        )
        scheduleWorkbenchTokenCount()
    }

    fun startNewSessionInProject(project: StudioProject) {
        activeInferenceJob?.cancel()
        _workbench.value = WorkbenchUiState(
            activeProjectId = project.id,
            selectedTarget = ModelTarget.resolve(project.defaultModelId, customProviders.value),
            temperature = project.defaultTemperature.coerceIn(0.0, 2.0)
        )
        scheduleWorkbenchTokenCount()
    }

    fun applyTemplate(template: PromptTemplate) {
        activeInferenceJob?.cancel()
        _workbench.value = WorkbenchUiState(
            activePromptId = null,
            activeProjectId = "",
            activePromptTitle = template.title,
            activePromptStarred = false,
            selectedTarget = ModelTarget.BuiltInGemini(template.model),
            systemInstruction = template.systemInstruction,
            temperature = template.temperature,
            topP = 0.95,
            maxOutputTokens = 2048,
            jsonMode = template.jsonMode,
            category = template.category,
            composerInput = template.starterPrompt,
            turns = emptyList(),
            inferenceState = InferenceState.Idle
        )
        scheduleWorkbenchTokenCount()
    }

    fun loadSavedPrompt(prompt: SavedPrompt, onLoaded: () -> Unit) {
        activeInferenceJob?.cancel()
        _workbench.update { it.copy(isLoadingSession = true) }
        viewModelScope.launch {
            val messagesResult = repository.getPromptMessages(currentUserId, prompt.id)
            messagesResult.onSuccess { savedMessages ->
                val turns = savedMessages.map { msg ->
                    ChatTurn(
                        id = msg.id.ifBlank { UUID.randomUUID().toString() },
                        role = msg.role,
                        text = msg.text,
                        modelId = msg.modelId,
                        streaming = false
                    )
                }
                _workbench.value = WorkbenchUiState(
                    activePromptId = prompt.id,
                    activeProjectId = prompt.projectId,
                    activeChainOrder = prompt.chainOrder,
                    activePromptTitle = prompt.title,
                    activePromptStarred = prompt.starred,
                    selectedTarget = ModelTarget.resolve(prompt.modelId, customProviders.value),
                    systemInstruction = prompt.systemInstruction,
                    temperature = prompt.temperature.coerceIn(0.0, 2.0),
                    topP = prompt.topP.coerceIn(0.05, 1.0),
                    maxOutputTokens = prompt.maxOutputTokens.toInt().coerceIn(128, 8192),
                    jsonMode = prompt.jsonMode,
                    category = PromptCategory.fromLabel(prompt.category),
                    composerInput = if (turns.isEmpty()) prompt.promptText else "",
                    turns = turns,
                    inferenceState = InferenceState.Idle,
                    isLoadingSession = false
                )
                scheduleWorkbenchTokenCount()
                onLoaded()
            }.onFailure { err ->
                _workbench.update { it.copy(isLoadingSession = false) }
                _snackbarMessage.value = err.localizedMessage ?: "Could not load prompt history."
            }
        }
    }

    fun saveCurrentSession(
        title: String,
        category: PromptCategory,
        projectId: String
    ) {
        val state = _workbench.value
        if (state.isSaving) return
        _workbench.update { it.copy(isSaving = true) }

        val nextOrder = if (state.activePromptId != null && state.activeProjectId == projectId) {
            state.activeChainOrder
        } else {
            val currentPrompts = (savedPrompts.value as? UiState.Success)?.data.orEmpty()
            currentPrompts.count { it.projectId == projectId }.toLong()
        }

        viewModelScope.launch {
            val result = repository.savePromptSession(
                userId = currentUserId,
                existingPromptId = state.activePromptId,
                projectId = projectId,
                chainOrder = nextOrder,
                title = title,
                promptText = state.composerInput,
                systemInstruction = state.systemInstruction,
                modelId = state.selectedTarget.modelId,
                temperature = state.temperature,
                topP = state.topP,
                maxOutputTokens = state.maxOutputTokens,
                jsonMode = state.jsonMode,
                starred = state.activePromptStarred,
                category = category,
                turns = state.turns
            )
            result.onSuccess { savedId ->
                _workbench.update {
                    it.copy(
                        activePromptId = savedId,
                        activeProjectId = projectId,
                        activeChainOrder = nextOrder,
                        activePromptTitle = title.trim().ifBlank { "Untitled Prompt" }.take(120),
                        category = category,
                        isSaving = false
                    )
                }
                _snackbarMessage.value = if (projectId.isNotBlank()) {
                    "Prompt chain saved to project"
                } else {
                    "Prompt chain saved to Projects"
                }
            }.onFailure { err ->
                _workbench.update { it.copy(isSaving = false) }
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save prompt session."
            }
        }
    }

    // --- Side-by-Side Comparison Actions ---

    fun selectCompareTargetA(target: ModelTarget) {
        _compareState.update { it.copy(slotA = it.slotA.copy(target = target)) }
        scheduleCompareTokenCount()
    }

    fun selectCompareTargetB(target: ModelTarget) {
        _compareState.update { it.copy(slotB = it.slotB.copy(target = target)) }
    }

    fun swapCompareModels() {
        _compareState.update { state ->
            state.copy(
                slotA = state.slotB,
                slotB = state.slotA
            )
        }
        scheduleCompareTokenCount()
    }

    fun updateCompareInput(text: String) {
        _compareState.update { it.copy(promptInput = text) }
        scheduleCompareTokenCount()
    }

    fun updateCompareSystemInstruction(instruction: String) {
        _compareState.update { it.copy(systemInstruction = instruction.take(4000)) }
        scheduleCompareTokenCount()
    }

    fun updateCompareParameters(temperature: Double, topP: Double, maxOutputTokens: Int) {
        _compareState.update {
            it.copy(
                temperature = temperature.coerceIn(0.0, 2.0),
                topP = topP.coerceIn(0.05, 1.0),
                maxOutputTokens = maxOutputTokens.coerceIn(128, 8192)
            )
        }
    }

    fun toggleCompareLayout() {
        _compareState.update { it.copy(sideBySideLayout = !it.sideBySideLayout) }
    }

    fun attachCompareImagesFromUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val loaded = decodeImageUris(context, uris)
            if (loaded.isEmpty()) {
                _snackbarMessage.value = "Could not load selected image."
                return@launch
            }
            _compareState.update { state ->
                state.copy(attachedImages = (state.attachedImages + loaded).take(3))
            }
            scheduleCompareTokenCount()
        }
    }

    fun removeCompareImage(imageId: String) {
        _compareState.update { state ->
            state.copy(attachedImages = state.attachedImages.filterNot { it.id == imageId })
        }
        scheduleCompareTokenCount()
    }

    private fun scheduleCompareTokenCount() {
        val snap = _compareState.value
        val estimated = estimateTokens(
            systemInstruction = snap.systemInstruction,
            historyTurns = emptyList(),
            draftText = snap.promptInput,
            imageCount = snap.attachedImages.size
        )
        val builtInA = (snap.slotA.target as? ModelTarget.BuiltInGemini)?.model
        if (builtInA == null) {
            compareTokenCountJob?.cancel()
            _compareState.update {
                it.copy(
                    draftInputTokens = estimated,
                    isCountingDraft = false,
                    isDraftExact = false
                )
            }
            return
        }

        _compareState.update {
            it.copy(
                draftInputTokens = estimated,
                isCountingDraft = estimated > 0,
                isDraftExact = estimated == 0
            )
        }
        compareTokenCountJob?.cancel()
        if (estimated == 0) return

        compareTokenCountJob = viewModelScope.launch {
            delay(450L)
            val latest = _compareState.value
            val geminiA = (latest.slotA.target as? ModelTarget.BuiltInGemini)?.model ?: return@launch
            try {
                val exact = withTimeout(10_000L) {
                    geminiService.countTokens(
                        model = geminiA,
                        systemInstruction = latest.systemInstruction,
                        historyTurns = emptyList(),
                        promptText = latest.promptInput,
                        images = latest.attachedImages.map { it.bitmap }
                    )
                }
                _compareState.update {
                    it.copy(
                        draftInputTokens = exact,
                        isCountingDraft = false,
                        isDraftExact = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Compare countTokens fallback to estimate", e)
                _compareState.update {
                    it.copy(
                        isCountingDraft = false,
                        isDraftExact = false
                    )
                }
            }
        }
    }

    fun runSideBySideComparison(overridePrompt: String? = null) {
        val snapshot = _compareState.value
        if (snapshot.slotA.streaming || snapshot.slotB.streaming) return

        val rawPrompt = (overridePrompt ?: snapshot.promptInput).trim()
        val images = snapshot.attachedImages.map { it.bitmap }
        if (rawPrompt.isBlank() && images.isEmpty()) return
        val effectivePrompt = rawPrompt.ifBlank { "Analyze the attached image(s)." }

        _compareState.update { state ->
            state.copy(
                promptInput = if (overridePrompt == null) state.promptInput else overridePrompt,
                lastSubmittedPrompt = effectivePrompt,
                slotA = CompareSlotState(target = state.slotA.target, streaming = true),
                slotB = CompareSlotState(target = state.slotB.target, streaming = true)
            )
        }
        if (overridePrompt != null) scheduleCompareTokenCount()

        compareJobA?.cancel()
        compareJobB?.cancel()

        compareJobA = launchCompareSlot(
            isSlotA = true,
            target = snapshot.slotA.target,
            systemInstruction = snapshot.systemInstruction,
            temperature = snapshot.temperature,
            topP = snapshot.topP,
            maxOutputTokens = snapshot.maxOutputTokens,
            prompt = effectivePrompt,
            images = images
        )

        compareJobB = launchCompareSlot(
            isSlotA = false,
            target = snapshot.slotB.target,
            systemInstruction = snapshot.systemInstruction,
            temperature = snapshot.temperature,
            topP = snapshot.topP,
            maxOutputTokens = snapshot.maxOutputTokens,
            prompt = effectivePrompt,
            images = images
        )
    }

    private fun launchCompareSlot(
        isSlotA: Boolean,
        target: ModelTarget,
        systemInstruction: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        prompt: String,
        images: List<Bitmap>
    ): Job = viewModelScope.launch {
        val startedAt = SystemClock.elapsedRealtime()
        val accumulated = StringBuilder()
        var lastPromptTokens = 0
        var lastOutputTokens = 0
        var lastTotalTokens = 0

        fun updateSlot(transform: (CompareSlotState) -> CompareSlotState) {
            _compareState.update { state ->
                if (isSlotA) state.copy(slotA = transform(state.slotA))
                else state.copy(slotB = transform(state.slotB))
            }
        }

        try {
            if (target is ModelTarget.CustomProvider) {
                val key = apiKeyVault.getKey(target.config.id)
                if (key.isNullOrBlank()) {
                    throw IllegalStateException("Missing API key on device for ${target.displayName}.")
                }
            }

            withTimeout(60_000L) {
                val onChunk: (String, Int, Int, Int) -> Unit = { chunkText, pTok, cTok, tTok ->
                    if (pTok > 0) lastPromptTokens = pTok
                    if (cTok > 0) lastOutputTokens = cTok
                    if (tTok > 0) lastTotalTokens = tTok
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        val elapsed = SystemClock.elapsedRealtime() - startedAt
                        val currentText = accumulated.toString()
                        val estOut = if (lastOutputTokens > 0) lastOutputTokens else ((currentText.length + 3) / 4)
                        val estIn = if (lastPromptTokens > 0) lastPromptTokens else _compareState.value.draftInputTokens
                        updateSlot {
                            it.copy(
                                outputText = currentText,
                                streaming = true,
                                elapsedMs = elapsed,
                                promptTokens = estIn,
                                outputTokens = estOut,
                                totalTokens = estIn + estOut,
                                errorMessage = null
                            )
                        }
                    }
                }

                when (target) {
                    is ModelTarget.BuiltInGemini -> {
                        geminiService.streamPrompt(
                            model = target.model,
                            systemInstruction = systemInstruction,
                            temperature = temperature,
                            topP = topP,
                            maxOutputTokens = maxOutputTokens,
                            jsonMode = false,
                            historyTurns = emptyList(),
                            promptText = prompt,
                            images = images
                        ).collect { chunk ->
                            val meta = chunk.usageMetadata
                            onChunk(
                                chunk.text.orEmpty(),
                                meta?.promptTokenCount ?: 0,
                                meta?.candidatesTokenCount ?: 0,
                                meta?.totalTokenCount ?: 0
                            )
                        }
                    }

                    is ModelTarget.CustomProvider -> {
                        val key = apiKeyVault.getKey(target.config.id).orEmpty()
                        customProviderService.streamPrompt(
                            provider = target.config,
                            apiKey = key,
                            systemInstruction = systemInstruction,
                            temperature = temperature,
                            topP = topP,
                            maxOutputTokens = maxOutputTokens,
                            jsonMode = false,
                            historyTurns = emptyList(),
                            promptText = prompt,
                            images = images
                        ).collect { chunk ->
                            onChunk(
                                chunk.textDelta,
                                chunk.promptTokens,
                                chunk.outputTokens,
                                chunk.totalTokens
                            )
                        }
                    }
                }
            }
            val finalElapsed = SystemClock.elapsedRealtime() - startedAt
            val finalText = accumulated.toString().trim()
            val resolvedIn = if (lastPromptTokens > 0) {
                lastPromptTokens
            } else {
                estimateTokens(systemInstruction, emptyList(), prompt, images.size)
            }
            val resolvedOut = if (lastOutputTokens > 0) {
                lastOutputTokens
            } else if (finalText.isNotBlank()) {
                ((finalText.length + 3) / 4).coerceAtLeast(1)
            } else {
                0
            }
            val resolvedTot = if (lastTotalTokens > 0) lastTotalTokens else resolvedIn + resolvedOut

            if (finalText.isBlank()) {
                updateSlot {
                    it.copy(
                        streaming = false,
                        elapsedMs = finalElapsed,
                        promptTokens = resolvedIn,
                        outputTokens = 0,
                        totalTokens = resolvedIn,
                        errorMessage = "Model returned an empty response."
                    )
                }
                recordRunAsync(
                    modelId = target.modelId,
                    sourceMode = "Compare",
                    promptPreview = prompt,
                    responsePreview = "Model returned an empty response.",
                    systemInstruction = systemInstruction,
                    temperature = temperature,
                    topP = topP,
                    maxOutputTokens = maxOutputTokens,
                    jsonMode = false,
                    promptTokens = resolvedIn,
                    outputTokens = 0,
                    totalTokens = resolvedIn,
                    latencyMs = finalElapsed,
                    status = "error",
                    projectId = ""
                )
            } else {
                updateSlot {
                    it.copy(
                        outputText = finalText,
                        streaming = false,
                        elapsedMs = finalElapsed,
                        promptTokens = resolvedIn,
                        outputTokens = resolvedOut,
                        totalTokens = resolvedTot,
                        errorMessage = null
                    )
                }
                recordRunAsync(
                    modelId = target.modelId,
                    sourceMode = "Compare",
                    promptPreview = prompt,
                    responsePreview = finalText,
                    systemInstruction = systemInstruction,
                    temperature = temperature,
                    topP = topP,
                    maxOutputTokens = maxOutputTokens,
                    jsonMode = false,
                    promptTokens = resolvedIn,
                    outputTokens = resolvedOut,
                    totalTokens = resolvedTot,
                    latencyMs = finalElapsed,
                    status = "success",
                    projectId = ""
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Compare stream timed out for ${target.modelId}", e)
            val finalElapsed = SystemClock.elapsedRealtime() - startedAt
            updateSlot {
                it.copy(
                    outputText = accumulated.toString(),
                    streaming = false,
                    elapsedMs = finalElapsed,
                    errorMessage = "Timed out after 60s."
                )
            }
            recordRunAsync(
                modelId = target.modelId,
                sourceMode = "Compare",
                promptPreview = prompt,
                responsePreview = "Timed out after 60s.",
                systemInstruction = systemInstruction,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                jsonMode = false,
                promptTokens = lastPromptTokens,
                outputTokens = lastOutputTokens,
                totalTokens = lastPromptTokens + lastOutputTokens,
                latencyMs = finalElapsed,
                status = "error",
                projectId = ""
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Compare stream failed for ${target.modelId}", e)
            val finalElapsed = SystemClock.elapsedRealtime() - startedAt
            val errMsg = e.localizedMessage ?: "Generation failed."
            updateSlot {
                it.copy(
                    outputText = accumulated.toString(),
                    streaming = false,
                    elapsedMs = finalElapsed,
                    errorMessage = errMsg
                )
            }
            recordRunAsync(
                modelId = target.modelId,
                sourceMode = "Compare",
                promptPreview = prompt,
                responsePreview = errMsg,
                systemInstruction = systemInstruction,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                jsonMode = false,
                promptTokens = lastPromptTokens,
                outputTokens = lastOutputTokens,
                totalTokens = lastPromptTokens + lastOutputTokens,
                latencyMs = finalElapsed,
                status = "error",
                projectId = ""
            )
        }
    }

    fun stopComparison() {
        compareJobA?.cancel()
        compareJobB?.cancel()
        compareJobA = null
        compareJobB = null
        _compareState.update { state ->
            state.copy(
                slotA = state.slotA.copy(streaming = false),
                slotB = state.slotB.copy(streaming = false)
            )
        }
    }

    fun promoteCompareOutputToStudio(slot: CompareSlotState) {
        val compare = _compareState.value
        val prompt = compare.lastSubmittedPrompt.ifBlank { compare.promptInput }.trim()
        if (prompt.isBlank() || slot.outputText.isBlank()) return
        activeInferenceJob?.cancel()
        _workbench.value = WorkbenchUiState(
            activePromptTitle = prompt.lineSequence().firstOrNull().orEmpty().take(48).ifBlank { "Compared Prompt" },
            selectedTarget = slot.target,
            systemInstruction = compare.systemInstruction,
            temperature = compare.temperature,
            topP = compare.topP,
            maxOutputTokens = compare.maxOutputTokens,
            turns = listOf(
                ChatTurn(
                    id = UUID.randomUUID().toString(),
                    role = "user",
                    text = prompt,
                    images = compare.attachedImages.map { it.bitmap }
                ),
                ChatTurn(
                    id = UUID.randomUUID().toString(),
                    role = "model",
                    text = slot.outputText,
                    modelId = slot.target.modelId,
                    promptTokens = slot.promptTokens,
                    outputTokens = slot.outputTokens,
                    totalTokens = slot.totalTokens
                )
            ),
            tokenCounter = TokenCounterState(
                sessionPromptTokens = slot.promptTokens,
                sessionOutputTokens = slot.outputTokens,
                sessionTotalTokens = slot.totalTokens
            ),
            inferenceState = InferenceState.Idle
        )
        scheduleWorkbenchTokenCount()
    }

    // --- Model History Actions ---

    private fun recordRunAsync(
        modelId: String,
        sourceMode: String,
        promptPreview: String,
        responsePreview: String,
        systemInstruction: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        jsonMode: Boolean,
        promptTokens: Int,
        outputTokens: Int,
        totalTokens: Int,
        latencyMs: Long,
        status: String,
        projectId: String
    ) {
        viewModelScope.launch {
            repository.recordModelRun(
                userId = currentUserId,
                modelId = modelId,
                sourceMode = sourceMode,
                promptPreview = promptPreview,
                responsePreview = responsePreview,
                systemInstruction = systemInstruction,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                jsonMode = jsonMode,
                promptTokens = promptTokens,
                outputTokens = outputTokens,
                totalTokens = totalTokens,
                latencyMs = latencyMs,
                status = status,
                projectId = projectId
            )
        }
    }

    fun replayModelRunInStudio(run: ModelRunHistory) {
        activeInferenceJob?.cancel()
        _workbench.value = WorkbenchUiState(
            activeProjectId = run.projectId,
            activePromptTitle = run.promptPreview.lineSequence().firstOrNull().orEmpty().take(48).ifBlank { "Replayed Run" },
            selectedTarget = ModelTarget.resolve(run.modelId, customProviders.value),
            systemInstruction = run.systemInstruction,
            temperature = run.temperature.coerceIn(0.0, 2.0),
            topP = run.topP.coerceIn(0.05, 1.0),
            maxOutputTokens = run.maxOutputTokens.toInt().coerceIn(128, 8192),
            jsonMode = run.jsonMode,
            composerInput = run.promptPreview,
            turns = emptyList(),
            inferenceState = InferenceState.Idle
        )
        scheduleWorkbenchTokenCount()
    }

    fun deleteModelRun(runId: String) {
        viewModelScope.launch {
            val result = repository.deleteModelRun(currentUserId, runId)
            result.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to delete history entry."
            }
        }
    }

    fun clearModelRunHistory() {
        viewModelScope.launch {
            val result = repository.clearModelRunHistory(currentUserId)
            result.onSuccess {
                _snackbarMessage.value = "Model history cleared"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to clear history."
            }
        }
    }

    // --- Project Management Actions ---

    fun createProject(
        name: String,
        description: String,
        colorTag: ProjectColorTag,
        defaultModel: GeminiModel,
        defaultTemperature: Double
    ) {
        viewModelScope.launch {
            val result = repository.createProject(
                userId = currentUserId,
                name = name,
                description = description,
                colorTag = colorTag,
                defaultModel = defaultModel,
                defaultTemperature = defaultTemperature
            )
            result.onSuccess {
                _snackbarMessage.value = "Project created"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to create project."
            }
        }
    }

    fun updateProject(
        projectId: String,
        name: String,
        description: String,
        colorTag: ProjectColorTag,
        defaultModel: GeminiModel,
        defaultTemperature: Double
    ) {
        viewModelScope.launch {
            val result = repository.updateProject(
                userId = currentUserId,
                projectId = projectId,
                name = name,
                description = description,
                colorTag = colorTag,
                defaultModel = defaultModel,
                defaultTemperature = defaultTemperature
            )
            result.onSuccess {
                _snackbarMessage.value = "Project updated"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update project."
            }
        }
    }

    fun toggleProjectStar(project: StudioProject) {
        viewModelScope.launch {
            val result = repository.toggleProjectStarred(currentUserId, project.id, !project.starred)
            result.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update project."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val result = repository.deleteProject(currentUserId, projectId)
            result.onSuccess {
                if (_workbench.value.activeProjectId == projectId) {
                    _workbench.update { it.copy(activeProjectId = "") }
                }
                _snackbarMessage.value = "Project deleted"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to delete project."
            }
        }
    }

    fun toggleStar(prompt: SavedPrompt) {
        val nextStarred = !prompt.starred
        viewModelScope.launch {
            val result = repository.togglePromptStarred(currentUserId, prompt.id, nextStarred)
            result.onSuccess {
                if (_workbench.value.activePromptId == prompt.id) {
                    _workbench.update { it.copy(activePromptStarred = nextStarred) }
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update favorite."
            }
        }
    }

    fun renameAndOrganizePrompt(
        prompt: SavedPrompt,
        newTitle: String,
        newCategory: PromptCategory,
        newProjectId: String
    ) {
        val nextOrder = if (prompt.projectId == newProjectId) {
            prompt.chainOrder
        } else {
            val currentPrompts = (savedPrompts.value as? UiState.Success)?.data.orEmpty()
            currentPrompts.count { it.projectId == newProjectId }.toLong()
        }
        viewModelScope.launch {
            val result = repository.renameAndOrganizePrompt(
                userId = currentUserId,
                promptId = prompt.id,
                title = newTitle,
                category = newCategory,
                projectId = newProjectId,
                chainOrder = nextOrder
            )
            result.onSuccess {
                if (_workbench.value.activePromptId == prompt.id) {
                    _workbench.update {
                        it.copy(
                            activePromptTitle = newTitle.trim().ifBlank { "Untitled Prompt" }.take(120),
                            category = newCategory,
                            activeProjectId = newProjectId,
                            activeChainOrder = nextOrder
                        )
                    }
                }
                _snackbarMessage.value = "Prompt chain updated"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update prompt chain."
            }
        }
    }

    fun deletePrompt(promptId: String) {
        viewModelScope.launch {
            val result = repository.deletePrompt(currentUserId, promptId)
            result.onSuccess {
                if (_workbench.value.activePromptId == promptId) {
                    _workbench.update { it.copy(activePromptId = null) }
                }
                _snackbarMessage.value = "Prompt chain deleted"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to delete prompt."
            }
        }
    }

    fun updateUserDefaults(
        displayName: String,
        defaultModel: GeminiModel,
        defaultTemperature: Double
    ) {
        viewModelScope.launch {
            val result = repository.updateUserPreferences(
                userId = currentUserId,
                displayName = displayName,
                defaultModel = defaultModel,
                defaultTemperature = defaultTemperature
            )
            result.onSuccess {
                _snackbarMessage.value = "Studio defaults saved"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save defaults."
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    private fun prettyFormatJson(raw: String): String {
        return try {
            when {
                raw.startsWith("{") -> JSONObject(raw).toString(2)
                raw.startsWith("[") -> JSONArray(raw).toString(2)
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
    }

    private suspend fun decodeImageUris(context: Context, uris: List<Uri>): List<AttachedImage> {
        return withContext(Dispatchers.IO) {
            uris.take(3).mapIndexedNotNull { idx, uri ->
                decodeScaledBitmap(context, uri)?.let { bmp ->
                    AttachedImage(
                        id = UUID.randomUUID().toString(),
                        bitmap = bmp,
                        label = "Image ${idx + 1}"
                    )
                }
            }
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val original = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            val maxDim = 1024
            val width = original.width
            val height = original.height
            if (width <= maxDim && height <= maxDim) {
                original
            } else {
                val scale = maxDim.toFloat() / maxOf(width, height).toFloat()
                val targetW = (width * scale).toInt().coerceAtLeast(1)
                val targetH = (height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(original, targetW, targetH, true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode bitmap from URI", e)
            null
        }
    }

    private companion object {
        const val TAG = "StudioViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

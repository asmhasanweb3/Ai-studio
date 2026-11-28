package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.AttachedImage
import com.example.model.ChatTurn
import com.example.model.CustomProviderConfig
import com.example.model.GeminiModel
import com.example.model.ModelRunHistory
import com.example.model.ProjectColorTag
import com.example.model.PromptCategory
import com.example.model.ProviderProtocol
import com.example.model.SavedMessage
import com.example.model.SavedPrompt
import com.example.model.StudioProject
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = displayName.trim().ifBlank { "Studio Developer" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "defaultModel" to GeminiModel.FLASH_3_8.id,
                    "defaultTemperature" to 0.7,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        userId: String,
        displayName: String,
        defaultModel: GeminiModel,
        defaultTemperature: Double
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val safeName = displayName.trim().ifBlank { "Studio Developer" }.take(80)
            val clampedTemp = defaultTemperature.coerceIn(0.0, 2.0)
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "defaultModel" to defaultModel.id,
                    "defaultTemperature" to clampedTemp,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Studio Projects ---

    fun observeProjects(userId: String): Flow<List<StudioProject>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudioProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(
        userId: String,
        name: String,
        description: String,
        colorTag: ProjectColorTag,
        defaultModel: GeminiModel,
        defaultTemperature: Double
    ): Result<String> {
        var path = "users/$userId/projects"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid).collection("projects").document()
            path = docRef.path
            val safeName = name.trim().ifBlank { "Untitled Project" }.take(80)
            val safeDesc = description.trim().take(300)
            val payload = mapOf(
                "name" to safeName,
                "description" to safeDesc,
                "colorTag" to colorTag.label,
                "defaultModelId" to defaultModel.id,
                "defaultTemperature" to defaultTemperature.coerceIn(0.0, 2.0),
                "starred" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProject(
        userId: String,
        projectId: String,
        name: String,
        description: String,
        colorTag: ProjectColorTag,
        defaultModel: GeminiModel,
        defaultTemperature: Double
    ): Result<Unit> {
        val path = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val safeName = name.trim().ifBlank { "Untitled Project" }.take(80)
            val safeDesc = description.trim().take(300)
            db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .update(
                    mapOf(
                        "name" to safeName,
                        "description" to safeDesc,
                        "colorTag" to colorTag.label,
                        "defaultModelId" to defaultModel.id,
                        "defaultTemperature" to defaultTemperature.coerceIn(0.0, 2.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleProjectStarred(
        userId: String,
        projectId: String,
        starred: Boolean
    ): Result<Unit> {
        val path = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .update(
                    mapOf(
                        "starred" to starred,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(userId: String, projectId: String): Result<Unit> {
        val path = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val userRef = db.collection("users").document(uid)
            val assignedPrompts = userRef.collection("prompts")
                .whereEqualTo("projectId", projectId)
                .get()
                .await()

            val batch = db.batch()
            for (promptDoc in assignedPrompts.documents) {
                batch.update(
                    promptDoc.reference,
                    mapOf(
                        "projectId" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.delete(userRef.collection("projects").document(projectId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Saved Prompt Chains ---

    fun observeSavedPrompts(userId: String): Flow<List<SavedPrompt>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/prompts"
        emitAll(
            db.collection("users").document(userId).collection("prompts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedPrompt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getPromptMessages(userId: String, promptId: String): Result<List<SavedMessage>> {
        val path = "users/$userId/prompts/$promptId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(promptId.isNotBlank()) { "Prompt ID must not be blank" }
            val snapshot = db.collection("users").document(uid)
                .collection("prompts").document(promptId)
                .collection("messages")
                .get()
                .await()
            val messages = snapshot.toObjects(
                SavedMessage::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.orderIndex }
            Result.success(messages)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun savePromptSession(
        userId: String,
        existingPromptId: String?,
        projectId: String,
        chainOrder: Long,
        title: String,
        promptText: String,
        systemInstruction: String,
        modelId: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        jsonMode: Boolean,
        starred: Boolean,
        category: PromptCategory,
        turns: List<ChatTurn>
    ): Result<String> {
        var opPath = "users/$userId/prompts"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val promptsCol = db.collection("users").document(uid).collection("prompts")
            val promptRef = if (existingPromptId.isNullOrBlank()) {
                promptsCol.document()
            } else {
                promptsCol.document(existingPromptId)
            }
            opPath = promptRef.path

            val safeTitle = title.trim().ifBlank { "Untitled Prompt" }.take(120)
            val safeProjectId = projectId.trim().take(128)
            val safeChainOrder = chainOrder.coerceIn(0L, 10000L)
            val safeTurns = turns.filter { it.text.isNotBlank() }.takeLast(40)
            val latestUserText = safeTurns.lastOrNull { it.role == "user" }?.text ?: promptText
            val latestModelText = safeTurns.lastOrNull { it.role == "model" }?.text.orEmpty()
            val safePromptText = latestUserText.take(12000)
            val safeSystem = systemInstruction.take(4000)
            val safePreview = latestModelText.take(4000)
            val safeModelId = modelId.trim().ifBlank { GeminiModel.FLASH_3_8.id }.take(128)
            val clampedTemp = temperature.coerceIn(0.0, 2.0)
            val clampedTopP = topP.coerceIn(0.05, 1.0)
            val clampedTokens = maxOutputTokens.coerceIn(128, 8192).toLong()

            val batch = db.batch()
            if (existingPromptId.isNullOrBlank()) {
                val createPayload = mapOf(
                    "title" to safeTitle,
                    "projectId" to safeProjectId,
                    "chainOrder" to safeChainOrder,
                    "promptText" to safePromptText,
                    "systemInstruction" to safeSystem,
                    "modelId" to safeModelId,
                    "temperature" to clampedTemp,
                    "topP" to clampedTopP,
                    "maxOutputTokens" to clampedTokens,
                    "jsonMode" to jsonMode,
                    "starred" to starred,
                    "category" to category.label,
                    "lastResponsePreview" to safePreview,
                    "turnCount" to safeTurns.size.toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(promptRef, createPayload)
            } else {
                val existingMessages = promptRef.collection("messages").get().await()
                for (doc in existingMessages.documents) {
                    batch.delete(doc.reference)
                }
                val updatePayload = mapOf(
                    "title" to safeTitle,
                    "projectId" to safeProjectId,
                    "chainOrder" to safeChainOrder,
                    "promptText" to safePromptText,
                    "systemInstruction" to safeSystem,
                    "modelId" to safeModelId,
                    "temperature" to clampedTemp,
                    "topP" to clampedTopP,
                    "maxOutputTokens" to clampedTokens,
                    "jsonMode" to jsonMode,
                    "starred" to starred,
                    "category" to category.label,
                    "lastResponsePreview" to safePreview,
                    "turnCount" to safeTurns.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.update(promptRef, updatePayload)
            }

            safeTurns.forEachIndexed { index, turn ->
                val msgRef = promptRef.collection("messages").document("turn_$index")
                val msgPayload = mapOf(
                    "role" to if (turn.role == "model") "model" else "user",
                    "text" to turn.text.take(16000),
                    "modelId" to turn.modelId.take(128),
                    "orderIndex" to index.toLong(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                batch.set(msgRef, msgPayload)
            }

            batch.commit().await()
            Result.success(promptRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingPromptId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, opPath)
            Result.failure(e)
        }
    }

    suspend fun togglePromptStarred(
        userId: String,
        promptId: String,
        starred: Boolean
    ): Result<Unit> {
        val path = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(promptId.isNotBlank()) { "Prompt ID must not be blank" }
            db.collection("users").document(uid)
                .collection("prompts").document(promptId)
                .update(
                    mapOf(
                        "starred" to starred,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameAndOrganizePrompt(
        userId: String,
        promptId: String,
        title: String,
        category: PromptCategory,
        projectId: String,
        chainOrder: Long
    ): Result<Unit> {
        val path = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(promptId.isNotBlank()) { "Prompt ID must not be blank" }
            val safeTitle = title.trim().ifBlank { "Untitled Prompt" }.take(120)
            val safeProjectId = projectId.trim().take(128)
            val safeOrder = chainOrder.coerceIn(0L, 10000L)
            db.collection("users").document(uid)
                .collection("prompts").document(promptId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "category" to category.label,
                        "projectId" to safeProjectId,
                        "chainOrder" to safeOrder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePrompt(userId: String, promptId: String): Result<Unit> {
        val path = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(promptId.isNotBlank()) { "Prompt ID must not be blank" }
            val promptRef = db.collection("users").document(uid)
                .collection("prompts").document(promptId)
            val messagesSnapshot = promptRef.collection("messages").get().await()
            val batch = db.batch()
            for (doc in messagesSnapshot.documents) {
                batch.delete(doc.reference)
            }
            batch.delete(promptRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Model Execution History ---

    fun observeModelRunHistory(userId: String): Flow<List<ModelRunHistory>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/model_runs"
        emitAll(
            db.collection("users").document(userId).collection("model_runs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ModelRunHistory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordModelRun(
        userId: String,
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
    ): Result<String> {
        var opPath = "users/$userId/model_runs"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid).collection("model_runs").document()
            opPath = docRef.path
            val safeModelId = modelId.trim().ifBlank { GeminiModel.FLASH_3_8.id }.take(128)
            val safePrompt = promptPreview.trim().ifBlank { "(image prompt)" }.take(500)
            val safeResponse = responsePreview.trim().take(1000)
            val safeSystem = systemInstruction.trim().take(1000)
            val safePromptTok = promptTokens.coerceIn(0, 2_000_000).toLong()
            val safeOutputTok = outputTokens.coerceIn(0, 2_000_000).toLong()
            val safeTotalTok = totalTokens.coerceIn(0, 4_000_000).toLong()
            val payload = mapOf(
                "modelId" to safeModelId,
                "sourceMode" to if (sourceMode == "Compare") "Compare" else "Studio",
                "promptPreview" to safePrompt,
                "responsePreview" to safeResponse,
                "systemInstruction" to safeSystem,
                "temperature" to temperature.coerceIn(0.0, 2.0),
                "topP" to topP.coerceIn(0.05, 1.0),
                "maxOutputTokens" to maxOutputTokens.coerceIn(128, 8192).toLong(),
                "jsonMode" to jsonMode,
                "promptTokens" to safePromptTok,
                "outputTokens" to safeOutputTok,
                "totalTokens" to safeTotalTok,
                "latencyMs" to latencyMs.coerceIn(0L, 600_000L),
                "status" to if (status == "error") "error" else "success",
                "projectId" to projectId.trim().take(128),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, opPath)
            Result.failure(e)
        }
    }

    suspend fun deleteModelRun(userId: String, runId: String): Result<Unit> {
        val path = "users/$userId/model_runs/$runId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(runId.isNotBlank()) { "Run ID must not be blank" }
            db.collection("users").document(uid)
                .collection("model_runs").document(runId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearModelRunHistory(userId: String): Result<Unit> {
        val path = "users/$userId/model_runs"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val snapshot = db.collection("users").document(uid)
                .collection("model_runs")
                .get()
                .await()
            val docs = snapshot.documents
            for (chunk in docs.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Custom Third-Party AI Providers (non-secret metadata only) ---

    fun observeCustomProviders(userId: String): Flow<List<CustomProviderConfig>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/custom_providers"
        emitAll(
            db.collection("users").document(userId).collection("custom_providers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomProviderConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveCustomProvider(
        userId: String,
        existingProviderId: String?,
        name: String,
        protocol: ProviderProtocol,
        baseUrl: String,
        modelId: String
    ): Result<String> {
        var opPath = "users/$userId/custom_providers"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val col = db.collection("users").document(uid).collection("custom_providers")
            val docRef = if (existingProviderId.isNullOrBlank()) {
                col.document()
            } else {
                col.document(existingProviderId)
            }
            opPath = docRef.path
            val safeName = name.trim().ifBlank { modelId.trim() }.take(60)
            val safeUrl = CustomProviderProtocolParser.validateHttpsBaseUrl(baseUrl)
                .getOrThrow()
                .take(300)
            val safeModelId = modelId.trim().take(128)
            require(safeModelId.isNotBlank()) { "Model ID is required." }

            if (existingProviderId.isNullOrBlank()) {
                val payload = mapOf(
                    "name" to safeName,
                    "protocol" to protocol.id,
                    "baseUrl" to safeUrl,
                    "modelId" to safeModelId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val payload = mapOf(
                    "name" to safeName,
                    "protocol" to protocol.id,
                    "baseUrl" to safeUrl,
                    "modelId" to safeModelId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(payload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingProviderId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, opPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomProvider(userId: String, providerId: String): Result<Unit> {
        val path = "users/$userId/custom_providers/$providerId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(providerId.isNotBlank()) { "Provider ID must not be blank" }
            db.collection("users").document(uid)
                .collection("custom_providers").document(providerId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

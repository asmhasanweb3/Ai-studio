package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Token
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AttachedImage
import com.example.model.ChatTurn
import com.example.model.CustomProviderConfig
import com.example.model.InferenceState
import com.example.model.ModelRunHistory
import com.example.model.ModelTarget
import com.example.model.ProjectColorTag
import com.example.model.PromptCategory
import com.example.model.ProviderProtocol
import com.example.model.StudioProject
import com.example.model.UiState
import com.example.ui.components.MarkdownText
import com.example.ui.theme.StudioMonoFontFamily
import com.example.viewmodel.ProviderTestState
import com.example.viewmodel.WorkbenchUiState
import java.util.Locale

@Composable
fun WorkbenchScreen(
    state: WorkbenchUiState,
    projects: List<StudioProject>,
    customProviders: List<CustomProviderConfig>,
    savedKeyProviderIds: Set<String>,
    providerTestState: ProviderTestState,
    historyState: UiState<List<ModelRunHistory>>,
    onInputChange: (String) -> Unit,
    onSelectTarget: (ModelTarget) -> Unit,
    onTestCustomProvider: (String?, ProviderProtocol, String, String, String) -> Unit,
    onClearProviderTestState: () -> Unit,
    onSaveCustomProvider: (String?, String, ProviderProtocol, String, String, String, (CustomProviderConfig) -> Unit) -> Unit,
    onDeleteCustomProvider: (String) -> Unit,
    onUpdateSystemInstruction: (String) -> Unit,
    onUpdateParameters: (Double, Double, Int, Boolean) -> Unit,
    onResetParameters: () -> Unit,
    onRefreshTokenCount: () -> Unit,
    onAttachUris: (Context, List<android.net.Uri>) -> Unit,
    onRemoveImage: (String) -> Unit,
    onSendPrompt: (String?) -> Unit,
    onStopGeneration: () -> Unit,
    onClearError: () -> Unit,
    onSaveSession: (String, PromptCategory, String) -> Unit,
    onNewSession: () -> Unit,
    onReplayModelRun: (ModelRunHistory) -> Unit,
    onDeleteModelRun: (String) -> Unit,
    onClearModelHistory: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var showModelSheet by remember { mutableStateOf(false) }
    var showProviderDialog by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<CustomProviderConfig?>(null) }
    var showSystemSheet by remember { mutableStateOf(false) }
    var showParamsSheet by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showTokenSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }

    val activeProject = remember(projects, state.activeProjectId) {
        projects.firstOrNull { it.id == state.activeProjectId }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAttachUris(context, uris)
        }
    }

    val isGenerating = state.inferenceState is InferenceState.Loading ||
        state.inferenceState is InferenceState.Streaming

    LaunchedEffect(state.turns.size, state.turns.lastOrNull()?.text?.length) {
        if (state.turns.isNotEmpty()) {
            listState.animateScrollToItem(state.turns.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.activePromptTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (activeProject != null) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = Color(ProjectColorTag.fromLabel(activeProject.colorTag).accentHex),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = activeProject.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = if (state.activePromptId != null) "Saved Chain" else "Draft Session",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_model_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = stringResource(R.string.cd_model_history)
                            )
                        }

                        IconButton(
                            onClick = { showSaveDialog = true },
                            enabled = !state.isSaving,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("save_session_button")
                        ) {
                            if (state.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkAdd,
                                    contentDescription = stringResource(R.string.cd_save_session),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        IconButton(
                            onClick = onNewSession,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("new_session_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.cd_new_session)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("model_selector_chip")
                            .clickable { showModelSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (state.selectedTarget.isCustom) {
                                    Icons.Filled.Hub
                                } else {
                                    Icons.Filled.AutoAwesome
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = state.selectedTarget.shortName,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Change model",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    val hasSystem = state.systemInstruction.isNotBlank()
                    Surface(
                        color = if (hasSystem) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("system_instruction_chip")
                            .clickable { showSystemSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = stringResource(R.string.cd_system_instructions),
                                tint = if (hasSystem) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (hasSystem) "System • On" else "System",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (hasSystem) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("run_settings_chip")
                            .clickable { showParamsSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = stringResource(R.string.cd_run_settings),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "T ${String.format("%.1f", state.temperature)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (state.jsonMode) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = CircleShape,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { showParamsSheet = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DataObject,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "JSON",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    // Live Token Counter Chip
                    val tc = state.tokenCounter
                    val draftPrefix = if (tc.draftInputTokens > 0 && !tc.isDraftExact) "~" else ""
                    val chipText = if (tc.sessionTotalTokens > 0) {
                        "$draftPrefix${formatTokenCount(tc.draftInputTokens)} in • ${formatTokenCount(tc.sessionTotalTokens)} tot"
                    } else {
                        "$draftPrefix${formatTokenCount(tc.draftInputTokens)} tok"
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("token_counter_chip")
                            .clickable { showTokenSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Token,
                                contentDescription = stringResource(R.string.cd_token_counter),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = StudioMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        if (state.isLoadingSession || state.inferenceState is InferenceState.Loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )
        }

        val missingKeyProvider = (state.selectedTarget as? ModelTarget.CustomProvider)?.config?.takeIf {
            !savedKeyProviderIds.contains(it.id)
        }
        if (missingKeyProvider != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        editingProvider = missingKeyProvider
                        showProviderDialog = true
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "API key missing on this device for ${missingKeyProvider.name}. Tap to enter key.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (state.turns.isEmpty()) {
                WorkbenchEmptyState(
                    selectedTarget = state.selectedTarget,
                    onQuickPrompt = { prompt -> onSendPrompt(prompt) },
                    onPickImage = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                ) {
                    items(state.turns, key = { it.id }) { turn ->
                        ChatTurnCard(
                            turn = turn,
                            isJson = state.jsonMode && turn.role == "model",
                            onCopy = {
                                copyToClipboard(context, turn.text)
                                onShowMessage("Copied response to clipboard")
                            },
                            onCodeCopied = {
                                onShowMessage("Copied code snippet to clipboard")
                            }
                        )
                    }

                    if (state.inferenceState is InferenceState.Error) {
                        item(key = "error_card") {
                            ErrorBannerCard(
                                message = state.inferenceState.message,
                                onDismiss = onClearError
                            )
                        }
                    }
                }
            }
        }

        if (state.turns.isEmpty() && state.inferenceState is InferenceState.Error) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                ErrorBannerCard(
                    message = state.inferenceState.message,
                    onDismiss = onClearError,
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val tc = state.tokenCounter
                if (tc.draftInputTokens > 0 || tc.sessionTotalTokens > 0) {
                    val draftLabel = buildString {
                        append("Draft: ")
                        if (!tc.isDraftExact && tc.draftInputTokens > 0) append("~")
                        append(formatTokenCount(tc.draftInputTokens))
                        append(" tok")
                        if (tc.isCountingDraft) append("…")
                    }
                    Row(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .padding(bottom = 6.dp, start = 4.dp, end = 4.dp)
                            .clickable { showTokenSheet = true },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = draftLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = StudioMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Session: ${formatTokenCount(tc.sessionTotalTokens)} • Max out: ${formatTokenCount(state.maxOutputTokens)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = StudioMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AnimatedVisibility(visible = state.attachedImages.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        state.attachedImages.forEach { image ->
                            AttachedImageChip(
                                image = image,
                                onRemove = { onRemoveImage(image.id) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isGenerating,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = stringResource(R.string.cd_attach_image),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = state.composerInput,
                        onValueChange = onInputChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.prompt_hint),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        maxLines = 5,
                        shape = MaterialTheme.shapes.large,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("prompt_composer_input")
                    )

                    if (isGenerating) {
                        FilledIconButton(
                            onClick = onStopGeneration,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stop_generation_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = stringResource(R.string.cd_stop_generation)
                            )
                        }
                    } else {
                        val canSend = state.composerInput.isNotBlank() || state.attachedImages.isNotEmpty()
                        FilledIconButton(
                            onClick = { onSendPrompt(null) },
                            enabled = canSend,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("run_prompt_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send_prompt)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showModelSheet) {
        ModelPickerSheet(
            selectedTarget = state.selectedTarget,
            customProviders = customProviders,
            savedKeyProviderIds = savedKeyProviderIds,
            onSelectTarget = onSelectTarget,
            onAddCustomProvider = {
                editingProvider = null
                onClearProviderTestState()
                showModelSheet = false
                showProviderDialog = true
            },
            onEditCustomProvider = { provider ->
                editingProvider = provider
                onClearProviderTestState()
                showModelSheet = false
                showProviderDialog = true
            },
            onDeleteCustomProvider = { provider ->
                onDeleteCustomProvider(provider.id)
            },
            onDismiss = { showModelSheet = false }
        )
    }

    if (showProviderDialog) {
        val targetConfig = editingProvider
        CustomProviderDialog(
            initialConfig = targetConfig,
            hasSavedKey = targetConfig?.let { savedKeyProviderIds.contains(it.id) } ?: false,
            testState = providerTestState,
            onTestConnection = { protocol, url, modelId, key ->
                onTestCustomProvider(targetConfig?.id, protocol, url, modelId, key)
            },
            onClearTestState = onClearProviderTestState,
            onSave = { name, protocol, url, modelId, key ->
                onSaveCustomProvider(targetConfig?.id, name, protocol, url, modelId, key) { saved ->
                    onSelectTarget(ModelTarget.CustomProvider(saved))
                    showProviderDialog = false
                    editingProvider = null
                    onClearProviderTestState()
                }
            },
            onDismiss = {
                showProviderDialog = false
                editingProvider = null
            }
        )
    }

    if (showSystemSheet) {
        SystemInstructionSheet(
            currentInstruction = state.systemInstruction,
            onSaveInstruction = onUpdateSystemInstruction,
            onDismiss = { showSystemSheet = false }
        )
    }

    if (showParamsSheet) {
        RunParametersSheet(
            temperature = state.temperature,
            topP = state.topP,
            maxOutputTokens = state.maxOutputTokens,
            jsonMode = state.jsonMode,
            onApply = onUpdateParameters,
            onReset = onResetParameters,
            onDismiss = { showParamsSheet = false }
        )
    }

    if (showSaveDialog) {
        SavePromptDialog(
            initialTitle = state.activePromptTitle,
            initialCategory = state.category,
            initialProjectId = state.activeProjectId,
            projects = projects,
            confirmLabel = if (state.activePromptId != null) "Update" else "Save",
            onConfirm = { title, cat, projectId ->
                onSaveSession(title, cat, projectId)
                showSaveDialog = false
            },
            onDismiss = { showSaveDialog = false }
        )
    }

    if (showTokenSheet) {
        TokenDetailsSheet(
            target = state.selectedTarget,
            tokenCounter = state.tokenCounter,
            maxOutputTokens = state.maxOutputTokens,
            onRefreshCount = onRefreshTokenCount,
            onDismiss = { showTokenSheet = false }
        )
    }

    if (showHistorySheet) {
        ModelHistorySheet(
            historyState = historyState,
            customProviders = customProviders,
            onReplayRun = onReplayModelRun,
            onDeleteRun = onDeleteModelRun,
            onClearAll = onClearModelHistory,
            onDismiss = { showHistorySheet = false }
        )
    }
}

@Composable
private fun WorkbenchEmptyState(
    selectedTarget: ModelTarget,
    onQuickPrompt: (String) -> Unit,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val starters = remember {
        listOf(
            "Explain Jetpack Compose state hoisting in 3 concise steps",
            "Write a clean Kotlin Flow debounce search example",
            "Design a REST API error schema with retry guidance",
            "Give me 5 creative mobile app micro-interaction ideas"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(MaterialTheme.shapes.large)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_hero),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
            ) {
                Text(
                    text = "Ready on ${selectedTarget.displayName}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Test prompts, stream answers, or save chains into Projects.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "QUICK STARTERS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onPickImage,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Filled.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Inspect Image")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            starters.forEachIndexed { index, prompt ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("starter_prompt_$index")
                        .clickable { onQuickPrompt(prompt) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTurnCard(
    turn: ChatTurn,
    isJson: Boolean,
    onCopy: () -> Unit,
    onCodeCopied: () -> Unit
) {
    val isModel = turn.role == "model"
    val containerColor = if (isModel) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
    }

    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            width = 1.dp,
            color = if (isModel) {
                MaterialTheme.colorScheme.outlineVariant
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_turn_${turn.role}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isModel) "MODEL" else "USER",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isModel) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    if (isModel && turn.modelId.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Text(
                                text = turn.modelId,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (isModel && turn.totalTokens > 0 && !turn.streaming) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Text(
                                text = "${turn.promptTokens}→${turn.outputTokens} tok",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = StudioMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (turn.streaming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.8.dp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                if (turn.text.isNotBlank() && !turn.streaming) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("copy_turn_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_response),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (turn.images.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    turn.images.forEach { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached prompt image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(84.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (isModel) {
                MarkdownText(
                    text = turn.text,
                    baseStyle = MaterialTheme.typography.bodyLarge,
                    isJsonDocument = isJson,
                    onCodeCopied = onCodeCopied
                )
            } else {
                SelectionContainer {
                    Text(
                        text = turn.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachedImageChip(
    image: AttachedImage,
    onRemove: () -> Unit
) {
    Box(modifier = Modifier.size(72.dp)) {
        Image(
            bitmap = image.bitmap.asImageBitmap(),
            contentDescription = image.label,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(MaterialTheme.shapes.small)
        )
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(24.dp)
                .clickable { onRemove() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_remove_image),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun ErrorBannerCard(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .testTag("inference_error_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            AssistChip(
                onClick = onDismiss,
                label = { Text("Dismiss") }
            )
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("AI Studio Output", text))
}

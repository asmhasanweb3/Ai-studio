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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Token
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewColumn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CompareSlotState
import com.example.model.CompareUiState
import com.example.model.CustomProviderConfig
import com.example.model.ModelRunHistory
import com.example.model.ModelTarget
import com.example.model.ProviderProtocol
import com.example.model.UiState
import com.example.ui.components.MarkdownText
import com.example.ui.theme.StudioMonoFontFamily
import com.example.viewmodel.ProviderTestState
import java.util.Locale

@Composable
fun CompareScreen(
    state: CompareUiState,
    customProviders: List<CustomProviderConfig>,
    savedKeyProviderIds: Set<String>,
    providerTestState: ProviderTestState,
    historyState: UiState<List<ModelRunHistory>>,
    onSelectTargetA: (ModelTarget) -> Unit,
    onSelectTargetB: (ModelTarget) -> Unit,
    onTestCustomProvider: (String?, ProviderProtocol, String, String, String) -> Unit,
    onClearProviderTestState: () -> Unit,
    onSaveCustomProvider: (String?, String, ProviderProtocol, String, String, String, (CustomProviderConfig) -> Unit) -> Unit,
    onDeleteCustomProvider: (String) -> Unit,
    onSwapModels: () -> Unit,
    onInputChange: (String) -> Unit,
    onUpdateSystemInstruction: (String) -> Unit,
    onUpdateParameters: (Double, Double, Int) -> Unit,
    onToggleLayout: () -> Unit,
    onAttachUris: (Context, List<android.net.Uri>) -> Unit,
    onRemoveImage: (String) -> Unit,
    onRunComparison: (String?) -> Unit,
    onStopComparison: () -> Unit,
    onPromoteToStudio: (CompareSlotState) -> Unit,
    onReplayModelRun: (ModelRunHistory) -> Unit,
    onDeleteModelRun: (String) -> Unit,
    onClearModelHistory: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pickingSlot by remember { mutableStateOf<String?>(null) } // "A" or "B"
    var pendingDialogSlot by remember { mutableStateOf<String?>(null) }
    var editingProvider by remember { mutableStateOf<CustomProviderConfig?>(null) }
    var showProviderDialog by remember { mutableStateOf(false) }
    var showSystemSheet by remember { mutableStateOf(false) }
    var showParamsSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAttachUris(context, uris)
        }
    }

    val isRunning = state.slotA.streaming || state.slotB.streaming
    val hasResults = state.lastSubmittedPrompt.isNotBlank() ||
        state.slotA.outputText.isNotBlank() ||
        state.slotB.outputText.isNotBlank() ||
        state.slotA.errorMessage != null ||
        state.slotB.errorMessage != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header & Dual Model Selector Bar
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
                            text = "Side-by-Side Compare",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Run one prompt across Gemini or custom provider models",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("compare_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = stringResource(R.string.cd_model_history)
                            )
                        }
                        IconButton(
                            onClick = onToggleLayout,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("compare_layout_toggle")
                        ) {
                            Icon(
                                imageVector = if (state.sideBySideLayout) {
                                    Icons.Filled.ViewAgenda
                                } else {
                                    Icons.Filled.ViewColumn
                                },
                                contentDescription = if (state.sideBySideLayout) {
                                    "Switch to stacked layout"
                                } else {
                                    "Switch to side-by-side layout"
                                }
                            )
                        }
                        IconButton(
                            onClick = onSwapModels,
                            enabled = !isRunning,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("compare_swap_models")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = stringResource(R.string.cd_swap_models)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Dual Model Pills Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompareModelPill(
                        slotLabel = "MODEL A",
                        target = state.slotA.target,
                        accentColor = MaterialTheme.colorScheme.primary,
                        enabled = !isRunning,
                        onClick = { pickingSlot = "A" },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("compare_model_a_pill")
                    )

                    Text(
                        text = "VS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    CompareModelPill(
                        slotLabel = "MODEL B",
                        target = state.slotB.target,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        enabled = !isRunning,
                        onClick = { pickingSlot = "B" },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("compare_model_b_pill")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Shared Config Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                            .testTag("compare_system_chip")
                            .clickable { showSystemSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (hasSystem) "Shared System • On" else "Shared System",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("compare_params_chip")
                            .clickable { showParamsSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "T ${String.format(Locale.US, "%.1f", state.temperature)} • ${state.maxOutputTokens} tok",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    val prefix = if (state.draftInputTokens > 0 && !state.isDraftExact) "~" else ""
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("compare_token_counter_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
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
                                text = "In: $prefix${formatTokenCount(state.draftInputTokens)} tok",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = StudioMonoFontFamily
                                )
                            )
                        }
                    }
                }
            }
        }

        if (isRunning) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Comparison Panes Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!hasResults) {
                CompareEmptyState(
                    targetA = state.slotA.target,
                    targetB = state.slotB.target,
                    onBenchmarkPrompt = { prompt -> onRunComparison(prompt) },
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.lastSubmittedPrompt.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Prompt: ${state.lastSubmittedPrompt}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (state.sideBySideLayout) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CompareOutputPane(
                                slotLabel = "A",
                                slot = state.slotA,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onCopy = {
                                    copyCompareText(context, state.slotA.outputText)
                                    onShowMessage("Copied ${state.slotA.target.shortName} output")
                                },
                                onCodeCopied = { onShowMessage("Copied code snippet to clipboard") },
                                onOpenInStudio = { onPromoteToStudio(state.slotA) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("compare_pane_a")
                            )

                            CompareOutputPane(
                                slotLabel = "B",
                                slot = state.slotB,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                onCopy = {
                                    copyCompareText(context, state.slotB.outputText)
                                    onShowMessage("Copied ${state.slotB.target.shortName} output")
                                },
                                onCodeCopied = { onShowMessage("Copied code snippet to clipboard") },
                                onOpenInStudio = { onPromoteToStudio(state.slotB) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("compare_pane_b")
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CompareOutputPane(
                                slotLabel = "A",
                                slot = state.slotA,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onCopy = {
                                    copyCompareText(context, state.slotA.outputText)
                                    onShowMessage("Copied ${state.slotA.target.shortName} output")
                                },
                                onCodeCopied = { onShowMessage("Copied code snippet to clipboard") },
                                onOpenInStudio = { onPromoteToStudio(state.slotA) },
                                scrollableBody = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("compare_pane_a")
                            )

                            CompareOutputPane(
                                slotLabel = "B",
                                slot = state.slotB,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                onCopy = {
                                    copyCompareText(context, state.slotB.outputText)
                                    onShowMessage("Copied ${state.slotB.target.shortName} output")
                                },
                                onCodeCopied = { onShowMessage("Copied code snippet to clipboard") },
                                onOpenInStudio = { onPromoteToStudio(state.slotB) },
                                scrollableBody = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("compare_pane_b")
                            )
                        }
                    }
                }
            }
        }

        // Bottom Prompt Composer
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
                            Box(modifier = Modifier.size(64.dp)) {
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
                                        .padding(3.dp)
                                        .size(22.dp)
                                        .clickable { onRemoveImage(image.id) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.cd_remove_image),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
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
                        enabled = !isRunning,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("compare_attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = stringResource(R.string.cd_attach_image),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = state.promptInput,
                        onValueChange = onInputChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.compare_prompt_hint),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        maxLines = 4,
                        shape = MaterialTheme.shapes.large,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("compare_prompt_input")
                    )

                    if (isRunning) {
                        FilledIconButton(
                            onClick = onStopComparison,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("compare_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = stringResource(R.string.cd_stop_generation)
                            )
                        }
                    } else {
                        val canRun = state.promptInput.isNotBlank() || state.attachedImages.isNotEmpty()
                        FilledIconButton(
                            onClick = { onRunComparison(null) },
                            enabled = canRun,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("compare_run_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Run side-by-side comparison"
                            )
                        }
                    }
                }
            }
        }
    }

    pickingSlot?.let { slot ->
        ModelPickerSheet(
            title = if (slot == "A") "Select Model A" else "Select Model B",
            selectedTarget = if (slot == "A") state.slotA.target else state.slotB.target,
            customProviders = customProviders,
            savedKeyProviderIds = savedKeyProviderIds,
            onSelectTarget = { target ->
                if (slot == "A") onSelectTargetA(target) else onSelectTargetB(target)
            },
            onAddCustomProvider = {
                pendingDialogSlot = slot
                editingProvider = null
                onClearProviderTestState()
                pickingSlot = null
                showProviderDialog = true
            },
            onEditCustomProvider = { provider ->
                pendingDialogSlot = slot
                editingProvider = provider
                onClearProviderTestState()
                pickingSlot = null
                showProviderDialog = true
            },
            onDeleteCustomProvider = { provider ->
                onDeleteCustomProvider(provider.id)
            },
            onDismiss = { pickingSlot = null }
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
                    val newTarget = ModelTarget.CustomProvider(saved)
                    when (pendingDialogSlot) {
                        "A" -> onSelectTargetA(newTarget)
                        "B" -> onSelectTargetB(newTarget)
                    }
                    showProviderDialog = false
                    editingProvider = null
                    pendingDialogSlot = null
                    onClearProviderTestState()
                }
            },
            onDismiss = {
                showProviderDialog = false
                editingProvider = null
                pendingDialogSlot = null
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
            jsonMode = false,
            showJsonToggle = false,
            onApply = { temp, topP, maxTok, _ ->
                onUpdateParameters(temp, topP, maxTok)
            },
            onReset = { onUpdateParameters(0.7, 0.95, 2048) },
            onDismiss = { showParamsSheet = false }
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
private fun CompareModelPill(
    slotLabel: String,
    target: ModelTarget,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled) { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slotLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
                Text(
                    text = target.shortName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = "Choose $slotLabel",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun CompareOutputPane(
    slotLabel: String,
    slot: CompareSlotState,
    accentColor: Color,
    onCopy: () -> Unit,
    onCodeCopied: () -> Unit,
    onOpenInStudio: () -> Unit,
    modifier: Modifier = Modifier,
    scrollableBody: Boolean = true
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$slotLabel • ${slot.target.shortName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metricText = when {
                        slot.streaming -> "Streaming • ${String.format(Locale.US, "%.1fs", slot.elapsedMs / 1000f)} • ${slot.outputTokens} out"
                        slot.errorMessage != null -> "Error"
                        slot.outputText.isNotBlank() -> "${String.format(Locale.US, "%.2fs", slot.elapsedMs / 1000f)} • ${formatTokenCount(slot.totalTokens)} tok (${slot.promptTokens}→${slot.outputTokens})"
                        else -> "Waiting"
                    }
                    Text(
                        text = metricText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = StudioMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (slot.streaming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val bodyModifier = if (scrollableBody) {
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxWidth()
            }

            Column(modifier = bodyModifier) {
                if (slot.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = slot.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    if (slot.outputText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (slot.outputText.isNotBlank()) {
                    MarkdownText(
                        text = slot.outputText,
                        baseStyle = MaterialTheme.typography.bodyMedium,
                        onCodeCopied = onCodeCopied
                    )
                } else if (slot.streaming) {
                    Text(
                        text = "Generating response…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (slot.outputText.isNotBlank() && !slot.streaming) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_response),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextButton(
                        onClick = onOpenInStudio,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = "Studio",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareEmptyState(
    targetA: ModelTarget,
    targetB: ModelTarget,
    onBenchmarkPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val benchmarks = remember {
        listOf(
            "Compare Room vs Firestore for offline-first Android sync in 4 bullets",
            "Write a thread-safe Kotlin LRU cache with get and put in O(1)",
            "Summarize the pros and cons of GraphQL vs REST for mobile apps"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            shape = CircleShape,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.CompareArrows,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "${targetA.shortName} vs ${targetB.shortName}",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Send one prompt below to stream both models simultaneously and compare latency, tone, and reasoning side-by-side.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(20.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "BENCHMARK PROMPTS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            benchmarks.forEachIndexed { idx, prompt ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("compare_benchmark_$idx")
                        .clickable { onBenchmarkPrompt(prompt) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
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
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

private fun copyCompareText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("AI Studio Comparison", text))
}

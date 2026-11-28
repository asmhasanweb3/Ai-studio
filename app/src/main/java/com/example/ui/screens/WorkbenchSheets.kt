package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CustomProviderProtocolParser
import com.example.model.BuiltInCustomProviderPresets
import com.example.model.CustomProviderConfig
import com.example.model.GeminiModel
import com.example.model.ModelTarget
import com.example.model.ProjectColorTag
import com.example.model.PromptCategory
import com.example.model.ProviderProtocol
import com.example.model.StudioProject
import com.example.ui.theme.StudioMonoFontFamily
import com.example.viewmodel.ProviderTestState
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(
    title: String = "Select Model",
    selectedTarget: ModelTarget,
    customProviders: List<CustomProviderConfig>,
    savedKeyProviderIds: Set<String>,
    onSelectTarget: (ModelTarget) -> Unit,
    onAddCustomProvider: () -> Unit,
    onEditCustomProvider: (CustomProviderConfig) -> Unit,
    onDeleteCustomProvider: (CustomProviderConfig) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Run built-in Gemini models via Firebase AI or connect your own custom provider API.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "GEMINI (FIREBASE AI)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            GeminiModel.entries.forEach { model ->
                val isSelected = selectedTarget is ModelTarget.BuiltInGemini && selectedTarget.model == model
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("model_option_${model.id}")
                        .clickable {
                            onSelectTarget(ModelTarget.BuiltInGemini(model))
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = model.displayName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Surface(
                                    color = if (model.requiresBilling) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    shape = MaterialTheme.shapes.extraSmall
                                ) {
                                    Text(
                                        text = model.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (model.requiresBilling) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = model.id,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = model.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Selected model",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CUSTOM API PROVIDERS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onAddCustomProvider,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_custom_provider_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add API")
                }
            }

            if (customProviders.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onAddCustomProvider() }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Hub,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connect OpenAI, Anthropic, OpenRouter, or Groq",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Add any HTTPS OpenAI-compatible or Anthropic endpoint. Your API key stays encrypted on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                customProviders.forEach { provider ->
                    val isSelected = selectedTarget is ModelTarget.CustomProvider &&
                        selectedTarget.config.id == provider.id
                    val hasKey = savedKeyProviderIds.contains(provider.id)
                    val protocol = ProviderProtocol.fromId(provider.protocol)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("custom_provider_option_${provider.id}")
                            .clickable {
                                onSelectTarget(ModelTarget.CustomProvider(provider))
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = provider.name.ifBlank { provider.modelId },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = MaterialTheme.shapes.extraSmall
                                    ) {
                                        Text(
                                            text = if (protocol == ProviderProtocol.ANTHROPIC) "Anthropic" else "OpenAI API",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = provider.modelId,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = StudioMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (hasKey) Icons.Filled.Lock else Icons.Filled.Key,
                                        contentDescription = null,
                                        tint = if (hasKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (hasKey) "Key encrypted on device" else "Key missing on this device",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasKey) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            IconButton(
                                onClick = { onEditCustomProvider(provider) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("edit_custom_provider_${provider.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit custom provider",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteCustomProvider(provider) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("delete_custom_provider_${provider.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete custom provider",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selected provider",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomProviderDialog(
    initialConfig: CustomProviderConfig? = null,
    hasSavedKey: Boolean = false,
    testState: ProviderTestState = ProviderTestState.Idle,
    onTestConnection: (ProviderProtocol, String, String, String) -> Unit,
    onClearTestState: () -> Unit,
    onSave: (String, ProviderProtocol, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialConfig) { mutableStateOf(initialConfig?.name.orEmpty()) }
    var protocol by remember(initialConfig) {
        mutableStateOf(
            initialConfig?.let { ProviderProtocol.fromId(it.protocol) }
                ?: ProviderProtocol.OPENAI_COMPATIBLE
        )
    }
    var baseUrl by remember(initialConfig) {
        mutableStateOf(initialConfig?.baseUrl?.ifBlank { "https://api.openai.com/v1" } ?: "https://api.openai.com/v1")
    }
    var modelId by remember(initialConfig) {
        mutableStateOf(initialConfig?.modelId?.ifBlank { "gpt-4o-mini" } ?: "gpt-4o-mini")
    }
    var apiKey by remember(initialConfig) { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }

    val urlValidation = remember(baseUrl) {
        CustomProviderProtocolParser.validateHttpsBaseUrl(baseUrl)
    }
    val canSave = modelId.isNotBlank() &&
        urlValidation.isSuccess &&
        (apiKey.isNotBlank() || hasSavedKey)

    AlertDialog(
        onDismissRequest = {
            onClearTestState()
            onDismiss()
        },
        title = {
            Text(
                text = if (initialConfig == null) "Add Custom API Provider" else "Edit Custom API Provider",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Quick Presets",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BuiltInCustomProviderPresets.forEach { preset ->
                        FilterChip(
                            selected = baseUrl.trim().trimEnd('/') == preset.baseUrl &&
                                protocol == preset.protocol,
                            onClick = {
                                name = preset.defaultName
                                protocol = preset.protocol
                                baseUrl = preset.baseUrl
                                if (preset.defaultModelId.isNotBlank()) {
                                    modelId = preset.defaultModelId
                                }
                                onClearTestState()
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("provider_preset_${preset.id}")
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Display Label") },
                    placeholder = { Text("e.g., OpenAI GPT-4o Mini") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_provider_name_input")
                )

                Text(
                    text = "API Protocol",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProviderProtocol.entries.forEach { proto ->
                        FilterChip(
                            selected = protocol == proto,
                            onClick = {
                                protocol = proto
                                onClearTestState()
                            },
                            label = { Text(proto.displayName) },
                            modifier = Modifier.testTag("provider_protocol_${proto.id}")
                        )
                    }
                }
                Text(
                    text = protocol.endpointHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        if (it.length <= 300) baseUrl = it
                        onClearTestState()
                    },
                    label = { Text("HTTPS Base URL") },
                    placeholder = { Text("https://api.openai.com/v1") },
                    isError = baseUrl.isNotBlank() && urlValidation.isFailure,
                    supportingText = {
                        val err = urlValidation.exceptionOrNull()?.message
                        if (baseUrl.isNotBlank() && err != null) {
                            Text(err)
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = StudioMonoFontFamily, fontSize = 13.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_provider_url_input")
                )

                OutlinedTextField(
                    value = modelId,
                    onValueChange = {
                        if (it.length <= 128) modelId = it
                        onClearTestState()
                    },
                    label = { Text("Model ID") },
                    placeholder = { Text("gpt-4o-mini or claude-3-7-sonnet-latest") },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = StudioMonoFontFamily, fontSize = 13.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_provider_model_input")
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        onClearTestState()
                    },
                    label = {
                        Text(if (hasSavedKey) "API Key (leave blank to keep saved)" else "API Key")
                    },
                    placeholder = {
                        Text(if (hasSavedKey) "•••••••• (stored encrypted on device)" else "sk-…")
                    },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                            )
                        }
                    },
                    supportingText = {
                        Text("Encrypted on-device via Android Keystore. Never synced to cloud.")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_provider_key_input")
                )

                OutlinedButton(
                    onClick = {
                        onTestConnection(protocol, baseUrl, modelId, apiKey)
                    },
                    enabled = urlValidation.isSuccess &&
                        modelId.isNotBlank() &&
                        (apiKey.isNotBlank() || hasSavedKey) &&
                        testState !is ProviderTestState.Testing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("test_custom_provider_button")
                ) {
                    if (testState is ProviderTestState.Testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Testing Connection…")
                    } else {
                        Text("Test Connection")
                    }
                }

                when (testState) {
                    is ProviderTestState.Success -> {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = testState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    is ProviderTestState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = testState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    else -> Unit
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolvedName = name.trim().ifBlank { modelId.trim() }
                    onSave(resolvedName, protocol, baseUrl, modelId, apiKey)
                },
                enabled = canSave,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_save_custom_provider_button")
            ) {
                Text(if (initialConfig == null) "Save Provider" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onClearTestState()
                    onDismiss()
                },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemInstructionSheet(
    currentInstruction: String,
    onSaveInstruction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(currentInstruction) { mutableStateOf(currentInstruction) }
    val presets = remember {
        listOf(
            "Kotlin Architect" to "You are a senior Android & Jetpack Compose architect. Write concise, idiomatic Kotlin with Material 3 best practices.",
            "Concise Analyst" to "Respond with bullet points under 15 words each. Prioritize precision and clarity.",
            "Debug Assistant" to "Diagnose root causes step by step, explain why the failure occurred, and provide a minimal fix."
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.system_instruction_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Steer tone, role, constraints, and formatting across every turn.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (label, text) ->
                    FilterChip(
                        selected = draft.trim() == text,
                        onClick = { draft = text },
                        label = { Text(label) },
                        modifier = Modifier.testTag("system_preset_$label")
                    )
                }
            }

            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 4000) draft = it },
                label = { Text("System Prompt") },
                placeholder = { Text("e.g., You are an expert code reviewer…") },
                minLines = 4,
                maxLines = 8,
                textStyle = TextStyle(
                    fontFamily = StudioMonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("system_instruction_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { draft = "" },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Clear")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onSaveInstruction(draft)
                            onDismiss()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("apply_system_instruction_button")
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunParametersSheet(
    temperature: Double,
    topP: Double,
    maxOutputTokens: Int,
    jsonMode: Boolean,
    showJsonToggle: Boolean = true,
    onApply: (Double, Double, Int, Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftTemp by remember(temperature) { mutableDoubleStateOf(temperature) }
    var draftTopP by remember(topP) { mutableDoubleStateOf(topP) }
    var draftMaxTokens by remember(maxOutputTokens) { mutableIntStateOf(maxOutputTokens) }
    var draftJsonMode by remember(jsonMode) { mutableStateOf(jsonMode) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.run_settings_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                TextButton(
                    onClick = {
                        onReset()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("reset_parameters_button")
                ) {
                    Text("Reset Defaults")
                }
            }

            ParameterSliderRow(
                title = "Temperature",
                subtitle = "Higher values increase creativity; 0.0 is deterministic.",
                valueText = String.format(Locale.US, "%.2f", draftTemp),
                value = draftTemp.toFloat(),
                range = 0f..2f,
                onValueChange = { draftTemp = ((it * 20).roundToInt() / 20.0) },
                testTag = "temperature_slider"
            )

            ParameterSliderRow(
                title = "Top-P",
                subtitle = "Nucleus sampling probability threshold.",
                valueText = String.format(Locale.US, "%.2f", draftTopP),
                value = draftTopP.toFloat(),
                range = 0.05f..1f,
                onValueChange = { draftTopP = ((it * 20).roundToInt() / 20.0).coerceIn(0.05, 1.0) },
                testTag = "top_p_slider"
            )

            ParameterSliderRow(
                title = "Max Output Tokens",
                subtitle = "Upper limit on generated response length.",
                valueText = "$draftMaxTokens",
                value = draftMaxTokens.toFloat(),
                range = 128f..8192f,
                onValueChange = { draftMaxTokens = ((it / 128f).roundToInt() * 128).coerceIn(128, 8192) },
                testTag = "max_tokens_slider"
            )

            if (showJsonToggle) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Structured JSON Schema",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Enforce { summary, keyPoints, actionItems, confidence } output.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = draftJsonMode,
                            onCheckedChange = { draftJsonMode = it },
                            modifier = Modifier.testTag("json_mode_switch")
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onApply(draftTemp, draftTopP, draftMaxTokens, draftJsonMode)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("apply_parameters_button")
            ) {
                Text("Save Run Settings")
            }
        }
    }
}

@Composable
private fun ParameterSliderRow(
    title: String,
    subtitle: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.extraSmall
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
fun SavePromptDialog(
    dialogTitle: String = stringResource(R.string.save_prompt_title),
    initialTitle: String,
    initialCategory: PromptCategory,
    initialProjectId: String,
    projects: List<StudioProject>,
    confirmLabel: String,
    onConfirm: (String, PromptCategory, String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var category by remember(initialCategory) { mutableStateOf(initialCategory) }
    var selectedProjectId by remember(initialProjectId) { mutableStateOf(initialProjectId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = dialogTitle,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 120) title = it },
                    label = { Text("Prompt Chain Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_prompt_title_input")
                )

                Text(
                    text = "Assign to Project",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedProjectId.isBlank(),
                        onClick = { selectedProjectId = "" },
                        label = { Text("General") },
                        modifier = Modifier.testTag("project_assign_none")
                    )
                    projects.forEach { project ->
                        FilterChip(
                            selected = selectedProjectId == project.id,
                            onClick = { selectedProjectId = project.id },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = Color(ProjectColorTag.fromLabel(project.colorTag).accentHex),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(project.name) },
                            modifier = Modifier.testTag("project_assign_${project.id}")
                        )
                    }
                }

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PromptCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("category_chip_${cat.label}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, category, selectedProjectId) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_save_prompt_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ProjectEditorDialog(
    dialogTitle: String,
    initialName: String = "",
    initialDescription: String = "",
    initialColorTag: ProjectColorTag = ProjectColorTag.COBALT,
    initialModel: GeminiModel = GeminiModel.FLASH_3_8,
    initialTemperature: Double = 0.7,
    confirmLabel: String,
    onConfirm: (String, String, ProjectColorTag, GeminiModel, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var colorTag by remember(initialColorTag) { mutableStateOf(initialColorTag) }
    var model by remember(initialModel) { mutableStateOf(initialModel) }
    var temperature by remember(initialTemperature) { mutableDoubleStateOf(initialTemperature) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = dialogTitle, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = { Text("Project Name") },
                    placeholder = { Text("e.g., Onboarding Assistant") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_name_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 300) description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("What prompt chains live in this project?") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_description_input")
                )

                Text(text = "Accent Color", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProjectColorTag.entries.forEach { tag ->
                        FilterChip(
                            selected = colorTag == tag,
                            onClick = { colorTag = tag },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .background(Color(tag.accentHex), CircleShape)
                                )
                            },
                            label = { Text(tag.label) },
                            modifier = Modifier.testTag("project_color_${tag.label}")
                        )
                    }
                }

                Text(text = "Default Model", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GeminiModel.entries.forEach { m ->
                        FilterChip(
                            selected = model == m,
                            onClick = { model = m },
                            label = { Text(m.shortName) },
                            modifier = Modifier.testTag("project_model_${m.id}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Default Temperature", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = String.format(Locale.US, "%.2f", temperature),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Slider(
                    value = temperature.toFloat(),
                    onValueChange = { temperature = ((it * 20).roundToInt() / 20.0) },
                    valueRange = 0f..2f,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, description, colorTag, model, temperature) },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_project_editor_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}

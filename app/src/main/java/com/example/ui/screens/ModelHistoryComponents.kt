package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Token
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CustomProviderConfig
import com.example.model.GeminiModel
import com.example.model.ModelRunHistory
import com.example.model.ModelTarget
import com.example.model.TokenCounterState
import com.example.model.UiState
import com.example.model.resolveModelShortLabel
import com.example.ui.theme.StudioMonoFontFamily
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

fun formatTokenCount(count: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(count)

fun formatTokenCount(count: Long): String = NumberFormat.getIntegerInstance(Locale.US).format(count)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TokenDetailsSheet(
    target: ModelTarget,
    tokenCounter: TokenCounterState,
    maxOutputTokens: Int,
    onRefreshCount: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Token,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Token Counter",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }

                TextButton(
                    onClick = onRefreshCount,
                    enabled = !tokenCounter.isCountingDraft,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_token_count_button")
                ) {
                    if (tokenCounter.isCountingDraft) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Recount tokens",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Count")
                }
            }

            // Draft Input Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Next Request Input",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Surface(
                            color = if (tokenCounter.isDraftExact) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Text(
                                text = when {
                                    tokenCounter.isCountingDraft -> "Counting…"
                                    tokenCounter.isDraftExact -> "Exact (${target.shortName})"
                                    else -> "Estimated (${target.shortName})"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tokenCounter.isDraftExact) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${formatTokenCount(tokenCounter.draftInputTokens)} tokens",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = StudioMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Includes system instruction, active turn history, draft prompt, and attached images.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Active Session Totals
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TokenMetricTile(
                    label = "Session In",
                    value = formatTokenCount(tokenCounter.sessionPromptTokens),
                    modifier = Modifier.weight(1f)
                )
                TokenMetricTile(
                    label = "Session Out",
                    value = formatTokenCount(tokenCounter.sessionOutputTokens),
                    modifier = Modifier.weight(1f)
                )
                TokenMetricTile(
                    label = "Total",
                    value = formatTokenCount(tokenCounter.sessionTotalTokens),
                    modifier = Modifier.weight(1f)
                )
            }

            // Context Window Budget
            val usedContext = tokenCounter.draftInputTokens
            val windowSize = target.contextWindowTokens.coerceAtLeast(1)
            val fraction = (usedContext.toFloat() / windowSize.toFloat()).coerceIn(0f, 1f)

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Context Window Budget",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${formatTokenCount(usedContext)} / ${formatTokenCount(windowSize)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = StudioMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Max output configured: ${formatTokenCount(maxOutputTokens)} tokens per reply.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
            ) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun TokenMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = StudioMonoFontFamily
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelHistorySheet(
    historyState: UiState<List<ModelRunHistory>>,
    customProviders: List<CustomProviderConfig> = emptyList(),
    onReplayRun: (ModelRunHistory) -> Unit,
    onDeleteRun: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Model History",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Close")
                }
            }

            ModelHistoryContent(
                historyState = historyState,
                customProviders = customProviders,
                onReplayRun = { run ->
                    onReplayRun(run)
                    onDismiss()
                },
                onDeleteRun = onDeleteRun,
                onClearAll = onClearAll,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun ModelHistoryContent(
    historyState: UiState<List<ModelRunHistory>>,
    customProviders: List<CustomProviderConfig> = emptyList(),
    onReplayRun: (ModelRunHistory) -> Unit,
    onDeleteRun: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterOption by remember { mutableStateOf("All") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filterOptions = remember {
        listOf("All", "Studio", "Compare", "Custom") + GeminiModel.entries.map { it.shortName }
    }

    val allRuns = (historyState as? UiState.Success)?.data.orEmpty()
    val totalTokensAllRuns = remember(allRuns) { allRuns.sumOf { it.totalTokens } }
    val avgLatencySec = remember(allRuns) {
        if (allRuns.isEmpty()) 0f else allRuns.map { it.latencyMs }.average().toFloat() / 1000f
    }

    Column(modifier = modifier) {
        // Aggregate Token & Run Summary Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TokenMetricTile(
                label = "Runs",
                value = "${allRuns.size}",
                modifier = Modifier.weight(1f)
            )
            TokenMetricTile(
                label = "Tokens Used",
                value = formatTokenCount(totalTokensAllRuns),
                modifier = Modifier.weight(1.3f)
            )
            TokenMetricTile(
                label = "Avg Latency",
                value = if (allRuns.isEmpty()) "—" else "${String.format(Locale.US, "%.1fs", avgLatencySec)}",
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search model runs…") },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .weight(1f)
                    .testTag("history_search_input")
            )
            if (allRuns.isNotEmpty()) {
                IconButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("clear_model_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_history),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filterOptions.forEach { option ->
                FilterChip(
                    selected = filterOption == option,
                    onClick = { filterOption = option },
                    label = { Text(option) },
                    modifier = Modifier.testTag("history_filter_$option")
                )
            }
        }

        when (historyState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = historyState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            is UiState.Success -> {
                val filtered = remember(historyState.data, searchQuery, filterOption) {
                    val q = searchQuery.trim()
                    historyState.data.filter { run ->
                        val builtIn = GeminiModel.fromIdOrNull(run.modelId)
                        val matchesFilter = when (filterOption) {
                            "All" -> true
                            "Studio", "Compare" -> run.sourceMode == filterOption
                            "Custom" -> builtIn == null
                            else -> builtIn?.shortName == filterOption
                        }
                        val matchesSearch = q.isEmpty() ||
                            run.promptPreview.contains(q, ignoreCase = true) ||
                            run.responsePreview.contains(q, ignoreCase = true) ||
                            run.modelId.contains(q, ignoreCase = true)
                        matchesFilter && matchesSearch
                    }
                }

                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (allRuns.isEmpty()) "No model runs recorded yet" else "No matching runs",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Every Studio and Compare execution is automatically logged here with its model config, latency, and token usage.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { it.id }) { run ->
                            ModelRunHistoryCard(
                                run = run,
                                modelLabel = resolveModelShortLabel(run.modelId, customProviders),
                                onReplay = { onReplayRun(run) },
                                onDelete = { onDeleteRun(run.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Model History") },
            text = { Text("Remove all ${allRuns.size} logged model runs from your account?") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ModelRunHistoryCard(
    run: ModelRunHistory,
    modelLabel: String,
    onReplay: () -> Unit,
    onDelete: () -> Unit
) {
    val isError = run.status == "error"
    val timeFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    val timeText = run.createdAt?.toDate()?.let { timeFormat.format(it) } ?: "Just now"

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            1.dp,
            if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_run_card_${run.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                if (isError) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary,
                                CircleShape
                            )
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = modelLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (run.sourceMode == "Compare") {
                                    Icons.Filled.CompareArrows
                                } else {
                                    Icons.Filled.AutoAwesome
                                },
                                contentDescription = null,
                                modifier = Modifier.size(11.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = run.sourceMode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete history entry",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = run.promptPreview,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (run.responsePreview.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = run.responsePreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatTokenCount(run.totalTokens)} tok (${run.promptTokens}→${run.outputTokens}) • ${String.format(Locale.US, "%.2fs", run.latencyMs / 1000f)} • T ${String.format(Locale.US, "%.1f", run.temperature)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = StudioMonoFontFamily
                    ),
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                TextButton(
                    onClick = onReplay,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("replay_run_button_${run.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Replay")
                }
            }
        }
    }
}

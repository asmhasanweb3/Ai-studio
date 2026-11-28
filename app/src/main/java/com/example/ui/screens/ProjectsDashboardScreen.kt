package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BuiltInPromptTemplates
import com.example.model.CustomProviderConfig
import com.example.model.GeminiModel
import com.example.model.ModelRunHistory
import com.example.model.ProjectColorTag
import com.example.model.PromptCategory
import com.example.model.PromptTemplate
import com.example.model.SavedPrompt
import com.example.model.StudioProject
import com.example.model.UiState
import com.example.model.resolveModelShortLabel

@Composable
fun ProjectsDashboardScreen(
    projectsState: UiState<List<StudioProject>>,
    savedPromptsState: UiState<List<SavedPrompt>>,
    historyState: UiState<List<ModelRunHistory>>,
    customProviders: List<CustomProviderConfig> = emptyList(),
    onCreateProject: (String, String, ProjectColorTag, GeminiModel, Double) -> Unit,
    onUpdateProject: (String, String, String, ProjectColorTag, GeminiModel, Double) -> Unit,
    onToggleProjectStar: (StudioProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onNewChainInProject: (StudioProject) -> Unit,
    onOpenSavedPrompt: (SavedPrompt) -> Unit,
    onUseTemplate: (PromptTemplate) -> Unit,
    onTogglePromptStar: (SavedPrompt) -> Unit,
    onRenameAndOrganizePrompt: (SavedPrompt, String, PromptCategory, String) -> Unit,
    onDeletePrompt: (String) -> Unit,
    onReplayModelRun: (ModelRunHistory) -> Unit,
    onDeleteModelRun: (String) -> Unit,
    onClearModelHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeProjectId by remember { mutableStateOf<String?>(null) }
    var projectSearch by remember { mutableStateOf("") }
    var chainSearch by remember { mutableStateOf("") }
    var chainFilter by remember { mutableStateOf("All") }

    var showCreateProjectDialog by remember { mutableStateOf(false) }
    var projectToEdit by remember { mutableStateOf<StudioProject?>(null) }
    var projectToDelete by remember { mutableStateOf<StudioProject?>(null) }
    var promptToEdit by remember { mutableStateOf<SavedPrompt?>(null) }
    var promptToDelete by remember { mutableStateOf<SavedPrompt?>(null) }

    val allProjects = (projectsState as? UiState.Success)?.data.orEmpty()
    val allPrompts = (savedPromptsState as? UiState.Success)?.data.orEmpty()
    val selectedProject = remember(allProjects, activeProjectId) {
        allProjects.firstOrNull { it.id == activeProjectId }
    }

    if (selectedProject != null && selectedTab == 0) {
        BackHandler { activeProjectId = null }
    }

    val chainFilterOptions = remember {
        listOf("All", "Starred", "Unassigned") + PromptCategory.entries.map { it.label }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Dashboard Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Projects Dashboard",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Organize AI prompt chains and model configs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    FilledTonalButton(
                        onClick = { showCreateProjectDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("create_project_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CreateNewFolder,
                            contentDescription = stringResource(R.string.cd_create_project),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Project")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // KPI Overview Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardStatPill(
                        label = "Projects",
                        value = "${allProjects.size}",
                        modifier = Modifier.weight(1f)
                    )
                    DashboardStatPill(
                        label = "Chains",
                        value = "${allPrompts.size}",
                        modifier = Modifier.weight(1f)
                    )
                    DashboardStatPill(
                        label = "Starred",
                        value = "${allProjects.count { it.starred } + allPrompts.count { it.starred }}",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Projects", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("tab_projects")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            activeProjectId = null
                        },
                        text = { Text("Chains", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("tab_all_chains")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = {
                            selectedTab = 2
                            activeProjectId = null
                        },
                        text = { Text("History", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("tab_model_history")
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = {
                            selectedTab = 3
                            activeProjectId = null
                        },
                        text = { Text("Templates", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("tab_templates")
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> {
                if (selectedProject != null) {
                    ProjectDetailWorkspace(
                        project = selectedProject,
                        projectPrompts = allPrompts
                            .filter { it.projectId == selectedProject.id }
                            .sortedBy { it.chainOrder },
                        onBack = { activeProjectId = null },
                        onEditProject = { projectToEdit = selectedProject },
                        onDeleteProject = { projectToDelete = selectedProject },
                        onNewChainInProject = { onNewChainInProject(selectedProject) },
                        onOpenPrompt = onOpenSavedPrompt,
                        onTogglePromptStar = onTogglePromptStar,
                        onOrganizePrompt = { promptToEdit = it },
                        onDeletePrompt = { promptToDelete = it },
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    )
                } else {
                    ProjectsOverviewTab(
                        projectsState = projectsState,
                        allPrompts = allPrompts,
                        searchQuery = projectSearch,
                        onSearchChange = { projectSearch = it },
                        onOpenProject = { activeProjectId = it.id },
                        onToggleStar = onToggleProjectStar,
                        onEditProject = { projectToEdit = it },
                        onDeleteProject = { projectToDelete = it },
                        onCreateProjectClick = { showCreateProjectDialog = true },
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    )
                }
            }

            1 -> {
                AllPromptChainsTab(
                    savedPromptsState = savedPromptsState,
                    projects = allProjects,
                    searchQuery = chainSearch,
                    onSearchChange = { chainSearch = it },
                    filterMode = chainFilter,
                    filterOptions = chainFilterOptions,
                    onFilterChange = { chainFilter = it },
                    onOpenPrompt = onOpenSavedPrompt,
                    onToggleStar = onTogglePromptStar,
                    onOrganizePrompt = { promptToEdit = it },
                    onDeletePrompt = { promptToDelete = it },
                    onBrowseTemplates = { selectedTab = 3 },
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                )
            }

            2 -> {
                ModelHistoryContent(
                    historyState = historyState,
                    customProviders = customProviders,
                    onReplayRun = onReplayModelRun,
                    onDeleteRun = onDeleteModelRun,
                    onClearAll = onClearModelHistory,
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                )
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                ) {
                    items(BuiltInPromptTemplates, key = { it.id }) { template ->
                        TemplateCard(
                            template = template,
                            onUse = { onUseTemplate(template) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateProjectDialog) {
        ProjectEditorDialog(
            dialogTitle = "Create Project",
            confirmLabel = "Create",
            onConfirm = { name, desc, color, model, temp ->
                onCreateProject(name, desc, color, model, temp)
                showCreateProjectDialog = false
            },
            onDismiss = { showCreateProjectDialog = false }
        )
    }

    projectToEdit?.let { target ->
        ProjectEditorDialog(
            dialogTitle = "Edit & Rename Project",
            initialName = target.name,
            initialDescription = target.description,
            initialColorTag = ProjectColorTag.fromLabel(target.colorTag),
            initialModel = GeminiModel.fromId(target.defaultModelId),
            initialTemperature = target.defaultTemperature,
            confirmLabel = "Save Changes",
            onConfirm = { name, desc, color, model, temp ->
                onUpdateProject(target.id, name, desc, color, model, temp)
                projectToEdit = null
            },
            onDismiss = { projectToEdit = null }
        )
    }

    projectToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            title = { Text("Delete Project") },
            text = {
                Text("Delete \"${target.name}\"? Any prompt chains inside will remain saved in your Prompt Chains tab.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (activeProjectId == target.id) activeProjectId = null
                        onDeleteProject(target.id)
                        projectToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_delete_project_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { projectToDelete = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    promptToEdit?.let { target ->
        SavePromptDialog(
            dialogTitle = "Rename & Organize Chain",
            initialTitle = target.title,
            initialCategory = PromptCategory.fromLabel(target.category),
            initialProjectId = target.projectId,
            projects = allProjects,
            confirmLabel = "Update",
            onConfirm = { newTitle, newCat, newProjId ->
                onRenameAndOrganizePrompt(target, newTitle, newCat, newProjId)
                promptToEdit = null
            },
            onDismiss = { promptToEdit = null }
        )
    }

    promptToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { promptToDelete = null },
            title = { Text("Delete Prompt Chain") },
            text = { Text("Remove \"${target.title}\" and its conversation history?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePrompt(target.id)
                        promptToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_delete_prompt_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { promptToDelete = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DashboardStatPill(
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
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ProjectsOverviewTab(
    projectsState: UiState<List<StudioProject>>,
    allPrompts: List<SavedPrompt>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenProject: (StudioProject) -> Unit,
    onToggleStar: (StudioProject) -> Unit,
    onEditProject: (StudioProject) -> Unit,
    onDeleteProject: (StudioProject) -> Unit,
    onCreateProjectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Search projects…") },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("projects_search_input")
        )

        when (projectsState) {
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
                        text = projectsState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            is UiState.Success -> {
                val filtered = remember(projectsState.data, searchQuery) {
                    val q = searchQuery.trim()
                    if (q.isEmpty()) projectsState.data
                    else projectsState.data.filter {
                        it.name.contains(q, ignoreCase = true) ||
                            it.description.contains(q, ignoreCase = true)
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
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (projectsState.data.isEmpty()) "No projects yet" else "No matching projects",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Group related AI prompt chains and model settings into dedicated projects.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (projectsState.data.isEmpty()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onCreateProjectClick,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Create First Project")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { it.id }) { project ->
                            val chainCount = allPrompts.count { it.projectId == project.id }
                            ProjectCard(
                                project = project,
                                chainCount = chainCount,
                                onOpen = { onOpenProject(project) },
                                onToggleStar = { onToggleStar(project) },
                                onEdit = { onEditProject(project) },
                                onDelete = { onDeleteProject(project) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: StudioProject,
    chainCount: Int,
    onOpen: () -> Unit,
    onToggleStar: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = Color(ProjectColorTag.fromLabel(project.colorTag).accentHex)
    val defaultModel = GeminiModel.fromId(project.defaultModelId)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${project.id}")
            .clickable { onOpen() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$chainCount prompt ${if (chainCount == 1) "chain" else "chains"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleStar,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (project.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.cd_toggle_star),
                            tint = if (project.starred) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("edit_project_${project.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit project",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("delete_project_${project.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete project",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            if (project.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Text(
                        text = "${defaultModel.shortName} • T ${String.format("%.1f", project.defaultTemperature)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = "Open Workspace →",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ProjectDetailWorkspace(
    project: StudioProject,
    projectPrompts: List<SavedPrompt>,
    onBack: () -> Unit,
    onEditProject: () -> Unit,
    onDeleteProject: () -> Unit,
    onNewChainInProject: () -> Unit,
    onOpenPrompt: (SavedPrompt) -> Unit,
    onTogglePromptStar: (SavedPrompt) -> Unit,
    onOrganizePrompt: (SavedPrompt) -> Unit,
    onDeletePrompt: (SavedPrompt) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(ProjectColorTag.fromLabel(project.colorTag).accentHex)
    val defaultModel = GeminiModel.fromId(project.defaultModelId)

    Column(modifier = modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to projects",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("All Projects")
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onEditProject, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(imageVector = Icons.Filled.Edit, contentDescription = "Rename or edit project")
                }
                IconButton(onClick = onDeleteProject, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete project",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(accent, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                if (project.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = project.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Default: ${defaultModel.shortName} • T ${String.format("%.1f", project.defaultTemperature)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Button(
                        onClick = onNewChainInProject,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("new_chain_in_project_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Chain")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "PROMPT CHAINS (${projectPrompts.size})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (projectPrompts.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "No prompt chains in this project yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap \"New Chain\" above or move existing chains from Prompt Chains.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(projectPrompts, key = { it.id }) { prompt ->
                    SavedPromptCard(
                        prompt = prompt,
                        projectName = null,
                        chainStepNumber = (prompt.chainOrder + 1).toInt(),
                        onOpen = { onOpenPrompt(prompt) },
                        onToggleStar = { onTogglePromptStar(prompt) },
                        onOrganize = { onOrganizePrompt(prompt) },
                        onDelete = { onDeletePrompt(prompt) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AllPromptChainsTab(
    savedPromptsState: UiState<List<SavedPrompt>>,
    projects: List<StudioProject>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    filterMode: String,
    filterOptions: List<String>,
    onFilterChange: (String) -> Unit,
    onOpenPrompt: (SavedPrompt) -> Unit,
    onToggleStar: (SavedPrompt) -> Unit,
    onOrganizePrompt: (SavedPrompt) -> Unit,
    onDeletePrompt: (SavedPrompt) -> Unit,
    onBrowseTemplates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val projectNamesById = remember(projects) {
        projects.associate { it.id to it.name }
    }

    Column(modifier = modifier) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Search prompt chains…") },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("library_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filterOptions.forEach { option ->
                FilterChip(
                    selected = filterMode == option,
                    onClick = { onFilterChange(option) },
                    label = { Text(option) },
                    modifier = Modifier.testTag("library_filter_$option")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (savedPromptsState) {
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
                        text = savedPromptsState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            is UiState.Success -> {
                val filtered = remember(savedPromptsState.data, searchQuery, filterMode) {
                    savedPromptsState.data.filter { prompt ->
                        val matchesFilter = when (filterMode) {
                            "All" -> true
                            "Starred" -> prompt.starred
                            "Unassigned" -> prompt.projectId.isBlank()
                            else -> prompt.category == filterMode
                        }
                        val q = searchQuery.trim()
                        val matchesQuery = q.isEmpty() ||
                            prompt.title.contains(q, ignoreCase = true) ||
                            prompt.promptText.contains(q, ignoreCase = true) ||
                            prompt.systemInstruction.contains(q, ignoreCase = true)
                        matchesFilter && matchesQuery
                    }
                }

                if (filtered.isEmpty()) {
                    EmptySavedPromptsState(
                        hasAnyPrompts = savedPromptsState.data.isNotEmpty(),
                        onBrowseTemplates = onBrowseTemplates
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { it.id }) { prompt ->
                            SavedPromptCard(
                                prompt = prompt,
                                projectName = projectNamesById[prompt.projectId],
                                chainStepNumber = null,
                                onOpen = { onOpenPrompt(prompt) },
                                onToggleStar = { onToggleStar(prompt) },
                                onOrganize = { onOrganizePrompt(prompt) },
                                onDelete = { onDeletePrompt(prompt) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedPromptCard(
    prompt: SavedPrompt,
    projectName: String?,
    chainStepNumber: Int?,
    onOpen: () -> Unit,
    onToggleStar: () -> Unit,
    onOrganize: () -> Unit,
    onDelete: () -> Unit
) {
    val modelLabel = resolveModelShortLabel(prompt.modelId)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_prompt_card_${prompt.id}")
            .clickable { onOpen() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (chainStepNumber != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "#$chainStepNumber",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = prompt.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = modelLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!projectName.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Text(
                                text = projectName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleStar,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("star_prompt_button")
                    ) {
                        Icon(
                            imageVector = if (prompt.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.cd_toggle_star),
                            tint = if (prompt.starred) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = onOrganize,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DriveFileMove,
                            contentDescription = "Rename or move to project",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("delete_prompt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_prompt),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = prompt.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val preview = prompt.lastResponsePreview.ifBlank { prompt.promptText }
            if (preview.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    text = "${prompt.turnCount} turns • T ${String.format("%.1f", prompt.temperature)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Open in Studio",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(
    template: PromptTemplate,
    onUse: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("template_card_${template.id}")
            .clickable { onUse() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = template.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = template.model.shortName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = template.title,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = template.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Load Template →",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun EmptySavedPromptsState(
    hasAnyPrompts: Boolean,
    onBrowseTemplates: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.BookmarkBorder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (hasAnyPrompts) "No matching prompt chains" else "No saved prompt chains yet",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasAnyPrompts) {
                "Try clearing your search or switching filters."
            } else {
                "Run a prompt in Studio and tap Save, or start with a template."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!hasAnyPrompts) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onBrowseTemplates,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Explore Templates")
            }
        }
    }
}

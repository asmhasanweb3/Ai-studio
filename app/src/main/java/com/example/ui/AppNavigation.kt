package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.data.CustomApiKeyVault
import com.example.data.CustomProviderService
import com.example.data.GeminiService
import com.example.data.StudioRepository
import com.example.model.UiState
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.ProjectsDashboardScreen
import com.example.ui.screens.WorkbenchScreen
import com.example.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

const val ROUTE_STUDIO = "studio"
const val ROUTE_COMPARE = "compare"
const val ROUTE_PROJECTS = "projects"
const val ROUTE_ACCOUNT = "account"

private data class StudioDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val studioDestinations = listOf(
    StudioDestination(
        route = ROUTE_STUDIO,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_studio"
    ),
    StudioDestination(
        route = ROUTE_COMPARE,
        labelRes = R.string.nav_compare,
        selectedIcon = Icons.Filled.CompareArrows,
        unselectedIcon = Icons.Outlined.CompareArrows,
        testTag = "nav_compare"
    ),
    StudioDestination(
        route = ROUTE_PROJECTS,
        labelRes = R.string.nav_projects,
        selectedIcon = Icons.Filled.Folder,
        unselectedIcon = Icons.Outlined.Folder,
        testTag = "nav_projects"
    ),
    StudioDestination(
        route = ROUTE_ACCOUNT,
        labelRes = R.string.nav_account,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person,
        testTag = "nav_account"
    )
)

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = auth.currentUser },
                onUnauthenticated = { /* Interactive AuthScreen remains active */ },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: StudioViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        val repository = StudioRepository(db)
                        StudioViewModel(
                            repository = repository,
                            geminiService = GeminiService(),
                            customProviderService = CustomProviderService(),
                            apiKeyVault = CustomApiKeyVault(app),
                            currentUserId = uid,
                            initialDisplayName = user.displayName.orEmpty()
                        )
                    }
                }
            )

            StudioAuthenticatedShell(
                viewModel = viewModel,
                displayName = user.displayName.orEmpty().ifBlank { "Studio Developer" },
                email = user.email.orEmpty(),
                photoUrl = user.photoUrl?.toString(),
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                }
            )
        }
    }
}

@Composable
private fun StudioAuthenticatedShell(
    viewModel: StudioViewModel,
    displayName: String,
    email: String,
    photoUrl: String?,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_STUDIO

    val workbenchState by viewModel.workbench.collectAsStateWithLifecycle()
    val compareState by viewModel.compareState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projects.collectAsStateWithLifecycle()
    val savedPromptsState by viewModel.savedPrompts.collectAsStateWithLifecycle()
    val modelRunHistoryState by viewModel.modelRunHistory.collectAsStateWithLifecycle()
    val customProviders by viewModel.customProviders.collectAsStateWithLifecycle()
    val savedKeyProviderIds by viewModel.savedKeyProviderIds.collectAsStateWithLifecycle()
    val providerTestState by viewModel.providerTestState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(snackbarMessage) {
        val message = snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val allProjects = (projectsState as? UiState.Success)?.data.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        studioDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        studioDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_STUDIO,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_STUDIO) {
                        WorkbenchScreen(
                            state = workbenchState,
                            projects = allProjects,
                            customProviders = customProviders,
                            savedKeyProviderIds = savedKeyProviderIds,
                            providerTestState = providerTestState,
                            historyState = modelRunHistoryState,
                            onInputChange = viewModel::updateComposerInput,
                            onSelectTarget = viewModel::selectTarget,
                            onTestCustomProvider = viewModel::testCustomProvider,
                            onClearProviderTestState = viewModel::clearProviderTestState,
                            onSaveCustomProvider = viewModel::saveCustomProvider,
                            onDeleteCustomProvider = viewModel::deleteCustomProvider,
                            onUpdateSystemInstruction = viewModel::updateSystemInstruction,
                            onUpdateParameters = viewModel::updateParameters,
                            onResetParameters = viewModel::resetParametersToDefaults,
                            onRefreshTokenCount = viewModel::refreshWorkbenchTokenCount,
                            onAttachUris = viewModel::attachImagesFromUris,
                            onRemoveImage = viewModel::removeAttachedImage,
                            onSendPrompt = viewModel::sendPrompt,
                            onStopGeneration = viewModel::stopGeneration,
                            onClearError = viewModel::clearError,
                            onSaveSession = viewModel::saveCurrentSession,
                            onNewSession = viewModel::startNewSession,
                            onReplayModelRun = viewModel::replayModelRunInStudio,
                            onDeleteModelRun = viewModel::deleteModelRun,
                            onClearModelHistory = viewModel::clearModelRunHistory,
                            onShowMessage = { msg ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(msg)
                                }
                            }
                        )
                    }

                    composable(ROUTE_COMPARE) {
                        CompareScreen(
                            state = compareState,
                            customProviders = customProviders,
                            savedKeyProviderIds = savedKeyProviderIds,
                            providerTestState = providerTestState,
                            historyState = modelRunHistoryState,
                            onSelectTargetA = viewModel::selectCompareTargetA,
                            onSelectTargetB = viewModel::selectCompareTargetB,
                            onTestCustomProvider = viewModel::testCustomProvider,
                            onClearProviderTestState = viewModel::clearProviderTestState,
                            onSaveCustomProvider = viewModel::saveCustomProvider,
                            onDeleteCustomProvider = viewModel::deleteCustomProvider,
                            onSwapModels = viewModel::swapCompareModels,
                            onInputChange = viewModel::updateCompareInput,
                            onUpdateSystemInstruction = viewModel::updateCompareSystemInstruction,
                            onUpdateParameters = viewModel::updateCompareParameters,
                            onToggleLayout = viewModel::toggleCompareLayout,
                            onAttachUris = viewModel::attachCompareImagesFromUris,
                            onRemoveImage = viewModel::removeCompareImage,
                            onRunComparison = viewModel::runSideBySideComparison,
                            onStopComparison = viewModel::stopComparison,
                            onPromoteToStudio = { slot ->
                                viewModel.promoteCompareOutputToStudio(slot)
                                navigateTo(ROUTE_STUDIO)
                            },
                            onReplayModelRun = { run ->
                                viewModel.replayModelRunInStudio(run)
                                navigateTo(ROUTE_STUDIO)
                            },
                            onDeleteModelRun = viewModel::deleteModelRun,
                            onClearModelHistory = viewModel::clearModelRunHistory,
                            onShowMessage = { msg ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(msg)
                                }
                            }
                        )
                    }

                    composable(ROUTE_PROJECTS) {
                        ProjectsDashboardScreen(
                            projectsState = projectsState,
                            savedPromptsState = savedPromptsState,
                            historyState = modelRunHistoryState,
                            customProviders = customProviders,
                            onCreateProject = viewModel::createProject,
                            onUpdateProject = viewModel::updateProject,
                            onToggleProjectStar = viewModel::toggleProjectStar,
                            onDeleteProject = viewModel::deleteProject,
                            onNewChainInProject = { project ->
                                viewModel.startNewSessionInProject(project)
                                navigateTo(ROUTE_STUDIO)
                            },
                            onOpenSavedPrompt = { prompt ->
                                viewModel.loadSavedPrompt(prompt) {
                                    navigateTo(ROUTE_STUDIO)
                                }
                            },
                            onUseTemplate = { template ->
                                viewModel.applyTemplate(template)
                                navigateTo(ROUTE_STUDIO)
                            },
                            onTogglePromptStar = viewModel::toggleStar,
                            onRenameAndOrganizePrompt = viewModel::renameAndOrganizePrompt,
                            onDeletePrompt = viewModel::deletePrompt,
                            onReplayModelRun = { run ->
                                viewModel.replayModelRunInStudio(run)
                                navigateTo(ROUTE_STUDIO)
                            },
                            onDeleteModelRun = viewModel::deleteModelRun,
                            onClearModelHistory = viewModel::clearModelRunHistory
                        )
                    }

                    composable(ROUTE_ACCOUNT) {
                        val savedCount = (savedPromptsState as? UiState.Success)?.data?.size ?: 0
                        AccountScreen(
                            displayName = displayName,
                            email = email,
                            photoUrl = photoUrl,
                            userProfile = userProfile,
                            savedPromptCount = savedCount,
                            customProviders = customProviders,
                            savedKeyProviderIds = savedKeyProviderIds,
                            providerTestState = providerTestState,
                            onTestCustomProvider = viewModel::testCustomProvider,
                            onClearProviderTestState = viewModel::clearProviderTestState,
                            onSaveCustomProvider = { existingId, name, protocol, url, modelId, key ->
                                viewModel.saveCustomProvider(existingId, name, protocol, url, modelId, key)
                            },
                            onDeleteCustomProvider = viewModel::deleteCustomProvider,
                            onSaveDefaults = viewModel::updateUserDefaults,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}

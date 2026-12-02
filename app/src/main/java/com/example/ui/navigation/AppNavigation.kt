package com.example.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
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
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.repository.LocalStudioRepository
import com.example.data.repository.StudioDataSource
import com.example.data.repository.StudioRepository
import com.example.services.AndroidTtsVoiceService
import com.example.services.GeminiImageService
import com.example.services.GeminiScriptService
import com.example.services.HybridVideoService
import com.example.services.OnDeviceMp4RenderService
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOutFromStudio
import com.example.ui.components.StudioSplashScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MyProjectsScreen
import com.example.ui.screens.ProjectStudioScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideoHistoryScreen
import com.example.ui.theme.DeepSkyContainer
import com.example.ui.theme.NeonSkyBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.ProjectStudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_PROJECTS = "projects"
const val ROUTE_HISTORY = "history"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_STUDIO = "studio/{projectId}"

private data class NavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val mainTabs = listOf(
    NavTab(ROUTE_DASHBOARD, "Create", Icons.Filled.AddCircle, "nav_dashboard"),
    NavTab(ROUTE_PROJECTS, "Projects", Icons.Filled.FolderOpen, "nav_projects"),
    NavTab(ROUTE_HISTORY, "History", Icons.Filled.History, "nav_history"),
    NavTab(ROUTE_SETTINGS, "Settings", Icons.Filled.Settings, "nav_settings")
)

@Composable
fun StudioAppRoot(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var showAuthScreen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(900L)
        showSplash = false
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = auth.currentUser },
            onUnauthenticated = {},
            scope = scope
        )
    }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val localRepository = remember(context) { LocalStudioRepository(context) }

    Box(modifier = Modifier.fillMaxSize()) {
        val user = currentUser
        if (showAuthScreen && user == null) {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = auth.currentUser
                    showAuthScreen = false
                },
                onContinueWithoutSignIn = { showAuthScreen = false }
            )
        } else {
            val isGuestMode = user == null
            val activeUserId = user?.uid ?: LocalStudioRepository.LOCAL_GUEST_UID
            val sessionKey = if (user != null) "cloud:${user.uid}" else "local_guest"
            key(sessionKey) {
                AuthenticatedStudioShell(
                    currentUserId = activeUserId,
                    isGuestMode = isGuestMode,
                    localRepository = localRepository,
                    onRequestSignIn = { showAuthScreen = true },
                    onSignedOut = {
                        currentUser = null
                        showAuthScreen = false
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            StudioSplashScreen()
        }
    }
}

@Composable
private fun AuthenticatedStudioShell(
    currentUserId: String,
    isGuestMode: Boolean,
    localRepository: LocalStudioRepository,
    onRequestSignIn: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val repository: StudioDataSource = remember(currentUserId, isGuestMode) {
        if (isGuestMode) {
            localRepository
        } else {
            val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            StudioRepository(db)
        }
    }

    val dashboardViewModel: DashboardViewModel = viewModel(
        key = "$currentUserId:$isGuestMode",
        factory = viewModelFactory {
            initializer {
                DashboardViewModel(repository, currentUserId)
            }
        }
    )

    val voiceService = remember(context) { AndroidTtsVoiceService(context) }
    DisposableEffect(voiceService) {
        onDispose { voiceService.release() }
    }

    val projectsState by dashboardViewModel.projectsState.collectAsStateWithLifecycle()
    val historyState by dashboardViewModel.historyState.collectAsStateWithLifecycle()
    val settings by dashboardViewModel.settingsState.collectAsStateWithLifecycle()
    val isCreating by dashboardViewModel.isCreating.collectAsStateWithLifecycle()
    val actionMessage by dashboardViewModel.actionMessage.collectAsStateWithLifecycle()

    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            dashboardViewModel.clearMessage()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showMainNav = currentRoute in mainTabs.map { it.route }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showMainNav && isWideScreen) {
                NavigationRail(
                    containerColor = StudioSurface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    mainTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = NeonSkyBlue,
                                selectedTextColor = NeonSkyBlue,
                                indicatorColor = DeepSkyContainer,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            ),
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }

            Scaffold(
                containerColor = ObsidianBg,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (showMainNav && !isWideScreen) {
                        NavigationBar(
                            containerColor = StudioSurface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            mainTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(tab.route) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = NeonSkyBlue,
                                        selectedTextColor = NeonSkyBlue,
                                        indicatorColor = DeepSkyContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_DASHBOARD,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable(ROUTE_DASHBOARD) {
                        DashboardScreen(
                            projectsState = projectsState,
                            settings = settings,
                            isCreating = isCreating,
                            isGuestMode = isGuestMode,
                            onOpenSignIn = onRequestSignIn,
                            onCreateProject = { topic, lang, aspect, duration ->
                                dashboardViewModel.createNewProject(topic, lang, aspect, duration) { newId ->
                                    navController.navigate("studio/$newId")
                                }
                            },
                            onOpenProject = { id -> navController.navigate("studio/$id") },
                            onNavigateProjects = { navigateTopLevel(ROUTE_PROJECTS) },
                            onNavigateHistory = { navigateTopLevel(ROUTE_HISTORY) },
                            onNavigateSettings = { navigateTopLevel(ROUTE_SETTINGS) }
                        )
                    }

                    composable(ROUTE_PROJECTS) {
                        MyProjectsScreen(
                            projectsState = projectsState,
                            onOpenProject = { id -> navController.navigate("studio/$id") },
                            onDeleteProject = { id -> dashboardViewModel.deleteProject(id) },
                            onCreateNewClicked = { navigateTopLevel(ROUTE_DASHBOARD) }
                        )
                    }

                    composable(ROUTE_HISTORY) {
                        VideoHistoryScreen(
                            historyState = historyState,
                            onDeleteHistory = { id -> dashboardViewModel.deleteHistoryItem(id) },
                            onFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            onSaveSettings = { updated -> dashboardViewModel.saveSettings(updated) },
                            onSignInRequested = onRequestSignIn,
                            onSignOut = {
                                signOutFromStudio(credentialManager, scope) {
                                    onSignedOut()
                                }
                            }
                        )
                    }

                    composable(
                        route = ROUTE_STUDIO,
                        arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                    ) { entry ->
                        val projectId = entry.arguments?.getString("projectId") ?: return@composable
                        val studioVm: ProjectStudioViewModel = viewModel(
                            key = "$currentUserId:$isGuestMode:$projectId",
                            factory = viewModelFactory {
                                initializer {
                                    val app = checkNotNull(this[APPLICATION_KEY])
                                    val imageService = GeminiImageService()
                                    ProjectStudioViewModel(
                                        repository = repository,
                                        scriptService = GeminiScriptService(app.applicationContext),
                                        imageService = imageService,
                                        videoService = HybridVideoService(imageService),
                                        voiceService = voiceService,
                                        renderService = OnDeviceMp4RenderService(),
                                        currentUserId = currentUserId,
                                        projectId = projectId
                                    )
                                }
                            }
                        )
                        ProjectStudioScreen(
                            viewModel = studioVm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

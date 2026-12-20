package com.example.ui.navigation

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.firebase.signOutGoogle
import com.example.ui.components.BusyOverlay
import com.example.ui.screens.AssessmentsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MaterialsScreen
import com.example.ui.screens.PerformanceScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.viewmodel.ActionBanner
import com.example.ui.viewmodel.MainViewModel

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val EXAM_FORGE_TABS = listOf(
    BottomTab("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    BottomTab("materials", "Materials", Icons.Rounded.Description, Icons.Outlined.Description),
    BottomTab("assessments", "Assessments", Icons.Rounded.Quiz, Icons.Outlined.Quiz),
    BottomTab("performance", "Performance", Icons.Rounded.Insights, Icons.Outlined.Insights),
    BottomTab("profile", "Profile", Icons.Rounded.Person, Icons.Outlined.Person)
)

@Composable
fun ExamForgeMainApp(
    userId: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: MainViewModel = viewModel(
        key = userId,
        factory = MainViewModel.Factory(context, userId)
    )

    val student by vm.student.collectAsStateWithLifecycle()
    val materials by vm.materials.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val quizzes by vm.quizzes.collectAsStateWithLifecycle()
    val attempts by vm.attempts.collectAsStateWithLifecycle()
    val activeAttempt by vm.latestActiveAttempt.collectAsStateWithLifecycle()
    val analytics by vm.analytics.collectAsStateWithLifecycle()
    val preferences by vm.preferences.collectAsStateWithLifecycle()
    val pendingSync by vm.pendingSyncItems.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()
    val storageBytes by vm.storageBytes.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val busyLabel by vm.busyLabel.collectAsStateWithLifecycle()
    val banner by vm.banner.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showChrome = currentRoute in EXAM_FORGE_TABS.map { it.route }

    val snackbarHostState = remember { SnackbarHostState() }
    var openUploadOnMaterials by remember { mutableStateOf(false) }
    var openGeneratorOnAssessments by remember { mutableStateOf(false) }
    var preselectedMaterialId by remember { mutableStateOf<String?>(null) }
    var preselectedTopic by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(banner) {
        val current = banner ?: return@LaunchedEffect
        val msg = when (current) {
            is ActionBanner.Info -> current.message
            is ActionBanner.Success -> current.message
            is ActionBanner.Error -> current.message
        }
        snackbarHostState.showSnackbar(msg)
        vm.clearBanner()
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo("home") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp && showChrome

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        EXAM_FORGE_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.route}")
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
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        EXAM_FORGE_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(navController = navController, startDestination = "home") {
                        composable("home") {
                            DashboardScreen(
                                student = student,
                                materials = materials,
                                attempts = attempts,
                                activeAttempt = activeAttempt,
                                analytics = analytics,
                                isOnline = isOnline,
                                onUploadClick = {
                                    openUploadOnMaterials = true
                                    navigateTab("materials")
                                },
                                onStartAssessmentClick = {
                                    openGeneratorOnAssessments = true
                                    navigateTab("assessments")
                                },
                                onResumeAttempt = { att ->
                                    navController.navigate("quiz/${att.id}/${att.quizId}")
                                },
                                onOpenAttemptResult = { att ->
                                    navController.navigate("results/${att.id}/${att.quizId}")
                                },
                                onPracticeTopic = { topic ->
                                    preselectedTopic = topic
                                    openGeneratorOnAssessments = true
                                    navigateTab("assessments")
                                },
                                onOpenMaterialsTab = { navigateTab("materials") },
                                onOpenPerformanceTab = { navigateTab("performance") }
                            )
                        }

                        composable("materials") {
                            MaterialsScreen(
                                materials = materials,
                                folders = folders,
                                formatBytes = vm::formatBytes,
                                createCameraFile = vm::createCameraCaptureFile,
                                openUploadOnLaunch = openUploadOnMaterials,
                                onUploadConsumed = { openUploadOnMaterials = false },
                                onUploadMaterial = { uri, title, subject, chapter, topic, desc, folderId, fmt ->
                                    vm.uploadMaterial(uri, title, subject, chapter, topic, desc, folderId, fmt)
                                },
                                onCreateFolder = vm::createFolder,
                                onRenameOrganize = vm::renameAndOrganizeMaterial,
                                onRetryAnalysis = vm::retryMaterialAnalysis,
                                onDeleteMaterial = vm::deleteMaterial,
                                onQuickGenerateQuiz = { mat ->
                                    preselectedMaterialId = mat.id
                                    openGeneratorOnAssessments = true
                                    navigateTab("assessments")
                                },
                                onNotify = vm::showInfo
                            )
                        }

                        composable("assessments") {
                            AssessmentsScreen(
                                materials = materials,
                                quizzes = quizzes,
                                attempts = attempts,
                                missedTopics = analytics.frequentlyMissedTopics.map { it.topic },
                                preselectedMaterialId = preselectedMaterialId,
                                preselectedTopic = preselectedTopic,
                                openGeneratorOnLaunch = openGeneratorOnAssessments,
                                onGeneratorLaunchConsumed = {
                                    openGeneratorOnAssessments = false
                                    preselectedMaterialId = null
                                    preselectedTopic = null
                                },
                                onGenerateAssessment = { title, matIds, count, diff, type, scope, detail, timed, mins, missed ->
                                    vm.generateAssessment(
                                        title, matIds, count, diff, type, scope, detail, timed, mins, missed
                                    ) { started ->
                                        navController.navigate("quiz/${started.id}/${started.quizId}")
                                    }
                                },
                                onResumeAttempt = { att ->
                                    navController.navigate("quiz/${att.id}/${att.quizId}")
                                },
                                onOpenAttemptResult = { att ->
                                    navController.navigate("results/${att.id}/${att.quizId}")
                                },
                                onRetakeQuiz = { qId ->
                                    vm.retakeQuiz(qId) { started ->
                                        navController.navigate("quiz/${started.id}/${started.quizId}")
                                    }
                                },
                                onDeleteQuiz = vm::deleteQuiz,
                                onGoToMaterials = { navigateTab("materials") }
                            )
                        }

                        composable("performance") {
                            PerformanceScreen(
                                analytics = analytics,
                                attempts = attempts,
                                onPracticeTopic = { topic ->
                                    preselectedTopic = topic
                                    openGeneratorOnAssessments = true
                                    navigateTab("assessments")
                                },
                                onOpenAttemptResult = { att ->
                                    navController.navigate("results/${att.id}/${att.quizId}")
                                },
                                onStartAssessment = {
                                    openGeneratorOnAssessments = true
                                    navigateTab("assessments")
                                }
                            )
                        }

                        composable("profile") {
                            ProfileScreen(
                                student = student,
                                preferences = preferences,
                                storageBytes = storageBytes,
                                pendingSyncCount = pendingSync.size,
                                isOnline = isOnline,
                                formatBytes = vm::formatBytes,
                                onUpdateFullName = vm::updateFullName,
                                onUpdatePhoto = vm::updateProfilePhoto,
                                onThemeModeChange = vm::setThemeMode,
                                onNotificationsChange = vm::setNotificationsEnabled,
                                onLanguageChange = vm::setLanguage,
                                onSyncNow = vm::triggerSyncNow,
                                onLogout = {
                                    signOutGoogle(credentialManager, scope, onSignedOut)
                                },
                                onDeleteAccount = {
                                    vm.deleteAccount {
                                        signOutGoogle(credentialManager, scope, onSignedOut)
                                    }
                                }
                            )
                        }

                        composable(
                            route = "quiz/{attemptId}/{quizId}",
                            arguments = listOf(
                                navArgument("attemptId") { type = NavType.StringType },
                                navArgument("quizId") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val attemptId = entry.arguments?.getString("attemptId").orEmpty()
                            val quizId = entry.arguments?.getString("quizId").orEmpty()
                            val attempt by vm.observeAttempt(attemptId).collectAsStateWithLifecycle(initialValue = null)
                            val questions by vm.observeQuestions(quizId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val savedAnswers by vm.observeAnswers(attemptId).collectAsStateWithLifecycle(initialValue = emptyList())

                            QuizScreen(
                                attempt = attempt,
                                questions = questions,
                                savedAnswers = savedAnswers,
                                onSaveAnswer = { q, ans, flagged ->
                                    vm.saveAnswer(attemptId, q, ans, flagged)
                                },
                                onUpdateProgress = { idx, elapsed, rem ->
                                    vm.updateAttemptProgress(attemptId, idx, elapsed, rem)
                                },
                                onSubmit = { elapsed, auto ->
                                    vm.submitAttempt(attemptId, elapsed, auto) { completed ->
                                        navController.navigate("results/${completed.id}/${completed.quizId}") {
                                            popUpTo("home")
                                        }
                                    }
                                },
                                onExit = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = "results/{attemptId}/{quizId}",
                            arguments = listOf(
                                navArgument("attemptId") { type = NavType.StringType },
                                navArgument("quizId") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val attemptId = entry.arguments?.getString("attemptId").orEmpty()
                            val quizId = entry.arguments?.getString("quizId").orEmpty()
                            val attempt by vm.observeAttempt(attemptId).collectAsStateWithLifecycle(initialValue = null)
                            val questions by vm.observeQuestions(quizId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val answers by vm.observeAnswers(attemptId).collectAsStateWithLifecycle(initialValue = emptyList())

                            ResultsScreen(
                                attempt = attempt,
                                questions = questions,
                                answers = answers,
                                onRetakeQuiz = { qId ->
                                    vm.retakeQuiz(qId) { started ->
                                        navController.navigate("quiz/${started.id}/${started.quizId}") {
                                            popUpTo("home")
                                        }
                                    }
                                },
                                onPracticeMissed = { attId ->
                                    vm.practiceMissedFromAttempt(attId) { started ->
                                        navController.navigate("quiz/${started.id}/${started.quizId}") {
                                            popUpTo("home")
                                        }
                                    }
                                },
                                onGenerateAnother = {
                                    openGeneratorOnAssessments = true
                                    navigateTab("assessments")
                                },
                                onReturnDashboard = { navigateTab("home") }
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isBusy,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        BusyOverlay(label = busyLabel)
                    }
                }
            }
        }
    }
}

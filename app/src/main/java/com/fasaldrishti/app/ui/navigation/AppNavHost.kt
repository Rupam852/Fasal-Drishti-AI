package com.fasaldrishti.app.ui.navigation

import androidx.compose.animation.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fasaldrishti.app.data.remote.UpdateManager
import com.fasaldrishti.app.domain.repository.AuthRepository
import com.fasaldrishti.app.domain.repository.DiseaseRepository
import com.fasaldrishti.app.domain.repository.ScanRepository
import kotlinx.coroutines.launch
import com.fasaldrishti.app.ui.components.FasalBottomBar
import com.fasaldrishti.app.ui.screens.about.AboutScreen
import com.fasaldrishti.app.ui.screens.analyzing.AnalyzingScreen
import com.fasaldrishti.app.ui.screens.auth.AuthViewModel
import com.fasaldrishti.app.ui.screens.auth.LoginScreen
import com.fasaldrishti.app.ui.screens.chat.ChatScreen
import com.fasaldrishti.app.ui.screens.chat.ChatViewModel
import com.fasaldrishti.app.ui.screens.history.HistoryScreen
import com.fasaldrishti.app.ui.screens.history.HistoryViewModel
import com.fasaldrishti.app.ui.screens.home.HomeScreen
import com.fasaldrishti.app.ui.screens.home.HomeViewModel
import com.fasaldrishti.app.ui.screens.library.CropLibraryScreen
import com.fasaldrishti.app.ui.screens.onboarding.OnboardingScreen
import com.fasaldrishti.app.ui.screens.profile.ProfileScreen
import com.fasaldrishti.app.ui.screens.result.ResultScreen
import com.fasaldrishti.app.ui.screens.result.ResultViewModel
import com.fasaldrishti.app.ui.screens.scan.ScanScreen
import com.fasaldrishti.app.ui.screens.scan.ScanViewModel
import com.fasaldrishti.app.ui.screens.settings.SettingsScreen
import com.fasaldrishti.app.ui.screens.settings.AiConfigScreen
import com.fasaldrishti.app.ui.screens.splash.SplashScreen
import com.fasaldrishti.app.ui.screens.updater.UpdaterScreen
import com.fasaldrishti.app.ui.screens.tools.FertilizerCalculatorScreen
import com.fasaldrishti.app.ui.screens.tools.GovtSchemesScreen
import com.fasaldrishti.app.ui.screens.tools.MandiBhavScreen
import com.fasaldrishti.app.ui.screens.tools.SoilHealthScreen

import com.fasaldrishti.app.data.remote.WeatherManager

@Composable
fun AppNavHost(
    scanRepository: ScanRepository,
    authRepository: AuthRepository,
    diseaseRepository: DiseaseRepository,
    reminderRepository: com.fasaldrishti.app.domain.repository.ReminderRepository,
    updateManager: UpdateManager,
    weatherManager: WeatherManager,
    themeManager: com.fasaldrishti.app.data.local.ThemeManager,
    languageManager: com.fasaldrishti.app.data.local.LanguageManager,
    scanSettingsManager: com.fasaldrishti.app.data.local.ScanSettingsManager? = null,
    networkMonitor: com.fasaldrishti.app.util.NetworkMonitor? = null,
    geminiClient: com.fasaldrishti.app.data.remote.GeminiClient? = null,
    nvidiaClient: com.fasaldrishti.app.data.remote.NvidiaClient? = null,
    navController: NavHostController = rememberNavController(),
    pendingDestination: String? = null,
    onClearPendingDestination: () -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Splash.route
    val context = androidx.compose.ui.platform.LocalContext.current

    val remindersViewModel = remember {
        com.fasaldrishti.app.ui.screens.reminders.RemindersViewModel(
            reminderRepository = reminderRepository,
            authRepository = authRepository,
            context = context
        )
    }
    val untranslatedCount by remindersViewModel.untranslatedCount.collectAsState()
    val hasUntranslated = untranslatedCount > 0

    // Direct deep-link navigation if notification tapped while app is already running
    androidx.compose.runtime.LaunchedEffect(pendingDestination, currentRoute) {
        if (currentRoute != Screen.Splash.route && pendingDestination != null) {
            val target = pendingDestination
            onClearPendingDestination()
            when (target) {
                "updater" -> {
                    navController.navigate(Screen.Updater.route) {
                        launchSingleTop = true
                    }
                }
                "reminders" -> {
                    navController.navigate(Screen.Reminders.route) {
                        launchSingleTop = true
                    }
                }
                "scan" -> {
                    navController.navigate(Screen.Scan.route) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    val showBottomBar = currentRoute in listOf(
        Screen.Home.route,
        Screen.History.route,
        Screen.Profile.route
    )

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                FasalBottomBar(
                    currentRoute = currentRoute,
                    hasProfileBadge = hasUntranslated,
                    onNavigate = { route ->
                        if (route != currentRoute) {
                            navController.navigate(route) {
                                popUpTo(Screen.Home.route)
                                launchSingleTop = true
                            }
                        }
                    },
                    onScanClick = {
                        navController.navigate(Screen.Scan.route)
                    }
                )
            }
        }
    ) { _ ->
        NavHost(
            navController = navController,
            startDestination = Screen.Splash.route,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                androidx.compose.animation.fadeIn(
                    animationSpec = androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                ) + androidx.compose.animation.slideInHorizontally(
                    initialOffsetX = { it / 12 },
                    animationSpec = androidx.compose.animation.core.tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                )
            },
            exitTransition = {
                androidx.compose.animation.fadeOut(
                    animationSpec = androidx.compose.animation.core.tween(180)
                ) + androidx.compose.animation.slideOutHorizontally(
                    targetOffsetX = { -it / 16 },
                    animationSpec = androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                )
            },
            popEnterTransition = {
                androidx.compose.animation.fadeIn(
                    animationSpec = androidx.compose.animation.core.tween(220)
                ) + androidx.compose.animation.slideInHorizontally(
                    initialOffsetX = { -it / 14 },
                    animationSpec = androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                )
            },
            popExitTransition = {
                androidx.compose.animation.fadeOut(
                    animationSpec = androidx.compose.animation.core.tween(180)
                ) + androidx.compose.animation.slideOutHorizontally(
                    targetOffsetX = { it / 10 },
                    animationSpec = androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                )
            }
        ) {
            composable(Screen.Splash.route) {
                val currentUser by authRepository.currentUser.collectAsState(initial = null)
                SplashScreen(
                    onTimeout = {
                        val baseRoute = if (currentUser != null) Screen.Home.route else Screen.Onboarding.route
                        val target = pendingDestination
                        onClearPendingDestination()

                        // Pop Splash screen completely and establish baseRoute as backstack root
                        navController.navigate(baseRoute) {
                            popUpTo(Screen.Splash.route) { inclusive = true }
                        }

                        // If opened via notification cold start, push destination on top of Home
                        when (target) {
                            "updater" -> navController.navigate(Screen.Updater.route)
                            "reminders" -> navController.navigate(Screen.Reminders.route)
                            "scan" -> navController.navigate(Screen.Scan.route)
                        }
                    }
                )
            }

            composable(Screen.Onboarding.route) {
                OnboardingScreen(
                    onFinish = {
                        navController.navigate(Screen.Login.route) {
                            popUpTo(Screen.Onboarding.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.Login.route) {
                val authViewModel = remember { AuthViewModel(authRepository) }
                LoginScreen(
                    viewModel = authViewModel,
                    onLoginSuccess = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.Home.route) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val app = context.applicationContext as? com.fasaldrishti.app.FasalDrishtiApp
                val backupPrefs = remember { app?.cloudBackupPreferences ?: com.fasaldrishti.app.data.local.CloudBackupPreferences(context) }
                val backupEnabled by backupPrefs.isBackupEnabled.collectAsState()
                val restoredCount by scanRepository.restoredCloudCount.collectAsState()
                val restoredAiCounts by com.fasaldrishti.app.data.remote.AiDataBackupClient.lastRestoredAiCounts.collectAsState()
                val restoredToolCount = restoredAiCounts.first
                val restoredChatCount = restoredAiCounts.second
                var showOneTimeBackupPrompt by remember {
                    mutableStateOf(!backupEnabled && !backupPrefs.hasSeenBackupPrompt())
                }
                var showOneTimeLanguagePrompt by remember {
                    mutableStateOf(!languageManager.hasSeenLanguagePrompt())
                }

                val homeViewModel = remember { HomeViewModel(scanRepository, authRepository, weatherManager) }
                val authViewModel = remember { AuthViewModel(authRepository) }
                HomeScreen(
                    viewModel = homeViewModel,
                    onNavigateToScan = { navController.navigate(Screen.Scan.route) },
                    onNavigateToResult = { scanId -> navController.navigate(Screen.Result.createRoute(scanId)) },
                    onNavigateToLibrary = { navController.navigate(Screen.CropLibrary.route) },
                    onNavigateToMandi = { navController.navigate(Screen.MandiBhav.route) },
                    onNavigateToFertilizer = { navController.navigate(Screen.FertilizerCalculator.route) },
                    onNavigateToSchemes = { navController.navigate(Screen.GovtSchemes.route) },
                    onNavigateToSoilHealth = { navController.navigate(Screen.SoilHealth.route) },
                    onNavigateToMedicineScanner = { navController.navigate(Screen.MedicineScanner.route) },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToUpdater = { navController.navigate(Screen.Updater.route) },
                    onSignOut = {
                        authViewModel.signOut {
                            navController.navigate(Screen.Login.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    },
                    updateManager = updateManager,
                    hasUntranslatedReminders = hasUntranslated,
                    networkMonitor = networkMonitor
                )

                if (showOneTimeBackupPrompt) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = {
                            backupPrefs.markBackupPromptSeen()
                            showOneTimeBackupPrompt = false
                        },
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                        title = { androidx.compose.material3.Text("Enable Cloud Backup?") },
                        text = {
                            androidx.compose.material3.Text(
                                "Keep your farm records safe across devices with two separate private backups:\n\n" +
                                    "• 100 MB — Crop Scan photos & reports\n" +
                                    "• 20 MB — AI Tool reports & Chat history (text only)\n\n" +
                                    "You can turn each backup ON or OFF separately anytime in Cloud Backup Settings."
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.Button(
                                onClick = {
                                    backupPrefs.markBackupPromptSeen()
                                    showOneTimeBackupPrompt = false
                                    navController.navigate(Screen.CloudBackupSettings.route)
                                }
                            ) {
                                androidx.compose.material3.Text("Open Backup Settings")
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    backupPrefs.markBackupPromptSeen()
                                    showOneTimeBackupPrompt = false
                                }
                            ) {
                                androidx.compose.material3.Text("Not Now")
                            }
                        }
                    )
                } else if (showOneTimeLanguagePrompt) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = {
                            languageManager.markLanguagePromptSeen()
                            showOneTimeLanguagePrompt = false
                        },
                        title = { androidx.compose.material3.Text("Choose Your Preferred Language") },
                        text = {
                            androidx.compose.material3.Text(
                                "You can set one Global Language for the entire app, or customize separate languages for App UI, AI Chat, Voice Assistant, Diagnosis, and PDF Reports anytime in Settings → Language Settings."
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.Button(
                                onClick = {
                                    languageManager.markLanguagePromptSeen()
                                    showOneTimeLanguagePrompt = false
                                    navController.navigate(Screen.LanguageSettings.route)
                                }
                            ) {
                                androidx.compose.material3.Text("Language Settings")
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    languageManager.markLanguagePromptSeen()
                                    showOneTimeLanguagePrompt = false
                                }
                            ) {
                                androidx.compose.material3.Text("Keep English")
                            }
                        }
                    )
                } else if (restoredCount > 0 || restoredToolCount > 0 || restoredChatCount > 0) {
                    val clearBoth: () -> Unit = {
                        scanRepository.clearRestoredCloudCount()
                        com.fasaldrishti.app.data.remote.AiDataBackupClient.clearRestoredAiCounts()
                    }
                    val restoredParts = buildList {
                        if (restoredCount > 0) add("• $restoredCount Crop Scan(s)")
                        if (restoredToolCount > 0) add("• $restoredToolCount AI Tool Report(s)")
                        if (restoredChatCount > 0) add("• $restoredChatCount AI Chat Message(s)")
                    }
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = clearBoth,
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                        title = { androidx.compose.material3.Text("Cloud Backup Restored") },
                        text = {
                            androidx.compose.material3.Text(
                                "Your cloud backups have been restored to this device:\n\n" +
                                    restoredParts.joinToString("\n")
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.Button(onClick = clearBoth) {
                                androidx.compose.material3.Text("OK")
                            }
                        }
                    )
                }
            }

            composable(Screen.Scan.route) {
                val scanViewModel = remember { ScanViewModel(scanRepository) }
                ScanScreen(
                    viewModel = scanViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAnalyzing = { imagePath ->
                        navController.navigate(Screen.Analyzing.createRoute(imagePath)) {
                            popUpTo(Screen.Scan.route) { inclusive = true }
                        }
                    },
                    onScanComplete = { scanRecord ->
                        navController.navigate(Screen.Result.createRoute(scanRecord.id)) {
                            popUpTo(Screen.Scan.route) { inclusive = true }
                        }
                    },
                    languageManager = languageManager,
                    networkMonitor = networkMonitor,
                    scanSettingsManager = scanSettingsManager
                )
            }

            composable(
                route = Screen.Analyzing.route,
                arguments = listOf(navArgument("imagePath") { type = NavType.StringType })
            ) { backStackEntry ->
                val rawPath = backStackEntry.arguments?.getString("imagePath") ?: ""
                val imagePath = try {
                    java.net.URLDecoder.decode(rawPath, "UTF-8")
                } catch (e: Exception) {
                    rawPath
                }
                AnalyzingScreen(
                    imagePath = imagePath,
                    scanRepository = scanRepository,
                    onAnalysisComplete = { scanRecord ->
                        navController.navigate(Screen.Result.createRoute(scanRecord.id)) {
                            // Pop both ScanScreen and AnalyzingScreen off the stack so they are never revisited
                            popUpTo(Screen.Home.route) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    onAnalysisError = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(Screen.Home.route) { inclusive = true }
                            }
                        }
                    },
                    onNavigateToAiConfig = {
                        navController.navigate(Screen.AiConfig.route)
                    }
                )
            }

            composable(
                route = Screen.Result.route,
                arguments = listOf(navArgument("scanId") { type = NavType.StringType })
            ) { backStackEntry ->
                val context = androidx.compose.ui.platform.LocalContext.current
                val app = context.applicationContext as? com.fasaldrishti.app.FasalDrishtiApp
                val scanId = backStackEntry.arguments?.getString("scanId") ?: ""
                val resultViewModel = remember(scanId) {
                    ResultViewModel(
                        scanRepository = scanRepository,
                        diseaseRepository = diseaseRepository,
                        geminiClient = app?.geminiClient ?: geminiClient,
                        nvidiaClient = app?.nvidiaClient ?: nvidiaClient,
                        groqClient = app?.groqClient,
                        cloudflareAiClient = app?.cloudflareAiClient,
                        translationManager = app?.scanTranslationManager
                    )
                }
                ResultScreen(
                    scanId = scanId,
                    viewModel = resultViewModel,
                    onNavigateBack = {
                        // Pop cleanly to Home or previous screen, never to Analyzing
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(Screen.Home.route) { inclusive = true }
                            }
                        }
                    },
                    onNavigateToChat = { contextMsg ->
                        navController.navigate(Screen.Chat.createRoute(contextMsg))
                    },
                    onScanAgain = {
                        navController.navigate(Screen.Scan.route) {
                            popUpTo(Screen.Home.route)
                        }
                    },
                    onNavigateToSettings = { navController.navigate(Screen.ScanSettings.route) },
                    onNavigateToReminders = { navController.navigate(Screen.Reminders.route) },
                    onSetSprayReminder = { crop, disease ->
                        remindersViewModel.addSprayReminder(crop, disease, 7)
                    },
                    scanSettingsManager = scanSettingsManager ?: app?.scanSettingsManager,
                    networkMonitor = networkMonitor ?: app?.networkMonitor
                )
            }

            composable(Screen.History.route) {
                val historyViewModel = remember { HistoryViewModel(scanRepository) }
                HistoryScreen(
                    viewModel = historyViewModel,
                    onNavigateToResult = { scanId -> navController.navigate(Screen.Result.createRoute(scanId)) },
                    onNavigateToScan = { navController.navigate(Screen.Scan.route) }
                )
            }

            composable(
                route = Screen.Chat.route,
                arguments = listOf(navArgument("context") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                })
            ) { backStackEntry ->
                val context = androidx.compose.ui.platform.LocalContext.current
                val localChatManager = remember { com.fasaldrishti.app.data.local.LocalChatManager(context) }
                val rawContext = backStackEntry.arguments?.getString("context")
                val contextParam = rawContext?.let {
                    try {
                        if (it.contains("%") && !it.contains("% ")) {
                            java.net.URLDecoder.decode(it, "UTF-8")
                        } else {
                            it
                        }
                    } catch (e: Exception) {
                        it
                    }
                }
                val chatViewModel = remember(contextParam) { ChatViewModel(diseaseRepository, localChatManager) }
                ChatScreen(
                    contextInfo = contextParam,
                    viewModel = chatViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAiConfig = { navController.navigate(Screen.AiConfig.route) }
                )
            }

            composable(Screen.ManageChatHistory.route) {
                com.fasaldrishti.app.ui.screens.profile.ManageChatHistoryScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenChat = { sessionId, title ->
                        val routeArg = if (sessionId == "general") null else "__session__:$sessionId|$title"
                        navController.navigate(Screen.Chat.createRoute(routeArg))
                    }
                )
            }

            composable(Screen.Profile.route) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val localChatManager = remember { com.fasaldrishti.app.data.local.LocalChatManager(context) }
                val authViewModel = remember { AuthViewModel(authRepository) }
                val scans by scanRepository.getAllScans().collectAsState(initial = emptyList())
                val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
                ProfileScreen(
                    authViewModel = authViewModel,
                    updateManager = updateManager,
                    scans = scans,
                    onNavigateToHistory = {
                        navController.navigate(Screen.History.route) {
                            popUpTo(Screen.Home.route)
                            launchSingleTop = true
                        }
                    },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToAbout = { navController.navigate(Screen.About.route) },
                    onNavigateToReminders = { navController.navigate(Screen.Reminders.route) },
                    onNavigateToManageChatHistory = { navController.navigate(Screen.ManageChatHistory.route) },
                    hasUntranslatedReminders = hasUntranslated,
                    onClearAllScans = {
                        coroutineScope.launch {
                            scanRepository.clearAllScans()
                        }
                    },
                    onClearChatHistory = {
                        localChatManager.clearChat()
                    },
                    onLogout = {
                        authViewModel.signOut {
                            navController.navigate(Screen.Login.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    updateManager = updateManager,
                    themeManager = themeManager,
                    languageManager = languageManager,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAbout = { navController.navigate(Screen.About.route) },
                    onNavigateToUpdater = { navController.navigate(Screen.Updater.route) },
                    onNavigateToAiConfig = { navController.navigate(Screen.AiConfig.route) },
                    onNavigateToScanSettings = { navController.navigate(Screen.ScanSettings.route) },
                    onNavigateToCloudBackup = { navController.navigate(Screen.CloudBackupSettings.route) },
                    onNavigateToLanguageSettings = { navController.navigate(Screen.LanguageSettings.route) },
                    onNavigateToReminders = { navController.navigate(Screen.Reminders.route) },
                    hasUntranslatedReminders = hasUntranslated,
                    reminderRepository = reminderRepository
                )
            }

            composable(Screen.Reminders.route) {
                com.fasaldrishti.app.ui.screens.reminders.RemindersScreen(
                    viewModel = remindersViewModel,
                    onNavigateBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(Screen.ScanSettings.route) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val app = context.applicationContext as? com.fasaldrishti.app.FasalDrishtiApp
                val manager = scanSettingsManager ?: app?.scanSettingsManager ?: remember { com.fasaldrishti.app.data.local.ScanSettingsManager(context) }
                com.fasaldrishti.app.ui.screens.settings.ScanSettingsScreen(
                    scanSettingsManager = manager,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToOfflineModelInfo = { navController.navigate(Screen.OfflineModelInfo.route) }
                )
            }

            composable(Screen.CloudBackupSettings.route) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val app = context.applicationContext as? com.fasaldrishti.app.FasalDrishtiApp
                val backupPrefs = remember { app?.cloudBackupPreferences ?: com.fasaldrishti.app.data.local.CloudBackupPreferences(context) }
                val supa = app?.supabaseManager ?: remember { com.fasaldrishti.app.data.remote.SupabaseManager(context) }
                com.fasaldrishti.app.ui.screens.settings.CloudBackupSettingsScreen(
                    cloudBackupPreferences = backupPrefs,
                    scanRepository = scanRepository,
                    supabaseManager = supa,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToLogin = { navController.navigate(Screen.Login.route) }
                )
            }

            composable(Screen.LanguageSettings.route) {
                com.fasaldrishti.app.ui.screens.settings.LanguageSettingsScreen(
                    languageManager = languageManager,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.OfflineModelInfo.route) {
                com.fasaldrishti.app.ui.screens.settings.OfflineModelInfoScreen(
                    languageManager = languageManager,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.AiConfig.route) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val app = context.applicationContext as? com.fasaldrishti.app.FasalDrishtiApp
                val aiConfigManager = remember { com.fasaldrishti.app.data.local.AiConfigManager(context) }
                AiConfigScreen(
                    aiConfigManager = aiConfigManager,
                    supabaseManager = app?.supabaseManager,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.About.route) {
                AboutScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToWorkflows = { navController.navigate(Screen.Workflows.route) }
                )
            }

            composable(Screen.Workflows.route) {
                com.fasaldrishti.app.ui.screens.workflows.WorkflowsScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Updater.route) {
                UpdaterScreen(
                    updateManager = updateManager,
                    onNavigateBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(Screen.CropLibrary.route) {
                CropLibraryScreen(
                    diseaseRepository = diseaseRepository,
                    languageManager = languageManager,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToChat = { contextMsg ->
                        navController.navigate(Screen.Chat.createRoute(contextMsg))
                    }
                )
            }

            composable(Screen.MandiBhav.route) {
                MandiBhavScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.FertilizerCalculator.route) {
                FertilizerCalculatorScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.GovtSchemes.route) {
                GovtSchemesScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.SoilHealth.route) {
                SoilHealthScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToChat = { cropName ->
                        navController.navigate(Screen.Chat.createRoute("I want to know complete farming guide and fertilizer schedule for $cropName in my soil type."))
                    }
                )
            }

            composable(Screen.MedicineScanner.route) {
                com.fasaldrishti.app.ui.screens.tools.MedicineScannerScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}

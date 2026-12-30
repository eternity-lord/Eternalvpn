package com.eternalvpn.app

import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.eternalvpn.ui.ConfigDetailScreen
import com.eternalvpn.ui.ConfigListScreen
import com.eternalvpn.ui.Destination
import com.eternalvpn.ui.EternalBottomBar
import com.eternalvpn.ui.HistoryScreen
import com.eternalvpn.ui.HomeScreen
import com.eternalvpn.ui.SettingsScreen
import com.eternalvpn.ui.tr
import androidx.compose.foundation.layout.padding

@Composable
fun EternalVPNApp(state: AppUiState, viewModel: AppViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentDestination = when {
        currentRoute == Destination.CONFIGS.route || currentRoute?.startsWith("config/") == true -> Destination.CONFIGS
        currentRoute == Destination.HISTORY.route -> Destination.HISTORY
        currentRoute == Destination.SETTINGS.route -> Destination.SETTINGS
        else -> Destination.HOME
    }
    var showImportDialog by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importFile(context.contentResolver, uri)
    }

    fun navigate(destination: Destination) {
        navController.navigate(destination.route) { launchSingleTop = true }
    }

    androidx.compose.material3.Scaffold(
        bottomBar = { EternalBottomBar(current = currentDestination, onNavigate = ::navigate) },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Destination.HOME.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Destination.HOME.route) {
                HomeScreen(
                    configCount = state.configs.size,
                    onOpenConfigs = { navigate(Destination.CONFIGS) },
                )
            }
            composable(Destination.CONFIGS.route) {
                ConfigListScreen(
                    summaries = state.configs,
                    isLoading = state.isLoading,
                    errorMessage = state.error?.let { appErrorText(it) },
                    onImportClick = { showImportDialog = true },
                    onConfigClick = { fingerprint ->
                        navController.navigate("config/$fingerprint")
                    },
                    onDelete = viewModel::deleteConfig,
                    onTogglePin = viewModel::togglePin,
                    onToggleBlacklist = viewModel::toggleBlacklist,
                )
            }
            composable(
                route = "config/{fingerprint}",
                arguments = listOf(navArgument("fingerprint") { type = NavType.StringType }),
            ) { entry ->
                val fingerprint = entry.arguments?.getString("fingerprint").orEmpty()
                LaunchedEffect(fingerprint) { viewModel.selectConfig(fingerprint) }
                ConfigDetailScreen(
                    detail = state.selectedDetail,
                    errorMessage = state.detailError?.let { appErrorText(it) },
                    onBack = {
                        viewModel.clearDetail()
                        navController.popBackStack()
                    },
                )
            }
            composable(Destination.HISTORY.route) {
                HistoryScreen(entries = emptyList())
            }
            composable(Destination.SETTINGS.route) {
                SettingsScreen(
                    settings = state.settings,
                    onThemeModeChange = viewModel::setThemeMode,
                    onLanguageChange = viewModel::setLanguage,
                )
            }
        }
    }

    if (showImportDialog) {
        ImportDialog(
            isImporting = state.isImporting,
            outcome = state.importOutcome,
            error = state.importError,
            onImportText = viewModel::importText,
            onFetchSubscription = viewModel::fetchSubscription,
            onUseClipboard = {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                val text = clipboard?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                viewModel.importText(text)
            },
            onPickFile = { filePicker.launch(arrayOf("text/*", "application/octet-stream")) },
            onDismiss = {
                showImportDialog = false
                viewModel.clearImportFeedback()
            },
        )
    }
}

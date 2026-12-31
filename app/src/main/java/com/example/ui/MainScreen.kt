package com.example.ui

import android.content.res.Configuration
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.AudioStreamScreen
import com.example.ui.screens.ConnectionScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.MixerScreen
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioBg
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.util.LocaleHelper

object AppRoutes {
    const val MIXER = "mixer"
    const val AUDIO = "audio"
    const val CONNECTION = "connection"
    const val GUIDE = "guide"
}

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopDestinations = listOf(
    NavDestination(AppRoutes.MIXER, R.string.nav_mixer, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_mixer"),
    NavDestination(AppRoutes.AUDIO, R.string.nav_audio, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_audio"),
    NavDestination(AppRoutes.CONNECTION, R.string.nav_connection, Icons.Rounded.Wifi, Icons.Outlined.Wifi, "nav_connection"),
    NavDestination(AppRoutes.GUIDE, R.string.nav_guide, Icons.Rounded.MenuBook, Icons.Outlined.MenuBook, "nav_guide")
)

@Composable
fun MainScreen(viewModel: MainViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.MIXER

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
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

    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val activityResultOwner = LocalActivityResultRegistryOwner.current
    val backDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
    val localizedConfig = remember(uiState.settings.language, baseConfig) {
        Configuration(baseConfig).apply {
            setLocale(LocaleHelper.resolveLocale(uiState.settings.language))
        }
    }
    val localizedContext = remember(baseContext, uiState.settings.language) {
        LocaleHelper.wrapLocalizedContext(baseContext, uiState.settings.language)
    }

    val providedValues = buildList {
        add(LocalConfiguration provides localizedConfig)
        add(LocalContext provides localizedContext)
        activityResultOwner?.let { add(LocalActivityResultRegistryOwner provides it) }
        backDispatcherOwner?.let { add(LocalOnBackPressedDispatcherOwner provides it) }
    }

    CompositionLocalProvider(values = providedValues.toTypedArray()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            containerColor = StudioBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = StudioSurface) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StudioAmber,
                                    selectedTextColor = StudioAmber,
                                    indicatorColor = StudioAmberSoft,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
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
                if (useRail) {
                    NavigationRail(containerColor = StudioSurface) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = StudioAmber,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = StudioAmberSoft,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.MIXER,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppRoutes.MIXER) {
                        MixerScreen(
                            uiState = uiState,
                            onStripGain = viewModel::setStripGain,
                            onStripToggle = viewModel::toggleStripFlag,
                            onStripRename = viewModel::renameStrip,
                            onBusGain = viewModel::setBusGain,
                            onBusToggle = viewModel::toggleBusFlag,
                            onBusRename = viewModel::renameBus,
                            onRestartEngine = viewModel::restartAudioEngine,
                            onResetAllGains = viewModel::resetAllGains,
                            onGoToConnection = { navigateTo(AppRoutes.CONNECTION) }
                        )
                    }
                    composable(AppRoutes.AUDIO) {
                        AudioStreamScreen(
                            uiState = uiState,
                            onUpdateReceiveConfig = viewModel::updateReceiveConfig,
                            onToggleReceiveMute = viewModel::toggleReceiveMute,
                            onStartReceive = viewModel::startReceivingAudio,
                            onStopReceive = viewModel::stopReceivingAudio,
                            onUpdateSendConfig = viewModel::updateSendConfig,
                            onToggleSendMute = viewModel::toggleSendMute,
                            onStartSend = viewModel::startSendingAudio,
                            onStopSend = viewModel::stopSendingAudio,
                            onShowMessage = viewModel::showToast
                        )
                    }
                    composable(AppRoutes.CONNECTION) {
                        ConnectionScreen(
                            uiState = uiState,
                            onSaveConnection = viewModel::saveConnectionSettings,
                            onTestConnection = viewModel::testConnection,
                            onScanLan = viewModel::scanLan,
                            onSelectDiscoveredHost = viewModel::selectDiscoveredHost,
                            onSaveProfile = viewModel::saveCurrentProfile,
                            onApplyProfile = viewModel::applyProfile,
                            onDeleteProfile = viewModel::deleteProfile,
                            onRefreshIp = viewModel::refreshLocalIp,
                            onSetLanguage = viewModel::setLanguage,
                            onCopyMessage = viewModel::showToast
                        )
                    }
                    composable(AppRoutes.GUIDE) {
                        GuideScreen(
                            uiState = uiState,
                            onCopyMessage = viewModel::showToast
                        )
                    }
                }
            }
        }
    }
    }
}

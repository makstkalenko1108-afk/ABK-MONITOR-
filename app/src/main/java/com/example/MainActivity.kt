package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.RadarViewModel
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.RegionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarCyanDim
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.SkyRadarTheme
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.ThreatBallisticRed
import kotlinx.serialization.Serializable

@Serializable data object RouteRadar
@Serializable data object RouteFeed
@Serializable data object RouteChannels
@Serializable data object RouteRegions
@Serializable data object RouteSettings

private data class NavTabItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SkyRadarTheme {
                SkyRadarApp()
            }
        }
    }
}

@Composable
fun SkyRadarApp(viewModel: RadarViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val tabs = remember {
        listOf(
            NavTabItem(RouteRadar, R.string.nav_radar, Icons.Filled.Radar, Icons.Outlined.Radar, "nav_radar"),
            NavTabItem(RouteFeed, R.string.nav_feed, Icons.Filled.Forum, Icons.Outlined.Forum, "nav_feed"),
            NavTabItem(RouteChannels, R.string.nav_channels, Icons.Filled.RssFeed, Icons.Outlined.RssFeed, "nav_channels"),
            NavTabItem(RouteRegions, R.string.nav_regions, Icons.Filled.Map, Icons.Outlined.Map, "nav_regions"),
            NavTabItem(RouteSettings, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = RadarDeepBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = RadarSurface,
                        contentColor = TextPrimary
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            val badgeCount = if (tab.route == RouteRadar) uiState.totalTargetUnits else 0
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    NavTabIcon(
                                        icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        label = stringResource(tab.labelRes),
                                        badgeCount = badgeCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = RadarCyan,
                                    selectedTextColor = RadarCyan,
                                    indicatorColor = RadarCyanDim.copy(alpha = 0.45f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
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
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = RadarSurface,
                        contentColor = TextPrimary
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            val badgeCount = if (tab.route == RouteRadar) uiState.totalTargetUnits else 0
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    NavTabIcon(
                                        icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        label = stringResource(tab.labelRes),
                                        badgeCount = badgeCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = RadarCyan,
                                    selectedTextColor = RadarCyan,
                                    indicatorColor = RadarCyanDim.copy(alpha = 0.45f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = RouteRadar
                    ) {
                        composable<RouteRadar> {
                            RadarScreen(
                                uiState = uiState,
                                onRefresh = { viewModel.refreshNow() },
                                onSetFilter = { viewModel.setThreatFilter(it) },
                                onSelectTarget = { viewModel.selectTarget(it) },
                                onSelectCity = { viewModel.selectCity(it) },
                                onSelectOblast = { viewModel.selectOblast(it) },
                                onClearSelection = { viewModel.clearSelection() },
                                onCenterMap = { viewModel.resetMapFocus() },
                                onToggleWatchlist = { k, id, name -> viewModel.toggleWatchlist(k, id, name) },
                                onUpdateLayers = { viewModel.updateLayers(it) },
                                onEnableDemoMode = { viewModel.updateDemoMode(it) }
                            )
                        }
                        composable<RouteFeed> {
                            FeedScreen(
                                uiState = uiState,
                                onRefresh = { viewModel.refreshNow() },
                                onLocateOnRadar = { coord ->
                                    viewModel.focusOnCoordinate(coord, zoom = 2.8f)
                                    navigateToTab(RouteRadar)
                                }
                            )
                        }
                        composable<RouteChannels> {
                            ChannelsScreen(
                                uiState = uiState,
                                onRefresh = { viewModel.refreshNow() },
                                onToggleChannel = { user, enabled -> viewModel.toggleChannel(user, enabled) },
                                onAddChannel = { user, title -> viewModel.addCustomChannel(user, title) },
                                onRemoveCustomChannel = { user -> viewModel.removeCustomChannel(user) }
                            )
                        }
                        composable<RouteRegions> {
                            RegionsScreen(
                                uiState = uiState,
                                onToggleWatchlist = { k, id, name -> viewModel.toggleWatchlist(k, id, name) },
                                onFocusOnMap = { coord, zoom ->
                                    viewModel.focusOnCoordinate(coord, zoom)
                                    navigateToTab(RouteRadar)
                                }
                            )
                        }
                        composable<RouteSettings> {
                            SettingsScreen(
                                uiState = uiState,
                                onUpdateTitle = { viewModel.updateRadarTitle(it) },
                                onUpdateRefreshInterval = { viewModel.updateRefreshInterval(it) },
                                onUpdateRetentionMinutes = { viewModel.updateRetentionMinutes(it) },
                                onUpdateVibrateWatchlist = { viewModel.updateVibrateWatchlist(it) },
                                onUpdateDemoMode = { viewModel.updateDemoMode(it) },
                                onUpdateAlertSettings = { viewModel.updateAlertSettings(it) },
                                onTestAudioAlert = { viewModel.testAudioAlert() },
                                onTestNotification = { viewModel.testNotification() },
                                onExportChannelsJson = { viewModel.exportChannelsJson() },
                                onImportChannelsJson = { viewModel.importChannelsJson(it) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(
    icon: ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = ThreatBallisticRed, contentColor = TextPrimary) {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}

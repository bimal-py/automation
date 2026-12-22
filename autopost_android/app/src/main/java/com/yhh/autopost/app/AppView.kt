package com.yhh.autopost.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yhh.autopost.app.navigation.AppRoutes
import com.yhh.autopost.core.designsystem.component.loading.PopupLoadingHost
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.AppThemeMode
import com.yhh.autopost.feature.settings.domain.entity.ThemeMode
import com.yhh.autopost.feature.settings.presentation.component.SettingsDrawer
import com.yhh.autopost.feature.history.presentation.screen.HistoryScreen
import com.yhh.autopost.feature.history.presentation.screen.RunDetailScreen
import com.yhh.autopost.feature.post.presentation.screen.PostScreen
import com.yhh.autopost.feature.setup.presentation.screen.SetupScreen

/** One tab in the bottom bar. */
private data class AppTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val TABS = listOf(
    AppTab(AppRoutes.POST, "Post", Icons.Outlined.RocketLaunch, Icons.Filled.RocketLaunch),
    AppTab(AppRoutes.HISTORY, "History", Icons.Outlined.History, Icons.Filled.History),
    AppTab(AppRoutes.SETUP, "Setup", Icons.Outlined.Tune, Icons.Filled.Tune),
)

/** hamropoints' app_view.dart: theme + loader host + router, plus the bottom tab bar. */
@Composable
fun AppView(viewModel: AppViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings ?: return // first frame only: the saved theme is not read yet
    AppTheme(mode = current.themeMode.toAppThemeMode(), dynamicColor = current.wallpaperColors) {
        PopupLoadingHost {
            val nav = rememberNavController()
            val backStack by nav.currentBackStackEntryAsState()
            val route = backStack?.destination?.route
            val accessibilityOn by viewModel.accessibilityOn.collectAsStateWithLifecycle()
            val drawer = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            val closeDrawer: () -> Unit = { scope.launch { drawer.close() } }
            BackHandler(enabled = drawer.isOpen, onBack = closeDrawer)

            // The settings drawer slides over everything, bottom bar included.
            // Opened only by the gear (no edge swipe, which would fight the screens' own swipes).
            ModalNavigationDrawer(
                drawerState = drawer,
                gesturesEnabled = drawer.isOpen,
                drawerContent = { SettingsDrawer(onClose = closeDrawer) },
            ) {
                Scaffold(
                    containerColor = AppTheme.colors.background,
                    // Each screen has its own Scaffold and handles the status bar itself.
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        AnimatedVisibility(
                            visible = route == null || route in AppRoutes.TABS,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            AppBottomBar(
                                currentRoute = route,
                                setupNeedsAttention = accessibilityOn == false,
                                onSelect = nav::openTab,
                            )
                        }
                    },
                ) { padding ->
                    NavHost(
                        navController = nav,
                        startDestination = AppRoutes.POST,
                        // padding = the bar's height. "consume" tells the inner screens the
                        // phone's bottom edge is already handled, so they don't add it twice.
                        modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                    ) {
                        composable(AppRoutes.POST) {
                            PostScreen(
                                onOpenSettings = { scope.launch { drawer.open() } },
                                onOpenSetup = { nav.openTab(AppRoutes.SETUP) },
                                onOpenRun = { id -> nav.navigate(AppRoutes.runDetail(id)) },
                            )
                        }
                        composable(AppRoutes.HISTORY) {
                            HistoryScreen(onOpenRun = { id -> nav.navigate(AppRoutes.runDetail(id)) })
                        }
                        composable(AppRoutes.SETUP) {
                            SetupScreen()
                        }
                        composable(
                            route = AppRoutes.RUN_DETAIL,
                            arguments = listOf(navArgument(AppRoutes.ARG_RUN_ID) { type = NavType.StringType }),
                        ) {
                            RunDetailScreen(
                                onBack = { nav.popBackStack() },
                                onOpenPost = { nav.openTab(AppRoutes.POST) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ThemeMode.toAppThemeMode(): AppThemeMode = when (this) {
    ThemeMode.SYSTEM -> AppThemeMode.SYSTEM
    ThemeMode.LIGHT -> AppThemeMode.LIGHT
    ThemeMode.DARK -> AppThemeMode.DARK
}

@Composable
private fun AppBottomBar(
    currentRoute: String?,
    setupNeedsAttention: Boolean,
    onSelect: (String) -> Unit,
) {
    NavigationBar(containerColor = AppTheme.colors.surface) {
        TABS.forEach { tab ->
            val selected = currentRoute == tab.route
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(tab.route) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (tab.route == AppRoutes.SETUP && setupNeedsAttention) Badge()
                        },
                    ) {
                        Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null)
                    }
                },
                label = { Text(tab.label, style = AppTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = AppTheme.colors.primary,
                    selectedTextColor = AppTheme.colors.primary,
                    indicatorColor = AppTheme.colors.primaryContainer,
                ),
            )
        }
    }
}

/**
 * Switch tabs the standard Android way: each tab keeps its own scroll/state,
 * and Back from any tab goes to Post, then leaves the app.
 */
private fun NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

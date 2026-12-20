package com.yhh.autopost.app

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yhh.autopost.app.navigation.AppRoutes
import com.yhh.autopost.core.designsystem.component.loading.PopupLoadingHost
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.feature.post.presentation.screen.PostScreen
import com.yhh.autopost.feature.setup.presentation.screen.SetupScreen

/** hamropoints' app_view.dart: theme + loader host + router. */
@Composable
fun AppView() {
    AppTheme {
        PopupLoadingHost {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = AppRoutes.POST) {
                composable(AppRoutes.POST) {
                    PostScreen(onOpenSetup = { nav.navigate(AppRoutes.SETUP) { launchSingleTop = true } })
                }
                composable(AppRoutes.SETUP) {
                    SetupScreen(onBack = { nav.popBackStack() })
                }
            }
        }
    }
}

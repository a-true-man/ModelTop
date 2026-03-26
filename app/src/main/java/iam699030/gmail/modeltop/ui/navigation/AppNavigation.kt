package iam699030.gmail.modeltop.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import iam699030.gmail.modeltop.ModelTopApp
import iam699030.gmail.modeltop.ui.screen.appeditor.AppEditorScreen
import iam699030.gmail.modeltop.ui.screen.appeditor.BlocklyEditorScreen
import iam699030.gmail.modeltop.ui.screen.dashboard.DashboardScreen
import iam699030.gmail.modeltop.ui.screen.manager.ManagerScreen
import iam699030.gmail.modeltop.ui.screen.store.StoreScreen

sealed class Screen(val route: String) {
    object Dashboard  : Screen("dashboard")
    object AppEditor  : Screen("app_editor")
    object Store      : Screen("store")
    object Manager    : Screen("manager")
    object BlocklyEditor : Screen("blockly_editor/{packageName}/{patchId}") {
        fun createRoute(packageName: String, patchId: String) =
            "blockly_editor/$packageName/$patchId"
    }
}

@Composable
fun AppNavigation(
    app: ModelTopApp,
    navController: NavHostController = rememberNavController()
) {

    NavHost(
        navController    = navController,
        startDestination = Screen.Dashboard.route,
        modifier         = Modifier.fillMaxSize(),
        enterTransition  = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                tween(220)
            ) + fadeIn(tween(220))
        },
        exitTransition   = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                tween(220)
            ) + fadeOut(tween(150))
        },
        popEnterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                tween(220)
            ) + fadeIn(tween(220))
        },
        popExitTransition  = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                tween(220)
            ) + fadeOut(tween(150))
        }
    ) {
        composable(Screen.Dashboard.route) {
            DashboardScreen(app = app)
        }

        composable(Screen.AppEditor.route) {
            AppEditorScreen(
                app          = app,
                onNavigateUp = { navController.popBackStack() },
                onOpenBlockly = { pkg, id ->
                    navController.navigate(Screen.BlocklyEditor.createRoute(pkg, id))
                }
            )
        }

        composable(Screen.Store.route) {
            StoreScreen(
                app          = app,
                onNavigateUp = { navController.popBackStack() }
            )
        }

        composable(Screen.Manager.route) {
            ManagerScreen(
                app          = app,
                onNavigateUp = { navController.popBackStack() }
            )
        }

        composable(
            route     = Screen.BlocklyEditor.route,
            arguments = listOf(
                navArgument("packageName") { type = NavType.StringType },
                navArgument("patchId")     { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val packageName = backStackEntry.arguments?.getString("packageName") ?: ""
            val patchId     = backStackEntry.arguments?.getString("patchId")     ?: ""
            BlocklyEditorScreen(
                packageName  = packageName,
                patchId      = patchId,
                onNavigateUp = { navController.popBackStack() }
            )
        }
    }
}

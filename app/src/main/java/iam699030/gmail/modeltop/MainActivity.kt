package iam699030.gmail.modeltop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import iam699030.gmail.modeltop.ui.components.ModelTopBottomNav
import iam699030.gmail.modeltop.ui.navigation.AppNavigation
import iam699030.gmail.modeltop.ui.navigation.Screen
import iam699030.gmail.modeltop.ui.theme.ModelTopTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as ModelTopApp

        setContent {
            ModelTopTheme {
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route
                val rootOk by app.rootStatus.collectAsStateWithLifecycle()

                // Hide bottom nav on Blockly: destination route is the graph pattern
                // "blockly_editor/{packageName}/{patchId}", not the literal "blockly_editor".
                val showBottomNav = currentRoute?.startsWith("blockly_editor") != true

                val selectedIndex = when {
                    currentRoute == Screen.Dashboard.route -> 0
                    currentRoute == Screen.AppEditor.route -> 1
                    currentRoute == Screen.Store.route     -> 2
                    currentRoute == Screen.Manager.route   -> 3
                    else -> 0
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (showBottomNav) {
                            ModelTopBottomNav(
                                selectedIndex  = selectedIndex,
                                rootOk         = rootOk,
                                onItemSelected = { index ->
                                    val route = when (index) {
                                        0 -> Screen.Dashboard.route
                                        1 -> Screen.AppEditor.route
                                        2 -> Screen.Store.route
                                        3 -> Screen.Manager.route
                                        else -> Screen.Dashboard.route
                                    }
                                    if (route != currentRoute) {
                                        navController.navigate(route) {
                                            popUpTo(Screen.Dashboard.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(Modifier.padding(innerPadding)) {
                        AppNavigation(app = app, navController = navController)
                    }
                }
            }
        }
    }
}

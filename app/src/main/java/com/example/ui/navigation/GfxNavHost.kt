package com.example.ui.navigation

import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.editor.EditorScreen
import com.example.ui.home.HomeScreen
import com.example.ui.info.AboutAndBackupScreen
import com.example.ui.info.CapabilityReportScreen
import com.example.ui.info.PermissionsCenterScreen
import com.example.ui.info.ShizukuDiagnosticsScreen

@Composable
fun GfxNavHost(
    windowSizeClass: WindowSizeClass,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier
    ) {
        composable<HomeRoute> {
            HomeScreen(
                windowSizeClass = windowSizeClass,
                onToggleLanguage = onToggleLanguage,
                onOpenEditor = { pkg -> navController.navigate(EditorRoute(pkg)) },
                onOpenPermissions = { navController.navigate(PermissionsRoute) },
                onOpenCapabilities = { navController.navigate(CapabilityReportRoute) },
                onOpenAbout = { navController.navigate(AboutRoute) },
                onOpenShizukuDiagnostics = { navController.navigate(ShizukuDiagnosticsRoute) }
            )
        }

        composable<EditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<EditorRoute>()
            EditorScreen(
                packageName = route.packageName,
                windowSizeClass = windowSizeClass,
                onBack = { navController.popBackStack() }
            )
        }

        composable<PermissionsRoute> {
            PermissionsCenterScreen(
                onBack = { navController.popBackStack() },
                onOpenShizukuDiagnostics = { navController.navigate(ShizukuDiagnosticsRoute) }
            )
        }

        composable<CapabilityReportRoute> {
            CapabilityReportScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable<AboutRoute> {
            AboutAndBackupScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable<ShizukuDiagnosticsRoute> {
            ShizukuDiagnosticsScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}

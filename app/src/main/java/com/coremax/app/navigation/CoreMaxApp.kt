package com.coremax.app.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.coremax.app.AppContainer
import com.coremax.core.designsystem.CoreMaxHeader
import com.coremax.feature.apps.AppsScreen
import com.coremax.feature.apps.AppsViewModel
import com.coremax.feature.cpumemory.CpuMemoryScreen
import com.coremax.feature.cpumemory.CpuMemoryViewModel
import com.coremax.feature.dashboard.DashboardScreen
import com.coremax.feature.dashboard.DashboardViewModel
import com.coremax.feature.dashboard.SetupScreen
import com.coremax.feature.dashboard.SetupViewModel
import com.coremax.feature.diagnostics.DiagnosticsScreen
import com.coremax.feature.diagnostics.DiagnosticsViewModel
import com.coremax.feature.gaming.GamingScreen
import com.coremax.feature.gaming.GamingViewModel
import com.coremax.feature.history.HistoryScreen
import com.coremax.feature.history.HistoryViewModel
import com.coremax.feature.optimizer.OptimizerScreen
import com.coremax.feature.optimizer.OptimizerViewModel
import com.coremax.feature.profiles.ProfilesScreen
import com.coremax.feature.profiles.ProfilesViewModel
import com.coremax.feature.settings.SettingsScreen
import kotlin.reflect.KClass

@Composable
fun CoreMaxApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val engine = container.engine

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { CoreMaxHeader() },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TopLevelDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentDestination.isInHierarchy(destination.routeClass),
                        onClick = { navController.navigateTopLevel(destination.route) },
                        icon = { Icon(painterResource(destination.icon), contentDescription = destination.label) },
                        label = { Text(destination.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = DashboardRoute,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable<DashboardRoute> {
                DashboardScreen(viewModel { DashboardViewModel(engine) }, onOpenSetup = { navController.navigate(SetupRoute) })
            }
            composable<SetupRoute> {
                SetupScreen(viewModel { SetupViewModel(engine) }, onDone = { navController.popBackStack() })
            }
            composable<DiagnosticsRoute> { DiagnosticsScreen(viewModel { DiagnosticsViewModel(engine) }) }
            composable<OptimizerRoute> {
                OptimizerScreen(viewModel { OptimizerViewModel(engine) }, onOpenSetup = { navController.navigate(SetupRoute) })
            }
            composable<AppsRoute> { AppsScreen(viewModel { AppsViewModel(engine) }) }
            composable<MoreRoute> {
                MoreScreen(onOpen = { route -> navController.navigate(route) })
            }
            composable<CpuMemoryRoute> { CpuMemoryScreen(viewModel { CpuMemoryViewModel(engine) }) }
            composable<GamingRoute> { GamingScreen(viewModel { GamingViewModel(engine) }) }
            composable<ProfilesRoute> { ProfilesScreen(viewModel { ProfilesViewModel(engine) }) }
            composable<HistoryRoute> { HistoryScreen(viewModel { HistoryViewModel(engine) }) }
            composable<SettingsRoute> { SettingsScreen() }
        }
    }
}

private fun NavDestination?.isInHierarchy(route: KClass<*>): Boolean =
    this?.hierarchy?.any { it.hasRoute(route) } ?: false

private fun NavHostController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

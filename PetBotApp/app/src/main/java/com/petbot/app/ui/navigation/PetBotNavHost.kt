package com.petbot.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.petbot.app.ai.DeepSeekVisionService
import com.petbot.app.bluetooth.RobotBluetoothManager
import com.petbot.app.ui.screens.EventDetailScreen
import com.petbot.app.ui.screens.HealthEventsScreen
import com.petbot.app.ui.screens.LiveMonitorScreen
import com.petbot.app.ui.theme.AppBackground
import com.petbot.app.ui.theme.CardSurface
import com.petbot.app.ui.theme.CoralPrimary
import com.petbot.app.ui.theme.CoralPrimaryLight
import com.petbot.app.ui.theme.TextSecondary

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private object Routes {
    const val LIVE = "live_monitor"
    const val EVENTS = "health_events"
    const val DETAIL = "event_detail/{eventId}"

    fun detail(eventId: String) = "event_detail/$eventId"
}

@Composable
fun PetBotNavHost(
    bluetoothManager: RobotBluetoothManager,
    visionService: DeepSeekVisionService
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val tabs = listOf(
        BottomTab(Routes.LIVE, "实时看护", Icons.Rounded.Videocam),
        BottomTab(Routes.EVENTS, "健康动态", Icons.Rounded.MonitorHeart)
    )

    val showBottomBar = currentRoute == Routes.LIVE || currentRoute == Routes.EVENTS

    Scaffold(
        containerColor = AppBackground,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = CardSurface) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CoralPrimary,
                                selectedTextColor = CoralPrimary,
                                indicatorColor = CoralPrimaryLight,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.LIVE,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.LIVE) {
                LiveMonitorScreen(
                    bluetoothManager = bluetoothManager,
                    visionService = visionService,
                    onOpenEventDetail = { eventId ->
                        navController.navigate(Routes.detail(eventId))
                    }
                )
            }
            composable(Routes.EVENTS) {
                HealthEventsScreen(
                    visionService = visionService,
                    onEventClick = { eventId ->
                        navController.navigate(Routes.detail(eventId))
                    }
                )
            }
            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument("eventId") { type = NavType.StringType })
            ) { entry ->
                val eventId = entry.arguments?.getString("eventId").orEmpty()
                EventDetailScreen(
                    eventId = eventId,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

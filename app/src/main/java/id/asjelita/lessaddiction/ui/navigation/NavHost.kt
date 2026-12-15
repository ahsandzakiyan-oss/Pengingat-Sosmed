package id.asjelita.lessaddiction.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.asjelita.lessaddiction.MainActivity
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.ui.screens.tasks.TasksScreen
import id.asjelita.lessaddiction.ui.screens.allowlist.AllowlistEditorScreen
import id.asjelita.lessaddiction.ui.screens.allowlist.AllowlistsScreen
import id.asjelita.lessaddiction.ui.screens.backup.BackupScreen
import id.asjelita.lessaddiction.ui.screens.discipline.DisciplineScreen
import id.asjelita.lessaddiction.ui.screens.block.BlockScreen
import id.asjelita.lessaddiction.ui.screens.home.HomeScreen
import id.asjelita.lessaddiction.ui.screens.insights.InsightsScreen
import id.asjelita.lessaddiction.ui.screens.picker.AppPickerScreen
import id.asjelita.lessaddiction.ui.screens.quick.QuickBlockScreen
import id.asjelita.lessaddiction.ui.screens.schedule.ScheduleEditorScreen
import androidx.navigation.NavType
import androidx.navigation.navArgument
import id.asjelita.lessaddiction.ui.screens.schedule.ScheduleScreen
import id.asjelita.lessaddiction.ui.screens.settings.SettingsScreen
import id.asjelita.lessaddiction.ui.theme.La

enum class Dest(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    HOME("home", R.string.nav_home, R.drawable.ic_home),
    DISCIPLINE(MainActivity.ROUTE_DISCIPLINE, R.string.nav_discipline, R.drawable.ic_discipline),
    BLOCK("block", R.string.nav_block, R.drawable.ic_block),
    SCHEDULE("schedule", R.string.nav_schedule, R.drawable.ic_schedule),
    INSIGHTS("insights", R.string.nav_insights, R.drawable.ic_insights),
    SETTINGS("settings", R.string.nav_settings, R.drawable.ic_settings),
}

const val PICK_APPS = "pick_apps"

@Composable
fun LessAddictionNavHost(openRoute: String? = null, onRouteOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination

    fun go(dest: Dest) {
        nav.navigate(dest.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    androidx.compose.runtime.LaunchedEffect(openRoute) {
        if (openRoute != null) {
            val tab = Dest.entries.firstOrNull { it.route == openRoute }
            runCatching { if (tab != null) go(tab) else nav.navigate(openRoute) { launchSingleTop = true } }
            onRouteOpened()
        }
    }

    val showBar = Dest.entries.any { d -> current?.hierarchy?.any { it.route == d.route } == true } || current == null

    Scaffold(
        containerColor = La.colors.background,
        bottomBar = {
            if (showBar) Column {
                id.asjelita.lessaddiction.ui.components.Divider()
                NavigationBar(containerColor = La.colors.background, tonalElevation = 0.dp) {
                    Dest.entries.forEach { dest ->
                        val selected = current?.hierarchy?.any { it.route == dest.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { go(dest) },
                            icon = { Icon(painterResource(dest.icon), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text(stringResource(dest.label), style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = La.colors.textPrimary,
                                selectedTextColor = La.colors.textPrimary,
                                indicatorColor = La.colors.card,
                                unselectedIconColor = La.colors.textSecondary,
                                unselectedTextColor = La.colors.textSecondary,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Dest.HOME.route,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(tween(180)) },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(180)) },
            popExitTransition = { fadeOut(tween(120)) },
        ) {
            composable(Dest.HOME.route) {
                HomeScreen(onOpen = ::go, onQuick = { nav.navigate("quick/$it") }, onTasks = { nav.navigate(MainActivity.ROUTE_TASKS) })
            }
            composable(Dest.DISCIPLINE.route) { DisciplineScreen() }
            composable(Dest.BLOCK.route) {
                BlockScreen(onAddApps = { nav.navigate(PICK_APPS) }, onAllowlists = { nav.navigate("allowlists") })
            }
            composable("allowlists") {
                AllowlistsScreen(onBack = { nav.popBackStack() }, onEdit = { nav.navigate("allowlist_edit/$it") })
            }
            composable("allowlist_edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                AllowlistEditorScreen(id = entry.arguments?.getLong("id") ?: 0L, onClose = { nav.popBackStack() })
            }
            composable(PICK_APPS) { AppPickerScreen(onClose = { nav.popBackStack() }) }
            composable(Dest.SCHEDULE.route) {
                ScheduleScreen(
                    onEdit = { nav.navigate("schedule_edit/$it") },
                    onStrictFocus = { nav.navigate("quick/FOCUS") },
                )
            }
            composable("quick/{kind}") { entry ->
                QuickBlockScreen(kind = entry.arguments?.getString("kind") ?: "QUICK", onClose = { nav.popBackStack() })
            }
            composable("schedule_edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                ScheduleEditorScreen(id = entry.arguments?.getLong("id") ?: 0L, onClose = { nav.popBackStack() })
            }
            composable(Dest.INSIGHTS.route) { InsightsScreen() }
            composable(Dest.SETTINGS.route) { SettingsScreen(onBackup = { nav.navigate("backup") }) }
            composable("backup") { BackupScreen(onBack = { nav.popBackStack() }) }
            composable(MainActivity.ROUTE_TASKS) { TasksScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

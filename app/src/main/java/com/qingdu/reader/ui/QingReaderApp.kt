package com.qingdu.reader.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.ui.components.LogoMark
import com.qingdu.reader.ui.detail.BookDetailScreen
import com.qingdu.reader.ui.downloads.DownloadsScreen
import com.qingdu.reader.ui.notes.NotesScreen
import com.qingdu.reader.ui.profile.ProfileScreen
import com.qingdu.reader.ui.reader.ReaderScreen
import com.qingdu.reader.ui.search.SearchScreen
import com.qingdu.reader.ui.shelf.ShelfScreen
import com.qingdu.reader.ui.theme.QingReaderTheme

private data class Destination(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val destinations = listOf(
    Destination("shelf", "书架", Icons.Outlined.Bookmarks, Icons.Filled.Bookmarks),
    Destination("notes", "印记", Icons.Outlined.EditNote, Icons.Filled.EditNote),
    Destination("profile", "我的", Icons.Outlined.Person, Icons.Filled.Person)
)

@Composable
fun QingReaderApp() {
    val appViewModel: AppViewModel = viewModel()
    val theme by appViewModel.appTheme.collectAsStateWithLifecycle()
    val message by appViewModel.message.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val isReader = currentRoute?.startsWith("reader/") == true
    val immersive = isReader || currentRoute == "search" || currentRoute == "downloads" || currentRoute?.startsWith("detail/") == true
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it.text); appViewModel.consumeMessage() }
    }

    QingReaderTheme(theme) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 840.dp && !immersive
            Row(Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = wide) {
                    QingNavigationRail(navController, currentRoute)
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = if (!immersive && !wide) 104.dp else 20.dp)) },
                    bottomBar = {
                        AnimatedVisibility(visible = !immersive && !wide, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                            QingBottomBar(navController, currentRoute)
                        }
                    }
                ) {
                    AppNavHost(navController, appViewModel)
                }
            }
        }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController, viewModel: AppViewModel) {
    NavHost(
        navController = navController,
        startDestination = "shelf",
        modifier = Modifier.fillMaxSize(),
        enterTransition = { fadeIn(tween(260)) + scaleIn(initialScale = 0.985f, animationSpec = tween(260)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(240)) },
        popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally { it / 5 } }
    ) {
        composable("shelf") {
            ShelfScreen(
                viewModel = viewModel,
                onOpenBook = { navController.openBook(it) },
                onOpenDetail = { navController.navigate("detail/${it.id}") },
                onOpenSearch = { navController.navigate("search") }
            )
        }
        composable(
            route = "search",
            enterTransition = { fadeIn(tween(240)) + slideInHorizontally(tween(300)) { it / 6 } },
            exitTransition = { fadeOut(tween(180)) },
            popExitTransition = { fadeOut(tween(220)) + slideOutHorizontally(tween(280)) { it / 6 } }
        ) {
            SearchScreen(viewModel = viewModel, onBack = { navController.popBackStack() }, onOpenBook = { navController.openBook(it) })
        }
        composable(
            route = "detail/{bookId}",
            enterTransition = { fadeIn(tween(240)) + slideInHorizontally(tween(300)) { it / 8 } },
            exitTransition = { fadeOut(tween(180)) },
            popExitTransition = { fadeOut(tween(220)) + slideOutHorizontally(tween(280)) { it / 8 } }
        ) { entry ->
            BookDetailScreen(
                bookId = entry.arguments?.getString("bookId").orEmpty(),
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onRead = { navController.openBook(it) }
            )
        }
        composable("notes") {
            NotesScreen(viewModel = viewModel, onOpen = { id, chapter, page -> navController.navigate("reader/$id?chapter=$chapter&page=$page") })
        }
        composable("profile") { ProfileScreen(viewModel, onOpenDownloads = { navController.navigate("downloads") }) }
        composable(
            route = "downloads",
            enterTransition = { fadeIn(tween(240)) + slideInHorizontally(tween(300)) { it / 8 } },
            exitTransition = { fadeOut(tween(180)) },
            popExitTransition = { fadeOut(tween(220)) + slideOutHorizontally(tween(280)) { it / 8 } }
        ) {
            DownloadsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenBook = { navController.openBook(it) }
            )
        }
        composable(
            route = "reader/{bookId}?chapter={chapter}&page={page}",
            arguments = listOf(
                navArgument("chapter") { type = NavType.IntType; defaultValue = -1 },
                navArgument("page") { type = NavType.IntType; defaultValue = -1 }
            ),
            enterTransition = { fadeIn(tween(320)) + slideInVertically(tween(380)) { it / 12 } },
            exitTransition = { fadeOut(tween(180)) },
            popExitTransition = { fadeOut(tween(260)) + slideOutVertically(tween(320)) { it / 10 } }
        ) { entry ->
            ReaderScreen(
                bookId = entry.arguments?.getString("bookId").orEmpty(),
                targetChapter = entry.arguments?.getInt("chapter", -1) ?: -1,
                targetPage = entry.arguments?.getInt("page", -1) ?: -1,
                onBack = { navController.popBackStack() },
                onOpenDetail = { navController.navigate("detail/${it.id}") }
            )
        }
    }
}

private fun NavController.openBook(book: BookEntity) = navigate("reader/${book.id}")

@Composable
private fun QingBottomBar(navController: NavHostController, currentRoute: String?) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().shadow(14.dp, RoundedCornerShape(26.dp), spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f))
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp), horizontalArrangement = Arrangement.SpaceAround) {
                destinations.forEach { destination ->
                    val selected = currentRoute == destination.route
                    Surface(
                        onClick = { navController.selectTab(destination.route) },
                        shape = RoundedCornerShape(19.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 6.dp)) {
                            Icon(if (selected) destination.selectedIcon else destination.icon, destination.label, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(23.dp))
                            Text(destination.label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QingNavigationRail(navController: NavHostController, currentRoute: String?) {
    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer, header = { LogoMark(Modifier.padding(vertical = 22.dp), color = MaterialTheme.colorScheme.primary) }) {
        Spacer(Modifier.height(24.dp))
        destinations.forEach { destination ->
            NavigationRailItem(
                selected = currentRoute == destination.route,
                onClick = { navController.selectTab(destination.route) },
                icon = { Icon(if (currentRoute == destination.route) destination.selectedIcon else destination.icon, destination.label) },
                label = { Text(destination.label) },
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
    }
}

private fun NavHostController.selectTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

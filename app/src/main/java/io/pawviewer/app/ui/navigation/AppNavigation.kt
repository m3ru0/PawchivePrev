package io.pawviewer.app.ui.navigation

import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.pawviewer.app.PawViewerApp
import io.pawviewer.app.data.network.MegaCrypto
import io.pawviewer.app.ui.screens.CreatorDetailScreen
import io.pawviewer.app.ui.screens.ExploreScreen
import io.pawviewer.app.ui.screens.FavoritesScreen
import io.pawviewer.app.ui.screens.HistoryScreen
import io.pawviewer.app.ui.screens.MegaViewerScreen
import io.pawviewer.app.ui.screens.PostDetailScreen
import io.pawviewer.app.ui.screens.SettingsScreen
import io.pawviewer.app.ui.screens.VideoPlayerScreen
import io.pawviewer.app.ui.screens.WebViewScreen
import io.pawviewer.app.ui.theme.PawColors
import io.pawviewer.app.ui.viewmodel.AppViewModelFactory
import io.pawviewer.app.ui.viewmodel.CreatorDetailViewModel
import io.pawviewer.app.ui.viewmodel.ExploreViewModel
import io.pawviewer.app.ui.viewmodel.FavoritesViewModel
import io.pawviewer.app.ui.viewmodel.HistoryViewModel
import io.pawviewer.app.ui.viewmodel.PostDetailViewModel
import io.pawviewer.app.ui.viewmodel.SettingsViewModel

private data class BottomNavTab(val route: String, val label: String, val icon: ImageVector)

private val MAIN_TABS = listOf(
    BottomNavTab("explore", "Explorar", Icons.Filled.Explore),
    BottomNavTab("favorites", "Favoritos", Icons.Filled.Favorite),
    BottomNavTab("history", "Historial", Icons.Filled.History),
    BottomNavTab("settings", "Ajustes", Icons.Filled.Settings),
)

private fun encodeArg(value: String): String =
    Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

private fun decodeArg(encoded: String): String =
    String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)

@Composable
private fun FloatingPawBottomBar(
    currentRoute: String?,
    onSelect: (String) -> Unit,
) {
    val barBg = if (PawColors.isDark) PawColors.card else PawColors.accent
    val barBorder = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = barBg,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 6.dp,
            border = barBorder,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MAIN_TABS.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val circleBg = when {
                        PawColors.isDark && selected -> PawColors.accent
                        PawColors.isDark -> PawColors.elevated
                        selected -> PawColors.pillActive
                        else -> PawColors.onAccent
                    }
                    val iconTint = when {
                        PawColors.isDark && selected -> PawColors.onAccent
                        PawColors.isDark -> PawColors.textMuted
                        selected -> PawColors.onPillActive
                        else -> PawColors.accent
                    }
                    Surface(
                        color = circleBg,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onSelect(tab.route) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = iconTint,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PawViewerRoot(app: PawViewerApp) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val factory = AppViewModelFactory(app.repository)
    val exploreVm: ExploreViewModel = viewModel(factory = factory)
    val favoritesVm: FavoritesViewModel = viewModel(factory = factory)
    val historyVm: HistoryViewModel = viewModel(factory = factory)
    val settingsVm: SettingsViewModel = viewModel(factory = factory)
    val settings by settingsVm.settings.collectAsStateWithLifecycle()

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = currentRoute in MAIN_TABS.map { it.route }

    val openCreator: (String, String) -> Unit = { service, userId ->
        navController.navigate("creator/${encodeArg(service)}/${encodeArg(userId)}")
    }
    val openPost: (String, String, String) -> Unit = { service, userId, postId ->
        navController.navigate("post/${encodeArg(service)}/${encodeArg(userId)}/${encodeArg(postId)}")
    }
    val openVideo: (String, String, Boolean) -> Unit = { url, title, resolveMf ->
        navController.navigate("video/${encodeArg(url)}/${encodeArg(title.ifBlank { "Video" })}/$resolveMf")
    }
    val openWeb: (String, String, Boolean) -> Unit = { url, title, loginMode ->
        val safeTitle = title.ifBlank { "Visor" }
        if (!loginMode && MegaCrypto.parseLink(url) != null) {
            navController.navigate("mega/${encodeArg(url)}/${encodeArg(title.ifBlank { "MEGA" })}")
        } else {
            navController.navigate("web/${encodeArg(url)}/${encodeArg(safeTitle)}/$loginMode")
        }
    }
    val openLogin: () -> Unit = {
        openWeb("${settings.normalizedBaseUrl}/account/login", "Cuenta Pawchive", true)
    }

    Scaffold(
        containerColor = PawColors.background,
        bottomBar = {
            if (showBottomBar) {
                FloatingPawBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "explore",
            modifier = Modifier.padding(innerPadding),
        ) {
            composable("explore") {
                ExploreScreen(
                    viewModel = exploreVm,
                    onOpenCreator = openCreator,
                    onOpenPost = openPost,
                    onOpenLogin = openLogin,
                )
            }

            composable("favorites") {
                FavoritesScreen(
                    viewModel = favoritesVm,
                    onOpenCreator = openCreator,
                    onOpenPost = openPost,
                    onOpenLogin = openLogin,
                )
            }

            composable("history") {
                HistoryScreen(
                    viewModel = historyVm,
                    onOpenCreator = openCreator,
                    onOpenPost = openPost,
                )
            }

            composable("settings") {
                SettingsScreen(
                    viewModel = settingsVm,
                    onOpenLogin = openLogin,
                )
            }

            composable(
                route = "creator/{service}/{userId}",
                arguments = listOf(
                    navArgument("service") { type = NavType.StringType },
                    navArgument("userId") { type = NavType.StringType },
                ),
            ) { entry ->
                val service = decodeArg(entry.arguments?.getString("service").orEmpty())
                val userId = decodeArg(entry.arguments?.getString("userId").orEmpty())
                val vm: CreatorDetailViewModel = viewModel(
                    key = "creator_${service}_$userId",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                            CreatorDetailViewModel(app.repository, service, userId) as T
                    },
                )
                CreatorDetailScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenCreator = openCreator,
                    onOpenPost = openPost,
                    onOpenWeb = { u, t -> openWeb(u, t, false) },
                )
            }

            composable(
                route = "post/{service}/{userId}/{postId}",
                arguments = listOf(
                    navArgument("service") { type = NavType.StringType },
                    navArgument("userId") { type = NavType.StringType },
                    navArgument("postId") { type = NavType.StringType },
                ),
            ) { entry ->
                val service = decodeArg(entry.arguments?.getString("service").orEmpty())
                val userId = decodeArg(entry.arguments?.getString("userId").orEmpty())
                val postId = decodeArg(entry.arguments?.getString("postId").orEmpty())
                val vm: PostDetailViewModel = viewModel(
                    key = "post_${service}_${userId}_$postId",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                            PostDetailViewModel(app.repository, service, userId, postId) as T
                    },
                )
                PostDetailScreen(
                    viewModel = vm,
                    okHttpClient = app.client.okHttpClient,
                    onBack = { navController.popBackStack() },
                    onOpenCreator = openCreator,
                    onPlayVideo = openVideo,
                    onOpenWeb = { u, t -> openWeb(u, t, false) },
                )
            }

            composable(
                route = "video/{url}/{title}/{resolveMf}",
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType },
                    navArgument("resolveMf") { type = NavType.BoolType },
                ),
            ) { entry ->
                val url = decodeArg(entry.arguments?.getString("url").orEmpty())
                val title = decodeArg(entry.arguments?.getString("title").orEmpty())
                val resolveMf = entry.arguments?.getBoolean("resolveMf") ?: false
                VideoPlayerScreen(
                    sourceUrl = url,
                    initialTitle = title,
                    resolveMediaFire = resolveMf,
                    autoPlay = settings.autoPlayVideos,
                    okHttpClient = app.client.okHttpClient,
                    onBack = { navController.popBackStack() },
                    onOpenInWebView = { u, t -> openWeb(u, t, false) },
                )
            }

            composable(
                route = "mega/{url}/{title}",
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType },
                ),
            ) { entry ->
                val url = decodeArg(entry.arguments?.getString("url").orEmpty())
                val title = decodeArg(entry.arguments?.getString("title").orEmpty())
                MegaViewerScreen(
                    url = url,
                    title = title,
                    onBack = { navController.popBackStack() },
                    onOpenInBrowser = { rawUrl ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)))
                        }
                    },
                )
            }

            composable(
                route = "web/{url}/{title}/{loginMode}",
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType },
                    navArgument("loginMode") { type = NavType.BoolType },
                ),
            ) { entry ->
                val url = decodeArg(entry.arguments?.getString("url").orEmpty())
                val title = decodeArg(entry.arguments?.getString("title").orEmpty())
                val loginMode = entry.arguments?.getBoolean("loginMode") ?: false
                WebViewScreen(
                    url = url,
                    title = title,
                    isLoginMode = loginMode,
                    onBack = { navController.popBackStack() },
                    onLoginDone = {
                        navController.popBackStack()
                        favoritesVm.syncFromAccount()
                    },
                )
            }
        }
    }
}

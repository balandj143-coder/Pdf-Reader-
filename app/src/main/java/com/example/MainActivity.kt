package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.studio.audio.VoiceRecorderScreen
import com.example.studio.board.TeachingBoardScreen
import com.example.studio.dashboard.DashboardScreen
import com.example.studio.data.StudioSettings
import com.example.studio.data.ThemePreference
import com.example.studio.editor.VideoEditorScreen
import com.example.studio.files.FileManagerScreen
import com.example.studio.i18n.LocalStudioStrings
import com.example.studio.i18n.stringsFor
import com.example.studio.pdf.PdfReaderScreen
import com.example.studio.recording.ScreenRecorderScreen
import com.example.studio.settings.SettingsScreen
import com.example.studio.youtube.YouTubeStudioScreen
import com.example.ui.theme.StudioTheme
import kotlinx.serialization.Serializable

@Serializable object RouteDashboard
@Serializable data class RoutePdfReader(val filePath: String? = null)
@Serializable object RouteTeachingBoard
@Serializable object RouteYouTubeStudio
@Serializable object RouteFileManager
@Serializable object RouteScreenRecorder
@Serializable object RouteVoiceRecorder
@Serializable data class RouteVideoEditor(val videoPath: String? = null)
@Serializable object RouteCloudSync
@Serializable object RouteSettings

private data class TopLevelNavItem(
    val label: String,
    val icon: ImageVector,
    val route: Any,
    val testTag: String,
    val matches: (androidx.navigation.NavDestination?) -> Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RJSmartTeachingStudioRoot()
        }
    }
}

@Composable
fun RJSmartTeachingStudioRoot() {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = StudioSettings())

    val darkTheme = when (settings.themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }
    val strings = remember(settings.language) { stringsFor(settings.language) }

    CompositionLocalProvider(LocalStudioStrings provides strings) {
        StudioTheme(darkTheme = darkTheme) {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDest = navBackStackEntry?.destination

            val topLevelItems = listOf(
                TopLevelNavItem(
                    label = strings.navDashboard,
                    icon = Icons.Default.Dashboard,
                    route = RouteDashboard,
                    testTag = "nav_dashboard",
                    matches = { it?.hasRoute<RouteDashboard>() == true }
                ),
                TopLevelNavItem(
                    label = strings.navPdf,
                    icon = Icons.Default.PictureAsPdf,
                    route = RoutePdfReader(),
                    testTag = "nav_pdf",
                    matches = { it?.hasRoute<RoutePdfReader>() == true }
                ),
                TopLevelNavItem(
                    label = strings.navBoard,
                    icon = Icons.Default.Draw,
                    route = RouteTeachingBoard,
                    testTag = "nav_board",
                    matches = { it?.hasRoute<RouteTeachingBoard>() == true }
                ),
                TopLevelNavItem(
                    label = strings.navStudio,
                    icon = Icons.Default.VideoCall,
                    route = RouteYouTubeStudio,
                    testTag = "nav_youtube",
                    matches = { it?.hasRoute<RouteYouTubeStudio>() == true }
                ),
                TopLevelNavItem(
                    label = strings.navFiles,
                    icon = Icons.Default.Folder,
                    route = RouteFileManager,
                    testTag = "nav_files",
                    matches = { it?.hasRoute<RouteFileManager>() == true }
                )
            )

            val showTopLevelNav = topLevelItems.any { it.matches(currentDest) }

            fun navigateTopLevel(route: Any) {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 680.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (showTopLevelNav && !useNavRail) {
                            NavigationBar {
                                topLevelItems.forEach { item ->
                                    NavigationBarItem(
                                        selected = item.matches(currentDest),
                                        onClick = { navigateTopLevel(item.route) },
                                        icon = { Icon(item.icon, contentDescription = item.label) },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (showTopLevelNav && useNavRail) {
                            NavigationRail {
                                topLevelItems.forEach { item ->
                                    NavigationRailItem(
                                        selected = item.matches(currentDest),
                                        onClick = { navigateTopLevel(item.route) },
                                        icon = { Icon(item.icon, contentDescription = item.label) },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = RouteDashboard,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable<RouteDashboard> {
                                DashboardScreen(
                                    onOpenPdfReader = { navigateTopLevel(RoutePdfReader()) },
                                    onOpenBoard = { navigateTopLevel(RouteTeachingBoard) },
                                    onOpenScreenRecorder = { navController.navigate(RouteScreenRecorder) },
                                    onOpenVoiceRecorder = { navController.navigate(RouteVoiceRecorder) },
                                    onOpenYouTubeStudio = { navigateTopLevel(RouteYouTubeStudio) },
                                    onOpenVideoEditor = { navController.navigate(RouteVideoEditor()) },
                                    onOpenFileManager = { navigateTopLevel(RouteFileManager) },
                                    onOpenCloudSync = { navController.navigate(RouteCloudSync) },
                                    onOpenSettings = { navController.navigate(RouteSettings) }
                                )
                            }
                            composable<RoutePdfReader> { backStackEntry ->
                                val args = backStackEntry.toRoute<RoutePdfReader>()
                                PdfReaderScreen(
                                    initialFilePath = args.filePath,
                                    onBack = null
                                )
                            }
                            composable<RouteTeachingBoard> {
                                TeachingBoardScreen(onBack = null)
                            }
                            composable<RouteYouTubeStudio> {
                                YouTubeStudioScreen(onBack = null)
                            }
                            composable<RouteFileManager> {
                                FileManagerScreen(
                                    onOpenPdfFile = { path ->
                                        navController.navigate(RoutePdfReader(filePath = path))
                                    },
                                    onOpenVideoInEditor = { path ->
                                        navController.navigate(RouteVideoEditor(videoPath = path))
                                    },
                                    onOpenCloudSync = { navController.navigate(RouteCloudSync) }
                                )
                            }
                            composable<RouteScreenRecorder> {
                                ScreenRecorderScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenVideoEditor = { path ->
                                        navController.navigate(RouteVideoEditor(videoPath = path))
                                    }
                                )
                            }
                            composable<RouteVoiceRecorder> {
                                VoiceRecorderScreen(
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable<RouteVideoEditor> { backStackEntry ->
                                val args = backStackEntry.toRoute<RouteVideoEditor>()
                                VideoEditorScreen(
                                    initialVideoPath = args.videoPath,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable<RouteCloudSync> {
                                com.example.studio.cloud.CloudSyncScreen(
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable<RouteSettings> {
                                SettingsScreen(
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

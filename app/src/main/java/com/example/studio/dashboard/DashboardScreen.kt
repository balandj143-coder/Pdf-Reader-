package com.example.studio.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.TeachingStudioApplication
import com.example.studio.audio.AudioRecordingController
import com.example.studio.audio.AudioRecordingPhase
import com.example.studio.data.StudioSettings
import com.example.studio.data.ThemePreference
import com.example.studio.i18n.AppLanguage
import com.example.studio.i18n.LocalStudioStrings
import com.example.studio.recording.ScreenRecordingController
import com.example.studio.recording.ScreenRecordingPhase
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioLiveGreen
import com.example.ui.theme.StudioNavy
import com.example.ui.theme.StudioRecRed
import kotlinx.coroutines.launch

data class StudioActionTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun DashboardScreen(
    onOpenPdfReader: () -> Unit,
    onOpenBoard: () -> Unit,
    onOpenScreenRecorder: () -> Unit,
    onOpenVoiceRecorder: () -> Unit,
    onOpenYouTubeStudio: () -> Unit,
    onOpenVideoEditor: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()

    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = StudioSettings())
    val screenRecState by ScreenRecordingController.state.collectAsStateWithLifecycle()
    val audioRecState by AudioRecordingController.state.collectAsStateWithLifecycle()
    val telemetry = remember { app.fileManager.readDeviceTelemetry() }

    val tiles = listOf(
        StudioActionTile(
            title = strings.pdfReaderTitle,
            subtitle = strings.pdfReaderDesc,
            icon = Icons.Default.PictureAsPdf,
            accent = Color(0xFF1D63ED),
            testTag = "tile_pdf_reader",
            onClick = onOpenPdfReader
        ),
        StudioActionTile(
            title = strings.teachingBoardTitle,
            subtitle = strings.teachingBoardDesc,
            icon = Icons.Default.Draw,
            accent = Color(0xFF0EA5E9),
            testTag = "tile_teaching_board",
            onClick = onOpenBoard
        ),
        StudioActionTile(
            title = strings.screenRecorderTitle,
            subtitle = strings.screenRecorderDesc,
            icon = Icons.Default.FiberManualRecord,
            accent = StudioRecRed,
            testTag = "tile_screen_recorder",
            onClick = onOpenScreenRecorder
        ),
        StudioActionTile(
            title = strings.voiceRecorderTitle,
            subtitle = strings.voiceRecorderDesc,
            icon = Icons.Default.Mic,
            accent = StudioLiveGreen,
            testTag = "tile_voice_recorder",
            onClick = onOpenVoiceRecorder
        ),
        StudioActionTile(
            title = strings.youtubeStudioTitle,
            subtitle = strings.youtubeStudioDesc,
            icon = Icons.Default.VideoCall,
            accent = Color(0xFFDC2626),
            testTag = "tile_youtube_studio",
            onClick = onOpenYouTubeStudio
        ),
        StudioActionTile(
            title = strings.videoEditorTitle,
            subtitle = strings.videoEditorDesc,
            icon = Icons.Default.MovieCreation,
            accent = Color(0xFF7C3AED),
            testTag = "tile_video_editor",
            onClick = onOpenVideoEditor
        ),
        StudioActionTile(
            title = strings.fileManagerTitle,
            subtitle = strings.fileManagerDesc,
            icon = Icons.Default.Folder,
            accent = Color(0xFFD97706),
            testTag = "tile_file_manager",
            onClick = onOpenFileManager
        ),
        StudioActionTile(
            title = strings.cloudSyncTitle,
            subtitle = strings.cloudSyncDesc,
            icon = Icons.Default.CloudSync,
            accent = Color(0xFF0284C7),
            testTag = "tile_cloud_sync",
            onClick = onOpenCloudSync
        ),
        StudioActionTile(
            title = strings.settingsTitle,
            subtitle = "${settings.resolution.label} • ${settings.language.displayName}",
            icon = Icons.Default.Settings,
            accent = Color(0xFF475569),
            testTag = "tile_settings",
            onClick = onOpenSettings
        )
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Branded Hero Banner Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero),
                        contentDescription = "RJ Smart Teaching Studio Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        StudioNavy.copy(alpha = 0.92f),
                                        StudioNavy.copy(alpha = 0.65f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = StudioCobalt.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Cast, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = settings.watermarkText.ifBlank { "RJ Coaching Classes" },
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                // Language Switcher
                                Surface(
                                    onClick = {
                                        val nextLang = if (settings.language == AppLanguage.ENGLISH) {
                                            AppLanguage.HINDI
                                        } else AppLanguage.ENGLISH
                                        scope.launch { app.settingsStore.setLanguage(nextLang) }
                                    },
                                    color = Color(0x9907172C),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("dashboard_lang_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Language, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (settings.language == AppLanguage.ENGLISH) "हिन्दी" else "EN",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }

                                // Quick Theme Switcher
                                IconButton(
                                    onClick = {
                                        val next = when (settings.themePreference) {
                                            ThemePreference.DARK -> ThemePreference.LIGHT
                                            else -> ThemePreference.DARK
                                        }
                                        scope.launch { app.settingsStore.setThemePreference(next) }
                                    },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x9907172C))
                                        .testTag("dashboard_theme_btn")
                                ) {
                                    Icon(
                                        imageVector = if (settings.themePreference == ThemePreference.DARK) {
                                            Icons.Default.LightMode
                                        } else Icons.Default.DarkMode,
                                        contentDescription = "Toggle theme",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        Column {
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.appSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        // Active Recording Banner if recording in background
        if (screenRecState.phase != ScreenRecordingPhase.IDLE || audioRecState.phase != AudioRecordingPhase.IDLE) {
            item {
                val activeSec = if (screenRecState.phase != ScreenRecordingPhase.IDLE) {
                    screenRecState.elapsedSeconds
                } else audioRecState.elapsedSeconds
                Surface(
                    color = StudioRecRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(StudioRecRed)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = String.format("Recording Active • %02d:%02d", activeSec / 60, activeSec % 60),
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioRecRed
                            )
                        }
                        Text(
                            text = "Tap tool to control",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }

        // Telemetry Strip: Free Storage & Battery
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Storage, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(strings.storageAvailable, style = MaterialTheme.typography.bodySmall)
                            Text(telemetry.availableFormatted, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (telemetry.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                            null,
                            tint = StudioLiveGreen
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(strings.batteryLabel, style = MaterialTheme.typography.bodySmall)
                            Text("${telemetry.batteryPercent}%", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = strings.quickLaunchTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        // Responsive Grid of Studio Tools
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columns = when {
                    maxWidth >= 840.dp -> 4
                    maxWidth >= 560.dp -> 3
                    else -> 2
                }
                val rows = tiles.chunked(columns)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { tile ->
                                Card(
                                    onClick = tile.onClick,
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(tile.testTag)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(tile.accent.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = tile.icon,
                                                contentDescription = tile.title,
                                                tint = tile.accent,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = tile.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = tile.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            repeat(columns - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

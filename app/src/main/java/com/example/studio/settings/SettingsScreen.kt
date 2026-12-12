package com.example.studio.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TeachingStudioApplication
import com.example.studio.data.AudioInputMode
import com.example.studio.data.StudioSettings
import com.example.studio.data.ThemePreference
import com.example.studio.data.VideoResolution
import com.example.studio.i18n.AppLanguage
import com.example.studio.i18n.LocalStudioStrings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = StudioSettings())

    var watermarkDraft by remember(settings.watermarkText) { mutableStateOf(settings.watermarkText) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = settings.language == lang,
                                    onClick = { scope.launch { app.settingsStore.setLanguage(lang) } },
                                    label = { Text(lang.displayName) }
                                )
                            }
                        }

                        Text(strings.themeMode, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ThemePreference.SYSTEM to "System",
                                ThemePreference.LIGHT to "Light",
                                ThemePreference.DARK to "Dark"
                            ).forEach { (pref, label) ->
                                FilterChip(
                                    selected = settings.themePreference == pref,
                                    onClick = { scope.launch { app.settingsStore.setThemePreference(pref) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Recording Defaults", style = MaterialTheme.typography.titleMedium)

                        Text(strings.resolutionLabel, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoResolution.entries.forEach { res ->
                                FilterChip(
                                    selected = settings.resolution == res,
                                    onClick = { scope.launch { app.settingsStore.setResolution(res) } },
                                    label = { Text(res.label) }
                                )
                            }
                        }

                        Text(strings.fpsLabel, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 60).forEach { fps ->
                                FilterChip(
                                    selected = settings.fps == fps,
                                    onClick = { scope.launch { app.settingsStore.setFps(fps) } },
                                    label = { Text("$fps FPS") }
                                )
                            }
                        }

                        Text("Countdown Timer", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 3, 5).forEach { sec ->
                                FilterChip(
                                    selected = settings.countdownSeconds == sec,
                                    onClick = { scope.launch { app.settingsStore.setCountdownSeconds(sec) } },
                                    label = { Text(if (sec == 0) "Off" else "${sec}s") }
                                )
                            }
                        }

                        Text(strings.audioSourceLabel, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                AudioInputMode.MIC_ONLY to "Mic",
                                AudioInputMode.INTERNAL_AND_MIC to "Internal+Mic",
                                AudioInputMode.MUTE to "Mute"
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = settings.audioInputMode == mode,
                                    onClick = { scope.launch { app.settingsStore.setAudioMode(mode) } },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-save Board & PDF Notes", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = settings.autoSaveEnabled,
                                onCheckedChange = { scope.launch { app.settingsStore.setAutoSaveEnabled(it) } }
                            )
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Studio Watermark", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = watermarkDraft,
                            onValueChange = { watermarkDraft = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            scope.launch {
                                app.settingsStore.setWatermarkText(watermarkDraft.trim())
                                snackbarHostState.showSnackbar("Watermark updated")
                            }
                        }) {
                            Text(strings.save)
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(strings.credentialsNoticeTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "• YouTube Live Chat & Broadcast Status: Enter your YouTube Broadcast ID and OAuth 2.0 Bearer Token inside YouTube Studio (key icon).\n" +
                                "• YouTube RTMP Streaming: Stream key is encrypted locally via Android Keystore. Direct RTMP network uplink requires a YouTube Live Stream Key + external/companion RTMP publisher or YouTube Studio Live.\n" +
                                "• Cloud Backup & Sync: Authenticate with a Google Drive OAuth 2.0 Access Token (drive.file scope) or a custom HTTPS cloud endpoint + Bearer Token.\n" +
                                "• Internal System Audio: Supported on Android 10+ for apps that allow playback capture.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

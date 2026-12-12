package com.example.studio.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TeachingStudioApplication
import com.example.studio.camera.FloatingCameraWindow
import com.example.studio.data.AudioInputMode
import com.example.studio.data.StudioFolder
import com.example.studio.data.StudioSettings
import com.example.studio.data.VideoResolution
import com.example.studio.data.formatByteSize
import com.example.studio.i18n.LocalStudioStrings
import com.example.ui.theme.StudioLiveGreen
import com.example.ui.theme.StudioRecRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenRecorderScreen(
    onBack: () -> Unit,
    onOpenVideoEditor: (String) -> Unit
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = StudioSettings())
    val recState by ScreenRecordingController.state.collectAsStateWithLifecycle()
    val requester = rememberScreenCaptureRequester { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    var telemetry by remember(recState.phase, recState.lastSavedFile) {
        mutableStateOf(app.fileManager.readDeviceTelemetry())
    }
    var recordings by remember(recState.phase, recState.lastSavedFile) {
        mutableStateOf(app.fileManager.listFiles(StudioFolder.SCREEN_RECORDINGS))
    }

    var countdownRemaining by remember { mutableIntStateOf(0) }
    var showCamera by remember { mutableStateOf(false) }
    var frontCamera by remember { mutableStateOf(true) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.screenRecorderTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showCamera = !showCamera }) {
                        Icon(
                            imageVector = if (showCamera) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = "Facecam toggle",
                            tint = if (showCamera) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Hero Recorder Control Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val mins = recState.elapsedSeconds / 60
                            val secs = recState.elapsedSeconds % 60
                            Text(
                                text = if (countdownRemaining > 0) "Starting in $countdownRemaining..."
                                else String.format("%02d:%02d", mins, secs),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when (recState.phase) {
                                    ScreenRecordingPhase.IDLE -> "${settings.resolution.label} • ${settings.fps} FPS • ${settings.bitrateMbps} Mbps • MP4"
                                    ScreenRecordingPhase.RECORDING -> "Recording screen to Movies/RJ Smart Teaching Studio"
                                    ScreenRecordingPhase.PAUSED -> "Recording Paused"
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (recState.phase == ScreenRecordingPhase.IDLE) {
                                    Button(
                                        onClick = {
                                            if (countdownRemaining > 0) return@Button
                                            if (settings.countdownSeconds > 0) {
                                                scope.launch {
                                                    countdownRemaining = settings.countdownSeconds
                                                    while (countdownRemaining > 0) {
                                                        delay(1000L)
                                                        countdownRemaining--
                                                    }
                                                    requester.launch(settings)
                                                }
                                            } else {
                                                requester.launch(settings)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = StudioRecRed),
                                        modifier = Modifier.testTag("screen_record_start_btn")
                                    ) {
                                        Icon(Icons.Default.FiberManualRecord, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(strings.startRecording)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            val act = if (recState.phase == ScreenRecordingPhase.PAUSED) {
                                                StudioRecordingService.ACTION_RESUME
                                            } else {
                                                StudioRecordingService.ACTION_PAUSE
                                            }
                                            ScreenRecordingController.sendAction(context, act)
                                        },
                                        modifier = Modifier.testTag("screen_record_pause_btn")
                                    ) {
                                        Icon(
                                            imageVector = if (recState.phase == ScreenRecordingPhase.PAUSED) {
                                                Icons.Default.PlayArrow
                                            } else {
                                                Icons.Default.Pause
                                            },
                                            contentDescription = null
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (recState.phase == ScreenRecordingPhase.PAUSED) strings.resumeRecording
                                            else strings.pauseRecording
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            ScreenRecordingController.sendAction(context, StudioRecordingService.ACTION_STOP)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = StudioLiveGreen),
                                        modifier = Modifier.testTag("screen_record_stop_btn")
                                    ) {
                                        Icon(Icons.Default.Stop, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.stopRecording)
                                    }
                                }
                            }

                            if (!recState.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = recState.errorMessage!!,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Storage, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(strings.storageAvailable, style = MaterialTheme.typography.bodySmall)
                                    Text(telemetry.availableFormatted, style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (telemetry.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                                    null,
                                    tint = StudioLiveGreen
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(strings.batteryLabel, style = MaterialTheme.typography.bodySmall)
                                    Text("${telemetry.batteryPercent}%", style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                    }
                }

                // Quality & Audio Controls
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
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

                            Text(strings.bitrateLabel, style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(4, 8, 12, 16).forEach { mbps ->
                                    FilterChip(
                                        selected = settings.bitrateMbps == mbps,
                                        onClick = { scope.launch { app.settingsStore.setBitrateMbps(mbps) } },
                                        label = { Text("${mbps}M") }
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
                        }
                    }
                }

                // Saved Screen Recordings list
                item {
                    Text(strings.folderScreenRecordings, style = MaterialTheme.typography.titleMedium)
                }

                if (recordings.isEmpty()) {
                    item {
                        Text(
                            strings.noFilesYet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(recordings, key = { it.file.absolutePath }) { item ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall)
                                    Text(formatByteSize(item.sizeBytes), style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onOpenVideoEditor(item.file.absolutePath) }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit video")
                                }
                                IconButton(onClick = { app.fileManager.shareFile(item.file, "video/mp4") }) {
                                    Icon(Icons.Default.Share, contentDescription = strings.share)
                                }
                            }
                        }
                    }
                }
            }

            FloatingCameraWindow(
                visible = showCamera,
                useFrontCamera = frontCamera,
                onFlipCamera = { frontCamera = !frontCamera },
                onClose = { showCamera = false }
            )
        }
    }
}

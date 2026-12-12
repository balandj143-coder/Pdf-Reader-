package com.example.studio.audio

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TeachingStudioApplication
import com.example.studio.data.StudioFolder
import com.example.studio.data.formatByteSize
import com.example.studio.i18n.LocalStudioStrings
import com.example.ui.theme.StudioLiveGreen
import com.example.ui.theme.StudioRecRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceRecorderScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val audioState by AudioRecordingController.state.collectAsStateWithLifecycle()

    var noiseReduction by remember { mutableStateOf(true) }
    var selectedFormat by remember { mutableStateOf("m4a") }
    var files by remember(audioState.phase, audioState.lastSavedFile) {
        mutableStateOf(app.fileManager.listFiles(StudioFolder.AUDIO_RECORDINGS))
    }

    // Live waveform history
    val waveBars = remember { mutableStateListOf<Float>().apply { repeat(28) { add(0.12f) } } }
    LaunchedEffect(audioState.amplitudeNormalized, audioState.phase) {
        if (audioState.phase == AudioRecordingPhase.RECORDING) {
            waveBars.removeAt(0)
            waveBars.add(audioState.amplitudeNormalized.coerceIn(0.1f, 1f))
        }
    }

    // Simple MediaPlayer for previewing recorded audio files
    var playingPath by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer?.release() }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.RECORD_AUDIO] == true) {
            AudioRecordingController.startRecording(context, noiseReduction, selectedFormat)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.voiceRecorderTitle) },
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val mins = audioState.elapsedSeconds / 60
                        val secs = audioState.elapsedSeconds % 60
                        Text(
                            text = String.format("%02d:%02d", mins, secs),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold
                        )

                        // Animated waveform bars
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            waveBars.forEach { level ->
                                Box(
                                    modifier = Modifier
                                        .width(6.dp)
                                        .height((10 + level * 52).dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            if (audioState.phase == AudioRecordingPhase.RECORDING) StudioRecRed
                                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        )
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (audioState.phase == AudioRecordingPhase.IDLE) {
                                Button(
                                    onClick = {
                                        val hasMic = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasMic) {
                                            AudioRecordingController.startRecording(context, noiseReduction, selectedFormat)
                                        } else {
                                            val req = buildList {
                                                add(Manifest.permission.RECORD_AUDIO)
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            }.toTypedArray()
                                            permLauncher.launch(req)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioRecRed),
                                    modifier = Modifier.testTag("voice_start_btn")
                                ) {
                                    Icon(Icons.Default.Mic, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.startRecording)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        val act = if (audioState.phase == AudioRecordingPhase.PAUSED) {
                                            AudioRecorderService.ACTION_RESUME
                                        } else {
                                            AudioRecorderService.ACTION_PAUSE
                                        }
                                        AudioRecordingController.sendAction(context, act)
                                    }
                                ) {
                                    Icon(
                                        if (audioState.phase == AudioRecordingPhase.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause,
                                        null
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (audioState.phase == AudioRecordingPhase.PAUSED) strings.resumeRecording
                                        else strings.pauseRecording
                                    )
                                }
                                Button(
                                    onClick = {
                                        AudioRecordingController.sendAction(context, AudioRecorderService.ACTION_STOP)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioLiveGreen),
                                    modifier = Modifier.testTag("voice_stop_btn")
                                ) {
                                    Icon(Icons.Default.Stop, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.stopRecording)
                                }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Noise Reduction", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Hardware voice communication filter where supported",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = noiseReduction, onCheckedChange = { noiseReduction = it })
                        }

                        Text("Export Format", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("m4a" to "M4A (AAC HD)", "aac" to "AAC Stream").forEach { (ext, label) ->
                                FilterChip(
                                    selected = selectedFormat == ext,
                                    onClick = { selectedFormat = ext },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(strings.folderAudioRecordings, style = MaterialTheme.typography.titleMedium)
            }

            if (files.isEmpty()) {
                item {
                    Text(
                        strings.noFilesYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(files, key = { it.file.absolutePath }) { item ->
                    val isPlaying = playingPath == item.file.absolutePath
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (isPlaying) {
                                        runCatching { mediaPlayer?.stop() }
                                        runCatching { mediaPlayer?.release() }
                                        mediaPlayer = null
                                        playingPath = null
                                    } else {
                                        runCatching { mediaPlayer?.release() }
                                        val mp = MediaPlayer().apply {
                                            setDataSource(item.file.absolutePath)
                                            prepare()
                                            start()
                                            setOnCompletionListener {
                                                playingPath = null
                                            }
                                        }
                                        mediaPlayer = mp
                                        playingPath = item.file.absolutePath
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = "Play audio",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Icon(Icons.Default.GraphicEq, null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${item.extension.uppercase()} • ${formatByteSize(item.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = { app.fileManager.shareFile(item.file, "audio/*") }) {
                                Icon(Icons.Default.Share, contentDescription = strings.share)
                            }
                            IconButton(onClick = {
                                if (isPlaying) {
                                    runCatching { mediaPlayer?.release() }
                                    mediaPlayer = null
                                    playingPath = null
                                }
                                app.fileManager.deleteFile(item.file)
                                files = app.fileManager.listFiles(StudioFolder.AUDIO_RECORDINGS)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = strings.delete)
                            }
                        }
                    }
                }
            }
        }
    }
}

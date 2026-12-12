package com.example.studio.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.TeachingStudioApplication
import com.example.studio.data.StudioFolder
import com.example.studio.data.StudioSettings
import com.example.studio.data.VideoResolution
import com.example.studio.i18n.LocalStudioStrings
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(
    initialVideoPath: String? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = StudioSettings())

    var selectedUri by remember {
        mutableStateOf(
            initialVideoPath?.takeIf { it.isNotBlank() }?.let { Uri.fromFile(File(it)) }
        )
    }
    var durationMs by remember { mutableLongStateOf(0L) }
    var trimRange by remember { mutableStateOf(0f..1f) }
    var cutMiddleEnabled by remember { mutableStateOf(false) }
    var cutRange by remember { mutableStateOf(0.35f..0.65f) }
    var includeIntroOutro by remember { mutableStateOf(true) }
    var titleText by remember { mutableStateOf("") }
    var subtitleText by remember { mutableStateOf("") }
    var watermarkText by remember(settings.watermarkText) { mutableStateOf(settings.watermarkText) }
    var exportRes by remember { mutableStateOf(VideoResolution.FHD_1080) }

    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportedFile by remember { mutableStateOf<File?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            exportedFile = null
        }
    }

    val exoPlayer = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(selectedUri) {
        val uri = selectedUri ?: return@LaunchedEffect
        durationMs = VideoEditorEngine.probeVideoDurationMs(context, uri).coerceAtLeast(1000L)
        trimRange = 0f..1f
        cutRange = 0.35f..0.65f
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
    }

    val studioVideos = remember {
        app.fileManager.listFiles(StudioFolder.SCREEN_RECORDINGS) +
            app.fileManager.listFiles(StudioFolder.RECORDED_VIDEOS)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.videoEditorTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.testTag("editor_pick_video_btn")
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = "Pick video")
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
            if (selectedUri == null) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.MovieCreation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text("Select a Teaching Video to Edit", style = MaterialTheme.typography.titleMedium)
                            Button(
                                onClick = {
                                    videoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Choose from Gallery / Photos")
                            }
                            if (studioVideos.isNotEmpty()) {
                                Text("Or pick a Studio Recording:", style = MaterialTheme.typography.labelMedium)
                                studioVideos.take(5).forEach { item ->
                                    OutlinedButton(
                                        onClick = { selectedUri = Uri.fromFile(item.file) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(item.name)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(16.dp))
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = true
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val startMs = (trimRange.start * durationMs).toLong()
                            val endMs = (trimRange.endInclusive * durationMs).toLong()
                            Text(
                                "${strings.trimVideo}: ${formatDuration(startMs)} – ${formatDuration(endMs)}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            RangeSlider(
                                value = trimRange,
                                onValueChange = { trimRange = it },
                                valueRange = 0f..1f
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(strings.cutMiddle, style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = cutMiddleEnabled,
                                    onCheckedChange = { cutMiddleEnabled = it }
                                )
                            }

                            if (cutMiddleEnabled) {
                                val cStart = (cutRange.start * durationMs).toLong()
                                val cEnd = (cutRange.endInclusive * durationMs).toLong()
                                Text(
                                    "Remove segment: ${formatDuration(cStart)} – ${formatDuration(cEnd)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                RangeSlider(
                                    value = cutRange,
                                    onValueChange = { cutRange = it },
                                    valueRange = trimRange.start..trimRange.endInclusive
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(strings.addIntroOutro, style = MaterialTheme.typography.titleSmall)
                                Switch(checked = includeIntroOutro, onCheckedChange = { includeIntroOutro = it })
                            }
                            OutlinedTextField(
                                value = titleText,
                                onValueChange = { titleText = it },
                                label = { Text("Lesson Title Overlay") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = subtitleText,
                                onValueChange = { subtitleText = it },
                                label = { Text("Subtitle / Chapter") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = watermarkText,
                                onValueChange = { watermarkText = it },
                                label = { Text("Watermark") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text("Export Resolution", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VideoResolution.entries.forEach { res ->
                                    FilterChip(
                                        selected = exportRes == res,
                                        onClick = { exportRes = res },
                                        label = { Text(res.label) }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    if (isExporting) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(
                                progress = { exportProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "Rendering MP4 (${(exportProgress * 100).toInt()}%)...",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                val uri = selectedUri ?: return@Button
                                isExporting = true
                                exportProgress = 0f
                                scope.launch {
                                    val outFile = app.fileManager.createTimestampedFile(
                                        StudioFolder.EXPORTED_FILES,
                                        "RJ_Edited",
                                        "mp4"
                                    )
                                    val cfg = VideoEditConfig(
                                        sourceUri = uri,
                                        totalDurationMs = durationMs,
                                        trimStartMs = (trimRange.start * durationMs).toLong(),
                                        trimEndMs = (trimRange.endInclusive * durationMs).toLong(),
                                        cutMiddleEnabled = cutMiddleEnabled,
                                        cutStartMs = (cutRange.start * durationMs).toLong(),
                                        cutEndMs = (cutRange.endInclusive * durationMs).toLong(),
                                        includeIntroOutro = includeIntroOutro,
                                        titleText = titleText,
                                        subtitleText = subtitleText,
                                        watermarkText = watermarkText,
                                        exportResolution = exportRes
                                    )
                                    val result = VideoEditorEngine.exportEditedVideo(
                                        context = context,
                                        config = cfg,
                                        outputFile = outFile,
                                        onProgress = { exportProgress = it }
                                    )
                                    isExporting = false
                                    result.onSuccess { file ->
                                        app.fileManager.publishVideoToMediaStore(file, "RJ Smart Teaching Studio/Exported")
                                        exportedFile = file
                                        snackbarHostState.showSnackbar("Exported: ${file.name}")
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar("Export error: ${err.localizedMessage}")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_export_btn")
                        ) {
                            Text(strings.exportVideo)
                        }
                    }

                    val doneFile = exportedFile
                    if (doneFile != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { app.fileManager.shareFile(doneFile, "video/mp4") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${strings.share} (${doneFile.name})")
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return String.format("%02d:%02d", sec / 60, sec % 60)
}

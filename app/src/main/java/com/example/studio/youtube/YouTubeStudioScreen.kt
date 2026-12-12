package com.example.studio.youtube

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TeachingStudioApplication
import com.example.studio.camera.FloatingCameraWindow
import com.example.studio.data.StudioSettings
import com.example.studio.drawing.BoardMode
import com.example.studio.drawing.DrawStroke
import com.example.studio.drawing.DrawingTool
import com.example.studio.drawing.NormalizedPoint
import com.example.studio.drawing.PenType
import com.example.studio.drawing.StudioDrawingCanvas
import com.example.studio.drawing.StudioPenToolbar
import com.example.studio.i18n.LocalStudioStrings
import com.example.studio.pdf.PdfEngine
import com.example.studio.recording.ScreenRecordingController
import com.example.studio.recording.ScreenRecordingPhase
import com.example.studio.recording.StudioRecordingService
import com.example.studio.recording.rememberScreenCaptureRequester
import com.example.ui.theme.StudioChalkboard
import com.example.ui.theme.StudioLiveGreen
import com.example.ui.theme.StudioRecRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class StudioCanvasSource { BOARD, PDF }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeStudioScreen(
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = StudioSettings())
    val pdfDocs by app.repository.observePdfDocuments().collectAsStateWithLifecycle(initialValue = emptyList())
    val screenRecState by ScreenRecordingController.state.collectAsStateWithLifecycle()
    val networkHealth by remember { observeNetworkHealth(context) }.collectAsStateWithLifecycle(
        initialValue = NetworkStreamHealth(true, "Checking...", 0, 0)
    )
    val captureRequester = rememberScreenCaptureRequester { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    var canvasSource by remember { mutableStateOf(StudioCanvasSource.BOARD) }
    var boardMode by remember { mutableStateOf(BoardMode.BLACKBOARD) }
    val boardStrokes = remember { mutableStateListOf<DrawStroke>() }
    val redoStrokes = remember { mutableStateListOf<DrawStroke>() }

    var selectedPdfIndex by remember { mutableIntStateOf(0) }
    var pdfPageIndex by remember { mutableIntStateOf(0) }
    var pdfBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val pdfEngine = remember { PdfEngine() }

    var activeTool by remember { mutableStateOf(DrawingTool.PEN) }
    var activePenType by remember { mutableStateOf(PenType.BALLPOINT) }
    var activeColor by remember { mutableStateOf(Color.White) }
    var strokeWidthDp by remember { mutableFloatStateOf(4.5f) }

    var showCamera by remember { mutableStateOf(true) }
    var frontCamera by remember { mutableStateOf(true) }
    var showStreamConfigDialog by remember { mutableStateOf(false) }
    var showLivePanel by remember { mutableStateOf(false) }

    // YouTube Live API polling state
    var broadcastStatus by remember { mutableStateOf("Not Connected") }
    var liveChatId by remember { mutableStateOf<String?>(null) }
    var chatMessages by remember { mutableStateOf<List<YouTubeChatMessageItem>>(emptyList()) }
    var chatError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(canvasSource, selectedPdfIndex, pdfPageIndex, pdfDocs) {
        if (canvasSource == StudioCanvasSource.PDF && pdfDocs.isNotEmpty()) {
            val doc = pdfDocs.getOrNull(selectedPdfIndex) ?: pdfDocs.first()
            val file = File(doc.localPath)
            if (file.exists()) {
                pdfBitmap = pdfEngine.renderPage(file, pdfPageIndex.coerceIn(0, (doc.totalPages - 1).coerceAtLeast(0)), 1200)
            }
        }
    }

    suspend fun refreshYouTubeStatus() {
        val token = settings.decryptedOAuthToken()
        val broadcastId = settings.youtubeBroadcastId
        if (token.isBlank() || broadcastId.isBlank()) {
            broadcastStatus = if (settings.decryptedStreamKey().isNotBlank()) "Stream Key Configured (RTMP)" else "Setup Required"
            chatError = null
            return
        }
        runCatching {
            val resp = YouTubeApiClient.api.getBroadcastDetails("Bearer $token", broadcastId = broadcastId)
            val item = resp.items.firstOrNull()
            if (item != null) {
                broadcastStatus = "${item.snippet?.title.orEmpty()} (${item.status?.lifeCycleStatus ?: "ready"})"
                liveChatId = item.snippet?.liveChatId
                chatError = null
                val chatId = liveChatId
                if (!chatId.isNullOrBlank()) {
                    val chatResp = YouTubeApiClient.api.getLiveChatMessages("Bearer $token", chatId)
                    chatMessages = chatResp.items
                }
            } else {
                broadcastStatus = "Broadcast ID not found"
            }
        }.onFailure { err ->
            broadcastStatus = "API Auth Error"
            chatError = err.localizedMessage
        }
    }

    LaunchedEffect(settings.youtubeBroadcastId, settings.youtubeOAuthToken, showLivePanel) {
        if (showLivePanel) {
            refreshYouTubeStatus()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(strings.youtubeStudioTitle, style = MaterialTheme.typography.titleMedium)
                        val recSec = screenRecState.elapsedSeconds
                        Text(
                            text = if (screenRecState.phase != ScreenRecordingPhase.IDLE) {
                                String.format("REC %02d:%02d • %s", recSec / 60, recSec % 60, networkHealth.transportLabel)
                            } else {
                                "${networkHealth.transportLabel} • ${networkHealth.upstreamKbps / 1000} Mbps up"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (screenRecState.phase == ScreenRecordingPhase.RECORDING) StudioRecRed
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    // PiP Mode button (Android 8+/10+)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        IconButton(
                            onClick = {
                                val act = context as? Activity
                                if (act != null) {
                                    val params = PictureInPictureParams.Builder()
                                        .setAspectRatio(Rational(16, 9))
                                        .build()
                                    act.enterPictureInPictureMode(params)
                                }
                            },
                            modifier = Modifier.testTag("yt_pip_btn")
                        ) {
                            Icon(Icons.Default.PictureInPictureAlt, contentDescription = strings.pipMode)
                        }
                    }
                    IconButton(onClick = { showCamera = !showCamera }) {
                        Icon(
                            if (showCamera) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = "Camera toggle",
                            tint = if (showCamera) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { showLivePanel = !showLivePanel }, modifier = Modifier.testTag("yt_live_panel_btn")) {
                        Icon(
                            Icons.Default.Chat,
                            contentDescription = strings.liveChat,
                            tint = if (showLivePanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { showStreamConfigDialog = true }, modifier = Modifier.testTag("yt_stream_key_btn")) {
                        Icon(Icons.Default.Key, contentDescription = strings.streamKey)
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 680.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Main Teaching Workspace (Board / PDF + Pen + Floating Camera)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Top Studio Strip: Board vs PDF + Recording CTA
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = canvasSource == StudioCanvasSource.BOARD,
                                onClick = { canvasSource = StudioCanvasSource.BOARD },
                                leadingIcon = { Icon(Icons.Default.Draw, null, Modifier.size(16.dp)) },
                                label = { Text("Board") }
                            )
                            FilterChip(
                                selected = canvasSource == StudioCanvasSource.PDF,
                                onClick = { canvasSource = StudioCanvasSource.PDF },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, null, Modifier.size(16.dp)) },
                                label = { Text("PDF Slide") }
                            )

                            if (canvasSource == StudioCanvasSource.BOARD) {
                                FilterChip(
                                    selected = boardMode == BoardMode.BLACKBOARD,
                                    onClick = {
                                        boardMode = if (boardMode == BoardMode.BLACKBOARD) BoardMode.WHITEBOARD else BoardMode.BLACKBOARD
                                        activeColor = if (boardMode == BoardMode.BLACKBOARD) Color.White else Color(0xFF1D63ED)
                                    },
                                    label = { Text(if (boardMode == BoardMode.BLACKBOARD) "Dark" else "Light") }
                                )
                            } else if (pdfDocs.isNotEmpty()) {
                                val doc = pdfDocs.getOrNull(selectedPdfIndex) ?: pdfDocs.first()
                                IconButton(
                                    onClick = { if (pdfPageIndex > 0) pdfPageIndex-- },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null)
                                }
                                Text("${pdfPageIndex + 1}/${doc.totalPages}", style = MaterialTheme.typography.labelSmall)
                                IconButton(
                                    onClick = { if (pdfPageIndex < doc.totalPages - 1) pdfPageIndex++ },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                                }
                            }

                            Spacer(Modifier.weight(1f))

                            val isRec = screenRecState.phase != ScreenRecordingPhase.IDLE
                            Button(
                                onClick = {
                                    if (isRec) {
                                        ScreenRecordingController.sendAction(context, StudioRecordingService.ACTION_STOP)
                                    } else {
                                        captureRequester.launch(settings)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRec) StudioLiveGreen else StudioRecRed
                                ),
                                modifier = Modifier.testTag("yt_record_session_btn")
                            ) {
                                Icon(
                                    if (isRec) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (isRec) strings.stopRecording else "Record Lesson")
                            }
                        }

                        // Teaching Canvas
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                .background(
                                    when {
                                        canvasSource == StudioCanvasSource.PDF -> Color(0xFF0F172A)
                                        boardMode == BoardMode.BLACKBOARD -> StudioChalkboard
                                        else -> Color.White
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (canvasSource == StudioCanvasSource.PDF) {
                                if (pdfDocs.isEmpty()) {
                                    Text(
                                        "Import a PDF in the PDF Reader tab to teach it here.",
                                        color = Color.White.copy(alpha = 0.75f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                } else {
                                    val bmp = pdfBitmap
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "PDF Lesson Slide",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1), matchHeightConstraintsFirst = true)
                                        )
                                    }
                                }
                            }

                            StudioDrawingCanvas(
                                strokes = boardStrokes,
                                activeTool = activeTool,
                                activePenType = activePenType,
                                activeColor = activeColor,
                                strokeWidthDp = strokeWidthDp,
                                isDrawingEnabled = true,
                                onStrokeAdded = {
                                    boardStrokes.add(it)
                                    redoStrokes.clear()
                                },
                                onStrokeErased = { id -> boardStrokes.removeAll { it.id == id } },
                                onTextTap = {}
                            )

                            if (settings.watermarkText.isNotBlank()) {
                                Surface(
                                    color = Color(0x880B2545),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = settings.watermarkText,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        StudioPenToolbar(
                            isDrawingEnabled = true,
                            activeTool = activeTool,
                            activePenType = activePenType,
                            activeColor = activeColor,
                            strokeWidthDp = strokeWidthDp,
                            canUndo = boardStrokes.isNotEmpty(),
                            canRedo = redoStrokes.isNotEmpty(),
                            onSelectTool = { activeTool = it },
                            onSelectPenType = { activePenType = it },
                            onSelectColor = { activeColor = it },
                            onStrokeWidthChange = { strokeWidthDp = it },
                            onUndo = {
                                if (boardStrokes.isNotEmpty()) {
                                    redoStrokes.add(boardStrokes.removeAt(boardStrokes.lastIndex))
                                }
                            },
                            onRedo = {
                                if (redoStrokes.isNotEmpty()) {
                                    boardStrokes.add(redoStrokes.removeAt(redoStrokes.lastIndex))
                                }
                            },
                            onClearPage = {
                                boardStrokes.clear()
                                redoStrokes.clear()
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    FloatingCameraWindow(
                        visible = showCamera,
                        useFrontCamera = frontCamera,
                        onFlipCamera = { frontCamera = !frontCamera },
                        onClose = { showCamera = false }
                    )
                }

                // YouTube Live Monitoring & Chat Panel
                if (showLivePanel) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .width(if (isWide) 300.dp else 230.dp)
                            .fillMaxHeight()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("YouTube Live", style = MaterialTheme.typography.titleMedium)
                                IconButton(
                                    onClick = { scope.launch { refreshYouTubeStatus() } },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh status")
                                }
                            }

                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (networkHealth.isConnected) StudioLiveGreen else StudioRecRed)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "${networkHealth.transportLabel} (${networkHealth.upstreamKbps / 1000} Mbps up)",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    Text("Status: $broadcastStatus", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = if (settings.decryptedStreamKey().isNotBlank()) "Key: •••••••• (Encrypted)"
                                        else "No Stream Key set",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://studio.youtube.com"))
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.OpenInNew, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open YouTube Studio")
                            }

                            Text(strings.liveChat, style = MaterialTheme.typography.titleSmall)

                            if (chatMessages.isEmpty()) {
                                Text(
                                    text = chatError ?: "Configure YouTube OAuth Token & Broadcast ID via the key icon above to view live YouTube chat messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(chatMessages, key = { it.id }) { msg ->
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(
                                                    msg.authorDetails?.displayName ?: "Student",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    msg.snippet?.displayMessage.orEmpty(),
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStreamConfigDialog) {
        var rtmpInput by remember { mutableStateOf(settings.rtmpUrl) }
        var keyInput by remember { mutableStateOf(settings.decryptedStreamKey()) }
        var broadcastInput by remember { mutableStateOf(settings.youtubeBroadcastId) }
        var tokenInput by remember { mutableStateOf(settings.decryptedOAuthToken()) }

        AlertDialog(
            onDismissRequest = { showStreamConfigDialog = false },
            title = { Text("YouTube Live Configuration") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Credentials are encrypted using Android Keystore (AES-256-GCM) on device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rtmpInput,
                        onValueChange = { rtmpInput = it },
                        label = { Text(strings.rtmpUrl) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text(strings.streamKey) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = broadcastInput,
                        onValueChange = { broadcastInput = it },
                        label = { Text("YouTube Broadcast ID (for Live Chat)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("YouTube Data API OAuth Token (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        app.settingsStore.saveYouTubeConfig(rtmpInput, keyInput, broadcastInput, tokenInput)
                        showStreamConfigDialog = false
                        snackbarHostState.showSnackbar("YouTube configuration saved securely")
                    }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showStreamConfigDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

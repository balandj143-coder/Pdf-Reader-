package com.example.studio.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TeachingStudioApplication
import com.example.studio.camera.FloatingCameraWindow
import com.example.studio.data.StudioFolder
import com.example.studio.data.StudioSettings
import com.example.studio.drawing.BoardDocumentPayload
import com.example.studio.drawing.BoardExporter
import com.example.studio.drawing.BoardMode
import com.example.studio.drawing.BoardSlide
import com.example.studio.drawing.DrawStroke
import com.example.studio.drawing.DrawingTool
import com.example.studio.drawing.NormalizedPoint
import com.example.studio.drawing.PenType
import com.example.studio.drawing.StudioDrawingCanvas
import com.example.studio.drawing.StudioPenToolbar
import com.example.studio.i18n.LocalStudioStrings
import com.example.studio.recording.ScreenRecordingController
import com.example.studio.recording.ScreenRecordingPhase
import com.example.studio.recording.StudioRecordingService
import com.example.studio.recording.rememberScreenCaptureRequester
import com.example.ui.theme.StudioChalkboard
import com.example.ui.theme.StudioLiveGreen
import com.example.ui.theme.StudioRecRed
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeachingBoardScreen(
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = StudioSettings())
    val savedProjects by app.repository.observeBoardProjects().collectAsStateWithLifecycle(initialValue = emptyList())
    val screenRecState by ScreenRecordingController.state.collectAsStateWithLifecycle()
    val captureRequester = rememberScreenCaptureRequester { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    var projectId by remember { mutableStateOf("active_board_${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}") }
    var projectTitle by remember { mutableStateOf("Class Lesson ${SimpleDateFormat("dd MMM", Locale.US).format(Date())}") }
    var boardMode by remember { mutableStateOf(BoardMode.WHITEBOARD) }
    val slides = remember { mutableStateListOf(BoardSlide(id = "slide_1")) }
    var currentSlideIndex by remember { mutableIntStateOf(0) }
    val redoStack = remember { mutableStateListOf<DrawStroke>() }

    var activeTool by remember { mutableStateOf(DrawingTool.PEN) }
    var activePenType by remember { mutableStateOf(PenType.BALLPOINT) }
    var activeColor by remember { mutableStateOf(Color(0xFF1D63ED)) }
    var strokeWidthDp by remember { mutableFloatStateOf(4.5f) }

    var pendingTextPoint by remember { mutableStateOf<NormalizedPoint?>(null) }
    var textDialogInput by remember { mutableStateOf("") }
    var showProjectsSheet by remember { mutableStateOf(false) }
    var showCamera by remember { mutableStateOf(false) }
    var frontCamera by remember { mutableStateOf(true) }

    // Load latest auto-saved board on start if available
    LaunchedEffect(Unit) {
        val existing = app.repository.loadBoardProject(projectId)
        if (existing != null && existing.slides.isNotEmpty()) {
            boardMode = existing.mode
            slides.clear()
            slides.addAll(existing.slides)
            activeColor = if (existing.mode == BoardMode.BLACKBOARD) Color.White else Color(0xFF1D63ED)
        }
    }

    fun persistBoard() {
        if (!settings.autoSaveEnabled) return
        val payload = BoardDocumentPayload(mode = boardMode, slides = slides.toList())
        scope.launch {
            app.repository.saveBoardProject(projectId, projectTitle, payload)
        }
    }

    val currentSlide = slides.getOrElse(currentSlideIndex) { slides.first() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(strings.teachingBoardTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Slide ${currentSlideIndex + 1}/${slides.size} • ${strings.autoSavedNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    IconButton(onClick = { showProjectsSheet = true }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Saved boards")
                    }
                    IconButton(onClick = { showCamera = !showCamera }) {
                        Icon(
                            imageVector = if (showCamera) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = "Toggle Camera",
                            tint = if (showCamera) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    val recActive = screenRecState.phase != ScreenRecordingPhase.IDLE
                    IconButton(onClick = {
                        if (recActive) {
                            ScreenRecordingController.sendAction(context, StudioRecordingService.ACTION_STOP)
                        } else {
                            captureRequester.launch(settings)
                        }
                    }) {
                        Icon(
                            imageVector = if (recActive) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                            contentDescription = "Screen Record",
                            tint = if (recActive) StudioLiveGreen else StudioRecRed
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
            Column(modifier = Modifier.fillMaxSize()) {
                // Board mode & Export strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        BoardMode.WHITEBOARD to strings.whiteboard,
                        BoardMode.BLACKBOARD to strings.blackboard,
                        BoardMode.RULED to strings.ruledCanvas,
                        BoardMode.BLANK to strings.blankCanvas
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = boardMode == mode,
                            onClick = {
                                boardMode = mode
                                if (mode == BoardMode.BLACKBOARD && activeColor == Color(0xFF0F172A)) {
                                    activeColor = Color.White
                                } else if (mode != BoardMode.BLACKBOARD && activeColor == Color.White) {
                                    activeColor = Color(0xFF1D63ED)
                                }
                                persistBoard()
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("board_mode_${mode.name.lowercase()}")
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    IconButton(
                        onClick = {
                            scope.launch {
                                val out = app.fileManager.createTimestampedFile(
                                    StudioFolder.TEACHING_NOTES,
                                    "RJ_Board_Note",
                                    "png"
                                )
                                val ok = BoardExporter.exportBoardToPng(
                                    slide = currentSlide,
                                    mode = boardMode,
                                    watermark = settings.watermarkText,
                                    outputFile = out
                                )
                                if (ok) {
                                    app.fileManager.publishImageToMediaStore(out)
                                    snackbarHostState.showSnackbar("Saved PNG: ${out.name}")
                                }
                            }
                        },
                        modifier = Modifier.testTag("board_export_png")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = strings.exportImage)
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                val out = app.fileManager.createTimestampedFile(
                                    StudioFolder.TEACHING_NOTES,
                                    "RJ_Board_Deck",
                                    "pdf"
                                )
                                val ok = BoardExporter.exportBoardToPdf(
                                    slides = slides.toList(),
                                    mode = boardMode,
                                    watermark = settings.watermarkText,
                                    outputFile = out
                                )
                                if (ok) {
                                    app.fileManager.publishDocumentToMediaStore(out)
                                    snackbarHostState.showSnackbar("Saved PDF: ${out.name}")
                                }
                            }
                        },
                        modifier = Modifier.testTag("board_export_pdf")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = strings.exportPdf)
                    }
                }

                // Canvas Workspace
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .background(
                            when (boardMode) {
                                BoardMode.WHITEBOARD, BoardMode.BLANK -> Color.White
                                BoardMode.BLACKBOARD -> StudioChalkboard
                                BoardMode.RULED -> Color(0xFFFFFDF7)
                            }
                        )
                ) {
                    if (boardMode == BoardMode.RULED) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val step = (size.height / 16f).coerceAtLeast(44f)
                            var y = step * 1.5f
                            while (y < size.height - step / 2f) {
                                drawLine(
                                    color = Color(0xFFCBD5E1),
                                    start = Offset(24f, y),
                                    end = Offset(size.width - 24f, y),
                                    strokeWidth = 2f
                                )
                                y += step
                            }
                            drawLine(
                                color = Color(0xFFFCA5A5),
                                start = Offset(size.width * 0.1f, 0f),
                                end = Offset(size.width * 0.1f, size.height),
                                strokeWidth = 3f
                            )
                        }
                    }

                    StudioDrawingCanvas(
                        strokes = currentSlide.strokes,
                        activeTool = activeTool,
                        activePenType = activePenType,
                        activeColor = activeColor,
                        strokeWidthDp = strokeWidthDp,
                        isDrawingEnabled = true,
                        onStrokeAdded = { stroke ->
                            val updated = currentSlide.copy(strokes = currentSlide.strokes + stroke)
                            slides[currentSlideIndex] = updated
                            redoStack.clear()
                            persistBoard()
                        },
                        onStrokeErased = { id ->
                            val updated = currentSlide.copy(strokes = currentSlide.strokes.filterNot { it.id == id })
                            slides[currentSlideIndex] = updated
                            persistBoard()
                        },
                        onTextTap = { pt ->
                            pendingTextPoint = pt
                        }
                    )

                    // Slide pagination pill
                    Surface(
                        color = Color(0xAA0B2545),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentSlideIndex > 0) {
                                        currentSlideIndex--
                                        redoStack.clear()
                                    }
                                },
                                enabled = currentSlideIndex > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous slide",
                                    tint = Color.White
                                )
                            }
                            Text(
                                text = "${currentSlideIndex + 1} / ${slides.size}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall
                            )
                            IconButton(
                                onClick = {
                                    if (currentSlideIndex < slides.lastIndex) {
                                        currentSlideIndex++
                                        redoStack.clear()
                                    }
                                },
                                enabled = currentSlideIndex < slides.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next slide",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = {
                                    slides.add(BoardSlide(id = UUID.randomUUID().toString()))
                                    currentSlideIndex = slides.lastIndex
                                    redoStack.clear()
                                    persistBoard()
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("board_add_slide")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add slide", tint = Color.White)
                            }
                        }
                    }

                    // Branding watermark preview in corner
                    if (settings.watermarkText.isNotBlank()) {
                        Text(
                            text = settings.watermarkText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (boardMode == BoardMode.BLACKBOARD) Color.White.copy(alpha = 0.45f)
                            else Color(0xFF0B2545).copy(alpha = 0.4f),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                        )
                    }
                }

                // Pen Toolbar
                StudioPenToolbar(
                    isDrawingEnabled = true,
                    activeTool = activeTool,
                    activePenType = activePenType,
                    activeColor = activeColor,
                    strokeWidthDp = strokeWidthDp,
                    canUndo = currentSlide.strokes.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty(),
                    onSelectTool = { activeTool = it },
                    onSelectPenType = { activePenType = it },
                    onSelectColor = { activeColor = it },
                    onStrokeWidthChange = { strokeWidthDp = it },
                    onUndo = {
                        if (currentSlide.strokes.isNotEmpty()) {
                            val last = currentSlide.strokes.last()
                            redoStack.add(last)
                            slides[currentSlideIndex] = currentSlide.copy(strokes = currentSlide.strokes.dropLast(1))
                            persistBoard()
                        }
                    },
                    onRedo = {
                        if (redoStack.isNotEmpty()) {
                            val item = redoStack.removeAt(redoStack.lastIndex)
                            slides[currentSlideIndex] = currentSlide.copy(strokes = currentSlide.strokes + item)
                            persistBoard()
                        }
                    },
                    onClearPage = {
                        slides[currentSlideIndex] = currentSlide.copy(strokes = emptyList())
                        redoStack.clear()
                        persistBoard()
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
    }

    if (pendingTextPoint != null) {
        AlertDialog(
            onDismissRequest = { pendingTextPoint = null },
            title = { Text("Add Board Text") },
            text = {
                OutlinedTextField(
                    value = textDialogInput,
                    onValueChange = { textDialogInput = it },
                    placeholder = { Text("Enter heading, formula, or answer...") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val pt = pendingTextPoint
                    if (pt != null && textDialogInput.isNotBlank()) {
                        val stroke = DrawStroke(
                            id = UUID.randomUUID().toString(),
                            tool = DrawingTool.TEXT,
                            colorArgb = activeColor.toArgb().toLong(),
                            strokeWidthRatio = 0.005f,
                            start = pt,
                            text = textDialogInput.trim(),
                            textSizeRatio = 0.042f
                        )
                        slides[currentSlideIndex] = currentSlide.copy(strokes = currentSlide.strokes + stroke)
                        persistBoard()
                    }
                    textDialogInput = ""
                    pendingTextPoint = null
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = {
                    textDialogInput = ""
                    pendingTextPoint = null
                }) { Text(strings.cancel) }
            }
        )
    }

    if (showProjectsSheet) {
        ModalBottomSheet(onDismissRequest = { showProjectsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saved Board Projects", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = {
                        projectId = "board_${UUID.randomUUID().toString().take(8)}"
                        projectTitle = "New Lesson ${SimpleDateFormat("HH:mm", Locale.US).format(Date())}"
                        slides.clear()
                        slides.add(BoardSlide(id = "slide_1"))
                        currentSlideIndex = 0
                        showProjectsSheet = false
                        persistBoard()
                    }) {
                        Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Board")
                    }
                }

                savedProjects.forEach { proj ->
                    Card(
                        onClick = {
                            scope.launch {
                                val loaded = app.repository.loadBoardProject(proj.id)
                                if (loaded != null && loaded.slides.isNotEmpty()) {
                                    projectId = proj.id
                                    projectTitle = proj.title
                                    boardMode = loaded.mode
                                    slides.clear()
                                    slides.addAll(loaded.slides)
                                    currentSlideIndex = 0
                                }
                                showProjectsSheet = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(proj.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Mode: ${proj.boardMode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

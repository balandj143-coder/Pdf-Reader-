package com.example.studio.pdf

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TeachingStudioApplication
import com.example.studio.audio.AudioRecorderService
import com.example.studio.audio.AudioRecordingController
import com.example.studio.audio.AudioRecordingPhase
import com.example.studio.camera.FloatingCameraWindow
import com.example.studio.data.PdfDocumentEntity
import com.example.studio.data.StudioFolder
import com.example.studio.data.formatByteSize
import com.example.studio.drawing.DrawStroke
import com.example.studio.drawing.DrawingTool
import com.example.studio.drawing.NormalizedPoint
import com.example.studio.drawing.PenType
import com.example.studio.drawing.StudioDrawingCanvas
import com.example.studio.drawing.StudioPenToolbar
import com.example.studio.i18n.LocalStudioStrings
import com.example.studio.recording.ScreenRecordingController
import com.example.studio.recording.ScreenRecordingPhase
import com.example.studio.recording.rememberScreenCaptureRequester
import com.example.ui.theme.StudioLiveGreen
import com.example.ui.theme.StudioRecRed
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderScreen(
    initialFilePath: String? = null,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current

    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = com.example.studio.data.StudioSettings())
    val recentDocs by app.repository.observePdfDocuments().collectAsStateWithLifecycle(initialValue = emptyList())
    val screenRecState by ScreenRecordingController.state.collectAsStateWithLifecycle()
    val audioRecState by AudioRecordingController.state.collectAsStateWithLifecycle()
    val captureRequester = rememberScreenCaptureRequester { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val pdfEngine = remember { PdfEngine() }
    var activeDoc by remember { mutableStateOf<PdfDocumentEntity?>(null) }
    var activePage by remember { mutableIntStateOf(0) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var viewMode by remember { mutableStateOf(PdfViewMode.NORMAL) }

    // Camera & Audio permissions
    var showCamera by remember { mutableStateOf(false) }
    var frontCamera by remember { mutableStateOf(true) }
    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.RECORD_AUDIO] == true) {
            AudioRecordingController.startRecording(context, noiseReduction = true, formatExt = "m4a")
        }
    }

    // Drawing / Annotations state per page
    var isDrawingEnabled by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf(DrawingTool.PEN) }
    var activePenType by remember { mutableStateOf(PenType.BALLPOINT) }
    var activeColor by remember { mutableStateOf(Color(0xFF1D63ED)) }
    var strokeWidthDp by remember { mutableFloatStateOf(4f) }
    val pageStrokes = remember { mutableStateMapOf<Int, List<DrawStroke>>() }
    val redoStacks = remember { mutableStateMapOf<Int, List<DrawStroke>>() }
    var pendingTextPoint by remember { mutableStateOf<NormalizedPoint?>(null) }
    var textDialogInput by remember { mutableStateOf("") }

    // Search, Bookmarks, Text Extract sheets
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchHits by remember { mutableStateOf<List<PdfSearchHit>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var extractedPageText by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val bitmapCache = remember {
        object : LruCache<String, Bitmap>(16) {}
    }

    suspend fun openLocalPdfFile(file: File, sourceUri: String) {
        val count = pdfEngine.getPageCount(file)
        if (count <= 0) {
            snackbarHostState.showSnackbar("Unable to open PDF or empty document")
            return
        }
        val existing = recentDocs.firstOrNull { it.localPath == file.absolutePath }
        val doc = existing ?: PdfDocumentEntity(
            id = UUID.randomUUID().toString(),
            displayName = file.name,
            localPath = file.absolutePath,
            sourceUri = sourceUri,
            totalPages = count,
            lastPage = 0,
            fileSizeBytes = file.length()
        )
        app.repository.savePdfDocument(doc)
        val savedStrokes = app.repository.getAllPdfStrokesByPage(doc.id)
        pageStrokes.clear()
        pageStrokes.putAll(savedStrokes)
        redoStacks.clear()
        activeDoc = doc
        activePage = doc.lastPage.coerceIn(0, (count - 1).coerceAtLeast(0))
        zoomScale = 1f
    }

    // Handle initial file path passed from File Manager
    LaunchedEffect(initialFilePath) {
        if (!initialFilePath.isNullOrBlank()) {
            val f = File(initialFilePath)
            if (f.exists()) {
                openLocalPdfFile(f, Uri.fromFile(f).toString())
            }
        }
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                val imported = app.fileManager.importUriToFolder(
                    uri,
                    StudioFolder.PDF_DOCUMENTS,
                    "Document_${System.currentTimeMillis()}.pdf"
                )
                if (imported != null) {
                    openLocalPdfFile(imported, uri.toString())
                } else {
                    snackbarHostState.showSnackbar("Failed to import PDF")
                }
            }
        }
    }

    val bookmarks by (activeDoc?.let { app.repository.observeBookmarks(it.id) }
        ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val listState = rememberLazyListState()

    // Track current visible page & auto-save lastPage
    LaunchedEffect(activeDoc?.id) {
        val doc = activeDoc ?: return@LaunchedEffect
        if (doc.lastPage in 0 until doc.totalPages) {
            listState.scrollToItem(doc.lastPage)
        }
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { idx ->
                activePage = idx
                app.repository.updatePdfLastPage(doc.id, idx)
            }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = activeDoc?.displayName ?: strings.pdfReaderTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (activeDoc != null) {
                            Text(
                                text = "Page ${activePage + 1} / ${activeDoc!!.totalPages}  •  ${(zoomScale * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (activeDoc != null) {
                        IconButton(onClick = { activeDoc = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to library")
                        }
                    } else if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (activeDoc != null) {
                        val isBookmarked = bookmarks.any { it.pageIndex == activePage }
                        IconButton(onClick = { showSearchBar = !showSearchBar }, modifier = Modifier.testTag("pdf_search_btn")) {
                            Icon(Icons.Default.Search, contentDescription = "Search PDF")
                        }
                        IconButton(
                            onClick = {
                                val doc = activeDoc ?: return@IconButton
                                scope.launch {
                                    app.repository.toggleBookmark(
                                        docId = doc.id,
                                        pageIndex = activePage,
                                        currentlyBookmarked = isBookmarked,
                                        label = "Page ${activePage + 1}"
                                    )
                                }
                            },
                            modifier = Modifier.testTag("pdf_bookmark_btn")
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = strings.addBookmark,
                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { showBookmarksSheet = true }) {
                            Icon(Icons.Default.Bookmarks, contentDescription = strings.bookmarks)
                        }
                        IconButton(
                            onClick = { showCamera = !showCamera },
                            modifier = Modifier.testTag("pdf_camera_toggle")
                        ) {
                            Icon(
                                imageVector = if (showCamera) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                contentDescription = "Toggle Camera",
                                tint = if (showCamera) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                            modifier = Modifier.testTag("import_pdf_action")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = strings.importPdf)
                        }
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
            if (activeDoc == null) {
                PdfLibraryEmptyAndList(
                    docs = recentDocs,
                    storedFolderFiles = remember(recentDocs) {
                        app.fileManager.listFiles(StudioFolder.PDF_DOCUMENTS)
                    },
                    onImportClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                    onOpenDoc = { doc ->
                        scope.launch { openLocalPdfFile(File(doc.localPath), doc.sourceUri) }
                    },
                    onOpenStoredFile = { file ->
                        scope.launch { openLocalPdfFile(file, Uri.fromFile(file).toString()) }
                    }
                )
            } else {
                val doc = activeDoc!!
                val docFile = remember(doc.localPath) { File(doc.localPath) }
                val currentStrokes = pageStrokes[activePage].orEmpty()

                Column(modifier = Modifier.fillMaxSize()) {
                    // Search Panel
                    AnimatedVisibility(visible = showSearchBar) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text(strings.searchInPdf) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            isSearching = true
                                            scope.launch {
                                                searchHits = pdfEngine.searchPdfText(docFile, searchQuery)
                                                isSearching = false
                                            }
                                        },
                                        enabled = !isSearching && searchQuery.isNotBlank()
                                    ) {
                                        Text("Go")
                                    }
                                    IconButton(onClick = { showSearchBar = false }) {
                                        Icon(Icons.Default.Close, contentDescription = "Close search")
                                    }
                                }
                                if (isSearching) {
                                    Row(
                                        modifier = Modifier.padding(top = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Searching...", style = MaterialTheme.typography.bodySmall)
                                    }
                                } else if (searchHits.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        searchHits.take(4).forEach { hit ->
                                            FilterChip(
                                                selected = hit.pageIndex == activePage,
                                                onClick = {
                                                    scope.launch { listState.animateScrollToItem(hit.pageIndex) }
                                                },
                                                label = { Text("P.${hit.pageIndex + 1}") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Secondary quick teaching bar: View Modes, Zoom, Extract Text, Mic/Screen Record, Export
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = viewMode == PdfViewMode.NORMAL,
                            onClick = { viewMode = PdfViewMode.NORMAL },
                            label = { Text(strings.normalMode, style = MaterialTheme.typography.labelMedium) }
                        )
                        FilterChip(
                            selected = viewMode == PdfViewMode.READING,
                            onClick = { viewMode = PdfViewMode.READING },
                            leadingIcon = { Icon(Icons.Default.MenuBook, null, Modifier.size(15.dp)) },
                            label = { Text(strings.readingMode, style = MaterialTheme.typography.labelMedium) }
                        )
                        FilterChip(
                            selected = viewMode == PdfViewMode.NIGHT,
                            onClick = { viewMode = PdfViewMode.NIGHT },
                            leadingIcon = {
                                Icon(
                                    if (viewMode == PdfViewMode.NIGHT) Icons.Default.DarkMode else Icons.Default.LightMode,
                                    null,
                                    Modifier.size(15.dp)
                                )
                            },
                            label = { Text(strings.nightMode, style = MaterialTheme.typography.labelMedium) }
                        )

                        Spacer(Modifier.weight(1f))

                        IconButton(onClick = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(1f) }) {
                            Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out")
                        }
                        IconButton(onClick = { zoomScale = (zoomScale + 0.25f).coerceAtMost(3f) }) {
                            Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                extractedPageText = pdfEngine.extractPageText(docFile, activePage)
                                    .ifBlank { "No selectable text found on page ${activePage + 1} (may be a scanned image)." }
                            }
                        }) {
                            Icon(Icons.Default.TextSnippet, contentDescription = strings.extractText)
                        }
                        IconButton(
                            enabled = !isExporting,
                            onClick = {
                                isExporting = true
                                scope.launch {
                                    val outFile = app.fileManager.createTimestampedFile(
                                        StudioFolder.EXPORTED_FILES,
                                        docFile.nameWithoutExtension + "_annotated",
                                        "pdf"
                                    )
                                    val ok = pdfEngine.exportAnnotatedPdf(
                                        sourceFile = docFile,
                                        strokesByPage = pageStrokes.toMap(),
                                        watermark = settings.watermarkText,
                                        outputFile = outFile
                                    )
                                    if (ok) {
                                        app.fileManager.publishDocumentToMediaStore(outFile)
                                        snackbarHostState.showSnackbar("Saved annotated PDF: ${outFile.name}")
                                    } else {
                                        snackbarHostState.showSnackbar("Export failed")
                                    }
                                    isExporting = false
                                }
                            }
                        ) {
                            Icon(Icons.Default.Download, contentDescription = strings.saveAnnotatedPdf)
                        }
                    }

                    // PDF Viewer Pages + Annotation Canvas
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(
                                when (viewMode) {
                                    PdfViewMode.NIGHT -> Color(0xFF0A0F18)
                                    PdfViewMode.READING -> Color(0xFFF3EAD8)
                                    PdfViewMode.NORMAL -> MaterialTheme.colorScheme.background
                                }
                            )
                    ) {
                        val renderWidthPx = (constraints.maxWidth.coerceAtLeast(720) * 1.3f).toInt().coerceIn(800, 1600)
                        val colorFilter = remember(viewMode) {
                            when (viewMode) {
                                PdfViewMode.NIGHT -> ColorFilter.colorMatrix(
                                    ColorMatrix(
                                        floatArrayOf(
                                            -1f, 0f, 0f, 0f, 255f,
                                            0f, -1f, 0f, 0f, 255f,
                                            0f, 0f, -1f, 0f, 255f,
                                            0f, 0f, 0f, 1f, 0f
                                        )
                                    )
                                )
                                PdfViewMode.READING -> ColorFilter.colorMatrix(
                                    ColorMatrix(
                                        floatArrayOf(
                                            0.96f, 0f, 0f, 0f, 0f,
                                            0f, 0.91f, 0f, 0f, 0f,
                                            0f, 0f, 0.78f, 0f, 0f,
                                            0f, 0f, 0f, 1f, 0f
                                        )
                                    )
                                )
                                PdfViewMode.NORMAL -> null
                            }
                        }

                        var panOffsetX by remember { mutableFloatStateOf(0f) }
                        var panOffsetY by remember { mutableFloatStateOf(0f) }

                        LazyColumn(
                            state = listState,
                            userScrollEnabled = !isDrawingEnabled && zoomScale <= 1.05f,
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (!isDrawingEnabled) {
                                        Modifier.pointerInput(Unit) {
                                            detectTransformGestures { _, pan, zoom, _ ->
                                                zoomScale = (zoomScale * zoom).coerceIn(1f, 3f)
                                                if (zoomScale > 1.05f) {
                                                    panOffsetX += pan.x
                                                    panOffsetY += pan.y
                                                } else {
                                                    panOffsetX = 0f
                                                    panOffsetY = 0f
                                                }
                                            }
                                        }
                                    } else Modifier
                                )
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffsetX
                                    translationY = panOffsetY
                                }
                        ) {
                            items(doc.totalPages, key = { it }) { pageIdx ->
                                val cacheKey = "${doc.id}_$pageIdx"
                                var bitmap by remember(cacheKey) { mutableStateOf(bitmapCache.get(cacheKey)) }
                                LaunchedEffect(cacheKey) {
                                    if (bitmap == null) {
                                        val rendered = pdfEngine.renderPage(docFile, pageIdx, renderWidthPx)
                                        if (rendered != null) {
                                            bitmapCache.put(cacheKey, rendered)
                                            bitmap = rendered
                                        }
                                    }
                                }

                                val aspect = remember(bitmap) {
                                    bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: 0.707f
                                }

                                Card(
                                    shape = RoundedCornerShape(8.dp),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(aspect)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        val bmp = bitmap
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "PDF Page ${pageIdx + 1}",
                                                contentScale = ContentScale.FillBounds,
                                                colorFilter = colorFilter,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator()
                                            }
                                        }

                                        StudioDrawingCanvas(
                                            strokes = pageStrokes[pageIdx].orEmpty(),
                                            activeTool = activeTool,
                                            activePenType = activePenType,
                                            activeColor = activeColor,
                                            strokeWidthDp = strokeWidthDp,
                                            isDrawingEnabled = isDrawingEnabled,
                                            onStrokeAdded = { stroke ->
                                                val updated = pageStrokes[pageIdx].orEmpty() + stroke
                                                pageStrokes[pageIdx] = updated
                                                redoStacks[pageIdx] = emptyList()
                                                if (settings.autoSaveEnabled) {
                                                    scope.launch {
                                                        app.repository.savePdfPageStrokes(doc.id, pageIdx, updated)
                                                    }
                                                }
                                            },
                                            onStrokeErased = { id ->
                                                val updated = pageStrokes[pageIdx].orEmpty().filterNot { it.id == id }
                                                pageStrokes[pageIdx] = updated
                                                if (settings.autoSaveEnabled) {
                                                    scope.launch {
                                                        app.repository.savePdfPageStrokes(doc.id, pageIdx, updated)
                                                    }
                                                }
                                            },
                                            onTextTap = { pt ->
                                                activePage = pageIdx
                                                pendingTextPoint = pt
                                            }
                                        )

                                        Surface(
                                            color = Color(0x990B2545),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(8.dp)
                                        ) {
                                            Text(
                                                text = "${pageIdx + 1}",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Quick live teaching floating bar (Mic + Screen Record)
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(50),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                // Voice Mic toggle
                                val micRecording = audioRecState.phase != AudioRecordingPhase.IDLE
                                IconButton(
                                    onClick = {
                                        if (micRecording) {
                                            AudioRecordingController.sendAction(context, AudioRecorderService.ACTION_STOP)
                                        } else {
                                            val hasMic = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasMic) {
                                                AudioRecordingController.startRecording(context, true, "m4a")
                                            } else {
                                                val perms = buildList {
                                                    add(Manifest.permission.RECORD_AUDIO)
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                }.toTypedArray()
                                                micPermLauncher.launch(perms)
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (micRecording) Icons.Default.Stop else Icons.Default.Mic,
                                        contentDescription = "Record Voice",
                                        tint = if (micRecording) StudioRecRed else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                // Screen Recording toggle
                                val screenActive = screenRecState.phase != ScreenRecordingPhase.IDLE
                                IconButton(
                                    onClick = {
                                        if (screenActive) {
                                            ScreenRecordingController.sendAction(
                                                context,
                                                com.example.studio.recording.StudioRecordingService.ACTION_STOP
                                            )
                                        } else {
                                            captureRequester.launch(settings)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (screenActive) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                                        contentDescription = "Record Screen",
                                        tint = if (screenActive) StudioLiveGreen else StudioRecRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Digital Pen & Annotation Toolbar
                    StudioPenToolbar(
                        isDrawingEnabled = isDrawingEnabled,
                        onToggleDrawing = { isDrawingEnabled = !isDrawingEnabled },
                        activeTool = activeTool,
                        activePenType = activePenType,
                        activeColor = activeColor,
                        strokeWidthDp = strokeWidthDp,
                        canUndo = currentStrokes.isNotEmpty(),
                        canRedo = redoStacks[activePage].orEmpty().isNotEmpty(),
                        onSelectTool = { tool ->
                            activeTool = tool
                            isDrawingEnabled = true
                        },
                        onSelectPenType = { activePenType = it },
                        onSelectColor = { activeColor = it },
                        onStrokeWidthChange = { strokeWidthDp = it },
                        onUndo = {
                            val list = pageStrokes[activePage].orEmpty()
                            if (list.isNotEmpty()) {
                                val last = list.last()
                                val updated = list.dropLast(1)
                                pageStrokes[activePage] = updated
                                redoStacks[activePage] = redoStacks[activePage].orEmpty() + last
                                scope.launch { app.repository.savePdfPageStrokes(doc.id, activePage, updated) }
                            }
                        },
                        onRedo = {
                            val rStack = redoStacks[activePage].orEmpty()
                            if (rStack.isNotEmpty()) {
                                val item = rStack.last()
                                redoStacks[activePage] = rStack.dropLast(1)
                                val updated = pageStrokes[activePage].orEmpty() + item
                                pageStrokes[activePage] = updated
                                scope.launch { app.repository.savePdfPageStrokes(doc.id, activePage, updated) }
                            }
                        },
                        onClearPage = {
                            pageStrokes[activePage] = emptyList()
                            redoStacks[activePage] = emptyList()
                            scope.launch { app.repository.savePdfPageStrokes(doc.id, activePage, emptyList()) }
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Floating Live Camera Preview over PDF
            FloatingCameraWindow(
                visible = showCamera,
                useFrontCamera = frontCamera,
                onFlipCamera = { frontCamera = !frontCamera },
                onClose = { showCamera = false }
            )
        }
    }

    // Add text note on PDF dialog
    if (pendingTextPoint != null) {
        AlertDialog(
            onDismissRequest = { pendingTextPoint = null },
            title = { Text("Add Text Note") },
            text = {
                OutlinedTextField(
                    value = textDialogInput,
                    onValueChange = { textDialogInput = it },
                    placeholder = { Text("Type note or formula...") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val doc = activeDoc
                    val pt = pendingTextPoint
                    if (doc != null && pt != null && textDialogInput.isNotBlank()) {
                        val stroke = DrawStroke(
                            id = UUID.randomUUID().toString(),
                            tool = DrawingTool.TEXT,
                            colorArgb = activeColor.value.toLong().let {
                                android.graphics.Color.argb(
                                    (activeColor.alpha * 255).toInt(),
                                    (activeColor.red * 255).toInt(),
                                    (activeColor.green * 255).toInt(),
                                    (activeColor.blue * 255).toInt()
                                ).toLong()
                            },
                            strokeWidthRatio = 0.005f,
                            start = pt,
                            text = textDialogInput.trim(),
                            textSizeRatio = 0.032f
                        )
                        val updated = pageStrokes[activePage].orEmpty() + stroke
                        pageStrokes[activePage] = updated
                        scope.launch { app.repository.savePdfPageStrokes(doc.id, activePage, updated) }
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

    // Bookmarks sheet
    if (showBookmarksSheet) {
        ModalBottomSheet(onDismissRequest = { showBookmarksSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(strings.bookmarks, style = MaterialTheme.typography.titleLarge)
                if (bookmarks.isEmpty()) {
                    Text(
                        "No bookmarks yet. Tap the bookmark icon in the top bar to save any page.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    bookmarks.forEach { bm ->
                        Card(
                            onClick = {
                                showBookmarksSheet = false
                                scope.launch { listState.animateScrollToItem(bm.pageIndex) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text("${bm.label} (Page ${bm.pageIndex + 1})", fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Selectable extracted text sheet
    if (extractedPageText != null) {
        ModalBottomSheet(onDismissRequest = { extractedPageText = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Page ${activePage + 1} Text", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(extractedPageText.orEmpty()))
                        scope.launch { snackbarHostState.showSnackbar("Copied page text") }
                    }) {
                        Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy All")
                    }
                }
                SelectionContainer {
                    Text(
                        text = extractedPageText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .height(300.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfLibraryEmptyAndList(
    docs: List<PdfDocumentEntity>,
    storedFolderFiles: List<com.example.studio.data.StudioFileItem>,
    onImportClick: () -> Unit,
    onOpenDoc: (PdfDocumentEntity) -> Unit,
    onOpenStoredFile: (File) -> Unit
) {
    val strings = LocalStudioStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(strings.pdfReaderTitle, style = MaterialTheme.typography.titleLarge)
                            Text(strings.pdfReaderDesc, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Button(
                        onClick = onImportClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pdf_import_button")
                    ) {
                        Icon(Icons.Default.FileOpen, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.importPdf)
                    }
                }
            }
        }

        if (docs.isNotEmpty()) {
            item {
                Text(
                    "Recent Teaching PDFs",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(docs, key = { it.id }) { doc ->
                Card(
                    onClick = { onOpenDoc(doc) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(doc.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${doc.totalPages} pages • Last page ${doc.lastPage + 1} • ${formatByteSize(doc.fileSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else if (storedFolderFiles.isNotEmpty()) {
            item {
                Text("PDF Documents Folder", style = MaterialTheme.typography.titleMedium)
            }
            items(storedFolderFiles, key = { it.file.absolutePath }) { item ->
                Card(
                    onClick = { onOpenStoredFile(item.file) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text(formatByteSize(item.sizeBytes), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } else {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Tap '${strings.importPdf}' to open notes, NCERT chapters, or question banks from Files & Downloads.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

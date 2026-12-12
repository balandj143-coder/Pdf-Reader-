package com.example.studio.files

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.TeachingStudioApplication
import com.example.studio.data.StudioFileItem
import com.example.studio.data.StudioFolder
import com.example.studio.data.formatByteSize
import com.example.studio.i18n.LocalStudioStrings
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileManagerScreen(
    onOpenPdfFile: (String) -> Unit,
    onOpenVideoInEditor: (String) -> Unit,
    onOpenCloudSync: () -> Unit
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedFolder by remember { mutableStateOf(StudioFolder.PDF_DOCUMENTS) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    val folderCounts = remember(refreshTrigger) { app.fileManager.listAllFolderCounts() }
    val files = remember(selectedFolder, refreshTrigger, searchQuery) {
        val raw = app.fileManager.listFiles(selectedFolder)
        if (searchQuery.isBlank()) raw else raw.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    var renameTarget by remember { mutableStateOf<StudioFileItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var moveTarget by remember { mutableStateOf<StudioFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<StudioFileItem?>(null) }

    val importPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = app.fileManager.importUriToFolder(
                    uri,
                    StudioFolder.PDF_DOCUMENTS,
                    "Imported_${System.currentTimeMillis()}.pdf"
                )
                refreshTrigger++
                snackbarHostState.showSnackbar(
                    if (imported != null) "Imported ${imported.name}" else "Import failed"
                )
            }
        }
    }

    val importVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = app.fileManager.importUriToFolder(
                    uri,
                    StudioFolder.RECORDED_VIDEOS,
                    "Video_${System.currentTimeMillis()}.mp4"
                )
                refreshTrigger++
                snackbarHostState.showSnackbar(
                    if (imported != null) "Imported ${imported.name}" else "Import failed"
                )
            }
        }
    }

    fun folderTitle(folder: StudioFolder): String = when (folder) {
        StudioFolder.PDF_DOCUMENTS -> strings.folderPdfDocuments
        StudioFolder.RECORDED_VIDEOS -> strings.folderRecordedVideos
        StudioFolder.AUDIO_RECORDINGS -> strings.folderAudioRecordings
        StudioFolder.SCREEN_RECORDINGS -> strings.folderScreenRecordings
        StudioFolder.TEACHING_NOTES -> strings.folderTeachingNotes
        StudioFolder.EXPORTED_FILES -> strings.folderExportedFiles
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.fileManagerTitle) },
                actions = {
                    IconButton(
                        onClick = onOpenCloudSync,
                        modifier = Modifier.testTag("fm_cloud_sync")
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = strings.cloudSyncTitle)
                    }
                    IconButton(
                        onClick = { importPdfLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.testTag("fm_import_pdf")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = strings.importPdf)
                    }
                    IconButton(
                        onClick = {
                            importVideoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier.testTag("fm_import_video")
                    ) {
                        Icon(Icons.Default.Movie, contentDescription = "Import video")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter files...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioFolder.entries.forEach { folder ->
                    val count = folderCounts[folder] ?: 0
                    FilterChip(
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = folder },
                        leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(16.dp)) },
                        label = { Text("${folderTitle(folder)} ($count)") },
                        modifier = Modifier.testTag("folder_chip_${folder.name.lowercase()}")
                    )
                }
            }

            if (files.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.noFilesYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(files, key = { it.file.absolutePath }) { item ->
                        var menuExpanded by remember { mutableStateOf(false) }
                        val icon = when (item.extension) {
                            "pdf" -> Icons.Default.PictureAsPdf
                            "mp4", "mkv", "mov" -> Icons.Default.VideoFile
                            "m4a", "aac", "mp3", "wav" -> Icons.Default.AudioFile
                            "png", "jpg", "jpeg" -> Icons.Default.Image
                            else -> Icons.Default.Folder
                        }
                        val mime = when (item.extension) {
                            "pdf" -> "application/pdf"
                            "mp4" -> "video/mp4"
                            "m4a", "aac", "mp3", "wav" -> "audio/*"
                            "png", "jpg" -> "image/*"
                            else -> "*/*"
                        }

                        Card(
                            onClick = {
                                when (item.extension) {
                                    "pdf" -> onOpenPdfFile(item.file.absolutePath)
                                    "mp4" -> onOpenVideoInEditor(item.file.absolutePath)
                                    else -> app.fileManager.shareFile(item.file, mime)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val dateStr = SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date(item.lastModified))
                                    Text(
                                        "${formatByteSize(item.sizeBytes)} • $dateStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Box {
                                    IconButton(onClick = { menuExpanded = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "File options")
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(strings.share) },
                                            leadingIcon = { Icon(Icons.Default.Share, null) },
                                            onClick = {
                                                menuExpanded = false
                                                app.fileManager.shareFile(item.file, mime)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.rename) },
                                            leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) },
                                            onClick = {
                                                menuExpanded = false
                                                renameTarget = item
                                                renameText = item.file.nameWithoutExtension
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Move Folder") },
                                            leadingIcon = { Icon(Icons.Default.DriveFileMove, null) },
                                            onClick = {
                                                menuExpanded = false
                                                moveTarget = item
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.delete) },
                                            leadingIcon = { Icon(Icons.Default.Delete, null) },
                                            onClick = {
                                                menuExpanded = false
                                                deleteTarget = item
                                            }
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

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(strings.rename) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = renameTarget
                    if (target != null) {
                        app.fileManager.renameFile(target.file, renameText)
                        refreshTrigger++
                    }
                    renameTarget = null
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    if (moveTarget != null) {
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text("Move to Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioFolder.entries.forEach { dest ->
                        TextButton(
                            onClick = {
                                val target = moveTarget
                                if (target != null) {
                                    app.fileManager.moveFile(target.file, dest)
                                    refreshTrigger++
                                }
                                moveTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(folderTitle(dest))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { moveTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(strings.delete) },
            text = { Text("Delete '${deleteTarget?.name}' permanently?") },
            confirmButton = {
                Button(onClick = {
                    val target = deleteTarget
                    if (target != null) {
                        app.fileManager.deleteFile(target.file)
                        refreshTrigger++
                    }
                    deleteTarget = null
                }) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

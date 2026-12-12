package com.example.studio.cloud

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.TeachingStudioApplication
import com.example.studio.data.CloudProviderType
import com.example.studio.data.StudioSettings
import com.example.studio.data.formatByteSize
import com.example.studio.i18n.LocalStudioStrings
import com.example.ui.theme.StudioLiveGreen
import com.example.ui.theme.StudioRecRed
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudSyncScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember { TeachingStudioApplication.from(context) }
    val strings = LocalStudioStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val syncClient = remember { CloudSyncClient() }

    val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = StudioSettings())
    val syncRecords by app.repository.observeSyncRecords().collectAsStateWithLifecycle(initialValue = emptyList())
    val workInfos by WorkManager.getInstance(context)
        .getWorkInfosForUniqueWorkFlow(CloudSyncScheduler.ONE_TIME_WORK_NAME)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val activeWork = workInfos.firstOrNull()
    val isSyncing = activeWork?.state == WorkInfo.State.RUNNING || activeWork?.state == WorkInfo.State.ENQUEUED

    var driveTokenInput by remember(settings.encryptedGoogleDriveToken) {
        mutableStateOf(settings.decryptedGoogleDriveToken())
    }
    var customUrlInput by remember(settings.customCloudEndpointUrl) {
        mutableStateOf(settings.customCloudEndpointUrl)
    }
    var customTokenInput by remember(settings.encryptedCustomCloudToken) {
        mutableStateOf(settings.decryptedCustomCloudToken())
    }
    var isTestingAuth by remember { mutableStateOf(false) }
    var remoteFiles by remember { mutableStateOf<List<RemoteCloudFile>>(emptyList()) }
    var showRemoteSheet by remember { mutableStateOf(false) }

    val syncedCount = syncRecords.count { it.status == "SYNCED" }
    val failedCount = syncRecords.count { it.status == "FAILED" }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.cloudSyncTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (settings.cloudProvider == CloudProviderType.GOOGLE_DRIVE &&
                        settings.decryptedGoogleDriveToken().isNotBlank()
                    ) {
                        IconButton(onClick = {
                            scope.launch {
                                remoteFiles = syncClient.listGoogleDriveBackups(settings.decryptedGoogleDriveToken())
                                showRemoteSheet = true
                            }
                        }) {
                            Icon(Icons.Default.FolderOpen, contentDescription = "Browse remote Drive folders")
                        }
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
            // Status & Sync Now Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.cloudProvider.label,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                val lastText = if (settings.lastCloudSyncAt > 0L) {
                                    "Last sync: " + SimpleDateFormat("dd MMM, HH:mm", Locale.US)
                                        .format(Date(settings.lastCloudSyncAt))
                                } else {
                                    "Ready to back up Videos, Notes & PDFs"
                                }
                                Text(lastText, style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        if (isSyncing) {
                            val currentFile = activeWork?.progress?.getString("currentFile").orEmpty()
                            val completed = activeWork?.progress?.getInt("completed", 0) ?: 0
                            val total = (activeWork?.progress?.getInt("total", 1) ?: 1).coerceAtLeast(1)
                            LinearProgressIndicator(
                                progress = { completed.toFloat() / total.toFloat() },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (currentFile.isNotBlank()) "Uploading $currentFile ($completed/$total)..." else "Preparing backup...",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                enabled = !isSyncing,
                                onClick = {
                                    CloudSyncScheduler.syncNow(context, wifiOnly = settings.cloudWifiOnly)
                                    scope.launch { snackbarHostState.showSnackbar("Cloud backup queued") }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_sync_now_btn")
                            ) {
                                Icon(Icons.Default.CloudUpload, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sync Now")
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "$syncedCount Synced" + if (failedCount > 0) " • $failedCount Failed" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Provider Selector & Authentication Card
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Cloud Destination & Auth", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CloudProviderType.entries.forEach { provider ->
                                FilterChip(
                                    selected = settings.cloudProvider == provider,
                                    onClick = { scope.launch { app.settingsStore.setCloudProvider(provider) } },
                                    label = { Text(provider.label) },
                                    modifier = Modifier.testTag("provider_${provider.name.lowercase()}")
                                )
                            }
                        }

                        if (settings.cloudProvider == CloudProviderType.GOOGLE_DRIVE) {
                            if (settings.googleDriveAccountEmail.isNotBlank()) {
                                Surface(
                                    color = StudioLiveGreen.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CheckCircle, null, tint = StudioLiveGreen)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Connected: ${settings.googleDriveAccountEmail}",
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = driveTokenInput,
                                onValueChange = { driveTokenInput = it },
                                label = { Text("Google Drive OAuth 2.0 Access Token (drive.file)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gdrive_token_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !isTestingAuth,
                                    onClick = {
                                        isTestingAuth = true
                                        scope.launch {
                                            val res = syncClient.verifyGoogleDriveToken(driveTokenInput.trim())
                                            if (res.ok) {
                                                app.settingsStore.saveGoogleDriveAuth(res.accountLabel, driveTokenInput.trim())
                                            }
                                            isTestingAuth = false
                                            snackbarHostState.showSnackbar(res.message)
                                        }
                                    },
                                    modifier = Modifier.testTag("gdrive_verify_btn")
                                ) {
                                    if (isTestingAuth) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Authenticate & Verify")
                                    }
                                }
                                if (settings.googleDriveAccountEmail.isNotBlank()) {
                                    OutlinedButton(onClick = {
                                        driveTokenInput = ""
                                        scope.launch { app.settingsStore.clearGoogleDriveAuth() }
                                    }) {
                                        Text("Disconnect")
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = customUrlInput,
                                onValueChange = { customUrlInput = it },
                                label = { Text("Custom HTTPS Backup Endpoint URL") },
                                placeholder = { Text("https://cloud.yourinstitute.edu/api/backup") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_cloud_url_input")
                            )
                            OutlinedTextField(
                                value = customTokenInput,
                                onValueChange = { customTokenInput = it },
                                label = { Text("Bearer Token / API Key") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_cloud_token_input")
                            )
                            Button(
                                enabled = !isTestingAuth,
                                onClick = {
                                    val checkUrl = CloudEndpointValidator.validateHttpsUrl(customUrlInput)
                                    if (checkUrl.isFailure) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(checkUrl.exceptionOrNull()?.message ?: "Invalid HTTPS URL")
                                        }
                                        return@Button
                                    }
                                    isTestingAuth = true
                                    scope.launch {
                                        val cleanUrl = checkUrl.getOrThrow()
                                        app.settingsStore.saveCustomCloudConfig(cleanUrl, customTokenInput.trim())
                                        val res = syncClient.verifyCustomEndpoint(cleanUrl, customTokenInput.trim())
                                        isTestingAuth = false
                                        snackbarHostState.showSnackbar(res.message)
                                    }
                                },
                                modifier = Modifier.testTag("custom_cloud_save_btn")
                            ) {
                                if (isTestingAuth) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Save & Test HTTPS Endpoint")
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Tokens encrypted locally via Android Keystore (AES-256-GCM).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Auto-Backup & Categorized Folder Selection Card
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Automatic Backup & Remote Folders", style = MaterialTheme.typography.titleMedium)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Automatic Background Sync", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Runs periodically every 6 hours via WorkManager",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.cloudAutoBackupEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        app.settingsStore.setCloudSyncPreferences(
                                            autoBackup = enabled,
                                            wifiOnly = settings.cloudWifiOnly,
                                            syncVideos = settings.cloudSyncVideos,
                                            syncNotes = settings.cloudSyncNotes,
                                            syncPdfs = settings.cloudSyncPdfs,
                                            syncAudio = settings.cloudSyncAudio,
                                            syncExports = settings.cloudSyncExports
                                        )
                                        CloudSyncScheduler.updatePeriodicSchedule(context, enabled, settings.cloudWifiOnly)
                                    }
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Backup on Wi-Fi Only", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = settings.cloudWifiOnly,
                                onCheckedChange = { wifi ->
                                    scope.launch {
                                        app.settingsStore.setCloudSyncPreferences(
                                            autoBackup = settings.cloudAutoBackupEnabled,
                                            wifiOnly = wifi,
                                            syncVideos = settings.cloudSyncVideos,
                                            syncNotes = settings.cloudSyncNotes,
                                            syncPdfs = settings.cloudSyncPdfs,
                                            syncAudio = settings.cloudSyncAudio,
                                            syncExports = settings.cloudSyncExports
                                        )
                                        CloudSyncScheduler.updatePeriodicSchedule(context, settings.cloudAutoBackupEnabled, wifi)
                                    }
                                }
                            )
                        }

                        CategoryCheckboxRow(
                            label = "Recorded & Screen Videos -> Recorded Videos / Screen Recordings",
                            checked = settings.cloudSyncVideos
                        ) { v ->
                            scope.launch {
                                app.settingsStore.setCloudSyncPreferences(
                                    settings.cloudAutoBackupEnabled, settings.cloudWifiOnly,
                                    v, settings.cloudSyncNotes, settings.cloudSyncPdfs, settings.cloudSyncAudio, settings.cloudSyncExports
                                )
                            }
                        }
                        CategoryCheckboxRow(
                            label = "Whiteboard Teaching Notes -> Teaching Notes",
                            checked = settings.cloudSyncNotes
                        ) { v ->
                            scope.launch {
                                app.settingsStore.setCloudSyncPreferences(
                                    settings.cloudAutoBackupEnabled, settings.cloudWifiOnly,
                                    settings.cloudSyncVideos, v, settings.cloudSyncPdfs, settings.cloudSyncAudio, settings.cloudSyncExports
                                )
                            }
                        }
                        CategoryCheckboxRow(
                            label = "PDF Documents -> PDF Documents",
                            checked = settings.cloudSyncPdfs
                        ) { v ->
                            scope.launch {
                                app.settingsStore.setCloudSyncPreferences(
                                    settings.cloudAutoBackupEnabled, settings.cloudWifiOnly,
                                    settings.cloudSyncVideos, settings.cloudSyncNotes, v, settings.cloudSyncAudio, settings.cloudSyncExports
                                )
                            }
                        }
                        CategoryCheckboxRow(
                            label = "Audio Recordings -> Audio Recordings",
                            checked = settings.cloudSyncAudio
                        ) { v ->
                            scope.launch {
                                app.settingsStore.setCloudSyncPreferences(
                                    settings.cloudAutoBackupEnabled, settings.cloudWifiOnly,
                                    settings.cloudSyncVideos, settings.cloudSyncNotes, settings.cloudSyncPdfs, v, settings.cloudSyncExports
                                )
                            }
                        }
                        CategoryCheckboxRow(
                            label = "Exported Edited Videos -> Exported Files",
                            checked = settings.cloudSyncExports
                        ) { v ->
                            scope.launch {
                                app.settingsStore.setCloudSyncPreferences(
                                    settings.cloudAutoBackupEnabled, settings.cloudWifiOnly,
                                    settings.cloudSyncVideos, settings.cloudSyncNotes, settings.cloudSyncPdfs, settings.cloudSyncAudio, v
                                )
                            }
                        }
                    }
                }
            }

            // Sync History & Queue
            item {
                Text("Backup Activity & Status", style = MaterialTheme.typography.titleMedium)
            }

            if (syncRecords.isEmpty()) {
                item {
                    Text(
                        "No cloud sync activity yet. Authenticate above and tap 'Sync Now'.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(syncRecords, key = { it.localPath }) { rec ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val (statusIcon, tint) = when (rec.status) {
                                "SYNCED" -> Icons.Default.CheckCircle to StudioLiveGreen
                                "FAILED" -> Icons.Default.ErrorOutline to StudioRecRed
                                "SYNCING" -> Icons.Default.CloudSync to MaterialTheme.colorScheme.primary
                                else -> Icons.Default.Schedule to MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Icon(statusIcon, null, tint = tint, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    rec.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${rec.remoteFolder} • ${formatByteSize(rec.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rec.errorMessage.isNotBlank()) {
                                    Text(
                                        rec.errorMessage,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioRecRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRemoteSheet) {
        ModalBottomSheet(onDismissRequest = { showRemoteSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Google Drive: RJ Smart Teaching Studio", style = MaterialTheme.typography.titleLarge)
                if (remoteFiles.isEmpty()) {
                    Text("No files found in Drive folders yet.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    remoteFiles.forEach { rf ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(rf.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${rf.folderName} • ${formatByteSize(rf.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun CategoryCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
    }
}

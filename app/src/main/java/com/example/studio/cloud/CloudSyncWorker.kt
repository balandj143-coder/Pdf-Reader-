package com.example.studio.cloud

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.TeachingStudioApplication
import com.example.studio.data.CloudProviderType
import com.example.studio.data.StudioFolder
import com.example.studio.data.StudioSettings
import com.example.studio.data.SyncRecordEntity
import com.example.studio.drawing.BoardDocumentPayload
import com.example.studio.drawing.BoardExporter
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.TimeUnit

object CloudSyncScheduler {
    private const val PERIODIC_WORK_NAME = "rj_studio_periodic_cloud_backup"
    const val ONE_TIME_WORK_NAME = "rj_studio_manual_cloud_backup"

    fun syncNow(context: Context, wifiOnly: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(ONE_TIME_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    fun updatePeriodicSchedule(context: Context, enabled: Boolean, wifiOnly: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val periodicReq = PeriodicWorkRequestBuilder<CloudSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicReq
        )
    }
}

class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun doWork(): Result {
        val app = TeachingStudioApplication.from(applicationContext)
        val settings: StudioSettings = app.settingsStore.settingsFlow.first()
        val syncClient = CloudSyncClient()

        // Ensure saved Teaching Board projects are exported as PDF snapshots in Teaching Notes before backup
        if (settings.cloudSyncNotes) {
            exportUpdatedBoardsToNotes(app, settings)
        }

        val targetFolders = buildList {
            if (settings.cloudSyncPdfs) add(StudioFolder.PDF_DOCUMENTS)
            if (settings.cloudSyncVideos) {
                add(StudioFolder.RECORDED_VIDEOS)
                add(StudioFolder.SCREEN_RECORDINGS)
            }
            if (settings.cloudSyncNotes) add(StudioFolder.TEACHING_NOTES)
            if (settings.cloudSyncAudio) add(StudioFolder.AUDIO_RECORDINGS)
            if (settings.cloudSyncExports) add(StudioFolder.EXPORTED_FILES)
        }

        val candidates = targetFolders.flatMap { folder ->
            app.fileManager.listFiles(folder)
        }

        val toUpload = candidates.filter { item ->
            val existing = app.repository.getSyncRecord(item.file.absolutePath)
            existing == null ||
                existing.status != "SYNCED" ||
                existing.provider != settings.cloudProvider.name ||
                existing.fileLastModified != item.lastModified ||
                existing.sizeBytes != item.sizeBytes
        }

        if (toUpload.isEmpty()) {
            app.settingsStore.updateLastCloudSyncAt(System.currentTimeMillis())
            return Result.success(workDataOf("uploadedCount" to 0))
        }

        val driveToken = settings.decryptedGoogleDriveToken()
        val customToken = settings.decryptedCustomCloudToken()

        var uploadedCount = 0
        var failedCount = 0

        toUpload.forEachIndexed { index, item ->
            setProgress(
                workDataOf(
                    "currentFile" to item.name,
                    "completed" to index,
                    "total" to toUpload.size
                )
            )
            app.repository.upsertSyncRecord(
                SyncRecordEntity(
                    localPath = item.file.absolutePath,
                    fileName = item.name,
                    remoteFolder = item.folder.folderName,
                    provider = settings.cloudProvider.name,
                    status = "SYNCING",
                    sizeBytes = item.sizeBytes,
                    fileLastModified = item.lastModified
                )
            )

            val mime = mimeTypeForExtension(item.extension)
            val result = when (settings.cloudProvider) {
                CloudProviderType.GOOGLE_DRIVE -> syncClient.uploadToGoogleDrive(
                    file = item.file,
                    categoryFolderName = item.folder.folderName,
                    mimeType = mime,
                    accessToken = driveToken
                )
                CloudProviderType.CUSTOM_CLOUD -> syncClient.uploadToCustomEndpoint(
                    file = item.file,
                    categoryFolderName = item.folder.folderName,
                    mimeType = mime,
                    baseUrl = settings.customCloudEndpointUrl,
                    bearerToken = customToken
                )
            }

            if (result.ok) {
                uploadedCount++
                app.repository.upsertSyncRecord(
                    SyncRecordEntity(
                        localPath = item.file.absolutePath,
                        fileName = item.name,
                        remoteFolder = item.folder.folderName,
                        provider = settings.cloudProvider.name,
                        status = "SYNCED",
                        remoteFileId = result.remoteFileId,
                        sizeBytes = item.sizeBytes,
                        fileLastModified = item.lastModified,
                        syncedAt = System.currentTimeMillis()
                    )
                )
            } else {
                failedCount++
                app.repository.upsertSyncRecord(
                    SyncRecordEntity(
                        localPath = item.file.absolutePath,
                        fileName = item.name,
                        remoteFolder = item.folder.folderName,
                        provider = settings.cloudProvider.name,
                        status = "FAILED",
                        sizeBytes = item.sizeBytes,
                        fileLastModified = item.lastModified,
                        errorMessage = result.errorMessage
                    )
                )
            }
        }

        app.settingsStore.updateLastCloudSyncAt(System.currentTimeMillis())
        return if (failedCount > 0 && uploadedCount == 0) {
            Result.failure(workDataOf("failedCount" to failedCount))
        } else {
            Result.success(workDataOf("uploadedCount" to uploadedCount, "failedCount" to failedCount))
        }
    }

    private suspend fun exportUpdatedBoardsToNotes(
        app: TeachingStudioApplication,
        settings: StudioSettings
    ) {
        val projects = app.repository.getAllBoardProjectsSnapshot()
        val notesDir = app.fileManager.folderDir(StudioFolder.TEACHING_NOTES)
        projects.forEach { proj ->
            val targetPdf = File(notesDir, "Board_${proj.id}.pdf")
            if (!targetPdf.exists() || targetPdf.lastModified() < proj.updatedAt) {
                val payload = runCatching {
                    json.decodeFromString<BoardDocumentPayload>(proj.documentJson)
                }.getOrNull() ?: return@forEach
                if (payload.slides.any { it.strokes.isNotEmpty() }) {
                    BoardExporter.exportBoardToPdf(
                        slides = payload.slides,
                        mode = payload.mode,
                        watermark = settings.watermarkText,
                        outputFile = targetPdf
                    )
                }
            }
        }
    }

    private fun mimeTypeForExtension(ext: String): String = when (ext.lowercase()) {
        "pdf" -> "application/pdf"
        "mp4" -> "video/mp4"
        "m4a", "aac" -> "audio/mp4"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/octet-stream"
    }
}

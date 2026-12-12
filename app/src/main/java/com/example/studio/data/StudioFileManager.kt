package com.example.studio.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class StudioFolder(val folderName: String) {
    PDF_DOCUMENTS("PDF Documents"),
    RECORDED_VIDEOS("Recorded Videos"),
    AUDIO_RECORDINGS("Audio Recordings"),
    SCREEN_RECORDINGS("Screen Recordings"),
    TEACHING_NOTES("Teaching Notes"),
    EXPORTED_FILES("Exported Files")
}

data class StudioFileItem(
    val file: File,
    val name: String,
    val folder: StudioFolder,
    val sizeBytes: Long,
    val lastModified: Long,
    val extension: String
)

data class DeviceTelemetry(
    val availableBytes: Long,
    val totalBytes: Long,
    val batteryPercent: Int,
    val isCharging: Boolean
) {
    val availableFormatted: String
        get() = formatByteSize(availableBytes)
}

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

class StudioFileManager(private val context: Context) {
    private val rootDir: File
        get() {
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            return File(base, "RJ Smart Teaching Studio").apply { if (!exists()) mkdirs() }
        }

    init {
        StudioFolder.entries.forEach { folderDir(it) }
    }

    fun folderDir(folder: StudioFolder): File {
        return File(rootDir, folder.folderName).apply { if (!exists()) mkdirs() }
    }

    fun createTimestampedFile(folder: StudioFolder, prefix: String, extension: String): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(folderDir(folder), "${prefix}_$stamp.$extension")
    }

    fun listFiles(folder: StudioFolder): List<StudioFileItem> {
        val dir = folderDir(folder)
        return (dir.listFiles()?.toList() ?: emptyList())
            .filter { it.isFile && !it.name.startsWith(".") }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                StudioFileItem(
                    file = file,
                    name = file.name,
                    folder = folder,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    extension = file.extension.lowercase(Locale.US)
                )
            }
    }

    fun listAllFolderCounts(): Map<StudioFolder, Int> =
        StudioFolder.entries.associateWith { listFiles(it).size }

    suspend fun importUriToFolder(uri: Uri, folder: StudioFolder, fallbackName: String): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = queryDisplayName(uri) ?: fallbackName
                val sanitized = displayName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                var target = File(folderDir(folder), sanitized)
                if (target.exists()) {
                    val nameOnly = target.nameWithoutExtension
                    val ext = target.extension
                    target = File(
                        folderDir(folder),
                        "${nameOnly}_${System.currentTimeMillis()}.$ext"
                    )
                }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
                target
            }.getOrNull()
        }

    fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    fun renameFile(file: File, newNameWithoutExt: String): File? {
        val cleaned = newNameWithoutExt.trim().replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
        if (cleaned.isEmpty()) return null
        val ext = file.extension
        val destName = if (ext.isNotEmpty() && !cleaned.endsWith(".$ext", ignoreCase = true)) {
            "$cleaned.$ext"
        } else cleaned
        val dest = File(file.parentFile, destName)
        return if (file.renameTo(dest)) dest else null
    }

    fun moveFile(file: File, targetFolder: StudioFolder): File? {
        val dest = File(folderDir(targetFolder), file.name)
        return if (file.renameTo(dest)) dest else null
    }

    fun deleteFile(file: File): Boolean = file.exists() && file.delete()

    fun shareFile(file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, file.name).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun getUriForFile(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    suspend fun publishVideoToMediaStore(sourceFile: File, subFolder: String = "RJ Smart Teaching Studio"): Uri? =
        withContext(Dispatchers.IO) {
            if (!sourceFile.exists()) return@withContext null
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$subFolder")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            }.getOrNull()
        }

    suspend fun publishAudioToMediaStore(sourceFile: File, mimeType: String): Uri? =
        withContext(Dispatchers.IO) {
            if (!sourceFile.exists()) return@withContext null
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/RJ Smart Teaching Studio")
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            }.getOrNull()
        }

    suspend fun publishImageToMediaStore(sourceFile: File): Uri? =
        withContext(Dispatchers.IO) {
            if (!sourceFile.exists()) return@withContext null
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RJ Smart Teaching Studio")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            }.getOrNull()
        }

    suspend fun publishDocumentToMediaStore(sourceFile: File, mimeType: String = "application/pdf"): Uri? =
        withContext(Dispatchers.IO) {
            if (!sourceFile.exists() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Files.FileColumns.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.Files.FileColumns.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Files.FileColumns.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOCUMENTS}/RJ Smart Teaching Studio"
                    )
                    put(MediaStore.Files.FileColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
                    ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Files.FileColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            }.getOrNull()
        }

    fun readDeviceTelemetry(): DeviceTelemetry {
        val statPath = (context.getExternalFilesDir(null) ?: context.filesDir).absolutePath
        val statFs = StatFs(statPath)
        val avail = statFs.availableBytes
        val total = statFs.totalBytes

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
        val charging = bm?.isCharging ?: false

        return DeviceTelemetry(
            availableBytes = avail,
            totalBytes = total,
            batteryPercent = pct,
            isCharging = charging
        )
    }
}

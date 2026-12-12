package com.example.studio.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.studio.drawing.BoardDocumentPayload
import com.example.studio.drawing.DrawStroke
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Database(
    entities = [
        PdfDocumentEntity::class,
        PdfBookmarkEntity::class,
        PdfAnnotationEntity::class,
        BoardProjectEntity::class,
        SyncRecordEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun pdfDocumentDao(): PdfDocumentDao
    abstract fun pdfBookmarkDao(): PdfBookmarkDao
    abstract fun pdfAnnotationDao(): PdfAnnotationDao
    abstract fun boardProjectDao(): BoardProjectDao
    abstract fun syncRecordDao(): SyncRecordDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_records` (
                        `localPath` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `remoteFolder` TEXT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `remoteFileId` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `fileLastModified` INTEGER NOT NULL,
                        `syncedAt` INTEGER NOT NULL,
                        `errorMessage` TEXT NOT NULL,
                        PRIMARY KEY(`localPath`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): StudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "rj_smart_teaching_studio.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class StudioRepository(private val db: StudioDatabase) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun observePdfDocuments(): Flow<List<PdfDocumentEntity>> =
        db.pdfDocumentDao().observeAllDocuments()

    suspend fun getPdfDocument(id: String): PdfDocumentEntity? =
        db.pdfDocumentDao().getDocumentById(id)

    suspend fun savePdfDocument(doc: PdfDocumentEntity) =
        db.pdfDocumentDao().upsertDocument(doc)

    suspend fun updatePdfLastPage(id: String, page: Int) =
        db.pdfDocumentDao().updateLastPage(id, page)

    suspend fun deletePdfDocument(id: String) =
        db.pdfDocumentDao().deleteDocument(id)

    fun observeBookmarks(docId: String): Flow<List<PdfBookmarkEntity>> =
        db.pdfBookmarkDao().observeBookmarks(docId)

    suspend fun toggleBookmark(docId: String, pageIndex: Int, currentlyBookmarked: Boolean, label: String) {
        if (currentlyBookmarked) {
            db.pdfBookmarkDao().deleteBookmarkByPage(docId, pageIndex)
        } else {
            db.pdfBookmarkDao().insertBookmark(
                PdfBookmarkEntity(
                    documentId = docId,
                    pageIndex = pageIndex,
                    label = label
                )
            )
        }
    }

    fun observePdfAnnotations(docId: String): Flow<List<PdfAnnotationEntity>> =
        db.pdfAnnotationDao().observeAnnotationsForDocument(docId)

    suspend fun getPdfPageStrokes(docId: String, pageIndex: Int): List<DrawStroke> {
        val entity = db.pdfAnnotationDao().getPageAnnotation(docId, pageIndex) ?: return emptyList()
        return runCatching { json.decodeFromString<List<DrawStroke>>(entity.strokesJson) }
            .getOrDefault(emptyList())
    }

    suspend fun savePdfPageStrokes(docId: String, pageIndex: Int, strokes: List<DrawStroke>) {
        db.pdfAnnotationDao().upsertAnnotation(
            PdfAnnotationEntity(
                documentId = docId,
                pageIndex = pageIndex,
                strokesJson = json.encodeToString(strokes),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getAllPdfStrokesByPage(docId: String): Map<Int, List<DrawStroke>> {
        return db.pdfAnnotationDao().getAllAnnotationsForDocument(docId).associate { entity ->
            val decoded = runCatching { json.decodeFromString<List<DrawStroke>>(entity.strokesJson) }
                .getOrDefault(emptyList())
            entity.pageIndex to decoded
        }
    }

    fun observeBoardProjects(): Flow<List<BoardProjectEntity>> =
        db.boardProjectDao().observeProjects()

    suspend fun getAllBoardProjectsSnapshot(): List<BoardProjectEntity> =
        db.boardProjectDao().getAllProjectsSnapshot()

    suspend fun loadBoardProject(id: String): BoardDocumentPayload? {
        val entity = db.boardProjectDao().getProject(id) ?: return null
        return runCatching { json.decodeFromString<BoardDocumentPayload>(entity.documentJson) }.getOrNull()
    }

    suspend fun saveBoardProject(id: String, title: String, payload: BoardDocumentPayload) {
        db.boardProjectDao().upsertProject(
            BoardProjectEntity(
                id = id,
                title = title,
                boardMode = payload.mode.name,
                documentJson = json.encodeToString(payload),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteBoardProject(id: String) =
        db.boardProjectDao().deleteProject(id)

    fun observeSyncRecords(): Flow<List<SyncRecordEntity>> =
        db.syncRecordDao().observeAllSyncRecords()

    suspend fun getSyncRecord(localPath: String): SyncRecordEntity? =
        db.syncRecordDao().getSyncRecord(localPath)

    suspend fun upsertSyncRecord(record: SyncRecordEntity) =
        db.syncRecordDao().upsertSyncRecord(record)

    suspend fun deleteSyncRecord(localPath: String) =
        db.syncRecordDao().deleteSyncRecord(localPath)
}

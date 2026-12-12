package com.example.studio.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PdfDocumentDao {
    @Query("SELECT * FROM pdf_documents ORDER BY lastOpenedAt DESC")
    fun observeAllDocuments(): Flow<List<PdfDocumentEntity>>

    @Query("SELECT * FROM pdf_documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: String): PdfDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(doc: PdfDocumentEntity)

    @Query("UPDATE pdf_documents SET lastPage = :lastPage, lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun updateLastPage(id: String, lastPage: Int, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM pdf_documents WHERE id = :id")
    suspend fun deleteDocument(id: String)
}

@Dao
interface PdfBookmarkDao {
    @Query("SELECT * FROM pdf_bookmarks WHERE documentId = :docId ORDER BY pageIndex ASC")
    fun observeBookmarks(docId: String): Flow<List<PdfBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: PdfBookmarkEntity)

    @Query("DELETE FROM pdf_bookmarks WHERE documentId = :docId AND pageIndex = :pageIndex")
    suspend fun deleteBookmarkByPage(docId: String, pageIndex: Int)

    @Query("DELETE FROM pdf_bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)
}

@Dao
interface PdfAnnotationDao {
    @Query("SELECT * FROM pdf_annotations WHERE documentId = :docId")
    fun observeAnnotationsForDocument(docId: String): Flow<List<PdfAnnotationEntity>>

    @Query("SELECT * FROM pdf_annotations WHERE documentId = :docId AND pageIndex = :pageIndex LIMIT 1")
    suspend fun getPageAnnotation(docId: String, pageIndex: Int): PdfAnnotationEntity?

    @Query("SELECT * FROM pdf_annotations WHERE documentId = :docId")
    suspend fun getAllAnnotationsForDocument(docId: String): List<PdfAnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnotation(annotation: PdfAnnotationEntity)
}

@Dao
interface BoardProjectDao {
    @Query("SELECT * FROM board_projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<BoardProjectEntity>>

    @Query("SELECT * FROM board_projects WHERE id = :id LIMIT 1")
    suspend fun getProject(id: String): BoardProjectEntity?

    @Query("SELECT * FROM board_projects ORDER BY updatedAt DESC")
    suspend fun getAllProjectsSnapshot(): List<BoardProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: BoardProjectEntity)

    @Query("DELETE FROM board_projects WHERE id = :id")
    suspend fun deleteProject(id: String)
}

@Dao
interface SyncRecordDao {
    @Query("SELECT * FROM sync_records ORDER BY syncedAt DESC, fileName ASC")
    fun observeAllSyncRecords(): Flow<List<SyncRecordEntity>>

    @Query("SELECT * FROM sync_records WHERE localPath = :localPath LIMIT 1")
    suspend fun getSyncRecord(localPath: String): SyncRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncRecord(record: SyncRecordEntity)

    @Query("DELETE FROM sync_records WHERE localPath = :localPath")
    suspend fun deleteSyncRecord(localPath: String)
}

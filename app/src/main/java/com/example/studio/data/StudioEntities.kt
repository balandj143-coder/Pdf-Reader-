package com.example.studio.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pdf_documents")
data class PdfDocumentEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val localPath: String,
    val sourceUri: String,
    val totalPages: Int,
    val lastPage: Int = 0,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long = 0L
)

@Entity(tableName = "pdf_bookmarks")
data class PdfBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: String,
    val pageIndex: Int,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "pdf_annotations",
    primaryKeys = ["documentId", "pageIndex"]
)
data class PdfAnnotationEntity(
    val documentId: String,
    val pageIndex: Int,
    val strokesJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "board_projects")
data class BoardProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val boardMode: String,
    val documentJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sync_records")
data class SyncRecordEntity(
    @PrimaryKey val localPath: String,
    val fileName: String,
    val remoteFolder: String,
    val provider: String, // GOOGLE_DRIVE or CUSTOM_CLOUD
    val status: String,   // PENDING, SYNCING, SYNCED, FAILED
    val remoteFileId: String = "",
    val sizeBytes: Long = 0L,
    val fileLastModified: Long = 0L,
    val syncedAt: Long = 0L,
    val errorMessage: String = ""
)

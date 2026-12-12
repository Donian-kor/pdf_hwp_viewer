package kr.docuview.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY lastOpenedAt DESC")
    fun observeRecent(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getDocument(id: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE localPath = :path")
    suspend fun getDocumentsByLocalPath(path: String): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE displayName = :name")
    suspend fun getDocumentsByName(name: String): List<DocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: DocumentEntity)

    @Query("UPDATE documents SET lastOpenedAt = :openedAt WHERE id = :id")
    suspend fun touchDocument(id: String, openedAt: Long)

    @Query(
        "UPDATE documents SET lastPage = :pageIndex, totalPages = :pageCount, lastOpenedAt = :openedAt " +
            "WHERE id = :id",
    )
    suspend fun updateProgress(id: String, pageIndex: Int, pageCount: Int, openedAt: Long)

    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId ORDER BY pageIndex ASC")
    fun observeBookmarks(documentId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId AND pageIndex = :pageIndex LIMIT 1")
    suspend fun getBookmark(documentId: String, pageIndex: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE documentId = :documentId AND pageIndex = :pageIndex")
    suspend fun deleteBookmark(documentId: String, pageIndex: Int)

    @Query("SELECT * FROM page_annotations WHERE documentId = :documentId AND pageIndex = :pageIndex ORDER BY createdAt ASC")
    suspend fun getAnnotations(documentId: String, pageIndex: Int): List<PageAnnotationEntity>

    @Query("SELECT * FROM page_annotations WHERE documentId = :documentId AND pageIndex = :pageIndex ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLastAnnotation(documentId: String, pageIndex: Int): PageAnnotationEntity?

    @Query("SELECT * FROM page_annotations WHERE documentId = :documentId ORDER BY pageIndex ASC, createdAt ASC")
    fun observeAnnotations(documentId: String): Flow<List<PageAnnotationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotation(annotation: PageAnnotationEntity)

    @Query("DELETE FROM page_annotations WHERE documentId = :documentId AND strokeId = :strokeId")
    suspend fun deleteAnnotation(documentId: String, strokeId: String)

    @Query("DELETE FROM page_annotations WHERE documentId = :documentId AND pageIndex = :pageIndex")
    suspend fun clearPageAnnotations(documentId: String, pageIndex: Int)

    @Query("DELETE FROM page_annotations WHERE documentId = :documentId")
    suspend fun clearAllAnnotations(documentId: String)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocument(id: String)

    @Query("DELETE FROM documents")
    suspend fun clearRecentDocuments()
}

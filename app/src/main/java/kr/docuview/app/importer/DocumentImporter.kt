package kr.docuview.app.importer

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kr.docuview.app.data.DocumentDao
import kr.docuview.app.data.DocumentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

class DocumentImporter(
    private val context: Context,
    private val dao: DocumentDao,
) {
    suspend fun import(uri: Uri): DocumentEntity = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri)

        // For file:// URIs, use the original file path directly (no copy).
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val path = uri.path ?: throw IOException("파일 경로를 읽을 수 없습니다.")
            val file = File(path)
            if (!file.isFile) throw IOException("파일을 찾을 수 없습니다.")
            val size = file.length()
            if (size == 0L) throw IOException("빈 파일은 열 수 없습니다.")

            // 시그니처 기반으로 타입을 먼저 감지한 뒤 그 타입으로 한도를 정한다.
            val header = ByteArray(1024)
            val headerLength = FileInputStream(file).use { it.read(header) }.coerceAtLeast(0)
            val type = DocumentTypeDetector.detect(displayName, header.copyOf(headerLength))
                ?: throw IOException("지원하지 않는 형식이거나 파일이 손상되었습니다. PDF, HWP 5.0, HWPX만 지원합니다.")

            val limit = limitFor(type)
            if (size > limit) throw IOException(limitMessage(type))

            val id = computeHash(file)
            val now = System.currentTimeMillis()
            val document = dao.getDocument(id)?.copy(
                displayName = displayName,
                extension = type.extension,
                localPath = file.absolutePath,
                sizeBytes = size,
                lastOpenedAt = now,
            ) ?: DocumentEntity(
                id = id,
                displayName = displayName,
                extension = type.extension,
                localPath = file.absolutePath,
                sizeBytes = size,
                lastOpenedAt = now,
            )
            dao.upsertDocument(document)
            return@withContext document
        }

        // For content:// URIs, copy to internal storage (fallback).
        val input = openInputStream(uri)
            ?: throw IOException("선택한 파일을 읽을 수 없습니다.")

        val documentsDir = File(context.filesDir, "documents").apply { mkdirs() }
        val tempFile = File.createTempFile("import_", ".part", documentsDir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            input.use { source ->
                java.io.FileOutputStream(tempFile).buffered().use { output ->
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        // 한도는 복사 중에도 체크하되, 타입 미확정 상태이므로 확장자 기반 폴백 사용.
                        val limit = if (displayName.endsWith(".pdf", ignoreCase = true)) {
                            MAX_PDF_BYTES
                        } else {
                            MAX_HWP_BYTES
                        }
                        if (totalBytes > limit) {
                            throw IOException(
                                if (limit == MAX_PDF_BYTES) "PDF 파일은 최대 256MB까지 가져올 수 있습니다."
                                else "HWP/HWPX 파일은 메모리 보호를 위해 최대 64MB까지 지원합니다.",
                            )
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                    output.flush()
                }
            }

            if (totalBytes == 0L) throw IOException("빈 파일은 열 수 없습니다.")
            val header = ByteArray(1024)
            val headerLength = FileInputStream(tempFile).use { it.read(header) }.coerceAtLeast(0)
            val type = DocumentTypeDetector.detect(displayName, header.copyOf(headerLength))
                ?: throw IOException("지원하지 않는 형식이거나 파일이 손상되었습니다. PDF, HWP 5.0, HWPX만 지원합니다.")

            val id = digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
            val finalFile = File(documentsDir, "$id.${type.extension}")
            val existing = dao.getDocument(id)

            if (existing == null || !finalFile.isFile) {
                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
            } else {
                tempFile.delete()
            }

            val now = System.currentTimeMillis()
            val document = existing?.copy(
                displayName = displayName,
                extension = type.extension,
                localPath = finalFile.absolutePath,
                sizeBytes = totalBytes,
                lastOpenedAt = now,
            ) ?: DocumentEntity(
                id = id,
                displayName = displayName,
                extension = type.extension,
                localPath = finalFile.absolutePath,
                sizeBytes = totalBytes,
                lastOpenedAt = now,
            )
            dao.upsertDocument(document)
            document
        } catch (error: Exception) {
            tempFile.delete()
            throw error
        }
    }

    private fun computeHash(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        FileInputStream(file).use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    private fun queryDisplayName(uri: Uri): String {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index)?.let { return it }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "문서"
    }

    private fun openInputStream(uri: Uri): InputStream? {
        return try {
            when (uri.scheme) {
                ContentResolver.SCHEME_FILE -> {
                    val path = uri.path ?: return null
                    File(path).takeIf { it.isFile }?.inputStream()
                }
                ContentResolver.SCHEME_CONTENT -> context.contentResolver.openInputStream(uri)
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private const val MAX_PDF_BYTES = 256L * 1024L * 1024L
        private const val MAX_HWP_BYTES = 64L * 1024L * 1024L

        /** 타입에 따른 최대 파일 크기 바이트 수를 반환한다. */
        internal fun limitFor(type: DocumentType): Long = when (type) {
            DocumentType.PDF -> MAX_PDF_BYTES
            DocumentType.HWP, DocumentType.HWPX -> MAX_HWP_BYTES
        }

        /** 타입에 따른 에러 메시지를 반환한다. */
        internal fun limitMessage(type: DocumentType): String = when (type) {
            DocumentType.PDF -> "PDF 파일은 최대 256MB까지 가져올 수 있습니다."
            DocumentType.HWP, DocumentType.HWPX -> "HWP/HWPX 파일은 메모리 보호를 위해 최대 64MB까지 지원합니다."
        }
    }
}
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
            var type: DocumentType? = null

            input.use { source ->
                // 복사를 시작하기 전에 헤더를 먼저 읽어 타입을 확정한다.
                // file:// 경로와 동일하게 시그니처 기준으로 한도를 정해야 확장자가 없거나
                // 틀린 큰 PDF가 HWP 한도(64MB)로 잘리는 문제가 생기지 않는다.
                val header = readHeader(source)
                if (header.isEmpty()) throw IOException("빈 파일은 열 수 없습니다.")
                val detected = DocumentTypeDetector.detect(displayName, header)
                    ?: throw IOException("지원하지 않는 형식이거나 파일이 손상되었습니다. PDF, HWP 5.0, HWPX만 지원합니다.")
                type = detected
                val limit = limitFor(detected)

                java.io.FileOutputStream(tempFile).buffered().use { output ->
                    // 이미 읽어 둔 헤더부터 기록한다.
                    totalBytes += header.size
                    if (totalBytes > limit) throw IOException(limitMessage(detected))
                    digest.update(header)
                    output.write(header)

                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        if (totalBytes > limit) throw IOException(limitMessage(detected))
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                    output.flush()
                }
            }

            // detect()가 실패하면 위에서 이미 던졌으므로 이 값은 항상 존재한다.
            val resolvedType = type
                ?: throw IOException("지원하지 않는 형식이거나 파일이 손상되었습니다. PDF, HWP 5.0, HWPX만 지원합니다.")

            val id = toHex(digest.digest())
            val finalFile = File(documentsDir, "$id.${resolvedType.extension}")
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
                extension = resolvedType.extension,
                localPath = finalFile.absolutePath,
                sizeBytes = totalBytes,
                lastOpenedAt = now,
            ) ?: DocumentEntity(
                id = id,
                displayName = displayName,
                extension = resolvedType.extension,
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
        return toHex(digest.digest())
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

        /** 타입 판정에 사용하는 헤더 길이. PDF 시그니처는 1 KiB 안에서 허용 오프셋으로 찾는다. */
        const val HEADER_BYTES = 1024

        /**
         * 스트림 시작 부분에서 최대 [HEADER_BYTES]만큼 읽되, 한 번의 read로 짧게 끝나도
         * EOF까지 채워서 반환한다. 시그니처 판정은 읽은 길이에 민감하므로 부분 읽기를 허용하면 안 된다.
         */
        internal fun readHeader(source: InputStream): ByteArray {
            val buffer = ByteArray(HEADER_BYTES)
            var offset = 0
            while (offset < HEADER_BYTES) {
                val count = source.read(buffer, offset, HEADER_BYTES - offset)
                if (count < 0) break
                offset += count
            }
            return buffer.copyOf(offset)
        }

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

/**
 * 다이제스트 바이트를 소문자 헥스 문자열로 인코딩한다. 두 임포트 경로(file:///content://)가
 * 같은 방식으로 문서 ID를 만들도록 하는 단일 지점이며, dedup의 핵심 규칙이다.
 */
internal fun toHex(bytes: ByteArray): String =
    bytes.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
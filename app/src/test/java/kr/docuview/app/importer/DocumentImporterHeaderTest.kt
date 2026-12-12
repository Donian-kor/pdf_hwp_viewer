package kr.docuview.app.importer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/**
 * DocumentImporter.readHeader의 회귀 테스트.
 * 시그니처 판정은 읽은 헤더 길이에 민감하므로, 부분 read가 누락 없이 채워지는지,
 * 1 KiB보다 짧은 파일이 있는 그대로 반환되는지, 빈 스트림이 빈 배열로 취급되는지,
 * I/O 실패가 호출자에게 전달되는지 확인한다.
 */
class DocumentImporterHeaderTest {

    @Test
    fun `fills short reads up to 1024 bytes`() {
        // 400바이트 더미를 37바이트씩 읽게 하면 부분 read가 누적되는지 확인한다.
        val data = ByteArray(400) { (it % 251).toByte() }
        assertArrayEquals(data, DocumentImporter.readHeader(TrickleInputStream(data, 37)))
    }

    @Test
    fun `returns exactly 1024 bytes for larger input`() {
        val data = ByteArray(2048) { (it % 251).toByte() }
        val result = DocumentImporter.readHeader(ByteArrayInputStream(data))
        assertEquals(1024, result.size)
        assertArrayEquals(data.copyOf(1024), result)
    }

    @Test
    fun `short file is returned as-is`() {
        val data = "%PDF-1.4".encodeToByteArray()
        assertArrayEquals(data, DocumentImporter.readHeader(ByteArrayInputStream(data)))
    }

    @Test
    fun `empty stream yields empty array`() {
        assertEquals(0, DocumentImporter.readHeader(ByteArrayInputStream(ByteArray(0))).size)
    }

    @Test
    fun `propagates io failure`() {
        val boom = object : InputStream() {
            override fun read(): Int = throw IOException("storage gone")
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                throw IOException("storage gone")
        }
        val thrown = assertThrows(Exception::class.java) {
            DocumentImporter.readHeader(boom)
        }
        val cause = if (thrown.javaClass.name.contains("InvocationTarget")) thrown.cause else thrown
        assertTrue(cause is IOException)
    }

    /** 한 번의 read로 최대 chunkSize만 전달해 부분 읽기를 강제한다. */
    private class TrickleInputStream(
        private val data: ByteArray,
        private val chunkSize: Int,
    ) : InputStream() {
        private var position = 0

        override fun read(): Int {
            if (position >= data.size) return -1
            return data[position++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (position >= data.size) return -1
            val count = minOf(chunkSize, len, data.size - position)
            data.copyInto(b, off, position, position + count)
            position += count
            return count
        }
    }
}
package kr.docuview.app.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentTypeDetectorTest {

    private val pdfHeader = "%PDF-1.7\n".encodeToByteArray() + ByteArray(64)
    private val oleHeader = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte(),
    ) + ByteArray(64)
    private val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(64)

    @Test
    fun `pdf signature wins regardless of extension`() {
        assertEquals(DocumentType.PDF, DocumentTypeDetector.detect("file.pdf", pdfHeader))
        assertEquals(DocumentType.PDF, DocumentTypeDetector.detect("file.hwp", pdfHeader))
        assertEquals(DocumentType.PDF, DocumentTypeDetector.detect("noext", pdfHeader))
    }

    @Test
    fun `ole header with hwp extension is HWP`() {
        assertEquals(DocumentType.HWP, DocumentTypeDetector.detect("doc.hwp", oleHeader))
    }

    @Test
    fun `zip header with hwpx extension is HWPX`() {
        assertEquals(DocumentType.HWPX, DocumentTypeDetector.detect("doc.hwpx", zipHeader))
    }

    @Test
    fun `misleading extensions are corrected by signature`() {
        assertEquals(DocumentType.HWPX, DocumentTypeDetector.detect("doc.hwp", zipHeader))
        assertEquals(DocumentType.HWP, DocumentTypeDetector.detect("doc.hwpx", oleHeader))
    }

    @Test
    fun `unknown content returns null`() {
        assertNull(DocumentTypeDetector.detect("doc.pdf", ByteArray(64)))
        assertNull(DocumentTypeDetector.detect("doc.hwp", ByteArray(64)))
    }

    @Test
    fun `pdf header detected within prefix offset`() {
        // PDF는 앞쪽에 최대 1KiB의(prefix) 데이터를 허용한다.
        val padded = ByteArray(500) + pdfHeader
        assertEquals(DocumentType.PDF, DocumentTypeDetector.detect("doc.pdf", padded))
    }
}
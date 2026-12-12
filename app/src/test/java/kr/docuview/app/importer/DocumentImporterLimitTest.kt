package kr.docuview.app.importer

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * DocumentImporter의 크기 한도 헬퍼(limitFor/limitMessage)에 대한 회귀 테스트.
 * 리뷰 #2: 한도를 "표시 이름 확장자"가 아니라 "탐지된 타입"으로 결정해야 한다.
 */
class DocumentImporterLimitTest {

    @Test
    fun `pdf limit is 256MB`() {
        assertEquals(256L * 1024L * 1024L, DocumentImporter.limitFor(DocumentType.PDF))
    }

    @Test
    fun `hwp and hwpx limit is 64MB`() {
        assertEquals(64L * 1024L * 1024L, DocumentImporter.limitFor(DocumentType.HWP))
        assertEquals(64L * 1024L * 1024L, DocumentImporter.limitFor(DocumentType.HWPX))
    }

    @Test
    fun `pdf message mentions 256MB`() {
        assertEquals("PDF 파일은 최대 256MB까지 가져올 수 있습니다.", DocumentImporter.limitMessage(DocumentType.PDF))
    }

    @Test
    fun `hwp message mentions 64MB`() {
        val message = DocumentImporter.limitMessage(DocumentType.HWP)
        assert(message.contains("64MB"))
        assert(message.contains("HWP"))
    }

    @Test
    fun `hwpx message is same as hwp`() {
        assertEquals(DocumentImporter.limitMessage(DocumentType.HWP), DocumentImporter.limitMessage(DocumentType.HWPX))
    }
}
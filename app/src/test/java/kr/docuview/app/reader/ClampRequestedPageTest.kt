package kr.docuview.app.reader

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * HwpReaderView가 웹뷰 scrollToPage에 전달하는 페이지 값의 클램프 규칙 테스트.
 * 총 페이지 수를 받기 전(totalPages == 0)에는 음수만 막고, 받은 후에는
 * [0, totalPages - 1]로 강제한다. 이 값이 범위를 벗어나면 뷰어가 잘못된 페이지로
 * 이동하거나 스크립트 오류가 난다.
 */
class ClampRequestedPageTest {

    @Test
    fun `totalPages zero clamps only negatives`() {
        assertEquals(0, clampRequestedPage(-5, 0))
        assertEquals(0, clampRequestedPage(-1, 0))
        assertEquals(7, clampRequestedPage(7, 0))
        assertEquals(9999, clampRequestedPage(9999, 0))
    }

    @Test
    fun `in-range request is unchanged`() {
        assertEquals(0, clampRequestedPage(0, 10))
        assertEquals(4, clampRequestedPage(4, 10))
        assertEquals(9, clampRequestedPage(9, 10))
    }

    @Test
    fun `out-of-range request is clamped into range`() {
        assertEquals(9, clampRequestedPage(10, 10))
        assertEquals(9, clampRequestedPage(9999, 10))
        assertEquals(0, clampRequestedPage(-1, 10))
        assertEquals(0, clampRequestedPage(-9999, 10))
    }

    @Test
    fun `boundary values are kept`() {
        // 경계값(첫/마지막 페이지)은 클램프되지 않고 그대로 통과해야 한다.
        assertEquals(0, clampRequestedPage(0, 1))
        assertEquals(0, clampRequestedPage(0, 1)) // totalPages - 1 = 0
        assertEquals(1, clampRequestedPage(1, 2))
        assertEquals(0, clampRequestedPage(0, 2))
    }

    @Test
    fun `single page document clamps everything to zero`() {
        assertEquals(0, clampRequestedPage(0, 1))
        assertEquals(0, clampRequestedPage(5, 1))
        assertEquals(0, clampRequestedPage(-3, 1))
    }
}

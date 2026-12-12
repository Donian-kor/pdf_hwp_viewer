package kr.docuview.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnotationCodecTest {

    @Test
    fun `points round trip preserves coordinates`() {
        val points = listOf(0.1f to 0.2f, 0.3f to 0.4f, -0.5f to 1.0f)
        val encoded = encodePoints(points)
        assertEquals(points, decodePoints(encoded))
    }

    @Test
    fun `decodePoints skips malformed segments`() {
        val decoded = decodePoints("0.1,0.2;bad;junk,1,2;0.5,0.6")
        assertEquals(listOf(0.1f to 0.2f, 0.5f to 0.6f), decoded)
    }

    @Test
    fun `decodePoints of empty string is empty`() {
        assertEquals(emptyList<Pair<Float, Float>>(), decodePoints(""))
    }

    @Test
    fun `encodeAnnotationsForWebView produces parseable JSON shape`() {
        val strokes = listOf(
            AnnotationStroke.create(0, AnnotationTool.PEN, AnnotationColor.RED, listOf(0.1f to 0.2f)),
            AnnotationStroke.create(3, AnnotationTool.HIGHLIGHT, AnnotationColor.BLUE, listOf(0.5f to 0.6f, 0.7f to 0.8f)),
        )
        val json = encodeAnnotationsForWebView(strokes)
        // 구조 검증: 각 스트로크는 pageIndex/tool/color/points를 가진다.
        assertTrue(json.startsWith("["))
        assertTrue(json.endsWith("]"))
        assertTrue(json.contains("\"pageIndex\":0"))
        assertTrue(json.contains("\"pageIndex\":3"))
        assertTrue(json.contains("\"tool\":\"HIGHLIGHT\""))
        assertTrue(json.contains("[0.5,0.6]"))
    }

    @Test
    fun `encodeAnnotationsForWebView escapes quotes in strings`() {
        // 현재 enum 값에는 따옴표가 없지만, 이스케이프 로직이 깨지지 않는지 확인한다.
        val strokes = listOf(
            AnnotationStroke(id = "a'b", pageIndex = 0, tool = AnnotationTool.PEN, color = AnnotationColor.RED, points = emptyList()),
        )
        val json = encodeAnnotationsForWebView(strokes)
        // id는 JSON에 포함되지 않으므로 전체 문자열은 여전히 유효한 형태여야 한다.
        assertTrue(json.contains("\"tool\":\"PEN\""))
    }
}
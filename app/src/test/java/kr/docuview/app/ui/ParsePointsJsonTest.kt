package kr.docuview.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ParsePointsJsonTest {

    @Test
    fun `parses standard point array`() {
        val points = parsePointsJson("[[0.1,0.2],[0.3,0.4]]")
        assertEquals(listOf(0.1f to 0.2f, 0.3f to 0.4f), points)
    }

    @Test
    fun `parses negative and scientific notation`() {
        val points = parsePointsJson("[[-0.5,1e-3]]")
        assertEquals(listOf(-0.5f to 0.001f), points)
    }

    @Test
    fun `empty array yields empty list`() {
        assertEquals(emptyList<Pair<Float, Float>>(), parsePointsJson("[]"))
    }

    @Test
    fun `malformed input yields empty list instead of throwing`() {
        assertEquals(emptyList<Pair<Float, Float>>(), parsePointsJson("not json"))
        assertEquals(emptyList<Pair<Float, Float>>(), parsePointsJson("[[0.1]]"))
    }
}
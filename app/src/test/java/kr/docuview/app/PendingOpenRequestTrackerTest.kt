package kr.docuview.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PendingOpenRequestTracker의 요청 ID와 완료 처리 불변식을 검증한다.
 * 같은 값의 재전달·오래된 finish·종료 후 finish·중복 finish·명시적 clear를 다룬다.
 */
class PendingOpenRequestTrackerTest {

    @Test
    fun `same value can be published again with a new id`() {
        val tracker = PendingOpenRequestTracker<String>()
        tracker.publish("doc.pdf")
        val first = tracker.request.value
        tracker.publish("doc.pdf")
        val second = tracker.request.value

        assertEquals(1L, first?.id)
        assertEquals(2L, second?.id)
        assertTrue(second!!.id > first!!.id)
        assertEquals("doc.pdf", second.value)
    }

    @Test
    fun `stale finish does not clear a newer request`() {
        val tracker = PendingOpenRequestTracker<String>()
        tracker.publish("first.pdf")
        val firstId = tracker.request.value!!.id
        tracker.publish("second.pdf")
        val secondId = tracker.request.value!!.id

        tracker.finish(firstId)

        assertEquals(secondId, tracker.request.value?.id)
        assertEquals("second.pdf", tracker.request.value?.value)
    }

    @Test
    fun `finish after clear is a safe no-op`() {
        val tracker = PendingOpenRequestTracker<String>()
        tracker.publish("doc.pdf")
        val id = tracker.request.value!!.id
        tracker.clear()

        tracker.finish(id)

        assertNull(tracker.request.value)
    }

    @Test
    fun `finish is idempotent`() {
        val tracker = PendingOpenRequestTracker<String>()
        tracker.publish("doc.pdf")
        val id = tracker.request.value!!.id

        tracker.finish(id)
        tracker.finish(id)

        assertNull(tracker.request.value)
    }

    @Test
    fun `clear removes current request and later IDs continue increasing`() {
        val tracker = PendingOpenRequestTracker<String>()
        tracker.publish("doc.pdf")
        val firstId = tracker.request.value!!.id

        tracker.clear()
        tracker.publish("next.pdf")

        assertTrue(tracker.request.value!!.id > firstId)
        assertEquals("next.pdf", tracker.request.value?.value)
    }
}
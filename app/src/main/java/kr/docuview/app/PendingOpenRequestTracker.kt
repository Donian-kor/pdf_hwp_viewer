package kr.docuview.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A single request to open a document.
 * [value] is kept only until the associated effect is handled.
 */
internal data class PendingOpenRequest<T>(
    val id: Long,
    val value: T,
)

/**
 * Owns the current external open request.
 *
 * IDs are monotonically increasing. Publishing the same value again creates a
 * new request, so the same document can intentionally be opened again.
 * `finish` is ID-checked and atomic, so a stale effect completion cannot
 * clear a newer request. `finish` is also idempotent.
 */
internal class PendingOpenRequestTracker<T> {
    private val mutableRequest = MutableStateFlow<PendingOpenRequest<T>?>(null)
    val request: StateFlow<PendingOpenRequest<T>?> = mutableRequest.asStateFlow()

    private val lock = Any()
    private var nextId = 0L

    fun publish(value: T) {
        val id = synchronized(lock) {
            nextId += 1
            nextId
        }
        mutableRequest.value = PendingOpenRequest(id, value)
    }

    fun finish(id: Long) {
        mutableRequest.update { current ->
            if (current?.id == id) null else current
        }
    }

    fun clear() {
        mutableRequest.value = null
    }
}
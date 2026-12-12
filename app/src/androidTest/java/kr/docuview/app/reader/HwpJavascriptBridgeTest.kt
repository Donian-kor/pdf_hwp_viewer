package kr.docuview.app.reader

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * HwpJavascriptBridge의 콜백 마샬링 검증. 브리지는 JS 스레드에서 호출되지만
 * 콜백은 반드시 메인 스레드로 전달돼야 하며, 인자 보정(음수, 길이 제한)도 여기서 수행된다.
 * 실제 WebView 연동은 수동 시나리오로 유지하고, 여기서는 브리지 계약만 잠근다.
 */
@RunWith(AndroidJUnit4::class)
class HwpJavascriptBridgeTest {

    private val mainThreadName = "main"

    @Test
    fun onDocumentLoaded_deliversCallbackOnMainThread() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val latch = CountDownLatch(1)
        var receivedCount = -1
        var onMainThread = false

        val bridge = HwpJavascriptBridge(
            onLoadedCallback = { count ->
                receivedCount = count
                onMainThread = android.os.Looper.getMainLooper() == android.os.Looper.myLooper()
                latch.countDown()
            },
            onPageChangedCallback = { _, _ -> },
            onErrorCallback = { },
            onStrokeCallback = { _, _, _, _ -> },
            onSharedImageCallback = { },
            onSharedPageBatchDoneCallback = { },
        )
        bridge.onDocumentLoaded(7)

        assertTrue("콜백이 5초 안에 도달하지 않았다", latch.await(5, TimeUnit.SECONDS))
        assertEquals(7, receivedCount)
        assertTrue("콜백이 메인 스레드에 도달하지 않았다", onMainThread)
        instrumentation.waitForIdleSync()
    }

    @Test
    fun onPageChanged_coercesNegativeArgumentsToZero() {
        val latch = CountDownLatch(1)
        var receivedPage = -100
        var receivedCount = -100

        val bridge = HwpJavascriptBridge(
            onLoadedCallback = { },
            onPageChangedCallback = { page, count ->
                receivedPage = page
                receivedCount = count
                latch.countDown()
            },
            onErrorCallback = { },
            onStrokeCallback = { _, _, _, _ -> },
            onSharedImageCallback = { },
            onSharedPageBatchDoneCallback = { },
        )
        bridge.onPageChanged(-3, -1)

        assertTrue("콜백이 5초 안에 도달하지 않았다", latch.await(5, TimeUnit.SECONDS))
        assertEquals(0, receivedPage)
        assertEquals(0, receivedCount)
    }

    @Test
    fun onError_truncatesTo500Characters() {
        val latch = CountDownLatch(1)
        var receivedMessage = ""

        val bridge = HwpJavascriptBridge(
            onLoadedCallback = { },
            onPageChangedCallback = { _, _ -> },
            onErrorCallback = { message ->
                receivedMessage = message
                latch.countDown()
            },
            onStrokeCallback = { _, _, _, _ -> },
            onSharedImageCallback = { },
            onSharedPageBatchDoneCallback = { },
        )
        val longMessage = "x".repeat(1200)
        bridge.onError(longMessage)

        assertTrue("콜백이 5초 안에 도달하지 않았다", latch.await(5, TimeUnit.SECONDS))
        assertEquals(500, receivedMessage.length)
    }

    @Test
    fun onSharedPageBatchDone_forwardsSentCount() {
        val latch = CountDownLatch(1)
        var receivedSentCount = -1

        val bridge = HwpJavascriptBridge(
            onLoadedCallback = { },
            onPageChangedCallback = { _, _ -> },
            onErrorCallback = { },
            onStrokeCallback = { _, _, _, _ -> },
            onSharedImageCallback = { },
            onSharedPageBatchDoneCallback = { sentCount ->
                receivedSentCount = sentCount
                latch.countDown()
            },
        )
        bridge.onSharedPageBatchDone(4)

        assertTrue("콜백이 5초 안에 도달하지 않았다", latch.await(5, TimeUnit.SECONDS))
        assertEquals(4, receivedSentCount)
    }

    @Test
    fun callbacks_neverArriveOnCallingThread() {
        // 브리지는 백그라운드 스레드에서 호출돼도 콜백을 메인으로 보내야 한다.
        val latch = CountDownLatch(1)
        var arrivedThreadName = ""

        val bridge = HwpJavascriptBridge(
            onLoadedCallback = { arrivedThreadName = Thread.currentThread().name; latch.countDown() },
            onPageChangedCallback = { _, _ -> },
            onErrorCallback = { },
            onStrokeCallback = { _, _, _, _ -> },
            onSharedImageCallback = { },
            onSharedPageBatchDoneCallback = { },
        )

        val worker = Thread { bridge.onDocumentLoaded(1) }
        worker.start()
        worker.join(2000)

        assertTrue("콜백이 5초 안에 도달하지 않았다", latch.await(5, TimeUnit.SECONDS))
        assertEquals(mainThreadName, arrivedThreadName)
    }
}

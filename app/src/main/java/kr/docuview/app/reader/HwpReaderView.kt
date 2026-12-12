package kr.docuview.app.reader

import android.annotation.SuppressLint
import android.content.Context
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.URLDecoder
import org.json.JSONObject

@Composable
fun HwpReaderView(
    filePath: String,
    documentId: String,
    initialPage: Int,
    requestedPage: Int,
    onPageChanged: (Int, Int) -> Unit,
    onPageCount: (Int) -> Unit,
    modifier: Modifier = Modifier,
    annotationEnabled: Boolean = false,
    annotationTool: String = "PEN",
    annotationColorHex: String = "#FF3B30",
    annotationsJson: String = "[]",
    onStroke: (pageIndex: Int, tool: String, colorHex: String, pointsJson: String) -> Unit = { _, _, _, _ -> },
    currentPageForUndo: Int = 0,
    undoRequest: Int = 0,
    clearRequest: Int = 0,
    shareRequest: Int = 0,
    sharePages: List<Int> = emptyList(),
    onSharedImages: (List<ByteArray>) -> Unit = {},
) {
    var webView by remember(documentId) { mutableStateOf<WebView?>(null) }
    var loaded by remember(documentId) { mutableStateOf(false) }
    var renderError by remember(documentId) { mutableStateOf<String?>(null) }
    // Tracks only pages the app explicitly asked the viewer to jump to. User scrolling
    // must not update this, otherwise the viewer would fight the user's scroll.
    var lastRequestedPage by remember(documentId) { mutableIntStateOf(initialPage.coerceAtLeast(0)) }
    var totalPages by remember(documentId) { mutableIntStateOf(0) }
    // Accumulates per-page PNGs while a multi-page share batch is running.
    val pendingShareImages = remember(documentId) { mutableStateListOf<ByteArray>() }
    val mainHandler = remember(documentId) { android.os.Handler(android.os.Looper.getMainLooper()) }
    val currentOnSharedImages by rememberUpdatedState(onSharedImages)
    fun flushPendingShare() {
        val collected = pendingShareImages.toList()
        pendingShareImages.clear()
        if (collected.isNotEmpty()) currentOnSharedImages(collected)
    }
    val flushRunnable = remember(documentId) {
        object : Runnable {
            override fun run() = flushPendingShare()
        }
    }

    val bridge = remember(documentId) {
        HwpJavascriptBridge(
            onLoadedCallback = { count ->
                loaded = true
                totalPages = count
                onPageCount(count)
            },
            onPageChangedCallback = { page, count ->
                if (count > 0) totalPages = count
                onPageChanged(page, count.coerceAtLeast(0))
            },
            onErrorCallback = { message -> renderError = message },
            onStrokeCallback = onStroke,
            onSharedImageCallback = { data ->
                // One PNG per call; flush shortly after the last page arrives.
                if (data.isNotBlank()) {
                    runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull()?.let { bytes ->
                        pendingShareImages.add(bytes)
                        mainHandler.removeCallbacks(flushRunnable)
                        if (pendingShareImages.size >= MAX_PENDING_SHARE_IMAGES) {
                            // 상한 도달: 지금까지 받은 것을 먼저 내보내 힙 피크를 제한한다.
                            // 이후 페이지는 다시 누적되고 도신이 오면 남은 것을 확정 플러시한다.
                            flushPendingShare()
                        } else {
                            mainHandler.postDelayed(flushRunnable, 1200L)
                        }
                    }
                }
            },
            onSharedPageBatchDoneCallback = {
                mainHandler.removeCallbacks(flushRunnable)
                mainHandler.post(flushRunnable)
            },
        )
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { viewContext ->
            createHwpWebView(
                context = viewContext,
                file = File(filePath),
                documentId = documentId,
                initialPage = initialPage,
                bridge = bridge,
            ).also { view ->
                // Annotations are re-applied once the page script reports it is loaded
                // (window.loadAnnotations does not exist yet at this point).
                webView = view
            }
        },
        update = { view ->
            if (loaded) {
                view.evaluateJavascript(
                    "window.setAnnotationState($annotationEnabled, ${JSONObject.quote(annotationTool)}, ${JSONObject.quote(annotationColorHex)});",
                    null,
                )
                val safeRequestedPage = clampRequestedPage(requestedPage, totalPages)
                if (safeRequestedPage != lastRequestedPage) {
                    lastRequestedPage = safeRequestedPage
                    view.evaluateJavascript("window.scrollToPage(${safeRequestedPage})", null)
                }
            }
        },
    )

    // Undo / clear must fire once per request, not on every recomposition.
    LaunchedEffect(undoRequest, loaded) {
        val view = webView
        if (view != null && loaded && undoRequest > 0) {
            view.evaluateJavascript("window.undoLastAnnotation($currentPageForUndo);", null)
        }
    }

    LaunchedEffect(clearRequest, loaded) {
        val view = webView
        if (view != null && loaded && clearRequest > 0) {
            view.evaluateJavascript("window.clearAllAnnotations();", null)
        }
    }

    LaunchedEffect(shareRequest, sharePages, loaded) {
        val view = webView
        if (view != null && loaded && shareRequest > 0) {
            pendingShareImages.clear()
            // 현재 페이지 + 주석 페이지 목록을 그대로 전달한다. 빈 배열이면 웹뷰가
            // 주석 있는 페이지만 선택하므로, 주석 없는 현재 페이지가 누락된다.
            val pagesJson = sharePages.joinToString(",", prefix = "[", postfix = "]")
            view.evaluateJavascript("window.requestSharedPages($pagesJson);", null)
        }
    }

    LaunchedEffect(webView, loaded) {
        val view = webView
        if (view != null && loaded) {
            view.evaluateJavascript("window.__docuviewPageSync = true;", null)
            view.evaluateJavascript(
                "window.setAnnotationState($annotationEnabled, ${JSONObject.quote(annotationTool)}, ${JSONObject.quote(annotationColorHex)});",
                null,
            )
            // Restore saved annotations now that the viewer script is ready.
            // JSONObject.quote handles quotes, backslashes and line breaks safely.
            view.evaluateJavascript("window.loadAnnotations(${JSONObject.quote(annotationsJson)});", null)
        }
    }

    LaunchedEffect(annotationsJson) {
        val view = webView
        if (view != null && loaded) {
            view.evaluateJavascript("window.loadAnnotations(${JSONObject.quote(annotationsJson)});", null)
        }
    }

    DisposableEffect(documentId) {
        onDispose {
            webView?.apply {
                stopLoading()
                removeJavascriptInterface("AndroidBridge")
                loadUrl("about:blank")
                clearHistory()
                destroy()
            }
            webView = null
        }
    }

    if (renderError != null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("한글 문서를 열 수 없습니다.\n$renderError", color = MaterialTheme.colorScheme.error)
        }
    } else if (!loaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createHwpWebView(
    context: Context,
    file: File,
    documentId: String,
    initialPage: Int,
    bridge: HwpJavascriptBridge,
): WebView {
    return WebView(context).apply {
        setBackgroundColor(android.graphics.Color.rgb(233, 235, 240))
        isNestedScrollingEnabled = true
        setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
        overScrollMode = android.view.View.OVER_SCROLL_NEVER
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            safeBrowsingEnabled = true
            // Text-only layouts avoid repeated expensive reflow while pages attach.
            layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
            cacheMode = WebSettings.LOAD_NO_CACHE
            loadsImagesAutomatically = true
            blockNetworkLoads = true
        }
        addJavascriptInterface(bridge, "AndroidBridge")
        webViewClient = LocalHwpWebViewClient(context.applicationContext, file)
        val html = context.assets.open("hwpviewer/index.html").bufferedReader().use { it.readText() }
        val baseUrl = "$LOCAL_ORIGIN/?documentId=$documentId&page=$initialPage"
        loadDataWithBaseURL(baseUrl, html, "text/html", "UTF-8", null)
    }
}

/**
 * WebView와 Kotlin 간 JS 브리지. JS 스레드에서 호출되지만 모든 콜백을 메인
 * 스레드로 마샬링한다. instrumented 테스트에서 계약을 검증하므로 internal로 공개한다.
 */
internal class HwpJavascriptBridge(
    // Callback properties use a distinct "Callback" suffix so they never shadow the
    // @JavascriptInterface methods below (which would cause self-recursion).
    private val onLoadedCallback: (Int) -> Unit,
    private val onPageChangedCallback: (Int, Int) -> Unit,
    private val onErrorCallback: (String) -> Unit,
    private val onStrokeCallback: (Int, String, String, String) -> Unit,
    private val onSharedImageCallback: (String) -> Unit,
    private val onSharedPageBatchDoneCallback: (Int) -> Unit,
) {
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    @JavascriptInterface
    fun onDocumentLoaded(pageCount: Int) {
        mainHandler.post { onLoadedCallback(pageCount.coerceAtLeast(0)) }
    }

    @JavascriptInterface
    fun onError(message: String) {
        mainHandler.post { onErrorCallback(message.take(500)) }
    }

    @JavascriptInterface
    fun onPageChanged(pageIndex: Int, pageCount: Int) {
        mainHandler.post {
            onPageChangedCallback(pageIndex.coerceAtLeast(0), pageCount.coerceAtLeast(0))
        }
    }

    @JavascriptInterface
    fun onStroke(pageIndex: Int, tool: String, color: String, pointsJson: String) {
        mainHandler.post {
            onStrokeCallback(pageIndex.coerceAtLeast(0), tool, color, pointsJson)
        }
    }

    @JavascriptInterface
    fun onSharedPage(base64Png: String) {
        mainHandler.post { onSharedImageCallback(base64Png) }
    }

    /** Called once after every page of a share batch has been sent. */
    @JavascriptInterface
    fun onSharedPageBatchDone(sentCount: Int) {
        mainHandler.post { onSharedPageBatchDoneCallback(sentCount) }
    }
}

/** Serves only bundled viewer assets and the one selected file; all other requests are denied. */
private class LocalHwpWebViewClient(
    private val context: Context,
    private val documentFile: File,
) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse {
        val uri = request?.url ?: return forbiddenResponse()
        if (uri.scheme != "https" || uri.host != LOCAL_HOST) return forbiddenResponse()

        val path = URLDecoder.decode(uri.encodedPath ?: "/", Charsets.UTF_8.name())
        return when {
            path == "/document" && request.method.equals("GET", ignoreCase = true) -> {
                if (!documentFile.isFile) notFoundResponse() else response(
                    mimeType = "application/octet-stream",
                    stream = FileInputStream(documentFile),
                )
            }
            path.startsWith("/assets/") || path == "/rhwp_bg.wasm" -> {
                val relative = path.removePrefix("/")
                runCatching {
                    val stream = context.assets.open("hwpviewer/$relative")
                    response(mimeTypeFor(path), stream)
                }.getOrElse { notFoundResponse() }
            }
            else -> notFoundResponse()
        }
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

    private fun response(mimeType: String, stream: InputStream): WebResourceResponse =
        WebResourceResponse(
            mimeType,
            if (mimeType.startsWith("text/") || mimeType == "image/svg+xml") "UTF-8" else null,
            200,
            "OK",
            mapOf(
                "Access-Control-Allow-Origin" to LOCAL_ORIGIN,
                "X-Content-Type-Options" to "nosniff",
                "Cache-Control" to "no-store",
            ),
            stream,
        )

    private fun forbiddenResponse() = WebResourceResponse(
        "text/plain", "UTF-8", 403, "Forbidden", emptyMap(),
        ByteArrayInputStream("Blocked".toByteArray()),
    )

    private fun notFoundResponse() = WebResourceResponse(
        "text/plain", "UTF-8", 404, "Not Found", emptyMap(),
        ByteArrayInputStream("Not found".toByteArray()),
    )

    private fun mimeTypeFor(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "js" -> "text/javascript"
        "css" -> "text/css"
        "wasm" -> "application/wasm"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "woff", "woff2" -> "font/woff2"
        else -> "application/octet-stream"
    }
}

private const val LOCAL_HOST = "docviewer.local"
private const val LOCAL_ORIGIN = "https://$LOCAL_HOST"

/**
 * 공유 배치에서 한 번에 메모리에 쌓을 수 있는 PNG 최대 장수. 페이지당 PNG가
 * 수백 KB~1MB 수준이므로 12장이면 최대 약 12MB 피크다. 초과분은 폐기하지 않고
 * 즉시 중간 플러시해 다음 배치로 이어지므로 데이터 유실은 없다(공유 시트가
 * 배치당 1회 더 뜨는 트레이드오프).
 */
private const val MAX_PENDING_SHARE_IMAGES = 12

/**
 * 사용자가 요청한 페이지를 뷰어가 이동 가능한 범위로 클램프한다.
 * 총 페이지 수를 아직 받지 못했으면(totalPages == 0) 음수만 막고, 받았으면
 * [0, totalPages - 1] 범위로 강제한다. 웹뷰 scrollToPage에 전달되는 값의 유일한 출입구다.
 */
internal fun clampRequestedPage(requestedPage: Int, totalPages: Int): Int =
    if (totalPages > 0) requestedPage.coerceIn(0, totalPages - 1) else requestedPage.coerceAtLeast(0)
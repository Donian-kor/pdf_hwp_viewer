package kr.docuview.app.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kr.docuview.app.data.AnnotationColor
import kr.docuview.app.data.AnnotationStroke
import kr.docuview.app.data.AnnotationTool
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PdfReaderView(
    filePath: String,
    initialPage: Int,
    requestedPage: Int,
    onPageChanged: (Int) -> Unit,
    onPageCount: (Int) -> Unit,
    modifier: Modifier = Modifier,
    annotationsByPage: Map<Int, List<AnnotationStroke>> = emptyMap(),
    annotationTool: AnnotationTool = AnnotationTool.NONE,
    annotationColor: AnnotationColor = AnnotationColor.RED,
    annotationEnabled: Boolean = false,
    onStrokeComplete: (AnnotationStroke) -> Unit = {},
    sessionRef: (PdfSession?) -> Unit = {},
) {
    var session by remember(filePath) { mutableStateOf<PdfSession?>(null) }
    var error by remember(filePath) { mutableStateOf<String?>(null) }

    LaunchedEffect(filePath) {
        try {
            session = withContext(Dispatchers.IO) { PdfSession(File(filePath)) }
            session?.let { onPageCount(it.pageCount) }
        } catch (exception: Exception) {
            error = exception.message ?: "PDF 문서를 열 수 없습니다."
        }
    }

    val closeScope = remember(filePath) { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    DisposableEffect(session) {
        sessionRef(session)
        val activeSession = session
        onDispose {
            sessionRef(null)
            activeSession?.let { closing ->
                closeScope.launch { runCatching { closing.close() } }
            }
        }
    }

    when {
        error != null -> ReaderMessage(error!!, modifier)
        session == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        else -> PdfPages(
            session = session!!,
            initialPage = initialPage,
            requestedPage = requestedPage,
            onPageChanged = onPageChanged,
            modifier = modifier,
            annotationsByPage = annotationsByPage,
            annotationTool = annotationTool,
            annotationColor = annotationColor,
            annotationEnabled = annotationEnabled,
            onStrokeComplete = onStrokeComplete,
        )
    }
}

@Composable
private fun PdfPages(
    session: PdfSession,
    initialPage: Int,
    requestedPage: Int,
    onPageChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    annotationsByPage: Map<Int, List<AnnotationStroke>>,
    annotationTool: AnnotationTool,
    annotationColor: AnnotationColor,
    annotationEnabled: Boolean,
    onStrokeComplete: (AnnotationStroke) -> Unit,
) {
    val listState = rememberLazyListState()
    val pageCount = session.pageCount

    LaunchedEffect(pageCount, initialPage) {
        if (pageCount > 0) listState.scrollToItem(initialPage.coerceIn(0, pageCount - 1))
    }
    LaunchedEffect(requestedPage, pageCount) {
        if (pageCount > 0 && requestedPage in 0 until pageCount &&
            requestedPage != listState.firstVisibleItemIndex
        ) {
            listState.scrollToItem(requestedPage)
        }
    }
    LaunchedEffect(listState, pageCount) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                val centerItem = visibleItems.minByOrNull { item ->
                    val itemCenter = item.offset + item.size / 2
                    kotlin.math.abs(itemCenter - viewportCenter)
                }
                centerItem?.index ?: listState.firstVisibleItemIndex
            }
        }
            .distinctUntilChanged()
            .collect { page -> if (pageCount > 0) onPageChanged(page.coerceIn(0, pageCount - 1)) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.roundToPx() }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().background(Color(0xFFE9EBF0)),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(count = pageCount, key = { it }) { pageIndex ->
                PdfPage(
                    session = session,
                    pageIndex = pageIndex,
                    targetWidthPx = widthPx,
                    strokes = annotationsByPage[pageIndex].orEmpty(),
                    annotationTool = annotationTool,
                    annotationColor = annotationColor,
                    annotationEnabled = annotationEnabled,
                    onStrokeComplete = onStrokeComplete,
                )
            }
        }
    }
}

@Composable
private fun PdfPage(
    session: PdfSession,
    pageIndex: Int,
    targetWidthPx: Int,
    strokes: List<AnnotationStroke>,
    annotationTool: AnnotationTool,
    annotationColor: AnnotationColor,
    annotationEnabled: Boolean,
    onStrokeComplete: (AnnotationStroke) -> Unit,
) {
    var bitmap by remember(session, pageIndex, targetWidthPx) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var zoom by remember(session, pageIndex) { mutableFloatStateOf(1f) }
    var initialDistance by remember(session, pageIndex) { mutableFloatStateOf(0f) }
    var initialZoom by remember(session, pageIndex) { mutableFloatStateOf(1f) }
    var isPinching by remember(session, pageIndex) { mutableStateOf(false) }
    var renderError by remember(session, pageIndex, targetWidthPx) { mutableStateOf<String?>(null) }

    LaunchedEffect(session, pageIndex, targetWidthPx) {
        try {
            bitmap = withContext(Dispatchers.IO) { session.renderPage(pageIndex, targetWidthPx) }
        } catch (_: OutOfMemoryError) {
            renderError = "메모리가 부족해 이 페이지를 표시할 수 없습니다."
        } catch (error: Exception) {
            renderError = error.message ?: "페이지를 표시할 수 없습니다."
        }
    }
    DisposableEffect(bitmap) {
        val image = bitmap
        onDispose { image?.let { if (!it.isRecycled) it.recycle() } }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image == null) {
            Box(
                modifier = Modifier.fillMaxWidth().height(620.dp).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (renderError != null) {
                    Text(renderError!!, color = MaterialTheme.colorScheme.error)
                } else {
                    CircularProgressIndicator()
                }
            }
        } else {
            val density = LocalDensity.current
            val imageWidth = (image.width / density.density).dp
            val imageHeight = (image.height / density.density).dp
            val scrollState = rememberScrollState()

            LaunchedEffect(image, zoom) {
                if (zoom <= 1f && scrollState.value != 0) {
                    scrollState.scrollTo(0)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // While annotating, disable horizontal panning so drags reach the
                    // annotation canvas instead of being consumed by the scroller.
                    .horizontalScroll(scrollState, enabled = zoom > 1f && !annotationEnabled),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = Modifier
                        .width(imageWidth * zoom)
                        .height(imageHeight * zoom),
                ) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = "PDF ${pageIndex + 1}페이지",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(pageIndex, annotationEnabled) {
                                if (annotationEnabled) return@pointerInput
                                detectTapGestures(onDoubleTap = {
                                    zoom = if (zoom > 1f) 1f else 2f
                                })
                            }
                            .pointerInput(pageIndex, annotationEnabled) {
                                if (annotationEnabled) return@pointerInput
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val changes = event.changes
                                        if (changes.size >= 2) {
                                            val d = changes[0].position - changes[1].position
                                            val dist = hypot(d.x, d.y)
                                            if (!isPinching) {
                                                isPinching = true
                                                initialDistance = dist
                                                initialZoom = zoom
                                            } else if (initialDistance > 0f) {
                                                zoom = (initialZoom * (dist / initialDistance)).coerceIn(1f, 4f)
                                            }
                                            changes.forEach { it.consume() }
                                        } else if (isPinching) {
                                            isPinching = false
                                            initialDistance = 0f
                                        }
                                    }
                                }
                            },
                    )
                    PdfAnnotationCanvas(
                        strokes = strokes,
                        tool = annotationTool,
                        annotationColor = annotationColor,
                        enabled = annotationEnabled,
                        modifier = Modifier.fillMaxSize(),
                        onStrokeComplete = { stroke ->
                            onStrokeComplete(stroke.copy(pageIndex = pageIndex))
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ReaderMessage(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = MaterialTheme.colorScheme.error)
    }
}

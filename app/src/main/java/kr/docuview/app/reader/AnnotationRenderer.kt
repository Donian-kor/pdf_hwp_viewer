package kr.docuview.app.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kr.docuview.app.data.AnnotationStroke
import kr.docuview.app.data.AnnotationTool

object AnnotationRenderer {
    fun renderSharedPage(base: Bitmap, strokes: List<AnnotationStroke>): Bitmap {
        val output = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val w = output.width.toFloat()
        val h = output.height.toFloat()

        // 하이라이트 레이어를 페이지당 1개만 재사용한다.
        // 여러 주석이 있어도 GC 압력을 줄이기 위해 매번 새 비트맵을 만들지 않는다.
        var highlightLayer: Bitmap? = null
        var highlightCanvas: Canvas? = null

        strokes.forEach { stroke ->
            val points = stroke.points.map { it.first * w to it.second * h }
            when (stroke.tool) {
                AnnotationTool.PEN -> {
                    if (points.isEmpty()) return@forEach
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.color.argb
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = 8f
                    }
                    if (points.size == 1) {
                        canvas.drawCircle(points[0].first, points[0].second, 4f, paint)
                    } else {
                        for (i in 1 until points.size) {
                            canvas.drawLine(points[i - 1].first, points[i - 1].second, points[i].first, points[i].second, paint)
                        }
                    }
                }
                AnnotationTool.HIGHLIGHT -> {
                    if (points.isEmpty()) return@forEach
                    // 레이어를 재사용하거나 필요 시 생성한다.
                    val layer = highlightLayer
                    if (layer == null || layer.isRecycled) {
                        val newLayer = Bitmap.createBitmap(output.width, output.height, Bitmap.Config.ARGB_8888)
                        highlightLayer = newLayer
                        highlightCanvas = Canvas(newLayer)
                    }
                    val layerCanvas = highlightCanvas!!
                    // 이전 주석의 흔적을 지운다 (단일 인자 오버로드는 SRC처럼 덮어쓴다).
                    layerCanvas.drawColor(android.graphics.Color.TRANSPARENT)

                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.color.argb
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = 40f
                    }
                    val path = Path()
                    path.moveTo(points[0].first, points[0].second)
                    for (i in 1 until points.size) {
                        path.lineTo(points[i].first, points[i].second)
                    }
                    layerCanvas.drawPath(path, paint)

                    val alphaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        alpha = (0.35f * 255).toInt()
                    }
                    // 로컬 val로 고정하면 이후 호출에서 레이어가 바뀌거나 리사이클돼도
                    // 같은 비트맵을 한 세트로 쓴다. 컴파일러가 위 분기로 non-null을 보장한다.
                    val layerToDraw = highlightLayer
                    canvas.drawBitmap(layerToDraw, 0f, 0f, alphaPaint)
                }
                AnnotationTool.NONE -> Unit
            }
        }

        highlightLayer?.recycle()
        return output
    }
}

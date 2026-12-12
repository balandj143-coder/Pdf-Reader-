package com.example.studio.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object BoardExporter {

    fun drawBoardBackground(canvas: Canvas, width: Int, height: Int, mode: BoardMode) {
        val bgColor = when (mode) {
            BoardMode.WHITEBOARD, BoardMode.BLANK -> Color.WHITE
            BoardMode.BLACKBOARD -> Color.parseColor("#14352B")
            BoardMode.RULED -> Color.parseColor("#FFFDF7")
        }
        canvas.drawColor(bgColor)

        if (mode == BoardMode.RULED) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 2f
            }
            val step = (height / 18f).coerceAtLeast(40f)
            var y = step * 2
            while (y < height - step) {
                canvas.drawLine(40f, y, width - 40f, y, linePaint)
                y += step
            }
            val marginPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FCA5A5")
                strokeWidth = 3f
            }
            canvas.drawLine(width * 0.1f, 0f, width * 0.1f, height.toFloat(), marginPaint)
        }
    }

    fun renderStrokesToAndroidCanvas(canvas: Canvas, width: Float, height: Float, strokes: List<DrawStroke>) {
        val minDim = min(width, height).coerceAtLeast(1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        strokes.forEach { stroke ->
            val strokePx = (stroke.strokeWidthRatio * minDim).coerceAtLeast(2f)
            val isHighlight = stroke.tool == DrawingTool.HIGHLIGHTER || stroke.penType == PenType.HIGHLIGHTER
            val baseColor = stroke.colorArgb.toInt()
            val alphaColor = if (isHighlight) {
                Color.argb(92, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
            } else baseColor

            paint.color = alphaColor
            paint.strokeWidth = strokePx
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = if (isHighlight || stroke.penType == PenType.MARKER) Paint.Cap.SQUARE else Paint.Cap.ROUND

            when (stroke.tool) {
                DrawingTool.PEN, DrawingTool.HIGHLIGHTER -> {
                    paint.style = Paint.Style.STROKE
                    if (stroke.points.size == 1) {
                        paint.style = Paint.Style.FILL
                        val p = stroke.points.first()
                        canvas.drawCircle(p.x * width, p.y * height, strokePx / 2f, paint)
                    } else if (stroke.points.size > 1) {
                        val path = Path()
                        val first = stroke.points.first()
                        path.moveTo(first.x * width, first.y * height)
                        for (i in 1 until stroke.points.size) {
                            val prev = stroke.points[i - 1]
                            val curr = stroke.points[i]
                            val midX = ((prev.x + curr.x) / 2f) * width
                            val midY = ((prev.y + curr.y) / 2f) * height
                            path.quadTo(prev.x * width, prev.y * height, midX, midY)
                        }
                        val last = stroke.points.last()
                        path.lineTo(last.x * width, last.y * height)
                        canvas.drawPath(path, paint)
                    }
                }
                DrawingTool.UNDERLINE, DrawingTool.LINE -> {
                    val s = stroke.start ?: return@forEach
                    val e = stroke.end ?: return@forEach
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(s.x * width, s.y * height, e.x * width, e.y * height, paint)
                }
                DrawingTool.ARROW -> {
                    val s = stroke.start ?: return@forEach
                    val e = stroke.end ?: return@forEach
                    paint.style = Paint.Style.STROKE
                    val sx = s.x * width
                    val sy = s.y * height
                    val ex = e.x * width
                    val ey = e.y * height
                    canvas.drawLine(sx, sy, ex, ey, paint)
                    val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                    val headLen = max(strokePx * 3.8f, minDim * 0.025f)
                    val a1 = angle - Math.toRadians(28.0)
                    val a2 = angle + Math.toRadians(28.0)
                    canvas.drawLine(ex, ey, (ex - headLen * cos(a1)).toFloat(), (ey - headLen * sin(a1)).toFloat(), paint)
                    canvas.drawLine(ex, ey, (ex - headLen * cos(a2)).toFloat(), (ey - headLen * sin(a2)).toFloat(), paint)
                }
                DrawingTool.RECTANGLE -> {
                    val s = stroke.start ?: return@forEach
                    val e = stroke.end ?: return@forEach
                    paint.style = Paint.Style.STROKE
                    canvas.drawRect(
                        min(s.x, e.x) * width,
                        min(s.y, e.y) * height,
                        max(s.x, e.x) * width,
                        max(s.y, e.y) * height,
                        paint
                    )
                }
                DrawingTool.CIRCLE -> {
                    val s = stroke.start ?: return@forEach
                    val e = stroke.end ?: return@forEach
                    paint.style = Paint.Style.STROKE
                    canvas.drawOval(
                        RectF(
                            min(s.x, e.x) * width,
                            min(s.y, e.y) * height,
                            max(s.x, e.x) * width,
                            max(s.y, e.y) * height
                        ),
                        paint
                    )
                }
                DrawingTool.TEXT -> {
                    val s = stroke.start ?: return@forEach
                    val txt = stroke.text ?: return@forEach
                    paint.style = Paint.Style.FILL
                    paint.textSize = stroke.textSizeRatio * minDim
                    paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    canvas.drawText(txt, s.x * width, s.y * height, paint)
                }
                DrawingTool.ERASER -> Unit
            }
        }
    }

    suspend fun exportBoardToPng(
        slide: BoardSlide,
        mode: BoardMode,
        watermark: String,
        outputFile: File,
        width: Int = 1920,
        height: Int = 1080
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawBoardBackground(canvas, width, height, mode)
            renderStrokesToAndroidCanvas(canvas, width.toFloat(), height.toFloat(), slide.strokes)
            drawWatermark(canvas, width, height, watermark, mode == BoardMode.BLACKBOARD)
            outputFile.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
            true
        }.getOrDefault(false)
    }

    suspend fun exportBoardToPdf(
        slides: List<BoardSlide>,
        mode: BoardMode,
        watermark: String,
        outputFile: File,
        pageWidth: Int = 1280,
        pageHeight: Int = 720
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val pdfDoc = PdfDocument()
            slides.forEachIndexed { idx, slide ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                val page = pdfDoc.startPage(pageInfo)
                drawBoardBackground(page.canvas, pageWidth, pageHeight, mode)
                renderStrokesToAndroidCanvas(page.canvas, pageWidth.toFloat(), pageHeight.toFloat(), slide.strokes)
                drawWatermark(page.canvas, pageWidth, pageHeight, watermark, mode == BoardMode.BLACKBOARD)
                pdfDoc.finishPage(page)
            }
            outputFile.outputStream().use { out ->
                pdfDoc.writeTo(out)
            }
            pdfDoc.close()
            true
        }.getOrDefault(false)
    }

    fun drawWatermark(canvas: Canvas, width: Int, height: Int, watermark: String, isDarkBg: Boolean) {
        if (watermark.isBlank()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkBg) Color.argb(115, 255, 255, 255) else Color.argb(115, 11, 37, 69)
            textSize = min(width, height) * 0.026f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(watermark, width - 28f, height - 24f, paint)
    }
}

package com.example.studio.drawing

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class EphemeralLaserStroke(
    val id: String,
    val points: List<NormalizedPoint>,
    val colorArgb: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Composable
fun StudioDrawingCanvas(
    strokes: List<DrawStroke>,
    activeTool: DrawingTool,
    activePenType: PenType,
    activeColor: Color,
    strokeWidthDp: Float,
    isDrawingEnabled: Boolean,
    onStrokeAdded: (DrawStroke) -> Unit,
    onStrokeErased: (String) -> Unit,
    onTextTap: (NormalizedPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    var liveFreehandPoints by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    var liveShapeStart by remember { mutableStateOf<NormalizedPoint?>(null) }
    var liveShapeEnd by remember { mutableStateOf<NormalizedPoint?>(null) }
    val laserStrokes = remember { mutableStateListOf<EphemeralLaserStroke>() }

    LaunchedEffect(laserStrokes.size) {
        if (laserStrokes.isNotEmpty()) {
            while (laserStrokes.isNotEmpty()) {
                delay(150L)
                val now = System.currentTimeMillis()
                laserStrokes.removeAll { now - it.createdAt > 1800L }
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (isDrawingEnabled) {
                    Modifier.pointerInput(
                        activeTool,
                        activePenType,
                        activeColor,
                        strokeWidthDp,
                        strokes
                    ) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (size.width <= 0 || size.height <= 0) return@awaitEachGesture
                            val minDim = min(size.width, size.height).toFloat().coerceAtLeast(1f)
                            val widthRatio = (strokeWidthDp * density) / minDim
                            val startNorm = NormalizedPoint(
                                (down.position.x / size.width).coerceIn(0f, 1f),
                                (down.position.y / size.height).coerceIn(0f, 1f)
                            )

                            if (activeTool == DrawingTool.TEXT) {
                                down.consume()
                                onTextTap(startNorm)
                                return@awaitEachGesture
                            }

                            if (activeTool == DrawingTool.ERASER) {
                                down.consume()
                                findHitStrokeId(startNorm, strokes)?.let(onStrokeErased)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                    val pt = NormalizedPoint(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                    findHitStrokeId(pt, strokes)?.let(onStrokeErased)
                                }
                                return@awaitEachGesture
                            }

                            val isShape = activeTool in setOf(
                                DrawingTool.LINE,
                                DrawingTool.ARROW,
                                DrawingTool.RECTANGLE,
                                DrawingTool.CIRCLE,
                                DrawingTool.UNDERLINE
                            )

                            if (isShape) {
                                liveShapeStart = startNorm
                                liveShapeEnd = startNorm
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                    val current = NormalizedPoint(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                    liveShapeEnd = if (activeTool == DrawingTool.UNDERLINE) {
                                        current.copy(y = startNorm.y)
                                    } else current
                                }
                                val finalStart = liveShapeStart
                                val finalEnd = liveShapeEnd
                                liveShapeStart = null
                                liveShapeEnd = null
                                if (finalStart != null && finalEnd != null) {
                                    val dist = hypot(
                                        (finalEnd.x - finalStart.x).toDouble(),
                                        (finalEnd.y - finalStart.y).toDouble()
                                    )
                                    if (dist > 0.004) {
                                        onStrokeAdded(
                                            DrawStroke(
                                                id = UUID.randomUUID().toString(),
                                                tool = activeTool,
                                                penType = activePenType,
                                                colorArgb = activeColor.toArgb().toLong(),
                                                strokeWidthRatio = widthRatio,
                                                start = finalStart,
                                                end = finalEnd
                                            )
                                        )
                                    }
                                }
                            } else {
                                // Freehand PEN or HIGHLIGHTER or LASER
                                val collected = mutableListOf(startNorm)
                                liveFreehandPoints = collected.toList()
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                    val pt = NormalizedPoint(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                    val prev = collected.last()
                                    if (hypot((pt.x - prev.x).toDouble(), (pt.y - prev.y).toDouble()) > 0.0015) {
                                        collected.add(pt)
                                        liveFreehandPoints = collected.toList()
                                    }
                                }
                                val finalPts = liveFreehandPoints
                                liveFreehandPoints = emptyList()
                                if (finalPts.isNotEmpty()) {
                                    if (activeTool == DrawingTool.PEN && activePenType == PenType.LASER) {
                                        laserStrokes.add(
                                            EphemeralLaserStroke(
                                                id = UUID.randomUUID().toString(),
                                                points = finalPts,
                                                colorArgb = activeColor.toArgb().toLong()
                                            )
                                        )
                                    } else {
                                        onStrokeAdded(
                                            DrawStroke(
                                                id = UUID.randomUUID().toString(),
                                                tool = activeTool,
                                                penType = activePenType,
                                                colorArgb = activeColor.toArgb().toLong(),
                                                strokeWidthRatio = if (activeTool == DrawingTool.HIGHLIGHTER || activePenType == PenType.HIGHLIGHTER) {
                                                    max(widthRatio * 2.6f, 0.025f)
                                                } else widthRatio,
                                                points = finalPts
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else Modifier
            )
    ) {
        // Render committed strokes
        strokes.forEach { stroke ->
            drawNormalizedStroke(stroke)
        }

        // Render live freehand preview
        if (liveFreehandPoints.isNotEmpty()) {
            val minDim = min(size.width, size.height).coerceAtLeast(1f)
            val widthRatio = (strokeWidthDp * density) / minDim
            val effectiveRatio = if (activeTool == DrawingTool.HIGHLIGHTER || activePenType == PenType.HIGHLIGHTER) {
                max(widthRatio * 2.6f, 0.025f)
            } else widthRatio
            drawNormalizedStroke(
                DrawStroke(
                    id = "live",
                    tool = activeTool,
                    penType = activePenType,
                    colorArgb = activeColor.toArgb().toLong(),
                    strokeWidthRatio = effectiveRatio,
                    points = liveFreehandPoints
                )
            )
        }

        // Render live shape preview
        val sStart = liveShapeStart
        val sEnd = liveShapeEnd
        if (sStart != null && sEnd != null) {
            val minDim = min(size.width, size.height).coerceAtLeast(1f)
            val widthRatio = (strokeWidthDp * density) / minDim
            drawNormalizedStroke(
                DrawStroke(
                    id = "live_shape",
                    tool = activeTool,
                    penType = activePenType,
                    colorArgb = activeColor.toArgb().toLong(),
                    strokeWidthRatio = widthRatio,
                    start = sStart,
                    end = sEnd
                )
            )
        }

        // Render ephemeral laser pointer trails
        val now = System.currentTimeMillis()
        laserStrokes.forEach { laser ->
            val age = (now - laser.createdAt).coerceIn(0L, 1800L)
            val alpha = (1f - age / 1800f).coerceIn(0f, 1f)
            val baseColor = Color(laser.colorArgb.toInt())
            drawLaserTrail(laser.points, baseColor, alpha)
        }
    }
}

private fun DrawScope.drawLaserTrail(points: List<NormalizedPoint>, color: Color, alpha: Float) {
    if (points.size < 2) return
    val path = buildSmoothPath(points, size.width, size.height)
    val baseWidth = min(size.width, size.height) * 0.008f
    drawPath(
        path = path,
        color = color.copy(alpha = alpha * 0.35f),
        style = Stroke(width = baseWidth * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        color = Color.White.copy(alpha = alpha * 0.9f),
        style = Stroke(width = baseWidth * 0.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    val tip = points.last()
    drawCircle(
        color = color.copy(alpha = alpha),
        radius = baseWidth * 1.4f,
        center = Offset(tip.x * size.width, tip.y * size.height)
    )
}

private fun DrawScope.drawNormalizedStroke(stroke: DrawStroke) {
    val minDim = min(size.width, size.height).coerceAtLeast(1f)
    val strokePx = (stroke.strokeWidthRatio * minDim).coerceAtLeast(2f)
    val rawColor = Color(stroke.colorArgb.toInt())
    val isHighlight = stroke.tool == DrawingTool.HIGHLIGHTER || stroke.penType == PenType.HIGHLIGHTER
    val color = if (isHighlight) rawColor.copy(alpha = 0.36f) else rawColor

    when (stroke.tool) {
        DrawingTool.PEN, DrawingTool.HIGHLIGHTER -> {
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                drawCircle(
                    color = color,
                    radius = strokePx / 2f,
                    center = Offset(p.x * size.width, p.y * size.height)
                )
            } else if (stroke.points.size > 1) {
                val path = buildSmoothPath(stroke.points, size.width, size.height)
                val cap = if (isHighlight || stroke.penType == PenType.MARKER) StrokeCap.Square else StrokeCap.Round
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = strokePx, cap = cap, join = StrokeJoin.Round)
                )
                if (stroke.penType == PenType.FOUNTAIN && !isHighlight) {
                    drawPath(
                        path = path,
                        color = color.copy(alpha = 0.45f),
                        style = Stroke(width = strokePx * 1.35f, cap = StrokeCap.Butt, join = StrokeJoin.Round)
                    )
                }
            }
        }
        DrawingTool.UNDERLINE, DrawingTool.LINE -> {
            val s = stroke.start ?: return
            val e = stroke.end ?: return
            drawLine(
                color = color,
                start = Offset(s.x * size.width, s.y * size.height),
                end = Offset(e.x * size.width, e.y * size.height),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
        DrawingTool.ARROW -> {
            val s = stroke.start ?: return
            val e = stroke.end ?: return
            val sx = s.x * size.width
            val sy = s.y * size.height
            val ex = e.x * size.width
            val ey = e.y * size.height
            drawLine(
                color = color,
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
            val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
            val headLen = max(strokePx * 3.8f, minDim * 0.025f)
            val a1 = angle - Math.toRadians(28.0)
            val a2 = angle + Math.toRadians(28.0)
            drawLine(
                color = color,
                start = Offset(ex, ey),
                end = Offset((ex - headLen * cos(a1)).toFloat(), (ey - headLen * sin(a1)).toFloat()),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(ex, ey),
                end = Offset((ex - headLen * cos(a2)).toFloat(), (ey - headLen * sin(a2)).toFloat()),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
        DrawingTool.RECTANGLE -> {
            val s = stroke.start ?: return
            val e = stroke.end ?: return
            val left = min(s.x, e.x) * size.width
            val top = min(s.y, e.y) * size.height
            val w = kotlin.math.abs(e.x - s.x) * size.width
            val h = kotlin.math.abs(e.y - s.y) * size.height
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(w, h),
                style = Stroke(width = strokePx, join = StrokeJoin.Round)
            )
        }
        DrawingTool.CIRCLE -> {
            val s = stroke.start ?: return
            val e = stroke.end ?: return
            val left = min(s.x, e.x) * size.width
            val top = min(s.y, e.y) * size.height
            val w = kotlin.math.abs(e.x - s.x) * size.width
            val h = kotlin.math.abs(e.y - s.y) * size.height
            drawOval(
                color = color,
                topLeft = Offset(left, top),
                size = Size(w, h),
                style = Stroke(width = strokePx)
            )
        }
        DrawingTool.TEXT -> {
            val s = stroke.start ?: return
            val txt = stroke.text ?: return
            val textSizePx = stroke.textSizeRatio * minDim
            drawContext.canvas.nativeCanvas.apply {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = rawColor.toArgb()
                    this.textSize = textSizePx
                    this.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                drawText(txt, s.x * size.width, s.y * size.height, paint)
            }
        }
        DrawingTool.ERASER -> Unit
    }
}

private fun buildSmoothPath(points: List<NormalizedPoint>, width: Float, height: Float): Path {
    val path = Path()
    val first = points.first()
    path.moveTo(first.x * width, first.y * height)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = ((prev.x + curr.x) / 2f) * width
        val midY = ((prev.y + curr.y) / 2f) * height
        path.quadraticTo(prev.x * width, prev.y * height, midX, midY)
    }
    val last = points.last()
    path.lineTo(last.x * width, last.y * height)
    return path
}

private fun findHitStrokeId(target: NormalizedPoint, strokes: List<DrawStroke>): String? {
    val threshold = 0.035f
    return strokes.lastOrNull { stroke ->
        when {
            stroke.points.isNotEmpty() -> stroke.points.any {
                hypot((it.x - target.x).toDouble(), (it.y - target.y).toDouble()) < threshold
            }
            stroke.start != null && stroke.end != null -> {
                val minX = min(stroke.start.x, stroke.end.x) - threshold
                val maxX = max(stroke.start.x, stroke.end.x) + threshold
                val minY = min(stroke.start.y, stroke.end.y) - threshold
                val maxY = max(stroke.start.y, stroke.end.y) + threshold
                target.x in minX..maxX && target.y in minY..maxY
            }
            stroke.start != null -> {
                hypot((stroke.start.x - target.x).toDouble(), (stroke.start.y - target.y).toDouble()) < threshold * 1.5f
            }
            else -> false
        }
    }?.id
}

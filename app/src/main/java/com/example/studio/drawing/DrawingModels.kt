package com.example.studio.drawing

import kotlinx.serialization.Serializable

@Serializable
enum class PenType {
    BALLPOINT,
    FOUNTAIN,
    MARKER,
    HIGHLIGHTER,
    LASER
}

@Serializable
enum class DrawingTool {
    PEN,
    HIGHLIGHTER,
    UNDERLINE,
    ERASER,
    LINE,
    ARROW,
    RECTANGLE,
    CIRCLE,
    TEXT
}

@Serializable
enum class BoardMode {
    WHITEBOARD,
    BLACKBOARD,
    RULED,
    BLANK
}

@Serializable
data class NormalizedPoint(
    val x: Float,
    val y: Float
)

@Serializable
data class DrawStroke(
    val id: String,
    val tool: DrawingTool,
    val penType: PenType = PenType.BALLPOINT,
    val colorArgb: Long,
    val strokeWidthRatio: Float, // relative to canvas min dimension (e.g., 0.005f)
    val points: List<NormalizedPoint> = emptyList(),
    val start: NormalizedPoint? = null,
    val end: NormalizedPoint? = null,
    val text: String? = null,
    val textSizeRatio: Float = 0.035f
)

@Serializable
data class BoardSlide(
    val id: String,
    val strokes: List<DrawStroke> = emptyList()
)

@Serializable
data class BoardDocumentPayload(
    val mode: BoardMode = BoardMode.WHITEBOARD,
    val slides: List<BoardSlide> = listOf(BoardSlide(id = "slide_1"))
)

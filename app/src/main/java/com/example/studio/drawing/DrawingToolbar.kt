package com.example.studio.drawing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

val StudioInkPalette = listOf(
    Color(0xFF1D63ED), // Studio Cobalt
    Color(0xFF0F172A), // Deep Ink
    Color(0xFFFFFFFF), // Chalk White
    Color(0xFFEF4444), // Crimson Red
    Color(0xFF10B981), // Emerald Green
    Color(0xFFF59E0B), // Highlight Amber
    Color(0xFFFDE047), // Chalk Yellow
    Color(0xFFEC4899), // Magenta
    Color(0xFF06B6D4)  // Cyan
)

@Composable
fun StudioPenToolbar(
    isDrawingEnabled: Boolean,
    onToggleDrawing: (() -> Unit)? = null,
    activeTool: DrawingTool,
    activePenType: PenType,
    activeColor: Color,
    strokeWidthDp: Float,
    canUndo: Boolean,
    canRedo: Boolean,
    onSelectTool: (DrawingTool) -> Unit,
    onSelectPenType: (PenType) -> Unit,
    onSelectColor: (Color) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showStrokeSettings by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onToggleDrawing != null) {
                    FilterChip(
                        selected = !isDrawingEnabled,
                        onClick = onToggleDrawing,
                        label = { Text(if (isDrawingEnabled) "Draw" else "Pan") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isDrawingEnabled) Icons.Default.Edit else Icons.Default.PanTool,
                                contentDescription = "Toggle pan or draw",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        modifier = Modifier.testTag("toggle_pan_draw")
                    )
                }

                ToolIconButton(
                    icon = Icons.Default.Edit,
                    label = "Pen",
                    selected = isDrawingEnabled && activeTool == DrawingTool.PEN && activePenType != PenType.LASER,
                    onClick = { onSelectTool(DrawingTool.PEN) },
                    testTag = "tool_pen"
                )
                ToolIconButton(
                    icon = Icons.Default.Highlight,
                    label = "Highlighter",
                    selected = isDrawingEnabled && activeTool == DrawingTool.HIGHLIGHTER,
                    onClick = { onSelectTool(DrawingTool.HIGHLIGHTER) },
                    testTag = "tool_highlighter"
                )
                ToolIconButton(
                    icon = Icons.Default.FormatUnderlined,
                    label = "Underline",
                    selected = isDrawingEnabled && activeTool == DrawingTool.UNDERLINE,
                    onClick = { onSelectTool(DrawingTool.UNDERLINE) },
                    testTag = "tool_underline"
                )
                ToolIconButton(
                    icon = Icons.Default.Flare,
                    label = "Laser",
                    selected = isDrawingEnabled && activeTool == DrawingTool.PEN && activePenType == PenType.LASER,
                    onClick = {
                        onSelectPenType(PenType.LASER)
                        onSelectTool(DrawingTool.PEN)
                    },
                    testTag = "tool_laser"
                )
                ToolIconButton(
                    icon = Icons.Default.AutoFixNormal,
                    label = "Eraser",
                    selected = isDrawingEnabled && activeTool == DrawingTool.ERASER,
                    onClick = { onSelectTool(DrawingTool.ERASER) },
                    testTag = "tool_eraser"
                )
                ToolIconButton(
                    icon = Icons.Default.HorizontalRule,
                    label = "Line",
                    selected = isDrawingEnabled && activeTool == DrawingTool.LINE,
                    onClick = { onSelectTool(DrawingTool.LINE) },
                    testTag = "tool_line"
                )
                ToolIconButton(
                    icon = Icons.Default.ArrowOutward,
                    label = "Arrow",
                    selected = isDrawingEnabled && activeTool == DrawingTool.ARROW,
                    onClick = { onSelectTool(DrawingTool.ARROW) },
                    testTag = "tool_arrow"
                )
                ToolIconButton(
                    icon = Icons.Default.CropSquare,
                    label = "Rectangle",
                    selected = isDrawingEnabled && activeTool == DrawingTool.RECTANGLE,
                    onClick = { onSelectTool(DrawingTool.RECTANGLE) },
                    testTag = "tool_rect"
                )
                ToolIconButton(
                    icon = Icons.Default.Circle,
                    label = "Circle",
                    selected = isDrawingEnabled && activeTool == DrawingTool.CIRCLE,
                    onClick = { onSelectTool(DrawingTool.CIRCLE) },
                    testTag = "tool_circle"
                )
                ToolIconButton(
                    icon = Icons.Default.TextFields,
                    label = "Text",
                    selected = isDrawingEnabled && activeTool == DrawingTool.TEXT,
                    onClick = { onSelectTool(DrawingTool.TEXT) },
                    testTag = "tool_text"
                )

                Spacer(Modifier.width(4.dp))

                // Color & Size toggle dot
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(activeColor)
                        .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { showStrokeSettings = !showStrokeSettings }
                        .testTag("pen_style_button")
                )

                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.testTag("tool_undo")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier.testTag("tool_redo")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                }
                IconButton(
                    onClick = onClearPage,
                    modifier = Modifier.testTag("tool_clear")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear canvas")
                }
            }

            AnimatedVisibility(visible = showStrokeSettings) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Pen types row
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Brush,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        listOf(
                            PenType.BALLPOINT to "Ballpoint",
                            PenType.FOUNTAIN to "Fountain",
                            PenType.MARKER to "Marker",
                            PenType.HIGHLIGHTER to "Highlighter",
                            PenType.LASER to "Laser"
                        ).forEach { (type, title) ->
                            FilterChip(
                                selected = activePenType == type,
                                onClick = {
                                    onSelectPenType(type)
                                    if (type == PenType.HIGHLIGHTER) {
                                        onSelectTool(DrawingTool.HIGHLIGHTER)
                                    } else if (activeTool == DrawingTool.HIGHLIGHTER || activeTool == DrawingTool.ERASER) {
                                        onSelectTool(DrawingTool.PEN)
                                    }
                                },
                                label = { Text(title, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    // Color swatches
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioInkPalette.forEach { swatch ->
                            val isSelected = swatch == activeColor
                            Box(
                                modifier = Modifier
                                    .size(if (isSelected) 32.dp else 26.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.5.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                                    .clickable { onSelectColor(swatch) }
                            )
                        }
                    }

                    // Size slider
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${strokeWidthDp.toInt()}dp",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(38.dp)
                        )
                        Slider(
                            value = strokeWidthDp,
                            onValueChange = onStrokeWidthChange,
                            valueRange = 2f..24f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolIconButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal val TileShape = RoundedCornerShape(2.dp)
private val TonalEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal fun <T> tonalTween() = tween<T>(durationMillis = 200, easing = TonalEasing)

internal fun Modifier.pressAction(
    label: String? = null,
    role: Role = Role.Button,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val offset by animateDpAsState(if (pressed) 1.dp else 0.dp, tonalTween(), label = "Press")
    val ink = MaterialTheme.colorScheme.outline
    graphicsLayer { translationY = offset.toPx() }
        .drawWithContent {
            drawContent()
            if (focused) drawRect(ink, style = Stroke(width = 2.dp.toPx()))
        }
        .clickable(interactionSource = source, indication = null, enabled = enabled, role = role, onClickLabel = label, onClick = onClick)
}

internal enum class Mark(path: String) {
    Add("M12 5V19 M5 12H19"),
    Check("M4 12L9 17L20 6"),
    Inbox("M3 14L6 5H18L21 14V19H3Z M3 14H8L10 16H14L16 14H21"),
    Calendar("M3 5H21V21H3Z M3 10H21 M8 3V7 M16 3V7"),
    Bell("M4 17L6 14V9A6 6 0 0 1 18 9V14L20 17H4Z M10 21H14"),
    ArrowUp("M12 20V4 M5 11L12 4L19 11"),
    Close("M6 6L18 18 M18 6L6 18"),
    Moon("M19.8 15.6A8.6 8.6 0 0 1 8.4 4.2A8.6 8.6 0 1 0 19.8 15.6Z"),
    Sun("M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12Z M12 2V5 M12 19V22 M2 12H5 M19 12H22 M5 5L7 7 M17 17L19 19 M5 19L7 17 M17 7L19 5"),
    ;
    val outline = PathParser().parsePathString(path).toPath()
}

@Composable
internal fun Glyph(mark: Mark, modifier: Modifier = Modifier.size(18.dp), tint: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(modifier) {
        val factor = size.minDimension / 24f
        scale(factor, pivot = Offset.Zero) {
            drawPath(mark.outline, tint, style = Stroke(
                width = 1.5.dp.toPx() / factor, cap = StrokeCap.Square, join = StrokeJoin.Miter,
            ))
        }
    }
}

@Composable
internal fun IconAction(
    mark: Mark, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
) {
    Box(
        modifier.size(44.dp).semantics { contentDescription = description }.pressAction(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(mark) }
}

@Composable
internal fun MicroLabel(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text, modifier, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1,
    )
}

@Composable
internal fun RailButton(
    modifier: Modifier, primary: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.height(40.dp).semantics { contentDescription = label }.pressAction(onClick = onClick)
            .background(if (primary) colors.primary else colors.surface, TileShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun ActionLabel(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    filled: Boolean = false, enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        !filled -> Color.Transparent
        enabled -> colors.primary
        else -> colors.surfaceContainerLow
    }
    val ink = when {
        !enabled -> colors.onSurfaceVariant
        filled -> colors.onPrimary
        else -> colors.primary
    }
    Box(
        modifier.pressAction(enabled = enabled, onClick = onClick).background(background, TileShape)
            .heightIn(min = 40.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

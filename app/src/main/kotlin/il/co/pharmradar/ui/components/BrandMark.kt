package il.co.pharmradar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import il.co.pharmradar.ui.theme.PharmColors

@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val scale = w / 28f
        val center = Offset(w / 2f, h / 2f)

        // Outer concentric ring (#C7DDD0)
        drawCircle(
            color = PharmColors.PineInkMuted,
            radius = 11.5f * scale,
            center = center,
            style = Stroke(width = 1.75f * scale),
        )

        // Inner concentric ring (#FAFAF8)
        drawCircle(
            color = PharmColors.MapCanvas,
            radius = 6.75f * scale,
            center = center,
            style = Stroke(width = 1.5f * scale),
        )

        // Cardinal compass ticks
        val strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
        val tickWidth = 1.5f * scale
        drawLine(
            color = PharmColors.PineInkMuted,
            start = Offset(14f * scale, 1.5f * scale),
            end = Offset(14f * scale, 5f * scale),
            strokeWidth = tickWidth,
            cap = strokeCap,
        )
        drawLine(
            color = PharmColors.PineInkMuted,
            start = Offset(14f * scale, 23f * scale),
            end = Offset(14f * scale, 26.5f * scale),
            strokeWidth = tickWidth,
            cap = strokeCap,
        )
        drawLine(
            color = PharmColors.PineInkMuted,
            start = Offset(1.5f * scale, 14f * scale),
            end = Offset(5f * scale, 14f * scale),
            strokeWidth = tickWidth,
            cap = strokeCap,
        )
        drawLine(
            color = PharmColors.PineInkMuted,
            start = Offset(23f * scale, 14f * scale),
            end = Offset(26.5f * scale, 14f * scale),
            strokeWidth = tickWidth,
            cap = strokeCap,
        )

        // Course-plum bullseye center dot
        drawCircle(
            color = PharmColors.CoursePlum,
            radius = 3.5f * scale,
            center = center,
        )
        drawCircle(
            color = PharmColors.MapCanvas,
            radius = 3.5f * scale,
            center = center,
            style = Stroke(width = 1.25f * scale),
        )
    }
}

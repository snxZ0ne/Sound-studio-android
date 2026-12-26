package com.soundstudio.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RotaryKnob(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    valueText: String,
    tint: Color = Color(0xFFA3FF1F),
    knobSize: Dp = 60.dp,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentValue by rememberUpdatedState(value)
    val currentCallback by rememberUpdatedState(onValueChange)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(knobSize + 8.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        currentCallback(defaultValue)
                    })
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        val delta = (-dragAmount / 280f) * span
                        val next = (currentValue + delta).coerceIn(valueRange.start, valueRange.endInclusive)
                        currentCallback(next)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(knobSize)) {
                val strokeW = 4.6.dp.toPx()
                val arcInset = strokeW * 0.6f
                val arcSize = Size(size.width - arcInset * 2, size.height - arcInset * 2)
                val topLeft = Offset(arcInset, arcInset)
                val startAngle = 135f
                val fullSweep = 270f

                // Track
                drawArc(
                    color = Color.White.copy(alpha = 0.14f),
                    startAngle = startAngle,
                    sweepAngle = fullSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // Active Arc
                drawArc(
                    color = tint,
                    startAngle = startAngle,
                    sweepAngle = (norm * fullSweep).coerceAtLeast(2f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // Glass Cap
                val capR = (size.minDimension - strokeW * 3.1f) * 0.5f
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.25f)),
                        start = Offset(center.x - capR, center.y - capR),
                        end = Offset(center.x + capR, center.y + capR)
                    ),
                    radius = capR,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.34f),
                    radius = capR,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )

                // Indicator Dot
                val angleRad = Math.toRadians((startAngle + norm * fullSweep).toDouble())
                val dotR = capR * 0.64f
                drawCircle(
                    color = tint,
                    radius = 3.2.dp.toPx(),
                    center = Offset(
                        center.x + (cos(angleRad) * dotR).toFloat(),
                        center.y + (sin(angleRad) * dotR).toFloat()
                    )
                )
            }
        }

        Text(
            text = label,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
        Text(
            text = valueText,
            color = tint,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(tint.copy(alpha = 0.13f), RoundedCornerShape(99.dp))
                .border(0.7.dp, tint.copy(alpha = 0.32f), RoundedCornerShape(99.dp))
                .padding(horizontal = 6.dp, vertical = 1.5.dp)
        )
    }
}

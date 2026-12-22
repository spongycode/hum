package com.spongycode.hum.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.spongycode.hum.data.Track
import com.spongycode.hum.ui.theme.Accent
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (isCurrent) Color(0xFF2B1B20) else Color(0xFF1A1A20))
            .clickable { onClick() }
            .padding(start = 5.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0xFF2B2B30)),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) Color(0xFFFF5C77) else Color.White,
                fontSize = 12.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                color = Color(0xFF9A9AA6),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun RoundWatchButton(
    size: Dp,
    background: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
fun SlimSeekBar(
    fraction: Float,
    isAnimating: Boolean,
    onScrubStartOrChange: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var lastFrac by remember { mutableFloatStateOf(fraction) }
    val currentOnScrubStartOrChange by rememberUpdatedState(onScrubStartOrChange)
    val currentOnScrubEnd by rememberUpdatedState(onScrubEnd)

    val waveAmplitude by animateDpAsState(
        targetValue = if (isAnimating) 2.5.dp else 0.dp,
        animationSpec = tween(durationMillis = 280),
        label = "waveAmp",
    )
    // Only run the infinite frame loop while the wave is visible.
    val wavePhase = if (isAnimating || waveAmplitude > 0.dp) {
        val waveTransition = rememberInfiniteTransition(label = "wavePhase")
        waveTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        ).value
    } else {
        0f
    }

    val wavePath = remember { Path() }
    val waveBrush = remember {
        Brush.horizontalGradient(listOf(Accent, Color(0xFFFF7A90)))
    }
    val waveStroke = remember {
        Stroke(cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .onSizeChanged { size -> widthPx = size.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    lastFrac = frac
                    currentOnScrubStartOrChange(frac)
                    currentOnScrubEnd(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                        lastFrac = frac
                        currentOnScrubStartOrChange(frac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / widthPx).coerceIn(0f, 1f)
                        lastFrac = frac
                        currentOnScrubStartOrChange(frac)
                    },
                    onDragEnd = { currentOnScrubEnd(lastFrac) },
                    onDragCancel = { currentOnScrubEnd(lastFrac) },
                )
            },
    ) {
        val trackHeight = 3.dp.toPx()
        val thumbRadius = 5.5.dp.toPx()
        val centerY = size.height / 2f
        val trackStart = thumbRadius
        val trackWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
        val clamped = fraction.coerceIn(0f, 1f)
        val fillWidth = (trackWidth * clamped).coerceAtLeast(0f)
        val thumbX = trackStart + fillWidth

        drawRoundRect(
            color = Color(0xFF303038),
            topLeft = Offset(trackStart, centerY - trackHeight / 2f),
            size = Size(trackWidth, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
        )

        if (fillWidth > 0f) {
            val ampPx = waveAmplitude.toPx()
            if (ampPx > 0.25f) {
                val wavelengthPx = 18.dp.toPx().coerceAtLeast(1f)
                val stepPx = 2.5.dp.toPx().coerceAtLeast(1.5f)
                val twoPi = (2.0 * PI).toFloat()
                wavePath.reset()
                var x = 0f
                while (x < fillWidth) {
                    val angle = (x / wavelengthPx) * twoPi - wavePhase
                    val wy = centerY + sin(angle) * ampPx
                    if (x == 0f) wavePath.moveTo(trackStart + x, wy) else wavePath.lineTo(trackStart + x, wy)
                    x += stepPx
                }
                val endAngle = (fillWidth / wavelengthPx) * twoPi - wavePhase
                wavePath.lineTo(trackStart + fillWidth, centerY + sin(endAngle) * ampPx)
                drawPath(
                    path = wavePath,
                    brush = waveBrush,
                    style = Stroke(width = trackHeight, cap = waveStroke.cap, join = waveStroke.join),
                )
            } else {
                drawRoundRect(
                    brush = waveBrush,
                    topLeft = Offset(trackStart, centerY - trackHeight / 2f),
                    size = Size(fillWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
                )
            }
        }

        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(thumbX, centerY),
        )
    }
}

internal fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.ROOT, "%d:%02d", min, sec)
}

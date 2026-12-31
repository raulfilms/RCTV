package com.nuvio.tv.ui.components

import com.nuvio.tv.ui.theme.NuvioTheme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

/**
 * RCTV (owner, version 2 design: "el nuevo círculo de loading"): a dark blue ring with a bright
 * electric-blue arc turning around it without stopping (the owner chose "A: gira suave").
 * Every loading circle in the app is this one; [color] is kept so callers don't change, but the
 * circle is always the design's blue.
 */
@Composable
fun LoadingIndicator(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") color: Color = NuvioTheme.colors.TextSecondary
) {
    val turn = rememberInfiniteTransition(label = "loadingCircle")
    val angle by turn.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = LoadingCircle.TURN_MS, easing = LinearEasing)
        ),
        label = "loadingCircleAngle"
    )
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // The glow is drawn a little past the circle's own size (nothing clips it), as before.
        Canvas(modifier = Modifier.size(NuvioTheme.spacing.xxxl)) {
            drawLoadingCircle(angle)
        }
    }
}

internal object LoadingCircle {
    /** One full turn. */
    const val TURN_MS = 1_100

    /** The ring's thickness, as a part of the circle's size (the design: 8 of 96). */
    const val STROKE_PART = 8f / 96f

    /** How much of the ring the bright arc covers, in degrees (its tip leads, its tail fades). */
    const val ARC_DEGREES = 210f

    val Track = Color(0x4D2D5FBE)
    val Tail = Color(0xFF2A5BE0)
    val Middle = Color(0xFF2F7BF0)
    val Tip = Color(0xFF1EA7FF)

    /**
     * The arc's colors around the circle (0 = 3 o'clock, going clockwise), with the tip at 12
     * o'clock before turning: clear at the tail, then deep blue, then the bright tip.
     */
    fun arcStops(): Array<Pair<Float, Color>> {
        val tip = 270f / 360f
        val tail = tip - ARC_DEGREES / 360f
        return arrayOf(
            0f to Tail.copy(alpha = 0f),
            tail to Tail.copy(alpha = 0f),
            tail + 60f / 360f to Tail,
            tail + 140f / 360f to Middle,
            tip to Tip,
            1f to Tip
        )
    }
}

private fun DrawScope.drawLoadingCircle(angle: Float) {
    val stroke = size.minDimension * LoadingCircle.STROKE_PART
    val radius = (size.minDimension - stroke) / 2f
    val topLeft = Offset(center.x - radius, center.y - radius)
    val ring = Size(radius * 2f, radius * 2f)

    drawCircle(
        color = LoadingCircle.Track,
        radius = radius,
        center = center,
        style = Stroke(width = stroke)
    )

    val brush = Brush.sweepGradient(*LoadingCircle.arcStops(), center = center)
    val start = 270f - LoadingCircle.ARC_DEGREES
    rotate(degrees = angle, pivot = center) {
        // The soft glow: the same arc, wider and faint (works on every box, no blur needed).
        drawArc(
            brush = brush,
            startAngle = start,
            sweepAngle = LoadingCircle.ARC_DEGREES,
            useCenter = false,
            topLeft = topLeft,
            size = ring,
            alpha = 0.12f,
            style = Stroke(width = stroke * 2.6f, cap = StrokeCap.Round)
        )
        drawArc(
            brush = brush,
            startAngle = start,
            sweepAngle = LoadingCircle.ARC_DEGREES,
            useCenter = false,
            topLeft = topLeft,
            size = ring,
            alpha = 0.22f,
            style = Stroke(width = stroke * 1.7f, cap = StrokeCap.Round)
        )
        drawArc(
            brush = brush,
            startAngle = start,
            sweepAngle = LoadingCircle.ARC_DEGREES,
            useCenter = false,
            topLeft = topLeft,
            size = ring,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}

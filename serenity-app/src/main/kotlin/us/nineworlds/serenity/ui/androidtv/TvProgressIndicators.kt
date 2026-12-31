package us.nineworlds.serenity.ui.androidtv

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun TvLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    strokeWidth: Dp = 4.dp,
) {
    val transition = rememberInfiniteTransition(label = "tv_loading_indicator")
    val startAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
        ),
        label = "tv_loading_angle",
    )

    Canvas(
        modifier = modifier
            .size(40.dp)
            .semantics(mergeDescendants = true) {
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            },
    ) {
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = 270f,
            useCenter = false,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
fun TvLinearProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    trackColor: Color = Color.DarkGray,
) {
    val clamped = progress().coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                progressBarRangeInfo = ProgressBarRangeInfo(current = clamped, range = 0f..1f)
            },
    ) {
        drawRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size,
        )
        if (clamped > 0f) {
            drawRect(
                color = color,
                topLeft = Offset.Zero,
                size = Size(width = size.width * clamped, height = size.height),
            )
        }
    }
}

@Preview(
    name = "TvProgressIndicators",
    widthDp = 320,
    heightDp = 120,
    showBackground = true,
    backgroundColor = 0xFF121212,
)
@Composable
private fun TvProgressIndicatorsPreview() {
    Column(
        modifier = Modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TvLoadingIndicator()
        TvLinearProgressBar(
            progress = { 0.65f },
            color = Color(0xFF52B54B),
            trackColor = Color.DarkGray,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        )
    }
}

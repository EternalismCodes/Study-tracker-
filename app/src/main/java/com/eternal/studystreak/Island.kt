package com.eternal.studystreak

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The 3D island: it grows with the streak, turns under the finger, and its orbit fills with today's goal. */
@Composable
fun Island(streak: Int, progress: Float) {
    val ctx = LocalContext.current
    val stage = when { streak <= 0 -> 0; streak < 3 -> 1; streak < 7 -> 2; else -> 3 }
    val frames = remember(stage) {
        List(12) { ImageBitmap.imageResource(ctx.resources, ctx.resources.getIdentifier("isle${stage}_$it", "drawable", ctx.packageName)) }
    }
    var turn by remember { mutableFloatStateOf(0f) }
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        -6f, 6f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y"
    )
    val track = C.Muted.copy(alpha = 0.25f)
    val fill = C.Purple
    Box(
        Modifier.fillMaxWidth().height(300.dp).draggable(rememberDraggableState { turn += it / 40f }, Orientation.Horizontal),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(300.dp, 110.dp).offset(y = 85.dp)) {
            val line = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
            val area = Size(size.width - line.width, size.height - line.width)
            val start = Offset(line.width / 2, line.width / 2)
            drawArc(track, 0f, 180f, false, start, area, style = line)
            drawArc(fill, 180f, -180f * progress, false, start, area, style = line)
        }
        Image(
            frames[turn.roundToInt().mod(12)], "Your study island. Swipe to turn it.",
            Modifier.size(290.dp).graphicsLayer { translationY = bob.dp.toPx() }
        )
    }
}

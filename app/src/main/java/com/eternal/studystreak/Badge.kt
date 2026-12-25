package com.eternal.studystreak

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

private data class Spark(val x: Float, val speed: Float, val phase: Float, val size: Float, val color: Color, val spin: Float)

/**
 * Full-screen achievement for a streak milestone: spinning light rays, a badge that springs in,
 * falling confetti and the title sliding up. One animation, reused for every milestone.
 */
@Composable
fun BadgeCelebration(days: Int, onDone: () -> Unit) {
    val pop = remember { Animatable(0f) }
    val text = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(450)
        text.animateTo(1f, tween(600))
    }
    val inf = rememberInfiniteTransition(label = "badge")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "spin")
    val fall by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "fall")
    val glow by inf.animateFloat(0.85f, 1.1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "glow")

    val colors = listOf(C.Yellow, C.Pink, C.Mint, C.Orange, C.Blue, Color.White)
    val sparks = remember {
        val r = java.util.Random(days.toLong() + 7)
        List(46) {
            Spark(r.nextFloat(), 0.6f + r.nextFloat() * 0.9f, r.nextFloat(), 5f + r.nextFloat() * 9f, colors[r.nextInt(colors.size)], r.nextFloat() * 6f)
        }
    }

    val (title, sub) = when (days) {
        1 -> "First streak!" to "You hit your goal early in your day. The fire is lit."
        3 -> "3-day streak!" to "Three days in a row. A habit is forming."
        7 -> "One week!" to "7 days in a row. Nothing stops you now."
        14 -> "Two weeks!" to "14 days of showing up. Seriously impressive."
        30 -> "30 days!" to "A whole month of studying. Legend status."
        else -> "$days days!" to "Unbelievable consistency. You are unstoppable."
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF11302B), Color(0xFF3F7D72), Color(0xFFB9906E))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.40f)
            // rays
            val len = size.maxDimension
            for (i in 0 until 14) {
                val a = Math.toRadians((spin + i * (360f / 14)).toDouble())
                val b = Math.toRadians((spin + i * (360f / 14) + 9f).toDouble())
                val path = Path().apply {
                    moveTo(c.x, c.y)
                    lineTo(c.x + cos(a).toFloat() * len, c.y + sin(a).toFloat() * len)
                    lineTo(c.x + cos(b).toFloat() * len, c.y + sin(b).toFloat() * len)
                    close()
                }
                drawPath(path, Color.White.copy(alpha = 0.10f))
            }
            // glow
            drawCircle(
                Brush.radialGradient(listOf(Color(0xAAFFD23F), Color.Transparent), c, 230.dp.toPx() * glow),
                radius = 230.dp.toPx() * glow, center = c
            )
            // confetti
            for (s in sparks) {
                val t = (fall * s.speed + s.phase) % 1f
                val x = s.x * size.width + sin((t * 6.28f + s.spin).toDouble()).toFloat() * 18.dp.toPx()
                val y = t * (size.height + 40.dp.toPx()) - 20.dp.toPx()
                drawCircle(s.color.copy(alpha = 0.9f), s.size.dp.toPx() / 2f, Offset(x, y))
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                Modifier
                    .size(190.dp)
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                        rotationZ = (1f - pop.value) * -25f
                    }
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFFFE066), C.Orange, C.Pink)))
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFD99A62), Color(0xFFC4675B)))),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Ic(if (days >= 30) Icons.Rounded.EmojiEvents else Icons.Rounded.LocalFireDepartment, Color.White, 84.dp)
                    Text("$days", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
            }
            Spacer(Modifier.height(28.dp))
            Column(
                Modifier
                    .alpha(text.value)
                    .graphicsLayer { translationY = (1f - text.value) * 60f },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    title, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    sub, fontSize = 16.sp, color = Color.White, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 36.dp)
                )
                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = onDone,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF3F7D72))
                ) { Text("Keep going", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
            }
        }
    }
}

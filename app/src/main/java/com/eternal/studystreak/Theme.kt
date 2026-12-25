package com.eternal.studystreak

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

object C {
    val Purple = Color(0xFF7C3AED)
    val Pink = Color(0xFFFF4D8D)
    val Yellow = Color(0xFFFFD23F)
    val Mint = Color(0xFF2DE1C2)
    val Orange = Color(0xFFFF8A3D)
    val Blue = Color(0xFF3DA9FF)
    val Ink = Color(0xFF1B1035)
    val Cream = Color(0xFFFFF7E8)
    val Soft = Color(0xFFEFE6FF)
}

@Composable
fun StudyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Purple,
            onPrimary = Color.White,
            secondary = C.Pink,
            tertiary = C.Mint,
            background = C.Cream,
            surface = Color.White,
            onBackground = C.Ink,
            onSurface = C.Ink
        ),
        content = content
    )
}

/** Chunky rounded card with a bold ink outline that squishes slightly when pressed. */
@Composable
fun Pop(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    brush: Brush? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "press")
    var m = modifier.graphicsLayer {
        scaleX = sc
        scaleY = sc
    }.clip(shape)
    m = if (brush != null) m.background(brush) else m.background(color)
    m = m.border(BorderStroke(2.dp, C.Ink), shape)
    if (onClick != null) m = m.clickable(interactionSource = src, indication = null, onClick = onClick)
    Column(m.padding(16.dp), content = content)
}

/** Slides and fades a card in; [index] staggers the entrance. */
@Composable
fun Modifier.appear(index: Int): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(8) * 70).toLong())
        a.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
    }
    return this.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 70f
    }
}

/** Gives its content a gentle heartbeat. */
@Composable
fun Pulse(content: @Composable (Modifier) -> Unit) {
    if (Focus.active()) { // hidden behind the focus screen; do not keep redrawing
        content(Modifier)
        return
    }
    val t = rememberInfiniteTransition(label = "pulse")
    val s by t.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale"
    )
    content(Modifier.graphicsLayer {
        scaleX = s
        scaleY = s
    })
}

@Composable
fun Ic(v: ImageVector, tint: Color = C.Ink, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Icon(v, contentDescription = null, tint = tint, modifier = modifier.size(size))
}

@Composable
fun AnimatedNumber(value: Int, fontSize: TextUnit, color: Color = C.Ink) {
    val v by animateIntAsState(value, tween(900), label = "number")
    Text("$v", fontSize = fontSize, fontWeight = FontWeight.ExtraBold, color = color)
}

/**
 * The study meter: left = not study (pink), right = study (mint), yellow middle = undecided.
 * The marker glides to the score.
 */
@Composable
fun Meter(score: Int, modifier: Modifier = Modifier, showLabels: Boolean = true, barHeight: Dp = 14.dp) {
    val pos by animateFloatAsState(
        score.coerceIn(0, 100) / 100f,
        spring(dampingRatio = 0.55f, stiffness = 90f),
        label = "meter"
    )
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(barHeight + 12.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val h = barHeight.toPx()
                val top = (size.height - h) / 2
                val corner = CornerRadius(h / 2, h / 2)
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(C.Pink, C.Yellow, C.Mint)),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, h),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = C.Ink,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, h),
                    cornerRadius = corner,
                    style = Stroke(2.dp.toPx())
                )
                val r = h * 0.85f
                val x = (size.width * pos).coerceIn(r, size.width - r)
                drawCircle(Color.White, radius = r, center = Offset(x, size.height / 2))
                drawCircle(C.Ink, radius = r, center = Offset(x, size.height / 2), style = Stroke(3.dp.toPx()))
            }
        }
        if (showLabels) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Not study", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("$score% study", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                Text("Study", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

package com.eternal.studystreak

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * A desk timer drawn like a real instrument: brushed steel bezel, enamel face, a coloured wedge for the time
 * still left, and a hand that ticks once a second. It only redraws when the time changes, so it stays cool.
 */
@Composable
fun Chronometer(fraction: Float, readout: String, caption: String, accent: Color) {
    val f by animateFloatAsState(
        fraction.coerceIn(0f, 1f), spring(dampingRatio = 0.55f, stiffness = 900f), label = "tick"
    )
    Box(Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f)) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) { dial(f, readout, caption, accent) }
    }
}

private fun DrawScope.dial(f: Float, readout: String, caption: String, accent: Color) {
    val c = center
    val r = size.minDimension / 2f * 0.93f
    fun at(deg: Float, radius: Float): Offset {
        val a = Math.toRadians(deg - 90.0)
        return Offset(c.x + (cos(a) * radius).toFloat(), c.y + (sin(a) * radius).toFloat())
    }

    // soft shadow under the case
    drawCircle(
        Brush.radialGradient(listOf(Color(0xCC000000), Color.Transparent), c + Offset(0f, r * 0.07f), r * 1.1f),
        r * 1.1f, c + Offset(0f, r * 0.07f)
    )
    // brushed steel: many alternating light and dark bands around the ring
    val steel = listOf(
        0xFFE9EDEF, 0xFF7D868B, 0xFFCDD3D6, 0xFF596165, 0xFFF4F6F7, 0xFF868E93, 0xFFB9C0C4, 0xFF4E565A, 0xFFE9EDEF
    ).map { Color(it) }
    drawCircle(Brush.sweepGradient(steel, c), r, c)
    drawCircle(Color(0x66000000), r, c, style = Stroke(r * 0.012f))
    drawCircle(Brush.linearGradient(listOf(Color(0xFF3B4245), Color(0xFFD8DDE0)), at(315f, r), at(135f, r)), r * 0.91f, c)
    // enamel face, lit from above
    val face = r * 0.875f
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFBF8F1), Color(0xFFEDE8DC), Color(0xFFD5CFC1)), c - Offset(0f, face * 0.35f), face * 1.5f),
        face, c
    )

    // wedge of time left
    val wedge = face * 0.66f
    drawArc(
        Brush.radialGradient(listOf(accent.copy(alpha = 0.55f), accent), c, wedge),
        -90f, 360f * f, true, Offset(c.x - wedge, c.y - wedge), Size(wedge * 2, wedge * 2)
    )

    // minute track
    for (i in 0 until 60) {
        val major = i % 5 == 0
        drawLine(
            Color(0xFF23292B), at(i * 6f, face * 0.93f), at(i * 6f, face * if (major) 0.84f else 0.89f),
            strokeWidth = face * if (major) 0.018f else 0.006f, cap = StrokeCap.Round
        )
    }
    drawIntoCanvas { canvas ->
        val numbers = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = face * 0.095f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            color = Color(0xFF2B3234).toArgb()
        }
        for (i in 0 until 12) {
            val p = at(i * 30f, face * 0.745f)
            canvas.nativeCanvas.drawText("${i * 5}", p.x, p.y + numbers.textSize * 0.35f, numbers)
        }
    }

    // digital window, sunk into the face
    val w = face * 0.78f
    val h = face * 0.30f
    val topLeft = Offset(c.x - w / 2, c.y + face * 0.20f)
    val corner = CornerRadius(h * 0.22f, h * 0.22f)
    drawRoundRect(Color(0xFF10171A), topLeft, Size(w, h), corner)
    drawRoundRect(Color(0x55FFFFFF), topLeft + Offset(0f, h * 0.04f), Size(w, h), corner, style = Stroke(face * 0.006f))
    drawIntoCanvas { canvas ->
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = h * 0.58f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = Color(0xFFDFF7EC).toArgb()
        }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = h * 0.2f
            color = Color(0xFF8FA8A0).toArgb()
        }
        canvas.nativeCanvas.drawText(readout, c.x, topLeft.y + h * 0.62f, big)
        canvas.nativeCanvas.drawText(caption, c.x, topLeft.y + h * 0.87f, small)
    }

    // hand, with its shadow offset away from the light
    val hand = Path().apply {
        moveTo(c.x - face * 0.022f, c.y + face * 0.12f)
        lineTo(c.x - face * 0.006f, c.y - face * 0.82f)
        lineTo(c.x + face * 0.006f, c.y - face * 0.82f)
        lineTo(c.x + face * 0.022f, c.y + face * 0.12f)
        close()
    }
    val shadow = Path().apply { addPath(hand, Offset(face * 0.025f, face * 0.035f)) }
    rotate(360f * f, c) {
        drawPath(shadow, Color(0x33000000))
        drawPath(hand, Color(0xFFB8432F))
    }
    drawCircle(Color(0x40000000), face * 0.075f, c + Offset(face * 0.012f, face * 0.018f))
    drawCircle(Brush.sweepGradient(steel, c), face * 0.07f, c)
    drawCircle(Color(0xFF23292B), face * 0.02f, c)

    // glass: one broad reflection across the top
    drawArc(
        Color(0x40FFFFFF), 205f, 100f, false, Offset(c.x - face * 0.96f, c.y - face * 0.96f),
        Size(face * 1.92f, face * 1.92f), style = Stroke(face * 0.035f, cap = StrokeCap.Round)
    )
}

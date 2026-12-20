package com.eternal.studystreak

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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

/** Chunky rounded card with a bold ink outline: the app's signature look. */
@Composable
fun Pop(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    brush: Brush? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    var m = modifier.clip(shape)
    m = if (brush != null) m.background(brush) else m.background(color)
    m = m.border(BorderStroke(2.dp, C.Ink), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(16.dp), content = content)
}

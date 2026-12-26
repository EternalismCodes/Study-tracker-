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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.SideEffect

/** One colour family: accent, soft tint, page and card, each for light and dark. */
data class Palette(
    val name: String,
    val accent: Long, val accentDark: Long,
    val soft: Long, val softDark: Long,
    val page: Long, val pageDark: Long,
    val card: Long, val cardDark: Long
)

val PALETTES = listOf(
    Palette("Nebula", 0xFF6C4CE0, 0xFFFFC857, 0xFFE9E4FF, 0xFF332B66, 0xFFF1EEFF, 0xFF14112E, 0xFFFFFFFF, 0xFF231F4A),
    Palette("Lagoon", 0xFF087F8C, 0xFF5EEAD4, 0xFFD5F5F2, 0xFF153F4A, 0xFFEAFAF8, 0xFF071E28, 0xFFFFFFFF, 0xFF10303C),
    Palette("Sakura", 0xFFC2367A, 0xFFFF9CC7, 0xFFFFE1EF, 0xFF4A2145, 0xFFFFF0F6, 0xFF23102A, 0xFFFFFFFF, 0xFF361B3D),
    Palette("Ember", 0xFFC4491D, 0xFFFF9F6B, 0xFFFFE5D8, 0xFF4A2A22, 0xFFFFF2EC, 0xFF20110F, 0xFFFFFFFF, 0xFF331D1A),
    Palette("Mono", 0xFF2F3142, 0xFFE4E6F5, 0xFFE8E9F0, 0xFF2A2C38, 0xFFF3F3F7, 0xFF050509, 0xFFFFFFFF, 0xFF16171F)
)

/**
 * Calm palette with a few colour families and light, dark or follow-the-phone. The first group are accents
 * (icons, buttons, bars); the second are quiet surface tints that always read well under [Ink].
 */
object C {
    var dark by mutableStateOf(false)
    var mode by mutableIntStateOf(-1)
    var accent by mutableIntStateOf(-1)

    /** Experimental: see-through cards over a softly coloured backdrop. */
    var glass by mutableStateOf(false)

    fun frost(on: Boolean) {
        glass = on
        Store.prefs.glass = on
    }

    fun load() {
        if (mode < 0) {
            glass = Store.prefs.glass
            mode = Store.prefs.themeMode
            accent = Store.prefs.accent.coerceIn(0, PALETTES.lastIndex)
        }
    }

    fun choose(newMode: Int = mode, newAccent: Int = accent) {
        mode = newMode
        accent = newAccent
        Store.prefs.themeMode = newMode
        Store.prefs.accent = newAccent
    }

    private val theme get() = PALETTES[accent.coerceIn(0, PALETTES.lastIndex)]
    private fun pick(light: Long, night: Long) = Color(if (dark) night else light)

    val Purple get() = pick(theme.accent, theme.accentDark)   // primary, named for history
    val Pink get() = pick(0xFFC4675B, 0xFFE8A097)     // soft coral
    val Mint get() = pick(0xFF5C9C78, 0xFF93CCA9)     // sage
    val Orange get() = pick(0xFFC9844A, 0xFFE9B684)   // apricot
    val Blue get() = pick(0xFF5E86A8, 0xFF9BBEDA)
    val OnAccent get() = pick(0xFFFFFFFF, 0xFF0E1615)

    val Ink get() = pick(0xFF23302E, 0xFFE4ECE9)
    val Muted get() = pick(0xFF65726F, 0xFF97A5A2)
    val Cream get() = pick(theme.page, theme.pageDark)
    /** Always opaque: dialogs and menus must stay readable over anything. */
    val Solid get() = pick(theme.card, theme.cardDark)
    val Card get() = if (glass) Color.White.copy(alpha = if (dark) 0.07f else 0.46f) else Solid
    private fun tint(light: Long, night: Long) = pick(light, night).let { if (glass) it.copy(alpha = 0.6f) else it }
    val Line get() = pick(0x12000000, 0x17FFFFFF)

    val Yellow get() = tint(0xFFF5ECD9, 0xFF2C291F)   // sand tint
    val Soft get() = tint(theme.soft, theme.softDark)
    val Rose get() = tint(0xFFF6E4E0, 0xFF32231F)
    val MintTint get() = tint(0xFFE3F0E6, 0xFF1D2E25)
    val Lilac get() = tint(0xFFEBE8F2, 0xFF252433)
    val Peach get() = tint(0xFFF7E9DC, 0xFF302619)
}

/** Corners whose curve eases into the straight edge instead of starting abruptly. */
data class Squircle(val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val p = minOf(with(density) { radius.toPx() } * 1.45f, w / 2f, h / 2f)
        val k = p * 0.28f
        val path = Path().apply {
            moveTo(p, 0f)
            lineTo(w - p, 0f)
            cubicTo(w - k, 0f, w, k, w, p)
            lineTo(w, h - p)
            cubicTo(w, h - k, w - k, h, w - p, h)
            lineTo(p, h)
            cubicTo(k, h, 0f, h - k, 0f, h - p)
            lineTo(0f, p)
            cubicTo(0f, k, k, 0f, p, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}

private val balanced = LineBreak(
    strategy = LineBreak.Strategy.Balanced,
    strictness = LineBreak.Strictness.Normal,
    wordBreak = LineBreak.WordBreak.Default
)

private fun TextStyle.even() = copy(lineBreak = balanced)

@Composable
fun StudyTheme(content: @Composable () -> Unit) {
    C.load()
    val system = isSystemInDarkTheme()
    C.dark = if (C.mode == 1) false else if (C.mode == 2) true else system
    // the status and navigation icons follow the app's theme, not only the phone's
    val view = LocalView.current
    SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            val bars = WindowCompat.getInsetsController(w, view)
            bars.isAppearanceLightStatusBars = !C.dark
            bars.isAppearanceLightNavigationBars = !C.dark
        }
    }
    val scheme = if (C.dark) darkColorScheme() else lightColorScheme()
    val base = Typography()
    MaterialTheme(
        colorScheme = scheme.copy(
            primary = C.Purple, onPrimary = C.OnAccent, secondary = C.Pink, onSecondary = C.OnAccent,
            secondaryContainer = C.Soft, onSecondaryContainer = C.Ink, tertiary = C.Mint,
            background = C.Cream, onBackground = C.Ink, surface = C.Solid, onSurface = C.Ink,
            surfaceVariant = if (C.glass) C.Solid else C.Soft, onSurfaceVariant = C.Muted, outline = C.Muted,
            surfaceContainer = C.Solid, surfaceContainerHigh = C.Solid, surfaceContainerHighest = C.Solid
        ),
        typography = base.copy(
            bodyLarge = base.bodyLarge.even(), bodyMedium = base.bodyMedium.even(),
            headlineSmall = base.headlineSmall.even(), titleLarge = base.titleLarge.even()
        ),
        content = content
    )
}

/** Page or section heading; lines are balanced so no single word is left on the last one. */
@Composable
fun Title(text: String, size: TextUnit = 30.sp, color: Color = C.Ink, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier, color = color, fontSize = size, lineHeight = size * 1.18f,
        fontWeight = FontWeight.ExtraBold, style = TextStyle(lineBreak = balanced, letterSpacing = (-0.3).sp)
    )
}

fun glassRim(): Brush {
    val bright = if (C.dark) 0.34f else 0.95f
    return Brush.linearGradient(
        listOf(Color.White.copy(alpha = bright), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = bright * 0.55f))
    )
}

/** The page behind the glass: still pools of colour, drawn once so it costs no battery. */
@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    val page = C.Cream
    val glow = C.Purple
    val dark = C.dark
    Canvas(modifier) {
        drawRect(page)
        val at = Offset(size.width / 2, size.height * 0.18f)
        drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.28f), Color.Transparent), at, size.width), size.width, at)
        if (dark) for (i in 0 until 70) drawCircle(
            Color.White.copy(alpha = 0.15f + (i % 5) * 0.1f), 1f + i % 3,
            Offset(size.width * ((i * 0.618034f) % 1f), size.height * ((i * 0.754877f) % 1f))
        )
    }
}

/** A quiet card. Tappable ones dip under the finger and spring back, and can be released or re-pressed mid-way. */
@Composable
fun Pop(
    modifier: Modifier = Modifier,
    color: Color = C.Card,
    brush: Brush? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = Squircle(24.dp)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, spring(stiffness = 900f), label = "press")
    val lip = lerp(C.Solid, if (C.dark) Color.Black else C.Purple, if (C.dark) 0.55f else 0.28f)
    var m = modifier.graphicsLayer { translationY = sink * 4.dp.toPx() }
        .clip(shape).background(lip).padding(bottom = 5.dp).clip(shape).background(C.Solid)
    m = if (brush != null) m.background(brush) else m.background(color)
    m = m.border(1.dp, Color.White.copy(alpha = if (C.dark) 0.10f else 0.7f), shape)
    if (onClick != null) m = m.clickable(interactionSource = src, indication = null, onClick = onClick)
    Column(m.padding(18.dp), content = content)
}

/** Fades a card up the first time it is shown; [index] staggers the entrance. Scrolling back does not replay it. */
@Composable
fun Modifier.appear(index: Int): Modifier {
    var seen by rememberSaveable { mutableStateOf(false) }
    val a = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!seen) {
            delay((index.coerceIn(0, 6) * 45).toLong())
            a.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 220f))
            seen = true
        }
    }
    return this.graphicsLayer {
        alpha = a.value.coerceIn(0f, 1f)
        translationY = (1f - a.value) * 36f
    }
}

/** A placeholder in the shape of what is coming, breathing softly until it arrives. */
@Composable
fun Skeleton(height: Dp, modifier: Modifier = Modifier.fillMaxWidth()) {
    val t = rememberInfiniteTransition(label = "skeleton")
    val a by t.animateFloat(
        0.45f, 1f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a"
    )
    Box(modifier.height(height).graphicsLayer { alpha = a }.clip(Squircle(20.dp)).background(C.Soft))
}

/** Lets its content settle in with one gentle spring. */
@Composable
fun Pulse(content: @Composable (Modifier) -> Unit) {
    val s = remember { Animatable(0.8f) }
    LaunchedEffect(Unit) { s.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 160f)) }
    content(Modifier.graphicsLayer {
        scaleX = s.value
        scaleY = s.value
    })
}

@Composable
fun Ic(v: ImageVector, tint: Color = C.Ink, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Icon(v, contentDescription = null, tint = tint, modifier = modifier.size(size))
}

@Composable
fun AnimatedNumber(value: Int, fontSize: TextUnit, color: Color = C.Ink) {
    val v by animateIntAsState(value, tween(900), label = "number")
    Text("$v", fontSize = fontSize, lineHeight = fontSize * 1.1f, fontWeight = FontWeight.Bold, color = color)
}

/** The study meter: left = not study, right = study. The marker glides to the score. */
@Composable
fun Meter(score: Int, modifier: Modifier = Modifier, showLabels: Boolean = true, barHeight: Dp = 10.dp) {
    val pos by animateFloatAsState(
        score.coerceIn(0, 100) / 100f,
        spring(dampingRatio = 0.7f, stiffness = 90f),
        label = "meter"
    )
    val coral = C.Pink
    val apricot = C.Orange
    val sage = C.Mint
    val knob = C.Solid
    val ink = C.Ink
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(barHeight + 10.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val h = barHeight.toPx()
                val top = (size.height - h) / 2
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(coral, apricot, sage)),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, h),
                    cornerRadius = CornerRadius(h / 2, h / 2)
                )
                val r = h * 0.85f
                val x = (size.width * pos).coerceIn(r, size.width - r)
                drawCircle(knob, radius = r, center = Offset(x, size.height / 2))
                drawCircle(ink, radius = r * 0.45f, center = Offset(x, size.height / 2))
            }
        }
        if (showLabels) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Not study", fontSize = 11.sp, color = C.Muted)
                Text("$score% study", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Study", fontSize = 11.sp, color = C.Muted)
            }
        }
    }
}

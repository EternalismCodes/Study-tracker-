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
    Palette("Forest", 0xFF3F7D72, 0xFF85C9BA, 0xFFE4EFEB, 0xFF1D2D2A, 0xFFF3F1EB, 0xFF0F1514, 0xFFFDFBF7, 0xFF18201F),
    Palette("Ocean", 0xFF35699A, 0xFF93C1EA, 0xFFE2EDF7, 0xFF1C2937, 0xFFEFF2F5, 0xFF0D1319, 0xFFFBFDFF, 0xFF161E27),
    Palette("Plum", 0xFF7A568F, 0xFFCBA9DE, 0xFFF0E7F4, 0xFF2B2233, 0xFFF4F0F3, 0xFF141017, 0xFFFEFBFD, 0xFF1E1922),
    Palette("Clay", 0xFFA8593F, 0xFFEAAC93, 0xFFF6E7DF, 0xFF33241E, 0xFFF5F0EA, 0xFF16110F, 0xFFFFFBF7, 0xFF211B18),
    Palette("Mono", 0xFF3D4448, 0xFFD3D9DC, 0xFFE9EAEB, 0xFF26292B, 0xFFF2F2F1, 0xFF000000, 0xFFFFFFFF, 0xFF111314)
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
        fontWeight = FontWeight.Bold, style = TextStyle(lineBreak = balanced, letterSpacing = (-0.3).sp)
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
    val glass = C.glass
    val a = C.Purple
    val b = C.Orange
    val c = C.Blue
    val d = C.Pink
    val strength = if (C.dark) 0.42f else 0.55f
    Canvas(modifier) {
        drawRect(page)
        if (!glass) return@Canvas
        fun pool(color: Color, x: Float, y: Float, radius: Float) {
            val at = Offset(size.width * x, size.height * y)
            val r = size.width * radius
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = strength), Color.Transparent), at, r), r, at)
        }
        pool(a, 0.05f, 0.12f, 0.85f)
        pool(b, 1.0f, 0.30f, 0.7f)
        pool(c, 0.0f, 0.68f, 0.75f)
        pool(d, 0.95f, 0.92f, 0.8f)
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
    val sc by animateFloatAsState(if (pressed) 0.975f else 1f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "press")
    var m = modifier.graphicsLayer {
        scaleX = sc
        scaleY = sc
    }.clip(shape)
    m = if (brush != null) m.background(brush, alpha = if (C.glass) 0.82f else 1f) else m.background(color)
    m = if (C.glass) {
        // light catching the top of the pane and a bright rim that fades towards the bottom
        val shine = if (C.dark) 0.10f else 0.45f
        m.background(Brush.verticalGradient(0f to Color.White.copy(alpha = shine), 0.35f to Color.Transparent))
            .border(1.2.dp, glassRim(), shape)
    } else m.border(1.dp, C.Line, shape)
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

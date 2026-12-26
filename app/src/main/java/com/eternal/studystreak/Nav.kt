package com.eternal.studystreak

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

data class Tab(val icon: ImageVector, val label: String)

/**
 * Swipeable pages with a floating bar. The highlight follows the finger, any page change can be grabbed
 * half-way, and the system back gesture previews the way home before committing to it.
 */
@Composable
fun PagedApp(tabs: List<Tab>, pager: PagerState, page: @Composable (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val back = remember { Animatable(0f) }
    PredictiveBackHandler(enabled = pager.currentPage != 0) { gesture ->
        try {
            gesture.collect { back.snapTo(it.progress) }
            scope.launch { back.animateTo(0f, spring(stiffness = 300f)) }
            scope.launch { pager.animateScrollToPage(0) }
        } catch (e: CancellationException) {
            scope.launch { back.animateTo(0f, spring(stiffness = 300f)) }
            throw e
        }
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        bottomBar = { FloatingBar(tabs, pager) { i ->
            scope.launch { pager.animateScrollToPage(i, animationSpec = spring(dampingRatio = 0.9f, stiffness = 180f)) }
        } }
    ) { pad ->
        Box(
            Modifier.padding(pad).graphicsLayer {
                val s = 1f - 0.08f * back.value
                scaleX = s
                scaleY = s
                translationX = back.value * 60.dp.toPx()
            }
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { it }) { i ->
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val away = ((pager.currentPage - i) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                        alpha = 1f - 0.25f * away
                        val s = 1f - 0.08f * away
                        scaleX = s
                        scaleY = s
                    }
                ) { page(i) }
            }
        }
    }
}

@Composable
private fun FloatingBar(tabs: List<Tab>, pager: PagerState, onSelect: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().clip(Squircle(28.dp)).background(C.Card)
                .then(
                    if (C.glass) Modifier.border(1.2.dp, glassRim(), Squircle(28.dp))
                    else Modifier.border(1.dp, C.Line, Squircle(28.dp))
                ).padding(6.dp)
        ) {
            val cell = maxWidth / tabs.size
            Box(
                Modifier
                    .offset {
                        val position = pager.currentPage + pager.currentPageOffsetFraction
                        androidx.compose.ui.unit.IntOffset((cell.toPx() * position).toInt(), 0)
                    }
                    .width(cell).height(54.dp).clip(Squircle(22.dp)).background(C.Soft)
            )
            Row(Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { i, t ->
                    val on = pager.currentPage == i
                    Column(
                        Modifier.weight(1f).height(54.dp).clip(Squircle(22.dp)).selectable(
                            selected = on, role = Role.Tab, indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        Ic(t.icon, if (on) C.Purple else C.Muted, 22.dp)
                        Text(
                            t.label, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 1,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            color = if (on) C.Ink else C.Muted
                        )
                    }
                }
            }
        }
    }
}

/** A page opened on top of the tabs. It slides in from the side and follows the back gesture out. */
@Composable
fun SubPage(open: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    val back = remember { Animatable(0f) }
    PredictiveBackHandler(enabled = open) { gesture ->
        try {
            gesture.collect { back.snapTo(it.progress) }
            onClose()
        } catch (e: CancellationException) {
            back.animateTo(0f, spring(stiffness = 300f))
            throw e
        }
    }
    LaunchedEffect(open) { if (open) back.snapTo(0f) }
    AnimatedVisibility(
        visible = open,
        enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 300f)) { it } + fadeIn(),
        exit = slideOutHorizontally(spring(stiffness = 300f)) { it } + fadeOut()
    ) {
        // the empty pointer input stops touches reaching the tabs underneath
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {}.graphicsLayer {
                translationX = back.value * 90.dp.toPx()
                val s = 1f - 0.06f * back.value
                scaleX = s
                scaleY = s
            }
        ) {
            Backdrop(Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) { content() }
        }
    }
}

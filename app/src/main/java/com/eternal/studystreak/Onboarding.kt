package com.eternal.studystreak

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Subject picker shared by onboarding and Settings. */
@Composable
fun TopicGrid(selected: Set<String>, onToggle: (String) -> Unit) {
    val names = Topics.packs.keys.toList()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { name ->
                    TopicChip(name, name in selected, Modifier.weight(1f)) { onToggle(name) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TopicChip(name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) C.Purple else C.Card, tween(250), label = "chip")
    val fg = if (on) C.OnAccent else C.Ink
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .clip(shape)
            .background(bg)
            .border(2.dp, C.Ink, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(on) {
            Row {
                Ic(Icons.Rounded.Check, fg, 18.dp)
                Spacer(Modifier.width(4.dp))
            }
        }
        Text(name, color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun Onboarding() {
    val ctx = LocalContext.current
    val p = Store.prefs
    var step by remember { mutableIntStateOf(0) }
    var topics by remember { mutableStateOf(p.topics) }
    var extra by remember { mutableStateOf("") }
    var goal by remember { mutableFloatStateOf(p.goalMin.toFloat()) }
    val resumes = resumeCounter.intValue
    val usage = remember(resumes) { Perms.usage(ctx) }
    val notif = remember(resumes) { Perms.notifListener(ctx) }
    val last = 3

    Column(
        Modifier
            .fillMaxSize()
            .background(C.Cream)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(last + 1) { i ->
                val w by animateDpAsState(if (i == step) 30.dp else 10.dp, tween(300), label = "dot")
                Box(
                    Modifier
                        .height(10.dp)
                        .width(w)
                        .clip(CircleShape)
                        .background(if (i <= step) C.Purple else C.Soft)
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        Spacer(Modifier.height(16.dp))

        Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (slideInHorizontally { it / 2 } + fadeIn(tween(300))) togetherWith
                        (slideOutHorizontally { -it / 2 } + fadeOut(tween(200)))
                },
                label = "steps"
            ) { s ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    when (s) {
                        0 -> {
                            Spacer(Modifier.height(40.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Pulse { m -> Ic(Icons.Rounded.LocalFireDepartment, C.Orange, 120.dp, m) }
                            }
                            Spacer(Modifier.height(24.dp))
                            Text(
                                "Welcome to StudyStreak", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold,
                                color = C.Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "It quietly works out when you are really studying, even with the app closed, and turns your minutes into streaks.",
                                fontSize = 16.sp, color = C.Ink, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        1 -> {
                            Text("What are you studying?", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Pick all that apply. The app uses this to recognise your kind of videos and PDFs.",
                                fontSize = 14.sp, color = C.Ink
                            )
                            Spacer(Modifier.height(14.dp))
                            TopicGrid(topics) { name ->
                                topics = if (name in topics) topics - name else topics + name
                            }
                            Spacer(Modifier.height(14.dp))
                            OutlinedTextField(
                                value = extra,
                                onValueChange = { extra = it },
                                label = { Text("Anything else? (comma separated)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        2 -> {
                            Text("Daily goal", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                            Spacer(Modifier.height(6.dp))
                            Text("Study this long each day to keep your streak going.", fontSize = 14.sp, color = C.Ink)
                            Spacer(Modifier.height(40.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    AnimatedNumber(goal.toInt(), 80.sp, C.Purple)
                                    Text("minutes a day", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = C.Ink)
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                            Slider(
                                value = goal,
                                onValueChange = { goal = it },
                                valueRange = 10f..240f,
                                steps = 22,
                                colors = SliderDefaults.colors(thumbColor = C.Ink, activeTrackColor = C.Purple)
                            )
                        }
                        else -> {
                            Text("Allow tracking", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Two permissions let StudyStreak see what you do. Nothing leaves your phone.",
                                fontSize = 14.sp, color = C.Ink
                            )
                            Spacer(Modifier.height(16.dp))
                            Pop(Modifier.fillMaxWidth()) {
                                PermRow("Usage access", "Which app is in front.", usage) {
                                    openSettings(ctx, android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                }
                                PermRow("Notification access", "YouTube title and play state, even with the screen off.", notif) {
                                    openSettings(ctx, android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "You can change all of this later in Settings.",
                                fontSize = 12.sp, color = C.Ink
                            )
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) {
                TextButton(onClick = { step-- }) { Text("Back", color = C.Ink, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (step < last) {
                        step++
                    } else {
                        p.topics = topics
                        val more = extra.trim().trim(',')
                        if (more.isNotBlank()) {
                            p.customStudy = if (p.customStudy.isBlank()) more else p.customStudy + "," + more
                        }
                        p.goalMin = goal.toInt()
                        Classifier.clearCache()
                        p.onboarded = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = C.Purple, contentColor = C.OnAccent)
            ) {
                Text(if (step < last) "Next" else "Start studying", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(6.dp))
                Ic(Icons.Rounded.ArrowForward, C.OnAccent, 18.dp)
            }
        }
    }
}

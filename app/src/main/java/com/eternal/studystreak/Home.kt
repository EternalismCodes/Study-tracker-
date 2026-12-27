package com.eternal.studystreak

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import java.time.LocalDate
import java.time.LocalTime

private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Quiet hours"
}

@Composable
fun HomeScreen(tick: Long, s: Stats, goal: Int, live: Live, missing: List<String>, onRevisit: () -> Unit, onFix: () -> Unit) {
    val p = Store.prefs
    val day = remember(tick) { LocalDate.now().toString() }
    val ytUsed = remember(tick) { Store.db.usage(day, "yt") / 60 }
    val webUsed = remember(tick) { Store.db.usage(day, "web") / 60 }
    val balance = remember(tick) { Xp.balance() }
    val wallet = remember(tick) { Store.prefs.passSec > 0 || Xp.freeLeftSec() == 0 }
    val due by produceState(emptyList<Due>(), tick / 60_000_000_000L, p.reviseOn) {
        value = if (p.reviseOn) withContext(Dispatchers.IO) { Revision.due() } else emptyList()
    }
    val asks by Ask.pending.collectAsState()
    var more by rememberSaveable { mutableStateOf(false) }
    var taps by rememberSaveable { mutableIntStateOf(0) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "head") {
            Column(Modifier.appear(0)) {
                Text(greeting(), fontSize = 14.sp, color = C.Muted)
                // the headline swaps between today's status and a study tip on each visit, or on tap
                val turn = resumeCounter.intValue + taps
                val line = if (turn % 2 == 0) Tips.at(turn / 2) else when {
                    s.todayMin >= goal -> "Today is done."
                    s.todayMin > 0 -> "${goal - s.todayMin} minutes to go."
                    else -> "A fresh page."
                }
                Crossfade(
                    line, Modifier.fillMaxWidth().clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null
                    ) { taps++ },
                    animationSpec = tween(400), label = "headline"
                ) { Title(it, 26.sp) }
            }
        }

        if (!p.trackingOn) {
            item(key = "paused") {
                val ctx = LocalContext.current
                Pop(Modifier.fillMaxWidth().appear(0), color = C.Lilac) {
                    Title("Paused until ${clockTime(p.pausedUntil)}", 18.sp)
                    Text("Nothing is tracked, read or shown. It resumes by itself. Resume early to get unused XP back.", fontSize = 13.sp, color = C.Muted)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { Pause.resume(ctx) }) { Text("Resume now") }
                }
            }
        }

        if (missing.isNotEmpty()) {
            item(key = "setup") {
                Pop(Modifier.fillMaxWidth().appear(0), color = C.Yellow, onClick = onFix) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ic(Icons.Rounded.Warning, C.Orange, 22.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Finish setup to start tracking", fontWeight = FontWeight.Bold)
                    }
                    Text("Still needed: ${missing.joinToString(", ")}. Tap to open Settings.", fontSize = 13.sp)
                }
            }
        }

        // 1. the biggest thing: today, and the button that moves it
        item(key = "hero") { Hero(s, goal, onFix) }

        items(asks.take(3), key = { it.id }) { q -> AskCard(q) }

        // 2. the streak and what to revise
        item(key = "second") {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StreakTile(s, Modifier.weight(1f).fillMaxHeight().appear(1))
                Pop(Modifier.weight(1f).fillMaxHeight().appear(2), color = C.Lilac) {
                    Text("Revise", fontSize = 13.sp, color = C.Muted)
                    if (due.isEmpty()) {
                        Title("All clear", 24.sp)
                        Text(
                            if (p.myClass == 0) "Set your class in Settings." else "Nothing is due today.",
                            fontSize = 12.sp, color = C.Muted
                        )
                    } else {
                        Title("${due.size} due", 30.sp)
                        due.take(2).forEach { Text(it.chapter, fontSize = 12.sp, maxLines = 2) }
                    }
                }
            }
        }

        // 3. the week
        item(key = "week") { WeekCard(s) }

        // 4. small numbers
        item(key = "small") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallTile("$balance", "XP", C.Peach, Modifier.weight(1f))
                SmallTile("${s.best}", "best streak", C.MintTint, Modifier.weight(1f))
                SmallTile("${s.weekMin}", "min this week", C.Soft, Modifier.weight(1f))
            }
        }

        if (live.status == "studying" || live.status == "distracted") {
            item(key = "live") { LiveCard(live) }
        }
        item(key = "revisit") {
            val spots = remember(tick) { Revisit.spots().size }
            val doubts = remember(tick) { Revisit.doubts().size }
            if (spots + doubts > 0) {
                Pop(Modifier.fillMaxWidth(), onClick = onRevisit) {
                    Text("Revisit", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("$spots hard part${if (spots == 1) "" else "s"}  |  $doubts doubt${if (doubts == 1) "" else "s"}", fontSize = 13.sp)
                }
            }
        }
        item(key = "bet") { BetCard(tick) }
        if (wallet) item(key = "wallet") { WalletCard(tick) }
        if (LocalDate.now().dayOfWeek == DayOfWeek.SUNDAY) {
            item(key = "report") { WeeklyReportCard(tick) }
        }
        item(key = "focus") { FocusCard(tick) }

        item(key = "more") {
            TextButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth()) {
                Text(if (more) "Show less" else "Budgets, level and badges", fontWeight = FontWeight.Bold)
            }
        }
        if (more) {
            if (p.advanced && (p.guardYt || p.guardWeb)) {
                item(key = "budget") {
                    Pop(Modifier.fillMaxWidth().appear(0)) {
                        SectionTitle(Icons.Rounded.Shield, "Non-study budget today")
                        if (p.guardYt) BudgetBar("Entertainment (YouTube, Instagram...)", ytUsed, p.ytLimitMin)
                        if (p.guardWeb) BudgetBar("Web and Google", webUsed, p.webLimitMin)
                    }
                }
            }
            item(key = "level") { LevelCard(s) }
        }
    }
}

@Composable
private fun Hero(s: Stats, goal: Int, onFix: () -> Unit) {
    val ctx = LocalContext.current
    val p = Store.prefs
    val prog by animateFloatAsState(
        (s.todayMin / goal.toFloat()).coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 40f), label = "hero"
    )
    val plan = focusChoice?.let { Focus.plan(it) } ?: Focus.plan()
    val on = C.OnAccent
    val deep = lerp(C.Purple, Color.Black, if (C.dark) 0.12f else 0.28f)
    Pop(Modifier.fillMaxWidth().appear(0), brush = Brush.linearGradient(listOf(C.Purple, deep))) {
        Text("Studied today", color = on.copy(alpha = 0.8f), fontSize = 14.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedNumber(s.todayMin, 104.sp, on)
            Spacer(Modifier.width(8.dp))
            Text("/ $goal min", color = on.copy(alpha = 0.8f), fontSize = 20.sp, modifier = Modifier.padding(bottom = 20.dp))
        }
        Box(Modifier.fillMaxWidth().height(14.dp).clip(Squircle(7.dp)).background(on.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxWidth(prog.coerceAtLeast(0.02f)).height(14.dp).clip(Squircle(7.dp)).background(on))
        }
        Spacer(Modifier.height(18.dp))
        val ready = p.advanced && Perms.accessibility(ctx) && p.trackingOn
        Button(
            onClick = {
                if (ready) {
                    Focus.start(plan)
                    FocusCamService.start(ctx)
                    Store.bump()
                } else onFix()
            },
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = Squircle(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = on, contentColor = C.Purple)
        ) {
            Ic(Icons.Rounded.PlayCircle, C.Purple, 24.dp)
            Spacer(Modifier.width(8.dp))
            Text(if (ready) "Start focus, ${plan.totalMin} min" else "Set up focus sessions", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StreakTile(s: Stats, modifier: Modifier) {
    Pop(modifier, color = C.Peach) {
        Text("Streak", fontSize = 13.sp, color = C.Muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pulse { m -> Ic(Icons.Rounded.LocalFireDepartment, C.Orange, 34.dp, m) }
            Spacer(Modifier.width(4.dp))
            AnimatedNumber(s.streak, 38.sp)
        }
        Text(
            when {
                s.todayState == DayState.COUNTED -> "Today counts."
                s.todayState == DayState.SAVED -> "Saved. Tomorrow adds a day."
                s.streak == 0 -> "Reach your goal to start one."
                s.saveToday -> "Study today to save it."
                else -> "Finish before midnight."
            }, fontSize = 12.sp, color = C.Muted
        )
    }
}

@Composable
private fun SmallTile(value: String, label: String, color: Color, modifier: Modifier) {
    Pop(modifier.appear(4), color = color) {
        Text(value, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, fontSize = 11.sp, color = C.Muted, maxLines = 1)
    }
}

@Composable
private fun WeekCard(s: Stats) {
    Pop(Modifier.fillMaxWidth().appear(3)) {
        Text("This week", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            s.week.forEachIndexed { i, d ->
                val fill by animateFloatAsState(
                    (d.min / d.goalMin.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f), spring(stiffness = 60f), label = "day"
                )
                val color = when (d.state) {
                    DayState.COUNTED -> C.Mint
                    DayState.SAVED -> C.Orange
                    DayState.NONE -> C.Purple.copy(alpha = 0.45f)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().height(64.dp).clip(Squircle(12.dp)).background(C.Soft)
                            .border(1.5.dp, if (i == s.week.lastIndex) C.Purple else Color.Transparent, Squircle(12.dp)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(Modifier.fillMaxWidth().height(64.dp * fill).background(color))
                    }
                    Text(d.label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${d.min}", fontSize = 10.sp, color = C.Muted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun LevelCard(s: Stats) {
    Pop(Modifier.fillMaxWidth().appear(1)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(Icons.Rounded.Star, C.Orange, 26.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Title(s.levelName, 20.sp)
                Text("${s.xpInLevel} of ${s.xpForLevel} minutes to the next level", fontSize = 12.sp, color = C.Muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(1, 3, 7, 14, 30, 100).forEach { m ->
                val got = s.best >= m
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(42.dp).clip(Squircle(14.dp)).background(if (got) C.Peach else C.Soft),
                        contentAlignment = Alignment.Center
                    ) {
                        Ic(if (got) Icons.Rounded.EmojiEvents else Icons.Rounded.Lock, if (got) C.Orange else C.Muted, 20.dp)
                    }
                    Text("$m d", fontSize = 11.sp, color = C.Muted)
                }
            }
        }
    }
}

@Composable
private fun LiveCard(live: Live) {
    val icon = when (live.status) {
        "studying" -> Icons.Rounded.School
        "distracted" -> Icons.Rounded.PlayCircle
        "other" -> Icons.Rounded.PhoneAndroid
        else -> Icons.Rounded.Bedtime
    }
    val text = when (live.status) {
        "studying" -> "Studying: ${live.label}"
        "distracted" -> "Not study: ${live.label}"
        "other" -> "Using ${live.label}"
        else -> "Nothing tracked right now"
    }
    val bg by animateColorAsState(
        when (live.status) {
            "studying" -> C.MintTint
            "distracted" -> C.Rose
            else -> C.Card
        }, label = "liveBg"
    )
    Pop(Modifier.fillMaxWidth().appear(3).animateContentSize(spring(stiffness = 300f)), color = bg) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(icon, C.Ink, 26.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Right now", fontSize = 12.sp, color = C.Muted)
                Text(text, fontWeight = FontWeight.Bold, maxLines = 2)
            }
        }
        if (live.status == "studying" || live.status == "distracted") {
            Spacer(Modifier.height(10.dp))
            Meter(live.score)
            if (live.tier.isNotBlank()) Text("Decided by: ${live.tier}", fontSize = 12.sp, color = C.Muted)
            if (live.status == "studying") {
                val chap by Chapters.now.collectAsState()
                if (chap.isNotBlank()) Text("Chapter: $chap", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

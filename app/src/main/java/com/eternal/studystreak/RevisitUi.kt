package com.eternal.studystreak

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

private fun openSearch(ctx: Context, title: String) {
    try {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(title)))
        )
    } catch (e: Exception) {
        // nothing can open the link
    }
}

/** Hard parts of lectures and saved doubts. */
@Composable
fun RevisitPage(tick: Long, onBack: () -> Unit) {
    val spots = remember(tick) { Revisit.spots() }
    val doubts = remember(tick) { Revisit.doubts() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = C.Ink) }
                Spacer(Modifier.width(4.dp))
                Text("Revisit", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.Ink)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(tab == 0, { tab = 0 }, { Text("Hard parts (${spots.size})") })
                FilterChip(tab == 1, { tab = 1 }, { Text("Doubts (${doubts.size})") })
            }
        }
        if (Coach.blocked) {
            item {
                Pop(Modifier.fillMaxWidth(), color = C.Rose) {
                    Text("Screen reading is off", fontWeight = FontWeight.Bold)
                    Text("Turn StudyStreak's accessibility service off and on again to allow it.", fontSize = 13.sp)
                }
            }
        }
        if (tab == 0) {
            if (spots.isEmpty()) {
                item {
                    Pop(Modifier.fillMaxWidth()) {
                        Text("Nothing yet", fontWeight = FontWeight.Bold)
                        Text(
                            "Rewind a lecture and the part you went back to lands here. Turn captions on and the spoken words are read too.",
                            fontSize = 13.sp
                        )
                    }
                }
            }
            items(spots, key = { it.id }) { s ->
                Pop(Modifier.fillMaxWidth()) {
                    Text("${Revisit.clock(s.from)} to ${Revisit.clock(s.to)}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = C.Purple)
                    Text(s.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        "Replayed ${s.replays} time${if (s.replays == 1) "" else "s"}" + if (s.channel.isNotBlank()) "  |  ${s.channel}" else "",
                        fontSize = 12.sp, color = C.Muted
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        s.summary.ifBlank {
                            when {
                                s.screen.length < 40 -> "Not enough text was on screen to summarise this part."
                                !Ai.ready() -> "Add an AI key in Settings to get a summary."
                                else -> "No summary yet."
                            }
                        },
                        fontSize = 13.sp
                    )
                    Row {
                        TextButton(onClick = { openSearch(ctx, s.title) }) { Text("Find video") }
                        if (s.summary.isBlank() && s.screen.length >= 40 && Ai.ready()) {
                            TextButton(onClick = { scope.launch { Revisit.summarise(s) } }) { Text("Summarise") }
                        }
                        TextButton(onClick = { Revisit.removeSpot(s.id) }) { Text("Got it") }
                    }
                }
            }
        } else {
            if (doubts.isEmpty()) {
                item {
                    Pop(Modifier.fillMaxWidth()) {
                        Text("No doubts saved", fontWeight = FontWeight.Bold)
                        Text("Pause a lecture or stay on a page, then tap the button that shows up.", fontSize = 13.sp)
                    }
                }
            }
            items(doubts, key = { it.id }) { d -> DoubtCard(d) }
        }
    }
}

@Composable
private fun DoubtCard(d: Doubt) {
    var open by rememberSaveable(d.id) { mutableStateOf(false) }
    var question by rememberSaveable(d.id) { mutableStateOf(d.question) }
    val image by produceState<android.graphics.Bitmap?>(null, open, d.image) {
        value = if (open && d.image.isNotBlank()) {
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(d.image) }
        } else null
    }
    Pop(Modifier.fillMaxWidth(), color = if (d.state == "teacher") C.Peach else C.Card, onClick = { open = !open }) {
        Text(d.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
            d.where + "  |  " + when (d.state) {
                "done" -> "answered"
                "teacher" -> "ask your teacher"
                "solving" -> "working it out"
                else -> "not answered"
            },
            fontSize = 12.sp, color = C.Muted
        )
        if (open) {
            image?.let {
                Spacer(Modifier.height(8.dp))
                Image(it.asImageBitmap(), "What was on screen", Modifier.fillMaxWidth().heightIn(max = 260.dp), contentScale = ContentScale.Fit)
            }
            Spacer(Modifier.height(8.dp))
            if (d.answer.isNotBlank()) Text(d.answer, fontSize = 13.sp)
            OutlinedTextField(
                value = question, onValueChange = { question = it.take(300) }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("What exactly is confusing?") }, shape = Squircle(16.dp)
            )
            Row {
                TextButton(onClick = {
                    // solved on the app's own scope, so leaving the page does not cancel it
                    Store.scope.launch { Revisit.solve(d.copy(question = question)) }
                }) { Text("Ask again") }
                TextButton(onClick = { Revisit.removeDoubt(d.id) }) { Text("Cleared") }
            }
        }
    }
}

/** Home: stake XP on doing something by a time today. */
@Composable
fun BetCard(tick: Long) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }
    val bet = remember(tick, now) { Bets.current() }
    val done by produceState(0L, tick, now, bet) {
        value = withContext(Dispatchers.IO) {
            Bets.settle()
            bet?.let { Bets.progressSec(it) } ?: 0L
        }
    }
    var open by rememberSaveable { mutableStateOf(false) }
    var subject by rememberSaveable { mutableStateOf("Anything") }
    var minutes by rememberSaveable { mutableIntStateOf(45) }
    var stake by rememberSaveable { mutableIntStateOf(20) }
    var deadline by rememberSaveable { mutableStateOf(0L) }
    val balance = remember(tick) { Xp.balance() }
    fun time(ms: Long) = DateFormat.getTimeFormat(ctx).format(java.util.Date(ms))

    Pop(Modifier.fillMaxWidth()) {
        if (bet != null && bet.state == "open") {
            Text("${bet.stake} XP says: ${bet.minutes} min of ${bet.subject.lowercase()} by ${time(bet.deadline)}", fontWeight = FontWeight.Bold)
            Text("${done / 60} of ${bet.minutes} min done. Keep it and you get ${bet.stake * 2} XP back.", fontSize = 13.sp)
            if (now - bet.placed < 120_000L) TextButton(onClick = { Bets.takeBack() }) { Text("Take it back") }
        } else if (bet != null) {
            Text(if (bet.state == "won") "Promise kept: +${bet.stake} XP" else "Promise missed: -${bet.stake} XP", fontWeight = FontWeight.Bold)
            Text("${bet.minutes} min of ${bet.subject.lowercase()} by ${time(bet.deadline)}", fontSize = 13.sp)
            TextButton(onClick = { Bets.clear() }) { Text("Done") }
        } else if (!open) {
            Text("Bet on yourself", fontWeight = FontWeight.Bold)
            Text("Stake XP on a promise. Keep it and the stake doubles.", fontSize = 13.sp)
            TextButton(onClick = {
                open = true
                val c = Calendar.getInstance()
                c.add(Calendar.HOUR_OF_DAY, 3)
                val end = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59) }
                deadline = minOf(c.timeInMillis, end.timeInMillis)
            }) { Text("Make a promise") }
        } else {
            Text("I will study", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Bets.SUBJECTS.take(4).forEach { s -> FilterChip(subject == s, { subject = s }, { Text(s, fontSize = 12.sp) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Bets.SUBJECTS.drop(4).forEach { s -> FilterChip(subject == s, { subject = s }, { Text(s, fontSize = 12.sp) }) }
            }
            Stepper("Minutes", minutes, 15, 15, 240) { minutes = it }
            Stepper("Stake (XP)", stake, 10, 10, 200) { stake = it }
            TextButton(onClick = {
                val c = Calendar.getInstance().apply { timeInMillis = deadline }
                TimePickerDialog(ctx, { _, h, m ->
                    deadline = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, h)
                        set(Calendar.MINUTE, m)
                        set(Calendar.SECOND, 0)
                    }.timeInMillis
                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), DateFormat.is24HourFormat(ctx)).show()
            }) { Text("Before ${time(deadline)}. Change") }
            val problem = when {
                stake > balance -> "You have $balance XP to stake."
                deadline - now < minutes * 60_000L -> "There is not enough time left for that."
                else -> ""
            }
            if (problem.isNotEmpty()) Text(problem, fontSize = 12.sp, color = C.Muted)
            Row {
                Button(enabled = problem.isEmpty(), onClick = {
                    if (Bets.place(subject, minutes, stake, deadline)) open = false
                }) { Text("Stake it") }
                TextButton(onClick = { open = false }) { Text("Not now") }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, step: Int, min: Int, max: Int, set: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        TextButton(onClick = { set((value - step).coerceAtLeast(min)) }) { Text("-", fontSize = 20.sp) }
        Text("$value", fontWeight = FontWeight.Bold)
        TextButton(onClick = { set((value + step).coerceAtMost(max)) }) { Text("+", fontSize = 20.sp) }
    }
}

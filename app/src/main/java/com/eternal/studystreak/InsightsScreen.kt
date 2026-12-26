package com.eternal.studystreak

import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun hm(min: Int): String = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"

@Composable
private fun Head(icon: ImageVector, text: String, tint: Color = C.Purple) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Ic(icon, tint, 26.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Ink)
    }
}

/** Vertical bars with the exact value printed above each bar. */
@Composable
fun NumberedBars(items: List<Pair<String, Int>>, color: Color, highlight: Int = -1, unit: String = "") {
    val max = maxOf(items.maxOfOrNull { it.second } ?: 0, 1)
    Row(
        Modifier.fillMaxWidth().height(150.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        items.forEachIndexed { i, (label, v) ->
            val h by animateDpAsState((90f * v / max).coerceAtLeast(3f).dp, tween(700, delayMillis = i * 70), label = "nb")
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$v$unit", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = C.Ink,
                    maxLines = 1, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .width(26.dp)
                        .height(h)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (i == highlight) C.Mint else color)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    label, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 2,
                    textAlign = TextAlign.Center, lineHeight = 11.sp
                )
            }
        }
    }
}

/** Horizontal ranking: name, a bar and the exact minutes. */
@Composable
private fun RankBars(items: List<Ranked>, color: Color) {
    val max = maxOf(items.maxOfOrNull { it.min } ?: 0, 1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEachIndexed { i, r ->
            val f by animateFloatAsState(r.min / max.toFloat(), tween(800, delayMillis = i * 80), label = "rank")
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(r.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(hm(r.min), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
                Spacer(Modifier.height(3.dp))
                Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(C.Soft)) {
                    Box(
                        Modifier
                            .fillMaxWidth(f.coerceAtLeast(0.03f))
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (i == 0) C.Orange else color)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(modifier: Modifier, value: Int, unit: String, label: String, bg: Color, index: Int) {
    Pop(modifier.appear(index), color = bg) {
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedNumber(value, 34.sp)
            Spacer(Modifier.width(4.dp))
            Text(unit, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun InsightsScreen(tick: Long) {
    var range by remember { mutableIntStateOf(1) }
    val loaded by produceState<Insights?>(null, tick, range) {
        value = withContext(Dispatchers.IO) { computeInsights(INSIGHT_DAYS[range]) }
    }
    val whenText = listOf("today", "the last 7 days", "the last 30 days")[range]

    val slide = slideFor(range)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Insights", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.Ink)
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("Today", "7 days", "30 days"), range) { range = it }
        }

        val ins = loaded
        if (ins == null) {
            item { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { repeat(4) { Skeleton(110.dp) } } }
            return@LazyColumn
        }

        item { WeeklyReportCard(tick) }

        item { NotesCard(tick) }

        item { ChapterBlock(tick) }

        if (ins.studyMin == 0) {
            item {
                Pop(slide.fillMaxWidth().appear(0), color = C.Soft) {
                    Text("No study time for $whenText yet", fontWeight = FontWeight.ExtraBold)
                    Text("Study for a few minutes and your patterns show up here.", fontSize = 13.sp)
                }
            }
            return@LazyColumn
        }

        item {
            Row(slide.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(Modifier.weight(1f), ins.studyMin, "min", "studied in total", C.MintTint, 0)
                StatTile(Modifier.weight(1f), ins.breaks, if (ins.breaks == 1) "break" else "breaks", "breaks taken", C.Yellow, 1)
            }
        }
        item {
            Row(slide.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(Modifier.weight(1f), ins.longestMin, "min", "longest focus stretch", C.Lilac, 2)
                StatTile(Modifier.weight(1f), ins.avgSessionMin, "min", "average stretch", C.Peach, 3)
            }
        }
        item {
            Text(
                "A break is a pause of 1 minute or more before studying in the same way again, " +
                    "or 2 minutes or more when you switch between YouTube, PDFs, apps and the web. " +
                    "${ins.sessions} focus stretch${if (ins.sessions == 1) "" else "es"} in $whenText.",
                fontSize = 12.sp
            )
        }

        item {
            Pop(slide.fillMaxWidth().appear(4)) {
                Head(Icons.Rounded.Schedule, "When you study best")
                Spacer(Modifier.height(6.dp))
                if (ins.bestHourLabel.isNotBlank()) {
                    Text(ins.bestHourLabel, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.Purple)
                    Text("${hm(ins.bestHourMin)} studied in that hour, your strongest in $whenText.", fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                val best = ins.periodMin.indices.maxByOrNull { ins.periodMin[it] } ?: -1
                NumberedBars(PERIODS.zip(ins.periodMin).map { (n, v) -> n.replace(" ", "\n") to v }, C.Purple, best, "m")
                Text("Minutes studied in each part of the day.", fontSize = 11.sp)
            }
        }

        if (ins.modes.isNotEmpty()) {
            item {
                Pop(slide.fillMaxWidth().appear(5)) {
                    Head(Icons.Rounded.Timer, "How you study")
                    Spacer(Modifier.height(10.dp))
                    RankBars(ins.modes.map { Ranked(modeName(it.name), it.min) }, C.Blue)
                }
            }
        }

        item {
            Pop(slide.fillMaxWidth().appear(6), color = C.MintTint) {
                Head(Icons.Rounded.School, "Subjects")
                Spacer(Modifier.height(6.dp))
                if (ins.subjects.isEmpty() || ins.taggedMin < 5) {
                    Text(
                        "Not enough data to tell yet. Subjects are read from video titles, PDF names and page titles.",
                        fontSize = 13.sp
                    )
                } else {
                    val top = ins.subjects.first()
                    val pct = top.min * 100 / maxOf(ins.taggedMin, 1)
                    Text("Most likely ${top.name}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                    Text("about $pct% of the time where a subject could be told (${hm(ins.taggedMin)}).", fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    RankBars(ins.subjects, C.Purple)
                }
            }
        }

        item {
            Pop(slide.fillMaxWidth().appear(7)) {
                Head(Icons.Rounded.PlayCircle, "Channels you learn from")
                Spacer(Modifier.height(10.dp))
                if (ins.channels.isEmpty()) {
                    Text("No study videos with a channel name yet.", fontSize = 13.sp)
                } else {
                    RankBars(ins.channels, C.Pink)
                }
            }
        }

        item {
            Text(
                "Insights are built on this phone from the time your tracker counted as studying. " +
                    "Fixing an entry in Activity updates them too.",
                fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun modeName(k: String) = when (k) {
    "YouTube" -> "YouTube"
    "PDF" -> "PDFs and books"
    "Web" -> "Websites"
    else -> "Study apps"
}


// ------------------------------------------------------------ chapters and strengths

/** Class 6 to 12 chips. */
@Composable
fun ClassChips(selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (6..12).forEach { c ->
            val on = c == selected
            Text(
                "Class $c", fontWeight = FontWeight.Bold, fontSize = 13.sp,
                color = if (on) C.OnAccent else C.Ink,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) C.Purple else C.Soft)
                    .clickable { onPick(c) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun CoverageRow(c: Coverage, index: Int) {
    val f by animateFloatAsState(if (c.total == 0) 0f else c.touched / c.total.toFloat(), tween(800, delayMillis = index * 80), label = "cov")
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(c.subject, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("${c.touched} / ${c.total} chapters", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(C.Soft)) {
            Box(Modifier.fillMaxWidth(f.coerceAtLeast(0.02f)).height(12.dp).clip(RoundedCornerShape(6.dp)).background(C.Blue))
        }
    }
}

@Composable
private fun StrengthRow(s: Strength, index: Int) {
    val f by animateFloatAsState(s.score / 100f, tween(900, delayMillis = index * 90), label = "str")
    val tone = when (s.label) {
        "Strong" -> C.Mint
        "Steady" -> C.Orange
        else -> C.Rose
    }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(s.subject, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(
                s.label, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = C.Ink,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(tone).padding(horizontal = 10.dp, vertical = 3.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("${s.score}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Purple)
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(C.Soft)) {
            Box(Modifier.fillMaxWidth(f.coerceAtLeast(0.02f)).height(12.dp).clip(RoundedCornerShape(6.dp)).background(C.Purple))
        }
        Text("${hm(s.min30)} in 30 days. ${s.note}.", fontSize = 11.sp)
    }
}

@Composable
fun ChapterBlock(tick: Long) {
    var cls by remember { mutableIntStateOf(Store.prefs.myClass) }
    val rep = remember(tick, cls) { Chapters.report() }
    val status by Chapters.status.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Pop(Modifier.fillMaxWidth().appear(0), color = if (cls == 0) C.Yellow else C.Card) {
            Head(Icons.Rounded.School, "Your class", if (cls == 0) C.Ink else C.Purple)
            Spacer(Modifier.height(4.dp))
            Text(
                if (cls == 0) "Pick your class so videos and PDFs can be matched to the right NCERT chapters."
                else "Videos and PDFs are matched to the Class $cls NCERT chapters.",
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            ClassChips(cls) {
                if (it != cls) {
                    Store.prefs.myClass = it
                    Chapters.onClassChanged()
                    cls = it
                }
            }
        }

        Pop(Modifier.fillMaxWidth().appear(1), color = C.Lilac) {
            Head(Icons.Rounded.MenuBook, "Chapter you are on")
            Spacer(Modifier.height(6.dp))
            val cur = rep.current
            if (cur == null) {
                Text(
                    "No chapter matched yet. Study a video or PDF whose title names a chapter" +
                        (if (cls == 0) ", and set your class above." else ", or press Match with AI below."),
                    fontSize = 13.sp
                )
            } else {
                Text(cur.chapter, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                Text("Class ${cur.cls}  |  ${cur.subject}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "${hm(cur.min)} on it so far, last studied ${if (rep.currentToday) "today" else cur.lastDay}.",
                    fontSize = 12.sp
                )
            }
        }

        if (rep.week.isNotEmpty()) {
            Pop(Modifier.fillMaxWidth().appear(2)) {
                Head(Icons.Rounded.Timer, "Chapters this week")
                Spacer(Modifier.height(10.dp))
                RankBars(rep.week.take(6).map { Ranked("${it.chapter} (${it.subject}, Class ${it.cls})", it.min) }, C.Blue)
            }
        }

        if (rep.coverage.any { it.touched > 0 } && rep.coverage.isNotEmpty()) {
            Pop(Modifier.fillMaxWidth().appear(3)) {
                Head(Icons.Rounded.School, "Syllabus covered")
                Text("A chapter counts once you have spent 10 minutes on it.", fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rep.coverage.forEachIndexed { i, c -> CoverageRow(c, i) }
                }
            }
        }

        Pop(Modifier.fillMaxWidth().appear(4), color = C.MintTint) {
            Head(Icons.Rounded.EmojiEvents, "Your strengths")
            Text(
                "Worked out from how much, how regularly and how deeply you study each subject, and how much of the " +
                    "syllabus you covered. It cannot see your test marks.",
                fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            if (rep.strengths.isEmpty()) {
                Text("Study for a while and your strong and weak subjects show up here.", fontSize = 13.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rep.strengths.forEachIndexed { i, s -> StrengthRow(s, i) }
                }
                val weak = rep.strengths.filter { it.label != "Strong" }.takeLast(2)
                if (rep.strengths.size >= 2 && weak.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Give more time to: " + weak.joinToString(", ") { it.subject } + ".",
                        fontWeight = FontWeight.ExtraBold, fontSize = 13.sp
                    )
                }
            }
        }

        if (rep.untaggedMin > 0 || status.isNotBlank()) UnmatchedCard(rep, status, tick)
    }
}

@Composable
private fun UnmatchedCard(rep: ChapterReport, status: String, tick: Long) {
    val busy by Chapters.matching.collectAsState()
    val items = remember(tick, rep) { Chapters.unmatched() }
    var all by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Chapters.Unmatched?>(null) }

    Pop(Modifier.fillMaxWidth().appear(5), color = C.Soft) {
        if (rep.untaggedMin > 0) {
            Text(
                "${hm(rep.untaggedMin)} of study is not matched to a chapter yet (${hm(rep.taggedMin)} is).",
                fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { Chapters.analyzeAll() }, enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = C.Purple, contentColor = C.OnAccent)
            ) { Text(if (busy) "Matching..." else "Match with AI") }
        }
        if (status.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(status, fontSize = 12.sp, color = C.Purple, fontWeight = FontWeight.Bold)
        }
        if (items.isNotEmpty() && Store.prefs.myClass != 0) {
            Spacer(Modifier.height(8.dp))
            Text("Tap one to pick its chapter yourself:", fontSize = 12.sp, color = C.Muted)
            (if (all) items.take(40) else items.take(5)).forEach { u ->
                Column(Modifier.fillMaxWidth().clickable { picking = u }.padding(vertical = 10.dp)) {
                    Text(u.label, fontSize = 13.sp, maxLines = 2)
                    Text("${hm(u.min)}" + if (u.tried) "  |  AI found no chapter" else "", fontSize = 11.sp, color = C.Muted)
                }
            }
            if (items.size > 5) TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show more (${items.size})") }
        }
    }

    picking?.let { u ->
        val chapters = remember { Ncert.forClass(Store.prefs.myClass) }
        var query by remember(u) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text(u.label, fontSize = 15.sp, maxLines = 2) },
            text = {
                Column {
                    OutlinedTextField(query, { query = it }, label = { Text("Search chapters") }, singleLine = true)
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        chapters.filter { "${it.subject} ${it.name}".contains(query, ignoreCase = true) }.forEach { c ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .clickable { Chapters.assign(u.label, c); picking = null }
                                    .padding(vertical = 10.dp)
                            ) {
                                Text(c.name, fontSize = 14.sp)
                                Text(c.subject, fontSize = 11.sp, color = C.Muted)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { Chapters.assign(u.label, null); picking = null }) { Text("Not a chapter") } },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } }
        )
    }
}

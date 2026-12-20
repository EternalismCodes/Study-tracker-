package com.eternal.studystreak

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
    val ins = remember(tick, range) { computeInsights(INSIGHT_DAYS[range]) }
    val whenText = listOf("today", "the last 7 days", "the last 30 days")[range]

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Insights", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("Today", "7 days", "30 days"), range) { range = it }
        }

        if (ins.studyMin == 0) {
            item {
                Pop(Modifier.fillMaxWidth().appear(0), color = C.Soft) {
                    Text("No study time for $whenText yet", fontWeight = FontWeight.ExtraBold)
                    Text("Study for a few minutes and your patterns show up here.", fontSize = 13.sp)
                }
            }
            return@LazyColumn
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(Modifier.weight(1f), ins.studyMin, "min", "studied in total", C.Mint, 0)
                StatTile(Modifier.weight(1f), ins.breaks, if (ins.breaks == 1) "break" else "breaks", "breaks taken", C.Yellow, 1)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(Modifier.weight(1f), ins.longestMin, "min", "longest focus stretch", Color(0xFFE6DBFF), 2)
                StatTile(Modifier.weight(1f), ins.avgSessionMin, "min", "average stretch", Color(0xFFFFE1D1), 3)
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
            Pop(Modifier.fillMaxWidth().appear(4)) {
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
                Pop(Modifier.fillMaxWidth().appear(5)) {
                    Head(Icons.Rounded.Timer, "How you study")
                    Spacer(Modifier.height(10.dp))
                    RankBars(ins.modes.map { Ranked(modeName(it.name), it.min) }, C.Blue)
                }
            }
        }

        item {
            Pop(Modifier.fillMaxWidth().appear(6), color = Color(0xFFD9FFF6)) {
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
            Pop(Modifier.fillMaxWidth().appear(7)) {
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

package com.eternal.studystreak

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

data class WeeklyReport(
    val totalMin: Int,
    val previousMin: Int,
    val goalDays: Int,
    val bestDay: String,
    val bestDayMin: Int,
    val bestHour: String,
    val subject: String,
    val funMin: Int,
    val grade: String,
    val tip: String
)

/** The last 7 days (today included) against the 7 before them. */
fun weeklyReport(): WeeklyReport {
    val days = Store.db.allDaily()
    val today = LocalDate.now()
    val goal = Store.prefs.goalMin
    val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
    fun min(d: LocalDate) = (days[d.toString()]?.studySec ?: 0) / 60
    val total = week.sumOf { min(it) }
    val previous = week.sumOf { min(it.minusDays(7)) }
    val goalDays = week.count { d ->
        val g = days[d.toString()]?.goalMin?.takeIf { it > 0 && d != today } ?: goal
        min(d) >= g
    }
    val best = week.maxByOrNull { min(it) } ?: today
    val ins = computeInsights(7)
    val funMin = week.sumOf { Store.db.usage(it.toString(), "yt") + Store.db.usage(it.toString(), "web") } / 60

    // half for days on goal, then total time, then not slipping from last week
    val score = 50.0 * goalDays / 7 +
        30.0 * minOf(1.0, total / (goal * 7.0).coerceAtLeast(1.0)) +
        20.0 * (if (previous == 0) (if (total > 0) 1.0 else 0.0) else minOf(1.0, total.toDouble() / previous))
    val grade = when {
        score >= 80 -> "A"
        score >= 65 -> "B"
        score >= 45 -> "C"
        else -> "D"
    }
    val tip = when {
        total == 0 -> "Start with one short focus session today."
        goalDays < 4 -> "Aim to hit your goal on ${goalDays + 1} days next week."
        funMin > total -> "Entertainment and browsing beat study time this week. Try lowering a limit."
        total < previous -> "You studied ${previous - total} min less than the week before. Win it back."
        else -> "Strong week. Keep the same hours."
    }
    return WeeklyReport(
        total, previous, goalDays,
        best.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()), min(best),
        ins.bestHourLabel, ins.subjects.firstOrNull()?.name ?: "", funMin, grade, tip
    )
}

private fun change(r: WeeklyReport): String = when {
    r.previousMin == 0 -> "first week on record"
    r.totalMin >= r.previousMin -> "+${r.totalMin - r.previousMin} min on the week before"
    else -> "-${r.previousMin - r.totalMin} min on the week before"
}

private fun lines(r: WeeklyReport): List<String> = listOfNotNull(
    "Studied ${r.totalMin} min (${change(r)})",
    "Goal reached on ${r.goalDays} of 7 days",
    if (r.bestDayMin > 0) "Best day: ${r.bestDay}, ${r.bestDayMin} min" else null,
    if (r.bestHour.isNotBlank()) "Best hour: ${r.bestHour}" else null,
    if (r.subject.isNotBlank()) "Most studied: ${r.subject}" else null,
    "Limited entertainment and browsing: ${r.funMin} min"
)

@Composable
fun WeeklyReportCard(tick: Long) {
    val ctx = LocalContext.current
    val r = remember(tick) { weeklyReport() }
    Pop(Modifier.fillMaxWidth(), color = C.Yellow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.grade, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold, color = C.Purple)
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Weekly report card", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Ink)
                Text("Last 7 days", fontSize = 12.sp, color = C.Ink)
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            lines(r).forEach { Text(it, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.Ink) }
        }
        Spacer(Modifier.height(6.dp))
        Text(r.tip, fontSize = 13.sp, color = C.Purple, fontWeight = FontWeight.Bold)
        TextButton(onClick = {
            val text = "My StudyStreak week: grade ${r.grade}\n" + lines(r).dropLast(1).joinToString("\n")
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            ctx.startActivity(Intent.createChooser(send, "Share your report"))
        }) { Text("Share") }
    }
}

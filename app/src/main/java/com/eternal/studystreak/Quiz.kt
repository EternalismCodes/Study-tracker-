package com.eternal.studystreak

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.time.LocalDate

data class QuizQ(val question: String, val options: List<String>, val answer: Int)

/** Experimental: three questions from the AI provider about what was just studied. */
object Quiz {
    const val XP_EACH = 5

    fun ready(): Boolean {
        val p = Store.prefs
        return p.quizOn && p.apiKey.isNotBlank() && p.quizDoneFor != p.focusEndedAt && topic() != null
    }

    /** The chapter (or title) that took most of the time in the session that just ended. */
    fun topic(): String? {
        val end = Store.prefs.focusEndedAt
        val since = end - 3 * 3600_000L
        return Store.db.segs(LocalDate.now().toString())
            .filter { it.mode != "App" && it.mode != "Book" && it.end >= since }
            .groupBy { s -> Chapters.find(s.label)?.takeIf { it.matched }?.let { "${it.chapter} (Class ${it.cls} ${it.subject})" } ?: s.label }
            .maxByOrNull { group -> group.value.sumOf { it.end - it.start } }?.key
    }

    fun reward(correct: Int) {
        val p = Store.prefs
        p.quizDoneFor = p.focusEndedAt
        p.xpBonusSec = p.xpBonusSec + correct * XP_EACH * 60
        Store.bump()
    }
}

@Composable
fun QuizDialog(onClose: () -> Unit) {
    val topic = remember { Quiz.topic() ?: "" }
    var questions by remember { mutableStateOf<List<QuizQ>?>(null) }
    var error by remember { mutableStateOf("") }
    var index by remember { mutableIntStateOf(0) }
    var picked by remember { mutableIntStateOf(-1) }
    var correct by remember { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = ""
        questions = Ai.quiz(topic)
        if (questions == null) error = "The provider did not send a usable quiz."
    }
    val list = questions
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (list != null && index >= list.size) "$correct of ${list.size} right" else "Quick check (experimental)") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when {
                    error.isNotBlank() -> Text(error)
                    list == null -> {
                        Text("Writing three questions on $topic...", fontSize = 13.sp)
                        repeat(3) {
                            Skeleton(44.dp)
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    index >= list.size -> Text("+${correct * Quiz.XP_EACH} XP. AI questions can be wrong, so check your book if one looked odd.")
                    else -> {
                        val q = list[index]
                        Text(q.question, fontWeight = FontWeight.Bold)
                        q.options.forEachIndexed { i, option ->
                            val mark = when {
                                picked < 0 -> ""
                                i == q.answer -> "  (right answer)"
                                i == picked -> "  (your answer)"
                                else -> ""
                            }
                            OutlinedButton(
                                onClick = { if (picked < 0) { picked = i; if (i == q.answer) correct++ } },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(option + mark) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                error.isNotBlank() -> TextButton(onClick = { attempt++ }) { Text("Try again") }
                list != null && index >= list.size -> TextButton(onClick = onClose) { Text("Done") }
                list != null && picked >= 0 -> TextButton(onClick = {
                    index++
                    picked = -1
                    if (index >= list.size) Quiz.reward(correct)
                }) { Text("Next") }
            }
        },
        dismissButton = { if (list == null || index < list.size) TextButton(onClick = onClose) { Text("Close") } }
    )
}

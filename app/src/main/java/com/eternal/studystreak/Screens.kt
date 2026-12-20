package com.eternal.studystreak

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

// ------------------------------------------------------------------ HOME

@Composable
fun HomeScreen(s: Stats, goal: Int, live: Live, missing: List<String>, onFix: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("StudyStreak ✨", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
        }

        if (missing.isNotEmpty()) {
            item {
                Pop(Modifier.fillMaxWidth(), color = C.Yellow, onClick = onFix) {
                    Text("⚠️ Finish setup to start tracking", fontWeight = FontWeight.ExtraBold, color = C.Ink)
                    Spacer(Modifier.height(4.dp))
                    Text("Still needed: ${missing.joinToString(", ")}. Tap to open Settings.", color = C.Ink)
                }
            }
        }

        // streak
        item {
            Pop(
                Modifier.fillMaxWidth(),
                brush = Brush.horizontalGradient(listOf(C.Pink, C.Orange))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🔥", fontSize = 56.sp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "${s.streak} day${if (s.streak == 1) "" else "s"}",
                            fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = Color.White
                        )
                        Text("current streak · best ${s.best}", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // today ring
        item {
            Pop(Modifier.fillMaxWidth()) {
                Text("Today", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                val prog by animateFloatAsState(
                    targetValue = (s.todayMin / goal.toFloat()).coerceIn(0f, 1f),
                    animationSpec = tween(900),
                    label = "ring"
                )
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val sw = 24.dp.toPx()
                            val tl = Offset(sw / 2, sw / 2)
                            val sz = Size(size.width - sw, size.height - sw)
                            drawArc(C.Soft, -90f, 360f, false, topLeft = tl, size = sz,
                                style = Stroke(sw, cap = StrokeCap.Round))
                            drawArc(
                                if (s.todayMin >= goal) C.Mint else C.Purple, -90f, 360f * prog, false,
                                topLeft = tl, size = sz, style = Stroke(sw, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${s.todayMin}", fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                            Text("of $goal min", color = C.Ink)
                        }
                    }
                }
                if (s.todayMin >= goal) {
                    Spacer(Modifier.height(8.dp))
                    Text("🎉 Goal smashed! Streak secured.", fontWeight = FontWeight.Bold, color = C.Purple)
                }
            }
        }

        // live
        item {
            val (emoji, text, color) = when (live.status) {
                "studying" -> Triple("📖", "Studying: ${live.label}", C.Mint)
                "distracted" -> Triple("🎬", "Not study: ${live.label}", C.Soft)
                "other" -> Triple("📱", "Using ${live.label}", C.Soft)
                else -> Triple("😴", "Nothing tracked right now", C.Soft)
            }
            Pop(Modifier.fillMaxWidth(), color = color) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(emoji, fontSize = 30.sp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Right now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(text, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                    }
                }
            }
        }

        // level
        item {
            Pop(Modifier.fillMaxWidth(), color = C.Yellow) {
                Text(s.levelName, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text("${s.totalMin} XP total · 1 minute = 1 XP", fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color.White)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((s.xpInLevel / s.xpForLevel.toFloat()).coerceIn(0.02f, 1f))
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(C.Purple)
                    )
                }
            }
        }

        // week
        item {
            Pop(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("This week", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text("${s.weekMin} min", fontWeight = FontWeight.Bold, color = C.Purple)
                }
                Spacer(Modifier.height(10.dp))
                val maxMin = maxOf(s.week.maxOf { it.min }, goal, 1)
                Row(
                    Modifier.fillMaxWidth().height(130.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    s.week.forEach { d ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .width(28.dp)
                                    .height((90f * d.min / maxMin).coerceAtLeast(4f).dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (d.min >= goal) C.Mint else C.Purple)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(d.label, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // milestones
        item {
            Pop(Modifier.fillMaxWidth()) {
                Text("Streak badges", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(3, 7, 14, 30, 100).forEach { m ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (s.best >= m) "🏅" else "🔒", fontSize = 28.sp)
                            Text("$m d", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------- ACTIVITY

private fun kindEmoji(kind: String) = when (kind) {
    "YouTube" -> "▶️"
    "PDF" -> "📄"
    "Web" -> "🌐"
    else -> "📱"
}

@Composable
fun ActivityScreen(tick: Long) {
    var offset by remember { mutableIntStateOf(0) }
    val day = LocalDate.now().minusDays(offset.toLong()).toString()
    val rows = remember(tick, day) { Store.db.logs(day) }
    var picked by remember { mutableStateOf<LogRow?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Activity 📜", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Today", "Yesterday", "2 days ago").forEachIndexed { i, label ->
                    Button(
                        onClick = { offset = i },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (offset == i) C.Purple else C.Soft,
                            contentColor = if (offset == i) Color.White else C.Ink
                        )
                    ) { Text(label) }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Tap an entry if the app got it wrong. It learns from your corrections.", fontSize = 12.sp)
        }
        if (rows.isEmpty()) {
            item {
                Pop(Modifier.fillMaxWidth(), color = C.Soft) {
                    Text("Nothing here yet 🌱", fontWeight = FontWeight.ExtraBold)
                    Text("Play a lecture, open a PDF or a study app and it will show up.")
                }
            }
        }
        items(rows, key = { it.id }) { r ->
            Pop(Modifier.fillMaxWidth(), color = if (r.study) Color(0xFFD9FFF6) else Color.White, onClick = { picked = r }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(kindEmoji(r.kind), fontSize = 26.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, fontWeight = FontWeight.Bold, maxLines = 2)
                        Text("${r.seconds / 60} min ${r.seconds % 60}s · ${r.tier}", fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (r.study) "STUDY" else "NOT STUDY",
                        fontWeight = FontWeight.ExtraBold, fontSize = 11.sp,
                        color = if (r.study) C.Ink else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (r.study) C.Mint else C.Pink)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    picked?.let { r ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Was this studying?") },
            text = { Text(r.title) },
            confirmButton = {
                TextButton(onClick = {
                    Store.db.correct(r.id, "STUDY")
                    Classifier.learn(r.title, true)
                    Store.bump()
                    picked = null
                }) { Text("Yes, study 📖") }
            },
            dismissButton = {
                TextButton(onClick = {
                    Store.db.correct(r.id, "NOT_STUDY")
                    Classifier.learn(r.title, false)
                    Store.bump()
                    picked = null
                }) { Text("No, not study 🎬") }
            }
        )
    }
}

// --------------------------------------------------------------- SOURCES

private data class AppInfo(val pkg: String, val label: String, val icon: ImageBitmap?)

@Composable
fun SourcesScreen(tick: Long) {
    val ctx = LocalContext.current
    val apps by produceState(emptyList<AppInfo>()) {
        value = withContext(Dispatchers.Default) {
            val pm = ctx.packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(i, 0)
                .map { it.activityInfo.packageName }
                .distinct()
                .filter { it != ctx.packageName }
                .mapNotNull { pkg ->
                    try {
                        val label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                        val icon = try {
                            pm.getApplicationIcon(pkg).toBitmap(72, 72).asImageBitmap()
                        } catch (e: Exception) {
                            null
                        }
                        AppInfo(pkg, label, icon)
                    } catch (e: Exception) {
                        null
                    }
                }
                .sortedBy { it.label.lowercase() }
        }
    }
    val p = Store.prefs
    var selected by remember(tick) { mutableStateOf(p.studyApps) }
    var pdfs by remember(tick) { mutableStateOf(p.pdfViewers) }
    var query by remember { mutableStateOf("") }

    val installedPdf = apps.filter { it.pkg in Known.pdfViewers }
    val suggestions = apps.filter { it.pkg in Known.presets && it.pkg !in selected }
    val filtered = apps.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Sources 📚", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            Text("Every minute in a study app counts as studying.", fontSize = 13.sp)
        }

        if (suggestions.isNotEmpty()) {
            item {
                Pop(Modifier.fillMaxWidth(), color = C.Yellow) {
                    Text("✨ Study apps found on your phone", fontWeight = FontWeight.ExtraBold)
                    Text(suggestions.joinToString(", ") { it.label }, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val n = selected + suggestions.map { it.pkg }
                            selected = n
                            p.studyApps = n
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = C.Ink, contentColor = Color.White)
                    ) { Text("Add all ${suggestions.size}") }
                }
            }
        }

        item {
            Pop(Modifier.fillMaxWidth()) {
                Text("📄 PDF & book readers", fontWeight = FontWeight.ExtraBold)
                Text(
                    "Time in these counts when the PDF looks like study material. " +
                        "Turn on advanced mode in Settings so the open file can be checked.",
                    fontSize = 12.sp
                )
                if (installedPdf.isEmpty()) {
                    Text("No known PDF reader found. Add yours in the list below as a study app.", fontSize = 12.sp)
                }
                installedPdf.forEach { a ->
                    ToggleRow(a.label, a.icon, a.pkg in pdfs) { on ->
                        val n = if (on) pdfs + a.pkg else pdfs - a.pkg
                        pdfs = n
                        p.pdfViewers = n
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search all apps") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filtered, key = { it.pkg }) { a ->
            ToggleRow(a.label, a.icon, a.pkg in selected) { on ->
                val n = if (on) selected + a.pkg else selected - a.pkg
                selected = n
                p.studyApps = n
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, icon: ImageBitmap?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Image(icon, contentDescription = null, modifier = Modifier.size(36.dp).clip(CircleShape))
        } else {
            Box(Modifier.size(36.dp).clip(CircleShape).background(C.Soft), contentAlignment = Alignment.Center) {
                Text(label.take(1).uppercase(), fontWeight = FontWeight.ExtraBold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = C.Purple, checkedThumbColor = Color.White)
        )
    }
}

// -------------------------------------------------------------- SETTINGS

private fun openSettings(ctx: Context, action: String) {
    try {
        ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
private fun PermRow(title: String, desc: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✅" else "⭕", fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.ExtraBold)
            Text(desc, fontSize = 12.sp)
        }
        if (!ok) {
            Button(
                onClick = onFix,
                colors = ButtonDefaults.buttonColors(containerColor = C.Purple, contentColor = Color.White)
            ) { Text("Allow") }
        }
    }
}

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.ExtraBold)
            Text(desc, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = C.Purple, checkedThumbColor = Color.White)
        )
    }
}

@Composable
fun SettingsScreen(resumes: Int) {
    val ctx = LocalContext.current
    val p = Store.prefs
    var goal by remember { mutableFloatStateOf(p.goalMin.toFloat()) }
    var adv by remember { mutableStateOf(p.advanced) }
    var unknownStudy by remember { mutableStateOf(p.unknownAsStudy) }
    var pdfUnverified by remember { mutableStateOf(p.countUnverifiedPdf) }
    var useLlm by remember { mutableStateOf(p.useLlm) }
    var apiKey by remember { mutableStateOf(p.apiKey) }
    var kwStudy by remember { mutableStateOf(p.customStudy) }
    var kwOther by remember { mutableStateOf(p.customOther) }

    val usage = remember(resumes) { Perms.usage(ctx) }
    val notif = remember(resumes) { Perms.notifListener(ctx) }
    val acc = remember(resumes) { Perms.accessibility(ctx) }
    val batt = remember(resumes) { Perms.battery(ctx) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text("Settings ⚙️", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold) }

        item {
            Pop(Modifier.fillMaxWidth(), color = C.Yellow) {
                Text("🎯 Daily goal", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text("${goal.toInt()} minutes of studying keeps your streak alive", fontSize = 13.sp)
                Slider(
                    value = goal,
                    onValueChange = { goal = it },
                    onValueChangeFinished = { p.goalMin = goal.toInt() },
                    valueRange = 10f..240f,
                    steps = 22,
                    colors = SliderDefaults.colors(thumbColor = C.Ink, activeTrackColor = C.Purple)
                )
            }
        }

        item {
            Pop(Modifier.fillMaxWidth()) {
                Text("🔑 Permissions", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                PermRow("Usage access", "Needed to know which app is in front.", usage) {
                    openSettings(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS)
                }
                PermRow("Notification access", "Lets StudyStreak read the YouTube title and play state, even with the screen off.", notif) {
                    openSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                }
                PermRow("Battery: unrestricted", "Stops Android from killing the tracker in the background.", batt) {
                    openSettings(ctx, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                }
            }
        }

        item {
            Pop(Modifier.fillMaxWidth()) {
                Text("🧪 Detection mode", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                SwitchRow(
                    "Advanced mode",
                    "Reads the visible title of PDF viewers and browsers (Accessibility Service) so PDFs and web pages can be verified as study material. Text stays on your phone and is never saved.",
                    adv
                ) {
                    adv = it
                    p.advanced = it
                    Classifier.clearCache()
                    if (it && !Perms.accessibility(ctx)) openSettings(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS)
                }
                if (adv) {
                    PermRow("Accessibility service", "Enable StudyStreak in Accessibility settings.", acc) {
                        openSettings(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    }
                }
                SwitchRow(
                    "Count unverified PDFs",
                    "In basic mode the open file is unknown. On: PDF reader time counts as study. Off: it does not.",
                    pdfUnverified
                ) {
                    pdfUnverified = it
                    p.countUnverifiedPdf = it
                }
                SwitchRow(
                    "Unsure counts as study",
                    "When a title is too vague to classify, count it as studying.",
                    unknownStudy
                ) {
                    unknownStudy = it
                    p.unknownAsStudy = it
                    Classifier.clearCache()
                }
            }
        }

        item {
            Pop(Modifier.fillMaxWidth()) {
                Text("🤖 AI help (optional)", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(
                    "Order: your corrections, keywords, on-device learning, then AI for the unclear ones. " +
                        "Only the title or file name is sent, only when the first three are unsure.",
                    fontSize = 12.sp
                )
                SwitchRow("Use cloud AI for unclear titles", "Uses your own Anthropic API key.", useLlm) {
                    useLlm = it
                    p.useLlm = it
                    Classifier.clearCache()
                }
                if (useLlm) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            p.apiKey = it
                        },
                        label = { Text("Anthropic API key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Pop(Modifier.fillMaxWidth()) {
                Text("🏷️ My keywords", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text("Comma separated. These count extra strongly.", fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = kwStudy,
                    onValueChange = {
                        kwStudy = it
                        p.customStudy = it
                        Classifier.clearCache()
                    },
                    label = { Text("Study words (e.g. oneshot, pw, alakh)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = kwOther,
                    onValueChange = {
                        kwOther = it
                        p.customOther = it
                        Classifier.clearCache()
                    },
                    label = { Text("Not-study words (e.g. vlog, gameplay)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            Text(
                "Everything is stored on this phone. StudyStreak has no account and no server.",
                fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

package com.eternal.studystreak

import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import android.content.Context
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// ------------------------------------------------------------ shared bits

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().clip(Squircle(18.dp)).background(C.Soft).padding(4.dp)) {
        val cell = maxWidth / options.size
        val x by animateDpAsState(cell * selected, spring(dampingRatio = 0.75f, stiffness = 350f), label = "seg")
        Box(Modifier.offset(x = x).width(cell).height(44.dp).clip(Squircle(14.dp)).background(C.Purple))
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                val color by animateColorAsState(if (i == selected) C.OnAccent else C.Ink, tween(200), label = "segText")
                Box(
                    Modifier.weight(1f).height(44.dp).clip(Squircle(14.dp)).clickable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = color)
                }
            }
        }
    }
}

/** Content below a tab strip slides in from the side you moved towards. */
@Composable
fun slideFor(index: Int): Modifier {
    val x = remember { Animatable(0f) }
    var last by remember { mutableIntStateOf(index) }
    LaunchedEffect(index) {
        if (index != last) {
            val from = if (index > last) 1f else -1f
            last = index
            x.snapTo(from)
            x.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 260f))
        }
    }
    return Modifier.graphicsLayer {
        translationX = x.value * size.width * 0.6f
        alpha = 1f - kotlin.math.abs(x.value).coerceAtMost(1f) * 0.7f
    }
}

@Composable
fun SectionTitle(icon: ImageVector, text: String, tint: Color = C.Purple) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Ic(icon, tint, 26.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Ink)
    }
}

@Composable
fun BudgetBar(label: String, usedMin: Int, limitMin: Int) {
    val frac = if (limitMin <= 0) 1f else (usedMin / limitMin.toFloat()).coerceIn(0f, 1f)
    val f by animateFloatAsState(frac, tween(800), label = "budget")
    val col = if (frac >= 0.8f) C.Pink else C.Blue
    Column(Modifier.padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("$usedMin / $limitMin min", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(C.Soft)) {
            Box(
                Modifier
                    .fillMaxWidth(f.coerceAtLeast(0.02f))
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(col)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/** The engine could not decide, so it asks. Answers are remembered and fix the time already booked. */
@Composable
fun AskCard(q: Question) {
    val ctx = LocalContext.current
    Pop(Modifier.fillMaxWidth().appear(0), color = C.Yellow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(Icons.Rounded.Psychology, C.Ink, 26.dp)
            Spacer(Modifier.width(8.dp))
            Text("Not sure about this one. Was it studying?", fontWeight = FontWeight.ExtraBold, color = C.Ink)
        }
        Spacer(Modifier.height(6.dp))
        Text(q.shown, fontSize = 13.sp, maxLines = 3)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { Ask.answer(ctx, q, true) },
                colors = ButtonDefaults.buttonColors(containerColor = C.Purple, contentColor = C.OnAccent)
            ) { Text("Study") }
            Button(
                onClick = { Ask.answer(ctx, q, false) },
                colors = ButtonDefaults.buttonColors(containerColor = C.Ink, contentColor = C.Cream)
            ) { Text("Not study") }
            TextButton(onClick = { Ask.dismiss(q) }) { Text("Skip", color = C.Ink) }
        }
    }
}

// -------------------------------------------------------------- ACTIVITY

private fun kindIcon(kind: String): ImageVector = when (kind) {
    "YouTube" -> Icons.Rounded.PlayCircle
    "PDF" -> Icons.Rounded.PictureAsPdf
    "Book" -> Icons.Rounded.School
    "Web" -> Icons.Rounded.Language
    else -> Icons.Rounded.PhoneAndroid
}

@Composable
fun ActivityScreen(tick: Long) {
    var offset by remember { mutableIntStateOf(0) }
    val day = LocalDate.now().minusDays(offset.toLong()).toString()
    val all = remember(tick, day) { Store.db.logs(day) }
    var picked by remember { mutableStateOf<LogRow?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember(day) { mutableStateOf(setOf<Long>()) }
    val hidden by PendingDelete.ids.collectAsState()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    // commas separate keywords; an entry matching any one of them is shown
    val words = query.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val present = all.filter { it.id !in hidden }
    val rows = present.filter { r ->
        (filter == 0 || r.study == (filter == 1)) &&
            (words.isEmpty() || words.any { r.title.contains(it, ignoreCase = true) })
    }
    val filtering = filter != 0 || words.isNotEmpty()
    // entries filtered out of sight must never be deleted by accident
    LaunchedEffect(filter, query) { selected = emptySet() }

    val slide = slideFor(offset)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Activity", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.Ink)
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("Today", "Yesterday", "2 days ago"), offset) { offset = it }
            Spacer(Modifier.height(8.dp))
            Segmented(listOf("All", "Study", "Not study"), filter) { filter = it }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, shape = Squircle(18.dp),
                placeholder = { Text("Keywords, separated by commas") },
                trailingIcon = if (query.isEmpty()) null else ({ TextButton(onClick = { query = "" }) { Text("Clear") } })
            )
            if (filtering && rows.isNotEmpty()) {
                Text(
                    "${rows.size} of ${present.size} entries  |  ${rows.sumOf { it.seconds } / 60} min",
                    fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
            }
            Text(
                if (selecting) "Tap entries to select them." else "Tap an entry if the app got it wrong. It learns from your corrections.",
                fontSize = 12.sp
            )
            if (rows.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { selecting = !selecting; selected = emptySet() }) {
                        Text(if (selecting) "Cancel" else "Select", fontWeight = FontWeight.Bold)
                    }
                    if (selecting) {
                        TextButton(onClick = {
                            selected = if (selected.size == rows.size) emptySet() else rows.map { it.id }.toSet()
                        }) { Text("All") }
                        TextButton(onClick = { PendingDelete.start(selected); selected = emptySet(); selecting = false }, enabled = selected.isNotEmpty()) {
                            Text("Delete (${selected.size})", color = C.Pink, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
        if (hidden.isNotEmpty()) {
            item(key = "undo") {
                Pop(Modifier.fillMaxWidth(), color = C.Rose) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Deleted ${hidden.size}. Their time leaves your totals.", Modifier.weight(1f), fontSize = 13.sp)
                        TextButton(onClick = { PendingDelete.undo() }) { Text("Undo", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            item {
                Pop(Modifier.fillMaxWidth().appear(0), color = C.Soft) {
                    val noMatch = filtering && present.isNotEmpty()
                    Text(if (noMatch) "No matches" else "Nothing here yet", fontWeight = FontWeight.ExtraBold)
                    Text(
                        if (noMatch) "Try another filter or keyword."
                        else "Play a lecture, open a PDF or a study app and it will show up."
                    )
                }
            }
        }
        itemsIndexed(rows, key = { _, r -> r.id }) { i, r ->
            Pop(
                Modifier.fillMaxWidth().then(slide).appear(i),
                color = if (r.id in selected) C.Rose else if (r.study) C.MintTint else C.Card,
                onClick = {
                    if (selecting) selected = if (r.id in selected) selected - r.id else selected + r.id
                    else picked = r
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ic(kindIcon(r.kind), if (r.study) C.Purple else C.Pink, 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, fontWeight = FontWeight.Bold, maxLines = 2)
                        Text("${r.seconds / 60} min ${r.seconds % 60}s  |  ${r.tier}", fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (r.study) "STUDY" else "NOT STUDY",
                        fontWeight = FontWeight.ExtraBold, fontSize = 11.sp,
                        color = C.OnAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (r.study) C.Mint else C.Pink)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Meter(r.score, showLabels = false, barHeight = 8.dp)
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
                    Store.db.correct(r.id, "STUDY", Store.prefs.goalMin)
                    Classifier.learn(r.title, true)
                    Ask.note(Ask.about(r.kind, r.title), "STUDY")
                    if (r.kind == "PDF") PdfIndex.setVerdict(r.title, true)
                    Store.bump()
                    picked = null
                }) { Text("Yes, study") }
            },
            dismissButton = {
                TextButton(onClick = {
                    Store.db.correct(r.id, "NOT_STUDY", Store.prefs.goalMin)
                    Classifier.learn(r.title, false)
                    Ask.note(Ask.about(r.kind, r.title), "NOT_STUDY")
                    if (r.kind == "PDF") PdfIndex.setVerdict(r.title, false)
                    Store.bump()
                    picked = null
                }) { Text("No, not study") }
            }
        )
    }
}

// --------------------------------------------------------------- SOURCES

private data class AppInfo(val pkg: String, val label: String, val icon: ImageBitmap?)

private var appCache: List<AppInfo>? = null

@Composable
fun SourcesScreen(tick: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val loaded by produceState(appCache) {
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
        appCache = value
    }
    val apps = loaded ?: emptyList()
    val p = Store.prefs
    var selected by remember(tick) { mutableStateOf(p.studyApps) }
    var pdfs by remember(tick) { mutableStateOf(p.pdfViewers) }
    var query by remember { mutableStateOf("") }
    val pdfStatus by PdfIndex.status.collectAsState()
    val pdfDiag by PdfIndex.diag.collectAsState()
    val pdfCount = remember(tick) { Store.db.pdfCount() }
    val allFilesOk = remember(tick, resumeCounter.intValue) { Perms.allFiles(ctx) }
    var checking by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<PdfReport?>(null) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // permission could not be kept; scanning still works for this session
            }
            p.pdfFolder = uri.toString()
            PdfIndex.scanFolder(ctx)
        }
    }
    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            checking = true
            scope.launch {
                report = PdfIndex.checkUri(ctx, uri)
                checking = false
            }
        }
    }

    val installedPdf = apps.filter { it.pkg in Known.pdfViewers }
    val suggestions = apps.filter {
        (it.pkg in Known.presets || Known.looksEducational(it.label)) && it.pkg !in selected && it.pkg !in Known.webApps
    }
    val filtered = apps.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = C.Ink) }
                Spacer(Modifier.width(4.dp))
                Text("Sources", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.Ink)
            }
            Text("Every minute in a study app counts as studying.", fontSize = 13.sp)
        }
        if (loaded == null) {
            item(key = "loading") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { repeat(5) { Skeleton(64.dp) } }
            }
        }

        if (suggestions.isNotEmpty()) {
            item {
                Pop(Modifier.fillMaxWidth().appear(0), color = C.Yellow) {
                    SectionTitle(Icons.Rounded.Star, "Study apps found on your phone", C.Ink)
                    Text(suggestions.joinToString(", ") { it.label }, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val n = selected + suggestions.map { it.pkg }
                            selected = n
                            p.studyApps = n
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = C.Ink, contentColor = C.Cream)
                    ) { Text("Add all ${suggestions.size}") }
                }
            }
        }

        // PDF library: read the actual content with OCR
        item {
            Pop(Modifier.fillMaxWidth().appear(1)) {
                SectionTitle(Icons.Rounded.PictureAsPdf, "PDF library")
                Text(
                    "StudyStreak reads the first pages of a PDF (OCR, English and Hindi, scanned or digital) and remembers " +
                        "whether it is study material. With all-files access it finds any PDF you open by its title and reads it " +
                        "automatically, no folder needed. Without it, pick a folder or check files by hand.",
                    fontSize = 12.sp
                )
                PermRow("All files access", "Lets StudyStreak find and read any PDF on the phone. Recommended.", allFilesOk) {
                    openAllFiles(ctx)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "$pdfCount PDF${if (pdfCount == 1) "" else "s"} checked" +
                        (if (allFilesOk) "  |  any PDF" else if (p.pdfFolder.isNotBlank()) "  |  folder set" else "  |  no folder yet"),
                    fontWeight = FontWeight.Bold, fontSize = 13.sp
                )
                if (pdfStatus.isNotBlank()) Text(pdfStatus, fontSize = 12.sp, color = C.Purple)
                if (pdfDiag.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Last PDF seen: $pdfDiag", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (checking) Text("Reading the PDF...", fontSize = 12.sp, color = C.Purple)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { pickFolder.launch(null) },
                        colors = ButtonDefaults.buttonColors(containerColor = C.Purple, contentColor = C.OnAccent)
                    ) {
                        Ic(Icons.Rounded.FolderOpen, C.OnAccent, 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(if (allFilesOk) "Extra folder" else "Pick folder")
                    }
                    Button(
                        onClick = { pickPdf.launch(arrayOf("application/pdf")) },
                        colors = ButtonDefaults.buttonColors(containerColor = C.Ink, contentColor = C.Cream)
                    ) {
                        Ic(Icons.Rounded.Search, C.Cream, 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Check one PDF")
                    }
                }
                if (p.pdfFolder.isNotBlank() || allFilesOk) {
                    TextButton(onClick = { PdfIndex.scanFolder(ctx) }) {
                        Text(if (allFilesOk) "Read all PDFs on the phone now (can take a while)" else "Scan the folder again")
                    }
                }
            }
        }

        item {
            Pop(Modifier.fillMaxWidth().appear(2)) {
                SectionTitle(Icons.Rounded.PictureAsPdf, "PDF and book readers")
                Text(
                    "Time in these counts when the open PDF looks like study material. " +
                        "Turn on advanced mode in Settings so the open file can be identified.",
                    fontSize = 12.sp
                )
                if (installedPdf.isEmpty()) {
                    Text("No known PDF reader found. Google Drive, Files and similar apps are detected automatically whenever a PDF is open, so you do not need to add them as study apps.", fontSize = 12.sp)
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

    report?.let { r ->
        val label = when (r.result.verdict) {
            Verdict.STUDY -> "Looks like study material"
            Verdict.NOT_STUDY -> "Does not look like study material"
            Verdict.UNKNOWN -> "Not sure"
        }
        AlertDialog(
            onDismissRequest = { report = null },
            title = { Text(r.name, maxLines = 2) },
            text = {
                Column {
                    Text(label, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(8.dp))
                    Meter(r.result.score)
                    Spacer(Modifier.height(8.dp))
                    if (r.snippet.isBlank()) {
                        Text("No text could be read, so only the file name was used.", fontSize = 12.sp)
                    } else {
                        Text("Read ${r.pages} page(s). Started with: ${r.snippet}", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    PdfIndex.setVerdict(r.name, true)
                    report = null
                }) { Text("It is study") }
            },
            dismissButton = {
                TextButton(onClick = {
                    PdfIndex.setVerdict(r.name, false)
                    report = null
                }) { Text("Not study") }
            }
        )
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
            colors = SwitchDefaults.colors(checkedTrackColor = C.Purple, checkedThumbColor = C.OnAccent)
        )
    }
}

// -------------------------------------------------------------- SETTINGS

fun openAllFiles(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        openSettings(ctx, Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
    }
}

fun openSettings(ctx: Context, action: String) {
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
fun PermRow(title: String, desc: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (ok) C.Purple else C.Pink, 26.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.ExtraBold)
            Text(desc, fontSize = 12.sp)
        }
        if (!ok) {
            Button(
                onClick = onFix,
                colors = ButtonDefaults.buttonColors(containerColor = C.Purple, contentColor = C.OnAccent)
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
            colors = SwitchDefaults.colors(checkedTrackColor = C.Purple, checkedThumbColor = C.OnAccent)
        )
    }
}

private data class Preset(val name: String, val provider: String, val base: String, val model: String)

private val PRESETS = listOf(
    Preset("Anthropic", "anthropic", "https://api.anthropic.com", "claude-haiku-5-5"),
    Preset("OpenAI", "openai", "https://api.openai.com/v1", "gpt-4o-mini"),
    Preset("OpenRouter", "openai", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
    Preset("Groq", "openai", "https://api.groq.com/openai/v1", "llama-3.1-8b-instant"),
    Preset("DeepSeek", "openai", "https://api.deepseek.com", "deepseek-chat"),
    Preset("Gemini", "openai", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash"),
    Preset("Z.ai", "openai", "https://api.z.ai/api/paas/v4", "glm-4.5-flash"),
    Preset("Other", "openai", "", "")
)

private val AI_DESC = listOf(
    "AI is never called. Only keywords, the on-device model and the web look-up are used.",
    "AI is asked very rarely: only when the meter is almost exactly in the middle.",
    "AI is asked when the meter is clearly undecided. Good balance of cost and accuracy.",
    "AI is asked often, also when the meter leans one way but is not confident.",
    "AI is the main judge for every new title. Keywords only back it up. Uses the most requests."
)

@Composable
fun SettingsScreen(resumes: Int, onSources: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Store.prefs
    var choosingPause by remember { mutableStateOf(false) }
    var myClass by remember { mutableIntStateOf(p.myClass) }
    var dataMsg by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch { dataMsg = withContext(Dispatchers.IO) { DataIO.export(ctx, uri) } }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) pendingImport = uri
    }
    var goal by remember { mutableFloatStateOf(p.goalMin.toFloat()) }
    var goalCommitted by remember { mutableIntStateOf(p.goalMin) }
    var goalLocked by remember { mutableStateOf(!p.canLowerGoal) }
    var goalMsg by remember { mutableStateOf("") }
    var adv by remember { mutableStateOf(p.advanced) }
    var topics by remember { mutableStateOf(p.topics) }
    var aiMode by remember { mutableIntStateOf(p.aiMode) }
    var provider by remember { mutableStateOf(p.llmProvider) }
    var base by remember { mutableStateOf(p.llmBase) }
    var model by remember { mutableStateOf(p.llmModel) }
    var apiKey by remember { mutableStateOf(p.apiKey) }
    var testing by remember { mutableStateOf(false) }
    var testMsg by remember { mutableStateOf("") }
    var guardYt by remember { mutableStateOf(p.guardYt) }
    var guardFun by remember { mutableStateOf(p.guardFun) }
    var ytLimit by remember { mutableFloatStateOf(p.ytLimitMin.toFloat()) }
    var shorts by remember { mutableStateOf(p.blockShorts) }
    var guardWeb by remember { mutableStateOf(p.guardWeb) }
    var webLimit by remember { mutableFloatStateOf(p.webLimitMin.toFloat()) }
    var limitMsg by remember { mutableStateOf("") }

    val usage = remember(resumes) { Perms.usage(ctx) }
    val notif = remember(resumes) { Perms.notifListener(ctx) }
    val acc = remember(resumes) { Perms.accessibility(ctx) }
    val batt = remember(resumes) { Perms.battery(ctx) }
    var showProvider by remember { mutableStateOf(false) }
    var open by rememberSaveable { mutableIntStateOf(if (usage && notif) 0 else 7) }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Import this backup?") },
            text = { Text("This replaces the history, streaks and settings on this phone with the ones in the file.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch { dataMsg = withContext(Dispatchers.IO) { DataIO.import(ctx, uri) } }
                }) { Text("Replace my data") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } }
        )
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.Ink) }

        item(key = "g1") { GroupHeader(Icons.Rounded.Palette, "Appearance", "Light, dark and colour", open == 1) { open = if (open == 1) 0 else 1 } }
        if (open == 1) {
        item { AppearanceCard() }

        }

        item(key = "g2") { GroupHeader(Icons.Rounded.School, "Study", "Goal, sources and subjects", open == 2) { open = if (open == 2) 0 else 2 } }
        if (open == 2) {
        item {
            Pop(Modifier.fillMaxWidth().appear(0), onClick = onSources) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ic(Icons.Rounded.MenuBook, C.Purple, 24.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Sources", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Study apps and PDFs", fontSize = 12.sp, color = C.Muted)
                    }
                    Ic(Icons.Rounded.ChevronRight, C.Muted, 24.dp)
                }
            }
        }
        item {
            Pop(Modifier.fillMaxWidth().appear(0), color = C.Yellow) {
                SectionTitle(Icons.Rounded.Timer, "Daily goal", C.Ink)
                Text("${goal.toInt()} minutes of studying a day", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Raise it any time. Lowering it works once per day. Reach it any time before midnight to add a day. " +
                        "Miss one day and the next day's goal saves the streak; miss two in a row and it starts again.",
                    fontSize = 12.sp
                )
                val lo = if (goalLocked) goalCommitted.toFloat() else 10f
                if (lo >= 240f) {
                    Text("At the maximum goal.", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                } else {
                    Slider(
                        value = goal.coerceIn(lo, 240f),
                        onValueChange = { goal = it },
                        onValueChangeFinished = {
                            if (p.changeGoal(goal.toInt())) {
                                goalCommitted = p.goalMin
                                goalLocked = !p.canLowerGoal
                                goalMsg = ""
                            } else {
                                goal = goalCommitted.toFloat()
                                goalMsg = "You already lowered your goal today."
                            }
                        },
                        valueRange = lo..240f,
                        steps = (((240f - lo) / 10f).toInt() - 1).coerceAtLeast(0),
                        colors = SliderDefaults.colors(thumbColor = C.Ink, activeTrackColor = C.Purple)
                    )
                }
                if (goalLocked) {
                    Text(
                        "Lowering is locked until tomorrow. You can still raise it.",
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Pink
                    )
                }
                if (goalMsg.isNotBlank()) Text(goalMsg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Pink)
            }
        }

        item {
            Pop(Modifier.fillMaxWidth().appear(1)) {
                SectionTitle(Icons.Rounded.School, "What I study")
                Text("Your subjects shape which videos and PDFs count as study.", fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                TopicGrid(topics) { name ->
                    val n = if (name in topics) topics - name else topics + name
                    topics = n
                    p.topics = n
                    Classifier.clearCache()
                }
                Spacer(Modifier.height(12.dp))
                Text("Your class (for NCERT chapter matching)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                ClassChips(myClass) {
                    if (it != myClass) {
                        p.myClass = it
                        Chapters.onClassChanged()
                        myClass = it
                    }
                }
            }
        }

        }

        item(key = "g3") { GroupHeader(Icons.Rounded.Notifications, "Reminders", "Evening nudge and revision", open == 3) { open = if (open == 3) 0 else 3 } }
        if (open == 3) {
        item { ReminderCard() }

        }

        item(key = "g4") { GroupHeader(Icons.Rounded.Shield, "Limits", "Distraction guard and pause", open == 4) { open = if (open == 4) 0 else 4 } }
        if (open == 4) {
        item {
            Pop(Modifier.fillMaxWidth().appear(5), color = C.Rose) {
                SectionTitle(Icons.Rounded.Shield, "Distraction guard", C.Pink)
                Text(
                    "Give non-study content a daily time budget. When it is used up, only study content works. Needs advanced mode.",
                    fontSize = 12.sp
                )
                if (!adv) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ic(Icons.Rounded.Warning, C.Pink, 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Turn on Advanced mode above first.", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                SwitchRow("Limit entertainment", "Non-study YouTube including Shorts, plus entertainment apps if you leave them on below. Games are never limited. A short reminder shows every 3 minutes.", guardYt) {
                    if (it || p.useLoosen("yt")) {
                        guardYt = it
                        p.guardYt = it
                    } else limitMsg = "You already loosened this limit today."
                }
                if (guardYt) {
                    Text("${ytLimit.toInt()} minutes a day", fontWeight = FontWeight.Bold)
                    Slider(
                        value = ytLimit,
                        onValueChange = { ytLimit = it },
                        onValueChangeFinished = {
                            if (!p.changeYtLimit(ytLimit.toInt())) { ytLimit = p.ytLimitMin.toFloat(); limitMsg = "You already loosened this limit today." }
                        },
                        valueRange = 0f..180f,
                        steps = 35,
                        colors = SliderDefaults.colors(thumbColor = C.Ink, activeTrackColor = C.Pink)
                    )
                    SwitchRow("Include Instagram, Facebook, Netflix and similar", "Social and video apps share the same daily budget. No AI is used on them.", guardFun) {
                        if (it || p.useLoosen("yt")) {
                            guardFun = it
                            p.guardFun = it
                        } else limitMsg = "You already loosened this limit today."
                    }
                    SwitchRow("Block Shorts completely", "Shorts never play, even within your budget.", shorts) {
                        if (it || p.useLoosen("yt")) {
                            shorts = it
                            p.blockShorts = it
                        } else limitMsg = "You already loosened this limit today."
                    }
                }
                SwitchRow("Limit non-study websites and Google", "Browsers and the Google app. Study pages stay open.", guardWeb) {
                    if (it || p.useLoosen("web")) {
                        guardWeb = it
                        p.guardWeb = it
                    } else limitMsg = "You already loosened this limit today."
                }
                Text("Lower limits any time. Raising one or switching a block off works once a day.", fontSize = 12.sp)
                if (limitMsg.isNotBlank()) Text(limitMsg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Pink)
                if (guardWeb) {
                    Text("${webLimit.toInt()} minutes a day", fontWeight = FontWeight.Bold)
                    Slider(
                        value = webLimit,
                        onValueChange = { webLimit = it },
                        onValueChangeFinished = {
                            if (!p.changeWebLimit(webLimit.toInt())) { webLimit = p.webLimitMin.toFloat(); limitMsg = "You already loosened this limit today." }
                        },
                        valueRange = 0f..180f,
                        steps = 35,
                        colors = SliderDefaults.colors(thumbColor = C.Ink, activeTrackColor = C.Pink)
                    )
                }
            }
        }

        item {
            val tick by Store.changed.collectAsState()
            var second by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                while (true) {
                    kotlinx.coroutines.delay(5000)
                    second++
                }
            }
            val paused = remember(tick, second) { !p.trackingOn }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Pause everything", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    Text(
                        if (paused) "Paused until ${clockTime(p.pausedUntil)}. It resumes by itself."
                        else "Stops tracking, screen reading and overlays for up to 2 hours. Costs 1 XP a minute." +
                            if (Focus.active()) " Quits your focus session and costs ${Focus.quitCost()} XP." else "",
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { if (paused) Pause.resume(ctx) else choosingPause = true }) {
                    Text(if (paused) "Resume" else "Pause", color = C.Pink, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            }
            if (choosingPause) {
                AlertDialog(
                    onDismissRequest = { choosingPause = false },
                    title = { Text("Pause for how long?") },
                    text = {
                        val have = Xp.balance()
                        Column {
                            Text(
                                "You have $have XP. Resume early and the unused minutes come back." +
                                    if (Focus.active()) " Includes ${Focus.quitCost()} XP for quitting focus." else "",
                                fontSize = 12.sp, color = C.Muted
                            )
                            listOf(15 to "15 minutes", 30 to "30 minutes", 60 to "1 hour", 120 to "2 hours").forEach { (min, label) ->
                                val price = Pause.needed(min)
                                TextButton(
                                    enabled = price <= have,
                                    onClick = { choosingPause = false; Pause.start(ctx, min) }
                                ) { Text("$label  \u00b7  $price XP") }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { choosingPause = false }) { Text("Cancel") } }
                )
            }
        }

        }

        item(key = "g5") { GroupHeader(Icons.Rounded.Psychology, "Smart features", "Detection, AI and quiz", open == 5) { open = if (open == 5) 0 else 5 } }
        if (open == 5) {
        item {
            Pop(Modifier.fillMaxWidth().appear(3)) {
                SectionTitle(Icons.Rounded.Tune, "Detection mode")
                SwitchRow(
                    "Advanced mode",
                    "Reads the visible title of PDF viewers, browsers and the Google app (Accessibility Service). Needed for PDF checks, the distraction guard, hard parts and the stuck button. When you rewind, pause or linger, the text on screen is read and saved on your phone. It goes to your AI provider only if you set one up.",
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
            }
        }

        item {
            Pop(Modifier.fillMaxWidth().appear(4)) {
                SectionTitle(Icons.Rounded.Psychology, "AI help")
                Text("How much should AI be used?", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Segmented(listOf("Off", "Rarely", "Balanced", "Often", "Always"), aiMode) {
                    aiMode = it
                    p.aiMode = it
                    Classifier.clearCache()
                }
                Spacer(Modifier.height(6.dp))
                Text(AI_DESC[aiMode], fontSize = 12.sp)
                TextButton(onClick = { showProvider = !showProvider }) {
                    Text(if (showProvider) "Hide provider setup" else "Set up provider and key", fontWeight = FontWeight.Bold)
                }
                if (showProvider) {
                Text("Provider (any OpenAI-compatible service works)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRESETS.forEach { pr ->
                        val on = pr.provider == provider && pr.base == base
                        val bg by animateColorAsState(if (on) C.Purple else C.Soft, tween(250), label = "preset")
                        Text(
                            pr.name, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            color = if (on) C.OnAccent else C.Ink,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(bg)
                                .clickable {
                                    provider = pr.provider
                                    base = pr.base
                                    model = pr.model
                                    p.llmProvider = pr.provider
                                    p.llmBase = pr.base
                                    p.llmModel = pr.model
                                    Classifier.clearCache()
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Kilo AI, Z.ai or anything else with an OpenAI-style API: choose Other and paste its base URL and a model name.",
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Segmented(listOf("Anthropic format", "OpenAI format"), if (provider == "openai") 1 else 0) {
                    provider = if (it == 1) "openai" else "anthropic"
                    p.llmProvider = provider
                    Classifier.clearCache()
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = base,
                    onValueChange = {
                        base = it
                        p.llmBase = it
                    },
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = model,
                    onValueChange = {
                        model = it
                        p.llmModel = it
                    },
                    label = { Text("Model name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        p.apiKey = it
                    },
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        testing = true
                        testMsg = ""
                        scope.launch {
                            testMsg = Ai.test()
                            testing = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = C.Ink, contentColor = C.Cream)
                ) { Text(if (testing) "Testing..." else "Test connection") }
                if (testMsg.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(testMsg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Purple)
                }
                Spacer(Modifier.height(6.dp))
                Text("Only the title or file name goes to the provider.", fontSize = 11.sp)
                }
            }
        }

        item { QuizSwitchCard() }

        }

        item(key = "g6") { GroupHeader(Icons.Rounded.FolderOpen, "Data and backup", "Weekly backup, export, import", open == 6) { open = if (open == 6) 0 else 6 } }
        if (open == 6) {
        item { BackupCard() }

        item {
            Pop(Modifier.fillMaxWidth().appear(7)) {
                SectionTitle(Icons.Rounded.FolderOpen, "Your data")
                Text(
                    "Save your history, streaks, learned words and settings to a file, or load them back, for example after " +
                        "reinstalling. Your API key is never included.",
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportLauncher.launch("studystreak-backup-${LocalDate.now()}.json") },
                        colors = ButtonDefaults.buttonColors(containerColor = C.Purple, contentColor = C.OnAccent)
                    ) { Text("Export") }
                    Button(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        colors = ButtonDefaults.buttonColors(containerColor = C.Ink, contentColor = C.Cream)
                    ) { Text("Import") }
                }
                if (dataMsg.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(dataMsg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Purple)
                }
            }
        }

        }

        item(key = "g7") { GroupHeader(Icons.Rounded.Lock, "Permissions", "What the app is allowed to do", open == 7) { open = if (open == 7) 0 else 7 } }
        if (open == 7) {
        item {
            Pop(Modifier.fillMaxWidth().appear(2)) {
                SectionTitle(Icons.Rounded.Lock, "Permissions")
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

        }

        item {
            Text(
                "Everything is stored on this phone. StudyStreak has no account and no server.",
                fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** "today 8:05 PM", "tomorrow 9:00 AM" or a weekday. */
fun whenText(ms: Long): String {
    val t = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
    val day = when (t.toLocalDate()) {
        LocalDate.now() -> "today"
        LocalDate.now().plusDays(1) -> "tomorrow"
        else -> t.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
    }
    return "$day " + t.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))
}

fun clockTime(ms: Long): String =
    java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(ms))

/** Rows leave the screen at once; the real delete waits a few seconds so it can be undone. */
object PendingDelete {
    val ids = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())
    private var job: kotlinx.coroutines.Job? = null

    fun start(picked: Set<Long>) {
        job?.cancel()
        ids.value = ids.value + picked
        job = Store.scope.launch {
            kotlinx.coroutines.delay(6000)
            val gone = ids.value
            Store.db.deleteLogs(gone, Store.prefs.goalMin)
            Store.bump()
            ids.value = emptySet()
        }
    }

    fun undo() {
        job?.cancel()
        ids.value = emptySet()
    }
}

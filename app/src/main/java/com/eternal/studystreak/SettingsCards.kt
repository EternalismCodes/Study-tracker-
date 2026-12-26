package com.eternal.studystreak

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GroupHeader(icon: ImageVector, title: String, desc: String, open: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "turn")
    Pop(Modifier.fillMaxWidth(), color = if (open) C.Soft else C.Card, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(icon, C.Purple, 24.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(desc, fontSize = 12.sp, color = C.Muted)
            }
            Ic(Icons.Rounded.ExpandMore, C.Muted, 24.dp, Modifier.rotate(turn))
        }
    }
}

@Composable
private fun Toggle(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(desc, fontSize = 12.sp, color = C.Muted)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun AppearanceCard() {
    Pop(Modifier.fillMaxWidth()) {
        Toggle("Dark mode", if (C.mode == 0) "Following your phone for now." else "Set by you.", C.dark) {
            C.choose(newMode = if (it) 2 else 1)
        }
        Spacer(Modifier.height(8.dp))
        Toggle("Frosted glass (experimental)", "See-through cards over soft colour. Turn it off if text is hard to read.", C.glass) {
            C.frost(it)
        }
        if (C.mode != 0) TextButton(onClick = { C.choose(newMode = 0) }) { Text("Follow my phone instead") }
        Spacer(Modifier.height(8.dp))
        Text("Colour", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PALETTES.forEachIndexed { i, p ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { C.choose(newAccent = i) }) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(Color(if (C.dark) p.accentDark else p.accent))
                            .border(if (C.accent == i) 3.dp else 0.dp, if (C.accent == i) C.Ink else Color.Transparent, CircleShape)
                    )
                    Text(p.name, fontSize = 11.sp, fontWeight = if (C.accent == i) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
fun ReminderCard() {
    val ctx = LocalContext.current
    val p = Store.prefs
    var remind by remember { mutableStateOf(p.remindOn) }
    var revise by remember { mutableStateOf(p.reviseOn) }
    var hour by remember { mutableFloatStateOf(p.remindHour.toFloat()) }
    Pop(Modifier.fillMaxWidth()) {
        Toggle("Evening streak reminder", "Only when today's goal is not reached.", remind) {
            remind = it
            p.remindOn = it
            Reminders.schedule(ctx)
        }
        Spacer(Modifier.height(10.dp))
        Toggle("Revision reminders", "Brings a chapter back after 1, 7 and 30 days. Needs your class set.", revise) {
            revise = it
            p.reviseOn = it
            Reminders.schedule(ctx)
        }
        Spacer(Modifier.height(10.dp))
        val h = hour.toInt()
        Text("Remind me around ${if (h > 12) h - 12 else h} ${if (h >= 12) "PM" else "AM"}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Slider(
            value = hour, onValueChange = { hour = it },
            onValueChangeFinished = { p.remindHour = hour.toInt(); Reminders.schedule(ctx) },
            valueRange = 16f..23f, steps = 6
        )
        Text("Android may deliver it a few minutes late to save battery.", fontSize = 11.sp, color = C.Muted)
    }
}

@Composable
fun BackupCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Store.prefs
    var folder by remember { mutableStateOf(p.backupFolder) }
    var message by remember { mutableStateOf("") }
    fun run() = scope.launch { message = withContext(Dispatchers.IO) { Backup.now(ctx) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                p.backupFolder = uri.toString()
                folder = uri.toString()
                run()
            } catch (e: Exception) {
                message = "That folder cannot be kept. Pick another one."
            }
        }
    }
    Pop(Modifier.fillMaxWidth()) {
        Text("Weekly backup", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
            if (folder.isBlank()) "Pick a folder and a copy is saved there every week. Your API key is left out."
            else if (p.lastBackup == 0L) "Folder chosen."
            else "Last backup: ${SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(p.lastBackup))}",
            fontSize = 12.sp, color = C.Muted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pick.launch(null) }) { Text(if (folder.isBlank()) "Choose folder" else "Change") }
            if (folder.isNotBlank()) {
                TextButton(onClick = { run() }) { Text("Back up now") }
                TextButton(onClick = { p.backupFolder = ""; folder = ""; message = "" }) { Text("Stop") }
            }
        }
        if (message.isNotBlank()) Text(message, fontSize = 12.sp)
    }
}

@Composable
fun QuizSwitchCard() {
    val p = Store.prefs
    var on by remember { mutableStateOf(p.quizOn) }
    Pop(Modifier.fillMaxWidth()) {
        Toggle(
            "Quiz after focus sessions (experimental)",
            "Three AI questions on what you studied, ${Quiz.XP_EACH} XP each. Needs an API key, and the AI can be wrong.", on
        ) {
            on = it
            p.quizOn = it
        }
    }
}

package com.eternal.studystreak

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private val Night = Color(0xFF0F1C1A)
@Composable
private fun white() = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1C3B35))

/** The two ultra options shown under the normal Start button. */
@Composable
fun UltraOptions(plan: FocusPlan) {
    val ctx = LocalContext.current
    val p = Store.prefs
    var wanted by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }

    fun begin(mode: Int) {
        if (!p.trackingOn) {
            message = "Turn tracking back on first."
            return
        }
        if (mode == Ultra.SCREEN && !(p.advanced && Perms.accessibility(ctx))) {
            message = "Screen mode needs Advanced mode and the Accessibility service."
            return
        }
        message = ""
        ctx.stopService(android.content.Intent(ctx, FocusCamService::class.java))
        Focus.start(plan, mode)
        UltraService.start(ctx)
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok && wanted != 0) begin(wanted) else message = "Ultra focus needs the camera."
    }

    Spacer(Modifier.height(10.dp))
    Text("Ultra focus: the camera watches all session", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = C.Ink)
    Text(
        "Sit on a chair with the phone in front of you, face well lit. Frames stay on the phone and are not saved. " +
            "Finish it for 3x the focus bonus (+${plan.workMin * 3 / 2} XP on top of study XP). " +
            "Ignoring reminders or leaving ends the session and costs XP.",
        fontSize = 12.sp
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { wanted = Ultra.SCREEN; ask.launch(android.Manifest.permission.CAMERA) }) { Text("On screen") }
        OutlinedButton(onClick = { wanted = Ultra.PAPER; ask.launch(android.Manifest.permission.CAMERA) }) { Text("Paper books") }
    }
    if (message.isNotBlank()) Text(message, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Pink)
    if (Ultra.endedBecause.isNotBlank()) Text("Last ultra session ended: ${Ultra.endedBecause}", fontSize = 12.sp)
}

/** Full screen view for paper-book mode: the phone stays here, the book stays on the desk. */
@Composable
fun PaperScreen(state: FocusState, second: Int) {
    val ctx = LocalContext.current
    val version by Ultra.version.collectAsState()
    var quitting by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val total = remember(Store.prefs.focusPlan) {
        Store.prefs.focusPlan.split(",").sumOf { it.dropLast(1).toIntOrNull() ?: 0 } * 60
    }.coerceAtLeast(1)
    BackHandler {}
    DisposableEffect(Unit) {
        val window = (ctx as? android.app.Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(Unit) { UltraService.start(ctx) }
    val phase = remember(version, second) { Ultra.phase }
    // the screen is only a status display here, so it dims to save heat and battery; a tap brightens it
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(touched, phase, writing) {
        val window = (ctx as? android.app.Activity)?.window ?: return@LaunchedEffect
        fun brightness(value: Float) {
            window.attributes = window.attributes.apply { screenBrightness = value }
        }
        brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        if (phase == UltraPhase.WATCHING && !writing) {
            delay(20_000)
            brightness(0.03f)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            (ctx as? android.app.Activity)?.window?.let { w ->
                w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { touched++ }
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(if (state.work) "PAPER BOOK FOCUS" else "BREAK", color = Color(0xFF8FD3C3), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Spacer(Modifier.height(16.dp))
        Chronometer(
            fraction = state.totalLeftSec / total.toFloat(),
            readout = "%d:%02d".format(state.phaseLeftSec / 60, state.phaseLeftSec % 60),
            caption = "%d:%02d in total".format(state.totalLeftSec / 60, state.totalLeftSec % 60),
            accent = if (state.work) Color(0xFFE9A15B) else Color(0xFF7FCBB0)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            when {
                !state.work -> "Rest your eyes."
                phase == UltraPhase.CALIBRATING -> "Look at your book and hold still for a few seconds."
                Ultra.attentive -> "Reading. Time is counting."
                else -> "Waiting for your eyes on the book."
            },
            color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        NoteButton { writing = it }
        if (phase == UltraPhase.WATCHING) {
            TextButton(onClick = { Ultra.reset() }) { Text("I moved my book, learn again", color = Color.White.copy(alpha = 0.7f)) }
        }
        if (quitting) {
            Row {
                TextButton(onClick = { Focus.quit() }) { Text("Quit, lose ${Focus.quitCost()} XP", color = Color(0xFFF0A99F)) }
                TextButton(onClick = { quitting = false }) { Text("Keep going", color = Color.White) }
            }
        } else {
            TextButton(onClick = { quitting = true }) { Text("Quit early", color = Color.White.copy(alpha = 0.6f)) }
        }
    }
}

/** The reminder and "are you there" screens while StudyStreak itself is in front. */
@Composable
fun UltraAlerts() {
    val version by Ultra.version.collectAsState()
    val phase = remember(version) { Ultra.phase }
    if (Store.prefs.focusUltra == 0 || !Focus.active() || !Ultra.alerting) return
    var noting by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    BackHandler {}
    Column(
        Modifier.fillMaxSize().background(Night)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .safeDrawingPadding()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        @Composable
        fun title(s: String) =
            Text(s, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)

        @Composable
        fun choice(label: String, action: () -> Unit) {
            Spacer(Modifier.height(10.dp))
            Button(onClick = action, modifier = Modifier.fillMaxWidth(), colors = white()) { Text(label) }
        }

        when {
            phase == UltraPhase.NUDGE && noting -> {
                title("What were you thinking about?")
                OutlinedTextField(
                    value = note, onValueChange = { note = it }, modifier = Modifier.fillMaxWidth(),
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White)
                )
                choice("Save and study") { Ultra.addNote(note); note = ""; noting = false }
            }
            phase == UltraPhase.NUDGE -> {
                title("Back to studying")
                choice("Okay") { Ultra.okay() }
                choice("Note what I was thinking") { noting = true }
            }
            phase == UltraPhase.ASK_PRESENT -> {
                title("Are you there?")
                choice("Yes") { Ultra.present(true) }
                choice("No, end the session") { Ultra.present(false) }
            }
            else -> {
                title("Place the camera so it can see your face")
                Text("This closes by itself once you are visible.", color = Color.White)
            }
        }
    }
}

/** Saved thoughts, on the Insights screen. */
@Composable
fun NotesCard(tick: Long) {
    val notes = remember(tick) { Ultra.notes() }
    if (notes.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    Pop(Modifier.fillMaxWidth()) {
        Text("Thoughts you parked", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Ink)
        (if (all) notes else notes.take(3)).forEach { (time, text) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text, fontSize = 14.sp)
                    Text(SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(time)), fontSize = 11.sp)
                }
                TextButton(onClick = { Ultra.deleteNote(time) }) { Text("Delete", color = C.Pink) }
            }
        }
        if (notes.size > 3) TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show all ${notes.size}") }
    }
}

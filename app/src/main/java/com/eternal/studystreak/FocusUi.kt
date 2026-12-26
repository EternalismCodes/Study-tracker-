package com.eternal.studystreak

import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.Image
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.delay
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.animateContentSize

private fun clock(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)

private fun describe(plan: FocusPlan) =
    plan.phases.joinToString(", then ") { "${it.min} min ${if (it.work) "study" else "break"}" }

/** Full-screen timer while a session runs, then a one-off reward screen. Sits above the tabs. */
@Composable
fun FocusHost() {
    val tick by Store.changed.collectAsState()
    var second by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            if (AppVisible.now && Store.prefs.focusUltra != Ultra.PAPER) {
                Focus.beat(if (Store.prefs.focusUltra != 0 && Ultra.alerting) Beat.HOLD else Beat.IDLE)
            } // time spent looking at this screen does not count
            Focus.finishIfDone()
            second++
        }
    }
    val state = remember(tick, second) { Focus.state() }
    val reward = remember(tick, second) { Store.prefs.focusReward }
    if (state != null) {
        if (Store.prefs.focusUltra == Ultra.PAPER) PaperScreen(state, second) else FocusScreen(state, second)
        UltraAlerts()
    } else if (reward) RewardScreen()
}

private fun launchables(c: android.content.Context): List<Pair<String, android.content.Intent>> {
    val pm = c.packageManager
    val p = Store.prefs
    fun entry(pkg: String): Pair<String, android.content.Intent>? {
        val i = pm.getLaunchIntentForPackage(pkg) ?: return null
        val name = try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
        return name to i
    }
    val youtube = Known.youtube.firstNotNullOfOrNull { entry(it) }
    val readers = (listOf("com.google.android.apps.docs") + p.pdfViewers).distinct().mapNotNull { entry(it) }.take(2)
    val apps = p.studyApps.mapNotNull { entry(it) }.take(2)
    return (listOfNotNull(youtube) + readers + apps).distinctBy { it.first }
}

/** Covers everything and swallows touches so the tabs behind stay out of reach. */
private fun Modifier.fullScreen(colors: List<Color>) = this
    .fillMaxSize()
    .background(Brush.verticalGradient(colors))
    .clickable(interactionSource = MutableInteractionSource(), indication = null) {}
    .safeDrawingPadding()

@Composable
private fun FocusScreen(state: FocusState, second: Int) {
    val ctx = LocalContext.current
    val p = Store.prefs
    val total = remember(p.focusPlan) {
        p.focusPlan.split(",").sumOf { it.dropLast(1).toIntOrNull() ?: 0 } * 60
    }.coerceAtLeast(1)
    val targets = remember {
        launchables(ctx).map { (name, intent) ->
            val pkg = intent.component?.packageName ?: intent.`package`
            val icon = try {
                pkg?.let { ctx.packageManager.getApplicationIcon(it).toBitmap(96, 96).asImageBitmap() }
            } catch (e: Exception) {
                null
            }
            Triple(name, intent, icon)
        }
    }
    var quitAt by remember { mutableIntStateOf(-1) }
    var camera by remember { mutableStateOf(p.focusCamera) }
    BackHandler {}
    // restarts the camera check if Android dropped it and the session is still running
    LaunchedEffect(camera) {
        // ultra focus has its own, continuous camera; the two must not fight over it
        if (p.focusUltra != 0) UltraService.start(ctx)
        else if (camera && AppVisible.now) FocusCamService.start(ctx)
    }
    val accent = if (state.work) Color(0xFFE9A15B) else Color(0xFF7FCBB0)

    Box(Modifier.fullScreen(listOf(Color(0xFF1B2524), Color(0xFF060909)))) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val faint = Color(0xFF9DADA9)
            val bright = Color(0xFFF1F6F4)
            Text(
                if (state.work) "FOCUS" else "BREAK", color = accent,
                fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 8.sp
            )
            Spacer(Modifier.height(14.dp))
            PlanBar(p.focusPlan, total - state.totalLeftSec, accent)
            Spacer(Modifier.height(18.dp))
            Chronometer(
                fraction = state.totalLeftSec / total.toFloat(),
                readout = clock(state.phaseLeftSec), caption = "${clock(state.totalLeftSec)} in total", accent = accent
            )
            Spacer(Modifier.height(18.dp))
            Text(
                if (state.work) "Paused here. It runs while you study." else "Stretch, drink water, look far away.",
                color = bright, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            if (state.work) {
                Text(
                    "${clock(p.focusPickLeft)} left to choose  |  after 90 s away, 1 XP per min",
                    color = faint, fontSize = 12.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    targets.take(4).forEach { (name, intent, icon) ->
                        Column(
                            Modifier.weight(1f).clip(Squircle(20.dp)).background(Color(0xFF1F2A29))
                                .clickable { ctx.startActivity(intent) }.padding(vertical = 14.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(name, color = bright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                val tip = remember(state.totalLeftSec / 600) { Tips.at(state.totalLeftSec / 600) }
                Text(tip, color = faint, fontSize = 13.sp)
            }
            Spacer(Modifier.height(14.dp))
            NoteButton()
            Spacer(Modifier.height(10.dp))
            // ten seconds is enough to let a passing urge go by
            val wait = if (quitAt < 0) -1 else (quitAt + 10 - second).coerceAtLeast(0)
            when {
                wait < 0 -> TextButton(onClick = { quitAt = second }) { Text("Quit early", color = faint) }
                wait > 0 -> TextButton(onClick = { quitAt = -1 }) { Text("Think it over: $wait s. Tap to keep going", color = faint) }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { Focus.quit(); quitAt = -1 }) { Text("Quit, lose ${Focus.quitCost()} XP", color = Color(0xFFF0A99F)) }
                    TextButton(onClick = { quitAt = -1 }) { Text("Keep going", color = Color.White) }
                }
            }
        }
    }
}

/** The whole session at a glance: one segment per study or break block, filling as it goes. */
@Composable
private fun PlanBar(plan: String, doneSec: Int, accent: Color) {
    val phases = remember(plan) {
        plan.split(",").mapNotNull { part -> part.dropLast(1).toIntOrNull()?.let { part.endsWith("w") to it * 60 } }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        var before = 0
        phases.forEach { (work, sec) ->
            val filled = ((doneSec - before) / sec.toFloat()).coerceIn(0f, 1f)
            before += sec
            Box(
                Modifier.weight(sec.toFloat()).height(if (work) 8.dp else 4.dp).align(Alignment.CenterVertically)
                    .clip(Squircle(4.dp)).background(Color(0xFF2A3736))
            ) {
                Box(Modifier.fillMaxWidth(filled).fillMaxHeight().background(accent))
            }
        }
    }
}

@Composable
private fun RewardScreen() {
    val ctx = LocalContext.current
    val p = Store.prefs
    val xp = p.focusRewardXp
    val balance = Xp.balance()
    val offer = remember { java.util.UUID.randomUUID().toString() }
    var shown by remember { mutableStateOf(false) }
    var quiz by remember { mutableStateOf(false) }
    val canQuiz = remember(quiz) { Quiz.ready() }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(
        if (shown) 1f else 0.2f, spring(dampingRatio = 0.45f, stiffness = 180f), label = "pop"
    )
    val fall by rememberInfiniteTransition(label = "confetti").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "fall"
    )
    fun close() {
        p.focusReward = false
        p.focusHiddenUntil = System.currentTimeMillis() + 3 * 3600_000L
    }
    BackHandler { close() }
    if (quiz) QuizDialog { quiz = false }

    Box(Modifier.fullScreen(listOf(Color(0xFF3F7D72), Color(0xFFE3968B))), contentAlignment = Alignment.Center) {
        if (xp > 0) Canvas(Modifier.fillMaxSize()) {
            val colors = listOf(Color(0xFFFFD84D), Color(0xFFB9D99B), Color.White, Color(0xFFFFA63D))
            for (i in 0 until 60) {
                val x = size.width * ((i * 37 % 101) / 101f)
                val y = size.height * ((fall + i * 29 % 97 / 97f) % 1f)
                drawCircle(colors[i % colors.size], (4 + i % 4 * 2).dp.toPx() / 2, Offset(x, y))
            }
        }
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Ic(Icons.Rounded.EmojiEvents, Color(0xFFFFD84D), 140.dp, Modifier.scale(pop))
            Spacer(Modifier.height(12.dp))
            Text(
                if (xp > 0) "Session complete" else "Session over", color = Color.White,
                fontSize = 30.sp, fontWeight = FontWeight.ExtraBold
            )
            Text(
                if (xp > 0) "${p.focusRewardMin} min studied  |  +$xp bonus XP"
                else "${p.focusRewardMin} min studied. Study a bit more of it next time to earn the bonus.",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(24.dp))
            Text("Your call. You have $balance XP.", color = Color.White)
            Spacer(Modifier.height(10.dp))
            val white = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1C3B35))
            if (canQuiz) {
                Button(onClick = { quiz = true }, Modifier.fillMaxWidth(), colors = white) {
                    Text("Quick 3-question check (experimental)")
                }
            }
            if (Xp.freeLeftSec() == 0 && balance >= Xp.cost(600)) {
                Button(onClick = { Xp.buy(600, offer); close() }, Modifier.fillMaxWidth(), colors = white) {
                    Text("Treat: 10 min entertainment (${Xp.cost(600)} XP)")
                }
            }
            Button(
                onClick = { p.focusReward = false; Focus.start(Focus.plan(15)); FocusCamService.start(ctx) },
                Modifier.fillMaxWidth(), colors = white
            ) { Text("One more quick round (15 min)") }
            TextButton(onClick = { close() }) { Text("Done for now", color = Color.White, fontWeight = FontWeight.ExtraBold) }
        }
    }
}

/** How the next focus session will run. Closed until asked for; the start button is on the dashboard. */
var focusChoice by mutableStateOf<Int?>(null)

@Composable
fun FocusCard(tick: Long) {
    val ctx = LocalContext.current
    val p = Store.prefs
    var open by rememberSaveable { mutableStateOf(false) }
    val suggested = remember(tick) { Focus.plan() }
    val chosen = focusChoice
    val plan = remember(tick, chosen) { chosen?.let { Focus.plan(it) } ?: suggested }
    var camera by remember { mutableStateOf(p.focusCamera) }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        camera = ok
        p.focusCamera = ok
    }

    Pop(Modifier.fillMaxWidth().animateContentSize()) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Focus options", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Length, ultra focus, camera, auto start", fontSize = 12.sp, color = C.Muted)
            }
            Text(if (open) "Close" else "Open", color = C.Purple, fontWeight = FontWeight.Bold)
        }
        if (!open) return@Pop
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(null to "Suggested", 15 to "15", 25 to "25", 50 to "50").forEach { (min, label) ->
                FilterChip(selected = chosen == min, onClick = { focusChoice = min }, label = { Text(label) })
            }
        }
        Text("${plan.totalMin} minutes: ${describe(plan)}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text("${clock(plan.pickSec)} to choose what to study. ${plan.why}", fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        if (p.trackingOn) UltraOptions(plan)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Start by itself in my usual study hours", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Switch(checked = p.focusAuto, onCheckedChange = { p.focusAuto = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Camera attention check", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    "One front-camera frame at random moments, checked on this phone and discarded. " +
                        "Looking away 3 times in a row costs ${FocusCamService.PENALTY_XP} XP.",
                    fontSize = 12.sp
                )
            }
            Switch(checked = camera, onCheckedChange = {
                if (!it) {
                    camera = false
                    p.focusCamera = false
                } else askCamera.launch(android.Manifest.permission.CAMERA)
            })
        }
    }
}

@Composable
fun WalletCard(tick: Long) {
    val balance = remember(tick) { Xp.balance() }
    val pass = remember(tick) { Store.prefs.passSec }
    val free = remember(tick) { Xp.freeLeftSec() }
    val offer = remember(balance, pass) { java.util.UUID.randomUUID().toString() }
    Pop(Modifier.fillMaxWidth()) {
        Text("$balance XP", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Ink)
        Text("1 XP per study minute, 2 after today's goal.", fontSize = 12.sp)
        if (pass > 0) Text("Bought time waiting: ${clock(pass)}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (free == 0) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { Xp.buy(600, offer); Store.bump() }, enabled = balance >= Xp.cost(600)) {
                Text("Buy 10 min of entertainment for ${Xp.cost(600)} XP")
            }
        } else if (free != Int.MAX_VALUE) {
            Text("${(free + 59) / 60} free entertainment min left today.", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** In usual study hours, opening the app starts a session after a short warning. */
@Composable
fun AutoFocusPrompt(resumes: Int) {
    val ctx = LocalContext.current
    var plan by remember { mutableStateOf<FocusPlan?>(null) }
    var left by remember { mutableIntStateOf(10) }
    LaunchedEffect(resumes) {
        plan = if (Focus.shouldForce(ctx)) Focus.plan() else null
        left = 10
        while (plan != null && left > 0) {
            delay(1000)
            left--
        }
        plan?.let {
            Focus.start(it)
            if (AppVisible.now) FocusCamService.start(ctx)
            plan = null
        }
    }
    plan?.let { pl ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("This is your study time") },
            text = { Text("A ${pl.totalMin} minute focus session starts in $left s: ${describe(pl)}.") },
            confirmButton = { TextButton(onClick = { Focus.start(pl); FocusCamService.start(ctx); plan = null }) { Text("Start now") } },
            dismissButton = { TextButton(onClick = { Focus.skip(); plan = null }) { Text("Skip, lose 5 XP") } }
        )
    }
}

package com.eternal.studystreak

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
import kotlinx.coroutines.delay

private fun clock(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)

private fun describe(plan: FocusPlan) =
    plan.phases.joinToString(", then ") { "${it.min} min ${if (it.work) "study" else "break"}" }

@Composable
fun FocusCard(tick: Long) {
    val ctx = LocalContext.current
    val p = Store.prefs
    var second by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            Focus.finishIfDone()
            second++
        }
    }
    val state = remember(tick, second) { Focus.state() }
    val plan = remember(tick) { Focus.plan() }
    var quitAt by remember { mutableIntStateOf(-1) }

    Pop(Modifier.fillMaxWidth(), color = C.Soft) {
        Text("Focus session", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Ink)
        if (state != null) {
            Text(
                (if (state.work) "Study " else "Break ") + clock(state.phaseLeftSec),
                fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = C.Purple
            )
            Text("${clock(state.totalLeftSec)} left in total  |  ${clock(p.focusPickLeft)} choosing time", fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            val wait = if (quitAt < 0) -1 else (quitAt + 60 - second).coerceAtLeast(0)
            when {
                wait < 0 -> OutlinedButton(onClick = { quitAt = second }) { Text("Quit early") }
                wait > 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Think it over: $wait s", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { quitAt = -1 }) { Text("Keep going") }
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { Focus.quit(); quitAt = -1; second++ }) { Text("Quit, lose ${Focus.quitCost()} XP") }
                    TextButton(onClick = { quitAt = -1 }) { Text("Keep going") }
                }
            }
        } else {
            Text("${plan.totalMin} minutes: ${describe(plan)}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("${clock(plan.pickSec)} to choose what to study. ${plan.why}", fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            if (p.advanced && Perms.accessibility(ctx) && p.trackingOn) {
                Button(
                    onClick = { quitAt = -1; Focus.start(plan); second++ },
                    colors = ButtonDefaults.buttonColors(containerColor = C.Purple, contentColor = Color.White)
                ) { Text("Start and lock in") }
            } else {
                Text("Needs Advanced mode and the Accessibility service (Settings).", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Start by itself in my usual study hours", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Switch(checked = p.focusAuto, onCheckedChange = { p.focusAuto = it })
            }
        }
    }
}

@Composable
fun WalletCard(tick: Long) {
    val balance = remember(tick) { Xp.balance() }
    val pass = remember(tick) { Store.prefs.passSec }
    Pop(Modifier.fillMaxWidth()) {
        Text("$balance XP to spend", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Ink)
        Text(
            "1 XP per study minute, 2 after today's goal. 1 minute of entertainment past your free limit costs ${Xp.PER_PAID_MIN} XP.",
            fontSize = 12.sp
        )
        if (pass > 0) Text("Bought time waiting: ${clock(pass)}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { Xp.buy(600) }, enabled = balance >= Xp.cost(600)) {
            Text("Buy 10 min for ${Xp.cost(600)} XP")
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
            plan = null
        }
    }
    plan?.let { pl ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("This is your study time") },
            text = { Text("A ${pl.totalMin} minute focus session starts in $left s: ${describe(pl)}.") },
            confirmButton = { TextButton(onClick = { Focus.start(pl); plan = null }) { Text("Start now") } },
            dismissButton = { TextButton(onClick = { Focus.skip(); plan = null }) { Text("Skip, lose 5 XP") } }
        )
    }
}

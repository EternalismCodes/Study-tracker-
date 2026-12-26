package com.eternal.studystreak

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Parks a thought during a session. It lands with the ultra focus notes on the Insights screen. */
@Composable
fun NoteButton(onOpen: (Boolean) -> Unit = {}) {
    val version by Ultra.version.collectAsState()
    var open by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    // an ultra focus reminder must not be hidden behind the dialog; the typed text is kept
    val alerting = remember(version) { Ultra.alerting }
    LaunchedEffect(open) { onOpen(open) }
    LaunchedEffect(saved) {
        if (saved) {
            delay(4000)
            saved = false
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = Squircle(18.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF1F6F4))
        ) {
            Ic(Icons.Rounded.Edit, Color(0xFFF1F6F4), 18.dp)
            Spacer(Modifier.width(8.dp))
            Text("Write a note", fontWeight = FontWeight.Bold)
        }
        if (saved) Text("Saved. It's in Insights.", color = Color(0xFF9DADA9), fontSize = 12.sp)
    }

    if (open && !alerting) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Park a thought") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(500) }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search it later, ask someone...") }, minLines = 3
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        Ultra.addNote(text)
                        text = ""
                        open = false
                        saved = true
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Close") } }
        )
    }
}

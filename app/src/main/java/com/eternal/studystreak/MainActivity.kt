package com.eternal.studystreak

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color

/** Incremented in onResume so permission status rows refresh after returning from system settings. */
val resumeCounter = mutableIntStateOf(0)

class MainActivity : ComponentActivity() {
    private val notifLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        TrackerService.start(this)
        setContent { StudyTheme { Root() } }
    }

    override fun onResume() {
        super.onResume()
        resumeCounter.intValue++
        TrackerService.start(this)
    }
}

private val TABS = listOf("🏠" to "Home", "📜" to "Activity", "📚" to "Sources", "⚙️" to "Settings")

@Composable
fun Root() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val tick by Store.changed.collectAsState()
    val live by Engine.live.collectAsState()
    val resumes = resumeCounter.intValue

    Scaffold(
        containerColor = C.Cream,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                TABS.forEachIndexed { i, (emoji, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(emoji, fontSize = 22.sp) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = C.Yellow)
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> {
                    val stats = remember(tick) { computeStats(Store.db.allDaily(), Store.prefs.goalMin) }
                    val missing = remember(tick, resumes) {
                        val m = ArrayList<String>()
                        if (!Perms.usage(ctx)) m.add("Usage access")
                        if (!Perms.notifListener(ctx)) m.add("Notification access")
                        if (Store.prefs.advanced && !Perms.accessibility(ctx)) m.add("Accessibility")
                        m
                    }
                    HomeScreen(stats, Store.prefs.goalMin, live, missing) { tab = 3 }
                }
                1 -> ActivityScreen(tick)
                2 -> SourcesScreen(tick)
                else -> SettingsScreen(resumes)
            }
        }
    }
}

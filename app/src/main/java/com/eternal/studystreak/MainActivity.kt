package com.eternal.studystreak

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext

/** Incremented in onResume so permission status rows refresh after returning from system settings. */
val resumeCounter = mutableIntStateOf(0)

object AppVisible {
    @Volatile var now = false
}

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
        setContent { StudyTheme { Gate() } }
    }

    override fun onPause() {
        AppVisible.now = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        resumeCounter.intValue++
        AppVisible.now = true
        TrackerService.start(this)
    }
}

private data class Tab(val icon: ImageVector, val label: String)

private val TABS = listOf(
    Tab(Icons.Rounded.Home, "Home"),
    Tab(Icons.Rounded.History, "Activity"),
    Tab(Icons.Rounded.BarChart, "Insights"),
    Tab(Icons.Rounded.MenuBook, "Sources"),
    Tab(Icons.Rounded.Settings, "Settings")
)

/** Shows onboarding on first launch, then the app. */
@Composable
fun Gate() {
    val tick by Store.changed.collectAsState()
    val onboarded = remember(tick) { Store.prefs.onboarded }
    Crossfade(targetState = onboarded, animationSpec = tween(500), label = "gate") { done ->
        if (done) Root() else Onboarding()
    }
}

private val MILESTONES = listOf(1, 3, 7, 14, 30, 100)

@Composable
fun Root() {
    val tick by Store.changed.collectAsState()
    val st = remember(tick) { computeStats(Store.db.allDaily(), Store.prefs.goalMin) }
    var show by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(st.streak) {
        val m = MILESTONES.lastOrNull { st.streak >= it }
        if (m != null && m > Store.prefs.badgeShown) show = m
    }
    Box(Modifier.fillMaxSize()) {
        RootContent()
        FocusHost()
        AutoFocusPrompt(resumeCounter.intValue)
        show?.let { d ->
            BadgeCelebration(d) {
                Store.prefs.badgeShown = d
                show = null
            }
        }
    }
}

@Composable
private fun RootContent() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val tick by Store.changed.collectAsState()
    val live by Engine.live.collectAsState()
    val resumes = resumeCounter.intValue

    Scaffold(
        containerColor = C.Cream,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                TABS.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Ic(t.icon, if (tab == i) C.Purple else C.Ink) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = C.Yellow)
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            Crossfade(targetState = tab, animationSpec = tween(260), label = "tabs") { t ->
                when (t) {
                    0 -> {
                        val stats = remember(tick) { computeStats(Store.db.allDaily(), Store.prefs.goalMin) }
                        val missing = remember(tick, resumes) {
                            val m = ArrayList<String>()
                            if (!Perms.usage(ctx)) m.add("Usage access")
                            if (!Perms.notifListener(ctx)) m.add("Notification access")
                            if (Store.prefs.advanced && !Perms.accessibility(ctx)) m.add("Accessibility")
                            m
                        }
                        HomeScreen(tick, stats, Store.prefs.goalMin, live, missing) { tab = 4 }
                    }
                    1 -> ActivityScreen(tick)
                    2 -> InsightsScreen(tick)
                    3 -> SourcesScreen(tick)
                    else -> SettingsScreen(resumes)
                }
            }
        }
    }
}

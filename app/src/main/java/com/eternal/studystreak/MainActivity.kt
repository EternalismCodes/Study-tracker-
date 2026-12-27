package com.eternal.studystreak

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.background
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
        enableEdgeToEdge()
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

private val TABS = listOf(
    Tab(Icons.Rounded.Home, "Home"),
    Tab(Icons.Rounded.History, "Activity"),
    Tab(Icons.Rounded.BarChart, "Insights"),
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
        Backdrop(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().imePadding()) {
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
}

@Composable
private fun RootContent() {
    val ctx = LocalContext.current
    val pager = rememberPagerState { TABS.size }
    val scope = rememberCoroutineScope()
    var sources by rememberSaveable { mutableStateOf(false) }
    var island by rememberSaveable { mutableStateOf(false) }
    var revisit by rememberSaveable { mutableStateOf(false) }

    PagedApp(TABS, pager) { page ->
        val tick by Store.changed.collectAsState()
        val resumes = resumeCounter.intValue
        when (page) {
            0 -> {
                val live by Engine.live.collectAsState()
                val stats = remember(tick) { computeStats(Store.db.allDaily(), Store.prefs.goalMin) }
                val missing = remember(tick, resumes) {
                    val m = ArrayList<String>()
                    if (!Perms.usage(ctx)) m.add("Usage access")
                    if (!Perms.notifListener(ctx)) m.add("Notification access")
                    if (Store.prefs.advanced && !Perms.accessibility(ctx)) m.add("Accessibility")
                    m
                }
                HomeScreen(tick, stats, Store.prefs.goalMin, live, missing, island || sources || revisit, { island = true }, { revisit = true }) {
                    scope.launch { pager.animateScrollToPage(TABS.lastIndex) }
                }
            }
            1 -> ActivityScreen(tick)
            2 -> InsightsScreen(tick)
            else -> SettingsScreen(resumes) { sources = true }
        }
    }

    SubPage(island, onClose = { island = false }) {
        val tick by Store.changed.collectAsState()
        val stats = remember(tick) { computeStats(Store.db.allDaily(), Store.prefs.goalMin) }
        IslandPage(tick, stats.streak) { island = false }
    }
    SubPage(revisit, onClose = { revisit = false }) {
        val tick by Store.changed.collectAsState()
        RevisitPage(tick) { revisit = false }
    }
    SubPage(sources, onClose = { sources = false }) {
        val tick by Store.changed.collectAsState()
        SourcesScreen(tick) { sources = false }
    }
}

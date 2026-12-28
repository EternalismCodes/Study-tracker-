package com.eternal.studystreak

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Only a clear study verdict counts; unsure items are asked about instead. */
fun counts(r: Result, p: Prefs): Boolean =
    r.verdict == Verdict.STUDY

/** What the media sessions of the phone are playing right now (fed by MediaListener). */
/** Wakes the tracker loop early (screen on, something started playing) so idle sleeping loses nothing. */
object Wake {
    val ch = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
}

object MediaState {
    data class Info(val pkg: String, val title: String, val artist: String, val playing: Boolean, val durationSec: Int = 0)

    private val map = ConcurrentHashMap<String, Info>()
    private val lastPlay = ConcurrentHashMap<String, Long>()

    fun put(i: Info) {
        val was = map[i.pkg]?.playing == true
        map[i.pkg] = i
        if (i.playing) lastPlay[i.pkg] = System.currentTimeMillis()
        if (i.playing && !was) Wake.ch.trySend(Unit)
    }

    fun anyPlaying(): Boolean = map.values.any { it.playing }

    fun retain(pkgs: Set<String>) {
        map.keys.retainAll(pkgs)
    }

    fun clear() = map.clear()

    /** Playing now, or paused for less than 4 seconds (ads, buffering and seeking flicker the state). */
    fun playingVideo(): Info? {
        val now = System.currentTimeMillis()
        return map.values.firstOrNull {
            it.pkg in Known.youtube && it.title.isNotBlank() &&
                (it.playing || now - (lastPlay[it.pkg] ?: 0L) < 4_000L)
        }
    }
}

/** Latest visible title/text of a PDF viewer or browser (fed by the optional Accessibility Service). */
object WindowState {
    @Volatile private var pkg: String = ""
    @Volatile private var title: String = ""
    @Volatile private var text: String = ""
    @Volatile private var texts: List<String> = emptyList()
    @Volatile private var ts: Long = 0

    fun set(p: String, t: String, body: String, all: List<String> = emptyList()) {
        pkg = p
        title = t
        text = body
        texts = all
        ts = System.currentTimeMillis()
    }

    /** Every short text that was visible, to find a file name that is not the first text. */
    fun allTexts(p: String): List<String> = if (p == pkg) texts else emptyList()

    /** (title, text) if fresh for this package. */
    fun recent(p: String): Pair<String, String>? {
        if (p != pkg || System.currentTimeMillis() - ts > 30_000 || title.isBlank()) return null
        return title to text
    }
}

/** Apps that showed a ".pdf" file name in their title area, so any app can act as a PDF viewer. */
object PdfSeen {
    @Volatile private var pkg: String = ""
    @Volatile private var ts: Long = 0

    @Volatile private var name: String = ""

    /** [title] is remembered, because readers hide the file name once you start scrolling. */
    fun mark(p: String, title: String) {
        pkg = p
        name = title
        ts = System.currentTimeMillis()
    }

    fun title(p: String): String? = if (recent(p) && name.isNotBlank()) name else null

    /** Still reading it: keeps the memory alive for as long as the reader stays in front. */
    fun touch(p: String) {
        if (p == pkg && ts > 0L) ts = System.currentTimeMillis()
    }

    fun clear(p: String) {
        if (p == pkg) ts = 0
    }

    fun recent(p: String?): Boolean = p != null && p == pkg && System.currentTimeMillis() - ts < 20 * 60_000L
}

/** Set by the Accessibility Service while the YouTube Shorts player is on screen. */
object ShortsState {
    @Volatile private var ts: Long = 0
    @Volatile private var pkg: String = ""

    fun mark(p: String) {
        pkg = p
        ts = System.currentTimeMillis()
    }

    fun clear() {
        ts = 0
    }

    /**
     * Sticky while YouTube stays in front: while a Short plays the screen can stay quiet for a long time,
     * so a few seconds without a sighting must not end it.
     */
    fun active(fg: String?): Boolean = fg != null && fg == pkg && System.currentTimeMillis() - ts < 180_000L
}

object Engine {
    private var curPkg: String? = null
    private var curCls: String? = null
    private var lastEvent = 0L
    private var homes: Set<String>? = null

    val live = MutableStateFlow(Live())

    /** PDFs already judged as study, so a later page with little text does not undo that. */
    private val studyPdfs = ConcurrentHashMap<String, Result>()

    private fun homePackages(ctx: Context): Set<String> {
        homes?.let { return it }
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val set = ctx.packageManager.queryIntentActivities(i, 0)
            .map { it.activityInfo.packageName }
            .toMutableSet()
        set.add("com.android.systemui")
        homes = set
        return set
    }

    private val labels = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun label(ctx: Context, pkg: String): String = labels.getOrPut(pkg) {
        try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    /** Walks usage events since the last tick to know which app is in front. */
    private fun refreshForeground(ctx: Context, now: Long) {
        try {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val from = if (lastEvent == 0L) now - 2 * 3600_000L else lastEvent
            val ev = usm.queryEvents(from, now)
            val e = UsageEvents.Event()
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                when (e.eventType) {
                    1 -> { // ACTIVITY_RESUMED
                        curPkg = e.packageName
                        curCls = e.className
                    }
                    // ACTIVITY_PAUSED: only the activity that is in front can end it (an app opening a second
                    // screen of its own must not look like leaving the app)
                    2 -> if (curPkg == e.packageName && (curCls == null || curCls == e.className)) curPkg = null
                }
                if (e.timeStamp + 1 > lastEvent) lastEvent = e.timeStamp + 1
            }
            if (lastEvent == 0L) lastEvent = now
        } catch (e: Exception) {
            // usage access not granted yet: nothing to read
        }
    }

    private fun tierOf(r: Result): String = if (r.verdict == Verdict.UNKNOWN) "guess" else r.tier

    /** One sampling step: decide what the last [secs] seconds were and book them. */
    suspend fun tick(ctx: Context, secs: Int) {
        val p = Store.prefs
        val db = Store.db
        if (!p.trackingOn) {
            live.value = Live()
            return
        }
        val now = System.currentTimeMillis()
        val power = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager

        refreshForeground(ctx, now)
        val fg = if (power.isInteractive) curPkg else null
        val fgEff = if (fg == null || fg == ctx.packageName || fg in homePackages(ctx)) null else fg

        var study: Hit? = null
        var other: Hit? = null

        // 1) YouTube (or compatible) playing: in front, in the background or with the screen off
        val m = MediaState.playingVideo()
        if (m != null) {
            val shown = if (m.artist.isBlank()) m.title else "${m.title} · ${m.artist}"
            var r = Classifier.classify("${m.title} ${m.artist}", channel = m.artist)
            if (r.verdict == Verdict.UNKNOWN) r = Ask.remembered(Ask.about("YouTube", shown)) ?: r
            val h = Hit("YouTube", m.pkg, shown, r, channel = m.artist, learnText = "${m.title} ${m.artist}".trim().take(300))
            Ask.maybe(ctx, h)
            if (counts(r, p)) study = h else other = h
        } else if (fgEff != null && fgEff in Known.youtube && ShortsState.active(fgEff)) {
            other = Hit("YouTube", fgEff, "YouTube Shorts", Result(Verdict.NOT_STUDY, "shorts", 5))
        }

        // 2) apps / PDFs / web in front
        if (study == null && fgEff != null) {
            if (fgEff in p.studyApps) {
                study = Hit("App", fgEff, label(ctx, fgEff), Result(Verdict.STUDY, "your list"))
            } else if (fgEff in Known.entertainment) {
                // no classifier here: these apps do not offer study content
                other = Hit("App", fgEff, label(ctx, fgEff), Result(Verdict.NOT_STUDY, "entertainment app", 5))
            } else if ((fgEff in p.pdfViewers && fgEff !in Known.mixedViewers) || PdfSeen.recent(fgEff)) {
                val w = WindowState.recent(fgEff) ?: PdfSeen.title(fgEff)?.let { it to "" }
                if (p.advanced && w != null) {
                    PdfSeen.touch(fgEff)
                    // the open file's own name first; other names on screen only if that says nothing
                    var known = PdfIndex.lookup(ctx, w.first) ?: PdfIndex.lookupAny(ctx, WindowState.allTexts(fgEff))
                    if (known?.tier != "you" && Chapters.namesChapter(w.first)) {
                        known = Result(Verdict.STUDY, "NCERT chapter", 95)
                    }
                    var r = known ?: Classifier.classify(w.first + " " + w.second, deep = true)
                    if (r.verdict == Verdict.STUDY) studyPdfs[w.first] = r
                    else if (r.verdict == Verdict.UNKNOWN) r = studyPdfs[w.first] ?: r
                    if (r.verdict == Verdict.UNKNOWN) r = Ask.remembered(Ask.about("PDF", w.first.take(90))) ?: r
                    val h = Hit("PDF", fgEff, w.first.take(90), r)
                    if (r.verdict != Verdict.NOT_STUDY) {
                        Chapters.notePdf(w.first, WindowState.allTexts(fgEff).joinToString(" "))
                    }
                    if (known == null) Ask.maybe(ctx, h)
                    PdfIndex.diag.value = "Open now: ${w.first.take(60)}. " + when {
                        known != null -> "Known from its content: ${known.verdict.name.lowercase().replace('_', ' ')}."
                        PdfIndex.isReading() -> "Reading the file to check it..."
                        Store.prefs.pdfFolder.isBlank() && !Perms.allFiles(ctx) ->
                            "Judged by name and visible text only. Turn on All files access to read the file itself."
                        else -> "Judged by name and visible text; the file was not found on the phone yet."
                    }
                    if (counts(r, p)) study = h else if (other == null) other = h
                } else {
                    PdfIndex.diag.value = if (!p.advanced) {
                        "A PDF reader is open, but Advanced mode is off, so the file cannot be identified."
                    } else {
                        "A PDF reader is open, but its title could not be read. Check that the Accessibility service is on."
                    }
                    // with Advanced mode on, a PDF that cannot be identified never counts
                    if (!p.advanced && p.countUnverifiedPdf) {
                        study = Hit(
                            "PDF", fgEff, "PDF in ${label(ctx, fgEff)} (unverified)",
                            Result(Verdict.STUDY, "unverified", 70)
                        )
                    }
                }
            } else if (p.advanced && fgEff in Known.webApps) {
                val w = WindowState.recent(fgEff)
                if (w != null) {
                    var r = Classifier.classify(w.first + " " + w.second)
                    val about = Ask.about("Web", w.first.take(90), WindowState.allTexts(fgEff))
                    if (r.verdict == Verdict.UNKNOWN) r = Ask.remembered(about) ?: r
                    val h = Hit(
                        "Web", fgEff, w.first.take(90), r,
                        learnText = (w.first + " " + w.second).trim().take(300), about = about
                    )
                    Ask.maybe(ctx, h)
                    if (counts(r, p)) study = h else if (r.verdict == Verdict.NOT_STUDY && other == null) other = h
                }
            }
        }

        val day = LocalDate.now().toString()
        val s = study
        val o = other
        when {
            s != null -> {
                val goal = p.goalMin
                val goalWasMet = (db.allDaily()[day]?.studySec ?: 0) >= goal * 60
                Xp.balance() // opens the wallet before this time is added
                db.addSeconds(day, secs, 0, goal)
                if (goalWasMet) p.xpBonusSec = p.xpBonusSec + secs // double XP once the goal is met
                if (Focus.active()) p.focusStudiedSec = p.focusStudiedSec + secs
                db.addLog(day, s.kind, s.pkg, s.title, "STUDY", tierOf(s.result), secs, s.result.score)
                db.segTouch(
                    day, now, secs, s.kind, s.title, s.channel,
                    Subjects.of("${s.title} ${s.channel}") ?: ""
                )
                Chapters.note(s.title, s.kind, s.channel)
                live.value = Live("studying", s.title, true, s.result.score, tierOf(s.result))
            }
            o != null -> {
                db.addSeconds(day, 0, secs, p.goalMin)
                db.addLog(day, o.kind, o.pkg, o.title, "NOT_STUDY", tierOf(o.result), secs, o.result.score)
                if (o.kind == "YouTube" || (o.kind == "App" && o.pkg in Known.entertainment)) {
                    // past the free limit, watching uses up the bought time
                    if (p.guardYt && db.usage(day, "yt") >= p.ytLimitMin * 60) {
                        // a video whose cost was agreed to is paid one minute at a time, only for what is watched
                        val title = MediaState.playingVideo()?.title
                        if (p.advanced && p.passSec < secs && title != null && title in Guard.confirmed) Xp.buy(60)
                        p.passSec = (p.passSec - secs).coerceAtLeast(0)
                    }
                    db.addUsage(day, "yt", secs)
                }
                if (o.kind == "Web") db.addUsage(day, "web", secs)
                live.value = Live("distracted", o.title, false, o.result.score, tierOf(o.result))
            }
            fgEff != null -> {
                db.addSeconds(day, 0, secs, p.goalMin)
                live.value = Live("other", label(ctx, fgEff), false, 50, "")
            }
            else -> live.value = Live("idle", "", false, 50, "")
        }
        Store.bump()
    }
}

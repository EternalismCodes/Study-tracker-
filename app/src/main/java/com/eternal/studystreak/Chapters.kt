package com.eternal.studystreak

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Which NCERT chapter a video or PDF belongs to. An empty [chapter] means "looked, nothing fits". */
data class ChapTag(val cls: Int, val subject: String, val chapter: String, val conf: Int, val src: String) {
    val matched: Boolean get() = chapter.isNotBlank()
    fun display(): String = "Class $cls | $subject | $chapter"
}

data class ChapRow(val cls: Int, val subject: String, val chapter: String, val min: Int, val lastDay: String, val lastEnd: Long)
data class Coverage(val subject: String, val touched: Int, val total: Int)
data class Strength(val subject: String, val score: Int, val label: String, val min30: Int, val days30: Int, val note: String)
data class ChapterReport(
    val cls: Int,
    val current: ChapRow?,
    val currentToday: Boolean,
    val all: List<ChapRow>,
    val week: List<ChapRow>,
    val coverage: List<Coverage>,
    val strengths: List<Strength>,
    val taggedMin: Int,
    val untaggedMin: Int
)

/**
 * Matches what you study to NCERT chapters for your class.
 * 1. keywords: the chapter name in the title / channel / PDF text, with a subject check;
 * 2. optional AI (any provider), only when the keywords are unsure, answering from the chapter list of your class in a
 *    fixed JSON format that is verified. Results are remembered, so each title is looked at once.
 */
object Chapters {
    private val STOP = setOf(
        "and", "the", "its", "our", "how", "what", "are", "from", "for", "with", "around", "some", "their", "that",
        "this", "into", "does", "do", "a", "of", "in", "to", "is", "on", "or", "we"
    )

    private class Cand(val ch: Chapter, val toks: Set<String>, val phrase: String)

    private fun stem(t: String) = if (t.length > 4 && t.endsWith("s") && !t.endsWith("ss")) t.dropLast(1) else t

    private fun tokens(s: String): Set<String> =
        Classifier.norm(s).split(' ').filter { it.length >= 3 && it !in STOP }.map { stem(it) }.toSet()

    private val cands by lazy { Ncert.all.map { Cand(it, tokens(it.name), " " + Classifier.norm(it.name) + " ") } }
    private val core = setOf("Physics", "Chemistry", "Maths", "Biology")
    private val chNo = Regex("(?:chapter|ch|lesson)\\s*(\\d{1,2})")

    private val tags = ConcurrentHashMap<String, ChapTag>()
    private val seen = ConcurrentHashMap.newKeySet<String>()
    private val loaded = AtomicBoolean(false)

    /** The chapter of the item being studied right now (shown on Home). */
    val now = MutableStateFlow("")
    val status = MutableStateFlow("")

    @Volatile private var nowTag: ChapTag? = null
    @Volatile private var nowAt = 0L

    private fun setNow(t: ChapTag?) {
        nowTag = t
        nowAt = if (t != null) System.currentTimeMillis() else 0L
        now.value = t?.display() ?: ""
    }

    /** Chapter being studied this minute, only when the match is confident and was refreshed very recently. */
    fun sureNow(): ChapTag? {
        val t = nowTag ?: return null
        return if (t.conf >= 70 && System.currentTimeMillis() - nowAt < 90_000L) t else null
    }

    private fun ensureLoaded() {
        if (loaded.compareAndSet(false, true)) {
            for ((k, t) in Store.db.chapAll()) tags[k] = t
        }
    }

    private val pdfExt = Regex("\\.pdf$", RegexOption.IGNORE_CASE)

    fun keyOf(label: String): String = Classifier.norm(label.trim().replace(pdfExt, ""))

    /** Exact tag, or a PDF/title whose key contains the other. */
    fun find(label: String): ChapTag? {
        ensureLoaded()
        val k = keyOf(label)
        tags[k]?.let { return it }
        if (k.length < 8) return null
        for ((key, t) in tags) {
            if (key.length >= 8 && (k.contains(key) || key.contains(k))) return t
        }
        return null
    }

    // ---------------------------------------------------------------- keyword matching

    private data class Scored(val ch: Chapter, val conf: Int)

    private fun scoreAll(text: String, cls: Int): List<Scored> {
        val norm = Classifier.norm(text)
        val padded = " $norm "
        val tt = tokens(text)
        val subj = Subjects.of(text)
        val cue = subj != null || padded.contains(" class ") || padded.contains(" ncert ") ||
            padded.contains(" chapter ") || padded.contains(" cbse ")
        val nums = chNo.findAll(text.lowercase()).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
        val out = ArrayList<Scored>()
        for (c in cands) {
            if (cls in 6..12 && c.ch.cls != cls) continue
            if (c.toks.isEmpty()) continue
            if (c.toks.size == 1 && !cue) continue
            val matched = c.toks.count { it in tt }
            val frac = matched.toDouble() / c.toks.size
            var s = when {
                padded.contains(c.phrase) -> 1.0
                c.toks.size >= 2 && matched >= 2 && frac >= 0.67 -> frac * 0.9
                c.toks.size == 1 && matched == 1 -> 0.7
                else -> continue
            }
            if (subj != null && subj in core) s += if (subj == c.ch.subject) 0.12 else -0.3
            if (c.ch.no in nums) s += 0.08
            out.add(Scored(c.ch, (s * 100).toInt().coerceIn(0, 100)))
        }
        return out.sortedByDescending { it.conf }
    }

    /** (tag or null, best confidence seen). Needs a clear winner. */
    private fun local(text: String, cls: Int): Pair<ChapTag?, Int> {
        val sc = scoreAll(text, cls)
        val best = sc.firstOrNull() ?: return null to 0
        val second = sc.getOrNull(1)
        val clear = second == null || best.conf - second.conf >= 12 ||
            (second.ch.name == best.ch.name && second.ch.subject == best.ch.subject)
        val tag = if (best.conf >= 60 && clear) ChapTag(best.ch.cls, best.ch.subject, best.ch.name, best.conf, "local") else null
        return tag to best.conf
    }

    /** True when a title plainly names an NCERT chapter, of your class or (word for word) of any class. */
    fun namesChapter(title: String): Boolean {
        val label = title.trim().replace(pdfExt, "").replace('_', ' ').replace('-', ' ')
        if (scoreAll(label, Store.prefs.myClass).any { it.conf >= 70 }) return true
        return scoreAll(label, 0).any { it.conf >= 90 }
    }

    // ---------------------------------------------------------------- AI

    private class Job(val key: String, val text: String, val cls: Int)

    private val queue = Channel<Job>(200)
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val tries = ConcurrentHashMap<String, Int>()

    private fun enqueue(job: Job): Boolean {
        if ((tries[job.key] ?: 0) >= 4 || !pending.add(job.key)) return false
        tries[job.key] = (tries[job.key] ?: 0) + 1
        val ok = queue.trySend(job).isSuccess
        if (!ok) pending.remove(job.key)
        if (ok) startWorker()
        return ok
    }
    private var workerOn = false
    private var aiDay = ""
    private var aiCount = 0

    private fun aiReady(): Boolean {
        val p = Store.prefs
        return p.aiMode > 0 && p.apiKey.isNotBlank() && p.myClass in 6..12
    }

    private fun wantsAi(hasLocal: Boolean, conf: Int): Boolean = when (Store.prefs.aiMode) {
        1 -> conf < 35 && !hasLocal
        2 -> !hasLocal
        3 -> !hasLocal || conf < 75
        4 -> true
        else -> false
    }

    private fun startWorker() {
        if (workerOn) return
        workerOn = true
        Store.scope.launch {
            for (job in queue) {
                val today = LocalDate.now().toString()
                if (aiDay != today) {
                    aiDay = today
                    aiCount = 0
                }
                if (aiCount >= 120) {
                    status.value = "Daily AI limit for chapters reached. The rest continues tomorrow."
                    continue
                }
                aiCount++
                try {
                    runAi(job)
                } catch (e: Exception) {
                    pending.remove(job.key)
                }
                delay(700)
            }
        }
    }

    private suspend fun runAi(job: Job) {
        val list = Ncert.forClass(job.cls)
        if (list.isEmpty()) return
        val r = Ai.chooseChapter(job.cls, job.text.take(500), list)
        val prior = tags[job.key]
        if (prior?.src == "you" || prior?.src == "skip") {
            pending.remove(job.key)
            return
        }
        if (r == null) {
            // call failed or the reply was rejected: say so, and allow a retry
            status.value = "AI could not place \"${job.text.take(30)}\": no valid reply from the provider. Check the AI test in Settings."
            seen.remove(job.key)
            pending.remove(job.key)
            return
        }
        pending.remove(job.key)
        val (id, conf) = r
        var tag = ChapTag(job.cls, "", "", conf, "none")
        if (id >= 1 && conf >= 55) {
            val pick = list[id - 1]
            val subj = Subjects.of(job.text)
            val clash = subj != null && subj in core && pick.subject in core && subj != pick.subject
            if (!clash) tag = ChapTag(pick.cls, pick.subject, pick.name, conf, "ai")
        }
        if (!tag.matched && prior != null && prior.matched) return // never replace a keyword match with "nothing"
        put(job.key, tag)
    }

    private fun put(key: String, t: ChapTag) {
        tags[key] = t
        Store.db.chapPut(key, t)
        Store.bump()
    }

    // ---------------------------------------------------------------- entry points

    // ---------------------------------------------------------------- NCERT file codes (jesc101.pdf)

    private val ncertCode = Regex("(?<![a-z0-9])([f-l])e(sc|ph|ch|bo|mh|cu|gp)([1-3])(\\d{2})(?![0-9])")

    /** Chapters in the first volume of two-part books: part 2 files restart at chapter 1. */
    private val part1Count = mapOf(
        "7Maths" to 8, "8Maths" to 7, "9Maths" to 8,
        "11Physics" to 7, "11Chemistry" to 6, "12Physics" to 8, "12Chemistry" to 5, "12Maths" to 6
    )

    /** NCERT's own file names: class letter (f=6 ... l=12), "e", subject, book part, two-digit chapter. */
    private fun fromCode(name: String): ChapTag? {
        val m = ncertCode.find(name.lowercase()) ?: return null
        val cls = m.groupValues[1][0] - 'a' + 1
        val sub = m.groupValues[2]
        val part = m.groupValues[3].toInt()
        var no = m.groupValues[4].toInt()
        val subject = when {
            cls <= 10 && (sub == "sc" || sub == "cu") -> "Science"
            cls <= 10 && (sub == "mh" || sub == "gp") -> "Maths"
            cls >= 11 && sub == "ph" -> "Physics"
            cls >= 11 && sub == "ch" -> "Chemistry"
            cls >= 11 && sub == "bo" -> "Biology"
            cls >= 11 && sub == "mh" -> "Maths"
            else -> return null
        }
        if (part == 2) no += part1Count["$cls$subject"] ?: 0
        val ch = Ncert.forClass(cls).firstOrNull {
            it.no == no && (if (subject == "Science") it.subject != "Maths" else it.subject == subject)
        } ?: return null
        return ChapTag(ch.cls, ch.subject, ch.name, 90, "code")
    }

    private val pdfSeenAt = ConcurrentHashMap<String, Long>()

    /** A PDF being read: its file name, plus whatever text is visible on the page right now. */
    fun notePdf(name: String, visible: String) {
        if (name.isBlank()) return
        ensureLoaded()
        val key = keyOf(name)
        if (key.length < 3) return
        val have = tags[key]
        if (have?.src == "skip") {
            setNow(null)
            return
        }
        if (have != null && have.matched) {
            setNow(have)
            return
        }
        val nowMs = System.currentTimeMillis()
        if (nowMs - (pdfSeenAt[key] ?: 0L) < 45_000L) return
        pdfSeenAt[key] = nowMs
        val coded = fromCode(name)
        if (coded != null) {
            put(key, coded)
            setNow(coded)
            return
        }
        val cls = Store.prefs.myClass
        val text = "$name ${visible.take(500)}"
        val (tag, conf) = local(text, cls)
        if (tag != null) {
            put(key, tag)
            setNow(tag)
            return
        }
        setNow(null)
        if (aiReady() && wantsAi(false, conf) && enqueue(Job(key, text, cls))) {}
    }

    /** Called by the engine for every study label. Cheap: keyword match once per title, AI queued only if needed. */
    fun note(label: String, kind: String, extra: String = "") {
        if (kind == "App" || label.isBlank()) return
        ensureLoaded()
        val key = keyOf(label)
        if (key.length < 4) return
        val have = tags[key]
        if (have != null) {
            setNow(have.takeIf { it.matched })
            return
        }
        if (!seen.add(key)) {
            setNow(find(label)?.takeIf { it.matched })
            return
        }
        val cls = Store.prefs.myClass
        val text = "$label $extra"
        fromCode(label)?.let { put(key, it); setNow(it); return }
        val (tag, conf) = local(text, cls)
        if (tag != null) put(key, tag)
        setNow(tag)
        if (aiReady() && wantsAi(tag != null, conf) && enqueue(Job(key, text, cls))) {}
    }

    /** PDF with its OCR text available: richer than the title alone. */
    fun noteText(name: String, text: String) {
        val key = keyOf(name)
        if (key.length < 4) return
        ensureLoaded()
        if (tags[key]?.src == "you" || tags[key]?.src == "skip") return
        fromCode(name)?.let { put(key, it); return }
        val cls = Store.prefs.myClass
        val full = "$name ${text.take(600)}"
        val (tag, conf) = local(full, cls)
        val old = tags[key]
        if (tag != null && (old == null || !old.matched || old.src != "ai")) put(key, tag)
        else if (old == null && aiReady() && wantsAi(false, conf) && enqueue(Job(key, full, cls))) {}
        else if (old != null && !old.matched && aiReady() && enqueue(Job(key, full, cls))) {}
    }

    /** Class changed: tags depend on it, so start fresh. */
    fun onClassChanged() {
        Store.db.chapClear()
        tags.clear()
        seen.clear()
        now.value = ""
        status.value = ""
        Store.bump()
    }

    /** Study time that has no chapter, longest first. [tried] is set once AI has said none fits. */
    data class Unmatched(val label: String, val channel: String, val min: Int, val tried: Boolean)

    val matching = MutableStateFlow(false)

    fun unmatched(): List<Unmatched> {
        ensureLoaded()
        class Acc(val label: String, val channel: String, var ms: Long = 0L)
        val out = LinkedHashMap<String, Acc>()
        for (s in Store.db.segs(LocalDate.now().minusDays(120).toString())) {
            if (s.mode == "App" || s.mode == "Book") continue
            val k = keyOf(s.label)
            if (k.isBlank() || tags[k]?.src == "skip" || find(s.label)?.matched == true) continue
            out.getOrPut(k) { Acc(s.label, s.channel) }.ms += s.end - s.start
        }
        return out.entries.sortedByDescending { it.value.ms }.map { (k, a) ->
            Unmatched(a.label, a.channel, (a.ms / 60_000L).toInt(), tags[k]?.src == "none")
        }
    }

    /** The user's own choice; null means "this belongs to no chapter". It is never overwritten. */
    fun assign(label: String, chapter: Chapter?) {
        ensureLoaded()
        put(
            keyOf(label),
            if (chapter == null) ChapTag(Store.prefs.myClass, "", "", 100, "skip")
            else ChapTag(chapter.cls, chapter.subject, chapter.name, 100, "you")
        )
    }

    /** "Match with AI": goes through everything unmatched, a few items per request, and says how it went. */
    fun analyzeAll() {
        ensureLoaded()
        if (!aiReady()) {
            status.value = "Set your class, turn AI on and add an API key in Settings first."
            return
        }
        if (!matching.compareAndSet(false, true)) return
        Store.scope.launch {
            try {
                matchAll()
            } catch (e: Exception) {
                status.value = "Matching stopped: ${e.message ?: "unknown error"}"
            } finally {
                matching.value = false
                Store.bump()
            }
        }
    }

    private suspend fun matchAll() {
        val cls = Store.prefs.myClass
        val list = Ncert.forClass(cls)
        var matched = 0
        // file names and titles that name their chapter need no AI
        val rest = unmatched().take(60).filter { u ->
            val tag = fromCode(u.label) ?: local("${u.label} ${u.channel}", cls).first
            if (tag != null) {
                put(keyOf(u.label), tag)
                matched++
            }
            tag == null
        }
        var none = 0
        var done = 0
        var answered = 0
        for (batch in rest.chunked(8)) {
            status.value = "Asking AI: $done of ${rest.size} done..."
            val (answers, error) = Ai.chooseChapters(cls, batch.map { "${it.label} ${it.channel}".trim() }, list)
            if (answers == null) {
                status.value = "Stopped after $matched matched. The AI provider said: $error"
                return
            }
            batch.forEachIndexed { i, u ->
                val answer = answers[i] ?: return@forEachIndexed
                answered++
                val (id, conf) = answer
                if (id >= 1 && conf >= 55) {
                    val c = list[id - 1]
                    put(keyOf(u.label), ChapTag(c.cls, c.subject, c.name, conf, "ai"))
                    matched++
                } else {
                    put(keyOf(u.label), ChapTag(cls, "", "", conf, "none"))
                    none++
                }
            }
            done += batch.size
        }
        val unanswered = done - answered
        status.value = "Matched $matched." +
            (if (none > 0) " $none fit no Class $cls chapter; sort them yourself below." else "") +
            (if (unanswered > 0) " $unanswered got no answer; press again." else "")
    }

    // ---------------------------------------------------------------- report

    fun report(): ChapterReport {
        ensureLoaded()
        val p = Store.prefs
        val today = LocalDate.now()
        val from = today.minusDays(120).toString()
        val weekFrom = today.minusDays(6).toString()
        val monthFrom = today.minusDays(29).toString()
        val segs = Store.db.segs(from)

        class Acc(var ms: Long = 0, var lastDay: String = "", var lastEnd: Long = 0, var weekMs: Long = 0)
        val acc = HashMap<Triple<Int, String, String>, Acc>()
        var taggedMs = 0L
        var untaggedMs = 0L
        class Sub(var ms: Long = 0, val days: HashSet<String> = HashSet())
        val subs = HashMap<String, Sub>()

        for (s in segs) {
            if (s.mode == "App" && s.subject.isBlank()) continue
            val len = s.end - s.start
            val t = if (s.mode == "App") null else find(s.label)?.takeIf { it.matched }
            if (t != null) {
                val a = acc.getOrPut(Triple(t.cls, t.subject, t.chapter)) { Acc() }
                a.ms += len
                if (s.end > a.lastEnd) {
                    a.lastEnd = s.end
                    a.lastDay = s.day
                }
                if (s.day >= weekFrom) a.weekMs += len
                taggedMs += len
            } else if (s.mode != "App" && s.mode != "Book" && tags[keyOf(s.label)]?.src != "skip") {
                untaggedMs += len
            }
            if (s.day >= monthFrom) {
                val subject = t?.subject ?: s.subject
                if (subject.isNotBlank()) {
                    val x = subs.getOrPut(subject) { Sub() }
                    x.ms += len
                    x.days.add(s.day)
                }
            }
        }

        fun rows(sel: (Acc) -> Long) = acc.entries
            .map { (k, a) -> ChapRow(k.first, k.second, k.third, (sel(a) / 60_000L).toInt(), a.lastDay, a.lastEnd) }
            .filter { it.min > 0 }
            .sortedByDescending { it.min }
        val all = rows { it.ms }
        val week = rows { it.weekMs }
        val current = all.maxByOrNull { it.lastEnd }

        // coverage of the syllabus of the chosen class (or of every class that shows up)
        val classes = if (p.myClass in 6..12) listOf(p.myClass) else all.map { it.cls }.distinct().sorted()
        val coverage = ArrayList<Coverage>()
        val covBySubject = HashMap<String, Int>()
        for (c in classes) {
            val list = Ncert.forClass(c)
            for (subject in list.map { it.subject }.distinct()) {
                val total = list.count { it.subject == subject }
                val touched = all.count { it.cls == c && it.subject == subject && it.min >= 10 }
                coverage.add(Coverage(if (classes.size > 1) "Class $c $subject" else subject, touched, total))
                if (classes.size == 1) covBySubject[subject] = if (total == 0) 0 else touched * 100 / total
            }
        }

        // strengths: from time, regularity, depth and (for NCERT subjects) syllabus coverage; not from marks
        val strengths = subs.entries.map { (subject, x) ->
            val min30 = (x.ms / 60_000L).toInt()
            val days = x.days.size
            val consistency = minOf(100, days * 100 / 12)
            val volume = minOf(100, min30 * 100 / 600)
            val chapters = all.filter { it.subject == subject && it.min >= 10 }
            val depth = if (chapters.isEmpty()) 0 else minOf(100, chapters.map { it.min }.average().toInt() * 100 / 60)
            val cov = covBySubject[subject]
            val score = if (cov != null) {
                (0.35 * cov + 0.25 * consistency + 0.2 * depth + 0.2 * volume).toInt()
            } else {
                (0.45 * consistency + 0.55 * volume).toInt()
            }
            val label = when {
                score >= 70 -> "Strong"
                score >= 40 -> "Steady"
                else -> "Needs more time"
            }
            val note = if (cov != null) {
                val t = coverage.firstOrNull { it.subject == subject }
                "${t?.touched ?: 0} of ${t?.total ?: 0} chapters studied, $days study days this month"
            } else {
                "$days study days this month"
            }
            Strength(subject, score.coerceIn(0, 100), label, min30, days, note)
        }.filter { it.min30 > 0 }.sortedByDescending { it.score }

        val currentToday = current != null && current.lastDay == today.toString()
        return ChapterReport(p.myClass, current, currentToday, all, week, coverage, strengths, (taggedMs / 60_000L).toInt(), (untaggedMs / 60_000L).toInt())
    }
}

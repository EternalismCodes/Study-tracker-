package com.eternal.studystreak

import kotlin.math.exp
import kotlin.math.ln

/** Built-in vocabulary: phrase to weight. Phrases are matched on word boundaries. */
object Seeds {
    val study: List<Pair<String, Int>> = listOf(
        // video / lesson words
        "oneshot" to 2, "one shot" to 2, "lecture" to 2, "lectures" to 2, "ncert" to 2,
        "jee" to 2, "neet" to 2, "upsc" to 2, "cbse" to 2, "icse" to 2, "gate" to 1,
        "full course" to 2, "crash course" to 2, "revision" to 2, "chapter" to 2,
        "board exam" to 2, "boards" to 1, "pyq" to 2, "syllabus" to 2, "tutorial" to 2,
        "masterclass" to 2, "numericals" to 2, "formula" to 2, "formulas" to 2, "mcq" to 2,
        "class 9" to 2, "class 10" to 2, "class 11" to 2, "class 12" to 2,
        "mock test" to 2, "previous year" to 2, "marathon" to 1, "complete chapter" to 2,
        "lecture notes" to 2, "dsa" to 2, "algorithm" to 2, "algorithms" to 2,
        "study" to 1, "studying" to 1, "exam" to 1, "exams" to 1, "physics" to 1, "chemistry" to 1,
        "maths" to 1, "mathematics" to 1, "math" to 1, "biology" to 1, "science" to 1,
        "history" to 1, "geography" to 1, "economics" to 1, "polity" to 1, "grammar" to 1,
        "explained" to 1, "lesson" to 1, "notes" to 1, "course" to 1, "class" to 1,
        "anatomy" to 1, "physiology" to 1, "pharmacology" to 1, "pathology" to 1, "medicine" to 1,
        "acupuncture" to 1, "acupressure" to 1, "homeopathy" to 1, "materia medica" to 1,
        "programming" to 1, "python" to 1, "kotlin" to 1, "java" to 1, "calculus" to 1,
        "algebra" to 1, "trigonometry" to 1, "concept" to 1, "concepts" to 1, "solved" to 1,
        "solution" to 1, "solutions" to 1, "organic" to 1, "inorganic" to 1, "thermodynamics" to 1,
        // well known educational channels
        "physics wallah" to 3, "pw" to 2, "alakh pandey" to 3, "unacademy" to 3, "vedantu" to 3,
        "khan academy" to 3, "3blue1brown" to 3, "crashcourse" to 3, "ted ed" to 3,
        "neso academy" to 3, "gate smashers" to 3, "apni kaksha" to 3, "studyiq" to 3, "study iq" to 3,
        "drishti ias" to 3, "khan sir" to 3, "magnet brains" to 3, "infinity learn" to 3,
        "freecodecamp" to 3, "cs dojo" to 3, "nptel" to 3, "mit opencourseware" to 3,
        "organic chemistry tutor" to 3, "jenny s lectures" to 3, "abdul bari" to 3,
        "code with harry" to 3, "apna college" to 3, "love babbar" to 3, "striver" to 3,
        "namaste javascript" to 3, "aman dhattarwal" to 3, "arvind arora" to 3, "mohit tyagi" to 3,
        "vision ias" to 3, "adda247" to 3, "testbook" to 3, "byju s" to 2, "doubtnut" to 3,
        // Hindi
        "लेक्चर" to 2, "अध्याय" to 2, "कक्षा" to 1, "परीक्षा" to 1, "पाठ" to 1, "व्याख्यान" to 2
    )

    val other: List<Pair<String, Int>> = listOf(
        "prank" to 2, "vlog" to 2, "vlogs" to 2, "funny" to 2, "comedy" to 2, "meme" to 2, "memes" to 2,
        "trailer" to 2, "gameplay" to 2, "reaction" to 2, "roast" to 2, "full movie" to 2,
        "web series" to 2, "official video" to 2, "music video" to 2, "lyrics" to 2, "remix" to 2,
        "mashup" to 2, "asmr" to 2, "unboxing" to 2, "highlights" to 2, "ipl" to 2,
        "bgmi" to 2, "pubg" to 2, "minecraft" to 2, "free fire" to 2, "gta" to 2, "fortnite" to 2,
        "tiktok" to 2, "gossip" to 2, "podcast clips" to 2, "stand up" to 2,
        "song" to 1, "songs" to 1, "movie" to 1, "episode" to 1, "cartoon" to 1, "gaming" to 1,
        "shorts" to 1, "reels" to 1, "viral" to 1, "challenge" to 1, "cricket" to 1,
        "football" to 1, "match" to 1, "dance" to 1, "bollywood" to 1, "netflix" to 1,
        "carryminati" to 3, "t series" to 3, "tseries" to 3, "mrbeast" to 3, "mr beast" to 3,
        "techno gamerz" to 3, "triggered insaan" to 3, "bb ki vlogs" to 3, "sourav joshi" to 3,
        "zee music" to 3, "sony sab" to 3, "star plus" to 3,
        "रील" to 2, "गाना" to 1, "फिल्म" to 1, "कॉमेडी" to 2
    )
}

/** Subject packs offered in onboarding. Picking a subject makes its words count as study. */
object Topics {
    val packs: LinkedHashMap<String, List<String>> = linkedMapOf(
        "JEE / NEET" to listOf(
            "jee main", "jee advanced", "neet ug", "kinematics", "electrostatics", "thermodynamics",
            "organic chemistry", "mole concept", "genetics", "cell biology", "human physiology",
            "rotational motion", "optics", "modern physics", "coordination compounds"
        ),
        "UPSC / Civil services" to listOf(
            "upsc", "ias", "ips", "prelims", "mains", "polity", "laxmikant", "ethics", "current affairs",
            "essay writing", "csat", "indian economy", "geography optional", "ncert summary"
        ),
        "CBSE / School" to listOf(
            "cbse", "ncert", "class 10", "class 12", "board exam", "sample paper", "chapter wise",
            "important questions", "icse", "state board", "sst", "social science"
        ),
        "Medical / Health" to listOf(
            "anatomy", "physiology", "biochemistry", "pathology", "pharmacology", "microbiology",
            "mbbs", "nursing", "clinical", "diagnosis", "materia medica", "therapeutics"
        ),
        "Acupressure / Alternative medicine" to listOf(
            "acupressure", "acupuncture", "meridian", "homeopathy", "electro homeopathy", "reflexology",
            "pressure points", "clinical acupuncture", "ayurveda", "naturopathy", "chumbak chikitsa"
        ),
        "Programming" to listOf(
            "programming", "coding", "javascript", "python", "kotlin", "java", "android development",
            "data structures", "algorithms", "leetcode", "system design", "web development", "react",
            "machine learning", "sql", "git"
        ),
        "College / University" to listOf(
            "semester", "engineering", "btech", "bsc", "msc", "university exam", "unit 1", "unit 2",
            "important questions", "previous year paper", "lab viva", "assignment solution"
        ),
        "GATE / Engineering" to listOf(
            "gate cse", "gate ece", "digital electronics", "operating system", "computer networks",
            "dbms", "theory of computation", "signals and systems", "engineering mathematics",
            "control systems", "thermodynamics", "fluid mechanics"
        ),
        "Commerce / CA" to listOf(
            "accountancy", "ca foundation", "ca inter", "cs executive", "business studies", "taxation",
            "auditing", "cost accounting", "gst", "company law", "economics", "bcom"
        ),
        "SSC / Banking / Govt exams" to listOf(
            "ssc cgl", "ssc chsl", "ibps", "sbi po", "railway exam", "rrb ntpc", "reasoning", "quantitative aptitude",
            "english grammar", "general awareness", "static gk", "banking awareness"
        ),
        "Languages" to listOf(
            "english speaking", "spoken english", "vocabulary", "ielts", "toefl", "grammar", "hindi grammar",
            "sanskrit", "french lesson", "german lesson", "japanese lesson", "pronunciation"
        )
    )
}

object Classifier {
    private val nb = HashMap<String, DoubleArray>()
    private var totS = 0.0
    private var totO = 0.0
    private val cache = HashMap<String, Result>()
    private lateinit var db: Db
    private val splitter = Regex("[^a-z0-9\\u0900-\\u097F]+")

    private val studyN by lazy { Seeds.study.map { norm(it.first) to it.second } }
    private val otherN by lazy { Seeds.other.map { norm(it.first) to it.second } }

    fun norm(t: String): String = t.lowercase().replace(splitter, " ").trim()

    private fun tokens(t: String): List<String> =
        norm(t).split(' ').filter { it.length >= 3 }.distinct()

    @Synchronized
    fun init(d: Db) {
        db = d
        nb.putAll(d.nbLoad())
        if (nb.isEmpty()) {
            Seeds.study.forEach { train(it.first, true, it.second.toDouble()) }
            Seeds.other.forEach { train(it.first, false, it.second.toDouble()) }
        } else {
            totS = 0.0
            totO = 0.0
            nb.values.forEach {
                totS += it[0]
                totO += it[1]
            }
        }
    }

    /** Re-reads the learned words after the database was replaced (import). */
    @Synchronized
    fun reload() {
        nb.clear()
        cache.clear()
        init(db)
    }

    @Synchronized
    fun clearCache() {
        cache.clear()
    }

    private fun train(text: String, study: Boolean, w: Double) {
        for (tok in tokens(text)) {
            val a = nb.getOrPut(tok) { DoubleArray(2) }
            if (study) {
                a[0] += w
                totS += w
            } else {
                a[1] += w
                totO += w
            }
            db.nbAdd(tok, if (study) w else 0.0, if (study) 0.0 else w)
        }
    }

    /** The user told us what something really was: remember the exact title and teach the model. */
    @Synchronized
    fun learn(text: String, study: Boolean) {
        val key = norm(text)
        if (key.isBlank()) return
        db.setOverride(key, if (study) "STUDY" else "NOT_STUDY")
        train(key, study, 3.0)
        cache.clear()
    }

    private fun customList(raw: String): List<String> =
        raw.split(',', '\n').map { norm(it) }.filter { it.isNotBlank() }

    private fun keywordScores(key: String): Pair<Int, Int> {
        val padded = " $key "
        val p = Store.prefs
        var s = 0
        var o = 0
        for ((w, v) in studyN) if (padded.contains(" $w ")) s += v
        for ((w, v) in otherN) if (padded.contains(" $w ")) o += v
        // subjects picked in onboarding
        for (t in p.topics) {
            Topics.packs[t]?.forEach { w -> if (padded.contains(" ${norm(w)} ")) s += 2 }
        }
        for (w in customList(p.customStudy)) if (padded.contains(" $w ")) s += 3
        for (w in customList(p.customOther)) if (padded.contains(" $w ")) o += 3
        return s to o
    }

    /** Naive Bayes over known tokens. Returns (probability study, number of known tokens). */
    @Synchronized
    private fun nbScore(key: String): Pair<Double, Int> {
        val v = nb.size.coerceAtLeast(1)
        var logS = 0.0
        var logO = 0.0
        var known = 0
        for (tok in tokens(key)) {
            val a = nb[tok] ?: continue
            known++
            logS += ln((a[0] + 0.5) / (totS + 0.5 * v))
            logO += ln((a[1] + 0.5) / (totO + 0.5 * v))
        }
        if (known == 0) return 0.5 to 0
        return (1.0 / (1.0 + exp(logO - logS))) to known
    }

    /** Local (offline) meter value from keywords and the on-device model. */
    private fun local(key: String, deep: Boolean): Int {
        val (s, o) = keywordScores(key)
        val d = s - o
        val k = if (deep) 5 else 12
        val kw: Int? = if (s == 0 && o == 0) null else (50 + k * d).coerceIn(3, 97)
        val (p, known) = nbScore(key)
        val nbv: Int? = if (known >= 1) (p * 100).toInt() else null
        val v: Int = if (kw != null && nbv != null) {
            (kw * 2 + nbv) / 3
        } else if (kw != null) {
            kw
        } else if (nbv != null) {
            50 + ((nbv - 50) * 0.7).toInt()
        } else {
            50
        }
        return v.coerceIn(2, 98)
    }

    /**
     * Classifies a title (or, with [deep], a document name plus its text) and returns the meter value.
     * [channel] lets the web check look the channel up when the meter is undecided.
     */
    suspend fun classify(raw: String, deep: Boolean = false, channel: String? = null): Result {
        val text = raw.trim().take(if (deep) 4000 else 300)
        val key = norm(text)
        if (key.isBlank()) return Result(Verdict.UNKNOWN, "empty", 50)
        val ck = "$deep|${channel ?: ""}|$key"
        synchronized(this) { cache[ck] }?.let { return it }
        val r = compute(text, key, deep, channel)
        synchronized(this) { cache[ck] = r }
        return r
    }

    private suspend fun compute(text: String, key: String, deep: Boolean, channel: String?): Result {
        // 1. an answer the user gave earlier always wins
        db.getOverride(key)?.let {
            return Result(Verdict.valueOf(it), "you", if (it == "STUDY") 97 else 3)
        }

        val p = Store.prefs
        var score = local(key, deep)
        val tiers = ArrayList<String>()
        tiers.add("keywords")

        // 2. undecided and it is a video: does a quick web look-up know the channel?
        if (!channel.isNullOrBlank() && p.webSearch && score in 36..64) {
            val w = WebCheck.channelScore(channel)
            if (w != null) {
                score = (score + w) / 2
                tiers.add("web")
            }
        }

        // 3. AI, depending on how often the user wants it used
        val mode = p.aiMode
        if (mode > 0 && p.apiKey.isNotBlank()) {
            val (lo, hi) = when (mode) {
                1 -> 44 to 56
                2 -> 35 to 65
                3 -> 20 to 80
                else -> 0 to 100
            }
            if (score in lo..hi) {
                val ai = Ai.judge(text.take(if (deep) 900 else 300), channel, score)
                if (ai != null) {
                    val aiScore = when (ai.verdict) {
                        Verdict.STUDY -> ai.confidence
                        Verdict.NOT_STUDY -> 100 - ai.confidence
                        Verdict.UNKNOWN -> 50
                    }
                    val wAi = if (mode >= 4) 0.75 else 0.65
                    score = (aiScore * wAi + score * (1 - wAi)).toInt()
                    tiers.add("AI")
                }
            }
        }

        val verdict = if (score >= 60) Verdict.STUDY else if (score <= 40) Verdict.NOT_STUDY else Verdict.UNKNOWN
        return Result(verdict, tiers.joinToString(" + "), score)
    }
}

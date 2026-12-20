package com.eternal.studystreak

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.exp
import kotlin.math.ln

/** Seed vocabulary: phrase to weight. Phrases are matched on word boundaries. */
object Seeds {
    val study: List<Pair<String, Int>> = listOf(
        // strong signals
        "oneshot" to 2, "one shot" to 2, "lecture" to 2, "lectures" to 2, "ncert" to 2,
        "jee" to 2, "neet" to 2, "upsc" to 2, "cbse" to 2, "icse" to 2, "gate" to 1,
        "full course" to 2, "crash course" to 2, "revision" to 2, "chapter" to 2,
        "board exam" to 2, "boards" to 1, "pyq" to 2, "syllabus" to 2, "tutorial" to 2,
        "masterclass" to 2, "numericals" to 2, "formula" to 2, "formulas" to 2, "mcq" to 2,
        "class 9" to 2, "class 10" to 2, "class 11" to 2, "class 12" to 2,
        "mock test" to 2, "previous year" to 2, "marathon" to 1, "complete chapter" to 2,
        "lecture notes" to 2, "dsa" to 2, "algorithm" to 2, "algorithms" to 2,
        // weaker signals
        "study" to 1, "studying" to 1, "exam" to 1, "exams" to 1, "physics" to 1, "chemistry" to 1,
        "maths" to 1, "mathematics" to 1, "math" to 1, "biology" to 1, "science" to 1,
        "history" to 1, "geography" to 1, "economics" to 1, "polity" to 1, "grammar" to 1,
        "explained" to 1, "lesson" to 1, "notes" to 1, "course" to 1, "class" to 1,
        "anatomy" to 1, "physiology" to 1, "pharmacology" to 1, "pathology" to 1, "medicine" to 1,
        "acupuncture" to 1, "acupressure" to 1, "homeopathy" to 1, "materia medica" to 1,
        "programming" to 1, "python" to 1, "kotlin" to 1, "java" to 1, "calculus" to 1,
        "algebra" to 1, "trigonometry" to 1, "concept" to 1, "concepts" to 1, "solved" to 1,
        "solution" to 1, "solutions" to 1, "organic" to 1, "inorganic" to 1, "thermodynamics" to 1,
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
        "रील" to 2, "गाना" to 1, "फिल्म" to 1, "कॉमेडी" to 2
    )
}

object Classifier {
    private val nb = HashMap<String, DoubleArray>()
    private var totS = 0.0
    private var totO = 0.0
    private val cache = HashMap<String, Result>()
    private lateinit var db: Db
    private val splitter = Regex("[^a-z0-9\\u0900-\\u097F]+")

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
        var s = 0
        var o = 0
        for ((w, v) in Seeds.study) if (padded.contains(" ${norm(w)} ")) s += v
        for ((w, v) in Seeds.other) if (padded.contains(" ${norm(w)} ")) o += v
        for (w in customList(Store.prefs.customStudy)) if (padded.contains(" $w ")) s += 3
        for (w in customList(Store.prefs.customOther)) if (padded.contains(" $w ")) o += 3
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

    suspend fun classify(raw: String): Result {
        val text = raw.trim().take(300)
        val key = norm(text)
        if (key.isBlank()) return Result(Verdict.UNKNOWN, "empty")
        synchronized(this) { cache[key] }?.let { return it }
        val r = compute(text, key)
        synchronized(this) { cache[key] = r }
        return r
    }

    private suspend fun compute(text: String, key: String): Result {
        // 1. exact answer the user gave earlier
        db.getOverride(key)?.let { return Result(Verdict.valueOf(it), "you") }

        // 2. keyword scoring
        val (s, o) = keywordScores(key)
        val d = s - o
        if (d >= 2) return Result(Verdict.STUDY, "keywords")
        if (d <= -2) return Result(Verdict.NOT_STUDY, "keywords")

        // 3. on-device Naive Bayes (learns from your corrections, e.g. channel names)
        val (p, known) = nbScore(key)
        if (known >= 1 && p > 0.9) return Result(Verdict.STUDY, "on-device ML")
        if (known >= 1 && p < 0.1) return Result(Verdict.NOT_STUDY, "on-device ML")

        // 4. optional cloud LLM for the unclear ones
        val prefs = Store.prefs
        if (prefs.useLlm && prefs.apiKey.isNotBlank()) {
            llm(text)?.let { return Result(it, "AI") }
        }

        // 5. weak keyword hint, else give up
        if (d > 0) return Result(Verdict.STUDY, "keywords (weak)")
        if (d < 0) return Result(Verdict.NOT_STUDY, "keywords (weak)")
        return Result(Verdict.UNKNOWN, "unsure")
    }

    private suspend fun llm(text: String): Verdict? = withContext(Dispatchers.IO) {
        try {
            val prompt = "A student is looking at this on their phone (a video title and channel, or a document name): " +
                "\"" + text.replace("\"", "'") + "\"\n" +
                "Is it study material (lectures, exam prep, textbooks, courses, tutorials) or something else " +
                "(entertainment, gaming, vlogs, music)? Reply with exactly one word: STUDY or OTHER."
            val body = JSONObject()
                .put("model", "claude-haiku-5-5")
                .put("max_tokens", 8)
                .put(
                    "messages",
                    JSONArray().put(JSONObject().put("role", "user").put("content", prompt))
                )
            val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 6000
            c.readTimeout = 8000
            c.doOutput = true
            c.setRequestProperty("x-api-key", Store.prefs.apiKey.trim())
            c.setRequestProperty("anthropic-version", "2023-06-01")
            c.setRequestProperty("content-type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode !in 200..299) {
                null
            } else {
                val resp = c.inputStream.bufferedReader().use { it.readText() }
                val out = JSONObject(resp).getJSONArray("content").getJSONObject(0)
                    .getString("text").uppercase()
                when {
                    out.contains("OTHER") || out.contains("NOT") -> Verdict.NOT_STUDY
                    out.contains("STUDY") -> Verdict.STUDY
                    else -> null
                }
            }
        } catch (e: Exception) {
            null
        }
    }
}

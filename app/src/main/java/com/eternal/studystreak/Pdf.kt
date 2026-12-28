package com.eternal.studystreak

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

data class PdfReport(val name: String, val result: Result, val snippet: String, val pages: Int)

/**
 * Reads the first pages of a PDF by rendering them and running on-device OCR. That works for
 * digital and scanned PDFs alike, and reads Hindi (Devanagari) as well as English. The file name plus
 * the text read is classified, and the verdict is remembered by file name so that a PDF opened later in
 * any reader can be recognised from its title.
 */
object PdfIndex {
    val status = MutableStateFlow("")

    /** What the tracker last saw regarding an open PDF (shown in Sources to explain what is going on). */
    val diag = MutableStateFlow("")
    private val misses = ConcurrentHashMap<String, Long>()

    fun isReading(): Boolean = inflight.isNotEmpty()

    private val recognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }
    private val inflight = ConcurrentHashMap.newKeySet<String>()
    private val scanning = AtomicBoolean(false)
    private var listing: List<Pair<String, Uri>> = emptyList()
    private var listedAt = 0L

    private val extRegex = Regex("\\.pdf$", RegexOption.IGNORE_CASE)

    fun key(name: String): String = Classifier.norm(name.trim().replace(extRegex, ""))

    private suspend fun ocr(b: Bitmap): String = suspendCancellableCoroutine { c ->
        recognizer.process(InputImage.fromBitmap(b, 0))
            .addOnSuccessListener { c.resume(it.text) }
            .addOnFailureListener { c.resume("") }
    }

    /** OCR of up to [maxPages] pages. Returns (text, number of pages read). */
    suspend fun readText(ctx: Context, uri: Uri, maxPages: Int = 3): Pair<String, Int> =
        withContext(Dispatchers.Default) {
            val sb = StringBuilder()
            var read = 0
            try {
                val pfd = ctx.contentResolver.openFileDescriptor(uri, "r")
                if (pfd != null) {
                    val renderer = PdfRenderer(pfd)
                    try {
                        val n = minOf(renderer.pageCount, maxPages)
                        for (i in 0 until n) {
                            val page = renderer.openPage(i)
                            try {
                                val w = 1400
                                val h = (w.toFloat() * page.height / page.width).toInt().coerceIn(400, 2400)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                sb.append(ocr(bmp)).append(' ')
                                bmp.recycle()
                                read++
                            } finally {
                                page.close()
                            }
                        }
                    } finally {
                        renderer.close()
                        pfd.close()
                    }
                }
            } catch (e: Exception) {
                // password protected, corrupt or unreadable: whatever was read so far is used
            }
            sb.toString() to read
        }

    private fun store(name: String, r: Result) {
        Store.db.pdfPut(key(name), name, r.verdict.name, "PDF content (OCR)")
        Store.bump()
    }

    /** Analyses one file and remembers the result. */
    suspend fun analyze(ctx: Context, uri: Uri, name: String): PdfReport {
        val (text, pages) = readText(ctx, uri)
        val r = Classifier.classify("$name $text", deep = true)
        store(name, r)
        if (r.verdict == Verdict.STUDY) Chapters.noteText(name, text.trim().replace(Regex("\\s+"), " "))
        return PdfReport(name, r, text.trim().replace(Regex("\\s+"), " ").take(200), pages)
    }

    /** For the "check one PDF" button. */
    suspend fun checkUri(ctx: Context, uri: Uri): PdfReport {
        var name = "document.pdf"
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
        } catch (e: Exception) {
            // keep the default name
        }
        return analyze(ctx, uri, name)
    }

    /** User corrected a PDF verdict. */
    fun setVerdict(name: String, study: Boolean) {
        Store.db.pdfPut(key(name), name, if (study) "STUDY" else "NOT_STUDY", "you")
        Store.bump()
    }

    /**
     * Verdict for the PDF title currently on screen, if that file was indexed. When the file is not
     * indexed yet but a PDF folder is set, it is located and indexed in the background for next time.
     */
    fun lookup(ctx: Context, title: String): Result? = lookupAny(ctx, listOf(title))

    /** Like [lookup] but tries every visible text, because the file name is not always the first one. */
    fun lookupAny(ctx: Context, texts: List<String>): Result? {
        val cands = texts.filter { it.length in 3..200 }.map { key(it) }.filter { it.isNotBlank() }.distinct().take(45)
        if (cands.isEmpty()) return null
        for (k in cands) {
            val hit = Store.db.pdfFind(k) ?: continue
            val v = Verdict.valueOf(hit.first)
            return Result(v, hit.second, if (v == Verdict.STUDY) 92 else if (v == Verdict.NOT_STUDY) 8 else 50)
        }
        if (Store.prefs.pdfFolder.isNotBlank() || Perms.allFiles(ctx)) indexInBackground(ctx.applicationContext, cands)
        return null
    }

    /**
     * Whether a focus session may close the PDF titled [title]. Only the document itself can condemn it:
     * never a chapter name or one you said was study, and never words that are merely elsewhere on screen.
     */
    suspend fun mayClose(ctx: Context, title: String): Boolean {
        if (Chapters.namesChapter(title)) return false
        if (Ask.remembered(Ask.about("PDF", title.take(90)))?.verdict == Verdict.STUDY) return false
        val saved = lookup(ctx, title)
        if (saved?.tier == "you") return saved.verdict == Verdict.NOT_STUDY
        // without a file name we cannot tell what we are looking at
        if (!title.contains(".pdf", ignoreCase = true) && saved == null) return false
        if (saved != null) return saved.verdict == Verdict.NOT_STUDY
        val name = Classifier.classify(title.trim().replace(extRegex, ""), deep = true)
        return name.verdict == Verdict.NOT_STUDY && name.score <= 25
    }

    /** Every PDF on shared storage. Only possible with "All files access". */
    private fun storageFiles(): List<Pair<String, Uri>> {
        val out = ArrayList<Pair<String, Uri>>()
        fun walk(dir: File, depth: Int) {
            if (depth > 8 || out.size > 20000) return
            val kids = dir.listFiles() ?: return
            for (f in kids) {
                if (f.name.startsWith(".")) continue
                if (f.isDirectory) {
                    if (depth == 1 && dir.name == "Android" && (f.name == "data" || f.name == "obb")) continue
                    walk(f, depth + 1)
                } else if (f.name.endsWith(".pdf", ignoreCase = true)) {
                    out.add(f.name to Uri.fromFile(f))
                }
            }
        }
        try {
            walk(Environment.getExternalStorageDirectory(), 0)
        } catch (e: Exception) {
            // unreadable directory
        }
        return out
    }

    private fun folderFiles(ctx: Context): List<Pair<String, Uri>> {
        val now = System.currentTimeMillis()
        if (now - listedAt < 5 * 60_000L && listing.isNotEmpty()) return listing
        val out = ArrayList<Pair<String, Uri>>()
        val treeStr = Store.prefs.pdfFolder
        val tree = Uri.parse(treeStr)
        fun walk(docId: String, depth: Int) {
            if (depth > 4 || out.size > 3000) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            ctx.contentResolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    val name = c.getString(1) ?: ""
                    val mime = c.getString(2) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walk(id, depth + 1)
                    } else if (mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)) {
                        out.add(name to DocumentsContract.buildDocumentUriUsingTree(tree, id))
                    }
                }
            }
        }
        if (treeStr.isNotBlank()) {
            try {
                walk(DocumentsContract.getTreeDocumentId(tree), 0)
            } catch (e: Exception) {
                // folder permission lost or folder deleted
            }
        }
        if (Perms.allFiles(ctx)) out.addAll(storageFiles())
        listing = out
        listedAt = now
        return out
    }

    private fun indexInBackground(ctx: Context, cands: List<String>) {
        val id = cands.take(3).joinToString("|")
        val missAt = misses[id]
        if (missAt != null && System.currentTimeMillis() - missAt < 3 * 60_000L) return
        if (!inflight.add(id)) return
        Store.scope.launch {
            try {
                val match = folderFiles(ctx).firstOrNull {
                    val fk = key(it.first)
                    fk.isNotBlank() && cands.any { c -> c == fk || (fk.length >= 6 && c.contains(fk)) }
                }
                if (match != null) {
                    status.value = "Reading ${match.first.take(40)}..."
                    analyze(ctx, match.second, match.first)
                    status.value = "Checked ${match.first.take(40)}."
                } else {
                    misses[id] = System.currentTimeMillis()
                }
            } catch (e: Exception) {
                misses[id] = System.currentTimeMillis()
            } finally {
                inflight.remove(id)
            }
        }
    }

    /** Indexes every PDF in the chosen folder that has not been read yet. */
    fun scanFolder(ctx: Context) {
        if ((Store.prefs.pdfFolder.isBlank() && !Perms.allFiles(ctx)) || !scanning.compareAndSet(false, true)) return
        val app = ctx.applicationContext
        Store.scope.launch {
            try {
                status.value = "Looking for PDFs..."
                listedAt = 0L
                val files = folderFiles(app).filter { !Store.db.pdfHas(key(it.first)) }
                if (files.isEmpty()) {
                    status.value = "All PDFs found are already checked."
                } else {
                    files.forEachIndexed { i, f ->
                        status.value = "Reading ${i + 1} of ${files.size}: ${f.first.take(40)}"
                        analyze(app, f.second, f.first)
                    }
                    status.value = "Done. Checked ${files.size} PDF${if (files.size == 1) "" else "s"}."
                }
            } catch (e: Exception) {
                status.value = "Scan stopped: ${e.message ?: "unknown error"}"
            } finally {
                scanning.set(false)
            }
        }
    }
}

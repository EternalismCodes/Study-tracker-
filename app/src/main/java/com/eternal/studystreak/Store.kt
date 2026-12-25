package com.eternal.studystreak

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class StudyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}

object Store {
    lateinit var app: Context
    lateinit var db: Db
    lateinit var prefs: Prefs

    /** Scope for background work such as indexing PDFs. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Bumped whenever data or settings change so the UI can refresh. */
    val changed = MutableStateFlow(0L)

    @Synchronized
    fun init(c: Context) {
        if (::app.isInitialized) return
        app = c.applicationContext
        db = Db(app)
        prefs = Prefs(app)
        Classifier.init(db)
        Known.firstRun(app, prefs)
        if (!prefs.booksUpdated) {
            // chapter tags cached from the old textbooks would point at chapters that no longer exist
            try { db.chapClear() } catch (e: Exception) { /* nothing cached */ }
            prefs.booksUpdated = true
        }
        if (!prefs.slimDone) {
            prefs.countUnverifiedPdf = true
            prefs.guardPausedUntil = 0L
            prefs.slimDone = true
        }
        if (!prefs.dayFixDone) {
            try { db.repairDayKeys(prefs.goalMin) } catch (e: Exception) { /* best effort */ }
            prefs.dayFixDone = true
        }
    }

    fun bump() {
        changed.value = System.nanoTime()
    }
}

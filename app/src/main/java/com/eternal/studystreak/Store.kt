package com.eternal.studystreak

import android.app.Application
import android.content.Context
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
    }

    fun bump() {
        changed.value = System.nanoTime()
    }
}

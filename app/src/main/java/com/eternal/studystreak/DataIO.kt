package com.eternal.studystreak

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/** Export and import of everything StudyStreak keeps (history, streaks, learned words, settings). */
object DataIO {
    fun export(ctx: Context, uri: Uri): String = try {
        val o = JSONObject()
            .put("app", "studystreak")
            .put("format", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("prefs", Store.prefs.exportAll())
            .put("db", Store.db.dump())
        val bytes = o.toString().toByteArray()
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: throw IllegalStateException("could not open the file")
        "Exported ${bytes.size / 1024 + 1} KB. Your API key is not included."
    } catch (e: Exception) {
        "Export failed: ${e.message ?: "unknown error"}"
    }

    fun import(ctx: Context, uri: Uri): String = try {
        val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("could not open the file")
        val o = JSONObject(text)
        if (o.optString("app") != "studystreak") throw IllegalStateException("this is not a StudyStreak backup")
        val db = o.getJSONObject("db")
        Store.db.restore(db)
        o.optJSONObject("prefs")?.let { Store.prefs.importAll(it) }
        Classifier.reload()
        Store.bump()
        "Imported. Reopen the app to refresh every screen."
    } catch (e: Exception) {
        "Import failed: ${e.message ?: "unknown error"}. Nothing was changed."
    }
}

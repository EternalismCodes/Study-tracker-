package com.eternal.studystreak

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.time.LocalDate

/** A weekly export into a folder the user picked. */
object Backup {
    private const val WEEK_MS = 7L * 24 * 3600_000L

    @Synchronized
    fun now(c: Context): String {
        val p = Store.prefs
        if (p.backupFolder.isBlank()) return "Choose a folder first."
        return try {
            val tree = Uri.parse(p.backupFolder)
            val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val file = DocumentsContract.createDocument(
                c.contentResolver, dir, "application/json", "studystreak-auto-${LocalDate.now()}.json"
            ) ?: throw IllegalStateException("could not create the file")
            val result = DataIO.export(c, file)
            if (!result.startsWith("Exported")) return result
            p.lastBackup = System.currentTimeMillis()
            "Backed up. $result"
        } catch (e: Exception) {
            "Backup failed: ${e.message ?: "unknown error"}. Choose the folder again."
        }
    }

    fun ifDue(c: Context) {
        val p = Store.prefs
        if (p.backupFolder.isNotBlank() && System.currentTimeMillis() - p.lastBackup >= WEEK_MS) now(c)
    }
}

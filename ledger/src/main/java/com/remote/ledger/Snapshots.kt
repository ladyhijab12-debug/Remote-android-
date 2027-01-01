package com.remote.ledger

import android.content.Context
import com.remote.ledger.core.NoteParser
import java.io.File
import java.time.LocalDate

/** One copy of the accounts per day, kept inside the app, for the day something goes wrong. */
object Snapshots {
    private const val KEEP = 30
    private val NAME = Regex("hisabati-\\d{4}-\\d{2}-\\d{2}\\.txt")

    private fun dir(ctx: Context) = File(ctx.filesDir, "snapshots")

    /** Newest first. */
    fun list(ctx: Context): List<File> =
        dir(ctx).listFiles { f -> NAME.matches(f.name) }.orEmpty().sortedByDescending { it.name }

    /** Saves today's copy if there is none yet. Older copies than the last [KEEP] are dropped. */
    fun takeDaily(ctx: Context, today: LocalDate = LocalDate.now()) {
        val db = LedgerDb.get(ctx)
        val file = File(dir(ctx), "hisabati-$today.txt")
        if (file.exists() || db.isEmpty()) return
        dir(ctx).mkdirs()
        // Written aside first, so a full disk never leaves half a copy under the real name.
        val tmp = File(dir(ctx), "writing.tmp")
        tmp.writeText(db.backupText())
        if (!tmp.renameTo(file)) tmp.delete()
        list(ctx).drop(KEEP).forEach { it.delete() }
    }

    fun read(file: File): NoteParser.Result = NoteParser.parse(file.readText(), LocalDate.now())
}

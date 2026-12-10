package com.remote.ledger

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.remote.ledger.core.Entry
import com.remote.ledger.core.NoteParser
import com.remote.ledger.core.TxType
import java.time.LocalDate

/** All operations live in one SQLite table on the phone. */
class LedgerDb private constructor(private val appContext: Context) :
    SQLiteOpenHelper(appContext, "ledger.db", null, 1) {

    /** Every change is copied to the cloud file, if one is linked. */
    private fun changed() = CloudBackup.requestSave(appContext)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                date TEXT NOT NULL,
                type TEXT NOT NULL,
                name TEXT NOT NULL,
                amount INTEGER NOT NULL,
                paid INTEGER NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                import_key TEXT UNIQUE,
                created INTEGER NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX entries_name ON entries(name)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun all(): List<Entry> = readableDatabase.query(
        "entries", null, null, null, null, null, "date DESC, id DESC"
    ).use { c ->
        val out = ArrayList<Entry>(c.count)
        while (c.moveToNext()) {
            out += Entry(
                id = c.getLong(c.getColumnIndexOrThrow("id")),
                date = LocalDate.parse(c.getString(c.getColumnIndexOrThrow("date"))),
                type = TxType.fromCode(c.getString(c.getColumnIndexOrThrow("type"))),
                name = c.getString(c.getColumnIndexOrThrow("name")),
                amount = c.getLong(c.getColumnIndexOrThrow("amount")),
                paid = c.getLong(c.getColumnIndexOrThrow("paid")),
                note = c.getString(c.getColumnIndexOrThrow("note")),
                importKey = c.getString(c.getColumnIndexOrThrow("import_key")),
            )
        }
        out
    }

    private fun values(e: Entry) = ContentValues().apply {
        put("date", e.date.toString())
        put("type", e.type.code)
        put("name", e.name)
        put("amount", e.amount)
        put("paid", e.paid)
        put("note", e.note)
        put("import_key", e.importKey)
        put("created", System.currentTimeMillis())
    }

    /**
     * Key for an entry typed by hand: the same key the parser would give it, so a backup or a
     * Claude note holding the same operation is not counted twice when imported.
     */
    private fun freeKey(e: Entry, excludeId: Long): String {
        val base = NoteParser.keyOf(e)
        var n = 1
        while (true) {
            val key = "$base#$n"
            val taken = readableDatabase.rawQuery(
                "SELECT 1 FROM entries WHERE import_key = ? AND id != ?", arrayOf(key, excludeId.toString())
            ).use { it.moveToFirst() }
            if (!taken) return key
            n++
        }
    }

    fun add(e: Entry): Long =
        writableDatabase.insert("entries", null, values(e.copy(importKey = freeKey(e, -1)))).also { changed() }

    fun update(e: Entry) {
        val v = values(e.copy(importKey = freeKey(e, e.id))).apply { remove("created") }
        writableDatabase.update("entries", v, "id = ?", arrayOf(e.id.toString()))
        changed()
    }

    /** Adds what is new; entries whose import key is already there are skipped. Returns (added, skipped). */
    fun import(entries: List<Entry>, notify: Boolean = true): Pair<Int, Int> {
        val db = writableDatabase
        var added = 0
        db.beginTransaction()
        try {
            for (e in entries) {
                if (db.insertWithOnConflict("entries", null, values(e), SQLiteDatabase.CONFLICT_IGNORE) != -1L) added++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (added > 0 && notify) changed()
        return added to entries.size - added
    }

    fun delete(id: Long) {
        writableDatabase.delete("entries", "id = ?", arrayOf(id.toString()))
        changed()
    }

    /** Renames a customer/supplier everywhere (fixes "Ahmed" vs "أحمد"). */
    fun rename(from: String, to: String, types: Collection<TxType>) {
        val codes = types.map { it.code }.toSet()
        all().filter { it.name == from && it.type.code in codes }.forEach { update(it.copy(name = to)) }
    }

    companion object {
        @Volatile private var instance: LedgerDb? = null
        fun get(context: Context): LedgerDb =
            instance ?: synchronized(this) { instance ?: LedgerDb(context.applicationContext).also { instance = it } }
    }
}

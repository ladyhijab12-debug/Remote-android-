package com.remote.ledger

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.remote.ledger.core.Entry
import com.remote.ledger.core.NoteParser
import com.remote.ledger.core.TxType
import java.time.LocalDate

/**
 * All operations live in one SQLite table on the phone. Deleting only marks a row as deleted, so it
 * can be restored. retired_keys holds the import keys of operations that were edited or deleted
 * elsewhere, so the Claude note they came from does not add them again.
 */
class LedgerDb private constructor(private val appContext: Context) :
    SQLiteOpenHelper(appContext, "ledger.db", null, 2) {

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
                created INTEGER NOT NULL,
                due TEXT,
                deleted INTEGER
            )"""
        )
        db.execSQL("CREATE TABLE retired_keys (import_key TEXT PRIMARY KEY)")
        db.execSQL("CREATE INDEX entries_name ON entries(name)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE entries ADD COLUMN due TEXT")
            db.execSQL("ALTER TABLE entries ADD COLUMN deleted INTEGER")
            db.execSQL("CREATE TABLE retired_keys (import_key TEXT PRIMARY KEY)")
        }
    }

    fun all(): List<Entry> = select("deleted IS NULL", "date DESC, id DESC")

    /** Deleted operations, last deleted first. */
    fun trashed(): List<Entry> = select("deleted IS NOT NULL", "deleted DESC, id DESC")

    private fun retiredKeys(): Set<String> = readableDatabase.rawQuery("SELECT import_key FROM retired_keys", null).use { c ->
        buildSet { while (c.moveToNext()) add(c.getString(0)) }
    }

    /** Import keys that would be skipped: already in the accounts, in the trash, or edited since. */
    fun knownKeys(): Set<String> = (all() + trashed()).mapNotNull { it.importKey }.toSet() + retiredKeys()

    fun isEmpty(): Boolean = readableDatabase.rawQuery("SELECT 1 FROM entries LIMIT 1", null).use { !it.moveToFirst() }

    /** Everything worth keeping, as the text of a backup file. */
    fun backupText(): String = NoteParser.formatBackup(all().reversed(), trashed().reversed(), retiredKeys())

    private fun select(where: String, order: String): List<Entry> = readableDatabase.query(
        "entries", null, where, null, null, null, order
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
                due = c.getString(c.getColumnIndexOrThrow("due"))?.let(LocalDate::parse),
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
        put("due", e.due?.toString())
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
        val db = writableDatabase
        val v = values(e.copy(importKey = freeKey(e, e.id))).apply { remove("created") }
        db.beginTransaction()
        try {
            val id = arrayOf(e.id.toString())
            db.execSQL("INSERT OR IGNORE INTO retired_keys SELECT import_key FROM entries WHERE id = ? AND import_key IS NOT NULL", id)
            db.update("entries", v, "id = ?", id)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    /** Adds what is new; entries whose import key is already there are skipped. Returns (added, skipped). */
    fun import(entries: List<Entry>, notify: Boolean = true): Pair<Int, Int> {
        val db = writableDatabase
        var added = 0
        db.beginTransaction()
        try {
            val retired = retiredKeys()
            for (e in entries) {
                if (e.importKey in retired) continue
                if (db.insertWithOnConflict("entries", null, values(e), SQLiteDatabase.CONFLICT_IGNORE) != -1L) added++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (added > 0 && notify) changed()
        return added to entries.size - added
    }

    /**
     * Brings back a backup: its operations, its trash, and the keys that must not come back.
     * Nothing already on the phone is changed. Returns (added, skipped).
     */
    fun importBackup(r: NoteParser.Result, notify: Boolean = true): Pair<Int, Int> {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = import(r.entries, notify = false)
            val known = trashed().map { it.copy(id = 0, importKey = null) }.toMutableList()
            for (e in r.trashed) {
                if (known.remove(e.copy(importKey = null))) continue // the same backup read twice
                val v = values(e.copy(importKey = freeKey(e, -1))).apply { put("deleted", System.currentTimeMillis()) }
                db.insertOrThrow("entries", null, v)
            }
            for (k in r.retiredKeys) db.execSQL("INSERT OR IGNORE INTO retired_keys VALUES (?)", arrayOf(k))
            db.setTransactionSuccessful()
            if (result.first > 0 && notify) changed()
            return result
        } finally {
            db.endTransaction()
        }
    }

    /** Moves an operation to the trash; it stops counting but is never lost. */
    fun delete(id: Long) = setDeleted(id, System.currentTimeMillis())

    fun restore(id: Long) = setDeleted(id, null)

    private fun setDeleted(id: Long, time: Long?) {
        writableDatabase.update("entries", ContentValues().apply { put("deleted", time) }, "id = ?", arrayOf(id.toString()))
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

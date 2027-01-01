package com.remote.ledger

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.remote.ledger.core.Entry
import com.remote.ledger.core.NoteParser
import com.remote.ledger.core.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val day = LocalDate.of(2027, 1, 1)
    private lateinit var db: LedgerDb

    private fun freshDb() {
        LedgerDb::class.java.getDeclaredField("instance").apply { isAccessible = true }.run {
            (get(null) as LedgerDb?)?.close(); set(null, null)
        }
        ctx.deleteDatabase("ledger.db")
        db = LedgerDb.get(ctx)
    }

    @Before fun setUp() = freshDb()

    private fun sale(name: String, amount: Long) =
        Entry(date = day, type = TxType.SALE, name = name, amount = amount, paid = 0)

    /** Drive in memory. [failDownload] acts like a connection lost in the middle of a restore. */
    private class FakeDrive(val files: MutableMap<String, String> = mutableMapOf(), val notes: Map<String, String> = emptyMap()) : DriveApi {
        var failDownload = false
        override fun findFolders(name: String) = listOf(GoogleDrive.DriveFile("dir", name, "1"))
        override fun filesIn(folderId: String) = notes.keys.map { GoogleDrive.DriveFile(it, it, "1") }
        override fun findByName(name: String) = files.keys.map { GoogleDrive.DriveFile(it, name, it) }
        override fun download(id: String): String =
            if (failDownload) throw IOException("no connection") else files[id] ?: notes.getValue(id)
        override fun create(name: String, text: String): String = "new${files.size}".also { files[it] = text }
        override fun update(id: String, text: String) { files[id] = text }
    }

    @Test
    fun upgradeFromVersion1KeepsEveryOperation() {
        db.close(); ctx.deleteDatabase("ledger.db")
        LedgerDb::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        val f = ctx.getDatabasePath("ledger.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(f, null).use { old ->
            old.execSQL("""CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, type TEXT NOT NULL,
                name TEXT NOT NULL, amount INTEGER NOT NULL, paid INTEGER NOT NULL, note TEXT NOT NULL DEFAULT '',
                import_key TEXT UNIQUE, created INTEGER NOT NULL)""")
            old.execSQL("CREATE INDEX entries_name ON entries(name)")
            old.execSQL("INSERT INTO entries VALUES (7,'2026-12-09','sale','أحمد',120000,50000,'زيت','k#1',1)")
            old.execSQL("INSERT INTO entries VALUES (8,'2026-12-10','expense','كرا',250000,250000,'',NULL,2)")
            old.version = 1
        }
        db = LedgerDb.get(ctx)
        assertEquals(listOf(8L, 7L), db.all().map { it.id })
        assertEquals(Entry(7, LocalDate.of(2026, 12, 9), TxType.SALE, "أحمد", 120000, 50000, "زيت", "k#1"), db.all()[1])
        assertTrue(db.trashed().isEmpty())
    }

    @Test
    fun deletedOperationGoesToTheTrashAndBack() {
        val id = db.add(sale("أحمد", 100))
        db.delete(id)
        assertTrue(db.all().isEmpty())
        assertEquals(listOf(id), db.trashed().map { it.id })
        db.restore(id)
        assertEquals(listOf(id), db.all().map { it.id })
        assertTrue(db.trashed().isEmpty())
    }

    @Test
    fun interruptedRestoreNeverOverwritesTheBackup() {
        val good = NoteParser.format(listOf(sale("أحمد", 10000), sale("سعيد", 20000)))
        val drive = FakeDrive(mutableMapOf("b" to good)).apply { failDownload = true }
        DriveSync.startAccount(ctx, "x@example.com")
        assertThrows(IOException::class.java) { DriveSync.runSync(ctx, drive) }
        db.add(sale("كريم", 500)) // the user goes on working before the connection is back
        assertThrows(IOException::class.java) { DriveSync.runSync(ctx, drive) }
        assertEquals(mapOf("b" to good), drive.files)

        drive.failDownload = false
        DriveSync.runSync(ctx, drive)
        assertEquals(setOf("أحمد", "سعيد", "كريم"), db.all().map { it.name }.toSet())
        assertEquals(setOf("b"), drive.files.keys)
        assertEquals(3, NoteParser.parse(drive.files.getValue("b"), day).entries.size)
    }

    @Test
    fun damagedBackupIsKeptAndANewOneIsMade() {
        val damaged = NoteParser.format(listOf(sale("أحمد", 10000), sale("سعيد", 20000))).replace("| 200 |", "| ؟ |")
        val drive = FakeDrive(mutableMapOf("b" to damaged))
        DriveSync.startAccount(ctx, "x@example.com")
        DriveSync.runSync(ctx, drive)
        assertEquals(damaged, drive.files["b"])
        assertEquals(2, drive.files.size)
        assertEquals(listOf("أحمد"), db.all().map { it.name })
    }

    @Test
    fun emptyLedgerIsNotWritten() {
        val drive = FakeDrive()
        DriveSync.startAccount(ctx, "x@example.com")
        DriveSync.runSync(ctx, drive)
        assertTrue(drive.files.isEmpty())
    }

    @Test
    fun deletedAndEditedNotesDoNotComeBackOnANewPhone() {
        val notes = mapOf("n" to "01/01/2027 | بيع | أحمد | 100 | 0\n01/01/2027 | بيع | سعيد | 200 | 0\n" +
            "01/01/2027 | بيع | كريم | 300 | 0\n01/01/2027 | بيع | كريم | 300 | 0")
        val drive = FakeDrive(notes = notes)
        DriveSync.startAccount(ctx, "x@example.com")
        DriveSync.runSync(ctx, drive)
        assertEquals(4, db.all().size)
        db.delete(db.all().first { it.name == "أحمد" }.id)
        db.update(db.all().first { it.name == "سعيد" }.copy(amount = 25000))
        db.delete(db.all().last { it.name == "كريم" }.id) // one of two identical sales
        DriveSync.runSync(ctx, drive)
        val before = db.all().map { it.name to it.amount }.toSet()
        assertEquals(setOf("سعيد" to 25000L, "كريم" to 30000L), before)

        repeat(2) { // the same phone signing in again, then a new phone
            DriveSync.startAccount(ctx, "x@example.com")
            DriveSync.runSync(ctx, drive)
            assertEquals(before, db.all().map { it.name to it.amount }.toSet())
            assertEquals(2, db.all().size)
            assertEquals(2, db.trashed().size)
            freshDb()
        }
    }

    @Test
    fun editingBackAndForthKeepsOneOperation() {
        val id = db.add(sale("أحمد", 100))
        db.update(db.all().single().copy(amount = 200))
        db.update(db.all().single().copy(amount = 100))
        assertEquals(id, db.all().single().id)
        assertEquals(0 to 1, db.import(NoteParser.parse("01/01/2027 | بيع | أحمد | 1 | 0", day).entries))
    }

    @Test
    fun snapshotOncePerDayAndThirtyKept() {
        Snapshots.takeDaily(ctx, day)
        assertTrue(Snapshots.list(ctx).isEmpty()) // nothing to keep yet
        db.add(sale("أحمد", 100).copy(due = day.plusDays(5)))
        for (i in 0L..34L) Snapshots.takeDaily(ctx, day.plusDays(i))
        val all = Snapshots.list(ctx)
        assertEquals(30, all.size)
        assertEquals("hisabati-2027-02-04.txt", all.first().name)
        val r = Snapshots.read(all.first())
        assertTrue(r.complete)
        assertEquals(day.plusDays(5), r.entries.single().due)
        assertNull(r.expected?.takeIf { it != 1 })
    }
}

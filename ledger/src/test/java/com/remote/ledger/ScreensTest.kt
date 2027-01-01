package com.remote.ledger

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.remote.ledger.core.Entry
import com.remote.ledger.core.Ledger
import com.remote.ledger.core.Party
import com.remote.ledger.core.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w400dp-h900dp-xhdpi")
class ScreensTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now()
    private val db get() = LedgerDb.get(ctx)

    @Before
    fun setUp() {
        LedgerDb::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        AppLock::class.java.getDeclaredField("unlocked").apply { isAccessible = true }.set(null, false)
        (AppLock::class.java.getDeclaredField("visibleScreens").apply { isAccessible = true }.get(null) as MutableSet<*>).clear()
        db.add(Entry(date = today.minusDays(40), type = TxType.SALE, name = "أحمد البقال", amount = 120000, paid = 50000,
            note = "20 قرعة زيت", due = today.minusDays(10)))
        db.add(Entry(date = today.minusDays(5), type = TxType.RECEIPT, name = "أحمد البقال", amount = 20000, paid = 20000))
        db.add(Entry(date = today, type = TxType.PURCHASE, name = "شركة النور", amount = 800000, paid = 0, note = "4 صناديق"))
        db.add(Entry(date = today, type = TxType.EXPENSE, name = "كرا المحل", amount = 250000, paid = 250000))
    }

    private fun phoneLock(on: Boolean) = shadowOf(ctx.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(on)

    private fun texts(v: View): List<String> = when (v) {
        is TextView -> listOf(v.text.toString())
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun picture(name: String, v: View, w: Int = 800, h: Int = 1800) {
        val dir = System.getenv("SHOTS") ?: return
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        save(name, Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }, dir)
    }

    private fun save(name: String, b: Bitmap, dir: String) =
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun list(mode: String) = Robolectric.buildActivity(ListActivity::class.java,
        Intent(ctx, ListActivity::class.java).putExtra("mode", mode).putExtra("name", "أحمد البقال").putExtra("party", "CUSTOMER"))
        .setup().get()

    @Test
    fun lockedPhoneShowsNothingUntilUnlocked() {
        phoneLock(true)
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = c.get()
        assertEquals(View.INVISIBLE, a.findViewById<View>(android.R.id.content).visibility)
        assertEquals(LockActivity::class.java.name, shadowOf(a).nextStartedActivity.component!!.className)
        assertTrue(a.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)

        AppLock.unlocked()
        c.pause().stop().restart().resume()
        assertEquals(View.VISIBLE, a.findViewById<View>(android.R.id.content).visibility)
        assertNull(shadowOf(a).nextStartedActivity)

        c.pause().stop()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        c.restart().resume()
        assertEquals(View.INVISIBLE, a.findViewById<View>(android.R.id.content).visibility)
        assertNotNull(shadowOf(a).nextStartedActivity)
    }

    @Test
    fun importScreenIsLockedToo() {
        phoneLock(true)
        val a = Robolectric.buildActivity(ImportActivity::class.java, Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "x")).setup().get()
        assertEquals(View.INVISIBLE, a.findViewById<View>(android.R.id.content).visibility)
    }

    @Test
    fun phoneWithoutLockStillOpens() {
        phoneLock(false)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals(View.VISIBLE, a.findViewById<View>(android.R.id.content).visibility)
        assertTrue(texts(a.window.decorView).any { "فات الأجل" in it && "1 زبون" in it })
        assertEquals(1, Snapshots.list(ctx).size)
        picture("home", a.findViewById(android.R.id.content), h = 3000)
    }

    @Test
    fun lateTrashAndStatementScreens() {
        phoneLock(false)
        val late = list(ListActivity.MODE_LATE)
        assertEquals(50000, Ledger.overdue(db.all(), Party.CUSTOMER, today).single().amount)
        picture("late", late.findViewById(android.R.id.content), h = 900)
        db.delete(db.all().first { it.type == TxType.EXPENSE }.id)
        picture("trash", list(ListActivity.MODE_TRASH).findViewById(android.R.id.content), h = 900)
        val s = list(ListActivity.MODE_CONTACT)
        assertTrue(texts(s.window.decorView).any { "ذكّرو" in it })
        picture("statement", s.findViewById(android.R.id.content), h = 1400)
    }

    @Test
    fun fileAddressesFromOtherAppsAreRefused() {
        phoneLock(false)
        val secret = File(ctx.filesDir, "secret.txt").apply { writeText("01/01/2027 | بيع | سر | 100 | 0") }
        val a = Robolectric.buildActivity(ImportActivity::class.java,
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.fromFile(secret))).setup().get()
        assertFalse(texts(a.window.decorView).any { "سر" in it })
    }

    @Test
    fun longStatementUsesSeveralPages() {
        val lines = Ledger.statement((1..80).map {
            Entry(id = it.toLong(), date = today, type = TxType.SALE, name = "أحمد البقال", amount = 120050, paid = 50000,
                note = "20 قرعة زيت و 3 صناديق ديال السكر", due = today.plusDays(30))
        }, "أحمد البقال", Party.CUSTOMER)
        val pages = mutableListOf<Bitmap>()
        val n = StatementPdf("أحمد البقال", Party.CUSTOMER, lines).draw {
            val b = Bitmap.createBitmap(StatementPdf.WIDTH * 2, StatementPdf.HEIGHT * 2, Bitmap.Config.ARGB_8888)
            pages += b
            Canvas(b).apply { scale(2f, 2f) }
        }
        assertEquals(pages.size, n)
        assertTrue(n in 2..6)
        System.getenv("SHOTS")?.let { save("pdf1", pages.first(), it); save("pdf-last", pages.last(), it) }
    }
}

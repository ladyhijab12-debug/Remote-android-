package com.remote.swim.phone

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.remote.swim.core.Total
import com.remote.swim.phone.Export.Companion.SWIMMING
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.util.concurrent.CountDownLatch

/** The page that adds the swims from before this app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w400dp-h1500dp-xhdpi")
class OlderTest {
    private val phone = PhoneFiles.start()
    private val samsung = phone.folder("Download/Samsung Health")
    private val store get() = Store(RuntimeEnvironment.getApplication())

    private fun Activity.step(step: Int, id: Int) = findViewById<View>(step).findViewById<TextView>(id)
    private fun Activity.press(step: Int) = step(step, R.id.button).performClick()

    /** Chooses this folder on the page of Android, or goes back without one. */
    private fun Activity.choose(folder: File?) {
        press(R.id.folder)
        val asked = shadowOf(this).nextStartedActivityForResult.intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, asked.action)
        shadowOf(this).receiveResult(asked, if (folder != null) Activity.RESULT_OK else Activity.RESULT_CANCELED, folder?.let { Intent().setData(phone.tree(it)) })
        waitForFiles()
    }

    /** The files are read beside the screen. */
    private fun Activity.waitForFiles() {
        val patience = System.nanoTime() + 5_000_000_000
        do idle() while (!step(R.id.folder, R.id.button).isEnabled && System.nanoTime() < patience)
    }

    /** Three swims: with metres in the table, with metres in a file of their own, and without any. */
    private fun export() = Export(samsung, "20261226210000").apply {
        line(SWIMMING, "2025-11-03 17:30:00.000", minutes = 40, "distance" to "1200.0")
        pool("2025-11-10 17:30:00.000", minutes = 45, metres = 1500)
        pool("2025-11-17 17:30:00.000", minutes = 20, metres = 0)
    }

    private fun said() = (ShadowDialog.getLatestDialog() as AlertDialog).findViewById<TextView>(android.R.id.message)!!.text.toString()

    @Test fun theCardOpensThePage() {
        for (page in listOf(open<MainActivity>(), open<HistoryActivity>())) {
            page.findViewById<View>(R.id.older).performClick()
            assertEquals(OlderActivity::class.java.name, shadowOf(page).nextStartedActivity?.component?.className)
        }
    }

    @Test fun theStepsLeadToSamsungHealthAndThenToItsFolder() {
        installSamsungHealth()
        val a = open<OlderActivity>()
        a.shoot("phone-older-empty")
        assertEquals(listOf("1", "2"), listOf(R.id.download, R.id.folder).map { a.step(it, R.id.mark).text })
        for (name in listOf("Download personal data", "Télécharger les données personnelles")) assertTrue(name, name in a.step(R.id.download, R.id.about).text)
        a.press(R.id.download)
        assertEquals(Health.SAMSUNG, shadowOf(a).nextStartedActivity.component!!.packageName)
        for (name in listOf("استخدام هذا المجلد", "Utiliser ce dossier")) assertTrue(name, name in a.step(R.id.folder, R.id.about).text)
        a.press(R.id.folder)
        val from = shadowOf(a).nextStartedActivityForResult.intent.getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri::class.java)
        assertEquals("content://com.android.externalstorage.documents/document/primary%3ADownload%2FSamsung%20Health", from.toString())
    }

    @Test fun withoutSamsungHealthThePageSaysSo() {
        val a = open<OlderActivity>()
        assertEquals("هاد التليفون ما فيهش Samsung Health.", a.step(R.id.download, R.id.about).text)
        assertFalse(a.step(R.id.download, R.id.button).isShown)
    }

    @Test fun theSwimsOfTheFolderGoIntoTheTotal() {
        installSamsungHealth()
        keep(swim(9, 1500, 40))
        export()
        val a = open<OlderActivity>()
        assertFalse(a.findViewById<View>(R.id.found).isShown)
        assertFalse(a.findViewById<View>(R.id.tidy).isShown)
        a.choose(samsung)
        assertEquals("تزادو 2.7 كلم · 3 سباحات · 1:45 ساعة\nمن 03/11/2025 حتى 17/11/2025\n1 منهم بلا مسافة", a.text(R.id.found))
        assertTrue("the folder has more about the user than swims", a.findViewById<View>(R.id.tidy).isShown)
        assertEquals(listOf("✓", "✓"), listOf(R.id.download, R.id.folder).map { a.step(it, R.id.mark).text })
        a.shoot("phone-older-found")
        assertEquals("4.2 كلم · 4 سباحات · 2:25 ساعة", open<MainActivity>().totals())
    }

    @Test fun aSwimThatWentFromHereToSamsungHealthStaysSingle() {
        val own = swim(9, 1500, 40)
        keep(own)
        val at = java.time.Instant.ofEpochMilli(own.startedAt).toString().replace('T', ' ').replace("Z", ".000")
        val export = Export(samsung, "20261226210000")
        export.line(SWIMMING, at, minutes = 40, "distance" to "1500.0")
        val a = open<OlderActivity>()
        a.choose(samsung)
        assertEquals("هاد السباحات كاملين محسوبين ديجا.", said())
        assertFalse(a.findViewById<View>(R.id.found).isShown)
        export.pool("2025-11-10 17:30:00.000", minutes = 45, metres = 1500)
        a.choose(samsung)
        assertEquals("تزادو 1.5 كلم · 1 سباحة · 45 دقيقة\nنهار 10/11/2025", a.text(R.id.found))
        assertEquals("3.0 كلم · 2 سباحات · 1:25 ساعة", open<MainActivity>().totals())
    }

    @Test fun theWrongFolderChangesNothing() {
        export()
        val a = open<OlderActivity>()
        a.choose(samsung)
        a.choose(phone.folder("DCIM/Camera"))
        assertTrue(said(), said().startsWith("ما لقيناش السباحات فهاد الدوسي."))
        a.choose(Export(phone.folder("Other"), "20270101000000").folder)
        assertEquals("هاد الدوسي ما فيه حتى سباحة. تقدر تزيدهم بيدك لتحت.", said())
        a.choose(null)
        assertEquals("2.7 كلم · 3 سباحات · 1:45 ساعة", open<MainActivity>().totals())
    }

    @Test fun whileItReadsTheButtonWaits() {
        export()
        val slow = CountDownLatch(1)
        phone.busy = slow::await
        val controller = Robolectric.buildActivity(OlderActivity::class.java).setup()
        val a = controller.get()
        a.press(R.id.folder)
        controller.pause()
        shadowOf(a).receiveResult(shadowOf(a).nextStartedActivityForResult.intent, Activity.RESULT_OK, Intent().setData(phone.tree(samsung)))
        controller.resume()
        val button = a.step(R.id.folder, R.id.button)
        assertEquals("كنقرا السباحات…" to false, button.text to button.isEnabled)
        slow.countDown()
        a.waitForFiles()
        assertEquals("ختار الدوسي" to true, button.text to button.isEnabled)
        assertTrue(a.findViewById<View>(R.id.found).isShown)
    }

    @Test fun aNewFolderTakesThePlaceOfTheOldOne() {
        export()
        val a = open<OlderActivity>()
        a.choose(samsung)
        Export(samsung, "20270101000000").pool("2025-11-10 17:30:00.000", minutes = 45, metres = 1500)
        a.choose(samsung)
        assertEquals("1.5 كلم · 1 سباحة · 45 دقيقة", open<MainActivity>().totals())
    }

    /** Fills in the three fields the way a keyboard does, which leaves out what a field does not take, and saves. */
    private fun Activity.write(km: String, swims: String, hours: String) {
        press(R.id.byHand)
        listOf(R.id.km to km, R.id.count to swims, R.id.hours to hours).forEach { (id, text) ->
            with(dialog().findViewById<EditText>(id)!!) {
                selectAll()
                onCreateInputConnection(EditorInfo()).commitText(text, 1)
            }
        }
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
    }

    private fun Activity.byHand() = listOf(R.id.mark, R.id.about, R.id.button).map { step(R.id.byHand, it).text.toString() }

    @Test fun theUserWritesWhatIsMissing() {
        keep(swim(9, 1500, 40))
        val a = open<OlderActivity>()
        val before = a.byHand()
        assertEquals("+" to "كتب الأرقام", before.first() to before.last())
        a.write(km = "42,5", swims = "30", hours = "25")
        assertEquals(listOf("✓", "زدتي 42.5 كلم · 30 سباحة · 25:00 ساعة.", "بدل الأرقام"), a.byHand())
        a.shoot("phone-older-by-hand")
        assertEquals("44.0 كلم · 31 سباحة · 25:40 ساعة", open<MainActivity>().totals())
        a.write("", "", "")
        assertEquals("empty again", before, a.byHand())
        assertEquals("1.5 كلم · 1 سباحة · 40 دقيقة", open<MainActivity>().totals())
    }

    @Test fun whatNobodyKnowsStaysEmpty() {
        val a = open<OlderActivity>()
        a.write(km = "", swims = "30", hours = "")
        assertEquals("زدتي 30 سباحة.", a.byHand()[1])
        a.write(km = "0.75", swims = "30", hours = "2")
        a.press(R.id.byHand)
        assertEquals("the numbers from last time", listOf("0.75", "30", "2"), listOf(R.id.km, R.id.count, R.id.hours).map { dialog().findViewById<TextView>(it)!!.text.toString() })
        dialog().window!!.decorView.shoot("phone-older-dialog")
        dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        idle()
        assertEquals("زدتي 750 متر · 30 سباحة · 2:00 ساعة.", a.byHand()[1])
        a.press(R.id.byHand)
        a.write(km = "40", swims = "", hours = "")
        a.press(R.id.byHand)
        assertEquals(listOf("40", "", ""), listOf(R.id.km, R.id.count, R.id.hours).map { dialog().findViewById<TextView>(it)!!.text.toString() })
    }

    @Test fun whoAddsBothWaysIsWarned() {
        installSamsungHealth()
        export()
        val a = open<OlderActivity>()
        a.write(km = "40", swims = "30", hours = "25")
        assertFalse("جوج مرات" in a.byHand()[1])
        a.choose(samsung)
        assertTrue("the same swims must not be in both", "جوج مرات" in a.byHand()[1])
        a.shoot("phone-older-both")
        assertEquals("42.7 كلم · 33 سباحة · 26:45 ساعة", open<MainActivity>().totals())
    }

    @Test fun kilometresAreUnderstoodInEveryWriting() {
        val written = listOf("42.5", "42,25", "٤٢٫٥", "7", ".5", "3.", "0.0305", "", ".", "1.2.3", "9999999")
        assertEquals(listOf(42_500, 42_250, 42_500, 7_000, 500, 3_000, 30, 0, 0, 0, 99_999_000), written.map(::metres))
    }

    @Test @Config(qualifiers = "ar-w320dp-h2600dp-xhdpi") fun nothingIsCutOnASmallPhoneWithBigLetters() {
        RuntimeEnvironment.setFontScale(1.5f)
        installSamsungHealth()
        export()
        val a = open<OlderActivity>()
        a.write(km = "99999.9", swims = "99999", hours = "99999")
        a.choose(samsung)
        a.shoot("phone-older-narrow")
        val texts = listOf(R.id.download, R.id.folder, R.id.byHand).flatMap { step -> listOf(R.id.name, R.id.about, R.id.button).map { a.step(step, it) } } +
            listOf(R.id.title, R.id.found, R.id.remove).map { a.findViewById(it) }
        for (view in texts) {
            assertTrue("${view.text} is as high as its place", view.layout.height <= view.height - view.paddingTop - view.paddingBottom)
            assertTrue("${view.text} ends with …", (0 until view.lineCount).all { view.layout.getEllipsisCount(it) == 0 })
        }
        a.press(R.id.byHand)
        dialog().window!!.decorView.shoot("phone-older-dialog-narrow")
    }

    @Test fun theyCanBeTakenOutAgain() {
        keep(swim(9, 1500, 40))
        export()
        val a = open<OlderActivity>()
        a.choose(samsung)
        fun remove(answer: Int) {
            a.findViewById<View>(R.id.remove).performClick()
            dialog().getButton(answer).performClick()
            idle()
        }
        remove(AlertDialog.BUTTON_NEGATIVE)
        assertEquals("a wrong tap changes nothing", "4.2 كلم · 4 سباحات · 2:25 ساعة", open<MainActivity>().totals())
        remove(AlertDialog.BUTTON_POSITIVE)
        assertFalse(a.findViewById<View>(R.id.found).isShown)
        assertFalse(a.findViewById<View>(R.id.remove).isShown)
        assertEquals("1.5 كلم · 1 سباحة · 40 دقيقة", open<MainActivity>().totals())
    }
}

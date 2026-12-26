package com.remote.swim.phone

import android.app.Activity
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.children
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Total
import com.remote.swim.phone.databinding.ViewTotalsBinding
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The card with everything that was ever swum. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w400dp-h1500dp-xhdpi")
class TotalsTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun Activity.since() = findViewById<View>(R.id.totals).text(R.id.since)

    private fun totalsOf(vararg swims: SwimResult) =
        ViewTotalsBinding.inflate(LayoutInflater.from(ContextThemeWrapper(app, R.style.Theme_Swim))).apply { show(swims.toList()) }.root.totals()

    @Test fun theFirstPageAddsUpEverySwim() {
        keep(swim(2, 1200, 30), swim(9, 1500, 40), swim(23, 800, 25))
        assertEquals("3.5 كلم · 3 سباحات · 1:35 ساعة", open<MainActivity>().totals())
    }

    @Test fun theCardSaysSinceWhen() {
        keep(swim(9, 1500, 40), swim(2, 1200, 30))
        assertEquals("من 02/03/2026 حتى لليوم", open<MainActivity>().since())
    }

    @Test fun beforeTheFirstSwimEverythingIsZero() {
        val card = open<MainActivity>().findViewById<View>(R.id.totals)
        assertEquals("0 متر · 0 سباحة · 0 دقيقة", card.totals())
        assertEquals("كيتحسبو بوحدهم من بعد كل سباحة", card.text(R.id.since))
        open<MainActivity>().shoot("phone-totals-empty")
    }

    @Test fun theCardOnTheFirstPageOpensTheResults() {
        val a = open<MainActivity>()
        a.findViewById<View>(R.id.totals).performClick()
        assertEquals(HistoryActivity::class.java.name, shadowOf(a).nextStartedActivity?.component?.className)
    }

    @Test fun aDeletedSwimNoLongerCounts() {
        keep(swim(2, 1200, 30), swim(9, 1500, 40))
        val a = open<HistoryActivity>()
        assertEquals("2.7 كلم · 2 سباحات · 1:10 ساعة", a.totals())
        a.findViewById<ViewGroup>(R.id.list).getChildAt(0).performClick()
        dialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick()
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals("1.2 كلم · 1 سباحة · 30 دقيقة", a.totals())
    }

    @Test fun theOlderSwimsCountToo() {
        keep(swim(9, 1500, 40))
        Store(app).older = listOf(swim(2, 1200, 30), swim(5, 0, 20))
        for (page in listOf(open<MainActivity>(), open<HistoryActivity>())) {
            assertEquals("2.7 كلم · 3 سباحات · 1:30 ساعة", page.totals())
            assertEquals("من 02/03/2026 حتى لليوم", page.since())
        }
    }

    @Test fun whatTheUserWroteCountsToo() {
        keep(swim(9, 1500, 40))
        Store(app).byHand = Total(metres = 40_000, swims = 30, minutes = 1500)
        for (page in listOf(open<MainActivity>(), open<HistoryActivity>())) {
            assertEquals("41.5 كلم · 31 سباحة · 25:40 ساعة", page.totals())
            assertEquals("nobody knows since when", "مع اللي سبحت قبل هاد التطبيق", page.since())
        }
    }

    @Test fun aSwimThatBothHaveCountsOnce() {
        val own = swim(9, 1500, 40)
        val same = own.copy(startedAt = own.startedAt + 45_000)
        Store(app).older = listOf(swim(2, 1200, 30), same)
        assertEquals("the watch has not brought it yet", "2.7 كلم · 2 سباحات · 1:10 ساعة", open<MainActivity>().totals())
        keep(own)
        assertEquals(
            listOf("2.7 كلم · 2 سباحات · 1:10 ساعة", "2.7 كلم · 2 سباحات · 1:10 ساعة", "تزادو 1.2 كلم · 1 سباحة · 30 دقيقة\nنهار 02/03/2026"),
            listOf(open<MainActivity>().totals(), open<HistoryActivity>().totals(), open<OlderActivity>().text(R.id.found)),
        )
    }

    /** Every page with the total reads them again when it opens. */
    @Test fun hundredsOfOlderSwimsAreQuickToRead() {
        Store(app).older = List(300) { swim(2, 1200, 30).copy(startedAt = 1_600_000_000_000 + it * 86_400_000L) }
        assertEquals("360.0 كلم · 300 سباحة · 150:00 ساعة", open<MainActivity>().totals())
        val size = app.filesDir.resolve("older.txt").length() / 300
        assertTrue("$size bytes for each", size < 40)
    }

    @Test fun olderSwimsFromTheFirst28AreStillThere() {
        app.filesDir.resolve("older.txt").writeText(listOf(swim(2, 1200, 30), swim(9, 1500, 40)).joinToString("\n") { it.toJson().toString() })
        assertEquals("2.7 كلم · 2 سباحات · 1:10 ساعة", open<MainActivity>().totals())
    }

    @Test fun aSwimThatIsDeletedHereDoesNotComeBackAsAnOlderOne() {
        val own = swim(9, 1500, 40)
        keep(own)
        Store(app).older = listOf(swim(2, 1200, 30), own)
        Store(app).delete(own)
        assertEquals("1.2 كلم · 1 سباحة · 30 دقيقة", open<MainActivity>().totals())
    }

    @Test fun anOlderSwimOfThisWeekCountsForItsGoal() {
        Store(app).weekGoal = 2000
        Store(app).older = listOf(swim(2, 1200, 30).copy(startedAt = System.currentTimeMillis()))
        val a = open<MainActivity>()
        assertEquals("1200 م", a.findViewById<TextView>(R.id.weekDistance).text)
        assertEquals("باقي 800 م لهدف الأسبوع (2000 م)", a.findViewById<TextView>(R.id.weekDetail).text.toString())
        assertEquals("1200 م", open<HistoryActivity>().findViewById<View>(R.id.weeks).contentDescription.toString().substringAfterLast(": "))
    }

    @Test fun theResultsOpenEvenWithOlderSwimsOnly() {
        val a = open<HistoryActivity>()
        assertEquals("0 متر · 0 سباحة · 0 دقيقة", a.totals())
        assertTrue("the place to add them", a.findViewById<View>(R.id.totals).isShown)
        assertFalse(a.findViewById<View>(R.id.charts).isShown)
        Store(app).byHand = Total(metres = 60_000, swims = 40)
        val b = open<HistoryActivity>()
        assertTrue(b.findViewById<View>(R.id.badges).isShown)
        val badges = b.findViewById<ViewGroup>(R.id.badges).children.associate { it.text(R.id.name) to it.text(R.id.about) }
        assertEquals("the badges say the same as the card", "تحقق" to "تحقق", badges["10 حصص"] to badges["50 كلم فالمجموع"])
        assertTrue("and there is nothing in the list yet", b.findViewById<View>(R.id.empty).isShown)
    }

    @Test fun theCardOffersToAddTheOlderSwims() {
        fun Activity.offer() = findViewById<View>(R.id.totals).text(R.id.older)
        assertEquals("زيد السباحات اللي سبحت قبل", open<MainActivity>().offer())
        Store(app).older = listOf(swim(2, 1200, 30))
        assertEquals("بدل السباحات اللي سبحت قبل", open<MainActivity>().offer())
        Store(app).older = emptyList()
        Store(app).byHand = Total(swims = 30)
        assertEquals("بدل السباحات اللي سبحت قبل", open<HistoryActivity>().offer())
    }

    @Test fun kilometresNeverSayMoreThanWasSwum() {
        fun distance(metres: Int) = totalsOf(swim(2, metres, 30)).substringBefore(" · ")
        assertEquals("975 متر", distance(975))
        assertEquals("1.0 كلم", distance(1000))
        assertEquals("9.9 كلم", distance(9975))
        assertEquals("123.4 كلم", distance(123_450))
    }

    @Test fun swimsAreCountedTheWayTheyAreSaid() {
        fun swims(n: Int) = totalsOf(*Array(n) { swim(it + 1, 100, 30) }).split(" · ")[1]
        assertEquals("10 سباحات", swims(10))
        assertEquals("11 سباحة", swims(11))
    }

    @Test @Config(qualifiers = "ar-w320dp-h1500dp-xhdpi") fun bigNumbersStayWholeWithBigLetters() {
        RuntimeEnvironment.setFontScale(1.5f)
        keep(swim(2, 1_234_500, 1234 * 60 + 5))
        open<MainActivity>().apply { shoot("phone-totals-narrow") }.numbersAreWhole()
    }

    @Test @Config(qualifiers = "ar-w320dp-h1500dp-xhdpi") fun whateverIsWrittenByHandFitsToo() {
        RuntimeEnvironment.setFontScale(1.5f)
        keep(swim(2, 100, 5))
        Store(RuntimeEnvironment.getApplication()).byHand = Total(metres("99999.9"), 99_999, 99_999 * 60)
        open<MainActivity>().apply { shoot("phone-totals-most") }.numbersAreWhole()
    }

    /** No number of the card is cut, and none looks like a part of the next one. */
    private fun Activity.numbersAreWhole() {
        val a = this
        val card = a.findViewById<View>(R.id.totals)
        val numbers = listOf(R.id.distance, R.id.swims, R.id.time).map { card.findViewById<TextView>(it) }
        for (number in numbers) {
            assertEquals("${number.text} in one line", 1, number.lineCount)
            assertTrue("${number.text} is as high as its place", number.layout.height <= number.height)
        }
        numbers.zipWithNext { right, left ->
            val gap = (right.ink().start - left.ink().endInclusive) / a.resources.displayMetrics.density
            assertTrue("${left.text} and ${right.text} look like one number: $gap dp", gap >= 8)
        }
    }

    /** From where to where the text goes on the screen. */
    private fun TextView.ink(): ClosedFloatingPointRange<Float> {
        val x = IntArray(2).also(::getLocationInWindow)[0] + totalPaddingLeft
        return x + layout.getLineLeft(0)..x + layout.getLineRight(0)
    }

    @Test fun timeGoesFromMinutesToHours() {
        fun time(minutes: Int) = totalsOf(swim(2, 100, minutes)).substringAfterLast(" · ")
        assertEquals("5 دقائق", time(5))
        assertEquals("59 دقيقة", time(59))
        assertEquals("1:00 ساعة", time(60))
        assertEquals("102:05 ساعة", time(102 * 60 + 5))
    }
}

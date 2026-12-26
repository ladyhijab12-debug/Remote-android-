package com.remote.swim.phone

import android.app.Activity
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.remote.swim.core.RepResult
import com.remote.swim.core.SwimResult
import com.remote.swim.phone.databinding.ViewTotalsBinding
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/** The card with everything that was ever swum. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w400dp-h1500dp-xhdpi")
class TotalsTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun swim(day: Int, metres: Int, minutes: Int) = SwimResult(
        LocalDateTime.of(2026, 3, day, 18, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), "تحمل", 25, minutes * 60_000L, 0, 0,
        listOf(RepResult("حرة", metres, metres / 25, metres * 1200L, 0, 0)),
    )

    private fun keep(vararg swims: SwimResult) = swims.forEach {
        File(app.filesDir, "sessions").apply { mkdirs() }.resolve("${it.id}.json").writeText(it.toJson().toString())
    }

    private fun View.text(id: Int) = findViewById<TextView>(id).text.toString()

    /** What the card says, such as "2.4 كلم · 2 سباحات · 1:05 ساعة". */
    private fun View.totals() = listOf(R.id.distance to R.id.distanceUnit, R.id.swims to R.id.swimsUnit, R.id.time to R.id.timeUnit)
        .joinToString(" · ") { (number, unit) -> "${text(number)} ${text(unit)}" }

    private fun Activity.totals() = findViewById<View>(R.id.totals).totals()

    private fun totalsOf(vararg swims: SwimResult) =
        ViewTotalsBinding.inflate(LayoutInflater.from(ContextThemeWrapper(app, R.style.Theme_Swim))).apply { show(swims.toList()) }.root.totals()

    private inline fun <reified A : Activity> open() = Robolectric.buildActivity(A::class.java).setup().get()

    @Test fun theFirstPageAddsUpEverySwim() {
        keep(swim(2, 1200, 30), swim(9, 1500, 40), swim(23, 800, 25))
        assertEquals("3.5 كلم · 3 سباحات · 1:35 ساعة", open<MainActivity>().totals())
    }

    @Test fun theCardSaysSinceWhen() {
        keep(swim(9, 1500, 40), swim(2, 1200, 30))
        assertEquals("من 02/03/2026 حتى لليوم", open<MainActivity>().findViewById<View>(R.id.totals).text(R.id.since))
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
        val a = open<MainActivity>()
        a.shoot("phone-totals-narrow")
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

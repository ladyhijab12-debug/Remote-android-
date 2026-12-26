package com.remote.swim.phone

import com.remote.swim.core.toDate
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private val DAYS = listOf("الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

/** The names that are used in Morocco. */
private val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "ماي", "يونيو", "يوليوز", "غشت", "شتنبر", "أكتوبر", "نونبر", "دجنبر")

/** The clock of the app. The tests put another one here. */
var now: () -> Long = System::currentTimeMillis

val zone: ZoneId get() = ZoneId.systemDefault()

fun today(): LocalDate = now().toDate(zone)

/** A day with its year, such as 02/03/2026. */
fun day(at: Long): String = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US).format(at)

fun LocalDate.short() = "$dayOfMonth ${MONTHS[monthValue - 1]}"

fun YearMonth.said() = "${MONTHS[monthValue - 1]} $year"

/** Today and tomorrow by name, and other days with the date after the [gap]. */
fun LocalDate.said(gap: String = " ") = when (this) {
    today() -> "اليوم"
    today().plusDays(1) -> "غدا"
    else -> DAYS[dayOfWeek.ordinal] + gap + short()
}

/** Minutes after midnight as the clock shows them. */
fun clock(minutes: Int) = "%02d:%02d".format(java.util.Locale.ROOT, minutes / 60, minutes % 60)

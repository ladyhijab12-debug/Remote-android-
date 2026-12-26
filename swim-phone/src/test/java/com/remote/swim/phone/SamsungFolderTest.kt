package com.remote.swim.phone

import com.remote.swim.phone.Export.Companion.SWIMMING
import com.remote.swim.phone.Export.Companion.WALKING
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

/** The swims in the folder that Samsung Health makes with "Download personal data". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SamsungFolderTest {
    private val phone = PhoneFiles.start()
    private val samsung = phone.folder("Download/Samsung Health")
    private val export = Export(samsung, "20261226210000")

    /** What the app finds, such as "2026-03-02T17:30:00Z 1200 m 40 min". */
    private fun read(folder: File = export.folder) = SamsungFolder(RuntimeEnvironment.getApplication().contentResolver, phone.tree(folder)).swims()
        ?.map { "${Instant.ofEpochMilli(it.startedAt)} ${it.distance} m ${it.durationMs / 60_000} min" }

    @Test fun everySwimComesWithItsTimeAndMetres() {
        export.pool("2026-03-09 17:30:00.120", minutes = 45, metres = 1500)
        export.line(WALKING, "2026-03-01 09:00:00.000", minutes = 30, "distance" to "2500.0")
        export.line(SWIMMING, "2026-03-02 17:30:00.000", minutes = 40, "distance" to "1200.0")
        assertEquals(listOf("2026-03-02T17:30:00Z 1200 m 40 min", "2026-03-09T17:30:00.120Z 1500 m 45 min"), read())
    }

    @Test fun theFolderAroundItWillDoAndTheLatestOneCounts() {
        export.pool("2026-03-02 17:30:00.000", minutes = 40, metres = 1200)
        Export(samsung, "20250101120000").pool("2024-03-02 17:30:00.000", minutes = 30, metres = 800)
        assertEquals(listOf("2026-03-02T17:30:00Z 1200 m 40 min"), read(samsung))
        assertEquals("on an older Android", listOf("2026-03-02T17:30:00Z 1200 m 40 min"), read(samsung.parentFile!!))
    }

    @Test fun anotherFolderHasNoSwimsAtAll() {
        assertNull(read(phone.folder("DCIM/Camera")))
        assertEquals("the right folder, but nobody ever swam", emptyList<String>(), read())
    }

    @Test fun aSwimWithoutMetresStillCounts() {
        export.line(SWIMMING, "2026-03-02 17:30:00.000", minutes = 40)
        export.line(SWIMMING, "2026-03-03 17:30:00.000", minutes = 35, "additional" to "0a.com.samsung.health.exercise.additional.json")
        assertEquals(listOf("2026-03-02T17:30:00Z 0 m 40 min", "2026-03-03T17:30:00Z 0 m 35 min"), read())
    }

    @Test fun aSwimStartedByMistakeDoesNotCount() {
        export.pool("2026-03-02 17:30:00.000", minutes = 1, metres = 0)
        export.pool("2026-03-02 17:35:00.000", minutes = 1, metres = 25)
        assertEquals(listOf("2026-03-02T17:35:00Z 25 m 1 min"), read())
    }

    @Test fun aSwimThatIsThereTwiceCountsOnce() {
        export.line(SWIMMING, "2026-03-02 17:29:40.000", minutes = 40)
        export.pool("2026-03-02 17:30:00.000", minutes = 40, metres = 1200)
        assertEquals(listOf("2026-03-02T17:30:00Z 1200 m 40 min"), read())
    }

    @Test fun aCommaInTheTitleMovesNothing() {
        export.line(SWIMMING, "2026-03-02 17:30:00.000", minutes = 40, "title" to "\"مسبح, 25 \"\"م\"\"\"", "distance" to "1200.0")
        assertEquals(listOf("2026-03-02T17:30:00Z 1200 m 40 min"), read())
    }

    @Test fun aPhoneInArabicMayWriteItsOwnDigits() {
        export.line(SWIMMING, "٢٠٢٦-٠٣-٠٢ ١٧:٣٠:٠٠.٠٠٠", minutes = 40, "distance" to "1200.0")
        assertEquals(listOf("2026-03-02T17:30:00Z 1200 m 40 min"), read())
    }
}

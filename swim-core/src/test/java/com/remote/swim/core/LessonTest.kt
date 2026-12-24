package com.remote.swim.core

import org.junit.Assert.*
import org.junit.Test

class LessonTest {
    private val session = Workout("3/16 عتبة", "آخر تكرار بوقت الأول", listOf(
        SwimSet("إحماء ساهل", 1, 300, 30),
        SwimSet("Catch-up", 4, 50, 20),
        SwimSet("وتيرة CSS", 17, 100, 90, Zone.THRESHOLD),
        SwimSet("crawl souple", 2, 25, 0),
    ))

    @Test fun theWholeSessionIsExplainedStepByStep() {
        val scenes = Lesson.of(session, 25, 105)
        assertEquals(listOf(null, 0, 1, 2, 3), scenes.map { it.set })
        assertEquals(listOf(Move.PACE, Move.WARM_UP, Move.CATCH_UP, Move.PACE, Move.COOL_DOWN), scenes.map { it.move })
        val (start, warm, drill, main, end) = scenes
        assertEquals("3/16 عتبة", start.title)
        assertEquals("هاد الحصة للعتبة: وتيرة صعيبة شوية، باش تولي تعوم أسرع بلا ما تعيا.", start.lines[0])
        assertEquals("فيها 4 تمارين: 2250 متر، تقريبا 70 دقيقة.", start.lines[1])
        assertEquals("ركز اليوم على حاجة وحدة: آخر تكرار بوقت الأول.", start.lines[2])

        assertEquals("1 × 300 م إحماء ساهل", warm.title)
        assertEquals("التمرين 1: إحماء. 300 متر، يعني 12 طول.", warm.lines.first())
        assertEquals("من بعد رتاح 30 ثانية.", warm.lines.last())
        assertEquals(listOf(
            "التمرين 2: يد تلمس يد. 4 مرات ديال 50 متر، كل وحدة جوج أطوال.",
            Move.CATCH_UP.how, "المهم: ${Move.CATCH_UP.feel}.", "رتاح 20 ثانية من بعد كل وحدة.",
        ), drill.lines)
        assertEquals("التمرين 3: وتيرة العتبة. 17 مرة ديال 100 متر، كل وحدة 4 أطوال.", main.lines.first())
        assertTrue("the pace of the swimmer: ${main.lines}", "الوقت المستهدف فكل وحدة: 1:45." in main.lines)
        assertEquals("رتاح دقيقة ونص من بعد كل وحدة.", main.lines.last())
        assertEquals("التمرين 4: تهدئة. جوج مرات ديال 25 متر، كل وحدة طول واحد.", end.lines.first())
        assertEquals("no rest at the end", "المهم: ${Move.COOL_DOWN.feel}.", end.lines.last())
    }

    @Test fun anExerciseIsExplainedOnlyOnce() {
        val two = Lesson.of(Workout("x", "", listOf(SwimSet("Catch-up", 4, 50, 20), SwimSet("Catch-up", 2, 100, 20))), 50)
        assertEquals("no focus, no line for it", 1, two[0].lines.size)
        assertTrue(Move.CATCH_UP.how in two[1].lines)
        assertEquals(listOf("التمرين 2: يد تلمس يد. جوج مرات ديال 100 متر، كل وحدة جوج أطوال.", "نفس الحركة ديال التمرين 1.", "رتاح 20 ثانية من بعد كل وحدة."), two[2].lines)
    }

    @Test fun theTargetTimeFitsTheExercise() {
        val scenes = Lesson.of(Workout("x", "", listOf(SwimSet("حرة ثابتة", 1, 400, 0, Zone.ENDURANCE), SwimSet("اختبار 400", 1, 400, 0, Zone.HARD))), 25, 105)
        assertEquals("only one, so not for each", "الوقت المستهدف: 7:40.", scenes[1].lines.last())
        assertFalse("a test shows what the swimmer can do", scenes[2].lines.any { "المستهدف" in it })
    }

    @Test fun everySessionOfTheMonthAndEveryProgramHasOne() {
        val all = MonthPlan.Level.entries.flatMap { l -> (0..3).flatMap { MonthPlan.sessions(l, it) } } +
            Programs.BEGINNER + Programs.INTERMEDIATE + Programs.ADVANCED + Programs.SPEED + Programs.OPEN_WATER
        for (w in all) {
            val scenes = Lesson.of(w, 25)
            assertEquals(w.sets.size + 1, scenes.size)
            for (s in scenes) for (line in s.lines) {
                assertTrue("a full sentence: $line", line.endsWith(".") && !line.contains(". .") && !line.contains(".."))
                assertFalse("only words that the Arabic voice can say: $line", Regex("[A-Za-z]").containsMatchIn(Lesson.speech(line)))
            }
        }
        for (w in MonthPlan.sessions(MonthPlan.Level.MEDIUM)) assertTrue(w.name, Lesson.of(w, 25)[0].lines[0].startsWith("هاد الحصة") || w.name.endsWith("اختبار"))
    }

    @Test fun aSingleDrillIsAShortLesson() {
        val scenes = Lesson.of(Move.SCULL, "Sculling")
        assertEquals("Sculling", scenes.single().title)
        assertEquals(listOf(Move.SCULL.how, "المهم: ${Move.SCULL.feel}."), scenes.single().lines)
    }

    @Test fun timesAreSpokenInWords() {
        assertEquals("الوقت: دقيقة و45 ثانية.", Lesson.speech("الوقت: 1:45."))
        assertEquals("الوقت: 48 ثانية.", Lesson.speech("الوقت: 0:48."))
        assertEquals("الوقت: جوج دقايق.", Lesson.speech("الوقت: 2:00."))
        assertEquals("الوقت: 7 دقايق و5 ثواني.", Lesson.speech("الوقت: 7:05."))
    }

    @Test fun aLineStaysLongEnoughToRead() {
        assertTrue(Lesson.readMs("رتاح 20 ثانية.") >= 2000)
        assertTrue(Lesson.readMs(Move.FREE.how) in 7000..14000)
    }
}

package com.remote.swim.core

import org.junit.Assert.*
import org.junit.Test

class MoveTest {
    private fun move(label: String, zone: Zone = Zone.EASY) = Move.of(SwimSet(label, 4, 50, 20, zone))

    @Test fun everyExerciseHasItsOwnAnimation() {
        val expected = mapOf(
            "إحماء ساهل" to Move.WARM_UP, "إحماء تصاعدي" to Move.WARM_UP, "échauffement 4 nages" to Move.WARM_UP,
            "تهدئة" to Move.COOL_DOWN, "crawl souple" to Move.COOL_DOWN, "ساهل" to Move.COOL_DOWN,
            "Catch-up: يد تلمس يد" to Move.CATCH_UP, "crawl rattrapé" to Move.CATCH_UP, "Drill" to Move.CATCH_UP,
            "6 ركلات وبدّل" to Move.SWITCH, "Fist: قبضة" to Move.FIST, "poings fermés" to Move.FIST,
            "Sculling" to Move.SCULL, "godille" to Move.SCULL, "Sculling وFist بالتناوب" to Move.SCULL,
            "يد وحدة" to Move.ONE_ARM, "ذراع وحدة" to Move.ONE_ARM, "crawl un bras" to Move.ONE_ARM,
            "زفير تحت الما" to Move.EXHALE, "نفس كل 3 ضربات" to Move.BREATHE_3, "respiration 3 temps" to Move.BREATHE_3,
            "نقص الضربات" to Move.LONG, "حرة: زلق كثر" to Move.LONG,
            "ركل على الجنب" to Move.SIDE_KICK, "رجلين على الجنب" to Move.SIDE_KICK, "jambes sur le côté" to Move.SIDE_KICK,
            "رجلين بالطوافة" to Move.BOARD_KICK, "رجلين" to Move.BOARD_KICK, "jambes" to Move.BOARD_KICK, "kick" to Move.BOARD_KICK,
            "رجلين على الظهر" to Move.BACK_KICK, "jambes sur le dos" to Move.BACK_KICK, "dos normal avec planche" to Move.BACK_KICK,
            "ظهر عادي" to Move.BACK, "dos normale" to Move.BACK, "backstroke" to Move.BACK,
            "ظهر: الصبع الصغير" to Move.BACK_FINGER, "ظهر 6-3-6" to Move.BACK_636, "ظهر: كاس" to Move.BACK_CUP,
            "صدر ساهل" to Move.BREAST, "brasse" to Move.BREAST, "papillon" to Move.FLY, "فراشة" to Move.FLY,
            "ظهر ومن بعد حرة" to Move.BACK_FREE, "صدر ومن بعد حرة" to Move.BREAST_FREE,
            "ظهر وصدر بالتبديل" to Move.BACK_BREAST, "ظهر ولا صدر" to Move.BACK_BREAST, "4 nages" to Move.MEDLEY,
            "تصاعدي" to Move.BUILD, "كل مرة أسرع" to Move.DESCEND, "crawl progressif" to Move.BUILD,
            "سرعة قصوى" to Move.FAST, "قوي" to Move.FAST, "بداية السباق" to Move.FAST, "sprint" to Move.FAST,
            "وتيرة CSS" to Move.PACE, "اختبار 400" to Move.TEST, "pull buoy" to Move.PULL,
            "Sighting: هز عينيك كل 6 ضربات" to Move.SIGHT,
            "crawl rappel technique" to Move.FREE, "حرة هادية" to Move.FREE, "crawl normal" to Move.FREE,
        )
        for ((label, move) in expected) assertEquals(label, move, move(label))
    }

    @Test fun theZoneTellsWhatTheNameDoesNot() {
        assertEquals(Move.STEADY, move("تحمل ثابت", Zone.ENDURANCE))
        assertEquals(Move.STEADY, move("حرة هادية", Zone.ENDURANCE))
        assertEquals(Move.PACE, move("crawl", Zone.THRESHOLD))
        assertEquals(Move.FAST, move("crawl", Zone.HARD))
        assertEquals("the stroke is more important", Move.BACK, move("ظهر عادي", Zone.ENDURANCE))
    }

    @Test fun everyMoveIsExplainedAndHasARealVideo() {
        for (move in Move.entries) {
            assertTrue("$move", move.how.length in 20..160 && move.feel.length in 8..60)
            assertTrue("$move ${move.video}", Regex("[A-Za-z0-9_-]{11}").matches(move.video))
        }
    }
}

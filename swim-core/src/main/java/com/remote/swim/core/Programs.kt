package com.remote.swim.core

import com.remote.swim.core.Zone.*

/** Ready-made weeks of three sessions. Distances are multiples of 50 m so they fit 25 m and 50 m pools. */
object Programs {
    val BEGINNER = listOf(
        Workout("1. تقنية", "الزفير كامل تحت الما، ما تحبسش النفس", listOf(
            SwimSet("إحماء ساهل", 1, 200, 30),
            SwimSet("رجلين بالطوافة", 4, 50, 20),
            SwimSet("Catch-up: يد تلمس يد", 4, 50, 20),
            SwimSet("حرة هادية", 6, 50, 30, ENDURANCE),
            SwimSet("تهدئة", 1, 100, 0),
        )),
        Workout("2. تحمل", "وقت ثابت فكل تكرار", listOf(
            SwimSet("إحماء ساهل", 1, 200, 30),
            SwimSet("زفير تحت الما وشهيق سريع", 4, 50, 20),
            SwimSet("حرة ثابتة", 4, 100, 20, ENDURANCE),
            SwimSet("ظهر ولا صدر", 4, 50, 20),
            SwimSet("تهدئة", 1, 200, 0),
        )),
        Workout("3. وتيرة", "التكرار الأخير بوقت الأول", listOf(
            SwimSet("إحماء ساهل", 1, 200, 30),
            SwimSet("6 ركلات وبدّل الجنب", 4, 50, 20),
            SwimSet("حرة بوتيرة صعيبة شوية", 8, 50, 30, THRESHOLD),
            SwimSet("صدر ساهل", 1, 100, 30),
            SwimSet("تهدئة", 1, 100, 0),
        )),
    )

    val INTERMEDIATE = listOf(
        Workout("1. تقنية وتحمل", "المرفق عالي فبداية السحب", listOf(
            SwimSet("إحماء تصاعدي", 1, 400, 30),
            SwimSet("Fist: سباحة بالقبضة", 6, 50, 15),
            SwimSet("ذراع وحدة", 6, 50, 15),
            SwimSet("حرة ثابتة", 8, 100, 15, ENDURANCE),
            SwimSet("رجلين", 4, 50, 20),
            SwimSet("تهدئة", 1, 200, 0),
        )),
        Workout("2. مسافة طويلة", "نفس مرتاح من الأول للآخر", listOf(
            SwimSet("إحماء", 1, 400, 30),
            SwimSet("ركل على الجنب", 4, 50, 20),
            SwimSet("حرة طويلة", 4, 400, 30, ENDURANCE),
            SwimSet("ظهر ساهل", 1, 200, 20),
            SwimSet("تهدئة", 1, 200, 0),
        )),
        Workout("3. عتبة CSS", "التكرار العاشر بوقت الأول", listOf(
            SwimSet("إحماء", 1, 400, 20),
            SwimSet("ظهر وصدر بالتبديل", 1, 200, 20),
            SwimSet("Sculling وFist بالتناوب", 6, 50, 15),
            SwimSet("حرة بوتيرة CSS", 10, 100, 15, THRESHOLD),
            SwimSet("ساهل", 1, 200, 20),
            SwimSet("تهدئة", 1, 200, 0),
        )),
    )

    val ADVANCED = listOf(
        Workout("1. تحمل", "ضربات أقل بنفس الوقت", listOf(
            SwimSet("إحماء تدريجي", 1, 600, 30),
            SwimSet("Drill وسباحة كاملة", 8, 50, 15),
            SwimSet("حرة ثابتة", 4, 400, 20, ENDURANCE),
            SwimSet("رجلين", 8, 50, 15),
            SwimSet("حرة ثابتة", 4, 100, 15, ENDURANCE),
            SwimSet("تهدئة", 1, 200, 0),
        )),
        Workout("2. VO2max", "المرفق عالي حتى فالعيا", listOf(
            SwimSet("إحماء تدريجي", 1, 600, 30),
            SwimSet("تصاعدي", 8, 50, 15),
            SwimSet("Drill", 4, 100, 20),
            SwimSet("حرة قوية", 12, 100, 30, HARD),
            SwimSet("ساهل", 1, 200, 30),
            SwimSet("سرعة قصوى", 8, 50, 45, SPRINT),
            SwimSet("تهدئة", 1, 400, 0),
        )),
        Workout("3. عتبة طويلة", "وتيرة وحدة فالخمسة كاملين", listOf(
            SwimSet("إحماء تدريجي", 1, 600, 30),
            SwimSet("Drill وسباحة كاملة", 8, 50, 15),
            SwimSet("حرة بوتيرة CSS", 5, 400, 20, THRESHOLD),
            SwimSet("ظهر", 4, 100, 15),
            SwimSet("تهدئة", 1, 400, 0),
        )),
    )

    /** About half an hour each, rests included. */
    val HALF_HOUR = listOf(
        Workout("1. تقنية 30 د", "مد اليد للقدام قبل ما تسحب", listOf(
            SwimSet("إحماء ساهل", 1, 200, 30),
            SwimSet("Catch-up: يد تلمس يد", 4, 50, 20),
            SwimSet("حرة هادية", 8, 50, 20, ENDURANCE),
            SwimSet("تهدئة", 1, 100, 0),
        )),
        Workout("2. تحمل 30 د", "نفس مرتاح ووقت ثابت", listOf(
            SwimSet("إحماء ساهل", 1, 200, 30),
            SwimSet("6 ركلات وبدّل الجنب", 2, 50, 20),
            SwimSet("حرة ثابتة", 5, 100, 20, ENDURANCE),
            SwimSet("تهدئة", 1, 100, 0),
        )),
        Workout("3. وتيرة 30 د", "التكرار الأخير بوقت الأول", listOf(
            SwimSet("إحماء ساهل", 1, 200, 30),
            SwimSet("تصاعدي", 4, 50, 20),
            SwimSet("حرة بوتيرة CSS", 8, 50, 20, THRESHOLD),
            SwimSet("تهدئة", 1, 100, 0),
        )),
    )

    val SPEED = listOf(
        Workout("1. سرعة قصيرة", "ضربات طويلة حتى فالسرعة", listOf(
            SwimSet("إحماء تصاعدي", 1, 400, 30),
            SwimSet("Fist: سباحة بالقبضة", 4, 50, 15),
            SwimSet("سرعة قصوى", 8, 50, 45, SPRINT),
            SwimSet("ساهل", 1, 200, 30),
            SwimSet("رجلين", 4, 50, 20),
            SwimSet("تهدئة", 1, 200, 0),
        )),
        Workout("2. حرة قوية", "حافظ على الوقت فالثمنية كاملين", listOf(
            SwimSet("إحماء تصاعدي", 1, 400, 30),
            SwimSet("تصاعدي", 6, 50, 20),
            SwimSet("حرة قوية", 8, 100, 40, HARD),
            SwimSet("تهدئة", 1, 200, 0),
        )),
        Workout("3. عتبة وسرعة", "سرّع بلا ما تقصر الضربة", listOf(
            SwimSet("إحماء تصاعدي", 1, 400, 30),
            SwimSet("Catch-up: يد تلمس يد", 4, 50, 15),
            SwimSet("حرة بوتيرة CSS", 4, 200, 20, THRESHOLD),
            SwimSet("سرعة قصوى", 4, 50, 45, SPRINT),
            SwimSet("تهدئة", 1, 200, 0),
        )),
    )

    val OPEN_WATER = listOf(
        Workout("1. مسافة متواصلة", "وتيرة وحدة من الأول للآخر", listOf(
            SwimSet("إحماء ساهل", 1, 300, 30),
            SwimSet("Sighting: هز عينيك كل 6 ضربات", 4, 50, 20),
            SwimSet("حرة متواصلة", 1, 1000, 60, ENDURANCE),
            SwimSet("تهدئة", 1, 200, 0),
        )),
        Workout("2. انطلاقات", "بداية سريعة ومن بعد رجع للوتيرة", listOf(
            SwimSet("إحماء ساهل", 1, 300, 30),
            SwimSet("بداية السباق", 4, 100, 30, HARD),
            SwimSet("حرة ثابتة", 3, 400, 30, ENDURANCE),
            SwimSet("تهدئة", 1, 200, 0),
        )),
        Workout("3. عتبة طويلة", "تنفس من الجهتين", listOf(
            SwimSet("إحماء ساهل", 1, 300, 30),
            SwimSet("نفس كل 3 ضربات", 6, 50, 20),
            SwimSet("حرة بوتيرة CSS", 3, 500, 30, THRESHOLD),
            SwimSet("تهدئة", 1, 200, 0),
        )),
    )
}

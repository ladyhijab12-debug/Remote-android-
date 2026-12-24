package com.remote.swim.core

/** One exercise for one fault: [how] to do it, the single thing to [feel], and the [set] to put into a workout. */
data class Drill(val name: String, val how: String, val feel: String, val set: SwimSet)

object Drills {
    private fun drill(name: String, how: String, feel: String, label: String = name) =
        Drill(name, how, feel, SwimSet(label, 4, 50, 20))

    /** By the problem that they solve. */
    val GROUPS: List<Pair<String, List<Drill>>> = listOf(
        "الرجلين كيغرقو" to listOf(
            drill("ركل على الجنب", "على جنبك، اليد اللي لتحت ممدودة للقدام ووذنك فوقها، والرجلين كيتحركو بشوية.", "خط واحد من صباع اليد حتى للرجلين"),
            drill("6 ركلات وبدّل", "6 ركلات على جنب، من بعد ضربة وحدة وتقلب للجنب الآخر.", "دور من الوركين، ماشي من الكتاف"),
        ),
        "جر الما" to listOf(
            drill("قبضة مسدودة (Fist)", "عوم كرول ويديك مسدودين.", "جر الما بالساعد كامل، ماشي غير بالكف", "Fist: قبضة"),
            drill("Sculling", "يديك قدام راسك، حرك الساعد يمين ويسار بحال اللي كتدهن الحيط.", "حس بالما كيضغط على يديك"),
            drill("يد وحدة", "يد كتعوم والأخرى ممدودة للقدام. بدل اليد فكل طول.", "كمل الجرة حتى للفخذ"),
        ),
        "التنفس" to listOf(
            drill("زفير تحت الما", "خرج الهوا بشوية طول ما وجهك فالما، ومن بعد شهيق سريع.", "ما تحبسش النفس أبدا"),
            drill("نفس كل 3 ضربات", "تنفس مرة على اليمين ومرة على اليسار. إلا عييتي، رجع لكل جوج ضربات.", "الجوج جناب بحال بحال"),
        ),
        "الإيقاع وطول الضربة" to listOf(
            drill("Catch-up", "اليد ما كتبداش حتى تلمس الأخرى قدام راسك.", "مد اليد مزيان قبل ما تسحب"),
            drill("نقص الضربات", "حسب الوقت ديال 50 م وزيد عليه عدد الضربات (SWOLF)، وحاول تنقص المجموع.", "زلق كثر، ما تزربش"),
            Drill("كل مرة أسرع", "كل 100 م أسرع شوية من اللي قبل.", "بدا بشوية وتحكم فالوتيرة", SwimSet("كل مرة أسرع", 4, 100, 20, Zone.ENDURANCE)),
        ),
        "سباحة الظهر" to listOf(
            drill("الصبع الصغير هو الأول", "ظهر عادي وبشوية: اليد كتدخل فالما موراك بالصبع الصغير هو الأول، ماشي فوق الراس نيشان.", "جر الما حتى للفخذ", "ظهر: الصبع الصغير"),
            drill("دوران 6-3-6", "6 ركلات على جنب، 3 ضربات ديال الظهر، ومن بعد 6 ركلات على الجنب الآخر.", "الجسم كيدور من جنب لجنب", "ظهر 6-3-6"),
            drill("كاس على الجبهة", "عوم ظهر بكاس بلاستيك فيه الما على جبهتك بلا ما يطيح.", "الراس ثابت والوذنين فالما", "ظهر: كاس"),
        ),
    )
}

/** The drill goes after the first set, when the swimmer is warm but still fresh. */
fun Workout.with(drill: Drill) = copy(sets = sets.take(1) + drill.set + sets.drop(1))

package com.remote.swim.core

/**
 * What a swimmer does in an exercise: its name, [how] to do it, the one thing to [feel], and the YouTube [video]
 * where a real swimmer shows it. [Swimmer] draws every one as an animation.
 */
enum class Move(val title: String, val how: String, val feel: String, val video: String) {
    WARM_UP("إحماء", "عوم بشوية وخلي الكتاف يسخنو. زيد السرعة غير شوية فالآخر.", "نفس هادي وضربات طويلة", "YtzCT68izJA"),
    COOL_DOWN("تهدئة", "عوم خفيف بزاف باش القلب يهدا والعضلات يرتاحو.", "زفير طويل وجسم مرخي", "YtzCT68izJA"),
    FREE("سباحة حرة", "اليد كتدخل قدام الكتف، كتمد مزيان، ومن بعد كتجر الما حتى للفخذ. الجسم كيدور مع كل ضربة.", "الراس ثابت وعينيك للقاع", "iu11mqN-moc"),
    STEADY("تحمل", "وتيرة تقدر تهضر فيها، ونفس الوقت من أول تكرار حتى للآخر.", "ما ترفعش الراس ملي تعيا", "9bvZlA-zJz0"),
    CATCH_UP("يد تلمس يد", "يد كتبقى ممدودة قدامك وكتسنى. ملي تلمسها اليد الأخرى، عاد كتبدا تجر.", "مد اليد مزيان قبل ما تسحب", "NQgMq_7LpTs"),
    SWITCH("6 ركلات وبدّل", "6 ركلات على جنب واليد اللي لتحت ممدودة. من بعد ضربة وحدة وتقلب للجنب الآخر.", "دور من الوركين، ماشي من الكتاف", "wBE0Dk1BE5s"),
    FIST("القبضة المسدودة", "عوم كرول ويديك مسدودين. غادي تحس بأنك كتزلق: عادي.", "جر الما بالساعد كامل، ماشي غير بالكف", "hwBk_8UDCgQ"),
    SCULL("السكولينغ", "يديك قدام راسك والمرافق عاليين. حرك الساعد لبرا ولداخل، بحال اللي كتدهن الحيط.", "حس بالما كيضغط على يديك", "gW0UYIGEXbM"),
    ONE_ARM("يد وحدة", "يد كتعوم والأخرى ممدودة للقدام. بدل اليد فكل طول.", "كمل الجرة حتى للفخذ", "hICK_CVeoow"),
    EXHALE("الزفير تحت الما", "خرج الهوا بشوية طول ما وجهك فالما. دور الراس وخود شهيق سريع، ورجع الوجه للما.", "ما تحبسش النفس أبدا", "2qsmJdxFR7U"),
    BREATHE_3("النفس كل 3 ضربات", "تنفس كل 3 ضربات: مرة على اليمين ومرة على اليسار. إلا عييتي، رجع لكل جوج ضربات.", "الجوج جناب بحال بحال", "Pm0zPrrBP_g"),
    LONG("نقص الضربات", "حسب الضربات ديالك فكل طول، وحاول تنقص وحدة فالتكرار الجاي.", "زلق كثر، ما تزربش", "fA7tH-2KJg0"),
    SIDE_KICK("رجلين على الجنب", "على جنبك، اليد اللي لتحت ممدودة للقدام ووذنك فوقها، والأخرى على الفخذ. الرجلين كيتحركو بشوية.", "خط واحد من صباع اليد حتى للرجلين", "1VQVfo0icr0"),
    BOARD_KICK("رجلين بالطوافة", "شد الطوافة ويديك ممدودين. الركلة كتجي من الورك، والركبة مرخية شوية.", "رجلين طوال وركلات صغار", "TRr8C2mKBIs"),
    BACK_KICK("رجلين على الظهر", "على ظهرك، والوركين عاليين حدا السطح. ركل لفوق بلا ما يخرجو الركابي من الما.", "الكرش لفوق والراس مرتاح", "GFzbXx7GtzI"),
    BACK("سباحة الظهر", "على ظهرك، يد كتخرج من حدا الفخذ وكتدخل ورا الراس، والأخرى كتجر الما. الجسم كيدور من جنب لجنب.", "الراس ثابت وعينيك للسقف", "XhOzKCbqgJM"),
    BACK_FINGER("ظهر، والصبع الصغير هو الأول", "ظهر عادي وبشوية: اليد كتدخل فالما موراك بالصبع الصغير هو الأول، ماشي فوق الراس نيشان.", "جر الما حتى للفخذ", "nb8ir9MVm6A"),
    BACK_636("ظهر: ركلات وضربات", "6 ركلات على جنب، 3 ضربات ديال الظهر، ومن بعد 6 ركلات على الجنب الآخر.", "الجسم كيدور من جنب لجنب", "9s6Nn-yPtgE"),
    BACK_CUP("ظهر بالكاس على الجبهة", "عوم ظهر بكاس بلاستيك فيه الما على جبهتك بلا ما يطيح.", "الراس ثابت والوذنين فالما", "MWrX8WFWnYw"),
    BREAST("سباحة الصدر", "اليدين كيتحلو لبرا، كيتجمعو تحت الصدر، وكيتمدو. من بعد الرجلين كيركلو بحال الضفدع، وزلق.", "زلق ثانية فكل ضربة", "2XmFgN0E-6E"),
    FLY("الفراشة", "اليدين بجوج كيجرو الما مع بعضياتهم وكيرجعو فوق السطح. الجسم كيتموج، وجوج ركلات فكل ضربة.", "الموجة كتبدا من الصدر", "FWJ1i1M9P68"),
    BACK_FREE("ظهر ومن بعد حرة", "النص الأول ديال التكرار على الظهر، والنص الثاني حرة.", "نفس الطول ديال الجسم فالجوج", "XhOzKCbqgJM"),
    BREAST_FREE("صدر ومن بعد حرة", "النص الأول ديال التكرار صدر، والنص الثاني حرة.", "زلق فالصدر ودور الجسم فالحرة", "2XmFgN0E-6E"),
    BACK_BREAST("ظهر وصدر", "مرة ظهر ومرة صدر. بدل فالحيط.", "رتاح وخلي النفس يرجع", "2XmFgN0E-6E"),
    MEDLEY("السباحات بربعة", "4 السباحات بالترتيب: فراشة، ظهر، صدر، ومن بعد حرة.", "تقنية نقية فكل سباحة", "FWJ1i1M9P68"),
    BUILD("تصاعدي", "بدا ساهل وزيد السرعة بشوية بشوية، حتى تسالي قريب من السرعة القصوى.", "السرعة من ضربة طويلة، ماشي من الزربة", "MZKf4r0T5OA"),
    DESCEND("كل مرة أسرع", "كل تكرار أسرع شوية من اللي قبلو. الأول ساهل، والآخر هو الأقوى.", "بدا بشوية وتحكم فالوتيرة", "a5KH5BURVX0"),
    FAST("السرعة", "عوم بقوة وبتقنية نقية. خود الراحة كاملة باش تعاود بنفس السرعة.", "ضربات طويلة ورجلين خدامين", "MZKf4r0T5OA"),
    PACE("وتيرة العتبة", "وتيرة صعيبة شوية ولكن تقدر تكملها. الساعة كتوريك الوقت اللي خاصك تجيب.", "آخر تكرار بوقت الأول", "U51oZfl3i2E"),
    TEST("اختبار", "عوم بكل جهدك وبوتيرة ثابتة من الأول حتى للآخر. من هاد الوقت كتخرج الوتيرة ديالك.", "ما تزربش فأول 50 متر", "5FqiZoebwYU"),
    PULL("يدين بالعوامة", "دير العوامة بين الفخاذ وخلي الرجلين مرتاحين. اليدين هما اللي كيخدمو.", "المرفق عالي فبداية الجرة", "kOnPPFlKiPs"),
    SIGHT("هز العينين", "كل 6 ضربات هز عينيك غير شوية فوق الما، شوف قدامك، ومن بعد تنفس على الجنب.", "غير العينين كيخرجو، ماشي الراس كامل", "uwYZqcyYtS0");

    companion object {
        private fun words(arabic: String, latin: String) = Regex("$arabic|(?<![a-zà-ÿ])(?:$latin)", RegexOption.IGNORE_CASE)

        private val legs = words("رجلين|ركل|طوافة", "jambes?|battements?|kick|planche|board")
        private val side = words("جنب", "c[ôo]t[ée]|side|lat[ée]ral")
        private val back = words("ظهر", "dos(?![a-z])|back")
        private val breast = words("صدر", "brasse|breast")
        private val free = words("حرة", "crawl(?![ée])|nage libre|nl(?![a-z])|free")
        private val rising = words("تصاعدي|تدريجي", "progress|build|acc[ée]l")

        private val drills = listOf(
            WARM_UP to words("إحماء", "[ée]chauf|warm"),
            COOL_DOWN to words("تهدئة", "retour au calme|cool.?down"),
            BACK_CUP to words("كاس", "gobelet|cup"),
            TEST to words("اختبار", "test"),
            SCULL to words("سكول", "scull|godille"),
            FIST to words("قبض", "fist|poings?"),
            CATCH_UP to words("يد تلمس", "catch|rattrap|drill|[ée]ducatif"),
        )
        private val sixThreeSix = Regex("6.?3.?6")
        private val afterSix = listOf(
            SWITCH to words("6 ركلات", "switch|6 battements|6 kicks"),
            BACK_FINGER to words("صبع", "petit doigt|little finger|pinky"),
            SIGHT to words("هز عينيك", "sight"),
        )
        private val rest = listOf(
            ONE_ARM to words("(?:يد|ذراع) وحدة", "(?:un|1) bras|(?:one|single).?arm"),
            PULL to words("عوامة|بول", "pull|buoy|bras(?!s)"),
            EXHALE to words("زفير", "expir|souffl|exhal"),
            BREATHE_3 to words("نفس كل 3", "respir.*3|breath.*3|3 temps|bilat"),
            LONG to words("نقص الضربات|زلق", "swolf|amplitude|gliss|glide|dps"),
        )
        private val strokes = listOf(
            MEDLEY to words("متنوع", "4 ?n(?![b-z])|4 nages|quatre nages|medley"),
            FLY to words("فراش|دلفين", "pap(?:illon)?(?![a-z])|butterfly|fly(?![a-z])|dauphin|dolphin"),
            BREAST to breast,
            BACK to back,
            DESCEND to words("كل مرة أسرع", "descend|d[ée]gressif"),
        )
        private val fast = words("سرعة|قوي|السباق", "sprint|vite|rapide|fast|hard|max")
        private val pace = words("وتيرة|عتبة", "css|seuil|threshold")
        private val easy = words("ساهل", "souple|easy|relax")

        /** The name tells the exercise; the zone only decides for plain swimming. */
        fun of(set: SwimSet): Move {
            val name = set.label
            fun Regex.fits() = containsMatchIn(name)
            fun List<Pair<Move, Regex>>.first() = firstOrNull { it.second.fits() }?.first
            return drills.first()
                ?: (if (sixThreeSix.fits()) if (back.fits()) BACK_636 else SWITCH else null)
                ?: afterSix.first()
                ?: (if (legs.fits()) if (side.fits()) SIDE_KICK else if (back.fits()) BACK_KICK else BOARD_KICK else null)
                ?: rest.first()
                ?: when {
                    back.fits() && breast.fits() -> BACK_BREAST
                    back.fits() && free.fits() -> BACK_FREE
                    breast.fits() && free.fits() -> BREAST_FREE
                    else -> strokes.first()
                }
                ?: when {
                    rising.fits() -> if (set.zone == Zone.ENDURANCE) DESCEND else BUILD
                    set.zone == Zone.SPRINT || set.zone == Zone.HARD || fast.fits() -> FAST
                    set.zone == Zone.THRESHOLD || pace.fits() -> PACE
                    set.zone == Zone.ENDURANCE -> STEADY
                    easy.fits() -> COOL_DOWN
                    else -> FREE
                }
        }
    }
}

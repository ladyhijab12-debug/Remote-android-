package com.remote.swim.phone

import android.content.Intent
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.remote.swim.core.Lesson
import com.remote.swim.core.MonthPlan
import com.remote.swim.core.Move
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimSet
import com.remote.swim.core.Workout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.Duration
import java.util.Locale

/** The page that explains a session like a video. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w400dp-h1100dp-xhdpi")
class SessionScreenTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun SessionActivity.text(id: Int) = findViewById<TextView>(id).text.toString()
    private fun SessionActivity.tap(id: Int) = findViewById<View>(id).performClick()
    private fun open(intent: Intent) = Robolectric.buildActivity(SessionActivity::class.java, intent).setup().get()

    private val workout = Workout("Séance du jeudi", "", listOf(
        SwimSet("crawl rappel technique", 1, 400, 30), SwimSet("battements de jambes sur le dos", 4, 50, 10), SwimSet("dos normale", 20, 50, 15),
    ))

    @Test fun theExplanationPlaysLineByLine() {
        val a = open(SessionActivity.intent(app, workout))
        val scenes = Lesson.of(workout, 25)
        val lesson = a.findViewById<LessonView>(R.id.lesson)
        assertFalse("nothing starts by itself", lesson.playing)
        assertEquals(scenes[0].lines[0], a.text(R.id.caption))
        a.shoot("session-start")

        a.tap(R.id.play)
        assertTrue(lesson.playing)
        for ((n, scene) in scenes.withIndex()) for (line in scene.lines) {
            assertEquals(line, a.text(R.id.caption))
            assertEquals(scene.title, a.text(R.id.step))
            assertEquals(n, lesson.scene)
            pass(Lesson.readMs(line) + 10)
        }
        assertFalse("it stops at the end", lesson.playing)
        assertEquals("and is ready for another time", 0, lesson.scene)
    }

    @Test fun theSwimmerMovesOnlyWhileItPlays() {
        val a = open(SessionActivity.intent(app, workout))
        val lesson = a.findViewById<LessonView>(R.id.lesson)
        val still = lesson.time
        pass(500)
        assertEquals(still, lesson.time, 0.0)
        a.tap(R.id.lesson)
        repeat(10) { pass(50); lesson.shoot("session-frame") }
        assertTrue("${lesson.time}", lesson.time in 0.3..1.5)
        a.tap(R.id.lesson)
        val line = a.text(R.id.caption)
        pass(30_000)
        assertEquals("a pause holds the line", line, a.text(R.id.caption))
    }

    @Test fun theListStaysWhereItIsWhileTheLinesChange() {
        RuntimeEnvironment.setQualifiers("+w360dp-h740dp")
        RuntimeEnvironment.setFontScale(1.3f)
        val a = open(SessionActivity.intent(app, MonthPlan.sessions(MonthPlan.Level.MEDIUM)[0]))
        val list = a.findViewById<View>(R.id.details)
        a.shoot("session-narrow")
        assertEquals("the word is not broken", 1, a.findViewById<TextView>(R.id.real).lineCount)
        val top = list.top
        a.tap(R.id.play)
        for (line in a.findViewById<LessonView>(R.id.lesson).scenes.flatMap { it.lines }) {
            idle()
            assertEquals(line, a.text(R.id.caption))
            assertEquals(line, top, list.top)
            pass(Lesson.readMs(line) + 10)
        }
    }

    @Test fun anExerciseOfTheListIsExplainedAtOnce() {
        val a = open(SessionActivity.intent(app, workout))
        val sets = a.findViewById<ViewGroup>(R.id.sets)
        assertEquals(3, sets.childCount)
        sets.getChildAt(1).performClick()
        val lesson = a.findViewById<LessonView>(R.id.lesson)
        assertTrue(lesson.playing)
        assertEquals(2, lesson.scene)
        assertEquals("4 × 50 م battements de jambes sur le dos", a.text(R.id.step))
        a.shoot("session-set")
        a.tap(R.id.next)
        assertEquals(3, lesson.scene)
        a.tap(R.id.previous)
        a.tap(R.id.previous)
        assertEquals(1, lesson.scene)
        a.tap(R.id.real)
        val video = shadowOf(a).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, video.action)
        assertEquals("https://www.youtube.com/watch?v=${Move.FREE.video}", video.dataString)
        assertFalse("it waits meanwhile", lesson.playing)
    }

    @Test fun theVoiceReadsTheLines() {
        ShadowTextToSpeech.addLanguageAvailability(Locale("ar"))
        val a = open(SessionActivity.intent(app, workout.copy(name = "3/16 عتبة")))
        val voice = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        voice.onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        val lines = Lesson.of(workout.copy(name = "3/16 عتبة"), 25).flatMap { it.lines }.map(Lesson::speech)
        a.tap(R.id.play)
        pass(20_000)
        assertEquals("the next line waits for the end of the last one", lines, voice.spokenTextList.take(lines.size))
        a.tap(R.id.play)
        a.tap(R.id.sound)
        assertFalse(Store(app).voice)
        val said = voice.spokenTextList.size
        pass(20_000)
        assertEquals("quiet", said, voice.spokenTextList.size)
    }

    @Test fun withoutAnArabicVoiceTheLinesAreShownAndThePageTellsIt() {
        val controller = Robolectric.buildActivity(SessionActivity::class.java, SessionActivity.intent(app, workout)).setup()
        val a = controller.get()
        assertEquals("not before it is known", View.GONE, a.findViewById<View>(R.id.noVoice).visibility)
        repeat(2) {
            shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
            idle()
        }
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.noVoice).visibility)
        a.shoot("session-no-voice")
        a.tap(R.id.play)
        pass(Lesson.readMs(a.text(R.id.caption)) + 10)
        assertEquals(Lesson.of(workout, 25)[1].lines[0], a.text(R.id.caption))

        a.tap(R.id.noVoice)
        assertEquals("com.android.settings.TTS_SETTINGS", shadowOf(a).nextStartedActivity.action)
        val old = ShadowTextToSpeech.getLastTextToSpeechInstance()
        controller.pause().stop()
        ShadowTextToSpeech.addLanguageAvailability(Locale("ar"))
        controller.restart().start().resume()
        assertNotSame("it looks for the voice again", old, ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        assertEquals("back with a voice", View.GONE, a.findViewById<View>(R.id.noVoice).visibility)
        a.tap(R.id.play)
        assertEquals(1, shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.size)
    }

    @Test fun aSessionOfTheMonthIsTickedOffHere() {
        Store(app).startMonth(MonthPlan.Level.MEDIUM)
        val session = Store(app).month!!.sessions[2]
        val a = open(SessionActivity.intent(app, session))
        assertEquals("3/16 عتبة", a.text(R.id.title))
        assertEquals(View.GONE, a.findViewById<View>(R.id.edit).visibility)
        a.shoot("session-month")
        a.tap(R.id.done)
        assertTrue(a.isFinishing)
        assertEquals(setOf(3), Store(app).month!!.marked.keys)
        open(SessionActivity.intent(app, session)).tap(R.id.done)
        assertEquals("and back", emptySet<Int>(), Store(app).month!!.marked.keys)
    }

    @Test fun anOwnWorkoutCanBeEditedFromHere() {
        Store(app).plan = SwimPlan(25, 0, listOf(workout))
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        main.findViewById<View>(R.id.workouts).findViewById<View>(R.id.watch).performClick()
        val a = open(shadowOf(main).nextStartedActivity)
        assertEquals("Séance du jeudi", a.text(R.id.title))
        assertEquals(View.GONE, a.findViewById<View>(R.id.done).visibility)
        a.tap(R.id.edit)
        assertEquals(0, shadowOf(a).nextStartedActivity.getIntExtra(EditActivity.EXTRA_INDEX, -1))
    }

    @Test fun turningThePhoneFillsTheScreenAndGoesOn() {
        val controller = Robolectric.buildActivity(SessionActivity::class.java, SessionActivity.intent(app, workout)).setup()
        controller.get().findViewById<ViewGroup>(R.id.sets).getChildAt(2).performClick()
        RuntimeEnvironment.setQualifiers("+w800dp-h360dp-land")
        controller.recreate()
        val a = controller.get()
        val lesson = a.findViewById<LessonView>(R.id.lesson)
        assertEquals(1600, lesson.width)
        assertTrue("nearly the whole height: ${lesson.height}", lesson.height > 650)
        assertEquals(3, lesson.scene)
        assertTrue(lesson.playing)
        pass(1500)
        a.shoot("session-land")
        assertEquals("only the picture and the text", View.GONE, a.findViewById<View>(R.id.previous).let { (it.parent as View).visibility })
        controller.pause()
        assertFalse("it does not talk on in the pocket", lesson.playing)
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.previous).let { (it.parent as View).visibility })
        a.shoot("session-land-paused")
    }

    @Test fun aDrillHasItsOwnVideo() {
        val drills = Robolectric.buildActivity(DrillsActivity::class.java).setup().get()
        drills.findViewById<View>(R.id.watch).performClick()
        val a = open(shadowOf(drills).nextStartedActivity)
        assertEquals("ركل على الجنب", a.text(R.id.title))
        assertEquals(Move.SIDE_KICK.how, a.text(R.id.caption))
        assertEquals(0, a.findViewById<ViewGroup>(R.id.sets).childCount)
        assertTrue("the whole text at once", a.text(R.id.about).contains(Move.SIDE_KICK.feel))
        a.shoot("session-drill")
    }
}

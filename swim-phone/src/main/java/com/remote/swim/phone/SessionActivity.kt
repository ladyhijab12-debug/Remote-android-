package com.remote.swim.phone

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.remote.swim.core.Lesson
import com.remote.swim.core.Move
import com.remote.swim.core.SwimSet
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
import com.remote.swim.core.Zone
import com.remote.swim.phone.databinding.ActivitySessionBinding
import com.remote.swim.phone.databinding.RowLineBinding
import org.json.JSONObject

/**
 * Explains a session like a video: a swimmer shows every exercise, and what to do is written and read out.
 * A session of the running month is ticked off here, and the user's own workout can be changed from here.
 */
class SessionActivity : AppCompatActivity() {
    private lateinit var ui: ActivitySessionBinding
    private lateinit var store: Store
    private lateinit var voice: Voice
    private val rows = mutableListOf<RowLineBinding>()
    private val onItsSide by lazy { resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
    private var hasVoice = false
    private var wasPlaying = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivitySessionBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)
        volumeControlStream = AudioManager.STREAM_MUSIC
        if (onItsSide) fillScreen()

        val workout = intent.getStringExtra(EXTRA_WORKOUT)?.let { Workout.fromJson(JSONObject(it)) }
        val lesson = ui.lesson
        if (workout != null) {
            lesson.scenes = Lesson.of(workout, store.plan.pool, store.plan.cssSec)
            show(workout)
        } else {
            val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
            lesson.scenes = Lesson.of(Move.valueOf(intent.getStringExtra(EXTRA_MOVE)!!), name)
            ui.details.title.text = name
            ui.details.about.text = lesson.scenes.single().lines.joinToString("\n")
        }
        ui.details.title.paintTitle()

        lesson.setOnClickListener { toggle() }
        with(ui.controls) {
            play.setOnClickListener { toggle() }
            next.setOnClickListener { lesson.go(lesson.scene + 1) }
            previous.setOnClickListener { lesson.go(lesson.scene - 1) }
            real.setOnClickListener { openVideo() }
            sound.setOnClickListener {
                store.voice = !store.voice
                applyVoice()
            }
        }
        ui.noVoice.setOnClickListener { open(Intent("com.android.settings.TTS_SETTINGS")) }
        findVoice()
        applyVoice()
        lesson.onChange = ::render
        lesson.go(savedInstanceState?.getInt(STATE_SCENE) ?: 0)
        if (savedInstanceState?.getBoolean(STATE_PLAYING) == true) lesson.play()
        if (!onItsSide) ui.caption.post(::makeRoom)
    }

    /** The user may come back from the settings with a new voice. */
    override fun onRestart() {
        super.onRestart()
        if (hasVoice) return
        voice.close()
        findVoice()
    }

    override fun onResume() {
        super.onResume()
        applyScreenOn(store)
    }

    override fun onPause() {
        wasPlaying = ui.lesson.playing && isChangingConfigurations
        ui.lesson.pause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SCENE, ui.lesson.scene)
        outState.putBoolean(STATE_PLAYING, wasPlaying)
    }

    override fun onDestroy() {
        voice.close()
        super.onDestroy()
    }

    /** On its side the phone shows only the picture, with the text over it. */
    private fun fillScreen() = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
        ui.controls.root.setBackgroundColor(0xB3081521.toInt())
    }

    /** The text gets the room that the longest line needs, so that the list below it stays where it is. */
    private fun makeRoom() {
        val wide = View.MeasureSpec.makeMeasureSpec(ui.caption.width, View.MeasureSpec.EXACTLY)
        ui.caption.minHeight = ui.lesson.scenes.flatMap { it.lines }.maxOf { line ->
            ui.caption.text = line
            ui.caption.measure(wide, View.MeasureSpec.UNSPECIFIED)
            ui.caption.measuredHeight
        }
        render()
    }

    private fun toggle() = if (ui.lesson.playing) ui.lesson.pause() else ui.lesson.play()

    private fun findVoice() {
        voice = Voice(this) { found ->
            hasVoice = found
            ui.noVoice.visibility = if (found) View.GONE else View.VISIBLE
            applyVoice()
        }
    }

    private fun applyVoice() {
        ui.lesson.voice = voice.takeIf { hasVoice && store.voice }
        ui.controls.sound.visibility = if (hasVoice) View.VISIBLE else View.INVISIBLE
        ui.controls.sound.setImageResource(if (store.voice) R.drawable.ic_sound else R.drawable.ic_sound_off)
        ui.controls.sound.contentDescription = if (store.voice) "سكت الصوت" else "شعل الصوت"
    }

    private fun render() {
        val lesson = ui.lesson
        val scene = lesson.scenes[lesson.scene]
        ui.step.text = scene.title
        ui.caption.text = lesson.caption
        with(ui.controls) {
            root.visibility = if (onItsSide && lesson.playing) View.GONE else View.VISIBLE
            play.setImageResource(if (lesson.playing) R.drawable.ic_pause else R.drawable.ic_play)
            play.contentDescription = if (lesson.playing) "وقف" else "شغل"
            previous.isEnabled = lesson.scene > 0
            next.isEnabled = lesson.scene < lesson.scenes.lastIndex
        }
        rows.forEachIndexed { i, row -> row.root.setBackgroundResource(if (i == scene.set) R.drawable.bg_card else 0) }
    }

    private fun show(workout: Workout) = with(ui.details) {
        val pool = store.plan.pool
        title.text = workout.name
        about.text = listOf("${workout.totalDistance(pool)} م", "تقريبا ${Lesson.minutes(workout, store.plan.cssSec)} د", workout.focus)
            .filter { it.isNotBlank() }.joinToString(" · ")
        workout.sets.forEachIndexed { i, set ->
            rows += RowLineBinding.inflate(layoutInflater, sets, true).apply {
                mark.paintMark(Tone.of(set.zone), "${i + 1}")
                name.text = "${set.reps} × ${set.distance} م ${set.label}"
                about.text = about(set)
                root.setOnClickListener {
                    ui.lesson.go(i + 1)
                    ui.lesson.play()
                }
            }
        }

        val month = store.month
        val number = month?.sessions.orEmpty().indexOf(workout) + 1
        if (month != null && number > 0 && number !in month.swum(store.results())) {
            val marked = number in month.marked
            done.visibility = View.VISIBLE
            done.text = if (marked) "مازال ما درتهاش" else "درتها"
            if (!marked) done.paint(Tone.ENDURANCE)
            done.setOnClickListener {
                store.month = month.copy(marked = if (marked) month.marked - number else month.marked + (number to now()))
                store.sendPlan {}
                finish()
            }
        }
        val index = intent.getIntExtra(EXTRA_INDEX, -1)
        edit.visibility = if (index >= 0) View.VISIBLE else View.GONE
        edit.setOnClickListener {
            startActivity(Intent(this@SessionActivity, EditActivity::class.java).putExtra(EditActivity.EXTRA_INDEX, index))
            finish()
        }
    }

    /** What the swimmer sees next to the exercise; one that is not written in Arabic gets its name too. */
    private fun about(set: SwimSet) = listOfNotNull(
        Move.of(set).title.takeIf { set.label.none { it in 'ء'..'ي' } },
        set.zone.title.takeIf { set.zone != Zone.EASY },
        if (set.restSec > 0) "راحة ${set.restSec} ث" else "بلا راحة",
    ).joinToString(" · ")

    private fun openVideo() {
        ui.lesson.pause()
        open(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${ui.lesson.scenes[ui.lesson.scene].move.video}")))
    }

    private fun open(intent: Intent) = try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "ما لقيتش التطبيق اللي كيحل هادشي", Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val EXTRA_WORKOUT = "workout"
        private const val EXTRA_INDEX = "index"
        private const val EXTRA_MOVE = "move"
        private const val EXTRA_NAME = "name"
        private const val STATE_SCENE = "scene"
        private const val STATE_PLAYING = "playing"

        /** [index] is given for one of the user's own workouts. */
        fun intent(context: Context, workout: Workout, index: Int = -1): Intent = Intent(context, SessionActivity::class.java)
            .putExtra(EXTRA_WORKOUT, workout.toJson().toString()).putExtra(EXTRA_INDEX, index)

        /** A single exercise. */
        fun intent(context: Context, move: Move, name: String): Intent = Intent(context, SessionActivity::class.java)
            .putExtra(EXTRA_MOVE, move.name).putExtra(EXTRA_NAME, name)
    }
}

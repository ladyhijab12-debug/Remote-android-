package com.remote.swim.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.remote.swim.core.Lesson
import com.remote.swim.core.Scene

/** Plays an explanation like a video: the swimmer moves while the lines follow each other, spoken or only shown. */
class LessonView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val painter = SwimmerPainter()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val triangle = Path()
    private val below = resources.getDimension(R.dimen.lesson_text)
    private val clock = Handler(Looper.getMainLooper())
    private var lastFrame = 0L
    private var turn = 0

    var scenes: List<Scene> = emptyList()
        set(value) {
            field = value
            go(0)
        }

    /** Without one every line stays as long as it takes to read. */
    var voice: Voice? = null
        set(value) {
            if (value === field) return
            field?.stop()
            field = value
            if (playing) read()
        }

    /** Called when another line comes, and when it starts or stops. */
    var onChange: () -> Unit = {}

    var playing = false
        private set
    var scene = 0
        private set
    private var line = 0

    /** Seconds that the swimmer has been moving in this scene. */
    var time = 0.0
        private set

    val caption: String get() = scenes[scene].lines[line]

    fun play() {
        playing = true
        lastFrame = SystemClock.uptimeMillis()
        read()
    }

    fun pause() {
        if (!playing) return
        playing = false
        read()
    }

    /** Another exercise; it goes on playing or stays still. */
    fun go(to: Int) {
        scene = to.coerceIn(scenes.indices)
        line = 0
        time = 0.0
        read()
    }

    private fun forward() {
        when {
            line < scenes[scene].lines.lastIndex -> {
                line++
                read()
            }
            scene < scenes.lastIndex -> go(scene + 1)
            else -> {
                playing = false
                go(0)
            }
        }
    }

    private fun read() {
        clock.removeCallbacksAndMessages(null)
        voice?.stop()
        keepScreenOn = playing
        invalidate()
        onChange()
        if (!playing) return
        val now = ++turn
        fun next(after: Long) {
            clock.removeCallbacksAndMessages(null)
            clock.postDelayed(::forward, after)
        }
        val time = Lesson.readMs(caption)
        val voice = voice ?: return next(time)
        // A voice that never answers must not hold the lesson up.
        next(3 * time)
        voice.say(Lesson.speech(caption)) { said -> if (playing && now == turn) next(if (said) PAUSE else time) }
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val full = MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY
        setMeasuredDimension(width, if (full) MeasureSpec.getSize(heightSpec) else width * 10 / 16)
    }

    override fun onDraw(canvas: Canvas) {
        if (scenes.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        if (playing) time += (now - lastFrame).coerceIn(0, 100) / 1000.0
        lastFrame = now
        painter.draw(canvas, width.toFloat(), height.toFloat(), scenes[scene].move, time, below)
        progress(canvas)
        if (playing) postInvalidateOnAnimation() else button(canvas)
    }

    /** One bar for each scene, from the left as in every player. */
    private fun progress(canvas: Canvas) {
        val dp = resources.displayMetrics.density
        val gap = 3 * dp
        val bar = (width - gap * (scenes.size + 1)) / scenes.size
        for (i in scenes.indices) {
            val left = gap + i * (bar + gap)
            val part = when {
                i < scene -> 1f
                i > scene || (!playing && scene == 0 && line == 0) -> 0f
                else -> (line + 1f) / scenes[i].lines.size
            }
            for ((share, color) in listOf(1f to 0x59FFFFFF, part to 0xFFFFD43B.toInt())) {
                paint.color = color
                canvas.drawRoundRect(left, height - 7 * dp, left + bar * share, height - 3 * dp, 2 * dp, 2 * dp, paint)
            }
        }
    }

    private fun button(canvas: Canvas) {
        val (x, y) = width / 2f to (height - below) / 2
        val r = 34 * resources.displayMetrics.density
        paint.color = 0xCC081521.toInt()
        canvas.drawCircle(x, y, r, paint)
        paint.color = 0xFFFFFFFF.toInt()
        triangle.rewind()
        triangle.moveTo(x - r * 0.3f, y - r * 0.45f)
        triangle.lineTo(x + r * 0.5f, y)
        triangle.lineTo(x - r * 0.3f, y + r * 0.45f)
        triangle.close()
        canvas.drawPath(triangle, paint)
    }

    override fun onDetachedFromWindow() {
        pause()
        super.onDetachedFromWindow()
    }

    private companion object {
        /** Between two spoken lines. */
        const val PAUSE = 500L
    }
}

package com.remote.swim.phone

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.remote.swim.core.Body
import com.remote.swim.core.Frame
import com.remote.swim.core.Move
import com.remote.swim.core.Swimmer
import com.remote.swim.core.Vec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws an exercise at one moment: a pool seen from the side, half over and half under the water, and the swimmer who
 * goes to the left. One sleeve is yellow and the other one white, so that the arms can be told apart.
 */
class SwimmerPainter {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val path = Path()
    private var width = 0f
    private var height = 0f

    /** Pixels for one metre. */
    private var metre = 0f
    private var shoulderX = 0f
    private var surface = 0f

    /** [below] is the part at the bottom that is needed for something else: the swimmer stays above it. */
    fun draw(canvas: Canvas, width: Float, height: Float, move: Move, t: Double, below: Float = 0f) {
        this.width = width
        this.height = height
        metre = minOf(width / 2.6f, (height - below) * 0.615f)
        shoulderX = width / 2 - metre * 0.351f
        surface = (height - below) * 0.47f
        val frame = Swimmer.frame(move, t)
        pool(canvas, frame.way)
        swimmer(canvas, frame, move)
        water(canvas, frame, move, t)
        signs(canvas, frame, move, t)
    }

    // The camera stands a little in front of the swimmer and a little above the water.
    private fun depth(v: Vec) = v.x * SIN_SIDE + v.z * COS_SIDE
    private fun x(v: Vec) = shoulderX - ((v.x * COS_SIDE - v.z * SIN_SIDE) * metre).toFloat()
    private fun y(v: Vec) = surface - ((v.y * COS_UP - depth(v) * SIN_UP) * metre).toFloat()
    private fun px(metres: Double) = (metres * metre).toFloat()

    /** From one colour at the top to another one at the bottom. A gradient is as clear as the last colour was, so that goes first. */
    private fun shade(top: Float, bottom: Float, from: Int, to: Int) {
        fill.color = Color.BLACK
        fill.shader = LinearGradient(0f, top, 0f, bottom, from, to, Shader.TileMode.CLAMP)
    }

    // ---- The pool ----

    private fun pool(canvas: Canvas, way: Double) {
        val back = surface - px(1.2 * SIN_UP)
        shade(0f, back, 0xFFE9F7FB.toInt(), 0xFFB9E3F0.toInt())
        canvas.drawRect(0f, 0f, width, back, fill)
        shade(surface, height, 0xFF2FA9DB.toInt(), 0xFF0A4F86.toInt())
        canvas.drawRect(0f, back, width, height, fill)
        fill.shader = null

        // Tiles on the wall and the black line on the floor go by.
        line.pathEffect = null
        line.strokeWidth = width * 0.0022f
        line.color = 0x26FFFFFF
        val tile = 0.32f * metre
        val shift = ((way * COS_SIDE * metre) % tile).toFloat()
        var at = shift - tile
        while (at < width) {
            canvas.drawLine(at, surface, at, height, line)
            at += tile
        }
        at = surface + tile * 0.8f
        while (at < height * 0.88f) {
            canvas.drawLine(0f, at, width, at, line)
            at += tile
        }
        fill.color = 0x66062B4A
        canvas.drawRect(0f, height * 0.93f, width, height * 0.97f, fill)

        // The surface up to the far side, with a lane rope.
        fill.color = 0xFF63C4E6.toInt()
        canvas.drawRect(0f, back, width, surface, fill)
        val rope = surface - px(0.85 * SIN_UP)
        val float = 0.13f * metre
        val first = floor(way * COS_SIDE * metre / float).toInt()
        val rest = ((way * COS_SIDE * metre) % float).toFloat()
        val r = px(0.017)
        for (i in -1..(width / float).toInt() + 1) {
            fill.color = if ((i - first).mod(4) < 2) 0xFFE8513A.toInt() else 0xFFFFFFFF.toInt()
            canvas.drawRoundRect(i * float + rest, rope - r, i * float + rest + float * 0.86f, rope + r, r, r, fill)
        }
    }

    /** What is under water gets its colour; on top come the waves, the splashes and the bubbles. */
    private fun water(canvas: Canvas, frame: Frame, move: Move, t: Double) {
        fun wave(x: Float) = surface + px(0.012) * (sin(x / metre * 5 + frame.way * 4.5) + 0.6 * sin(x / metre * 11 - t * 2.3)).toFloat()
        path.rewind()
        path.moveTo(0f, height)
        val step = width / 60
        for (i in 0..60) path.lineTo(i * step, wave(i * step))
        path.lineTo(width, height)
        path.close()
        shade(surface, height, 0x3D55C3EA, 0x660A4F86)
        canvas.drawPath(path, fill)
        fill.shader = null
        path.rewind()
        path.moveTo(0f, wave(0f))
        for (i in 1..60) path.lineTo(i * step, wave(i * step))
        line.color = 0xCCFFFFFF.toInt()
        line.strokeWidth = width * 0.004f
        canvas.drawPath(path, line)

        val body = frame.body
        val hands = if (move == Move.BOARD_KICK) emptyList() else body.arms.map { it.last() }.filter { it.x > 0.35 }
        val feet = body.legs.map { it.last() }
        for ((n, tip) in (hands + feet).withIndex()) {
            val near = exp(-(tip.y / 0.045) * (tip.y / 0.045))
            if (near < 0.1) continue
            fill.color = ((near * 210).toInt() shl 24) or 0xFFFFFF
            for (k in 0 until 7) {
                val age = (t * 2.1 + k / 7.0 + n * 0.37) % 1
                val x = x(tip) + px((k - 3) * 0.035 + age * 0.10)
                val y = surface - px(near * 0.13 * 4 * age * (1 - age) * (0.6 + (k % 3) * 0.3))
                canvas.drawCircle(x, y, px(0.011 * (1.2 - age)), fill)
            }
        }
        if (body.face.y < -0.5) {
            val strong = move == Move.EXHALE
            val mouth = body.head + body.face * 0.12
            for (k in 0 until if (strong) 16 else 7) {
                val age = (t * 0.75 + k / (if (strong) 16.0 else 7.0)) % 1
                val x = x(mouth) + px(age * 0.55 + 0.02 * sin(k * 2.4 + t * 5))
                val bottom = y(mouth)
                val y = bottom - (bottom - surface - px(0.01)) * (age * age).toFloat() + px(0.018 * sin(k * 5.1))
                fill.color = 0xB3E6F8FF.toInt()
                canvas.drawCircle(x, y, px((if (strong) 0.020 else 0.011) * (0.5 + (k % 4) * 0.25)), fill)
            }
        }
    }

    // ---- The swimmer ----

    /** One piece of the body: round at both ends, and each end with its own size. */
    private fun piece(a: Vec, ra: Double, b: Vec, rb: Double, more: Float = 0f) {
        val (ax, ay) = x(a) to y(a)
        val (bx, by) = x(b) to y(b)
        val (r, s) = px(ra) + more to px(rb) + more
        path.addCircle(ax, ay, r, Path.Direction.CW)
        path.addCircle(bx, by, s, Path.Direction.CW)
        val d = hypot(bx - ax, by - ay)
        if (d <= abs(r - s)) return
        val along = atan2(by - ay, bx - ax)
        val open = acos((r - s) / d)
        path.moveTo(ax + r * cos(along + open), ay + r * sin(along + open))
        path.lineTo(ax + r * cos(along - open), ay + r * sin(along - open))
        path.lineTo(bx + s * cos(along - open), by + s * sin(along - open))
        path.lineTo(bx + s * cos(along + open), by + s * sin(along + open))
        path.close()
    }

    private class Piece(val a: Vec, val ra: Double, val b: Vec, val rb: Double, val color: Int)

    /** Pieces that belong together have one dark edge round them all. */
    private fun Canvas.pieces(vararg pieces: Piece) {
        path.rewind()
        for (p in pieces) piece(p.a, p.ra, p.b, p.rb, width * 0.0035f)
        fill.color = 0x99081521.toInt()
        drawPath(path, fill)
        for (p in pieces) {
            path.rewind()
            piece(p.a, p.ra, p.b, p.rb)
            fill.color = p.color
            drawPath(path, fill)
        }
    }

    private fun swimmer(canvas: Canvas, frame: Frame, move: Move) {
        val body = frame.body
        fun arm(side: Int) {
            val (shoulder, elbow, wrist, tips) = body.arms[side]
            val sleeve = if (side == 0) NEAR_SLEEVE else FAR_SLEEVE
            val fist = wrist + (tips - wrist) * 0.36
            val hand = if (move == Move.FIST) Piece(wrist, 0.034, fist, 0.044, SKIN) else Piece(wrist, 0.030, tips, 0.017, SKIN)
            canvas.pieces(hand, Piece(shoulder, 0.060, elbow, 0.045, sleeve), Piece(elbow, 0.045, wrist, 0.032, sleeve))
        }
        fun leg(side: Int, suit: Int): Array<Piece> {
            val (hip, knee, ankle, toes) = body.legs[side]
            return arrayOf(Piece(ankle, 0.034, toes, 0.015, SKIN), Piece(hip, 0.088, knee, 0.058, suit), Piece(knee, 0.056, ankle, 0.036, suit))
        }
        fun trunk(): Array<Piece> {
            val (near, far) = body.arms[0][0] to body.arms[1][0]
            val (hip, farHip) = body.legs[0][0] to body.legs[1][0]
            val chest = (near + far) * 0.5
            val hips = (hip + farHip) * 0.5
            return arrayOf(
                Piece(chest, 0.055, body.head, 0.055, SUIT), Piece(far, 0.066, farHip, 0.080, SUIT), Piece(near, 0.066, far, 0.066, SUIT),
                Piece(chest + (hips - chest) * 0.18, 0.118, hips, 0.100, SUIT), Piece(near, 0.066, hip, 0.080, SUIT),
            )
        }
        // The far side first. When the body lies on its side, the upper limbs may cover the others.
        val nearArmFirst = depth(body.arms[0][1]) < depth(body.arms[1][1])
        val nearLegFirst = depth(body.legs[0][1]) < depth(body.legs[1][1])
        arm(if (nearArmFirst) 0 else 1)
        canvas.pieces(*leg(if (nearLegFirst) 0 else 1, FAR_LEG))
        if (move == Move.PULL) buoy(canvas, body)
        canvas.pieces(*leg(if (nearLegFirst) 1 else 0, SUIT), *trunk())
        if (move == Move.BOARD_KICK) board(canvas, body)
        head(canvas, body)
        if (move == Move.BACK_CUP) cup(canvas, body)
        arm(if (nearArmFirst) 1 else 0)
    }

    private fun head(canvas: Canvas, body: Body) {
        val r = 0.108
        val look = body.face
        // Where the top of the head is, and the side of it.
        val flat = sqrt(look.y * look.y + look.z * look.z)
        val top = Vec(flat, -look.x * look.y / flat, -look.x * look.z / flat)
        val side = Vec(top.y * look.z - top.z * look.y, top.z * look.x - top.x * look.z, top.x * look.y - top.y * look.x)
        fun at(up: Double, right: Double) = (look * (cos(up) * cos(right)) + top * (sin(up) * cos(right)) + side * sin(right)) * r
        canvas.pieces(Piece(body.head, r, body.head, r, CAP))

        // The face is a round part of the head; what is on the back of the head is not seen.
        val middle = (look * cos(0.25) - top * sin(0.25)).unit()
        val up = (top * cos(0.25) + look * sin(0.25)).unit()
        path.rewind()
        for (i in 0 until 40) {
            val a = 2 * PI * i / 40
            val p = (middle * cos(1.12) + (up * cos(a) + side * sin(a)) * sin(1.12)) * r
            var (dx, dy) = x(body.head + p) - x(body.head) to y(body.head + p) - y(body.head)
            if (depth(p) < 0) (px(r) / hypot(dx, dy)).let { dx *= it; dy *= it }
            if (i == 0) path.moveTo(x(body.head) + dx, y(body.head) + dy) else path.lineTo(x(body.head) + dx, y(body.head) + dy)
        }
        path.close()
        fill.color = SKIN
        if (depth(middle) > -0.85) canvas.drawPath(path, fill)
        fun spot(up: Double, right: Double, size: Double, color: Int) {
            val p = at(up, right)
            if (depth(p) < 0.15 * r) return
            fill.color = color
            canvas.drawCircle(x(body.head + p), y(body.head + p), px(size), fill)
        }
        for (eye in listOf(-0.42, 0.42)) spot(0.28, eye, 0.030, GOGGLES)
        for (eye in listOf(-0.42, 0.42)) spot(0.30, eye, 0.014, 0xFF7FD8F0.toInt())
        spot(-0.55, 0.0, if (look.y > -0.6 && look.y < 0.6) 0.021 else 0.010, 0xFF8C3B34.toInt())
    }

    private fun board(canvas: Canvas, body: Body) {
        val hands = (body.arms[0][2] + body.arms[1][2]) * 0.5
        val y = hands.y - 0.03
        fun corner(x: Double, z: Double, down: Double = 0.0) = Vec(hands.x + x, y - down, z)
        fun shape(color: Int, vararg points: Vec) {
            path.rewind()
            points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p), y(p)) else path.lineTo(x(p), y(p)) }
            path.close()
            fill.color = color
            canvas.drawPath(path, fill)
        }
        val side = 0.15
        shape(0xFFD9601A.toInt(), corner(-0.10, side), corner(0.28, side), corner(0.38, side * 0.4), corner(0.38, side * 0.4, 0.06), corner(0.28, side, 0.06), corner(-0.10, side, 0.06))
        shape(0xFFFF9A47.toInt(), corner(-0.10, -side), corner(0.28, -side), corner(0.38, -side * 0.4), corner(0.38, side * 0.4), corner(0.28, side), corner(-0.10, side))
    }

    private fun buoy(canvas: Canvas, body: Body) {
        val at = body.legs.map { it[0] + (it[1] - it[0]) * 0.42 }.let { (it[0] + it[1]) * 0.5 }
        canvas.pieces(Piece(at + Vec(0.0, 0.085, 0.0), 0.070, at - Vec(0.0, 0.085, 0.0), 0.070, 0xFFFF6FA8.toInt()))
    }

    private fun cup(canvas: Canvas, body: Body) {
        val foot = body.head + Vec(0.055, 0.092, 0.0)
        val (x, bottom) = x(foot) to y(foot)
        val tall = px(0.16)
        fun part(from: Float, to: Float, color: Int) {
            fun half(up: Float) = px(0.040) + px(0.018) * up
            path.rewind()
            path.moveTo(x - half(from), bottom - tall * from)
            path.lineTo(x - half(to), bottom - tall * to)
            path.lineTo(x + half(to), bottom - tall * to)
            path.lineTo(x + half(from), bottom - tall * from)
            path.close()
            fill.color = color
            canvas.drawPath(path, fill)
        }
        part(0f, 1f, 0xE6FFFFFF.toInt())
        part(0.06f, 0.7f, 0xFF39B3E3.toInt())
    }

    // ---- Signs over the picture ----

    private fun signs(canvas: Canvas, frame: Frame, move: Move, t: Double) {
        val body = frame.body
        if (move == Move.SIDE_KICK) {
            // The line that the body has to keep.
            line.color = 0xFFFFE066.toInt()
            line.strokeWidth = width * 0.006f
            line.pathEffect = DashPathEffect(floatArrayOf(width * 0.022f, width * 0.02f), 0f)
            val (from, to) = body.arms[1].last() to (body.legs[0].last() + body.legs[1].last()) * 0.5
            canvas.drawLine(x(from) - px(0.12), y(from), x(to) + px(0.1), y(body.legs[1][0]), line)
            line.pathEffect = null
        }
        for (mark in frame.marks) {
            val pulse = 0.5 + 0.5 * sin(t * 7)
            line.color = 0xFFFFE066.toInt()
            line.strokeWidth = width * 0.007f
            canvas.drawCircle(x(mark), y(mark), px(0.075 + 0.02 * pulse), line)
        }

        // At the top: what to count on the right, the word of the moment in the middle, the clock or the speed on the left.
        val size = height * 0.082f
        val top = height * 0.115f
        if (frame.count > 0) {
            fill.color = INK
            canvas.drawCircle(width - top, top, height * 0.085f, fill)
            text.color = 0xFFFFD43B.toInt()
            text.textSize = size * 1.35f
            canvas.drawText("${frame.count}", width - top, top + size * 0.48f, text)
        }
        if (frame.cue.isNotEmpty()) {
            text.textSize = size
            val half = text.measureText(frame.cue) / 2 + size * 0.7f
            val round = size * 0.85f
            fill.color = INK
            canvas.drawRoundRect(width / 2 - half, top - round, width / 2 + half, top + round, round, round, fill)
            text.color = 0xFFFFFFFF.toInt()
            canvas.drawText(frame.cue, width / 2, top + size * 0.34f, text)
        }
        if (move == Move.PACE || move == Move.TEST) clock(canvas, top, t)
        if (frame.effort > 0) speed(canvas, top, frame.effort)
    }

    private fun clock(canvas: Canvas, top: Float, t: Double) {
        val r = height * 0.085f
        fill.color = INK
        canvas.drawCircle(top, top, r, fill)
        line.color = 0xFFFFFFFF.toInt()
        line.strokeWidth = r * 0.1f
        canvas.drawCircle(top, top, r * 0.8f, line)
        line.color = 0xFFFFD43B.toInt()
        val a = 2 * PI * (t / 15 % 1)
        canvas.drawLine(top, top, top + r * 0.62f * sin(a).toFloat(), top - r * 0.62f * cos(a).toFloat(), line)
    }

    private fun speed(canvas: Canvas, top: Float, effort: Double) {
        val bar = width * 0.022f
        for (i in 0 until 5) {
            val tall = height * (0.05f + 0.028f * i)
            fill.color = if (effort * 5 > i + 0.02) SPEED[i] else 0x55081521
            val left = top * 0.45f + i * bar * 1.55f
            canvas.drawRoundRect(RectF(left, top + height * 0.08f - tall, left + bar, top + height * 0.08f), bar / 3, bar / 3, fill)
        }
    }

    private companion object {
        val COS_SIDE = cos(28 * PI / 180)
        val SIN_SIDE = sin(28 * PI / 180)
        val COS_UP = cos(6 * PI / 180)
        val SIN_UP = sin(6 * PI / 180)
        const val SUIT = 0xFF25406B.toInt()
        const val FAR_LEG = 0xFF1B3054.toInt()
        const val NEAR_SLEEVE = 0xFFFFC531.toInt()
        const val FAR_SLEEVE = 0xFFF2F6F8.toInt()
        const val SKIN = 0xFFDFA77B.toInt()
        const val CAP = 0xFFFF5A3C.toInt()
        const val GOGGLES = 0xFF0E1A24.toInt()
        const val INK = 0xE6081521.toInt()
        val SPEED = intArrayOf(0xFF22C1A7.toInt(), 0xFF4FBF5B.toInt(), 0xFFFFD43B.toInt(), 0xFFFF9A3C.toInt(), 0xFFFF5A3C.toInt())
    }
}

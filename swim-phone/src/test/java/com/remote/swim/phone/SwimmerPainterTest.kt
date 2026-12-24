package com.remote.swim.phone

import android.graphics.Bitmap
import android.graphics.Canvas
import com.remote.swim.core.Move
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws every exercise; the pictures of one exercise are side by side in build/moves. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SwimmerPainterTest {
    private fun picture(move: Move, t: Double, painter: SwimmerPainter = SwimmerPainter()) =
        Bitmap.createBitmap(480, 300, Bitmap.Config.ARGB_8888).also { painter.draw(Canvas(it), 480f, 300f, move, t) }

    @Test fun everyExerciseIsDrawnAndMoves() {
        File("build/moves").mkdirs()
        val times = (System.getProperty("times") ?: "0.2,0.8,1.4,2.0,2.6,3.2,3.8,4.4").split(",").map(String::toDouble)
        for (move in Move.entries) {
            val pictures = times.map { picture(move, it) }
            assertFalse("$move moves", pictures[0].sameAs(pictures[1]))
            val sheet = Bitmap.createBitmap(480 * 4, 300 * ((times.size + 3) / 4), Bitmap.Config.ARGB_8888)
            pictures.forEachIndexed { i, p -> Canvas(sheet).drawBitmap(p, 480f * (i % 4), 300f * (i / 4), null) }
            File("build/moves/$move.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** One painter draws them all: what is left of the colours of one picture must not change the next one. */
    @Test fun thePicturesOfAVideoDoNotFlicker() {
        val painter = SwimmerPainter()
        for (move in Move.entries) for (t in listOf(0.3, 1.1, 1.9)) {
            assertTrue("$move at $t", picture(move, t, painter).sameAs(picture(move, t)))
        }
    }
}

package com.remote.swim.phone

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Reads lines out with the Arabic voice of the phone. [onReady] tells whether there is one. */
class Voice(context: Context, private val onReady: (Boolean) -> Unit) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var speech: TextToSpeech? = null
    private var turn = 0
    private var onEnd: (Boolean) -> Unit = {}

    init {
        start(null)
    }

    private fun start(engine: String?) {
        speech = TextToSpeech(app, { status -> main.post { check(engine, status == TextToSpeech.SUCCESS) } }, engine)
    }

    private fun check(engine: String?, started: Boolean) {
        val speech = speech ?: return
        if (started && speech.setLanguage(Locale("ar")) >= TextToSpeech.LANG_AVAILABLE) {
            speech.setSpeechRate(0.92f)
            speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String) = Unit
                override fun onDone(id: String) = ended(id, true)

                @Deprecated("Only for old versions of Android")
                override fun onError(id: String) = ended(id, false)
                override fun onError(id: String, code: Int) = ended(id, false)
            })
            return onReady(true)
        }
        speech.shutdown()
        // The phone's own engine may have no Arabic, but most phones have Google's as well.
        if (engine == null) start(GOOGLE) else onReady(false)
    }

    /** The engine calls from another thread. */
    private fun ended(id: String, said: Boolean) {
        main.post { if (id == "$turn") onEnd(said) }
    }

    /** [onEnd] gets false when the line could not be read. */
    fun say(line: String, onEnd: (Boolean) -> Unit) {
        this.onEnd = onEnd
        val id = "${++turn}"
        if (speech?.speak(line, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) ended(id, false)
    }

    fun stop() {
        turn++
        speech?.stop()
    }

    fun close() {
        speech?.shutdown()
        speech = null
    }

    private companion object {
        const val GOOGLE = "com.google.android.tts"
    }
}

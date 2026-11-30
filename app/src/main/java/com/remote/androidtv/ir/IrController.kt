package com.remote.androidtv.ir

import com.remote.androidtv.protocol.KeyAction
import com.remote.androidtv.protocol.RemoteKey
import com.remote.androidtv.protocol.TvApp
import com.remote.androidtv.protocol.TvController
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Controls a TV through the phone's IR blaster. [transmit] sends one signal (ConsumerIrManager.transmit
 * on a real phone) and blocks while it plays. Holding a button resends its code until it is released,
 * as a real remote does.
 */
class IrController(
    val profile: IrProfile,
    private val transmit: (frequency: Int, pattern: IntArray) -> Unit,
) : TvController {

    private val sender = Executors.newSingleThreadScheduledExecutor()
    private var held: ScheduledFuture<*>? = null
    private var toggle = false
    @Volatile private var closed = false

    /** IR is one-way: there is no link to lose, so the "connection" lasts until closed. */
    override val isConnected: Boolean get() = !closed

    override fun press(key: RemoteKey, action: KeyAction) {
        if (closed) return
        when (action) {
            KeyAction.CLICK -> { stopHold(); val s = next(key) ?: return; sender.execute { send(s) } }
            KeyAction.PRESS -> {
                stopHold()
                val s = next(key) ?: return
                // A frame lasts ~108 ms; sending back to back reads as a held button.
                held = sender.scheduleWithFixedDelay({ send(s) }, 0, 1, TimeUnit.MILLISECONDS)
            }
            KeyAction.RELEASE -> stopHold()
        }
    }

    /** IR remotes can't open apps by name. */
    override fun launch(app: TvApp) {}

    private fun next(key: RemoteKey): IrSignal? {
        toggle = !toggle
        return profile.signal(key, toggle)
    }

    private fun stopHold() {
        held?.cancel(false)
        held = null
    }

    private fun send(s: IrSignal) {
        runCatching { transmit(s.frequency, s.pattern) }
    }

    override fun close() {
        closed = true
        stopHold()
        sender.shutdown()
    }
}

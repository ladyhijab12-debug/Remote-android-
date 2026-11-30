package com.remote.androidtv.ir

/**
 * One infrared burst, ready for ConsumerIrManager.transmit: carrier [frequency] in Hz and
 * alternating on/off durations in microseconds, starting with "on".
 */
class IrSignal(val frequency: Int, val pattern: IntArray) {
    val durationMicros: Int get() = pattern.sum()
}

/** Encoders for the IR protocols used by common TV brands. */
object IrProtocol {

    /** NEC (LG and many others): 8-bit address, inverted address, command, inverted command, LSB first. */
    fun nec(address: Int, command: Int): IrSignal {
        val b = PulseBuilder()
        b.on(9000); b.off(4500)
        for (byte in intArrayOf(address, address.inv(), command, command.inv())) pulseDistance(b, byte, 560, 560, 1690)
        b.on(560)
        b.padTo(108_000)
        return IrSignal(38_000, b.build())
    }

    /** Samsung32: like NEC with a 4.5 ms leader and the address sent twice (not inverted). */
    fun samsung(address: Int, command: Int): IrSignal {
        val b = PulseBuilder()
        b.on(4500); b.off(4500)
        for (byte in intArrayOf(address, address, command, command.inv())) pulseDistance(b, byte, 560, 560, 1690)
        b.on(560)
        b.padTo(108_000)
        return IrSignal(38_000, b.build())
    }

    /**
     * Sony SIRC, 12-bit (7-bit command, 5-bit device) or 15-bit (8-bit device).
     * Sony TVs only react after the same frame arrives three times, so the frame is repeated.
     */
    fun sony(device: Int, command: Int, deviceBits: Int = 5): IrSignal {
        val b = PulseBuilder()
        repeat(3) {
            val start = b.total
            b.on(2400); b.off(600)
            for (i in 0 until 7) { b.on(if (command shr i and 1 == 1) 1200 else 600); b.off(600) }
            for (i in 0 until deviceBits) { b.on(if (device shr i and 1 == 1) 1200 else 600); b.off(600) }
            b.off(45_000 - (b.total - start))
        }
        return IrSignal(40_000, b.build())
    }

    /** Philips RC6 mode 0: 8-bit address and command, MSB first, with a toggle bit that flips on each new press. */
    fun rc6(address: Int, command: Int, toggle: Boolean): IrSignal {
        val t = 444
        val b = PulseBuilder()
        b.on(6 * t); b.off(2 * t)
        fun bit(one: Boolean, width: Int = t) = if (one) { b.on(width); b.off(width) } else { b.off(width); b.on(width) }
        bit(true)                                  // start bit
        repeat(3) { bit(false) }                   // mode 0
        bit(toggle, 2 * t)                         // trailer / toggle bit, double width
        for (i in 7 downTo 0) bit(address shr i and 1 == 1)
        for (i in 7 downTo 0) bit(command shr i and 1 == 1)
        b.off(6 * t)
        b.padTo(107_000)
        return IrSignal(36_000, b.build())
    }

    private fun pulseDistance(b: PulseBuilder, byte: Int, mark: Int, zero: Int, one: Int) {
        for (i in 0 until 8) { b.on(mark); b.off(if (byte shr i and 1 == 1) one else zero) }
    }

    /** Collects on/off periods, merging neighbours of the same level so the result strictly alternates. */
    private class PulseBuilder {
        private val levels = ArrayList<Boolean>()
        private val durations = ArrayList<Int>()
        var total = 0
            private set

        fun on(us: Int) = add(true, us)
        fun off(us: Int) = add(false, us)

        /** Extends the trailing silence so the whole frame lasts [frameUs]; keeps repeats evenly spaced. */
        fun padTo(frameUs: Int) { if (total < frameUs) off(frameUs - total) }

        private fun add(level: Boolean, us: Int) {
            if (us <= 0) return
            total += us
            if (levels.isNotEmpty() && levels.last() == level) durations[durations.size - 1] += us
            else { levels += level; durations += us }
        }

        fun build(): IntArray {
            check(levels.firstOrNull() == true) { "IR pattern must start with the carrier on" }
            return durations.toIntArray()
        }
    }
}

package com.remote.androidtv.ir

import com.remote.androidtv.protocol.RemoteKey
import com.remote.androidtv.protocol.RemoteKey.*

/**
 * IR code sets for TV brands, sent through the phone's IR blaster (Xiaomi, Redmi, POCO and other
 * phones with one). Codes come from the brands' standard remotes as published in public IR databases.
 * [signal] returns null for a button the brand's remote doesn't have.
 */
enum class IrProfile(val label: String) {

    SAMSUNG("Samsung") {
        private val codes = mapOf(
            POWER to 0x02, INPUT to 0x01, SETTINGS to 0x1A, MENU to 0x4B, HOME to 0x79, BACK to 0x58,
            UP to 0x60, DOWN to 0x61, LEFT to 0x65, RIGHT to 0x62, OK to 0x68,
            VOLUME_UP to 0x07, VOLUME_DOWN to 0x0B, MUTE to 0x0F, CHANNEL_UP to 0x12, CHANNEL_DOWN to 0x10,
            REWIND to 0x45, PLAY_PAUSE to 0x47, FAST_FORWARD to 0x48,
        )
        override fun signal(key: RemoteKey, toggle: Boolean) = codes[key]?.let { IrProtocol.samsung(0x07, it) }
    },

    LG("LG") {
        private val codes = mapOf(
            POWER to 0x08, INPUT to 0x0B, SETTINGS to 0x43, MENU to 0x45, HOME to 0x7C, BACK to 0x28,
            UP to 0x40, DOWN to 0x41, LEFT to 0x07, RIGHT to 0x06, OK to 0x44,
            VOLUME_UP to 0x02, VOLUME_DOWN to 0x03, MUTE to 0x09, CHANNEL_UP to 0x00, CHANNEL_DOWN to 0x01,
            REWIND to 0x8F, PLAY_PAUSE to 0xB0, FAST_FORWARD to 0x8E,
        )
        override fun signal(key: RemoteKey, toggle: Boolean) = codes[key]?.let { IrProtocol.nec(0x04, it) }
    },

    SONY("Sony") {
        // 12-bit codes on device 1; newer Bravia buttons use 15-bit codes on device 0x97.
        private val codes12 = mapOf(
            POWER to 21, INPUT to 37, HOME to 96, UP to 116, DOWN to 117, LEFT to 52, RIGHT to 51, OK to 101,
            VOLUME_UP to 18, VOLUME_DOWN to 19, MUTE to 20, CHANNEL_UP to 16, CHANNEL_DOWN to 17,
        )
        private val codes15 = mapOf(
            BACK to 0x23, MENU to 0x36, REWIND to 0x1B, PLAY_PAUSE to 0x1A, FAST_FORWARD to 0x1C,
        )
        override fun signal(key: RemoteKey, toggle: Boolean) =
            codes12[key]?.let { IrProtocol.sony(1, it) }
                ?: codes15[key]?.let { IrProtocol.sony(0x97, it, deviceBits = 8) }
    },

    PHILIPS("Philips") {
        private val codes = mapOf(
            POWER to 0x0C, INPUT to 0x38, MENU to 0x40, HOME to 0x54, BACK to 0x0A,
            UP to 0x58, DOWN to 0x59, LEFT to 0x5A, RIGHT to 0x5B, OK to 0x5C,
            VOLUME_UP to 0x10, VOLUME_DOWN to 0x11, MUTE to 0x0D, CHANNEL_UP to 0x4C, CHANNEL_DOWN to 0x4D,
            REWIND to 0x2B, PLAY_PAUSE to 0x2C, FAST_FORWARD to 0x28,
        )
        override fun signal(key: RemoteKey, toggle: Boolean) = codes[key]?.let { IrProtocol.rc6(0x00, it, toggle) }
    };

    /** [toggle] flips on every new button press (only RC6 uses it). */
    abstract fun signal(key: RemoteKey, toggle: Boolean): IrSignal?
}

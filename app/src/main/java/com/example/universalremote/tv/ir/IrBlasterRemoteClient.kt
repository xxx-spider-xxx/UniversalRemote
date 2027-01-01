package com.example.universalremote.tv.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.TvApp
import com.example.universalremote.tv.TvBrand
import com.example.universalremote.tv.TvCapabilities
import com.example.universalremote.tv.TvConnectionState
import com.example.universalremote.tv.TvRemoteClient
import com.example.universalremote.tv.TvRemoteListener

enum class IrProfile(val displayName: String) {
    SAMSUNG("Samsung IR"),
    LG("LG IR"),
    SONY("Sony IR"),
    ROKU("Roku IR")
}

internal data class IrSignal(val frequencyHz: Int, val patternMicros: IntArray) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IrSignal) return false
        return frequencyHz == other.frequencyHz && patternMicros.contentEquals(other.patternMicros)
    }

    override fun hashCode(): Int = 31 * frequencyHz + patternMicros.contentHashCode()
}

/**
 * Encodes standard NEC (38 kHz) infrared frames using LSB-first byte ordering.
 */
internal fun encodeNecFrame(address: Int, command: Int): IrSignal {
    val bytes =
        intArrayOf(
            address and 0xFF,
            (address.inv()) and 0xFF,
            command and 0xFF,
            (command.inv()) and 0xFF
        )
    return encodeNecRawBytes(bytes)
}

/**
 * Encodes Samsung-style NECx (32-bit, address repeated instead of inverted) at 38 kHz.
 */
internal fun encodeSamsungNecxFrame(address: Int, command: Int): IrSignal {
    val addr = address and 0xFF
    val bytes = intArrayOf(addr, addr, command and 0xFF, (command.inv()) and 0xFF)
    return encodeNecRawBytes(bytes, headerMarkUs = 4500, headerSpaceUs = 4500)
}

private fun encodeNecRawBytes(bytes: IntArray, headerMarkUs: Int = 9000, headerSpaceUs: Int = 4500): IrSignal {
    val pattern = ArrayList<Int>(2 + 32 * 2 + 2)
    pattern.add(headerMarkUs)
    pattern.add(headerSpaceUs)
    for (byte in bytes) {
        for (bit in 0 until 8) {
            pattern.add(560)
            pattern.add(if (((byte shr bit) and 1) == 1) 1690 else 560)
        }
    }
    pattern.add(560)
    pattern.add(40_000)
    return IrSignal(frequencyHz = 38_000, patternMicros = pattern.toIntArray())
}

/**
 * Encodes Sony SIRC 12-bit frames at 40 kHz (7-bit command + 5-bit address, LSB first).
 */
internal fun encodeSonySirc12(address: Int, command: Int): IrSignal {
    val pattern = ArrayList<Int>(2 + 12 * 2)
    pattern.add(2400)
    pattern.add(600)
    for (bit in 0 until 7) {
        pattern.add(if (((command shr bit) and 1) == 1) 1200 else 600)
        pattern.add(600)
    }
    for (bit in 0 until 5) {
        pattern.add(if (((address shr bit) and 1) == 1) 1200 else 600)
        pattern.add(600)
    }
    // Replace trailing gap with frame spacer
    pattern[pattern.lastIndex] = 20_000
    return IrSignal(frequencyHz = 40_000, patternMicros = pattern.toIntArray())
}

internal fun encodeIrKey(profile: IrProfile, key: RemoteKey): IrSignal? = when (profile) {
    IrProfile.SAMSUNG -> SAMSUNG_IR_COMMANDS[key]?.let { encodeSamsungNecxFrame(0x07, it) }
    IrProfile.LG -> LG_IR_COMMANDS[key]?.let { encodeNecFrame(0x04, it) }
    IrProfile.SONY -> SONY_IR_COMMANDS[key]?.let { encodeSonySirc12(0x01, it) }
    IrProfile.ROKU -> ROKU_IR_COMMANDS[key]?.let { encodeNecFrame(0xC7, it) }
}

private val SAMSUNG_IR_COMMANDS: Map<RemoteKey, Int> =
    mapOf(
        RemoteKey.POWER to 0x02,
        RemoteKey.MUTE to 0x0F,
        RemoteKey.UP to 0x60,
        RemoteKey.DOWN to 0x61,
        RemoteKey.LEFT to 0x65,
        RemoteKey.RIGHT to 0x62,
        RemoteKey.OK to 0x68,
        RemoteKey.BACK to 0x58,
        RemoteKey.HOME to 0x79,
        RemoteKey.VOLUME_UP to 0x07,
        RemoteKey.VOLUME_DOWN to 0x0B,
        RemoteKey.CHANNEL_UP to 0x12,
        RemoteKey.CHANNEL_DOWN to 0x10
    )

private val LG_IR_COMMANDS: Map<RemoteKey, Int> =
    mapOf(
        RemoteKey.POWER to 0x08,
        RemoteKey.MUTE to 0x09,
        RemoteKey.UP to 0x40,
        RemoteKey.DOWN to 0x41,
        RemoteKey.LEFT to 0x07,
        RemoteKey.RIGHT to 0x06,
        RemoteKey.OK to 0x44,
        RemoteKey.BACK to 0x28,
        RemoteKey.HOME to 0x7C,
        RemoteKey.VOLUME_UP to 0x02,
        RemoteKey.VOLUME_DOWN to 0x03,
        RemoteKey.CHANNEL_UP to 0x00,
        RemoteKey.CHANNEL_DOWN to 0x01
    )

private val SONY_IR_COMMANDS: Map<RemoteKey, Int> =
    mapOf(
        RemoteKey.POWER to 0x15,
        RemoteKey.MUTE to 0x14,
        RemoteKey.UP to 0x74,
        RemoteKey.DOWN to 0x75,
        RemoteKey.LEFT to 0x34,
        RemoteKey.RIGHT to 0x33,
        RemoteKey.OK to 0x65,
        RemoteKey.BACK to 0x62,
        RemoteKey.HOME to 0x60,
        RemoteKey.VOLUME_UP to 0x12,
        RemoteKey.VOLUME_DOWN to 0x13,
        RemoteKey.CHANNEL_UP to 0x10,
        RemoteKey.CHANNEL_DOWN to 0x11
    )

private val ROKU_IR_COMMANDS: Map<RemoteKey, Int> =
    mapOf(
        RemoteKey.POWER to 0x17,
        RemoteKey.MUTE to 0x20,
        RemoteKey.UP to 0x19,
        RemoteKey.DOWN to 0x33,
        RemoteKey.LEFT to 0x1E,
        RemoteKey.RIGHT to 0x2D,
        RemoteKey.OK to 0x2A,
        RemoteKey.BACK to 0x66,
        RemoteKey.HOME to 0x03,
        RemoteKey.VOLUME_UP to 0x0F,
        RemoteKey.VOLUME_DOWN to 0x10,
        RemoteKey.CHANNEL_UP to 0x00,
        RemoteKey.CHANNEL_DOWN to 0x01
    )

class IrBlasterRemoteClient(
    context: Context,
    private val listener: TvRemoteListener,
    initialProfile: IrProfile = IrProfile.SAMSUNG
) : TvRemoteClient {
    override val brand: TvBrand = TvBrand.IR_BLASTER

    override val capabilities: TvCapabilities =
        TvCapabilities(
            supportsWakeOnLan = false,
            supportsTextInput = false,
            supportsAppLaunch = false
        )

    override val requiresHostAddress: Boolean = false

    private val irManager =
        context.applicationContext.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    val hasIrHardware: Boolean
        get() = runCatching { irManager?.hasIrEmitter() == true }.getOrDefault(false)

    var profile: IrProfile = initialProfile
        private set

    fun setIrProfile(newProfile: IrProfile) {
        profile = newProfile
        if (hasIrHardware) {
            listener.onStateChanged(
                TvConnectionState(status = "IR ready (${profile.displayName})", isConnected = true)
            )
        }
    }

    override fun connect(rawIp: String, token: String?) {
        if (!hasIrHardware) {
            listener.onStateChanged(
                TvConnectionState(
                    status = "No IR blaster hardware on this phone",
                    isConnected = false
                )
            )
            return
        }
        listener.onStateChanged(
            TvConnectionState(
                status = "IR ready (${profile.displayName})",
                isConnected = true
            )
        )
    }

    override fun disconnect() {
        listener.onStateChanged(TvConnectionState(status = "IR paused", isConnected = false))
    }

    override fun sendKey(key: RemoteKey) {
        val manager = irManager
        if (manager == null || !hasIrHardware) {
            listener.onStateChanged(
                TvConnectionState(
                    status = "No IR blaster hardware on this phone",
                    isConnected = false
                )
            )
            return
        }
        val signal = encodeIrKey(profile, key)
        if (signal == null) {
            listener.onStateChanged(
                TvConnectionState(
                    status = "${key.label} not mapped for ${profile.displayName}",
                    isConnected = true
                )
            )
            return
        }
        val result =
            runCatching {
                manager.transmit(signal.frequencyHz, signal.patternMicros)
            }
        if (result.isFailure) {
            listener.onStateChanged(
                TvConnectionState(
                    status = "IR send failed: ${result.exceptionOrNull()?.message ?: "unknown error"}",
                    isConnected = false
                )
            )
        } else {
            listener.onStateChanged(
                TvConnectionState(
                    status = "Sent ${key.label} (${profile.displayName})",
                    isConnected = true
                )
            )
        }
    }

    override fun launchApp(app: TvApp) {
        listener.onStateChanged(
            TvConnectionState(
                status = "App shortcuts need Wi-Fi mode (${app.label})",
                isConnected = hasIrHardware
            )
        )
    }

    override fun close() = Unit
}

fun hasConsumerIrEmitter(context: Context): Boolean = runCatching {
    val manager = context.applicationContext.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
    manager?.hasIrEmitter() == true
}.getOrDefault(false)

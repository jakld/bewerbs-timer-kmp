// WebSocket protocol shared with the ESP32 firmware (bewerbs-timer-firmware).
// The device runs a Wi-Fi access point; the phone joins it and talks JSON over
// a single WebSocket. ALL timestamps are microseconds in the ESP `esp_timer`
// domain.
//
// Commands that need an acknowledgement carry a client-generated `reqId`; the
// firmware echoes it in the corresponding reply/broadcast. Other phones see
// the same broadcast but ignore `reqId`s they did not issue. The ESP acts at
// command *arrival* time — the phone compensates for the network by measuring
// each command's round trip and applying RTT/2 as a display-side correction.
@file:OptIn(ExperimentalSerializationApi::class)

package com.jakld.bewerbstimer.protocol

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonClassDiscriminator

const val DEVICE_IP = "192.168.4.1"
const val AP_SSID = "BewerbsTimer"
// The firmware's default WPA2 passphrase (max 1 client) — shown in the connect help.
// A device can be flashed with its own one (firmware: include/secrets.h).
const val AP_PASS = "bewerbstimer"
const val WS_URL = "ws://$DEVICE_IP/ws"

// ---- Phone -> ESP -------------------------------------------------------
@Serializable
@JsonClassDiscriminator("cmd")
sealed interface OutboundCommand {
    @Serializable @SerialName("ping")
    data class Ping(val id: Int) : OutboundCommand

    @Serializable @SerialName("start")
    data class Start(val reqId: Int) : OutboundCommand

    @Serializable @SerialName("stop")
    data class Stop(val reqId: Int) : OutboundCommand

    @Serializable @SerialName("reset")
    data class Reset(val reqId: Int) : OutboundCommand

    /** Push the authoritative preroll ("Startsignal") setting to the device. */
    @Serializable @SerialName("setPreroll")
    data class SetPreroll(val value: Boolean, val reqId: Int) : OutboundCommand

    /** Pull the full device state (reply: `state` with the same reqId). */
    @Serializable @SerialName("getState")
    data class GetState(val reqId: Int) : OutboundCommand

    /**
     * This phone began playing the start signal -> ESP enters ARMING so the
     * physical button can cancel it and the device-side deadline applies.
     */
    @Serializable @SerialName("arming")
    data object Arming : OutboundCommand

    /** Ask for the timer's battery voltage (reply: `battery`, to this client only). */
    @Serializable @SerialName("getBattery")
    data class GetBattery(val reqId: Int) : OutboundCommand

    /** Abort a running start-signal sequence (ESP broadcasts `armCancel`). */
    @Serializable @SerialName("armCancel")
    data object ArmCancel : OutboundCommand
}

// ---- ESP -> Phone -------------------------------------------------------
@Serializable
@JsonClassDiscriminator("type")
sealed interface InboundMessage {
    @Serializable @SerialName("pong")
    data class Pong(val id: Int, val esp: Long = 0) : InboundMessage

    @Serializable @SerialName("state")
    data class State(
        val running: Boolean,
        val arming: Boolean = false,
        val preroll: Boolean,
        val startTs: Long = 0,
        val now: Long = 0,
        val lastResult: Long? = null,
        val reqId: Int? = null,
    ) : InboundMessage

    @Serializable @SerialName("started")
    data class Started(val ts: Long = 0, val reqId: Int? = null) : InboundMessage

    @Serializable @SerialName("stopped")
    data class Stopped(
        val ts: Long = 0,
        @SerialName("elapsed_us") val elapsedUs: Long,
        val reqId: Int? = null,
    ) : InboundMessage

    @Serializable @SerialName("reset")
    data class Reset(val reqId: Int? = null) : InboundMessage

    /** The device's preroll setting changed (ack of `setPreroll`, broadcast to all). */
    @Serializable @SerialName("preroll")
    data class Preroll(val value: Boolean, val reqId: Int? = null) : InboundMessage

    /**
     * The physical button was pressed to begin a run while preroll is ON. The
     * firmware does NOT start the timer itself — it asks the app to play the
     * start signal and then send `start`, exactly like the on-screen Start button.
     */
    @Serializable @SerialName("armRequest")
    data object ArmRequest : InboundMessage

    /** The timer's LiPo voltage in mV (reply to `getBattery`; older firmware never sends it). */
    @Serializable @SerialName("battery")
    data class Battery(val mv: Int, val reqId: Int? = null) : InboundMessage

    /** The start-signal sequence was aborted (button press, timeout, or a phone). */
    @Serializable @SerialName("armCancel")
    data object ArmCancel : InboundMessage
}

private val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

fun encode(cmd: OutboundCommand): String = json.encodeToString(OutboundCommand.serializer(), cmd)

/** Parses one frame from the ESP; malformed or unknown frames yield null. */
fun parseInbound(data: String): InboundMessage? =
    try {
        json.decodeFromString(InboundMessage.serializer(), data)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

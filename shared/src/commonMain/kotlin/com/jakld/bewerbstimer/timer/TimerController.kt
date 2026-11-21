package com.jakld.bewerbstimer.timer

import com.jakld.bewerbstimer.protocol.InboundMessage
import com.jakld.bewerbstimer.protocol.OutboundCommand
import com.jakld.bewerbstimer.protocol.encode
import com.jakld.bewerbstimer.protocol.parseInbound
import com.jakld.bewerbstimer.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.time.TimeSource

enum class Connection { Connecting, Connected, Disconnected }

/** Sync status of the preroll setting with the ESP (authoritative-on-ESP). */
enum class PrerollSync { Pending, Synced, Failed, Offline }

data class TimerState(
    val connection: Connection = Connection.Connecting,
    /**
     * UI-side "a run is in progress": true while the ESP reports RUNNING *or*
     * while a phone-triggered start is in flight (cosmetic optimism — the timer
     * readout and the Stopp button react instantly, before the ESP confirms),
     * or while a run is timed locally.
     */
    val displayRunning: Boolean = false,
    /** Final corrected result in µs (ESP raw + startCorr − stopCorr), null when idle. */
    val lastResultUs: Long? = null,
    /** Last preroll value the ESP reported; null until first heard from it. */
    val espPreroll: Boolean? = null,
    /** Whether the desired preroll setting is confirmed by the ESP. */
    val prerollSync: PrerollSync = PrerollSync.Offline,
    // COSMETIC running-display snapshot: elapsed (µs) at a known phone instant (ms).
    val cosmeticBaseUs: Long = 0,
    val cosmeticPhoneMs: Long = 0,
    /** The timer's battery voltage in mV; null while not connected or not reported yet. */
    val batteryMv: Int? = null,
) {
    /**
     * COSMETIC elapsed time in µs for the live readout at phone instant [nowMs]
     * (the controller's [TimerController.nowMs] domain): ticks on the phone's
     * own clock from the instant a start was triggered. UI-only — it never
     * feeds duration calculations or latency correction. While idle it returns
     * the frozen authoritative result.
     */
    fun elapsedUsAt(nowMs: Long): Long =
        if (displayRunning) max(0L, cosmeticBaseUs + (nowMs - cosmeticPhoneMs) * 1000)
        else lastResultUs ?: 0L
}

/** Which clock measured a run: the ESP, or the phone alone (standalone / link lost). */
@Serializable
enum class RunSource { Esp, Local }

/** One-shot signals: the ESP's start-signal requests, and finished runs. */
sealed interface TimerEvent {
    /** A run ended with its final displayed result (feeds the history). */
    data class RunFinished(val resultUs: Long, val source: RunSource) : TimerEvent

    /** The device's physical button requests a start (run the start-signal sequence). */
    data object ArmRequest : TimerEvent

    /** The ESP aborted an arming sequence (button press, timeout). */
    data object ArmCancel : TimerEvent
}

private val monotonicStart = TimeSource.Monotonic.markNow()

/**
 * Owns the single WebSocket to the ESP32 timer.
 *
 * The firmware is the source of truth: it acts on start/stop at command
 * arrival and replies with its own timestamps. We measure each command's
 * round trip and apply RTT/2 as a one-way-latency correction on the displayed
 * time only — the ESP's recorded duration stays the raw truth. Commands carry
 * a reqId and are retried until acked; the firmware is idempotent, so a retry
 * can never double-start or double-stop.
 *
 * All methods must be called on [scope]'s (single-threaded) dispatcher.
 */
class TimerController(
    private val scope: CoroutineScope,
    private val settings: AppSettings,
    private val transport: TimerTransport = KtorTransport(),
    private val url: String = com.jakld.bewerbstimer.protocol.WS_URL,
    /** False: never connect to the ESP (web app in a browser tab); runs are timed locally. */
    private val autoConnect: Boolean = true,
    private val connectTimeoutMs: Long = CONNECT_TIMEOUT_MS,
    /** Monotonic phone clock in ms. */
    val nowMs: () -> Long = { monotonicStart.elapsedNow().inWholeMilliseconds },
) {
    private enum class AckKind { Start, Stop, Reset, SetPreroll }

    /** A preroll value tied to the connection generation it was seen on. */
    private data class PrerollMark(val value: Boolean, val gen: Int)

    private class PendingReq(
        val kind: AckKind,
        var sentAtMs: Long, // last (re)send instant — RTT base for the correction
        var attempts: Int,
        var retried: Boolean, // a retried exchange has an ambiguous RTT
        val meta: PrerollMark?, // setPreroll: which value/connection the push was for
    ) {
        var job: Job? = null
    }

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<TimerEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<TimerEvent> = _events.asSharedFlow()

    // ---- state (mirrors the React state of the original useTimerSocket) ----
    private var connection = Connection.Connecting
    // What the ESP last told us (authoritative run state).
    private var espRunning = false
    // Phone-triggered start in flight: the cosmetic tick runs before the ESP
    // confirms. UI-only — cleared by started/stopped/reset/armCancel/close.
    private var cosmeticStartPending = false
    // A run timed entirely on the phone's own clock because there was no ESP.
    private var localRunning = false
    private var lastResultUs: Long? = null
    private var espPreroll: Boolean? = null
    private var batteryMv: Int? = null
    private var cosmeticBaseUs = 0L
    private var cosmeticPhoneMs = 0L
    // Preroll sync is DERIVED from what was last confirmed/failed and on which
    // connection generation, so a reconnect automatically invalidates old confirmations.
    private var connGen = 0
    private var confirmedPreroll: PrerollMark? = null
    private var failedPreroll: PrerollMark? = null

    // ---- connection ----
    private var connectJob: Job? = null
    private var session: TransportSession? = null
    private var outgoing: Channel<String>? = null

    // Latency: lowest ping RTT this connection = baseline one-way*2 estimate,
    // used when a command's own RTT is unusable (retried exchange).
    private var minRttMs = Long.MAX_VALUE
    private var pingId = 0
    private val pingSendTimes = HashMap<Int, Long>()

    // Ack bookkeeping.
    private var reqId = 0
    private val pending = LinkedHashMap<Int, PendingReq>()

    // Display-side corrections for the current run (µs).
    private var startCorrUs = 0L
    private var stopCorrUs = 0L

    // Which clock is authoritative for the CURRENT run, decided once by
    // `start()` (or by the ESP reporting a run) and held for that run's
    // lifetime so a connection change mid-run can't reassign it.
    private var runSource: RunSource? = null

    private val isOpen get() = connection == Connection.Connected && session != null

    init {
        // Preroll sync: push on every change of the desired value (the connect
        // handshake is triggered from onOpen).
        scope.launch { settings.startSignal.collect { syncPreroll() } }
        if (autoConnect) {
            connect()
        } else {
            connection = Connection.Disconnected
            publish()
        }
    }

    // ------------------------------------------------------------------ API

    fun start() {
        if (isOpen) {
            runSource = RunSource.Esp
            // Cosmetic tick begins NOW, before the ESP confirms — pure UI optimism.
            setCosmeticBase(0, nowMs())
            cosmeticStartPending = true
            sendWithAck(AckKind.Start) { OutboundCommand.Start(it) }
            publish()
            return
        }
        // No ESP: the phone's own clock becomes authoritative for this run.
        runSource = RunSource.Local
        setCosmeticBase(0, nowMs())
        lastResultUs = null
        localRunning = true
        publish()
    }

    fun stop() {
        if (runSource == RunSource.Esp && isOpen) {
            sendWithAck(AckKind.Stop) { OutboundCommand.Stop(it) }
            return
        }
        // Local finalize — a genuinely local run, or an ESP-started run whose
        // link is currently unreachable (best-effort, RTT-uncorrected: better
        // than leaving Stop permanently inert while offline).
        val wasRunning = _state.value.displayRunning
        val finalUs = _state.value.elapsedUsAt(nowMs())
        if (wasRunning) _events.tryEmit(TimerEvent.RunFinished(finalUs, RunSource.Local))
        cosmeticStartPending = false
        espRunning = false
        localRunning = false
        lastResultUs = finalUs
        runSource = null
        publish()
    }

    fun reset() {
        // `stopped` clears runSource, so a finished ESP run has none here — the
        // ESP still holds that result and must be told, or the getState resync
        // below would bring it straight back. Only a local run resets locally.
        if (runSource != RunSource.Local && isOpen) {
            sendWithAck(AckKind.Reset) { OutboundCommand.Reset(it) }
            return
        }
        lastResultUs = null
        runSource = null
        // Idle again — if the ESP happens to be reachable, resync in case it has
        // state from while we were running locally.
        if (isOpen) rawSend(OutboundCommand.GetState(++reqId))
        publish()
    }

    /** Tell the ESP this phone began playing the start signal (enters ARMING). */
    fun sendArming() = rawSend(OutboundCommand.Arming)

    /** Abort the start-signal sequence everywhere. */
    fun sendArmCancel() = rawSend(OutboundCommand.ArmCancel)

    /** Manual reconnect — there is no automatic retry. */
    fun reconnect() = connect()

    // ------------------------------------------------------------ internals

    private fun setCosmeticBase(baseUs: Long, phoneMs: Long) {
        cosmeticBaseUs = baseUs
        cosmeticPhoneMs = phoneMs
    }

    private fun publish() {
        _state.value = TimerState(
            connection = connection,
            displayRunning = espRunning || cosmeticStartPending || localRunning,
            lastResultUs = lastResultUs,
            espPreroll = espPreroll,
            prerollSync = prerollSync(),
            cosmeticBaseUs = cosmeticBaseUs,
            cosmeticPhoneMs = cosmeticPhoneMs,
            batteryMv = batteryMv,
        )
    }

    // Only a confirmation on the CURRENT connection for the CURRENT desired value
    // counts as synced; a definitive push failure for that value reads as failed;
    // 'offline' means there's no ESP to sync with at all (the local value is used
    // as-is); 'pending' is an actual in-flight handshake while connected.
    private fun prerollSync(): PrerollSync {
        if (connection != Connection.Connected) return PrerollSync.Offline
        val desired = settings.startSignal.value
        confirmedPreroll?.let { if (it.gen == connGen && it.value == desired) return PrerollSync.Synced }
        failedPreroll?.let { if (it.gen == connGen && it.value == desired) return PrerollSync.Failed }
        return PrerollSync.Pending
    }

    private fun rawSend(cmd: OutboundCommand) {
        if (isOpen) outgoing?.trySend(encode(cmd))
    }

    private fun clearAllPending() {
        pending.values.forEach { it.job?.cancel() }
        pending.clear()
    }

    /**
     * Resolve a pending request against an inbound ack and return the one-way
     * correction in µs. A clean exchange uses its own RTT/2; a retried one falls
     * back to the ping-baseline RTT/2 (its measured span is ambiguous).
     */
    private fun resolveAck(id: Int?, kind: AckKind): Long? {
        if (id == null) return null
        val entry = pending[id] ?: return null
        if (entry.kind != kind) return null
        entry.job?.cancel()
        pending.remove(id)
        var rttMs = nowMs() - entry.sentAtMs
        if (entry.retried) rttMs = if (minRttMs != Long.MAX_VALUE) minRttMs else 0
        return max(0L, rttMs * 1000 / 2)
    }

    private fun onAckFailed(kind: AckKind, meta: PrerollMark?) {
        when (kind) {
            AckKind.SetPreroll -> {
                failedPreroll = meta
                // Pull the truth so the UI can revert to the ESP-confirmed value.
                rawSend(OutboundCommand.GetState(++reqId))
                publish()
            }
            // Three lost acks on a live link means the link is effectively dead.
            // Close it so the UI surfaces the disconnect instead of failing silently.
            AckKind.Start, AckKind.Stop -> closeSession()
            AckKind.Reset -> Unit
        }
    }

    private fun sendWithAck(kind: AckKind, meta: PrerollMark? = null, make: (Int) -> OutboundCommand) {
        // Not open -> connection is (about to be) 'disconnected'.
        if (!isOpen) return
        val id = ++reqId
        val cmd = make(id)
        val entry = PendingReq(kind, nowMs(), attempts = 1, retried = false, meta = meta)
        pending[id] = entry
        rawSend(cmd)
        entry.job = scope.launch {
            while (true) {
                delay(ACK_TIMEOUT_MS)
                if (pending[id] !== entry) return@launch
                if (entry.attempts >= MAX_ATTEMPTS) {
                    pending.remove(id)
                    onAckFailed(kind, entry.meta)
                    return@launch
                }
                entry.attempts += 1
                entry.retried = true
                entry.sentAtMs = nowMs()
                rawSend(cmd)
            }
        }
    }

    // ---- preroll sync: handshake on every connect + push on every change ----
    // The ESP copy is authoritative for its button behaviour; the phone never
    // assumes its cached value is in effect without a confirmed round trip.
    private fun syncPreroll() {
        publish() // the desired value feeds the derived sync status
        if (connection != Connection.Connected) return
        val desired = settings.startSignal.value
        val confirmed = confirmedPreroll
        if (confirmed != null && confirmed.gen == connGen && confirmed.value == desired) {
            return // already confirmed on this very connection
        }
        // Supersede any in-flight push — only the latest value matters.
        pending.entries.removeAll { (_, entry) ->
            (entry.kind == AckKind.SetPreroll).also { if (it) entry.job?.cancel() }
        }
        sendWithAck(AckKind.SetPreroll, PrerollMark(desired, connGen)) { OutboundCommand.SetPreroll(desired, it) }
    }

    private fun closeSession() {
        val s = session ?: return
        scope.launch { runCatching { s.close() } }
    }

    private fun connect() {
        connectJob?.cancel()
        clearAllPending()
        session = null
        outgoing = null

        connection = Connection.Connecting
        connGen += 1
        val gen = connGen
        minRttMs = Long.MAX_VALUE
        pingSendTimes.clear()
        publish()

        connectJob = scope.launch {
            val s = try {
                withTimeoutOrNull(connectTimeoutMs) { transport.connect(url) }
            } catch (e: Exception) {
                ensureActive()
                null
            }
            if (s == null) {
                // Do not auto-retry — the user reconnects via the button.
                if (gen == connGen) onClosed()
                return@launch
            }
            try {
                coroutineScope {
                    val out = Channel<String>(Channel.UNLIMITED)
                    launch { for (text in out) runCatching { s.send(text) } }
                    session = s
                    outgoing = out
                    onOpen()
                    try {
                        s.incoming.collect { onMessage(it) }
                    } catch (e: Exception) {
                        ensureActive() // a transport error ends the connection like a close
                    }
                    coroutineContext.cancelChildren()
                }
                if (gen == connGen) onClosed()
            } finally {
                withContext(NonCancellable) { runCatching { s.close() } }
            }
        }
    }

    private fun CoroutineScope.onOpen() {
        connection = Connection.Connected
        // A quick burst establishes the latency baseline fast; then keep it
        // fresh (the pings double as a keepalive).
        launch {
            sendPing()
            repeat(BURST_PINGS) {
                delay(BURST_SPACING_MS)
                sendPing()
            }
        }
        launch {
            while (true) {
                delay(PING_INTERVAL_MS)
                sendPing()
            }
        }
        // Battery level: right away, then every BATTERY_INTERVAL_MS (no ack/retry —
        // a lost reply just shows the previous value until the next poll).
        launch {
            while (true) {
                rawSend(OutboundCommand.GetBattery(++reqId))
                delay(BATTERY_INTERVAL_MS)
            }
        }
        // A new connection must always re-push the preroll (the ESP may have
        // rebooted and lost its copy).
        syncPreroll()
    }

    private fun onClosed() {
        session = null
        outgoing = null
        connection = Connection.Disconnected
        // A start that never got confirmed dies with the link — stop the
        // cosmetic tick rather than showing a phantom running timer. (A
        // genuinely local run is untouched here — it doesn't depend on the link.)
        cosmeticStartPending = false
        if (runSource == RunSource.Esp) runSource = null
        batteryMv = null
        clearAllPending()
        publish()
    }

    private fun sendPing() {
        if (!isOpen) return
        val id = ++pingId
        pingSendTimes[id] = nowMs()
        rawSend(OutboundCommand.Ping(id))
    }

    private fun onMessage(text: String) {
        when (val msg = parseInbound(text) ?: return) {
            is InboundMessage.Pong -> {
                val t0 = pingSendTimes.remove(msg.id) ?: return
                val rtt = nowMs() - t0
                if (rtt in 0..<minRttMs) minRttMs = rtt
                return
            }
            is InboundMessage.State -> {
                // A local run owns the clock until the user stops it — don't let
                // an ESP snapshot (e.g. it just came into range) reassign it.
                if (runSource == RunSource.Local) return
                espPreroll = msg.preroll
                if (msg.running) {
                    // Rejoining a live run: seed the cosmetic readout from the
                    // snapshot, plus the baseline one-way delay it took to reach us.
                    val oneWayUs = if (minRttMs != Long.MAX_VALUE) minRttMs * 1000 / 2 else 0
                    setCosmeticBase(max(0L, msg.now - msg.startTs + oneWayUs), nowMs())
                    if (msg.reqId == null) {
                        // Fresh connection snapshot: we didn't observe this run's
                        // start — no corrections apply.
                        startCorrUs = 0
                        stopCorrUs = 0
                    }
                    // The ESP owns this run, so Stopp/Reset must go to it.
                    runSource = RunSource.Esp
                }
                espRunning = msg.running
                lastResultUs = if (!msg.running) msg.lastResult else null
            }
            is InboundMessage.Started -> {
                if (runSource == RunSource.Local) return
                val corr = resolveAck(msg.reqId, AckKind.Start)
                // Our own start began ~RTT/2 before this reply arrived; a foreign
                // start (button / other phone) gets no correction. The correction
                // feeds ONLY the final result math — the cosmetic tick keeps running.
                startCorrUs = corr ?: 0
                stopCorrUs = 0
                // Foreign start: begin the cosmetic tick at receipt.
                if (corr == null) setCosmeticBase(0, nowMs())
                runSource = RunSource.Esp
                cosmeticStartPending = false
                espRunning = true
                lastResultUs = null
            }
            is InboundMessage.Stopped -> {
                if (runSource == RunSource.Local) return
                val corr = resolveAck(msg.reqId, AckKind.Stop)
                // Only a run we saw running counts as finished — the firmware re-acks a
                // retried stop with the old result, which must not be recorded twice.
                val wasRunning = espRunning || cosmeticStartPending
                stopCorrUs = corr ?: 0
                // The displayed result is the authoritative ESP duration + corrections:
                // displayed = ESP raw + start-side corr − stop-side corr
                cosmeticStartPending = false
                espRunning = false
                val result = max(0L, msg.elapsedUs + startCorrUs - stopCorrUs)
                lastResultUs = result
                runSource = null
                if (wasRunning) _events.tryEmit(TimerEvent.RunFinished(result, RunSource.Esp))
            }
            is InboundMessage.Reset -> {
                if (runSource == RunSource.Local) return
                resolveAck(msg.reqId, AckKind.Reset)
                startCorrUs = 0
                stopCorrUs = 0
                cosmeticStartPending = false
                espRunning = false
                lastResultUs = null
                runSource = null
            }
            is InboundMessage.Preroll -> {
                val corr = resolveAck(msg.reqId, AckKind.SetPreroll)
                espPreroll = msg.value
                confirmedPreroll = PrerollMark(msg.value, connGen)
                failedPreroll = null
                if (corr == null && msg.value != settings.startSignal.value) {
                    // Another phone changed the setting (last write wins): follow it.
                    settings.setStartSignal(msg.value)
                }
            }
            // The device button asked us to begin; the start sequencer runs the
            // start-signal sequence and then issues `start`.
            is InboundMessage.Battery -> batteryMv = msg.mv
            InboundMessage.ArmRequest -> _events.tryEmit(TimerEvent.ArmRequest)
            InboundMessage.ArmCancel -> {
                cosmeticStartPending = false
                _events.tryEmit(TimerEvent.ArmCancel)
            }
        }
        publish()
    }

    companion object {
        const val PING_INTERVAL_MS = 2000L
        const val BATTERY_INTERVAL_MS = 30_000L
        const val BURST_PINGS = 4
        const val BURST_SPACING_MS = 150L

        // Ack'd commands: retry with the same reqId, then give up.
        const val ACK_TIMEOUT_MS = 800L
        const val MAX_ATTEMPTS = 3

        /** Bounds "Verbinde …" when the ESP's network isn't there at all. */
        const val CONNECT_TIMEOUT_MS = 5000L
    }
}

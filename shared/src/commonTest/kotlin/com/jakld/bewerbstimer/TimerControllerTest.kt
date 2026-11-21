package com.jakld.bewerbstimer

import com.jakld.bewerbstimer.platform.StartSoundPlayer
import com.jakld.bewerbstimer.settings.AppSettings
import com.jakld.bewerbstimer.timer.Connection
import com.jakld.bewerbstimer.timer.PrerollSync
import com.jakld.bewerbstimer.timer.StartSequencer
import com.jakld.bewerbstimer.timer.RunSource
import com.jakld.bewerbstimer.timer.TimerController
import com.jakld.bewerbstimer.timer.TimerEvent
import com.jakld.bewerbstimer.timer.TimerTransport
import com.jakld.bewerbstimer.timer.TransportSession
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** In-memory ESP link: records what the app sends, lets the test push frames. */
private class FakeSession : TransportSession {
    val inbound = Channel<String>(Channel.UNLIMITED)
    val sent = mutableListOf<String>()
    override val incoming: Flow<String> = inbound.consumeAsFlow()

    override suspend fun send(text: String) {
        sent += text
    }

    override suspend fun close() {
        inbound.close()
    }

    fun push(json: String) = inbound.trySend(json)

    fun commands(cmd: String) = sent.map { Json.parseToJsonElement(it).jsonObject }.filter { it["cmd"]?.jsonPrimitive?.content == cmd }

    fun lastReqId(cmd: String) = commands(cmd).last()["reqId"]!!.jsonPrimitive.int
}

private class FakeTransport : TimerTransport {
    var online = true
    val sessions = mutableListOf<FakeSession>()
    val session get() = sessions.last()

    override suspend fun connect(url: String): TransportSession {
        if (!online) error("unreachable")
        return FakeSession().also { sessions += it }
    }
}

private class FakePlayer : StartSoundPlayer {
    var onFinished: (() -> Unit)? = null
    var playing = false
    override val isReady = true

    override fun play(onFinished: () -> Unit) {
        this.onFinished = onFinished
        playing = true
    }

    override fun stop() {
        onFinished = null
        playing = false
    }

    fun finish() {
        playing = false
        onFinished?.invoke()
    }
}

private class Harness(
    test: TestScope,
    online: Boolean = true,
    startSignal: Boolean = true,
    autoConnect: Boolean = true,
    transport: TimerTransport? = null,
    connectTimeoutMs: Long = TimerController.CONNECT_TIMEOUT_MS,
) {
    val transport = FakeTransport().apply { this.online = online }
    val settings = AppSettings(MapSettings()).apply { setStartSignal(startSignal) }
    val scope: CoroutineScope = test.backgroundScope
    val controller = TimerController(
        scope,
        settings,
        transport ?: this.transport,
        url = "ws://test",
        autoConnect = autoConnect,
        connectTimeoutMs = connectTimeoutMs,
        nowMs = { test.testScheduler.currentTime },
    )
    val session get() = transport.session
    val state get() = controller.state.value

    /** Acknowledges the connect-time preroll push. */
    fun ackPreroll() = session.push("""{"type":"preroll","value":${settings.startSignal.value},"reqId":${session.lastReqId("setPreroll")}}""")
}

class TimerControllerTest {
    @Test
    fun connectPushesPrerollAndSyncs() = runTest {
        val h = Harness(this)
        runCurrent()
        assertEquals(Connection.Connected, h.state.connection)
        assertEquals(PrerollSync.Pending, h.state.prerollSync)
        assertEquals(1, h.session.commands("setPreroll").size)
        assertEquals(1, h.session.commands("ping").size)

        h.ackPreroll()
        runCurrent()
        assertEquals(PrerollSync.Synced, h.state.prerollSync)
        assertEquals(true, h.state.espPreroll)

        // Ping burst: 4 more pings 150 ms apart.
        advanceTimeBy(601)
        assertEquals(5, h.session.commands("ping").size)
    }

    @Test
    fun startAndStopApplyHalfRttCorrections() = runTest {
        val h = Harness(this)
        runCurrent()
        h.controller.start()
        runCurrent()
        assertTrue(h.state.displayRunning, "cosmetic tick starts before the ESP confirms")
        advanceTimeBy(40)
        h.session.push("""{"type":"started","ts":1000,"reqId":${h.session.lastReqId("start")}}""")
        runCurrent()

        h.controller.stop()
        runCurrent()
        advanceTimeBy(60)
        h.session.push("""{"type":"stopped","ts":2000,"elapsed_us":5000000,"reqId":${h.session.lastReqId("stop")}}""")
        runCurrent()

        assertFalse(h.state.displayRunning)
        // raw + start RTT/2 (20 ms) − stop RTT/2 (30 ms)
        assertEquals(4_990_000L, h.state.lastResultUs)
    }

    private fun TestScope.finishedRuns(h: Harness): List<TimerEvent.RunFinished> {
        val runs = mutableListOf<TimerEvent.RunFinished>()
        backgroundScope.launch { h.controller.events.filterIsInstance<TimerEvent.RunFinished>().collect { runs += it } }
        return runs
    }

    @Test
    fun espRunIsReportedOnceEvenWhenTheStopIsReAcked() = runTest {
        val h = Harness(this)
        val runs = finishedRuns(h)
        runCurrent()
        h.controller.start()
        runCurrent()
        h.session.push("""{"type":"started","ts":1,"reqId":${h.session.lastReqId("start")}}""")
        runCurrent()
        h.controller.stop()
        runCurrent()
        val stop = """{"type":"stopped","ts":2,"elapsed_us":3000000,"reqId":${h.session.lastReqId("stop")}}"""
        h.session.push(stop)
        h.session.push(stop) // firmware re-ack of a retried stop
        runCurrent()
        assertEquals(listOf(TimerEvent.RunFinished(3_000_000, RunSource.Esp)), runs)
    }

    @Test
    fun localRunIsReportedButSnapshotsAreNot() = runTest {
        val h = Harness(this, online = false)
        val runs = finishedRuns(h)
        runCurrent()
        h.controller.start()
        advanceTimeBy(1500)
        h.controller.stop()
        h.controller.stop() // Stop on an already stopped timer is not a new run
        runCurrent()
        assertEquals(listOf(TimerEvent.RunFinished(1_500_000, RunSource.Local)), runs)

        h.transport.online = true
        h.controller.reset()
        h.controller.reconnect()
        runCurrent()
        h.session.push("""{"type":"state","running":false,"preroll":true,"startTs":0,"now":9,"lastResult":777}""")
        runCurrent()
        assertEquals(1, runs.size, "an old result in a state snapshot is not a new run")
    }

    @Test
    fun resetAfterAnEspRunClearsTheEspResult() = runTest {
        val h = Harness(this)
        runCurrent()
        h.controller.start()
        runCurrent()
        h.session.push("""{"type":"started","ts":1,"reqId":${h.session.lastReqId("start")}}""")
        runCurrent()
        h.controller.stop()
        runCurrent()
        h.session.push("""{"type":"stopped","ts":2,"elapsed_us":1000000,"reqId":${h.session.lastReqId("stop")}}""")
        runCurrent()

        h.controller.reset()
        runCurrent()
        assertEquals(1, h.session.commands("reset").size)
        h.session.push("""{"type":"reset","reqId":${h.session.lastReqId("reset")}}""")
        runCurrent()
        assertNull(h.state.lastResultUs)
    }

    @Test
    fun retriedStartUsesPingBaseline() = runTest {
        val h = Harness(this)
        runCurrent()
        advanceTimeBy(10)
        h.session.push("""{"type":"pong","id":1,"esp":0}""") // 10 ms RTT baseline
        runCurrent()

        h.controller.start()
        runCurrent()
        advanceTimeBy(900) // first ack timed out -> resent with the same reqId
        val starts = h.session.commands("start")
        assertEquals(2, starts.size)
        assertEquals(starts[0]["reqId"], starts[1]["reqId"])

        h.session.push("""{"type":"started","ts":1,"reqId":${h.session.lastReqId("start")}}""")
        runCurrent()
        h.controller.stop()
        runCurrent()
        h.session.push("""{"type":"stopped","ts":2,"elapsed_us":1000000,"reqId":${h.session.lastReqId("stop")}}""")
        runCurrent()
        // start corr = baseline 10 ms / 2 = 5 ms; stop corr = 0 (instant reply)
        assertEquals(1_005_000L, h.state.lastResultUs)
    }

    @Test
    fun threeLostStartAcksDropTheLink() = runTest {
        val h = Harness(this)
        runCurrent()
        h.controller.start()
        runCurrent()
        advanceTimeBy(2500)
        assertEquals(3, h.session.commands("start").size)
        assertEquals(Connection.Disconnected, h.state.connection)
        assertFalse(h.state.displayRunning, "an unconfirmed start dies with the link")
    }

    @Test
    fun batteryIsPolledEvery30sAndClearedOnDisconnect() = runTest {
        val h = Harness(this)
        runCurrent()
        assertEquals(1, h.session.commands("getBattery").size, "asked right after connecting")
        assertNull(h.state.batteryMv)

        h.session.push("""{"type":"battery","mv":3950,"reqId":${h.session.lastReqId("getBattery")}}""")
        runCurrent()
        assertEquals(3950, h.state.batteryMv)

        advanceTimeBy(TimerController.BATTERY_INTERVAL_MS + 1)
        assertEquals(2, h.session.commands("getBattery").size)

        h.session.close()
        runCurrent()
        assertEquals(Connection.Disconnected, h.state.connection)
        assertNull(h.state.batteryMv, "no stale value while disconnected")
    }

    @Test
    fun browserTabModeNeverConnectsButStillTimes() = runTest {
        val h = Harness(this, autoConnect = false)
        runCurrent()
        assertEquals(Connection.Disconnected, h.state.connection)
        assertTrue(h.transport.sessions.isEmpty(), "no connection attempt at all")
        h.controller.start()
        advanceTimeBy(2000)
        h.controller.stop()
        assertEquals(2_000_000L, h.state.lastResultUs)
        assertTrue(h.transport.sessions.isEmpty())
    }

    @Test
    fun connectTimeoutIsConfigurable() = runTest {
        // A connect that never completes (e.g. while the browser's permission prompt is open).
        val hanging = TimerTransport { awaitCancellation() }
        val h = Harness(this, transport = hanging, connectTimeoutMs = 30_000)
        advanceTimeBy(29_000)
        assertEquals(Connection.Connecting, h.state.connection, "still waiting after the native 5 s")
        advanceTimeBy(1_001)
        assertEquals(Connection.Disconnected, h.state.connection)
    }

    @Test
    fun runsStandaloneOnThePhoneClock() = runTest {
        val h = Harness(this, online = false)
        runCurrent()
        assertEquals(Connection.Disconnected, h.state.connection)
        assertEquals(PrerollSync.Offline, h.state.prerollSync)

        h.controller.start()
        advanceTimeBy(1234)
        assertEquals(1_234_000L, h.state.elapsedUsAt(testScheduler.currentTime))
        h.controller.stop()
        assertEquals(1_234_000L, h.state.lastResultUs)
        h.controller.reset()
        assertNull(h.state.lastResultUs)
    }

    @Test
    fun localRunIgnoresEspSnapshots() = runTest {
        val h = Harness(this, online = false)
        runCurrent()
        h.controller.start()
        h.transport.online = true
        h.controller.reconnect()
        runCurrent()
        h.session.push("""{"type":"state","running":false,"arming":false,"preroll":true,"startTs":0,"now":5,"lastResult":777}""")
        runCurrent()
        assertTrue(h.state.displayRunning)
        advanceTimeBy(500)
        h.controller.stop()
        runCurrent()
        assertEquals(500_000L, h.state.lastResultUs)
        assertTrue(h.session.commands("stop").isEmpty(), "a local run is finalized locally")
    }

    @Test
    fun rejoinsALiveRunFromTheSnapshot() = runTest {
        val h = Harness(this)
        runCurrent()
        h.session.push("""{"type":"state","running":true,"arming":false,"preroll":true,"startTs":1000000,"now":4000000}""")
        runCurrent()
        assertTrue(h.state.displayRunning)
        assertEquals(3_000_000L, h.state.elapsedUsAt(testScheduler.currentTime))
        advanceTimeBy(100)
        assertEquals(3_100_000L, h.state.elapsedUsAt(testScheduler.currentTime))
    }

    @Test
    fun stopOfAForeignStartGoesToTheEsp() = runTest {
        val h = Harness(this)
        runCurrent()
        h.session.push("""{"type":"started","ts":1}""") // device button with preroll off
        runCurrent()
        assertTrue(h.state.displayRunning)
        h.controller.stop()
        runCurrent()
        assertEquals(1, h.session.commands("stop").size)
        assertTrue(h.state.displayRunning, "result comes from the ESP")
    }

    @Test
    fun followsAForeignPrerollChange() = runTest {
        val h = Harness(this)
        runCurrent()
        h.ackPreroll()
        runCurrent()
        h.session.push("""{"type":"preroll","value":false}""")
        runCurrent()
        assertFalse(h.settings.startSignal.value)
        assertEquals(PrerollSync.Synced, h.state.prerollSync)
        assertEquals(1, h.session.commands("setPreroll").size, "no echo push for a value the ESP already has")
    }

    @Test
    fun prerollPushFailureReadsAsFailedAndPullsState() = runTest {
        val h = Harness(this)
        runCurrent()
        advanceTimeBy(2500)
        assertEquals(PrerollSync.Failed, h.state.prerollSync)
        assertEquals(1, h.session.commands("getState").size)
        assertEquals(Connection.Connected, h.state.connection)
    }

    @Test
    fun changingTheSettingPushesIt() = runTest {
        val h = Harness(this)
        runCurrent()
        h.ackPreroll()
        runCurrent()
        h.settings.setStartSignal(false)
        runCurrent()
        assertEquals(PrerollSync.Pending, h.state.prerollSync)
        assertEquals("false", h.session.commands("setPreroll").last()["value"]!!.jsonPrimitive.content)
    }
}

class StartSequencerTest {
    private fun TestScope.setup(online: Boolean = true): Triple<Harness, StartSequencer, FakePlayer> {
        val h = Harness(this, online = online)
        val player = FakePlayer()
        val seq = StartSequencer(backgroundScope, h.controller, h.settings).apply { this.player = player }
        runCurrent()
        return Triple(h, seq, player)
    }

    @Test
    fun startsWhenTheSignalFinishes() = runTest {
        val (h, seq, player) = setup()
        seq.start()
        runCurrent()
        assertTrue(seq.arming.value)
        assertTrue(player.playing)
        assertEquals(1, h.session.commands("arming").size)
        assertTrue(h.session.commands("start").isEmpty())

        player.finish()
        runCurrent()
        assertFalse(seq.arming.value)
        assertEquals(1, h.session.commands("start").size)
    }

    @Test
    fun safetyTimeoutForcesTheStart() = runTest {
        val (h, seq, _) = setup()
        seq.start()
        advanceTimeBy(StartSequencer.ARM_SAFETY_MS + 1)
        assertFalse(seq.arming.value)
        assertEquals(1, h.session.commands("start").size)
    }

    @Test
    fun espCancelAbortsWithoutStarting() = runTest {
        val (h, seq, player) = setup()
        seq.start()
        runCurrent()
        h.session.push("""{"type":"armCancel"}""")
        runCurrent()
        assertFalse(seq.arming.value)
        assertFalse(player.playing)
        advanceTimeBy(StartSequencer.ARM_SAFETY_MS + 1)
        assertTrue(h.session.commands("start").isEmpty())
    }

    @Test
    fun appCancelsTheSignalWithoutEsp() = runTest {
        val (h, seq, player) = setup(online = false)
        seq.start()
        runCurrent()
        assertTrue(seq.arming.value)

        seq.cancel()
        runCurrent()
        assertFalse(seq.arming.value)
        assertFalse(player.playing)
        advanceTimeBy(StartSequencer.ARM_SAFETY_MS + 1)
        assertFalse(h.state.displayRunning, "neither the safety timeout nor the sound may start it")

        // A fresh start works again afterwards.
        seq.start()
        player.finish()
        runCurrent()
        assertTrue(h.state.displayRunning)
    }

    @Test
    fun appCancelsTheSignalAndTellsTheEsp() = runTest {
        val (h, seq, player) = setup()
        seq.start()
        runCurrent()
        seq.cancel()
        runCurrent()
        assertFalse(seq.arming.value)
        assertFalse(player.playing)
        assertEquals(1, h.session.commands("armCancel").size)

        // The ESP's armCancel broadcast echoes back; it must not disturb anything.
        h.session.push("""{"type":"armCancel"}""")
        advanceTimeBy(StartSequencer.ARM_SAFETY_MS + 1)
        assertTrue(h.session.commands("start").isEmpty())
        assertFalse(h.state.displayRunning)
    }

    @Test
    fun espConnectingMidSignalLearnsAboutItAndCanAbort() = runTest {
        val (h, seq, player) = setup(online = false)
        seq.start()
        runCurrent()
        h.transport.online = true
        h.controller.reconnect()
        runCurrent()
        assertEquals(1, h.session.commands("arming").size, "the ESP is told about the running signal")

        h.session.push("""{"type":"armCancel"}""") // its button
        runCurrent()
        assertFalse(seq.arming.value)
        assertFalse(player.playing)
    }

    @Test
    fun espButtonDuringASignalItDidNotKnowAboutAborts() = runTest {
        val (h, seq, player) = setup()
        seq.start()
        runCurrent()
        // The ESP was IDLE, so its button arrives as a start request.
        h.session.push("""{"type":"armRequest"}""")
        runCurrent()
        assertFalse(seq.arming.value)
        assertFalse(player.playing)
        assertEquals(1, h.session.commands("armCancel").size)
        advanceTimeBy(StartSequencer.ARM_SAFETY_MS + 1)
        assertTrue(h.session.commands("start").isEmpty())
    }

    @Test
    fun buttonArmRequestRunsTheSequenceUnlessRunning() = runTest {
        val (h, seq, player) = setup()
        h.session.push("""{"type":"armRequest"}""")
        runCurrent()
        assertTrue(seq.arming.value)
        player.finish()
        runCurrent()
        assertTrue(h.state.displayRunning)

        h.session.push("""{"type":"armRequest"}""")
        runCurrent()
        assertFalse(seq.arming.value, "ignored while running")
    }

    @Test
    fun startsImmediatelyWithoutStartSignal() = runTest {
        val (h, seq, player) = setup()
        h.settings.setStartSignal(false)
        seq.start()
        runCurrent()
        assertFalse(player.playing)
        assertEquals(1, h.session.commands("start").size)
    }
}

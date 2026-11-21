// A stand-in for the ESP32 firmware (bewerbs-timer-firmware/src/main.cpp) for
// testing the app without hardware. Same WebSocket protocol and state machine.
//
//   ./gradlew :fakeEsp:run --console=plain       (listens on ws://0.0.0.0:8080/ws)
//
// Type on stdin:  b = short button press, l = long press (reset; stops while running),
//                 m = toggle "mute" (drop replies to test ack retries), v 3650 = battery mV, q = quit.

import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.Json
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.system.exitProcess

private const val ARM_TIMEOUT_US = 25_000_000L

private enum class TimerState { IDLE, ARMING, RUNNING }

private object Esp {
    val lock = Mutex()
    val clients = CopyOnWriteArrayList<DefaultWebSocketSession>()
    var state = TimerState.IDLE
    var startTs = 0L
    var lastResult = 0L
    var lastStopTs = 0L
    var hasResult = false
    var preroll = true
    var armDeadline = 0L

    @Volatile var muted = false
    @Volatile var batteryMv = 3950

    fun nowUs() = System.nanoTime() / 1000

    suspend fun send(to: DefaultWebSocketSession?, msg: JsonObject) {
        if (muted) return println("  (muted) $msg")
        val text = msg.toString()
        println("-> ${if (to == null) "all" else "one"}: $text")
        (if (to == null) clients.toList() else listOf(to)).forEach { runCatching { it.send(Frame.Text(text)) } }
    }

    suspend fun state(to: DefaultWebSocketSession?, reqId: Long?) = send(to, buildJsonObject {
        put("type", "state")
        put("running", state == TimerState.RUNNING)
        put("arming", state == TimerState.ARMING)
        put("preroll", preroll)
        put("startTs", startTs)
        put("now", nowUs())
        if (hasResult && state != TimerState.RUNNING) put("lastResult", lastResult)
        if (reqId != null) put("reqId", reqId)
    })

    suspend fun start(ts: Long, client: DefaultWebSocketSession?, reqId: Long?) {
        val changed = state != TimerState.RUNNING
        if (changed) { startTs = ts; hasResult = false; state = TimerState.RUNNING }
        val msg = buildJsonObject { put("type", "started"); put("ts", startTs); if (reqId != null) put("reqId", reqId) }
        // Already running: re-ack the original start to the requester only.
        send(if (changed) null else client, msg)
    }

    suspend fun stop(ts: Long, client: DefaultWebSocketSession?, reqId: Long?) {
        when {
            state == TimerState.RUNNING -> {
                val elapsed = maxOf(0, ts - startTs)
                lastResult = elapsed; lastStopTs = ts; hasResult = true; state = TimerState.IDLE
                send(null, buildJsonObject {
                    put("type", "stopped"); put("ts", ts); put("elapsed_us", elapsed); if (reqId != null) put("reqId", reqId)
                })
            }
            state == TimerState.ARMING -> {
                state = TimerState.IDLE
                send(null, buildJsonObject { put("type", "armCancel") })
            }
            hasResult -> send(client, buildJsonObject {
                put("type", "stopped"); put("ts", lastStopTs); put("elapsed_us", lastResult); if (reqId != null) put("reqId", reqId)
            })
        }
    }

    suspend fun reset(reqId: Long?) {
        val wasArming = state == TimerState.ARMING
        state = TimerState.IDLE; startTs = 0; lastResult = 0; lastStopTs = 0; hasResult = false
        if (wasArming) send(null, buildJsonObject { put("type", "armCancel") })
        send(null, buildJsonObject { put("type", "reset"); if (reqId != null) put("reqId", reqId) })
    }

    suspend fun armCancel() {
        if (state != TimerState.ARMING) return
        state = TimerState.IDLE
        send(null, buildJsonObject { put("type", "armCancel") })
    }

    suspend fun button() {
        val ts = nowUs()
        when (state) {
            TimerState.RUNNING -> stop(ts, null, null)
            TimerState.ARMING -> armCancel()
            TimerState.IDLE -> when {
                hasResult -> println("  result showing: short press ignored (long press resets)")
                preroll && clients.isNotEmpty() -> {
                    state = TimerState.ARMING
                    armDeadline = nowUs() + ARM_TIMEOUT_US
                    send(null, buildJsonObject { put("type", "armRequest") })
                }
                else -> start(ts, null, null)
            }
        }
    }

    /** Long press: reset — except while running, where every press is the stop (like the firmware). */
    suspend fun longPress() {
        if (state == TimerState.RUNNING) stop(nowUs(), null, null) else reset(null)
    }

    suspend fun handle(client: DefaultWebSocketSession, text: String) {
        val doc = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val cmd = doc["cmd"]?.jsonPrimitive?.content ?: return
        val reqId = doc["reqId"]?.jsonPrimitive?.longOrNull
        if (cmd == "ping") {
            return send(client, buildJsonObject {
                put("type", "pong"); put("id", doc["id"]!!.jsonPrimitive.long); put("esp", nowUs())
            })
        }
        println("<- $text")
        val ts = nowUs()
        when (cmd) {
            "start" -> start(ts, client, reqId)
            "stop" -> stop(ts, client, reqId)
            "reset" -> reset(reqId)
            "setPreroll" -> {
                preroll = doc["value"]?.jsonPrimitive?.boolean ?: false
                send(null, buildJsonObject { put("type", "preroll"); put("value", preroll); if (reqId != null) put("reqId", reqId) })
            }
            "getState" -> state(client, reqId)
            "arming" -> if (state != TimerState.RUNNING) { state = TimerState.ARMING; armDeadline = nowUs() + ARM_TIMEOUT_US }
            "armCancel" -> armCancel()
            "getBattery" -> send(client, buildJsonObject {
                put("type", "battery"); put("mv", batteryMv); if (reqId != null) put("reqId", reqId)
            })
        }
    }
}

fun main() {
    val server = embeddedServer(CIO, port = 8080, host = "0.0.0.0") {
        install(WebSockets)
        routing {
            webSocket("/ws") {
                Esp.clients += this
                println("client connected (${Esp.clients.size})")
                Esp.lock.withLock { Esp.state(this, null) }
                try {
                    for (frame in incoming) {
                        if (frame is Frame.Text) {
                            val text = frame.readText()
                            Esp.lock.withLock { Esp.handle(this, text) }
                        }
                    }
                } finally {
                    Esp.clients -= this
                    println("client disconnected (${Esp.clients.size})")
                }
            }
        }
    }.start(wait = false)
    println("Fake ESP on ws://0.0.0.0:8080/ws — b=button, l=long press, m=mute, v <mV>=battery, q=quit")

    runBlocking {
        // Arm-timeout backstop, like the firmware's loop().
        launch(Dispatchers.Default) {
            while (true) {
                delay(200)
                Esp.lock.withLock { if (Esp.state == TimerState.ARMING && Esp.nowUs() > Esp.armDeadline) Esp.armCancel() }
            }
        }
        launch(Dispatchers.IO) {
            while (true) {
                val line = readlnOrNull()?.trim() ?: break
                if (line.startsWith("v ")) {
                    line.removePrefix("v ").trim().toIntOrNull()?.let { Esp.batteryMv = it; println("battery = $it mV") }
                    continue
                }
                when (line) {
                    "b" -> Esp.lock.withLock { Esp.button() }
                    "l" -> Esp.lock.withLock { Esp.longPress() }
                    "m" -> { Esp.muted = !Esp.muted; println("muted = ${Esp.muted}") }
                    "q" -> { server.stop(); exitProcess(0) }
                }
            }
        }
    }
}

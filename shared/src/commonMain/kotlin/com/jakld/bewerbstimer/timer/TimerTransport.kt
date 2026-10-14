package com.jakld.bewerbstimer.timer

import com.jakld.bewerbstimer.createHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Opens text-frame connections to the timer. Abstracted so the controller can be tested without a socket. */
fun interface TimerTransport {
    /** Opens a connection or throws. */
    suspend fun connect(url: String): TransportSession
}

interface TransportSession {
    /** Inbound text frames; completes when the connection closes. */
    val incoming: Flow<String>

    suspend fun send(text: String)

    suspend fun close()
}

class KtorTransport(private val client: HttpClient = createHttpClient().config { install(WebSockets) }) : TimerTransport {
    override suspend fun connect(url: String): TransportSession {
        val session = client.webSocketSession(url)
        return object : TransportSession {
            override val incoming: Flow<String> = flow {
                session.incoming.consumeEach { frame ->
                    if (frame is Frame.Text) emit(frame.readText())
                }
            }

            override suspend fun send(text: String) = session.send(Frame.Text(text))

            override suspend fun close() = session.close()
        }
    }
}

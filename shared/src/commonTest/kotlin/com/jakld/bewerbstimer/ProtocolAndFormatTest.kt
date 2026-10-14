package com.jakld.bewerbstimer

import com.jakld.bewerbstimer.protocol.InboundMessage
import com.jakld.bewerbstimer.protocol.OutboundCommand
import com.jakld.bewerbstimer.protocol.encode
import com.jakld.bewerbstimer.protocol.parseInbound
import com.jakld.bewerbstimer.util.formatElapsed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProtocolAndFormatTest {
    @Test
    fun formatsCentiseconds() {
        assertEquals("0:00.00", formatElapsed(0))
        assertEquals("0:00.00", formatElapsed(-5))
        assertEquals("0:01.23", formatElapsed(1_239_999))
        assertEquals("1:05.07", formatElapsed(65_070_000))
        assertEquals("12:00.00", formatElapsed(720_000_000))
    }

    @Test
    fun encodesCommandsLikeTheFirmwareExpects() {
        assertEquals("""{"cmd":"start","reqId":3}""", encode(OutboundCommand.Start(3)))
        assertEquals("""{"cmd":"setPreroll","value":false,"reqId":7}""", encode(OutboundCommand.SetPreroll(false, 7)))
        assertEquals("""{"cmd":"ping","id":1}""", encode(OutboundCommand.Ping(1)))
        assertEquals("""{"cmd":"arming"}""", encode(OutboundCommand.Arming))
    }

    @Test
    fun parsesFirmwareMessages() {
        assertEquals(
            InboundMessage.Stopped(ts = 10, elapsedUs = 1_500_000, reqId = 2),
            parseInbound("""{"type":"stopped","ts":10,"elapsed_us":1500000,"reqId":2}"""),
        )
        assertEquals(
            InboundMessage.State(running = false, arming = false, preroll = true, startTs = 0, now = 99, lastResult = 42),
            parseInbound("""{"type":"state","running":false,"arming":false,"preroll":true,"startTs":0,"now":99,"lastResult":42}"""),
        )
        assertEquals(InboundMessage.ArmRequest, parseInbound("""{"type":"armRequest"}"""))
        assertEquals(InboundMessage.Started(ts = 5), parseInbound("""{"type":"started","ts":5,"extra":1}"""))
    }

    @Test
    fun dropsMalformedOrUnknownFrames() {
        assertNull(parseInbound("not json"))
        assertNull(parseInbound("""{"type":"bogus"}"""))
        assertNull(parseInbound("""{"no":"type"}"""))
    }
}

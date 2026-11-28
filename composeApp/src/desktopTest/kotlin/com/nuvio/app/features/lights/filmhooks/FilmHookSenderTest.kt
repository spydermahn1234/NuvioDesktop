package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import java.io.IOException
import java.net.DatagramPacket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FilmHookSenderTest {
    private class Sent(val text: String, val host: String, val port: Int)

    private class FakeSocket(private val fail: Boolean = false) : FilmHookSocket {
        val sent = mutableListOf<Sent>()
        var closed = false

        override fun send(packet: DatagramPacket) {
            if (fail) throw IOException("network unreachable")
            val bytes = packet.data.copyOfRange(packet.offset, packet.offset + packet.length)
            sent += Sent(bytes.decodeToString(), packet.address.hostAddress, packet.port)
        }

        override fun close() { closed = true }
    }

    @Test
    fun sendsThreeIdenticalPacketsToTheBroadcastPort() {
        val socket = FakeSocket()
        val pauses = mutableListOf<Long>()
        val line = FilmHookMessage(FilmHookEvent.START, 1, FilmHookKind.Film, "tmdb:603", 0, "The Matrix").encode()

        FilmHookBroadcast(open = { socket }, pause = { pauses += it }).send(line)

        assertEquals(3, socket.sent.size)
        for (packet in socket.sent) {
            assertEquals(line, packet.text)
            assertEquals("255.255.255.255", packet.host)
            assertEquals(47331, packet.port)
        }
        assertEquals(listOf(150L, 150L), pauses)
        assertTrue(socket.closed)
    }

    @Test
    fun aFailingSocketDoesNotThrow() {
        val socket = FakeSocket(fail = true)
        FilmHookBroadcast(open = { socket }, pause = {}).send("NUVIO1 END seq=2 kind=film id= t=5 title=")
        assertTrue(socket.closed)

        FilmHookBroadcast(open = { throw IOException("no socket") }, pause = {}).send("NUVIO1 END seq=3 kind=film id= t=5 title=")
    }
}

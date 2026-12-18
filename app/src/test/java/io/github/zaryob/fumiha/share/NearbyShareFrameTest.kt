package io.github.zaryob.fumiha.share

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

/** The frames iOS writes and reads (NearbyShare.swift) are byte for byte these. */
class NearbyShareFrameTest {
    private val key = ByteArray(32) { it.toByte() }

    @Test
    fun framesAreTheSameOnBothPlatforms() {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        val sealer = NearbyShare.Sealer(key)
        sealer.write(out, "Fumiha".toByteArray())
        sealer.write(out, ByteArray(0))
        val hex = bytes.toByteArray().joinToString("") { "%02x".format(it) }
        println("FRAMES $hex")
        assertEquals(EXPECTED, hex)
        val reader = NearbyShare.Sealer(key)
        val input = DataInputStream(ByteArrayInputStream(bytes.toByteArray()))
        assertEquals("Fumiha", String(reader.read(input)))
        assertEquals(0, reader.read(input).size)
    }

    companion object {
        const val EXPECTED = "0000001648c9d8b7dd4d642c6bb0db83d4384a75a8dbd61cead300000010367ef8288831557408e102950a16e26a"
    }
}

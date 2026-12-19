package io.github.zaryob.fumiha.share

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    @Test
    fun eachConnectionHasAKeyOfItsOwnTheSameOnBothPlatforms() {
        val salt = ByteArray(NearbyShare.SALT) { (0xa0 + it).toByte() }
        val session = NearbyShare.sessionKey(key, salt)
        assertEquals(SESSION, session.joinToString("") { "%02x".format(it) })
        val other = NearbyShare.sessionKey(key, salt.copyOf().also { it[0] = 0 })
        assertNotEquals(SESSION, other.joinToString("") { "%02x".format(it) })
    }

    companion object {
        /** HKDF-SHA256 of the key 00..1f with the salt a0..af and "fumiha nearby", as RFC 5869 and CryptoKit give it. */
        const val SESSION = "7f6c9a8b16342577b87b38af01ed54f748698731048b303037d2bf1773287977"
        const val EXPECTED = "0000001648c9d8b7dd4d642c6bb0db83d4384a75a8dbd61cead300000010367ef8288831557408e102950a16e26a"
    }
}

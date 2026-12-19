package io.github.zaryob.fumiha

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.share.NearbyShare
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.Socket
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** A book sent to this same device twice, over its own Wi-Fi address. */
@RunWith(AndroidJUnit4::class)
class NearbyShareLoopTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun everyConnectionGetsItsOwnKeyAndTheWholeBook() {
        val book = ByteArray(300_000) { (it * 31 + it / 7).toByte() }
        val header = JSONObject().put("name", "loop.txt").put("format", "TXT").put("size", book.size)
        val sender = NearbyShare.Sender(context, header, { ByteArrayInputStream(book) }, {})
        val text = sender.start()
        assumeNotNull(text)
        try {
            val link = NearbyShare.parse(Uri.parse(text))!!
            repeat(2) {
                NearbyShare.Receiver(context, link).use { receiver ->
                    assertEquals("loop.txt", receiver.open().getString("name"))
                    val out = ByteArrayOutputStream()
                    receiver.copyTo(out, book.size.toLong())
                    assertArrayEquals(book, out.toByteArray())
                }
            }
            fun salt() = Socket(link.host, link.port).use { socket ->
                socket.getOutputStream().apply { write(NearbyShare.GREETING.toByteArray()); flush() }
                ByteArray(NearbyShare.SALT).also { DataInputStream(socket.getInputStream()).readFully(it) }
            }
            assertFalse(salt().contentEquals(salt()))
        } finally {
            sender.stop()
        }
    }
}

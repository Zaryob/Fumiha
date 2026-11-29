package io.github.zaryob.fumiha.djvu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random

class DjvuDecoderTest {

    // ---- ZP / BZZ round trips with test-only encoders --------------------------------------

    @Test
    fun zpRoundTripAdaptiveAndRawBits() {
        val rnd = Random(42)
        val n = 20000
        val bits = IntArray(n)
        val ctxIdx = IntArray(n)
        val kinds = IntArray(n) // 0 adaptive, 1 raw, 2 iw
        for (i in 0 until n) {
            kinds[i] = if (i % 7 == 3) 1 else if (i % 11 == 5) 2 else 0
            ctxIdx[i] = rnd.nextInt(4)
            // Skewed sources so contexts actually adapt.
            bits[i] = if (rnd.nextInt(100) < 8 + ctxIdx[i] * 25) 1 else 0
        }
        val enc = ZpEncoder()
        val ectx = ByteArray(4)
        for (i in 0 until n) when (kinds[i]) {
            0 -> enc.encode(bits[i], ectx, ctxIdx[i])
            1 -> enc.encodeRaw(bits[i])
            else -> enc.encodeIW(bits[i])
        }
        val data = enc.finish()
        val dec = ZpDecoder(data, 0, data.size)
        val dctx = ByteArray(4)
        for (i in 0 until n) {
            val b = when (kinds[i]) {
                0 -> dec.decode(dctx, ctxIdx[i])
                1 -> dec.decodeRaw()
                else -> dec.decodeIW()
            }
            assertEquals("bit $i", bits[i], b)
        }
        assertArrayEquals(ectx, dctx)
        assertTrue("adaptive coding should compress skewed bits", data.size < n / 8)
    }

    @Test
    fun bzzRoundTrip() {
        val samples = listOf(
            "a".toByteArray(),
            "hello hello hello, bzz world".toByteArray(),
            ByteArray(5000) { (it * 31 % 251).toByte() },
            ByteArray(3000) { if (it % 3 == 0) 0 else 'x'.code.toByte() },
            "Alice was beginning to get very tired of sitting by her sister on the bank".repeat(20).toByteArray(),
        )
        for (s in samples) {
            val z = BzzTestEncoder.encode(s)
            assertArrayEquals(s, Bzz.decode(z))
        }
    }

    @Test
    fun zpTableHasStandardShape() {
        // 251 meaningful states; state 0 starts at p = 1/2 and the last states point inside the table.
        assertEquals(0x8000, ZpDecoder.P[0])
        assertEquals(84, ZpDecoder.UP[0])
        assertEquals(145, ZpDecoder.DN[0])
        assertEquals(0x481a, ZpDecoder.P[250])
        assertEquals(0, ZpDecoder.P[251])
        for (i in 0..250) assertTrue(ZpDecoder.UP[i] in 0..250 && ZpDecoder.DN[i] in 0..250)
    }

    // ---- hand-built IFF documents --------------------------------------------------------

    @Test
    fun singlePageWithTextAndAnnotations() {
        val text = "hi you"
        val txta = ByteArrayOutputStream().apply {
            write24(text.length); write(text.toByteArray())
            write(1) // version
            // page zone 0,0 100x50, text 0..6, 2 children
            zone(1, 0, 0, 100, 50, 0, 6, 2)
            // word "hi": relative to parent: x=10, y = parent.ymax-(y+h) -> encode y so that ymin=30
            zone(6, 10, 50 - (30 + 10), 20, 10, 0, 2, 0)
            // word "you": relative to previous (xmax=30, ymin=30): x = 40-30, y = 0
            zone(6, 10, 0, 25, 10, 1, 3, 0)
        }.toByteArray()
        val anta = "(metadata (Title \"Hello \\\"World\\\"\") (author \"Lewis\"))".toByteArray()
        val form = form("DJVU", chunk("INFO", info(100, 50, 300, 1)) + chunk("TXTa", txta) + chunk("ANTa", anta))
        val f = tempFile("AT&T".toByteArray() + form)
        DjvuFile(f).use { d ->
            assertEquals(1, d.pageCount)
            assertEquals(DjvuPageInfo(100, 50, 300, 0), d.pageInfo(0))
            val px = d.render(0, 0.5f, 0, 0, 50, 25)
            assertTrue(px.all { it == -1 })
            val t = d.pageText(0)!!
            assertEquals(text, t.text)
            assertEquals(listOf(DjvuWord("hi", 0, 10, 10, 30, 20), DjvuWord("you", 3, 40, 10, 65, 20)), t.words)
            assertEquals(mapOf("title" to "Hello \"World\"", "author" to "Lewis"), d.metadata())
            assertTrue(d.outline().isEmpty())
        }
    }

    @Test
    fun bundledDocumentWithDirectoryAndOutline() {
        val p1 = form("DJVU", chunk("INFO", info(200, 300, 150, 1)))
        val p2 = form("DJVU", chunk("INFO", info(300, 200, 600, 5)))
        val ids = listOf("p0001.djvu", "p0002.djvu")
        // Directory: compute offsets after we know the DIRM size.
        fun dirm(offsets: List<Int>): ByteArray {
            val head = ByteArrayOutputStream().apply {
                write(0x81); write16(ids.size)
                for (o in offsets) write32(o)
            }.toByteArray()
            val body = ByteArrayOutputStream().apply {
                write24(p1.size); write24(p2.size)
                write(0x41); write(0x41) // page, has title
                write(ids[0].toByteArray()); write(0); write("one".toByteArray()); write(0)
                write(ids[1].toByteArray()); write(0); write("two".toByteArray()); write(0)
            }.toByteArray()
            return head + BzzTestEncoder.encode(body)
        }
        val navBody = ByteArrayOutputStream().apply {
            write16(3)
            bookmark(1, "Chapter 1", "#1")
            bookmark(0, "Section", "#two")
            bookmark(0, "Elsewhere", "http://example.com")
        }.toByteArray()
        val nav = chunk("NAVM", BzzTestEncoder.encode(navBody))
        val probe = chunk("DIRM", dirm(listOf(0, 0)))
        val first = 4 + 12 + probe.size + nav.size
        val dirmChunk = chunk("DIRM", dirm(listOf(first, first + p1.size + (p1.size and 1))))
        val doc = form("DJVM", dirmChunk + nav + pad(p1) + p2)
        val f = tempFile("AT&T".toByteArray() + doc)
        DjvuFile(f).use { d ->
            assertEquals(2, d.pageCount)
            assertEquals(DjvuPageInfo(200, 300, 150, 0), d.pageInfo(0))
            assertEquals(DjvuPageInfo(200, 300, 600, 90), d.pageInfo(1))
            assertEquals(
                listOf(DjvuBookmark("Chapter 1", 1, 0), DjvuBookmark("Section", 2, 1), DjvuBookmark("Elsewhere", -1, 0)),
                d.outline(),
            )
            assertNull(d.pageText(1))
            assertEquals(20 * 30, d.render(1, 0.1f, 0, 0, 20, 30).size)
        }
    }

    @Test(expected = DjvuFormatException::class)
    fun indirectDocumentsAreRejected() {
        val body = BzzTestEncoder.encode(ByteArray(0) + byteArrayOf(0, 0, 0, 1, 'a'.code.toByte(), 0))
        val dirm = byteArrayOf(0x01, 0, 1) + body
        tempFile("AT&T".toByteArray() + form("DJVM", chunk("DIRM", dirm))).let { DjvuFile(it).close() }
    }

    // ---- the real sample -----------------------------------------------------------------

    private val sample: File? = System.getenv("DJVU_SAMPLE")?.let { File(it) }?.takeIf { it.isFile }

    @Test
    fun sampleDecodesEveryLayer() {
        val f = sample
        assumeTrue("sample not present", f != null)
        DjvuFile(f!!).use { d ->
            assertTrue(d.pageCount > 10)
            val info = d.pageInfo(0)
            assertTrue(info.width > 1000 && info.dpi > 0)
            for (i in listOf(0, 1, 9, d.pageCount / 2)) {
                val l = d.layers(i)
                val px = d.render(i, 0.25f, 0, 0, (info.width * 0.25f).toInt(), (info.height * 0.25f).toInt())
                assertTrue(px.isNotEmpty())
                assertTrue("page $i bg", l.bg != null)
            }
            assertTrue("warnings: ${d.warnings}", d.warnings.isEmpty())
            // A text page: dark pixels should exist and the text layer should have words.
            val t = (1 until d.pageCount).asSequence().mapNotNull { d.pageText(it) }.first { it.words.size > 20 }
            assertTrue(t.text.isNotBlank())
            d.outline()
            d.metadata()
        }
    }

    @Test
    fun dumpSampleRenders() {
        val f = sample
        val dir = System.getenv("DJVU_DUMP_DIR")
        assumeTrue(f != null && dir != null)
        DjvuDumper.dump(f!!, File(dir!!))
    }

    // ---- helpers -------------------------------------------------------------------------

    private fun tempFile(bytes: ByteArray): File = File.createTempFile("djvu", ".djvu").apply {
        deleteOnExit(); writeBytes(bytes)
    }

    private fun info(w: Int, h: Int, dpi: Int, flags: Int) =
        byteArrayOf((w shr 8).toByte(), w.toByte(), (h shr 8).toByte(), h.toByte(), 24, 0, dpi.toByte(), (dpi shr 8).toByte(), 22, flags.toByte())

    private fun chunk(id: String, data: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(id.toByteArray()); o.write32(data.size); o.write(data)
        if (data.size and 1 != 0) o.write(0)
        return o.toByteArray()
    }

    private fun pad(b: ByteArray) = if (b.size and 1 != 0) b + byteArrayOf(0) else b

    private fun form(type: String, body: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        o.write("FORM".toByteArray()); o.write32(body.size + 4); o.write(type.toByteArray()); o.write(body)
        return o.toByteArray()
    }

    private fun ByteArrayOutputStream.write16(v: Int) { write(v shr 8); write(v) }
    private fun ByteArrayOutputStream.write24(v: Int) { write(v shr 16); write(v shr 8); write(v) }
    private fun ByteArrayOutputStream.write32(v: Int) { write(v shr 24); write(v shr 16); write(v shr 8); write(v) }

    private fun ByteArrayOutputStream.zone(type: Int, x: Int, y: Int, w: Int, h: Int, ts: Int, tl: Int, kids: Int) {
        write(type)
        write16(x + 0x8000); write16(y + 0x8000); write16(w + 0x8000); write16(h + 0x8000)
        write16(ts + 0x8000); write24(tl); write24(kids)
    }

    private fun ByteArrayOutputStream.bookmark(kids: Int, title: String, url: String) {
        write(kids)
        title.toByteArray().let { write24(it.size); write(it) }
        url.toByteArray().let { write24(it.size); write(it) }
    }
}

/** Test-only port of djvulibre's ZP encoder, to round-trip the decoder. */
internal class ZpEncoder {
    private var a = 0
    private var subend = 0
    private var buffer = 0xffffff
    private var nrun = 0
    private var delay = 25
    private var byte = 0
    private var scount = 0
    private val out = ByteArrayOutputStream()

    private fun outbit(bit: Int) {
        if (delay > 0) {
            if (delay < 0xff) delay--
        } else {
            byte = (byte shl 1) or bit
            if (++scount == 8) {
                out.write(byte and 0xff)
                scount = 0
                byte = 0
            }
        }
    }

    private fun zemit(bIn: Int) {
        buffer = (buffer shl 1) + bIn
        val b = buffer ushr 24
        buffer = buffer and 0xffffff
        when (b) {
            1 -> { outbit(1); while (nrun-- > 0) outbit(0); nrun = 0 }
            0xff -> { outbit(0); while (nrun-- > 0) outbit(1); nrun = 0 }
            0 -> nrun++
            else -> error("zemit $b")
        }
    }

    private fun export() {
        zemit(1 - (subend shr 15))
        subend = (subend shl 1) and 0xffff
        a = (a shl 1) and 0xffff
    }

    fun encode(bit: Int, ctx: ByteArray, i: Int) {
        val st = ctx[i].toInt() and 0xff
        var z = a + ZpDecoder.P[st]
        if (bit != (st and 1)) {
            val d = 0x6000 + ((z + a) ushr 2)
            if (z > d) z = d
            ctx[i] = ZpDecoder.DN[st].toByte()
            z = 0x10000 - z
            subend += z
            a += z
            while (a >= 0x8000) export()
        } else if (z >= 0x8000) {
            val d = 0x6000 + ((z + a) ushr 2)
            if (z > d) z = d
            if (a >= ZpDecoder.M[st]) ctx[i] = ZpDecoder.UP[st].toByte()
            a = z
            if (a >= 0x8000) export()
        } else {
            a = z
        }
    }

    private fun simple(bit: Int, zIn: Int) {
        var z = zIn
        if (bit != 0) {
            z = 0x10000 - z
            subend += z
            a += z
            while (a >= 0x8000) export()
        } else {
            a = z
            if (a >= 0x8000) export()
        }
    }

    fun encodeRaw(bit: Int) = simple(bit, 0x8000 + (a ushr 1))
    fun encodeIW(bit: Int) = simple(bit, 0x8000 + ((a + a + a) ushr 3))

    fun finish(): ByteArray {
        subend = if (subend > 0x8000) 0x10000 else if (subend > 0) 0x8000 else 0
        while (buffer != 0xffffff || subend != 0) {
            zemit(1 - (subend shr 15))
            subend = (subend shl 1) and 0xffff
        }
        outbit(1)
        while (nrun-- > 0) outbit(0)
        nrun = 0
        while (scount > 0) outbit(1)
        delay = 0xff
        return out.toByteArray()
    }
}

/** Test-only BZZ encoder (naive suffix sort), mirroring the decoder's MTF model. */
internal object BzzTestEncoder {
    fun encode(data: ByteArray): ByteArray {
        val zp = ZpEncoder()
        val ctx = ByteArray(300)
        if (data.isNotEmpty()) block(zp, ctx, data)
        raw(zp, 24, 0)
        return zp.finish()
    }

    private fun raw(zp: ZpEncoder, bits: Int, x: Int) {
        for (b in bits - 1 downTo 0) zp.encodeRaw((x shr b) and 1)
    }

    private fun binary(zp: ZpEncoder, ctx: ByteArray, base: Int, bits: Int, x: Int) {
        var n = 1
        for (b in bits - 1 downTo 0) {
            val bit = (x shr b) and 1
            zp.encode(bit, ctx, base - 1 + n)
            n = (n shl 1) or bit
        }
    }

    private fun block(zp: ZpEncoder, ctx: ByteArray, s: ByteArray) {
        val n = s.size
        val size = n + 1
        // Suffixes of s + marker (marker smallest).
        val idx = (0..n).sortedWith { x, y ->
            var i = x; var j = y
            while (true) {
                if (i == n || j == n) return@sortedWith if (i == n && j == n) 0 else if (i == n) -1 else 1
                val c = (s[i].toInt() and 0xff) - (s[j].toInt() and 0xff)
                if (c != 0) return@sortedWith c
                i++; j++
            }
            @Suppress("UNREACHABLE_CODE") 0
        }
        val bwt = IntArray(size) { r -> val k = idx[r]; if (k == 0) 256 else s[k - 1].toInt() and 0xff }
        raw(zp, 24, size)
        zp.encodeRaw(0) // fshift = 0
        val mtf = IntArray(256) { it }
        val freq = IntArray(4)
        var fadd = 4
        var mtfno = 3
        for (i in 0 until size) {
            val c = bwt[i]
            val ctxid = if (mtfno < 2) mtfno else 2
            mtfno = if (c == 256) 256 else mtf.indexOf(c)
            zp.encode(if (mtfno == 0) 1 else 0, ctx, ctxid)
            if (mtfno != 0) {
                zp.encode(if (mtfno == 1) 1 else 0, ctx, 3 + ctxid)
                if (mtfno != 1) {
                    var cx = 6
                    var bits = 1
                    var baseNo = 2
                    var done = false
                    while (bits <= 7) {
                        val hit = mtfno in baseNo until baseNo * 2
                        zp.encode(if (hit) 1 else 0, ctx, cx)
                        if (hit) { binary(zp, ctx, cx + 1, bits, mtfno - baseNo); done = true; break }
                        cx += 1 + (1 shl bits) - 1
                        baseNo = baseNo shl 1
                        bits++
                    }
                    if (!done) continue // marker
                }
            }
            fadd += fadd shr 0
            if (fadd > 0x10000000) {
                fadd = fadd shr 24
                for (k in 0 until 4) freq[k] = freq[k] shr 24
            }
            var fc = fadd
            if (mtfno < 4) fc += freq[mtfno]
            var k = mtfno
            while (k >= 4) { mtf[k] = mtf[k - 1]; k-- }
            while (k > 0 && fc >= freq[k - 1]) { mtf[k] = mtf[k - 1]; freq[k] = freq[k - 1]; k-- }
            mtf[k] = c
            freq[k] = fc
        }
    }
}

/** Visual check helper: renders sample pages to PNG (with word boxes) and prints timings. */
internal object DjvuDumper {
    fun dump(file: File, dir: File) {
        dir.mkdirs()
        val pagesEnv = System.getenv("DJVU_PAGES")
        val scale = (System.getenv("DJVU_SCALE") ?: "0.35").toFloat()
        DjvuFile(file).use { d ->
            println("pages=${d.pageCount} metadata=${d.metadata()}")
            println("outline=${d.outline().take(30)}")
            val pages = pagesEnv?.split(',')?.map { it.trim().toInt() } ?: listOf(0, 1, 9, 10, 20)
            for (p in pages) {
                if (p >= d.pageCount) continue
                val info = d.pageInfo(p)
                val t0 = System.nanoTime()
                d.layers(p)
                val t1 = System.nanoTime()
                val win = System.getenv("DJVU_WINDOW")?.split(',')?.map { it.trim().toInt() }
                val w = win?.get(2) ?: (info.width * scale).toInt()
                val h = win?.get(3) ?: (info.height * scale).toInt()
                val px = d.render(p, scale, win?.get(0) ?: 0, win?.get(1) ?: 0, w, h)
                val t2 = System.nanoTime()
                val text = d.pageText(p)
                println("page $p $info decode=${(t1 - t0) / 1_000_000}ms render(${w}x$h)=${(t2 - t1) / 1_000_000}ms words=${text?.words?.size}")
                val tag = System.getenv("DJVU_TAG") ?: ""
                writePng(File(dir, "page$p$tag.png"), px, w, h)
                if (win != null) continue
                if (text != null && text.words.isNotEmpty()) {
                    val boxed = px.copyOf()
                    for (wd in text.words) {
                        val x0 = (wd.left * scale).toInt().coerceIn(0, w - 1)
                        val x1 = (wd.right * scale).toInt().coerceIn(0, w - 1)
                        val y0 = (wd.top * scale).toInt().coerceIn(0, h - 1)
                        val y1 = (wd.bottom * scale).toInt().coerceIn(0, h - 1)
                        for (x in x0..x1) { boxed[y0 * w + x] = 0xffff0000.toInt(); boxed[y1 * w + x] = 0xffff0000.toInt() }
                        for (y in y0..y1) { boxed[y * w + x0] = 0xffff0000.toInt(); boxed[y * w + x1] = 0xffff0000.toInt() }
                    }
                    writePng(File(dir, "page$p-words.png"), boxed, w, h)
                    println("  text: " + text.text.take(160).replace('\n', ' '))
                }
            }
            println("warnings=${d.warnings}")
        }
    }

    /** Minimal RGB PNG writer (java.awt is not on the Android unit-test classpath). */
    fun writePng(f: File, px: IntArray, w: Int, h: Int) {
        val raw = ByteArray((w * 3 + 1) * h)
        var o = 0
        for (y in 0 until h) {
            raw[o++] = 0
            for (x in 0 until w) {
                val v = px[y * w + x]
                raw[o++] = (v shr 16).toByte(); raw[o++] = (v shr 8).toByte(); raw[o++] = v.toByte()
            }
        }
        val z = java.io.ByteArrayOutputStream()
        java.util.zip.DeflaterOutputStream(z).use { it.write(raw) }
        val out = java.io.ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
        fun chunk(type: String, data: ByteArray) {
            val len = data.size
            out.write(byteArrayOf((len shr 24).toByte(), (len shr 16).toByte(), (len shr 8).toByte(), len.toByte()))
            val td = type.toByteArray() + data
            out.write(td)
            val crc = java.util.zip.CRC32().apply { update(td) }.value.toInt()
            out.write(byteArrayOf((crc shr 24).toByte(), (crc shr 16).toByte(), (crc shr 8).toByte(), crc.toByte()))
        }
        val ihdr = byteArrayOf(
            (w shr 24).toByte(), (w shr 16).toByte(), (w shr 8).toByte(), w.toByte(),
            (h shr 24).toByte(), (h shr 16).toByte(), (h shr 8).toByte(), h.toByte(), 8, 2, 0, 0, 0,
        )
        chunk("IHDR", ihdr)
        chunk("IDAT", z.toByteArray())
        chunk("IEND", ByteArray(0))
        f.writeBytes(out.toByteArray())
    }
}

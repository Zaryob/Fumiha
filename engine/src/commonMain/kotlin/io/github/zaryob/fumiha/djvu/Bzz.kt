package io.github.zaryob.fumiha.djvu

/**
 * BZZ: DjVu's general purpose compressor (ZP-coded move-to-front over a Burrows-Wheeler block).
 * Port of djvulibre's BSByteStream decoder. Used for DIRM names, TXTz, ANTz, NAVM, FGbz data.
 */
object Bzz {
    private const val MAX_BLOCK = 4096 * 1024

    fun decode(data: ByteArray, off: Int = 0, len: Int = data.size - off): ByteArray {
        if (len <= 0) return ByteArray(0)
        val zp = ZpDecoder(data, off, off + len)
        val ctx = ByteArray(300)
        var out = ByteArray(maxOf(1024, len * 4))
        var outLen = 0
        var first = true
        while (true) {
            val size = try {
                decodeRaw(zp, 24)
            } catch (e: DjvuFormatException) {
                if (first) throw e else break
            }
            if (size == 0) break
            if (size > MAX_BLOCK) throw DjvuFormatException("BZZ: block too large")
            val block = decodeBlock(zp, ctx, size)
            val n = size - 1
            if (outLen + n > out.size) out = out.copyOf(maxOf(out.size * 2, outLen + n))
            block.copyInto(out, destinationOffset = outLen, startIndex = 0, endIndex = n)
            outLen += n
            first = false
        }
        return out.copyOf(outLen)
    }

    private fun decodeRaw(zp: ZpDecoder, bits: Int): Int {
        var n = 1
        val m = 1 shl bits
        while (n < m) n = (n shl 1) or zp.decodeRaw()
        return n - m
    }

    private fun decodeBinary(zp: ZpDecoder, ctx: ByteArray, base: Int, bits: Int): Int {
        var n = 1
        val m = 1 shl bits
        val c = base - 1
        while (n < m) n = (n shl 1) or zp.decode(ctx, c + n)
        return n - m
    }

    private fun decodeBlock(zp: ZpDecoder, ctx: ByteArray, size: Int): ByteArray {
        val data = ByteArray(size)
        var fshift = 0
        if (zp.decodeRaw() != 0) {
            fshift++
            if (zp.decodeRaw() != 0) fshift++
        }
        val mtf = IntArray(256) { it }
        val freq = IntArray(4)
        var fadd = 4
        var mtfno = 3
        var markerpos = -1
        for (i in 0 until size) {
            val ctxid = if (mtfno < 2) mtfno else 2
            var cx = 0
            if (zp.decode(ctx, cx + ctxid) != 0) {
                mtfno = 0
            } else {
                cx += 3
                if (zp.decode(ctx, cx + ctxid) != 0) {
                    mtfno = 1
                } else {
                    cx += 3
                    var found = false
                    var bits = 1
                    var baseNo = 2
                    while (bits <= 7) {
                        if (zp.decode(ctx, cx) != 0) {
                            mtfno = baseNo + decodeBinary(zp, ctx, cx + 1, bits)
                            found = true
                            break
                        }
                        cx += 1 + (1 shl bits) - 1
                        baseNo = baseNo shl 1
                        bits++
                    }
                    if (!found) {
                        mtfno = 256
                        data[i] = 0
                        markerpos = i
                        continue
                    }
                }
            }
            val c = mtf[mtfno]
            data[i] = c.toByte()
            // Rotate mtf according to empirical frequencies.
            fadd += fadd shr fshift
            if (fadd > 0x10000000) {
                fadd = fadd shr 24
                freq[0] = freq[0] shr 24; freq[1] = freq[1] shr 24
                freq[2] = freq[2] shr 24; freq[3] = freq[3] shr 24
            }
            var fc = fadd
            if (mtfno < 4) fc += freq[mtfno]
            var k = mtfno
            while (k >= 4) { mtf[k] = mtf[k - 1]; k-- }
            while (k > 0 && fc >= freq[k - 1]) {
                mtf[k] = mtf[k - 1]
                freq[k] = freq[k - 1]
                k--
            }
            mtf[k] = c
            freq[k] = fc
        }
        if (markerpos < 1 || markerpos >= size) throw DjvuFormatException("BZZ: corrupt block")
        // Inverse Burrows-Wheeler transform.
        val posn = IntArray(size)
        val count = IntArray(256)
        for (i in 0 until size) {
            if (i == markerpos) continue
            val c = data[i].toInt() and 0xff
            posn[i] = (c shl 24) or (count[c] and 0xffffff)
            count[c]++
        }
        var last = 1
        for (i in 0 until 256) {
            val tmp = count[i]
            count[i] = last
            last += tmp
        }
        var i = 0
        last = size - 1
        while (last > 0) {
            val n = posn[i]
            val c = n ushr 24
            data[--last] = c.toByte()
            i = count[c] + (n and 0xffffff)
        }
        if (i != markerpos) throw DjvuFormatException("BZZ: corrupt block")
        return data
    }
}

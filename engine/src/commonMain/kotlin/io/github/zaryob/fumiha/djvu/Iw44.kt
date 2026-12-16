package io.github.zaryob.fumiha.djvu

/**
 * IW44 wavelet decoder (BG44, FG44, BM44, PM44 chunks), a port of djvulibre's IW44Image decoder.
 * Feed every chunk of one layer, in order, to [decodeChunk]; then [toPlane] reconstructs the image.
 */
internal class Iw44Decoder {
    private var ycodec: Codec? = null
    private var cbcodec: Codec? = null
    private var crcodec: Codec? = null
    private var cslice = 0
    private var cserial = 0
    private var crcbDelay = 0
    private var crcbHalf = false
    var width = 0; private set
    var height = 0; private set

    val isEmpty: Boolean get() = ycodec == null

    fun decodeChunk(data: ByteArray, off: Int, len: Int) {
        if (len < 2) throw DjvuFormatException("IW44: short chunk")
        val end = off + len
        var pos = off
        val serial = data[pos++].toInt() and 0xff
        val slices = data[pos++].toInt() and 0xff
        if (serial != cserial) throw DjvuFormatException("IW44: chunk out of order")
        val nslices = cslice + slices
        if (cserial == 0) {
            if (end - pos < 6) throw DjvuFormatException("IW44: short header")
            val major = data[pos++].toInt() and 0xff
            val minor = data[pos++].toInt() and 0xff
            if ((major and 0x7f) != 1) throw DjvuFormatException("IW44: unsupported version")
            val w = ((data[pos].toInt() and 0xff) shl 8) or (data[pos + 1].toInt() and 0xff)
            val h = ((data[pos + 2].toInt() and 0xff) shl 8) or (data[pos + 3].toInt() and 0xff)
            pos += 4
            var delayByte = 0
            if (minor >= 2) delayByte = data[pos++].toInt() and 0xff
            crcbDelay = 0
            crcbHalf = false
            if (minor >= 2) {
                crcbDelay = delayByte and 0x7f
                crcbHalf = (delayByte and 0x80) == 0
            }
            if (major and 0x80 != 0) crcbDelay = -1
            if (w <= 0 || h <= 0) throw DjvuFormatException("IW44: bad size")
            width = w; height = h
            ycodec = Codec(w, h)
            if (crcbDelay >= 0) {
                cbcodec = Codec(w, h)
                crcodec = Codec(w, h)
            }
        }
        val y = ycodec ?: throw DjvuFormatException("IW44: missing first chunk")
        val zp = ZpDecoder(data, pos, end)
        try {
            var flag = true
            while (flag && cslice < nslices) {
                flag = y.codeSlice(zp)
                val cb = cbcodec
                val cr = crcodec
                if (cb != null && cr != null && crcbDelay <= cslice) {
                    flag = cb.codeSlice(zp) or flag
                    flag = cr.codeSlice(zp) or flag
                }
                cslice++
            }
        } catch (e: DjvuFormatException) {
            // Truncated chunk: keep the precision reached so far, like a progressive viewer.
        }
        cserial++
    }

    /** Reconstructs the image as top-down 0xRRGGBB pixels. */
    fun toPlane(): IntArray {
        val y = ycodec ?: throw DjvuFormatException("IW44: no data")
        val w = width
        val h = height
        val out = IntArray(w * h)
        val yy = y.reconstruct(false)
        val cb = cbcodec
        val cr = crcodec
        if (cb != null && cr != null) {
            val bb = cb.reconstruct(crcbHalf)
            val rr = cr.reconstruct(crcbHalf)
            for (i in 0 until h) {
                val src = i * w
                val dst = (h - 1 - i) * w
                for (j in 0 until w) {
                    val yv = yy[src + j].toInt()
                    val b = bb[src + j].toInt()
                    val r = rr[src + j].toInt()
                    val t1 = b shr 2
                    val t2 = r + (r shr 1)
                    val t3 = yv + 128 - t1
                    val tr = clamp255(yv + 128 + t2)
                    val tg = clamp255(t3 - (t2 shr 1))
                    val tb = clamp255(t3 + (b shl 1))
                    out[dst + j] = (tr shl 16) or (tg shl 8) or tb
                }
            }
        } else {
            for (i in 0 until h) {
                val src = i * w
                val dst = (h - 1 - i) * w
                for (j in 0 until w) {
                    val g = 127 - yy[src + j].toInt()
                    out[dst + j] = (g shl 16) or (g shl 8) or g
                }
            }
        }
        return out
    }

    private fun clamp255(v: Int): Int = if (v < 0) 0 else if (v > 255) 255 else v

    /** One wavelet map (Y, Cb or Cr) and its coding state. */
    private class Codec(val w: Int, val h: Int) {
        val bw = (w + 31) and 31.inv()
        val bh = (h + 31) and 31.inv()
        val nb = (bw / 32) * (bh / 32)
        val coeff = ShortArray(nb * 1024)

        var curband = 0
        var curbit = 1
        val quantLo = IntArray(16)
        val quantHi = IntArray(10)
        val ctxStart = ByteArray(32)
        val ctxBucket = ByteArray(10 * 8)
        val ctxMant = ByteArray(1)
        val ctxRoot = ByteArray(1)
        val coeffstate = IntArray(256)
        val bucketstate = IntArray(16)

        init {
            var i = 0
            var q = 0
            while (i < 4) quantLo[i++] = IW_QUANT[q++]
            for (j in 0 until 4) quantLo[i++] = IW_QUANT[q]
            q++
            for (j in 0 until 4) quantLo[i++] = IW_QUANT[q]
            q++
            for (j in 0 until 4) quantLo[i++] = IW_QUANT[q]
            q++
            quantHi[0] = 0
            for (j in 1 until 10) quantHi[j] = IW_QUANT[q++]
        }

        fun codeSlice(zp: ZpDecoder): Boolean {
            if (curbit < 0) return false
            if (!isNullSlice(curband)) {
                val fbucket = BAND_START[curband]
                val nbucket = BAND_SIZE[curband]
                for (blockno in 0 until nb) decodeBuckets(zp, curband, blockno * 1024, fbucket, nbucket)
            }
            return finishCodeSlice()
        }

        private fun finishCodeSlice(): Boolean {
            quantHi[curband] = quantHi[curband] shr 1
            if (curband == 0) for (i in 0 until 16) quantLo[i] = quantLo[i] shr 1
            if (++curband >= 10) {
                curband = 0
                curbit += 1
                if (quantHi[9] == 0) {
                    curbit = -1
                    return false
                }
            }
            return true
        }

        private fun isNullSlice(band: Int): Boolean {
            if (band == 0) {
                var isNull = true
                for (i in 0 until 16) {
                    val threshold = quantLo[i]
                    coeffstate[i] = ZERO
                    if (threshold > 0 && threshold < 0x8000) {
                        coeffstate[i] = UNK
                        isNull = false
                    }
                }
                return isNull
            }
            val threshold = quantHi[band]
            return !(threshold > 0 && threshold < 0x8000)
        }

        private fun decodePrepare(fbucket: Int, nbucket: Int, blk: Int): Int {
            var bbstate = 0
            val c = coeff
            if (fbucket != 0) {
                var cs = 0
                for (buckno in 0 until nbucket) {
                    var bstatetmp = 0
                    val pc = blk + (fbucket + buckno) * 16
                    for (i in 0 until 16) {
                        val st = if (c[pc + i].toInt() != 0) ACTIVE else UNK
                        coeffstate[cs + i] = st
                        bstatetmp = bstatetmp or st
                    }
                    bucketstate[buckno] = bstatetmp
                    bbstate = bbstate or bstatetmp
                    cs += 16
                }
            } else {
                for (i in 0 until 16) {
                    var st = coeffstate[i]
                    if (st != ZERO) st = if (c[blk + i].toInt() != 0) ACTIVE else UNK
                    coeffstate[i] = st
                    bbstate = bbstate or st
                }
                bucketstate[0] = bbstate
            }
            return bbstate
        }

        private fun decodeBuckets(zp: ZpDecoder, band: Int, blk: Int, fbucket: Int, nbucket: Int) {
            var bbstate = decodePrepare(fbucket, nbucket, blk)
            val c = coeff
            if (nbucket < 16 || (bbstate and ACTIVE) != 0) {
                bbstate = bbstate or NEW
            } else if ((bbstate and UNK) != 0) {
                if (zp.decode(ctxRoot, 0) != 0) bbstate = bbstate or NEW
            }
            if ((bbstate and NEW) != 0) {
                for (buckno in 0 until nbucket) {
                    if ((bucketstate[buckno] and UNK) != 0) {
                        var ctx = 0
                        if (band > 0) {
                            val k = (fbucket + buckno) shl 2
                            val b = blk + k // parent coefficients k..k+3 of this block
                            if (c[b].toInt() != 0) ctx++
                            if (c[b + 1].toInt() != 0) ctx++
                            if (c[b + 2].toInt() != 0) ctx++
                            if (ctx < 3 && c[b + 3].toInt() != 0) ctx++
                        }
                        if ((bbstate and ACTIVE) != 0) ctx = ctx or 4
                        if (zp.decode(ctxBucket, band * 8 + ctx) != 0) bucketstate[buckno] = bucketstate[buckno] or NEW
                    }
                }
            }
            if ((bbstate and NEW) != 0) {
                var thres = quantHi[band]
                var cs = 0
                for (buckno in 0 until nbucket) {
                    if ((bucketstate[buckno] and NEW) != 0) {
                        val pc = blk + (fbucket + buckno) * 16
                        var gotcha = 0
                        for (i in 0 until 16) if ((coeffstate[cs + i] and UNK) != 0) gotcha++
                        for (i in 0 until 16) {
                            if ((coeffstate[cs + i] and UNK) != 0) {
                                if (band == 0) thres = quantLo[i]
                                var ctx = if (gotcha >= 7) 7 else gotcha
                                if ((bucketstate[buckno] and ACTIVE) != 0) ctx = ctx or 8
                                if (zp.decode(ctxStart, ctx) != 0) {
                                    coeffstate[cs + i] = coeffstate[cs + i] or NEW
                                    val halfthres = thres shr 1
                                    val cf = thres + halfthres - (halfthres shr 2)
                                    c[pc + i] = (if (zp.decodeIW() != 0) -cf else cf).toShort()
                                }
                                if ((coeffstate[cs + i] and NEW) != 0) gotcha = 0
                                else if (gotcha > 0) gotcha--
                            }
                        }
                    }
                    cs += 16
                }
            }
            if ((bbstate and ACTIVE) != 0) {
                var thres = quantHi[band]
                var cs = 0
                for (buckno in 0 until nbucket) {
                    if ((bucketstate[buckno] and ACTIVE) != 0) {
                        val pc = blk + (fbucket + buckno) * 16
                        for (i in 0 until 16) {
                            if ((coeffstate[cs + i] and ACTIVE) != 0) {
                                val orig = c[pc + i].toInt()
                                var cf = if (orig < 0) -orig else orig
                                if (band == 0) thres = quantLo[i]
                                if (cf <= 3 * thres) {
                                    cf += thres shr 2
                                    cf = if (zp.decode(ctxMant, 0) != 0) cf + (thres shr 1) else cf - thres + (thres shr 1)
                                } else {
                                    cf = if (zp.decodeIW() != 0) cf + (thres shr 1) else cf - thres + (thres shr 1)
                                }
                                c[pc + i] = (if (orig > 0) cf else -cf).toShort()
                            }
                        }
                    }
                    cs += 16
                }
            }
        }

        /** Inverse wavelet transform; returns signed 8-bit samples, row 0 = bottom (djvulibre order). */
        fun reconstruct(half: Boolean): ByteArray {
            val data = ShortArray(bw * bh)
            val c = coeff
            var block = 0
            for (by in 0 until bh step 32) {
                for (bx in 0 until bw step 32) {
                    val base = block * 1024
                    for (n in 0 until 1024) {
                        val v = c[base + n]
                        if (v.toInt() != 0) {
                            val loc = ZIGZAG[n]
                            data[(by + (loc shr 5)) * bw + bx + (loc and 31)] = v
                        }
                    }
                    block++
                }
            }
            if (half) {
                backward(data, w, h, bw, 32, 2)
                var i = 0
                while (i < bh) {
                    val r = i * bw
                    var j = 0
                    while (j < bw) {
                        val v = data[r + j]
                        data[r + j + 1] = v
                        data[r + bw + j] = v
                        data[r + bw + j + 1] = v
                        j += 2
                    }
                    i += 2
                }
            } else {
                backward(data, w, h, bw, 32, 1)
            }
            val out = ByteArray(w * h)
            for (i in 0 until h) {
                val r = i * bw
                val o = i * w
                for (j in 0 until w) {
                    var x = (data[r + j] + 32) shr 6
                    if (x < -128) x = -128 else if (x > 127) x = 127
                    out[o + j] = x.toByte()
                }
            }
            return out
        }
    }

    internal companion object {
        const val ZERO = 1
        const val ACTIVE = 2
        const val NEW = 4
        const val UNK = 8

        val IW_QUANT = intArrayOf(
            0x004000,
            0x008000, 0x008000, 0x010000,
            0x010000, 0x010000, 0x020000,
            0x020000, 0x020000, 0x040000,
            0x040000, 0x040000, 0x080000,
            0x040000, 0x040000, 0x080000,
        )
        val BAND_START = intArrayOf(0, 1, 2, 3, 4, 8, 12, 16, 32, 48)
        val BAND_SIZE = intArrayOf(1, 1, 1, 1, 4, 4, 4, 16, 16, 16)

        /** Coefficient n of a block lives at row*32+col, with the bits of n interleaved. */
        val ZIGZAG = IntArray(1024).also { z ->
            for (n in 0 until 1024) {
                var col = 0
                var row = 0
                for (k in 0 until 5) {
                    col = col or (((n shr (2 * k)) and 1) shl (4 - k))
                    row = row or (((n shr (2 * k + 1)) and 1) shl (4 - k))
                }
                z[n] = row * 32 + col
            }
        }

        fun backward(p: ShortArray, w: Int, h: Int, rowsize: Int, begin: Int, end: Int) {
            var scale = begin shr 1
            while (scale >= end) {
                filterV(p, w, h, rowsize, scale)
                filterH(p, w, h, rowsize, scale)
                scale = scale shr 1
            }
        }

        private fun filterV(p: ShortArray, w: Int, h: Int, rowsize: Int, scale: Int) {
            val n = (h - 1) / scale + 1
            val s = scale * rowsize
            // Undo the update step on even rows (missing neighbours count as zero).
            var k = 0
            while (k < n) {
                val base = k * s
                val hm1 = k >= 1
                val hp1 = k + 1 < n
                val hm3 = k >= 3
                val hp3 = k + 3 < n
                var x = 0
                while (x < w) {
                    val q = base + x
                    val a = (if (hm1) p[q - s].toInt() else 0) + (if (hp1) p[q + s].toInt() else 0)
                    val b = (if (hm3) p[q - 3 * s].toInt() else 0) + (if (hp3) p[q + 3 * s].toInt() else 0)
                    p[q] = (p[q] - (((a shl 3) + a - b + 16) shr 5)).toShort()
                    x += scale
                }
                k += 2
            }
            // Undo the prediction step on odd rows.
            k = 1
            while (k < n) {
                val base = k * s
                var x = 0
                if (k >= 3 && k + 3 < n) {
                    while (x < w) {
                        val q = base + x
                        val a = p[q - s] + p[q + s]
                        val b = p[q - 3 * s] + p[q + 3 * s]
                        p[q] = (p[q] + (((a shl 3) + a - b + 8) shr 4)).toShort()
                        x += scale
                    }
                } else {
                    val hp1 = k + 1 < n
                    while (x < w) {
                        val q = base + x
                        val a = p[q - s] + (if (hp1) p[q + s].toInt() else p[q - s].toInt())
                        p[q] = (p[q] + ((a + 1) shr 1)).toShort()
                        x += scale
                    }
                }
                k += 2
            }
        }

        private fun filterH(p: ShortArray, w: Int, h: Int, rowsize: Int, scale: Int) {
            val n = (w - 1) / scale + 1
            val s = scale
            var y = 0
            while (y < h) {
                val base = y * rowsize
                var k = 0
                while (k < n) {
                    val q = base + k * s
                    val a = (if (k >= 1) p[q - s].toInt() else 0) + (if (k + 1 < n) p[q + s].toInt() else 0)
                    val b = (if (k >= 3) p[q - 3 * s].toInt() else 0) + (if (k + 3 < n) p[q + 3 * s].toInt() else 0)
                    p[q] = (p[q] - (((a shl 3) + a - b + 16) shr 5)).toShort()
                    k += 2
                }
                k = 1
                while (k < n) {
                    val q = base + k * s
                    if (k >= 3 && k + 3 < n) {
                        val a = p[q - s] + p[q + s]
                        val b = p[q - 3 * s] + p[q + 3 * s]
                        p[q] = (p[q] + (((a shl 3) + a - b + 8) shr 4)).toShort()
                    } else {
                        val a = p[q - s] + (if (k + 1 < n) p[q + s].toInt() else p[q - s].toInt())
                        p[q] = (p[q] + ((a + 1) shr 1)).toShort()
                    }
                    k += 2
                }
                y += scale
            }
        }
    }
}

package io.github.zaryob.fumiha.djvu

/** A colour layer at its native resolution: top-down 0xRRGGBB pixels, `red` page pixels per pixel. */
internal class Plane(val w: Int, val h: Int, val rgb: IntArray, val red: Int, val offY: Double) {
    companion object {
        /** djvulibre's rule: the subsample factor whose rounded-up page size matches the layer. */
        fun forPage(w: Int, h: Int, rgb: IntArray, pageW: Int, pageH: Int): Plane {
            var red = 1
            while (red <= 12) {
                if ((pageW + red - 1) / red == w && (pageH + red - 1) / red == h) break
                red++
            }
            if (red > 12) red = maxOf(1, Math.round(pageW.toDouble() / w).toInt())
            // Rows are anchored at the bottom of the page (DjVu's origin), so flip the offset.
            return Plane(w, h, rgb, red, h - pageH.toDouble() / red)
        }
    }
}

/** Bitonal mask, one bit per page pixel, rows top-down, packed into longs. */
internal class Mask(val w: Int, val h: Int) {
    val rowWords = (w + 63) ushr 6
    val words = LongArray(rowWords * h)
    val rowNonEmpty = BooleanArray(h)

    fun set(x: Int, y: Int) {
        val i = y * rowWords + (x ushr 6)
        words[i] = words[i] or (1L shl (x and 63))
        rowNonEmpty[y] = true
    }

    fun get(x: Int, y: Int): Int = ((words[y * rowWords + (x ushr 6)] ushr (x and 63)) and 1L).toInt()

    /** Number of set bits in row [y], columns [x0, x1). */
    fun count(y: Int, x0: Int, x1: Int): Int {
        if (x1 <= x0) return 0
        val base = y * rowWords
        val w0 = x0 ushr 6
        val w1 = (x1 - 1) ushr 6
        val m0 = -1L shl (x0 and 63)
        val m1 = -1L ushr (63 - ((x1 - 1) and 63))
        if (w0 == w1) return java.lang.Long.bitCount(words[base + w0] and m0 and m1)
        var n = java.lang.Long.bitCount(words[base + w0] and m0)
        for (i in w0 + 1 until w1) n += java.lang.Long.bitCount(words[base + i])
        n += java.lang.Long.bitCount(words[base + w1] and m1)
        return n
    }
}

internal class PageLayers(
    val width: Int,
    val height: Int,
    val mask: Mask?,
    val bg: Plane?,
    val fg: Plane?,
    /** Foreground colour when there is no [fg] plane. */
    val fgColor: Int,
) {
    val byteSize: Long
        get() = (mask?.words?.size ?: 0) * 8L + (bg?.rgb?.size ?: 0) * 4L + (fg?.rgb?.size ?: 0) * 4L
}

/**
 * Area-averaging compositor: every output pixel is the exact mean of the page area it covers
 * (fractional coverage of the JB2 mask, box or bilinear sampling of the colour layers), so
 * bitonal text keeps its weight when scaled down instead of breaking up as with point sampling.
 */
internal object DjvuRenderer {

    private class Axis(n: Int) {
        val a = DoubleArray(n) // clamped page interval start
        val b = DoubleArray(n) // clamped page interval end
        val inside = BooleanArray(n)
    }

    private fun axis(n: Int, origin: Int, inv: Double, pageLen: Int): Axis {
        val ax = Axis(n)
        for (i in 0 until n) {
            val a = (origin + i) * inv
            val b = a + inv
            val ca = if (a < 0.0) 0.0 else if (a > pageLen) pageLen.toDouble() else a
            val cb = if (b < 0.0) 0.0 else if (b > pageLen) pageLen.toDouble() else b
            ax.a[i] = ca
            ax.b[i] = cb
            ax.inside[i] = cb > ca
        }
        return ax
    }

    /** Per-axis sampling table for a plane: bilinear (i0, i1, frac/256) or box (i0, i1 exclusive). */
    private class PlaneAxis(n: Int) {
        val i0 = IntArray(n)
        val i1 = IntArray(n)
        val f = IntArray(n)
    }

    private fun planeAxis(ax: Axis, n: Int, red: Int, off: Double, len: Int, bilinear: Boolean): PlaneAxis {
        val t = PlaneAxis(n)
        for (i in 0 until n) {
            if (!ax.inside[i]) continue
            val pa = ax.a[i] / red + off
            val pb = ax.b[i] / red + off
            if (bilinear) {
                val c = (pa + pb) * 0.5 - 0.5
                var k = Math.floor(c).toInt()
                var fr = ((c - k) * 256).toInt()
                if (k < 0) { k = 0; fr = 0 }
                if (k >= len - 1) { k = len - 1; fr = 0 }
                t.i0[i] = k
                t.i1[i] = minOf(k + 1, len - 1)
                t.f[i] = fr
            } else {
                var k0 = Math.floor(pa).toInt()
                var k1 = Math.ceil(pb).toInt()
                if (k0 < 0) k0 = 0
                if (k1 > len) k1 = len
                if (k0 >= len) k0 = len - 1
                if (k1 <= k0) k1 = k0 + 1
                t.i0[i] = k0
                t.i1[i] = k1
            }
        }
        return t
    }

    private class PlaneSampler(val plane: Plane, val cols: PlaneAxis, val rows: PlaneAxis, val bilinear: Boolean) {
        fun sampleRow(oy: Int, colInside: BooleanArray, out: IntArray) {
            val p = plane.rgb
            val w = plane.w
            if (bilinear) {
                val r0 = rows.i0[oy] * w
                val r1 = rows.i1[oy] * w
                val fy = rows.f[oy]
                for (ox in out.indices) {
                    if (!colInside[ox]) continue
                    val c0 = cols.i0[ox]
                    val c1 = cols.i1[ox]
                    val fx = cols.f[ox]
                    out[ox] = lerp2(p[r0 + c0], p[r0 + c1], p[r1 + c0], p[r1 + c1], fx, fy)
                }
            } else {
                val y0 = rows.i0[oy]
                val y1 = rows.i1[oy]
                for (ox in out.indices) {
                    if (!colInside[ox]) continue
                    val x0 = cols.i0[ox]
                    val x1 = cols.i1[ox]
                    var sr = 0; var sg = 0; var sb = 0
                    for (y in y0 until y1) {
                        val ro = y * w
                        for (x in x0 until x1) {
                            val v = p[ro + x]
                            sr += (v shr 16) and 0xff; sg += (v shr 8) and 0xff; sb += v and 0xff
                        }
                    }
                    val n = (y1 - y0) * (x1 - x0)
                    out[ox] = ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
                }
            }
        }

        private fun lerp2(a: Int, b: Int, c: Int, d: Int, fx: Int, fy: Int): Int {
            if (a == b && c == d && a == c) return a
            val gx = 256 - fx
            val gy = 256 - fy
            var res = 0
            var sh = 16
            while (sh >= 0) {
                val top = ((a shr sh) and 0xff) * gx + ((b shr sh) and 0xff) * fx
                val bot = ((c shr sh) and 0xff) * gx + ((d shr sh) and 0xff) * fx
                val v = (top * gy + bot * fy + 32768) shr 16
                res = res or (v shl sh)
                sh -= 8
            }
            return res
        }
    }

    private fun sampler(plane: Plane, cols: Axis, rows: Axis, ow: Int, oh: Int, inv: Double): PlaneSampler {
        val bilinear = inv / plane.red <= 1.0
        return PlaneSampler(
            plane,
            planeAxis(cols, ow, plane.red, 0.0, plane.w, bilinear),
            planeAxis(rows, oh, plane.red, plane.offY, plane.h, bilinear),
            bilinear,
        )
    }

    fun render(layers: PageLayers, scale: Float, left: Int, top: Int, ow: Int, oh: Int): IntArray {
        val out = IntArray(ow * oh)
        java.util.Arrays.fill(out, -0x1) // opaque white
        if (ow <= 0 || oh <= 0 || scale <= 0f) return out
        val inv = 1.0 / scale
        val cols = axis(ow, left, inv, layers.width)
        val rows = axis(oh, top, inv, layers.height)
        val bgS = layers.bg?.let { sampler(it, cols, rows, ow, oh, inv) }
        val fgS = layers.fg?.let { sampler(it, cols, rows, ow, oh, inv) }
        val mask = layers.mask
        val bgRow = IntArray(ow)
        val fgRow = IntArray(ow)
        val cov = DoubleArray(ow)
        // Column tables for the mask.
        val xs = IntArray(ow)
        val xe = IntArray(ow)
        val wFirst = DoubleArray(ow)
        val wLast = DoubleArray(ow)
        val finX = DoubleArray(ow)
        for (ox in 0 until ow) {
            if (!cols.inside[ox]) continue
            val a = cols.a[ox]
            val b = cols.b[ox]
            finX[ox] = (b - a) / inv
            val s = Math.floor(a).toInt()
            var e = Math.ceil(b).toInt()
            if (e <= s) e = s + 1
            xs[ox] = s
            xe[ox] = minOf(e, layers.width)
            if (xe[ox] - s == 1) {
                wFirst[ox] = b - a; wLast[ox] = 0.0
            } else {
                wFirst[ox] = (s + 1) - a
                wLast[ox] = b - (xe[ox] - 1)
            }
        }
        val area = inv * inv
        val fgr0 = (layers.fgColor shr 16) and 0xff
        val fgg0 = (layers.fgColor shr 8) and 0xff
        val fgb0 = layers.fgColor and 0xff
        for (oy in 0 until oh) {
            if (!rows.inside[oy]) continue
            val ya = rows.a[oy]
            val yb = rows.b[oy]
            val finY = (yb - ya) / inv
            if (bgS != null) bgS.sampleRow(oy, cols.inside, bgRow)
            var anyInk = false
            if (mask != null) {
                java.util.Arrays.fill(cov, 0.0)
                val y0 = Math.floor(ya).toInt()
                var y1 = Math.ceil(yb).toInt()
                if (y1 <= y0) y1 = y0 + 1
                if (y1 > mask.h) y1 = mask.h
                for (y in y0 until y1) {
                    if (!mask.rowNonEmpty[y]) continue
                    val wy = minOf(yb, (y + 1).toDouble()) - maxOf(ya, y.toDouble())
                    if (wy <= 0.0) continue
                    anyInk = true
                    for (ox in 0 until ow) {
                        if (!cols.inside[ox]) continue
                        val s = xs[ox]
                        val e = xe[ox]
                        if (s >= mask.w) continue
                        var sum: Double
                        if (e - s == 1) {
                            sum = if (mask.get(s, y) != 0) wFirst[ox] else 0.0
                        } else {
                            sum = mask.count(y, s + 1, e - 1).toDouble()
                            if (mask.get(s, y) != 0) sum += wFirst[ox]
                            if (mask.get(e - 1, y) != 0) sum += wLast[ox]
                        }
                        if (sum != 0.0) cov[ox] += wy * sum
                    }
                }
            }
            if (anyInk && fgS != null) fgS.sampleRow(oy, cols.inside, fgRow)
            val ro = oy * ow
            for (ox in 0 until ow) {
                if (!cols.inside[ox]) continue
                val fin = finX[ox] * finY
                val bgc = if (bgS != null) bgRow[ox] else 0xffffff
                val c = if (anyInk) cov[ox] / area else 0.0
                if (c <= 0.0 && fin >= 0.999999) {
                    out[ro + ox] = bgc or -0x1000000
                    continue
                }
                val fr: Int; val fg: Int; val fb: Int
                if (fgS != null) {
                    val v = fgRow[ox]
                    fr = (v shr 16) and 0xff; fg = (v shr 8) and 0xff; fb = v and 0xff
                } else { fr = fgr0; fg = fgg0; fb = fgb0 }
                val cb = fin - c
                val cw = 1.0 - fin
                val r = (c * fr + cb * ((bgc shr 16) and 0xff) + cw * 255 + 0.5).toInt().coerceIn(0, 255)
                val g = (c * fg + cb * ((bgc shr 8) and 0xff) + cw * 255 + 0.5).toInt().coerceIn(0, 255)
                val b = (c * fb + cb * (bgc and 0xff) + cw * 255 + 0.5).toInt().coerceIn(0, 255)
                out[ro + ox] = -0x1000000 or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }
}

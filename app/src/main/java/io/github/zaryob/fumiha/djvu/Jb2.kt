package io.github.zaryob.fumiha.djvu

/**
 * JB2 bitonal decoder (Sjbz masks and Djbz shared shape dictionaries), a port of djvulibre's
 * JB2Image decoder. Shape bitmaps keep djvulibre's orientation: one byte per pixel, row 0 at the
 * bottom.
 */
internal class Jb2Shape(val w: Int, val h: Int, val bits: ByteArray)

internal class Jb2Dict(val shapes: Array<Jb2Shape>)

internal class Jb2Image(
    val width: Int,
    val height: Int,
    val shapes: Array<Jb2Shape>,
    /** Triples (shape index, left, bottom) in decoding order, bottom-left origin. */
    val blits: IntArray,
    val blitCount: Int,
)

internal class Jb2Decoder(
    data: ByteArray,
    off: Int,
    len: Int,
    private val dictProvider: () -> Jb2Dict?,
) {
    private val zp = ZpDecoder(data, off, off + len)

    // Numeric coder state.
    private var bitcells = ByteArray(4096)
    private var leftcell = IntArray(4096)
    private var rightcell = IntArray(4096)
    private var curNcell = 1
    private val roots = IntArray(16)

    private val offsetTypeDist = ByteArray(1)
    private val refinementFlag = ByteArray(1)
    private val bitdist = ByteArray(1024)
    private val cbitdist = ByteArray(2048)

    private var gotStart = false
    private var imageColumns = 0
    private var imageRows = 0
    private var lastLeft = 0
    private var lastRight = 0
    private var lastBottom = 0
    private var lastRowLeft = 0
    private var lastRowBottom = 0
    private val shortList = IntArray(3)
    private var shortListPos = 0

    /** How many records of each type were decoded (diagnostics). */
    internal val recordCounts = IntArray(12)

    private val shapes = ArrayList<Jb2Shape>()
    private var inheritedCount = 0
    private var lib2shape = IntArray(256)
    private var libRects = IntArray(256 * 4) // left, bottom, right, top
    private var libCount = 0

    private var blits = IntArray(3 * 512)
    private var blitCount = 0

    // Decoded blit location (0-based, bottom-left origin).
    private var blitLeft = 0
    private var blitBottom = 0

    fun decodeImage(): Jb2Image {
        decode(false)
        if (imageColumns <= 0 || imageRows <= 0) throw DjvuFormatException("JB2: missing image size")
        return Jb2Image(imageColumns, imageRows, shapes.toTypedArray(), blits, blitCount)
    }

    fun decodeDict(): Jb2Dict {
        decode(true)
        return Jb2Dict(shapes.toTypedArray())
    }

    private fun decode(isDict: Boolean) {
        while (true) {
            val rectype = codeNum(START_OF_DATA, END_OF_DATA, DIST_RECORD_TYPE)
            recordCounts[rectype]++
            if (rectype != START_OF_DATA && rectype != REQUIRED_DICT_OR_RESET && rectype != END_OF_DATA &&
                rectype != PRESERVED_COMMENT && !gotStart
            ) throw DjvuFormatException("JB2: record before start of data")
            when (rectype) {
                START_OF_DATA -> {
                    val w = codeNum(0, BIGPOSITIVE, IMAGE_SIZE_DIST)
                    val h = codeNum(0, BIGPOSITIVE, IMAGE_SIZE_DIST)
                    if (isDict) {
                        if (w != 0 || h != 0) throw DjvuFormatException("JB2: bad dictionary header")
                    } else {
                        if (w == 0 || h == 0) throw DjvuFormatException("JB2: bad image size")
                        imageColumns = w; imageRows = h
                    }
                    // djvulibre: an image starts its first row at the top edge, a dictionary at 0.
                    lastLeft = if (isDict) 1 else 1 + imageColumns
                    lastRowLeft = 0
                    lastRowBottom = if (isDict) 0 else imageRows
                    lastRight = 0
                    fillShortList(lastRowBottom)
                    gotStart = true
                    zp.decode(refinementFlag, 0)
                    initLibrary()
                }
                NEW_MARK -> {
                    val s = directShape()
                    relativeLocation(s.h, s.w)
                    val idx = addShape(s)
                    addBlit(idx, blitLeft, blitBottom)
                    addLibrary(idx, s)
                }
                NEW_MARK_LIBRARY_ONLY -> {
                    val s = directShape()
                    addLibrary(addShape(s), s)
                }
                NEW_MARK_IMAGE_ONLY -> {
                    val s = directShape()
                    relativeLocation(s.h, s.w)
                    addBlit(addShape(s), blitLeft, blitBottom)
                }
                MATCHED_REFINE, MATCHED_REFINE_LIBRARY_ONLY, MATCHED_REFINE_IMAGE_ONLY -> {
                    if (libCount == 0) throw DjvuFormatException("JB2: refinement without library")
                    val match = codeNum(0, libCount - 1, DIST_MATCH_INDEX)
                    val ref = shapes[lib2shape[match]]
                    val lw = libRects[match * 4 + 2] - libRects[match * 4] + 1
                    val lh = libRects[match * 4 + 3] - libRects[match * 4 + 1] + 1
                    val xdiff = codeNum(BIGNEGATIVE, BIGPOSITIVE, REL_SIZE_X)
                    val ydiff = codeNum(BIGNEGATIVE, BIGPOSITIVE, REL_SIZE_Y)
                    val w = lw + xdiff
                    val h = lh + ydiff
                    if (w < 0 || h < 0 || w > 0xffff || h > 0xffff) throw DjvuFormatException("JB2: bad shape size")
                    val s = crossCode(w, h, ref, match)
                    if (rectype != MATCHED_REFINE_LIBRARY_ONLY) relativeLocation(s.h, s.w)
                    val idx = addShape(s)
                    if (rectype != MATCHED_REFINE_LIBRARY_ONLY) addBlit(idx, blitLeft, blitBottom)
                    if (rectype != MATCHED_REFINE_IMAGE_ONLY) addLibrary(idx, s)
                }
                MATCHED_COPY -> {
                    if (libCount == 0) throw DjvuFormatException("JB2: copy without library")
                    val match = codeNum(0, libCount - 1, DIST_MATCH_INDEX)
                    val l = libRects[match * 4]
                    val b = libRects[match * 4 + 1]
                    val r = libRects[match * 4 + 2]
                    val t = libRects[match * 4 + 3]
                    relativeLocation(t - b + 1, r - l + 1)
                    addBlit(lib2shape[match], blitLeft - l, blitBottom - b)
                }
                NON_MARK_DATA -> {
                    val s = directShape()
                    val left = codeNum(1, imageColumns, ABS_LOC_X)
                    val top = codeNum(1, imageRows, ABS_LOC_Y)
                    addBlit(addShape(s), left - 1, top - s.h)
                }
                REQUIRED_DICT_OR_RESET -> {
                    if (!gotStart) {
                        val n = codeNum(0, BIGPOSITIVE, INHERITED_SHAPE_COUNT_DIST)
                        if (n > 0) {
                            val dict = dictProvider() ?: throw DjvuFormatException("JB2: missing shared dictionary")
                            if (dict.shapes.size != n) throw DjvuFormatException("JB2: dictionary size mismatch")
                            shapes.clear()
                            for (s in dict.shapes) shapes.add(s)
                            inheritedCount = n
                        }
                    } else {
                        resetNumCoder()
                    }
                }
                PRESERVED_COMMENT -> {
                    val n = codeNum(0, BIGPOSITIVE, DIST_COMMENT_LENGTH)
                    repeat(n) { codeNum(0, 255, DIST_COMMENT_BYTE) }
                }
                END_OF_DATA -> break
                else -> throw DjvuFormatException("JB2: bad record type $rectype")
            }
        }
        if (!gotStart) throw DjvuFormatException("JB2: no start record")
    }

    // ---- library -------------------------------------------------------------------------

    private fun initLibrary() {
        libCount = 0
        for (i in 0 until inheritedCount) addLibrary(i, shapes[i])
    }

    private fun addShape(s: Jb2Shape): Int {
        shapes.add(s)
        return shapes.size - 1
    }

    private fun addLibrary(shapeIndex: Int, s: Jb2Shape) {
        if (libCount == lib2shape.size) {
            lib2shape = lib2shape.copyOf(libCount * 2)
            libRects = libRects.copyOf(libCount * 8)
        }
        lib2shape[libCount] = shapeIndex
        val o = libCount * 4
        // Bounding box exactly as djvulibre's LibRect::compute_bounding_box.
        val w = s.w
        val h = s.h
        val bits = s.bits
        var right = w - 1
        while (right >= 0) {
            var found = false
            var y = 0
            while (y < h) { if (bits[y * w + right].toInt() != 0) { found = true; break }; y++ }
            if (found) break
            right--
        }
        var top = h - 1
        while (top >= 0) {
            var found = false
            val ro = top * w
            for (x in 0 until w) if (bits[ro + x].toInt() != 0) { found = true; break }
            if (found) break
            top--
        }
        var left = 0
        while (left <= right) {
            var found = false
            for (y in 0 until h) if (bits[y * w + left].toInt() != 0) { found = true; break }
            if (found) break
            left++
        }
        var bottom = 0
        while (bottom <= top) {
            var found = false
            val ro = bottom * w
            for (x in 0 until w) if (bits[ro + x].toInt() != 0) { found = true; break }
            if (found) break
            bottom++
        }
        libRects[o] = left; libRects[o + 1] = bottom; libRects[o + 2] = right; libRects[o + 3] = top
        libCount++
    }

    private fun addBlit(shape: Int, left: Int, bottom: Int) {
        if (blitCount * 3 + 3 > blits.size) blits = blits.copyOf(blits.size * 2)
        blits[blitCount * 3] = shape
        blits[blitCount * 3 + 1] = left
        blits[blitCount * 3 + 2] = bottom
        blitCount++
    }

    // ---- sizes and locations -------------------------------------------------------------


    private fun fillShortList(v: Int) {
        shortList[0] = v; shortList[1] = v; shortList[2] = v
        shortListPos = 0
    }

    private fun updateShortList(v: Int): Int {
        if (++shortListPos == 3) shortListPos = 0
        val s = shortList
        s[shortListPos] = v
        return if (s[0] >= s[1]) {
            if (s[0] > s[2]) (if (s[1] >= s[2]) s[1] else s[2]) else s[0]
        } else {
            if (s[0] < s[2]) (if (s[1] >= s[2]) s[2] else s[1]) else s[0]
        }
    }

    private fun relativeLocation(rows: Int, columns: Int) {
        val newRow = zp.decode(offsetTypeDist, 0) != 0
        val left: Int
        val bottom: Int
        if (newRow) {
            val xdiff = codeNum(BIGNEGATIVE, BIGPOSITIVE, REL_LOC_X_LAST)
            val ydiff = codeNum(BIGNEGATIVE, BIGPOSITIVE, REL_LOC_Y_LAST)
            left = lastRowLeft + xdiff
            val top = lastRowBottom + ydiff
            val right = left + columns - 1
            bottom = top - rows + 1
            lastLeft = left; lastRowLeft = left
            lastRight = right
            lastBottom = bottom; lastRowBottom = bottom
            fillShortList(bottom)
        } else {
            val xdiff = codeNum(BIGNEGATIVE, BIGPOSITIVE, REL_LOC_X_CURRENT)
            val ydiff = codeNum(BIGNEGATIVE, BIGPOSITIVE, REL_LOC_Y_CURRENT)
            left = lastRight + xdiff
            bottom = lastBottom + ydiff
            val right = left + columns - 1
            lastLeft = left
            lastRight = right
            lastBottom = updateShortList(bottom)
        }
        blitBottom = bottom - 1
        blitLeft = left - 1
    }

    // ---- bitmaps -------------------------------------------------------------------------

    /** Decodes an absolute mark size followed by a directly coded bitmap. */
    private fun directShape(): Jb2Shape {
        val w = codeNum(0, BIGPOSITIVE, ABS_SIZE_X)
        val h = codeNum(0, BIGPOSITIVE, ABS_SIZE_Y)
        if (w > 0xffff || h > 0xffff) throw DjvuFormatException("JB2: bad shape size")
        val bits = ByteArray(w * h)
        if (w == 0 || h == 0) return Jb2Shape(w, h, bits)
        val pw = w + 6
        var up2 = ByteArray(pw)
        var up1 = ByteArray(pw)
        var up0 = ByteArray(pw)
        val ctx = bitdist
        for (r in h - 1 downTo 0) {
            java.util.Arrays.fill(up0, 0.toByte())
            // padded index = column + 2
            var context = (up2[1].toInt() shl 9) or (up2[2].toInt() shl 8) or (up2[3].toInt() shl 7) or
                (up1[0].toInt() shl 6) or (up1[1].toInt() shl 5) or (up1[2].toInt() shl 4) or
                (up1[3].toInt() shl 3) or (up1[4].toInt() shl 2)
            for (dx in 0 until w) {
                val n = zp.decode(ctx, context)
                up0[dx + 2] = n.toByte()
                // next column c = dx + 1: up1[c+2] -> dx+5, up2[c+1] -> dx+4
                context = ((context shl 1) and 0x37a) or (up1[dx + 5].toInt() shl 2) or
                    (up2[dx + 4].toInt() shl 7) or n
            }
            System.arraycopy(up0, 2, bits, r * w, w)
            val t = up2; up2 = up1; up1 = up0; up0 = t
        }
        return Jb2Shape(w, h, bits)
    }

    private fun crossCode(dw: Int, dh: Int, ref: Jb2Shape, libno: Int): Jb2Shape {
        val bits = ByteArray(dw * dh)
        if (dw == 0 || dh == 0) return Jb2Shape(dw, dh, bits)
        val l = libRects[libno * 4]
        val b = libRects[libno * 4 + 1]
        val r = libRects[libno * 4 + 2]
        val t = libRects[libno * 4 + 3]
        val xd2c = (dw / 2 - dw + 1) - ((r - l + 1) / 2 - r)
        val yd2c = (dh / 2 - dh + 1) - ((t - b + 1) / 2 - t)
        val pw = dw + 4
        var up1 = ByteArray(pw)
        var up0 = ByteArray(pw)
        var xup1 = ByteArray(pw)
        var xup0 = ByteArray(pw)
        var xdn1 = ByteArray(pw)
        var dy = dh - 1
        var cy = dy + yd2c
        refRow(ref, cy + 1, xd2c, xup1)
        refRow(ref, cy, xd2c, xup0)
        refRow(ref, cy - 1, xd2c, xdn1)
        val ctx = cbitdist
        while (dy >= 0) {
            java.util.Arrays.fill(up0, 0.toByte())
            // padded index = column + 2; column 0 -> 2
            var context = (up1[1].toInt() shl 10) or (up1[2].toInt() shl 9) or (up1[3].toInt() shl 8) or
                (up0[1].toInt() shl 7) or (xup1[2].toInt() shl 6) or (xup0[1].toInt() shl 5) or
                (xup0[2].toInt() shl 4) or (xup0[3].toInt() shl 3) or (xdn1[1].toInt() shl 2) or
                (xdn1[2].toInt() shl 1) or xdn1[3].toInt()
            for (dx in 0 until dw) {
                val n = zp.decode(ctx, context)
                up0[dx + 2] = n.toByte()
                // next column c = dx + 1 (padded c + 2 = dx + 3)
                context = ((context shl 1) and 0x636) or (up1[dx + 4].toInt() shl 8) or
                    (xup1[dx + 3].toInt() shl 6) or (xup0[dx + 4].toInt() shl 3) or
                    xdn1[dx + 4].toInt() or (n shl 7)
            }
            System.arraycopy(up0, 2, bits, dy * dw, dw)
            // next row
            val t1 = up1; up1 = up0; up0 = t1
            dy--
            cy--
            val t2 = xup1; xup1 = xup0; xup0 = xdn1; xdn1 = t2
            refRow(ref, cy - 1, xd2c, xdn1)
        }
        return Jb2Shape(dw, dh, bits)
    }

    /** Fills a padded row (index i = target column i - 2) from reference row [row]. */
    private fun refRow(ref: Jb2Shape, row: Int, xd2c: Int, out: ByteArray) {
        java.util.Arrays.fill(out, 0.toByte())
        if (row < 0 || row >= ref.h) return
        val ro = row * ref.w
        for (i in out.indices) {
            val col = i - 2 + xd2c
            if (col >= 0 && col < ref.w) out[i] = ref.bits[ro + col]
        }
    }

    // ---- numeric coder -------------------------------------------------------------------

    private fun resetNumCoder() {
        java.util.Arrays.fill(roots, 0)
        curNcell = 1
        java.util.Arrays.fill(bitcells, 0.toByte())
        java.util.Arrays.fill(leftcell, 0)
        java.util.Arrays.fill(rightcell, 0)
    }

    private fun allocCell(): Int {
        if (curNcell >= bitcells.size) {
            val n = bitcells.size * 2
            bitcells = bitcells.copyOf(n)
            leftcell = leftcell.copyOf(n)
            rightcell = rightcell.copyOf(n)
        }
        val c = curNcell++
        bitcells[c] = 0; leftcell[c] = 0; rightcell[c] = 0
        return c
    }

    private fun codeNum(lowIn: Int, highIn: Int, slot: Int): Int {
        var low = lowIn
        var high = highIn
        var negative = false
        var cutoff = 0
        var phase = 1
        var range = -1
        var parent = -1
        var parentRight = false
        var cur = roots[slot]
        while (range != 1) {
            if (cur == 0) {
                cur = allocCell()
                if (parent < 0) roots[slot] = cur
                else if (parentRight) rightcell[parent] = cur
                else leftcell[parent] = cur
            }
            val decision = low >= cutoff || (high >= cutoff && zp.decode(bitcells, cur) != 0)
            parent = cur
            parentRight = decision
            cur = if (decision) rightcell[cur] else leftcell[cur]
            when (phase) {
                1 -> {
                    negative = !decision
                    if (negative) {
                        val temp = -low - 1
                        low = -high - 1
                        high = temp
                    }
                    phase = 2
                    cutoff = 1
                }
                2 -> {
                    if (!decision) {
                        phase = 3
                        range = (cutoff + 1) / 2
                        if (range == 1) cutoff = 0 else cutoff -= range / 2
                    } else {
                        cutoff += cutoff + 1
                    }
                }
                else -> {
                    range /= 2
                    if (range != 1) {
                        if (!decision) cutoff -= range / 2 else cutoff += range / 2
                    } else if (!decision) {
                        cutoff--
                    }
                }
            }
        }
        return if (negative) -cutoff - 1 else cutoff
    }

    private companion object {
        const val START_OF_DATA = 0
        const val NEW_MARK = 1
        const val NEW_MARK_LIBRARY_ONLY = 2
        const val NEW_MARK_IMAGE_ONLY = 3
        const val MATCHED_REFINE = 4
        const val MATCHED_REFINE_LIBRARY_ONLY = 5
        const val MATCHED_REFINE_IMAGE_ONLY = 6
        const val MATCHED_COPY = 7
        const val NON_MARK_DATA = 8
        const val REQUIRED_DICT_OR_RESET = 9
        const val PRESERVED_COMMENT = 10
        const val END_OF_DATA = 11

        const val BIGPOSITIVE = 262142
        const val BIGNEGATIVE = -262143

        const val DIST_COMMENT_BYTE = 0
        const val DIST_COMMENT_LENGTH = 1
        const val DIST_RECORD_TYPE = 2
        const val DIST_MATCH_INDEX = 3
        const val ABS_LOC_X = 4
        const val ABS_LOC_Y = 5
        const val ABS_SIZE_X = 6
        const val ABS_SIZE_Y = 7
        const val IMAGE_SIZE_DIST = 8
        const val INHERITED_SHAPE_COUNT_DIST = 9
        const val REL_LOC_X_CURRENT = 10
        const val REL_LOC_X_LAST = 11
        const val REL_LOC_Y_CURRENT = 12
        const val REL_LOC_Y_LAST = 13
        const val REL_SIZE_X = 14
        const val REL_SIZE_Y = 15
    }
}

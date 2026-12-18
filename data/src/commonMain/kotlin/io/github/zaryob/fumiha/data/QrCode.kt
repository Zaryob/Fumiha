package io.github.zaryob.fumiha.data

/**
 * A QR code (ISO/IEC 18004) for a short text, made on the device: byte mode, error correction
 * level M, versions 1 to 15 (up to 412 bytes). Used for the link one device shows another to pair.
 */
class QrCode private constructor(val size: Int, private val modules: Array<BooleanArray>) {
    /** Whether the module at column [x], row [y] is dark. */
    fun dark(x: Int, y: Int): Boolean = modules[y][x]

    companion object {
        private const val MAX_VERSION = 15
        // Level M, by version 1 to 15.
        private val ECC_PER_BLOCK = intArrayOf(10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24)
        private val BLOCKS = intArrayOf(1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10)

        /** The smallest code that holds [text]; null when it is too long. */
        fun encode(text: String): QrCode? {
            val bytes = text.encodeToByteArray()
            val version = (1..MAX_VERSION).firstOrNull { v ->
                val countBits = if (v < 10) 8 else 16
                4 + countBits + bytes.size * 8 <= dataCodewords(v) * 8
            } ?: return null
            val bits = BitBuffer()
            bits.append(0b0100, 4)
            bits.append(bytes.size, if (version < 10) 8 else 16)
            for (b in bytes) bits.append(b.toInt() and 0xFF, 8)
            val capacity = dataCodewords(version) * 8
            bits.append(0, minOf(4, capacity - bits.size))
            bits.append(0, (8 - bits.size % 8) % 8)
            var pad = 0xEC
            while (bits.size < capacity) {
                bits.append(pad, 8)
                pad = pad xor (0xEC xor 0x11)
            }
            val data = ByteArray(bits.size / 8) { i ->
                var v = 0
                for (j in 0 until 8) v = (v shl 1) or (if (bits[i * 8 + j]) 1 else 0)
                v.toByte()
            }
            return Builder(version).build(withErrorCorrection(version, data))
        }

        private fun rawCodewords(version: Int): Int {
            var result = (16 * version + 128) * version + 64
            if (version >= 2) {
                val align = version / 7 + 2
                result -= (25 * align - 10) * align - 55
                if (version >= 7) result -= 36
            }
            return result / 8
        }

        private fun dataCodewords(version: Int): Int =
            rawCodewords(version) - ECC_PER_BLOCK[version - 1] * BLOCKS[version - 1]

        private fun withErrorCorrection(version: Int, data: ByteArray): ByteArray {
            val blocks = BLOCKS[version - 1]
            val ecc = ECC_PER_BLOCK[version - 1]
            val raw = rawCodewords(version)
            val shortBlocks = blocks - raw % blocks
            val shortLength = raw / blocks
            val divisor = reedSolomonDivisor(ecc)
            val parts = ArrayList<ByteArray>()
            var at = 0
            for (i in 0 until blocks) {
                val length = shortLength - ecc + if (i < shortBlocks) 0 else 1
                val block = data.copyOfRange(at, at + length)
                at += length
                val remainder = reedSolomonRemainder(block, divisor)
                // Short blocks get a placeholder so that all line up when interleaved.
                val padded = if (i < shortBlocks) block + byteArrayOf(0) else block
                parts += padded + remainder
            }
            val out = ArrayList<Byte>(raw)
            for (i in parts[0].indices) {
                for ((j, part) in parts.withIndex()) {
                    if (i != shortLength - ecc || j >= shortBlocks) out += part[i]
                }
            }
            return out.toByteArray()
        }

        private fun reedSolomonDivisor(degree: Int): ByteArray {
            val result = ByteArray(degree)
            result[degree - 1] = 1
            var root = 1
            for (i in 0 until degree) {
                for (j in result.indices) {
                    result[j] = multiply(result[j].toInt() and 0xFF, root).toByte()
                    if (j + 1 < result.size) result[j] = (result[j].toInt() xor result[j + 1].toInt()).toByte()
                }
                root = multiply(root, 0x02)
            }
            return result
        }

        private fun reedSolomonRemainder(data: ByteArray, divisor: ByteArray): ByteArray {
            val result = ByteArray(divisor.size)
            for (b in data) {
                val factor = (b.toInt() xor result[0].toInt()) and 0xFF
                for (i in 0 until result.size - 1) result[i] = result[i + 1]
                result[result.size - 1] = 0
                for (i in result.indices) {
                    result[i] = (result[i].toInt() xor multiply(divisor[i].toInt() and 0xFF, factor)).toByte()
                }
            }
            return result
        }

        private fun multiply(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) {
                z = (z shl 1) xor ((z ushr 7) * 0x11D)
                z = z xor (((y ushr i) and 1) * x)
            }
            return z and 0xFF
        }
    }

    private class BitBuffer {
        private val bits = ArrayList<Boolean>()
        val size: Int get() = bits.size
        operator fun get(i: Int) = bits[i]
        fun append(value: Int, length: Int) {
            for (i in length - 1 downTo 0) bits += ((value ushr i) and 1) != 0
        }
    }

    private class Builder(private val version: Int) {
        private val size = version * 4 + 17
        private val modules = Array(size) { BooleanArray(size) }
        private val function = Array(size) { BooleanArray(size) }

        fun build(codewords: ByteArray): QrCode {
            drawFunctionPatterns()
            drawCodewords(codewords)
            var best = 0
            var bestPenalty = Int.MAX_VALUE
            for (mask in 0 until 8) {
                applyMask(mask)
                drawFormat(mask)
                val penalty = penalty()
                if (penalty < bestPenalty) {
                    best = mask
                    bestPenalty = penalty
                }
                applyMask(mask)
            }
            applyMask(best)
            drawFormat(best)
            return QrCode(size, modules)
        }

        private fun set(x: Int, y: Int, dark: Boolean) {
            modules[y][x] = dark
            function[y][x] = true
        }

        private fun drawFunctionPatterns() {
            for (i in 0 until size) {
                set(6, i, i % 2 == 0)
                set(i, 6, i % 2 == 0)
            }
            finder(3, 3)
            finder(size - 4, 3)
            finder(3, size - 4)
            val positions = alignmentPositions()
            val last = positions.size - 1
            for (i in positions.indices) for (j in positions.indices) {
                if ((i == 0 && j == 0) || (i == 0 && j == last) || (i == last && j == 0)) continue
                for (dy in -2..2) for (dx in -2..2) {
                    set(positions[i] + dx, positions[j] + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
                }
            }
            drawFormat(0)
            if (version >= 7) {
                var rem = version
                repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
                val bits = (version shl 12) or rem
                for (i in 0 until 18) {
                    val bit = ((bits ushr i) and 1) != 0
                    val a = size - 11 + i % 3
                    val b = i / 3
                    set(a, b, bit)
                    set(b, a, bit)
                }
            }
        }

        private fun finder(cx: Int, cy: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val x = cx + dx
                val y = cy + dy
                if (x !in 0 until size || y !in 0 until size) continue
                val distance = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                set(x, y, distance != 2 && distance != 4)
            }
        }

        private fun alignmentPositions(): IntArray {
            if (version == 1) return IntArray(0)
            val count = version / 7 + 2
            val step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2
            val result = IntArray(count)
            result[0] = 6
            for (i in 0 until count - 1) result[count - 1 - i] = size - 7 - i * step
            return result
        }

        private fun drawFormat(mask: Int) {
            // Level M is 00.
            val data = mask
            var rem = data
            repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
            val bits = ((data shl 10) or rem) xor 0x5412
            fun bit(i: Int) = ((bits ushr i) and 1) != 0
            for (i in 0..5) set(8, i, bit(i))
            set(8, 7, bit(6))
            set(8, 8, bit(7))
            set(7, 8, bit(8))
            for (i in 9 until 15) set(14 - i, 8, bit(i))
            for (i in 0 until 8) set(size - 1 - i, 8, bit(i))
            for (i in 8 until 15) set(8, size - 15 + i, bit(i))
            set(8, size - 8, true)
        }

        private fun drawCodewords(data: ByteArray) {
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vertical in 0 until size) {
                    for (j in 0..1) {
                        val x = right - j
                        val upward = ((right + 1) and 2) == 0
                        val y = if (upward) size - 1 - vertical else vertical
                        if (!function[y][x] && i < data.size * 8) {
                            modules[y][x] = ((data[i ushr 3].toInt() ushr (7 - (i and 7))) and 1) != 0
                            i++
                        }
                    }
                }
                right -= 2
            }
        }

        private fun applyMask(mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                if (function[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (invert) modules[y][x] = !modules[y][x]
            }
        }

        private fun penalty(): Int {
            var result = 0
            fun runs(get: (Int, Int) -> Boolean) {
                for (a in 0 until size) {
                    var run = 1
                    for (b in 1 until size) {
                        if (get(a, b) == get(a, b - 1)) {
                            run++
                            if (run == 5) result += 3 else if (run > 5) result++
                        } else run = 1
                    }
                }
            }
            runs { a, b -> modules[a][b] }
            runs { a, b -> modules[b][a] }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = modules[y][x]
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) result += 3
            }
            val pattern = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
            fun finderLike(get: (Int, Int) -> Boolean) {
                for (a in 0 until size) for (b in 0..size - pattern.size) {
                    if (pattern.indices.all { get(a, b + it) == pattern[it] }) result += 40
                    if (pattern.indices.all { get(a, b + it) == pattern[pattern.size - 1 - it] }) result += 40
                }
            }
            finderLike { a, b -> modules[a][b] }
            finderLike { a, b -> modules[b][a] }
            val dark = modules.sumOf { row -> row.count { it } }
            val total = size * size
            result += ((kotlin.math.abs(dark * 20 - total * 10) + total - 1) / total - 1) * 10
            return result
        }
    }
}

package io.github.zaryob.fumiha.djvu

import java.io.File
import java.io.RandomAccessFile

private class RandomAccessFileDjvuSource(file: File) : DjvuSource {
    private val raf = RandomAccessFile(file, "r")
    override val length: Long = raf.length()

    override fun readAt(offset: Long, length: Int): ByteArray {
        val bytes = ByteArray(length)
        synchronized(raf) {
            raf.seek(offset)
            raf.readFully(bytes)
        }
        return bytes
    }

    override fun close() {
        raf.close()
    }
}

fun DjvuFile(file: File): DjvuFile = DjvuFile(RandomAccessFileDjvuSource(file))

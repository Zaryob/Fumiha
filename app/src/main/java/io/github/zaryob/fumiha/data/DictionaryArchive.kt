package io.github.zaryob.fumiha.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.tukaani.xz.XZInputStream

private const val MAX_ARCHIVE_BYTES = 640L * 1024 * 1024
private val archiveSuffixes = listOf(".zip", ".tar", ".tar.gz", ".tgz", ".tar.bz2", ".tar.xz")
private val gcideVolume = Regex("cide\\.[a-z]")

internal fun isDictionaryArchive(name: String) = archiveSuffixes.any(name::endsWith)

internal fun isGcideVolume(name: String) = gcideVolume.matches(name.substringAfterLast('/'))

internal fun isDictionaryFile(name: String): Boolean {
    val filename = name.lowercase(Locale.ROOT)
    return isDictionaryArchive(filename) || filename.endsWith(".ifo") || filename.endsWith(".tsv") ||
        filename.endsWith(".tsv.gz") || filename.endsWith(".txt") || filename.endsWith(".txt.gz")
}

internal fun unpackDictionary(
    input: InputStream,
    name: String,
    directory: File,
    checkCancelled: () -> Unit,
): Map<String, File> {
    val files = mutableMapOf<String, File>()
    var remaining = MAX_ARCHIVE_BYTES
    var entries = 0
    val buffer = ByteArray(32 * 1024)
    fun readEntry(path: String, regularFile: Boolean, stream: InputStream) {
        checkCancelled()
        if (++entries > 10_000) throw IOException("Too many dictionary archive entries")
        val key = path.replace('\\', '/').removePrefix("./").lowercase(Locale.ROOT)
        val member = key.substringAfterLast('/')
        val keep = regularFile && !key.startsWith("__macosx/") && !member.startsWith('.') &&
            (member.endsWith(".ifo") || member.endsWith(".idx") || member.endsWith(".idx.gz") ||
                member.endsWith(".dict") || member.endsWith(".dict.dz") || member.endsWith(".dict.gz") ||
                member.endsWith(".syn") || member.endsWith(".tsv") || member.endsWith(".tsv.gz") || isGcideVolume(member) ||
                member == "index.json" || isYomitanTermBank(member))
        // Archive paths are used only for matching members, never as cache file paths.
        val staged = if (keep) File(directory, entries.toString()) else null
        staged?.outputStream()?.buffered().use { output ->
            while (true) {
                checkCancelled()
                val count = stream.read(buffer)
                if (count < 0) break
                remaining -= count
                if (remaining < 0) throw IOException("Dictionary archive exceeds its size limit")
                output?.write(buffer, 0, count)
            }
        }
        if (staged != null && files.put(key, staged) != null) {
            throw IOException("Duplicate dictionary archive member")
        }
    }
    if (name.endsWith(".zip")) {
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                readEntry(entry.name, !entry.isDirectory, zip)
            }
        }
    } else {
        val tarBytes = when {
            name.endsWith(".gz") || name.endsWith(".tgz") -> GZIPInputStream(input)
            name.endsWith(".bz2") -> BZip2CompressorInputStream(input)
            name.endsWith(".xz") -> XZInputStream(input, 64 * 1024)
            else -> input
        }
        TarArchiveInputStream(tarBytes.limited(MAX_ARCHIVE_BYTES)).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                readEntry(entry.name, entry.isFile && !entry.isSparse, tar)
            }
        }
    }
    return files
}

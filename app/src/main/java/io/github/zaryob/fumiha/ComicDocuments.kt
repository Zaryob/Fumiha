package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.FixedPageDocument
import io.github.zaryob.fumiha.pdf.PageScratch
import io.github.zaryob.fumiha.pdf.PdfFrame
import io.github.zaryob.fumiha.pdf.PdfRaster
import io.github.zaryob.fumiha.pdf.PdfViewport
import io.github.zaryob.fumiha.pdf.resolveViewportFrame

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import android.util.Xml
import io.github.zaryob.fumiha.comic.CompressedRarArchiveException
import io.github.zaryob.fumiha.comic.RarArchive
import io.github.zaryob.fumiha.comic.RarSource
import io.github.zaryob.fumiha.data.Metadata
import io.github.zaryob.fumiha.engine.DocumentTimeline
import kotlinx.coroutines.ensureActive
import org.xmlpull.v1.XmlPullParser
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class CompressedRarUnsupportedException : IOException("Compressed RAR entries require non-free UnRAR and are not supported")

internal class ComicDocument private constructor(
    private val archive: ComicArchive,
    private val ownedTempFile: File?,
) : FixedPageDocument {
    override val timeline = DocumentTimeline(archive.pageCount, emptyList(), emptyList())
    override val rightToLeft = archive.readInfo().rightToLeft
    private var closed = false
    private val frames = object : LruCache<PdfViewport, PdfFrame>(24 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.byteCount
    }
    private val thumbnails = object : LruCache<PdfViewport, PdfFrame>(4 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.byteCount
    }
    private val pageBounds = LruCache<Int, RectF>(128)
    private val dimensions = LruCache<Int, Pair<Int, Int>>(256)
    private val scratch = PageScratch()

    override suspend fun render(viewport: PdfViewport): PdfFrame? = render(viewport, frames, trimMargins = true)

    override suspend fun thumbnail(page: Int): Bitmap? =
        render(PdfViewport(page, 192, 256, "fit", 1f, 0, 0), thumbnails, trimMargins = false)?.bitmap

    private suspend fun render(
        viewport: PdfViewport,
        cache: LruCache<PdfViewport, PdfFrame>,
        trimMargins: Boolean,
    ): PdfFrame? {
        val context = coroutineContext
        return synchronized(this) {
            context.ensureActive()
            if (closed) return@synchronized null
            cache.get(viewport)?.let { return@synchronized it }
            val pageIndex = viewport.page - 1
            if (pageIndex !in 0 until archive.pageCount) return@synchronized null
            val encoded = archive.readPageBytes(pageIndex) ?: return@synchronized null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@synchronized null
            dimensions.put(viewport.page, srcW to srcH)

            val fullPage = RectF(0f, 0f, srcW.toFloat(), srcH.toFloat())
            val layout = resolveViewportFrame(
                viewport = viewport,
                fullPage = fullPage,
                trimMargins = trimMargins,
                cachedBounds = { pageBounds.get(viewport.page) },
                computeBounds = {
                    val sample = decodeSampledBitmap(encoded, 720, 720)
                    try {
                        computeComicContentBounds(sample, fullPage).also { pageBounds.put(viewport.page, it) }
                    } finally {
                        sample?.recycle()
                    }
                },
            )
            val targetEdge = maxOf(layout.clip.width(), layout.clip.height(), 1)
            val regionFracW = (layout.region.width() / fullPage.width()).coerceIn(0.05f, 1f)
            val regionFracH = (layout.region.height() / fullPage.height()).coerceIn(0.05f, 1f)
            val desiredFullW = (targetEdge / regionFracW).roundToInt().coerceAtLeast(1)
            val desiredFullH = (targetEdge / regionFracH).roundToInt().coerceAtLeast(1)
            val sourceBitmap = decodeSampledBitmap(encoded, desiredFullW, desiredFullH) ?: return@synchronized null

            val display = cache === frames
            val bitmap = if (display) scratch.take(layout.area.width(), layout.area.height())
            else Bitmap.createBitmap(layout.area.width(), layout.area.height(), Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            try {
                val canvas = Canvas(bitmap)
                val sampleScaleX = sourceBitmap.width.toFloat() / srcW
                val sampleScaleY = sourceBitmap.height.toFloat() / srcH
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                val drawMatrix = android.graphics.Matrix().apply {
                    setScale(
                        (layout.scale * layout.density) / sampleScaleX,
                        (layout.scale * layout.density) / sampleScaleY,
                    )
                    postTranslate(
                        layout.offsetX * layout.density - layout.area.left,
                        layout.offsetY * layout.density - layout.area.top,
                    )
                }
                if (!trimMargins) {
                    canvas.clipRect(
                        layout.clip.left.toFloat(),
                        layout.clip.top.toFloat(),
                        layout.clip.right.toFloat(),
                        layout.clip.bottom.toFloat(),
                    )
                }
                canvas.drawBitmap(sourceBitmap, drawMatrix, paint)
            } catch (error: Exception) {
                if (!display) bitmap.recycle()
                throw error
            } finally {
                sourceBitmap.recycle()
            }

            PdfFrame(
                page = viewport.page,
                bitmap = if (display) scratch.publish(bitmap) else bitmap,
                rasterBounds = layout.rasterBounds,
                maxPanX = layout.maxX,
                maxPanY = layout.maxY,
                scale = layout.scale,
                offsetX = layout.offsetX,
                offsetY = layout.offsetY,
                region = layout.region,
                pageWidth = fullPage.width(),
                pageHeight = fullPage.height(),
            ).also { cache.put(viewport, it) }
        }
    }

    override suspend fun renderForText(index: Int, edge: Int): PdfRaster? {
        val job = coroutineContext
        return synchronized(this) {
            job.ensureActive()
            if (closed) return@synchronized null
            val encoded = archive.readPageBytes(index - 1) ?: return@synchronized null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@synchronized null
            val bitmap = decodeSampledBitmap(encoded, edge, edge) ?: return@synchronized null
            PdfRaster(bitmap, bounds.outWidth, bounds.outHeight)
        }
    }

    fun isSpreadPage(page: Int): Boolean {
        val dims = dimensions.get(page) ?: return false
        return dims.first > dims.second * 1.05f
    }

    override fun trimMemory() = synchronized(this) {
        frames.evictAll()
        thumbnails.evictAll()
        scratch.release()
    }

    override fun close() {
        synchronized(this) {
            closed = true
            frames.evictAll()
            thumbnails.evictAll()
            scratch.release()
            archive.close()
            ownedTempFile?.delete()
        }
    }

    companion object {
        fun openFile(file: File, deleteOnClose: Boolean): ComicDocument {
            val archive = openComicArchive(file)
            if (archive.pageCount == 0) {
                archive.close()
                if (deleteOnClose) file.delete()
                throw IOException("Comic archive has no image pages")
            }
            return ComicDocument(archive, file.takeIf { deleteOnClose })
        }
    }
}

internal interface ComicArchive : Closeable {
    val pageCount: Int
    fun readPageBytes(index: Int): ByteArray?
    fun readInfo(): ComicInfo
    fun readMetadata(): Metadata = readInfo().metadata
}

/** What a comic's ComicInfo.xml says of it. A manga names itself one that is read towards the left. */
internal class ComicInfo(val metadata: Metadata = Metadata(), val rightToLeft: Boolean = false)

internal fun openComicArchive(file: File): ComicArchive {
    val header = ByteArray(8)
    val read = file.inputStream().use { it.read(header) }
    val sig = header.copyOf(read.coerceAtLeast(0))
    return if (RarArchive.isRarSignature(sig)) {
        RarComicArchive.open(file)
    } else {
        ZipComicArchive(ZipFile(file))
    }
}

private class ZipComicArchive(private val zip: ZipFile) : ComicArchive {
    private val imageEntries = zip.entries().asSequence()
        .filter { !it.isDirectory && RarArchive.isComicImagePath(it.name) }
        .sortedWith { a, b -> RarArchive.compareNaturalPaths(a.name, b.name) }
        .toList()

    override val pageCount get() = imageEntries.size

    override fun readPageBytes(index: Int): ByteArray? {
        val entry = imageEntries.getOrNull(index) ?: return null
        if (entry.size > MAX_IMAGE_BYTES) return null
        return zip.getInputStream(entry).use { it.readBytesLimit(MAX_IMAGE_BYTES) }
    }

    override fun readInfo(): ComicInfo {
        val infoEntry = zip.entries().asSequence().firstOrNull {
            !it.isDirectory && it.name.substringAfterLast('/').equals("ComicInfo.xml", ignoreCase = true)
        }
        val base = infoEntry?.takeIf { it.size in 1..XML_LIMIT }?.let { entry ->
            runCatching { zip.getInputStream(entry).use(::parseComicInfoXml) }.getOrNull()
        } ?: ComicInfo()
        return ComicInfo(base.metadata.copy(pages = pageCount.takeIf { it > 0 }), base.rightToLeft)
    }

    override fun close() = zip.close()
}

private class RafRarSource(private val raf: RandomAccessFile) : RarSource {
    override val length: Long get() = raf.length()

    override fun readAt(offset: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val avail = (this.length - offset).coerceIn(0L, length.toLong()).toInt()
        if (avail <= 0) return ByteArray(0)
        raf.seek(offset)
        val buf = ByteArray(avail)
        raf.readFully(buf)
        return buf
    }

    override fun close() = raf.close()
}

private class RarComicArchive(private val archive: RarArchive) : ComicArchive {
    override val pageCount get() = archive.pageCount

    override fun readPageBytes(index: Int): ByteArray? = try {
        archive.readPageBytes(index)
    } catch (_: CompressedRarArchiveException) {
        throw CompressedRarUnsupportedException()
    }

    override fun readInfo(): ComicInfo {
        val info = archive.readComicInfoBytes()?.let { bytes ->
            runCatching { bytes.inputStream().use(::parseComicInfoXml) }.getOrNull()
        } ?: ComicInfo()
        return ComicInfo(info.metadata.copy(pages = pageCount.takeIf { it > 0 }), info.rightToLeft)
    }

    override fun close() = archive.close()

    companion object {
        fun open(file: File): RarComicArchive {
            val raf = RandomAccessFile(file, "r")
            return try {
                RarComicArchive(RarArchive.open(RafRarSource(raf)))
            } catch (_: CompressedRarArchiveException) {
                raf.close()
                throw CompressedRarUnsupportedException()
            } catch (error: Throwable) {
                raf.close()
                throw error
            }
        }
    }
}

internal fun parseComicInfoXml(stream: InputStream): ComicInfo {
    val parser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        setInput(stream, null)
    }
    var title = ""
    var writer = ""
    var penciller = ""
    var series = ""
    var seriesIndex = 0
    val tags = linkedSetOf<String>()
    var manga = ""
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType != XmlPullParser.START_TAG) continue
        when (parser.name.lowercase()) {
            "title" -> if (title.isEmpty()) title = parser.nextText().trim()
            "writer" -> if (writer.isEmpty()) writer = parser.nextText().trim()
            "penciller" -> if (penciller.isEmpty()) penciller = parser.nextText().trim()
            "series" -> if (series.isEmpty()) series = parser.nextText().trim()
            "number" -> if (seriesIndex == 0) {
                seriesIndex = parser.nextText().trim().toDoubleOrNull()?.roundToInt()?.coerceAtLeast(0) ?: 0
            }
            "manga" -> manga = parser.nextText().trim()
            "genre", "tags" -> {
                parser.nextText().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                    .forEach { if (tags.size < 8) tags.add(it.take(48)) }
            }
        }
    }
    val metadata = Metadata(
        title = title.take(512),
        author = writer.ifEmpty { penciller }.take(512),
        series = series.take(256),
        seriesIndex = seriesIndex,
        tags = tags.toList(),
    )
    return ComicInfo(metadata, manga.equals("YesAndRightToLeft", ignoreCase = true))
}

private fun decodeSampledBitmap(encoded: ByteArray, targetWidth: Int, targetHeight: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply { inSampleSize = 1 }
    while (bounds.outWidth / (options.inSampleSize * 2) >= targetWidth.coerceAtLeast(1) &&
        bounds.outHeight / (options.inSampleSize * 2) >= targetHeight.coerceAtLeast(1)
    ) {
        options.inSampleSize *= 2
    }
    return BitmapFactory.decodeByteArray(encoded, 0, encoded.size, options)
}

internal fun computeComicContentBounds(bitmap: Bitmap?, fullPage: RectF): RectF {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return RectF(fullPage)
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    var left = w
    var top = h
    var right = -1
    var bottom = -1
    for (y in 0 until h step 2) {
        val row = y * w
        for (x in 0 until w step 2) {
            val px = pixels[row + x]
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            if (r < 245 || g < 245 || b < 245) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
    }
    if (right <= left || bottom <= top) return RectF(fullPage)
    val padX = (w * 0.02f).roundToInt()
    val padY = (h * 0.02f).roundToInt()
    val sx = fullPage.width() / w
    val sy = fullPage.height() / h
    return RectF(
        ((left - padX).coerceAtLeast(0)) * sx,
        ((top - padY).coerceAtLeast(0)) * sy,
        ((right + padX).coerceAtMost(w)) * sx,
        ((bottom + padY).coerceAtMost(h)) * sy,
    )
}

private fun InputStream.readBytesLimit(limit: Int): ByteArray? {
    val buffer = ByteArray(16 * 1024)
    val out = java.io.ByteArrayOutputStream()
    var total = 0
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        if (total > limit) return null
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

private const val MAX_IMAGE_BYTES = 24 * 1024 * 1024
private const val XML_LIMIT = 2 * 1024 * 1024L

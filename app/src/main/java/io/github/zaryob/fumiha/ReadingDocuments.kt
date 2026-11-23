package io.github.zaryob.fumiha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.LruCache
import io.github.zaryob.fumiha.data.DocumentMetadata
import io.github.zaryob.fumiha.data.OpenPdf
import io.github.zaryob.fumiha.prototype.engine.DemoChapter
import io.github.zaryob.fumiha.prototype.engine.DemoDocument
import java.io.Closeable
import java.io.IOException
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.isRestricted
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.HttpClient
import org.readium.r2.shared.util.http.HttpError
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.epub.EpubParser

internal sealed interface ReadingDocument : Closeable {
    val timeline: DemoDocument
}

internal data class PdfViewport(
    val page: Int,
    val width: Int,
    val height: Int,
    val mode: String,
    val zoom: Float,
    val panX: Int,
    val panY: Int,
)

internal data class PdfFrame(
    val bitmap: Bitmap,
    val maxPanX: Int,
    val maxPanY: Int,
)

internal class PdfDocument private constructor(private val source: OpenPdf) : ReadingDocument {
    override val timeline = DemoDocument(source.renderer.pageCount, emptyList(), emptyList())
    private var closed = false
    private val frames = object : LruCache<PdfViewport, PdfFrame>(24 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.bitmap.allocationByteCount
    }

    @Synchronized
    fun render(viewport: PdfViewport): PdfFrame? {
        if (closed) return null
        frames.get(viewport)?.let { return it }
        return source.renderer.openPage(viewport.page - 1).use { page ->
            val width = viewport.width.toFloat()
            val height = viewport.height.toFloat()
            val widthScale = width / page.width
            val fit = min(widthScale, height / page.height)
            val scale = when (viewport.mode) {
                "width" -> widthScale
                "manual" -> fit * viewport.zoom
                else -> fit
            }
            val contentWidth = page.width * scale
            val contentHeight = page.height * scale
            val maxX = (contentWidth - width).roundToInt().coerceAtLeast(0)
            val maxY = (contentHeight - height).roundToInt().coerceAtLeast(0)
            val x = if (maxX == 0) (width - contentWidth) / 2 else -viewport.panX.coerceIn(0, maxX).toFloat()
            val y = if (maxY == 0) (height - contentHeight) / 2 else -viewport.panY.coerceIn(0, maxY).toFloat()
            val density = min(1f, sqrt(4_000_000f / (width * height)))
            val bitmap = Bitmap.createBitmap(
                (width * density).roundToInt().coerceAtLeast(1),
                (height * density).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            bitmap.eraseColor(Color.WHITE)
            val matrix = Matrix().apply {
                setScale(scale * density, scale * density)
                postTranslate(x * density, y * density)
            }
            page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            PdfFrame(bitmap, maxX, maxY)
        }.also { frames.put(viewport, it) }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        frames.evictAll()
        source.close()
    }

    companion object {
        suspend fun open(context: Context, uri: Uri): PdfDocument {
            val source = DocumentMetadata(context.contentResolver, context.cacheDir).openPdf(uri)
            if (source.renderer.pageCount > 0) return PdfDocument(source)
            source.close()
            throw IOException("PDF has no pages")
        }
    }
}

internal class EpubDocument private constructor(
    val publication: Publication,
    val positions: List<Locator>,
    private val chapters: Map<Int, Locator>,
    override val timeline: DemoDocument,
) : ReadingDocument {
    var current: Locator? = null
    var previous: Locator? = null

    fun locator(position: Int, chapter: Boolean = false): Locator? =
        (if (chapter) chapters[position] else null) ?: positions.getOrNull(position - 1)

    fun restore(location: String?): Locator? =
        location?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }

    override fun close() = publication.close()

    companion object {
        suspend fun open(context: Context, uri: Uri): EpubDocument {
            val url = uri.toAbsoluteUrl() ?: throw IOException("EPUB URI unavailable")
            val offline = object : HttpClient {
                override suspend fun stream(request: org.readium.r2.shared.util.http.HttpRequest) =
                    Try.failure(HttpError.IO(IOException("Network resources are disabled")))
            }
            val asset = AssetRetriever(context.contentResolver, offline).retrieve(url)
                .getOrElse { throw IOException(it.message) }
            val publication = try {
                PublicationOpener(EpubParser()).open(asset, allowUserInteraction = false)
                    .getOrElse { throw IOException(it.message) }
            } catch (error: Exception) {
                asset.close()
                throw error
            }
            try {
                if (publication.isRestricted) throw IOException("EPUB is restricted")
                val positions = publication.positions()
                if (positions.isEmpty()) throw IOException("EPUB has no reading positions")
                val firstPosition = positions.asReversed().associateBy { it.href }
                val chapterLinks = publication.tableOfContents.flatMap { it.withChildren() }.mapNotNull { link ->
                    val locator = publication.locatorFromLink(link) ?: return@mapNotNull null
                    val position = firstPosition[locator.href]?.locations?.position ?: return@mapNotNull null
                    val label = link.title?.takeUnless { it.isBlank() } ?: return@mapNotNull null
                    DemoChapter(label, position) to locator
                }.distinctBy { it.first.page }
                return EpubDocument(
                    publication, positions, chapterLinks.associate { (chapter, locator) -> chapter.page to locator },
                    DemoDocument(positions.size, chapterLinks.map { it.first }.sortedBy { it.page }, emptyList()),
                )
            } catch (error: Exception) {
                publication.close()
                throw error
            }
        }
    }
}

private fun org.readium.r2.shared.publication.Link.withChildren(): List<org.readium.r2.shared.publication.Link> =
    listOf(this) + children.flatMap { it.withChildren() }

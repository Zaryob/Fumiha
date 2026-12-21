package io.github.zaryob.fumiha

import android.content.Context
import android.net.Uri
import android.util.Log
import io.github.zaryob.fumiha.convert.ConvertedBooks
import io.github.zaryob.fumiha.convert.MobiDrmException
import io.github.zaryob.fumiha.data.DocumentMetadata
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.engine.DocumentEngine
import io.github.zaryob.fumiha.pdf.PdfDocument
import io.github.zaryob.fumiha.pdf.ReadingDocument
import kotlinx.coroutines.CancellationException
import java.io.File

internal data class AndroidBookSource(val uri: Uri, val encoding: String?)

/** Opens a PDF with the renderer the app reads fixed pages with. */
internal suspend fun openPdfDocument(context: Context, uri: Uri): PdfDocument =
    PdfDocument.open(context, uri, DocumentMetadata(context.contentResolver, context.cacheDir).openPdf(uri))

internal class AndroidDocumentEngine(
    private val context: Context,
    private val localCopy: suspend (Uri) -> File,
) : DocumentEngine<AndroidBookSource, ReadingDocument> {
    private val converted = ConvertedBooks(File(context.cacheDir, "converted-books"))

    override suspend fun open(source: AndroidBookSource, format: BookFormat): ReadingDocument = when (format) {
        BookFormat.PDF -> openPdfDocument(context, source.uri)
        BookFormat.EPUB -> EpubDocument.open(context, source.uri)
        BookFormat.CBZ, BookFormat.CBR -> ComicDocument.openFile(localCopy(source.uri), deleteOnClose = true)
        BookFormat.DJVU -> DjvuDocument.openFile(localCopy(source.uri), deleteOnClose = true)
        BookFormat.TXT, BookFormat.FB2, BookFormat.MOBI -> openConverted(source, format)
    }

    /**
     * MOBI and FB2 are read as EPUBs, and so is a Japanese text file, which wants vertical lines and
     * furigana. The plain-text reader remains for other text and for books the converter rejects.
     */
    private suspend fun openConverted(source: AndroidBookSource, format: BookFormat): ReadingDocument {
        val local = localCopy(source.uri)
        try {
            val text = if (format == BookFormat.TXT) {
                japaneseText(local, source.encoding)
                    ?: return PagedTextDocument.openFile(local, format, source.encoding, deleteOnClose = true)
            } else {
                null
            }
            val epub = converted.epub(local, format, text)
            local.delete()
            return EpubDocument.open(context, Uri.fromFile(epub))
        } catch (error: CancellationException) {
            local.delete()
            throw error
        } catch (error: MobiDrmException) {
            local.delete()
            throw DrmProtectedDocumentException()
        } catch (error: Exception) {
            Log.w("Fumiha", "Reading $format without conversion", error)
            if (!local.isFile) return PagedTextDocument.openFile(localCopy(source.uri), format, source.encoding, deleteOnClose = true)
            return PagedTextDocument.openFile(local, format, source.encoding, deleteOnClose = true)
        }
    }
}

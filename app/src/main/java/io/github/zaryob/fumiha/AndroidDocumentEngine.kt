package io.github.zaryob.fumiha

import android.content.Context
import android.net.Uri
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.engine.DocumentEngine
import java.io.File

internal data class AndroidBookSource(val uri: Uri, val encoding: String?)

internal class AndroidDocumentEngine(
    private val context: Context,
    private val localCopy: suspend (Uri) -> File,
) : DocumentEngine<AndroidBookSource, ReadingDocument> {
    override suspend fun open(source: AndroidBookSource, format: BookFormat): ReadingDocument = when (format) {
        BookFormat.PDF -> PdfDocument.open(context, source.uri)
        BookFormat.EPUB -> EpubDocument.open(context, source.uri)
        BookFormat.CBZ, BookFormat.CBR -> ComicDocument.openFile(localCopy(source.uri), deleteOnClose = true)
        BookFormat.TXT, BookFormat.FB2, BookFormat.MOBI ->
            PagedTextDocument.openFile(localCopy(source.uri), format, source.encoding, deleteOnClose = true)
    }
}

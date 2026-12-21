package io.github.zaryob.fumiha.pdf

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File

/** [stamp] tells one state of the file from another. */
class OpenPdf(
    val renderer: PdfRenderer, private val copy: File? = null, val stamp: String? = null,
    /** The same file once more, for another reader of it. */
    val reopen: () -> ParcelFileDescriptor? = { null },
) : Closeable {
    override fun close() {
        try {
            renderer.close()
        } finally {
            copy?.delete()
        }
    }
}

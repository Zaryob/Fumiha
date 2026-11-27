package io.github.zaryob.fumiha

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CustomReaderFontsTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun keepsFourFacesAndRejectsInvalidReplacement() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resolver = context.contentResolver
        val destination = files.newFolder()
        val sources = listOf("Regular", "Italic", "Bold", "BoldItalic").map { style ->
            Uri.fromFile(File("/system/fonts/NotoSerif-$style.ttf"))
        }
        val family = importCustomFontFamily(resolver, destination, sources)
        val faces = readCustomFontFaces(family.encode(), "")
        assertEquals("NotoSerif", family.name)
        assertEquals(setOf(400 to false, 400 to true, 700 to false, 700 to true), faces.map { it.weight to it.italic }.toSet())
        assertEquals(faces, readCustomFontFaces(family.encode(), family.regular.path))
        for (face in faces) {
            val paint = Paint().apply { typeface = Typeface.createFromFile(face.path) }
            assertTrue(listOf("İ", "ı", "ğ", "ş", "ö", "ü", "ç").all(paint::hasGlyph))
        }
        val invalidFont = files.newFile("broken.ttf").apply { writeText("not a font") }
        assertTrue(runCatching { importCustomFontFamily(resolver, destination, listOf(sources.first(), Uri.fromFile(invalidFont))) }.isFailure)
        assertEquals(faces, readCustomFontFaces(family.encode(), family.regular.path))
        assertEquals(1, destination.listFiles()?.size)
    }
}

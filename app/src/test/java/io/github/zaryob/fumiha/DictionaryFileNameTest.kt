package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.dictionaryFileName
import org.junit.Assert.assertEquals
import org.junit.Test

class DictionaryFileNameTest {
    @Test fun theEndingIsLeftOut() {
        assertEquals("GCIDE", dictionaryFileName(listOf("GCIDE.tar.gz")))
        assertEquals("Turkce-sozluk 2.1", dictionaryFileName(listOf("Turkce-sozluk 2.1.tsv")))
    }

    @Test fun ofSeveralFilesTheOneThatDescribesTheRestIsNamed() {
        assertEquals("words", dictionaryFileName(listOf("words-data.dict.dz", "words.idx", "words.ifo")))
    }

    @Test fun aFileWithoutANameSaysNothing() {
        assertEquals("", dictionaryFileName(listOf("")))
    }
}

package io.github.zaryob.fumiha.engine

import java.text.Normalizer

actual fun normalizeUnicodeNfc(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFC)

actual fun normalizeUnicodeNfd(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)

package io.github.zaryob.fumiha.engine

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.precomposedStringWithCanonicalMapping

@OptIn(BetaInteropApi::class)
actual fun normalizeUnicodeNfc(text: String): String =
    NSString.create(string = text).precomposedStringWithCanonicalMapping

@OptIn(BetaInteropApi::class)
actual fun normalizeUnicodeNfd(text: String): String =
    NSString.create(string = text).decomposedStringWithCanonicalMapping

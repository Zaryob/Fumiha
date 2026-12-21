package io.github.zaryob.fumiha.reader

// The platform ink interfaces now live in :ink. These aliases keep the reader's public names.
typealias InkPreviewFrame = io.github.zaryob.fumiha.ink.InkPreviewFrame
typealias NativeStrokeRenderer = io.github.zaryob.fumiha.ink.NativeStrokeRenderer

val LocalInkPreviewFrame get() = io.github.zaryob.fumiha.ink.LocalInkPreviewFrame
val LocalNativeStrokeRenderer get() = io.github.zaryob.fumiha.ink.LocalNativeStrokeRenderer

const val NATIVE_SAMPLE_STRIDE = io.github.zaryob.fumiha.ink.NATIVE_SAMPLE_STRIDE

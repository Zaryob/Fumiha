package io.github.zaryob.fumiha.engine

// The ink samples now live in :ink. These aliases and forwarders keep the engine's existing
// names and signatures working for the rest of the codebase.
typealias InkSample = io.github.zaryob.fumiha.ink.InkSample

fun normalizeInkPressure(pressure: Float, maximum: Float): Float? =
    io.github.zaryob.fumiha.ink.normalizeInkPressure(pressure, maximum)
fun usesPressureWidth(tool: String): Boolean = io.github.zaryob.fumiha.ink.usesPressureWidth(tool)
fun recordsInkPressure(tool: String): Boolean = io.github.zaryob.fumiha.ink.recordsInkPressure(tool)
fun recordsInkTilt(tool: String): Boolean = io.github.zaryob.fumiha.ink.recordsInkTilt(tool)
fun inkWidthFactor(pressure: Float?): Float = io.github.zaryob.fumiha.ink.inkWidthFactor(pressure)
fun parseInkSamples(encoded: String): List<InkSample> = io.github.zaryob.fumiha.ink.parseInkSamples(encoded)
fun encodeInkSamples(points: List<InkSample>): String = io.github.zaryob.fumiha.ink.encodeInkSamples(points)

package io.github.zaryob.fumiha.notebook

internal expect fun notebookUptimeMillis(): Long
internal expect fun notebookEpochMillis(): Long

internal expect class PlatformLock()

internal expect fun <T> withPlatformLock(lock: PlatformLock, block: () -> T): T

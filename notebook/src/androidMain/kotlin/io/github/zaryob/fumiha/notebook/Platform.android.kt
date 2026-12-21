package io.github.zaryob.fumiha.notebook

import android.os.SystemClock

internal actual fun notebookUptimeMillis(): Long = SystemClock.uptimeMillis()
internal actual fun notebookEpochMillis(): Long = System.currentTimeMillis()

internal actual class PlatformLock actual constructor()

internal actual fun <T> withPlatformLock(lock: PlatformLock, block: () -> T): T = synchronized(lock, block)

package io.github.zaryob.fumiha.notebook

import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRecursiveLock
import platform.Foundation.timeIntervalSince1970

internal actual fun notebookUptimeMillis(): Long = (NSProcessInfo.processInfo.systemUptime * 1000.0).toLong()
internal actual fun notebookEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

internal actual class PlatformLock actual constructor() {
    internal val lock = NSRecursiveLock()
}

internal actual fun <T> withPlatformLock(lock: PlatformLock, block: () -> T): T {
    lock.lock.lock()
    return try {
        block()
    } finally {
        lock.lock.unlock()
    }
}

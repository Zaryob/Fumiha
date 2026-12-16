plugins {
    id("com.android.library") version "9.5.3" apply false
    id("com.android.application") version "9.5.3" apply false
    // The Android plugin compiles Kotlin itself, in the version this one names.
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.compose") version "1.12.2" apply false
    // engine, data, and core-ui are Kotlin Multiplatform modules, built for Android and iOS.
    id("com.android.kotlin.multiplatform.library") version "9.5.3" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.5.0" apply false
}

buildscript {
    repositories { google() }
    // The one that comes with the Android plugin cannot read what Kotlin 2.4 writes, which asks for 9.1.29 or newer.
    dependencies { classpath("com.android.tools:r8:9.1.57") }
}

plugins {
    id("com.android.library") version "8.13.2" apply false
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

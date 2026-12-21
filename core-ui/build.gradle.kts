plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    jvmToolchain(17)

    android {
        namespace = "io.github.zaryob.fumiha.core.ui"
        compileSdk = 37
        minSdk = 26
        androidResources { enable = true }
        withHostTest {}
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":engine"))
            api(project(":ink"))
            api("org.jetbrains.compose.foundation:foundation:1.12.2")
            api("org.jetbrains.compose.material3:material3:1.12.0-alpha03")
            api("org.jetbrains.compose.components:components-resources:1.12.2")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        // The composition test runs on the iOS simulator, where Compose's test host is available.
        iosTest.dependencies {
            implementation("org.jetbrains.compose.ui:ui-test:1.12.2")
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "io.github.zaryob.fumiha.core.ui.resources"
    generateResClass = always
}

dependencies {
    constraints {
        add("androidMainApi", "androidx.activity:activity-compose:1.11.0")
        add("androidMainApi", "androidx.activity:activity-ktx:1.11.0")
        add("androidMainApi", "androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
        add("androidMainApi", "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
        add("androidMainApi", "org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    }
}

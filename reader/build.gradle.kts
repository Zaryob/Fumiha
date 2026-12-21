plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    jvmToolchain(17)

    android {
        namespace = "io.github.zaryob.fumiha.reader"
        compileSdk = 37
        minSdk = 26
        androidResources { enable = true }
        withHostTest {}
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":data"))
            api(project(":ink"))
            api(project(":notebook"))
            implementation(project(":core-ui"))
            implementation("org.jetbrains.compose.foundation:foundation:1.12.2")
            implementation("org.jetbrains.compose.material3:material3:1.12.0-alpha03")
            implementation("org.jetbrains.compose.components:components-resources:1.12.2")
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.11.0")
            implementation("androidx.ink:ink-brush:1.0.0")
            implementation("androidx.ink:ink-rendering:1.0.0")
            implementation("androidx.ink:ink-strokes:1.0.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        // The split composition test runs on the iOS simulator, where Compose's test host is available.
        iosTest.dependencies {
            implementation("org.jetbrains.compose.ui:ui-test:1.12.2")
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "io.github.zaryob.fumiha.reader.resources"
    generateResClass = always
}

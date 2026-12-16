import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    jvmToolchain(17)

    android {
        namespace = "io.github.zaryob.fumiha.prototype.data"
        compileSdk = 37
        minSdk = 26
        // The sample library the prototype screen opens with is a raw resource.
        androidResources { enable = true }
        withHostTest {}
    }
    val device = iosArm64()
    val simulator = iosSimulatorArm64 {
        // The tests run optimized, as the app does: unoptimized, the long scribble takes 2.7 s
        // where the app takes 0.5 s, and its test allows 2.
        binaries.test(listOf(NativeBuildType.RELEASE))
        testRuns["test"].setExecutionSourceFrom(binaries.getTest(NativeBuildType.RELEASE))
    }
    listOf(device, simulator).forEach { target ->
        target.binaries.framework {
            baseName = "FumihaKit"
            isStatic = true
            export(project(":engine"))
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":engine"))
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

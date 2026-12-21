plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    jvmToolchain(17)

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "FumihaKit"
            isStatic = true
            binaryOption("bundleId", "io.github.zaryob.fumiha")
            export(project(":engine"))
            export(project(":data"))
            export(project(":core-ui"))
            export(project(":ink"))
            export(project(":notebook"))
            export(project(":library"))
            export(project(":reader"))
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":engine"))
            api(project(":data"))
            api(project(":core-ui"))
            api(project(":ink"))
            api(project(":notebook"))
            api(project(":library"))
            api(project(":reader"))
            implementation("org.jetbrains.compose.ui:ui:1.12.2")
            implementation("org.jetbrains.compose.foundation:foundation:1.12.2")
            implementation("org.jetbrains.compose.components:components-resources:1.12.2")
        }
    }
}

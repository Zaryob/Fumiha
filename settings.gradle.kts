pluginManagement {
    resolutionStrategy.eachPlugin {
        if (requested.id.id == "com.android.library" || requested.id.id == "com.android.kotlin.multiplatform.library") {
            useModule("com.android.tools.build:gradle:${requested.version}")
        }
        if (requested.id.id == "org.jetbrains.kotlin.multiplatform") useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:${requested.version}")
        // Named by its module, as its entry among the plugins was now and then not found in CI.
        if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://repo.boox.com/repository/maven-public/") {
            content {
                includeGroup("com.onyx.android.sdk")
                includeGroup("pub.devrel")
                includeGroup("com.tencent")
                includeGroup("com.jakewharton.hugo.fix")
            }
        }
    }
}

rootProject.name = "Fumiha"
include(":app", ":core-ui", ":library", ":reader", ":engine", ":data", ":pdf", ":boox", ":shared", ":ink", ":notebook")
include(":samples:notebook-sample")

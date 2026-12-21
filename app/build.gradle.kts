plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}


// The version is written once, in version.xcconfig, which Xcode reads as well.
val fumihaVersion: Map<String, String> = rootProject.file("version.xcconfig").readLines()
    .map { it.substringBefore("//").trim() }
    .filter { '=' in it }
    .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }

android {
    namespace = "io.github.zaryob.fumiha"
    compileSdk = 37

    // The licence notices are kept once, with the shared reader, and packed from there: two copies
    // had drifted apart, and the shorter one lacked the licence texts.
    sourceSets["main"].assets.srcDir("../reader/src/commonMain/composeResources/files")

    defaultConfig {
        applicationId = "io.github.zaryob.fumiha"
        minSdk = 26
        targetSdk = 36
        versionCode = fumihaVersion.getValue("FUMIHA_VERSION_CODE").toInt()
        versionName = fumihaVersion.getValue("FUMIHA_VERSION_NAME")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Drive sync needs Google's installed-app client for this app; without one the build offers none.
        // Set fumiha.googleClientId in local.properties or FUMIHA_GOOGLE_CLIENT_ID in the environment.
        val googleClientId = (rootProject.file("local.properties").takeIf { it.exists() }?.readLines()
            ?.firstOrNull { it.startsWith("fumiha.googleClientId=") }?.substringAfter('=')?.trim()
            ?: System.getenv("FUMIHA_GOOGLE_CLIENT_ID").orEmpty())
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"$googleClientId\"")
        // A release goes out with Drive sync, so it is not built without the client. Debug builds go on
        // without one and offer no Drive sync.
        gradle.taskGraph.whenReady {
            val release = allTasks.any { it.project == project && it.name.contains("Release") && (it.name.startsWith("assemble") || it.name.startsWith("bundle") || it.name.startsWith("package")) }
            if (release && googleClientId.isEmpty()) {
                throw GradleException(
                    "A release build needs the Google client for Drive sync. Set fumiha.googleClientId in " +
                        "local.properties or FUMIHA_GOOGLE_CLIENT_ID in the environment.",
                )
            }
        }
        manifestPlaceholders["googleRedirectScheme"] =
            googleClientId.split('.').reversed().joinToString(".").ifEmpty { "io.github.zaryob.fumiha.nosync" }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            pickFirsts += "lib/*/libc++_shared.so"
            excludes += listOf("x86", "x86_64", "armeabi-v7a").flatMap { listOf("lib/$it/libonnxruntime.so", "lib/$it/libonnxruntime4j_jni.so") }
        }
        resources {
            excludes += listOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/ASL2.0",
            )
        }
    }

    // The key that published builds are signed with stays out of the repository: these four lines
    // belong in ~/.gradle/gradle.properties. Without them the release APK is built unsigned.
    val storePath = providers.gradleProperty("fumiha.storeFile").orNull
    if (storePath != null) signingConfigs.create("release") {
        storeFile = file(storePath)
        storePassword = providers.gradleProperty("fumiha.storePassword").orNull
        keyAlias = providers.gradleProperty("fumiha.keyAlias").orNull
        keyPassword = providers.gradleProperty("fumiha.keyPassword").orNull
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.findByName("release")
            // Shrinking takes the unused parts of the EPUB engine, Compose and ML Kit out of the app, which
            // otherwise carries 60 MB of code into memory on every start.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release code path, signed with the debug key so it installs over a debug build.
        // Used to measure speed on the device: a debuggable build turns off much of ART's
        // optimisation and runs Compose far slower than an installed release would.
        create("bench") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// No phone needs Pdfium for Intel processors; the emulators the tests run on do. MMKV comes with the
// BOOX pen SDK, which only a BOOX loads, and its Intel 64-bit build is not aligned to 16 KB pages,
// which Google Play asks of every 64-bit library.
androidComponents.onVariants { variant ->
    if (variant.buildType != "debug") variant.packaging.jniLibs.excludes.addAll(
        listOf("x86", "x86_64").flatMap { listOf("lib/$it/libpdfium.so", "lib/$it/libpdfiumandroid.so") } +
            "lib/x86_64/libmmkv.so",
    )
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":boox"))
    implementation(project(":core-ui"))
    implementation(project(":data"))
    implementation(project(":engine"))
    implementation(project(":ink"))
    implementation(project(":notebook"))
    implementation(project(":library"))
    implementation(project(":pdf"))
    implementation(project(":reader"))

    val readiumVersion = "3.1.2"
    implementation("org.readium.kotlin-toolkit:readium-streamer:$readiumVersion")
    implementation("org.readium.kotlin-toolkit:readium-navigator:$readiumVersion")
    // The EPUB engine already ships jsoup; the book converters use it to repair MOBI and FB2 markup.
    implementation("org.jsoup:jsoup:1.18.1")
    implementation("androidx.fragment:fragment-ktx:1.8.7")
    implementation("com.google.mlkit:translate:17.0.3")
    // Runs the natural voice; only its 64-bit ARM library is packed, see packaging below.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.11.0")
    // The fold and posture of a foldable's window, read by the root of every activity.
    implementation("androidx.window:window:1.5.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.12")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    // Builds a fake fold to check the window layout mapping.
    androidTestImplementation("androidx.window:window-testing:1.5.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

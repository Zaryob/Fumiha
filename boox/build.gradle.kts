plugins {
    id("com.android.library")
}

android {
    namespace = "io.github.zaryob.fumiha.boox"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    // The Onyx pen SDK ships a C++ runtime of its own; the app also gets one from other libraries.
    packaging {
        jniLibs {
            pickFirsts += "lib/*/libc++_shared.so"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":data"))
    implementation(project(":engine"))
    implementation(project(":reader"))

    // The BOOX pen and e-ink SDK, and the bypass for the hidden APIs it reaches (Android 11+).
    implementation("com.onyx.android.sdk:onyxsdk-device:1.3.7")
    implementation("com.onyx.android.sdk:onyxsdk-pen:1.5.4.4")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")

    testImplementation("junit:junit:4.13.2")
}

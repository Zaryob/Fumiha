plugins {
    id("com.android.library")
}

android {
    namespace = "io.github.zaryob.fumiha.prototype.data"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":engine"))
    testImplementation("junit:junit:4.13.2")
}

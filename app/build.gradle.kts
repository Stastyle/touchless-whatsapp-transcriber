plugins {
    id("com.android.application")
}

android {
    namespace = "com.touchless.studio.whatsapptranscriberb79459"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.touchless.studio.whatsapptranscriberb79459"
        minSdk = 26
        targetSdk = 35
        versionCode = 34
        versionName = "1.02.02"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {
    implementation(fileTree("libs") { include("*.jar") })
    implementation("dev.ffmpegkit-maintained:whisper-android:1.0.0")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.0.21")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okio:okio-jvm:3.6.0")
}

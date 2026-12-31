import java.util.Properties

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

// Der Signaturschluessel liegt nicht im oeffentlichen Quellcode, nur in keystore.properties (privat).
val keys = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
android {
    namespace = "de.pepesus.streamview"
    compileSdk = 35
    defaultConfig {
        applicationId = "de.pepesus.streamview"
        minSdk = 22
        targetSdk = 34
        versionCode = (project.findProperty("vc") as String?)?.toInt() ?: 5
        versionName = (project.findProperty("vn") as String?) ?: "0.5.0"
        buildConfigField("String", "UPDATE_URL", "\"${project.findProperty("upd") ?: "https://api.github.com/repos/PepeSus123/streamview/releases/latest"}\"")
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
    }
    signingConfigs { create("rel") {
        if (keys.isNotEmpty()) { storeFile = rootProject.file(keys.getProperty("file")); storePassword = keys.getProperty("password"); keyAlias = keys.getProperty("alias"); keyPassword = keys.getProperty("password") }
    } }
    if (project.hasProperty("emu")) defaultConfig.ndk { abiFilters += "x86" }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName(if (keys.isNotEmpty()) "rel" else "debug") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
    lint { checkReleaseBuilds = false }
    testOptions { unitTests { isIncludeAndroidResources = true; all {
        it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        it.systemProperty("robolectric.graphicsMode", "NATIVE")
        it.maxHeapSize = "2g"
        it.testLogging { showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    } } }
}
dependencies {
    val m3 = "1.6.1"
    implementation("androidx.media3:media3-exoplayer:$m3")
    implementation("androidx.media3:media3-exoplayer-hls:$m3")
    implementation("androidx.media3:media3-ui:$m3")
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:$m3+2")
    implementation("androidx.core:core:1.13.1")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

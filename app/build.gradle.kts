plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Optional stable release signing. Set these (CI decodes a base64 keystore secret into a file
// and exports them) to sign with a fixed key. Without them — e.g. local dev — the release build
// falls back to the auto-generated debug key so it stays buildable and sideloadable.
// Empty (not just unset): in CI the keystore step leaves KEYSTORE_FILE="" when no signing
// secret is configured, so a blank value counts as absent.
val releaseKeystore = System.getenv("KEYSTORE_FILE")?.trim()?.takeIf { it.isNotEmpty() }

// Release versions come from the git tag: release.yml exports VERSION_NAME=1.2.3 for tag v1.2.3.
// Local and manual builds fall back to a dev version. Every tag up to v1.0.0 shipped with the
// hard-coded versionCode 1, so the next release tag must be >= v1.0.1 (versionCode 10001).
val releaseVersion = System.getenv("VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
fun semverCode(v: String): Int {
    // Empty segments are skipped ("1..2" reads as 1.2), and anything after a segment's leading
    // digits is ignored ("3-rc1" reads as 3); missing segments count as 0.
    val nums = v.split('.').filter { it.isNotEmpty() }.take(3)
        .map { part -> Regex("""^\d+""").find(part)?.value?.toInt() ?: 0 }
        .let { it + List(3 - it.size) { 0 } }
    return nums[0] * 10000 + nums[1] * 100 + nums[2]
}

// The JDK version and vendor from gradle/gradle-daemon-jvm.properties; see the root build.gradle.kts.
val javaVersion = rootProject.extra["javaVersion"] as Int
val javaVendor = rootProject.extra["javaVendor"] as JvmVendorSpec

android {
    namespace = "com.trexx.shakeytroll"
    // Platform 37.2 (Android 17 QPR2), the newest stable SDK and the one moonlight-android and
    // android-torrtv compile against too, so all three need the same platform package. Compose
    // 1.13 (compose-bom 2026.11.x) declares a minimum compile SDK of 37.1 in its AAR metadata, so
    // a plain `compileSdk = 37` (meaning 37.0) fails checkAarMetadata. The minor level only
    // changes which APIs we compile against; minSdk/targetSdk are unaffected.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        applicationId = "com.trexx.shakeytroll"
        minSdk = 36
        targetSdk = 36
        versionName = releaseVersion ?: "1.0.0-dev"
        versionCode = releaseVersion?.let(::semverCode) ?: 1
    }
    testOptions {
        // JVM unit tests use JUnit 6 (Jupiter), which only runs on the JUnit Platform. There is no
        // vintage engine on the classpath, so a JUnit 4 test added by mistake would not compile
        // (no org.junit.Test) rather than being skipped silently.
        unitTests.all { it.useJUnitPlatform() }
    }
    lint {
        // CI gates on lintDebug: errors fail the build, warnings stay visible in the HTML report.
        abortOnError = true
        htmlReport = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(javaVersion)
        targetCompatibility = JavaVersion.toVersion(javaVersion)
    }
    buildFeatures {
        compose = true
    }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug {
            // Offers the en-XA/ar-XB pseudo-locales in system Settings on debug builds, to spot
            // any user-visible string that is still hardcoded.
            isPseudoLocalesEnabled = true
        }
        release {
            // Stable release key when configured (CI secret), otherwise the debug key so a local
            // `assembleRelease` still produces a sideloadable APK with zero setup.
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
            // R8 code + resource shrinking. Verify the BLE flow on-device after any keep-rule
            // change (this app has no reflection/serialization, so the risk is low).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}
// Compile Java and Kotlin with the JDK named in gradle/gradle-daemon-jvm.properties (read in the
// root build.gradle.kts). The daemon already runs on it, so this resolves to the same install and
// downloads nothing; it is set anyway so the compiler never depends on which JVM happens to host
// the daemon. The Kotlin compiler takes its JDK and jvmTarget from this toolchain too.
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(javaVersion)
        vendor = javaVendor
    }
}
dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

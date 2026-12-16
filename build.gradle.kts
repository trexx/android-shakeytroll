import java.util.Properties

// Plugin and library versions live in gradle/libs.versions.toml, which Renovate updates.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// gradle/gradle-daemon-jvm.properties is the one place the JDK version and vendor are set. Gradle
// runs its daemon on that JDK, CI's setup-java reads the same version, and the app module takes its
// toolchain and source/target level from the two values read here, so the JDK that runs the build,
// the one CI installs and the bytecode target cannot drift apart. Change it with
// `./gradlew updateDaemonJvm --jvm-version=<N> --jvm-vendor=adoptium`, which also refreshes the
// download URLs in that file. Android Lint cannot read class files newer than JDK 26's, and says so
// only in its log while still passing, so a bump past 26 needs lint's output checked by hand.
//
// moonlight-android and android-torrtv read the file the same way, in their root build files, and
// apply the values with the same two blocks in each module (compileOptions and java.toolchain).
val daemonJvm = providers.fileContents(layout.projectDirectory.file("gradle/gradle-daemon-jvm.properties")).asText
    .map { text -> Properties().apply { load(text.reader()) } }
    .get()
extra["javaVersion"] = daemonJvm.getProperty("toolchainVersion").toInt()
// updateDaemonJvm writes the vendor as the name of a JvmVendorSpec constant (ADOPTIUM, AZUL, ...).
extra["javaVendor"] = JvmVendorSpec::class.java.getField(daemonJvm.getProperty("toolchainVendor")).get(null) as JvmVendorSpec

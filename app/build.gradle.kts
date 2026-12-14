import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Für Tests im x86_64-Emulator: ./gradlew assembleDebug -Pemulator
val abi = if (providers.gradleProperty("emulator").isPresent) "x86_64" else "arm64-v8a"

android {
    namespace = "de.kalipocket.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.timhofmann27bot.hexdeck"
        minSdk = 26
        // Bewusst 28: Ab targetSdk 29 verbietet Android das Ausführen von
        // Programmen aus dem App-Speicher (W^X). proot braucht das, um Kali
        // zu starten. Termux macht es aus demselben Grund genauso.
        //noinspection ExpiredTargetSdkVersion
        targetSdk = 28
        versionCode = 1
        versionName = "0.1.0"

        ndk { abiFilters += abi }
    }

    // Eigener Release-Schlüssel: liegt nur auf Tims PC in keystore.properties
    // (nicht im Repo). Ohne die Datei wird wie bisher mit dem Debug-Schlüssel signiert.
    val keystoreFile = rootProject.file("keystore.properties")
    val releaseKey = if (keystoreFile.exists()) {
        val p = Properties().apply { keystoreFile.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = rootProject.file(p.getProperty("storeFile"))
            storePassword = p.getProperty("storePassword")
            keyAlias = p.getProperty("keyAlias")
            keyPassword = p.getProperty("keyPassword")
        }
    } else null

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = releaseKey ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }

    // proot muss als echte Datei im nativeLibraryDir liegen, damit es
    // ausführbar ist.
    packaging { jniLibs { useLegacyPackaging = true } }

    lint {
        disable += "ExpiredTargetSdkVersion"
        checkReleaseBuilds = false
        abortOnError = false
    }
}

// Lädt proot, libtalloc und libandroid-shmem aus dem Termux-Paketarchiv nach
// app/src/main/jniLibs/<abi>/, falls sie dort noch fehlen.
val fetchProot by tasks.registering {
    val outDir = file("src/main/jniLibs/$abi")
    outputs.dir(outDir)
    outputs.upToDateWhen { TermuxPackages.isComplete(outDir) }
    onlyIf { !TermuxPackages.isComplete(outDir) }
    doLast { TermuxPackages.fetchProot(outDir, if (abi == "x86_64") "x86_64" else "aarch64", logger) }
}
tasks.named("preBuild") { dependsOn(fetchProot) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Tresor: Verschlüsselung mit Google Tink (HPKE und Streaming-AEAD)
    implementation("com.google.crypto.tink:tink-android:1.24.0")

    // Terminal-Emulator von Termux (Pseudo-Terminal, Farben, Textauswahl)
    implementation("com.github.termux.termux-app:terminal-view:0.118.3")
    implementation("com.github.termux.termux-app:terminal-emulator:0.118.3")

    // Entpacken des Kali-Rootfs (.tar.xz)
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")

    testImplementation("junit:junit:4.13.2")
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Eine Quelle für die Version: das Cargo-Manifest der Desktop-App.
val murmelVersion: String =
    providers.fileContents(rootProject.layout.projectDirectory.file("../src-tauri/Cargo.toml"))
        .asText.get()
        .let { Regex("""(?m)^version\s*=\s*"([^"]+)"""").find(it)!!.groupValues[1] }

fun versionCodeOf(semver: String): Int {
    val (major, minor, patch) = semver.substringBefore('-').split('.').map(String::toInt)
    return major * 10_000 + minor * 100 + patch
}

// Nur der Workflow setzt den Upload-Schlüssel. Ohne ihn entsteht die Fassung vom
// Kabel, die unter eigenem Namen neben der aus dem Play Store liegen darf.
val uploadKeystore: String? = System.getenv("MURMEL_ANDROID_KEYSTORE")

android {
    namespace = "com.suppenterrine.murmel"
    compileSdk = 37
    // Entfernt die Symbole aus den Bibliotheken und legt sie getrennt ins AAB.
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = if (uploadKeystore == null) "com.suppenterrine.murmel" else "de.kernstand.murmel"
        // Ab 33 dürfen Bedienungshilfen direkt in Textfelder schreiben.
        minSdk = 33
        targetSdk = 36
        versionName = murmelVersion
        // Google nimmt jede Nummer nur einmal. Mit der Laufnummer kann es zu einer
        // Version mehrere Fassungen geben.
        versionCode = versionCodeOf(murmelVersion) * 1_000 +
            (System.getenv("MURMEL_BUILD")?.toInt() ?: 0)
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (uploadKeystore != null) create("upload") {
            storeFile = file(uploadKeystore)
            storePassword = System.getenv("MURMEL_ANDROID_KEYSTORE_PASSWORD")
            keyAlias = "murmel"
            keyPassword = storePassword
        }
    }

    buildTypes {
        debug {
            // x86_64 nur für den Emulator.
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            ndk {
                abiFilters += "arm64-v8a"
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Zum Selbstinstallieren: der lokale Debug-Schlüssel genügt. Wer von
            // einem anderen Rechner aus aktualisieren will, braucht denselben
            // ~/.android/debug.keystore.
            signingConfig = signingConfigs.getByName(if (uploadKeystore == null) "debug" else "upload")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // Nur die JNI-Brücke wird benutzt, nicht die C/C++-Schnittstellen.
        jniLibs.excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
    }
}

dependencies {
    // Das fertige AAR enthält keine Symbole für Absturzberichte. Der Workflow
    // übersetzt die Bibliothek deshalb selbst und reicht sein AAR hier herein.
    val ownSherpa = System.getenv("MURMEL_SHERPA_AAR")
    if (ownSherpa == null) implementation("k2fsa:sherpa-onnx:2.0.4@aar")
    else implementation(files(ownSherpa))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.4")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}

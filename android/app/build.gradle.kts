plugins {
    id("com.android.application")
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

android {
    namespace = "com.suppenterrine.murmel"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.suppenterrine.murmel"
        // Ab 33 dürfen Bedienungshilfen direkt in Textfelder schreiben.
        minSdk = 33
        targetSdk = 36
        versionName = murmelVersion
        versionCode = versionCodeOf(murmelVersion)
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // x86_64 nur für den Emulator.
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            ndk { abiFilters += "arm64-v8a" }
            isMinifyEnabled = false
            // Zum Selbstinstallieren: der lokale Debug-Schlüssel genügt. Wer von
            // einem anderen Rechner aus aktualisieren will, braucht denselben
            // ~/.android/debug.keystore.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    packaging {
        // Nur die JNI-Brücke wird benutzt, nicht die C/C++-Schnittstellen.
        jniLibs.excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
    }
}

dependencies {
    implementation("k2fsa:sherpa-onnx:2.0.4@aar")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}

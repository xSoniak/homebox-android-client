import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "pl.homebox.client"
    // Kompilujemy z najnowszym API (37.2 wymagane przez Compose 1.13).
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    androidResources {
        // Tylko języki, które aplikacja naprawdę ma (mniejszy plik APK).
        localeFilters += listOf("en", "pl")
        // Lista języków dla systemowego wyboru języka aplikacji (Android 13+).
        generateLocaleConfig = true
    }

    defaultConfig {
        applicationId = "pl.homebox.client"
        minSdk = 26
        targetSdk = 37
        versionCode = 5
        versionName = "0.5.0"
    }

    // Podpis wersji release. Własny klucz: plik keystore.properties w katalogu głównym
    // (NIE trafia do repozytorium, zob. keystore.properties.example) albo zmienne środowiskowe
    // HOMEBOX_KEYSTORE_FILE / _PASSWORD / HOMEBOX_KEY_ALIAS / HOMEBOX_KEY_PASSWORD (np. w CI).
    // Bez nich release jest podpisany kluczem debug – wygodne do prywatnego użytku.
    val keystoreProps = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    fun signingValue(prop: String, env: String): String? =
        keystoreProps.getProperty(prop)?.takeIf { it.isNotBlank() } ?: System.getenv(env)?.takeIf { it.isNotBlank() }
    val releaseStoreFile = signingValue("storeFile", "HOMEBOX_KEYSTORE_FILE")

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("storePassword", "HOMEBOX_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "HOMEBOX_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "HOMEBOX_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // R8 zmniejsza i przyspiesza aplikację.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Skaner ML Kit ma bibliotekę natywną osobno dla każdego typu procesora (~3–6 MB każda).
    // Budujemy osobne, mniejsze APK + jedno uniwersalne:
    //  - app-arm64-v8a-release.apk  – prawie każdy telefon z ostatnich lat (zalecany),
    //  - app-armeabi-v7a-release.apk – starsze telefony 32-bitowe,
    //  - app-x86_64-release.apk      – emulator na komputerze,
    //  - app-universal-release.apk   – działa wszędzie (największy).
    splits {
        abi {
            isEnable = true
            reset()
            // Osobne pliki tylko dla 64-bit ARM (telefony) i x86_64 (emulator).
            // Stare telefony 32-bitowe obsługuje plik uniwersalny (zawiera biblioteki wszystkich architektur).
            include("arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    // Wybór języka aplikacji (Systemowy / Polski / English) także na Androidzie < 13.
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.viewmodel.compose)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.haze)
    implementation(libs.androidx.exifinterface)

    // Skaner kodów QR: CameraX + ML Kit (model wbudowany – działa też bez Usług Google Play).
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.mlkit.vision)
    implementation(libs.mlkit.barcode.scanning)
    // Generowanie kodów QR na etykietach do druku (czysta Java, bez sieci).
    implementation(libs.zxing.core)
    // Wysyłanie kolejki offline w tle (także przy zamkniętej aplikacji).
    implementation(libs.androidx.work.runtime)

    // Kopia danych w telefonie (praca offline) i kolejka niewysłanych zmian.
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
}

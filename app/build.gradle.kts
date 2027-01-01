// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Element

// Silnik skanera kodów (gradle.properties: homebox.scanner, albo -Phomebox.scanner=… przy budowaniu):
//  - zxing (domyślnie) – zxing-cpp (odczyt) + ZXing (generowanie), w pełni otwarte oprogramowanie (Apache-2.0),
//  - mlkit             – Google ML Kit (zamknięta biblioteka Google; lepiej czyta trudne kody).
val fdroidBuild = providers.gradleProperty("homebox.fdroid").map { it.toBooleanStrict() }.getOrElse(false)
val scannerEngine = providers.gradleProperty("homebox.scanner").getOrElse("zxing")
require(!fdroidBuild || scannerEngine == "zxing") { "F-Droid requires homebox.scanner=zxing" }
require(scannerEngine == "zxing" || scannerEngine == "mlkit") {
    "homebox.scanner musi mieć wartość zxing albo mlkit (jest: $scannerEngine)"
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Standard Android language folders, including values-pt-rBR.
val translations = fileTree("src/main/res") { include("values-*/strings.xml") }.files
    .map { it.parentFile.name.removePrefix("values-") }
    .filter { it.matches(Regex("[a-z]{2,3}(-r[A-Z]{2})?")) && it != "en" }
    .sorted()

// Supply English text even when Android has another secondary locale (e.g. Polish).
abstract class EnglishFallback : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun generate() {
        val dir = output.get().asFile
        dir.deleteRecursively()
        val parser = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()
        fun entries(file: File) = parser.parse(file).documentElement.childNodes.let { nodes ->
            (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
                .filter { it.getAttribute("translatable") != "false" }
                .associateBy { it.tagName to it.getAttribute("name") }
        }
        val base = sources.files.single { it.parentFile.name == "values" }
        val english = entries(base)
        for (file in sources.files - base) {
            val missing = english - entries(file).keys
            if (missing.isEmpty()) continue
            check(file.parentFile.name != "values-pl") { "Missing Polish keys: " + missing.keys }
            val doc = parser.newDocument()
            val root = doc.createElement("resources")
            doc.appendChild(root)
            missing.values.forEach { root.appendChild(doc.importNode(it, true)) }
            val dest = dir.resolve(file.parentFile.name).resolve("fallback.xml")
            dest.parentFile.mkdirs()
            TransformerFactory.newInstance().newTransformer().transform(DOMSource(doc), StreamResult(dest))
        }
        dir.mkdirs()
    }
}

androidComponents.onVariants { variant ->
    val fallback = tasks.register<EnglishFallback>("englishFallback" + variant.name.replaceFirstChar { it.uppercase() }) {
        sources.from(file("src/main/res/values/strings.xml"))
        translations.forEach { sources.from(file("src/main/res/values-$it/strings.xml")) }
    }
    variant.sources.res?.addGeneratedSourceDirectory(fallback, EnglishFallback::output)
}

android {
    dependenciesInfo { includeInApk = false }
    namespace = "pl.homebox.client"
    // Kompilujemy z najnowszym API (37.2 wymagane przez Compose 1.13).
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    // Wszystkie języki muszą być dostępne także po zmianie języka bez internetu.
    bundle.language.enableSplit = false

    // Community translations may lag. CI checks the mandatory EN and PL sets.
    lint { warning += setOf("MissingTranslation", "ExtraTranslation") }

    androidResources {
        // Tylko języki, które aplikacja naprawdę ma (mniejszy plik APK).
        localeFilters += listOf("en") + translations
        // Lista języków dla systemowego wyboru języka aplikacji (Android 13+).
        generateLocaleConfig = true
    }

    defaultConfig {
        applicationId = "pl.homebox.client"
        minSdk = 26
        targetSdk = 37
        val tags = (listOf("en") + translations).joinToString(",") { it.replace("-r", "-") }
        buildConfigField("String", "LANGUAGE_TAGS", "\"$tags\"")
        versionCode = 29
        // Numeracja RR.x.y: rok wydania (2027 → 27), wersja główna, poprawki.
        versionName = "27.1.1"

        // Testy ekranów (app/src/androidTest) z prawdziwym serwerem HomeBox – adres widziany z emulatora.
        // Inny serwer: ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.homeboxUrl=http://…
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["homeboxUrl"] = "http://10.0.2.2:7745"
        // Każdy test zaczyna od czystej aplikacji (bez sesji i kopii offline).
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    // Podpis wersji release. Własny klucz: plik keystore.properties w katalogu głównym
    // (NIE trafia do repozytorium, zob. keystore.properties.example) albo zmienne środowiskowe
    // HOMEBOX_KEYSTORE_FILE / _PASSWORD / HOMEBOX_KEY_ALIAS / HOMEBOX_KEY_PASSWORD (np. w CI).
    // Bez nich release jest podpisany kluczem debug – wygodne do prywatnego użytku.
    val keystoreProps = Properties().apply {
        if (!fdroidBuild) rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    fun signingValue(prop: String, env: String): String? =
        keystoreProps.getProperty(prop)?.takeIf { it.isNotBlank() } ?: System.getenv(env)?.takeIf { it.isNotBlank() }
    val releaseStoreFile = if (fdroidBuild) null else signingValue("storeFile", "HOMEBOX_KEYSTORE_FILE")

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
            if (providers.gradleProperty("homebox.preview").orNull == "true") versionNameSuffix = "-test"
            // R8 zmniejsza i przyspiesza aplikację.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (scannerEngine == "mlkit") proguardFiles("proguard-mlkit.pro")
            if (!fdroidBuild) {
                val key = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
                signingConfig = key
            }
        }
    }

    // Kod wybranego silnika skanera: src/scannerZxing albo src/scannerMlkit.
    sourceSets.getByName("main") {
        val dir = "src/scanner${scannerEngine.replaceFirstChar { it.uppercase() }}/java"
        java.directories += dir
        kotlin.directories += dir
    }
    sourceSets.getByName("test") {
        val dir = "src/testScanner${scannerEngine.replaceFirstChar { it.uppercase() }}/java"
        java.directories += dir
        kotlin.directories += dir
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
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
            isEnable = !fdroidBuild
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

    // Skaner kodów QR: CameraX + wybrany silnik (ZXing albo ML Kit z wbudowanym modelem).
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    if (scannerEngine == "mlkit") {
        implementation(libs.androidx.camera.mlkit.vision)
        implementation(libs.mlkit.barcode.scanning)
    }
    // ZXing (Java): generowanie kodów QR (etykiety, zaproszenia).
    implementation(libs.zxing.core)
    // zxing-cpp: odczyt kodów w wariancie zxing (lepiej czyta kody pod kątem niż ZXing w Javie).
    if (scannerEngine == "zxing") implementation(libs.zxing.cpp.android)
    // Wysyłanie kolejki offline w tle (także przy zamkniętej aplikacji).
    implementation(libs.androidx.work.runtime)

    // Kopia danych w telefonie (praca offline) i kolejka niewysłanych zmian.
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestUtil(libs.androidx.test.orchestrator)
    debugImplementation(libs.compose.ui.test.manifest)
}

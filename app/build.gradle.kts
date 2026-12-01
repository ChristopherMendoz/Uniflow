plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

room {
    // Esquemas exportados y versionados: base de las pruebas de migración (docs/DATABASE_SCHEMA.md §8).
    schemaDirectory("$projectDir/schemas")
}

android {
    namespace = "com.uniflow.app"
    // compileSdk 37.2: exigido por AndroidX actual (core 1.19, Compose 1.13). Solo afecta a la
    // compilación; el comportamiento en ejecución lo fija targetSdk (docs/ARCHITECTURE.md §2.1).
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.uniflow.app"
        // minSdk 26 (Android 8.0): decisión documentada en docs/ARCHITECTURE.md §2.1.
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.0-alpha.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Solo arquitecturas de teléfonos (#59): las librerías nativas (OCR de ML Kit y PDFium) para
        // x86 y x86_64 sumaban ~33 MB y solo sirven en emuladores de PC. Para un emulador x86 sin
        // traducción ARM: ./gradlew assembleDebug -Puniflow.allAbis
        ndk {
            abiFilters += if (providers.gradleProperty("uniflow.allAbis").isPresent) {
                listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            } else {
                listOf("arm64-v8a", "armeabi-v7a")
            }
        }
    }

    // Firma de las releases (#62): la llave y sus contraseñas viven fuera del repositorio, en
    // ~/.gradle/gradle.properties (GITHUB_WORKFLOW §8.1). Sin ellas (CI, un clon), la release sale
    // sin firmar y no se publica.
    val releaseStoreFile = providers.gradleProperty("uniflow.release.storeFile").orNull
    val releaseSigning = releaseStoreFile?.let { path ->
        signingConfigs.create("release") {
            storeFile = file(path)
            storePassword = providers.gradleProperty("uniflow.release.storePassword").get()
            keyAlias = providers.gradleProperty("uniflow.release.keyAlias").get()
            keyPassword = providers.gradleProperty("uniflow.release.keyPassword").get()
        }
    }

    buildTypes {
        release {
            signingConfig = releaseSigning
            // R8 reduce y optimiza el código (#62); las librerías traen sus reglas y las propias
            // están en proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // MigrationTestHelper lee los esquemas exportados desde los assets de la instrumentación.
    // Con Robolectric, las pruebas locales solo reciben los assets de la variante debug, por eso
    // se añaden ahí (JSON de estructura, sin datos personales). La variante release no los incluye.
    sourceSets {
        getByName("debug").assets.directories.add("$projectDir/schemas")
        // Catálogo de pensums: `catalog-local/` (fuera de git) si existe; si no, el catálogo vacío
        // del repositorio. Así los pensums incluidos en la app no forman parte del código.
        // Solo `catalog-local/assets/`: lo demás de esa carpeta (transcripciones, generador) no va en el APK.
        val localCatalog = rootProject.file("catalog-local/assets")
        val catalogDir = if (File(localCatalog, "catalog/catalog_manifest.json").exists()) localCatalog.path else "$projectDir/src/catalog-default"
        getByName("main").assets.directories.add(catalogDir)
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.pdfium.android)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.kotlinx.serialization.json)

    // Pruebas instrumentadas (en el dispositivo): lo nativo, como PDFium, no corre en Robolectric (#46).
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.robolectric)
    // Pruebas de flujo con el grafo de Hilt real (Robolectric + HiltTestApplication).
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // Actividad vacía que createComposeRule necesita para alojar el contenido en las pruebas.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

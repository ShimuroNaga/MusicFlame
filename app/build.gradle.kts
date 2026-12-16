import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.gms.google-services")
    id("com.google.devtools.ksp")
}

// Cargamos local.properties una sola vez para reutilizarlo en varios lugares
val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        load(FileInputStream(localPropertiesFile))
    }
}

// -PabiSplits=true => un APK por arquitectura (ver bloque splits más abajo)
val abiSplits = providers.gradleProperty("abiSplits").orNull == "true"

android {
    namespace = "com.music.musicflame"
    compileSdk = 36

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    defaultConfig {
        applicationId = "com.music.musicflame"
        minSdk = 31
        targetSdk = 36
        versionCode = 33
        versionName = "3.25"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "YOUTUBE_API_KEY", "\"${localProperties.getProperty("YOUTUBE_API_KEY", "")}\"")
        // Supabase Storage ("En compañía"): se leen de local.properties para no subirlos a GitHub
        buildConfigField("String", "SUPABASE_URL", "\"${localProperties.getProperty("SUPABASE_URL", "")}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${localProperties.getProperty("SUPABASE_KEY", "")}\"")

    }

    signingConfigs {
        create("release") {
            val keystorePath = localProperties.getProperty("RELEASE_KEYSTORE_PATH", "")
            if (keystorePath.isNotEmpty()) {
                storeFile = file(keystorePath)
                storePassword = localProperties.getProperty("RELEASE_KEYSTORE_PASSWORD", "")
                keyAlias = localProperties.getProperty("RELEASE_KEY_ALIAS", "")
                keyPassword = localProperties.getProperty("RELEASE_KEY_PASSWORD", "")
            }
        }
    }

    // Movido fuera de signingConfigs: aquí es su lugar correcto
    packaging {
        // youtubedl-android (yt-dlp + Python + ffmpeg) ejecuta binarios empaquetados como .so:
        // necesita que se extraigan al instalar (junto con android:extractNativeLibs="true" en el manifest).
        jniLibs { useLegacyPackaging = true }
        resources {
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/LICENSE-notice.md"
            excludes += "META-INF/NOTICE"
            excludes += "META-INF/NOTICE.txt"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/ASL2.0"
            excludes += "META-INF/LGPL2.1"

            // Si después de esto te marca error por algún archivo de versión de Kotlin
            // puedes descomentar esta línea:
            // pickFirst += "META-INF/kotlinx_coroutines_core.version"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // --- CAMBIADO: antes usaba signingConfigs.getByName("debug") ---
            signingConfig = signingConfigs.getByName("release")

            // Solo en el APK release: se empaquetan las librerías nativas para teléfonos (64 y 32 bits) y se
            // dejan fuera x86/x86_64 (solo emuladores y algunas tablets Intel). Antes iban las 4 arquitecturas.
            // El debug conserva todas para que el emulador siga funcionando.
            // (Con -PabiSplits=true no se usa: los splits de abajo ya se encargan de las arquitecturas.)
            if (!abiSplits) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
    }

    // APK por arquitectura (opcional): ./gradlew assembleRelease -PabiSplits=true
    // Genera MusicFlame-arm64-v8a.apk y MusicFlame-armeabi-v7a.apk (cada uno trae solo sus librerías nativas, ONNX
    // y LiteRT-LM pesan bastante) y deja el universal MusicFlame.apk. Sin la bandera todo sigue como antes.
    splits {
        abi {
            isEnable = abiSplits
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    // App Bundle (.aab): ./gradlew bundleRelease. Se separa por arquitectura y densidad, pero NO por idioma:
    // la app tiene su propio selector de idioma (LanguageManager) y un split de idioma lo dejaría sin los textos.
    bundle {
        abi { enableSplit = true }
        density { enableSplit = true }
        language { enableSplit = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Room exporta el esquema de la base a app/schemas/ (súbelo a git: sirve para escribir y probar migraciones).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            if (output is com.android.build.api.variant.impl.VariantOutputImpl) {
                val abi = output.filters
                    .firstOrNull { it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI }
                    ?.identifier
                output.outputFileName.set(if (abi != null) "MusicFlame-$abi.apk" else "MusicFlame.apk")
            }
        }
    }
}

// Reportes de estabilidad de Compose (solo se generan si pides: ./gradlew assembleRelease -PcomposeReports=true).
// Salen en app/build/compose_compiler/*.txt (classes.txt = estabilidad de clases, composables.txt = skippable o no).
if (project.findProperty("composeReports") == "true") {
    composeCompiler {
        reportsDestination = layout.buildDirectory.dir("compose_compiler")
        metricsDestination = layout.buildDirectory.dir("compose_compiler")
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    // org.json de android.jar es un stub en los tests JVM (lanza RuntimeException): se usa la implementación real.
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // UI y Media
    implementation("androidx.compose.material:material-icons-extended:1.7.0")
    // IA local con LiteRT-LM (Gemma 4 E2B, archivos .litertlm, con MTP), Apache-2.0.
    // Versión FIJA: 0.13.1 está hecha con Kotlin 2.2 (igual que este proyecto). Las más nuevas (con latest.release)
    // traen metadata de Kotlin 2.4 y el compilador 2.2 no las puede leer ("incompatible version of Kotlin").
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.13.1")
    // Escucha siempre: modelos de huellas de voz (se descargan una vez, ver WakeModelManager) ejecutados con ONNX Runtime
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    // AutoMix: análisis de BPM / tonalidad / beats con BeatWeave (módulos MIT). NO se usa el módulo
    // "rubberband" (GPL-2.0): el stretch de la cola lo hace ExoPlayer (Sonic, Apache-2.0).
    // OJO: BeatWeave trae onnxruntime-android 1.22.0, así que Gradle subirá la 1.20.0 de arriba a 1.22.0.
    implementation("io.github.adrielggmotion.beatweave:analysis:0.10.0")
    implementation("io.github.adrielggmotion.beatweave:learned-beats:0.10.0")
    // Descarga de audio de YouTube a MP3 (pestaña YouTube): yt-dlp + ffmpeg. Fork mantenido de JunkFood02 (Seal).
    // Suma ~30-50 MB al APK universal (Python + ffmpeg); con -PabiSplits=true o el AAB se reparte por arquitectura.
    implementation("io.github.junkfood02.youtubedl-android:library:0.17.2")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.17.2")
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    implementation("androidx.media3:media3-session:1.3.1")
    // AutoMix: pre-análisis de la biblioteca en segundo plano (solo cargando); sobrevive al cierre del proceso
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Coil (Imágenes y GIFs)
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    // --- GOOGLE SIGN-IN ---
    implementation("com.google.android.gms:play-services-auth:21.1.1")
    // Coroutines para Play Services
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    // Retrofit
    // Cliente HTTP único (AppHttp): caché en disco, timeouts, reutiliza conexiones. 4.12.0 es la que ya trae Coil.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // EventSource (SSE) para el streaming de Groq; misma versión que okhttp
    implementation("com.squareup.okhttp3:okhttp-sse:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    // YouTube Player
    implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:13.0.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    // Room (SQLite) para los datos grandes/de lista. Apache-2.0. Versión estable.
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    // Meta de ahorro (token de GitHub cifrado en el dispositivo)
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.core:core-splashscreen:1.0.1")
    // Instala el Baseline Profile (src/main/baseline-prof.txt) también fuera de Google Play (APK desde GitHub)
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // Escritura real de tags (carátula/título/artista/álbum) en el archivo de
    // audio en disco. Soporta mp3, flac, ogg, wav, m4a, wma, aiff, dsf y opus.
    // No re-codifica el audio: solo reescribe el bloque de metadatos.
    implementation("com.github.Adonai:jaudiotagger:2.3.15")

    // Recorte de imágenes (carátulas / fondo) con pan+zoom, respeta orientación EXIF
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // --- FIREBASE (modo "En compañía") ---
    // Con el BoM 34+ ya no existen los módulos -ktx
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-database")
    implementation("com.google.firebase:firebase-auth")
    // Widget de amigos: avisos push silenciosos (FCM)
    implementation("com.google.firebase:firebase-messaging")

    // QR de invitación a la sala (En compañía): solo el generador, sin cámara.
    implementation("com.google.zxing:core:3.5.3")
}
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.liora.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.liora.android"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        ndk {
            abiFilters += "arm64-v8a"
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
    }
}

configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "io.ktor") {
            useVersion("3.6.0")
            because("InnerTubeX v0.10.0 requiere el bytecode de Ktor 2.x")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // Traduccion de IA e inferencia de modelos ONNX
    implementation(libs.mlkit.language.id)
    implementation(libs.mlkit.translate)
    implementation(libs.mediapipe.tasks.genai)
    implementation(libs.litertlm.android)
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")

    // Jetpack Media3
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.browser)
    implementation("androidx.media3:media3-exoplayer-hls:${libs.versions.media3.get()}")
    implementation("androidx.media3:media3-transformer:${libs.versions.media3.get()}")
    implementation("androidx.media3:media3-effect:${libs.versions.media3.get()}")

    // Haze: alternativa de desenfoque para el modo simple y para API 24.
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.haze.blur.materials)

    // PrismalAGSL (material óptico del cristal). El material de Kyant0 queda
    // conservado en la rama backup/kyant0-material-20261019.
    implementation(project(":prismal"))

    // Runtime JavaScript de las extensiones externas. Rhino es Java puro
    // (MPL-2.0): no añade JNI ni binarios nativos, y su límite de
    // instrucciones da un tiempo de ejecución real por llamada.
    implementation(libs.mozilla.rhino)

    // JankStats para medir jank y rendimiento de UI en producción / desarrollo
    implementation("androidx.metrics:metrics-performance:1.0.0-beta01")

    // Resolutor nativo de YouTube Music. InnerTubeX (GPL-3.0) es el mismo
    // resolutor que usa BitChord: descifra la firma y la "n" del reproductor
    // con QuickJS y prueba los clientes de InnerTube hasta dar con un audio
    // que el CDN acepte. La licencia es compatible con la AGPL-3.0 de Liora.
    implementation(libs.innertubex)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.okhttp)
    // Solo para raspar la letra de Genius (proveedor sin sincronizar).
    implementation(libs.jsoup)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    // org.json real para las pruebas unitarias: en la JVM el android.jar
    // solo trae los stubs que lanzan al usarse.
    testImplementation(libs.json)
}
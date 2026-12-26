import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// La firma vive fuera del repositorio. VINIPTV_FIRMA apunta al keystore.properties.
val firma = Properties().apply {
    val f = file(System.getenv("VINIPTV_FIRMA") ?: rootProject.file("keystore.properties").path)
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "es.macxado.viniptv"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "es.macxado.viniptv"
        minSdk = 26
        targetSdk = 36
        // Cada app lleva su versión: solo sube la de la que cambia. 2.6.0 → 20600.
        versionName = "2.16.0"
        versionCode = versionName!!.split(".").fold(0) { a, n -> a * 100 + n.toInt() }
        // Servidor de cuentas. Para pruebas: -Pcuenta=http://…
        buildConfigField("String", "CUENTA", "\"" + (findProperty("cuenta") ?: "https://viniptv.macxado.wtf") + "\"")
        // Versiones publicadas: la app busca la última que traiga su archivo. Para pruebas: -Pnovedades=http://…
        buildConfigField("String", "NOVEDADES", "\"" + (findProperty("novedades") ?: "https://github.com/macxado/viniptv/releases/latest/download/versiones.json https://api.github.com/repos/macxado/viniptv/releases?per_page=20") + "\"")
        // Chromecast de mentira para el emulador, que no ve la red: -Preceptor=10.0.2.2:8009
        buildConfigField("String", "RECEPTOR", "\"" + (findProperty("receptor") ?: "") + "\"")
    }
    // El descodificador de audio trae código nativo: un APK por procesador y otro que vale para todos.
    splits { abi { isEnable = true; reset(); include("arm64-v8a", "armeabi-v7a", "x86_64"); isUniversalApk = true } }

    signingConfigs {
        create("release") {
            if (firma.isNotEmpty()) {
                storeFile = file(System.getenv("VINIPTV_FIRMA")!!).parentFile.resolve(firma["storeFile"] as String)
                storePassword = firma["storePassword"] as String
                keyAlias = firma["keyAlias"] as String
                keyPassword = firma["keyPassword"] as String
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (firma.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    // El motor de WireGuard es un programa, no una biblioteca: tiene que quedar en disco para poder arrancarlo.
    packaging { jniLibs.useLegacyPackaging = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
            it.maxHeapSize = "2g"; it.maxParallelForks = 3
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "kotlinx.serialization.ExperimentalSerializationApi",
            "androidx.media3.common.util.UnstableApi",
        )
    }
}

// Sin el motor la app compila igual, pero sin túneles: que no se publique así por descuido.
tasks.matching { it.name == "assembleRelease" }.configureEach { doFirst { listOf("arm64-v8a", "armeabi-v7a", "x86_64").forEach { check(file("src/main/jniLibs/$it/libviniptv_wg.so").exists()) { "Falta el motor de WireGuard: ejecuta tunel/construir.sh" } } } }

dependencies {
    val bom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(bom)
    implementation("androidx.compose.material3:material3:1.5.0-alpha18")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:5.3.2")
    val media3 = "1.9.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-exoplayer-rtsp:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-ui-compose:$media3")
    // Audio MP2, AC-3, E-AC-3 y DTS por software: muchos móviles no lo traen (GPL-3.0).
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")
    implementation("io.coil-kt.coil3:coil-compose:3.4.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.4.0")

    // Desenfoque real del tema Cristal (Apache-2.0)
    implementation("dev.chrisbanes.haze:haze:1.7.2")

    // Código QR para dar de alta la lista desde el móvil en Android TV
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.79.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.79.0")
    testImplementation(bom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.coil-kt.coil3:coil-test:3.4.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

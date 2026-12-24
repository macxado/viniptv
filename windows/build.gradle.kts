plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

// Cada app lleva su versión: solo sube la de la que cambia. La lee también herramientas/instalador.sh.
val appVersion = "2.13.0"
val android = file("../android/app")
val cuenta = (findProperty("cuenta") ?: "https://viniptv.macxado.wtf").toString()
val receptor = (findProperty("receptor") ?: "").toString()
val novedades = (findProperty("novedades") ?: "https://github.com/macxado/viniptv/releases/latest/download/versiones.json https://api.github.com/repos/macxado/viniptv/releases?per_page=20").toString()
version = appVersion

val buildConfig by tasks.registering {
    val out = layout.buildDirectory.dir("generado"); outputs.dir(out); inputs.property("v", appVersion); inputs.property("c", cuenta); inputs.property("n", novedades); inputs.property("r", receptor)
    doLast { out.get().file("BuildConfig.kt").asFile.apply { parentFile.mkdirs() }.writeText("package es.macxado.viniptv\n\nobject BuildConfig { const val VERSION_NAME = \"$appVersion\"; const val CUENTA = \"$cuenta\"; const val NOVEDADES = \"$novedades\"; const val RECEPTOR = \"$receptor\" }\n") }
}

sourceSets.main {
    kotlin.srcDir(buildConfig)
    kotlin.srcDir("src/shim/kotlin")
    // El código común es el de Android, sin lo que depende del sistema: eso está aquí, con las mismas funciones y nombres.
    kotlin.srcDir(android.resolve("src/main/java"))
    kotlin.exclude("**/viniptv/sys/**", "**/viniptv/App.kt", "**/viniptv/MainActivity.kt", "**/viniptv/Playback.kt", "**/viniptv/SteadyTs.kt")
}
/** El proveedor y los partidos inventados de las pruebas de Android. */
val pruebas by tasks.registering(Sync::class) { from("../android/app/src/test/java/es/macxado/viniptv") { include("DemoNet.kt") }; into(layout.buildDirectory.dir("pruebas")) }
sourceSets.test { kotlin.srcDir(pruebas) }
tasks.processResources {
    from(android.resolve("src/main/res/drawable")) { include("logo_*.xml"); into("logo") }
    from(android.resolve("src/main/assets/movil.html"))
}

kotlin {
    jvmToolchain(21)
    compilerOptions.optIn.addAll(
        "androidx.compose.material3.ExperimentalMaterial3Api",
        "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        "androidx.compose.foundation.ExperimentalFoundationApi",
        "androidx.compose.foundation.layout.ExperimentalLayoutApi",
        "androidx.compose.ui.ExperimentalComposeUiApi",
        "kotlinx.serialization.ExperimentalSerializationApi",
    )
}

val cmp = "1.13.0"
dependencies {
    implementation("org.jetbrains.compose.ui:ui:$cmp")
    implementation("org.jetbrains.compose.foundation:foundation:$cmp")
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:5.3.2")
    implementation("io.coil-kt.coil3:coil-compose:3.4.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.4.0")
    implementation("dev.chrisbanes.haze:haze:1.7.2")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.code.gson:gson:2.13.2")        // solo su lector de JSON por partes, el mismo que trae Android
    implementation("net.java.dev.jna:jna:5.18.1")              // mpv y las pocas llamadas a Windows
    implementation("net.java.dev.jna:jna-platform:5.18.1")
    runtimeOnly(org.jetbrains.compose.ComposePlugin.DesktopDependencies.linux_x64)
    testImplementation(kotlin("test-junit"))
    testImplementation("org.jetbrains.compose.ui:ui-test-junit4-desktop:$cmp")
    testRuntimeOnly(org.jetbrains.compose.ComposePlugin.DesktopDependencies.linux_x64)
}

/** De los miles de iconos de la biblioteca, solo los que nombra el código: 37 MB menos. */
val iconos by tasks.registering(Jar::class) {
    archiveBaseName = "iconos"; val own = sourceSets.main.get().output.classesDirs; inputs.files(own); dependsOn(tasks.classes)
    val used by lazy { own.asFileTree.filter { it.extension == "class" }.flatMap { Regex("androidx/compose/material/icons/[\\w/]+Kt").findAll(it.readText(Charsets.ISO_8859_1)).map { m -> m.value + ".class" } }.toSet() }
    from({ configurations.runtimeClasspath.get().filter { it.name.startsWith("material-icons-extended") }.map { zipTree(it) } }) { exclude { !it.isDirectory && it.path.startsWith("androidx/compose/material/icons/") && it.path !in used } }
}
/** El motor gráfico, solo el de Windows de 64 bits. */
val grafico by tasks.registering(Jar::class) {
    archiveBaseName = "skiko-windows"
    from({ configurations.runtimeClasspath.get().filter { it.name.startsWith("skiko-awt-runtime") }.map { zipTree(it) } }) { exclude("*linux*", "*macos*", "*arm64*") }
}
/** Todo lo que lleva el instalador, en build/app. herramientas/instalador.sh le pone el Java y mpv de Windows. */
val reunir by tasks.registering(Sync::class) {
    from(tasks.jar, iconos, grafico)
    // Con el grupo delante: hay bibliotecas distintas con el mismo nombre de archivo.
    configurations.runtimeClasspath.get().incoming.artifacts.let { l -> dependsOn(l.artifactFiles); l.artifacts.forEach { a -> val g = (a.id.componentIdentifier as? org.gradle.api.artifacts.component.ModuleComponentIdentifier)?.group ?: "x"
        if (!a.file.name.startsWith("material-icons-extended") && !a.file.name.startsWith("skiko-awt-runtime")) from(a.file) { rename { "$g-$it" } } } }
    into(layout.buildDirectory.dir("app")); duplicatesStrategy = DuplicatesStrategy.FAIL
}
tasks.register<JavaExec>("abrir") { classpath = sourceSets.main.get().runtimeClasspath; mainClass = "es.macxado.viniptv.MainKt"; jvmArgs("-Xmx1g") }
tasks.test { maxHeapSize = "2g"; testLogging { events("failed", "skipped"); showStandardStreams = project.hasProperty("ver") ; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
/** Escribe la lista de archivos que necesita la app para abrirse sin Gradle. */
tasks.register("ruta") { val c = sourceSets.main.get().runtimeClasspath; dependsOn(tasks.classes); inputs.files(c); doLast { file("build/ruta.txt").writeText(c.asPath) } }

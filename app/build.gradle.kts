import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    jacoco
}

// Datos de firma del APK (keystore.properties en la raíz del proyecto).
val archivoFirma = rootProject.layout.projectDirectory.file("keystore.properties")
val propsFirma = Properties().apply {
    val texto = providers.fileContents(archivoFirma).asText
    if (texto.isPresent) load(texto.get().reader())
}

android {
    namespace = "com.example.trabajo_desarrollo_aplicaciones_moviles"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.trabajo_desarrollo_aplicaciones_moviles"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Microservicios Spring Boot: registros-service (puerto 8081) y agenda-service (puerto 8082).
        // "10.0.2.2" es el PC anfitrión visto desde el emulador de Android Studio.
        // Teléfono físico (misma red Wi-Fi):  ./gradlew assembleDebug -PservidorHost=192.168.1.50
        // Sin servidor (solo datos locales):  ./gradlew assembleDebug -PservidorHost=
        val host = (project.findProperty("servidorHost") as String?) ?: "10.0.2.2"
        val urlRegistros = if (host.isBlank()) "" else "http://$host:8081/"
        val urlAgenda = if (host.isBlank()) "" else "http://$host:8082/"
        buildConfigField("String", "REGISTROS_URL", "\"$urlRegistros\"")
        buildConfigField("String", "AGENDA_URL", "\"$urlAgenda\"")
    }

    signingConfigs {
        create("release") {
            if (propsFirma.isNotEmpty()) {
                storeFile = rootProject.file(propsFirma.getProperty("storeFile"))
                storePassword = propsFirma.getProperty("storePassword")
                keyAlias = propsFirma.getProperty("keyAlias")
                keyPassword = propsFirma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
            if (propsFirma.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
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

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material.icons.core)

    // Red: Retrofit + Gson + OkHttp (microservicios propios y API externa)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)

    // Pruebas unitarias
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.json) // org.json real (el de android.jar no funciona en pruebas JVM)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// ---------- Cobertura de la lógica (JaCoCo) ----------
jacoco {
    toolVersion = "0.8.13"
}

tasks.withType<Test>().configureEach {
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

// Reporte de cobertura de la capa de lógica: dominio, repositorios/fuentes de datos y ViewModel.
// No incluye pantallas Compose ni clases de datos puras (DTO/modelos).
// Uso: ./gradlew reporteCoberturaLogica   ->   app/build/reports/jacoco/reporteCoberturaLogica/html/index.html
tasks.register<JacocoReport>("reporteCoberturaLogica") {
    group = "verification"
    description = "Ejecuta las pruebas unitarias y genera el reporte de cobertura de la lógica."
    dependsOn("testDebugUnitTest")

    val raizBuild = layout.buildDirectory.get().asFile
    val patronesLogica = listOf(
        "**/dominio/**",
        "**/datos/*Repositorio*",
        "**/datos/Fuente*",
        "**/datos/UrlBase*",
        "**/datos/ModelosKt*",
        "**/datos/Area*",
        "**/datos/EstadoCita*",
        "**/datos/red/Mapeos*",
        "**/ui/ModeloVistaApp*"
    )
    // Ruta de clases compiladas (según versión de AGP puede variar): se incluyen ambas.
    val raicesClases = listOf("tmp/kotlin-classes/debug/", "intermediates/built_in_kotlinc/debug/")
    classDirectories.setFrom(
        fileTree(raizBuild) {
            include(raicesClases.flatMap { raiz -> patronesLogica.map { raiz + it } })
        }
    )
    sourceDirectories.setFrom(layout.projectDirectory.dir("src/main/java"))
    executionData.setFrom(fileTree(raizBuild) { include("jacoco/*.exec", "outputs/unit_test_code_coverage/**/*.exec") })

    reports {
        xml.required.set(true)
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.dir("reports/jacoco/reporteCoberturaLogica/html"))
        xml.outputLocation.set(layout.buildDirectory.file("reports/jacoco/reporteCoberturaLogica/reporte.xml"))
    }
}

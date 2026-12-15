import java.util.Properties
import java.io.FileInputStream
import java.net.URI
import org.gradle.testing.jacoco.tasks.JacocoReport
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

val keystoreProps = Properties()
val keystoreFile = project.file("keystore.properties")
if (keystoreFile.exists()) {keystoreProps.load(FileInputStream(keystoreFile))

}
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("org.jetbrains.kotlin.kapt")
    jacoco
}

fun urlBackend(debug: Boolean): String {
    val propiedad = if (debug) "kaijuDebugBaseUrl" else "kaijuReleaseBaseUrl"
    val entorno = if (debug) "KAIJU_DEBUG_BASE_URL" else "KAIJU_RELEASE_BASE_URL"
    val valor = providers.gradleProperty(propiedad)
        .orElse(providers.environmentVariable(entorno))
        .orElse(if (debug) "http://10.0.2.2:8080/" else "")
        .get().trim()

    if (valor.isEmpty() && !debug) return valor

    val uri = URI(valor)
    val tunelDebug = debug && uri.scheme == "http" && uri.host in setOf("127.0.0.1", "10.0.2.2")
    require((uri.scheme == "https" || tunelDebug) && uri.host != null &&
        uri.userInfo == null && uri.query == null && uri.fragment == null &&
        (uri.rawPath.isEmpty() || uri.rawPath == "/")) {
        "$propiedad debe ser una URL de origen HTTPS o, en debug, la URL HTTP de 127.0.0.1 o 10.0.2.2."
    }
    return valor.trimEnd('/') + "/"
}

android {
    namespace = "com.movix.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.movix.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "KAIJU_BASE_URL", "\"${urlBackend(true)}\"")
        }
        release {
            buildConfigField("String", "KAIJU_BASE_URL", "\"${urlBackend(false)}\"")
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("academic") {
            initWith(getByName("release"))
            isDebuggable = false
            applicationIdSuffix = ".academic"
            buildConfigField("String", "KAIJU_BASE_URL", "\"http://127.0.0.1:8080/\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.camera.core.ExperimentalGetImage"
        )
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kapt {
    arguments {
        arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.absolutePath)
    }
}

dependencies {
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    // Pruebas unitarias y de emulación
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Room - Base de datos
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")

    // CameraX y ML Kit
    val cameraxVersion = "1.3.4"
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    // --- DEPENDENCIAS GUÍA 12 ---
    // Retrofit + Gson
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")

    // Lifecycle para ViewModel y Compose
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Coil para imágenes
    implementation("io.coil-kt:coil-compose:2.6.0")
}

jacoco {
    toolVersion = "0.8.13"
}

tasks.register<JacocoReport>("jacocoDebugUnitTestReport") {
    group = "verification"
    description = "Generates HTML and XML coverage reports for debug unit tests."

    val unitTests = tasks.named<Test>("testDebugUnitTest")
    dependsOn(unitTests)
    executionData(unitTests.get())

    val kotlinClasses = tasks.named<KotlinCompile>("compileDebugKotlin").flatMap { it.destinationDirectory }
    val javaClasses = tasks.named<JavaCompile>("compileDebugJavaWithJavac").flatMap { it.destinationDirectory }

    classDirectories.from(files(kotlinClasses, javaClasses).asFileTree.matching {
        // Generated Android resource/build classes and Room implementations.
        exclude("**/R.class", "**/R${'$'}*.class", "**/BuildConfig.class")
        exclude("**/database/MovixDatabase_Impl*.class", "**/database/*Dao_Impl*.class")

        // Styling, branding and read-only rendering. Keep screens and components with behavior.
        exclude("**/ui/theme/**", "**/ui/components/LogoKaijuKt*.class", "**/ui/components/TarjetaProductoKt*.class")
        exclude("**/ui/screen/PantallaDetalleProductoKt*.class")
        exclude("**/ComposableSingletons${'$'}PantallaDetalleProductoKt*.class")
    })
    sourceDirectories.from(android.sourceSets.getByName("main").java.srcDirs)

    reports {
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.dir("reports/jacoco/debugUnitTest/html"))
        xml.required.set(true)
        xml.outputLocation.set(layout.buildDirectory.file("reports/jacoco/debugUnitTest/coverage.xml"))
    }
}

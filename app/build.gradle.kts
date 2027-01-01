plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// Motor para modelos grandes (llama.cpp). Apagado: se midió y Pudo entiende mejor con su modelo propio. Para experimentar: -PforjaNativeAi=true
val nativeAi = providers.gradleProperty("forjaNativeAi").orElse("false").get().toBoolean()
// Versión de prueba de la IA: se instala al lado de Forja, con otro nombre, y no toca sus datos.
val iaTest = providers.gradleProperty("forjaIa").orElse("false").get().toBoolean()
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.forja.app"
    compileSdk = 36
    if (nativeAi) {
        ndkVersion = "29.0.14206865"
        externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.31.5" } }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.systemProperty("roborazzi.test.record", "true"); it.maxHeapSize = "3g"; it.dependsOn("robolectricJars"); it.systemProperty("robolectric.offline", "true"); it.systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric").get().asFile.absolutePath) }
    }

    defaultConfig {
        applicationId = "com.forja.app"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        buildConfigField("boolean", "FORJA_NATIVE_AI", nativeAi.toString())
        // Solo limita el motor: en teléfonos de 32 bits la app instala igual y el coach usa sus reglas.
        if (nativeAi) externalNativeBuild { cmake { arguments += "-DANDROID_STL=c++_shared"; abiFilters += "arm64-v8a" } }
        buildConfigField("boolean", "IA_TEST", iaTest.toString())
        buildConfigField("String", "REPO", "\"nikalbazu24/Forja\"")
        // Servidor de Amigos (Supabase). La clave pública "anon" es segura en la app: las tablas solo se usan vía funciones protegidas.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"200829008659-hbio851s0f41sag3g7spd9acliq2rnpm.apps.googleusercontent.com\"")
        buildConfigField("String", "SUPABASE_URL", "\"https://lyjqkpxyccvswlvqrhfs.supabase.co\"")
        buildConfigField("String", "SUPABASE_KEY", "\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imx5anFrcHh5Y2N2c3dsdnFyaGZzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTc4NDgyNTYsImV4cCI6MjExMzQyNDI1Nn0.VND_7UFxG2nTZ2F5iDvJsGFqdgyrlZBO8rBQZOidbZ8\"")
    }

    signingConfigs {
        create("forja") {
            storeFile = file("../keystore/forja.jks")
            storePassword = System.getenv("FORJA_STORE_PASSWORD") ?: "forja-app-2026"
            keyAlias = "forja"
            keyPassword = System.getenv("FORJA_KEY_PASSWORD") ?: "forja-app-2026"
        }
        // Llave con que se suben las versiones a Google Play. Nunca va en el repositorio: llega como secreto.
        System.getenv("PLAY_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }?.let { path ->
            create("play") {
                storeFile = file(path)
                storePassword = System.getenv("PLAY_KEYSTORE_PASSWORD")
                keyAlias = "forja-play"
                keyPassword = System.getenv("PLAY_KEYSTORE_PASSWORD")
            }
        }
    }

    // github: el APK de siempre, que se actualiza solo. play: el paquete para Google Play, sin instalador propio.
    flavorDimensions += "tienda"
    productFlavors {
        create("github") { dimension = "tienda"; isDefault = true; signingConfig = signingConfigs.getByName("forja"); if (iaTest) applicationIdSuffix = ".ia" }
        create("play") { dimension = "tienda"; applicationId = "com.forja.pudo"; signingConfig = signingConfigs.findByName("play") }
    }

    if (iaTest) sourceSets.getByName("github").res.srcDir("src/ia/res")

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
            signingConfig = signingConfigs.getByName("forja")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.32.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

val robolectric14 by configurations.creating { isTransitive = false }
val robolectric15 by configurations.creating { isTransitive = false }
dependencies {
    robolectric14("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectric15("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}
tasks.register<Copy>("robolectricJars") { onlyIf { (layout.buildDirectory.dir("robolectric").get().asFile.listFiles { f -> f.extension == "jar" }?.size ?: 0) < 2 }; from(robolectric14, robolectric15); into(layout.buildDirectory.dir("robolectric")) }

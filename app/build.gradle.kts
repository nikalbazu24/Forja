plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val nativeAi = providers.gradleProperty("forjaNativeAi").orElse("true").get().toBoolean()
val aiAbis = providers.gradleProperty("forjaAiAbis").orElse("arm64-v8a").get().split(',').map { it.trim() }.filter { it.isNotBlank() }
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.forja.app"
    compileSdk = 35
    if (nativeAi) {
        ndkVersion = "29.0.14206865"
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.31.5"
            }
        }
    }

    defaultConfig {
        applicationId = "com.forja.app"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        buildConfigField("boolean", "FORJA_NATIVE_AI", nativeAi.toString())
        buildConfigField("boolean", "FORJA_EXPERIMENTAL_AI", "true")
        if (nativeAi) {
            ndk { abiFilters += aiAbis }
            externalNativeBuild { cmake { arguments += "-DANDROID_STL=c++_shared" } }
        }
        buildConfigField("String", "REPO", "\"nikalbazu24/Forja\"")
        // Servidor de Amigos (Supabase). La clave pública "anon" es segura en la app: las tablas solo se usan vía funciones protegidas.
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
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("forja")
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
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

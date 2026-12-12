plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

import java.util.Properties

// Token server file kantor (VPS milik pengguna, https://kantor.manstore.dpdns.org).
// Dibaca dari local.properties (dibuat CI dari GitHub secret KANTOR_FILE_TOKEN)
// atau variabel lingkungan. TIDAK PERNAH ditulis langsung di repo:
// local.properties ada di .gitignore. Bila kosong, fitur berbagi file
// nonaktif dengan rapi dan aplikasi tetap jalan normal.
val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}
val kantorFileToken = (localProperties.getProperty("KANTOR_FILE_TOKEN")
    ?: System.getenv("KANTOR_FILE_TOKEN") ?: "")
    .replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.muse.kantorai"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.muse.kantorai"
        minSdk = 24
        targetSdk = 34
        versionCode = 5
        versionName = "1.1.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Token file kantor diteruskan ke BuildConfig (string kosong bila tidak ada).
        buildConfigField("String", "KANTOR_FILE_TOKEN", "\"$kantorFileToken\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        // WAJIB di AGP 8.x: kelas BuildConfig mati secara default.
        // Dipakai untuk BuildConfig.VERSION_NAME dan
        // BuildConfig.KANTOR_FILE_TOKEN (token server file kantor).
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.02.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("com.google.code.gson:gson:2.10.1")

    // Firebase — server bersama untuk mode online (Firestore + Auth anonim).
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.0")

    // WorkManager — pengingat jadwal tugas & laporan harian otomatis.
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

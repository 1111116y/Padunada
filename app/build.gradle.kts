import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Kunci rilis dibaca dari local.properties (tidak masuk git), mis.:
//   padunada.release.storeFile=D:/kunci/padunada-release.jks
//   padunada.release.storePassword=...
//   padunada.release.keyAlias=padunada
//   padunada.release.keyPassword=...
// Tanpa itu, varian release ditandatangani kunci debug HANYA untuk uji lokal (bisa di-Run dari Android Studio);
// APK seperti itu tidak boleh didistribusikan.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val releaseStoreFile: String? = localProps.getProperty("padunada.release.storeFile")

android {
    namespace = "com.padunada.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.padunada.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Client ID OAuth jenis "Web application" dari Google Cloud Console, untuk Masuk dengan Google.
        // Simpan di local.properties: padunada.google.webClientId=xxxx.apps.googleusercontent.com
        // Kosong = tombol Google memakai pemilih akun Google di perangkat (tanpa verifikasi token).
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${localProps.getProperty("padunada.google.webClientId").orEmpty()}\"")
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = localProps.getProperty("padunada.release.storePassword")
                keyAlias = localProps.getProperty("padunada.release.keyAlias")
                keyPassword = localProps.getProperty("padunada.release.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (releaseStoreFile != null) {
                signingConfigs.getByName("release")
            } else {
                logger.warn("Padunada: kunci rilis belum diatur di local.properties; release memakai kunci debug (uji lokal saja).")
                signingConfigs.getByName("debug")
            }
            // R8: buang kode tak terpakai + optimasi (Compose jauh lebih cepat), lalu buang resource tak terpakai.
            isMinifyEnabled = true
            isShrinkResources = true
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Alat ekspor geometri mode 3D untuk memanggang cahaya di Blender (tools/blender/light_bake.py):
    //   gradlew testDebugUnitTest --tests "*SceneExportTool*" -PpadunadaExportDir=D:/out [-PpadunadaExportOnly=id1,id2]
    testOptions {
        unitTests.all {
            it.systemProperty("padunada.exportDir", providers.gradleProperty("padunadaExportDir").getOrElse(""))
            it.systemProperty("padunada.exportOnly", providers.gradleProperty("padunadaExportOnly").getOrElse(""))
        }
    }
}

// Struktur tabel tiap versi database disimpan di app/schemas, dasar untuk menulis migrasi nanti.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    // Masuk dengan Google (Credential Manager)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    // Database lokal (tabel pesanan)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

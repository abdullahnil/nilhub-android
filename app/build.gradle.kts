import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Yayın imzası: imza.properties (depoya girmez) varsa kullanılır, yoksa deneme anahtarıyla imzalanır.
val imza = Properties().apply { rootProject.file("imza.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }

android {
    namespace = "net.nilhub.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "net.nilhub.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
    }
    signingConfigs {
        if (!imza.isEmpty) create("yayin") {
            storeFile = rootProject.file(imza.getProperty("dosya"))
            storePassword = imza.getProperty("parola")
            keyAlias = imza.getProperty("ad")
            keyPassword = imza.getProperty("parola")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("yayin") ?: signingConfigs.getByName("debug")
        }
        debug { applicationIdSuffix = ".deneme" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("io.coil-kt:coil-compose:2.7.0")
}

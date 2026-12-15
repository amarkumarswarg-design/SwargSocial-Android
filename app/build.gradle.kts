plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val hasGoogleServices = file("google-services.json").exists()
if (hasGoogleServices) {
    apply(plugin = "com.google.gms.google-services")
}

val githubRepoProp: String = (project.findProperty("GITHUB_REPO") as String?) ?: ""
val appVersionCodeProp: Int = (project.findProperty("APP_VERSION_CODE") as String?)?.toIntOrNull() ?: 1
val appVersionNameProp: String = (project.findProperty("APP_VERSION_NAME") as String?) ?: "1.0.0"

android {
    namespace = "online.hiamar.swargsocial"
    compileSdk = 35

    defaultConfig {
        applicationId = "online.hiamar.swargsocial"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCodeProp
        versionName = appVersionNameProp

        buildConfigField("String", "APP_URL", "\"https://swargsocial.hiamar.online/\"")
        buildConfigField("String", "GITHUB_REPO", "\"${githubRepoProp}\"")
        buildConfigField("boolean", "FIREBASE_ENABLED", hasGoogleServices.toString())
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "swargsocial2026"
                keyAlias = System.getenv("KEY_ALIAS") ?: "swargsocial"
                keyPassword = System.getenv("KEY_PASSWORD") ?: "swargsocial2026"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val ksPath = System.getenv("KEYSTORE_PATH")
            signingConfig = if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            isMinifyEnabled = false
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
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.2")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("com.google.firebase:firebase-messaging-ktx:24.0.1")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
}

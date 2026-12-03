import java.util.Properties

val relProps = Properties().also { p -> val f = rootProject.file("keys/signing.properties"); if (f.exists()) f.inputStream().use { p.load(it) } }

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sandstore.app"
    compileSdk = 34

    signingConfigs {
        create("rel") {
            if (relProps.isNotEmpty()) {
                storeFile = rootProject.file("keys/" + relProps.getProperty("storeFile"))
                storePassword = relProps.getProperty("storePassword")
                keyAlias = relProps.getProperty("alias")
                keyPassword = relProps.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "com.sandstore.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "STORE_URL", "\"https://sand-store.vercel.app\"")
        buildConfigField("String", "API_BASE_URL", "\"https://sand-api-bcashapp-mm625.vercel.app\"")
        buildConfigField("String", "ACCOUNT_URL", "\"https://sand-store.vercel.app/account.html\"")
    }

    buildTypes {
        release {
            signingConfig = if (relProps.isNotEmpty()) signingConfigs.getByName("rel") else signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.work:work-runtime:2.9.1")
    testImplementation("junit:junit:4.13.2")
}

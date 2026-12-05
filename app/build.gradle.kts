plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.dgbot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dgbot"
        minSdk = 26
        targetSdk = 34
        val rawVer = (System.getenv("APP_VERSION") ?: "1.0.0").removePrefix("v")
        val p = rawVer.split(".").map { it.toIntOrNull() ?: 0 }
        versionCode = (p.getOrElse(0) { 1 } * 10000 + p.getOrElse(1) { 0 } * 100 + p.getOrElse(2) { 0 }).coerceAtLeast(1)
        versionName = rawVer
    }

    signingConfigs {
        create("bot") {
            val ks = file("bot.keystore")
            if (ks.exists()) {
                val ksPass = System.getenv("KS_PASS").orEmpty().trim().ifEmpty { "dgbot123" }
                storeFile = ks
                storePassword = ksPass
                keyAlias = "bot"
                keyPassword = ksPass
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (file("bot.keystore").exists()) {
                signingConfig = signingConfigs.getByName("bot")
            }
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (file("bot.keystore").exists()) {
                signingConfig = signingConfigs.getByName("bot")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.marcosbox.boxshell"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.marcosbox.boxshell"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.4.1"
    }

    // Firma della release: chiave nei segreti di GitHub (vedi .github/workflows/release.yml).
    signingConfigs {
        create("release") {
            val ks = System.getenv("ANDROID_KEYSTORE_FILE")
            if (!ks.isNullOrBlank()) {
                storeFile = file(ks)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    // «play» è la versione per il Google Play Store, che non ammette link per le donazioni.
    flavorDimensions += "negozio"
    productFlavors {
        create("github") { dimension = "negozio"; isDefault = true }
        create("play") { dimension = "negozio" }
    }

    buildTypes {
        release {
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (System.getenv("ANDROID_KEYSTORE_FILE").isNullOrBlank()) signingConfigs.getByName("debug") else signingConfigs.getByName("release")
        }
    }

    // Lo pseudo-terminale della shell locale.
    externalNativeBuild {
        ndkBuild { path = file("src/main/jni/Android.mk") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    packaging {
        resources.excludes += setOf("META-INF/versions/**", "META-INF/*.kotlin_module", "org/bouncycastle/**/*.properties", "org/bouncycastle/**/*.txt")
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    // Nessuna libreria grafica: l'interfaccia usa le viste di Android.
    implementation("com.github.mwiede:jsch:2.28.9")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    // Lettura e disegno dei codici QR e a barre.
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    // Nei test sul computer org.json di Android è solo un guscio vuoto.
    testImplementation("org.json:json:20250517")
}

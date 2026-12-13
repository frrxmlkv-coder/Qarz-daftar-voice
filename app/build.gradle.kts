plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("androidx.room")
}

android {
    namespace = "uz.qarzdaftar.pro"
    compileSdk = 36

    defaultConfig {
        applicationId = "uz.qarzdaftar.pro"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "2.4.0"
        vectorDrawables { useSupportLibrary = true }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Sinov kaliti: har yig'ishda bir xil imzo bo'lishi uchun (ilovani o'chirmasdan yangilash mumkin).
        // Google Play uchun o'z maxfiy kalitingizni yarating va bu yerga qo'ying.
        create("test") {
            storeFile = file("qarzdaftar-test.jks")
            storePassword = "qarzdaftar"
            keyAlias = "qarzdaftar"
            keyPassword = "qarzdaftar"
        }
        // Google Play uchun maxfiy yuklash kaliti: faqat CI'da GitHub Secrets orqali beriladi (repoda saqlanmaydi).
        System.getenv("UPLOAD_STORE_FILE")?.takeIf { file(it).exists() }?.let { path ->
            create("upload") {
                storeFile = file(path)
                storePassword = System.getenv("UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
            }
        }
    }

    flavorDimensions += "store"
    productFlavors {
        // To'g'ridan-to'g'ri tarqatish (APK): SIM-kartadan avtomatik SMS bilan.
        create("direct") {
            dimension = "store"
            isDefault = true
            buildConfigField("boolean", "SIM_SMS", "true")
            signingConfig = signingConfigs.getByName("test")
        }
        // Google Play: SEND_SMS ruxsatisiz (Play qoidasi), avtomatik SMS faqat Eskiz.uz orqali.
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "SIM_SMS", "false")
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("test")
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("test")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

ksp {
    arg("room.generateKotlin", "true")
}

room {
    // Baza sxemasi tarixi (migratsiyalarni tekshirish uchun)
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Ma'lumotlar bazasi (shifrlangan)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("net.zetetic:sqlcipher-android:4.6.1@aar")
    implementation("androidx.sqlite:sqlite-ktx:2.4.0")

    // DI
    implementation("com.google.dagger:hilt-android:2.54")
    ksp("com.google.dagger:hilt-compiler:2.54")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    implementation("androidx.hilt:hilt-work:1.2.0")
    ksp("androidx.hilt:hilt-compiler:1.2.0")

    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // Rasmdan matn tanish (oflayn, model ilova ichida)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

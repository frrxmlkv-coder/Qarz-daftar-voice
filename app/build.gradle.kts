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
        versionCode = 14
        versionName = "3.1.0"
        vectorDrawables { useSupportLibrary = true }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Maxfiy imzo kaliti faqat CI'da GitHub Secrets orqali beriladi (repoda saqlanmaydi):
        //   UPLOAD_KEYSTORE_BASE64 – .jks fayl (base64), UPLOAD_STORE_PASSWORD – parol.
        // Alias va kalit paroli ixtiyoriy (standart: "qarzdaftar" va store paroli).
        System.getenv("UPLOAD_STORE_FILE")?.takeIf { file(it).exists() }?.let { path ->
            val storePw = System.getenv("UPLOAD_STORE_PASSWORD").orEmpty()
            create("upload") {
                storeFile = file(path)
                storePassword = storePw
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "qarzdaftar"
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: storePw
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
            signingConfig = signingConfigs.findByName("upload")
        }
        // Google Play: SEND_SMS ruxsatisiz (Play qoidasi), avtomatik SMS faqat Eskiz.uz orqali.
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "SIM_SMS", "false")
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    buildTypes {
        debug {
            // Debug: Android'ning standart debug kaliti (faqat sinov uchun, tarqatilmaydi).
            signingConfig = signingConfigs.getByName("debug")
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    // Migratsiya testlari (Robolectric) eski sxemalarni (app/schemas/*.json) ilova asset'idan o'qiydi.
    // Faqat debug build'ga qo'shiladi – release APK/AAB'ga kirmaydi.
    sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")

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
    // Shtrix-kod/QR skaner (Google Play xizmatlari orqali, kamera ruxsatisiz)
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // Room'ni JVM'da (emulyatorsiz) sinash: baza darajasidagi va migratsiya testlari
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.room:room-testing:2.6.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
}

// CI'da release yig'ilayotganda maxfiy kalit bo'lmasa – jimgina imzosiz/sinov kaliti bilan chiqarmasdan, aniq xato beramiz.
gradle.taskGraph.whenReady {
    val releaseTask = allTasks.any { it.project == project && it.name.contains("Release") && (it.name.startsWith("assemble") || it.name.startsWith("bundle")) }
    if (releaseTask && System.getenv("CI") == "true" && android.signingConfigs.findByName("upload") == null) {
        throw GradleException(
            "Imzo kaliti topilmadi. GitHub → Settings → Secrets and variables → Actions bo'limiga " +
                "UPLOAD_KEYSTORE_BASE64 va UPLOAD_STORE_PASSWORD secret'larini qo'shing (docs/RELEASE_SIGNING.md)."
        )
    }
}

// Robolectric Android kutubxonasi (android-all) test paytida tarmoqdan yuklanmaydi:
// CI uni oldindan keshlangan papkaga qo'yadi (ROBOLECTRIC_SDK_DIR), lokal ishda Gradle yuklaydi.
// Sabab: test vaqtidagi yuklash Maven Central'da 429 (Too Many Requests) bilan uzilib qolgan.
val robolectricSdk: Configuration by configurations.creating { isTransitive = false }
dependencies { robolectricSdk("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7") }
val ciRobolectricDir: String? = System.getenv("ROBOLECTRIC_SDK_DIR")
val robolectricDir = layout.buildDirectory.dir("robolectric-sdk")
val copyRobolectricSdk by tasks.registering(Copy::class) {
    from(robolectricSdk)
    into(robolectricDir)
}
tasks.withType<Test>().configureEach {
    systemProperty("robolectric.offline", "true")
    if (ciRobolectricDir != null) {
        systemProperty("robolectric.dependency.dir", ciRobolectricDir)
    } else {
        dependsOn(copyRobolectricSdk)
        systemProperty("robolectric.dependency.dir", robolectricDir.get().asFile.absolutePath)
    }
}

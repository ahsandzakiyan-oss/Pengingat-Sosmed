plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "id.asjelita.lessaddiction"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.asjelita.lessaddiction"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "1.4.0"
    }

    signingConfigs {
        create("fixed") {
            // Kunci tetap supaya versi baru bisa langsung menimpa versi lama di HP.
            storeFile = rootProject.file("keystore/lessaddiction.jks")
            storePassword = "lessaddiction"
            keyAlias = "lessaddiction"
            keyPassword = "lessaddiction"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("fixed")
        }
        debug {
            signingConfig = signingConfigs.getByName("fixed")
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
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = true
        xmlReport = true
        // Paket aplikasi lain didaftarkan lewat <queries>; izin ini sengaja diminta pengguna.
        disable += setOf("ProtectedPermissions", "QueryAllPackagesPermission")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

// Robolectric: unduh android-all lewat Gradle (lebih andal dan ter-cache) lalu jalankan tes dalam mode offline.
// Satu konfigurasi per versi, supaya Gradle tidak "memilih versi tertinggi" saja.
val robolectric34: Configuration by configurations.creating { isTransitive = false }
val robolectric35: Configuration by configurations.creating { isTransitive = false }

dependencies {
    robolectric34("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectric35("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}

val copyRobolectricJars by tasks.registering(Copy::class) {
    from(robolectric34)
    from(robolectric35)
    into(layout.buildDirectory.dir("robolectric-jars"))
}

tasks.withType<Test>().configureEach {
    dependsOn(copyRobolectricJars)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric-jars").get().asFile.absolutePath)
}

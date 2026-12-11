plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Kunci publik lisensi. Kunci DEV hanya untuk debug; build rilis wajib memakai kunci sendiri.
val devLicensePublicKey = rootProject.file("tools/license-generator/dev-keys/DEV-ONLY-public-key.txt").readText().trim()
val licensePublicKey = (findProperty("LICENSE_PUBLIC_KEY") as String?)?.trim() ?: devLicensePublicKey

android {
    namespace = "com.jnuspro.kasir"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jnuspro.kasir"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "LICENSE_PUBLIC_KEY", "\"$licensePublicKey\"")
        buildConfigField("boolean", "IS_DEV_LICENSE_KEY", (licensePublicKey == devLicensePublicKey).toString())
    }

    signingConfigs {
        // Kunci debug bersama (bukan rahasia) supaya APK uji dari build mana pun bisa saling memperbarui
        // tanpa error "Aplikasi tidak terinstal" karena tanda tangan berbeda.
        getByName("debug") {
            storeFile = file("debug-shared.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            enableV1Signing = true
            enableV2Signing = true
        }
        // Kunci rilis RAHASIA milik penjual: tidak pernah masuk git. Diberikan lewat -P atau ~/.gradle/gradle.properties:
        // RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD
        val relStore = findProperty("RELEASE_STORE_FILE") as String?
        if (relStore != null) create("release") {
            storeFile = file(relStore)
            storePassword = findProperty("RELEASE_STORE_PASSWORD") as String
            keyAlias = findProperty("RELEASE_KEY_ALIAS") as String
            keyPassword = (findProperty("RELEASE_KEY_PASSWORD") ?: findProperty("RELEASE_STORE_PASSWORD")) as String
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // Sama seperti rilis (R8/obfuscation) tapi bertanda tangan kunci uji: untuk cek di emulator CI
        create("staging") {
            initWith(getByName("release"))
            applicationIdSuffix = ".uji"
            versionNameSuffix = "-uji"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

tasks.configureEach {
    if (name == "packageRelease" || name == "bundleRelease") {
        doFirst {
            check(licensePublicKey != devLicensePublicKey) {
                "Build rilis masih memakai kunci lisensi DEV. Jalankan dengan -PLICENSE_PUBLIC_KEY=<kunci publik Anda>."
            }
        }
    }
}

dependencies {
    implementation(project(":license-core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.bouncycastle)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
}

tasks.withType<Test>().configureEach {
    // Robolectric mengunduh android-all saat tes pertama; mirror bisa diganti lewat -ProbolectricRepo=<url>
    (findProperty("robolectricRepo") as String?)?.let { systemProperty("robolectric.dependency.repo.url", it) }
    maxHeapSize = "2g"
}

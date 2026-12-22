import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

// Firebase config: real values are kept out of git (app/google-services.json is
// gitignored). So the project still builds on a fresh checkout, fall back to the
// committed placeholder when no real config is present. Drop a real
// app/google-services.json in to send diagnostics to an actual Firebase project.
val googleServicesJson = file("google-services.json")
if (!googleServicesJson.exists()) {
    file("google-services-placeholder.json").copyTo(googleServicesJson)
}

android {
    namespace = "com.smouldering_durtles.wk"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.blazingdurtles.android"
        // Firebase (BOM 33+) requires API 23 at least; raised to 24 by decision.
        minSdk = 24
        targetSdk = 37
        // CI's Play upload (.github/workflows/release.yml) passes -PversionCode so every upload
        // is unique and increasing; local builds keep the checked-in value.
        versionCode = providers.gradleProperty("versionCode").orNull?.toInt() ?: 87
        // The same upload passes -PbuildNumber (its run number) so each build is identifiable
        // on-device, e.g. "1.2.6+42". "+", not a space: VERSION_NAME goes into User-Agent headers.
        versionName = "1.2.6" + (providers.gradleProperty("buildNumber").orNull?.let { "+$it" } ?: "")
        vectorDrawables.useSupportLibrary = true
        vectorDrawables.generatedDensities()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testApplicationId = "com.blazingdurtles.android.test"
    }
    signingConfigs {
        // Upload-key signing for CI's Play upload (.github/workflows/release.yml). Without the
        // env vars (any local build) no config is created and release builds stay unsigned.
        val keystore = System.getenv("RELEASE_KEYSTORE_FILE")
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            resValue("string", "fileprovider_authority", "com.blazingdurtles.android.fileprovider")
            resValue(
                "string",
                "searchprovider_authority",
                "com.blazingdurtles.android.db.SubjectContentProvider"
            )
            resValue("string", "applabel", "@string/label")
            buildConfigField(
                "String",
                "FILEPROVIDER_AUTHORITY",
                "\"com.blazingdurtles.android.fileprovider\""
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            resValue(
                "string",
                "fileprovider_authority",
                "com.blazingdurtles.android.debug.fileprovider"
            )
            resValue(
                "string",
                "searchprovider_authority",
                "com.blazingdurtles.android.debug.db.SubjectContentProvider"
            )
            resValue("string", "applabel", "@string/labelDebug")
            buildConfigField(
                "String",
                "FILEPROVIDER_AUTHORITY",
                "\"com.blazingdurtles.android.debug.fileprovider\""
            )
        }
    }
    testOptions {
        reportDir = "$rootDir/test-reports"
        resultsDir = "$rootDir/test-results"
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
        resValues = true
        compose = true
    }
    dependenciesInfo {
        // Disables dependency metadata when building APKs.
        includeInApk = false
        // Disables dependency metadata when building Android App Bundles.
        includeInBundle = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

ksp {
    // Room exports app/schemas/…/68.json here, and Room verifies that schema's identityHash against
    // room_master_table on every open — so losing the export loses the safety net for the whole
    // data-layer port.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.fragment.ktx)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    ksp(libs.androidx.room.compiler)

    debugImplementation(libs.androidx.annotation)

    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.room.runtime)
    implementation(libs.jackson.databind)
    implementation(libs.androidx.legacy.support.core.utils)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.security.crypto)
    implementation(libs.lottie)
    implementation(libs.androidx.work.runtime)
    implementation(libs.jsoup)
    implementation(libs.okhttp)
    implementation(libs.okhttp.urlconnection)
    implementation(libs.pikolo)
    implementation(libs.androidx.recyclerview)
    implementation(libs.gson)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.annotation)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-Xlint:unchecked")
    options.isDeprecation = true
}

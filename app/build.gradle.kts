plugins {
    id("com.android.application") version "8.10.1"
    id("org.jetbrains.kotlin.android") version "2.1.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21"
    id("com.google.devtools.ksp") version "2.1.21-2.0.2"
}
android {
    namespace = "com.ps4mobile.manager"
    compileSdk = 36
    buildToolsVersion = "35.0.0"
    defaultConfig { applicationId = "com.ps4mobile.manager"; minSdk = 26; targetSdk = 36; versionCode = 7; versionName = "0.4.0"; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    buildTypes {
        create("qa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".qa"
            versionNameSuffix = "-qa"
            matchingFallbacks += listOf("debug")
        }
        create("connectionTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".connectiontest"
            versionNameSuffix = "-connectiontest"
            matchingFallbacks += listOf("debug")
        }
        create("goldhenQa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".goldhenqa"
            versionNameSuffix = "-goldhenqa"
            matchingFallbacks += listOf("debug")
        }
        create("goldhenInputQa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".goldheninputqa"
            versionNameSuffix = "-goldheninputqa"
            matchingFallbacks += listOf("debug")
        }
        create("ftpTransferQa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".ftptransferqa"
            versionNameSuffix = "-ftptransferqa"
            matchingFallbacks += listOf("debug")
        }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.05.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.json:json:20250517")
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}

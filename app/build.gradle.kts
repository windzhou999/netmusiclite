plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("cc.star0.wear.lib.cnwearoverlay") version "1.3.1"
}

cnWearOverlay {
    enabled.set(true)
    patchHapticsKt.set(true)
    remapXiaomiConstants.set(false)
    generateStub.set(true)
    patchDynamicColor.set(false)
    patchAmbientMode.set(false)
}

android {
    namespace = "com.netmusiclite"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.netmusiclite"
        minSdk = 25
        targetSdk = 35
        versionCode = 139
        versionName = "1.93"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets {
        getByName("main") {
            java.srcDir("src/horologist/java")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".opensource.debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 公开仓不含发布签名，release 构建回退使用本机 debug 签名。
            signingConfig = signingConfigs.getByName("debug")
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
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation(platform("androidx.compose:compose-bom:2024.10.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.4.0-alpha15")
    implementation("androidx.wear.compose:compose-material3:1.5.6")
    implementation("androidx.wear.compose:compose-foundation:1.5.6")
    implementation("androidx.wear.compose:compose-navigation:1.5.6")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.8.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.8.2")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.navigation:navigation-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    implementation("com.google.android.horologist:horologist-media-ui-material3:0.7.14-beta") {
        isTransitive = false
    }
    implementation("com.google.android.horologist:horologist-media-ui-model:0.7.14-beta") {
        isTransitive = false
    }
    implementation("com.google.android.horologist:horologist-annotations:0.7.14-beta")
    implementation("androidx.compose.animation:animation-graphics:1.8.2")
    implementation("com.airbnb.android:lottie-compose:6.6.6")
    implementation("jp.wasabeef:blurry:4.0.0")
}

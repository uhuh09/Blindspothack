plugins {
    alias(libs.plugins.grounding.android.application)
    alias(libs.plugins.grounding.android.compose)
    alias(libs.plugins.grounding.hilt)
}

android {
    defaultConfig {
        // Keep the existing package ID so local installs upgrade in place.
        applicationId = "com.example.grounding"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Non-debuggable, debug-signed build for :benchmark.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:database"))
    implementation(project(":core:preferences"))

    implementation(project(":engine:sensors"))
    implementation(project(":engine:detection"))
    // Only the explicitly opened synthetic replay uses the experimental detector.
    debugImplementation(project(":engine:calibration"))
    implementation(project(":engine:intervention"))
    implementation(project(":engine:safety"))
    implementation(project(":engine:audio"))
    implementation(project(":engine:haptics"))

    implementation(project(":feature:onboarding"))
    implementation(project(":feature:home"))
    implementation(project(":feature:grounding"))
    implementation(project(":feature:guardian"))
    implementation(project(":feature:insights"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:support"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation("androidx.window:window:1.3.0")
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

plugins {
    alias(libs.plugins.grounding.android.application)
}

android {
    defaultConfig {
        // Same applicationId as the phone app so the Wearable Data Layer can pair them.
        applicationId = "com.example.grounding"
        // Wear OS 3+.
        minSdk = 30
        versionCode = 1
        versionName = "0.1.0"
    }
}

// Roadmap phase 5: Health Services, Data Layer, tile, standalone haptics (architecture spec §12).
